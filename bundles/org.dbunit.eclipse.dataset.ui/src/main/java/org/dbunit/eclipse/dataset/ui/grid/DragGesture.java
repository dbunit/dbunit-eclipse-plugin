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

import org.eclipse.nebula.widgets.nattable.ui.util.MouseEventHelper;
import org.eclipse.swt.events.MouseEvent;

/**
 * Tells whether the release of the mouse button drops what the user drags, is a click, or cancels the drag.
 * The place of the release alone does not tell it, because the grid can scroll during the drag: another row
 * or column is then at the place where the drag started.
 *
 * @since 1.1.0
 */
final class DragGesture
{
    private static final int LEFT_BUTTON = 1;

    private MouseEvent press;

    private boolean leftThePress;

    /**
     * Starts over with a new press.
     *
     * @param event The event of the press.
     */
    void begin(final MouseEvent event)
    {
        press = event;
        leftThePress = false;
    }

    /**
     * Returns the event of the press, which cancels the drag when it takes the place of the release.
     *
     * @return The event of the press.
     */
    MouseEvent press()
    {
        return press;
    }

    /**
     * Follows the pointer.
     *
     * @param event The event of the pointer's new place.
     */
    void moveTo(final MouseEvent event)
    {
        leftThePress |= !MouseEventHelper.treatAsClick(press, event);
    }

    /**
     * Returns whether a release drops what the user drags: it must release the left button, which drags, and
     * the pointer must have left the place of the press since then. NatTable ends the drag at the release of
     * any button, and the release of another one cancels it. NatTable passes the event of the press itself
     * when the user presses Escape or the grid loses the focus, which cancels the drag too.
     *
     * @param release The event of the release.
     * @return True when the release is a drop.
     */
    boolean isDrop(final MouseEvent release)
    {
        moveTo(release);
        return leftThePress && release.button == LEFT_BUTTON && !release.equals(press);
    }
}
