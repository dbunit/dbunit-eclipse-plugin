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

import org.dbunit.eclipse.dataset.ui.DatasetImages;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.dbunit.eclipse.dataset.ui.grid.DatasetGridContext;
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;
import org.eclipse.swt.graphics.Rectangle;

/**
 * Inserts copies of the selected rows directly after them, in their order, and selects the new block.
 *
 * @since 1.0.0
 */
public final class DuplicateRowsAction extends GridAction
{
    /**
     * Creates the action.
     *
     * @param context What this action needs from the page that hosts the grid.
     */
    public DuplicateRowsAction(final DatasetGridContext context)
    {
        super(DatasetCommandIds.DUPLICATE_ROWS, context);
        setText(Messages.Action_duplicateRows);
        setImageDescriptor(DatasetImages.getImageDescriptor(DatasetImages.IMG_DUPLICATE_ROWS));
    }

    @Override
    protected void runOnGrid(final DatasetGridContext context)
    {
        final GridSelection selection = context.getSelection();
        final int[] rowIndexes = selection.rowIndexes().stream().mapToInt(Integer::intValue).toArray();
        final List<Rectangle> selectedRegions = context.getSelectedRegions();
        final boolean applied = context.executeEdit(
                () -> context.getDatasetDocument().duplicateRows(selection.tableKey(), rowIndexes));
        if (applied)
        {
            selectCopies(context, selection, selectedRegions);
        }
    }

    /**
     * Selects the cells of the copies whose originals were selected. The copies are adjacent, in row order,
     * right after the last selected row. Every row of a selected region is a selected row, so the copies of
     * a region's rows are adjacent too. Selecting regions scrolls the grid sideways to the first of them,
     * which whole rows do not need.
     */
    private static void selectCopies(final DatasetGridContext context, final GridSelection selection,
            final List<Rectangle> selectedRegions)
    {
        final int firstCopyRowIndex = selection.lastRowIndex() + 1;
        if (selection.wholeRowsSelected())
        {
            context.selectRows(firstCopyRowIndex, selection.rowIndexes().size());
        }
        else
        {
            final List<Rectangle> copiedRegions = new ArrayList<>();
            for (final Rectangle region : selectedRegions)
            {
                final int positionAmongSelectedRows = selection.rowIndexes().indexOf(region.y);
                final int copyRowIndex = firstCopyRowIndex + positionAmongSelectedRows;
                copiedRegions.add(new Rectangle(region.x, copyRowIndex, region.width, region.height));
            }
            context.selectRegions(copiedRegions);
        }
    }

    @Override
    protected boolean isEnabledFor(final GridSelection selection)
    {
        return !selection.rowIndexes().isEmpty();
    }
}
