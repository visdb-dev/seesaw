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

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** DerbyJavaCheck: reads the Java version of Derby's driver class. */
class DerbyJavaCheckTest {
  private static final String URL = "jdbc:derby:memory:x;create=true";

  /** A class loader whose Derby driver class is built for this class file version. */
  private static ClassLoader derby(int major) {
    return new ClassLoader(null) {
      @Override
      public InputStream getResourceAsStream(String name) {
        if (!name.equals("org/apache/derby/iapi/jdbc/AutoloadedDriver.class"))
          return null;
        return new ByteArrayInputStream(new byte[] {
          (byte)0xca, (byte)0xfe, (byte)0xba, (byte)0xbe, 0, 0, 0, (byte)major });
      }
    };
  }

  @Test
  void newerDerbyOnOlderJava() {
    assertThat(DerbyJavaCheck.problem(URL, derby(65), 17))
        .contains("built for Java 21", "this is Java 17", "10.16.1.1",
                  DerbyJavaCheck.README);
  }

  @Test
  void derbyForThisJava() {
    assertThat(DerbyJavaCheck.problem(URL, derby(61), 17)).isNull();
    assertThat(DerbyJavaCheck.problem(URL, derby(65), 21)).isNull();
  }

  @Test
  void noDerbyOrNotDerby() {
    assertThat(DerbyJavaCheck.problem(URL, new ClassLoader(null) { }, 17)).isNull();
    assertThat(DerbyJavaCheck.problem("jdbc:h2:mem:x", derby(65), 17)).isNull();
    assertThat(DerbyJavaCheck.problem(null, derby(65), 17)).isNull();
  }

  @Test
  void derbyOnTheClasspath() {
    // The build picks a Derby this Java runs (profile derby-jdk17)
    int needs = DerbyJavaCheck.javaFor(DerbyJavaCheck.class.getClassLoader());
    assertThat(needs)
        .as("Java version of the Derby on the classpath; is profile derby-jdk17 off?")
        .isBetween(17, Runtime.version().feature());
  }
}
// vi: sw=2 ts=8
