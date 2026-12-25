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
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.openide.util.lookup.ServiceProvider;
import org.openide.util.lookup.ServiceProviders;

import dev.visdb.seesaw.datasources.DbSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The built-in creators, except H2's: DbSupportFactory finds each one, and
 * their "is this my database, which version" rules. Stub metadata and a
 * stub connection; no database.
 */
class BuiltInCreatorsTest {
  private static final String HSQLDB = "HSQL Database Engine";
  private static final String DERBY = "Apache Derby";
  private static final String PG = "PostgreSQL";
  private static final String MYSQL = "MySQL";
  private static final String MARIADB = "MariaDB";
  private static final String ORACLE = "Oracle";
  private static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#";

  /** Metadata that answers only the product and version questions. */
  private static DatabaseMetaData meta(String product, String version, int major, int minor) {
    return (DatabaseMetaData)Proxy.newProxyInstance(
        BuiltInCreatorsTest.class.getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
        (p, m, a) -> switch (m.getName()) {
          case "getDatabaseProductName" -> product;
          case "getDatabaseProductVersion" -> version;
          case "getDatabaseMajorVersion" -> major;
          case "getDatabaseMinorVersion" -> minor;
          default -> throw new UnsupportedOperationException(m.getName());
        });
  }

  /**
   * A connection whose every query returns one row, one column: the
   * PostgreSQL creator's {@code SELECT version()} reads {@code text} with
   * getString, OracleDbSupport's driver check reads {@code value} with
   * getObject.
   */
  static Connection conn(String text, Object value) {
    return conn(text, value, null);
  }

  /** The same, with metadata, for DbSupportFactory. */
  private static Connection conn(String text, Object value, DatabaseMetaData meta) {
    ClassLoader cl = BuiltInCreatorsTest.class.getClassLoader();
    Statement stmt = (Statement)Proxy.newProxyInstance(
        cl, new Class<?>[] {Statement.class}, (p, m, a) -> switch (m.getName()) {
          case "executeQuery" -> resultSet(text, value);
          case "close" -> null;
          default -> throw new UnsupportedOperationException(m.getName());
        });
    return (Connection)Proxy.newProxyInstance(
        cl, new Class<?>[] {Connection.class}, (p, m, a) -> switch (m.getName()) {
          case "createStatement" -> stmt;
          case "getMetaData" -> meta;
          default -> throw new UnsupportedOperationException(m.getName());
        });
  }

  /** One row, one column. */
  private static ResultSet resultSet(String text, Object value) {
    ClassLoader cl = BuiltInCreatorsTest.class.getClassLoader();
    return (ResultSet)Proxy.newProxyInstance(
        cl, new Class<?>[] {ResultSet.class}, new java.lang.reflect.InvocationHandler() {
          boolean read;
          @Override
          public Object invoke(Object p, java.lang.reflect.Method m, Object[] a) {
            return switch (m.getName()) {
              case "next" -> { boolean first = !read; read = true; yield first; }
              case "getString" -> text;
              case "getObject" -> value;
              case "close" -> null;
              default -> throw new UnsupportedOperationException(m.getName());
            };
          }
        });
  }

  /** What Oracle's driver returns with J2EE13Compliant on. */
  static final Timestamp TS = Timestamp.valueOf("2026-12-12 10:15:30");

  private static DbSupport create(DbSupportCreator c, String product, int major, int minor) {
    return create(c, product, major + "." + minor + ".0", major, minor);
  }

  private static DbSupport create(DbSupportCreator c, String product, String version,
                                  int major, int minor) {
    return c.create(conn("PostgreSQL " + version + " on x86_64-pc-linux-gnu", TS),
                    meta(product, version, major, minor));
  }

  /** The creator throws IllegalStateException with a README link. */
  private static void assertThrows(DbSupportCreator c, String product, String version,
                                   int major, int minor, String text) {
    assertThatThrownBy(() -> create(c, product, version, major, minor))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(text)
        .hasMessageContaining(README);
  }

  /** The product version that {@link AppCreator} accepts. */
  private static final String APP_VERSION = "99.0 BuiltInCreatorsTest";

  /** What {@link AppCreator} returns. */
  static class AppDbSupport extends DbSupportBase {
    AppDbSupport(Connection conn) {
      super(conn);
    }
  }

