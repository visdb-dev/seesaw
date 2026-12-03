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
import java.sql.JDBCType;
import java.sql.SQLFeatureNotSupportedException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.TimeZone;

import javax.sql.RowSet;
import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.RowSetProvider;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.formatting.SsDateField;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Date/time values are java.time: read with all of the database's value,
 * through the JDK's row sets, which don't support getObject(int, Class).
 */
public class JavaTimeValuesTest {
  private static TimeZone save;

  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
    save = TimeZone.getDefault();
    TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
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

  // A java.sql value loses all of these: the fraction after milliseconds,
  // a time in the DST gap (Los Angeles), a date before 1582.
  private static final String SQL = """
      CREATE TABLE tbl
      (
          tbl_pk INTEGER PRIMARY KEY,
          c_d DATE,
          c_t TIME(6),
          c_ts TIMESTAMP(6)
      );
      INSERT INTO tbl VALUES (1, DATE '1500-03-01', TIME '10:15:30.123456',
                              TIMESTAMP '2026-03-08 02:30:00.123456');
      """;
  private static final LocalDate D = LocalDate.of(1500, 3, 1);
  private static final LocalTime T = LocalTime.of(10, 15, 30, 123_456_000);
  private static final LocalDateTime TS = LocalDateTime.of(2026, 3, 8, 2, 30, 0, 123_456_000);

  @Test
  void testJdbcRowSetRead() throws Exception {
    RowSet rs = H2.getRowSetCleanDB(SQL);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    rs.execute();
    assertTrue(rs.next());
    assertThrows(SQLFeatureNotSupportedException.class, () -> rs.getObject(2, LocalDate.class));
    assertNotNull(RowSetOps.driverResultSet(rs));
    assertEquals(D, RowSetOps.readColumn(rs, 2));
    assertEquals(T, RowSetOps.readColumn(rs, 3));
    assertEquals(TS, RowSetOps.readColumn(rs, 4));
    assertEquals(1, RowSetOps.readColumn(rs, 1));
    rs.close();
  }

  /**
   * No driver ResultSet; the text is parsed. But a CachedRowSet holds the
   * java.sql values it read when populated, so their losses have happened.
   */
  @Test
  void testCachedRowSetRead() throws Exception {
    H2.getRowSetCleanDB(SQL).close();
    CachedRowSet crs = RowSetProvider.newFactory().createCachedRowSet();
    crs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    crs.execute(H2.getCon());
    assertTrue(crs.next());
    assertNull(RowSetOps.driverResultSet(crs));
    // The values depend on H2's session time zone, shared by the tests.
    assertInstanceOf(LocalDate.class, RowSetOps.readColumn(crs, 2));
    assertInstanceOf(LocalTime.class, RowSetOps.readColumn(crs, 3));
    assertInstanceOf(LocalDateTime.class, RowSetOps.readColumn(crs, 4));
  }

  @Test
  void testParseIsoDateTime() {
    assertEquals(TS, DbSupport.parseIsoDateTime("2026-03-08 02:30:00.123456", JDBCType.TIMESTAMP));
    assertEquals(TS, DbSupport.parseIsoDateTime("2026-03-08T02:30:00.123456", JDBCType.TIMESTAMP));
    assertEquals(T, DbSupport.parseIsoDateTime("10:15:30.123456", JDBCType.TIME));
    assertEquals(D, DbSupport.parseIsoDateTime("1500-03-01", JDBCType.DATE));
    assertNull(DbSupport.parseIsoDateTime("08-MAR-26", JDBCType.DATE));
    assertNull(DbSupport.parseIsoDateTime("1", JDBCType.INTEGER));
  }

  /** Field, undo/redo and SsTable values; the interim java.sql types. */
  @Test
  void testComponentValues() throws Exception {
    RowSet[] rs = new RowSet[1];
    SsDateField[] f = new SsDateField[1];
    SsTable[] table = new SsTable[1];
    onEdt(() -> {
      rs[0] = H2.getRowSetCleanDB(SQL);
      rs[0].setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
      f[0] = new SsDateField();
      RowsModel rowsModel = RowsModel.create(rs[0]);
      rowsModel.bind(f[0], "c_d");
      table[0] = new SsTable(rowsModel);
    });
    onEdt(() -> {
      assertEquals(D, f[0].getValue());
      assertEquals(D, f[0].getColumnObject());
      assertEquals(LocalDate.class, table[0].getModel().getColumnClass(1));
      assertEquals(D, table[0].getModel().getValueAt(0, 1));
      assertEquals(T, table[0].getModel().getValueAt(0, 2));
      assertEquals(TS, table[0].getModel().getValueAt(0, 3));
    });
  }

  @Test
  @SuppressWarnings("removal")
  void testInterimJavaSqlTypes() throws Exception {
    try {
      ConvertType.interimSetJavaDateTimeType(JDBCType.DATE, java.sql.Date.class);
      ConvertType.interimSetJavaDateTimeType(JDBCType.TIME, java.sql.Time.class);
      ConvertType.interimSetJavaDateTimeType(JDBCType.TIMESTAMP, java.sql.Timestamp.class);
      RowSet rs = H2.getRowSetCleanDB(SQL);
      rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
      rs.execute();
      assertTrue(rs.next());
      // From the java.time value: the date and the DST gap time are kept.
      assertEquals(java.sql.Date.valueOf(D), RowSetOps.readColumn(rs, 2));
      Object t = RowSetOps.readColumn(rs, 3);
      assertInstanceOf(java.sql.Time.class, t);
      assertEquals(LocalTime.of(10, 15, 30, 123_000_000), DateTime.toJavaTime(t));
      assertInstanceOf(java.sql.Timestamp.class, RowSetOps.readColumn(rs, 4));
      rs.close();
      onEdt(() -> {
        SsDateField f = new SsDateField();
        f.setAllowNull(false);
        f.cleanField();
        assertEquals(java.sql.Date.valueOf(LocalDate.now()), f.getValue());
      });
    } finally {
      ConvertType.interimSetJavaDateTimeType(JDBCType.DATE, LocalDate.class);
      ConvertType.interimSetJavaDateTimeType(JDBCType.TIME, LocalTime.class);
      ConvertType.interimSetJavaDateTimeType(JDBCType.TIMESTAMP, LocalDateTime.class);
    }
  }
}
// vi: sw=2 ts=8
