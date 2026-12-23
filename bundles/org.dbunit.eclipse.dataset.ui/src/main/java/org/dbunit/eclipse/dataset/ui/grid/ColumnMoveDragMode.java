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

import java.util.Arrays;

import org.dbunit.eclipse.dataset.core.edit.ColumnMoveTargets;
import org.dbunit.eclipse.dataset.core.edit.DatasetDocument;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetModel;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.layer.ILayer;
import org.eclipse.nebula.widgets.nattable.layer.LayerUtil;
import org.eclipse.nebula.widgets.nattable.reorder.action.ColumnReorderDragMode;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer.MoveDirectionEnum;
import org.eclipse.nebula.widgets.nattable.ui.util.CellEdgeEnum;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;

/**
 * Moves the column whose header the user drags, or the block of adjacent selected columns that it belongs
 * to. It takes the scrolling at the grid's edges and the line at the drop position from NatTable's own
 * reorder, but it changes the document at the drop, not the order in which a layer shows the columns. The
 * line shows only where a drop moves the columns; elsewhere the status line says why they cannot go there.
 *
 * @since 1.1.0
 */
final class ColumnMoveDragMode extends ColumnReorderDragMode
{
    private static final int NO_COLUMN = -1;

    /**
     * The grid position of the first visible column; the row header is at position 0.
     */
    private static final int FIRST_COLUMN_POSITION = 1;

    private final DatasetGrid grid;

    private final DragGesture gesture = new DragGesture();

    /**
     * Cancels the drag when the grid goes away, because no release follows that would end the scrolling.
     */
    private final Listener disposeListener = event -> cancel();

    private int pointerX;

    /**
     * The columns that the current drag moves, or null when it moves none.
     */
    private DraggedColumns draggedColumns;

    /**
     * The refusal that the status line shows for the current drag, or null when it shows none.
     */
    private String shownRefusal;

    ColumnMoveDragMode(final DatasetGrid grid)
    {
        super();
        this.grid = grid;
    }

    /**
     * Starts a drag without changing the selection, which the method of the base class clears.
     */
    @Override
    public void mouseDown(final NatTable natTable, final MouseEvent event)
    {
        this.natTable = grid.getNatTable();
        initialEvent = event;
        currentEvent = event;
        gesture.begin(event);
        pointerX = event.x;
        draggedColumns = null;
        natTable.addOverlayPainter(targetOverlayPainter);
        natTable.addListener(SWT.Dispose, disposeListener);
        if (context().isEditable())
        {
            startDrag();
        }
    }

    private void startDrag()
    {
        final DatasetDocument document = context().getDatasetDocument();
        // The positions and the indexes below must come from the current text.
        document.refresh();
        dragFromGridColumnPosition = getDragFromGridColumnPosition();
        final int pressedColumn = columnIndexAt(dragFromGridColumnPosition);
        if (pressedColumn >= 0)
        {
            draggedColumns = columnsToDrag(document, pressedColumn);
        }
    }

    private DraggedColumns columnsToDrag(final DatasetDocument document, final int pressedColumn)
    {
        final int[] selected = grid.getSelectionLayer().getFullySelectedColumnPositions().clone();
        Arrays.sort(selected);
        final boolean dragsTheSelection = isBlockToDrag(selected, pressedColumn);
        final int firstColumn = dragsTheSelection ? selected[0] : pressedColumn;
        final int columnCount = dragsTheSelection ? selected.length : 1;
        final ColumnMoveTargets targets = targetsOf(document, firstColumn, columnCount);
        return new DraggedColumns(firstColumn, columnCount, targets, document.getModel());
    }

    /**
     * Returns whether a drag of the pressed column takes all fully selected columns: they must be adjacent,
     * and some other column must be there for them to move past.
     */
    private boolean isBlockToDrag(final int[] sortedColumns, final int pressedColumn)
    {
        if (Arrays.binarySearch(sortedColumns, pressedColumn) < 0)
        {
            return false;
        }
        final int span = sortedColumns[sortedColumns.length - 1] - sortedColumns[0] + 1;
        return span == sortedColumns.length && span < grid.getBodyDataProvider().getColumnCount();
    }