  /** An application's creator for each database, at the position it should have. */
  @ServiceProviders({
    @ServiceProvider(path = "SS/DbSupport/hsqldb", service = DbSupportCreator.class,
                     position = 500),
    @ServiceProvider(path = "SS/DbSupport/postgresql", service = DbSupportCreator.class,
                     position = 500),
    @ServiceProvider(path = "SS/DbSupport/mysql", service = DbSupportCreator.class,
                     position = 500),
    @ServiceProvider(path = "SS/DbSupport/mariadb", service = DbSupportCreator.class,
                     position = 500),
    @ServiceProvider(path = "SS/DbSupport/oracle", service = DbSupportCreator.class,
                     position = 500)
  })
  public static class AppCreator implements DbSupportCreator {
    @Override
    public DbSupport create(Connection conn, DatabaseMetaData md) {
      try {
        return APP_VERSION.equals(md.getDatabaseProductVersion()) ? new AppDbSupport(conn) : null;
      } catch (SQLException ex) {
        return null;
      }
    }
  }

  private static DbSupport fromFactory(String product, String version, int major, int minor) {
    return DbSupportFactory.createDbSupport(
        conn("PostgreSQL " + version, TS, meta(product, version, major, minor)));
  }

  /** The factory finds each built-in class, and an application's creator beats it. */
  @Test
  void factoryFindsThem() {
    record Db(String product, int major, int minor, Class<?> dbSupport) {}
    for (Db db : List.of(new Db(HSQLDB, 2, 7, HsqldbDbSupport.class),
                         new Db(PG, 17, 12, PostgreSqlDbSupport.class),
                         new Db(MYSQL, 8, 4, MySqlDbSupport.class),
                         new Db(MARIADB, 12, 3, MariaDbDbSupport.class),
                         new Db(ORACLE, 23, 26, OracleDbSupport.class))) {
      String version = db.major() + "." + db.minor();
      assertThat(fromFactory(db.product(), version, db.major(), db.minor()))
          .as(db.product()).isExactlyInstanceOf(db.dbSupport());
      assertThat(fromFactory(db.product(), APP_VERSION, db.major(), db.minor()))
          .as("application's creator for " + db.product())
          .isExactlyInstanceOf(AppDbSupport.class);
    }
  }

  /** A server too old: the factory doesn't fall back, the application stops. */
  @Test
  void factoryThrowsForOldServer() {
    assertThatThrownBy(() -> fromFactory(MARIADB, "10.5.29-MariaDB", 10, 5))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("MINIMUM 10.6")
        .hasMessageContaining("position below 1000")
        .hasMessageContaining(README);
  }

  /** A PostgreSQL look-alike: null from the built-in, so the fallback. */
  @Test
  void factoryFallsBackForLookAlike() {
    DbSupport sup = DbSupportFactory.createDbSupport(
        conn("CockroachDB CCL v24.1.0", TS, meta(PG, "13.0.0", 13, 0)));
    assertThat(sup).isExactlyInstanceOf(DbSupportBase.class);
  }

  @Test
  void hsqldb() {
    DbSupportCreator c = new HsqldbDbSupportCreator();
    assertThat(create(c, HSQLDB, 2, 7)).isInstanceOf(HsqldbDbSupport.class);
    // Newer, any major: accepted (with an INFO line).
    assertThat(create(c, HSQLDB, 2, 8)).isInstanceOf(HsqldbDbSupport.class);
    assertThat(create(c, HSQLDB, 3, 0)).isInstanceOf(HsqldbDbSupport.class);
    // Down to OLDEST, which is MINIMUM: accepted.
    assertThat(create(c, HSQLDB, 2, 4)).isInstanceOf(HsqldbDbSupport.class);
    // Below MINIMUM: throws.
    assertThrows(c, HSQLDB, "2.3.6", 2, 3, "MINIMUM 2.4");
    assertThrows(c, HSQLDB, "1.8.0", 1, 8, "DbSupportProbe");
    // Not HSQLDB.
    assertThat(create(c, "H2", 2, 7)).isNull();
    assertThat(create(c, DERBY, 10, 16)).isNull();
  }

