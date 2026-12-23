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
package org.dbunit.eclipse.dataset.ui.grid;

import java.util.List;

import org.dbunit.eclipse.dataset.core.edit.DatasetDocument;
import org.eclipse.jface.action.IMenuManager;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

/**
 * What a {@link DatasetGrid} needs from the page that hosts it.
 *
 * @since 1.0.0
 */
public interface DatasetGridContext
{
    /**
     * Returns the dataset the grid displays.
     *
     * @return The dataset document.
     */
    DatasetDocument getDatasetDocument();

    /**
     * Returns whether the grid may be edited.
     *
     * @return True when the source has no errors that block editing and the input is modifiable.
     */
    boolean isEditable();

    /**
     * Returns the text shown in place of a NULL cell's value.
     *
     * @return The configured NULL display text.
     */
    String getNullDisplayText();

    /**
     * Returns whether the editor is showing in a dark color theme.
     *
     * @return True when the relative luminance of the editor's background is below 0.5.
     */
    boolean isDarkTheme();

    /**
     * Runs an edit, reporting a rejected edit through the editor's status line. The edit may use the
     * positions of rows and columns from before the call: it does not run when the validation of the editor
     * input replaces the text with that of a changed file, which the status line reports too.
     *
     * @param edit The edit to run.
     * @return True when the edit ran; false when the page is not editable, the editor input could not be
     *         validated, its validation replaced the text, or the edit was rejected.
     */
    boolean executeEdit(Runnable edit);

    /**
     * Runs a multi-cell edit (paste, fill down, delete rows), reporting a rejected edit through a modal
     * error dialog instead of just the status line, since the user expects a larger effect. Like
     * {@link #executeEdit}, it does not run the edit when the validation of the editor input replaces the
     * text, which the status line reports.
     *
     * @param title The dialog's title, naming the command.
     * @param edit The edit to run.
     * @return True when the edit ran; false when the page is not editable, the editor input could not be
     *         validated, its validation replaced the text, or the edit was rejected.
     */
    boolean executeMultiCellEdit(String title, Runnable edit);

    /**
     * Adds this page's actions for a grid region to a context menu.
     *
     * @param menu The menu to add to.
     * @param region One of NatTable's {@code GridRegion} constants naming where the menu was requested.
     */
    void fillContextMenu(IMenuManager menu, String region);

    /**
     * Returns whether a grid cell editor is currently open.
     *
     * @return True while a cell editor is active, so row, column, and table actions must do nothing.
     */
    boolean hasActiveCellEditor();

    /**
     * Returns the active grid's current selection.
     *
     * @return The selection snapshot, or {@link GridSelection#NONE} when there is no active grid.
     */
    GridSelection getSelection();

    /**
     * Selects a block of cells of the active grid, clamped to its table, moves the selection anchor to the
     * block's first cell, and scrolls that cell into view. An operation calls it after its edit, which has
     * then already refreshed the grid.
     *
     * @param firstColumnIndex The column of the block's first cell.
     * @param firstRowIndex The row of the block's first cell.
     * @param columnCount The number of columns to select.
     * @param rowCount The number of rows to select.
     */
    void selectRegion(int firstColumnIndex, int firstRowIndex, int columnCount, int rowCount);

    /**
     * Returns the blocks of cells that the active grid has selected, which together hold every selected cell
     * and no other. Their number does not grow with their size, unlike that of the cells.
     *
     * @return The blocks, each with its first column, first row, number of columns, and number of rows;
     *         empty when nothing is selected or there is no active grid.
     * @since 1.1.0
     */
    List<Rectangle> getSelectedRegions();

    /**
     * Selects exactly the cells of some blocks of the active grid, clamped to its table, moves the selection
     * anchor to the first cell of the topmost block, and scrolls that cell into view. An operation calls it
     * after its edit, which has then already refreshed the grid.
     *
     * @param regions The blocks, each with its first column, first row, number of columns, and number of
     *                rows; without one, the selection stays as it is.
     * @since 1.1.0
     */
    void selectRegions(List<Rectangle> regions);

    /**
     * Selects a block of whole columns of the active grid, and scrolls the block's first column into view
     * without scrolling the rows. An operation calls it after its edit, which has then already refreshed the
     * grid.
     *
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns to select.
     * @since 1.1.0
     */
    void selectColumns(int firstColumnIndex, int columnCount);

    /**
     * Selects a block of whole rows of the active grid, and scrolls the block's first row into view without
     * scrolling the columns. An operation calls it after its edit, which has then already refreshed the grid.
     *
     * @param firstRowIndex The index of the block's first row.
     * @param rowCount The number of rows to select.
     * @since 1.1.0
     */
    void selectRows(int firstRowIndex, int rowCount);

    /**
     * Returns the shell to parent dialogs on.
     *
     * @return The page's shell.
     */
    Shell getShell();

    /**
     * Returns the active cell editor's text control.
     *
     * @return The control, or null when no cell editor is active or its editor is not backed by a
     *         {@code Text} control.
     */
    Text getActiveCellEditorText();

    /**
     * Returns the exact cells the active grid has selected, which may not form a full rectangle.
     *
     * @return The selected cell positions, as {@code (columnIndex, rowIndex)} points.
     */
    List<Point> getSelectedCellPositions();

    /**
     * Selects every cell of the active grid.
     */
    void selectAll();

    /**
     * Opens the anchor cell's value in a multi-line dialog editor.
     */
    void editCellInDialog();

    /**
     * Selects and reveals the anchor cell's range on the Source page, and switches to it.
     */
    void showInSource();

    /**
     * Shows an informational message on the editor's status line.
     *
     * @param message The message to show, or null to clear it.
     */
    void setStatusMessage(String message);

    /**
     * Shows an error message on the editor's status line, where it takes priority over a message set with
     * {@link #setStatusMessage}, and beeps, as for a rejected edit.
     *
     * @param message The error message to show.
     */
    void setStatusErrorMessage(String message);

    /**
     * Writes text to the system clipboard.
     *
     * @param text The text to write.
     */
    void writeClipboardText(String text);

    /**
     * Reads text from the system clipboard.
     *
     * @return The clipboard's text, or null when it holds no text.
     */
    String readClipboardText();
}
