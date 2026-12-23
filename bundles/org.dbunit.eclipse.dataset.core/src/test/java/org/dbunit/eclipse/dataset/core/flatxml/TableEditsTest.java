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
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.DeleteEdit;
import org.eclipse.text.edits.InsertEdit;
import org.eclipse.text.edits.TextEdit;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link TableEdits}: the edits that it plans to add, rename, move, and delete tables, the table names
 * that it accepts under a case-insensitive and a case-sensitive key rule, and the tables that it refuses to
 * change.
 */
class TableEditsTest
{
    private static final UnaryOperator<String> INSENSITIVE = name -> name.toUpperCase(Locale.ENGLISH);

    private static final UnaryOperator<String> SENSITIVE = UnaryOperator.identity();

    private static final String USERS_ROWS =
            "  <USERS ID=\"1\" NAME=\"Bob\"/>\n  <USERS ID=\"2\" NAME=\"Alice\"/>\n";

    private static final String ORDER = "  <ORDERS ID=\"10\"/>\n";

    private static final String TEXT = "<dataset>\n" + USERS_ROWS + ORDER + "</dataset>\n";

    private static final String SCATTERED_A = "<dataset>\n  <A ID=\"1\"/>\n  <B ID=\"1\"/>\n"
            + "  <A ID=\"2\"/>\n  <C ID=\"1\"/>\n</dataset>\n";

    private static final String INTERNAL_SUBSET_START = "<!DOCTYPE dataset [\n"
            + "<!ELEMENT dataset (USERS*, ORDERS*)>\n";

    private static final String USERS_DECLARATIONS = "<!ELEMENT USERS EMPTY>\n"
            + "<!ATTLIST USERS ID CDATA #REQUIRED NAME CDATA \"USERS\">\n";

    private static final String ORDERS_DECLARATIONS = "<!ELEMENT ORDERS EMPTY>\n"
            + "<!ATTLIST ORDERS ID CDATA #REQUIRED>\n]>\n";

    private static TableEdits tableEditsFor(final ParsedDataset parsed,
            final UnaryOperator<String> tableKeyOf)
    {
        return new TableEdits(parsed.editContext(), parsed.model(), tableKeyOf);
    }

    private static List<TextEdit> add(final ParsedDataset parsed, final String tableName,
            final List<String> columnNames)
    {
        return tableEditsFor(parsed, INSENSITIVE).addEdits(tableName, columnNames);
    }

    private static List<TextEdit> rename(final ParsedDataset parsed, final UnaryOperator<String> tableKeyOf,
            final String tableKey, final String newTableName)
    {
        final DatasetTable table = parsed.model().findTable(tableKey).orElseThrow();
        return tableEditsFor(parsed, tableKeyOf).renameEdits(tableKey, table, newTableName);
    }

    private static List<TextEdit> move(final ParsedDataset parsed, final String tableKey,
            final String beforeTableKey)
    {
        final DatasetTable table = parsed.model().findTable(tableKey).orElseThrow();
        return tableEditsFor(parsed, INSENSITIVE).moveEdits(tableKey, table, beforeTableKey);
    }

