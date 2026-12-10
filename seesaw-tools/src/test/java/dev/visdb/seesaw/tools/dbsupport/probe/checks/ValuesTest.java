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
    assertThat(P4Rounding.midnight("23:59:59.9", "HALF_UP")).isEqualTo("clamps to 23:59:59.9");
    assertThat(P4Rounding.midnight("23:59:59.9", "DOWN")).isEqualTo("truncates");
    assertThat(P4Rounding.midnight("24:00:00", "HALF_UP")).isEqualTo("rolls to 24:00:00");
    assertThat(P4Rounding.midnight("00:00:00", "HALF_UP")).isEqualTo("wraps to 00:00:00");
    assertThat(P4Rounding.midnight("23:59:59.96", null)).isEqualTo(Values.KEEPS_ALL);
    assertThat(Values.timeSeconds("24:00:00")).isEqualByComparingTo("86400");
  }
}
// vi: sw=2 ts=8
