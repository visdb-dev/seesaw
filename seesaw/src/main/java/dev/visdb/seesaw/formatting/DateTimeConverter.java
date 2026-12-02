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
package dev.visdb.seesaw.formatting;

import java.sql.Time;
import java.sql.Timestamp;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.Temporal;
import java.util.Objects;

import javax.swing.text.DefaultFormatter;

import dev.visdb.seesaw.datasources.DateTime;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Converts between the unmasked text of a date, time or timestamp field and
 * its value, using a strict {@link java.time} pattern; see
 * {@link MaskFormatterFactory}. Text that is not a real date or time, such
 * as month 13, is an error; SimpleDateFormat, used before, is lenient and
 * rolled it over.
 * <p>
 * The value is a {@link java.sql.Date}, {@link Time} or {@link Timestamp},
 * by {@link Kind}. Formatting accepts those, {@link java.util.Date},
 * and {@link LocalDate}, {@link LocalTime} or {@link LocalDateTime}.
 * <p>
 * A timestamp that does not exist in the JVM's time zone, a time in the gap
 * when the clocks go forward, is an error; {@link Timestamp#valueOf(LocalDateTime)}
 * would silently move it, for example 02:30 to 03:30.
 */
@SuppressWarnings("serial")
public class DateTimeConverter extends DefaultFormatter {
  /** What the field holds. */
  public enum Kind {
    /** {@link java.sql.Date} */
    DATE,
    /** {@link Time} */
    TIME,
    /** {@link Timestamp} */
    TIMESTAMP;

    /**
     * The kind for an {@link SsFormat} type, such as {@link SsFormat#DATE}.
     * @param format a format, or its type
     * @return the kind
     */
    public static Kind of(SsFormat format) {
      return switch (format.getType()) {
        case DATE -> DATE;
        case TIME -> TIME;
        case TIMESTAMP -> TIMESTAMP;
        default -> throw new IllegalArgumentException(sf("%s is not date/time", format));
      };
    }
  }

  private final Kind kind;
  private final DateTimeFormatter formatter;
  /** The pattern has a date and no time; a TIMESTAMP at midnight. */
  private final boolean dateOnly;

  /**
   * Create a converter.
   * @param kind what the field holds
   * @param editPattern the edit pattern, letters as in
   *        {@link java.text.SimpleDateFormat}; for example "yyyyMMddHHmmss"
   */
  public DateTimeConverter(Kind kind, String editPattern) {
    this.kind = Objects.requireNonNull(kind);
    // In java.time "yyyy" is the year of an era and the strict resolver
    // then needs the era; "uuuu" is the proleptic year.
    String pattern = editPattern.replace('y', 'u');
    this.formatter = DateTimeFormatter.ofPattern(pattern)
        .withResolverStyle(ResolverStyle.STRICT);
    this.dateOnly = kind == Kind.TIMESTAMP && pattern.indexOf('H') < 0;
    setOverwriteMode(false);
  }

  /**
   * What the field holds.
   * @return kind
   */
  public Kind getKind() {
    return kind;
  }

  /**
   * Parse the unmasked text.
   * @param text unmasked text
   * @return a java.sql.Date, Time or Timestamp; null for null text
   * @throws ParseException if not a valid date/time
   */
  @Override
  public Object stringToValue(String text) throws ParseException {
    if (text == null)
      return null;
    try {
      return switch (kind) {
        case DATE -> java.sql.Date.valueOf(LocalDate.parse(text, formatter));
        case TIME -> DateTime.toTime(LocalTime.parse(text, formatter));
        case TIMESTAMP -> toTimestamp(dateOnly
                                      ? LocalDate.parse(text, formatter).atStartOfDay()
                                      : LocalDateTime.parse(text, formatter));
      };
    } catch (DateTimeParseException ex) {
      ParseException pex = new InvalidDateTimeException(
          ex.getMessage(), "is not a valid " + kind.name().toLowerCase(), ex.getErrorIndex());
      pex.initCause(ex);
      throw pex;
    }
  }

  /**
   * The text has the form of a date/time but is not one, such as
   * 02/30/2020 or 24:00:00, or is a time in the DST gap.
   */
  @SuppressWarnings("serial")
  public static class InvalidDateTimeException extends ParseException {
    private final String reason;

    InvalidDateTimeException(String msg, String reason, int errorOffset) {
      super(msg, errorOffset);
      this.reason = reason;
    }

    /**
     * @return what is wrong, to follow the text in a message;
     *         for example "is not a valid date"
     */
    public String reason() {
      return reason;
    }
  }

  /**
   * Format the value.
   * @param value a date/time value, see the class description
   * @return unmasked text, empty for null
   * @throws ParseException if the value can't be formatted
   */
  @Override
  public String valueToString(Object value) throws ParseException {
    if (value == null)
      return "";
    Temporal t = toKind(value, kind);
    if (t == null)
      throw new ParseException(sf("%s: can't format %s",
                                  kind, value.getClass().getSimpleName()), 0);
    return formatter.format(t);
  }

  /**
   * A {@link Timestamp} for the local date-time, which must exist in the
   * JVM's time zone.
   * @param ldt local date-time
   * @return the timestamp
   * @throws ParseException if ldt is in a DST gap
   */
  static Timestamp toTimestamp(LocalDateTime ldt) throws ParseException {
    Timestamp ts = Timestamp.valueOf(ldt);
    // Timestamp.valueOf moves a time in the gap forward; if it doesn't
    // come back the same, the local time does not exist.
    if (!ts.toLocalDateTime().equals(ldt)) {
      String reason = sf("does not exist in time zone %s", ZoneId.systemDefault());
      throw new InvalidDateTimeException(sf("%s %s", ldt, reason), reason, 0);
    }
    return ts;
  }

  /**
   * Convert a date/time value to the java.time type for the kind:
   * LocalDate, LocalTime or LocalDateTime. A date for a timestamp is at
   * midnight; a time for a timestamp is on 1970-01-01.
   * @param value date/time value
   * @param kind target
   * @return converted value, null if the value is not a date/time
   */
  static Temporal toKind(Object value, Kind kind) {
    Temporal t = toJavaTime(value);
    return switch (t) {
      case null -> null;
      case LocalDateTime ldt -> switch (kind) {
        case DATE -> ldt.toLocalDate();
        case TIME -> ldt.toLocalTime();
        case TIMESTAMP -> ldt;
      };
      case LocalDate ld -> switch (kind) {
        case DATE -> ld;
        case TIME -> null;
        case TIMESTAMP -> ld.atStartOfDay();
      };
      case LocalTime lt -> switch (kind) {
        case DATE -> null;
        case TIME -> lt;
        case TIMESTAMP -> LocalDate.EPOCH.atTime(lt);
      };
      default -> null;
    };
  }

  /**
   * Convert a date/time value to LocalDate, LocalTime or LocalDateTime;
   * java.util.Date is in the JVM's time zone.
   * @param value date/time value
   * @return converted value, null if not a date/time
   */
  static Temporal toJavaTime(Object value) {
    return switch (value) {
      case LocalDate ld -> ld;
      case LocalTime lt -> lt;
      case LocalDateTime ldt -> ldt;
      case java.sql.Date d -> d.toLocalDate();
      case Time t -> DateTime.toLocalTime(t);
      case Timestamp ts -> ts.toLocalDateTime();
      case java.util.Date d -> LocalDateTime.ofInstant(Instant.ofEpochMilli(d.getTime()),
                                                       ZoneId.systemDefault());
      case null, default -> null;
    };
  }
}
// vi: sw=2 ts=8
