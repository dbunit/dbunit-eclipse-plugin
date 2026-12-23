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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.dbunit.eclipse.dataset.core.dtd.DtdSource;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlDatasetDocument;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlOptions;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.dbunit.eclipse.dataset.ui.grid.DatasetGrid;
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.text.Document;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link TableTabDrag} with the events of a drag on a tab folder: which tabs a drag can start on, where
 * the marker shows, what a drop moves, and what cancels the drag.
 */
class TableTabDragTest
{
    private static final String A_B_C = "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>";

    private static final String C_A_B = "<dataset><C ID=\"1\"/><A ID=\"1\"/><B ID=\"1\"/></dataset>";

    private static final String B_C_A = "<dataset><B ID=\"1\"/><C ID=\"1\"/><A ID=\"1\"/></dataset>";

    private static final int NEAR_THE_EDGE = 2;

    private Shell shell;

    private Document document;

    private StubGridContext context;

    private CTabFolder tabFolder;

    private TableTabs tabs;

    private TableTabDrag tabDrag;

    @BeforeEach
    void createShell()
    {
        shell = new Shell(Display.getDefault());
        shell.setLayout(new FillLayout());
        shell.setSize(400, 300);
    }

    @AfterEach
    void disposeShell()
    {
        shell.dispose();
    }

    private void openTabs(final String text)
    {
        openTabs(text, true);
    }

    /**
     * Opens the tabs of a dataset, which follow the dataset as those of the Tables page do.
     */
    private void openTabs(final String text, final boolean editable)
    {
        document = new Document(text);
        final FlatXmlDatasetDocument datasetDocument = new FlatXmlDatasetDocument(document, DtdSource.NONE,
                FlatXmlOptions.DBUNIT_DEFAULTS, () -> StandardCharsets.UTF_8);
        datasetDocument.refresh();
        context = new StubGridContext(datasetDocument, editable);
        tabFolder = new CTabFolder(shell, SWT.TOP | SWT.BORDER | SWT.FLAT);
        final LocalResourceManager resources = new LocalResourceManager(JFaceResources.getResources(), shell);
        tabs = new TableTabs(tabFolder, context, resources, () ->
        {
            // These tests do not look at the state of the grid actions.
        });
        tabDrag = new TableTabDrag(tabFolder, tabs);
        tabDrag.listen();
        tabs.reconcile(datasetDocument.getModel());
        datasetDocument.addModelListener(event -> tabs.reconcile(datasetDocument.getModel()));
        shell.open();
        UiTestWorkspace.processEvents();
    }

    private void sendMouseEvent(final int type, final int x, final int y, final int stateMask)
    {
        final Event event = new Event();
        event.x = x;
        event.y = y;
        event.button = type == SWT.MouseMove ? 0 : 1;
        event.stateMask = stateMask;
        tabFolder.notifyListeners(type, event);
    }

    /**
     * Presses the button on a tab, which selects the tab, and starts to drag it.
     */
    private void startDragOf(final int index)
    {
        final Point middle = middleOf(index);
        sendMouseEvent(SWT.MouseDown, middle.x, middle.y, SWT.NONE);
        sendDragDetect(1, middle.x, middle.y);
    }

    private void sendDragDetect(final int button, final int x, final int y)
    {
        final Event event = new Event();
        event.x = x;
        event.y = y;
        event.button = button;
        event.stateMask = SWT.BUTTON1;
        tabFolder.notifyListeners(SWT.DragDetect, event);
    }

    private Point middleOf(final int index)
    {
        final Rectangle tab = tabFolder.getItem(index).getBounds();
        return new Point(tab.x + tab.width / 2, tab.y + tab.height / 2);
    }

    private void moveTo(final int x, final int y)
    {
        sendMouseEvent(SWT.MouseMove, x, y, SWT.BUTTON1);
    }

    private void dropAt(final int x, final int y)
    {
        moveTo(x, y);
        sendMouseEvent(SWT.MouseUp, x, y, SWT.BUTTON1);
    }

    private int leftOf(final int index)
    {
        return tabFolder.getItem(index).getBounds().x + NEAR_THE_EDGE;
    }

    private int rightOf(final int index)
    {
        final Rectangle tab = tabFolder.getItem(index).getBounds();
        return tab.x + tab.width - NEAR_THE_EDGE;
    }

    private int middleOfTheTabs()
    {
        final Rectangle tab = tabFolder.getItem(0).getBounds();
        return tab.y + tab.height / 2;
    }

