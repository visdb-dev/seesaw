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
package dev.visdb.seesaw.tools.dbsupport.probe;

/**
 * One probe check. A check records facts, and the SQL it tried, in its
 * {@link CheckRecord}. A check the database can't run reports
 * "not applicable"; an exception from {@link #run} is recorded as an error
 * and the probe goes on to the next check.
 */
public interface Check {
  /** @return the id, P0, P1, ...; an id never changes meaning */
  String id();

  /** @return a short title */
  String title();

  /**
   * The check's version, recorded in facts.json. Bump it whenever what
   * the check measures changes (new cases, new facts), so a saved result
   * from before says it's out of date.
   * @return 1 or more
   */
  int version();

  /**
   * Run the check.
   * @param ctx the probe
   * @param rec where the results go
   * @throws Exception anything unexpected; recorded as an error
   */
  void run(ProbeContext ctx, CheckRecord rec) throws Exception;
}
// vi: sw=2 ts=8
