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

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import java.util.concurrent.atomic.AtomicInteger;
import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.dtd.DtdSource;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlDatasetDocument;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlOptions;
import org.dbunit.eclipse.dataset.core.model.DatasetRow;
import org.eclipse.jface.text.Document;
import org.eclipse.jface.text.IDocumentExtension4;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.command.AbstractLayerCommandHandler;
import org.eclipse.nebula.widgets.nattable.grid.layer.GridLayer;
import org.eclipse.nebula.widgets.nattable.layer.LayerUtil;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectRowsCommand;
import org.eclipse.nebula.widgets.nattable.viewport.ViewportLayer;
import org.eclipse.nebula.widgets.nattable.viewport.command.ViewportDragCommand;
import org.eclipse.osgi.util.NLS;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the drag of row numbers, {@link RowMoveBindings} with {@link RowHeaderPressAction} and
 * {@link RowMoveDragMode}, with mouse events that go through the bindings of a grid: what a press selects,
 * what a drag moves, where a drop puts it, and when a drop moves nothing.
 */
class RowMoveDragModeTest
{
    private static final String FIVE_ROWS = "<dataset><T A=\"0\" B=\"x\"/><T A=\"1\" B=\"x\"/>"
            + "<T A=\"2\" B=\"x\"/><T A=\"3\" B=\"x\"/><T A=\"4\" B=\"x\"/></dataset>";

    private static final int NEAR_THE_EDGE = 3;

    private static final Duration LONGER_THAN_A_SCROLL_STEP = Duration.ofMillis(800);

    private Shell shell;

    private Document document;

    private FlatXmlDatasetDocument datasetDocument;

    private EditableGridContext context;

    private DatasetGrid grid;

    private NatTable natTable;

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

    private void openGrid(final String text)
    {
        openGrid(text, true);
    }

    /**
     * Opens a grid for table T that follows the dataset as a grid of the Tables page does: it refreshes when
     * the table changes.
     */
    private void openGrid(final String text, final boolean editable)
    {
        document = new Document(text);
        datasetDocument = new FlatXmlDatasetDocument(document, DtdSource.NONE, FlatXmlOptions.DBUNIT_DEFAULTS,
                () -> StandardCharsets.UTF_8);
        datasetDocument.refresh();
        context = new EditableGridContext(datasetDocument, editable);
        grid = new DatasetGrid(shell, context, "T");
        natTable = grid.getNatTable();
        grid.tableChanged(datasetDocument.requireTable("T"));
        datasetDocument.addModelListener(event -> grid.tableChanged(datasetDocument.requireTable("T")));
        shell.open();
        processEvents();
    }

    private static void processEvents()
    {
        final Display display = Display.getCurrent();
        while (display.readAndDispatch())
        {
            // Let NatTable lay out, so that points map to cells.
        }
    }

    private void sendMouseEvent(final int type, final int x, final int y)
    {
        final Event event = new Event();
        event.x = x;
        event.y = y;
        event.button = type == SWT.MouseMove ? 0 : 1;
        event.stateMask = type == SWT.MouseDown ? SWT.NONE : SWT.BUTTON1;
        event.count = 1;
        natTable.notifyListeners(type, event);
    }

    private void press(final int y)
    {
        sendMouseEvent(SWT.MouseDown, headerX(), y);
    }

    /**
     * Moves the pointer to a place in two steps, because NatTable uses the first one only to start the drag.
     */
    private void moveTo(final int y)
    {
        sendMouseEvent(SWT.MouseMove, headerX(), y);
        sendMouseEvent(SWT.MouseMove, headerX(), y);
    }

    private void release(final int y)
    {
        sendMouseEvent(SWT.MouseUp, headerX(), y);
        processEvents();
    }

    private void drag(final int fromY, final int toY)
    {
        press(fromY);
        moveTo(toY);
        release(toY);
    }

    private int headerX()
    {
        return natTable.getColumnWidthByPosition(0) / 2;
    }

