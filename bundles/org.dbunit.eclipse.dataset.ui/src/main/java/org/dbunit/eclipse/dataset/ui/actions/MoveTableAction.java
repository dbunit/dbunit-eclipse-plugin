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

import java.util.List;

import org.dbunit.eclipse.dataset.core.model.DatasetTable;
import org.dbunit.eclipse.dataset.ui.grid.DatasetGridContext;
import org.dbunit.eclipse.dataset.ui.grid.GridSelection;

/**
 * Moves the active table by one place among the tables that have an element in the file, which changes the
 * order in which dbUnit reads the tables. The table's tab stays selected.
 *
 * @since 1.1.0
 */
abstract class MoveTableAction extends GridAction
{
    /**
     * The change of place that moves a table's tab to the left.
     */
    static final int LEFT = -1;

    /**
     * The change of place that moves a table's tab to the right.
     */
    static final int RIGHT = 1;

    private final DatasetGridContext context;

    private final int delta;

    /**
     * Creates the action.
     *
     * @param commandId The command id of the action.
     * @param context What this action needs from the page that hosts the grid.
     * @param delta The number of places that the table moves, {@link #LEFT} or {@link #RIGHT}.
     */
    MoveTableAction(final String commandId, final DatasetGridContext context, final int delta)
    {
        super(commandId, context);
        this.context = context;
        this.delta = delta;
    }

    @Override
    protected final boolean isEnabledFor(final GridSelection selection)
    {
        if (selection.tableKey() == null)
        {
            return false;
        }
        final List<String> tableKeys = movableTableKeys();
        final int index = tableKeys.indexOf(selection.tableKey());
        final int newIndex = index + delta;
        return index >= 0 && newIndex >= 0 && newIndex < tableKeys.size();
    }

    @Override
    protected final void runOnGrid(final DatasetGridContext gridContext)
    {
        final GridSelection selection = gridContext.getSelection();
        // The text may have changed since the action was enabled.
        if (isEnabledFor(selection))
        {
            final String tableKey = selection.tableKey();
            final String beforeTableKey = tableKeyAfterTheNewPlaceOf(tableKey);
            gridContext.executeEdit(
                    () -> gridContext.getDatasetDocument().moveTable(tableKey, beforeTableKey));
        }
    }

    /**
     * Returns the key of the table that comes directly after a table once it has moved, or null when none
     * does. The way right leads past the next table, so the one after that follows.
     */
    private String tableKeyAfterTheNewPlaceOf(final String tableKey)
    {
        final List<String> tableKeys = movableTableKeys();
        final int index = tableKeys.indexOf(tableKey);
        final int followingIndex = delta == LEFT ? index + LEFT : index + RIGHT + 1;
        return followingIndex < tableKeys.size() ? tableKeys.get(followingIndex) : null;
    }

    private List<String> movableTableKeys()
    {
        return context.getDatasetDocument().getModel().getTablesWithElements().stream()
                .map(DatasetTable::getKey).toList();
    }
}
