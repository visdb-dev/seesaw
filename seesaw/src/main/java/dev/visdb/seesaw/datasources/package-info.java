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
 * Database access: the application's hooks into row operations, what the library
 * needs to know about a database product, and conversion between JDBC types and
 * Java values.
 *
 * <h2>For application programmers</h2>
 * <ul>
 * <li>{@code DbOps}: callbacks the library makes around insert, delete, update,
 *     navigation, refresh and cancel, and flags that allow or forbid insert, delete
 *     and update. Pass one to
 *     {@code RowsModel.create(rowSet, dbOps)}. Extend
 *     {@link dev.visdb.seesaw.datasources.products.DbOpsBase} for the usual case.
 * <li>{@code DbSupport}: database product specifics, such as the shared
 *     connection, how to build a row-number query, and how to find the element type
 *     of an array column. Set once for the application; see
 *     {@link dev.visdb.seesaw.datasources.products}.
 * <li>{@code SqlException} and its subclasses: the library's own exceptions for
 *     conversion failures, null where it is not allowed, and unhandled types.
 * </ul>
 *
 * <h2>For component authors</h2>
 * <ul>
 * <li>{@code RSC}: a RowSet together with one column, with the read and update
 *     behaviour for that column. A bound component works through an {@code RSC}.
 * <li>{@code RowSetOps}: reads and updates a column as text or as an object,
 *     according to the column's JDBC type.
 * <li>{@code ConvertType}, {@code JdbcDataTypeConversionTables}: conversion between
 *     JDBC types and Java classes, following Appendix B of the JDBC specification,
 *     with allowances for differences between drivers.
 * <li>{@code DateTime}: parsing and formatting of SQL date, time and timestamp
 *     values.
 * </ul>
 *
 * <h2>Limitations</h2>
 * The library assumes one database product per application: {@code DbSupport} and
 * {@code DbMetaDataCache} are global.
 */
package dev.visdb.seesaw.datasources;
