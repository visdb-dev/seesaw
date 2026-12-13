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
package dev.visdb.seesaw.datasources;

import java.sql.JDBCType;

/**
 * What the database stores when a TIME or TIMESTAMP rounds up to the end
 * of the day; for example 23:59:59.96 in a TIME(1), which rounds to
 * 24:00:00. See {@link DbSupport#endOfDayRounding(JDBCType)}.
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#the-checks">DbSupportProbe</a>
 * check P4 measures it, facts {@code time.midnight} and
 * {@code timestamp.midnight}.
 * <p>
 * Truncating databases have no answer: a value that is rounded down never
 * reaches the end of the day.
 */
public enum EndOfDay {
  /**
   * Keeps the latest value the column holds; 23:59:59.96 in a TIME(1) is
   * 23:59:59.9. For TIME or TIMESTAMP.
   */
  CLAMPS,
  /** Stores 24:00:00. For TIME. */
  ROLLS_TO_24,
  /** Stores 00:00:00 of the same day. For TIME. */
  WRAPS_TO_ZERO,
  /** Stores 00:00:00 of the next day. For TIMESTAMP. */
  NEXT_DAY,
  /** Refuses the value with an error. For TIME or TIMESTAMP. */
  ERROR
}
// vi: sw=2 ts=8
