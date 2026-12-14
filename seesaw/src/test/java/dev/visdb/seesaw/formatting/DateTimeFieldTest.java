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
import java.math.RoundingMode;
import java.sql.Time;
import java.sql.Timestamp;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.Temporal;
import java.util.Optional;
import java.util.TimeZone;

import javax.sql.RowSet;
import javax.swing.JFormattedTextField.AbstractFormatter;
import javax.swing.text.DefaultFormatterFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Date, time and timestamp fields: strict parsing by the field's own type,
 * DST gap, and checks that the value fits the bound column.
 */
public class DateTimeFieldTest {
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

  private static AbstractFormatter edit(DateTimeField f) {
    // MaskFormatterFactory has only a default formatter
    return ((DefaultFormatterFactory)f.getFormatterFactory()).getDefaultFormatter();
  }

  @Test
  void testStrictParse() throws Exception {
    onEdt(() -> {
      SsDateField f = new SsDateField(SsFormat.DATE_MMDDYYYY_SLASH);
      assertEquals(LocalDate.of(2024, 2, 29), edit(f).stringToValue("02/29/2024"));
      // SimpleDateFormat rolled these over
      assertThrows(ParseException.class, () -> edit(f).stringToValue("02/29/2026"));
      assertThrows(ParseException.class, () -> edit(f).stringToValue("13/45/2026"));
      assertEquals("11/23/2026", edit(f).valueToString(java.sql.Date.valueOf("2026-11-23")));
      assertEquals("11/23/2026", edit(f).valueToString(LocalDate.of(2026, 11, 23)));

      SsTimeField t = new SsTimeField();
      assertEquals(LocalTime.of(10, 15, 30), edit(t).stringToValue("10:15:30"));
      assertThrows(ParseException.class, () -> edit(t).stringToValue("24:15:30"));

      SsTimestampField ts = new SsTimestampField();
      assertEquals(LocalDateTime.of(2026, 11, 23, 10, 15, 30),
                   edit(ts).stringToValue("2026-11-23 10:15:30"));
      assertEquals("2026-11-23 10:15:30",
                   edit(ts).valueToString(LocalDateTime.of(2026, 11, 23, 10, 15, 30)));
      // a date shows as midnight
      assertEquals("2026-11-23 00:00:00",
                   edit(ts).valueToString(java.sql.Date.valueOf("2026-11-23")));

      SsTimestampField tsDate = new SsTimestampField(SsFormat.TIMESTAMP_YYYYMMDD_STROKE);
      assertEquals(LocalDateTime.of(2026, 11, 23, 0, 0),
                   edit(tsDate).stringToValue("2026-11-23"));
    });
  }

  /** Text in the right form that is not a date/time says so. */
  @Test
  void testInvalidMessage() throws Exception {
    onEdt(() -> {
      SsDateField f = new SsDateField(SsFormat.DATE_MMDDYYYY_SLASH);
      f.setValue(java.sql.Date.valueOf("2020-02-01"));
      f.setText("02/30/2020");
      ValidationCheck check = f.baseValidate();
      assertEquals(ERROR, check.severity());
      assertTrue(check.msg().endsWith(": 02/30/2020 is not a valid date"), check.msg());
      f.setText("023");
      assertTrue(f.baseValidate().msg().contains("format mismatch"), f.baseValidate().msg());

      SsTimeField t = new SsTimeField();
      t.setValue(Time.valueOf("10:00:00"));
      t.setText("24:00:00");
      assertTrue(t.baseValidate().msg().endsWith(": 24:00:00 is not a valid time"),
                 t.baseValidate().msg());
    });
  }

  /**
   * While the text is not valid, editValid stays false as typing goes on;
   * the decoration still follows the message.
   */
  @Test
  void testDecorateWhileInvalid() throws Exception {
    String[] decorated = new String[1];
    SsTimeField[] t = new SsTimeField[1];
    onEdt(() -> {
      t[0] = new SsTimeField() {
        @Override
        public boolean decorate() {
          decorated[0] = baseValidate().msg();
          return super.decorate();
        }
      };
      t[0].setValue(Time.valueOf("12:34:56"));
      // backspace over the 3
      t[0].select(3, 4);
      t[0].replaceSelection("");
    });
    onEdt(() -> {
      assertTrue(decorated[0].contains("format mismatch"), decorated[0]);
      t[0].setCaretPosition(3);
      t[0].replaceSelection("9");
    });
    onEdt(() -> {
      assertEquals("12:94:56", t[0].getText());
      assertTrue(decorated[0].endsWith("12:94:56 is not a valid time"), decorated[0]);
    });
  }

