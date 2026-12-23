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
package org.dbunit.eclipse.dataset.core.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An immutable snapshot of a dataset: its tables and the problems found while building it.
 *
 * @since 1.0.0
 */
public final class DatasetModel
{
    /**
     * An empty, non-editable model, used before the first parse.
     */
    public static final DatasetModel EMPTY = new DatasetModel(List.of(), List.of(), false);

    private final List<DatasetTable> tables;

    private final List<DatasetProblem> problems;

    private final Map<String, List<DatasetProblem>> problemsByTable;

    private final Map<String, Map<String, ProblemSeverity>> worstSeverityByTableAndColumn;

    private final boolean editable;

    private final boolean blank;

    /**
     * Creates the model of a source that has content.
     *
     * @param tables The tables of the dataset, copied defensively.
     * @param problems The problems found while building the model, copied defensively.
     * @param editable False when the source has errors that block editing.
     */
    public DatasetModel(final List<DatasetTable> tables, final List<DatasetProblem> problems,
            final boolean editable)
    {
        this(tables, problems, editable, false);
    }

    /**
     * Creates a dataset model.
     *
     * @param tables The tables of the dataset, copied defensively.
     * @param problems The problems found while building the model, copied defensively.
     * @param editable False when the source has errors that block editing.
     * @param blank True when the source is empty or only whitespace, so that it has no content to build a
     *              model from, which is no error.
     */
    public DatasetModel(final List<DatasetTable> tables, final List<DatasetProblem> problems,
            final boolean editable, final boolean blank)
    {
        this.tables = List.copyOf(tables);
        this.problems = List.copyOf(problems);
        this.problemsByTable = groupByTable(this.problems);
        this.worstSeverityByTableAndColumn = worstSeverityByTableAndColumn(this.problems);
        this.editable = editable;
        this.blank = blank;
    }

    private static Map<String, List<DatasetProblem>> groupByTable(final List<DatasetProblem> problems)
    {
        final Map<String, List<DatasetProblem>> grouped = new HashMap<>();
        for (final DatasetProblem problem : problems)
        {
            grouped.computeIfAbsent(problem.tableKey(), unused -> new ArrayList<>()).add(problem);
        }
        grouped.replaceAll((tableKey, tableProblems) -> List.copyOf(tableProblems));
        return grouped;
    }

    private static Map<String, Map<String, ProblemSeverity>> worstSeverityByTableAndColumn(
            final List<DatasetProblem> problems)
    {
        final Map<String, Map<String, ProblemSeverity>> worst = new HashMap<>();
        for (final DatasetProblem problem : problems)
        {
            if (problem.tableKey() != null && problem.columnName() != null)
            {
                worst.computeIfAbsent(problem.tableKey(), unused -> new HashMap<>())
                        .merge(problem.columnName(), problem.severity(), DatasetModel::worseOf);
            }
        }
        return worst;
    }

    private static ProblemSeverity worseOf(final ProblemSeverity first, final ProblemSeverity second)
    {
        return first.compareTo(second) <= 0 ? first : second;
    }

    /**
     * Returns the tables of the dataset.
     *
     * @return An unmodifiable list of tables, in model order.
     */
    public List<DatasetTable> getTables()
    {
        return tables;
    }

    /**
     * Returns the tables that have an element in the source, in model order: every table but those that the
     * DTD declares and the source has no element for, which always come after them.
     *
     * @return An unmodifiable list of the tables that are not only declared.
     * @since 1.1.0
     */
    public List<DatasetTable> getTablesWithElements()
    {
        final List<DatasetTable> tablesWithElements = new ArrayList<>();
        for (final DatasetTable table : tables)
        {
            if (!table.isDeclaredOnly())
            {
                tablesWithElements.add(table);
            }
        }
        return List.copyOf(tablesWithElements);
    }

    /**
     * Finds a table by its key.
     *
     * @param tableKey The key to look up, as returned by {@link DatasetTable#getKey()}.
     * @return The matching table, or an empty {@link Optional} when no table has that key.
     */
    public Optional<DatasetTable> findTable(final String tableKey)
    {
        for (final DatasetTable table : tables)
        {
            final String key = table.getKey();
            if (key.equals(tableKey))
            {
                return Optional.of(table);
            }
        }
        return Optional.empty();
    }

    /**
     * Returns every problem found while building the model.
     *
     * @return An unmodifiable list of problems.
     */
    public List<DatasetProblem> getProblems()
    {
        return problems;
    }

    /**
     * Returns the problems that belong to one table. The model groups them once, so asking is cheap enough
     * for the grid to do on every paint.
     *
     * @param tableKey The table key to filter by, or null for the problems that belong to no table.
     * @return An unmodifiable list of the problems whose table key equals the given key, in the order in
     *         which they were found.
     */
    public List<DatasetProblem> getProblems(final String tableKey)
    {
        return problemsByTable.getOrDefault(tableKey, List.of());
    }

    /**
     * Returns the worst severity among the problems that belong to one column of one table. The model
     * works it out once for all of its columns, so asking is cheap enough for the grid to do on every paint.
     *
     * @param tableKey The key of the table.
     * @param columnName The name of the column, as the problems spell it, or null.
     * @return The worst severity, an error being worse than a warning and a warning worse than a note, or
     *         an empty {@link Optional} when no problem belongs to that column.
     */
    public Optional<ProblemSeverity> getWorstSeverity(final String tableKey, final String columnName)
    {
        final Map<String, ProblemSeverity> byColumn = worstSeverityByTableAndColumn.get(tableKey);
        if (byColumn == null)
        {
            return Optional.empty();
        }
        return Optional.ofNullable(byColumn.get(columnName));
    }

    /**
     * Returns whether the source can be edited.
     *
     * @return False when the source has errors that block editing ({@link ProblemCode#blocksEditing()}).
     */
    public boolean isEditable()
    {
        return editable;
    }

    /**
     * Returns whether the source is blank: empty or only XML white space. A blank source has no content to
     * build a model from, which is no problem to list; it needs an empty dataset to be created in it.
     *
     * @return True when the source has no content.
     */
    public boolean isBlank()
    {
        return blank;
    }
}
