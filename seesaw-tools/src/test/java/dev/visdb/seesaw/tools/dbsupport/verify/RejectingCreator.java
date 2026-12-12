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
package dev.visdb.seesaw.tools.dbsupport.verify;

import java.sql.Connection;
import java.sql.DatabaseMetaData;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;

/** For {@code --creator}: never accepts the database. */
public class RejectingCreator implements DbSupportCreator {
  @Override
  public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
    return null;
  }
}
// vi: sw=2 ts=8
