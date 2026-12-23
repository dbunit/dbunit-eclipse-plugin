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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.dbunit.eclipse.dataset.core.model.DatasetColumn;
import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.dbunit.eclipse.dataset.ui.Messages;
import org.eclipse.jface.action.MenuManager;
import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.config.DefaultNatTableStyleConfiguration;
import org.eclipse.nebula.widgets.nattable.coordinate.PositionCoordinate;
import org.eclipse.nebula.widgets.nattable.coordinate.Range;
import org.eclipse.nebula.widgets.nattable.data.IDataProvider;
import org.eclipse.nebula.widgets.nattable.edit.command.EditCellCommand;
import org.eclipse.nebula.widgets.nattable.edit.config.DefaultEditConfiguration;
import org.eclipse.nebula.widgets.nattable.edit.editor.ICellEditor;
import org.eclipse.nebula.widgets.nattable.grid.GridRegion;
import org.eclipse.nebula.widgets.nattable.grid.data.DefaultCornerDataProvider;
import org.eclipse.nebula.widgets.nattable.grid.layer.ColumnHeaderLayer;
import org.eclipse.nebula.widgets.nattable.grid.layer.CornerLayer;
import org.eclipse.nebula.widgets.nattable.grid.layer.DefaultColumnHeaderDataLayer;
import org.eclipse.nebula.widgets.nattable.grid.layer.DefaultRowHeaderDataLayer;
import org.eclipse.nebula.widgets.nattable.grid.layer.GridLayer;
import org.eclipse.nebula.widgets.nattable.grid.layer.RowHeaderLayer;
import org.eclipse.nebula.widgets.nattable.layer.DataLayer;
import org.eclipse.nebula.widgets.nattable.layer.LabelStack;
import org.eclipse.nebula.widgets.nattable.layer.LayerUtil;
import org.eclipse.nebula.widgets.nattable.layer.cell.ILayerCell;
import org.eclipse.nebula.widgets.nattable.selection.SelectionLayer;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectAllCommand;
import org.eclipse.nebula.widgets.nattable.selection.command.SelectRegionCommand;
import org.eclipse.nebula.widgets.nattable.selection.event.ISelectionEvent;
import org.eclipse.nebula.widgets.nattable.selection.event.RowSelectionEvent;
import org.eclipse.nebula.widgets.nattable.style.theme.DarkNatTableThemeConfiguration;
import org.eclipse.nebula.widgets.nattable.style.theme.ModernNatTableThemeConfiguration;
import org.eclipse.nebula.widgets.nattable.style.theme.ThemeConfiguration;
import org.eclipse.nebula.widgets.nattable.viewport.ViewportLayer;
import org.eclipse.nebula.widgets.nattable.viewport.command.ShowCellInViewportCommand;
import org.eclipse.nebula.widgets.nattable.viewport.command.ShowColumnInViewportCommand;
import org.eclipse.nebula.widgets.nattable.viewport.command.ShowRowInViewportCommand;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MenuDetectEvent;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;

/**
 * One NatTable showing one table of a {@link DatasetGridContext}'s dataset.
 *
 * @since 1.0.0
 */
public final class DatasetGrid
{
    private static final Comparator<Rectangle> TOPMOST_THEN_LEFTMOST =
            Comparator.<Rectangle>comparingInt(region -> region.y).thenComparingInt(region -> region.x);

    private final TableBodyDataProvider bodyDataProvider;

    private final DataLayer bodyDataLayer;

    private final SelectionLayer selectionLayer;

    private final CellEditorAwareNatTable natTable;

    private final DatasetCellLabels cellLabels;

    private final ColumnHeaderLabels columnHeaderLabels;

    private final ColumnHeaderTooltip columnHeaderTooltip;

    private final ColumnWidths columnWidths;

    private final DialogTextCellEditor dialogEditor = new DialogTextCellEditor();

    private DatasetTable currentTable;

    private String contextMenuRegion = GridRegion.BODY;

    private boolean darkTheme;