  @Test
  void postgresql() {
    DbSupportCreator c = new PostgreSqlDbSupportCreator();
    assertThat(create(c, PG, 17, 12)).isInstanceOf(PostgreSqlDbSupport.class);
    assertThat(create(c, PG, 18, 0)).isInstanceOf(PostgreSqlDbSupport.class);
    assertThat(create(c, PG, 9, 6)).isInstanceOf(PostgreSqlDbSupport.class);
    assertThat(create(c, PG, 9, 0)).isInstanceOf(PostgreSqlDbSupport.class);
    assertThrows(c, PG, "8.4.22", 8, 4, "MINIMUM 9.0");
    // Look-alikes: null, so the next creator is tried.
    for (String version : List.of("CockroachDB CCL v24.1.0 (x86_64-pc-linux-gnu)",
                                  "PostgreSQL 8.0.2 on i686-pc-linux-gnu, Redshift 1.0.7",
                                  "PostgreSQL 11.2-YB-2.20.0.0-b0 on x86_64-pc-linux-gnu",
                                  "PostgreSQL 12.12 (Greenplum Database 7.0.0)")) {
      assertThat(c.create(conn(version, TS), meta(PG, "13.0.0", 13, 0))).as(version).isNull();
    }
    assertThat(create(c, MYSQL, 8, 4)).isNull();
  }

  @Test
  void mysql() {
    DbSupportCreator c = new MySqlDbSupportCreator();
    assertThat(create(c, MYSQL, "8.4.13", 8, 4)).isInstanceOf(MySqlDbSupport.class);
    assertThat(create(c, MYSQL, "8.0.46", 8, 0)).isInstanceOf(MySqlDbSupport.class);
    assertThat(create(c, MYSQL, "9.5.0", 9, 5)).isInstanceOf(MySqlDbSupport.class);
    assertThrows(c, MYSQL, "5.7.44", 5, 7, "MINIMUM 8.0");
    // MySQL Connector/J on a MariaDB server.
    assertThrows(c, MYSQL, "11.4.14-MariaDB-ubu2404", 11, 4, "MariaDB Connector/J");
    assertThat(create(c, MARIADB, "11.4.14-MariaDB-ubu2404", 11, 4)).isNull();
  }

  @Test
  void mariadb() {
    DbSupportCreator c = new MariaDbDbSupportCreator();
    String v = "11.4.14-MariaDB-ubu2404";
    assertThat(create(c, MARIADB, v, 11, 4)).isInstanceOf(MariaDbDbSupport.class);
    assertThat(create(c, MARIADB, "10.6.28-MariaDB", 10, 6)).isInstanceOf(MariaDbDbSupport.class);
    assertThat(create(c, MARIADB, "12.1.2-MariaDB", 12, 1)).isInstanceOf(MariaDbDbSupport.class);
    assertThat(create(c, MARIADB, "12.3.4-MariaDB-ubu2404", 12, 3)).isInstanceOf(MariaDbDbSupport.class);
    assertThat(create(c, MARIADB, "13.0.1-MariaDB", 13, 0)).isInstanceOf(MariaDbDbSupport.class);
    assertThrows(c, MARIADB, "10.5.29-MariaDB", 10, 5, "MINIMUM 10.6");
    // MySQL Connector/J reports "MySQL"; not this creator's.
    assertThat(create(c, MYSQL, v, 11, 4)).isNull();
  }

