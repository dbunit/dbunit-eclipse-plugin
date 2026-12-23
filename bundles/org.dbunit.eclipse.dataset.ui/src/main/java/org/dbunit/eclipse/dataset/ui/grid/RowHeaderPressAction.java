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

import org.eclipse.nebula.widgets.nattable.NatTable;
import org.eclipse.nebula.widgets.nattable.ui.action.IMouseAction;
import org.eclipse.nebula.widgets.nattable.viewport.action.ViewportSelectRowAction;
import org.eclipse.swt.events.MouseEvent;

/**
 * Selects the row whose number the user presses, as NatTable does, unless the row belongs to a selected
 * block of rows that a drag can move. The block then stays selected, because the press can start a drag of
 * it.
 *
 * @since 1.1.0
 */
final class RowHeaderPressAction implements IMouseAction
{
    private final DatasetGrid grid;

    private final IMouseAction selectRow = new ViewportSelectRowAction(false, false);

    RowHeaderPressAction(final DatasetGrid grid)
    {
        this.grid = grid;
    }

    @Override
    public void run(final NatTable natTable, final MouseEvent event)
    {
        final GridSelection selection = grid.getSelection();
        if (!selection.isMovableRowBlockIncluding(grid.rowIndexAt(event.y)))
        {
            selectRow.run(natTable, event);
        }
    }
}
