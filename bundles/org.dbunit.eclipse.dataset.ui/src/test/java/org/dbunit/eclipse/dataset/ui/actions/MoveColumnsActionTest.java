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
import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link MoveColumnsLeftAction} and {@link MoveColumnsRightAction}, which share
 * {@link MoveColumnsAction}: moving a block of columns, the selection that stays on it, a move that the
 * dataset refuses, and when the actions are enabled.
 */
class MoveColumnsActionTest extends GridActionFixture
{
    private static final String FOUR_COLUMNS =
            "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/><T A=\"5\" B=\"6\" C=\"7\" D=\"8\"/>"
                    + "<T A=\"9\" B=\"10\" C=\"11\" D=\"12\"/></dataset>";

    private static List<String> columnNames(final FlatXmlDatasetDocument datasetDocument)
    {
        return datasetDocument.requireTable("T").getColumns().stream().map(DatasetColumn::name).toList();
    }

    @Test
    void testMoveColumnsLeft_withAContiguousBlockSelected_movesItLeftAndKeepsItsCellsSelected()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(1, 2);
        context.columnIndexes = List.of(1, 2);
        context.selectedRegions = List.of(new Rectangle(1, 1, 2, 2));

        new MoveColumnsLeftAction(context).run();

        assertThat(columnNames(datasetDocument)).as("B and C must move past A together.")
                .containsExactly("B", "C", "A", "D");
        assertThat(context.newlySelectedRegions).as("The cells that were selected must stay selected.")
                .containsExactly(new Rectangle(0, 1, 2, 2));
        assertThat(context.selectedColumns).as("Only some rows were selected, so no whole column may be.")
                .isNull();
    }

    @Test
    void testMoveColumnsRight_withAContiguousBlockSelected_movesItRightAndKeepsItsCellsSelected()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0);
        context.columnIndexes = List.of(1, 2);
        context.selectedRegions = List.of(new Rectangle(1, 0, 2, 1));

        new MoveColumnsRightAction(context).run();

        assertThat(columnNames(datasetDocument)).as("B and C must move past D together.")
                .containsExactly("A", "D", "B", "C");
        assertThat(context.newlySelectedRegions).as("The cells that were selected must stay selected.")
                .containsExactly(new Rectangle(2, 0, 2, 1));
    }

    @Test
    void testMoveColumnsLeft_whenTheSelectedRowsHaveAGap_leavesTheRowInTheGapUnselected()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0, 2);
        context.columnIndexes = List.of(1);
        context.selectedRegions = List.of(new Rectangle(1, 0, 1, 1), new Rectangle(1, 2, 1, 1));

        new MoveColumnsLeftAction(context).run();

        assertThat(columnNames(datasetDocument)).as("B must move past A in every row.")
                .containsExactly("B", "A", "C", "D");
        assertThat(context.newlySelectedRegions).as("The two cells must stay selected, and no other.")
                .containsExactly(new Rectangle(0, 0, 1, 1), new Rectangle(0, 2, 1, 1));
    }

    @Test
    void testMoveColumnsRight_whenEveryRowHasADifferentCellSelected_selectsNoWholeColumn()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0, 1, 2);
        context.columnIndexes = List.of(0, 1);
        context.selectedRegions = List.of(new Rectangle(0, 0, 1, 1), new Rectangle(1, 1, 1, 2));

        new MoveColumnsRightAction(context).run();

        assertThat(context.newlySelectedRegions).as("Each region must go right with its column.")
                .containsExactly(new Rectangle(1, 0, 1, 1), new Rectangle(2, 1, 1, 2));
        assertThat(context.selectedColumns).as("A cell in every row does not make a whole column.").isNull();
    }

    @Test
    void testMoveColumnsRight_whenEveryRowIsSelected_selectsTheWholeColumns()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0, 1, 2);
        context.columnIndexes = List.of(0);
        context.selectedRegions = List.of(new Rectangle(0, 0, 1, 3));

        new MoveColumnsRightAction(context).run();

        assertThat(columnNames(datasetDocument)).as("A must move past B.")
                .containsExactly("B", "A", "C", "D");
        assertThat(context.selectedColumns)
                .as("Whole columns must be selected as such, so that the rows do not scroll.")
                .isEqualTo(new Point(1, 1));
        assertThat(context.newlySelectedRegions).as("Selecting regions scrolls the grid to its first row.")
                .isNull();
    }

    @Test
    void testMoveColumnsLeft_whenAnEarlierRowOrdersTheColumns_changesNothing()
    {
        final FlatXmlDatasetDocument datasetDocument =
                create("<dataset><T A=\"1\" B=\"2\"/><T A=\"3\" C=\"4\"/></dataset>");
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(1);
        context.columnIndexes = List.of(2);

        new MoveColumnsLeftAction(context).run();

        assertThat(columnNames(datasetDocument)).as("C cannot go before a column of the first row.")
                .containsExactly("A", "B", "C");
        assertThat(context.newlySelectedRegions).as("A move that was refused must not move the selection.")
                .isNull();
    }

    @Test
    void testUpdate_forMoveColumnsLeftAndRight_fitsThePlaceOfTheSelectedBlock()
    {
        final FlatXmlDatasetDocument datasetDocument = create(FOUR_COLUMNS);
        final TestContext context = new TestContext(datasetDocument, "T");
        context.rowIndexes = List.of(0);

        assertThat(enabledFor(context, List.of())).as("Without a selected column neither fits.")
                .containsExactly(false, false);
        assertThat(enabledFor(context, List.of(0, 2))).as("Columns with a gap cannot move.")
                .containsExactly(false, false);
        assertThat(enabledFor(context, List.of(0, 1))).as("A block at the left edge can only go right.")
                .containsExactly(false, true);
        assertThat(enabledFor(context, List.of(1, 2))).as("A block in the middle can go both ways.")
                .containsExactly(true, true);
        assertThat(enabledFor(context, List.of(2, 3))).as("A block at the right edge can only go left.")
                .containsExactly(true, false);
        assertThat(enabledFor(context, List.of(0, 1, 2, 3))).as("All columns have nowhere to go.")
                .containsExactly(false, false);
    }

    /**
     * Returns whether Move Columns Left and Move Columns Right are enabled for the selected columns.
     */
    private static List<Boolean> enabledFor(final TestContext context, final List<Integer> columnIndexes)
    {
        context.columnIndexes = columnIndexes;
        final MoveColumnsLeftAction left = new MoveColumnsLeftAction(context);
        final MoveColumnsRightAction right = new MoveColumnsRightAction(context);
        left.update(context.getSelection());
        right.update(context.getSelection());
        return List.of(left.isEnabled(), right.isEnabled());
    }
}
