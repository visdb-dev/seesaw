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
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Attention items from the saved probe results.
 */
class AttentionTest {
  private static final Path RESULTS = Path.of("../contrib/dbsupport/probe-results");

  private static List<Attention.Item> items(String db) throws Exception {
    try (Stream<Path> s = Files.list(RESULTS.resolve(db))) {
      Path json = s.filter(p -> p.toString().endsWith(".json")).findFirst().orElseThrow();
      return Attention.of(Facts.read(json));
    }
  }

  private static List<String> hints(String db) throws Exception {
    return items(db).stream().map(Attention.Item::hint).toList();
  }

  @Test
  void savedResults() throws Exception {
    assertThat(hints("postgresql")).isEmpty();
    assertThat(hints("h2")).containsExactly("Array element type");
    assertThat(hints("sqlserver")).containsExactly("Row numbers", "JdbcRowSet");
    assertThat(hints("mysql")).containsExactly("Column digits");
    assertThat(hints("oracle"))
        .containsExactly("Date and time text", "Column types", "Vendor classes");
    assertThat(items("oracle").get(2).text()).contains("oracle.jdbc.J2EE13Compliant=true");
  }

  /** An older file says "ok"; it reads "ran", or "attention". */
  @Test
  void status() throws Exception {
    try (Stream<Path> s = Files.list(RESULTS.resolve("h2"))) {
      Facts f = Facts.read(s.filter(p -> p.toString().endsWith(".json")).findFirst()
                               .orElseThrow());
      assertThat(Attention.status(f, "P1")).isEqualTo("ran");
      assertThat(Attention.status(f, "P2")).isEqualTo("attention");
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