    private ColumnMoveTargets targetsOf(final DatasetDocument document, final int firstColumn,
            final int columnCount)
    {
        try
        {
            return document.columnMoveTargets(tableKey(), firstColumn, columnCount);
        }
        catch (final DatasetEditException e)
        {
            return ColumnMoveTargets.none(e.getMessage());
        }
    }

    @Override
    public void mouseMove(final NatTable natTable, final MouseEvent event)
    {
        gesture.moveTo(event);
        pointerX = event.x;
        super.mouseMove(natTable, event);
        // The base class paints the line for this event, and paints none beside the columns.
        currentEvent = eventAtTheColumns(event);
    }

    private MouseEvent eventAtTheColumns(final MouseEvent event)
    {
        final Event eventAtTheColumns = new Event();
        eventAtTheColumns.widget = event.widget;
        eventAtTheColumns.x = nearestColumnX(event.x);
        eventAtTheColumns.y = event.y;
        return new MouseEvent(eventAtTheColumns);
    }

    /**
     * Returns the x coordinate that is nearest to a given one and at a visible column, so that a drop beside
     * the columns, such as in the empty space behind the last one, goes to the nearest column.
     */
    private int nearestColumnX(final int x)
    {
        final int firstX = natTable.getColumnWidthByPosition(0);
        final int lastX = Math.min(natTable.getClientArea().width, natTable.getWidth()) - 1;
        return Math.max(firstX, Math.min(x, lastX));
    }

    /**
     * Shows or hides the refusal after a move of the pointer, and after each step of the scrolling at an
     * edge, when the columns move under the pointer. It uses the position of the pointer, because the given
     * one is another point near an edge.
     */
    @Override
    protected void performDragAction(final NatTable natTable, final int x, final int y,
            final MoveDirectionEnum horizontal, final MoveDirectionEnum vertical)
    {
        if (isRefused(targetIndexAt(pointerX)))
        {
            showRefusal();
        }
        else
        {
            hideRefusal();
        }
    }

    private void showRefusal()
    {
        if (shownRefusal == null)
        {
            shownRefusal = draggedColumns.targets().refusal();
            context().setStatusMessage(shownRefusal);
        }
    }

    private void hideRefusal()
    {
        if (shownRefusal != null)
        {
            shownRefusal = null;
            context().setStatusMessage(null);
        }
    }

    @Override
    public void mouseUp(final NatTable natTable, final MouseEvent event)
    {
        hideRefusal();
        natTable.removeListener(SWT.Dispose, disposeListener);
        // The base class compares the press with this event, which is the press itself after Escape.
        currentEvent = event;
        super.mouseUp(natTable, event);
        if (gesture.isDrop(event))
        {
            drop(targetIndexAt(event.x));
        }
        draggedColumns = null;
    }

    private void cancel()
    {
        mouseUp(grid.getNatTable(), gesture.press());
    }

    private void drop(final int target)
    {
        if (isRefused(target))
        {
            context().setStatusErrorMessage(draggedColumns.targets().refusal());
        }
        else if (isMove(target))
        {
            moveColumns(draggedColumns, target);
        }
    }

    /**
     * Moves the columns, unless the dataset changed after the drag started, as the indexes of the drag may
     * be those of other columns by then.
     */
    private void moveColumns(final DraggedColumns columns, final int target)
    {
        final DatasetDocument document = context().getDatasetDocument();
        document.refresh();
        if (!document.getModel().equals(columns.model()))
        {
            context().setStatusErrorMessage(Messages.ColumnMoveDragMode_datasetChanged);
            return;
        }
        final boolean moved = context().executeEdit(() -> document.moveColumns(tableKey(),
                columns.firstColumnIndex(), columns.columnCount(), target));
        if (moved)
        {
            grid.selectColumns(columns.newFirstColumnIndex(target), columns.columnCount());
        }
    }