    /**
     * Returns the bounds of the number of a row that is in view.
     */
    private Rectangle rowNumber(final int rowIndex)
    {
        for (int position = 1; position < natTable.getRowCount(); position++)
        {
            if (LayerUtil.convertRowPosition(natTable, position, grid.getSelectionLayer()) == rowIndex)
            {
                return natTable.getBoundsByPosition(0, position);
            }
        }
        throw new AssertionError("Row " + rowIndex + " is not in view.");
    }

    private int centerOf(final int rowIndex)
    {
        final Rectangle bounds = rowNumber(rowIndex);
        return bounds.y + bounds.height / 2;
    }

    private int topOf(final int rowIndex)
    {
        return rowNumber(rowIndex).y + NEAR_THE_EDGE;
    }

    private int bottomOf(final int rowIndex)
    {
        final Rectangle bounds = rowNumber(rowIndex);
        return bounds.y + bounds.height - NEAR_THE_EDGE;
    }

    /**
     * Returns the values of the first column, which name the rows.
     */
    private List<String> rows()
    {
        return datasetDocument.requireTable("T").getRows().stream().map(DatasetRow::getValues)
                .map(values -> values.get(0)).toList();
    }

    private static String tableWithRows(final int rowCount)
    {
        final StringBuilder text = new StringBuilder("<dataset>");
        for (int row = 0; row < rowCount; row++)
        {
            text.append("<T A=\"").append(row).append("\"/>");
        }
        return text.append("</dataset>").toString();
    }

    private ViewportLayer viewport()
    {
        return (ViewportLayer) ((GridLayer) natTable.getLayer()).getBodyLayer();
    }

    private static GridSelection wholeRows(final int rowCount, final Integer... rowIndexes)
    {
        final List<Integer> rows = List.of(rowIndexes);
        return new GridSelection("T", rowCount, 2, 0, rows.get(0), rows, List.of(0, 1), true);
    }

    @Test
    void testDrag_ofARowNumberBelowTheLastRow_movesTheRowToTheEndAndSelectsIt()
    {
        openGrid(FIVE_ROWS);

        drag(centerOf(0), rowNumber(4).y + rowNumber(4).height + 20);

        assertThat(rows()).as("Row 0 must become the last row.").containsExactly("1", "2", "3", "4", "0");
        assertThat(grid.getSelection()).as("The moved row must be selected in full.")
                .isEqualTo(wholeRows(5, 4));
    }

    @Test
    void testDrag_ofARowNumberInsideASelectedBlockToTheTop_movesTheWholeBlockAndKeepsItSelected()
    {
        openGrid(FIVE_ROWS);
        grid.selectRegion(0, 2, 2, 2);

        drag(centerOf(3), topOf(0));

        assertThat(rows()).as("Rows 2 and 3 must move together.").containsExactly("2", "3", "0", "1", "4");
        assertThat(grid.getSelection()).as("The moved block must stay selected.")
                .isEqualTo(wholeRows(5, 0, 1));
    }

    @Test
    void testDrag_ofARowNumberOutsideTheSelection_movesOnlyThatRow()
    {
        openGrid(FIVE_ROWS);
        grid.selectRegion(0, 0, 2, 2);

        drag(centerOf(4), topOf(2));

        assertThat(rows()).as("Only the pressed row must move.").containsExactly("0", "1", "4", "2", "3");
        assertThat(grid.getSelection()).as("The moved row must be selected alone.")
                .isEqualTo(wholeRows(5, 2));
    }

    @Test
    void testDrag_ofARowOfNonAdjacentSelectedRows_movesOnlyThePressedRow()
    {
        openGrid(FIVE_ROWS);
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        selectionLayer.doCommand(new SelectRowsCommand(selectionLayer, 0, 1, false, false));
        selectionLayer.doCommand(new SelectRowsCommand(selectionLayer, 0, 3, false, true));

        drag(centerOf(3), topOf(0));

        assertThat(rows()).as("Only the pressed row must move.").containsExactly("3", "0", "1", "2", "4");
    }

    @Test
    void testDrag_whenEveryRowIsSelected_movesOnlyThePressedRow()
    {
        openGrid(FIVE_ROWS);
        grid.selectAll();

        drag(centerOf(1), bottomOf(3));

        assertThat(rows()).as("The whole table has nowhere to go, so only the pressed row must move.")
                .containsExactly("0", "2", "3", "1", "4");
    }

