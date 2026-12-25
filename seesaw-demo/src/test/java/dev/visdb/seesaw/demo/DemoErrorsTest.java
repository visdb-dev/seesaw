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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The setup errors of the plan, E2 to E16, each with the message the user
 * sees. E1 and E4 are in MainClass and the password prompt; E12 needs a
 * lock held by another session.
 */
class DemoErrorsTest {
  @TempDir
  Path dir;

  @BeforeAll
  static void setup() {
    DemoTestSupport.globals();
  }

  private Path props(String... lines) throws Exception {
    Path p = Files.createTempFile(dir, "demo", ".props");
    Files.write(p, List.of(lines));
    return p;
  }

  private static DemoDatabase run(DemoOptions options) {
    DemoDatabase db = new DemoDatabase(options);
    db.run();
    return db;
  }

  private static DemoOptions options(DbServer server, String dataset, Path props, Path schema,
                                     boolean allowBase) {
    return DemoTestSupport.options(server, DemoDataset.of(dataset),
                                   props == null ? null : props.toString(),
                                   schema == null ? null : schema.toString(), allowBase);
  }

  @Test
  void e2NoDriver() throws Exception {
    Path p = props("url=jdbc:mariadbx://localhost/seesaw_demo");
    assertThatThrownBy(() -> run(options(null, "", p, null, false)))
        .isInstanceOf(DemoSetupException.class)
        .hasMessageContaining("No JDBC driver for jdbc:mariadbx://localhost/seesaw_demo")
        .hasMessageContaining(DemoSetupException.README);
    // with a known server's URL, the coordinates and the runner profile
    Path p2 = props("url=jdbc:sqlserver://localhost/x");
    assertThatThrownBy(() -> run(options(null, "", p2, null, false)))
        .hasMessageContaining("Put the driver on the classpath");
  }

  @Test
  void e3CantConnect() throws Exception {
    // A port where nothing listens; no user, so no password prompt
    Path p = props("url=jdbc:postgresql://localhost:1/seesaw_demo");
    assertThatThrownBy(() -> run(options(DbServer.POSTGRESQL, "", p, null, false)))
        .isInstanceOf(DemoSetupException.class)
        .hasMessageContaining("Can't connect to jdbc:postgresql://localhost:1/seesaw_demo")
        .hasMessageContaining("SQLState")
        .hasMessageContaining("Docker");
  }

  /** What a run puts on stderr and in the log, stack traces too. */
  private static String output(DemoOptions options) {
    PrintStream stderr = System.err;
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    StringBuffer log = new StringBuffer();
    Handler handler = new Handler() {
      @Override
      public void publish(LogRecord r) {
        log.append(new SimpleFormatter().format(r));
      }

      @Override
      public void flush() {
      }

      @Override
      public void close() {
      }
    };
    Logger root = Logger.getLogger("");
    root.addHandler(handler);
    System.setErr(new PrintStream(bytes, true, StandardCharsets.UTF_8));
    try {
      DemoTestSupport.close(run(options).getConnection());
    } catch (DemoSetupException ex) {
      // reported already
    } finally {
      System.setErr(stderr);
      root.removeHandler(handler);
    }
    return bytes.toString(StandardCharsets.UTF_8) + "\n----log----\n" + log;
  }

  /** The URL's and the driver properties' secrets are never shown. */
  @Test
  void secretsMasked() throws Exception {
    // Connecting and connected
    Path p = props("url=jdbc:h2:mem:masked;USER=sa;PASSWORD=S3cret");
    String s = output(options(null, "", p, null, false));
    assertThat(s).contains("Connecting to jdbc:h2:mem:masked;USER=sa;PASSWORD=***")
        .contains("Connected to jdbc:h2:mem:masked;USER=sa;PASSWORD=***")
        .doesNotContain("S3cret");
    // E2, with a driver property
    p = props("url=jdbc:nosuch://bob:S3cret@h/db", "connection.sslPassword=T0ken9");
    s = output(options(null, "", p, null, false));
    assertThat(s).contains("sslPassword=***")
        .contains("ERROR: No JDBC driver for jdbc:nosuch://bob:***@h/db")
        .doesNotContain("S3cret").doesNotContain("T0ken9");
    // E3, the MariaDB driver's message and stack trace have the password
    p = props("url=jdbc:mariadb://bob:S3cret@127.0.0.1:1/db");
    s = output(options(DbServer.MARIADB, "", p, null, false));
    assertThat(s).contains("ERROR: Can't connect to jdbc:mariadb://bob:***@127.0.0.1:1/db")
        .contains("Incorrect port value : ***").contains("SQLException: Incorrect port value : ***")
        .contains("at org.mariadb.jdbc.")
        .doesNotContain("S3cret");
  }

