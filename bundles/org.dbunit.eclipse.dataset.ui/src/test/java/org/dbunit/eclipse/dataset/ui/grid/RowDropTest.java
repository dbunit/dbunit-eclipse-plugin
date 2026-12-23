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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests {@link RowDrop}: how far a drop on each gap moves the block of rows.
 */
class RowDropTest
{
    @Test
    void testDelta_whenTheGapIsAboveTheBlock_isNegative()
    {
        assertThat(outcomeOf(new RowDrop(2, 2, 0))).as("Rows 2 and 3 go before row 0.")
                .containsExactly(-2, 0, true);
        assertThat(outcomeOf(new RowDrop(2, 2, 1))).as("Rows 2 and 3 go before row 1.")
                .containsExactly(-1, 1, true);
    }

    @Test
    void testDelta_whenTheGapIsBelowTheBlock_isPositive()
    {
        assertThat(outcomeOf(new RowDrop(0, 2, 3))).as("Rows 0 and 1 pass row 2.")
                .containsExactly(1, 1, true);
        assertThat(outcomeOf(new RowDrop(0, 2, 5))).as("Rows 0 and 1 go after row 4, the last one.")
                .containsExactly(3, 3, true);
    }

    @Test
    void testDelta_whenTheGapIsInsideTheBlockOrTouchesIt_isZero()
    {
        for (final int gapIndex : new int[] { 2, 3, 4 })
        {
            assertThat(outcomeOf(new RowDrop(2, 2, gapIndex))).as("Gap " + gapIndex + " moves nothing.")
                    .containsExactly(0, 2, false);
        }
    }

    /**
     * Returns the distance of a drop, the new index of the block's first row, and whether the block moves.
     */
    private static List<Object> outcomeOf(final RowDrop drop)
    {
        return List.of(drop.delta(), drop.newFirstRowIndex(), drop.movesRows());
    }
}