    private List<String> tabTexts()
    {
        final List<String> texts = new ArrayList<>();
        for (final CTabItem item : tabFolder.getItems())
        {
            texts.add(item.getText());
        }
        return texts;
    }

    @Test
    void testDrop_whenTheLastTabIsDroppedBeforeTheFirst_movesTheTableAndKeepsItsGridSelected()
    {
        openTabs(A_B_C);
        startDragOf(2);
        final DatasetGrid gridOfC = tabs.activeGrid();
        final GridSelection selection = gridOfC.getSelection();

        dropAt(leftOf(0), middleOfTheTabs());

        assertThat(document.get()).as("C must be the first table of the file.").isEqualTo(C_A_B);
        assertThat(tabTexts()).as("The tabs must follow the file.").containsExactly("C", "A", "B");
        assertThat(tabs.activeGrid()).as("The dragged tab must stay selected, with its grid.")
                .isSameAs(gridOfC);
        assertThat(gridOfC.getSelection()).as("The selected cell must stay selected.").isEqualTo(selection);
        assertThat(tabDrag.isDragging()).as("The drop must end the drag.").isFalse();
    }

    @Test
    void testDrop_whenTheFirstTabIsDroppedAfterTheLast_movesItToTheEnd()
    {
        openTabs(A_B_C);
        startDragOf(0);

        dropAt(rightOf(2) + 30, middleOfTheTabs());

        assertThat(document.get()).as("A must be the last table of the file.").isEqualTo(B_C_A);
        assertThat(tabFolder.getSelection().getText()).as("The dragged tab must stay selected.")
                .isEqualTo("A");
    }

    @Test
    void testDrop_whenDroppedBetweenTwoTabs_movesTheTableBetweenTheirTables()
    {
        openTabs(A_B_C);
        startDragOf(0);

        dropAt(leftOf(2), middleOfTheTabs());

        assertThat(tabTexts()).as("A must come between B and C.").containsExactly("B", "A", "C");
    }

    @Test
    void testDrop_whenDroppedOnItsOwnPlace_changesNothing()
    {
        openTabs(A_B_C);
        startDragOf(1);

        dropAt(rightOf(0), middleOfTheTabs());

        assertThat(document.get()).as("The gaps next to the tab are where it is.").isEqualTo(A_B_C);
    }

    @Test
    void testDrop_whenReleasedOutsideTheBand_changesNothing()
    {
        openTabs(A_B_C);
        startDragOf(2);

        dropAt(leftOf(0), tabFolder.getSize().y - NEAR_THE_EDGE);

        assertThat(document.get()).as("The pointer was over the grid.").isEqualTo(A_B_C);
        assertThat(tabFolder.getCursor()).as("The cursor of the drag must be gone.").isNull();
    }

    @Test
    void testDrop_whenReleasedBesideTheFolder_changesNothing()
    {
        openTabs(A_B_C);
        startDragOf(2);

        dropAt(-NEAR_THE_EDGE, middleOfTheTabs());

        assertThat(document.get()).as("The pointer was left of the folder.").isEqualTo(A_B_C);
    }

    @Test
    void testDrag_whenOverAGapThatMovesTheTab_showsTheMarker()
    {
        openTabs(A_B_C);
        startDragOf(2);

        moveTo(leftOf(0), middleOfTheTabs());

        assertThat(tabDrag.getGapIndex()).as("The marker must be before the first tab.").isZero();
    }

    @Test
    void testDrag_whenOverItsOwnPlace_showsNoMarker()
    {
        openTabs(A_B_C);
        startDragOf(2);
        moveTo(leftOf(0), middleOfTheTabs());

        moveTo(leftOf(2), middleOfTheTabs());

        assertThat(tabDrag.getGapIndex()).as("A drop here would move nothing.")
                .isEqualTo(TabDropGaps.NO_GAP);
        assertThat(tabDrag.isDragging()).as("The drag must go on.").isTrue();
    }

    @Test
    void testDrag_whenEscapeIsPressed_cancels()
    {
        openTabs(A_B_C);
        startDragOf(2);
        moveTo(leftOf(0), middleOfTheTabs());
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;
        escape.character = SWT.ESC;

        tabFolder.notifyListeners(SWT.KeyDown, escape);
        dropAt(leftOf(0), middleOfTheTabs());

        assertThat(document.get()).as("A cancelled drag must not move the table.").isEqualTo(A_B_C);
        assertThat(escape.doit).as("No other listener may take the key that ended the drag.").isFalse();
    }