  @Test
  void e5PasswordInFile() throws Exception {
    Path p = props("url=jdbc:h2:mem:e5", "password=x");
    assertThatThrownBy(() -> run(options(null, "", p, null, false)))
        .hasMessageContaining("passwords don't go in the props file")
        .hasMessageContaining(DemoConnect.PASSWORD_ENV);
    Path p2 = props("url=jdbc:h2:mem:e5", "connection.password=x");
    assertThatThrownBy(() -> run(options(null, "", p2, null, false)))
        .hasMessageContaining("passwords don't go in the props file");
  }

  @Test
  void e6WrongServer() throws Exception {
    Path p = props("url=jdbc:hsqldb:mem:e6");
    assertThatThrownBy(() -> run(options(DbServer.DERBY, "", p, null, false)))
        .hasMessageContaining("You asked for derby but the URL connects to HSQL Database Engine"
                              + " (id hsqldb)");
  }

  /** A connection whose metadata names a product SeeSaw doesn't know. */
  private static Connection unknownProduct(Connection real) {
    DatabaseMetaData md;
    try {
      md = real.getMetaData();
    } catch (SQLException ex) {
      throw new AssertionError(ex);
    }
    DatabaseMetaData fakeMd = (DatabaseMetaData)Proxy.newProxyInstance(
        DemoErrorsTest.class.getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
        (proxy, m, args) -> m.getName().equals("getDatabaseProductName") ? "NoSuchDB"
                            : invoke(m, md, args));
    return (Connection)Proxy.newProxyInstance(
        DemoErrorsTest.class.getClassLoader(), new Class<?>[] {Connection.class},
        (proxy, m, args) -> m.getName().equals("getMetaData") ? fakeMd
                            : invoke(m, real, args));
  }

  private static Object invoke(java.lang.reflect.Method m, Object target, Object[] args)
      throws Throwable {
    try {
      return m.invoke(target, args);
    } catch (InvocationTargetException ex) {
      throw ex.getCause();
    }
  }

  @Test
  void e7NoDbSupport() throws Exception {
    try (Connection real = DriverManager.getConnection("jdbc:h2:mem:e7")) {
      Connection conn = unknownProduct(real);
      assertThatThrownBy(() -> DemoDbSupport.install(conn, false))
          .hasMessageContaining("No DbSupport for NoSuchDB (id unknown)")
          .hasMessageContaining("row numbers")
          .hasMessageContaining("--allow-dbsupport-base")
          .hasMessageContaining(DemoDbSupport.DBSUPPORT_README);
    } finally {
      DbSupportFactory.setDbSupportGlobalOption(DriverManager.getConnection("jdbc:h2:mem:e7x"));
    }
  }

  @Test
  void e16AllowDbSupportBase() throws Exception {
    PrintStream err = System.err;
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    try (Connection real = DriverManager.getConnection("jdbc:h2:mem:e16")) {
      System.setErr(new PrintStream(buf, true, StandardCharsets.UTF_8));
      DbSupport dbSupport = DemoDbSupport.install(unknownProduct(real), true);
      assertThat(DemoDbSupport.isBase(dbSupport)).isTrue();
    } finally {
      System.setErr(err);
      DbSupportFactory.setDbSupportGlobalOption(DriverManager.getConnection("jdbc:h2:mem:e16x"));
    }
    assertThat(buf.toString(StandardCharsets.UTF_8))
        .contains("WARNING: No DbSupport for NoSuchDB")
        .contains("Running on DbSupportBase (--allow-dbsupport-base)")
        .contains("row numbers");
  }

  @Test
  void e9RowRefused() {
    for (DbServer server : List.of(DbServer.H2, DbServer.HSQLDB, DbServer.DERBY)) {
      assertThatThrownBy(() -> run(options(server, "test-broken-row", null, null, false)))
          .as("" + server)
          .hasMessageContaining("suppliers_and_parts/supplier_data.csv:13:"
                                + " the database refused the row")
          .hasMessageContaining("3,Blake,321,Paris");
    }
  }

  @Test
  void e10BadValue() {
    assertThatThrownBy(() -> run(options(DbServer.H2, "test-broken-value", null, null, false)))
        .hasMessageContaining("components/base_test_data.csv:21: column 'ss_list':"
                              + " '{1,x,3}' is not INTEGER ARRAY")
        .hasMessageContaining("Nothing was inserted");
  }

