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

  /** Reports show driver properties and -D options with secrets hidden. */
  @Test
  void reportText() throws Exception {
    Connect c = connect("url=jdbc:x://h/db?user=u&sslPassword=s1&ssl=true", "user=sa",
                        "connection.sslMode=disable", "connection.sslpassword=x",
                        "connection.trustStorePassword=y", "connection.apiToken=z");
    assertThat(c.driverPropertiesText())
        .isEqualTo("apiToken=***, sslMode=disable, sslpassword=***, trustStorePassword=***");
    assertThat(c.redactedUrl()).isEqualTo("jdbc:x://h/db?user=u&sslPassword=***&ssl=true");
    assertThat(connect("url=jdbc:h2:mem:c").driverPropertiesText()).isEqualTo("none");

    assertThat(Connect.jvmArgsText(" -Doracle.jdbc.J2EE13Compliant=true"
                                   + "  -Djavax.net.ssl.trustStorePassword=secret -Xmx1g -Dflag"))
        .isEqualTo("-Doracle.jdbc.J2EE13Compliant=true -Djavax.net.ssl.trustStorePassword=***"
                   + " -Xmx1g -Dflag");
    assertThat(Connect.jvmArgsText("")).isEqualTo("none");
    // Quoted, all or in part
    assertThat(Connect.jvmArgsText("\"-Dx.password=my secret pw\" -Xmx1g"))
        .isEqualTo("-Dx.password=*** -Xmx1g");
    assertThat(Connect.jvmArgsText("-Dx.password=\"my secret pw\" '-Dy.token=a \"b c'"))
        .isEqualTo("-Dx.password=*** -Dy.token=***");
    assertThat(Connect.jvmArgsText("\"-Dx.password=nospace\"")).isEqualTo("-Dx.password=***");
    // A URL as the value, and an agent's options
    assertThat(Connect.jvmArgsText("-Durl=jdbc:x://bob:S3cret@h/db -javaagent:a.jar=token=S3cret"))
        .isEqualTo("-Durl=jdbc:x://bob:***@h/db -javaagent:a.jar=token=***");
    assertThat(Connect.jvmArgsText("\"-Durl=jdbc:x://bob:S3 cret@h/my db\""))
        .isEqualTo("\"-Durl=jdbc:x://bob:***@h/my db\"");
    // Nothing secret: as given
    assertThat(Connect.jvmArgsText("\"-Da=b c\" -Dd='e f'")).isEqualTo("\"-Da=b c\" -Dd='e f'");
    assertThat(Connect.jvmArgsText("-Da=b \"-Dx.password=S3cret"))
        .isEqualTo("not shown, a quote is not closed");
    assertThat(Connect.jvmArgsText(null)).isEqualTo("unknown");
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
