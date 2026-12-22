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

import java.util.Map;
import java.util.Set;

/**
 * The contrib/dbsupport samples' creators, by database id, and what the
 * tools say about sending their output. The probe prints the verify
 * {@code --creator} command for a database that has a sample. A test
 * checks this table against the samples in {@code contrib/dbsupport}.
 */
public final class Samples {
  /** The samples' package; each sample is in {@code <PACKAGE>.<id>}. */
  public static final String PACKAGE = "dev.visdb.seesaw.contrib.dbsupport.samples";

  private static final Map<String, String> CREATORS = Map.of(
      "hsqldb", "HsqldbDbSupportCreator",
      "derby", "DerbyDbSupportCreator",
      "postgresql", "PostgreSqlDbSupportCreator",
      "mysql", "MySqlDbSupportCreator",
      "mariadb", "MariaDbDbSupportCreator",
      "oracle", "OracleDbSupportCreator");

  private Samples() {
  }

  /**
   * @param dbId a database id, or null
   * @return the full class name of the sample's creator for {@code dbId},
   *         or null if there is no sample for it
   */
  public static String creator(String dbId) {
    String simple = dbId == null ? null : CREATORS.get(dbId);
    return simple == null ? null : PACKAGE + "." + dbId + "." + simple;
  }

  /** @return the ids that have a sample */
  public static Set<String> ids() {
    return CREATORS.keySet();
  }

  /**
   * The line at the top of report.md and verify.md.
   * @param date when it was made, ISO-8601 UTC
   * @param tool the tool's name
   * @param seesaw SeeSaw's version
   * @param jdk the JDK's version
   * @return "Generated DATE by TOOL, seesaw X, JDK Y"
   */
  public static String generated(String date, String tool, String seesaw, String jdk) {
    return "Generated " + date + " by " + tool + ", seesaw " + seesaw + ", JDK " + jdk;
  }
}
// vi: sw=2 ts=8
