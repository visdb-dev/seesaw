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

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every dataset loads on a database server with the same rows as on H2.
 * Runs only with {@code -Ddemo.servers=mysql=FILE,mariadb=FILE,...}, each
 * FILE a connection properties file; the password is in SEESAW_DB_PASSWORD.
 * The weekly server workflow runs it against Docker containers.
 */
@EnabledIfSystemProperty(named = "demo.servers", matches = ".+")
class DemoServerTest {
  @BeforeAll
  static void setup() {
    DemoTestSupport.globals();
  }

  static Map<DbServer, String> servers() {
    Map<DbServer, String> map = new LinkedHashMap<>();
    for (String entry : System.getProperty("demo.servers").split(",")) {
      String[] kv = entry.split("=", 2);
      map.put(DbServer.forName(kv[0].strip()).orElseThrow(), kv[1].strip());
    }
    return map;
  }

  @Test
  void everyDatasetOnEachServer() throws SQLException {
    for (Map.Entry<DbServer, String> e : servers().entrySet()) {
      DbServer server = e.getKey();
      for (DemoDataset dataset : DemoDataset.available()) {
        if (dataset.name().startsWith("test-"))
          continue;
        Map<String, List<String>> h2 = DemoTestSupport.read(DbServer.H2, dataset, false);
        DemoDatabase db = new DemoDatabase(
            DemoTestSupport.options(server, dataset, e.getValue(), null, false));
        db.run();
        Connection conn = db.getConnection();
        try {
          assertThat(db.getServer()).isEqualTo(server);
          assertThat(DemoDbSupport.isBase(db.getDbSupport())).as(server + " DbSupport").isFalse();
          assertThat(DemoLoadTest.diff(h2, DemoTables.read(conn, false)))
              .as(dataset + " on " + server).isEmpty();
          assertThat(DemoDatabase.nextKey(conn, "part_data_seq")).isEqualTo(1000);
          assertThat(DemoDatabase.nextKey(conn, "part_data_seq")).isEqualTo(1001);

          // The -d scripts load the same rows, images aside.
          Path out = Files.createTempDirectory("demo-dump");
          List<Path> files = new DemoDump(server, dataset, out).write();
          DemoLoader loader = new DemoLoader(conn, true, false);
          for (Path p : files) {
            try (Reader in = Files.newBufferedReader(p)) {
              loader.runSchema(DemoSchema.read(p.getFileName().toString(), in));
            }
          }
          assertThat(DemoLoadTest.diff(DemoDumpTest.withoutImages(h2),
                                       DemoDumpTest.withoutImages(DemoTables.read(conn, false))))
              .as("dump " + dataset + " on " + server).isEmpty();
        } catch (IOException ex) {
          throw new AssertionError(ex);
        } finally {
          DemoTestSupport.close(conn);
        }
      }
    }
  }
}
// vi: sw=2 ts=8
