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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.dtd.DtdElementName;
import org.dbunit.eclipse.dataset.core.dtd.DtdReader;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetModel;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.jface.text.IRegion;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.DeleteEdit;
import org.eclipse.text.edits.InsertEdit;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEdit;

/**
 * Plans the text edits that add, rename, move, and delete tables, and checks the names of tables. A table is
 * nothing but the elements that share a name: adding one inserts an empty element, renaming one rewrites the
 * start tag and the end tag of each of its elements and the names that the internal subset of the DOCTYPE
 * gives the table, moving one takes the elements to another place, and deleting one removes the elements. It
 * plans against the index and the layout of the {@link EditContext}, and checks names against the model that
 * it is created with, all of which are meant for one operation.
 */
final class TableEdits
{
    private final FlatXmlIndex index;

    private final FlatXmlTextLayout layout;

    private final DatasetModel model;

    private final UnaryOperator<String> tableKeyOf;

    /**
     * Creates the planner of an operation.
     *
     * @param context The context of the operation.
     * @param model The model of the parse that the context describes.
     * @param tableKeyOf Turns a table name into its key, which decides which names are the same table.
     */
    TableEdits(final EditContext context, final DatasetModel model, final UnaryOperator<String> tableKeyOf)
    {
        this.index = context.index();
        this.layout = context.layout();
        this.model = model;
        this.tableKeyOf = tableKeyOf;
    }

    /**
     * Plans adding an empty table as the last element of the dataset.
     *
     * @param tableName The name of the new table.
     * @param columnNames The names of the columns that the table starts with.
     * @return The edit that inserts the element.
     * @throws DatasetEditException When the table name or a column name cannot be used.
     */
    List<TextEdit> addEdits(final String tableName, final List<String> columnNames)
    {
        requireValidTableName(tableName);
        requireUnusedTableName(tableName, Set.of());
        ColumnEdits.requireNewColumnNames(tableName, columnNames);

        final TextEdit insertion =
                layout.insertAsLastChildOfRoot(index.getRoot(), index.getElements(), "<" + tableName + "/>");
        return List.of(insertion);
    }

