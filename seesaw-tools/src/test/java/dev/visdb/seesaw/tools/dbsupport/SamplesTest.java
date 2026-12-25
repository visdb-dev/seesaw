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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.openide.util.lookup.Lookups;

import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link Samples} names every contrib/dbsupport sample's creator, and only
 * those; and the databases with a creator in the seesaw jar.
 */
class SamplesTest {
  /** seesaw-tools runs its tests in its own directory. */
  private static final Path SAMPLES
      = Path.of("../contrib/dbsupport/src/main/java", Samples.PACKAGE.replace('.', '/'));

  @Test
  void matchesContrib() throws IOException {
    Set<String> ids;
    try (Stream<Path> dirs = Files.list(SAMPLES)) {
      ids = dirs.filter(Files::isDirectory).map(p -> p.getFileName().toString())
          .collect(Collectors.toSet());
    }
    assertThat(Samples.ids()).containsExactlyInAnyOrderElementsOf(ids);
    for (String id : ids) {
      String cls = Samples.creator(id);
      Path src = Path.of("../contrib/dbsupport/src/main/java", cls.replace('.', '/') + ".java");
      assertThat(src).as(id).exists();
    }
    assertThat(Samples.creator("h2")).isNull();
    assertThat(Samples.creator(null)).isNull();
  }

  /** H2's creator is registered under its product name, the others under their id. */
  @Test
  void matchesSeesawJar() {
    for (String id : Samples.builtInIds()) {
      assertThat(Samples.isBuiltIn(id)).as(id).isTrue();
      assertThat(Lookups.forPath(DbSupportFactory.DBSUPPORT_PATH + (id.equals("h2") ? "H2" : id))
                     .lookupAll(DbSupportCreator.class))
          .as(id).anyMatch(c -> c.getClass().getPackage() == DbSupportFactory.class.getPackage());
    }
    for (String id : Samples.ids())
      assertThat(Samples.isBuiltIn(id)).as(id).isFalse();
    assertThat(Samples.isBuiltIn(null)).isFalse();
  }
}
// vi: sw=2 ts=8
