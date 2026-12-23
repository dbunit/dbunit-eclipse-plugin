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
package org.dbunit.eclipse.dataset.ui.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.eclipse.swt.graphics.Rectangle;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link TabDropGaps}: which gap between tabs is nearest to a point, where its marker is, and which
 * gaps leave a tab where it is.
 */
class TabDropGapsTest
{
    private static final int TOP = 20;

    private static final int HEIGHT = 25;

    private static final int IN_THE_TABS = 30;

    /**
     * Three tabs: from 0 to 40, from 40 to 100, and from 100 to 120.
     */
    private static final List<Rectangle> BOUNDS = List.of(new Rectangle(0, TOP, 40, HEIGHT),
            new Rectangle(40, TOP, 60, HEIGHT), new Rectangle(100, TOP, 20, HEIGHT));

    private final TabDropGaps gaps = new TabDropGaps(0, BOUNDS);

    @Test
    void testGapAt_whenLeftOfTheMiddleOfTheFirstTab_returnsTheFirstGap()
    {
        assertThat(gaps.gapAt(19, IN_THE_TABS)).as("The first tab's middle is at 20.").isZero();
    }

    @Test
    void testGapAt_whenBetweenTheMiddlesOfTwoTabs_returnsTheGapBetweenThem()
    {
        assertThat(List.of(gaps.gapAt(20, IN_THE_TABS), gaps.gapAt(69, IN_THE_TABS)))
                .as("The middles of the first two tabs are at 20 and 70.").containsExactly(1, 1);
        assertThat(gaps.gapAt(70, IN_THE_TABS)).as("The second tab's middle starts the next gap.")
                .isEqualTo(2);
    }

    @Test
    void testGapAt_whenRightOfTheLastTab_returnsTheGapAfterIt()
    {
        assertThat(gaps.gapAt(500, IN_THE_TABS)).as("The empty space belongs to the last gap.").isEqualTo(3);
    }

    @Test
    void testGapAt_whenTheFirstShowingTabIsNotTheFirstTab_returnsFolderIndexes()
    {
        final TabDropGaps scrolledGaps = new TabDropGaps(4, BOUNDS);

        assertThat(List.of(scrolledGaps.gapAt(0, IN_THE_TABS), scrolledGaps.gapAt(500, IN_THE_TABS)))
                .as("The folder hides four tabs before the first one that shows.").containsExactly(4, 7);
    }

    @Test
    void testGapAt_whenOutsideTheBand_returnsMinusOne()
    {
        assertThat(List.of(gaps.gapAt(50, TOP - HEIGHT), gaps.gapAt(50, TOP + 2 * HEIGHT - 1)))
                .as("The band reaches one tab height above and below the tabs.").containsExactly(1, 1);
        assertThat(List.of(gaps.gapAt(50, TOP - HEIGHT - 1), gaps.gapAt(50, TOP + 2 * HEIGHT)))
                .as("These points are just outside the band.").containsExactly(-1, -1);
    }

    @Test
    void testGapAt_whenNoTabShows_returnsMinusOne()
    {
        assertThat(new TabDropGaps(0, List.of()).gapAt(0, IN_THE_TABS)).as("There is no gap without tabs.")
                .isEqualTo(-1);
    }

    @Test
    void testMarkerBounds_whenTheGapIsBeforeATab_isAtItsLeftEdge()
    {
        assertThat(gaps.markerBounds(1)).as("The marker is centered on the edge between two tabs.")
                .isEqualTo(new Rectangle(39, TOP, 2, HEIGHT));
        assertThat(new TabDropGaps(4, BOUNDS).markerBounds(5)).as("The gap has the index of the folder.")
                .isEqualTo(new Rectangle(39, TOP, 2, HEIGHT));
    }

    @Test
    void testMarkerBounds_whenTheGapIsAfterTheLastTab_isAtItsRightEdge()
    {
        assertThat(gaps.markerBounds(3)).as("The last tab ends at 120.")
                .isEqualTo(new Rectangle(119, TOP, 2, HEIGHT));
    }

    @Test
    void testMovesTab_whenTheGapIsOnEitherSideOfTheTab_returnsFalse()
    {
        assertThat(List.of(TabDropGaps.movesTab(1, 1), TabDropGaps.movesTab(1, 2)))
                .as("The tab is between these gaps already.").containsExactly(false, false);
        assertThat(List.of(TabDropGaps.movesTab(1, 0), TabDropGaps.movesTab(1, 3)))
                .as("These gaps are behind other tabs.").containsExactly(true, true);
    }

    @Test
    void testMovesTab_whenThereIsNoTabOrNoGap_returnsFalse()
    {
        assertThat(List.of(TabDropGaps.movesTab(-1, 2), TabDropGaps.movesTab(1, TabDropGaps.NO_GAP)))
                .as("A move needs both.").containsExactly(false, false);
    }
}