    /**
     * Plans renaming a table: the start tag and the end tag of each of its elements get the new name. So
     * does each name that the internal subset of the DOCTYPE gives the table, in its {@code ELEMENT} and
     * {@code ATTLIST} declarations and in the content model of the {@code dataset} element, because dbUnit
     * takes the tables from the DTD and fails to load a dataset whose elements the DTD does not declare. A
     * DTD file that the DOCTYPE names is not changed.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param newTableName The new name.
     * @return The edits; none when the table has no element, which a table that a DTD declares does not.
     * @throws DatasetEditException When the table is only declared or the new name cannot be used.
     */
    List<TextEdit> renameEdits(final String tableKey, final DatasetTable table, final String newTableName)
    {
        if (table.isDeclaredOnly())
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_renameTableIsDeclaredOnly, table.getName()));
        }
        requireValidTableName(newTableName);
        requireUnusedTableName(newTableName, Set.of(tableKey));

        final List<FlatXmlElement> elements = index.getAllElementsInOrder(tableKey);
        final List<TextEdit> edits = new ArrayList<>(tableNameEdits(elements, newTableName));
        edits.addAll(internalSubsetNameEdits(tableKey, newTableName));
        return edits;
    }

    /**
     * Plans moving a table so that it comes directly before another table: an insertion of a copy of each of
     * its elements, in their order, directly after the last element of another table that comes before the
     * new place, or after the start tag of the root when there is none, then the deletion of each element,
     * which goes with its line when it is alone on it. The comments that follow an element on its line belong
     * to it and go with it. The insertion is first, because it may start where a deletion starts.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param beforeTableKey The key of the table that the table is to come directly before, or null to move
     *                       it after every table that has an element.
     * @return The edits; none when the table has that place already.
     * @throws DatasetEditException When the table or the other table exists only in the DTD, or no table has
     *                              the other key.
     */
    List<TextEdit> moveEdits(final String tableKey, final DatasetTable table, final String beforeTableKey)
    {
        if (table.isDeclaredOnly())
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_moveTableIsDeclaredOnly, table.getName()));
        }
        if (beforeTableKey != null)
        {
            requireTableWithElements(table, beforeTableKey);
        }
        if (isInPlace(tableKey, beforeTableKey))
        {
            return List.of();
        }

        final int limit = beforeTableKey == null ? Integer.MAX_VALUE
                : index.getFirstElement(beforeTableKey).offset();
        final FlatXmlElement anchor = lastElementOfAnotherTableBefore(tableKey, limit);
        final List<FlatXmlElement> elements = index.getAllElementsInOrder(tableKey);
        final List<TextEdit> edits = new ArrayList<>();
        edits.add(insertionAfter(anchor, elements));
        for (final FlatXmlElement element : elements)
        {
            edits.add(deletionOf(layout.lineExtentIncludingTrailingComments(element)));
        }
        return edits;
    }

    /**
     * Requires that a table that another one is to come before exists and has an element.
     */
    private void requireTableWithElements(final DatasetTable tableToMove, final String beforeTableKey)
    {
        final DatasetTable beforeTable = model.findTable(beforeTableKey).orElseThrow(
                () -> new DatasetEditException(NLS.bind(Messages.Edit_noSuchTable, beforeTableKey)));
        if (beforeTable.isDeclaredOnly())
        {
            throw new DatasetEditException(NLS.bind(Messages.Edit_moveTableBeforeDeclaredOnly,
                    tableToMove.getName(), beforeTable.getName()));
        }
    }

    /**
     * Returns whether a table already comes directly before another one, or, when there is no other one,
     * after every other table that has an element.
     */
    private boolean isInPlace(final String tableKey, final String beforeTableKey)
    {
        final List<String> tableKeys =
                model.getTablesWithElements().stream().map(DatasetTable::getKey).toList();
        final int nextIndex = tableKeys.indexOf(tableKey) + 1;
        final String nextTableKey = nextIndex < tableKeys.size() ? tableKeys.get(nextIndex) : null;
        return tableKey.equals(beforeTableKey) || Objects.equals(nextTableKey, beforeTableKey);
    }

    /**
     * Returns the last element that starts before an offset and is not one of a table's, or null when there
     * is none.
     */
    private FlatXmlElement lastElementOfAnotherTableBefore(final String tableKey, final int limit)
    {
        FlatXmlElement last = null;
        for (final FlatXmlElement element : index.getElements())
        {
            if (element.offset() >= limit)
            {
                break;
            }
            if (!tableKeyOf.apply(element.name()).equals(tableKey))
            {
                last = element;
            }
        }
        return last;
    }

    /**
     * Returns the edit that inserts a copy of elements after an anchor and the comments that belong to it: on
     * lines of their own when nothing else follows the anchor on its line, and right there otherwise.
     *
     * @param anchor The element to insert after, or null to insert after the start tag of the root.
     * @param elements The elements to copy.
     */
    private TextEdit insertionAfter(final FlatXmlElement anchor, final List<FlatXmlElement> elements)
    {
        final int anchorEnd = anchor == null ? index.getRoot().startTagEndOffset()
                : layout.endIncludingTrailingComments(anchor);
        final int nextLineStart = layout.nextLineStartWhenOnlyCommentsFollow(anchorEnd);
        return nextLineStart < 0 ? new InsertEdit(anchorEnd, inlineTextOf(elements))
                : new InsertEdit(nextLineStart, linesOf(elements));
    }

    private String inlineTextOf(final List<FlatXmlElement> elements)
    {
        final StringBuilder inlineText = new StringBuilder();
        for (final FlatXmlElement element : elements)
        {
            inlineText.append(textOf(element));
        }
        return inlineText.toString();
    }

    /**
     * Returns the text of elements with each one on a line of its own. An element keeps the indentation that
     * it has at the start of its line, and gets the one of the root's children otherwise.
     */
    private String linesOf(final List<FlatXmlElement> elements)
    {
        final String childIndentation = layout.childIndentation(index.getRoot(), index.getElements());
        final StringBuilder lines = new StringBuilder();
        for (final FlatXmlElement element : elements)
        {
            final boolean startsItsLine = layout.isAtStartOfItsLine(element.offset());
            lines.append(startsItsLine ? layout.indentOf(element) : childIndentation);
            lines.append(textOf(element));
            lines.append(layout.getLineDelimiter());
        }
        return lines.toString();
    }

    /**
     * Returns the text of an element and of the comments that belong to it.
     */
    private String textOf(final FlatXmlElement element)
    {
        return index.getText().substring(element.offset(), layout.endIncludingTrailingComments(element));
    }

    /**
     * Plans deleting a table: each of its elements goes with its line when it is alone on it. The comments
     * that follow an element stay, so that no text that the user wrote gets lost.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @return The edits.
     * @throws DatasetEditException When the table is only declared, so that there is nothing to delete.
     */
    List<TextEdit> deleteEdits(final String tableKey, final DatasetTable table)
    {
        if (table.isDeclaredOnly())
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_deleteTableIsDeclaredOnly, table.getName()));
        }

        final List<TextEdit> edits = new ArrayList<>();
        for (final FlatXmlElement element : index.getAllElementsInOrder(tableKey))
        {
            edits.add(deletionOf(layout.lineExtent(element)));
        }
        return edits;
    }

    private static TextEdit deletionOf(final IRegion region)
    {
        return new DeleteEdit(region.getOffset(), region.getLength());
    }

    private void requireValidTableName(final String tableName)
    {
        if (!XmlNames.isValidName(tableName))
        {
            throw new DatasetEditException(NLS.bind(Messages.Edit_invalidTableName, tableName));
        }
        if (isReservedRootName(tableName))
        {
            throw new DatasetEditException(NLS.bind(Messages.Edit_reservedTableName, tableName));
        }
    }

    /**
     * Requires that no table has the name, other than the tables with the keys to ignore.
     *
     * @param ignoredTableKeys The keys of the tables that may have the name: the one that is being renamed.
     */
    private void requireUnusedTableName(final String tableName, final Set<String> ignoredTableKeys)
    {
        for (final DatasetTable existing : model.getTables())
        {
            if (!ignoredTableKeys.contains(existing.getKey()) && sameTableName(existing.getName(), tableName))
            {
                throw new DatasetEditException(NLS.bind(Messages.Edit_tableExists, tableName));
            }
        }
    }

    /**
     * Returns the edits that rename the start tag and the end tag of each element to a table name.
     */
    private static List<TextEdit> tableNameEdits(final List<FlatXmlElement> elements, final String tableName)
    {
        final List<TextEdit> edits = new ArrayList<>();
        for (final FlatXmlElement element : elements)
        {
            edits.add(new ReplaceEdit(element.offset() + 1, element.name().length(), tableName));
            if (!element.selfClosing())
            {
                edits.add(new ReplaceEdit(element.endTagOffset() + 2, element.name().length(), tableName));
            }
        }
        return edits;
    }

    /**
     * Returns the edits that give a table its new name wherever the internal subset of the DOCTYPE names
     * it. A name is the table's when it has the table's key, as it is for the elements of the document.
     */
    private List<TextEdit> internalSubsetNameEdits(final String tableKey, final String newTableName)
    {
        final FlatXmlDoctype doctype = index.getDoctype();
        if (doctype == null || doctype.internalSubset() == null)
        {
            return List.of();
        }
        final List<TextEdit> edits = new ArrayList<>();
        final List<DtdElementName> elementNames =
                DtdReader.locateElementNames(doctype.internalSubset(), doctype.rootName());
        for (final DtdElementName elementName : elementNames)
        {
            if (tableKeyOf.apply(elementName.name()).equals(tableKey))
            {
                final int offset = doctype.internalSubsetOffset() + elementName.offset();
                edits.add(new ReplaceEdit(offset, elementName.name().length(), newTableName));
            }
        }
        return edits;
    }

    private boolean isReservedRootName(final String tableName)
    {
        return sameTableName("dataset", tableName);
    }

    private boolean sameTableName(final String oneName, final String otherName)
    {
        return tableKeyOf.apply(oneName).equals(tableKeyOf.apply(otherName));
    }
}
