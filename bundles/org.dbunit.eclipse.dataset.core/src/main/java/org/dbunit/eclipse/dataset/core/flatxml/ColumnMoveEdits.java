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
import java.util.Comparator;
import java.util.List;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.edit.ColumnMoveTargets;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEdit;

/**
 * Plans the text edits that move a block of adjacent columns, and works out where a block can go. The order
 * of the columns that rows give a table is the order of the attributes in those rows, so a move rewrites the
 * start tag of each row that has a column of the block: the attributes change places, and the whitespace
 * between them stays where it is. It plans against the index and the text of the {@link EditContext} that
 * its creator gives it, which is meant for one operation.
 */
final class ColumnMoveEdits
{
    private final EditContext context;

    ColumnMoveEdits(final EditContext context)
    {
        this.context = context;
    }

    /**
     * Returns the places that a block of columns can go to.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @return The targets that the block can go before.
     * @throws DatasetEditException When the block is not in the table.
     */
    ColumnMoveTargets targets(final String tableKey, final DatasetTable table, final int firstColumnIndex,
            final int columnCount)
    {
        requireColumnBlock(table, firstColumnIndex, columnCount);
        final List<FlatXmlElement> rowElements = context.index().getRowElements(tableKey);
        final ColumnOrderGroups groups = ColumnOrderGroups.of(table, rowElements);
        final ColumnOrderGroups.Group group = groups.groupOf(firstColumnIndex);
        final boolean blockIsInOneGroup = firstColumnIndex + columnCount <= group.endColumnIndex();
        if (!blockIsInOneGroup)
        {
            return ColumnMoveTargets
                    .none(NLS.bind(Messages.Edit_moveColumnsOfDifferentGroups, table.getName()));
        }
        final DatasetColumn firstColumn = table.getColumns().get(firstColumnIndex);
        return targetsInGroup(group, firstColumn.name(), table.getName());
    }

    /**
     * Validates a move of a block of columns.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @param target The index of the column that the block goes before, or the column count.
     * @return True when the move changes the order of the columns; false when it leaves the block in place.
     * @throws DatasetEditException When the block or the target is not in the table, or the block cannot go
     *                              to the target.
     */
    boolean requireAllowedMove(final String tableKey, final DatasetTable table, final int firstColumnIndex,
            final int columnCount, final int target)
    {
        final ColumnMoveTargets targets = targets(tableKey, table, firstColumnIndex, columnCount);
        if (target < 0 || target > table.getColumns().size())
        {
            throw new DatasetEditException(NLS.bind(Messages.Edit_columnMoveOutOfRange, table.getName()));
        }
        final boolean movesBlock = ColumnMoveTargets.movesBlock(firstColumnIndex, columnCount, target);
        if (movesBlock && !targets.allows(target))
        {
            throw new DatasetEditException(targets.refusal());
        }
        return movesBlock;
    }

    /**
     * Plans moving a block of columns that rows have: the start tag of each row that has a column of the
     * block gets its attributes in the new order. The attributes that the block does not hold keep their
     * order among each other, also in a row that does not have them in the order of the columns.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @param target The index of the column that the block goes before, or the column count;
     *               {@link #requireAllowedMove} must have returned true for it.
     * @return The edits, one for each row whose attributes change places.
     */
    List<TextEdit> moveEdits(final String tableKey, final DatasetTable table, final int firstColumnIndex,
            final int columnCount, final int target)
    {
        final List<DatasetColumn> newColumns =
                moved(table.getColumns(), firstColumnIndex, columnCount, target);
        final ColumnKeys newPositions = ColumnKeys.of(newColumns);
        final int blockStart =
                ColumnMoveTargets.newFirstColumnIndex(firstColumnIndex, columnCount, target);
        final int blockEnd = blockStart + columnCount;
        final List<TextEdit> edits = new ArrayList<>();
        for (final FlatXmlElement element : context.index().getRowElements(tableKey))
        {
            final List<FlatXmlAttribute> newOrder =
                    reordered(element.attributes(), newPositions, blockStart, blockEnd);
            if (!newOrder.equals(element.attributes()))
            {
                edits.add(new ReplaceEdit(element.nameEndOffset(),
                        element.attributesEndOffset() - element.nameEndOffset(),
                        attributesText(element.attributes(), newOrder)));
            }
        }
        return edits;
    }

