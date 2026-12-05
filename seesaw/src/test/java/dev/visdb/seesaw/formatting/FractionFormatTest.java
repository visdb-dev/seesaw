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
import java.text.ParseException;
import java.time.LocalDateTime;
import java.time.LocalTime;

import javax.sql.RowSet;
import javax.swing.JFormattedTextField.AbstractFormatter;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.MaskFormatter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * TIME and TIMESTAMP formats with a fraction of second: a fixed number of
 * digits, or the column's scale, the default.
 */
public class FractionFormatTest {
  @BeforeAll
  @SuppressWarnings("unused")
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

  private static AbstractFormatter edit(DateTimeField f) {
    // MaskFormatterFactory has only a default formatter
    return ((DefaultFormatterFactory)f.getFormatterFactory()).getDefaultFormatter();
  }

  private static String mask(DateTimeField f) {
    return ((MaskFormatter)edit(f)).getMask();
  }

  private static SsDateTimeFormat time(int fraction) {
    return SsDateTimeFormat.time().fraction(fraction).build();
  }

  private static SsDateTimeFormat timestamp(int fraction) {
    return SsDateTimeFormat.timestamp().fraction(fraction).build();
  }

  private static final LocalTime T = LocalTime.of(10, 15, 30, 123_456_789);
  private static final LocalDateTime TS = LocalDateTime.of(2026, 11, 23, 10, 15, 30, 123_456_789);

  @Test
  @SuppressWarnings("ThrowableResultIgnored")
  void testFixed() throws Exception {
    onEdt(() -> {
      SsTimeField t = new SsTimeField(time(3));
      assertEquals("##:##:##.***", mask(t));
      // all of the digits shown; extra digits dropped, not rounded
      assertEquals("10:15:30.123", edit(t).valueToString(T));
      assertEquals("10:15:30.100", edit(t).valueToString(LocalTime.of(10, 15, 30, 100_000_000)));
      assertEquals("10:15:30.000", edit(t).valueToString(LocalTime.of(10, 15, 30)));
      assertEquals(LocalTime.of(10, 15, 30, 123_000_000), edit(t).stringToValue("10:15:30.123"));
      // trailing blanks are dropped
      assertEquals(LocalTime.of(10, 15, 30, 120_000_000), edit(t).stringToValue("10:15:30.12_"));
      assertEquals(LocalTime.of(10, 15, 30), edit(t).stringToValue("10:15:30.___"));
      // a blank between digits, or not a digit, is an error
      assertThrows(ParseException.class, () -> edit(t).stringToValue("10:15:30.1_3"));
      assertThrows(ParseException.class, () -> edit(t).stringToValue("10:15:30.12x"));
      assertThrows(ParseException.class, () -> edit(t).stringToValue("10:15:3_.123"));

      SsTimestampField ts = new SsTimestampField(timestamp(6));
      assertEquals("####-##-## ##:##:##.******", mask(ts));
      assertEquals("2026-11-23 10:15:30.123456", edit(ts).valueToString(TS));
      assertEquals(LocalDateTime.of(2026, 11, 23, 10, 15, 30, 123_400_000),
                   edit(ts).stringToValue("2026-11-23 10:15:30.1234__"));
      assertEquals(LocalDateTime.of(2026, 11, 23, 10, 15, 30, 123_456_000),
                   edit(ts).stringToValue("2026-11-23 10:15:30.123456"));
    });
  }

  @Test
  void testUnbound() throws Exception {
    onEdt(() -> {
      // from the column, not bound: no fraction
      SsTimeField t = new SsTimeField();
      assertEquals("##:##:##", mask(t));
      assertEquals(0, t.getShownFractionDigits());
      SsTimestampField ts = new SsTimestampField(SsFormat.TIMESTAMP);
      assertEquals("####-##-## ##:##:##", mask(ts));

      SsTimeField t5 = new SsTimeField(time(5));
      assertEquals("##:##:##.*****", mask(t5));
      t5.setValue(T);
      assertEquals("10:15:30.12345", t5.getText());
      assertEquals(T, t5.getValue());
      assertEquals("##:##:##", mask(new SsTimeField(time(0))));
    });
  }

