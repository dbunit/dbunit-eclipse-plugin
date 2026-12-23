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
package org.dbunit.eclipse.dataset.core.flatxml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.edit.ColumnMoveTargets;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEdit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests {@link ColumnMoveEdits}: where a block of columns can go, the edits that move it, and that dbUnit
 * loads the columns in the new order.
 */
class ColumnMoveEditsTest
{
    private static final String LATER_ROW_ADDS_COLUMNS =
            "<dataset>\n  <T A=\"1\" B=\"2\"/>\n  <T A=\"3\" C=\"4\" B=\"5\" D=\"6\" E=\"7\"/>\n</dataset>\n";

    private static DatasetTable tableOf(final ParsedDataset parsed)
    {
        return parsed.model().getTables().get(0);
    }

    private static ColumnMoveTargets targets(final ParsedDataset parsed, final int firstColumnIndex,
            final int columnCount)
    {
        final DatasetTable table = tableOf(parsed);
        return new ColumnMoveEdits(parsed.editContext()).targets(table.getKey(), table, firstColumnIndex,
                columnCount);
    }

    private static List<TextEdit> moveEdits(final ParsedDataset parsed, final int firstColumnIndex,
            final int columnCount, final int target)
    {
        final DatasetTable table = tableOf(parsed);
        return new ColumnMoveEdits(parsed.editContext()).moveEdits(table.getKey(), table, firstColumnIndex,
                columnCount, target);
    }

