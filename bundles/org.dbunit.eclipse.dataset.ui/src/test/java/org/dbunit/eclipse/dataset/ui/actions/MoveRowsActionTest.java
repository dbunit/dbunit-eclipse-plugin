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
package org.dbunit.eclipse.dataset.ui.actions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.dbunit.eclipse.dataset.core.flatxml.FlatXmlDatasetDocument;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link MoveRowsUpAction} and {@link MoveRowsDownAction}, which share {@link MoveRowsAction},
 * against the Commands specification: moving a block of rows, the selection that stays on it, the rule
 * for the first row, and when the actions are enabled.
 */
class MoveRowsActionTest extends GridActionFixture
{
    @Test
    void testMoveRowsUp_whenTheRowMovedToTheTopLacksAColumnThatAnotherRowHas_changesNothing()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\" NAME=\"Alice\" EMAIL=\"a@x\"/>"
                        + "<USERS ID=\"2\" NAME=\"Bob\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        context.rowIndexes = List.of(1);

        new MoveRowsUpAction(context).run();

        assertThat(datasetDocument.getModel().findTable("USERS").orElseThrow().getRows().get(0).getValue(1))
                .as("Alice must stay the first row, because Bob lacks the email that she has.")
                .isEqualTo("Alice");
        assertThat(context.newlySelectedRegions).as("A move that was refused must not move the selection.")
                .isNull();
    }

    @Test
    void testMoveRowsUp_withAContiguousBlockSelected_movesItUpAndKeepsItSelected()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/><USERS ID=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        context.rowIndexes = List.of(1, 2);
        context.columnIndexes = List.of(0);
        context.selectedRegions = List.of(new Rectangle(0, 1, 1, 2));
        final MoveRowsUpAction action = new MoveRowsUpAction(context);

        action.run();

        final DatasetTable table = datasetDocument.getModel().findTable("USERS").orElseThrow();
        assertThat(table.getRows().get(0).getValue(0)).as("Moving the block up must place it first.")
                .isEqualTo("2");
        assertThat(table.getRows().get(1).getValue(0)).isEqualTo("3");
        assertThat(table.getRows().get(2).getValue(0))
                .as("The row the block moved past must follow it.").isEqualTo("1");
        assertThat(context.newlySelectedRegions).as("Move Rows Up must keep the moved block selected.")
                .containsExactly(new Rectangle(0, 0, 1, 2));
    }

    @Test
    void testMoveRowsDown_withAContiguousBlockSelected_movesItDownAndKeepsItSelected()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/><USERS ID=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        context.rowIndexes = List.of(0, 1);
        context.columnIndexes = List.of(0);
        context.selectedRegions = List.of(new Rectangle(0, 0, 1, 2));
        final MoveRowsDownAction action = new MoveRowsDownAction(context);

        action.run();

        final DatasetTable table = datasetDocument.getModel().findTable("USERS").orElseThrow();
        assertThat(table.getRows().get(0).getValue(0))
                .as("The row the block moved past must precede it.").isEqualTo("3");
        assertThat(table.getRows().get(1).getValue(0)).as("Moving the block down must place it after.")
                .isEqualTo("1");
        assertThat(table.getRows().get(2).getValue(0)).isEqualTo("2");
        assertThat(context.newlySelectedRegions).as("Move Rows Down must keep the moved block selected.")
                .containsExactly(new Rectangle(0, 1, 1, 2));
    }

    @Test
    void testMoveRowsDown_withWholeRowsSelected_selectsTheMovedRowsWithoutARegion()
    {
        final TestContext context = contextWithWholeRowsSelected(0, 1);

        new MoveRowsDownAction(context).run();

        assertThat(context.selectedRows).as("The two rows must stay selected, one row further down.")
                .isEqualTo(new Point(1, 2));
        assertThat(context.newlySelectedRegions)
                .as("Selecting regions scrolls the grid to the first column of the topmost one.").isNull();
    }

    @Test
    void testMoveRowsUp_withWholeRowsSelected_selectsTheMovedRowsWithoutARegion()
    {
        final TestContext context = contextWithWholeRowsSelected(1, 2);

        new MoveRowsUpAction(context).run();

        assertThat(context.selectedRows).as("The two rows must stay selected, one row further up.")
                .isEqualTo(new Point(0, 2));
        assertThat(context.newlySelectedRegions)
                .as("Selecting regions scrolls the grid to the first column of the topmost one.").isNull();
    }

    private TestContext contextWithWholeRowsSelected(final Integer... rowIndexes)
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/><USERS ID=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        context.rowIndexes = List.of(rowIndexes);
        context.columnIndexes = List.of(0);
        context.wholeRowsSelected = true;
        return context;
    }

    @Test
    void testMoveRowsDown_withADifferentRegionSelectedInEachRow_keepsExactlyThoseRegionsSelected()
    {
        final FlatXmlDatasetDocument datasetDocument = create("<dataset><T A=\"1\" B=\"1\" C=\"1\"/>"
                + "<T A=\"2\" B=\"2\" C=\"2\"/><T A=\"3\" B=\"3\" C=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0, 1);
        context.columnIndexes = List.of(0, 1, 2);
        context.selectedRegions = List.of(new Rectangle(1, 0, 2, 1), new Rectangle(0, 1, 1, 1));

        new MoveRowsDownAction(context).run();

        assertThat(context.newlySelectedRegions)
                .as("Each region must go down with its row, and keep its columns.")
                .containsExactly(new Rectangle(1, 1, 2, 1), new Rectangle(0, 2, 1, 1));
    }

    @Test
    void testUpdate_forMoveRowsUpAndDown_disabledWhenNotContiguousOrAtTheEdge()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/><USERS ID=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        final MoveRowsUpAction up = new MoveRowsUpAction(context);
        final MoveRowsDownAction down = new MoveRowsDownAction(context);

        context.rowIndexes = List.of(0, 2);
        up.update(context.getSelection());
        down.update(context.getSelection());
        assertThat(up.isEnabled()).as("A non-contiguous selection must disable Move Rows Up.").isFalse();
        assertThat(down.isEnabled()).as("A non-contiguous selection must disable Move Rows Down.")
                .isFalse();

        context.rowIndexes = List.of(0, 1);
        up.update(context.getSelection());
        down.update(context.getSelection());
        assertThat(up.isEnabled()).as("A block already at the top must disable Move Rows Up.").isFalse();
        assertThat(down.isEnabled()).as("A block not at the bottom must enable Move Rows Down.").isTrue();

        context.rowIndexes = List.of(1, 2);
        up.update(context.getSelection());
        down.update(context.getSelection());
        assertThat(up.isEnabled()).as("A block not at the top must enable Move Rows Up.").isTrue();
        assertThat(down.isEnabled()).as("A block already at the bottom must disable Move Rows Down.")
                .isFalse();
    }
}