    /**
     * Assembles a NatTable for one table.
     *
     * @param parent The composite to create the NatTable in.
     * @param context What the grid needs from the page that hosts it.
     * @param tableKey The key of the table to display.
     */
    public DatasetGrid(final Composite parent, final DatasetGridContext context, final String tableKey)
    {
        bodyDataProvider = new TableBodyDataProvider(context, tableKey);
        final NullAwareDisplayConverter bodyDisplayConverter =
                new NullAwareDisplayConverter(context::getNullDisplayText);
        columnWidths = new ColumnWidths(bodyDisplayConverter);
        bodyDataLayer = new DataLayer(bodyDataProvider);
        cellLabels = new DatasetCellLabels(bodyDataProvider);
        bodyDataLayer.setConfigLabelAccumulator(cellLabels);
        selectionLayer = new SelectionLayer(bodyDataLayer);
        final ViewportLayer viewportLayer = new ViewportLayer(selectionLayer);

        final IDataProvider columnHeaderDataProvider = new ColumnHeaderDataProvider(bodyDataProvider);
        final DataLayer columnHeaderDataLayer = new DefaultColumnHeaderDataLayer(columnHeaderDataProvider);
        columnHeaderLabels = new ColumnHeaderLabels(bodyDataProvider);
        columnHeaderDataLayer.setConfigLabelAccumulator(columnHeaderLabels);
        final ColumnHeaderLayer columnHeaderLayer =
                new ColumnHeaderLayer(columnHeaderDataLayer, viewportLayer, selectionLayer);

        final IDataProvider rowHeaderDataProvider = new RowHeaderDataProvider(bodyDataProvider);
        final DataLayer rowHeaderDataLayer = new DefaultRowHeaderDataLayer(rowHeaderDataProvider);
        final RowHeaderLayer rowHeaderLayer =
                new RowHeaderLayer(rowHeaderDataLayer, viewportLayer, selectionLayer);

        final IDataProvider cornerDataProvider =
                new DefaultCornerDataProvider(columnHeaderDataProvider, rowHeaderDataProvider);
        final CornerLayer cornerLayer =
                new CornerLayer(new DataLayer(cornerDataProvider), rowHeaderLayer, columnHeaderLayer);

        // false: skip DefaultGridLayerConfiguration, whose DefaultEditBindings open an editor on a single
        // click.
        final GridLayer gridLayer =
                new GridLayer(viewportLayer, columnHeaderLayer, rowHeaderLayer, cornerLayer, false);
        gridLayer.addConfiguration(new DefaultEditConfiguration());

        natTable = new CellEditorAwareNatTable(parent, NatTable.DEFAULT_STYLE_OPTIONS, gridLayer, false);
        natTable.addConfiguration(new DefaultNatTableStyleConfiguration());
        natTable.addConfiguration(new GridEditConfiguration(context, dialogEditor, bodyDisplayConverter));
        natTable.addConfiguration(new SpreadsheetEditBindings(selectionLayer));
        natTable.addConfiguration(new ColumnMoveBindings(new ColumnMoveDragMode(this)));
        natTable.addConfiguration(new RowMoveBindings(this));
        natTable.addConfiguration(new GridStyleConfiguration());
        natTable.configure();
        darkTheme = context.isDarkTheme();
        natTable.setTheme(themeOf(darkTheme));
        natTable.addDisposeListener(event -> dialogEditor.cancelDialog());
        columnHeaderTooltip = new ColumnHeaderTooltip(natTable, bodyDataProvider);
        wireContextMenu(context);
    }

    private void wireContextMenu(final DatasetGridContext context)
    {
        final MenuManager menuManager = new MenuManager();
        menuManager.setRemoveAllWhenShown(true);
        menuManager.addMenuListener(manager -> context.fillContextMenu(manager, contextMenuRegion));
        natTable.setMenu(menuManager.createContextMenu(natTable));
        natTable.addMenuDetectListener(this::recordContextMenuRegion);
    }

    /**
     * Records which part of the grid the menu that is about to open is for. A menu that the mouse opens is
     * for the part under the mouse, where the request was made. A menu that the keyboard opens is for the
     * cell that has the focus, whatever part the pointer happens to be over.
     */
    private void recordContextMenuRegion(final MenuDetectEvent event)
    {
        if (event.detail == SWT.MENU_KEYBOARD)
        {
            contextMenuRegion = GridRegion.BODY;
            return;
        }
        final Point requested = natTable.toControl(event.x, event.y);
        contextMenuRegion = ContextMenuTarget.regionAt(natTable, requested.x, requested.y);
    }

