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

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.utils.Globals;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every dataset loads on every embedded server with the same rows as on H2.
 */
class DemoLoadTest {
  private static final List<DbServer> EMBEDDED
      = List.of(DbServer.H2, DbServer.HSQLDB, DbServer.DERBY);

  @BeforeAll
  static void setup() {
    DemoTestSupport.globals();
  }

  @Test
  void everyDatasetOnEveryEmbeddedServer() throws SQLException {
    for (DemoDataset dataset : DemoDataset.available()) {
      if (dataset.name().startsWith("test-"))
        continue;
      Map<String, List<String>> h2 = null;
      for (DbServer server : EMBEDDED) {
        DemoDatabase db = DemoTestSupport.load(server, dataset);
        Connection conn = db.getConnection();
        assertThat(db.getServer()).isEqualTo(server);
        // A server that keeps no fraction of a second for TIME: Derby
        Map<String, List<String>> exact = DemoTables.read(conn, false);
        Map<String, List<String>> seconds = DemoTables.read(conn, true);
        if (h2 == null) {
          h2 = exact;
          assertThat(h2.get("supplier_data")).as(dataset + " suppliers").isNotEmpty();
          assertThat(h2.get("base_test_data")).as(dataset + " components").isNotEmpty();
          assertThat(String.join("\n", h2.get("base_test_data"))).contains("bytes:");
          continue;
        }
        if (server == DbServer.DERBY) {
          Map<String, List<String>> h2Seconds = DemoTestSupport.read(DbServer.H2, dataset, true);
          assertThat(diff(h2Seconds, seconds)).as(dataset + " on " + server).isEmpty();
        } else {
          assertThat(diff(h2, exact)).as(dataset + " on " + server).isEmpty();
        }
        DemoTestSupport.close(conn);
      }
    }
  }

  /** @return the rows that differ, as "expected" and "actual" lines */
  static List<String> diff(Map<String, List<String>> expected, Map<String, List<String>> actual) {
    List<String> out = new java.util.ArrayList<>();
    for (String table : expected.keySet()) {
      List<String> e = expected.get(table);
      List<String> a = actual.getOrDefault(table, List.of());
      for (int i = 0; i < Math.max(e.size(), a.size()); i++) {
        String x = i < e.size() ? e.get(i) : "(none)";
        String y = i < a.size() ? a.get(i) : "(none)";
        if (!x.equals(y))
          out.add(table + "\n  expected " + x + "\n  actual   " + y);
      }
    }
    return out;
  }

  @Test
  void nextKeyStartsAt1000() throws SQLException {
    for (DbServer server : EMBEDDED) {
      DemoDatabase db = DemoTestSupport.load(server, DemoDataset.of(DemoDataset.UNNAMED));
      Connection conn = db.getConnection();
      assertThat(DemoDatabase.nextKey(conn, "supplier_data_seq")).as("" + server).isEqualTo(1000);
      assertThat(DemoDatabase.nextKey(conn, "supplier_data_seq")).as("" + server).isEqualTo(1001);
      assertThat(DemoDatabase.nextKey(conn, "base_test_seq")).as("" + server).isEqualTo(1000);
      DemoTestSupport.close(conn);
    }
  }

  @Test
  void loadingTwiceDropsTheOldTables() throws SQLException {
    for (DbServer server : EMBEDDED) {
      DemoDatabase db = DemoTestSupport.load(server, DemoDataset.of(DemoDataset.UNNAMED));
      Connection first = db.getConnection();
      try (Statement stmt = first.createStatement()) {
        stmt.executeUpdate("DELETE FROM supplier_part_data");
      }
      DemoDatabase again = DemoTestSupport.load(server, DemoDataset.of(DemoDataset.UNNAMED));
      assertThat(DemoTables.read(again.getConnection(), true).get("supplier_part_data"))
          .as("" + server).isNotEmpty();
      DemoTestSupport.close(first);
      DemoTestSupport.close(again.getConnection());
    }
  }

  @Test
  void collectionModelFollowsTheColumnType() {
    for (DbServer server : EMBEDDED) {
      DemoTestSupport.load(server, DemoDataset.of(DemoDataset.UNNAMED));
      @SuppressWarnings("unchecked")
      var model = ((java.util.function.Supplier<Object>)MainClass.globalHints
                   .get("collectionModel")).get();
      assertThat(model.getClass().getSimpleName()).as("" + server)
          .isEqualTo(server.hasArrays() ? "DbArray" : "DbStringCollection");
    }
    assertThat(Globals.getOption(MainClass.LoadDemoImages.class)).isNotNull();
  }
}
// vi: sw=2 ts=8
