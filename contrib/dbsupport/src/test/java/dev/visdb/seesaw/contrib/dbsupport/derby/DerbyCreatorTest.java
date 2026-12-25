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
package dev.visdb.seesaw.contrib.dbsupport.derby;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.DbSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Derby sample creator's "is this my database, which version" rules and
 * its lost edits ERROR, with stub metadata; no database. Runs in the normal
 * build.
 */
class DerbyCreatorTest {
  private static final String DERBY = "Apache Derby";

  /** Only kept by the DbSupport; never used. */
  private static final Connection CONN = (Connection)Proxy.newProxyInstance(
      DerbyCreatorTest.class.getClassLoader(), new Class<?>[] {Connection.class},
      (p, m, a) -> { throw new UnsupportedOperationException(m.getName()); });

  /** Ask the creator, with metadata that answers only the product and version questions. */
  private static DbSupport create(String product, String version, int major, int minor) {
    DatabaseMetaData meta = (DatabaseMetaData)Proxy.newProxyInstance(
        DerbyCreatorTest.class.getClassLoader(), new Class<?>[] {DatabaseMetaData.class},
        (p, m, a) -> switch (m.getName()) {
          case "getDatabaseProductName" -> product;
          case "getDatabaseProductVersion" -> version;
          case "getDatabaseMajorVersion" -> major;
          case "getDatabaseMinorVersion" -> minor;
          default -> throw new UnsupportedOperationException(m.getName());
        });
    return new DerbyDbSupportCreator().create(CONN, meta);
  }

  private static DbSupport create(int major, int minor) {
    return create(DERBY, major + "." + minor + ".0.0", major, minor);
  }

  @Test
  void versions() {
    assertThat(create(10, 16)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(10, 17)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(11, 0)).isInstanceOf(DerbyDbSupport.class);
    assertThat(create(10, 15)).isInstanceOf(DerbyDbSupport.class);
    // MINIMUM to OLDEST: accepted with a WARNING.
    assertThat(create(10, 4)).isInstanceOf(DerbyDbSupport.class);
    assertThatThrownBy(() -> create(10, 3))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("MINIMUM 10.4")
        .hasMessageContaining("contrib/dbsupport/README.md#versions");
    assertThat(create("H2", "10.16", 10, 16)).isNull();
  }

  /** The ERROR reaches stderr, whatever the log configuration. */
  @Test
  void saysEditsCanBeLost() {
    PrintStream err = System.err;
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    System.setErr(new PrintStream(bytes, true));
    try {
      create(10, 17);
      create("H2", "10.16", 10, 16);
    } finally {
      System.setErr(err);
    }
    assertThat(bytes.toString().lines().filter(l -> l.startsWith("ERROR: ")).toList())
        .hasSize(1).first().asString()
        .contains("Apache Derby 10.17.0.0", "edits can be lost", "issues/129",
                  "contrib/dbsupport/README.md#derby");
  }

  /** Every saved probe result for Derby is a version the creator accepts. */
  @Test
  void probedVersionsAccepted() throws Exception {
    Pattern field = Pattern.compile("\"db\\.(majorVersion|minorVersion)\" : (\\d+)");
    List<Path> results;
    try (Stream<Path> files = Files.list(Path.of("probe-results/derby"))) {
      results = files.filter(f -> f.toString().endsWith(".json")).toList();
    }
    assertThat(results).isNotEmpty();
    for (Path json : results) {
      int major = -1;
      int minor = -1;
      Matcher m = field.matcher(Files.readString(json));
      while (m.find()) {
        if (m.group(1).equals("majorVersion"))
          major = Integer.parseInt(m.group(2));
        else
          minor = Integer.parseInt(m.group(2));
      }
      assertThat(create(major, minor)).as(json.toString()).isInstanceOf(DerbyDbSupport.class);
    }
  }
}
// vi: sw=2 ts=8