    private static String moved(final String text, final int firstColumnIndex, final int columnCount,
            final int target) throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(text);
        return parsed.apply(moveEdits(parsed, firstColumnIndex, columnCount, target));
    }

    private static List<String> columnNames(final String text)
    {
        return tableOf(ParsedDataset.of(text)).getColumns().stream().map(DatasetColumn::name).toList();
    }

    @Test
    void testMoveEdits_whenMovingAColumnLeft_reordersTheAttributesOfEveryRowThatHasIt() throws Exception
    {
        final String text = "<dataset>\n  <T A=\"1\" B=\"2\" C=\"3\"/>\n  <T A=\"4\" C=\"5\"/>\n</dataset>\n";

        assertThat(moved(text, 2, 1, 0)).as("C must come first in both rows.").isEqualTo(
                "<dataset>\n  <T C=\"3\" A=\"1\" B=\"2\"/>\n  <T C=\"5\" A=\"4\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenMovingABlockRight_keepsTheBlocksOwnOrder() throws Exception
    {
        final String text = "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/></dataset>";

        assertThat(moved(text, 0, 2, 3)).as("A and B must go together to between C and D.")
                .isEqualTo("<dataset><T C=\"3\" A=\"1\" B=\"2\" D=\"4\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenMovingABlockLast_putsItAfterTheLastColumn() throws Exception
    {
        final String text = "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/></dataset>";

        assertThat(moved(text, 1, 2, 4)).as("The column count as the target puts the block last.")
                .isEqualTo("<dataset><T A=\"1\" D=\"4\" B=\"2\" C=\"3\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenTheTagSpansLines_keepsTheWhitespaceOfEachSlot() throws Exception
    {
        final String text = "<dataset>\n<USERS ID=\"1\" NAME=\"Alice\"\n       EMAIL=\"a@x\"/>\n"
                + "<USERS ID=\"2\" NAME='Bob' EMAIL=\"b@x\"/>\n<USERS ID=\"3\"/>\n</dataset>\n";

        assertThat(moved(text, 1, 1, 0)).as("The line break must stay after the second attribute.")
                .isEqualTo("<dataset>\n<USERS NAME=\"Alice\" ID=\"1\"\n       EMAIL=\"a@x\"/>\n"
                        + "<USERS NAME='Bob' ID=\"2\" EMAIL=\"b@x\"/>\n<USERS ID=\"3\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenARowLacksTheMovedColumns_leavesItsStartTagAlone()
    {
        final String text = "<dataset><T A=\"1\" B=\"2\" C=\"3\"/><T A=\"4\" B=\"5\"/></dataset>";

        final List<TextEdit> edits = moveEdits(ParsedDataset.of(text), 2, 1, 0);

        assertThat(edits).as("Only the row that has C needs an edit.").singleElement()
                .isInstanceOfSatisfying(ReplaceEdit.class, edit ->
                {
                    assertThat(edit.getOffset()).as("The edit starts after the name of the element.")
                            .isEqualTo(text.indexOf(" A=\"1\""));
                    assertThat(edit.getLength()).as("The edit covers the attributes and nothing else.")
                            .isEqualTo(" A=\"1\" B=\"2\" C=\"3\"".length());
                    assertThat(edit.getText()).as("The edit writes the attributes in the new order.")
                            .isEqualTo(" C=\"3\" A=\"1\" B=\"2\"");
                });
    }

    @Test
    void testMoveEdits_whenARowSpellsTheMovedColumnInTwoWays_keepsBothSpellingsInTheirOrder()
            throws Exception
    {
        final String text = "<dataset><T A=\"1\" b=\"2\" C=\"3\" B=\"4\"/></dataset>";

        assertThat(moved(text, 1, 1, 0)).as("The last spelling must stay last, because its value wins.")
                .isEqualTo("<dataset><T b=\"2\" B=\"4\" A=\"1\" C=\"3\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenValuesUseSingleQuotesAndCharacterReferences_copiesThemByteForByte()
            throws Exception
    {
        final String text = "<dataset><T A=\"&#65;&amp;\" B = '\"x\"&#10;'/></dataset>";

        assertThat(moved(text, 1, 1, 0)).as("The text of each attribute must move as it is.")
                .isEqualTo("<dataset><T B = '\"x\"&#10;' A=\"&#65;&amp;\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenARowIsOutOfColumnOrder_keepsTheOrderOfItsOtherAttributes() throws Exception
    {
        final String text = "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/>"
                + "<T C=\"5\" B=\"6\" A=\"7\" D=\"8\"/></dataset>";

        assertThat(moved(text, 3, 1, 1)).as("In the second row, D goes before C and B, which keep their order.")
                .isEqualTo("<dataset><T A=\"1\" D=\"4\" B=\"2\" C=\"3\"/>"
                        + "<T D=\"8\" C=\"5\" B=\"6\" A=\"7\"/></dataset>");
    }

    @Test
    void testMoveEdits_forEveryAllowedMove_givesTheModelTheIntendedColumnOrder() throws Exception
    {
        final List<String> texts = List.of(LATER_ROW_ADDS_COLUMNS,
                "<dataset><T A=\"1\" B=\"2\" C=\"3\" D=\"4\"/><T D=\"5\" B=\"6\"/></dataset>",
                "<dataset><T C=\"1\"/><T B=\"2\" A=\"3\" C=\"4\"/><T E=\"5\" A=\"6\" D=\"7\"/></dataset>",
                "<dataset><T A=\"1\" b=\"2\" B=\"3\" C=\"4\"/><T c=\"5\" D=\"6\" a=\"7\" E=\"8\"/></dataset>");
        for (final String text : texts)
        {
            final List<String> names = columnNames(text);
            for (int first = 0; first < names.size(); first++)
            {
                for (int count = 1; count <= names.size() - first; count++)
                {
                    assertEveryAllowedMoveGivesTheOrder(text, names, first, count);
                }
            }
        }
    }

    private static void assertEveryAllowedMoveGivesTheOrder(final String text, final List<String> names,
            final int first, final int count) throws Exception
    {
        final ColumnMoveTargets targets = targets(ParsedDataset.of(text), first, count);
        for (int target = 0; target <= names.size(); target++)
        {
            if (targets.allows(target) && ColumnMoveTargets.movesBlock(first, count, target))
            {
                assertThat(columnNames(moved(text, first, count, target)))
                        .as("Moving " + count + " column(s) from " + first + " to " + target + " in " + text)
                        .isEqualTo(ColumnMoveEdits.moved(names, first, count, target));
            }
        }
    }

    @Test
    void testTargets_whenTheFirstRowHasEveryColumn_allowsEveryTarget()
    {
        final ParsedDataset parsed = ParsedDataset.of("<dataset><T A=\"1\" B=\"2\" C=\"3\"/></dataset>");

        assertThat(targets(parsed, 1, 1)).as("One group holds all columns, so B can go anywhere.")
                .isEqualTo(new ColumnMoveTargets(0, 3, NLS.bind(Messages.Edit_moveColumnOutsideRowGroup,
                        new Object[] { "B", "T", 0 })));
    }

    @Test
    void testTargets_whenTheBlockIsDeclaredInTheDtd_refusesEveryTarget()
    {
        final ParsedDataset parsed =
                ParsedDataset.withDtd("<dataset><T A=\"1\" B=\"2\"/></dataset>", "<!ELEMENT dataset (T*)>"
                        + "<!ELEMENT T EMPTY><!ATTLIST T A CDATA #IMPLIED B CDATA #IMPLIED>");

        assertThat(targets(parsed, 1, 1)).as("The DTD orders the declared columns.").isEqualTo(
                ColumnMoveTargets.none(NLS.bind(Messages.Edit_moveDeclaredColumn, "B", "T")));
    }

    @Test
    void testTargets_whenTheBlockFirstAppearsInALaterRow_allowsOnlyTheTargetsOfItsGroup()
    {
        final ParsedDataset parsed = ParsedDataset.of(LATER_ROW_ADDS_COLUMNS);

        assertThat(targets(parsed, 3, 1)).as("The second row is the first to have C, D, and E.")
                .isEqualTo(new ColumnMoveTargets(2, 5, NLS.bind(Messages.Edit_moveColumnOutsideRowGroup,
                        new Object[] { "D", "T", 1 })));
    }

    @Test
    void testTargets_whenTheFirstRowOrdersTheBlock_refusesOtherTargetsWithAdviceThatFitsTheFirstRow()
    {
        final ParsedDataset parsed = ParsedDataset.of(LATER_ROW_ADDS_COLUMNS);

        assertThat(targets(parsed, 0, 1).refusal()).as("No row is earlier than the first one.")
                .contains("row 0 is the first to have")
                .endsWith("give the earlier of the two rows values for both columns.");
    }

    @Test
    void testTargets_whenTheBlockIsPending_allowsOnlyTheTargetsAmongThePendingColumns()
    {
        final ParsedDataset parsed = ParsedDataset.withPendingColumns("<dataset><T A=\"1\"/></dataset>",
                "T", List.of("P", "Q", "R"));

        assertThat(targets(parsed, 2, 2)).as("The pending columns stay after the columns that rows have.")
                .isEqualTo(new ColumnMoveTargets(1, 4,
                        NLS.bind(Messages.Edit_movePendingColumnOutsideGroup, "Q", "T")));
    }

    @Test
    void testTargets_whenTheBlockSpansTwoGroups_refusesEveryTarget()
    {
        final ParsedDataset parsed = ParsedDataset.of(LATER_ROW_ADDS_COLUMNS);

        assertThat(targets(parsed, 1, 2)).as("Different rows order B and C.").isEqualTo(
                ColumnMoveTargets.none(NLS.bind(Messages.Edit_moveColumnsOfDifferentGroups, "T")));
    }

    @Test
    void testTargets_whenTheBlockIsOutOfRange_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of("<dataset><T A=\"1\" B=\"2\"/></dataset>");

        final List<int[]> blocks = List.of(new int[] { -1, 1 }, new int[] { 0, 0 }, new int[] { 1, 2 },
                new int[] { 2, 1 }, new int[] { 1, Integer.MAX_VALUE });
        for (final int[] block : blocks)
        {
            assertThatThrownBy(() -> targets(parsed, block[0], block[1]))
                    .as("The table has no block of " + block[1] + " column(s) at " + block[0] + ".")
                    .isInstanceOf(DatasetEditException.class)
                    .hasMessage(NLS.bind(Messages.Edit_columnMoveOutOfRange, "T"));
        }
    }

    @Test
    void testMoved_whenMovingLeftAndRight_returnsTheNewOrder()
    {
        final List<String> items = List.of("A", "B", "C", "D");

        assertThat(ColumnMoveEdits.moved(items, 2, 2, 1)).as("C and D go before B.")
                .containsExactly("A", "C", "D", "B");
        assertThat(ColumnMoveEdits.moved(items, 0, 1, 4)).as("A goes last.")
                .containsExactly("B", "C", "D", "A");
    }

    @Test
    void testMoveEdits_afterTheMove_dbUnitLoadsTheColumnsInTheNewOrder(@TempDir final Path tempDir)
            throws Exception
    {
        final String text = moved("<dataset>\n  <T A=\"1\" B=\"2\" C=\"3\"/>\n  <T C=\"4\" A=\"5\"/>\n"
                + "</dataset>\n", 2, 1, 0);

        assertThat(dbUnitColumnNames(tempDir, text, false)).as("dbUnit takes the columns from the first row.")
                .containsExactly("C", "A", "B");
        assertThat(dbUnitColumnNames(tempDir, text, true)).as("Column sensing must give the same order.")
                .containsExactly("C", "A", "B");
    }

    @Test
    void testMoveEdits_ofColumnsThatALaterRowAdds_dbUnitSensesThemInTheNewOrder(@TempDir final Path tempDir)
            throws Exception
    {
        final String text = moved(LATER_ROW_ADDS_COLUMNS, 4, 1, 2);

        assertThat(dbUnitColumnNames(tempDir, text, true))
                .as("Column sensing appends the columns of the second row in their new order.")
                .containsExactly("A", "B", "E", "C", "D");
    }

    private static List<String> dbUnitColumnNames(final Path tempDir, final String text,
            final boolean sensing) throws Exception
    {
        final Path file = tempDir.resolve("moved-columns.xml");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        final FlatXmlDataSetBuilder builder = new FlatXmlDataSetBuilder().setColumnSensing(sensing);
        return new ArrayList<>(DbUnitParity.columnNames(builder.build(file.toFile()).getTable("T")));
    }
}
