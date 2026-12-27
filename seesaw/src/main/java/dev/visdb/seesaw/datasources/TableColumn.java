/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.datasources;

/**
 * The table and column in the database that a result set's column comes
 * from; see {@link DbSupport#tableColumn DbSupport.tableColumn}.
 * The names are as the driver reports them, which is as the database
 * stores them. A catalog or schema that the driver doesn't report is null,
 * never empty.
 *
 * @param catalog the table's catalog; null if not reported
 * @param schema the table's schema; null if not reported
 * @param table the table's name
 * @param column the column's name in the table, not its label in the query
 */
public record TableColumn(String catalog, String schema, String table, String column) {}
// vi: sw=2 ts=8
