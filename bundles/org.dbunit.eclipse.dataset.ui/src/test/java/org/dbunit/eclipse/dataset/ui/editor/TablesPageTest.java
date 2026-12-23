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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.dbunit.eclipse.dataset.core.edit.CellChange;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlDatasetDocument;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlOptions;
import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetProblem;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.dbunit.eclipse.dataset.core.model.ProblemCode;
import org.dbunit.eclipse.dataset.ui.actions.DatasetCommandIds;
import org.dbunit.eclipse.dataset.ui.actions.InsertRowAboveAction;
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;
import org.eclipse.core.commands.NotEnabledException;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.ListenerList;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IAction;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.MenuManager;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.config.CellConfigAttributes;
import org.eclipse.nebula.widgets.nattable.edit.command.EditSelectionCommand;
import org.eclipse.nebula.widgets.nattable.grid.GridRegion;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer.MoveDirectionEnum;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectCellCommand;
import org.eclipse.nebula.widgets.nattable.style.CellStyleAttributes;
import org.eclipse.nebula.widgets.nattable.style.DisplayMode;
import org.eclipse.nebula.widgets.nattable.style.IStyle;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.actions.ActionFactory;
import org.eclipse.ui.contexts.IContextService;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.ui.intro.IIntroManager;
import org.eclipse.ui.intro.IIntroPart;
import org.eclipse.ui.texteditor.ITextEditor;
import org.eclipse.ui.texteditor.ITextEditorActionConstants;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

/**
 * Tests {@link TablesPage} against the Tables Page layout, reconciliation, and refresh-scheduling rules. Some
 * of the tests work end to end through a real editor and show that the page displays the problems of the
 * dataset model: the decoration of the column headers and tabs, the problems section, the navigation by
 * double-click, and the clearing of a problem once it is fixed. The nested class {@code Screenshots}
 * captures the page for a handful of states as images, for visual review.
 */
class TablesPageTest
{
    private static final String TABLES_PAGE_CONTEXT_ID = "org.dbunit.eclipse.dataset.ui.tablesPageContext";

    @Test
    void testTablesPage_whenOpened_showsOneTabPerTableInModelOrder() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\"/><ORDERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();

