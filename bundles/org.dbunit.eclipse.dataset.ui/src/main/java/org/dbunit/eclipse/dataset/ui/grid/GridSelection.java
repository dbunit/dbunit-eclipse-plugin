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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.nebula.widgets.nattable.coordinate.PositionCoordinate;
import org.eclipse.nebula.widgets.nattable.coordinate.Range;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer;

/**
 * A snapshot of a grid's selection, computed once per selection or model change and shared by every
 * {@code GridAction} so none of them has to call {@code SelectionLayer.getSelectedCellPositions()}, whose
 * cost grows with the number of selected cells.
 *
 * @param tableKey The key of the table the selection belongs to, or null when there is no active grid.
 * @param rowCount The table's current row count.
 * @param columnCount The table's current column count.
 * @param anchorColumnIndex The selection anchor's column index, or {@code SelectionLayer.NO_SELECTION}.
 * @param anchorRowIndex The selection anchor's row index, or {@code SelectionLayer.NO_SELECTION}.
 * @param rowIndexes The selected row indexes, sorted ascending.
 * @param columnIndexes The selected column indexes, sorted ascending.
 * @param wholeRowsSelected True when every selected row is selected in full, and at least one row is
 *                          selected.
 * @since 1.0.0
 */
public record GridSelection(String tableKey, int rowCount, int columnCount, int anchorColumnIndex,
        int anchorRowIndex, List<Integer> rowIndexes, List<Integer> columnIndexes, boolean wholeRowsSelected)
{
    /**
     * The selection of a page with no active grid: no table, no anchor, no selected rows or columns.
     */
    public static final GridSelection NONE = new GridSelection(null, 0, 0, SelectionLayer.NO_SELECTION,
            SelectionLayer.NO_SELECTION, List.of(), List.of(), false);

    /**
     * Creates a snapshot with its own unmodifiable copies of the selected row and column indexes, so that
     * neither the caller that computed them nor a caller of the accessors can change the snapshot.
     */
    public GridSelection
    {
        rowIndexes = List.copyOf(rowIndexes);
        columnIndexes = List.copyOf(columnIndexes);
    }

    /**
     * Computes a selection snapshot from a grid's current selection.
     *
     * @param tableKey The key of the table the grid displays.
     * @param rowCount The table's current row count.
     * @param columnCount The table's current column count.
     * @param selectionLayer The layer to read the selection from.
     * @return The computed snapshot.
     */
    public static GridSelection compute(final String tableKey, final int rowCount, final int columnCount,
            final SelectionLayer selectionLayer)
    {
        final PositionCoordinate anchor = selectionLayer.getSelectionAnchor();
        final List<Integer> rowIndexes = new ArrayList<>();
        for (final Range range : selectionLayer.getSelectedRowPositions())
        {
            for (int rowIndex = range.start; rowIndex < range.end; rowIndex++)
            {
                rowIndexes.add(rowIndex);
            }
        }
        Collections.sort(rowIndexes);
        final List<Integer> columnIndexes = new ArrayList<>();
        for (final int columnIndex : selectionLayer.getSelectedColumnPositions())
        {
            columnIndexes.add(columnIndex);
        }
        Collections.sort(columnIndexes);
        boolean wholeRowsSelected = !rowIndexes.isEmpty();
        for (final int rowIndex : rowIndexes)
        {
            if (!selectionLayer.isRowPositionFullySelected(rowIndex))
            {
                wholeRowsSelected = false;
                break;
            }
        }
        return new GridSelection(tableKey, rowCount, columnCount, anchor.columnPosition, anchor.rowPosition,
                rowIndexes, columnIndexes, wholeRowsSelected);
    }

    /**
     * Returns the lowest selected row index.
     *
     * @return The lowest selected row index, or -1 when no row is selected.
     */
    public int firstRowIndex()
    {
        return boundStart(rowIndexes);
    }

    /**
     * Returns the highest selected row index.
     *
     * @return The highest selected row index, or -1 when no row is selected.
     */
    public int lastRowIndex()
    {
        return boundEnd(rowIndexes);
    }

    /**
     * Returns the lowest selected column index.
     *
     * @return The lowest selected column index, or -1 when no column is selected.
     */
    public int firstColumnIndex()
    {
        return boundStart(columnIndexes);
    }

    /**
     * Returns the highest selected column index.
     *
     * @return The highest selected column index, or -1 when no column is selected.
     */
    public int lastColumnIndex()
    {
        return boundEnd(columnIndexes);
    }

    /**
     * Returns whether the selected rows form one contiguous block, with no gaps.
     *
     * @return True when at least one row is selected and the selected row indexes have no gaps.
     */
    public boolean isContiguousRowSelection()
    {
        return !rowIndexes.isEmpty() && lastRowIndex() - firstRowIndex() + 1 == rowIndexes.size();
    }

    /**
     * Returns whether the selection is one block of adjacent rows, each selected in full, that includes a
     * row and leaves another row of the table to move past, which is what a drag of that row's number moves.
     *
     * @param rowIndex The index of the row.
     * @return True when whole rows are selected, but not all of the table, they have no gaps, and the row is
     *         one of them.
     * @since 1.1.0
     */
    public boolean isMovableRowBlockIncluding(final int rowIndex)
    {
        return wholeRowsSelected && rowIndexes.size() < rowCount && isContiguousRowSelection()
                && rowIndexes.contains(rowIndex);
    }

    /**
     * Returns whether the selected columns form one contiguous block, with no gaps.
     *
     * @return True when at least one column is selected and the selected column indexes have no gaps.
     * @since 1.1.0
     */
    public boolean isContiguousColumnSelection()
    {
        return !columnIndexes.isEmpty() && columnSpan() == columnIndexes.size();
    }

    /**
     * Returns whether more than one cell is selected. A selected row holds a selected cell, and so does a
     * selected column, so this is so exactly when the selection spans several rows or several columns, which
     * the snapshot knows without a list of the selected cells.
     *
     * @return True when at least two cells are selected.
     */
    public boolean hasMultipleCells()
    {
        return rowIndexes.size() > 1 || columnIndexes.size() > 1;
    }

    /**
     * Returns the number of columns from the first selected column to the last.
     *
     * @return The width of the selection's bounding rectangle, or 0 when no column is selected.
     */
    public int columnSpan()
    {
        return columnIndexes.isEmpty() ? 0 : lastColumnIndex() - firstColumnIndex() + 1;
    }

    private static int boundStart(final List<Integer> indexes)
    {
        return indexes.isEmpty() ? -1 : indexes.get(0);
    }

    private static int boundEnd(final List<Integer> indexes)
    {
        return indexes.isEmpty() ? -1 : indexes.get(indexes.size() - 1);
    }
}
