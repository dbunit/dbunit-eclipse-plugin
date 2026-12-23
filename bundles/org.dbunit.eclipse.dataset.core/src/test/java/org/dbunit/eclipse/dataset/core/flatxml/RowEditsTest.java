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

import java.util.List;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.TextEdit;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link RowEdits}: the edits that it plans to duplicate, delete, and move rows, applied to the text,
 * and the selections and moves that it refuses.
 */
class RowEditsTest
{
    private static final String BOB = "  <USERS ID=\"1\" NAME=\"Bob\"/>\n";

    private static final String ALICE = "  <USERS ID=\"2\" NAME=\"Alice\"/>\n";

    private static final String CARL = "  <USERS ID=\"3\" NAME=\"Carl\"/>\n";

    private static final String DAVE = "  <USERS ID=\"4\" NAME=\"Dave\"/>\n";

    private static final String ORDER = "  <ORDERS ID=\"10\"/>\n";

    private static final String BOB_WITH_EMAIL = "  <USERS ID=\"1\" NAME=\"Bob\" EMAIL=\"b@x.org\"/>\n";

    private static final String CARL_WITH_EMAIL = "  <USERS ID=\"3\" NAME=\"Carl\" EMAIL=\"c@x.org\"/>\n";

    private static final String TEXT = dataset(BOB, ALICE, CARL, ORDER);

    private static String dataset(final String... lines)
    {
        return "<dataset>\n" + String.join("", lines) + "</dataset>\n";
    }

    private static RowEdits rowEditsFor(final ParsedDataset parsed)
    {
        return new RowEdits(parsed.editContext());
    }

    private static DatasetTable usersOf(final ParsedDataset parsed)
    {
        return parsed.model().findTable("USERS").orElseThrow();
    }

