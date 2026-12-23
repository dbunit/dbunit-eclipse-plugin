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
package org.dbunit.eclipse.dataset.ui.actions;

import java.util.ArrayList;
import java.util.List;

import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.swt.graphics.Rectangle;

/**
 * The order of a table's columns at one time. An edit of rows can change the order, because it comes from the
 * first row that has each column. The order before the edit then tells where the cells are after it.
 *
 * @param columnKeys The keys of the columns, in their order.
 * @since 1.1.0
 */
record ColumnOrder(List<String> columnKeys)
{
    /**
     * Returns the order that the columns of a table have now.
     *
     * @param table The table.
     * @return The order.
     */
    static ColumnOrder of(final DatasetTable table)
    {
        return new ColumnOrder(table.getColumns().stream().map(DatasetColumn::key).toList());
    }

    /**
     * Returns blocks of cells of this order as blocks of a new order, which together hold the same cells.
     *
     * @param newOrder The new order.
     * @param regions The blocks in this order, each with its first column, first row, number of columns, and
     *                number of rows.
     * @return The same blocks when the order did not change; otherwise one block for each column of each
     *         block, without the columns that the new order does not have.
     */
    List<Rectangle> regionsIn(final ColumnOrder newOrder, final List<Rectangle> regions)
    {
        if (newOrder.equals(this))
        {
            return regions;
        }
        final List<Rectangle> newRegions = new ArrayList<>();
        for (final Rectangle region : regions)
        {
            for (final String columnKey : columnKeys.subList(region.x, region.x + region.width))
            {
                final int newColumnIndex = newOrder.columnKeys().indexOf(columnKey);
                if (newColumnIndex >= 0)
                {
                    newRegions.add(new Rectangle(newColumnIndex, region.y, 1, region.height));
                }
            }
        }
        return newRegions;
    }
}
