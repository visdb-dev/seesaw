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

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scripts {@code -d} writes load the same rows as the demo's loader,
 * images aside, on every embedded server and for every dataset.
 */
class DemoDumpTest {
  @TempDir
  Path dir;

  @BeforeAll
  static void setup() {
    DemoTestSupport.globals();
  }

  private static String scratchUrl(DbServer server) {
    return switch (server) {
      case H2 -> "jdbc:h2:mem:dumptest";
      case HSQLDB -> "jdbc:hsqldb:mem:dumptest";
      case DERBY -> "jdbc:derby:memory:dumptest;create=true";
      default -> throw new IllegalArgumentException(server.toString());
    };
  }

  @Test
  void dumpLoadsTheSameRows() throws Exception {
    for (DemoDataset dataset : DemoDataset.available()) {
      if (dataset.name().startsWith("test-"))
        continue;
      for (DbServer server : List.of(DbServer.H2, DbServer.HSQLDB, DbServer.DERBY)) {
        Map<String, List<String>> loaded = withoutImages(
            DemoTestSupport.read(server, dataset, false));
        Path out = Files.createDirectories(dir.resolve(dataset.name() + "-" + server.cmdName()));
        DemoDump dump = new DemoDump(server, dataset, out);
        List<Path> files = dump.write();
        assertThat(files.stream().map(p -> p.getFileName().toString()).toList())
            .isEqualTo(dump.fileNames());
        try (Connection conn = DriverManager.getConnection(scratchUrl(server))) {
          DemoLoader loader = new DemoLoader(conn, true, false);
          // the schema and the data groups; not the H2 FILE_READ script
          for (Path p : files.subList(0, 1 + DemoScript.Group.values().length)) {
            try (Reader in = Files.newBufferedReader(p)) {
              loader.runSchema(DemoSchema.read(p.getFileName().toString(), in));
            }
          }
          Map<String, List<String>> dumped = withoutImages(DemoTables.read(conn, false));
          assertThat(DemoLoadTest.diff(loaded, dumped)).as(dataset + " " + server).isEmpty();
        }
      }
    }
  }

  @Test
  void names() {
    DemoDataset unnamed = DemoDataset.of(DemoDataset.UNNAMED);
    assertThat(new DemoDump(DbServer.MARIADB, unnamed, dir).fileNames()).containsExactly(
        "dump.mariadb.schema.sql", "dump.mariadb.suppliers_and_parts.sql",
        "dump.mariadb.components.sql");
    assertThat(new DemoDump(DbServer.H2, DemoDataset.of("html-inline"), dir).fileNames())
        .containsExactly("dump.h2.schema.sql", "dump.html-inline.h2.suppliers_and_parts.sql",
                         "dump.html-inline.h2.components.sql",
                         "dump.html-inline.h2.components_load_blobs.sql");
  }

  @Test
  void literals() {
    DemoDataset unnamed = DemoDataset.of(DemoDataset.UNNAMED);
    DemoDump mysql = new DemoDump(DbServer.MYSQL, unnamed, dir);
    DemoDump pg = new DemoDump(DbServer.POSTGRESQL, unnamed, dir);
    DemoDump derby = new DemoDump(DbServer.DERBY, unnamed, dir);
    assertThat(mysql.literal(null, null, "INTEGER ARRAY", "{1,2,3}")).isEqualTo("'1,2,3'");
    assertThat(pg.literal(null, null, "INTEGER ARRAY", "{1,2,3}")).isEqualTo("ARRAY[1,2,3]");
    assertThat(pg.literal(null, null, "INTEGER ARRAY", "{}")).isEqualTo("'{}'");
    assertThat(mysql.literal(null, null, "VARCHAR(10)", "a\\'b")).isEqualTo("'a\\\\''b'");
    assertThat(pg.literal(null, null, "VARCHAR(10)", "a\\'b")).isEqualTo("'a\\''b'");
    assertThat(derby.literal(null, null, "TIME(3)", "08:24:30.178")).isEqualTo("'08:24:30'");
    assertThat(pg.literal(null, null, "TIME(3)", "08:24:30.178"))
        .isEqualTo("TIME '08:24:30.178'");
    assertThat(pg.literal(null, null, "DATE", null)).isEqualTo("NULL");
  }

  static Map<String, List<String>> withoutImages(Map<String, List<String>> tables) {
    tables.replaceAll((t, rows) -> {
      List<String> list = new ArrayList<>();
      for (String row : rows)
        list.add(row.replaceAll("ss_image=[^|]*\\| ", ""));
      return list;
    });
    return tables;
  }

}
// vi: sw=2 ts=8
