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
package org.dbunit.eclipse.dataset.core.edit;

/**
 * The places that a block of adjacent columns of a table can move to. A target is the index, in the order of
 * the columns before the move, of the column that the block goes before; the column count puts the block last.
 * The block can go before any target from {@code firstTarget} to {@code lastTarget}, both included. A target
 * from the block's first column to just after its last one leaves the block where it is.
 *
 * @param firstTarget The smallest allowed target, or -1 when the block cannot move.
 * @param lastTarget The largest allowed target, or -1 when the block cannot move.
 * @param refusal Why the block cannot go to a target outside the allowed ones, as a message for the user.
 * @since 1.1.0
 */
public record ColumnMoveTargets(int firstTarget, int lastTarget, String refusal)
{
    private static final int NO_TARGET = -1;

    /**
     * Returns targets that refuse every move of the block.
     *
     * @param refusal Why the block cannot move, as a message for the user.
     * @return Targets that allow no target.
     */
    public static ColumnMoveTargets none(final String refusal)
    {
        return new ColumnMoveTargets(NO_TARGET, NO_TARGET, refusal);
    }

    /**
     * Returns whether the block may go before a target.
     *
     * @param target The index of the column that the block would go before, or the column count.
     * @return True when the target is one of the allowed ones.
     */
    public boolean allows(final int target)
    {
        return firstTarget >= 0 && firstTarget <= target && target <= lastTarget;
    }

    /**
     * Returns whether a move of a block to before a target changes the place of the block.
     *
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @param target The index of the column that the block would go before, or the column count of the table.
     * @return False when the target is the block's first column, one inside the block, or the one just after
     *         it.
     */
    public static boolean movesBlock(final int firstColumnIndex, final int columnCount, final int target)
    {
        return target < firstColumnIndex || target > firstColumnIndex + columnCount;
    }

    /**
     * Returns the index that the block's first column has after a move that changes the place of the block.
     *
     * @param firstColumnIndex The index of the block's first column before the move.
     * @param columnCount The number of columns in the block.
     * @param target The index of the column that the block goes before, or the column count of the table.
     * @return The index of the block's first column in the new order.
     */
    public static int newFirstColumnIndex(final int firstColumnIndex, final int columnCount, final int target)
    {
        return target < firstColumnIndex ? target : target - columnCount;
    }
}
