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
package dev.visdb.seesaw.datasources.products;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.openide.util.lookup.Lookups;
import org.openide.util.lookup.ServiceProvider;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.mock.H2;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Creator lookup order and the DbSupportBase fallback.
 */
public class DbSupportFactoryTest {
  /** x */
  public DbSupportFactoryTest() {}

  /** Product version that the test creators accept. */
  static final String TEST_VERSION = "DbSupportFactoryTest";

  /** A DbSupport that says which creator made it. */
  static class Marked extends DbSupportBase {
    final String by;
    Marked(Connection conn, String by) {
      super(conn);
      this.by = by;
    }
  }

  static boolean isTest(DatabaseMetaData md) {
    try {
      return TEST_VERSION.equals(md.getDatabaseProductVersion());
    } catch (SQLException ex) {
      return false;
    }
  }

  /** Found through the id path; DuckDB is not otherwise registered. */
  @ServiceProvider(path = "SS/DbSupport/duckdb", service = DbSupportCreator.class,
                   position = 6000)
  public static class IdCreator implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      return isTest(md) ? new Marked(conn, "id") : null;
    }
  }

  /** Found through "any"; accepts only its own product. */
  @ServiceProvider(path = "SS/DbSupport/any", service = DbSupportCreator.class,
                   position = 6000)
  public static class AnyCreator implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      try {
        return isTest(md) && "AnyTestDb".equals(md.getDatabaseProductName())
               ? new Marked(conn, "any") : null;
      } catch (SQLException ex) {
        return null;
      }
    }
  }

  /** Unpositioned; to check that it sorts after a positioned one. */
  @ServiceProvider(path = "SS/DbSupport/positiontest", service = DbSupportCreator.class)
  public static class Unpositioned implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      return null;
    }
  }

  /** Positioned high; still before the unpositioned one. */
  @ServiceProvider(path = "SS/DbSupport/positiontest", service = DbSupportCreator.class,
                   position = 99999)
  public static class PositionedHigh implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      return null;
    }
  }

  /** Positioned low. */
  @ServiceProvider(path = "SS/DbSupport/positiontest", service = DbSupportCreator.class,
                   position = 500)
  public static class PositionedLow implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      return null;
    }
  }

  /** A connection whose metadata reports the given product. */
  static Connection fakeConnection(String productName, String productVersion) {
    DatabaseMetaData md = (DatabaseMetaData) Proxy.newProxyInstance(
        DbSupportFactoryTest.class.getClassLoader(),
        new Class<?>[] {DatabaseMetaData.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getDatabaseProductName" -> productName;
          case "getDatabaseProductVersion" -> productVersion;
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          case "toString" -> "fake metadata " + productName;
          default -> throw new UnsupportedOperationException(method.getName());
        });
    return (Connection) Proxy.newProxyInstance(
        DbSupportFactoryTest.class.getClassLoader(),
        new Class<?>[] {Connection.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "getMetaData" -> md;
          case "isClosed" -> false;
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          case "toString" -> "fake connection " + productName;
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  @Test
  void testDatabaseId() {
    assertEquals("h2", DbSupportFactory.databaseId("H2"));
    assertEquals("postgresql", DbSupportFactory.databaseId("PostgreSQL"));
    assertEquals("mysql", DbSupportFactory.databaseId("MySQL"));
    assertEquals("mariadb", DbSupportFactory.databaseId("MariaDB"));
    assertEquals("oracle", DbSupportFactory.databaseId("Oracle"));
    assertEquals("sqlserver", DbSupportFactory.databaseId("Microsoft SQL Server"));
    assertEquals("db2", DbSupportFactory.databaseId("Db2"));
    assertEquals("db2", DbSupportFactory.databaseId("DB2/LINUXX8664"));
    assertEquals("hsqldb", DbSupportFactory.databaseId("HSQL Database Engine"));
    assertEquals("derby", DbSupportFactory.databaseId("Apache Derby"));
    assertEquals("sqlite", DbSupportFactory.databaseId("SQLite"));
    assertEquals("duckdb", DbSupportFactory.databaseId("DuckDB"));
    assertNull(DbSupportFactory.databaseId("NoSuchDb"));
    assertNull(DbSupportFactory.databaseId(""));
    assertNull(DbSupportFactory.databaseId(null));
  }

  @Test
  void testExactName() throws Exception {
    DbSupport sup = DbSupportFactory.createDbSupport(H2.getCon());
    assertEquals(H2DbSupport.class, sup.getClass());
  }

  @Test
  void testIdPath() {
    DbSupport sup = DbSupportFactory.createDbSupport(fakeConnection("DuckDB", TEST_VERSION));
    assertEquals("id", assertInstanceOf(Marked.class, sup).by);
  }

  @Test
  void testAnyPath() {
    DbSupport sup = DbSupportFactory.createDbSupport(fakeConnection("AnyTestDb", TEST_VERSION));
    assertEquals("any", assertInstanceOf(Marked.class, sup).by);
  }

  @Test
  void testFallback() {
    Connection conn = fakeConnection("NoSuchDb", "1.0");
    DbSupport sup = DbSupportFactory.createDbSupport(conn);
    assertEquals(DbSupportBase.class, sup.getClass());
    // A creator that declines falls through to the fallback.
    sup = DbSupportFactory.createDbSupport(fakeConnection("DuckDB", "1.0"));
    assertEquals(DbSupportBase.class, sup.getClass());
  }

  @Test
  void testUnpositionedSortsLast() {
    List<Class<?>> order = Lookups.forPath("SS/DbSupport/positiontest")
        .lookupAll(DbSupportCreator.class).stream()
        .<Class<?>>map(Object::getClass).toList();
    assertEquals(List.of(PositionedLow.class, PositionedHigh.class, Unpositioned.class), order);
  }
}
// vi: sw=2 ts=8