            assertThat(tabFolder.getItemCount()).as("There must be one tab per table.").isEqualTo(2);
            assertThat(tabFolder.getItem(0).getText()).as("Tabs must be in model order.")
                    .isEqualTo("USERS");
            assertThat(tabFolder.getItem(1).getText()).as("Tabs must be in model order.")
                    .isEqualTo("ORDERS");
        }
    }

    @Test
    void testTablesPage_whenOpened_countsEachTablesRowsAndColumnsInItsTabTooltip() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><ONE A=\"1\"/><TWO A=\"1\" B=\"2\"/><TWO A=\"3\" B=\"4\"/><NONE/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final List<String> tooltips = new ArrayList<>();
            for (final CTabItem item : editor.getTablesPage().getTabFolder().getItems())
            {
                tooltips.add(item.getToolTipText());
            }

            assertThat(tooltips)
                    .as("A tab's tooltip must count its table's rows and columns, one in the singular.")
                    .containsExactly("1 row, 1 column", "2 rows, 2 columns", "0 rows, 0 columns");
        }
    }

    @Test
    void testTablesPage_whenTablesAreAddedAndRemoved_updatesTheTabs() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();

            datasetDocument.addTable("ORDERS", List.of());

            assertThat(tablesPage.getTabFolder().getItemCount()).as("Adding a table must add a tab.")
                    .isEqualTo(2);

            datasetDocument.deleteTable("USERS");

            assertThat(tablesPage.getTabFolder().getItemCount())
                    .as("Deleting a table must remove its tab.").isEqualTo(1);
            assertThat(tablesPage.getTabFolder().getItem(0).getText())
                    .as("The remaining table's tab must survive.").isEqualTo("ORDERS");
        }
    }

    @Test
    void testTablesPage_whenTheLastTableIsDeleted_disposesTheStaleGridAndDisablesItsCommands()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);

            editor.getDatasetDocument().deleteTable("USERS");

            assertThat(tablesPage.getSelection())
                    .as("Deleting the last table must clear the selection, not keep the disposed "
                            + "grid's.")
                    .isEqualTo(GridSelection.NONE);
            assertThat(tablesPage.getAddTableButton().getEnabled())
                    .as("Add Table must stay available with no tables.").isTrue();
            assertThatThrownBy(
                    () -> handlerService.executeCommand(DatasetCommandIds.EDIT_CELL_IN_DIALOG, null))
                    .as("Edit Cell in Dialog must not run on the disposed grid.")
                    .isInstanceOf(NotEnabledException.class);
        }
    }

    @Test
    void testTablesPage_whenDtdContentModelRepeatsATableName_opensWithOneTabPerTable() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<!DOCTYPE dataset [\n<!ELEMENT dataset (A*, B*, A*)>\n<!ELEMENT A EMPTY>\n"
                            + "<!ATTLIST A ID CDATA #REQUIRED>\n<!ELEMENT B EMPTY>\n"
                            + "<!ATTLIST B ID CDATA #REQUIRED>\n]>\n<dataset>\n  <B ID=\"1\"/>\n</dataset>\n");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();

            assertThat(tabFolder.getItemCount())
                    .as("A DTD content model that repeats a table name must still open with one tab "
                            + "per table, not crash.")
                    .isEqualTo(2);
            assertThat(tabFolder.getItem(0).getText()).as("B has a row, so it comes first.")
                    .isEqualTo("B");
            assertThat(tabFolder.getItem(1).getText())
                    .as("A has no rows, so its single declared-only tab is appended last.")
                    .isEqualTo("A");
        }
    }

    @Test
    void testTablesPage_whenATableIsRenamedByTheDocument_keepsItsTabAndGrid() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"Alice\"/><ORDERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final CTabItem usersTab = tablesPage.getTabFolder().getItem(0);
            final Control usersGrid = usersTab.getControl();

            editor.getDatasetDocument().renameTable("USERS", "CUSTOMERS");

            assertThat(tablesPage.getTabFolder().getItem(0))
                    .as("A rename that nobody announced must still leave the table its tab.")
                    .isSameAs(usersTab);
            assertThat(usersTab.getControl()).as("The renamed table must keep its grid.").isSameAs(usersGrid);
            assertThat(usersTab.getText()).as("The tab must show the new name.").isEqualTo("CUSTOMERS");
        }
    }

    @Test
    void testTablesPage_whenAnEditAddsATable_selectsItsTab() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\"/><ORDERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();

            editor.getDatasetDocument().addTable("ACCOUNTS", List.of("ID"));

            assertThat(tabFolder.getSelection().getText()).as("The tab of the table that an edit added "
                    + "must be selected, wherever the table is in the model.").isEqualTo("ACCOUNTS");
        }
    }

    @Test
    void testTablesPage_whenATableAppearsOnTheSourcePage_keepsTheSelection() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><A ID=\"1\"/><B ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();
            tabFolder.setSelection(1);

            sourceDocument(editor).set("<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>");
            UiTestWorkspace.processEvents();

            assertThat(tabFolder.getSelection().getText())
                    .as("A table that the Source page added must not take the selection from the table that "
                            + "the user is working on.")
                    .isEqualTo("B");
        }
    }

    @Test
    void testMoveTableRight_throughItsCommand_keepsTheTabOfTheTableSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);

            handlerService.executeCommand(DatasetCommandIds.MOVE_TABLE_RIGHT, null);
            handlerService.executeCommand(DatasetCommandIds.MOVE_TABLE_RIGHT, null);

            assertThat(tabTexts(tabFolder)).as("A must move past B and then past C.")
                    .containsExactly("B", "C", "A");
            assertThat(tabFolder.getSelection().getText())
                    .as("The table must stay the active one, so that it can move again.").isEqualTo("A");
        }
    }

    @Test
    void testTablesPage_whenATabIsDragged_movesTheTableAsOneUndoStep() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String text = "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>";
            final IFile file = workspace.createFile("dataset.xml", text);
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final Composite page = (Composite) tablesPage.getControl();
            page.setSize(800, 600);
            page.layout(true, true);
            final CTabFolder tabFolder = tablesPage.getTabFolder();
            final Rectangle tabOfA = tabFolder.getItem(0).getBounds();
            final Rectangle tabOfC = tabFolder.getItem(2).getBounds();
            final int y = tabOfA.y + tabOfA.height / 2;

            sendMouseEvent(tabFolder, SWT.MouseDown, tabOfC.x + tabOfC.width / 2, y);
            sendMouseEvent(tabFolder, SWT.DragDetect, tabOfC.x + tabOfC.width / 2, y);
            sendMouseEvent(tabFolder, SWT.MouseMove, tabOfA.x + 2, y);
            sendMouseEvent(tabFolder, SWT.MouseUp, tabOfA.x + 2, y);
            UiTestWorkspace.processEvents();

            assertThat(sourceDocument(editor).get()).as("C must be the first table of the file.")
                    .isEqualTo("<dataset><C ID=\"1\"/><A ID=\"1\"/><B ID=\"1\"/></dataset>");
            assertThat(tabTexts(tabFolder)).as("The tabs must follow the file.")
                    .containsExactly("C", "A", "B");
            assertThat(tabFolder.getSelection().getText()).as("The dragged tab must stay selected.")
                    .isEqualTo("C");
            assertThat(editor.isDirty()).as("A move is a change to save.").isTrue();

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(sourceDocument(editor).get()).as("One undo must take the whole move back.")
                    .isEqualTo(text);
            assertThat(tabTexts(tabFolder)).as("The tabs must follow the undo.")
                    .containsExactly("A", "B", "C");
        }
    }

    private static void sendMouseEvent(final CTabFolder tabFolder, final int type, final int x, final int y)
    {
        final Event event = new Event();
        event.x = x;
        event.y = y;
        event.button = type == SWT.MouseMove ? 0 : 1;
        event.stateMask = type == SWT.MouseDown ? SWT.NONE : SWT.BUTTON1;
        tabFolder.notifyListeners(type, event);
    }

    private static List<String> tabTexts(final CTabFolder tabFolder)
    {
        return Arrays.stream(tabFolder.getItems()).map(CTabItem::getText).toList();
    }

    @Test
    void testTablesPage_whenAnUndoBringsATableBack_keepsTheSelection() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><A ID=\"1\"/><B ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            editor.getDatasetDocument().deleteTable("B");
            UiTestWorkspace.processEvents();

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(tablesPage.getTabFolder().getSelection().getText())
                    .as("A table that an undo brought back must not take the selection from the table that "
                            + "the user is working on.")
                    .isEqualTo("A");
        }
    }

    @Test
    void testTablesPage_whenTheRenameOfATableIsUndone_keepsItsGridAndItsSelection() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\" NAME=\"Alice\"/>"
                    + "<USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            editor.getDatasetDocument().renameTable("USERS", "CUSTOMERS");
            tablesPage.selectRegion(1, 1, 1, 1);
            UiTestWorkspace.processEvents();
            final Control gridBeforeTheUndo = tablesPage.getTabFolder().getItem(0).getControl();

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(tablesPage.getTabFolder().getItem(0).getText())
                    .as("The undo must bring the old name back.").isEqualTo("USERS");
            assertThat(tablesPage.getTabFolder().getItem(0).getControl())
                    .as("The undo of a rename must leave the table its grid.").isSameAs(gridBeforeTheUndo);
            assertThat(tablesPage.getSelection().anchorRowIndex())
                    .as("The grid must keep its selection, the cell in the second row.").isEqualTo(1);
        }
    }

    @Test
    void testTablesPage_whenTheSourcePageRenamesATable_keepsItsTabAndGrid() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\" NAME=\"Alice\"/>"
                    + "<ORDERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final CTabItem usersTab = tablesPage.getTabFolder().getItem(0);
            final Control usersGrid = usersTab.getControl();

            sourceDocument(editor)
                    .set("<dataset><CUSTOMERS ID=\"1\" NAME=\"Alice\"/><ORDERS ID=\"1\"/></dataset>");
            UiTestWorkspace.processEvents();

            assertThat(tablesPage.getTabFolder().getItem(0))
                    .as("A table that the Source page renamed must keep its tab.").isSameAs(usersTab);
            assertThat(usersTab.getControl()).as("The renamed table must keep its grid.").isSameAs(usersGrid);
            assertThat(usersTab.getText()).as("The tab must show the new name.").isEqualTo("CUSTOMERS");
        }
    }

    @Test
    void testTablesPage_whenTableNamesBecomeCaseSensitive_keepsTheTabsAndGrids() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><users ID=\"1\"/><orders ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final CTabFolder tabFolder = tablesPage.getTabFolder();
            final Control usersGrid = tabFolder.getItem(0).getControl();
            final Control ordersGrid = tabFolder.getItem(1).getControl();

            editor.getDatasetDocument().setOptions(new FlatXmlOptions(true, false));
            UiTestWorkspace.processEvents();

            assertThat(List.of(tabFolder.getItem(0).getControl(), tabFolder.getItem(1).getControl()))
                    .as("The tables are the same, only their keys changed, so they must keep their grids.")
                    .containsExactly(usersGrid, ordersGrid);
        }
    }

    @Test
    void testTablesPage_whenTheRenameOfTheSelectedTableIsUndone_selectsTheTableAgain() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final CTabFolder tabFolder = tablesPage.getTabFolder();
            tabFolder.setSelection(1);

            editor.getDatasetDocument().renameTable("B", "X");
            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(tabFolder.getSelection().getText())
                    .as("Undoing the rename of the selected table must select that table again.")
                    .isEqualTo("B");
        }
    }

    @Test
    void testTablesPage_whenTheSourceMovesTheSelectedTableAheadOfTheOthers_keepsItSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();
            tabFolder.setSelection(2);

            sourceDocument(editor).set("<dataset><C ID=\"1\"/><A ID=\"1\"/><B ID=\"1\"/></dataset>");
            UiTestWorkspace.processEvents();

            assertThat(tabFolder.getSelection().getText())
                    .as("Moving the selected table's rows ahead of the other tables on the Source page must "
                            + "keep its tab selected.")
                    .isEqualTo("C");
        }
    }

    @Test
    void testTablesPage_whenXmlHasABlockingError_showsTheBannerAndIsNotEditable() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("broken.xml", "<dataset><USERS ID=\"1\"</dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.isEditable())
                    .as("A blocking XML error must make the page non-editable.").isFalse();
            assertThat(tablesPage.getErrorBanner().getControl().getVisible())
                    .as("A blocking XML error must show the banner.").isTrue();
        }
    }

    @Test
    void testTablesPage_whenFileIsBlank_showsCreateEmptyDatasetButtonThatCreatesIt() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("blank.xml", "");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openInDatasetEditor(file);
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.isShowingBlankState())
                    .as("A blank file must show the blank-document state.").isTrue();

            tablesPage.getCreateEmptyDatasetButton().notifyListeners(SWT.Selection, new Event());
            UiTestWorkspace.processEvents();

            assertThat(editor.getDatasetDocument().isBlank())
                    .as("Clicking Create Empty Dataset must create the dataset.").isFalse();
            assertThat(tablesPage.isShowingBlankState())
                    .as("The page must switch away from the blank-document state.").isFalse();
        }
    }

    @Test
    void testTablesPage_whenTextArrivesBeforeTheBlankStateIsLeftAndTheButtonIsPressed_changesNothingAndThrowsNothing()
            throws Exception
    {
        final String arrivedText = "<dataset><USERS ID=\"1\"/></dataset>";
        try (UiTestWorkspace workspace = new UiTestWorkspace();
                LogRecorder log = new LogRecorder(PlatformUI.class))
        {
            final IFile file = workspace.createFile("blank.xml", "");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openInDatasetEditor(file);
            final TablesPage tablesPage = editor.getTablesPage();
            sourceDocument(editor).set(arrivedText);

            tablesPage.getCreateEmptyDatasetButton().notifyListeners(SWT.Selection, new Event());
            UiTestWorkspace.processEvents();

            assertThat(log.statuses()).filteredOn(status -> status.matches(IStatus.ERROR))
                    .extracting(IStatus::getMessage)
                    .as("The button of the blank state that is still shown when text has arrived must be "
                            + "refused with a message, not throw into the event loop.")
                    .isEmpty();
            assertThat(sourceDocument(editor).get()).as("The text that arrived must stay as it is.")
                    .isEqualTo(arrivedText);
        }
    }

    @Test
    void testTablesPage_whenFileIsBlank_centersTheMessageAndButtonWithoutTheBanner() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("blank.xml", "");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openInDatasetEditor(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final Composite page = (Composite) tablesPage.getControl();
            page.setSize(800, 600);
            page.layout(true, true);
            final Button button = tablesPage.getCreateEmptyDatasetButton();
            final Rectangle buttonBounds = page.getDisplay().map(button.getParent(), page, button.getBounds());

            assertThat(tablesPage.getErrorBanner().getControl().getVisible())
                    .as("A blank file must not show the error banner, as the blank state explains it.")
                    .isFalse();
            assertThat(Math.abs(buttonBounds.y + buttonBounds.height / 2 - 300))
                    .as("The button must sit with the message at the center of the page, not at its bottom.")
                    .isLessThan(100);
        }
    }

    @Test
    void testTablesPage_whenBlankFileIsReadOnly_disablesCreateEmptyDatasetAndLeavesTheFileBlank()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openReadOnlyExternalFile("");
            final Button button = editor.getTablesPage().getCreateEmptyDatasetButton();

            assertThat(button.getEnabled()).as("A read-only file must disable Create Empty Dataset.").isFalse();

            button.notifyListeners(SWT.Selection, new Event());
            UiTestWorkspace.processEvents();

            assertThat(editor.getDatasetDocument().isBlank())
                    .as("Create Empty Dataset must not change a file whose input state does not validate.")
                    .isTrue();
        }
    }

    @Test
    void testTablesPage_whenTheFileIsNoLongerReadOnlyWhenTheWindowIsActivated_becomesEditable()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final Path path = workspace.createExternalFile("<dataset><USERS ID=\"1\"/></dataset>");
            path.toFile().setReadOnly();
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openExternalFile(path);
            final TablesPage tablesPage = editor.getTablesPage();
            final boolean editableWhileReadOnly = tablesPage.isEditable();
            final boolean bannerWhileReadOnly = tablesPage.getErrorBanner().getControl().getVisible();

            path.toFile().setWritable(true);
            editor.handleWindowActivated(editor.getEditorSite().getWorkbenchWindow());

            assertThat(List.of(editableWhileReadOnly, bannerWhileReadOnly, tablesPage.isEditable(),
                    tablesPage.getErrorBanner().getControl().getVisible()))
                    .as("A read-only file shows the banner and refuses edits, until activating the window "
                            + "finds that the file is writable, with no change of the text.")
                    .containsExactly(false, true, true, false);
        }
    }

    @Test
    void testTablesPage_whenTheFileBecomesReadOnlyWhenTheWindowIsActivated_showsTheBannerAndRefusesEdits()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final Path path = workspace.createExternalFile("<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openExternalFile(path);
            final TablesPage tablesPage = editor.getTablesPage();
            final boolean editableWhileWritable = tablesPage.isEditable();

            path.toFile().setReadOnly();
            editor.handleWindowActivated(editor.getEditorSite().getWorkbenchWindow());

            assertThat(List.of(editableWhileWritable, tablesPage.isEditable(),
                    tablesPage.getErrorBanner().getControl().getVisible()))
                    .as("A file that became read-only must show the banner and refuse edits at once.")
                    .containsExactly(true, false, true);
        }
    }

    @Test
    void testTablesPage_whenTheWorkbenchTurnsDarkWhileTheEditorIsOpen_darkensItsGridsOnActivation()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final NatTable natTable = (NatTable) tablesPage.getTabFolder().getSelection().getControl();
            final Color black = new Color(natTable.getDisplay(), 0, 0, 0);
            try
            {
                final Color backgroundBefore = bodyBackground(natTable);
                tablesPage.getControl().setBackground(black);

                editor.handleWindowActivated(editor.getEditorSite().getWorkbenchWindow());

                final Color backgroundAfter = bodyBackground(natTable);
                assertThat(List.of(brightness(backgroundBefore) > 128, brightness(backgroundAfter) < 128))
                        .as("The grid of an open editor must take the dark theme of the workbench when the "
                                + "editor is activated again.")
                        .containsExactly(true, true);
            }
            finally
            {
                black.dispose();
            }
        }
    }

    private static Color bodyBackground(final NatTable natTable)
    {
        final IStyle style = natTable.getConfigRegistry().getConfigAttribute(CellConfigAttributes.CELL_STYLE,
                DisplayMode.NORMAL);
        return style.getAttributeValue(CellStyleAttributes.BACKGROUND_COLOR);
    }

    private static int brightness(final Color color)
    {
        return (color.getRed() + color.getGreen() + color.getBlue()) / 3;
    }

    @Test
    void testTablesPage_whenDatasetHasNoTables_showsTheNoTablesStateWithTheButtonEnabled() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset/>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.isShowingNoTablesState())
                    .as("A dataset without tables must show the no-tables state.").isTrue();
            assertThat(tablesPage.getAddTableButton().getEnabled())
                    .as("The Add Table button must be enabled for an editable dataset.").isTrue();
        }
    }

    @Test
    void testTablesPage_whenATableIsAddedToAnEmptyDataset_showsTheTabFolderAgain() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset/>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();

            editor.getDatasetDocument().addTable("USERS", List.of());

            assertThat(tablesPage.isShowingNoTablesState())
                    .as("Adding a table must leave the no-tables state.").isFalse();
            assertThat(tablesPage.getTabFolder().getItemCount()).as("Adding a table must show its tab.")
                    .isEqualTo(1);
        }
    }

    @Test
    void testTablesPage_whenNoTablesStateIsReadOnly_disablesTheAddTableButton() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor =
                    (FlatXmlDatasetEditor) workspace.openReadOnlyExternalFile("<dataset/>");
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.isShowingNoTablesState())
                    .as("A read-only dataset without tables must still show the no-tables state.").isTrue();
            assertThat(tablesPage.getAddTableButton().getEnabled())
                    .as("A read-only dataset must disable the Add Table button.").isFalse();
        }
    }

    @Test
    void testRefreshScheduling_whenTablesPageIsNotActive_refreshesOnlyOnActivation() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            tablesPage.deactivate();

            final ITextEditor sourceEditor = editor.getSourceEditor();
            sourceEditor.getDocumentProvider().getDocument(sourceEditor.getEditorInput()).replace(0, 0,
                    "<!--x-->");
            UiTestWorkspace.processEvents();

            assertThat(editor.getDatasetDocument().isStale())
                    .as("A source change while the Tables page is inactive must not refresh immediately.")
                    .isTrue();

            tablesPage.activate();

            assertThat(editor.getDatasetDocument().isStale())
                    .as("Activating the Tables page must refresh the stale model.").isFalse();
        }
    }

    @Test
    void testActivate_whenTheTextChangedWhileInactiveButTheSourceSelectionDidNotMove_refreshesTheModel()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            tablesPage.selectRegion(0, 0, 1, 1);
            tablesPage.deactivate();
            final IDocument document = sourceDocument(editor);
            document.replace(document.getLength(), 0, "<!--x-->");
            UiTestWorkspace.processEvents();

            tablesPage.activate();

            assertThat(editor.getDatasetDocument().isStale())
                    .as("Activating the Tables page must refresh the model of a text that changed while it "
                            + "was inactive, also when the selection of the Source page stayed where the "
                            + "page left it.")
                    .isFalse();
        }
    }

    @Test
    void testActivate_whenTheTablesPageIsActive_activatesTheContextAndHandlers() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IContextService contextService =
                    editor.getEditorSite().getService(IContextService.class);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);

            assertThat(contextService.getActiveContextIds())
                    .as("Opening on the Tables page must activate its context.")
                    .contains(TABLES_PAGE_CONTEXT_ID);
            assertThatCode(() -> handlerService.executeCommand(DatasetCommandIds.INSERT_ROW_ABOVE, null))
                    .as("The Tables page's command handlers must be active.")
                    .doesNotThrowAnyException();

            editor.showOnSourcePage(0, 0);
            UiTestWorkspace.processEvents();

            assertThat(contextService.getActiveContextIds())
                    .as("Switching to the Source page must deactivate the Tables page's context.")
                    .doesNotContain(TABLES_PAGE_CONTEXT_ID);
        }
    }

    @Test
    void testInsertRowBelowAndDeleteRows_throughTheirCommands_selectTheRowAtTheirPosition()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            tablesPage.selectRegion(1, 0, 1, 1);

            handlerService.executeCommand(DatasetCommandIds.INSERT_ROW_BELOW, null);

            assertThat(tablesPage.getSelection())
                    .as("Insert Row Below must select the new row's cell in the anchor column.")
                    .isEqualTo(new GridSelection("USERS", 3, 2, 1, 1, List.of(1), List.of(1), false));

            tablesPage.selectRegion(0, 0, 2, 2);
            handlerService.executeCommand(DatasetCommandIds.DELETE_ROWS, null);

            assertThat(tablesPage.getSelection())
                    .as("Delete Rows must select the row that takes the place of the deleted ones.")
                    .isEqualTo(new GridSelection("USERS", 1, 2, 0, 0, List.of(0), List.of(0), false));
        }
    }

    @Test
    void testDeleteHandler_withWholeRowsSelected_deletesTheRows() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\" NAME=\"A\"/>"
                    + "<USERS ID=\"2\" NAME=\"B\"/><USERS ID=\"3\" NAME=\"C\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            tablesPage.selectRegion(0, 0, 2, 2);

            assertThat(tablesPage.getSelection().wholeRowsSelected())
                    .as("Selecting every column of two rows must select them in full.").isTrue();

            tablesPage.getGlobalActionHandler(ActionFactory.DELETE.getId()).run();

            assertThat(editor.getDatasetDocument().getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("Delete with whole rows selected must delete the rows, not fail to make them NULL.")
                    .containsExactly(List.of("3", "C"));
        }
    }

    @Test
    void testDeleteHandler_withACellSelected_makesTheCellNull() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            tablesPage.selectRegion(1, 1, 1, 1);

            tablesPage.getGlobalActionHandler(ActionFactory.DELETE.getId()).run();

            assertThat(editor.getDatasetDocument().getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("Delete with part of a row selected must only make the cell NULL.")
                    .containsExactly(List.of("1", "A"), Arrays.asList("2", null));
        }
    }

    @Test
    void testDeleteHandler_withEveryRowSelected_keepsTheColumnsSoThatARowCanBeInserted() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            tablesPage.selectRegion(0, 0, 2, 2);

            tablesPage.getGlobalActionHandler(ActionFactory.DELETE.getId()).run();

            final DatasetTable emptied = datasetDocument.getModel().findTable("USERS").orElseThrow();
            assertThat(emptied.getColumns())
                    .as("Deleting every row must leave the table its columns, as pending ones.")
                    .containsExactly(new DatasetColumn("ID", false, false, true),
                            new DatasetColumn("NAME", false, false, true));
            assertThat(tablesPage.getSelection().columnCount())
                    .as("The grid must still show both columns.").isEqualTo(2);

            handlerService.executeCommand(DatasetCommandIds.INSERT_ROW_BELOW, null);

            final DatasetTable refilled = datasetDocument.getModel().findTable("USERS").orElseThrow();
            assertThat(refilled.getRows()).extracting(row -> row.getValues())
                    .as("A row must be insertable into the table that has no rows.")
                    .containsExactly(Arrays.asList("", null));
        }
    }

    @Test
    void testMoveRowsUp_throughItsCommand_keepsTheMovedRowsSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><T A=\"1\"/><T A=\"2\"/><T A=\"3\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            tablesPage.selectRegion(0, 1, 1, 2);

            handlerService.executeCommand(DatasetCommandIds.MOVE_ROWS_UP, null);

            assertThat(tablesPage.getSelection())
                    .as("Move Rows Up must keep the moved rows selected, so that they can move again.")
                    .isEqualTo(new GridSelection("T", 3, 1, 0, 0, List.of(0, 1), List.of(0), true));
        }
    }

    @Test
    void testMoveColumnsRight_throughItsCommand_keepsTheMovedColumnSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><T A=\"1\" B=\"2\" C=\"3\"/><T A=\"4\" B=\"5\" C=\"6\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            tablesPage.selectRegion(0, 0, 1, 2);

            handlerService.executeCommand(DatasetCommandIds.MOVE_COLUMNS_RIGHT, null);

            assertThat(sourceDocument(editor).get()).as("A must move past B in both rows.").isEqualTo(
                    "<dataset><T B=\"2\" A=\"1\" C=\"3\"/><T B=\"5\" A=\"4\" C=\"6\"/></dataset>");
            assertThat(tablesPage.getSelection())
                    .as("Move Columns Right must keep the moved column selected, so that it can move again.")
                    .isEqualTo(new GridSelection("T", 2, 3, 1, 0, List.of(0, 1), List.of(1), false));
        }
    }

    @Test
    void testMoveRowsDown_withColumnsThatHaveAGapSelected_leavesTheColumnInTheGapOutOfTheNextCommand()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/>"
                            + "<T A=\"5\" B=\"6\" C=\"7\" D=\"8\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(0, 0), new Point(2, 0));

            handlerService.executeCommand(DatasetCommandIds.MOVE_ROWS_DOWN, null);
            handlerService.executeCommand(DatasetCommandIds.SET_NULL, null);

            assertThat(sourceDocument(editor).get())
                    .as("Set to NULL must change A and C of the moved row, which were selected, and not B.")
                    .isEqualTo("<dataset><T A=\"5\" B=\"6\" C=\"7\" D=\"8\"/><T B=\"2\" D=\"4\"/></dataset>");
        }
    }

    @Test
    void testMoveRowsDown_withADifferentCellSelectedInEachRow_keepsExactlyThoseCellsSelected()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openThreeRows(workspace);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(1, 0), new Point(0, 1));

            handlerService.executeCommand(DatasetCommandIds.MOVE_ROWS_DOWN, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("B of the first row and A of the second must stay selected, one row further down.")
                    .containsExactlyInAnyOrder(new Point(1, 1), new Point(0, 2));
            assertThat(anchorOf(editor)).as("The anchor must be on the first selected cell.")
                    .isEqualTo(new Point(1, 1));
        }
    }

    @Test
    void testDuplicateRows_withACellSelectedInRowsThatAreNotAdjacent_selectsTheSameCellsOfTheCopies()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openThreeRows(workspace);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(0, 0), new Point(2, 0), new Point(2, 2));

            handlerService.executeCommand(DatasetCommandIds.DUPLICATE_ROWS, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("A and C of the first copy and C of the second must be selected.")
                    .containsExactlyInAnyOrder(new Point(0, 3), new Point(2, 3), new Point(2, 4));
        }
    }

    @Test
    void testMoveColumnsRight_withRowsThatHaveAGapSelected_keepsExactlyThoseCellsSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openThreeRows(workspace);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(0, 0), new Point(0, 2));

            handlerService.executeCommand(DatasetCommandIds.MOVE_COLUMNS_RIGHT, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("The row in the gap must stay out of the selection.")
                    .containsExactlyInAnyOrder(new Point(1, 0), new Point(1, 2));
        }
    }

    @Test
    void testMoveColumnsRight_withADifferentCellSelectedInEveryRow_keepsExactlyThoseCellsSelected()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openThreeRows(workspace);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(0, 0), new Point(1, 1), new Point(0, 2));

            handlerService.executeCommand(DatasetCommandIds.MOVE_COLUMNS_RIGHT, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("A cell in every row does not make whole columns.")
                    .containsExactlyInAnyOrder(new Point(1, 0), new Point(2, 1), new Point(1, 2));
        }
    }

    @Test
    void testMoveRowsUp_whenTheMoveChangesTheColumnOrder_keepsTheSameCellsSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><T A=\"1\"/><T A=\"2\" C=\"c\"/><T A=\"3\" D=\"d\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(2, 2));

            handlerService.executeCommand(DatasetCommandIds.MOVE_ROWS_UP, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("D of the moved row must stay selected, at its new index.")
                    .containsExactly(new Point(1, 1));
        }
    }

    @Test
    void testMoveRowsUp_whenTheMoveSeparatesTwoSelectedColumns_keepsTheCellsOfBothSelected() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><T A=\"1\"/>"
                    + "<T A=\"2\" B=\"b\" C=\"c\"/><T A=\"3\" C=\"c\" D=\"d\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            editor.getTablesPage().selectRegion(1, 2, 2, 1);

            handlerService.executeCommand(DatasetCommandIds.MOVE_ROWS_UP, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("The columns are A, C, D, and B now, and D must stay out of the selection.")
                    .containsExactlyInAnyOrder(new Point(1, 1), new Point(3, 1));
        }
    }

    @Test
    void testCellEdit_thatChangesTheColumnOrder_continuesInTheSameColumn() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><T ID=\"1\"/><T ID=\"2\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            editor.getDatasetDocument().addColumn("T", "NAME");
            editor.getDatasetDocument().addColumn("T", "CITY");
            selectCells(editor, new Point(2, 0));

            typeAndPressEnter(editor, 'x');
            typeAndPressEnter(editor, 'y');

            assertThat(sourceDocument(editor).get()).as("Both values must go to CITY.")
                    .isEqualTo("<dataset><T ID=\"1\" CITY=\"x\"/><T ID=\"2\" CITY=\"y\"/></dataset>");
        }
    }

    @Test
    void testDeleteRows_thatChangesTheColumnOrder_selectsACellOfTheSameColumn() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><T A=\"1\"/><T A=\"2\" C=\"c\"/>"
                    + "<T A=\"3\" D=\"d\"/><T A=\"4\" C=\"e\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            selectCells(editor, new Point(1, 1));

            handlerService.executeCommand(DatasetCommandIds.DELETE_ROWS, null);

            assertThat(editor.getTablesPage().getSelectedCellPositions())
                    .as("The selection must stay in its column, C, which comes after D now.")
                    .containsExactly(new Point(2, 1));
        }
    }

    private static FlatXmlDatasetEditor openThreeRows(final UiTestWorkspace workspace) throws Exception
    {
        final IFile file = workspace.createFile("dataset.xml", "<dataset><T A=\"1\" B=\"2\" C=\"3\"/>"
                + "<T A=\"4\" B=\"5\" C=\"6\"/><T A=\"7\" B=\"8\" C=\"9\"/></dataset>");
        return (FlatXmlDatasetEditor) workspace.open(file);
    }

    /**
     * Types a character over the value of the selected cell, and presses Enter, which selects the cell below.
     */
    private static void typeAndPressEnter(final FlatXmlDatasetEditor editor, final char character)
    {
        final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();
        final NatTable natTable = (NatTable) tabFolder.getSelection().getControl();
        natTable.doCommand(new EditSelectionCommand(natTable, natTable.getConfigRegistry(), character));
        natTable.getActiveCellEditor().commit(MoveDirectionEnum.DOWN);
        UiTestWorkspace.processEvents();
    }

    /**
     * Selects cells of the active grid the way that clicks with Ctrl do, after giving the page a size,
     * because a grid without one shows no cell to click.
     *
     * @param cells The cells, as points of the column index and the row index.
     */
    private static void selectCells(final FlatXmlDatasetEditor editor, final Point... cells)
    {
        final Composite page = (Composite) editor.getTablesPage().getControl();
        page.setSize(800, 600);
        page.layout(true, true);
        UiTestWorkspace.processEvents();
        final CTabFolder tabFolder = editor.getTablesPage().getTabFolder();
        final NatTable natTable = (NatTable) tabFolder.getSelection().getControl();
        boolean addToSelection = false;
        for (final Point cell : cells)
        {
            // The headers are the grid's column 0 and row 0.
            natTable.doCommand(
                    new SelectCellCommand(natTable, cell.x + 1, cell.y + 1, false, addToSelection));
            addToSelection = true;
        }
    }

    private static Point anchorOf(final FlatXmlDatasetEditor editor)
    {
        final GridSelection selection = editor.getTablesPage().getSelection();
        return new Point(selection.anchorColumnIndex(), selection.anchorRowIndex());
    }

    @Test
    void testGlobalActionHandler_undoAfterAGridEdit_restoresTheTextAndRedoReappliesIt() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String originalText = "<dataset><USERS ID=\"1\" NAME=\"Alice\"/></dataset>";
            final IFile file = workspace.createFile("dataset.xml", originalText);
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IDocument document = sourceDocument(editor);

            datasetDocument.setCells("USERS", List.of(new CellChange(0, "NAME", "Carol")));
            UiTestWorkspace.processEvents();

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(document.get()).as("Undo must restore the original text.")
                    .isEqualTo(originalText);
            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows().get(0)
                    .getValue(1)).as("Undo must restore the grid's model value.").isEqualTo("Alice");

            tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId()).run();
            UiTestWorkspace.processEvents();

            assertThat(document.get()).as("Redo must reapply the edit.")
                    .isEqualTo("<dataset><USERS ID=\"1\" NAME=\"Carol\"/></dataset>");
            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows().get(0)
                    .getValue(1)).as("Redo must restore the grid's model value.").isEqualTo("Carol");
        }
    }

    @Test
    void testGlobalActionHandler_afterAGridEdit_undoAndRedoShowWhatTheSourcePagesActionsShow()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"Alice\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final ITextEditor sourceEditor = editor.getSourceEditor();
            final IAction undo = tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId());
            final IAction redo = tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId());
            final IAction sourceUndo = sourceEditor.getAction(ITextEditorActionConstants.UNDO);
            final IAction sourceRedo = sourceEditor.getAction(ITextEditorActionConstants.REDO);
            final String undoTextBeforeTheEdit = undo.getText();

            editor.getDatasetDocument().setCells("USERS", List.of(new CellChange(0, "NAME", "Carol")));
            UiTestWorkspace.processEvents();

            assertThat(List.of(undo.getText(), undo.getToolTipText(), undo.isEnabled()))
                    .as("After an edit, undo must show what the Source page's undo shows.")
                    .containsExactly(sourceUndo.getText(), sourceUndo.getToolTipText(), true);
            assertThat(undo.getText()).as("After an edit, undo must name the operation that it undoes.")
                    .isNotEqualTo(undoTextBeforeTheEdit);

            undo.run();
            UiTestWorkspace.processEvents();

            assertThat(List.of(redo.getText(), redo.getToolTipText(), redo.isEnabled()))
                    .as("After an undo, redo must show what the Source page's redo shows.")
                    .containsExactly(sourceRedo.getText(), sourceRedo.getToolTipText(), true);
        }
    }

    @Test
    void testGlobalActionHandler_afterAddColumnAndItsUndo_undoAndRedoNameThePendingColumnOperation()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final IAction undo = tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId());
            final IAction redo = tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId());

            editor.getDatasetDocument().addColumn("USERS", "EXTRA");
            UiTestWorkspace.processEvents();
            final String undoText = undo.getText();
            undo.run();
            UiTestWorkspace.processEvents();
            final String redoText = redo.getText();

            assertThat(List.of(undoText, redoText))
                    .as("Undo and redo must name the operation that they undo and redo: the label of the "
                            + "operation that the document's history holds.")
                    .allSatisfy(text -> assertThat(text).contains("Add pending column"));
        }
    }

    @Test
    void testGlobalActionHandler_undoFromTheSourcePage_undoesATablesPageEditTooBecauseHistoryIsShared()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String originalText = "<dataset><USERS ID=\"1\" NAME=\"Alice\"/></dataset>";
            final IFile file = workspace.createFile("dataset.xml", originalText);
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final ITextEditor sourceEditor = editor.getSourceEditor();
            final IDocument document = sourceDocument(editor);

            datasetDocument.setCells("USERS", List.of(new CellChange(0, "NAME", "Carol")));
            UiTestWorkspace.processEvents();

            sourceEditor.getAction(ITextEditorActionConstants.UNDO).run();
            UiTestWorkspace.processEvents();

            assertThat(document.get())
                    .as("The Source page's undo action must undo a Tables-page edit: they share one history.")
                    .isEqualTo(originalText);
        }
    }

    @Test
    void testGlobalActionHandler_afterUndoThenRedoOfAGridEdit_updatesEnablementAtEachStep() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String originalText = "<dataset><USERS ID=\"1\" NAME=\"Alice\"/></dataset>";
            final IFile file = workspace.createFile("dataset.xml", originalText);
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IAction undo = tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId());
            final IAction redo = tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId());

            datasetDocument.setCells("USERS", List.of(new CellChange(0, "NAME", "Carol")));
            UiTestWorkspace.processEvents();
            undo.run();
            UiTestWorkspace.processEvents();

            assertThat(redo.isEnabled()).as("Redo must become enabled right after Undo runs.").isTrue();

            redo.run();
            UiTestWorkspace.processEvents();

            assertThat(undo.isEnabled()).as("Undo must become enabled right after Redo runs.").isTrue();
        }
    }

    @Test
    void testGlobalActionHandler_afterAddColumnThenItsUndo_updatesEnablementAtEachStep() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IAction undo = tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId());
            final IAction redo = tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId());

            datasetDocument.addColumn("USERS", "EXTRA");
            UiTestWorkspace.processEvents();

            assertThat(undo.isEnabled())
                    .as("Adding a pending column must enable Undo even though it changes no text.").isTrue();

            undo.run();
            UiTestWorkspace.processEvents();

            assertThat(redo.isEnabled())
                    .as("Undoing a pending-column operation must enable Redo.").isTrue();
        }
    }

    @Test
    void testGlobalActionHandler_undoAndRedoOfARowInsert_refreshTheModelBeforeTheyReturn() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"Alice\"/><USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            datasetDocument.insertRows("USERS", 1, List.of(List.of("9", "Zed")));
            UiTestWorkspace.processEvents();

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();

            assertThat(datasetDocument.isStale())
                    .as("Undo must bring the model up to date before it returns, not leave that to a "
                            + "queued runnable.")
                    .isFalse();
            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("The model must show the rows that the undo left.")
                    .containsExactly(List.of("1", "Alice"), List.of("2", "Bob"));

            tablesPage.getGlobalActionHandler(ActionFactory.REDO.getId()).run();

            assertThat(datasetDocument.isStale())
                    .as("Redo must bring the model up to date before it returns, not leave that to a "
                            + "queued runnable.")
                    .isFalse();
            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("The model must show the rows that the redo brought back.")
                    .containsExactly(List.of("1", "Alice"), List.of("9", "Zed"), List.of("2", "Bob"));
        }
    }

    @Test
    void testTablesPage_whenFillDownFollowsAnUndoOfARowInsertBeforeEventsRun_actsOnTheUndoneRows()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\" NAME=\"Alice\"/>"
                    + "<USERS ID=\"2\" NAME=\"Bob\"/><USERS ID=\"3\" NAME=\"Carol\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            datasetDocument.insertRows("USERS", 1, List.of(List.of("9", "Zed")));
            UiTestWorkspace.processEvents();
            tablesPage.selectRegion(1, 1, 1, 2);

            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();
            handlerService.executeCommand(DatasetCommandIds.FILL_DOWN, null);

            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("A Fill Down that is already queued behind an undo must act on the rows that the "
                            + "undo left, not copy the value of the row that it removed.")
                    .containsExactly(List.of("1", "Alice"), List.of("2", "Alice"), List.of("3", "Carol"));
        }
    }

    @Test
    void testTablesPage_whenFillDownFollowsAChangeOfTheTextBeforeEventsRun_actsOnTheChangedText()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\" NAME=\"Alice\"/>"
                    + "<USERS ID=\"2\" NAME=\"Bob\"/><USERS ID=\"3\" NAME=\"Carol\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();
            final IHandlerService handlerService =
                    editor.getEditorSite().getService(IHandlerService.class);
            UiTestWorkspace.processEvents();
            tablesPage.selectRegion(1, 0, 1, 2);
            final IDocument document = sourceDocument(editor);

            document.replace(document.get().indexOf("Alice"), "Alice".length(), "Zed");
            handlerService.executeCommand(DatasetCommandIds.FILL_DOWN, null);

            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows())
                    .extracting(row -> row.getValues())
                    .as("A Fill Down that runs before the page has refreshed from a change of the text must "
                            + "copy the value that the text has now, not the one that it had.")
                    .containsExactly(List.of("1", "Zed"), List.of("2", "Zed"), List.of("3", "Carol"));
        }
    }

    @Test
    void testTablesPage_whileACellEditorIsOpen_leavesTheKeysOfTheGridCommandsToTheEditor() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final Composite page = (Composite) tablesPage.getControl();
            page.setSize(800, 600);
            page.layout(true, true);
            UiTestWorkspace.processEvents();
            final NatTable natTable = (NatTable) tablesPage.getTabFolder().getSelection().getControl();
            final IContextService contextService = editor.getEditorSite().getService(IContextService.class);
            tablesPage.selectRegion(1, 1, 1, 1);
            final boolean activeBeforeEditing =
                    contextService.getActiveContextIds().contains(TABLES_PAGE_CONTEXT_ID);

            natTable.doCommand(new EditSelectionCommand(natTable, natTable.getConfigRegistry()));
            final boolean activeWhileEditing =
                    contextService.getActiveContextIds().contains(TABLES_PAGE_CONTEXT_ID);
            natTable.commitAndCloseActiveCellEditor();
            final boolean activeAfterEditing =
                    contextService.getActiveContextIds().contains(TABLES_PAGE_CONTEXT_ID);

            assertThat(tablesPage.hasActiveCellEditor()).as("The editor must be closed again.").isFalse();
            assertThat(List.of(activeBeforeEditing, activeWhileEditing, activeAfterEditing))
                    .as("The key bindings of the grid commands must be active, give way to an open cell "
                            + "editor, which would not get Ctrl+Delete and the other keys that they use "
                            + "otherwise, and come back when it closes.")
                    .containsExactly(true, false, true);
        }
    }

    @Test
    void testTablesPage_afterManySwitchesBetweenThePages_addsNoListenerToItsActionsEachTime() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml", "<dataset><USERS ID=\"1\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final IAction action = insertRowAboveAction(editor);
            showTheSourcePageAndThenTheTablesPage(editor);
            final int listenersAfterOneRoundTrip = propertyChangeListenerCount(action);

            for (int round = 0; round < 4; round++)
            {
                showTheSourcePageAndThenTheTablesPage(editor);
            }

            assertThat(propertyChangeListenerCount(action))
                    .as("A handler that stays attached to its action once the page is left adds a listener "
                            + "each time the Tables page comes back, and the action tells all of them about "
                            + "each change.")
                    .isEqualTo(listenersAfterOneRoundTrip);
        }
    }

    @Test
    void testTablesPage_afterTheEditorInputChanges_undoesAndRefreshesWithTheNewDocument() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String originalText = "<dataset><USERS ID=\"1\" NAME=\"Alice\"/></dataset>";
            final IEditorPart otherEditor =
                    workspace.open(workspace.createFile("saved-as.xml", originalText));
            final IEditorInput savedAsInput = otherEditor.getEditorInput();
            PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage()
                    .closeEditor(otherEditor, false);
            final FlatXmlDatasetEditor editor =
                    (FlatXmlDatasetEditor) workspace.open(workspace.createFile("dataset.xml", originalText));
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();

            editor.getSourceEditor().setInput(savedAsInput);
            UiTestWorkspace.processEvents();
            final IDocument newDocument = sourceDocument(editor);
            datasetDocument.setCells("USERS", List.of(new CellChange(0, "NAME", "Carol")));
            tablesPage.getGlobalActionHandler(ActionFactory.UNDO.getId()).run();

            assertThat(newDocument.get()).as("Undo on the Tables page must undo the new document's edit.")
                    .isEqualTo(originalText);

            newDocument.replace(newDocument.get().indexOf("Alice"), "Alice".length(), "Dave");
            UiTestWorkspace.processEvents();

            assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows().get(0)
                    .getValue(1)).as("A change to the new document must refresh the Tables page.")
                    .isEqualTo("Dave");
        }
    }

    @Test
    void testTablesPage_whenOpened_selectsTheFirstCellOfTheFirstTable() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.getSelection())
                    .as("Opening a dataset must select the first cell of the first table.")
                    .isEqualTo(new GridSelection("USERS", 2, 2, 0, 0, List.of(0), List.of(0), false));
        }
    }

    @Test
    void testTablesPage_whenATableHasNoRows_hasNoInitialSelection() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<!DOCTYPE dataset [\n<!ELEMENT dataset (ORDERS*)>\n<!ELEMENT ORDERS EMPTY>\n"
                            + "<!ATTLIST ORDERS ID CDATA #REQUIRED>\n]>\n<dataset>\n</dataset>\n");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();

            assertThat(tablesPage.getSelection())
                    .as("A table without rows must start with no cell selected.")
                    .isEqualTo(new GridSelection("ORDERS", 0, 1, -1, -1, List.of(), List.of(), false));
        }
    }

    @Test
    void testTablesPage_whenTheTextLosesARowDuringACellEdit_closesTheCellEditorWithoutWritingItsValue()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\" NAME=\"A\"/><USERS ID=\"2\" NAME=\"B\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final Composite page = (Composite) tablesPage.getControl();
            page.setSize(800, 600);
            page.layout(true, true);
            UiTestWorkspace.processEvents();
            final NatTable natTable = (NatTable) tablesPage.getTabFolder().getSelection().getControl();
            tablesPage.selectRegion(1, 1, 1, 1);
            natTable.doCommand(new EditSelectionCommand(natTable, natTable.getConfigRegistry()));
            natTable.getActiveCellEditor().setEditorValue("Zed");
            final String reloadedText = "<dataset><USERS ID=\"2\" NAME=\"B\"/></dataset>";

            sourceDocument(editor).set(reloadedText);
            UiTestWorkspace.processEvents();

            assertThat(tablesPage.hasActiveCellEditor())
                    .as("A reload that removes a row must close the editor, whose cell is another row now.")
                    .isFalse();
            natTable.commitAndCloseActiveCellEditor();
            UiTestWorkspace.processEvents();
            assertThat(sourceDocument(editor).get())
                    .as("The cancelled value must not land in the reloaded text.").isEqualTo(reloadedText);
        }
    }

    @Test
    void testCellEdit_whenAReloadSwapsTheRows_closesTheCellEditorWithoutWritingItsValue() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openTwoUsersAndEditTheSecondName(workspace, "Zed");
            final String reloadedText =
                    "<dataset><USERS ID=\"2\" NAME=\"Bob\"/><USERS ID=\"1\" NAME=\"Alice\"/></dataset>";

            sourceDocument(editor).set(reloadedText);
            UiTestWorkspace.processEvents();
            final boolean isEditorOpen = editor.getTablesPage().hasActiveCellEditor();
            commitCellEditor(editor);

            assertThat(isEditorOpen).as("The cell of the editor belongs to Alice now, so it must close.")
                    .isFalse();
            assertThat(sourceDocument(editor).get())
                    .as("The value was meant for Bob, who is in another row now.").isEqualTo(reloadedText);
        }
    }

    @Test
    void testCellEdit_whenAReloadChangesAnotherRow_keepsTheCellEditorOpen() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final FlatXmlDatasetEditor editor = openTwoUsersAndEditTheSecondName(workspace, "Zed");

            sourceDocument(editor).set(
                    "<dataset><USERS ID=\"1\" NAME=\"Alicia\"/><USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
            UiTestWorkspace.processEvents();
            final boolean isEditorOpen = editor.getTablesPage().hasActiveCellEditor();
            commitCellEditor(editor);

            assertThat(isEditorOpen).as("Bob's row is the same, so the user must be able to go on.").isTrue();
            assertThat(sourceDocument(editor).get()).as("The value must go to Bob.").isEqualTo(
                    "<dataset><USERS ID=\"1\" NAME=\"Alicia\"/><USERS ID=\"2\" NAME=\"Zed\"/></dataset>");
        }
    }

    private static FlatXmlDatasetEditor openTwoUsersAndEditTheSecondName(final UiTestWorkspace workspace,
            final String newName) throws Exception
    {
        final IFile file = workspace.createFile("dataset.xml",
                "<dataset><USERS ID=\"1\" NAME=\"Alice\"/><USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
        final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
        selectCells(editor, new Point(1, 1));
        final NatTable natTable = activeGridOf(editor);
        natTable.doCommand(new EditSelectionCommand(natTable, natTable.getConfigRegistry()));
        natTable.getActiveCellEditor().setEditorValue(newName);
        return editor;
    }

    private static void commitCellEditor(final FlatXmlDatasetEditor editor)
    {
        activeGridOf(editor).commitAndCloseActiveCellEditor();
        UiTestWorkspace.processEvents();
    }

    private static NatTable activeGridOf(final FlatXmlDatasetEditor editor)
    {
        return (NatTable) editor.getTablesPage().getTabFolder().getSelection().getControl();
    }

    private static IAction insertRowAboveAction(final FlatXmlDatasetEditor editor)
    {
        final MenuManager menu = new MenuManager();
        editor.getTablesPage().fillContextMenu(menu, GridRegion.BODY);
        for (final IContributionItem item : menu.getItems())
        {
            if (item instanceof final ActionContributionItem actionItem
                    && actionItem.getAction() instanceof InsertRowAboveAction)
            {
                return actionItem.getAction();
            }
        }
        throw new AssertionError("The menu of the body has no Insert Row Above action.");
    }

    private static void showTheSourcePageAndThenTheTablesPage(final FlatXmlDatasetEditor editor)
    {
        editor.showOnSourcePage(0, 0);
        UiTestWorkspace.processEvents();
        final CTabFolder pages = (CTabFolder) editor.getTablesPage().getControl().getParent();
        final CTabItem tablesTab = pages.getItem(0);
        pages.setSelection(tablesTab);
        final Event click = new Event();
        click.item = tablesTab;
        pages.notifyListeners(SWT.Selection, click);
        UiTestWorkspace.processEvents();
    }

    /**
     * Counts the listeners that an action keeps in its list of them, which JFace offers no way to read, so
     * the list is found by its type.
     */
    private static int propertyChangeListenerCount(final IAction action) throws IllegalAccessException
    {
        for (Class<?> type = action.getClass(); type != null; type = type.getSuperclass())
        {
            for (final Field field : type.getDeclaredFields())
            {
                if (ListenerList.class.isAssignableFrom(field.getType()))
                {
                    field.setAccessible(true);
                    return ((ListenerList<?>) field.get(action)).size();
                }
            }
        }
        throw new AssertionError("The action has no list of listeners that the test could count.");
    }

    private static IDocument sourceDocument(final FlatXmlDatasetEditor editor)
    {
        final ITextEditor sourceEditor = editor.getSourceEditor();
        return sourceEditor.getDocumentProvider().getDocument(sourceEditor.getEditorInput());
    }

    @Test
    void testProblemDisplay_endToEnd_decoratesTheTabListsTheProblemAndSelectsTheCellOnDoubleClick()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("dataset.xml",
                    "<dataset><USERS ID=\"1\"/><USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final FlatXmlDatasetDocument datasetDocument = editor.getDatasetDocument();

            assertThat(tablesPage.getTabFolder().getItem(0).getImage())
                    .as("A table with a problem must show a warning or error image on its tab.")
                    .isNotNull();
            assertThat(tablesPage.getProblemsSection().getControl().getVisible())
                    .as("A dataset with a problem must show the problems section.").isTrue();
            assertThat(tablesPage.getProblemsSection().getHeaderText())
                    .as("The header must count the problems.").isEqualTo("Problems (1)");

            final DatasetProblem problem = datasetDocument.getModel().getProblems().get(0);
            tablesPage.selectProblem(problem);

            assertThat(tablesPage.getTabFolder().getSelectionIndex())
                    .as("Selecting the problem must select its table's tab.").isEqualTo(0);
            assertThat(tablesPage.getSelection().anchorColumnIndex())
                    .as("Selecting the problem must select its column.").isEqualTo(1);
            assertThat(tablesPage.getSelection().anchorRowIndex())
                    .as("Selecting the problem must select its row.").isEqualTo(problem.rowIndex());

            datasetDocument.setCells("USERS", List.of(new CellChange(0, "NAME", "Alice")));
            UiTestWorkspace.processEvents();

            assertThat(datasetDocument.getModel().getProblems())
                    .as("Fixing the first row must remove the problem.").isEmpty();
            assertThat(tablesPage.getProblemsSection().getControl().getVisible())
                    .as("With no problems, the problems section must hide again.").isFalse();
            assertThat(tablesPage.getTabFolder().getItem(0).getImage())
                    .as("With no problems, the tab image must clear.").isNull();
        }
    }

    @Test
    void testSelectProblem_whenTheProblemHasATableButNoColumn_revealsItsTextOnTheSourcePage()
            throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final String text = "<dataset><ORDERS ID=\"1\"/><USERS ID=\"1\"/><USERS/></dataset>";
            final IFile file = workspace.createFile("dataset.xml", text);
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
            final TablesPage tablesPage = editor.getTablesPage();
            final DatasetProblem problem = editor.getDatasetDocument().getModel().getProblems().get(0);

            tablesPage.selectProblem(problem);
            UiTestWorkspace.processEvents();

            final ITextSelection selection =
                    (ITextSelection) editor.getSourceEditor().getSelectionProvider().getSelection();
            assertThat(List.of(problem.code(), editor.isSourcePageActive(),
                    tablesPage.getTabFolder().getSelection().getText(), selection.getOffset(),
                    selection.getLength()))
                    .as("A redundant empty element has a table and no column, so double-clicking it must "
                            + "show its text on the Source page, with its table's tab selected for the way "
                            + "back.")
                    .containsExactly(ProblemCode.REDUNDANT_EMPTY_ELEMENT, true, "USERS",
                            text.indexOf("<USERS/>"), "<USERS/>".length());
        }
    }

    @Test
    void testProblemDisplay_whenFileIsBlank_hidesTheProblemsSection() throws Exception
    {
        try (UiTestWorkspace workspace = new UiTestWorkspace())
        {
            final IFile file = workspace.createFile("blank.xml", "");
            final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.openInDatasetEditor(file);

            assertThat(editor.getTablesPage().getProblemsSection().getControl().getVisible())
                    .as("A blank file must not list its missing root element, as the blank state "
                            + "explains it.")
                    .isFalse();
        }
    }

    /**
     * Captures the Tables page for a handful of states as PNGs under {@code target/screenshots}, for visual
     * review after a build. Each case asserts that its image was saved and is not empty; the value is the
     * image itself, so review the PNGs after changing anything these states render. The build directory comes
     * from the {@code dbunit.build.directory} system property that the bundle's pom.xml sets; without it, as
     * in a PDE JUnit launch, the images go to a temporary directory. The group closes the intro for the
     * captures and opens it again afterwards, so that the test classes that run after it find the workbench
     * as they would without it, and the other tests of the page are not affected by the closed intro.
     */
    @Nested
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    class Screenshots
    {
        private static final String BUILD_DIRECTORY_PROPERTY = "dbunit.build.directory";

        private boolean introClosed;

        private boolean introWasInStandby;

        private Path screenshotDirectory;

        @BeforeAll
        void closeIntro()
        {
            final IWorkbench workbench = PlatformUI.getWorkbench();
            final IIntroManager introManager = workbench.getIntroManager();
            final IIntroPart intro = introManager.getIntro();
            if (intro != null)
            {
                introWasInStandby = introManager.isIntroStandby(intro);
                introClosed = introManager.closeIntro(intro);
            }
            UiTestWorkspace.processEvents();
        }

        @BeforeAll
        void createScreenshotDirectory() throws IOException
        {
            final String buildDirectory = System.getProperty(BUILD_DIRECTORY_PROPERTY);
            if (buildDirectory == null)
            {
                screenshotDirectory = Files.createTempDirectory("dbunit-screenshots");
            }
            else
            {
                screenshotDirectory = Files.createDirectories(Path.of(buildDirectory, "screenshots"));
            }
        }

        @AfterAll
        void reopenIntro()
        {
            if (introClosed)
            {
                final IWorkbench workbench = PlatformUI.getWorkbench();
                final IIntroManager introManager = workbench.getIntroManager();
                introManager.showIntro(workbench.getActiveWorkbenchWindow(), introWasInStandby);
                UiTestWorkspace.processEvents();
                assertThat(introManager.getIntro())
                        .as("The intro must be open again for the test classes that run after this one.")
                        .isNotNull();
            }
        }

        @Test
        void testCapture_whenTheFileIsEmpty_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("empty.xml", "");
                final FlatXmlDatasetEditor editor =
                        (FlatXmlDatasetEditor) workspace.openInDatasetEditor(file);

                final Path screenshot = capture(editor, "empty-file.png");

                assertThat(screenshot).as("The screenshot of an empty file must be saved and not be empty.")
                        .exists().isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenTheEmptyFileIsReadOnly_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final FlatXmlDatasetEditor editor =
                        (FlatXmlDatasetEditor) workspace.openReadOnlyExternalFile("");

                final Path screenshot = capture(editor, "read-only-empty-file.png");

                assertThat(screenshot)
                        .as("The screenshot of a read-only empty file must be saved and not be empty.")
                        .exists().isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenTheDatasetHasNoTables_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("dataset.xml", "<dataset/>");
                final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);

                final Path screenshot = capture(editor, "no-tables.png");

                assertThat(screenshot)
                        .as("The screenshot of a dataset without tables must be saved and not be empty.")
                        .exists().isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenTheTablesHaveData_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("dataset.xml",
                        "<dataset>"
                                + "<USERS ID=\"1\" NAME=\"Alice\" EMAIL=\"alice@example.com\"/>"
                                + "<USERS ID=\"2\" NAME=\"Bob\" EMAIL=\"bob@example.com\"/>"
                                + "<ORDERS ID=\"100\" USER_ID=\"1\" TOTAL=\"19.99\"/>"
                                + "</dataset>");
                final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);

                final Path screenshot = capture(editor, "tables-with-data.png");

                assertThat(screenshot)
                        .as("The screenshot of tables with data must be saved and not be empty.").exists()
                        .isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenTheSourceHasABlockingError_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("broken.xml", "<dataset><USERS ID=\"1\"</dataset>");
                final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);

                final Path screenshot = capture(editor, "blocking-error.png");

                assertThat(screenshot)
                        .as("The screenshot of a source with a blocking error must be saved and not be "
                                + "empty.")
                        .exists().isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenADtdTableHasNoRows_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("dataset.xml",
                        "<!DOCTYPE dataset [\n<!ELEMENT dataset (USERS*,ORDERS*)>\n<!ELEMENT USERS EMPTY>\n"
                                + "<!ATTLIST USERS ID CDATA #REQUIRED NAME CDATA #REQUIRED>\n"
                                + "<!ELEMENT ORDERS EMPTY>\n<!ATTLIST ORDERS ID CDATA #REQUIRED>\n]>\n"
                                + "<dataset>\n<USERS ID=\"1\" NAME=\"Alice\"/>\n</dataset>\n");
                final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);
                selectTab(editor.getTablesPage().getTabFolder(), "ORDERS");

                final Path screenshot = capture(editor, "table-with-no-rows.png");

                assertThat(screenshot)
                        .as("The screenshot of a DTD table without rows must be saved and not be empty.")
                        .exists().isNotEmptyFile();
            }
        }

        @Test
        void testCapture_whenTheDatasetHasProblems_savesANonEmptyImage() throws Exception
        {
            try (UiTestWorkspace workspace = new UiTestWorkspace())
            {
                final IFile file = workspace.createFile("dataset.xml",
                        "<dataset><USERS ID=\"1\"/><USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
                final FlatXmlDatasetEditor editor = (FlatXmlDatasetEditor) workspace.open(file);

                final Path screenshot = capture(editor, "problems-warning.png");

                assertThat(screenshot)
                        .as("The screenshot of a dataset with problems must be saved and not be empty.")
                        .exists().isNotEmptyFile();
            }
        }

        private static void selectTab(final CTabFolder tabFolder, final String tableName)
        {
            for (final CTabItem item : tabFolder.getItems())
            {
                if (item.getText().equals(tableName))
                {
                    tabFolder.setSelection(item);
                    return;
                }
            }
        }

        private Path capture(final FlatXmlDatasetEditor editor, final String fileName) throws Exception
        {
            final Composite page = (Composite) editor.getTablesPage().getControl();
            page.setSize(800, 600);
            page.layout(true, true);
            UiTestWorkspace.processEvents();

            final Point size = page.getSize();
            final Image image = new Image(page.getDisplay(), size.x, size.y);
            try
            {
                final GC gc = new GC(image);
                try
                {
                    page.print(gc);
                }
                finally
                {
                    gc.dispose();
                }
                final Path screenshot = screenshotDirectory.resolve(fileName);
                final ImageLoader loader = new ImageLoader();
                loader.data = new ImageData[] { image.getImageData() };
                loader.save(screenshot.toString(), SWT.IMAGE_PNG);
                return screenshot;
            }
            finally
            {
                image.dispose();
            }
        }
    }
}