    @Override
    protected void fireMoveStartCommand(final NatTable natTable, final int dragFromGridColumnPosition)
    {
        // The drop moves the columns as one edit of the document, so nothing starts here.
    }

    @Override
    protected void fireMoveEndCommand(final NatTable natTable, final int dragToGridColumnPosition)
    {
        // mouseUp moves the columns once the base class no longer uses the widget: the edit can reload the
        // file, and the grid is gone when the reloaded file does not have the table.
    }

    @Override
    protected boolean isValidTargetColumnPosition(final ILayer natLayer, final int dragFromGridColumnPosition,
            final int dragToGridColumnPosition)
    {
        return isMove(targetIndexOf(dragToGridColumnPosition));
    }

    private boolean isMove(final int target)
    {
        return draggedColumns != null && draggedColumns.isMovedBy(target)
                && draggedColumns.targets().allows(target);
    }

    private boolean isRefused(final int target)
    {
        return draggedColumns != null && draggedColumns.isMovedBy(target)
                && !draggedColumns.targets().allows(target);
    }

    /**
     * Returns the half of the header at a point. The middle pixel of a header with an odd width, which is in
     * neither half for the base class, counts as the right half, so that a drop there moves the columns too.
     */
    @Override
    protected CellEdgeEnum getMoveDirection(final int x)
    {
        final CellEdgeEnum edge = super.getMoveDirection(x);
        return edge == CellEdgeEnum.NONE ? CellEdgeEnum.RIGHT : edge;
    }

    /**
     * Returns the index of the column that a drop at a point goes before, or the column count after the last
     * column. A point beside the columns counts as the nearest point at a column. The index is -1 when the
     * grid has no column.
     */
    private int targetIndexAt(final int x)
    {
        final int columnX = nearestColumnX(x);
        final CellEdgeEnum edge = getMoveDirection(columnX);
        final int gridColumnPosition = natTable.getColumnPositionByX(columnX);
        return targetIndexOf(getDragToGridColumnPosition(edge, gridColumnPosition));
    }

    /**
     * Returns the index of the column at the grid position that a drop goes before. The position after the
     * last visible column has no column, so the index comes from the column to the left, except at the first
     * visible one, where that is the row header.
     */
    private int targetIndexOf(final int dragToGridColumnPosition)
    {
        if (dragToGridColumnPosition <= FIRST_COLUMN_POSITION)
        {
            return columnIndexAt(dragToGridColumnPosition);
        }
        final int leftColumn = columnIndexAt(dragToGridColumnPosition - 1);
        return leftColumn < 0 ? NO_COLUMN : leftColumn + 1;
    }

    /**
     * Returns the index of the column at a grid position, or -1 when there is none. NatTable gives the row
     * header the index 0, so this method does not ask it for that position.
     */
    private int columnIndexAt(final int gridColumnPosition)
    {
        if (gridColumnPosition < FIRST_COLUMN_POSITION)
        {
            return NO_COLUMN;
        }
        return LayerUtil.convertColumnPosition(natTable, gridColumnPosition, grid.getSelectionLayer());
    }

    private DatasetGridContext context()
    {
        return grid.getBodyDataProvider().getContext();
    }

    private String tableKey()
    {
        return grid.getBodyDataProvider().getTableKey();
    }

    /**
     * The block of columns that a drag moves.
     *
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @param targets The places that the block can go to.
     * @param model The dataset that the indexes are for.
     */
    private record DraggedColumns(int firstColumnIndex, int columnCount, ColumnMoveTargets targets,
            DatasetModel model)
    {
        private boolean isMovedBy(final int target)
        {
            return target >= 0 && ColumnMoveTargets.movesBlock(firstColumnIndex, columnCount, target);
        }

        private int newFirstColumnIndex(final int target)
        {
            return ColumnMoveTargets.newFirstColumnIndex(firstColumnIndex, columnCount, target);
        }
    }
}