  @Test
  void testDstGap() throws Exception {
    TimeZone save = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
      onEdt(() -> {
        SsTimestampField ts = new SsTimestampField();
        // 2026-03-08 02:00 to 03:00 does not exist in Los Angeles
        ParseException ex = assertThrows(ParseException.class,
            () -> edit(ts).stringToValue("2026-03-08 02:30:00"));
        assertTrue(ex.getMessage().contains("does not exist"), ex.getMessage());
        ts.setValue(Timestamp.valueOf("2026-03-08 03:30:00"));
        ts.setText("2026-03-08 02:30:00");
        assertTrue(ts.baseValidate().msg().endsWith(
            ": 2026-03-08 02:30:00 does not exist in time zone America/Los_Angeles"),
                   ts.baseValidate().msg());
        assertEquals(LocalDateTime.of(2026, 3, 8, 3, 30),
                     edit(ts).stringToValue("2026-03-08 03:30:00"));
      });
    } finally {
      TimeZone.setDefault(save);
    }
  }

  @Test
  void testUnboundIsValid() throws Exception {
    onEdt(() -> {
      SsDateField f = new SsDateField();
      f.setValue(java.sql.Date.valueOf("2026-11-23"));
      assertTrue(f.allValidate().isValid(), f.allValidate().toString());
      SsTimestampField ts = new SsTimestampField();
      ts.setValue(Timestamp.valueOf("2026-11-23 10:15:30"));
      assertTrue(ts.allValidate().isValid(), ts.allValidate().toString());
    });
  }

  @Test
  void testCleanField() throws Exception {
    onEdt(() -> {
      SsDateField f = new SsDateField();
      f.setAllowNull(false);
      f.cleanField();
      assertEquals(LocalDate.now(), f.getValue());
      SsTimeField t = new SsTimeField();
      t.setAllowNull(false);
      t.cleanField();
      assertInstanceOf(LocalTime.class, t.getValue());
    });
  }

  private static RowSet rowSet() throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_d DATE,
            c_t TIME,
            c_ts3 TIMESTAMP(3),
            c_t1 TIME(1)
        );
        INSERT INTO tbl VALUES (1, DATE '2026-11-23', TIME '10:15:30',
                                TIMESTAMP '2026-11-23 10:15:30.123', TIME '10:15:30.5');
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    return rs;
  }

  @Test
  void testColumnFit() throws Exception {
    DateTimeField[] f = new DateTimeField[4];
    onEdt(() -> {
      f[0] = new SsTimestampField();    // on DATE
      f[1] = new SsTimeField();         // on TIMESTAMP
      f[2] = new SsDateField();         // on TIME
      f[3] = new SsTimestampField();    // on TIMESTAMP(3)
      RowsModel rowsModel = RowsModel.create(rowSet());
      rowsModel.bind(f[0], "c_d");
      rowsModel.bind(f[1], "c_ts3");
      rowsModel.bind(f[2], "c_t");
      rowsModel.bind(f[3], "c_ts3");
    });
    onEdt(() -> {
      // A timestamp field on a DATE column; was never valid before.
      DateTimeField tsOnDate = f[0];
      assertTrue(tsOnDate.allValidate().isValid(), tsOnDate.allValidate().toString());
      tsOnDate.setValue(Timestamp.valueOf("2026-11-23 10:30:00"));
      ValidationCheck check = tsOnDate.componentValidate();
      assertEquals(ERROR, check.severity());
      assertEquals("c_d: DATE drops the time", check.msg());

      f[1].setValue(Time.valueOf("10:15:30"));
      assertEquals("c_ts3: TIMESTAMP needs a date", f[1].componentValidate().msg());

      f[2].setValue(java.sql.Date.valueOf("2026-11-23"));
      assertEquals("c_t: TIME needs a time", f[2].componentValidate().msg());

      DateTimeField ts3 = f[3];
      assertEquals(OK, ts3.componentValidate().severity());
      Timestamp nanos = Timestamp.valueOf("2026-11-23 10:15:30.123456");
      ts3.setValue(nanos);
      check = ts3.componentValidate();
      assertEquals(WARNING, check.severity());
      assertEquals("c_ts3: 6 second decimals, max 3; DB rounds", check.msg());
      assertTrue(ts3.allValidate().isValid());
      ts3.setValue(Timestamp.valueOf(LocalDateTime.of(LocalDate.of(2026, 1, 1),
                                                      LocalTime.of(1, 2, 3))));
      assertEquals(OK, ts3.componentValidate().severity());
    });
  }

  /** Years 0001 to 9999 fit any database. */
  @Test
  void testYearRange() {
    assertEquals(OK, DateTimeField.checkYear("col", LocalDate.of(1, 1, 1)).severity());
    assertEquals(OK, DateTimeField.checkYear("col", LocalDate.of(9999, 12, 31)).severity());
    assertEquals(OK, DateTimeField.checkYear("col", LocalTime.MIDNIGHT).severity());
    ValidationCheck check = DateTimeField.checkYear("col", LocalDate.of(0, 1, 1));
    assertEquals(ERROR, check.severity());
    assertEquals("col: year 0000, min 0001", check.msg());
    check = DateTimeField.checkYear("col", LocalDateTime.of(10000, 1, 1, 0, 0));
    assertEquals("col: year 10000, max 9999", check.msg());
  }

  /** On H2: a TIME clamps, a TIMESTAMP carries into the next day. */
  @Test
  void testEndOfDayH2() throws Exception {
    DateTimeField[] f = new DateTimeField[2];
    onEdt(() -> {
      f[0] = new SsTimeField(SsDateTimeFormat.time().fraction(2).build());
      f[1] = new SsTimestampField(SsDateTimeFormat.timestamp().fraction(4).build());
      RowsModel rowsModel = RowsModel.create(rowSet());
      rowsModel.bind(f[0], "c_t1");
      rowsModel.bind(f[1], "c_ts3");
    });
    onEdt(() -> {
      f[0].setValue(Time.valueOf("10:15:30"));
      f[0].setValue(LocalTime.of(23, 59, 59, 960_000_000));
      ValidationCheck check = f[0].componentValidate();
      assertEquals(WARNING, check.severity());
      assertEquals("c_t1: 2 second decimals, max 1; DB stores 23:59:59.9", check.msg());
      f[0].setValue(LocalTime.of(23, 59, 59, 940_000_000));
      assertEquals("c_t1: 2 second decimals, max 1; DB rounds",
                   f[0].componentValidate().msg());

      f[1].setValue(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 999_600_000));
      check = f[1].componentValidate();
      assertEquals(WARNING, check.severity());
      assertEquals("c_ts3: 4 second decimals, max 3; DB stores 2027-01-01 00:00:00",
                   check.msg());
    });
  }

  /**
   * Each end of day answer's message. Prints them, so they can be seen:
   * mvn -pl seesaw test -Dtest=DateTimeFieldTest#testEndOfDayMessages
   */
  @Test
  void testEndOfDayMessages() {
    LocalTime t = LocalTime.of(23, 59, 59, 960_000_000);
    LocalDateTime ts = LocalDateTime.of(2026, 12, 31, 23, 59, 59, 960_000_000);
    Optional<RoundingMode> up = Optional.of(RoundingMode.HALF_UP);
    String[][] expect = {
      // answer, TIME message, TIMESTAMP message
      {"CLAMPS", "W DB stores 23:59:59.9", "W DB stores 2026-12-31 23:59:59.9"},
      {"ROLLS_TO_24", "W DB stores 24:00:00", "W DB stores 2026-12-31 24:00:00"},
      {"WRAPS_TO_ZERO", "W DB stores 00:00:00", "W DB stores 2026-12-31 00:00:00"},
      {"NEXT_DAY", "W DB stores 00:00:00", "W DB stores 2027-01-01 00:00:00"},
      {"ERROR", "E DB rejects a time that rounds to midnight",
       "E DB rejects a time that rounds to midnight"},
      {null, "W DB may round to midnight", "W DB may round to midnight"},
    };
    for (String[] e : expect) {
      Optional<EndOfDay> eod = Optional.ofNullable(e[0]).map(EndOfDay::valueOf);
      for (int i = 0; i < 2; i++) {
        Temporal v = i == 0 ? t : ts;
        ValidationCheck check = DateTimeField.checkExcessDigits("col", v, 1, up, eod);
        System.out.printf("%-14s %-9s %-7s %s%n", e[0], i == 0 ? "TIME" : "TIMESTAMP",
                          check.severity(), check.msg());
        String want = e[i + 1];
        assertEquals(want.startsWith("E") ? ERROR : WARNING, check.severity());
        assertEquals("col: 2 second decimals, max 1; " + want.substring(2), check.msg());
      }
    }
    // Not at midnight, truncating, unknown rounding, scale 0, no excess.
    assertEquals("col: 2 second decimals, max 1; DB rounds",
                 DateTimeField.checkExcessDigits("col", LocalTime.of(23, 59, 59, 940_000_000),
                                                 1, up, Optional.of(EndOfDay.CLAMPS)).msg());
    assertEquals("col: 2 second decimals, max 1; DB truncates",
                 DateTimeField.checkExcessDigits("col", t, 1, Optional.of(RoundingMode.DOWN),
                                                 Optional.of(EndOfDay.ERROR)).msg());
    assertEquals("col: 2 second decimals, max 1; DB may round to midnight",
                 DateTimeField.checkExcessDigits("col", t, 1, Optional.empty(),
                                                 Optional.empty()).msg());
    assertEquals("col: 2 second decimals, max 0; DB stores 23:59:59",
                 DateTimeField.checkExcessDigits("col", t, 0, up,
                                                 Optional.of(EndOfDay.CLAMPS)).msg());
    assertEquals(OK, DateTimeField.checkExcessDigits("col", LocalTime.of(23, 59, 59, 900_000_000),
                                                     1, up, Optional.empty()).severity());
    // HALF_EVEN: .95 rounds to the even 10ths, up to 24:00:00.
    assertEquals("col: 2 second decimals, max 1; DB stores 24:00:00",
                 DateTimeField.checkExcessDigits("col", LocalTime.of(23, 59, 59, 950_000_000),
                                                 1, Optional.of(RoundingMode.HALF_EVEN),
                                                 Optional.of(EndOfDay.ROLLS_TO_24)).msg());
  }
}
// vi: sw=2 ts=8
