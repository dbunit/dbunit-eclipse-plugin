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

import org.eclipse.nebula.widgets.nattable.config.AbstractUiBindingConfiguration;
import org.eclipse.nebula.widgets.nattable.ui.binding.UiBindingRegistry;
import org.eclipse.nebula.widgets.nattable.ui.matcher.MouseEventMatcher;
import org.eclipse.nebula.widgets.nattable.viewport.action.ViewportSelectRowAction;
import org.eclipse.swt.SWT;

/**
 * Moves rows when the user drags a row number with the left button and no modifier key; see
 * {@link RowMoveDragMode}. A drag of the border between two row numbers still resizes the row, because
 * NatTable registers that drag to come first.
 *
 * @since 1.1.0
 */
final class RowMoveBindings extends AbstractUiBindingConfiguration
{
    private final DatasetGrid grid;

    RowMoveBindings(final DatasetGrid grid)
    {
        this.grid = grid;
    }

    @Override
    public void configureUiBindings(final UiBindingRegistry uiBindingRegistry)
    {
        final MouseEventMatcher plainPress = MouseEventMatcher.rowHeaderLeftClick(SWT.NONE);
        // Comes first, so that it replaces NatTable's selection of the pressed row.
        uiBindingRegistry.registerFirstMouseDownBinding(plainPress, new RowHeaderPressAction(grid));
        // The release of a press on a selected block that did not become a drag selects the row alone.
        uiBindingRegistry.registerSingleClickBinding(plainPress, new ViewportSelectRowAction(false, false));
        uiBindingRegistry.registerMouseDragMode(plainPress, new RowMoveDragMode(grid));
    }
}
