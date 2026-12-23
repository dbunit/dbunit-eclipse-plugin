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
import org.dbunit.eclipse.dataset.core.dtd.DtdSource;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlDatasetDocument;
import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlOptions;
import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.eclipse.jface.text.Document;
import org.eclipse.jface.text.IDocument;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.command.AbstractLayerCommandHandler;
import org.eclipse.nebula.widgets.nattable.grid.layer.GridLayer;
import org.eclipse.nebula.widgets.nattable.layer.LayerUtil;
import org.eclipse.nebula.widgets.nattable.resize.command.ColumnResizeCommand;
import org.eclipse.nebula.widgets.nattable.resize.mode.ColumnResizeDragMode;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectAllCommand;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectColumnCommand;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectRegionCommand;
import org.eclipse.nebula.widgets.nattable.ui.action.IDragMode;
import org.eclipse.nebula.widgets.nattable.viewport.ViewportLayer;
import org.eclipse.nebula.widgets.nattable.viewport.command.ViewportDragCommand;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link ColumnMoveDragMode} with mouse events on the headers of a grid whose document it changes: what
 * a drag moves, where a drop puts it, and when a drop moves nothing.
 */
class ColumnMoveDragModeTest
{
    private static final String FOUR_COLUMNS =
            "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/><T A=\"5\" B=\"6\" C=\"7\" D=\"8\"/></dataset>";

    private static final String LATER_ROW_ADDS_C =
            "<dataset><T A=\"1\" B=\"2\"/><T A=\"3\" B=\"4\" C=\"5\"/></dataset>";

    private static final Duration LONGER_THAN_A_SCROLL_STEP = Duration.ofMillis(800);

    private static final int INSIDE_THE_LEFT_HALF = 6;

    private Shell shell;

    private IDocument document;

    private FlatXmlDatasetDocument datasetDocument;

    private EditableGridContext context;

    private DatasetGrid grid;

    private NatTable natTable;

    @BeforeEach
    void createShell()
    {
        shell = new Shell(Display.getDefault());
        shell.setLayout(new FillLayout());
        shell.setSize(600, 400);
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
     * the table changes and goes away with the table.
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
        showTheTable();
        datasetDocument.addModelListener(event -> showTheTable());
        shell.open();
        processEvents();
    }

    private void showTheTable()
    {
        datasetDocument.getModel().findTable("T").ifPresentOrElse(grid::tableChanged,
                () -> grid.getControl().dispose());
    }

    private static void processEvents()
    {
        final Display display = Display.getCurrent();
        while (display.readAndDispatch())
        {
            // Let NatTable lay out, so that points map to cells.
        }
    }

    private MouseEvent mouseAt(final int x)
    {
        final Event event = new Event();
        event.widget = natTable;
        event.button = 1;
        event.x = x;
        event.y = natTable.getStartYOfRowPosition(0) + natTable.getRowHeightByPosition(0) / 2;
        return new MouseEvent(event);
    }

    /**
     * Returns the center of the header at a grid position, where position 1 is the first visible column.
     */
    private int centerOf(final int columnPosition)
    {
        return natTable.getStartXOfColumnPosition(columnPosition)
                + natTable.getColumnWidthByPosition(columnPosition) / 2;
    }

    private int leftHalfOf(final int columnPosition)
    {
        return natTable.getStartXOfColumnPosition(columnPosition) + INSIDE_THE_LEFT_HALF;
    }

    private int rightHalfOf(final int columnPosition)
    {
        return natTable.getStartXOfColumnPosition(columnPosition)
                + natTable.getColumnWidthByPosition(columnPosition) - INSIDE_THE_LEFT_HALF;
    }

    private IDragMode press(final MouseEvent press)
    {
        final IDragMode dragMode = natTable.getUiBindingRegistry().getDragMode(press);
        dragMode.mouseDown(natTable, press);
        return dragMode;
    }

    private void drag(final int columnPosition, final int dropX)
    {
        final IDragMode dragMode = press(mouseAt(centerOf(columnPosition)));
        dragMode.mouseMove(natTable, mouseAt(dropX));
        dragMode.mouseUp(natTable, mouseAt(dropX));
        processEvents();
    }

