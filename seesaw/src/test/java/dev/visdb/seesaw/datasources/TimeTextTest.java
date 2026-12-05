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


package dev.visdb.seesaw.datasources;

import java.awt.EventQueue;
import java.time.LocalTime;

import javax.sql.RowSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CV-10: a TIME column's text keeps its fraction of a second; before, it
 * was dropped both read and written. Written, the whole fraction is kept;
 * read, the text shows milliseconds, since the values come through
 * undo/redo as java.sql.Time.
 */
public class TimeTextTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  private interface Body {
    void run() throws Exception;
  }

  private static void onEdt(Body body) throws Exception {
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        body.run();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
  }

  @Test
  void testTimeTextFraction() throws Exception {
    RowSet[] rs = new RowSet[1];
    SsTextField[] f = new SsTextField[1];
    onEdt(() -> {
      rs[0] = H2.getRowSetCleanDB("""
          CREATE TABLE tbl
          (
              tbl_pk INTEGER PRIMARY KEY,
              c_t TIME(6)
          );
          INSERT INTO tbl VALUES (1, TIME '10:15:30.123456');
          """);
      rs[0].setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
      f[0] = new SsTextField();
      RowsModel.create(rs[0]).bind(f[0], "c_t");
    });
    onEdt(() -> {
      // undo/redo holds a LocalTime, all of the fraction
      assertEquals("10:15:30.123456", f[0].getColumnText());
      assertTrue(f[0].setColumnText("11:22:33.456789"));
      rs[0].updateRow();
      assertEquals("11:22:33.456789", rs[0].getString("c_t"));
      assertEquals("11:22:33.456789", f[0].getColumnText());
      assertEquals(LocalTime.of(11, 22, 33, 456_789_000), f[0].getColumnObject());
    });
  }
}
// vi: sw=2 ts=8
