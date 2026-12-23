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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests {@link ColumnMoveTargets}: which targets it allows, which ones change the place of a block, and where
 * the block starts after a move.
 */
class ColumnMoveTargetsTest
{
    private static final String REFUSAL = "Not there.";

    @Test
    void testAllows_whenTheTargetIsInsideTheRange_returnsTrue()
    {
        final ColumnMoveTargets targets = new ColumnMoveTargets(1, 4, REFUSAL);

        assertThat(List.of(1, 2, 4)).as("The targets from the first to the last, both included, are allowed.")
                .allMatch(targets::allows);
    }

    @Test
    void testAllows_whenTheTargetIsOutsideTheRange_returnsFalse()
    {
        final ColumnMoveTargets targets = new ColumnMoveTargets(1, 4, REFUSAL);

        assertThat(List.of(-1, 0, 5)).as("No target before the first or after the last is allowed.")
                .noneMatch(targets::allows);
    }

    @Test
    void testAllows_ofNone_refusesEveryTarget()
    {
        final ColumnMoveTargets targets = ColumnMoveTargets.none(REFUSAL);

        assertThat(List.of(-1, 0, 1)).as("A block that cannot move has no target.")
                .noneMatch(targets::allows);
        assertThat(targets.refusal()).as("The refusal must be the given one.").isEqualTo(REFUSAL);
    }

    @Test
    void testMovesBlock_whenTheTargetIsTheBlocksOwnPlace_returnsFalse()
    {
        assertThat(List.of(2, 3, 4)).as("A target from the block's start to just after it moves nothing.")
                .noneMatch(target -> ColumnMoveTargets.movesBlock(2, 2, target));
    }

    @Test
    void testMovesBlock_whenTheTargetIsBeforeOrAfterTheBlock_returnsTrue()
    {
        assertThat(List.of(0, 1, 5, 6)).as("Any other target moves the block.")
                .allMatch(target -> ColumnMoveTargets.movesBlock(2, 2, target));
    }

    @Test
    void testNewFirstColumnIndex_whenMovingLeftAndRight_returnsTheBlocksNewStart()
    {
        assertThat(ColumnMoveTargets.newFirstColumnIndex(2, 2, 0))
                .as("A block that moves left starts at the target.").isEqualTo(0);
        assertThat(ColumnMoveTargets.newFirstColumnIndex(2, 2, 6))
                .as("A block that moves right starts its own size before the target.").isEqualTo(4);
    }
}
