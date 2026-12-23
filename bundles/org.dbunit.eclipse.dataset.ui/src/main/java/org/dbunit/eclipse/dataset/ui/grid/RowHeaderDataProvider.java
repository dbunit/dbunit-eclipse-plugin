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

import org.eclipse.nebula.widgets.nattable.data.IDataProvider;

/**
 * Presents a table's row numbers as a single-column header data source. The numbers count from 0, as in the
 * messages of dbUnit and of this editor.
 *
 * @since 1.1.0
 */
final class RowHeaderDataProvider implements IDataProvider
{
    private final IDataProvider bodyDataProvider;

    RowHeaderDataProvider(final IDataProvider bodyDataProvider)
    {
        this.bodyDataProvider = bodyDataProvider;
    }

    @Override
    public int getColumnCount()
    {
        return 1;
    }

    @Override
    public int getRowCount()
    {
        return bodyDataProvider.getRowCount();
    }

    @Override
    public Object getDataValue(final int columnIndex, final int rowIndex)
    {
        return rowIndex;
    }

    @Override
    public void setDataValue(final int columnIndex, final int rowIndex, final Object newValue)
    {
        throw new UnsupportedOperationException("Row headers are not editable.");
    }
}