  @Test
  void oracle() {
    DbSupportCreator c = new OracleDbSupportCreator();
    String v = "Oracle AI Database 26ai Free Release 23.26.4.0.0";
    assertThat(create(c, ORACLE, v, 23, 26)).isInstanceOf(OracleDbSupport.class);
    assertThat(create(c, ORACLE, "18.4.0.0.0", 18, 0)).isInstanceOf(OracleDbSupport.class);
    assertThat(create(c, ORACLE, "12.2.0.1.0", 12, 2)).isInstanceOf(OracleDbSupport.class);
    assertThrows(c, ORACLE, "10.2.0.1.0", 10, 2, "MINIMUM 11.0");
    // J2EE13Compliant off: the driver returns its own class; the constructor throws.
    assertThatThrownBy(() -> c.create(conn(null, new Object()), meta(ORACLE, v, 23, 26)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("oracle.jdbc.J2EE13Compliant")
        .hasMessageContaining("README.md#oracle-driver-setting");
    assertThat(create(c, PG, 17, 0)).isNull();
  }

  /** Every saved probe result for a built-in database is a version its creator accepts. */
  @Test
  void probedVersionsAccepted() throws Exception {
    record BuiltIn(String id, DbSupportCreator creator, Class<?> dbSupport) {}
    Pattern field = Pattern.compile("\"db\\.(productName|majorVersion|minorVersion)\" : \"?([^\",]+)");
    for (BuiltIn s : List.of(new BuiltIn("hsqldb", new HsqldbDbSupportCreator(),
                                       HsqldbDbSupport.class),
                            new BuiltIn("postgresql", new PostgreSqlDbSupportCreator(),
                                       PostgreSqlDbSupport.class),
                            new BuiltIn("mysql", new MySqlDbSupportCreator(),
                                       MySqlDbSupport.class),
                            new BuiltIn("mariadb", new MariaDbDbSupportCreator(),
                                       MariaDbDbSupport.class),
                            new BuiltIn("oracle", new OracleDbSupportCreator(),
                                       OracleDbSupport.class))) {
      List<Path> results = new ArrayList<>();
      try (Stream<Path> files = Files.list(Path.of("../contrib/dbsupport/probe-results", s.id()))) {
        files.filter(f -> f.toString().endsWith(".json")).forEach(results::add);
      }
      assertThat(results).as(s.id()).isNotEmpty();
      for (Path json : results) {
        String product = null;
        int major = -1;
        int minor = -1;
        Matcher m = field.matcher(Files.readString(json));
        while (m.find()) {
          switch (m.group(1)) {
            case "productName" -> product = m.group(2);
            case "majorVersion" -> major = Integer.parseInt(m.group(2));
            default -> minor = Integer.parseInt(m.group(2));
          }
        }
        assertThat(create(s.creator(), product, major, minor)).as(json.toString())
            .isInstanceOf(s.dbSupport());
      }
    }
  }

  /**
   * The "Checked on" column of the contrib/dbsupport README, newest version
   * first, starts at NEWEST and ends at OLDEST. The table in the package
   * javadoc uses the constants themselves.
   */
  @Test
  void readmeVersions() throws Exception {
    record Checked(String id, int oldestMajor, int oldestMinor, int newestMajor, int newestMinor) {}
    List<String> readme = Files.readAllLines(Path.of("../contrib/dbsupport/README.md"));
    for (Checked c : List.of(
        new Checked("hsqldb", HsqldbDbSupportCreator.OLDEST_MAJOR,
                    HsqldbDbSupportCreator.OLDEST_MINOR, HsqldbDbSupportCreator.NEWEST_MAJOR,
                    HsqldbDbSupportCreator.NEWEST_MINOR),
        new Checked("postgresql", PostgreSqlDbSupportCreator.OLDEST_MAJOR,
                    PostgreSqlDbSupportCreator.OLDEST_MINOR,
                    PostgreSqlDbSupportCreator.NEWEST_MAJOR,
                    PostgreSqlDbSupportCreator.NEWEST_MINOR),
        new Checked("mysql", MySqlDbSupportCreator.OLDEST_MAJOR,
                    MySqlDbSupportCreator.OLDEST_MINOR, MySqlDbSupportCreator.NEWEST_MAJOR,
                    MySqlDbSupportCreator.NEWEST_MINOR),
        new Checked("mariadb", MariaDbDbSupportCreator.OLDEST_MAJOR,
                    MariaDbDbSupportCreator.OLDEST_MINOR, MariaDbDbSupportCreator.NEWEST_MAJOR,
                    MariaDbDbSupportCreator.NEWEST_MINOR),
        // The driver reports 18.4 as 18.0.
        new Checked("oracle", OracleDbSupportCreator.OLDEST_MAJOR, 4,
                    OracleDbSupportCreator.NEWEST_MAJOR, OracleDbSupportCreator.NEWEST_MINOR))) {
      String row = readme.stream().filter(l -> l.contains("| `" + c.id() + "` |"))
          .findFirst().orElseThrow();
      List<String> versions = Pattern.compile("\\d+\\.\\d+").matcher(row.split("\\|")[4])
          .results().map(r -> r.group()).toList();
      assertThat(versions.get(0)).as(row).isEqualTo(c.newestMajor() + "." + c.newestMinor());
      String oldest = c.oldestMajor() + "." + c.oldestMinor();
      assertThat(row.split("\\|")[4]).as(row).containsPattern(
          "(^|[ (])" + Pattern.quote(oldest) + "[.0-9]*\\)? *$");
    }
  }
}
// vi: sw=2 ts=8
