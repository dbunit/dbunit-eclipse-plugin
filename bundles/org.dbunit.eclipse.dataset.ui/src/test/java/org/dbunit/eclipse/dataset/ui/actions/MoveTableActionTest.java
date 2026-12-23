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
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;
import org.eclipse.jface.text.Document;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link MoveTableLeftAction} and {@link MoveTableRightAction}: for which tables they are enabled, and
 * where they move the active table.
 */
class MoveTableActionTest extends GridActionFixture
{
    private static final String A_B_C = "<dataset><A ID=\"1\"/><B ID=\"1\"/><C ID=\"1\"/></dataset>";

    private static final String A_B_AND_DECLARED_C = "<!DOCTYPE dataset [<!ELEMENT dataset (A*,B*,C*)>"
            + "<!ELEMENT A EMPTY><!ELEMENT B EMPTY><!ELEMENT C EMPTY>]><dataset><A/><B/></dataset>";

    @Test
    void testUpdate_forEachTable_isDisabledWhereTheTableCannotMove()
    {
        final FlatXmlDatasetDocument datasetDocument = create(A_B_C);

        assertThat(leftAndRightEnabled(datasetDocument, "A")).as("The first table can only move right.")
                .containsExactly(false, true);
        assertThat(leftAndRightEnabled(datasetDocument, "B")).as("A table in the middle can move both ways.")
                .containsExactly(true, true);
        assertThat(leftAndRightEnabled(datasetDocument, "C")).as("The last table can only move left.")
                .containsExactly(true, false);
    }

    @Test
    void testUpdate_whenATableIsOnlyDeclared_isDisabledForItAndForTheWayPastIt()
    {
        final FlatXmlDatasetDocument datasetDocument = create(A_B_AND_DECLARED_C);

        assertThat(leftAndRightEnabled(datasetDocument, "B"))
                .as("B is the last table that has an element, so it can only move left.")
                .containsExactly(true, false);
        assertThat(leftAndRightEnabled(datasetDocument, "C")).as("C has no element to move.")
                .containsExactly(false, false);
    }

    @Test
    void testUpdate_whenNoTableIsActive_isDisabled()
    {
        final TestContext context = new TestContext(create(A_B_C), "A");
        final MoveTableRightAction right = new MoveTableRightAction(context);

        right.update(GridSelection.NONE);

        assertThat(right.isEnabled()).as("There is no table to move.").isFalse();
    }

    private List<Boolean> leftAndRightEnabled(final FlatXmlDatasetDocument datasetDocument,
            final String tableKey)
    {
        final TestContext context = new TestContext(datasetDocument, tableKey);
        final MoveTableLeftAction left = new MoveTableLeftAction(context);
        final MoveTableRightAction right = new MoveTableRightAction(context);
        left.update(context.getSelection());
        right.update(context.getSelection());
        return List.of(left.isEnabled(), right.isEnabled());
    }

    @Test
    void testRun_ofMoveTableLeft_movesTheTableBeforeThePreviousOne()
    {
        final FlatXmlDatasetDocument datasetDocument = create(A_B_C);

        new MoveTableLeftAction(new TestContext(datasetDocument, "C")).run();

        assertThat(tableKeys(datasetDocument)).as("C must pass B.").containsExactly("A", "C", "B");
    }

    @Test
    void testRun_ofMoveTableRight_movesTheTableAfterTheNextOne()
    {
        final FlatXmlDatasetDocument datasetDocument = create(A_B_C);
        final MoveTableRightAction right = new MoveTableRightAction(new TestContext(datasetDocument, "A"));

        right.run();
        assertThat(tableKeys(datasetDocument)).as("A must pass B.").containsExactly("B", "A", "C");

        right.run();
        assertThat(tableKeys(datasetDocument)).as("A must pass C, the last table.")
                .containsExactly("B", "C", "A");
    }

    @Test
    void testRun_whenTheTextChangedSoThatTheTableIsLast_changesNothing()
    {
        final Document document = new Document(A_B_C);
        final FlatXmlDatasetDocument datasetDocument = create(document);
        final MoveTableRightAction right = new MoveTableRightAction(new TestContext(datasetDocument, "B"));
        final String changedText = "<dataset><A ID=\"1\"/><B ID=\"1\"/></dataset>";
        document.set(changedText);

        right.run();

        assertThat(document.get()).as("B is the last table now, so it has nowhere to go.")
                .isEqualTo(changedText);
    }

    private static List<String> tableKeys(final FlatXmlDatasetDocument datasetDocument)
    {
        return datasetDocument.getModel().getTables().stream().map(DatasetTable::getKey).toList();
    }
}
