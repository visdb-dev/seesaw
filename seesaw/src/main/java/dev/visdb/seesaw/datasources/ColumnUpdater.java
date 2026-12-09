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

import java.sql.SQLException;

import javax.sql.RowSet;

import dev.visdb.seesaw.datasources.RowSetOps.DbUpdate;
import dev.visdb.seesaw.utils.SsComponent;

/**
 * Writes a value to a component's column in the current row of its RowSet.
 * See {@link SsComponent#setColumnUpdater(ColumnUpdater)}.
 */
@FunctionalInterface
public interface ColumnUpdater {
  /**
   * Update the column.
   * @param rowSet the component's RowSet
   * @param columnIndex the column's index
   * @param comp the component; rarely needed, provided for special cases
   * @param value the value to write
   * @return the item actually written to the database, after possible
   *         conversions; see {@link RowSetOps#UPDATE_NULL}
   * @throws SQLException
   */
  DbUpdate update(RowSet rowSet, int columnIndex, SsComponent comp, Object value)
      throws SQLException;
}
// vi: sw=2 ts=8
