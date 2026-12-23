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
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.edit.DatasetEditException;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.jface.text.IRegion;
import org.eclipse.jface.text.Region;
import org.eclipse.osgi.util.NLS;
import org.eclipse.text.edits.DeleteEdit;
import org.eclipse.text.edits.InsertEdit;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEdit;

/**
 * Plans the text edits that duplicate, delete, and move rows that a table already has: it validates the
 * rows or the block of rows against the table, and works out the edits from the elements of the rows, so that
 * a copy keeps its row's indentation, a deleted row leaves no blank line, and a moved block rotates its text
 * with the rows that it passes. It plans against the index, the layout, and the text of the
 * {@link EditContext} that it is created with, which is meant for one operation.
 */
final class RowEdits
{
    private final EditContext context;

    private final FlatXmlIndex index;

    private final FlatXmlTextLayout layout;

    RowEdits(final EditContext context)
    {
        this.context = context;
        this.index = context.index();
        this.layout = context.layout();
    }

    /**
     * Plans the copies of rows: one insert of a copy of each row, in row order, after the last of the rows
     * and the comments that follow it on its line.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param rowIndexes The indexes of the rows to copy, which need not be in order.
     * @return The edits; none when no row is given.
     * @throws org.dbunit.eclipse.dataset.core.edit.DatasetEditException When a row does not exist.
     */
    List<TextEdit> duplicateEdits(final String tableKey, final DatasetTable table, final int[] rowIndexes)
    {
        final List<FlatXmlElement> rowElements = index.getRowElements(tableKey);
        final int[] sorted = sortedRowIndexes(table, rowElements, rowIndexes);
        final List<TextEdit> edits = new ArrayList<>();
        if (sorted.length > 0)
        {
            final FlatXmlElement lastSelected = rowElements.get(sorted[sorted.length - 1]);
            final String delimiter = layout.getLineDelimiter();
            final String indent = layout.indentOf(lastSelected);
            final String text = context.text();
            final StringBuilder insertText = new StringBuilder();
            for (final int rowIndex : sorted)
            {
                final FlatXmlElement element = rowElements.get(rowIndex);
                insertText.append(delimiter).append(indent).append(text, element.offset(),
                        element.endOffset());
            }
            final int insertOffset = layout.endIncludingTrailingComments(lastSelected);
            edits.add(new InsertEdit(insertOffset, insertText.toString()));
        }
        return edits;
    }

    /**
     * Plans the deletion of rows: each row goes with its line when it is alone on it. When every row of a
     * table that has no marker element goes, the first is replaced by an empty element instead, so that the
     * table stays in the document. A table whose DTD gives a column a default value gets no such element,
     * because dbUnit would load it as a row of default values; the DTD keeps the table instead.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param rowIndexes The indexes of the rows to delete, which need not be in order.
     * @return The edits; none when no row is given.
     * @throws org.dbunit.eclipse.dataset.core.edit.DatasetEditException When a row does not exist.
     */
    List<TextEdit> deleteEdits(final String tableKey, final DatasetTable table, final int[] rowIndexes)
    {
        final List<FlatXmlElement> rowElements = index.getRowElements(tableKey);
        final int[] sorted = sortedRowIndexes(table, rowElements, rowIndexes);
        requireFirstElementColumnsKeptByDelete(tableKey, table, rowElements, sorted);
        final boolean deletingAllRows = sorted.length == rowElements.size();
        final boolean hasMarker = !index.getMarkerElements(tableKey).isEmpty();
        final boolean needsMarker = deletingAllRows && !hasMarker && !table.hasDefaultValues();
        final List<TextEdit> edits = new ArrayList<>();
        for (int position = 0; position < sorted.length; position++)
        {
            final FlatXmlElement element = rowElements.get(sorted[position]);
            if (position == 0 && needsMarker)
            {
                edits.add(new ReplaceEdit(element.offset(), element.endOffset() - element.offset(),
                        "<" + table.getName() + "/>"));
            }
            else
            {
                final IRegion region = layout.lineExtent(element);
                edits.add(new DeleteEdit(region.getOffset(), region.getLength()));
            }
        }

        return edits;
    }