    /**
     * Returns the control to place in the table's tab.
     *
     * @return The grid's control.
     */
    public Control getControl()
    {
        return natTable;
    }

    /**
     * Commits the value of an open cell editor, if there is one, and closes it.
     *
     * @return True when no cell editor is open anymore; false when the value failed validation and the
     *         editor stays open.
     */
    public boolean commitActiveCellEditor()
    {
        natTable.commitAndCloseActiveCellEditor();
        return natTable.getActiveCellEditor() == null;
    }

    /**
     * Closes an open cell editor, if there is one, without writing its value.
     */
    public void cancelActiveCellEditor()
    {
        final ICellEditor cellEditor = natTable.getActiveCellEditor();
        if (cellEditor != null)
        {
            cellEditor.close();
        }
    }

    NatTable getNatTable()
    {
        return natTable;
    }

    TableBodyDataProvider getBodyDataProvider()
    {
        return bodyDataProvider;
    }

    ColumnHeaderTooltip getColumnHeaderTooltip()
    {
        return columnHeaderTooltip;
    }

    SelectionLayer getSelectionLayer()
    {
        return selectionLayer;
    }

    /**
     * Returns this grid's current selection.
     *
     * @return The selection snapshot.
     */
    public GridSelection getSelection()
    {
        return GridSelection.compute(bodyDataProvider.getTableKey(), bodyDataProvider.getRowCount(),
                bodyDataProvider.getColumnCount(), selectionLayer);
    }

    /**
     * Selects one cell, moves the selection anchor to it, and scrolls it into view.
     *
     * @param columnIndex The column to select.
     * @param rowIndex The row to select.
     */
    public void selectCell(final int columnIndex, final int rowIndex)
    {
        selectRegion(columnIndex, rowIndex, 1, 1);
    }

    /**
     * Notifies a listener whenever this grid's selection changes.
     *
     * @param listener The listener to notify; it is not told what changed.
     */
    public void addSelectionListener(final Runnable listener)
    {
        selectionLayer.addLayerListener(event ->
        {
            if (event instanceof ISelectionEvent)
            {
                listener.run();
            }
        });
    }

    /**
     * Notifies a listener whenever a cell editor opens in this grid, and whenever one closes while the grid
     * stays; an editor that goes away with the grid is not reported. When the listener runs, the grid reports
     * the editor as it is, so the listener may ask whether a cell editor is active.
     *
     * @param listener The listener to notify; it is not told which editor changed.
     */
    public void addCellEditorListener(final Runnable listener)
    {
        natTable.addCellEditorListener(listener);
    }

    /**
     * Returns the exact cells this grid has selected, which may not form a full rectangle.
     *
     * @return The selected cell positions, as {@code (columnIndex, rowIndex)} points.
     */
    public List<Point> getSelectedCellPositions()
    {
        final List<Point> positions = new ArrayList<>();
        for (final PositionCoordinate position : selectionLayer.getSelectedCellPositions())
        {
            positions.add(new Point(position.columnPosition, position.rowPosition));
        }
        return positions;
    }

    /**
     * Selects every cell of this grid.
     */
    public void selectAll()
    {
        natTable.doCommand(new SelectAllCommand());
    }

    /**
     * Opens the anchor cell's value in a multi-line dialog editor.
     */
    public void editCellInDialog()
    {
        final PositionCoordinate anchor = selectionLayer.getSelectionAnchor();
        if (anchor.columnPosition < 0 || anchor.rowPosition < 0)
        {
            return;
        }
        cellLabels.forceEditInDialog(anchor.columnPosition, anchor.rowPosition);
        try
        {
            final ILayerCell cell =
                    selectionLayer.getCellByPosition(anchor.columnPosition, anchor.rowPosition);
            natTable.doCommand(new EditCellCommand(natTable, natTable.getConfigRegistry(), cell));
        }
        finally
        {
            cellLabels.clearForceEditInDialog();
        }
    }

    LabelStack cellLabelsFor(final int columnIndex, final int rowIndex)
    {
        final LabelStack labels = new LabelStack();
        cellLabels.accumulateConfigLabels(labels, columnIndex, rowIndex);
        return labels;
    }