    /**
     * Returns a point near the right edge, where a drag scrolls the grid.
     */
    private int nearTheRightEdge()
    {
        return natTable.getClientArea().width - INSIDE_THE_LEFT_HALF;
    }

    private int columnIndexAt(final int x)
    {
        return LayerUtil.convertColumnPosition(natTable, natTable.getColumnPositionByX(x),
                grid.getSelectionLayer());
    }

    /**
     * Returns the index of the column that a drop at a point goes before.
     */
    private int gapIndexAt(final int x)
    {
        final Rectangle header = natTable.getBoundsByPosition(natTable.getColumnPositionByX(x), 0);
        final boolean isInLeftHalf = x < header.x + header.width / 2;
        return isInLeftHalf ? columnIndexAt(x) : columnIndexAt(x) + 1;
    }

    private List<String> columnNames()
    {
        return datasetDocument.requireTable("T").getColumns().stream().map(DatasetColumn::name).toList();
    }

    private int[] selectedColumns()
    {
        return grid.getSelectionLayer().getFullySelectedColumnPositions();
    }

    private ViewportLayer viewport()
    {
        return (ViewportLayer) ((GridLayer) natTable.getLayer()).getBodyLayer();
    }

    private static String tableWithColumns(final int columnCount)
    {
        final StringBuilder text = new StringBuilder("<dataset><T");
        for (int column = 0; column < columnCount; column++)
        {
            text.append(" COLUMN_").append(column).append("=\"").append(column).append('"');
        }
        return text.append("/></dataset>").toString();
    }

    @Test
    void testGetDragMode_onAHeaderCenter_isTheColumnMoveDragMode()
    {
        openGrid(FOUR_COLUMNS);

        assertThat(natTable.getUiBindingRegistry().getDragMode(mouseAt(centerOf(2))))
                .as("A drag of a header must move the column.").isInstanceOf(ColumnMoveDragMode.class);
    }

    @Test
    void testGetDragMode_onAHeaderBorder_isTheResizeDragMode()
    {
        openGrid(FOUR_COLUMNS);

        assertThat(natTable.getUiBindingRegistry()
                .getDragMode(mouseAt(natTable.getStartXOfColumnPosition(3))))
                .as("A drag of a header's border must resize the column.")
                .isInstanceOf(ColumnResizeDragMode.class);
    }

    @Test
    void testDrag_whenDroppedOnTheLeftHalfOfAnotherHeader_movesTheColumnBeforeItAndSelectsIt()
    {
        openGrid(FOUR_COLUMNS);

        drag(4, leftHalfOf(2));

        assertThat(document.get()).as("D must move before B in every row.").isEqualTo(
                "<dataset><T A=\"1\" D=\"4\" B=\"2\" C=\"3\"/><T A=\"5\" D=\"8\" B=\"6\" C=\"7\"/></dataset>");
        assertThat(selectedColumns()).as("The moved column must be selected.").containsExactly(1);
    }

    @Test
    void testDrag_whenDroppedOnTheLeftHalfOfTheFirstHeader_movesTheColumnFirst()
    {
        openGrid(FOUR_COLUMNS);

        drag(3, leftHalfOf(1));

        assertThat(columnNames()).as("C must become the first column.").containsExactly("C", "A", "B", "D");
        assertThat(selectedColumns()).as("The moved column must be selected.").containsExactly(0);
    }

    @Test
    void testDrag_whenScrolledRightAndDroppedOnTheLeftHalfOfTheFirstVisibleHeader_movesTheColumnBeforeIt()
    {
        openGrid(tableWithColumns(30));
        viewport().setOriginX(grid.getSelectionLayer().getStartXOfColumnPosition(5));
        processEvents();
        assertThat(LayerUtil.convertColumnPosition(natTable, 1, grid.getSelectionLayer()))
                .as("The grid must be scrolled so that column 5 is the first visible one.").isEqualTo(5);

        drag(3, leftHalfOf(1));

        assertThat(columnNames().subList(4, 9)).as("Column 7 must move before column 5.")
                .containsExactly("COLUMN_4", "COLUMN_7", "COLUMN_5", "COLUMN_6", "COLUMN_8");
    }

