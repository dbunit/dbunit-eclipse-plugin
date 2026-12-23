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

import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link DragGesture} with the events of a press, a move, and a release at different distances.
 */
class DragGestureTest
{
    private static final int LEFT_BUTTON = 1;

    private static final int RIGHT_BUTTON = 3;

    private static final int START = 100;

    private static final int WITHIN_THE_CLICK_RADIUS = START + 5;

    private static final int FAR_AWAY = START + 50;

    private final DragGesture gesture = new DragGesture();

    private Shell shell;

    private MouseEvent press;

    @BeforeEach
    void pressTheButton()
    {
        shell = new Shell(Display.getDefault());
        press = mouseAt(START);
        gesture.begin(press);
    }

    @AfterEach
    void disposeShell()
    {
        shell.dispose();
    }

    private MouseEvent mouseAt(final int x)
    {
        return mouseAt(x, LEFT_BUTTON);
    }

    private MouseEvent mouseAt(final int x, final int button)
    {
        final Event event = new Event();
        event.widget = shell;
        event.button = button;
        event.x = x;
        event.y = START;
        return new MouseEvent(event);
    }

    @Test
    void testIsDrop_whenThePointerStayedAtThePress_isFalse()
    {
        gesture.moveTo(mouseAt(WITHIN_THE_CLICK_RADIUS));

        assertThat(gesture.isDrop(mouseAt(START))).as("A press that hardly moves is a click.").isFalse();
    }

    @Test
    void testIsDrop_whenReleasedAwayFromThePress_isTrue()
    {
        assertThat(gesture.isDrop(mouseAt(FAR_AWAY)))
                .as("The release counts too, when no move came before it.").isTrue();
    }

    @Test
    void testIsDrop_whenThePointerCameBackToThePress_isTrue()
    {
        gesture.moveTo(mouseAt(FAR_AWAY));

        assertThat(gesture.isDrop(mouseAt(START)))
                .as("The grid can have scrolled, so a drag back to its start is a drop.").isTrue();
    }

    @Test
    void testBegin_afterADrag_forgetsThatDrag()
    {
        gesture.moveTo(mouseAt(FAR_AWAY));

        gesture.begin(mouseAt(START));

        assertThat(gesture.isDrop(mouseAt(WITHIN_THE_CLICK_RADIUS)))
                .as("The pointer has not left the place of the new press.").isFalse();
    }

    @Test
    void testIsDrop_whenTheReleaseIsTheEventOfThePress_isFalse()
    {
        gesture.moveTo(mouseAt(FAR_AWAY));

        assertThat(gesture.isDrop(press)).as("NatTable ends a cancelled drag with the event of the press.")
                .isFalse();
    }

    @Test
    void testIsDrop_whenAnotherButtonIsReleased_returnsFalse()
    {
        gesture.moveTo(mouseAt(FAR_AWAY));

        assertThat(gesture.isDrop(mouseAt(FAR_AWAY, RIGHT_BUTTON)))
                .as("Only the left button drags, so only its release drops.").isFalse();
    }
}
