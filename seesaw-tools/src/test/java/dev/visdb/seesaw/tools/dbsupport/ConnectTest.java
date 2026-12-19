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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The properties file: known keys, a WARNING for any other, no password. */
class ConnectTest {
  @TempDir
  Path dir;

  private Connect connect(String... lines) throws Exception {
    Path p = dir.resolve("c.properties");
    Files.write(p, List.of(lines));
    CommandLine cl = new CommandLine("t", "test", Connect.OPTIONS, List.of());
    cl.parse(new String[] {"--props", p.toString(), "--no-password"});
    return Connect.from(cl);
  }

  @Test
  void unknownKeyWarns() throws Exception {
    PrintStream err = System.err;
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    Connect c;
    try {
      System.setErr(new PrintStream(buf, true, StandardCharsets.UTF_8));
      c = connect("url=jdbc:h2:mem:c", "user=sa", "conection.x=1", "connection.y=2");
    } finally {
      System.setErr(err);
    }
    assertThat(buf.toString(StandardCharsets.UTF_8))
        .contains("WARNING: ")
        .contains("unknown key 'conection.x', ignored. Known keys: url, user, connection.<name>")
        .contains(Connect.PROPS_README)
        .doesNotContain("'connection.y'");
    assertThat(c.driverProperties()).containsOnlyKeys("y");
    assertThat(c.url()).isEqualTo("jdbc:h2:mem:c");
  }

  @Test
  void passwordRefused() {
    assertThatThrownBy(() -> connect("url=jdbc:h2:mem:c", "password=x"))
        .hasMessageContaining(Connect.PASSWORD_ENV);
    assertThat(Connect.PASSWORD_ENV).isEqualTo("SEESAW_DB_PASSWORD");
  }

  @Test
  void noUrl() {
    assertThatThrownBy(() -> connect("DB_URL=jdbc:h2:mem:c"))
        .hasMessageContaining("no url").hasMessageContaining(Connect.PROPS_README);
  }
}
// vi: sw=2 ts=8
