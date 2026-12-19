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
package dev.visdb.seesaw.demo;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.utils.Globals;

/** Loads the demo database for tests, without the window. */
final class DemoTestSupport {
  private DemoTestSupport() {
  }

  /** The Globals options that main sets. */
  static void globals() {
    Globals.setOption(MainClass.LoadDemoImages.class, new MainClass.LoadDemoImages() {});
    Globals.setOption(MainClass.H2Trace.class, new MainClass.H2Trace());
  }

  static DemoOptions options(DbServer server, DemoDataset dataset, String props,
                             String schema, boolean allowBase) {
    return new DemoOptions(false, false, false, false, props, List.of(), dataset,
                           server, schema, allowBase);
  }

  /** Load a server, with its defaults, from a dataset. */
  static DemoDatabase load(DbServer server, DemoDataset dataset) {
    DemoDatabase db = new DemoDatabase(options(server, dataset, null, null, false));
    db.run();
    return db;
  }

  /** Load and read the tables. */
  static Map<String, List<String>> read(DbServer server, DemoDataset dataset, boolean seconds)
      throws SQLException {
    DemoDatabase db = load(server, dataset);
    try {
      return DemoTables.read(db.getConnection(), seconds);
    } finally {
      close(db.getConnection());
    }
  }

  static void close(Connection conn) {
    try {
      conn.close();
    } catch (SQLException ex) {
      // the test is over
    }
  }
}
// vi: sw=2 ts=8
