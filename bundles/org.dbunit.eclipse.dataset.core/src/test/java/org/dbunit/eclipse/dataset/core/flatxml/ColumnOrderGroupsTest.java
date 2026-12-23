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

import java.util.ArrayList;
import java.util.List;

import org.dbunit.eclipse.dataset.core.flatxml.ColumnOrderGroups.Group;
import org.dbunit.eclipse.dataset.core.flatxml.ColumnOrderGroups.Kind;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link ColumnOrderGroups}: which columns of a table the same thing orders.
 */
class ColumnOrderGroupsTest
{
    /**
     * Returns the group of each column of table T, in the order of the columns.
     */
    private static List<Group> groupsByColumn(final ParsedDataset parsed)
    {
        final DatasetTable table = parsed.model().findTable("T").orElseThrow();
        final ColumnOrderGroups groups = ColumnOrderGroups.of(table, parsed.index().getRowElements("T"));
        final List<Group> result = new ArrayList<>();
        for (int columnIndex = 0; columnIndex < table.getColumns().size(); columnIndex++)
        {
            result.add(groups.groupOf(columnIndex));
        }
        return result;
    }

    @Test
    void testOf_whenEveryRowHasEveryColumn_makesOneRowGroup()
    {
        final ParsedDataset parsed =
                ParsedDataset.of("<dataset><T A=\"1\" B=\"2\"/><T B=\"3\" A=\"4\"/></dataset>");

        final Group group = new Group(Kind.ROW, 0, 2, 0);
        assertThat(groupsByColumn(parsed)).as("The first row orders every column that it has.")
                .containsExactly(group, group);
    }

    @Test
    void testOf_whenALaterRowAddsAColumn_putsItInTheGroupOfThatRow()
    {
        final ParsedDataset parsed = ParsedDataset
                .of("<dataset><T A=\"1\" B=\"2\"/><T A=\"3\"/><T C=\"4\" A=\"5\" D=\"6\"/></dataset>");

        final Group firstRow = new Group(Kind.ROW, 0, 2, 0);
        final Group thirdRow = new Group(Kind.ROW, 2, 4, 2);
        assertThat(groupsByColumn(parsed)).as("The third row is the first to have C and D.")
                .containsExactly(firstRow, firstRow, thirdRow, thirdRow);
    }

    @Test
    void testOf_whenTheDtdDeclaresColumns_putsThemInOneDeclaredGroupFirst()
    {
        final ParsedDataset parsed =
                ParsedDataset.withDtd("<dataset><T X=\"1\" B=\"2\"/></dataset>", "<!ELEMENT dataset (T*)>"
                        + "<!ELEMENT T EMPTY><!ATTLIST T A CDATA #IMPLIED B CDATA #IMPLIED>");

        final Group declared = new Group(Kind.DECLARED, 0, 2, -1);
        assertThat(groupsByColumn(parsed)).as("The DTD orders A and B, and the first row has X besides.")
                .containsExactly(declared, declared, new Group(Kind.ROW, 2, 3, 0));
    }

    @Test
    void testOf_whenTheTableHasPendingColumns_putsThemInOnePendingGroupLast()
    {
        final ParsedDataset parsed =
                ParsedDataset.withPendingColumns("<dataset><T A=\"1\"/></dataset>", "T", List.of("P", "Q"));

        final Group pending = new Group(Kind.PENDING, 1, 3, -1);
        assertThat(groupsByColumn(parsed)).as("The editor session orders the columns that no row has.")
                .containsExactly(new Group(Kind.ROW, 0, 1, 0), pending, pending);
    }

    @Test
    void testOf_whenARowSpellsAColumnInTwoWays_countsItAsOneColumn()
    {
        final ParsedDataset parsed =
                ParsedDataset.of("<dataset><T A=\"1\" a=\"2\"/><T a=\"3\" B=\"4\"/></dataset>");

        assertThat(groupsByColumn(parsed)).as("Two spellings of A are one column of the first row.")
                .containsExactly(new Group(Kind.ROW, 0, 1, 0), new Group(Kind.ROW, 1, 2, 1));
    }

    @Test
    void testGroupOf_whenTheTableHasNoSuchColumn_throwsIndexOutOfBoundsException()
    {
        final ParsedDataset parsed = ParsedDataset.of("<dataset><T A=\"1\"/></dataset>");
        final DatasetTable table = parsed.model().findTable("T").orElseThrow();
        final ColumnOrderGroups groups = ColumnOrderGroups.of(table, parsed.index().getRowElements("T"));

        assertThatThrownBy(() -> groups.groupOf(1)).as("Only a column of the table has a group.")
                .isInstanceOf(IndexOutOfBoundsException.class);
    }
}