    /**
     * Plans moving a block of rows up or down by any number of positions.
     *
     * @param tableKey The key of the table.
     * @param table The table.
     * @param firstRowIndex The index of the first row of the block.
     * @param rowCount The number of rows in the block.
     * @param delta The number of positions to move the block by: negative moves it up, positive moves it
     *              down.
     * @return The edits; none when the distance is 0.
     * @throws org.dbunit.eclipse.dataset.core.edit.DatasetEditException When the block is not in the table,
     *         there is no room to move, or the row that the move puts on top lacks a column of the first row
     *         that dbUnit would then ignore.
     */
    List<TextEdit> moveEdits(final String tableKey, final DatasetTable table, final int firstRowIndex,
            final int rowCount, final int delta)
    {
        final List<FlatXmlElement> rowElements = index.getRowElements(tableKey);
        requireRowBlock(table, rowElements.size(), firstRowIndex, rowCount);
        if (delta == 0)
        {
            return List.of();
        }
        requireRoomToMove(table, rowElements.size(), firstRowIndex, rowCount, delta);
        requireFirstElementColumnsKeptByMove(tableKey, table, firstRowIndex, rowCount, delta);

        return rowMoveEdits(rowElements, firstRowIndex, rowCount, delta);
    }

    /**
     * Refuses to delete the first row of a table when the element that comes first afterwards lacks a column
     * that dbUnit takes from the first row now, while a row that stays has a value for it, because dbUnit
     * would then ignore those values.
     */
    private void requireFirstElementColumnsKeptByDelete(final String tableKey, final DatasetTable table,
            final List<FlatXmlElement> rowElements, final int[] sortedRowIndexes)
    {
        if (sortedRowIndexes.length == 0 || sortedRowIndexes[0] != 0)
        {
            return;
        }
        final FirstElementColumns firstElement = new FirstElementColumns(context, tableKey, table);
        if (firstElement.isEmpty())
        {
            return;
        }
        final Set<Integer> deletedRows = new HashSet<>();
        for (final int rowIndex : sortedRowIndexes)
        {
            deletedRows.add(rowIndex);
        }
        final FlatXmlElement newFirst = firstElementAfterDeleting(tableKey, rowElements, deletedRows);
        final Set<Integer> prospectiveColumns =
                newFirst == null ? Set.of() : FirstElementColumns.columnIndexesOf(table, newFirst);
        firstElement.requireKept(prospectiveColumns,
                columnIndex -> remainingRowHasValue(table, deletedRows, columnIndex));
    }

    /**
     * Returns the element of the table that comes first once the rows are deleted, or null when none does.
     */
    private FlatXmlElement firstElementAfterDeleting(final String tableKey,
            final List<FlatXmlElement> rowElements, final Set<Integer> deletedRows)
    {
        final Set<Integer> deletedOffsets = new HashSet<>();
        for (final int rowIndex : deletedRows)
        {
            deletedOffsets.add(rowElements.get(rowIndex).offset());
        }
        for (final FlatXmlElement element : index.getAllElementsInOrder(tableKey))
        {
            if (!deletedOffsets.contains(element.offset()))
            {
                return element;
            }
        }
        return null;
    }

