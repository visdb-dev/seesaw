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
import java.time.LocalDateTime;
import java.util.TimeZone;

import javax.sql.RowSet;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CV-11, DST gap: timestamp text for a local time that does not exist,
 * when the clocks go forward, is an error; Timestamp.valueOf silently
 * moved it, 02:30 to 03:30. Also, text that is not a date/time is an
 * error; before, null was written.
 */
public class DstGapTextTest {
  private static TimeZone save;

  @BeforeAll
  static void setUpClass() throws Exception {
    save = TimeZone.getDefault();
    TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  @AfterAll
  static void tearDownClass() {
    TimeZone.setDefault(save);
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
  void testDstGapText() throws Exception {
    RowSet[] rs = new RowSet[1];
    SsTextField[] f = new SsTextField[1];
    onEdt(() -> {
      rs[0] = H2.getRowSetCleanDB("""
          CREATE TABLE tbl
          (
              tbl_pk INTEGER PRIMARY KEY,
              c_ts TIMESTAMP
          );
          INSERT INTO tbl VALUES (1, TIMESTAMP '2026-01-01 10:00:00');
          """);
      rs[0].setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
      f[0] = new SsTextField();
      RowsModel.create(rs[0]).bind(f[0], "c_ts");
    });
    onEdt(() -> {
      assertFalse(DateTime.dateTimeColumnValidate("2026-03-08 02:30:00", f[0]));
      assertTrue(DateTime.dateTimeColumnValidate("2026-03-08 03:30:00", f[0]));
      assertNull(DateTime.getSQLDateTimeObject("2026-03-08 02:30:00", f[0]));
      assertNull(DateTime.getDateTimeValue("2026-03-08 02:30:00", f[0]));

      // RowSetOps directly; through the component, a dialog reports it
      assertThrows(SqlConversionException.class,
                   () -> RowSetOps.updateColumnText(f[0], "2026-03-08 02:30:00"));
      assertThrows(SqlConversionException.class,
                   () -> RowSetOps.updateColumnText(f[0], "not a date"));
      RowSetOps.updateColumnText(f[0], "2026-03-08 03:30:00");
      rs[0].updateRow();
      // A LocalDateTime is written and read without a time zone.
      assertEquals(LocalDateTime.of(2026, 3, 8, 3, 30),
                   RowSetOps.readColumn(rs[0], f[0].getColumnIndex()));
    });
  }
}
// vi: sw=2 ts=8
