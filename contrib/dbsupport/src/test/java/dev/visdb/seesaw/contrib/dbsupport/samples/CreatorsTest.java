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
package dev.visdb.seesaw.contrib.dbsupport.samples;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.contrib.dbsupport.samples.derby.DerbyDbSupport;
import dev.visdb.seesaw.contrib.dbsupport.samples.derby.DerbyDbSupportCreator;
import dev.visdb.seesaw.contrib.dbsupport.samples.hsqldb.HsqldbDbSupport;
import dev.visdb.seesaw.contrib.dbsupport.samples.hsqldb.HsqldbDbSupportCreator;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The sample creators' "is this my database, which version" rules, with
 * stub metadata; no database. Runs in the normal build.
 */
class CreatorsTest {
  private static final String HSQLDB = "HSQL Database Engine";
  private static final String DERBY = "Apache Derby";

  /** Metadata that answers only the product and version questions. */
  private static DatabaseMetaData meta(String product, int major, int minor) {
    return (DatabaseMetaData)Proxy.newProxyInstance(
        CreatorsTest.class.getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
        (p, m, a) -> switch (m.getName()) {
          case "getDatabaseProductName" -> product;
          case "getDatabaseProductVersion" -> major + "." + minor + ".0";
          case "getDatabaseMajorVersion" -> major;
          case "getDatabaseMinorVersion" -> minor;
          default -> throw new UnsupportedOperationException(m.getName());
        });
  }

  /** The creators only pass the connection on; nothing calls it. */
  private static final Connection CONN = (Connection)Proxy.newProxyInstance(
      CreatorsTest.class.getClassLoader(), new Class<?>[] {Connection.class},
      (p, m, a) -> {
        throw new UnsupportedOperationException(m.getName());
      });

  private static DbSupport create(DbSupportCreator c, String product, int major, int minor) {
    return c.create(CONN, meta(product, major, minor));
  }

  @Test
  void hsqldb() {
    DbSupportCreator c = new HsqldbDbSupportCreator();
    assertThat(create(c, HSQLDB, 2, 7)).isInstanceOf(HsqldbDbSupport.class);
    // Newer, any major: accepted (with an INFO line).
    assertThat(create(c, HSQLDB, 2, 8)).isInstanceOf(HsqldbDbSupport.class);
    assertThat(create(c, HSQLDB, 3, 0)).isInstanceOf(HsqldbDbSupport.class);
    // Older than the constants: null (with a WARNING).
    assertThat(create(c, HSQLDB, 2, 6)).isNull();
    assertThat(create(c, HSQLDB, 1, 8)).isNull();
    // Not HSQLDB.
    assertThat(create(c, "H2", 2, 7)).isNull();
    assertThat(create(c, DERBY, 10, 16)).isNull();
  }

  @Test
  void derby() {
    DbSupportCreator c = new DerbyDbSupportCreator();
    assertThat(create(c, DERBY, 10, 16)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(c, DERBY, 10, 17)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(c, DERBY, 11, 0)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(c, DERBY, 10, 15)).isNull();
    assertThat(create(c, "H2", 10, 16)).isNull();
    assertThat(create(c, HSQLDB, 2, 7)).isNull();
  }

  /** Every saved probe result for a sample's database is a version its creator accepts. */
  @Test
  void probedVersionsAccepted() throws Exception {
    record Sample(String id, DbSupportCreator creator, Class<?> dbSupport) {}
    Pattern field = Pattern.compile("\"db\\.(productName|majorVersion|minorVersion)\" : \"?([^\",]+)");
    for (Sample s : List.of(new Sample("hsqldb", new HsqldbDbSupportCreator(),
                                       HsqldbDbSupport.class),
                            new Sample("derby", new DerbyDbSupportCreator(),
                                       DerbyDbSupport.class))) {
      List<Path> results = new ArrayList<>();
      try (Stream<Path> files = Files.list(Path.of("probe-results", s.id()))) {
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
}
// vi: sw=2 ts=8
