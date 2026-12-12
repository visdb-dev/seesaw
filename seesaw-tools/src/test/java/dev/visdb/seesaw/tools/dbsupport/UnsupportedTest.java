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
package dev.visdb.seesaw.tools.dbsupport;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.visdb.seesaw.tools.dbsupport.probe.DbSupportProbe;
import dev.visdb.seesaw.tools.dbsupport.verify.DbSupportVerify;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The probe and the verifier stop on an unsupported database. A fake
 * driver, {@code jdbc:fake-sqlserver:}, hands out H2 connections whose
 * metadata says "Microsoft SQL Server".
 */
class UnsupportedTest {
  private static final String URL = "jdbc:fake-sqlserver:";
  private static final String PRODUCT = "Microsoft SQL Server";
  private static Driver driver;

  @TempDir
  Path tmp;

  private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
  private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

  @BeforeAll
  static void register() throws SQLException {
    driver = new FakeSqlServer();
    DriverManager.registerDriver(driver);
  }

  @AfterAll
  static void deregister() throws SQLException {
    DriverManager.deregisterDriver(driver);
  }

  private PrintStream out() {
    return new PrintStream(outBytes, true, StandardCharsets.UTF_8);
  }

  private PrintStream err() {
    return new PrintStream(errBytes, true, StandardCharsets.UTF_8);
  }

  @Test
  void message() {
    assertThat(Unsupported.message("sqlserver", PRODUCT))
        .isEqualTo("SeeSaw doesn't support Microsoft SQL Server; see"
                   + " https://github.com/visdb-dev/seesaw/issues/105"
                   + " and comment there if you need it");
    assertThat(Unsupported.message("sqlite", "SQLite")).contains("issues/113");
    assertThat(Unsupported.message("duckdb", "DuckDB")).contains("issues/114");
    assertThat(Unsupported.message("h2", "H2")).isNull();
    assertThat(Unsupported.message(null, "Something")).isNull();
  }

  @Test
  void probeStops() throws Exception {
    Path out = tmp.resolve("p");
    int status = DbSupportProbe.run(new String[] {"--url", URL, "--user", "sa",
                                                  "--no-password", "--out", out.toString()},
                                    out(), err());
    String err = errBytes.toString(StandardCharsets.UTF_8);
    assertThat(status).as(err).isEqualTo(Unsupported.EXIT);
    assertThat(err).contains("DbSupportProbe: SeeSaw doesn't support Microsoft SQL Server",
                             "issues/105");
    String md = Files.readString(out.resolve("report.md"));
    assertThat(md).contains("**P0**: SeeSaw doesn't support Microsoft SQL Server",
                            "README.md#fix-unsupported-database",
                            "| Database id | sqlserver |")
        .doesNotContain("### P1");
    assertThat(out.resolve("facts.json")).exists();
    try (var files = Files.list(out)) {
      assertThat(files.map(p -> p.getFileName().toString()))
          .containsExactlyInAnyOrder("facts.json", "report.md", "probe.log");
    }
    // No SSPROBE_ tables were made.
    try (Connection c = DriverManager.getConnection(URL, "sa", "");
         var rs = c.getMetaData().getTables(null, null, ProbeTables.PREFIX + "%", null)) {
      assertThat(rs.next()).isFalse();
    }
  }

  @Test
  void verifyStops() {
    int status = DbSupportVerify.run(new String[] {"--url", URL, "--user", "sa",
                                                   "--no-password", "--out",
                                                   tmp.resolve("v").toString()},
                                     out(), err());
    String err = errBytes.toString(StandardCharsets.UTF_8);
    assertThat(status).as(err).isEqualTo(Unsupported.EXIT);
    assertThat(err).contains("DbSupportVerify: SeeSaw doesn't support Microsoft SQL Server",
                             "issues/105");
    assertThat(tmp.resolve("v")).doesNotExist();
  }

  /** H2 in memory, but its metadata says SQL Server. */
  private static final class FakeSqlServer implements Driver {
    private static final String H2 = "jdbc:h2:mem:fakesqlserver;DB_CLOSE_DELAY=-1";

    @Override
    public Connection connect(String url, Properties info) throws SQLException {
      if (!acceptsURL(url))
        return null;
      Connection real = DriverManager.getConnection(H2, info);
      DatabaseMetaData realMd = real.getMetaData();
      DatabaseMetaData md = (DatabaseMetaData)Proxy.newProxyInstance(
          getClass().getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
          (p, m, a) -> switch (m.getName()) {
            case "getDatabaseProductName" -> PRODUCT;
            case "getConnection" -> p;
            default -> invoke(realMd, m, a);
          });
      return (Connection)Proxy.newProxyInstance(
          getClass().getClassLoader(), new Class<?>[] {Connection.class},
          (p, m, a) -> m.getName().equals("getMetaData") ? md : invoke(real, m, a));
    }

    private static Object invoke(Object target, java.lang.reflect.Method m, Object[] a)
        throws Throwable {
      try {
        return m.invoke(target, a);
      } catch (InvocationTargetException ex) {
        throw ex.getCause();
      }
    }

    @Override
    public boolean acceptsURL(String url) {
      return url.startsWith(URL);
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
      return new DriverPropertyInfo[0];
    }

    @Override
    public int getMajorVersion() {
      return 1;
    }

    @Override
    public int getMinorVersion() {
      return 0;
    }

    @Override
    public boolean jdbcCompliant() {
      return false;
    }

    @Override
    public Logger getParentLogger() {
      return Logger.getLogger("fake");
    }
  }
}
// vi: sw=2 ts=8
