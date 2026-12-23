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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.eclipse.swt.graphics.Rectangle;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link ColumnOrder}: the order that it reads from a table, and where it finds blocks of cells after
 * the order changed.
 */
class ColumnOrderTest
{
    private static final ColumnOrder A_B_C_D = new ColumnOrder(List.of("A", "B", "C", "D"));

    @Test
    void testOf_whenATableHasColumns_listsTheirKeysInTheirOrder()
    {
        final ColumnOrder order = ColumnOrder.of(GridActionFixture
                .create("<dataset><T B=\"1\"/><T a=\"2\" B=\"3\"/></dataset>").requireTable("T"));

        assertThat(order).as("The keys do not depend on the letter case of the names.")
                .isEqualTo(new ColumnOrder(List.of("B", "A")));
    }

    @Test
    void testRegionsIn_whenTheOrderIsTheSame_returnsTheSameBlocks()
    {
        final List<Rectangle> regions = List.of(new Rectangle(0, 1, 3, 2), new Rectangle(3, 0, 1, 1));

        assertThat(A_B_C_D.regionsIn(new ColumnOrder(List.of("A", "B", "C", "D")), regions))
                .as("A block of columns must not fall apart without need.").isEqualTo(regions);
    }

    @Test
    void testRegionsIn_whenTheOrderChanged_returnsABlockForEachColumnAtItsNewIndex()
    {
        final ColumnOrder newOrder = new ColumnOrder(List.of("A", "C", "D", "B"));

        assertThat(A_B_C_D.regionsIn(newOrder, List.of(new Rectangle(1, 4, 2, 3))))
                .as("D is between B and C now, and must stay out of the blocks.")
                .containsExactly(new Rectangle(3, 4, 1, 3), new Rectangle(1, 4, 1, 3));
    }

    @Test
    void testRegionsIn_whenAColumnIsGone_leavesItOut()
    {
        final ColumnOrder newOrder = new ColumnOrder(List.of("A", "D", "C"));

        assertThat(A_B_C_D.regionsIn(newOrder, List.of(new Rectangle(1, 0, 3, 1))))
                .as("B has no cells anymore, and C and D must keep theirs.")
                .containsExactly(new Rectangle(2, 0, 1, 1), new Rectangle(1, 0, 1, 1));
    }
}