    private static boolean remainingRowHasValue(final DatasetTable table, final Set<Integer> deletedRows,
            final int columnIndex)
    {
        for (int rowIndex = 0; rowIndex < table.getRows().size(); rowIndex++)
        {
            final boolean remains = !deletedRows.contains(rowIndex);
            if (remains && table.getRows().get(rowIndex).getValue(columnIndex) != null)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Refuses a move that puts a row at the top of the table when it lacks a column that dbUnit takes from
     * the first row now, because the old first row stays in the table with a value for that column, which
     * dbUnit would then ignore.
     */
    private void requireFirstElementColumnsKeptByMove(final String tableKey, final DatasetTable table,
            final int firstRowIndex, final int rowCount, final int delta)
    {
        final int rowAtTop = rowMovedToTop(firstRowIndex, rowCount, delta);
        if (rowAtTop >= 0)
        {
            new FirstElementColumns(context, tableKey, table).requireKept(
                    FirstElementColumns.columnIndexesWithValues(table.getRows().get(rowAtTop)),
                    columnIndex -> true);
        }
    }

    /**
     * Returns the index of the row that a move puts at the top of the table, or -1 when the move leaves the
     * first row where it is. Moving a block up to the top puts the block's first row there; moving a block
     * down from the top puts the row below the block there.
     */
    private static int rowMovedToTop(final int firstRowIndex, final int rowCount, final int delta)
    {
        final int startPosition = Math.min(firstRowIndex, firstRowIndex + delta);
        return startPosition == 0 ? rotationOf(rowCount, delta) : -1;
    }

    /**
     * Returns by how many positions a move rotates the rows that it touches towards the top. Moving a block
     * down brings the rows that it passes to the front, so the rotation is the size of the block; moving a
     * block up brings the block to the front, so the rotation is the distance.
     */
    private static int rotationOf(final int rowCount, final int delta)
    {
        return delta > 0 ? rowCount : -delta;
    }

    /**
     * Returns a sorted copy of row indexes, which must all be rows of the table.
     */
    private static int[] sortedRowIndexes(final DatasetTable table, final List<FlatXmlElement> rowElements,
            final int[] rowIndexes)
    {
        final int[] sorted = rowIndexes.clone();
        Arrays.sort(sorted);
        for (final int rowIndex : sorted)
        {
            if (rowIndex < 0 || rowIndex >= rowElements.size())
            {
                throw new DatasetEditException(
                        NLS.bind(Messages.Edit_rowOutOfRange, rowIndex, table.getName()));
            }
        }
        return sorted;
    }

    private static void requireRowBlock(final DatasetTable table, final int totalRows,
            final int firstRowIndex, final int blockSize)
    {
        if (firstRowIndex < 0 || blockSize < 1 || firstRowIndex + blockSize > totalRows)
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_rowBlockOutOfRange, table.getName()));
        }
    }

    private static void requireRoomToMove(final DatasetTable table, final int totalRows,
            final int firstRowIndex, final int blockSize, final int delta)
    {
        if (delta < -firstRowIndex)
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_moveBeforeFirstRow, table.getName()));
        }
        if (delta > totalRows - firstRowIndex - blockSize)
        {
            throw new DatasetEditException(
                    NLS.bind(Messages.Edit_moveAfterLastRow, table.getName()));
        }
    }

    /**
     * Returns the edits that move a block of rows: one replace edit for each row of the block and for each
     * row that it passes, which rotates their texts. The comments that follow a row on its line belong to it
     * and go with it. Whatever else lies between the rows, such as whitespace, comments on lines of their
     * own, and elements of other tables, stays in place. The arguments are already validated, and the
     * distance is not 0.
     */
    private List<TextEdit> rowMoveEdits(final List<FlatXmlElement> rowElements, final int firstRowIndex,
            final int rowCount, final int delta)
    {
        final int startPosition = Math.min(firstRowIndex, firstRowIndex + delta);
        final int positionCount = rowCount + Math.abs(delta);
        final int rotation = rotationOf(rowCount, delta);
        final String text = context.text();
        final List<IRegion> positions = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        for (int i = 0; i < positionCount; i++)
        {
            final FlatXmlElement element = rowElements.get(startPosition + i);
            final int end = layout.endIncludingTrailingComments(element);
            positions.add(new Region(element.offset(), end - element.offset()));
            texts.add(text.substring(element.offset(), end));
        }

        final List<TextEdit> edits = new ArrayList<>();
        for (int i = 0; i < positionCount; i++)
        {
            final int sourceIndex = (i + rotation) % positionCount;
            final IRegion position = positions.get(i);
            edits.add(new ReplaceEdit(position.getOffset(), position.getLength(), texts.get(sourceIndex)));
        }
        return edits;
    }
}
