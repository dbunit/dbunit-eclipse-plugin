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

import org.dbunit.eclipse.dataset.core.edit.ColumnMoveTargets;
import org.dbunit.eclipse.dataset.ui.grid.DatasetGridContext;
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;

/**
 * Moves a contiguous block of selected columns by one position and keeps it selected.
 *
 * @since 1.1.0
 */
abstract class MoveColumnsAction extends GridAction
{
    /**
     * The change of position that moves a block of columns to the left.
     */
    static final int LEFT = -1;

    /**
     * The change of position that moves a block of columns to the right.
     */
    static final int RIGHT = 1;

    private final int delta;

    /**
     * Creates the action.
     *
     * @param commandId The command id of the action.
     * @param context What this action needs from the page that hosts the grid.
     * @param delta The number of positions that the block moves, {@link #LEFT} or {@link #RIGHT}.
     */
    MoveColumnsAction(final String commandId, final DatasetGridContext context, final int delta)
    {
        super(commandId, context);
        this.delta = delta;
    }

    @Override
    protected final void runOnGrid(final DatasetGridContext context)
    {
        final GridSelection selection = context.getSelection();
        final int firstColumnIndex = selection.firstColumnIndex();
        final int columnCount = selection.columnSpan();
        // A target is the column that the block goes before, so the way right leads past the block itself.
        final int target = delta == LEFT ? firstColumnIndex + LEFT : firstColumnIndex + columnCount + RIGHT;
        final boolean applied = context.executeEdit(() -> context.getDatasetDocument()
                .moveColumns(selection.tableKey(), firstColumnIndex, columnCount, target));
        if (applied)
        {
            final int newFirstColumnIndex =
                    ColumnMoveTargets.newFirstColumnIndex(firstColumnIndex, columnCount, target);
            selectMovedColumns(context, selection, newFirstColumnIndex);
        }
    }

    /**
     * Selects the moved cells as one block, from the first selected row to the last, so the block includes
     * the rows in a gap of the selection. When the selection covers every row, it selects whole columns,
     * because that does not scroll the grid to its first row.
     */
    private static void selectMovedColumns(final DatasetGridContext context, final GridSelection selection,
            final int newFirstColumnIndex)
    {
        final int columnCount = selection.columnSpan();
        if (selection.rowIndexes().size() == selection.rowCount())
        {
            context.selectColumns(newFirstColumnIndex, columnCount);
        }
        else
        {
            final int rowSpan = selection.lastRowIndex() - selection.firstRowIndex() + 1;
            context.selectRegion(newFirstColumnIndex, selection.firstRowIndex(), columnCount, rowSpan);
        }
    }
}
