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

import java.time.Duration;
import java.util.function.BooleanSupplier;

import org.eclipse.swt.widgets.Display;

/**
 * Runs the events of the display while a test waits for something that a timer does, such as the scrolling of
 * a grid during a drag at its edge.
 */
final class EventLoop
{
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private static final int POLL_MILLIS = 5;

    private EventLoop()
    {
    }

    /**
     * Runs events until a condition is true.
     *
     * @param condition The condition to wait for.
     * @throws InterruptedException When another thread interrupts the wait.
     * @throws AssertionError When the condition is still false after 20 seconds.
     */
    static void runUntil(final BooleanSupplier condition) throws InterruptedException
    {
        final Display display = Display.getCurrent();
        final long start = System.nanoTime();
        while (!condition.getAsBoolean())
        {
            if (System.nanoTime() - start > TIMEOUT.toNanos())
            {
                throw new AssertionError("The condition is still false after " + TIMEOUT + ".");
            }
            if (!display.readAndDispatch())
            {
                Thread.sleep(POLL_MILLIS);
            }
        }
    }

    /**
     * Runs events for some time, to see that nothing happens in it.
     *
     * @param time How long to run events.
     * @throws InterruptedException When another thread interrupts the wait.
     */
    static void runFor(final Duration time) throws InterruptedException
    {
        final long start = System.nanoTime();
        runUntil(() -> System.nanoTime() - start > time.toNanos());
    }
}
