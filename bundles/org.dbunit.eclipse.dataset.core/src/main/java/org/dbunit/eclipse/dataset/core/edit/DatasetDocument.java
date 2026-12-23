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
package org.dbunit.eclipse.dataset.core.edit;

import java.util.List;

import org.dbunit.eclipse.dataset.core.Messages;
import org.dbunit.eclipse.dataset.core.model.DatasetModel;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.eclipse.osgi.util.NLS;

/**
 * An editable dataset bound to its source. Not thread-safe: use it from one thread (the UI thread in the
 * editor). Every edit operation first refreshes a stale model, then validates its arguments, then applies
 * all of its changes as one undoable change, then refreshes the model and notifies listeners with
 * {@link ChangeOrigin#EDIT}. Invalid arguments or rule violations throw {@link DatasetEditException} and
 * change nothing.
 *
 * @since 1.0.0
 */
public interface DatasetDocument
{
    /**
     * Returns the model of the last refresh. Never reparses.
     *
     * @return The current model.
     */
    DatasetModel getModel();

    /**
     * Returns the table with a key from the model of the last refresh. Never reparses.
     *
     * @param tableKey The key of the table.
     * @return The table.
     * @throws DatasetEditException When the model has no table with the key.
     */
    default DatasetTable requireTable(final String tableKey)
    {
        return getModel().findTable(tableKey)
                .orElseThrow(() -> new DatasetEditException(NLS.bind(Messages.Edit_noSuchTable, tableKey)));
    }

    /**
     * Returns whether the source changed since the last refresh.
     *
     * @return True when the source is stale.
     */
    boolean isStale();

    /**
     * Rebuilds the model when stale and notifies listeners with {@link ChangeOrigin#DOCUMENT}. Does
     * nothing when the model is not stale.
     */
    void refresh();

    /**
     * Registers a listener notified after every model change.
     *
     * @param listener The listener to add.
     */
    void addModelListener(DatasetModelListener listener);

    /**
     * Changes one or more cells of a table.
     *
     * @param tableKey The key of the table.
     * @param changes The changes to apply.
     */
    void setCells(String tableKey, List<CellChange> changes);

    /**
     * Inserts rows into a table.
     *
     * @param tableKey The key of the table.
     * @param rowIndex The index to insert before; equal to the row count to append.
     * @param rows The values of the new rows, aligned with the table's columns.
     */
    void insertRows(String tableKey, int rowIndex, List<List<String>> rows);

    /**
     * Inserts a blank row into a table: a row with an empty string in the table's first column and NULL in
     * the other columns. When the blank row becomes the first row of a table whose columns dbUnit takes from
     * its first row, which is so in a dataset without a DTD when column sensing is off, the blank row also
     * has an empty string in every column that the old first row has a value for, because dbUnit would
     * otherwise ignore the values of those columns in the other rows.
     *
     * @param tableKey The key of the table.
     * @param rowIndex The index to insert before; equal to the row count to append.
     */
    void insertBlankRow(String tableKey, int rowIndex);

    /**
     * Changes cells of existing rows and appends rows after a table's last row, as pasting a block that
     * reaches past the last row does. Unlike {@link #setCells} followed by {@link #insertRows}, it is one
     * change of the text, and it rebuilds the model only once.
     *
     * @param tableKey The key of the table.
     * @param changes The changes to existing rows' cells; may be empty.
     * @param rows The values of the rows to append, aligned with the table's columns; may be empty.
     */
    void setCellsAndAppendRows(String tableKey, List<CellChange> changes, List<List<String>> rows);

    /**
     * Inserts copies of rows directly after the last of them, in their order.
     *
     * @param tableKey The key of the table.
     * @param rowIndexes The indexes of the rows to duplicate.
     */
    void duplicateRows(String tableKey, int[] rowIndexes);

    /**
     * Deletes rows from a table. When they are every row of the table, the columns that only the rows gave
     * it stay in the table as pending columns, so that rows can be inserted again.
     *
     * @param tableKey The key of the table.
     * @param rowIndexes The indexes of the rows to delete.
     */
    void deleteRows(String tableKey, int[] rowIndexes);