    LabelStack columnHeaderLabelsFor(final int columnIndex)
    {
        final LabelStack labels = new LabelStack();
        columnHeaderLabels.accumulateConfigLabels(labels, columnIndex, 0);
        return labels;
    }

    /**
     * Applies the theme of the workbench again when it changed from light to dark, or back, since the grid
     * took its theme, for example after the user switched the theme of the workbench in the preferences.
     */
    public void updateTheme()
    {
        final boolean dark = bodyDataProvider.getContext().isDarkTheme();
        if (dark == darkTheme)
        {
            return;
        }
        darkTheme = dark;
        natTable.setTheme(themeOf(dark));
        natTable.refresh(false);
    }

    private static ThemeConfiguration themeOf(final boolean dark)
    {
        return dark ? new DarkNatTableThemeConfiguration() : new ModernNatTableThemeConfiguration();
    }

    /**
     * Repaints every cell without changing the table or the selection, for example after the NULL display
     * text changed.
     */
    public void repaint()
    {
        natTable.refresh(false);
    }

    /**
     * Tells the grid its table was renamed, so it keeps showing the same table under its new key.
     *
     * @param newTableKey The table's key after the rename.
     */
    public void tableRenamed(final String newTableKey)
    {
        bodyDataProvider.setTableKey(newTableKey);
    }

    /**
     * Selects a block of cells, clamped to the table, moves the selection anchor to the block's first cell,
     * and scrolls that cell into view.
     *
     * @param firstColumnIndex The column of the block's first cell.
     * @param firstRowIndex The row of the block's first cell.
     * @param columnCount The number of columns to select.
     * @param rowCount The number of rows to select.
     */
    public void selectRegion(final int firstColumnIndex, final int firstRowIndex, final int columnCount,
            final int rowCount)
    {
        final int tableColumnCount = bodyDataProvider.getColumnCount();
        final int tableRowCount = bodyDataProvider.getRowCount();
        if (tableColumnCount == 0 || tableRowCount == 0)
        {
            return;
        }
        final int column = clamp(firstColumnIndex, tableColumnCount);
        final int row = clamp(firstRowIndex, tableRowCount);
        final int width = Math.max(1, Math.min(columnCount, tableColumnCount - column));
        final int height = Math.max(1, Math.min(rowCount, tableRowCount - row));
        selectionLayer
                .doCommand(new SelectRegionCommand(selectionLayer, column, row, width, height, false, false));
        natTable.doCommand(new ShowCellInViewportCommand(column, row));
    }

    /**
     * Returns the blocks of cells that this grid has selected, clamped to the table, which together hold
     * every selected cell and no other.
     *
     * @return The blocks, each with its first column, first row, number of columns, and number of rows.
     * @since 1.1.0
     */
    public List<Rectangle> getSelectedRegions()
    {
        return clampToTable(selectionLayer.getSelectionModel().getSelections());
    }

    /**
     * Selects exactly the cells of some blocks, clamped to the table, moves the selection anchor to the first
     * cell of the topmost block, and scrolls that cell into view. It does nothing when no block holds a cell
     * of the table.
     *
     * @param regions The blocks, each with its first column, first row, number of columns, and number of
     *                rows.
     * @since 1.1.0
     */
    public void selectRegions(final List<Rectangle> regions)
    {
        final List<Rectangle> regionsInTable = clampToTable(regions);
        regionsInTable.sort(TOPMOST_THEN_LEFTMOST);
        if (regionsInTable.isEmpty())
        {
            return;
        }
        final Rectangle first = regionsInTable.get(0);
        selectionLayer.clear(false);
        for (final Rectangle region : regionsInTable)
        {
            selectionLayer.selectRegion(region.x, region.y, region.width, region.height);
        }
        selectionLayer.setLastSelectedCell(first.x, first.y);
        selectionLayer.moveSelectionAnchor(first.x, first.y);
        // Every row, because the rows of the old selection need painting too; the event scrolls to no row.
        final Range allRows = new Range(0, bodyDataProvider.getRowCount());
        selectionLayer.fireLayerEvent(
                new RowSelectionEvent(selectionLayer, allRows, SelectionLayer.NO_SELECTION, false, false));
        natTable.doCommand(new ShowCellInViewportCommand(first.x, first.y));
    }

