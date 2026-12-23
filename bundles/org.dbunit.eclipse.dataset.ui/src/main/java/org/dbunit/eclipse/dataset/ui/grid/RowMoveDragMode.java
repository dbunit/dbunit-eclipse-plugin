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
package org.dbunit.eclipse.dataset.ui.grid;

import org.dbunit.eclipse.dataset.core.edit.DatasetDocument;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetModel;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer.MoveDirectionEnum;
import org.eclipse.nebula.widgets.nattable.viewport.action.AutoScrollDragMode;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Listener;

/**
 * Moves the selected block of rows that the row number under the press belongs to: the press selects the
 * row unless it is in such a block; see {@link RowHeaderPressAction}. A line marks the gap between rows
 * where the block would go, and the grid scrolls when the pointer is near its upper or lower edge. The drop
 * is one edit of the document.
 *
 * @since 1.1.0
 */
final class RowMoveDragMode extends AutoScrollDragMode
{
    private final DatasetGrid grid;

    private final DragGesture gesture = new DragGesture();

    /**
     * Cancels the drag when the grid goes away, because no release follows that would end the scrolling.
     */
    private final Listener disposeListener = event -> cancel();

    private final RowDropIndicator indicator = new RowDropIndicator(this::linePosition);

    private int pointerY;

    /**
     * The rows that the current drag moves, or null when it moves none.
     */
    private DraggedRows draggedRows;

    /**
     * Where a release would drop the rows, or null until the pointer moves after the start of the drag.
     */
    private RowDrop drop;

    private int linePosition = RowDropIndicator.NO_LINE;

    RowMoveDragMode(final DatasetGrid grid)
    {
        super(false, true);
        this.grid = grid;
    }

    private int linePosition()
    {
        return linePosition;
    }

    @Override
    public void mouseDown(final NatTable natTable, final MouseEvent event)
    {
        gesture.begin(event);
        natTable.addListener(SWT.Dispose, disposeListener);
        pointerY = event.y;
        forgetDrag();
        if (context().isEditable() && !context().hasActiveCellEditor())
        {
            startDrag(natTable);
        }
    }

    private void startDrag(final NatTable natTable)
    {
        final DatasetDocument document = context().getDatasetDocument();
        // The selection and the row under the press must be those of the current text.
        document.refresh();
        final GridSelection selection = grid.getSelection();
        if (selection.isMovableRowBlockIncluding(grid.rowIndexAt(pointerY)))
        {
            draggedRows = new DraggedRows(selection.tableKey(), selection.firstRowIndex(),
                    selection.rowIndexes().size(), document.getModel());
            natTable.addOverlayPainter(indicator);
            natTable.setCursor(natTable.getDisplay().getSystemCursor(SWT.CURSOR_HAND));
        }
    }

    private void forgetDrag()
    {
        draggedRows = null;
        drop = null;
        linePosition = RowDropIndicator.NO_LINE;
    }

    @Override
    public void mouseMove(final NatTable natTable, final MouseEvent event)
    {
        gesture.moveTo(event);
        pointerY = event.y;
        super.mouseMove(natTable, event);
    }

    /**
     * Updates the drop position after a move of the pointer, and after each step of the scrolling at an
     * edge, when the rows move under the pointer. It uses the position of the pointer, because the given one
     * is another point near an edge.
     */
    @Override
    protected void performDragAction(final NatTable natTable, final int x, final int y,
            final MoveDirectionEnum horizontal, final MoveDirectionEnum vertical)
    {
        if (draggedRows != null)
        {
            updateDrop(natTable);
            natTable.redraw();
        }
    }

    private void updateDrop(final NatTable natTable)
    {
        // The first row in view can start above the lower edge of the column header.
        final int bodyTop = natTable.getRowHeightByPosition(0);
        final int bodyBottom = Math.min(natTable.getClientArea().height, natTable.getHeight()) - 1;
        final int y = clamp(pointerY, bodyTop, bodyBottom);
        final int rowIndex = grid.rowIndexAt(y);
        if (rowIndex < 0)
        {
            // A change of the dataset during the drag can take the rows away.
            drop = null;
            linePosition = RowDropIndicator.NO_LINE;
            return;
        }
        final Rectangle bounds = natTable.getBoundsByPosition(0, natTable.getRowPositionByY(y));
        final boolean goesAfterTheRow = y >= bounds.y + bounds.height / 2;
        final int gapIndex = goesAfterTheRow ? rowIndex + 1 : rowIndex;
        final int gapPosition = goesAfterTheRow ? bounds.y + bounds.height : bounds.y;
        drop = new RowDrop(draggedRows.firstRowIndex(), draggedRows.rowCount(), gapIndex);
        linePosition =
                drop.movesRows() ? clamp(gapPosition, bodyTop, bodyBottom) : RowDropIndicator.NO_LINE;
    }

    private static int clamp(final int value, final int lowest, final int highest)
    {
        return Math.max(lowest, Math.min(value, highest));
    }

    @Override
    public void mouseUp(final NatTable natTable, final MouseEvent event)
    {
        super.mouseUp(natTable, event);
        natTable.removeListener(SWT.Dispose, disposeListener);
        if (draggedRows == null)
        {
            return;
        }
        natTable.removeOverlayPainter(indicator);
        natTable.setCursor(null);
        natTable.redraw();
        final DraggedRows rows = draggedRows;
        final RowDrop rowDrop = dropAt(natTable, event);
        forgetDrag();
        if (rowDrop != null && rowDrop.movesRows())
        {
            dropRows(rows, rowDrop);
        }
    }

    private void cancel()
    {
        mouseUp(grid.getNatTable(), gesture.press());
    }

    private void dropRows(final DraggedRows rows, final RowDrop rowDrop)
    {
        if (context().executeEdit(() -> moveRows(rows, rowDrop)))
        {
            grid.selectRows(rowDrop.newFirstRowIndex(), rowDrop.rowCount());
        }
    }

    /**
     * Returns where a release drops the rows, or null when it drops nothing. The release can be at another
     * place than the last move of the pointer.
     */
    private RowDrop dropAt(final NatTable natTable, final MouseEvent release)
    {
        if (!gesture.isDrop(release))
        {
            return null;
        }
        pointerY = release.y;
        updateDrop(natTable);
        return drop;
    }

    /**
     * Moves the rows, unless the dataset changed after the drag started, as the indexes of the drag may be
     * those of other rows by then. The edit checks this itself, because the validation of the editor's
     * input, which comes before it, can reload the file.
     */
    private void moveRows(final DraggedRows rows, final RowDrop rowDrop)
    {
        final DatasetDocument document = context().getDatasetDocument();
        document.refresh();
        if (!document.getModel().equals(rows.model()))
        {
            throw new DatasetEditException(Messages.RowMoveDragMode_datasetChanged);
        }
        document.moveRows(rows.tableKey(), rowDrop.firstRowIndex(), rowDrop.rowCount(), rowDrop.delta());
    }

    private DatasetGridContext context()
    {
        return grid.getBodyDataProvider().getContext();
    }

    /**
     * The block of rows that a drag moves.
     *
     * @param tableKey The key of the table.
     * @param firstRowIndex The index of the block's first row.
     * @param rowCount The number of rows in the block.
     * @param model The dataset that the indexes are for.
     */
    private record DraggedRows(String tableKey, int firstRowIndex, int rowCount, DatasetModel model)
    {
    }
}