    @Test
    void testDrag_droppedNextToItself_changesNothing()
    {
        openGrid(FIVE_ROWS);
        final long stamp = ((IDocumentExtension4) document).getModificationStamp();

        drag(centerOf(2), bottomOf(1));
        drag(centerOf(2), topOf(3));

        assertThat(document.get()).as("The gaps next to the row are where it is.").isEqualTo(FIVE_ROWS);
        assertThat(((IDocumentExtension4) document).getModificationStamp())
                .as("The document must not have been changed at all.").isEqualTo(stamp);
    }

    @Test
    void testDrag_cancelledWithEscape_changesNothing()
    {
        openGrid(FIVE_ROWS);
        press(centerOf(0));
        moveTo(bottomOf(3));
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;
        escape.character = SWT.ESC;

        natTable.notifyListeners(SWT.KeyDown, escape);
        release(bottomOf(3));

        assertThat(document.get()).as("A cancelled drag must not move the row.").isEqualTo(FIVE_ROWS);
        assertThat(natTable.getCursor()).as("The cursor of the drag must be gone.").isNull();
    }

    @Test
    void testDrag_whenReleasedWithinTheClickRadius_changesNothing()
    {
        openGrid(FIVE_ROWS);

        drag(topOf(2), topOf(2) - 5);

        assertThat(document.get()).as("A click must not move the row.").isEqualTo(FIVE_ROWS);
    }

    @Test
    void testDrag_whenReleasedAwayFromTheLastMove_dropsTheRowAtTheRelease()
    {
        openGrid(FIVE_ROWS);
        press(centerOf(0));
        moveTo(bottomOf(1));

        release(bottomOf(3));

        assertThat(rows()).as("The row must go to where the user released the button.")
                .containsExactly("1", "2", "3", "0", "4");
    }

    @Test
    void testDrag_whenReleasedWhereItStartedAfterScrolling_movesTheRow() throws Exception
    {
        openGrid(tableWithRows(60));
        final int startY = centerOf(5);
        press(startY);
        moveTo(natTable.getClientArea().height - NEAR_THE_EDGE);
        EventLoop.runUntil(() -> grid.rowIndexAt(startY) > 6);

        moveTo(startY);
        final int rowIndex = grid.rowIndexAt(startY);
        final boolean goesAfterTheRow = startY >= centerOf(rowIndex);
        release(startY);

        assertThat(rows().indexOf("5"))
                .as("Another row is under the pointer now, so this is a drop and not a click.")
                .isEqualTo(goesAfterTheRow ? rowIndex : rowIndex - 1);
    }

    @Test
    void testDrag_cancelledWithEscapeAfterScrolling_changesNothing() throws Exception
    {
        final String text = tableWithRows(60);
        openGrid(text);
        final int startY = centerOf(5);
        press(startY);
        moveTo(natTable.getClientArea().height - NEAR_THE_EDGE);
        EventLoop.runUntil(() -> grid.rowIndexAt(startY) > 6);
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;
        escape.character = SWT.ESC;

        natTable.notifyListeners(SWT.KeyDown, escape);
        release(startY);

        assertThat(document.get()).as("A cancelled drag must not move the row.").isEqualTo(text);
    }

    /**
     * Counts the steps of the scrolling that a drag at an edge asks the grid for.
     */
    private AtomicInteger countScrollSteps()
    {
        final AtomicInteger steps = new AtomicInteger();
        natTable.getLayer().registerCommandHandler(new AbstractLayerCommandHandler<ViewportDragCommand>()
        {
            @Override
            public Class<ViewportDragCommand> getCommandClass()
            {
                return ViewportDragCommand.class;
            }

            @Override
            protected boolean doCommand(final ViewportDragCommand command)
            {
                steps.incrementAndGet();
                return false;
            }
        });
        return steps;
    }