    private static String duplicated(final String text, final int... rowIndexes) throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(text);
        return parsed.apply(rowEditsFor(parsed).duplicateEdits("USERS", usersOf(parsed), rowIndexes));
    }

    private static String deleted(final String text, final int... rowIndexes) throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(text);
        return parsed.apply(rowEditsFor(parsed).deleteEdits("USERS", usersOf(parsed), rowIndexes));
    }

    private static String deleted(final ParsedDataset parsed, final int... rowIndexes) throws Exception
    {
        return parsed.apply(rowEditsFor(parsed).deleteEdits("USERS", usersOf(parsed), rowIndexes));
    }

    private static List<TextEdit> moveEditsOf(final ParsedDataset parsed, final int firstRowIndex,
            final int rowCount, final int delta)
    {
        return rowEditsFor(parsed).moveEdits("USERS", usersOf(parsed), firstRowIndex, rowCount, delta);
    }

    private static String moved(final int firstRowIndex, final int rowCount, final int delta) throws Exception
    {
        return moved(TEXT, firstRowIndex, rowCount, delta);
    }

    private static String moved(final String text, final int firstRowIndex, final int rowCount,
            final int delta) throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(text);
        return parsed.apply(moveEditsOf(parsed, firstRowIndex, rowCount, delta));
    }

    @Test
    void testDuplicateEdits_whenOneRowIsGiven_insertsACopyRightAfterIt() throws Exception
    {
        assertThat(duplicated(TEXT, 0)).as("The copy must follow its row on a line of its own.")
                .isEqualTo(dataset(BOB, BOB, ALICE, CARL, ORDER));
    }

    @Test
    void testDuplicateEdits_whenSeveralRowsAreGiven_insertsTheCopiesAfterTheLastOfThem() throws Exception
    {
        assertThat(duplicated(TEXT, 0, 2)).as("The copies go after the last selected row, in row order.")
                .isEqualTo(dataset(BOB, ALICE, CARL, BOB, CARL, ORDER));
    }

    @Test
    void testDuplicateEdits_whenACommentFollowsTheRowOnItsLine_insertsTheCopyAfterTheComment()
            throws Exception
    {
        final String commentedBob = "  <USERS ID=\"1\" NAME=\"Bob\"/> <!-- parent -->\n";

        assertThat(duplicated(dataset(commentedBob, ALICE), 0))
                .as("The comment must stay behind its row, and the copy must not get it.")
                .isEqualTo(dataset(commentedBob, BOB, ALICE));
    }

    @Test
    void testDuplicateEdits_whenCommentsFollowRowsThatAreNotAdjacent_insertsTheCopiesAfterTheLastComment()
            throws Exception
    {
        final String commentedBob = "  <USERS ID=\"1\" NAME=\"Bob\"/> <!-- parent -->\n";
        final String commentedCarl =
                "  <USERS ID=\"3\" NAME=\"Carl\"/><!-- child --> <!-- of\n    Bob -->\n";

        assertThat(duplicated(dataset(commentedBob, ALICE, commentedCarl, ORDER), 0, 2))
                .as("Every comment must stay behind its row, a comment of two lines included.")
                .isEqualTo(dataset(commentedBob, ALICE, commentedCarl, BOB, CARL, ORDER));
    }

    @Test
    void testDuplicateEdits_whenAnElementFollowsTheCommentOnTheLine_insertsTheCopyRightAfterTheRow()
            throws Exception
    {
        final String result =
                duplicated("<dataset><USERS ID=\"1\"/><!-- next --><USERS ID=\"2\"/></dataset>", 0);

        assertThat(result).as("A comment before another element may belong to that element.").isEqualTo(
                "<dataset><USERS ID=\"1\"/>\n<USERS ID=\"1\"/><!-- next --><USERS ID=\"2\"/></dataset>");
    }

    @Test
    void testDuplicateEdits_whenTheEndTagFollowsTheCommentOnTheLine_insertsTheCopyAfterTheComment()
            throws Exception
    {
        assertThat(duplicated("<dataset><USERS ID=\"1\"/> <!-- parent --></dataset>", 0))
                .as("The comment must stay behind its row.")
                .isEqualTo("<dataset><USERS ID=\"1\"/> <!-- parent -->\n<USERS ID=\"1\"/></dataset>");
    }

    @Test
    void testDuplicateEdits_whenTheRowsAreNotInOrder_copiesThemInRowOrder() throws Exception
    {
        assertThat(duplicated(TEXT, 2, 0)).as("The selection is sorted first.")
                .isEqualTo(dataset(BOB, ALICE, CARL, BOB, CARL, ORDER));
    }

    @Test
    void testDuplicateEdits_whenARowIsGivenTwice_copiesItTwice() throws Exception
    {
        assertThat(duplicated(TEXT, 1, 1)).as("A repeated row index is not removed.")
                .isEqualTo(dataset(BOB, ALICE, ALICE, ALICE, CARL, ORDER));
    }

    @Test
    void testDuplicateEdits_whenNoRowIsGiven_makesNoEdit()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = rowEditsFor(parsed).duplicateEdits("USERS", usersOf(parsed), new int[0]);

        assertThat(edits).as("Nothing selected means nothing to copy.").isEmpty();
    }

    @Test
    void testDuplicateEdits_whenARowDoesNotExist_throwsDatasetEditException()
    {
        assertThatThrownBy(() -> duplicated(TEXT, 3)).as("Only rows of the table can be copied.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_rowOutOfRange, 3, "USERS"));
    }

    @Test
    void testDeleteEdits_whenOneRowIsGiven_removesItsWholeLine() throws Exception
    {
        assertThat(deleted(TEXT, 1)).as("No blank line may be left behind.")
                .isEqualTo(dataset(BOB, CARL, ORDER));
    }

    @Test
    void testDeleteEdits_whenSeveralRowsAreGiven_removesEachLine() throws Exception
    {
        assertThat(deleted(TEXT, 2, 0)).as("Every selected row must go, whatever the order of the selection.")
                .isEqualTo(dataset(ALICE, ORDER));
    }

    @Test
    void testDeleteEdits_whenEveryRowOfATableWithoutMarkerIsGiven_leavesAnEmptyElement() throws Exception
    {
        assertThat(deleted(TEXT, 0, 1, 2)).as("The table must stay in the document as an empty element.")
                .isEqualTo(dataset("  <USERS/>\n", ORDER));
    }

    @Test
    void testDeleteEdits_whenEveryRowOfATableWithAMarkerIsGiven_removesAllTheRows() throws Exception
    {
        final String text = dataset("  <USERS ID=\"1\"/>\n", "  <USERS/>\n");

        assertThat(deleted(text, 0)).as("The marker already keeps the table in the document.")
                .isEqualTo(dataset("  <USERS/>\n"));
    }

    @Test
    void testDeleteEdits_whenEveryRowOfATableWithDefaultValuesIsGiven_leavesNoEmptyElement() throws Exception
    {
        final String text = dataset("  <USERS ID=\"1\"/>\n", "  <USERS ID=\"2\"/>\n", ORDER);
        final ParsedDataset parsed = ParsedDataset.withDtd(text,
                "<!ELEMENT dataset (USERS*, ORDERS*)>\n<!ELEMENT USERS EMPTY>\n<!ELEMENT ORDERS EMPTY>\n"
                        + "<!ATTLIST USERS ID CDATA #REQUIRED STATUS CDATA \"ACTIVE\">\n"
                        + "<!ATTLIST ORDERS ID CDATA #REQUIRED>");

        final List<TextEdit> edits =
                rowEditsFor(parsed).deleteEdits("USERS", usersOf(parsed), new int[] { 0, 1 });

        assertThat(parsed.apply(edits)).as("An empty element would be a row of default values in dbUnit, "
                + "so every row must go; the DTD keeps the table.").isEqualTo(dataset(ORDER));
    }

    @Test
    void testDeleteEdits_whenAnEmptyElementIsARowOfDefaultValues_removesItsLineLikeAnyRow() throws Exception
    {
        final String text = dataset("  <USERS ID=\"1\"/>\n", "  <USERS/>\n");
        final ParsedDataset parsed = ParsedDataset.withDtd(text,
                "<!ELEMENT dataset (USERS*)>\n<!ELEMENT USERS EMPTY>\n"
                        + "<!ATTLIST USERS ID CDATA #REQUIRED STATUS CDATA \"ACTIVE\">");

        final List<TextEdit> edits =
                rowEditsFor(parsed).deleteEdits("USERS", usersOf(parsed), new int[] { 1 });

        assertThat(parsed.apply(edits)).as("The empty element is the table's second row.")
                .isEqualTo(dataset("  <USERS ID=\"1\"/>\n"));
    }

    @Test
    void testDeleteEdits_whenTheRowSharesItsLine_removesTheElementAlone() throws Exception
    {
        final String text = "<dataset><USERS ID=\"1\"/><USERS ID=\"2\"/></dataset>\n";

        assertThat(deleted(text, 0)).as("A row on a shared line must not take the line with it.")
                .isEqualTo("<dataset><USERS ID=\"2\"/></dataset>\n");
    }

    @Test
    void testDeleteEdits_whenNoRowIsGiven_makesNoEdit()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = rowEditsFor(parsed).deleteEdits("USERS", usersOf(parsed), new int[0]);

        assertThat(edits).as("Nothing selected means nothing to delete.").isEmpty();
    }

    @Test
    void testDeleteEdits_whenARowDoesNotExist_throwsDatasetEditException()
    {
        assertThatThrownBy(() -> deleted(TEXT, -1)).as("Only rows of the table can be deleted.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_rowOutOfRange, -1, "USERS"));
    }

    @Test
    void testDeleteEdits_whenTheNextRowLacksAColumnThatAnotherRowHas_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThatThrownBy(() -> deleted(parsed, 0))
                .as("Alice would become the first row without an EMAIL, which dbUnit would ignore in Carl.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testDeleteEdits_whenNoRemainingRowHasTheColumnTheNextRowLacks_isAllowed() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL));

        assertThat(deleted(parsed, 0)).as("Nothing is lost when no remaining row has an EMAIL.")
                .isEqualTo(dataset(ALICE, CARL));
    }

    @Test
    void testDeleteEdits_whenTheNextRowHasEveryColumnOfTheDeletedFirstRow_isAllowed() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB, CARL_WITH_EMAIL));

        assertThat(deleted(parsed, 0)).as("The new first row has more columns than the old one.")
                .isEqualTo(dataset(CARL_WITH_EMAIL));
    }

    @Test
    void testDeleteEdits_whenTheFirstTwoRowsGoAndTheThirdHasEveryColumn_isAllowed() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThat(deleted(parsed, 0, 1)).as("The third row becomes the first row, and it has every column.")
                .isEqualTo(dataset(CARL_WITH_EMAIL));
    }

    @Test
    void testDeleteEdits_whenARowAfterTheFirstGoes_isAllowedWhateverItHas() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThat(deleted(parsed, 1)).as("The first row stays, so dbUnit still takes its columns.")
                .isEqualTo(dataset(BOB_WITH_EMAIL, CARL_WITH_EMAIL));
    }

    @Test
    void testDeleteEdits_whenEveryRowGoesAndTheTableHasNoOtherRow_isAllowed() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThat(deleted(parsed, 0, 1, 2)).as("No row stays, so no value is lost.")
                .isEqualTo(dataset("  <USERS/>\n"));
    }

    @Test
    void testDeleteEdits_whenTheDocumentHasADtd_allowsTheNextRowToLackAColumn() throws Exception
    {
        final String text =
                "<!DOCTYPE dataset SYSTEM \"my.dtd\">" + dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL);
        final ParsedDataset parsed = ParsedDataset.withDtd(text,
                "<!ELEMENT dataset (USERS*)><!ATTLIST USERS ID CDATA #IMPLIED NAME CDATA #IMPLIED"
                        + " EMAIL CDATA #IMPLIED>");

        assertThat(deleted(parsed, 0)).as("With a DTD, dbUnit takes the columns from the DTD.")
                .isEqualTo("<!DOCTYPE dataset SYSTEM \"my.dtd\">" + dataset(ALICE, CARL_WITH_EMAIL));
    }

    @Test
    void testDeleteEdits_whenColumnSensingIsOn_allowsTheNextRowToLackAColumn() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL),
                new FlatXmlOptions(false, true), "\n");

        assertThat(deleted(parsed, 0)).as("With column sensing, dbUnit adds the columns of every row.")
                .isEqualTo(dataset(ALICE, CARL_WITH_EMAIL));
    }

    @Test
    void testMoveEdits_whenARowThatLacksAColumnMovesToTheTop_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE));

        assertThatThrownBy(() -> moveEditsOf(parsed, 1, 1, -1))
                .as("Alice would become the first row without an EMAIL, which Bob still has.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testMoveEdits_whenTheFirstRowMovesBelowARowThatLacksAColumn_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE));

        assertThatThrownBy(() -> moveEditsOf(parsed, 0, 1, 1))
                .as("Alice would become the first row without an EMAIL, which Bob still has.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testMoveEdits_whenABlockMovesUpToTheTopAndItsFirstRowLacksAColumn_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThatThrownBy(() -> moveEditsOf(parsed, 1, 2, -1))
                .as("The block's first row, Alice, would become the first row.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testMoveEdits_whenABlockMovesDownFromTheTopAndTheRowBelowItLacksAColumn_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, CARL_WITH_EMAIL, ALICE));

        assertThatThrownBy(() -> moveEditsOf(parsed, 0, 2, 1))
                .as("The row below the block, Alice, would become the first row.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testMoveEdits_whenTheRowMovedToTheTopHasEveryColumn_isAllowed() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(ALICE, BOB_WITH_EMAIL));

        assertThat(parsed.apply(moveEditsOf(parsed, 1, 1, -1)))
                .as("Bob has every column of Alice, so dbUnit keeps loading them all.")
                .isEqualTo(dataset(BOB_WITH_EMAIL, ALICE));
    }

    @Test
    void testMoveEdits_whenTheMoveDoesNotReachTheTop_isAllowedWhateverTheRowsHave() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL));

        assertThat(parsed.apply(moveEditsOf(parsed, 2, 1, -1)))
                .as("The first row stays, so dbUnit still takes its columns.")
                .isEqualTo(dataset(BOB_WITH_EMAIL, CARL_WITH_EMAIL, ALICE));
    }

    @Test
    void testMoveEdits_whenTheDocumentHasADtd_allowsARowThatLacksAColumnToMoveToTheTop() throws Exception
    {
        final String text = "<!DOCTYPE dataset SYSTEM \"my.dtd\">" + dataset(BOB_WITH_EMAIL, ALICE);
        final ParsedDataset parsed = ParsedDataset.withDtd(text,
                "<!ELEMENT dataset (USERS*)><!ATTLIST USERS ID CDATA #IMPLIED NAME CDATA #IMPLIED"
                        + " EMAIL CDATA #IMPLIED>");

        assertThat(parsed.apply(moveEditsOf(parsed, 1, 1, -1)))
                .as("With a DTD, dbUnit takes the columns from the DTD.")
                .isEqualTo("<!DOCTYPE dataset SYSTEM \"my.dtd\">" + dataset(ALICE, BOB_WITH_EMAIL));
    }

    @Test
    void testMoveEdits_whenABlockMovesDown_swapsItWithTheRowBelow() throws Exception
    {
        assertThat(moved(0, 2, 1)).as("The block of two rows must pass the third row.")
                .isEqualTo(dataset(CARL, BOB, ALICE, ORDER));
    }

    @Test
    void testMoveEdits_whenARowMovesUp_swapsItWithTheRowAbove() throws Exception
    {
        assertThat(moved(1, 1, -1)).as("The second row must pass the first.")
                .isEqualTo(dataset(ALICE, BOB, CARL, ORDER));
    }

    @Test
    void testMoveEdits_whenABlockMovesUp_swapsItWithTheRowAbove() throws Exception
    {
        assertThat(moved(1, 2, -1)).as("The block of two rows must pass the first row.")
                .isEqualTo(dataset(ALICE, CARL, BOB, ORDER));
    }

    @Test
    void testMoveEdits_whenTheBlockIsNotInTheTable_throwsDatasetEditException()
    {
        final String message = NLS.bind(Messages.Edit_rowBlockOutOfRange, "USERS");

        assertThatThrownBy(() -> moved(-1, 1, 1)).as("The block cannot start before the first row.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
        assertThatThrownBy(() -> moved(0, 0, 1)).as("The block cannot be empty.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
        assertThatThrownBy(() -> moved(2, 2, -1)).as("The block cannot reach past the last row.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
    }

    @Test
    void testMoveEdits_whenARowMovesDownTwoPositions_placesItAfterBothRowsItPasses() throws Exception
    {
        assertThat(moved(0, 1, 2)).as("Bob must go below Alice and Carl, which keep their order.")
                .isEqualTo(dataset(ALICE, CARL, BOB, ORDER));
    }

    @Test
    void testMoveEdits_whenARowMovesUpTwoPositions_placesItFirst() throws Exception
    {
        assertThat(moved(2, 1, -2)).as("Carl must go above Bob and Alice, which keep their order.")
                .isEqualTo(dataset(CARL, BOB, ALICE, ORDER));
    }

    @Test
    void testMoveEdits_whenABlockMovesDownPastTwoRows_keepsItsOrder() throws Exception
    {
        assertThat(moved(dataset(BOB, ALICE, CARL, DAVE), 0, 2, 2))
                .as("Bob and Alice must go below Carl and Dave together.")
                .isEqualTo(dataset(CARL, DAVE, BOB, ALICE));
    }

    @Test
    void testMoveEdits_whenTheDistanceIsZero_returnsNoEdits()
    {
        assertThat(moveEditsOf(ParsedDataset.of(TEXT), 1, 1, 0)).as("Standing still changes no text.")
                .isEmpty();
    }

    @Test
    void testMoveEdits_whenTheBlockWouldStartBeforeTheFirstRow_throwsDatasetEditException()
    {
        final String message = NLS.bind(Messages.Edit_moveBeforeFirstRow, "USERS");

        assertThatThrownBy(() -> moved(1, 1, -2)).as("Only one row is above Alice.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
        assertThatThrownBy(() -> moved(1, 1, Integer.MIN_VALUE)).as("No distance may overflow the check.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
    }

    @Test
    void testMoveEdits_whenTheBlockWouldEndAfterTheLastRow_throwsDatasetEditException()
    {
        final String message = NLS.bind(Messages.Edit_moveAfterLastRow, "USERS");

        assertThatThrownBy(() -> moved(1, 1, 2)).as("Only one row is below Alice.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
        assertThatThrownBy(() -> moved(1, 1, Integer.MAX_VALUE)).as("No distance may overflow the check.")
                .isInstanceOf(DatasetEditException.class).hasMessage(message);
    }

    @Test
    void testMoveEdits_whenTheFirstRowMovesDownBehindRowsThatLackAColumn_throwsDatasetEditException()
    {
        assertThatThrownBy(() -> moved(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL), 0, 1, 2))
                .as("Alice would become the first row without an EMAIL, which Bob still has.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_firstRowWouldLoseColumn,
                        new Object[] { "EMAIL", "USERS" }));
    }

    @Test
    void testMoveEdits_whenARowWithEveryColumnMovesUpToTheTop_isAllowed() throws Exception
    {
        assertThat(moved(dataset(BOB_WITH_EMAIL, ALICE, CARL_WITH_EMAIL), 2, 1, -2))
                .as("Carl has every column of Bob, so dbUnit keeps loading them all.")
                .isEqualTo(dataset(CARL_WITH_EMAIL, BOB_WITH_EMAIL, ALICE));
    }

    @Test
    void testMoveEdits_whenAnotherTableIsInterleaved_leavesItsElementInPlace() throws Exception
    {
        assertThat(moved(dataset(BOB, ORDER, ALICE, CARL), 0, 1, 2))
                .as("Only the users may move; the order stays the second element.")
                .isEqualTo(dataset(ALICE, ORDER, CARL, BOB));
    }

    @Test
    void testMoveEdits_whenCommentsFollowTheRows_movesEachCommentWithItsRow() throws Exception
    {
        final String commentedBob = "  <USERS ID=\"1\" NAME=\"Bob\"/> <!-- parent -->\n";
        final String commentedCarl = "  <USERS ID=\"3\" NAME=\"Carl\"/><!-- child --> <!-- of Bob -->\n";

        assertThat(moved(dataset(commentedBob, ALICE, commentedCarl), 0, 1, 2))
                .as("Each comment must stay behind its row.")
                .isEqualTo(dataset(ALICE, commentedCarl, commentedBob));
    }

    @Test
    void testMoveEdits_whenACommentSpansTwoLines_movesTheWholeComment() throws Exception
    {
        final String commentedBob = "  <USERS ID=\"1\" NAME=\"Bob\"/> <!-- the\n    parent -->\n";

        assertThat(moved(dataset(commentedBob, ALICE, CARL), 0, 1, 1))
                .as("The comment starts on the line of Bob, so all of it must go with Bob.")
                .isEqualTo(dataset(ALICE, commentedBob, CARL));
    }

    @Test
    void testMoveEdits_whenAnElementFollowsTheCommentOnTheLine_leavesTheCommentInPlace() throws Exception
    {
        assertThat(moved("<dataset><USERS ID=\"1\"/><!-- next --><USERS ID=\"2\"/></dataset>", 0, 1, 1))
                .as("A comment before another element may belong to that element.")
                .isEqualTo("<dataset><USERS ID=\"2\"/><!-- next --><USERS ID=\"1\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenACommentIsOnALineOfItsOwn_leavesTheCommentInPlace() throws Exception
    {
        final String heading = "  <!-- the children -->\n";

        assertThat(moved(dataset(BOB, heading, ALICE), 0, 1, 1))
                .as("The comment does not follow a row on its line, so it must stay where it is.")
                .isEqualTo(dataset(ALICE, heading, BOB));
    }

    @Test
    void testMoveEdits_whenARowOfAnotherTableHasAComment_leavesItsCommentInPlace() throws Exception
    {
        final String commentedBob = "  <USERS ID=\"1\" NAME=\"Bob\"/> <!-- parent -->\n";
        final String commentedOrder = "  <ORDERS ID=\"10\"/> <!-- the order -->\n";

        assertThat(moved(dataset(commentedBob, commentedOrder, ALICE), 0, 1, 1))
                .as("The order must keep its place and its comment.")
                .isEqualTo(dataset(ALICE, commentedOrder, commentedBob));
    }

    @Test
    void testMoveEdits_whenTheFirstRowMovesUp_throwsDatasetEditException()
    {
        assertThatThrownBy(() -> moved(0, 1, -1)).as("There is no row above the first one.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_moveBeforeFirstRow, "USERS"));
    }

    @Test
    void testMoveEdits_whenTheLastRowMovesDown_throwsDatasetEditException()
    {
        assertThatThrownBy(() -> moved(2, 1, 1)).as("There is no row below the last one.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_moveAfterLastRow, "USERS"));
    }
}