    @Test
    void testDrag_whenDroppedOnTheRightHalfOfTheLastHeader_movesTheColumnLast()
    {
        openGrid(FOUR_COLUMNS);

        drag(1, rightHalfOf(4));

        assertThat(columnNames()).as("A must become the last column.").containsExactly("B", "C", "D", "A");
        assertThat(selectedColumns()).as("The moved column must be selected.").containsExactly(3);
    }

    @Test
    void testDrag_whenDroppedRightOfTheLastColumn_movesTheColumnLast()
    {
        openGrid(FOUR_COLUMNS);

        drag(1, rightOf(4));

        assertThat(columnNames()).as("The empty space behind the last column must count as its right half.")
                .containsExactly("B", "C", "D", "A");
        assertThat(selectedColumns()).as("The moved column must be selected.").containsExactly(3);
    }

    @Test
    void testDrag_whenDroppedOnTheLeftHalfOfTheRowHeader_movesTheColumnFirst()
    {
        openGrid(FOUR_COLUMNS);

        drag(3, leftHalfOf(0));

        assertThat(columnNames()).as("The row header must count as the left half of the first column.")
                .containsExactly("C", "A", "B", "D");
    }

    @Test
    void testDrag_whenDroppedRightOfTheLastColumnAndTheLastPlaceIsRefused_showsTheRefusalAsAnError()
    {
        openGrid(LATER_ROW_ADDS_C);
        final String refusal = datasetDocument.columnMoveTargets("T", 0, 1).refusal();

        drag(1, rightOf(3));

        assertThat(document.get()).as("A cannot go after a column of a later row.")
                .isEqualTo(LATER_ROW_ADDS_C);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(refusal);
    }

    @Test
    void testMouseMove_rightOfTheLastColumn_paintsTheLineAtItsRightEdge()
    {
        openGrid(FOUR_COLUMNS);
        final int rightEdge = natTable.getStartXOfColumnPosition(4) + natTable.getColumnWidthByPosition(4);
        final IDragMode dragMode = press(mouseAt(centerOf(1)));
        final boolean isLinePaintedAtThePress = isLinePaintedAt(rightEdge);

        dragMode.mouseMove(natTable, mouseAt(rightOf(4)));

        assertThat(isLinePaintedAtThePress).as("A drop at the press moves nothing, so there is no line.")
                .isFalse();
        assertThat(isLinePaintedAt(rightEdge)).as("The line must show where the drop puts the column.")
                .isTrue();
    }

    /**
     * Returns a point in the empty space of the grid behind the header at a grid position.
     */
    private int rightOf(final int columnPosition)
    {
        return natTable.getStartXOfColumnPosition(columnPosition)
                + natTable.getColumnWidthByPosition(columnPosition) + 40;
    }

    /**
     * Lets the overlay painters of the grid paint onto a white image, and returns whether the point just
     * left of an edge between two headers is not white then.
     */
    private boolean isLinePaintedAt(final int edgeX)
    {
        final Display display = natTable.getDisplay();
        final Image image = new Image(display, edgeX + 40, natTable.getHeight());
        final GC gc = new GC(image);
        try
        {
            gc.setBackground(display.getSystemColor(SWT.COLOR_WHITE));
            gc.fillRectangle(image.getBounds());
            natTable.getOverlayPainters().forEach(painter -> painter.paintOverlay(gc, natTable));
            final ImageData painted = image.getImageData();
            final RGB color = painted.palette.getRGB(painted.getPixel(edgeX - 1, 0));
            return !color.equals(new RGB(255, 255, 255));
        }
        finally
        {
            gc.dispose();
            image.dispose();
        }
    }

    @Test
    void testDrag_whenDroppedOnTheMiddlePixelOfAHeader_movesTheColumnAfterIt()
    {
        openGrid(FOUR_COLUMNS);
        natTable.doCommand(new ColumnResizeCommand(natTable, 3, 101));

        drag(1, centerOf(3));

        assertThat(columnNames()).as("The middle pixel of an odd width must count as the right half.")
                .containsExactly("B", "C", "A", "D");
    }