  /** "now" has as many fraction digits as the field shows. */
  @Test
  void testCleanFieldNow() throws Exception {
    onEdt(() -> {
      SsTimeField t = new SsTimeField(time(3));
      t.setAllowNull(false);
      t.cleanField();
      assertEquals(0, ((LocalTime)t.getValue()).getNano() % 1_000_000);
      SsTimeField plain = new SsTimeField();
      plain.setAllowNull(false);
      plain.cleanField();
      assertEquals(0, ((LocalTime)plain.getValue()).getNano());
    });
  }

  private static RowSet rowSet() throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_t TIME,
            c_t3 TIME(3),
            c_ts3 TIMESTAMP(3),
            c_ts TIMESTAMP
        );
        INSERT INTO tbl VALUES (1, TIME '10:15:30', TIME '10:15:30.123',
                                TIMESTAMP '2026-11-23 10:15:30.123',
                                TIMESTAMP '2026-11-23 10:15:30.123456');
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    return rs;
  }

  @Test
  void testBound() throws Exception {
    DateTimeField[] f = new DateTimeField[5];
    onEdt(() -> {
      f[0] = new SsTimeField();
      f[1] = new SsTimeField(SsFormat.TIME_HHMMSS);
      f[2] = new SsTimestampField(SsDateTimeFormat.timestamp().fractionFromColumn().build());
      f[3] = new SsTimestampField();
      f[4] = new SsTimestampField(timestamp(4));
      RowsModel rowsModel = RowsModel.create(rowSet());
      rowsModel.bind(f[0], "c_t");
      rowsModel.bind(f[1], "c_t3");
      rowsModel.bind(f[2], "c_ts3");
      rowsModel.bind(f[3], "c_ts");
      rowsModel.bind(f[4], "c_ts");
    });
    onEdt(() -> {
      assertEquals("##:##:##", mask(f[0]));
      assertEquals("10:15:30", f[0].getText());
      assertEquals("##:##:##.***", mask(f[1]));
      assertEquals("10:15:30.123", f[1].getText());
      assertEquals("2026-11-23 10:15:30.123", f[2].getText());
      assertEquals("####-##-## ##:##:##.******", mask(f[3]));
      assertEquals("2026-11-23 10:15:30.123456", f[3].getText());
      for (int i = 0; i < 4; i++)
        assertTrue(f[i].componentValidate().isOk(), f[i].componentValidate().toString());

      // the application's digits, fewer than the value has
      assertEquals("2026-11-23 10:15:30.1234", f[4].getText());
      ValidationCheck check = f[4].componentValidate();
      assertEquals(WARNING, check.severity());
      assertEquals("c_ts: shows 4 of 6 second decimals", check.msg());
    });
  }

  /** A fixed format that disagrees with the column's scale. */
  @Test
  void testFixedVsScale() throws Exception {
    DateTimeField[] f = new DateTimeField[2];
    onEdt(() -> {
      f[0] = new SsTimestampField(timestamp(3));
      f[1] = new SsTimestampField(timestamp(6));
      RowsModel rowsModel = RowsModel.create(rowSet());
      rowsModel.bind(f[0], "c_ts");
      rowsModel.bind(f[1], "c_ts3");
    });
    onEdt(() -> {
      // narrower than the value
      assertEquals("2026-11-23 10:15:30.123", f[0].getText());
      assertEquals("c_ts: shows 3 of 6 second decimals", f[0].componentValidate().msg());
      assertTrue(f[0].allValidate().isValid());

      // wider than the column
      assertEquals("2026-11-23 10:15:30.123000", f[1].getText());
      assertTrue(f[1].componentValidate().isOk());
      f[1].setText("2026-11-23 10:15:30.1234__");
      f[1].commitEdit();
      ValidationCheck check = f[1].componentValidate();
      assertEquals(WARNING, check.severity());
      assertEquals("c_ts3: 4 second decimals, max 3; DB rounds", check.msg());
    });
  }
}
// vi: sw=2 ts=8