    /**
     * Returns the parts of regions that are in the table, each one once, because the selection model may hold
     * the same region several times.
     */
    private List<Rectangle> clampToTable(final List<Rectangle> regions)
    {
        final Rectangle table =
                new Rectangle(0, 0, bodyDataProvider.getColumnCount(), bodyDataProvider.getRowCount());
        final Set<Rectangle> clamped = new LinkedHashSet<>();
        for (final Rectangle region : regions)
        {
            final Rectangle inTable = region.intersection(table);
            if (!inTable.isEmpty())
            {
                clamped.add(inTable);
            }
        }
        return new ArrayList<>(clamped);
    }

    /**
     * Selects a block of whole columns without scrolling, and puts the selection anchor in the block's
     * first column at the first visible row, so that the next move with the keyboard starts from what the
     * user sees. It does nothing in a table without rows.
     *
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     */
    void selectColumns(final int firstColumnIndex, final int columnCount)
    {
        final int rowCount = bodyDataProvider.getRowCount();
        if (rowCount == 0)
        {
            return;
        }
        // The column header is the grid's row 0.
        final int firstVisibleRow = LayerUtil.convertRowPosition(natTable, 1, selectionLayer);
        selectionLayer.doCommand(new SelectRegionCommand(selectionLayer, firstColumnIndex, 0, columnCount,
                rowCount, false, false));
        selectionLayer.moveSelectionAnchor(firstColumnIndex, Math.max(0, firstVisibleRow));
    }

    /**
     * Selects a block of whole columns, and scrolls the block's first column into view. The rows do not
     * scroll. It does nothing in a table without rows.
     *
     * @param firstColumnIndex The index of the block's first column.
     * @param columnCount The number of columns in the block.
     * @since 1.1.0
     */
    public void selectAndShowColumns(final int firstColumnIndex, final int columnCount)
    {
        selectColumns(firstColumnIndex, columnCount);
        natTable.doCommand(new ShowColumnInViewportCommand(firstColumnIndex));
    }

    /**
     * Selects a block of whole rows without scrolling, and puts the selection anchor in the block's first
     * row at the first visible column, so that the next move with the keyboard starts from what the user
     * sees. It does nothing in a table without rows or columns.
     *
     * @param firstRowIndex The index of the block's first row.
     * @param rowCount The number of rows in the block.
     */
    void selectRows(final int firstRowIndex, final int rowCount)
    {
        final int columnCount = bodyDataProvider.getColumnCount();
        if (columnCount == 0 || bodyDataProvider.getRowCount() == 0)
        {
            return;
        }
        // The row header is the grid's column 0.
        final int firstVisibleColumn = LayerUtil.convertColumnPosition(natTable, 1, selectionLayer);
        selectionLayer.doCommand(new SelectRegionCommand(selectionLayer, 0, firstRowIndex, columnCount,
                rowCount, false, false));
        selectionLayer.moveSelectionAnchor(Math.max(0, firstVisibleColumn), firstRowIndex);
    }

    /**
     * Selects a block of whole rows, and scrolls the block's first row into view. The columns do not
     * scroll. It does nothing in a table without rows or columns.
     *
     * @param firstRowIndex The index of the block's first row.
     * @param rowCount The number of rows in the block.
     * @since 1.1.0
     */
    public void selectAndShowRows(final int firstRowIndex, final int rowCount)
    {
        selectRows(firstRowIndex, rowCount);
        natTable.doCommand(new ShowRowInViewportCommand(firstRowIndex));
    }

    /**
     * Returns the index of the row at a position of the grid's body or row header.
     *
     * @param y The y coordinate, relative to the grid.
     * @return The index of the row, or -1 when there is no row.
     */
    int rowIndexAt(final int y)
    {
        return LayerUtil.convertRowPosition(natTable, natTable.getRowPositionByY(y), selectionLayer);
    }

    private static int clamp(final int index, final int count)
    {
        return Math.max(0, Math.min(index, count - 1));
    }

