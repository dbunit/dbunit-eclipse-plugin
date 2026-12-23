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
import org.eclipse.swt.SWT;

/**
 * Moves columns when the user drags a column header with the left button and no modifier key; see
 * {@link ColumnMoveDragMode}. A drag of a header's border still resizes the column, because NatTable
 * registers that drag to come first.
 *
 * @since 1.1.0
 */
final class ColumnMoveBindings extends AbstractUiBindingConfiguration
{
    private final ColumnMoveDragMode dragMode;

    ColumnMoveBindings(final ColumnMoveDragMode dragMode)
    {
        super();
        this.dragMode = dragMode;
    }

    @Override
    public void configureUiBindings(final UiBindingRegistry uiBindingRegistry)
    {
        uiBindingRegistry.registerMouseDragMode(MouseEventMatcher.columnHeaderLeftClick(SWT.NONE), dragMode);
    }
}
