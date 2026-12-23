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

/**
 * Where a dragged block of rows would land: the block, and the gap between rows that it is dropped on.
 *
 * @param firstRowIndex The index of the block's first row.
 * @param rowCount The number of rows in the block.
 * @param gapIndex The gap that the block is dropped on: the index of the row that it goes before, or the
 *                 table's row count to go after the last row.
 * @since 1.1.0
 */
record RowDrop(int firstRowIndex, int rowCount, int gapIndex)
{
    /**
     * Returns the number of positions that the drop moves the block by, as
     * {@link org.dbunit.eclipse.dataset.core.edit.DatasetDocument#moveRows} takes it.
     *
     * @return A negative number to move the block up, a positive one to move it down, and 0 when the gap is
     *         inside the block or touches it.
     */
    int delta()
    {
        // At most one of the two distances is not 0.
        final int distanceUp = Math.min(0, gapIndex - firstRowIndex);
        final int distanceDown = Math.max(0, gapIndex - firstRowIndex - rowCount);
        return distanceUp + distanceDown;
    }

    /**
     * Returns the index that the block's first row has after the drop.
     *
     * @return The new index of the block's first row.
     */
    int newFirstRowIndex()
    {
        return firstRowIndex + delta();
    }

    /**
     * Returns whether the drop changes the place of the block.
     *
     * @return False when the gap is inside the block or touches it.
     */
    boolean movesRows()
    {
        return delta() != 0;
    }
}
