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

import java.util.function.IntSupplier;

import org.eclipse.nebula.widgets.nattable.layer.ILayer;
import org.eclipse.nebula.widgets.nattable.painter.IOverlayPainter;
import org.eclipse.nebula.widgets.nattable.util.GUIHelper;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;

/**
 * Paints the line between two rows that marks where a drag of row numbers drops the rows. It looks like the
 * line that NatTable paints between two columns for a drag of a column header.
 *
 * @since 1.1.0
 */
final class RowDropIndicator implements IOverlayPainter
{
    /**
     * The position that stands for no line.
     */
    static final int NO_LINE = -1;

    private static final int LINE_HEIGHT = 2;

    private final IntSupplier linePosition;

    /**
     * Creates the painter.
     *
     * @param linePosition Returns the y coordinate of the line in the grid, or {@link #NO_LINE}.
     */
    RowDropIndicator(final IntSupplier linePosition)
    {
        this.linePosition = linePosition;
    }

    @Override
    public void paintOverlay(final GC gc, final ILayer layer)
    {
        final int y = linePosition.getAsInt();
        if (y == NO_LINE)
        {
            return;
        }
        final Color originalBackground = gc.getBackground();
        gc.setBackground(GUIHelper.COLOR_DARK_GRAY);
        gc.fillRectangle(0, y - LINE_HEIGHT / 2, layer.getWidth(), LINE_HEIGHT);
        gc.setBackground(originalBackground);
    }
}
