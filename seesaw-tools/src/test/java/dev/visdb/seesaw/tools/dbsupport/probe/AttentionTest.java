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
package dev.visdb.seesaw.tools.dbsupport.probe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Attention items from the saved probe results.
 */
class AttentionTest {
  private static final Path RESULTS = Path.of("../contrib/dbsupport/probe-results");

  /** The saved result for the database's newest version, as the README table lists. */
  private static final Map<String, String> NEWEST = Map.of(
      "postgresql", "17.12_42.7.15", "h2", "2.5.252_2.5.252",
      "sqlserver", "16.00.4335_13.6.3.0", "mysql", "8.4.13_26.10.0",
      "oracle", "23.26.4.0.0_23.26.4.0.0");

  private static List<Attention.Item> items(String db) throws Exception {
    return Attention.of(Facts.read(RESULTS.resolve(db).resolve(NEWEST.get(db) + ".json")));
  }

  private static List<String> hints(String db) throws Exception {
    return items(db).stream().map(Attention.Item::hint).toList();
  }

  @Test
  void savedResults() throws Exception {
    assertThat(hints("postgresql")).containsExactly("Primary key");
    assertThat(hints("h2")).isEmpty();
    assertThat(hints("sqlserver")).containsExactly("Row numbers", "JdbcRowSet");
    assertThat(hints("mysql")).containsExactly("Column digits");
    // Saved with oracle.jdbc.J2EE13Compliant=true, as OracleDbSupport requires.
    assertThat(hints("oracle")).containsExactly("Date and time text", "Column types",
                                                "Primary key", "Inserted row");
  }

  /** Oracle with J2EE13Compliant off: getObject returns oracle.sql classes. */
  @Test
  void vendorClasses() throws Exception {
    Path json = Path.of(AttentionTest.class.getResource("oracle-j2ee13-off.json").toURI());
    List<Attention.Item> items = Attention.of(Facts.read(json));
    assertThat(items.stream().map(Attention.Item::hint).toList())
        .containsExactly("Date and time text", "Column types", "Vendor classes");
    assertThat(items.get(2).text()).contains("oracle.jdbc.J2EE13Compliant=true");
  }

  /** An older file says "ok"; it reads "ran", or "attention". */
  @Test
  void status() throws Exception {
    try (Stream<Path> s = Files.list(RESULTS.resolve("h2"))) {
      Facts f = Facts.read(s.filter(p -> p.toString().endsWith(".json")).findFirst()
                               .orElseThrow());
      assertThat(Attention.status(f, "P1")).isEqualTo("ran");
      assertThat(Attention.status(f, "P7")).isEqualTo("ran");
    }
  }

  /** Every hint has its README section. */
  @Test
  void readmeHasEveryHint() throws Exception {
    String readme = Files.readString(Path.of("README.md"));
    try (Stream<Path> s = Files.walk(RESULTS)) {
      for (Path p : s.filter(x -> x.toString().endsWith(".json")).toList()) {
        for (Attention.Item i : Attention.of(Facts.read(p)))
          assertThat(readme).as(p + " " + i).contains("### " + i.section() + "\n");
      }
    }
    for (String h : List.of("Check errors", "Unordered order"))
      assertThat(readme).contains("### Fix: " + h + "\n");
  }
}
// vi: sw=2 ts=8
