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

import java.time.LocalDate;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;
import dev.visdb.seesaw.formatting.SsDateTimeFormat.DateOrder;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The {@link SsDateTimeFormat} builder.
 */
public class SsDateTimeFormatTest {
  @Test
  void testDefaults() {
    SsDateTimeFormat d = SsDateTimeFormat.date().build();
    assertEquals(Kind.DATE, d.getKind());
    assertEquals(DateOrder.MDY, d.getDateOrder());
    assertEquals('/', d.getSeparator());
    assertFalse(d.hasTime());
    assertEquals("##/##/####", d.mask());
    assertEquals("MMddyyyy", d.editPattern());
    assertEquals(SsFormat.DATE_MMDDYYYY_SLASH, d.getSsFormat());

    SsDateTimeFormat t = SsDateTimeFormat.time().build();
    assertEquals("##:##:##", t.mask());
    assertEquals("HHmmss", t.editPattern());
    assertNull(t.getFraction());
    assertEquals(0, t.fractionDigits(null));
    assertEquals(3, t.fractionDigits(3));
    assertEquals(9, t.fractionDigits(12));
    assertEquals(SsFormat.TIME_HHMMSS, t.getSsFormat());

    SsDateTimeFormat ts = SsDateTimeFormat.timestamp().build();
    assertEquals("####-##-## ##:##:##", ts.mask());
    assertEquals("yyyyMMddHHmmss", ts.editPattern());
    assertEquals(SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS, ts.getSsFormat());
    assertEquals(6, ts.fractionDigits(6));
    assertEquals(2, SsDateTimeFormat.timestamp().fraction(2).build().fractionDigits(6));
  }

  @Test
  void testOrderSeparator() throws Exception {
    SsDateTimeFormat d = SsDateTimeFormat.date().dateOrder(DateOrder.DMY).separator('.').build();
    assertEquals("##.##.####", d.mask());
    assertEquals("ddMMyyyy", d.editPattern());
    assertEquals(SsFormat.DATE, d.getSsFormat());
    assertEquals(LocalDate.of(2026, 12, 31),
                 d.createFormatterFactory(null).getDefaultFormatter().stringToValue("31.12.2026"));
    // a mask character is quoted
    assertEquals("####'*##'*##", SsDateTimeFormat.date().dateOrder(DateOrder.YMD)
                 .separator('*').build().mask());
    SsDateTimeFormat ts = SsDateTimeFormat.timestamp().dateOrder(DateOrder.MDY).build();
    assertEquals("##/##/#### ##:##:##", ts.mask());
    assertEquals(SsFormat.TIMESTAMP, ts.getSsFormat());
  }

  @Test
  void testLocale() {
    SsDateTimeFormat us = SsDateTimeFormat.date().locale(Locale.US).build();
    assertEquals(DateOrder.MDY, us.getDateOrder());
    assertEquals('/', us.getSeparator());
    SsDateTimeFormat uk = SsDateTimeFormat.date().locale(Locale.UK).build();
    assertEquals(DateOrder.DMY, uk.getDateOrder());
    assertEquals('/', uk.getSeparator());
    SsDateTimeFormat de = SsDateTimeFormat.timestamp().locale(Locale.GERMANY).build();
    assertEquals(DateOrder.DMY, de.getDateOrder());
    assertEquals('.', de.getSeparator());
    assertEquals("##.##.#### ##:##:##", de.mask());
  }

  @SuppressWarnings("deprecation")
  @Test
  void testOf() {
    assertEquals(SsDateTimeFormat.date().build(), SsDateTimeFormat.of(SsFormat.DATE));
    assertEquals(SsDateTimeFormat.date().dateOrder(DateOrder.DMY).build(),
                 SsDateTimeFormat.of(SsFormat.DATE_DDMMYYYY_SLASH));
    assertEquals(SsDateTimeFormat.time().build(), SsDateTimeFormat.of(SsFormat.TIME));
    assertEquals(SsDateTimeFormat.timestamp().build(), SsDateTimeFormat.of(SsFormat.TIMESTAMP));
    SsDateTimeFormat dateOnly = SsDateTimeFormat.of(SsFormat.TIMESTAMP_YYYYMMDD_STROKE);
    assertFalse(dateOnly.hasTime());
    assertEquals("####-##-##", dateOnly.mask());
    assertEquals(SsFormat.TIMESTAMP_YYYYMMDD_STROKE, dateOnly.getSsFormat());
    assertThrows(SsFormatException.class, () -> SsDateTimeFormat.of(SsFormat.CUSTOM));
    assertThrows(SsFormatException.class,
                 () -> SsDateTimeFormat.of(SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ));
  }

  private static void conflict(String msg, SsDateTimeFormat.Builder builder) {
    SsFormatException ex = assertThrows(SsFormatException.class, builder::build);
    assertEquals(msg, ex.getMessage());
  }

  @Test
  void testConflicts() {
    conflict("DATE: a date has no fraction of second", SsDateTimeFormat.date().fraction(3));
    conflict("DATE: a date has no fraction of second",
             SsDateTimeFormat.date().fractionFromColumn());
    conflict("TIME: a time has no date order, separator or locale",
             SsDateTimeFormat.time().separator('/'));
    conflict("TIME: a time has no date order, separator or locale",
             SsDateTimeFormat.time().locale(Locale.US));
    conflict("TIMESTAMP: locale with dateOrder or separator",
             SsDateTimeFormat.timestamp().locale(Locale.US).separator('-'));
    conflict("DATE: separator '1' is a letter, digit or space",
             SsDateTimeFormat.date().separator('1'));
    conflict("TIME: fraction 10, must be 0 to 9", SsDateTimeFormat.time().fraction(10));
    conflict("TIME: fraction -1, must be 0 to 9", SsDateTimeFormat.time().fraction(-1));
    conflict("TIME: masked(false) is not yet supported", SsDateTimeFormat.time().masked(false));
    conflict("DATE: masked(false) is not yet supported; a date has no fraction of second",
             SsDateTimeFormat.date().masked(false).fraction(1));
    // a field of another kind
    assertThrows(SsFormatException.class,
                 () -> new SsTimeField(SsDateTimeFormat.date().build()));
  }
}
// vi: sw=2 ts=8
