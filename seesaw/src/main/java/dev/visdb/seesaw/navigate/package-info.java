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
 * The row model that components bind to, the operations on it, and the events it
 * sends.
 * <p>
 * {@link dev.visdb.seesaw.navigate.RowsModel} is the centre of the library.
 * There is typically one per {@link javax.sql.RowSet} and
 * one per {@link javax.swing.JFrame}. It knows the current row, holds the bound
 * components, performs navigation, insert, delete, commit and refresh, keeps the
 * undo and redo history for the current row, and reports what happened through
 * events. A {@code RowsModel}'s {@code RowSet} may be changed,
 * {@link dev.visdb.seesaw.navigate.RowsModel#setRowSet(javax.sql.RowSet)
 * setRowSet(rowSet, dbOps)},
 * if the new {@code RowSet} has column's with the same names and types;
 * this updates the components bound to it.
 *
 * <h2>For application programmers</h2>
 * <ul>
 * <li>{@code RowsModel}: create one with {@code RowsModel.create(rowSet)} or
 *     {@code create(rowSet, dbOps)}, then bind components to it.
 * <li>{@code RowsAction}: the operations (first, previous, next, last, go to row,
 *     add, delete, commit, revert, refresh). {@code RowsModel.getAction} supplies a
 *     Swing {@code Action} for an operation, which can be put on buttons, menus and
 *     key bindings. {@link dev.visdb.seesaw.SsDataNavigator} is a ready-made panel
 *     of them.
 * <li>{@code RowNumberSpinner}: a spinner showing and setting the current row number.
 * <li>{@code RowSetState}: state of the RowSet as a whole.
 * </ul>
 *
 * <h2>Events</h2>
 * Events are published on an event bus; a subscriber receives the event types it
 * declares.
 * <ul>
 * <li>{@code RowsEvent}: something happened to the RowSet (cursor moved, row
 *     changed, RowSet changed). Several RowSet events may be combined into one.
 * <li>{@code RowsModelNewRowSetEvent}: the model now has a different RowSet.
 * <li>{@code ColumnChangeStartEvent}, {@code ColumnChangeDoneEvent}: bracket one
 *     change to a bound column, from the update of the RowSet until the undo
 *     history is stable.
 * <li>{@code ColumnUndoRedoEvent}: a column value changed because of undo or redo.
 * <li>{@code DbOpsChangeEvent}: one of the allow flags of
 *     {@link dev.visdb.seesaw.datasources.DbOps} changed.
 * <li>{@code FocusChangeEvent}: focus moved between bound components.
 * <li>{@code ValidationEvent}: a component's validation result changed, see
 *     {@link dev.visdb.seesaw.utils.SsComponent#allValidate()}.
 * </ul>
 * (TODO: State here which thread events are delivered on, and how to subscribe.)
 *
 * <h2>Internal</h2>
 * {@code UndoRedo}, {@code RowsModelEventHandling}, {@code EventObjectBacktrace} and
 * {@code Utils} are used by the library and are not intended for applications.
 */
package dev.visdb.seesaw.navigate;
