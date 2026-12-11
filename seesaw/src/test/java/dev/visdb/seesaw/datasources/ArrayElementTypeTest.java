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

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.sql.RowSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.models.DbArray;
import dev.visdb.seesaw.models.DbCollection;
import dev.visdb.seesaw.utils.SsComponent;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DbSupport.resolveArrayElementType with the type names databases report,
 * and DbCollection's element type families.
 */
public class ArrayElementTypeTest {
  /** x */
  public ArrayElementTypeTest() {}

  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  /** Metadata for one ARRAY column with the type name. */
  static ResultSetMetaData md(String typeName) {
    return (ResultSetMetaData) Proxy.newProxyInstance(
        ArrayElementTypeTest.class.getClassLoader(), new Class<?>[] {ResultSetMetaData.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getColumnType" -> JDBCType.ARRAY.getVendorTypeNumber();
          case "getColumnTypeName" -> typeName;
          case "getColumnCount" -> 1;
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  /** H2 2.5: the declared element type and what it should resolve to. */
  private static final Map<String, JDBCType> H2_TYPES = new LinkedHashMap<>();
  static {
    H2_TYPES.put("CHARACTER(5)", JDBCType.CHAR);
    H2_TYPES.put("CHAR(5)", JDBCType.CHAR);
    H2_TYPES.put("NCHAR(5)", JDBCType.CHAR);
    H2_TYPES.put("VARCHAR(10)", JDBCType.VARCHAR);
    H2_TYPES.put("NVARCHAR(10)", JDBCType.VARCHAR);
    H2_TYPES.put("CHARACTER VARYING", JDBCType.VARCHAR);
    H2_TYPES.put("VARCHAR_IGNORECASE(10)", JDBCType.VARCHAR);
    H2_TYPES.put("CLOB", JDBCType.CLOB);
    H2_TYPES.put("INTEGER", JDBCType.INTEGER);
    H2_TYPES.put("BIGINT", JDBCType.BIGINT);
    H2_TYPES.put("SMALLINT", JDBCType.SMALLINT);
    H2_TYPES.put("TINYINT", JDBCType.TINYINT);
    H2_TYPES.put("BOOLEAN", JDBCType.BOOLEAN);
    H2_TYPES.put("NUMERIC(10,2)", JDBCType.NUMERIC);
    H2_TYPES.put("DECIMAL(10,2)", JDBCType.DECIMAL);
    H2_TYPES.put("NUMERIC", JDBCType.NUMERIC);
    H2_TYPES.put("REAL", JDBCType.REAL);
    H2_TYPES.put("DOUBLE PRECISION", JDBCType.DOUBLE);
    H2_TYPES.put("FLOAT", JDBCType.FLOAT);
    H2_TYPES.put("DATE", JDBCType.DATE);
    H2_TYPES.put("TIME(3)", JDBCType.TIME);
    H2_TYPES.put("TIME WITH TIME ZONE", JDBCType.TIME_WITH_TIMEZONE);
    H2_TYPES.put("TIMESTAMP(6)", JDBCType.TIMESTAMP);
    H2_TYPES.put("TIMESTAMP WITH TIME ZONE", JDBCType.TIMESTAMP_WITH_TIMEZONE);
    H2_TYPES.put("BINARY VARYING(10)", JDBCType.VARBINARY);
    H2_TYPES.put("BLOB", JDBCType.BLOB);
  }

  /** Every element type H2 can make an array of resolves, or names itself. */
  @Test
  void testH2() throws SQLException {
    try (Connection c = DriverManager.getConnection("jdbc:h2:mem:arraytypes", "sa", "");
         Statement st = c.createStatement()) {
      DbSupport sup = new H2DbSupport(c);
      int i = 0;
      for (Map.Entry<String, JDBCType> e : H2_TYPES.entrySet()) {
        String table = "T" + i++;
        st.execute("CREATE TABLE " + table + " (V " + e.getKey() + " ARRAY)");
        try (ResultSet rs = st.executeQuery("SELECT V FROM " + table)) {
          ResultSetMetaData md = rs.getMetaData();
          assertEquals(e.getValue(), sup.resolveArrayElementType(md, 1),
                       e.getKey() + ": " + md.getColumnTypeName(1));
        }
      }
      // No JDBCType for these before JDBC 4.5 (JDK 26), which adds DECFLOAT
      // and JSON; without one, the message has the column's type name.
      for (String t : new String[] {"UUID", "JSON", "DECFLOAT", "INTERVAL DAY"}) {
        String table = "T" + i++;
        st.execute("CREATE TABLE " + table + " (V " + t + " ARRAY)");
        try (ResultSet rs = st.executeQuery("SELECT V FROM " + table)) {
          if (Arrays.stream(JDBCType.values()).anyMatch(j -> j.getName().equals(t))) {
            assertEquals(JDBCType.valueOf(t), sup.resolveArrayElementType(rs.getMetaData(), 1),
                         t);
            continue;
          }
          IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
              () -> sup.resolveArrayElementType(rs.getMetaData(), 1), t);
          assertTrue(ex.getMessage().contains(t + " ARRAY"), ex.getMessage());
        }
      }
    }
  }

  /** Names from other databases, as the probe recorded them. */
  @Test
  void testOtherNames() throws SQLException {
    DbSupport sup = new DbSupportBase(null);
    String[][] cases = {
      {"_int4", "INTEGER"}, {"_varchar", "VARCHAR"}, {"_bpchar", "CHAR"},   // PostgreSQL
      {"_numeric", "NUMERIC"}, {"_timestamptz", "TIMESTAMP_WITH_TIMEZONE"},
      {"INTEGER ARRAY", "INTEGER"}, {"VARCHAR ARRAY", "VARCHAR"},             // HSQLDB
      {"VARCHAR(10) ARRAY", "VARCHAR"}, {"DECIMAL(10,2) ARRAY", "DECIMAL"},
      {"INTEGER[]", "INTEGER"}, {"VARCHAR[]", "VARCHAR"},                     // DuckDB
      {"Array(Int32)", "INTEGER"},                                            // ClickHouse
    };
    for (String[] c : cases)
      assertEquals(JDBCType.valueOf(c[1]), sup.resolveArrayElementType(md(c[0]), 1), c[0]);
  }

  /** An array of arrays is refused, not read as its innermost element. */
  @Test
  void testNested() {
    DbSupport sup = new DbSupportBase(null);
    for (String t : new String[] {"INTEGER ARRAY ARRAY", "INTEGER[][]"}) {
      IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
          () -> sup.resolveArrayElementType(md(t), 1));
      assertTrue(ex.getMessage().contains(t), ex.getMessage());
    }
  }

  /** A component on an ARRAY column with the type name. */
  static SsComponent comp(String typeName) {
    RowSet rowSet = (RowSet) Proxy.newProxyInstance(
        ArrayElementTypeTest.class.getClassLoader(), new Class<?>[] {RowSet.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getMetaData" -> md(typeName);
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
        });
    return (SsComponent) Proxy.newProxyInstance(
        ArrayElementTypeTest.class.getClassLoader(), new Class<?>[] {SsComponent.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getRowSet" -> rowSet;
          case "getColumnIndex" -> 1;
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  /** Character types and DECIMAL/NUMERIC are families; the column's type is kept. */
  @Test
  void testFamilies() throws SQLException {
    DbCollection dc = DbCollection.getSuitableDbCollection(comp("CHARACTER(5) ARRAY"),
                                                           JDBCType.VARCHAR);
    assertInstanceOf(DbArray.class, dc);
    assertEquals(JDBCType.CHAR, dc.getJDBCType());
    dc = DbCollection.getSuitableDbCollection(comp("CHARACTER VARYING(10) ARRAY"),
                                              JDBCType.NVARCHAR);
    assertEquals(JDBCType.VARCHAR, dc.getJDBCType());
    dc = DbCollection.getSuitableDbCollection(comp("DECIMAL(10, 2) ARRAY"), JDBCType.NUMERIC);
    assertEquals(JDBCType.DECIMAL, dc.getJDBCType());
    dc = DbCollection.getSuitableDbCollection(comp("INTEGER ARRAY"), JDBCType.INTEGER);
    assertEquals(JDBCType.INTEGER, dc.getJDBCType());

    // Different Java classes: refused.
    assertThrows(IllegalArgumentException.class,
        () -> DbCollection.getSuitableDbCollection(comp("BIGINT ARRAY"), JDBCType.INTEGER));
    assertThrows(IllegalArgumentException.class,
        () -> DbCollection.getSuitableDbCollection(comp("DOUBLE PRECISION ARRAY"),
                                                   JDBCType.REAL));
    assertThrows(IllegalArgumentException.class,
        () -> DbCollection.getSuitableDbCollection(comp("CHARACTER LARGE OBJECT ARRAY"),
                                                   JDBCType.VARCHAR));
  }
}
// vi: sw=2 ts=8
