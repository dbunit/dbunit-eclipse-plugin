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
 * Tests {@link DuplicateRowsAction} against the Commands specification: the copies go directly after the
 * selected rows, and they are selected.
 */
class DuplicateRowsActionTest extends GridActionFixture
{
    @Test
    void testDuplicateRows_withTwoRowsSelected_insertsCopiesDirectlyAfterThemAndSelectsTheNewBlock()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/><USERS ID=\"3\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "USERS");
        context.rowIndexes = List.of(0, 1);
        context.columnIndexes = List.of(0);
        context.selectedRegions = List.of(new Rectangle(0, 0, 1, 2));
        final DuplicateRowsAction action = new DuplicateRowsAction(context);

        action.run();

        final DatasetTable table = datasetDocument.getModel().findTable("USERS").orElseThrow();
        assertThat(table.getRows()).as("Duplicating two rows must add two rows.").hasSize(5);
        assertThat(table.getRows().get(2).getValue(0)).as("The duplicate block must copy the first row.")
                .isEqualTo("1");
        assertThat(table.getRows().get(3).getValue(0))
                .as("The duplicate block must copy the second row, in order.").isEqualTo("2");
        assertThat(context.newlySelectedRegions).as("Duplicate Rows must select the new block.")
                .containsExactly(new Rectangle(0, 2, 1, 2));
    }

    @Test
    void testDuplicateRows_withRegionsInRowsThatAreNotAdjacent_selectsTheSameCellsOfTheCopies()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset>" + "<T A=\"1\" B=\"2\" C=\"3\"/>".repeat(5) + "</dataset>");
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0, 2, 3);
        context.columnIndexes = List.of(0, 2);
        context.selectedRegions = List.of(new Rectangle(0, 0, 1, 1), new Rectangle(2, 2, 1, 2));

        new DuplicateRowsAction(context).run();

        assertThat(context.newlySelectedRegions)
                .as("The copies of the three rows are adjacent, after the last of the rows.")
                .containsExactly(new Rectangle(0, 4, 1, 1), new Rectangle(2, 5, 1, 2));
    }

    @Test
    void testDuplicateRows_withWholeRowsSelected_selectsTheCopiesWithoutARegion()
    {
        final TestContext context = contextWithWholeRowsSelected(0, 1);

        new DuplicateRowsAction(context).run();

        assertThat(context.selectedRows)
                .as("Whole rows must be selected as rows, which keeps the columns in view.")
                .isEqualTo(new Point(2, 2));
        assertThat(context.newlySelectedRegions)
                .as("Selecting regions scrolls the grid to the first column of the topmost one.").isNull();
    }

    @Test
    void testDuplicateRows_withWholeRowsSelectedThatAreNotAdjacent_selectsTheAdjacentCopies()
    {
        final TestContext context = contextWithWholeRowsSelected(0, 2);

        new DuplicateRowsAction(context).run();

        assertThat(context.selectedRows)
                .as("The two copies are adjacent, after the last selected row, so one block holds them.")
                .isEqualTo(new Point(3, 2));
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
}
