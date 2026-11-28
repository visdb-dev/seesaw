/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

/**
 * The table model and supporting interfaces for
 * {@link dev.visdb.seesaw.SsTable}.
 * <p>
 * {@code SsTableModel} presents a RowSet as a Swing {@code TableModel}, one table
 * row per RowSet row, with an extra row for inserting when that is allowed.
 * {@code SsTableKeyAdapter} adds cut, copy and paste between tables and
 * spreadsheets.
 *
 * <h2>Application callbacks</h2>
 * <ul>
 * <li>{@code SsCellEditing}: decide whether a cell may be edited and whether a new
 *     value is acceptable.
 * <li>{@code SsDataValue}: supply the primary key value for a new row.
 * <li>{@code SsDataGridHandler}: allow or veto deleting a row, and act before and
 *     after insert and delete. {@code SsDataGridAdapter} is an empty implementation
 *     to extend.
 * </ul>
 * These are set on the {@code SsTable}. The names containing "DataGrid" come from
 * the SwingSet class {@code SSDataGrid}, which {@code SsTable} replaces.
 */
package dev.visdb.seesaw.table;
