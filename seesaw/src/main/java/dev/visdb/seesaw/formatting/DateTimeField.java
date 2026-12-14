/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2024-2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.formatting;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.Temporal;
import java.util.List;
import java.util.Optional;

import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.ConvertType;
import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;
import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Base class for date time fields; provides specialized component validation.
 * <p>
 * The text is parsed by the field's own type, date, time or timestamp; see
 * {@link DateTimeConverter}. {@link #componentValidate()} then checks that
 * the value fits the bound column.
 */
@SuppressWarnings("serial")
abstract public class DateTimeField extends Field {
  private static final Logger logger = JStuff.getLogger();
  /** The column's fraction of second digits, scale; null if not known. */
  private Integer columnFractionDigits;
  private Optional<RoundingMode> columnRounding = Optional.empty();
  private Optional<EndOfDay> columnEndOfDay = Optional.empty();
  /** The format; null if made with a formatter factory. */
  private final SsDateTimeFormat dateTimeFormat;

  /**
   * Create.
   * @param factory formatter factory
   */
  public DateTimeField(AbstractFormatterFactory factory) {
    this(null, factory);
  }

  /**
   * Create.
   * @param format the format; its kind must be the field's
   * @param kind the field's kind
   * @throws SsFormatException if the format is another kind
   */
  DateTimeField(SsDateTimeFormat format, Kind kind) {
    this(checkKind(format, kind), format.createFormatterFactory(null));
  }

  /**
   * Create.
   * @param format the format of the factory; null if not known
   * @param factory formatter factory
   */
  DateTimeField(SsDateTimeFormat format, AbstractFormatterFactory factory) {
    super(factory);
    dateTimeFormat = format;
  }

  /**
   * The format of an {@link SsFormat}; a format of another type logs an
   * error and the kind's default is used.
   * @param format format
   * @param kind the field's kind
   * @return the format
   */
  static SsDateTimeFormat toFormat(SsFormat format, Kind kind) {
    SsFormat type = switch (kind) {
      case DATE -> SsFormat.DATE;
      case TIME -> SsFormat.TIME;
      case TIMESTAMP -> SsFormat.TIMESTAMP;
    };
    if (format.getType() != type) {
      logger.log(Level.ERROR, () -> sf("%s is not a %s, using default", format, type));
      return SsDateTimeFormat.of(type);
    }
    return SsDateTimeFormat.of(format);
  }

  private static SsDateTimeFormat checkKind(SsDateTimeFormat format, Kind kind) {
    if (format.getKind() != kind)
      throw new SsFormatException(sf("%s: is not a %s format", format, kind));
    return format;
  }

  /**
   * The format the field was created with.
   * @return the format; null if the field was made with a formatter factory
   */
  public SsDateTimeFormat getDateTimeFormat() {
    return dateTimeFormat;
  }

  /**
   * What this field holds: date, time or timestamp.
   * From the formatter factory's {@link DateTimeConverter}, else the class.
   * @return kind, null if not known
   */
  public Kind getKind() {
    if (getFormatterFactory() instanceof FormatterFactory ff
        && ff.getConverter() instanceof DateTimeConverter dtc)
      return dtc.getKind();
    return switch (this) {
      case SsDateField _ -> Kind.DATE;
      case SsTimeField _ -> Kind.TIME;
      case SsTimestampField _ -> Kind.TIMESTAMP;
      default -> null;
    };
  }

  /**
   * Sets the value of the field to an initial state consistent with
   * the AllowNull property. If not AllowNull then the current date
   * and/or time, to the fraction of second digits the field shows.
   */
  @Override
  public void cleanField() {
    if (getAllowNull()) {
      setValue(null);
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    int unit = (int) Math.pow(10, 9 - getShownFractionDigits());
    now = now.withNano(now.getNano() / unit * unit);
    Kind kind = getKind();
    try {
      setValue(ConvertType.convertToType(now, kind == null ? JDBCType.TIMESTAMP
                                                           : kind.jdbcType()));
    } catch (SQLException ex) {
      setValue(now);
    }
  }

  /**
   * Read the fraction of second digits, the scale, of a TIME or
   * TIMESTAMP column. A format that takes the fraction from the column,
   * see {@link SsDateTimeFormat.Builder#fractionFromColumn()}, then shows
   * that many digits.
   */
  @Override
  public void metadataChange() {
    super.metadataChange();
    columnFractionDigits = null;
    columnRounding = Optional.empty();
    columnEndOfDay = Optional.empty();
    if (getRowSet() != null && getColumnName() != null && getColumnIndex() > 0) {
      JDBCType type = getColumnJDBCType();
      if (type == JDBCType.TIME || type == JDBCType.TIMESTAMP) {
        Optional<ColumnInfo> info = RowSetOps.columnInfo(getRowSet(), getColumnIndex());
        if (info.isPresent()) {
          columnFractionDigits = info.get().fractionDigits().orElse(null);
          columnRounding = info.get().rounding();
          columnEndOfDay = info.get().endOfDay();
        }
      }
    }
    updateFractionDigits();
  }

  /**
   * The fraction of second digits shown.
   * @return digits; 0 if none, or no seconds are shown
   */
  public int getShownFractionDigits() {
    DateTimeConverter dtc = getConverter();
    return dtc != null && dtc.showsSeconds() ? dtc.getFractionDigits() : 0;
  }

  private DateTimeConverter getConverter() {
    return getFormatterFactory() instanceof FormatterFactory ff
           && ff.getConverter() instanceof DateTimeConverter dtc ? dtc : null;
  }

  /** If the fraction comes from the column, rebuild the formatter if it changes. */
  private void updateFractionDigits() {
    DateTimeConverter dtc = getConverter();
    if (dateTimeFormat == null || dtc == null
        || dateTimeFormat.fractionDigits(columnFractionDigits) == dtc.getFractionDigits())
      return;
    logger.log(Level.DEBUG, () -> sf("%s: fraction digits %d to %d, column scale %s",
                                     getColumnForLog(), dtc.getFractionDigits(),
                                     dateTimeFormat.fractionDigits(columnFractionDigits),
                                     columnFractionDigits));
    setFormatterFactory(dateTimeFormat.createFormatterFactory(columnFractionDigits));
    FormatterAssist.adjustNullFormatter(this);
    revalidate();
  }

  /**
   * {@inheritDoc }
   * Text that has the form of a date/time but is not one, such as
   * 02/30/2020, 24:00:00 or a time in the DST gap, says so.
   */
  @Override
  public ValidationCheck baseValidate() {
    ValidationCheck check = super.baseValidate();
    if (!check.isError())
      return check;
    String reason = invalidReason();
    return reason == null ? check
           : ValidationCheck.error(sf("%s: %s %s", getDisplayColumnName(), getText(), reason));
  }

  /** @return why complete text is not a valid date/time, else null */
  private String invalidReason() {
    try {
      AbstractFormatter formatter = getFormatter();
      if (formatter != null)
        formatter.stringToValue(getText());
    } catch (DateTimeConverter.InvalidDateTimeException ex) {
      return ex.reason();
    } catch (ParseException ex) {
      // Incomplete or the wrong form: format mismatch.
    }
    return null;
  }

  /**
   * {@inheritDoc }
   * Also check that the value fits the column. An error if part of the
   * value would be lost: the time of day for a DATE column, the date for
   * a TIME column, or a time with no date for a DATE or TIMESTAMP column.
   * A warning if the value has more fraction of second digits than the
   * column's scale; the database rounds or truncates it. If it rounds up
   * to 24:00:00, the message says what the database stores, see
   * {@link dev.visdb.seesaw.datasources.DbSupport#endOfDayRounding
   * endOfDayRounding}; an error if the database refuses it.
   * <p>
   * A warning if the format has a fraction of second and the value has
   * more digits than it shows; an edit would drop them.
   * <p>
   * A warning, not an error, if the field is empty because the database
   * holds a value java.time can't, such as {@code 0000-00-00} or
   * {@code 24:00:00}, see {@link RowSetOps#unheldText(javax.sql.RowSet, int)};
   * nothing is written unless the user enters a value. An error would keep
   * focus in the field until a value is entered.
   */
  @Override
  public ValidationCheck componentValidate() {
    if (getValue() == null && getRowSet() != null && getColumnIndex() > 0) {
      Optional<String> unheld = RowSetOps.unheldText(getRowSet(), getColumnIndex());
      if (unheld.isPresent())
        return ValidationCheck.warning(sf("%s: DB holds %s", getDisplayColumnName(),
                                          unheld.get()));
    }
    ValidationCheck check = super.componentValidate();
    if (check.isError())
      return check;
    return check.worse(checkColumnFit()).worse(checkShown());
  }

  private ValidationCheck checkShown() {
    DateTimeConverter dtc = getConverter();
    if (dtc == null || !dtc.showsSeconds() || dtc.getFractionDigits() == 0
        || getValue() == null)
      return ValidationCheck.OK;
    int digits = switch (DateTimeConverter.toKind(getValue(), dtc.getKind())) {
      case LocalDateTime ldt -> fractionDigits(ldt.getNano());
      case LocalTime lt -> fractionDigits(lt.getNano());
      case null, default -> 0;
    };
    int shown = dtc.getFractionDigits();
    return digits <= shown ? ValidationCheck.OK
           : ValidationCheck.warning(sf("%s: shows %d of %d second decimals",
                                        getDisplayColumnName(), shown, digits));
  }

  private ValidationCheck checkColumnFit() {
    Kind kind = getKind();
    if (kind == null || getValue() == null || getRowSet() == null || getColumnName() == null)
      return ValidationCheck.OK;
    Temporal value = DateTimeConverter.toKind(getValue(), kind);
    if (value == null)
      return ValidationCheck.OK;
    JDBCType column = getColumnJDBCType();
    String col = getDisplayColumnName();
    switch (column) {
      case DATE -> {
        if (kind == Kind.TIME)
          return ValidationCheck.error(sf("%s: DATE needs a date", col));
        if (value instanceof LocalDateTime ldt && !ldt.toLocalTime().equals(LocalTime.MIDNIGHT))
          return ValidationCheck.error(sf("%s: DATE drops the time", col));
      }
      case TIME -> {
        if (kind == Kind.DATE)
          return ValidationCheck.error(sf("%s: TIME needs a time", col));
        if (kind == Kind.TIMESTAMP)
          return ValidationCheck.error(sf("%s: TIME drops the date", col));
      }
      case TIMESTAMP -> {
        if (kind == Kind.TIME)
          return ValidationCheck.error(sf("%s: TIMESTAMP needs a date", col));
      }
      default -> { return ValidationCheck.OK; }
    }
    ValidationCheck year = checkYear(col, value);
    if (year.isError())
      return year;
    if (columnFractionDigits != null)
      return checkExcessDigits(col, value, columnFractionDigits, columnRounding,
                               columnEndOfDay);
    return ValidationCheck.OK;
  }

  /** Every database tested stores years 0001 to 9999. */
  static final int MIN_YEAR = 1;
  static final int MAX_YEAR = 9999;

  /**
   * An error if the value's year is outside {@value #MIN_YEAR} to
   * {@value #MAX_YEAR}; databases reject it or change it.
   * @param col column name for the message
   * @param value LocalDate, LocalTime or LocalDateTime
   * @return the check
   */
  static ValidationCheck checkYear(String col, Temporal value) {
    int year = switch (value) {
      case LocalDateTime ldt -> ldt.getYear();
      case LocalDate ld -> ld.getYear();
      default -> MIN_YEAR;
    };
    if (year < MIN_YEAR)
      return ValidationCheck.error(sf("%s: year %04d, min %04d", col, year, MIN_YEAR));
    if (year > MAX_YEAR)
      return ValidationCheck.error(sf("%s: year %d, max %d", col, year, MAX_YEAR));
    return ValidationCheck.OK;
  }

  /**
   * A warning if the value has more fraction of second digits than the
   * column holds, saying how the database rounds; if it rounds up to
   * 24:00:00, what the database stores, or an error if it refuses it.
   * @param col column name for the message
   * @param value LocalTime or LocalDateTime
   * @param columnDigits the column's fraction of second digits
   * @param rounding the column's rounding
   * @param endOfDay the column's end of day rounding
   * @return the check
   */
  static ValidationCheck checkExcessDigits(String col, Temporal value, int columnDigits,
                                           Optional<RoundingMode> rounding,
                                           Optional<EndOfDay> endOfDay) {
    int nanos = switch (value) {
      case LocalDateTime ldt -> ldt.getNano();
      case LocalTime lt -> lt.getNano();
      default -> 0;
    };
    int digits = fractionDigits(nanos);
    if (digits <= columnDigits)
      return ValidationCheck.OK;
    String excess = sf("%s: %d second decimals, max %d; ", col, digits, columnDigits);
    if (!roundsToEndOfDay(value, columnDigits, rounding))
      return ValidationCheck.warning(excess + NumberField.roundingText(rounding));
    if (endOfDay.isEmpty())
      return ValidationCheck.warning(excess + "DB may round to midnight");
    if (endOfDay.get() == EndOfDay.ERROR)
      return ValidationCheck.error(excess + "DB rejects a time that rounds to midnight");
    return ValidationCheck.warning(excess + "DB stores "
                                   + endOfDayText(value, columnDigits, endOfDay.get()));
  }

  /**
   * Whether the value rounds up to 24:00:00 with the column's digits:
   * 23:59:59 and a fraction that rounds to a whole second. Unknown
   * rounding is taken as half up.
   */
  private static boolean roundsToEndOfDay(Temporal value, int columnDigits,
                                  Optional<RoundingMode> rounding) {
    LocalTime t = switch (value) {
      case LocalDateTime ldt -> ldt.toLocalTime();
      case LocalTime lt -> lt;
      default -> null;
    };
    if (rounding.orElse(null) == RoundingMode.DOWN)
      return false;
    if (t == null || t.getHour() != 23 || t.getMinute() != 59 || t.getSecond() != 59)
      return false;
    BigDecimal fraction = BigDecimal.valueOf(t.getNano()).movePointLeft(9);
    return fraction.setScale(columnDigits, rounding.orElse(RoundingMode.HALF_UP))
        .compareTo(BigDecimal.ONE) >= 0;
  }

  /** What the database stores for a value that rounds to 24:00:00. */
  private static String endOfDayText(Temporal value, int columnDigits, EndOfDay endOfDay) {
    LocalDate date = value instanceof LocalDateTime ldt ? ldt.toLocalDate() : null;
    String time = switch (endOfDay) {
      case CLAMPS -> "23:59:59" + (columnDigits == 0 ? "" : "." + "9".repeat(columnDigits));
      case ROLLS_TO_24 -> "24:00:00";
      case WRAPS_TO_ZERO, NEXT_DAY, ERROR -> "00:00:00";
    };
    if (date == null)
      return time;
    if (endOfDay == EndOfDay.NEXT_DAY)
      date = date.plusDays(1);
    return date + " " + time;
  }

  /** Fraction of second digits, without trailing zeros. */
  private static int fractionDigits(int _nanos) {
    int nanos = _nanos;
    if (nanos == 0)
      return 0;
    int digits = 9;
    while (nanos % 10 == 0) {
      nanos /= 10;
      digits--;
    }
    return digits;
  }

  /**
   * Text that has no user input is valid only if null is allowed.
   * Parsing, by the field's own type, is done by {@link DateTimeConverter};
   * before, this parsed the text by the column's type, so an unbound
   * field, or one bound to a column of another date/time type, was never
   * valid.
   * @param strings text to check: list[0] is masked, list[1] is plain
   * @param comp the component
   * @return false if the component does not have valid data.
   */
  public static boolean stringValidator(List<String> strings, RSC comp) {
    if (!(comp instanceof DateTimeField dtfield))
      return false;
    return dtfield.containsUserText() || dtfield.getAllowNull();
  }
}
// vi: sw=2 ts=8
