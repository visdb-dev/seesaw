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
import java.math.RoundingMode;
import java.util.List;

import dev.visdb.seesaw.datasources.EndOfDay;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The probe's inputs tell every rounding mode apart.
 */
class ValuesTest {
  private static final List<BigDecimal> DECIMALS = List.of(
      new BigDecimal("1.005"), new BigDecimal("1.015"), new BigDecimal("-1.005"),
      new BigDecimal("1.006"), new BigDecimal("1.004"));

  @Test
  void decimalsTellModesApart() {
    for (RoundingMode m : Values.MODES) {
      List<BigDecimal> stored = DECIMALS.stream().map(x -> x.setScale(2, m)).toList();
      assertThat(Values.classify(DECIMALS, stored, 2)).isEqualTo(m.name());
    }
    assertThat(Values.classify(DECIMALS, DECIMALS, 2)).isEqualTo(Values.KEEPS_ALL);
  }

  @Test
  void timesTellCommonModesApart() {
    List<BigDecimal> secs = List.of(".85", ".95", ".96", ".94").stream()
        .map(f -> Values.timeSeconds("10:00:00" + f)).toList();
    for (RoundingMode m : List.of(RoundingMode.HALF_UP, RoundingMode.HALF_EVEN,
                                  RoundingMode.DOWN, RoundingMode.HALF_DOWN, RoundingMode.UP)) {
      List<BigDecimal> stored = secs.stream().map(x -> x.setScale(1, m)).toList();
      assertThat(Values.classify(secs, stored, 1)).isEqualTo(m.name());
    }
  }

  @Test
  void midnight() {
    assertThat(Midnight.time("23:59:59.9", "HALF_UP")).isEqualTo("clamps to 23:59:59.9");
    assertThat(Midnight.time("23:59:59.9", "DOWN")).isEqualTo("truncates");
    assertThat(Midnight.time("24:00:00", "HALF_UP")).isEqualTo("rolls to 24:00:00");
    assertThat(Midnight.time("00:00:00", "HALF_UP")).isEqualTo("wraps to 00:00:00");
    assertThat(Midnight.time("23:59:59.96", null)).isEqualTo(Values.KEEPS_ALL);
    assertThat(Values.timeSeconds("24:00:00")).isEqualByComparingTo("86400");
    assertThat(Midnight.timestamp("2027-01-01 00:00:00", "HALF_UP"))
        .isEqualTo("carries to 2027-01-01 00:00:00");
    assertThat(Midnight.timestamp("2026-12-31 23:59:59.9", "HALF_UP"))
        .isEqualTo("clamps to 23:59:59.9");
    assertThat(Midnight.timestamp("2026-12-31 23:59:59.9", "DOWN")).isEqualTo("truncates");
    assertThat(Midnight.timestamp("2026-12-31 23:59:59.96", "HALF_UP"))
        .isEqualTo(Values.KEEPS_ALL);
    assertThat(Midnight.timestamp("junk", "HALF_UP")).isEqualTo("other: junk");
  }

  @Test
  void midnightAnswer() {
    assertThat(Midnight.endOfDay("clamps to 23:59:59.9")).isEqualTo(EndOfDay.CLAMPS);
    assertThat(Midnight.endOfDay("rolls to 24:00:00")).isEqualTo(EndOfDay.ROLLS_TO_24);
    assertThat(Midnight.endOfDay("wraps to 00:00:00")).isEqualTo(EndOfDay.WRAPS_TO_ZERO);
    assertThat(Midnight.endOfDay("carries to 2027-01-01 00:00:00"))
        .isEqualTo(EndOfDay.NEXT_DAY);
    assertThat(Midnight.endOfDay("error: 22007 bad time")).isEqualTo(EndOfDay.ERROR);
    for (String f : new String[] {"truncates", Values.KEEPS_ALL, "n/a: no TIME(1)", "null",
                                  "other: 23:59:59", null})
      assertThat(Midnight.endOfDay(f)).as(f).isNull();
  }
}
// vi: sw=2 ts=8
