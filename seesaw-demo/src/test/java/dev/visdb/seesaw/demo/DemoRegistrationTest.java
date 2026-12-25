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
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportCreator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The demo registers the contrib Derby sample in its resources, at position
 * 5000. The other databases have a creator in the seesaw jar and must have
 * no demo entry: built-in creators are unpositioned and sort after the
 * demo's.
 */
class DemoRegistrationTest {
  private static final String DIR = "META-INF/namedservices/SS/DbSupport/";
  private static final String FILE = DbSupportCreator.class.getName();

  @Test
  void demoEntries() throws Exception {
    for (DbServer server : DbServer.values()) {
      String id = server.cmdName();
      // H2's built-in creator is under its product name.
      List<URL> urls = Collections.list(getClass().getClassLoader()
          .getResources(DIR + (server == DbServer.H2 ? "H2" : id) + "/" + FILE));
      List<URL> demo = urls.stream().filter(u -> u.toString().contains("seesaw-demo")).toList();
      assertThat(urls).as("registered for " + id).hasSize(1);
      if (server != DbServer.DERBY) {
        assertThat(demo).as(id + " is built in: delete the demo's entry").isEmpty();
        continue;
      }
      assertThat(demo).as("demo entry for " + id).hasSize(1);
      String text = read(demo.get(0));
      assertThat(text).contains("#position=5000");
      String className = text.lines().findFirst().orElseThrow().strip();
      assertThat(className).startsWith("dev.visdb.seesaw.contrib.dbsupport." + id + ".");
      assertThat(DbSupportCreator.class.isAssignableFrom(Class.forName(className)))
          .as(className).isTrue();
    }
  }

  private static String read(URL url) throws IOException {
    try (InputStream in = url.openStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
// vi: sw=2 ts=8
