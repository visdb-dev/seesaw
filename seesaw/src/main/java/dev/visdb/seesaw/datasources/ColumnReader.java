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

import dev.visdb.seesaw.utils.SsComponent;

/**
 * Reads a component's column from the current row of its RowSet.
 * See {@link SsComponent#setColumnReader(ColumnReader)}.
 */
@FunctionalInterface
public interface ColumnReader {
  /**
   * Read the column.
   * @param rowSet the component's RowSet
   * @param columnIndex the column's index
   * @param comp the component; rarely needed, provided for special cases
   * @return the value read from the database
   * @throws SQLException
   */
  Object read(RowSet rowSet, int columnIndex, SsComponent comp) throws SQLException;
}
// vi: sw=2 ts=8
