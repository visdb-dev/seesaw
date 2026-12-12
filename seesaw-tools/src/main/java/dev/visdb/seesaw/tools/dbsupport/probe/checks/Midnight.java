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
package dev.visdb.seesaw.tools.dbsupport.probe.checks;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import dev.visdb.seesaw.datasources.EndOfDay;

/**
 * A value that rounds up to the end of the day: what was stored, as a
 * fact, and the {@link EndOfDay} a fact stands for. P4 writes the facts
 * {@code time.midnight} and {@code timestamp.midnight}; the emitter and
 * DbSupportVerify's V9 read them.
 */
public final class Midnight {
  private Midnight() {
  }

  /** The TIME(1) value P4 and V9 write. */
  public static final String TIME = "23:59:59.96";

  /** The TIMESTAMP(1) value P4 and V9 write. */
  public static final String TIMESTAMP = "2026-12-31 23:59:59.96";

  private static final String CLAMPS = "clamps to 23:59:59.9";
  private static final String ROLLS = "rolls to 24:00:00";
  private static final String WRAPS = "wraps to 00:00:00";
  private static final String CARRIES = "carries to 2027-01-01 00:00:00";
  private static final String TRUNCATES = "truncates";

  /**
   * Classify what came back for {@link #TIME} in a TIME(1).
   * @param got getString's text
   * @param mode the TIME rounding fact, such as HALF_UP or DOWN
   * @return the fact
   */
  public static String time(String got, String mode) {
    if (got == null)
      return "null";
    String t = got.strip();
    if (t.startsWith("24:00:00"))
      return ROLLS;
    if (t.startsWith("00:00:00"))
      return WRAPS;
    BigDecimal s = Values.timeSeconds(t);
    if (s == null)
      return "other: " + t;
    if (s.compareTo(new BigDecimal("86399.96")) == 0)
      return Values.KEEPS_ALL;
    if (s.compareTo(new BigDecimal("86399.9")) == 0)
      return "DOWN".equals(mode) ? TRUNCATES : CLAMPS;
    return "other: " + t;
  }

  /**
   * Classify what came back for {@link #TIMESTAMP} in a TIMESTAMP(1).
   * @param got getString's text
   * @param mode the TIMESTAMP rounding fact, such as HALF_UP or DOWN
   * @return the fact
   */
  public static String timestamp(String got, String mode) {
    LocalDateTime ldt = Values.parseTimestamp(got);
    if (ldt == null)
      return "other: " + got;
    if (ldt.equals(LocalDateTime.of(2027, 1, 1, 0, 0)))
      return CARRIES;
    if (ldt.equals(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 900_000_000)))
      return "DOWN".equals(mode) ? TRUNCATES : CLAMPS;
    if (ldt.equals(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 960_000_000)))
      return Values.KEEPS_ALL;
    return "other: " + got;
  }

  /**
   * The answer a fact stands for.
   * @param fact a {@code time.midnight} or {@code timestamp.midnight} fact
   * @return the answer, or null if the fact isn't one: truncates, keeps all
   *         digits, n/a, null, or other
   */
  public static EndOfDay endOfDay(String fact) {
    if (fact == null)
      return null;
    if (fact.startsWith("clamps"))
      return EndOfDay.CLAMPS;
    if (fact.startsWith("rolls to 24"))
      return EndOfDay.ROLLS_TO_24;
    if (fact.startsWith("wraps"))
      return EndOfDay.WRAPS_TO_ZERO;
    if (fact.startsWith("carries"))
      return EndOfDay.NEXT_DAY;
    if (fact.startsWith("error"))
      return EndOfDay.ERROR;
    return null;
  }
}
// vi: sw=2 ts=8
