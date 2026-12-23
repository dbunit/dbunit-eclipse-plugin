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

import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Rectangle;

/**
 * The gaps between the showing tabs of a tab folder that a dragged tab can be dropped into. Gap i is the
 * place before the tab at folder index i; the gap after the last showing tab has the index after it. It
 * works them out from the bounds of the tabs when it is created, so it describes one moment of the folder.
 *
 * @since 1.1.0
 */
final class TabDropGaps
{
    /**
     * The index that stands for no gap.
     */
    static final int NO_GAP = -1;

    private static final int MARKER_WIDTH = 2;

    private final int firstShowingIndex;

    private final List<Rectangle> showingBounds;

    /**
     * Creates the gaps between adjacent tabs.
     *
     * @param firstShowingIndex The folder index of the first tab that shows.
     * @param showingBounds The bounds of the tabs that show, from the first one on.
     */
    TabDropGaps(final int firstShowingIndex, final List<Rectangle> showingBounds)
    {
        this.firstShowingIndex = firstShowingIndex;
        this.showingBounds = List.copyOf(showingBounds);
    }

    /**
     * Creates the gaps between the movable tabs that show now. A folder that is too narrow for all of its
     * tabs shows a range of adjacent ones.
     *
     * @param tabFolder The tab folder.
     * @param movableTabCount The number of tabs that can move, which are the first ones of the folder. The
     *                        last gap is the one after them.
     * @return The gaps.
     */
    static TabDropGaps of(final CTabFolder tabFolder, final int movableTabCount)
    {
        int firstShowingIndex = 0;
        final List<Rectangle> showingBounds = new ArrayList<>();
        final int tabCount = Math.min(movableTabCount, tabFolder.getItemCount());
        for (int index = 0; index < tabCount; index++)
        {
            final CTabItem item = tabFolder.getItem(index);
            if (item.isShowing())
            {
                if (showingBounds.isEmpty())
                {
                    firstShowingIndex = index;
                }
                showingBounds.add(item.getBounds());
            }
        }
        return new TabDropGaps(firstShowingIndex, showingBounds);
    }

    /**
     * Returns the gap nearest to a point: the one before the first tab whose horizontal middle is right of
     * the point, or the one after the last tab.
     *
     * @param x The x coordinate of the point in the folder.
     * @param y The y coordinate of the point in the folder.
     * @return The index of the gap, or {@link #NO_GAP} when no tab shows, or when the point is more than the
     *         height of a tab above or below the tabs.
     */
    int gapAt(final int x, final int y)
    {
        if (!isNearTheTabs(y))
        {
            return NO_GAP;
        }
        int gapIndex = firstShowingIndex;
        for (final Rectangle tab : showingBounds)
        {
            if (x < tab.x + tab.width / 2)
            {
                break;
            }
            gapIndex++;
        }
        return gapIndex;
    }

    private boolean isNearTheTabs(final int y)
    {
        if (showingBounds.isEmpty())
        {
            return false;
        }
        final Rectangle tab = showingBounds.get(0);
        return y >= tab.y - tab.height && y < tab.y + 2 * tab.height;
    }

    /**
     * Returns the bounds of the marker that shows a gap.
     *
     * @param gapIndex The index of a gap that {@link #gapAt} returned.
     * @return A narrow upright bar in the middle of the gap, as high as the tabs.
     */
    Rectangle markerBounds(final int gapIndex)
    {
        final int position = gapIndex - firstShowingIndex;
        final boolean isAfterTheLastTab = position == showingBounds.size();
        final Rectangle tab = showingBounds.get(isAfterTheLastTab ? position - 1 : position);
        final int x = isAfterTheLastTab ? tab.x + tab.width : tab.x;
        return new Rectangle(x - MARKER_WIDTH / 2, tab.y, MARKER_WIDTH, tab.height);
    }

    /**
     * Returns whether dropping a tab into a gap would move the tab.
     *
     * @param fromIndex The folder index of the tab, or -1 when the folder does not have it.
     * @param gapIndex The index of the gap, or {@link #NO_GAP}.
     * @return False when there is no tab or no gap, and when the gap is on either side of the tab.
     */
    static boolean movesTab(final int fromIndex, final int gapIndex)
    {
        final boolean hasTabAndGap = fromIndex >= 0 && gapIndex != NO_GAP;
        return hasTabAndGap && gapIndex != fromIndex && gapIndex != fromIndex + 1;
    }
}