    @Test
    void testDrag_whenScrolledDown_keepsTheFirstVisibleRow()
    {
        openGrid("<dataset>" + "<T A=\"1\" B=\"2\" C=\"3\"/>".repeat(100) + "</dataset>");
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        viewport().setOriginY(selectionLayer.getStartYOfRowPosition(40));
        processEvents();
        final int firstVisibleRow = LayerUtil.convertRowPosition(natTable, 1, selectionLayer);
        assertThat(firstVisibleRow).as("The grid must be scrolled down.").isPositive();

        drag(3, leftHalfOf(1));

        assertThat(columnNames()).as("C must become the first column.").containsExactly("C", "A", "B");
        assertThat(LayerUtil.convertRowPosition(natTable, 1, selectionLayer))
                .as("The rows in view must stay in view.").isEqualTo(firstVisibleRow);
        assertThat(selectionLayer.getSelectionAnchor().getRowPosition())
                .as("The next key must start from a row that the user sees.").isEqualTo(firstVisibleRow);
    }

    @Test
    void testDrag_ofASelectedColumnOfAnAdjacentBlock_movesTheWholeBlock()
    {
        openGrid(FOUR_COLUMNS);
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        selectionLayer.doCommand(new SelectRegionCommand(selectionLayer, 0, 0, 2, 2, false, false));

        drag(2, rightHalfOf(4));

        assertThat(columnNames()).as("A and B must move together.").containsExactly("C", "D", "A", "B");
        assertThat(selectedColumns()).as("The moved block must be selected.")
                .containsExactlyInAnyOrder(2, 3);
    }

    @Test
    void testDrag_ofAnUnselectedColumn_movesOnlyThatColumn()
    {
        openGrid(FOUR_COLUMNS);
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        selectionLayer.doCommand(new SelectRegionCommand(selectionLayer, 0, 0, 2, 2, false, false));

        drag(4, leftHalfOf(1));

        assertThat(columnNames()).as("D must move, not the selected columns.")
                .containsExactly("D", "A", "B", "C");
    }

    @Test
    void testDrag_ofASelectedColumnOfNonAdjacentColumns_movesOnlyThePressedColumn()
    {
        openGrid(FOUR_COLUMNS);
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        selectionLayer.doCommand(new SelectColumnCommand(selectionLayer, 0, 0, false, false));
        selectionLayer.doCommand(new SelectColumnCommand(selectionLayer, 2, 0, false, true));

        drag(1, rightHalfOf(4));

        assertThat(columnNames()).as("Only A must move.").containsExactly("B", "C", "D", "A");
    }

    @Test
    void testDrag_whenEveryColumnIsSelected_movesOnlyThePressedColumn()
    {
        openGrid(FOUR_COLUMNS);
        grid.getSelectionLayer().doCommand(new SelectAllCommand());

        drag(1, rightHalfOf(4));

        assertThat(columnNames()).as("The whole table has nowhere to go, so only A must move.")
                .containsExactly("B", "C", "D", "A");
    }

    @Test
    void testMouseDown_onAnUnselectedColumn_keepsTheSelection()
    {
        openGrid(FOUR_COLUMNS);
        final SelectionLayer selectionLayer = grid.getSelectionLayer();
        selectionLayer.doCommand(new SelectColumnCommand(selectionLayer, 0, 0, false, false));

        press(mouseAt(centerOf(3)));

        assertThat(selectedColumns()).as("A drag that starts must not change the selection.")
                .containsExactly(0);
    }

    @Test
    void testDrag_whenReleasedWithinTheClickRadius_movesNothing()
    {
        openGrid(FOUR_COLUMNS);

        drag(2, centerOf(2) + 4);

        assertThat(document.get()).as("A click must not move the column.").isEqualTo(FOUR_COLUMNS);
    }

    @Test
    void testDrag_whenCancelledWithEscape_movesNothing()
    {
        openGrid(FOUR_COLUMNS);
        final MouseEvent press = mouseAt(centerOf(1));
        final IDragMode dragMode = press(press);
        dragMode.mouseMove(natTable, mouseAt(rightHalfOf(4)));

        // NatTable passes the event of the press when the user presses Escape.
        dragMode.mouseUp(natTable, press);

        assertThat(document.get()).as("A cancelled drag must not move the column.").isEqualTo(FOUR_COLUMNS);
    }