    @Test
    void testDrag_whenTheButtonIsNoLongerPressed_cancels()
    {
        openTabs(A_B_C);
        startDragOf(2);

        sendMouseEvent(SWT.MouseMove, leftOf(0), middleOfTheTabs(), SWT.NONE);

        assertThat(tabDrag.isDragging()).as("The release went to another window.").isFalse();
    }

    @Test
    void testDrag_whenTheShellIsDeactivated_cancels()
    {
        openTabs(A_B_C);
        startDragOf(2);

        shell.notifyListeners(SWT.Deactivate, new Event());

        assertThat(tabDrag.isDragging()).as("The user went to another window.").isFalse();
    }

    @Test
    void testDrag_whenItStartsBesideTheTabs_doesNotStart()
    {
        openTabs(A_B_C);

        sendMouseEvent(SWT.DragDetect, rightOf(2) + 30, middleOfTheTabs(), SWT.NONE);

        assertThat(tabDrag.isDragging()).as("There is no tab under the pointer.").isFalse();
    }

    @Test
    void testDrag_whenTheTableIsOnlyDeclared_doesNotStart()
    {
        openTabs(withDeclaredTableD(A_B_C));

        startDragOf(3);

        assertThat(tabDrag.isDragging()).as("Only the DTD has the last table.").isFalse();
    }

    @Test
    void testDrop_whenDroppedAfterATableThatIsOnlyDeclared_movesTheTableBeforeIt()
    {
        openTabs(withDeclaredTableD(A_B_C));
        startDragOf(0);

        dropAt(rightOf(3), middleOfTheTabs());

        assertThat(document.get()).as("The table must go after the last one that has an element.")
                .isEqualTo(withDeclaredTableD(B_C_A));
        assertThat(tabTexts()).as("dbUnit puts the table that only the DTD has last.")
                .containsExactly("B", "C", "A", "D");
    }

    private static String withDeclaredTableD(final String text)
    {
        final StringBuilder doctype = new StringBuilder("<!DOCTYPE dataset [<!ELEMENT dataset (A*,B*,C*,D*)>");
        for (final String name : List.of("A", "B", "C", "D"))
        {
            doctype.append("<!ELEMENT ").append(name).append(" EMPTY><!ATTLIST ").append(name)
                    .append(" ID CDATA #IMPLIED>");
        }
        return doctype.append("]>").append(text).toString();
    }

    @Test
    void testDrag_whenOnlyOneTableHasElements_doesNotStart()
    {
        openTabs(withDeclaredTableD("<dataset><A ID=\"1\"/></dataset>"));

        startDragOf(0);

        assertThat(tabDrag.isDragging()).as("There is no table to move past.").isFalse();
    }

    @Test
    void testDrag_whenTheEventOfTheDragHasNoButton_startsTheDrag()
    {
        openTabs(A_B_C);
        final Point middleOfC = middleOf(2);
        sendMouseEvent(SWT.MouseDown, middleOfC.x, middleOfC.y, SWT.NONE);

        sendDragDetect(0, middleOfC.x, middleOfC.y);

        assertThat(tabDrag.isDragging())
                .as("SWT reports a drag without its button on Wayland in Eclipse 2024-06.").isTrue();
    }

    @Test
    void testDrag_whenThePointerIsOverAnotherTabWhenTheDragStarts_movesThePressedTab()
    {
        openTabs(A_B_C);
        final Point middleOfC = middleOf(2);
        sendMouseEvent(SWT.MouseDown, middleOfC.x, middleOfC.y, SWT.NONE);

        sendDragDetect(1, rightOf(1), middleOfC.y);
        dropAt(leftOf(0), middleOfTheTabs());

        assertThat(document.get()).as("The user pressed the button on C, so C must move and not B.")
                .isEqualTo(C_A_B);
    }

    @Test
    void testDrag_withAnotherButton_doesNotStart()
    {
        openTabs(A_B_C);
        final Point middleOfC = middleOf(2);
        final Event press = new Event();
        press.button = 3;
        press.x = middleOfC.x;
        press.y = middleOfC.y;
        tabFolder.notifyListeners(SWT.MouseDown, press);

        sendDragDetect(0, middleOfC.x, middleOfC.y);

        assertThat(tabDrag.isDragging()).as("Only the left button drags a tab.").isFalse();
    }