    /**
     * Returns a list in the order that a move of a block of its items gives it.
     *
     * @param <T> The type of the items.
     * @param items The items in their order before the move.
     * @param firstIndex The index of the block's first item.
     * @param count The number of items in the block.
     * @param target The index of the item that the block goes before, or the number of items. It must change
     *               the place of the block.
     * @return A new list in the order after the move.
     */
    static <T> List<T> moved(final List<T> items, final int firstIndex, final int count, final int target)
    {
        final List<T> block = items.subList(firstIndex, firstIndex + count);
        final List<T> result = new ArrayList<>(items.subList(0, firstIndex));
        result.addAll(items.subList(firstIndex + count, items.size()));
        result.addAll(ColumnMoveTargets.newFirstColumnIndex(firstIndex, count, target), block);
        return result;
    }

    private static void requireColumnBlock(final DatasetTable table, final int firstColumnIndex,
            final int columnCount)
    {
        final int tableColumnCount = table.getColumns().size();
        if (firstColumnIndex < 0 || columnCount < 1 || columnCount > tableColumnCount - firstColumnIndex)
        {
            throw new DatasetEditException(NLS.bind(Messages.Edit_columnMoveOutOfRange, table.getName()));
        }
    }

    private static ColumnMoveTargets targetsInGroup(final ColumnOrderGroups.Group group,
            final String columnName, final String tableName)
    {
        return switch (group.kind())
        {
            case DECLARED -> ColumnMoveTargets
                    .none(NLS.bind(Messages.Edit_moveDeclaredColumn, columnName, tableName));
            case ROW -> new ColumnMoveTargets(group.firstColumnIndex(), group.endColumnIndex(),
                    NLS.bind(Messages.Edit_moveColumnOutsideRowGroup,
                            new Object[] { columnName, tableName, group.firstRowIndex() + 1 }));
            case PENDING -> new ColumnMoveTargets(group.firstColumnIndex(), group.endColumnIndex(),
                    NLS.bind(Messages.Edit_movePendingColumnOutsideGroup, columnName, tableName));
        };
    }

    /**
     * Returns the attributes of a row in the order that a move gives them: the block, in the order of its
     * columns, goes before the first other attribute whose column comes after the block. The sort is stable,
     * so two spellings of one column keep their order, and with it the one whose value wins.
     */
    private static List<FlatXmlAttribute> reordered(final List<FlatXmlAttribute> attributes,
            final ColumnKeys newPositions, final int blockStart, final int blockEnd)
    {
        final List<FlatXmlAttribute> block = new ArrayList<>();
        final List<FlatXmlAttribute> before = new ArrayList<>();
        final List<FlatXmlAttribute> after = new ArrayList<>();
        for (final FlatXmlAttribute attribute : attributes)
        {
            final int position = newPositions.indexOf(attribute.key());
            if (position >= blockStart && position < blockEnd)
            {
                block.add(attribute);
            }
            else if (after.isEmpty() && position < blockStart)
            {
                before.add(attribute);
            }
            else
            {
                after.add(attribute);
            }
        }
        block.sort(Comparator.comparingInt(attribute -> newPositions.indexOf(attribute.key())));
        final List<FlatXmlAttribute> result = new ArrayList<>(before);
        result.addAll(block);
        result.addAll(after);
        return result;
    }

    /**
     * Returns the text of a row's attributes in a new order. The whitespace before each place stays, so a
     * line break after the second attribute is still after the second one, and the text of each attribute
     * moves as it is, with its quotes and character references.
     */
    private String attributesText(final List<FlatXmlAttribute> places, final List<FlatXmlAttribute> newOrder)
    {
        final String text = context.text();
        final StringBuilder result = new StringBuilder();
        for (int index = 0; index < places.size(); index++)
        {
            final FlatXmlAttribute place = places.get(index);
            final FlatXmlAttribute attribute = newOrder.get(index);
            result.append(text, place.segmentOffset(), place.nameOffset());
            result.append(text, attribute.nameOffset(), attribute.endOffset());
        }
        return result.toString();
    }
}