    @Test
    void testDrag_whenReleasedWhereItStartedAfterScrolling_movesTheColumn() throws Exception
    {
        openGrid(tableWithColumns(12));
        final int startX = centerOf(2);
        final IDragMode dragMode = press(mouseAt(startX));
        dragMode.mouseMove(natTable, mouseAt(nearTheRightEdge()));
        EventLoop.runUntil(() -> columnIndexAt(startX) > 2);

        dragMode.mouseMove(natTable, mouseAt(startX));
        final int gapIndex = gapIndexAt(startX);
        dragMode.mouseUp(natTable, mouseAt(startX));

        assertThat(columnNames().indexOf("COLUMN_1"))
                .as("Another column is under the pointer now, so this is a drop and not a click.")
                .isEqualTo(gapIndex - 1);
    }

    @Test
    void testDrag_whenCancelledWithEscapeAfterScrolling_movesNothing() throws Exception
    {
        final String text = tableWithColumns(12);
        openGrid(text);
        final int startX = centerOf(2);
        final MouseEvent press = mouseAt(startX);
        final IDragMode dragMode = press(press);
        dragMode.mouseMove(natTable, mouseAt(nearTheRightEdge()));
        EventLoop.runUntil(() -> columnIndexAt(startX) > 2);

        // NatTable passes the event of the press when the user presses Escape.
        dragMode.mouseUp(natTable, press);

        assertThat(document.get()).as("Another column is at the place of the press, but nothing may move.")
                .isEqualTo(text);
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
        openGrid(tableWithColumns(12));
        final AtomicInteger scrollSteps = countScrollSteps();
        final IDragMode dragMode = press(mouseAt(centerOf(2)));
        dragMode.mouseMove(natTable, mouseAt(nearTheRightEdge()));
        EventLoop.runUntil(() -> scrollSteps.get() > 0);

        natTable.dispose();
        final int stepsAtTheDisposal = scrollSteps.get();
        EventLoop.runFor(LONGER_THAN_A_SCROLL_STEP);

        assertThat(scrollSteps.get()).as("The timer of the scrolling must end with the grid.")
                .isEqualTo(stepsAtTheDisposal);
    }

    @Test
    void testDrag_whenScrollingBringsARefusedTargetUnderThePointer_showsTheRefusal() throws Exception
    {
        final String row = tableWithColumns(9).replace("<dataset>", "").replace("/></dataset>", "");
        openGrid("<dataset>" + row + "/>" + row + " LATER=\"1\"/></dataset>");
        final String refusal = datasetDocument.columnMoveTargets("T", 0, 1).refusal();
        final int edge = nearTheRightEdge();
        final IDragMode dragMode = press(mouseAt(centerOf(1)));
        dragMode.mouseMove(natTable, mouseAt(edge));
        final String messageBeforeScrolling = context.lastStatusMessage;

        EventLoop.runUntil(() -> gapIndexAt(edge) == 10);

        assertThat(messageBeforeScrolling).as("The column can go among the columns of row 0.").isNull();
        assertThat(context.lastStatusMessage)
                .as("The status line must say why the column cannot go there, though the pointer is still.")
                .isEqualTo(refusal);

        dragMode.mouseUp(natTable, mouseAt(edge));
    }

    @Test
    void testDrag_whenTheTargetIsRefused_movesNothingAndShowsTheRefusalAsAnError()
    {
        openGrid(LATER_ROW_ADDS_C);
        final String refusal = datasetDocument.columnMoveTargets("T", 2, 1).refusal();

        drag(3, leftHalfOf(1));

        assertThat(document.get()).as("C cannot go before a column of the first row.")
                .isEqualTo(LATER_ROW_ADDS_C);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(refusal);
    }

    @Test
    void testMouseMove_overARefusedTargetAndAwayFromIt_showsTheRefusalAndClearsIt()
    {
        openGrid(LATER_ROW_ADDS_C);
        final String refusal = datasetDocument.columnMoveTargets("T", 2, 1).refusal();
        final IDragMode dragMode = press(mouseAt(centerOf(3)));

        dragMode.mouseMove(natTable, mouseAt(leftHalfOf(1)));
        final String messageOverTheTarget = context.lastStatusMessage;
        dragMode.mouseMove(natTable, mouseAt(rightHalfOf(3)));

        assertThat(messageOverTheTarget).as("The status line must say why C cannot go there.")
                .isEqualTo(refusal);
        assertThat(context.lastStatusMessage).as("The message must go when the pointer leaves the place.")
                .isNull();
    }

