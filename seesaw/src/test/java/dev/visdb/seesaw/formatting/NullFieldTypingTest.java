/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

package dev.visdb.seesaw.formatting;

import java.awt.EventQueue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.function.Supplier;

import javax.sql.RowSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Type into an empty field, bound to a null column, one key at a time.
 * The field switches from the null formatter to its own; the column gets
 * the typed value and no error.
 */
public class NullFieldTypingTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  private interface Body {
    void run() throws Exception;
  }

  private static void onEdt(Body body) throws Exception {
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        body.run();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
  }

  record Case(String name, Supplier<SsFormattedTextField> field, String column,
              String keys, Object expected) {
    @Override
    public String toString() {
      return name;
    }
  }

  static Case[] cases() {
    return new Case[] {
      new Case("integer", () -> new SsIntegerField(null, Locale.US), "c_i", "12", 12),
      new Case("integer, one key", () -> new SsIntegerField(null, Locale.US), "c_i", "7", 7),
      new Case("one character mask", () -> new SsFormattedTextField(
          new MaskFormatterFactory.Builder<>("#").ssFormat(SsFormat.CUSTOM).placeholderCharacter('_').build()),
               "c_s", "7", "7"),
      new Case("one character mask, integer", () -> new SsFormattedTextField(
          new MaskFormatterFactory.Builder<>("#").ssFormat(SsFormat.CUSTOM).placeholderCharacter('_')
              .converter(new javax.swing.text.NumberFormatter()).build()),
               "c_i", "7", 7),
      new Case("numeric", () -> new SsNumericField(null, null, Locale.US), "c_n", "12",
               new BigDecimal("12.00")),
      // Without focus the display format, $1.00, is in place after the first key.
      new Case("currency", () -> new SsCurrencyField(10, 2, Locale.US, Locale.US), "c_n", "1",
               new BigDecimal("1.00")),
      new Case("percent", () -> new SsPercentField(null, null, Locale.US), "c_p", "12",
               new BigDecimal("0.1200")),
      new Case("ssn", () -> new SsSSNField(), "c_s", "111223333", "111-22-3333"),
      new Case("date", () -> new SsDateField(SsFormat.DATE_YYYYMMDD_STROKE), "c_d", "20261123",
               LocalDate.of(2026, 11, 23)),
      new Case("time", () -> new SsTimeField(), "c_t", "101530", LocalTime.of(10, 15, 30)),
      new Case("timestamp", () -> new SsTimestampField(), "c_ts", "20261123101530",
               LocalDateTime.of(2026, 11, 23, 10, 15, 30)),
      // TIME(3), the last digit left blank
      new Case("time, fraction", () -> new SsTimeField(SsFormat.TIME_HHMMSS_FRAC), "c_t3",
               "10153012", LocalTime.of(10, 15, 30, 120_000_000)),
      new Case("timestamp, fraction",
               () -> new SsTimestampField(SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_FRAC), "c_ts",
               "20261123101530123456", LocalDateTime.of(2026, 11, 23, 10, 15, 30, 123_456_000)),
    };
  }

  @ParameterizedTest
  @MethodSource("cases")
  void testTypeIntoNull(Case c) throws Exception {
    SsFormattedTextField[] f = new SsFormattedTextField[1];
    RowSet[] rs = new RowSet[1];
    RowsModel[] rm = new RowsModel[1];
    onEdt(() -> {
      rs[0] = H2.getRowSetCleanDB("""
          CREATE TABLE tbl
          (
              tbl_pk INTEGER PRIMARY KEY,
              c_i INTEGER, c_n DECIMAL(10, 2), c_p DECIMAL(10, 4),
              c_s VARCHAR(11), c_d DATE, c_t TIME, c_ts TIMESTAMP, c_t3 TIME(3)
          );
          INSERT INTO tbl VALUES (1, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL);
          """);
      rs[0].setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
      f[0] = c.field().get();
      rm[0] = RowsModel.create(rs[0]);
      rm[0].bind(f[0], c.column());
    });
    onEdt(() -> {
      assertNull(f[0].getValue());
      assertEquals("", f[0].getText());
    });
    for (char k : c.keys().toCharArray()) {
      onEdt(() -> f[0].replaceSelection(String.valueOf(k)));
      onEdt(() -> assertFalse(rm[0].hasError(f[0]), f[0].getText()));
    }
    onEdt(() -> f[0].commitEdit());
    onEdt(() -> {
      assertFalse(rm[0].hasError(f[0]), f[0].getText());
      Object v = RowSetOps.getColumnObject(f[0]);
      if (c.expected() instanceof BigDecimal bd && v instanceof BigDecimal vbd)
        assertEquals(0, bd.compareTo(vbd), f[0].getText() + " " + v);
      else
        assertEquals(c.expected(), v, f[0].getText());
    });
  }
}
// vi: sw=2 ts=8