    /**
     * Moves a contiguous block of rows up or down by any number of positions, as one change of the text. A
     * distance of 0 changes nothing.
     *
     * @param tableKey The key of the table.
     * @param firstRowIndex The index of the first row of the block.
     * @param rowCount The number of rows in the block.
     * @param delta The number of positions to move the block by: negative moves it up, positive moves it
     *              down, so that its first row ends at {@code firstRowIndex + delta}.
     */
    void moveRows(String tableKey, int firstRowIndex, int rowCount, int delta);

    /**
     * Returns the places that a block of adjacent columns of a table can move to. The declared columns of a
     * table keep the order of the DTD, and the columns that rows give the table keep the order in which the
     * rows first have them, so a column can move only among the columns that the same row is the first to
     * have. The pending columns stay after all others.
     *
     * @param tableKey The key of the table.
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @return The targets that the block can go before.
     * @throws DatasetEditException When the source has errors, or the table or the block does not exist.
     * @since 1.1.0
     */
    ColumnMoveTargets columnMoveTargets(String tableKey, int firstColumnIndex, int columnCount);

    /**
     * Moves a block of adjacent columns of a table so that it comes before another column, or last. The
     * move reorders the attributes of each row that has a column of the block, as one change of the text; a
     * move of pending columns changes only their order in the editor session. A target that leaves the block
     * where it is changes nothing.
     *
     * @param tableKey The key of the table.
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @param target The index, in the order before the move, of the column that the block goes before; the
     *               column count puts the block last.
     * @throws DatasetEditException When the source has errors, when the table, the block, or the target does
     *                              not exist, or when {@link #columnMoveTargets} does not allow the target.
     * @since 1.1.0
     */
    void moveColumns(String tableKey, int firstColumnIndex, int columnCount, int target);

    /**
     * Appends a pending column to a table; it has no values yet.
     *
     * @param tableKey The key of the table.
     * @param columnName The name of the new column.
     */
    void addColumn(String tableKey, String columnName);

    /**
     * Renames a column of a table.
     *
     * @param tableKey The key of the table.
     * @param columnName The current name of the column.
     * @param newColumnName The new name of the column.
     */
    void renameColumn(String tableKey, String columnName, String newColumnName);

    /**
     * Deletes a column from a table.
     *
     * @param tableKey The key of the table.
     * @param columnName The name of the column to delete.
     */
    void deleteColumn(String tableKey, String columnName);

    /**
     * Returns the key a table with this name would have: the identity {@link DatasetTable#getKey()}
     * carries across refreshes, accounting for this document's table-name case sensitivity. Callers use
     * this to predict a table's key before an edit that creates or renames it completes.
     *
     * @param tableName The name to compute the key for.
     * @return The key.
     */
    String tableKeyOf(String tableName);

    /**
     * Appends an empty table.
     *
     * @param tableName The name of the new table.
     * @param columnNames The names of pending columns to add to the new table.
     */
    void addTable(String tableName, List<String> columnNames);

    /**
     * Renames a table. The elements of the table take the new name, and so do the declarations of the table
     * in the internal subset of the document's DOCTYPE, which dbUnit reads the tables from. A DTD file that
     * the DOCTYPE names is not changed.
     *
     * @param tableKey The key of the table.
     * @param newTableName The new name of the table.
     */
    void renameTable(String tableKey, String newTableName);

    /**
     * Moves a table so that it comes directly before another table in the order that dbUnit reads the tables
     * in, which is the order in which the first element of each table appears in the source. Every element of
     * the table moves, in its order, to directly after the last element of another table that comes before
     * its new place, or to the start of the dataset when no table comes before it. A comment that follows an
     * element at the end of its line goes with the element. Other comments and text between the elements stay
     * where they are. Moving a table to the place that it has already changes nothing.
     *
     * @param tableKey The key of the table to move.
     * @param beforeTableKey The key of the table that the moved table is to come directly before, or null to
     *                       move it after every table that has an element in the source.
     * @since 1.1.0
     */
    void moveTable(String tableKey, String beforeTableKey);

    /**
     * Deletes a table.
     *
     * @param tableKey The key of the table to delete.
     */
    void deleteTable(String tableKey);

    /**
     * Releases the resources held by this document.
     */
    void dispose();
}
