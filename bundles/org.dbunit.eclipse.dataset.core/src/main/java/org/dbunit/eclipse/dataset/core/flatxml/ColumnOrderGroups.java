/*
 *
 * The DbUnit Database Testing Framework
 * Copyright (C)2002-2026, DbUnit.org
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package org.dbunit.eclipse.dataset.core.flatxml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;

/**
 * The groups of a table's columns whose order a move can change: the columns that the DTD declares, which
 * keep the order of the DTD; for each row, the other columns that it is the first row to have, which keep
 * their place among the columns of other rows; and the pending columns, which stay last. Each group is a run
 * of adjacent columns, because the model orders the columns by these groups.
 */
final class ColumnOrderGroups
{
    private static final int NO_ROW = -1;

    private final List<Group> groups;

    private ColumnOrderGroups(final List<Group> groups)
    {
        this.groups = groups;
    }

    /**
     * Splits the columns of a table into their groups.
     *
     * @param table The table.
     * @param rowElements The row elements of the table, in document order.
     * @return The groups.
     */
    static ColumnOrderGroups of(final DatasetTable table, final List<FlatXmlElement> rowElements)
    {
        final List<DatasetColumn> columns = table.getColumns();
        final Map<String, Integer> firstRowByKey = firstRowsOf(dataColumnKeys(columns), rowElements);
        final List<Group> groups = new ArrayList<>();
        for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++)
        {
            final Group columnGroup = groupOfColumn(columns.get(columnIndex), columnIndex, firstRowByKey);
            final int lastGroup = groups.size() - 1;
            if (lastGroup >= 0 && groups.get(lastGroup).hasTheOrderOf(columnGroup))
            {
                groups.set(lastGroup, groups.get(lastGroup).extendedTo(columnGroup.endColumnIndex()));
            }
            else
            {
                groups.add(columnGroup);
            }
        }
        return new ColumnOrderGroups(List.copyOf(groups));
    }

    /**
     * Returns the group of a column.
     *
     * @param columnIndex The index of the column.
     * @return The group that holds the column.
     * @throws IndexOutOfBoundsException When the table has no such column.
     */
    Group groupOf(final int columnIndex)
    {
        for (final Group group : groups)
        {
            if (group.firstColumnIndex() <= columnIndex && columnIndex < group.endColumnIndex())
            {
                return group;
            }
        }
        throw new IndexOutOfBoundsException("The table has no column " + columnIndex + ".");
    }

    /**
     * Returns the keys of the columns that only the rows give the table.
     */
    private static Set<String> dataColumnKeys(final List<DatasetColumn> columns)
    {
        final Set<String> keys = new HashSet<>();
        for (final DatasetColumn column : columns)
        {
            if (!column.declared() && !column.pending())
            {
                keys.add(column.key());
            }
        }
        return keys;
    }

    /**
     * Returns the index of the first row that has each column. It stops at the row that completes the
     * columns, which is usually the first one, because a plain click on a column header asks for the groups
     * too.
     */
    private static Map<String, Integer> firstRowsOf(final Set<String> columnKeys,
            final List<FlatXmlElement> rowElements)
    {
        final Map<String, Integer> firstRowByKey = new HashMap<>();
        for (int rowIndex = 0; rowIndex < rowElements.size()
                && firstRowByKey.size() < columnKeys.size(); rowIndex++)
        {
            for (final FlatXmlAttribute attribute : rowElements.get(rowIndex).attributes())
            {
                if (columnKeys.contains(attribute.key()))
                {
                    firstRowByKey.putIfAbsent(attribute.key(), rowIndex);
                }
            }
        }
        return firstRowByKey;
    }

    private static Group groupOfColumn(final DatasetColumn column, final int columnIndex,
            final Map<String, Integer> firstRowByKey)
    {
        if (column.declared())
        {
            return new Group(Kind.DECLARED, columnIndex, columnIndex + 1, NO_ROW);
        }
        if (column.pending())
        {
            return new Group(Kind.PENDING, columnIndex, columnIndex + 1, NO_ROW);
        }
        final int firstRowIndex = firstRowByKey.getOrDefault(column.key(), NO_ROW);
        return new Group(Kind.ROW, columnIndex, columnIndex + 1, firstRowIndex);
    }

    /**
     * What orders the columns of a group.
     */
    enum Kind
    {
        /**
         * The DTD declares the columns, and their order is the order of the declarations.
         */
        DECLARED,

        /**
         * One row is the first to have the columns, and their order is the order of its attributes.
         */
        ROW,

        /**
         * No row has the columns yet, and their order is the one that the editor session keeps.
         */
        PENDING
    }

    /**
     * A run of adjacent columns that the same thing orders.
     *
     * @param kind What orders the columns of the group.
     * @param firstColumnIndex The index of the group's first column.
     * @param endColumnIndex The index just after the group's last column.
     * @param firstRowIndex For {@link Kind#ROW}, the index of the row that is the first to have the group's
     *                      columns; -1 otherwise.
     */
    record Group(Kind kind, int firstColumnIndex, int endColumnIndex, int firstRowIndex)
    {
        private boolean hasTheOrderOf(final Group other)
        {
            return kind == other.kind && firstRowIndex == other.firstRowIndex;
        }

        private Group extendedTo(final int newEndColumnIndex)
        {
            return new Group(kind, firstColumnIndex, newEndColumnIndex, firstRowIndex);
        }
    }
}