    @Test
    void testPress_whenADragStartedAfterItsButtonWasReleased_endsThatDrag()
    {
        openTabs(A_B_C);
        final int leftOfA = leftOf(0);
        final int middle = middleOfTheTabs();
        // The release went to the dialog about an invalid value in the open cell editor.
        startDragOf(2);

        sendMouseEvent(SWT.MouseDown, leftOfA, middle, SWT.NONE);
        sendMouseEvent(SWT.MouseUp, leftOfA, middle, SWT.BUTTON1);

        assertThat(document.get()).as("A click on A must not move C, whose drag is over.").isEqualTo(A_B_C);
    }

    @Test
    void testDrag_whenNoMoveShowsThatTheButtonIsDown_leavesTheEscapeKeyToOthers()
    {
        openTabs(A_B_C);
        // The release can have gone to the dialog about an invalid value in the open cell editor.
        startDragOf(2);
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;

        shell.notifyListeners(SWT.KeyDown, escape);

        assertThat(escape.doit).as("The key must do what it does without a drag.").isTrue();
        assertThat(tabDrag.isDragging()).as("The key must still end the drag.").isFalse();
    }

    @Test
    void testDrag_whenTheTabsChangeBetweenThePressAndTheDrag_movesThePressedTable()
    {
        openTabs(A_B_C);
        final Point middleOfC = middleOf(2);
        sendMouseEvent(SWT.MouseDown, middleOfC.x, middleOfC.y, SWT.NONE);
        document.set(C_A_B);
        context.getDatasetDocument().refresh();
        sendDragDetect(1, middleOfC.x, middleOfC.y);

        dropAt(rightOf(2), middleOfTheTabs());

        assertThat(document.get()).as("The user pressed C, so C must move, not the table that is there now.")
                .isEqualTo(A_B_C);
    }

    @Test
    void testDrag_whenThePageIsNotEditable_doesNotStart()
    {
        openTabs(A_B_C, false);

        startDragOf(2);

        assertThat(tabDrag.isDragging()).as("A page that is not editable must not change.").isFalse();
    }

    @Test
    void testDrop_whenTheDatasetChangesDuringTheDrag_movesNothingAndSaysWhy()
    {
        openTabs(A_B_C);
        startDragOf(2);
        moveTo(leftOf(0), middleOfTheTabs());
        document.set(B_C_A);

        dropAt(leftOf(0), middleOfTheTabs());

        assertThat(document.get()).as("The tabs may have moved under the pointer, so nothing may move.")
                .isEqualTo(B_C_A);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(Messages.TableTabs_datasetChanged);
    }

    @Test
    void testDrag_whenTabsOverflow_dropsAmongTheShowingTabs()
    {
        final StringBuilder text = new StringBuilder("<dataset>");
        for (int table = 10; table < 40; table++)
        {
            text.append("<TABLE_").append(table).append(" ID=\"1\"/>");
        }
        openTabs(text.append("</dataset>").toString());
        tabFolder.setSelection(20);
        UiTestWorkspace.processEvents();
        final int firstShowing = firstShowingIndex();
        assertThat(firstShowing).as("The folder must hide tabs before the selected one.").isPositive();
        final String draggedTable = tabFolder.getItem(20).getText();
        final String firstShowingTable = tabFolder.getItem(firstShowing).getText();
        startDragOf(20);

        dropAt(leftOf(firstShowing), tabFolder.getItem(firstShowing).getBounds().y + NEAR_THE_EDGE);

        assertThat(tabTexts().subList(firstShowing, firstShowing + 2))
                .as("The table must go before the first one whose tab shows.")
                .containsExactly(draggedTable, firstShowingTable);
    }

    private int firstShowingIndex()
    {
        int index = 0;
        while (!tabFolder.getItem(index).isShowing())
        {
            index++;
        }
        return index;
    }

    @Test
    void testDispose_whenTheFolderIsDisposedWhileDragging_removesTheFilterAndTheShellListener()
    {
        openTabs(A_B_C);
        final int shellListenersBefore = shell.getListeners(SWT.Deactivate).length;
        startDragOf(2);
        assertThat(shell.getListeners(SWT.Deactivate)).as("The drag must listen to the shell.")
                .hasSize(shellListenersBefore + 1);

        tabFolder.dispose();

        assertThat(shell.getListeners(SWT.Deactivate)).as("The window outlives the editor.")
                .hasSize(shellListenersBefore);
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;
        shell.notifyListeners(SWT.KeyDown, escape);
        assertThat(escape.doit).as("The key must do what it does without a drag.").isTrue();
    }
}
