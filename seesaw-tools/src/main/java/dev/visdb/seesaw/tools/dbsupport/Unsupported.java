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

/**
 * Databases SeeSaw can't run on. The probe and the verifier stop right
 * after connecting to one and say why, with the issue to comment on.
 */
public final class Unsupported {
  /** Exit status of the probe and the verifier for an unsupported database. */
  public static final int EXIT = 3;

  /** The probe's fact, in P0, with {@link #message}. */
  public static final String FACT = "database.unsupported";

  private static final Map<String, String> ISSUES = Map.of(
      "sqlserver", "https://github.com/visdb-dev/seesaw/issues/105",
      "sqlite", "https://github.com/visdb-dev/seesaw/issues/113",
      "duckdb", "https://github.com/visdb-dev/seesaw/issues/114");

  private Unsupported() {
  }

  /**
   * @param dbId database id, may be null
   * @param product the database product name
   * @return why SeeSaw can't run on it and where to comment, or null if it can
   */
  public static String message(String dbId, String product) {
    String issue = dbId == null ? null : ISSUES.get(dbId);
    if (issue == null)
      return null;
    return "SeeSaw doesn't support " + product + "; see " + issue
           + " and comment there if you need it";
  }
}
// vi: sw=2 ts=8
