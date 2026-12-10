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

/**
 * Known driver settings that make {@code getObject} return a vendor class
 * rather than a {@code java.*} one; the tools report the fix. They never
 * change the driver's configuration: that's the application's.
 */
public final class DriverAdvice {
  private DriverAdvice() {
  }

  /**
   * @param className the class getObject returned
   * @return how to configure the driver so it returns a java.* class, or
   *         null if no setting is known
   */
  public static String forClass(String className) {
    if (className == null)
      return null;
    if (className.startsWith("oracle.sql."))
      return "set oracle.jdbc.J2EE13Compliant=true, as a -D system property or a connection"
             + " property, so the Oracle driver returns java.sql types; it is off by default";
    return null;
  }
}
// vi: sw=2 ts=8