  @Test
  void e10UnclosedQuote() {
    assertThatThrownBy(() -> run(options(DbServer.H2, "test-broken-quote", null, null, false)))
        .hasMessageContaining("components/formatted_test_data.csv:23:");
  }

  @Test
  void e10NothingInserted() throws Exception {
    // Every table is checked before any row goes in: all tables stay empty.
    try (Connection conn = DriverManager.getConnection(DbServer.HSQLDB.defaultUrl())) {
      assertThatThrownBy(() -> run(options(DbServer.HSQLDB, "test-broken-value", null, null,
                                           false)))
          .isInstanceOf(DemoSetupException.class);
      DemoTables.read(conn, false).forEach((table, rows) -> assertThat(rows).as(table).isEmpty());
    }
  }

  @Test
  void e11CollectionColumn() throws Exception {
    try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:e11");
         Statement stmt = conn.createStatement()) {
      stmt.execute("CREATE TABLE base_test_data (base_test_pk INTEGER, ss_list INTEGER)");
      DemoOptions o = new DemoOptions(false, false, true, true,
                                      props("url=jdbc:h2:mem:e11").toString(), List.of(),
                                      DemoDataset.of(""), null, null, false);
      assertThatThrownBy(() -> run(o))
          .hasMessageContaining("base_test_data.ss_list is INTEGER")
          .hasMessageContaining("ARRAY or a character column");
    }
  }

  @Test
  void e13NoUrl() throws Exception {
    Path p = props("DB_URL=jdbc:h2:mem:x", "DB_DRIVER_CLASS=org.h2.Driver");
    PrintStream err = System.err;
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    try {
      System.setErr(new PrintStream(buf, true, StandardCharsets.UTF_8));
      assertThatThrownBy(() -> run(options(null, "", p, null, false)))
          .hasMessageContaining(p + ": no url")
          .hasMessageContaining(DemoSetupException.PROPS_README);
    } finally {
      System.setErr(err);
    }
    // E15 for the old keys comes first
    assertThat(buf.toString(StandardCharsets.UTF_8))
        .contains("WARNING: " + p + ": unknown key 'DB_DRIVER_CLASS'")
        .contains("WARNING: " + p + ": unknown key 'DB_URL'");
  }

  @Test
  void e15UnknownKeyRuns() throws Exception {
    Path p = props("url=jdbc:h2:mem:e15", "conection.x=1");
    PrintStream err = System.err;
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    DemoDatabase db;
    try {
      System.setErr(new PrintStream(buf, true, StandardCharsets.UTF_8));
      db = run(options(null, "", p, null, false));
    } finally {
      System.setErr(err);
    }
    assertThat(buf.toString(StandardCharsets.UTF_8))
        .contains("unknown key 'conection.x', ignored. Known keys: url, user, connection.<name>");
    assertThat(db.getServer()).isEqualTo(DbServer.H2);
    DemoTestSupport.close(db.getConnection());
  }

  @Test
  void schemaFileForAnUnknownDatabase() throws Exception {
    // The steps for a database the demo doesn't know: -d the closest
    // server, edit the schema, run it with --schema and -p.
    List<Path> files = new DemoDump(DbServer.HSQLDB, DemoDataset.of(""), dir).write();
    Path schema = files.get(0);
    Files.writeString(schema, Files.readString(schema).replace("VARCHAR(2000)", "VARCHAR(3000)"));
    Path p = props("url=jdbc:hsqldb:mem:schematest");
    DemoDatabase db = run(options(null, "", p, schema, false));
    assertThat(db.getServer()).isEqualTo(DbServer.HSQLDB);
    Connection conn = db.getConnection();
    assertThat(DemoTables.read(conn, false).get("supplier_data")).hasSize(8);
    assertThat(DemoDatabase.nextKey(conn, "part_data_seq")).isEqualTo(1000);
    DemoTestSupport.close(conn);
  }

  @Test
  void schemaErrors() throws Exception {
    Path schema = dir.resolve("bad.sql");
    Files.writeString(schema, "-- seesaw-demo nextvalue: x\n");
    Path p = props("url=jdbc:h2:mem:schemaerr");
    assertThatThrownBy(() -> run(options(null, "", p, schema, false)))
        .hasMessageContaining("bad.sql:1: unknown '-- seesaw-demo' line: nextvalue: x");
    Files.writeString(schema, "CREATE TABLE x (a INTEGER);\nCREATE TABEL y (a INTEGER);\n");
    assertThatThrownBy(() -> run(options(null, "", p, schema, false)))
        .hasMessageContaining("bad.sql:2: the database refused a schema statement")
        .hasMessageContaining("CREATE TABEL y");
  }
}
// vi: sw=2 ts=8
