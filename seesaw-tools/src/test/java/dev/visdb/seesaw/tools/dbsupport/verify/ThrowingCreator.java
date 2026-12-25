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
import java.sql.SQLException;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;

/**
 * Registered for H2 in the tests' META-INF/namedservices; throws for a
 * database named {@link #THROWS}, as a creator does for a server it can't
 * run on, and otherwise returns null, so the built-in creator is next.
 */
public class ThrowingCreator implements DbSupportCreator {
  static final String THROWS = "creatorthrows";
  /** Long: its end, the link, must not be cut off. */
  static final String MESSAGE = "This server is too old. " + "Upgrade it. ".repeat(30)
                                + "See https://example.com/readme";

  @Override
  public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
    try {
      if (dbMeta.getURL().contains(THROWS))
        throw new IllegalStateException(MESSAGE);
    } catch (SQLException ex) {
      throw new IllegalStateException(ex);
    }
    return null;
  }
}
// vi: sw=2 ts=8
