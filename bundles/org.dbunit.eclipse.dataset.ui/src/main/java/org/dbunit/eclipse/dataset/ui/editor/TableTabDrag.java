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

import org.dbunit.eclipse.dataset.core.model.DatasetModel;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;

/**
 * Moves a table when the user drags its tab to another place among the tabs of the Tables page: it follows
 * the pointer from the start of the drag to the release of the button, shows where the tab would go, and
 * moves the table there through the dataset document, as one undoable edit. All of it belongs to the tab
 * folder, so it may be used on the UI thread only.
 *
 * @since 1.1.0
 */
final class TableTabDrag
{
    private static final int LEFT_BUTTON = 1;

    private final CTabFolder tabFolder;

    private final TableTabs tabs;

    private final Listener escapeFilter = this::cancelOnEscape;

    private final Listener deactivateListener = event -> cancel();

    /**
     * The key of the table whose tab the user last pressed, or null when the last press was elsewhere or of
     * another button.
     */
    private String pressedTableKey;

    /**
     * The tab that the user drags, or null when there is no drag.
     */
    private DraggedTab draggedTab;

    /**
     * Whether a move of the pointer has shown since the start of the drag that the button is down. The user
     * can release it before the start, in the dialog about an invalid value in a cell.
     */
    private boolean buttonIsDown;

    /**
     * The gap that a release would drop the tab into, or {@link TabDropGaps#NO_GAP} when it would move
     * nothing.
     */
    private int gapIndex = TabDropGaps.NO_GAP;

    /**
     * Where the marker of the gap is, or null when it does not show.
     */
    private Rectangle markerBounds;

    TableTabDrag(final CTabFolder tabFolder, final TableTabs tabs)
    {
        this.tabFolder = tabFolder;
        this.tabs = tabs;
    }

    /**
     * Starts listening for drags of the folder's tabs. The listeners go with the folder.
     */
    void listen()
    {
        tabFolder.addListener(SWT.MouseDown, this::rememberPress);
        tabFolder.addListener(SWT.DragDetect, event -> start());
        tabFolder.addListener(SWT.MouseMove, this::follow);
        tabFolder.addListener(SWT.MouseUp, this::drop);
        // The folder paints its tabs in a listener that it added before, so the marker is on top of them.
        tabFolder.addListener(SWT.Paint, this::paintMarker);
        tabFolder.addListener(SWT.Dispose, event -> cancel());
    }

    boolean isDragging()
    {
        return draggedTab != null;
    }

    /**
     * Returns the gap that the marker shows.
     *
     * @return The index of the gap, or {@link TabDropGaps#NO_GAP} when no marker shows.
     */
    int getGapIndex()
    {
        return gapIndex;
    }

    /**
     * Remembers the table whose tab a drag can start with, and ends a drag that is still on, without a drop.
     * That drag can have started after its release.
     */
    private void rememberPress(final Event event)
    {
        cancel();
        final CTabItem item = tabFolder.getItem(new Point(event.x, event.y));
        pressedTableKey = event.button == LEFT_BUTTON ? tabs.tableKeyOf(item) : null;
    }

    /**
     * Starts to drag the tab that the user pressed. The event of the drag does not tell which one it is: on
     * Wayland, some versions of SWT report it without the button, and with the place that the pointer has
     * reached by then. The tabs can also change between the press and the drag.
     */
    private void start()
    {
        cancel();
        if (pressedTableKey != null && tabs.commitActiveCellEditor())
        {
            final DatasetModel model = tabs.refreshedModel();
            if (tabs.canDrag(pressedTableKey))
            {
                begin(new DraggedTab(pressedTableKey, model, tabFolder.getShell()));
            }
        }
    }

    private void begin(final DraggedTab tab)
    {
        draggedTab = tab;
        tabFolder.getDisplay().addFilter(SWT.KeyDown, escapeFilter);
        tab.shell().addListener(SWT.Deactivate, deactivateListener);
    }

    private void follow(final Event event)
    {
        if (draggedTab == null)
        {
            return;
        }
        if ((event.stateMask & SWT.BUTTON1) == 0)
        {
            // The release went to another window.
            cancel();
        }
        else
        {
            holdThePointer();
            showGapAt(event.x, event.y);
        }
    }

    private void holdThePointer()
    {
        if (!buttonIsDown)
        {
            buttonIsDown = true;
            tabFolder.setCapture(true);
        }
    }

    private void showGapAt(final int x, final int y)
    {
        final TabDropGaps gaps = TabDropGaps.of(tabFolder, tabs.movableTabCount());
        final boolean isInFolder = x >= 0 && x < tabFolder.getSize().x;
        final int gapAtPointer = isInFolder ? gaps.gapAt(x, y) : TabDropGaps.NO_GAP;
        tabFolder.setCursor(gapAtPointer == TabDropGaps.NO_GAP
                ? tabFolder.getDisplay().getSystemCursor(SWT.CURSOR_NO) : null);

        final int fromIndex = tabs.indexOfTable(draggedTab.tableKey());
        final boolean movesTab = TabDropGaps.movesTab(fromIndex, gapAtPointer);
        final int newGapIndex = movesTab ? gapAtPointer : TabDropGaps.NO_GAP;
        if (newGapIndex != gapIndex)
        {
            gapIndex = newGapIndex;
            markerBounds = movesTab ? gaps.markerBounds(newGapIndex) : null;
            tabFolder.redraw();
        }
    }

    private void drop(final Event event)
    {
        if (draggedTab == null || event.button != LEFT_BUTTON)
        {
            return;
        }
        showGapAt(event.x, event.y);
        final DraggedTab tab = draggedTab;
        final int dropGapIndex = gapIndex;
        cancel();
        if (dropGapIndex != TabDropGaps.NO_GAP)
        {
            final boolean isBeforeATable = dropGapIndex < tabs.movableTabCount();
            final String beforeTableKey = isBeforeATable ? tabs.tableKeyAt(dropGapIndex) : null;
            tabs.moveTable(tab.tableKey(), beforeTableKey, tab.model());
        }
    }

    private void cancelOnEscape(final Event event)
    {
        if (event.keyCode == SWT.ESC)
        {
            if (buttonIsDown)
            {
                event.doit = false;
            }
            cancel();
        }
    }

    /**
     * Ends the drag, if there is one, without moving anything.
     */
    private void cancel()
    {
        if (draggedTab == null)
        {
            return;
        }
        final Shell shell = draggedTab.shell();
        draggedTab = null;
        buttonIsDown = false;
        gapIndex = TabDropGaps.NO_GAP;
        markerBounds = null;
        tabFolder.getDisplay().removeFilter(SWT.KeyDown, escapeFilter);
        if (!shell.isDisposed())
        {
            shell.removeListener(SWT.Deactivate, deactivateListener);
        }
        tabFolder.setCapture(false);
        tabFolder.setCursor(null);
        tabFolder.redraw();
    }

    private void paintMarker(final Event event)
    {
        if (markerBounds != null)
        {
            event.gc.setBackground(tabFolder.getDisplay().getSystemColor(SWT.COLOR_LIST_SELECTION));
            event.gc.fillRectangle(markerBounds);
        }
    }

    /**
     * The tab that the user drags.
     *
     * @param tableKey The key of the tab's table.
     * @param model The dataset at the start of the drag.
     * @param shell The shell of the folder, which can become another one when the user detaches the editor.
     */
    private record DraggedTab(String tableKey, DatasetModel model, Shell shell)
    {
    }
}