    private static String moved(final String text, final String tableKey, final String beforeTableKey)
            throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(text);
        return parsed.apply(move(parsed, tableKey, beforeTableKey));
    }

    private static List<TextEdit> delete(final ParsedDataset parsed, final String tableKey)
    {
        final DatasetTable table = parsed.model().findTable(tableKey).orElseThrow();
        return tableEditsFor(parsed, INSENSITIVE).deleteEdits(tableKey, table);
    }

    @Test
    void testAddEdits_whenTheNameIsFree_insertsAnEmptyElementAtTheEndOfTheDataset() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = add(parsed, "PETS", List.of("ID"));

        assertThat(parsed.apply(edits)).as("The new table is an empty element after the last one.")
                .isEqualTo("<dataset>\n" + USERS_ROWS + ORDER + "  <PETS/>\n</dataset>\n");
    }

    @Test
    void testAddEdits_whenTheDatasetIsSelfClosing_opensTheDataset() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of("<dataset/>\n");

        final List<TextEdit> edits = add(parsed, "PETS", List.of());

        assertThat(parsed.apply(edits)).as("The dataset must get its own end tag around the new table.")
                .isEqualTo("<dataset>\n  <PETS/>\n</dataset>\n");
    }

    @Test
    void testAddEdits_whenTheNameIsNotAValidXmlName_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        for (final String invalid : List.of("1bad", "has space", ""))
        {
            assertThatThrownBy(() -> add(parsed, invalid, List.of()))
                    .as("'" + invalid + "' cannot be an element name.")
                    .isInstanceOf(DatasetEditException.class)
                    .hasMessage(NLS.bind(Messages.Edit_invalidTableName, invalid));
        }
    }

    @Test
    void testAddEdits_whenTheNameIsTheRootsName_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> add(parsed, "dataset", List.of())).as("The root's own name is reserved.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_reservedTableName, "dataset"));
        assertThatThrownBy(() -> add(parsed, "DATASET", List.of()))
                .as("The root's name is reserved in any letter case when names are case-insensitive.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_reservedTableName, "DATASET"));
    }

    @Test
    void testAddEdits_whenATableHasTheNameInAnotherCase_throwsDatasetEditExceptionIfNamesAreCaseInsensitive()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> add(parsed, "users", List.of())).as("USERS and users are one table.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_tableExists, "users"));
    }

    @Test
    void testAddEdits_whenATableHasTheNameInAnotherCase_acceptsItIfNamesAreCaseSensitive() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT, new FlatXmlOptions(true, false), "\n");

        final List<TextEdit> edits = tableEditsFor(parsed, SENSITIVE).addEdits("users", List.of());

        assertThat(parsed.apply(edits)).as("USERS and users are two tables when names are case-sensitive.")
                .isEqualTo("<dataset>\n" + USERS_ROWS + ORDER + "  <users/>\n</dataset>\n");
    }

    @Test
    void testAddEdits_whenAColumnNameIsInvalid_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> add(parsed, "PETS", List.of("ID", "1bad")))
                .as("The columns of a new table must have valid names.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_invalidColumnName, "1bad"));
    }

    @Test
    void testAddEdits_whenTheTableNameAndAColumnNameAreInvalid_reportsTheTableFirst()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> add(parsed, "1bad", List.of("2bad")))
                .as("The table's name is checked before its columns.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_invalidTableName, "1bad"));
    }

    @Test
    void testRenameEdits_whenElementsAreSelfClosing_renamesEachStartTag() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits)).as("Both USERS rows must become PEOPLE rows.")
                .isEqualTo(TEXT.replace("USERS", "PEOPLE"));
    }

    @Test
    void testRenameEdits_whenAnElementHasAnEndTag_renamesBothTags() throws Exception
    {
        final String text = "<dataset>\n  <USERS ID=\"1\"></USERS>\n  <USERS ID=\"2\"/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits)).as("The end tag must follow the start tag.")
                .isEqualTo(text.replace("USERS", "PEOPLE"));
    }

    @Test
    void testRenameEdits_whenTheTableHasAMarkerElement_renamesItToo() throws Exception
    {
        final String text = "<dataset>\n  <USERS ID=\"1\"/>\n  <USERS/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits)).as("Every element of the table must take the new name.")
                .isEqualTo(text.replace("USERS", "PEOPLE"));
    }

    @Test
    void testRenameEdits_whenOnlyTheLetterCaseChanges_renamesTheElements() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "Users");

        assertThat(parsed.apply(edits)).as("A table may take another spelling of its own name.")
                .isEqualTo(TEXT.replace("USERS", "Users"));
    }

    @Test
    void testRenameEdits_whenTheNewNameBelongsToAnotherTable_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> rename(parsed, INSENSITIVE, "USERS", "orders"))
                .as("Two tables cannot share a name.").isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_tableExists, "orders"));
    }

    @Test
    void testRenameEdits_whenTheNewNameIsInvalidOrReserved_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> rename(parsed, INSENSITIVE, "USERS", "1bad"))
                .as("The new name must be a valid XML name.").isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_invalidTableName, "1bad"));
        assertThatThrownBy(() -> rename(parsed, INSENSITIVE, "USERS", "dataset"))
                .as("The new name must not be the root's name.").isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_reservedTableName, "dataset"));
    }

    @Test
    void testRenameEdits_whenTheTableIsOnlyDeclared_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.withDtd("<dataset/>\n",
                "<!ELEMENT dataset (PETS*)><!ELEMENT PETS EMPTY><!ATTLIST PETS ID CDATA #IMPLIED>");

        assertThatThrownBy(() -> rename(parsed, INSENSITIVE, "PETS", "ANIMALS"))
                .as("A table without an element has no name in the text to change.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_renameTableIsDeclaredOnly, "PETS"));
    }

    @Test
    void testRenameEdits_whenTheInternalSubsetDeclaresTheTable_renamesItsDeclarationsAndContentModelName()
            throws Exception
    {
        final ParsedDataset parsed =
                ParsedDataset.of(INTERNAL_SUBSET_START + USERS_DECLARATIONS + ORDERS_DECLARATIONS + TEXT);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits))
                .as("The ELEMENT and ATTLIST names and the content model name must follow the elements, "
                        + "and the default value that only spells the old name must stay.")
                .isEqualTo("<!DOCTYPE dataset [\n<!ELEMENT dataset (PEOPLE*, ORDERS*)>\n"
                        + "<!ELEMENT PEOPLE EMPTY>\n"
                        + "<!ATTLIST PEOPLE ID CDATA #REQUIRED NAME CDATA \"USERS\">\n" + ORDERS_DECLARATIONS
                        + TEXT.replace("USERS", "PEOPLE"));
    }

    @Test
    void testRenameEdits_whenOnlyTheLetterCaseChangesAndTheInternalSubsetDeclaresTheTable_renamesIt()
            throws Exception
    {
        final ParsedDataset parsed =
                ParsedDataset.of(INTERNAL_SUBSET_START + USERS_DECLARATIONS + ORDERS_DECLARATIONS + TEXT);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "Users");

        assertThat(parsed.apply(edits))
                .as("dbUnit gives a DTD's defaults only to elements spelled like the DTD's element, so a "
                        + "new spelling must reach the DTD too.")
                .isEqualTo("<!DOCTYPE dataset [\n<!ELEMENT dataset (Users*, ORDERS*)>\n"
                        + "<!ELEMENT Users EMPTY>\n<!ATTLIST Users ID CDATA #REQUIRED NAME CDATA \"USERS\">\n"
                        + ORDERS_DECLARATIONS + TEXT.replace("USERS", "Users"));
    }

    @Test
    void testRenameEdits_whenTheSubsetSpellsTheTableInAnotherCase_renamesItIfNamesAreCaseInsensitive()
            throws Exception
    {
        final String text = "<!DOCTYPE dataset [\n<!ELEMENT dataset (Users*)>\n<!ELEMENT Users EMPTY>\n"
                + "<!ATTLIST Users ID CDATA #REQUIRED>\n]>\n<dataset>\n  <USERS ID=\"1\"/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits)).as("USERS and Users are one table, so the DTD's spelling is renamed.")
                .isEqualTo(text.replace("USERS", "PEOPLE").replace("Users", "PEOPLE"));
    }

    @Test
    void testRenameEdits_whenTablesDifferInCaseAndNamesAreCaseSensitive_renamesOnlyTheExactName()
            throws Exception
    {
        final String text = "<!DOCTYPE dataset [\n<!ELEMENT dataset (users*, USERS*)>\n"
                + "<!ELEMENT users EMPTY>\n<!ATTLIST users ID CDATA #REQUIRED>\n"
                + "<!ELEMENT USERS EMPTY>\n<!ATTLIST USERS ID CDATA #REQUIRED>\n]>\n"
                + "<dataset>\n  <users ID=\"1\"/>\n  <USERS ID=\"2\"/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text, new FlatXmlOptions(true, false), "\n");

        final List<TextEdit> edits = rename(parsed, SENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits)).as("Only the table with exactly that name takes the new name.")
                .isEqualTo("<!DOCTYPE dataset [\n<!ELEMENT dataset (users*, PEOPLE*)>\n"
                        + "<!ELEMENT users EMPTY>\n<!ATTLIST users ID CDATA #REQUIRED>\n"
                        + "<!ELEMENT PEOPLE EMPTY>\n<!ATTLIST PEOPLE ID CDATA #REQUIRED>\n]>\n"
                        + "<dataset>\n  <users ID=\"1\"/>\n  <PEOPLE ID=\"2\"/>\n</dataset>\n");
    }

    @Test
    void testRenameEdits_whenTheInternalSubsetHasACommentAndATableWithALongerName_leavesThemAlone()
            throws Exception
    {
        final String text = "<!DOCTYPE dataset [\n<!-- USERS: one row per account -->\n"
                + "<!ELEMENT dataset (USERS*, USERS_AUDIT*)>\n<!ELEMENT USERS EMPTY>\n"
                + "<!ELEMENT USERS_AUDIT EMPTY>\n]>\n"
                + "<dataset>\n  <USERS ID=\"1\"/>\n  <USERS_AUDIT ID=\"2\"/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits))
                .as("The comment and the other table, whose name only starts like the renamed one, must "
                        + "stay as they are.")
                .isEqualTo("<!DOCTYPE dataset [\n<!-- USERS: one row per account -->\n"
                        + "<!ELEMENT dataset (PEOPLE*, USERS_AUDIT*)>\n<!ELEMENT PEOPLE EMPTY>\n"
                        + "<!ELEMENT USERS_AUDIT EMPTY>\n]>\n"
                        + "<dataset>\n  <PEOPLE ID=\"1\"/>\n  <USERS_AUDIT ID=\"2\"/>\n</dataset>\n");
    }

    @Test
    void testRenameEdits_whenTheDoctypeNamesAnExternalDtdOnly_changesNothingButTheElements() throws Exception
    {
        final String text = "<!DOCTYPE dataset SYSTEM \"USERS.dtd\">\n" + TEXT;
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = rename(parsed, INSENSITIVE, "USERS", "PEOPLE");

        assertThat(parsed.apply(edits))
                .as("The editor does not change a DTD file, and the system identifier is no table name.")
                .isEqualTo("<!DOCTYPE dataset SYSTEM \"USERS.dtd\">\n" + TEXT.replace("USERS", "PEOPLE"));
    }

    @Test
    void testMoveEdits_whenMovingTheLastTableToTheFront_insertsItAfterTheDatasetStartTag() throws Exception
    {
        final String text = "<dataset>\n  <!-- users -->\n" + USERS_ROWS + "  <!-- orders -->\n" + ORDER
                + "</dataset>\n";

        assertThat(moved(text, "ORDERS", "USERS")).as("Comments on lines of their own must stay.")
                .isEqualTo("<dataset>\n" + ORDER + "  <!-- users -->\n" + USERS_ROWS
                        + "  <!-- orders -->\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenMovingATableToTheEnd_gathersItsElementsAfterTheLastElement() throws Exception
    {
        assertThat(moved(SCATTERED_A, "A", null)).as("Both elements of A must follow C, in their order.")
                .isEqualTo("<dataset>\n  <B ID=\"1\"/>\n  <C ID=\"1\"/>\n  <A ID=\"1\"/>\n  <A ID=\"2\"/>\n"
                        + "</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheInsertionStartsWhereADeletionStarts_listsTheInsertionFirst() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(SCATTERED_A);
        final int secondLineOfA = SCATTERED_A.indexOf("  <A ID=\"2\"/>");

        final List<TextEdit> edits = move(parsed, "A", "C");

        assertThat(edits).as("The joined edits of a large move need the insertion before the deletion.")
                .extracting(TextEdit::getClass, TextEdit::getOffset)
                .containsExactly(tuple(InsertEdit.class, secondLineOfA),
                        tuple(DeleteEdit.class, SCATTERED_A.indexOf("  <A ID=\"1\"/>")),
                        tuple(DeleteEdit.class, secondLineOfA));
        assertThat(parsed.apply(edits)).as("Both elements of A must come between B and C.")
                .isEqualTo("<dataset>\n  <B ID=\"1\"/>\n  <A ID=\"1\"/>\n  <A ID=\"2\"/>\n  <C ID=\"1\"/>\n"
                        + "</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheDatasetIsOnOneLine_movesTheElementsInline() throws Exception
    {
        final String text = "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>";

        assertThat(moved(text, "C", "A")).as("C must come first, on the same line.")
                .isEqualTo("<dataset><C ID=\"1\"/><A ID=\"1\"/><B ID=\"1\"/></dataset>");
        assertThat(moved(text, "A", null)).as("A must come last, on the same line.")
                .isEqualTo("<dataset><B ID=\"1\"/><C ID=\"1\"/><A ID=\"1\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenACommentFollowsThePreviousElement_putsTheElementsOnTheLinesAfterIt()
            throws Exception
    {
        final String text = "<dataset>\n  <A ID=\"1\"/> <!-- parent -->\n  <B ID=\"1\"/>\n"
                + "  <C ID=\"1\"/>\n  <C ID=\"2\"/>\n</dataset>\n";

        assertThat(moved(text, "C", "B")).as("The comment must stay on the line of A.")
                .isEqualTo("<dataset>\n  <A ID=\"1\"/> <!-- parent -->\n  <C ID=\"1\"/>\n"
                        + "  <C ID=\"2\"/>\n  <B ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenACommentFollowsTheDatasetStartTag_putsTheElementOnTheLineAfterIt()
            throws Exception
    {
        final String text =
                "<dataset> <!-- data -->\n  <A ID=\"1\"/>\n  <B ID=\"1\"/>\n</dataset>\n";

        assertThat(moved(text, "B", "A")).as("The comment must stay on the line of the start tag.")
                .isEqualTo("<dataset> <!-- data -->\n  <B ID=\"1\"/>\n  <A ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheCommentAfterThePreviousElementSpansLines_putsTheElementAfterItsLastLine()
            throws Exception
    {
        final String text = "<dataset>\n  <A ID=\"1\"/> <!-- one -->  <!-- two\n  lines -->\n"
                + "  <B ID=\"1\"/>\n  <C ID=\"1\"/>\n</dataset>\n";

        assertThat(moved(text, "C", "B")).as("The element must not land inside the comment.")
                .isEqualTo("<dataset>\n  <A ID=\"1\"/> <!-- one -->  <!-- two\n  lines -->\n"
                        + "  <C ID=\"1\"/>\n  <B ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenAnElementFollowsTheCommentOnTheLine_movesTheElementInline() throws Exception
    {
        final String text = "<dataset>\n  <A ID=\"1\"/> <!-- a --> <B ID=\"1\"/>\n  <C ID=\"1\"/>\n"
                + "</dataset>\n";

        assertThat(moved(text, "C", "B")).as("C must come before B, which shares the line of A.")
                .isEqualTo("<dataset>\n  <A ID=\"1\"/><C ID=\"1\"/> <!-- a --> <B ID=\"1\"/>\n"
                        + "</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheEndTagFollowsTheCommentOfTheLastElement_putsTheElementAfterTheComment()
            throws Exception
    {
        final String text = "<dataset><A ID=\"1\"/><B ID=\"1\"/> <!-- last --></dataset>";

        assertThat(moved(text, "A", null)).as("The comment must stay behind its row.")
                .isEqualTo("<dataset><B ID=\"1\"/> <!-- last --><A ID=\"1\"/></dataset>");
    }

    @Test
    void testMoveEdits_whenCommentsFollowTheRows_movesEachCommentWithItsRow() throws Exception
    {
        final String commentedA = "  <A ID=\"1\"/> <!-- a1 -->\n  <A ID=\"2\"/><!-- a2 --> <!-- last -->\n";
        final String commentedB = "  <B ID=\"1\"/> <!-- b1 -->\n";
        final String text = "<dataset>\n" + commentedA + commentedB + "</dataset>\n";
        final String textWithBFirst = "<dataset>\n" + commentedB + commentedA + "</dataset>\n";

        assertThat(moved(text, "B", "A")).as("Each comment must stay behind its row when a table goes first.")
                .isEqualTo(textWithBFirst);
        assertThat(moved(text, "A", null)).as("Each comment must stay behind its row when a table goes last.")
                .isEqualTo(textWithBFirst);
    }

    @Test
    void testMoveEdits_whenACommentSpansTwoLines_movesTheWholeComment() throws Exception
    {
        final String commentedB = "  <B ID=\"1\"/> <!-- the\n  child -->\n";

        assertThat(moved("<dataset>\n  <A ID=\"1\"/>\n" + commentedB + "</dataset>\n", "B", "A"))
                .as("The comment starts on the line of B, so all of it must go with B.")
                .isEqualTo("<dataset>\n" + commentedB + "  <A ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenAnElementFollowsTheCommentOfTheElement_leavesTheCommentInPlace() throws Exception
    {
        final String text = "<dataset>\n  <A ID=\"1\"/> <!-- a --> <B ID=\"1\"/>\n  <C ID=\"1\"/>\n"
                + "</dataset>\n";

        assertThat(moved(text, "A", null)).as("A comment before another element may belong to that element.")
                .isEqualTo("<dataset>\n   <!-- a --> <B ID=\"1\"/>\n  <C ID=\"1\"/>\n  <A ID=\"1\"/>\n"
                        + "</dataset>\n");
    }

    @Test
    void testMoveEdits_whenARowOfAnotherTableIsBetweenTheRows_leavesItsCommentInPlace() throws Exception
    {
        final String text = "<dataset>\n  <A ID=\"1\"/> <!-- a1 -->\n  <B ID=\"1\"/> <!-- b1 -->\n"
                + "  <A ID=\"2\"/> <!-- a2 -->\n</dataset>\n";

        assertThat(moved(text, "A", null)).as("The comment of B must stay with B.")
                .isEqualTo("<dataset>\n  <B ID=\"1\"/> <!-- b1 -->\n  <A ID=\"1\"/> <!-- a1 -->\n"
                        + "  <A ID=\"2\"/> <!-- a2 -->\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenAnElementHasContent_movesTheWholeElement() throws Exception
    {
        final String elementWithContent = "  <B ID=\"1\">\n    <!-- kept inside B -->\n  </B>\n";

        assertThat(moved("<dataset>\n  <A ID=\"1\"/>\n" + elementWithContent + "</dataset>\n", "B", "A"))
                .as("The element must move from its start tag to its end tag.")
                .isEqualTo("<dataset>\n" + elementWithContent + "  <A ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheTableHasAMarkerElement_movesItToo() throws Exception
    {
        assertThat(moved("<dataset>\n" + ORDER + "  <USERS/>\n" + USERS_ROWS + "</dataset>\n", "USERS",
                "ORDERS")).as("The element without attributes is one of the table's elements.")
                .isEqualTo("<dataset>\n  <USERS/>\n" + USERS_ROWS + ORDER + "</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheTableIsInPlaceAlready_returnsNoEdits()
    {
        final ParsedDataset parsed =
                ParsedDataset.of("<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>");

        assertThat(move(parsed, "B", "C")).as("B comes directly before C already.").isEmpty();
        assertThat(move(parsed, "C", null)).as("C is the last table already.").isEmpty();
        assertThat(move(parsed, "B", "B")).as("A table cannot come before itself, so it stays.").isEmpty();
    }

    @Test
    void testMoveEdits_whenElementsHaveTheirOwnIndentation_keepsIt() throws Exception
    {
        assertThat(moved("<dataset>\n  <A ID=\"1\"/>\n\t<B ID=\"1\"/>\n      <B ID=\"2\"/>\n</dataset>\n",
                "B", "A")).as("Each element must keep the white space before it.")
                .isEqualTo("<dataset>\n\t<B ID=\"1\"/>\n      <B ID=\"2\"/>\n  <A ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenAnElementSharesItsLine_givesItALineWithTheIndentationOfTheChildren()
            throws Exception
    {
        assertThat(moved("<dataset>\n  <A ID=\"1\"/><B ID=\"1\"/>\n</dataset>\n", "B", "A"))
                .as("B has no indentation of its own, so it gets that of the first child.")
                .isEqualTo("<dataset>\n  <B ID=\"1\"/>\n  <A ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testMoveEdits_whenTheLineDelimiterIsCrLf_insertsCrLf() throws Exception
    {
        final String text = "<dataset>\r\n  <A ID=\"1\"/>\r\n  <B ID=\"1\"/>\r\n</dataset>\r\n";
        final ParsedDataset parsed = ParsedDataset.of(text, FlatXmlOptions.DBUNIT_DEFAULTS, "\r\n");

        assertThat(parsed.apply(move(parsed, "B", "A"))).as("Every line must keep its delimiter.")
                .isEqualTo("<dataset>\r\n  <B ID=\"1\"/>\r\n  <A ID=\"1\"/>\r\n</dataset>\r\n");
    }

    @Test
    void testMoveEdits_whenTheTableIsOnlyDeclared_throwsDatasetEditException()
    {
        final ParsedDataset parsed = datasetWithDeclaredPets();

        assertThatThrownBy(() -> move(parsed, "PETS", "USERS"))
                .as("A table without an element has nothing to move.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_moveTableIsDeclaredOnly, "PETS"));
    }

    @Test
    void testMoveEdits_whenTheBeforeTableIsOnlyDeclared_throwsDatasetEditException()
    {
        final ParsedDataset parsed = datasetWithDeclaredPets();

        assertThatThrownBy(() -> move(parsed, "USERS", "PETS"))
                .as("A table without an element has no place in the file.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_moveTableBeforeDeclaredOnly, "USERS", "PETS"));
    }

    private static ParsedDataset datasetWithDeclaredPets()
    {
        return ParsedDataset.withDtd(TEXT, "<!ELEMENT dataset (USERS*, ORDERS*, PETS*)>"
                + "<!ELEMENT USERS EMPTY><!ATTLIST USERS ID CDATA #IMPLIED NAME CDATA #IMPLIED>"
                + "<!ELEMENT ORDERS EMPTY><!ATTLIST ORDERS ID CDATA #IMPLIED>"
                + "<!ELEMENT PETS EMPTY><!ATTLIST PETS ID CDATA #IMPLIED>");
    }

    @Test
    void testMoveEdits_whenNoTableHasTheBeforeKey_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        assertThatThrownBy(() -> move(parsed, "USERS", "GONE")).as("No table has that key.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_noSuchTable, "GONE"));
    }

    @Test
    void testMoveEdits_whenTableNamesDifferInCase_movesEverySpellingOfTheTable() throws Exception
    {
        assertThat(moved("<dataset>\n  <users ID=\"1\"/>\n" + ORDER + "  <USERS ID=\"2\"/>\n</dataset>\n",
                "USERS", null)).as("Both spellings are one table when names are case-insensitive.")
                .isEqualTo("<dataset>\n" + ORDER + "  <users ID=\"1\"/>\n  <USERS ID=\"2\"/>\n</dataset>\n");
    }

    @Test
    void testDeleteEdits_whenTheTableHasRows_removesTheirLines() throws Exception
    {
        final ParsedDataset parsed = ParsedDataset.of(TEXT);

        final List<TextEdit> edits = delete(parsed, "USERS");

        assertThat(parsed.apply(edits)).as("Both USERS rows and their lines must go.")
                .isEqualTo("<dataset>\n" + ORDER + "</dataset>\n");
    }

    @Test
    void testDeleteEdits_whenTheTableHasAMarkerElement_removesItToo() throws Exception
    {
        final String text = "<dataset>\n  <USERS ID=\"1\"/>\n  <USERS/>\n  <ORDERS ID=\"10\"/>\n</dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = delete(parsed, "USERS");

        assertThat(parsed.apply(edits)).as("Every element of the table must go.")
                .isEqualTo("<dataset>\n" + ORDER + "</dataset>\n");
    }

    @Test
    void testDeleteEdits_whenACommentFollowsARow_leavesTheComment() throws Exception
    {
        final ParsedDataset parsed =
                ParsedDataset.of("<dataset>\n  <A ID=\"1\"/> <!-- a -->\n  <B ID=\"1\"/>\n</dataset>\n");

        assertThat(parsed.apply(delete(parsed, "A"))).as("The user wrote the comment, so it must stay.")
                .isEqualTo("<dataset>\n   <!-- a -->\n  <B ID=\"1\"/>\n</dataset>\n");
    }

    @Test
    void testDeleteEdits_whenElementsShareTheirLine_removesTheElementsAlone() throws Exception
    {
        final String text = "<dataset><USERS ID=\"1\"/><ORDERS ID=\"10\"/></dataset>\n";
        final ParsedDataset parsed = ParsedDataset.of(text);

        final List<TextEdit> edits = delete(parsed, "USERS");

        assertThat(parsed.apply(edits)).as("Neighbors on the same line must stay.")
                .isEqualTo("<dataset><ORDERS ID=\"10\"/></dataset>\n");
    }

    @Test
    void testDeleteEdits_whenTheTableIsOnlyDeclared_throwsDatasetEditException()
    {
        final ParsedDataset parsed = ParsedDataset.withDtd("<dataset/>\n",
                "<!ELEMENT dataset (PETS*)><!ELEMENT PETS EMPTY><!ATTLIST PETS ID CDATA #IMPLIED>");

        assertThatThrownBy(() -> delete(parsed, "PETS"))
                .as("A table without an element has nothing to delete.")
                .isInstanceOf(DatasetEditException.class)
                .hasMessage(NLS.bind(Messages.Edit_deleteTableIsDeclaredOnly, "PETS"));
    }
}
