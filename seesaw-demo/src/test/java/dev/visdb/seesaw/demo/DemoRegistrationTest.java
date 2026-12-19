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
 * The demo registers the contrib DbSupport samples in its resources. Each
 * entry names a sample creator that exists, at position 5000. An id that
 * has a creator registered elsewhere, such as one promoted into the seesaw
 * jar, must lose its demo entry: built-in creators are unpositioned and
 * sort after the demo's.
 */
class DemoRegistrationTest {
  private static final String DIR = "META-INF/namedservices/SS/DbSupport/";
  private static final String FILE = DbSupportCreator.class.getName();

  @Test
  void demoEntries() throws Exception {
    for (DbServer server : DbServer.values()) {
      String id = server.cmdName();
      List<URL> urls = Collections.list(getClass().getClassLoader()
                                        .getResources(DIR + id + "/" + FILE));
      List<URL> demo = urls.stream().filter(u -> u.toString().contains("seesaw-demo")).toList();
      if (server == DbServer.H2) {
        assertThat(demo).as("the demo registers nothing for h2, built in").isEmpty();
        continue;
      }
      assertThat(demo).as("demo entry for " + id).hasSize(1);
      assertThat(urls).as(id + " is registered outside the demo: delete the demo's entry")
          .hasSize(1);
      String text = read(demo.get(0));
      assertThat(text).contains("#position=5000");
      String className = text.lines().findFirst().orElseThrow().strip();
      assertThat(className).startsWith("dev.visdb.seesaw.contrib.dbsupport.samples." + id + ".");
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