    /**
     * Refreshes the grid for a new snapshot of its table.
     *
     * @param newTable The table's current state.
     */
    public void tableChanged(final DatasetTable newTable)
    {
        columnWidths.remember(currentTable, bodyDataLayer);
        if (currentTable != null && sameStructure(currentTable, newTable))
        {
            if (isEditedRowChanged(currentTable, newTable))
            {
                cancelEdits();
            }
            currentTable = newTable;
            natTable.refresh(false);
            return;
        }

        cancelEdits();

        // Copy the anchor: the refresh clears the selection, which resets the layer's anchor object.
        final PositionCoordinate oldAnchor = new PositionCoordinate(selectionLayer.getSelectionAnchor());
        final int newAnchorColumn = newColumnIndexOf(oldAnchor.columnPosition, newTable);
        currentTable = newTable;
        natTable.refresh(true);
        columnWidths.applyTo(newTable, bodyDataLayer, natTable);
        reselect(newAnchorColumn, oldAnchor.rowPosition, newTable);
    }

    /**
     * Returns whether a change from outside the grid gave the row of an open cell editor or an open edit
     * dialog other values. Both tables have the same number of rows and the same columns.
     */
    private boolean isEditedRowChanged(final DatasetTable oldTable, final DatasetTable newTable)
    {
        final ICellEditor editor =
                dialogEditor.isDialogOpen() ? dialogEditor : natTable.getActiveCellEditor();
        if (editor == null || bodyDataProvider.isWritingValue())
        {
            return false;
        }
        final int rowIndex = editor.getRowIndex();
        final List<String> oldValues = oldTable.getRows().get(rowIndex).getValues();
        final List<String> newValues = newTable.getRows().get(rowIndex).getValues();
        return !oldValues.equals(newValues);
    }

    /**
     * Cancels an open cell editor and an open edit dialog, because each commits to the position of the cell
     * it was opened for, which may hold another cell after the table changed. When the value of the editor
     * changed the table itself, the grid made the edit, so there is nothing to tell the user.
     */
    private void cancelEdits()
    {
        final boolean editing = natTable.getActiveCellEditor() != null || dialogEditor.isDialogOpen();
        if (editing)
        {
            cancelActiveCellEditor();
            dialogEditor.cancelDialog();
            if (!bodyDataProvider.isWritingValue())
            {
                final DatasetGridContext context = bodyDataProvider.getContext();
                context.setStatusMessage(Messages.DatasetGrid_editCancelledTableChanged);
            }
        }
    }

    /**
     * Returns the index that a column of the current table has in the new table, whose columns can be in
     * another order: a value in a row can move its column to the left, for example. A column that is gone,
     * such as one that the user renamed, keeps its index.
     */
    private int newColumnIndexOf(final int columnIndex, final DatasetTable newTable)
    {
        if (currentTable == null || columnIndex < 0 || columnIndex >= currentTable.getColumns().size())
        {
            return columnIndex;
        }
        final String columnKey = currentTable.getColumns().get(columnIndex).key();
        final List<String> newColumnKeys =
                newTable.getColumns().stream().map(DatasetColumn::key).toList();
        final int newColumnIndex = newColumnKeys.indexOf(columnKey);
        return newColumnIndex < 0 ? columnIndex : newColumnIndex;
    }

    private void reselect(final int anchorColumnIndex, final int anchorRowIndex, final DatasetTable newTable)
    {
        final int rowCount = newTable.getRows().size();
        final int columnCount = newTable.getColumns().size();
        if (rowCount == 0 || columnCount == 0 || anchorColumnIndex < 0 || anchorRowIndex < 0)
        {
            return;
        }
        final int column = Math.min(anchorColumnIndex, columnCount - 1);
        final int row = Math.min(anchorRowIndex, rowCount - 1);
        selectionLayer.setSelectedCell(column, row);
        selectionLayer.moveSelectionAnchor(column, row);
    }

    private static boolean sameStructure(final DatasetTable oldTable, final DatasetTable newTable)
    {
        if (oldTable.getRows().size() != newTable.getRows().size())
        {
            return false;
        }
        final List<DatasetColumn> oldColumns = oldTable.getColumns();
        final List<DatasetColumn> newColumns = newTable.getColumns();
        if (oldColumns.size() != newColumns.size())
        {
            return false;
        }
        for (int index = 0; index < oldColumns.size(); index++)
        {
            if (!oldColumns.get(index).key().equals(newColumns.get(index).key()))
            {
                return false;
            }
        }
        return true;
    }
}
