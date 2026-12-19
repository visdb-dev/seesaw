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
import java.io.InputStream;

/**
 * Derby 10.17 is built for a newer Java than 17: on an older Java its driver
 * class doesn't load, and DriverManager says only "No suitable driver
 * found". This finds that case so the error can say what to do.
 */
final class DerbyJavaCheck {
  /** The driver class that derby.jar registers with DriverManager. */
  private static final String DRIVER
      = "org/apache/derby/iapi/jdbc/AutoloadedDriver.class";

  /** Where building and running Derby on Java 17-20 is explained. */
  static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/"
        + "seesaw-tools/README.md#derby-on-java-17-20";

  private DerbyJavaCheck() {
  }

  /**
   * If the URL is Derby's and the Derby on the classpath needs a newer Java
   * than this one, say so.
   * @param url the JDBC URL
   * @return what is wrong and how to fix it, or null if that isn't the problem
   */
  static String problem(String url) {
    return problem(url, DerbyJavaCheck.class.getClassLoader(), Runtime.version().feature());
  }

  /**
   * {@link #problem(String)} with the class loader and the Java version
   * given, for tests.
   * @param url the JDBC URL
   * @param loader where to look for Derby
   * @param running the Java feature version, such as 17
   * @return what is wrong and how to fix it, or null
   */
  static String problem(String url, ClassLoader loader, int running) {
    if (url == null || !url.startsWith("jdbc:derby:"))
      return null;
    int needs = javaFor(loader);
    if (needs <= running)
      return null;
    return "The Derby on the classpath is built for Java " + needs
           + " or later, and this is Java " + running + ", so its JDBC driver didn't load."
           + " Run on JDK 21 or later, or use Derby 10.16.1.1 on JDK 17-20; a seesaw"
           + " build on JDK 17-20 picks 10.16.1.1 by itself. See " + README;
  }

  /**
   * @param loader where to look for Derby
   * @return the Java version Derby's driver class is built for; 0 if Derby
   *         isn't on the classpath or can't be read
   */
  static int javaFor(ClassLoader loader) {
    try (InputStream in = loader.getResourceAsStream(DRIVER)) {
      if (in == null)
        return 0;
      byte[] head = in.readNBytes(8);
      if (head.length < 8)
        return 0;
      int major = ((head[6] & 0xff) << 8) | (head[7] & 0xff);
      return major - 44;        // class file 61 is Java 17
    } catch (IOException ex) {
      return 0;
    }
  }
}
// vi: sw=2 ts=8
