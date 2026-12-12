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

import java.math.RoundingMode;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.Optional;

/**
 * What SeeSaw needs to know about a column, from its metadata and the
 * {@link DbSupport}. Get it with
 * {@link RowSetOps#columnInfo(java.sql.ResultSet, int)}, which caches it.
 *
 * @param type the column's type, as SeeSaw should treat it; see
 *        {@link DbSupport#columnType(ResultSetMetaData, int)}
 * @param integerDigits for DECIMAL and NUMERIC, the most digits before the
 *        decimal point; empty if there is no limit or it's unknown
 * @param fractionDigits for DECIMAL and NUMERIC, the most digits after the
 *        decimal point; for TIME and TIMESTAMP, the fraction of second
 *        digits; empty if there is no limit or it's unknown
 * @param rounding how the database handles a value with more fraction
 *        digits than the column holds: {@link RoundingMode#HALF_UP},
 *        {@link RoundingMode#HALF_EVEN}, {@link RoundingMode#DOWN}
 *        (truncates); empty if unknown;
 *        see {@link DbSupport#fractionRounding(JDBCType)}
 * @param endOfDay for TIME and TIMESTAMP, what the database stores when a
 *        value rounds up to the end of the day; empty if unknown;
 *        see {@link DbSupport#endOfDayRounding(JDBCType)}
 */
public record ColumnInfo(JDBCType type,
                         Optional<Integer> integerDigits,
                         Optional<Integer> fractionDigits,
                         Optional<RoundingMode> rounding,
                         Optional<EndOfDay> endOfDay) {
  /**
   * A precision above this is taken as "no limit". PostgreSQL reports
   * 131089 for a NUMERIC declared without a precision.
   */
  public static final int MAX_SENSIBLE_PRECISION = 1000;

  /** The most fraction of second digits; nanoseconds. */
  public static final int MAX_FRACTION_OF_SECOND_DIGITS = 9;

  /**
   * Build the column's info from its metadata, with the specified type,
   * rounding and end of day. This is the default {@link DbSupport#columnInfo}.
   * <ul>
   * <li>DECIMAL, NUMERIC: precision and scale. A precision of 0 or more than
   *     {@link #MAX_SENSIBLE_PRECISION} means no limit, for both. A negative
   *     scale (Oracle) means no fraction digits.
   * <li>TIME, TIMESTAMP and their WITH_TIMEZONE forms: the scale, 0 to 9,
   *     is the fraction of second digits.
   * <li>Other types: no limits.
   * </ul>
   * @param md metadata
   * @param column column, starting at 1
   * @param type the column's type, possibly corrected by DbSupport
   * @param rounding the rounding for the type
   * @param endOfDay the end of day rounding for the type
   * @return the info
   * @throws SQLException
   */
  public static ColumnInfo fromMetaData(ResultSetMetaData md, int column, JDBCType type,
                                        Optional<RoundingMode> rounding,
                                        Optional<EndOfDay> endOfDay)
      throws SQLException {
    Optional<Integer> integerDigits = Optional.empty();
    Optional<Integer> fractionDigits = Optional.empty();
    switch (type) {
      case DECIMAL, NUMERIC -> {
        int precision = md.getPrecision(column);
        int scale = md.getScale(column);
        if (precision > 0 && precision <= MAX_SENSIBLE_PRECISION) {
          if (scale < 0) {
            integerDigits = Optional.of(precision - scale);
            fractionDigits = Optional.of(0);
          } else {
            integerDigits = Optional.of(Math.max(0, precision - scale));
            fractionDigits = Optional.of(scale);
          }
        }
      }
      case TIME, TIMESTAMP, TIME_WITH_TIMEZONE, TIMESTAMP_WITH_TIMEZONE -> {
        int scale = md.getScale(column);
        if (scale >= 0 && scale <= MAX_FRACTION_OF_SECOND_DIGITS)
          fractionDigits = Optional.of(scale);
      }
      default -> { }
    }
    return new ColumnInfo(type, integerDigits, fractionDigits, rounding, endOfDay);
  }
}
// vi: sw=2 ts=8
