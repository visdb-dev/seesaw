/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2027 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.navigate;

import java.awt.EventQueue;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.BeforeAll;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.Util;

import static dev.visdb.seesaw.utils.SsUtils.isJunit;

/**
 * For tests of a form on H2: set up, run in the EDT, execute SQL.
 */
abstract class FormTest {
  /** The form's model; set by the test. */
  RowsModel rowsModel;

  /** @throws Exception */
  @BeforeAll
  public static void setUpClass() throws Exception {
    Util.seesawInit();
    isJunit(); // Make sure it's set; when using invokeLater, can be missed.
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  /** Run in the EDT, then let whatever that queued finish. */
  static void edt(EQ.DBRunnable r) throws Exception {
    Throwable[] thrown = new Throwable[1];
    EventQueue.invokeAndWait(() -> {
      try {
        r.run();
      } catch (Throwable ex) {
        thrown[0] = ex;
      }
    });
    if (thrown[0] != null)
      throw new AssertionError(thrown[0].getMessage(), thrown[0]);
    EventQueue.invokeAndWait(() -> {});
  }

  static void sql(String... statements) throws Exception {
    Connection con = H2.getCon();
    try (Statement st = con.createStatement()) {
      for (String s : statements)
        st.execute(s);
    }
  }

  static String query(String sql) throws Exception {
    try (Statement st = H2.getCon().createStatement(); ResultSet rs = st.executeQuery(sql)) {
      StringBuilder sb = new StringBuilder();
      while (rs.next()) {
        for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++)
          sb.append(i == 1 ? "" : ",").append(rs.getString(i));
        sb.append(';');
      }
      return sb.toString();
    }
  }

  void action(RowsAction act) throws Exception {
    edt(() -> rowsModel.getAction(act).actionPerformed(null));
  }
}
