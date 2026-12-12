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

import java.awt.EventQueue;
import java.lang.reflect.Proxy;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.RowSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.Globals;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ColumnInfo, the DbSupport column methods and the RowSetOps cache;
 * supportsJavaTime and emptyStringIsNull.
 */
public class ColumnInfoTest {
  /** x */
  public ColumnInfoTest() {}

  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  @AfterEach
  void restoreDbSupport() throws Exception {
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  /** Metadata for one column. */
  static ResultSetMetaData md(JDBCType type, int precision, int scale) {
    return md(type, precision, scale, null);
  }

  /** Metadata for one column; typeName null means getColumnTypeName throws. */
  static ResultSetMetaData md(JDBCType type, int precision, int scale, String typeName) {
    return (ResultSetMetaData) Proxy.newProxyInstance(
        ColumnInfoTest.class.getClassLoader(), new Class<?>[] {ResultSetMetaData.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getColumnType" -> type.getVendorTypeNumber();
          case "getPrecision" -> precision;
          case "getScale" -> scale;
          case "getColumnCount" -> 1;
          case "getColumnTypeName" -> {
            if (typeName == null)
              throw new SQLException("no type name");
            yield typeName;
          }
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  static ColumnInfo info(JDBCType type, int precision, int scale) throws SQLException {
    return ColumnInfo.fromMetaData(md(type, precision, scale), 1, type, Optional.empty(),
                                   Optional.empty());
  }

  static final Optional<Integer> NONE = Optional.empty();

  @Test
  void testFromMetaData() throws SQLException {
    ColumnInfo ci = info(JDBCType.DECIMAL, 10, 2);
    assertEquals(Optional.of(8), ci.integerDigits());
    assertEquals(Optional.of(2), ci.fractionDigits());
    // Unconstrained NUMERIC: no limits.
    ci = info(JDBCType.NUMERIC, 0, 0);
    assertEquals(NONE, ci.integerDigits());
    assertEquals(NONE, ci.fractionDigits());
    ci = info(JDBCType.NUMERIC, 131089, 0);
    assertEquals(NONE, ci.integerDigits());
    assertEquals(NONE, ci.fractionDigits());
    // Negative scale, Oracle NUMBER(5,-2).
    ci = info(JDBCType.NUMERIC, 5, -2);
    assertEquals(Optional.of(7), ci.integerDigits());
    assertEquals(Optional.of(0), ci.fractionDigits());
    // Fraction of second.
    ci = info(JDBCType.TIMESTAMP, 26, 6);
    assertEquals(NONE, ci.integerDigits());
    assertEquals(Optional.of(6), ci.fractionDigits());
    assertEquals(Optional.of(0), info(JDBCType.TIME, 8, 0).fractionDigits());
    assertEquals(NONE, info(JDBCType.TIME, 8, 12).fractionDigits());
    // No limits for others.
    ci = info(JDBCType.DOUBLE, 17, 17);
    assertEquals(NONE, ci.integerDigits());
    assertEquals(NONE, ci.fractionDigits());
    assertEquals(NONE, info(JDBCType.INTEGER, 10, 0).integerDigits());
    assertEquals(NONE, info(JDBCType.DECIMAL, 10, 2).significantDigits());
  }

  /** DECFLOAT, reported as NUMERIC: significant digits, no other limits. */
  @Test
  void testDecfloat() throws SQLException {
    ColumnInfo ci = ColumnInfo.fromMetaData(md(JDBCType.NUMERIC, 10, 0, "DECFLOAT"), 1,
                                            JDBCType.NUMERIC, Optional.empty(),
                                            Optional.empty());
    assertEquals(NONE, ci.integerDigits());
    assertEquals(NONE, ci.fractionDigits());
    assertEquals(Optional.of(10), ci.significantDigits());
    // Plain DECFLOAT, H2 reports precision 100000: no limit.
    ci = ColumnInfo.fromMetaData(md(JDBCType.NUMERIC, 100000, 0, "decfloat"), 1,
                                 JDBCType.NUMERIC, Optional.empty(), Optional.empty());
    assertEquals(NONE, ci.significantDigits());
    assertEquals(NONE, ci.integerDigits());
    // A type name that can't be read: digits from precision and scale, as before.
    ci = info(JDBCType.NUMERIC, 10, 0);
    assertEquals(Optional.of(10), ci.integerDigits());
    assertEquals(NONE, ci.significantDigits());
    ci = ColumnInfo.fromMetaData(md(JDBCType.NUMERIC, 10, 2, "NUMERIC"), 1,
                                 JDBCType.NUMERIC, Optional.empty(), Optional.empty());
    assertEquals(Optional.of(8), ci.integerDigits());
  }

  /** H2's DECFLOAT columns, through the real metadata. */
  @Test
  void testDecfloatH2() throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tdf (pk INTEGER PRIMARY KEY, d10 DECFLOAT(10), d DECFLOAT,
                          n DECIMAL(10,2));
        INSERT INTO tdf VALUES (1, 2.25, 2.25, 2.25);
        """);
    rs.setCommand("SELECT * FROM tdf");
    rs.execute();
    ColumnInfo ci = RowSetOps.columnInfo(rs, 2).orElseThrow();
    assertEquals(NONE, ci.integerDigits());
    assertEquals(NONE, ci.fractionDigits());
    assertEquals(Optional.of(10), ci.significantDigits());
    ci = RowSetOps.columnInfo(rs, 3).orElseThrow();
    assertEquals(NONE, ci.significantDigits());
    assertEquals(NONE, ci.integerDigits());
    ci = RowSetOps.columnInfo(rs, 4).orElseThrow();
    assertEquals(Optional.of(8), ci.integerDigits());
    assertEquals(Optional.of(2), ci.fractionDigits());
    assertEquals(NONE, ci.significantDigits());
  }

  @Test
  void testDefaults() throws SQLException {
    DbSupport sup = new DbSupportBase(null);
    assertTrue(sup.supportsJavaTime());
    assertFalse(sup.emptyStringIsNull());
    assertEquals(Optional.empty(), sup.fractionRounding(JDBCType.DECIMAL));
    ColumnInfo ci = sup.columnInfo(md(JDBCType.DECIMAL, 5, 1), 1);
    assertEquals(new ColumnInfo(JDBCType.DECIMAL, Optional.of(4), Optional.of(1),
                                Optional.empty(), Optional.empty(), Optional.empty()), ci);
    assertEquals(Optional.empty(), sup.endOfDayRounding(JDBCType.TIME));
    assertEquals(Optional.empty(), sup.endOfDayRounding(JDBCType.TIMESTAMP));
  }

  @Test
  void testH2() throws SQLException {
    DbSupport sup = new H2DbSupport(null);
    for (JDBCType t : new JDBCType[] {JDBCType.DECIMAL, JDBCType.NUMERIC,
                                      JDBCType.TIME, JDBCType.TIMESTAMP})
      assertEquals(Optional.of(RoundingMode.HALF_UP), sup.fractionRounding(t));
    assertEquals(Optional.of(EndOfDay.CLAMPS), sup.endOfDayRounding(JDBCType.TIME));
    assertEquals(Optional.of(EndOfDay.NEXT_DAY), sup.endOfDayRounding(JDBCType.TIMESTAMP));
    assertEquals(Optional.empty(), sup.endOfDayRounding(JDBCType.DECIMAL));
    assertEquals(Optional.empty(), sup.fractionRounding(JDBCType.DOUBLE));
    assertEquals(Optional.of(RoundingMode.HALF_UP),
                 sup.columnInfo(md(JDBCType.DECIMAL, 5, 1), 1).rounding());
  }

  @Test
  void testColumnTypeOverride() throws SQLException {
    // Like Oracle DATE, which holds a time.
    DbSupport sup = new DbSupportBase(null) {
      @Override
      public JDBCType columnType(ResultSetMetaData md, int column) throws SQLException {
        JDBCType t = super.columnType(md, column);
        return t == JDBCType.DATE ? JDBCType.TIMESTAMP : t;
      }
      @Override
      public Optional<RoundingMode> fractionRounding(JDBCType type) {
        return type == JDBCType.TIMESTAMP ? Optional.of(RoundingMode.DOWN) : Optional.empty();
      }
    };
    ColumnInfo ci = sup.columnInfo(md(JDBCType.DATE, 7, 0), 1);
    assertEquals(JDBCType.TIMESTAMP, ci.type());
    assertEquals(Optional.of(0), ci.fractionDigits());
    assertEquals(Optional.of(RoundingMode.DOWN), ci.rounding());
  }

  @Test
  void testCache() {
    ResultSetMetaData md = md(JDBCType.DECIMAL, 5, 1);
    AtomicInteger calls = new AtomicInteger();
    ResultSet rs = (ResultSet) Proxy.newProxyInstance(
        ColumnInfoTest.class.getClassLoader(), new Class<?>[] {ResultSet.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getMetaData" -> { calls.incrementAndGet(); yield md; }
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          case "toString" -> "fake result set";
          default -> throw new UnsupportedOperationException(method.getName());
        });
    ColumnInfo ci = RowSetOps.columnInfo(rs, 1).orElseThrow();
    assertEquals(Optional.of(4), ci.integerDigits());
    assertSame(ci, RowSetOps.columnInfo(rs, 1).orElseThrow());
    assertEquals(1, calls.get());
    RowSetOps.clearColumnInfo(rs);
    assertNotSame(ci, RowSetOps.columnInfo(rs, 1).orElseThrow());
    assertEquals(2, calls.get());
  }

  @Test
  void testToDriverValue() throws Exception {
    LocalTime lt = LocalTime.of(10, 0, 0, 123_456_789);
    LocalDateTime ldt = LocalDateTime.of(2026, 1, 2, 3, 4, 5, 678_000_000);
    LocalDate ld = LocalDate.of(2026, 1, 2);
    assertSame(lt, RowSetOps.toDriverValue(lt));
    setDbSupport(new H2DbSupport(H2.getCon()) {
      @Override
      public boolean supportsJavaTime() {
        return false;
      }
    });
    assertEquals(java.sql.Date.valueOf(ld), RowSetOps.toDriverValue(ld));
    assertEquals(java.sql.Timestamp.valueOf(ldt), RowSetOps.toDriverValue(ldt));
    java.sql.Time t = (java.sql.Time) RowSetOps.toDriverValue(lt);
    assertEquals(LocalTime.of(10, 0, 0, 123_000_000),
                 LocalTime.ofNanoOfDay((t.getTime() - java.sql.Time.valueOf("00:00:00").getTime())
                                       * 1_000_000));
    assertEquals(5, RowSetOps.toDriverValue(5));
  }

  private static void setDbSupport(DbSupport sup) {
    Globals.setOption(DbSupport.class, sup);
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

  private static RowSet table() throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_txt VARCHAR(5) NOT NULL,
            c_ts TIMESTAMP(3),
            c_dec DECIMAL(5,1)
        );
        INSERT INTO tbl VALUES (1, 'x', TIMESTAMP '2026-01-01 10:00:00', 1.5);
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    return rs;
  }

  @Test
  void testRowSet() throws Exception {
    onEdt(() -> {
      RowSet rs = table();
      SsTextField f = new SsTextField();
      RowsModel model = RowsModel.create(rs);
      model.bind(f, "c_dec");
      ColumnInfo ci = RowSetOps.columnInfo(rs, f.getColumnIndex()).orElseThrow();
      assertEquals(new ColumnInfo(JDBCType.DECIMAL, Optional.of(4), Optional.of(1),
                                  Optional.empty(), Optional.of(RoundingMode.HALF_UP), Optional.empty()), ci);
      assertSame(ci, RowSetOps.columnInfo(rs, f.getColumnIndex()).orElseThrow());
      // Execute fires rowSetChanged; RowsModel clears the cache.
      model.rsOp(this, () -> {
        rs.execute();
        rs.first();
      });
      ColumnInfo ci2 = RowSetOps.columnInfo(rs, f.getColumnIndex()).orElseThrow();
      assertNotSame(ci, ci2);
      assertEquals(ci, ci2);
    });
  }

  @Test
  void testEmptyStringIsNull() throws Exception {
    Connection con = H2.getCon();
    onEdt(() -> {
      RowSet rs = table();
      SsTextField f = new SsTextField();
      RowsModel.create(rs).bind(f, "c_txt");
      // H2 stores "".
      RowSetOps.updateColumnText(f, "");
      rs.cancelRowUpdates();
      setDbSupport(new H2DbSupport(con) {
        @Override
        public boolean emptyStringIsNull() {
          return true;
        }
      });
      assertThrows(SqlNullException.class, () -> RowSetOps.updateColumnText(f, ""));
      // Blanks are not empty.
      RowSetOps.updateColumnText(f, " ");
      rs.cancelRowUpdates();
    });
  }

  @Test
  void testNoJavaTime() throws Exception {
    Connection con = H2.getCon();
    onEdt(() -> {
      RowSet rs = table();
      SsTextField f = new SsTextField();
      RowsModel.create(rs).bind(f, "c_ts");
      setDbSupport(new H2DbSupport(con) {
        @Override
        public boolean supportsJavaTime() {
          return false;
        }
      });
      RowSetOps.updateColumnText(f, "2026-01-02 03:04:05.678");
      rs.updateRow();
      assertEquals(LocalDateTime.of(2026, 1, 2, 3, 4, 5, 678_000_000),
                   RowSetOps.readColumn(rs, f.getColumnIndex()));
    });
  }
}
// vi: sw=2 ts=8