    @Test
    void testDrag_whenTheGridIsDisposedWhileItScrolls_endsTheScrolling() throws Exception
    {
        openGrid(tableWithRows(60));
        final AtomicInteger scrollSteps = countScrollSteps();
        press(centerOf(5));
        moveTo(natTable.getClientArea().height - NEAR_THE_EDGE);
        EventLoop.runUntil(() -> scrollSteps.get() > 0);

        natTable.dispose();
        final int stepsAtTheDisposal = scrollSteps.get();
        EventLoop.runFor(LONGER_THAN_A_SCROLL_STEP);

        assertThat(scrollSteps.get()).as("The timer of the scrolling must end with the grid.")
                .isEqualTo(stepsAtTheDisposal);
    }

    @Test
    void testDrag_whenThePageIsNotEditable_changesNothing()
    {
        openGrid(FIVE_ROWS, false);

        drag(centerOf(0), bottomOf(3));

        assertThat(document.get()).as("A page that is not editable must not change.").isEqualTo(FIVE_ROWS);
        assertThat(context.lastErrorMessage).as("The drag must show nothing.").isNull();
    }

    @Test
    void testDrag_thatPutsARowLackingAFirstRowColumnOnTop_isRefusedWithTheCoreMessage()
    {
        final String text = "<dataset><T A=\"0\" B=\"x\"/><T A=\"1\"/><T A=\"2\"/></dataset>";
        openGrid(text);

        drag(centerOf(2), topOf(0));

        assertThat(document.get()).as("The table would lose column B.").isEqualTo(text);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.").isEqualTo(
                NLS.bind(Messages.Edit_firstRowWouldLoseColumn, new Object[] { "B", "T" }));
    }

    @Test
    void testDrag_whenTheDatasetChangesDuringTheDrag_movesNothingAndSaysWhy()
    {
        openGrid(FIVE_ROWS);
        final int dropY = bottomOf(3);
        press(centerOf(0));
        moveTo(dropY);
        final String changedText = "<dataset><T A=\"9\" B=\"x\"/><T A=\"0\" B=\"x\"/></dataset>";
        document.set(changedText);

        release(dropY);

        assertThat(document.get()).as("The indexes of the drag name other rows now, so nothing may move.")
                .isEqualTo(changedText);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(org.dbunit.eclipse.dataset.ui.Messages.RowMoveDragMode_datasetChanged);
    }

    @Test
    void testDrag_ofASelectedBlockCancelledWithEscape_keepsTheBlockSelected()
    {
        openGrid(FIVE_ROWS);
        grid.selectRegion(0, 2, 2, 2);
        final GridSelection selectedBlock = grid.getSelection();
        press(centerOf(3));
        moveTo(topOf(0));
        final Event escape = new Event();
        escape.keyCode = SWT.ESC;
        escape.character = SWT.ESC;

        natTable.notifyListeners(SWT.KeyDown, escape);
        release(topOf(0));
        processEvents();

        assertThat(document.get()).as("A cancelled drag must not move the rows.").isEqualTo(FIVE_ROWS);
        assertThat(grid.getSelection()).as("A cancelled drag must keep the selection.")
                .isEqualTo(selectedBlock);
    }

    @Test
    void testDrag_whenTheTableLosesItsRowsDuringTheDrag_changesNothing()
    {
        openGrid(FIVE_ROWS);
        final int dropY = bottomOf(3);
        press(centerOf(0));
        moveTo(dropY);
        final String changedText = "<dataset><T/></dataset>";
        document.set(changedText);
        datasetDocument.refresh();
        processEvents();

        moveTo(dropY);
        release(dropY);

        assertThat(document.get()).as("There is no row left to drop at.").isEqualTo(changedText);
        assertThat(natTable.getCursor()).as("The cursor of the drag must be gone.").isNull();
    }

    @Test
    void testDrag_whenScrolledRight_keepsTheFirstVisibleColumn()
    {
        final StringBuilder row = new StringBuilder("<T");
        for (int column = 0; column < 40; column++)
        {
            row.append(" COLUMN_").append(column).append("=\"1\"");
        }
        openGrid("<dataset>" + row.append("/>").toString().repeat(5) + "</dataset>");
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        viewport().setOriginX(selectionLayer.getStartXOfColumnPosition(7));
        processEvents();
        final int firstVisibleColumn = LayerUtil.convertColumnPosition(natTable, 1, selectionLayer);
        assertThat(firstVisibleColumn).as("The grid must be scrolled right.").isPositive();

        drag(centerOf(0), bottomOf(3));

        assertThat(selectionLayer.getFullySelectedRowPositions()).as("The row must have moved.")
                .containsExactly(3);
        assertThat(LayerUtil.convertColumnPosition(natTable, 1, selectionLayer))
                .as("The columns in view must stay in view.").isEqualTo(firstVisibleColumn);
        assertThat(selectionLayer.getSelectionAnchor().getColumnPosition())
                .as("The next key must start from a column that the user sees.")
                .isEqualTo(firstVisibleColumn);
    }

    @Test
    void testDrag_ontoTheTopHalfOfTheLastRowAtTheBottomEdge_movesTheRowBeforeIt()
    {
        openGrid(tableWithRows(60));
        grid.selectCell(0, 59);
        processEvents();

        drag(centerOf(55), topOf(59));

        assertThat(rows().subList(54, 60)).as("Row 55 must go before the last row, not after it.")
                .containsExactly("54", "56", "57", "58", "55", "59");
    }

    @Test
    void testDrag_thatChangesTheColumnOrder_keepsTheMovedRowSelected()
    {
        openGrid("<dataset><T A=\"0\" B=\"x\"/><T B=\"y\" A=\"1\"/></dataset>");

        drag(centerOf(0), bottomOf(1));

        assertThat(document.get()).as("The first row must go last.")
                .isEqualTo("<dataset><T B=\"y\" A=\"1\"/><T A=\"0\" B=\"x\"/></dataset>");
        assertThat(grid.getSelection()).as("The moved row must be selected, whatever the columns' order.")
                .isEqualTo(wholeRows(2, 1));
    }

    @Test
    void testDrag_atARowBorder_resizesTheRow()
    {
        openGrid(FIVE_ROWS);
        final Rectangle bounds = rowNumber(1);

        drag(bounds.y + bounds.height, bounds.y + bounds.height + 30);

        assertThat(document.get()).as("A drag of a border must not move a row.").isEqualTo(FIVE_ROWS);
        assertThat(rowNumber(1).height).as("A drag of a border must resize the row.")
                .isGreaterThan(bounds.height);
    }

    @Test
    void testPress_onARowNumberInsideASelectedBlock_keepsTheBlockSelected()
    {
        openGrid(FIVE_ROWS);
        grid.selectRegion(0, 1, 2, 2);

        press(centerOf(2));

        assertThat(grid.getSelection()).as("The press can start a drag of the block.")
                .isEqualTo(wholeRows(5, 1, 2));
    }

    @Test
    void testClick_onARowNumberInsideASelectedBlock_selectsOnlyThatRow()
    {
        openGrid(FIVE_ROWS);
        grid.selectRegion(0, 1, 2, 2);

        press(centerOf(2));
        release(centerOf(2));

        assertThat(grid.getSelection()).as("A click must select the row alone, as it does elsewhere.")
                .isEqualTo(wholeRows(5, 2));
    }

    @Test
    void testDrag_inTheBody_stillSelectsARange()
    {
        openGrid(FIVE_ROWS);
        final Rectangle first = natTable.getBoundsByPosition(1, 2);
        final Rectangle last = natTable.getBoundsByPosition(2, 4);
        final int lastX = last.x + last.width / 2;
        final int lastY = last.y + last.height / 2;

        sendMouseEvent(SWT.MouseDown, first.x + first.width / 2, first.y + first.height / 2);
        sendMouseEvent(SWT.MouseMove, lastX, lastY);
        sendMouseEvent(SWT.MouseMove, lastX, lastY);
        sendMouseEvent(SWT.MouseUp, lastX, lastY);

        assertThat(document.get()).as("A drag over cells must not move rows.").isEqualTo(FIVE_ROWS);
        assertThat(grid.getSelection().rowIndexes()).as("A drag over cells must select them.")
                .containsExactly(1, 2, 3);
    }
}