    @Test
    void testDrag_whenThePageIsNotEditable_movesNothing()
    {
        openGrid(FOUR_COLUMNS, false);

        drag(1, rightHalfOf(4));

        assertThat(document.get()).as("A page that is not editable must not change.").isEqualTo(FOUR_COLUMNS);
        assertThat(context.lastErrorMessage).as("The drag must show nothing.").isNull();
    }

    @Test
    void testDrag_whenTheTableLosesItsColumnsDuringTheDrag_changesNothing()
    {
        assertDragChangesNothingWhenTheTextBecomes("<dataset><T/></dataset>");
    }

    @Test
    void testDrag_whenTheTableGainsColumnsDuringTheDrag_changesNothing()
    {
        assertDragChangesNothingWhenTheTextBecomes(
                "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\" E=\"5\" F=\"6\"/></dataset>");
    }

    /**
     * Changes the text while the user drags the first column, moves on to the last header that shows then,
     * and drops there.
     */
    private void assertDragChangesNothingWhenTheTextBecomes(final String changedText)
    {
        openGrid(FOUR_COLUMNS);
        final IDragMode dragMode = press(mouseAt(centerOf(1)));
        dragMode.mouseMove(natTable, mouseAt(rightHalfOf(4)));
        document.set(changedText);
        datasetDocument.refresh();
        processEvents();
        final int columnCount = datasetDocument.requireTable("T").getColumns().size();
        final int dropX = columnCount == 0 ? rightHalfOf(0) + 100 : rightHalfOf(columnCount);

        dragMode.mouseMove(natTable, mouseAt(dropX));
        dragMode.mouseUp(natTable, mouseAt(dropX));
        processEvents();

        assertThat(document.get()).as("The drag started on other columns, so nothing may move.")
                .isEqualTo(changedText);
    }

    @Test
    void testDrag_whenTheDatasetChangesDuringTheDrag_movesNothingAndSaysWhy()
    {
        openGrid(FOUR_COLUMNS);
        final IDragMode dragMode = press(mouseAt(centerOf(1)));
        final int dropX = rightHalfOf(4);
        dragMode.mouseMove(natTable, mouseAt(dropX));
        final String changedText = "<dataset><T X=\"1\" A=\"2\" B=\"3\" C=\"4\"/></dataset>";
        document.set(changedText);

        dragMode.mouseUp(natTable, mouseAt(dropX));

        assertThat(document.get()).as("The indexes of the drag name other columns now, so nothing may move.")
                .isEqualTo(changedText);
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(Messages.ColumnMoveDragMode_datasetChanged);
    }

    @Test
    void testDrag_whenTheTableGoesAwayDuringTheDrag_endsWithTheMessageAndNoFailure()
    {
        openGrid(FOUR_COLUMNS);
        final IDragMode dragMode = press(mouseAt(centerOf(1)));
        final int dropX = rightHalfOf(4);
        dragMode.mouseMove(natTable, mouseAt(dropX));
        document.set("<dataset><OTHER A=\"1\"/></dataset>");

        dragMode.mouseUp(natTable, mouseAt(dropX));

        assertThat(natTable.isDisposed()).as("The grid must go away with its table.").isTrue();
        assertThat(context.lastErrorMessage).as("The status line must say why nothing moved.")
                .isEqualTo(Messages.ColumnMoveDragMode_datasetChanged);
    }

    @Test
    void testIsValidTargetColumnPosition_atTheBlocksOwnPlace_isFalse()
    {
        openGrid(FOUR_COLUMNS);
        final ColumnMoveDragMode dragMode = (ColumnMoveDragMode) press(mouseAt(centerOf(2)));

        assertThat(List.of(dragMode.isValidTargetColumnPosition(natTable, 2, 1),
                dragMode.isValidTargetColumnPosition(natTable, 2, 2),
                dragMode.isValidTargetColumnPosition(natTable, 2, 3),
                dragMode.isValidTargetColumnPosition(natTable, 2, 4)))
                .as("The line must show only where a drop moves the column.")
                .containsExactly(true, false, false, true);
    }
}
