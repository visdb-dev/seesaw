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

import java.sql.JDBCType;
import java.text.ParseException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.Temporal;
import java.util.List;
import java.util.Optional;

import dev.visdb.seesaw.datasources.ConvertType;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;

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
  /** The column's fraction of second digits, scale; null if not known. */
  private Integer columnFractionDigits;
  /** The application's fraction of second digits for a _FRAC format. */
  private Integer appFractionDigits;

  /** Fraction of second digits of a _FRAC format when the column's are not known. */
  public static final int DEFAULT_FRACTION_DIGITS = 3;

  /**
   * Create.
   * @param factory formatter factory
   */
  public DateTimeField(AbstractFormatterFactory factory) {
    super(factory);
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
      case SsDateField f -> Kind.DATE;
      case SsTimeField f -> Kind.TIME;
      case SsTimestampField f -> Kind.TIMESTAMP;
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
   * TIMESTAMP column. A _FRAC format, such as
   * {@link SsFormat#TIME_HHMMSS_FRAC}, then shows that many digits.
   */
  @Override
  public void metadataChange() {
    super.metadataChange();
    columnFractionDigits = null;
    if (getRowSet() != null && getColumnName() != null) {
      JDBCType type = getColumnJDBCType();
      if (type == JDBCType.TIME || type == JDBCType.TIMESTAMP) {
        Optional<Integer> scale = RowSetOps.getScale(getRowSet(), getColumnName());
        columnFractionDigits = scale.orElse(null);
      }
    }
    updateFractionDigits();
  }

  /**
   * The fraction of second digits of a _FRAC format, such as
   * {@link SsFormat#TIME_HHMMSS_FRAC}; this overrides the column's scale.
   * Ignored for other formats.
   * @param fractionDigits 0 to 9; null to use the column's scale, or
   *        {@link #DEFAULT_FRACTION_DIGITS} if not known
   */
  public void setFractionDigits(Integer fractionDigits) {
    if (fractionDigits != null && (fractionDigits < 0 || fractionDigits > 9))
      throw new IllegalArgumentException("fraction digits: " + fractionDigits);
    appFractionDigits = fractionDigits;
    updateFractionDigits();
  }

  /**
   * The application's fraction of second digits for a _FRAC format.
   * @return digits, null if not set
   */
  public Integer getFractionDigits() {
    return appFractionDigits;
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

  /** For a _FRAC format, rebuild the formatter if the digits change. */
  private void updateFractionDigits() {
    SsFormat format = getSsFormat();
    DateTimeConverter dtc = getConverter();
    if (format == null || dtc == null
        || format.fractionDigits() != SsFormat.FRACTION_FROM_COLUMN)
      return;
    int digits = appFractionDigits != null ? appFractionDigits
                 : columnFractionDigits != null ? Math.min(9, Math.max(0, columnFractionDigits))
                 : DEFAULT_FRACTION_DIGITS;
    if (digits == dtc.getFractionDigits())
      return;
    AbstractFormatterFactory factory = switch (dtc.getKind()) {
      case TIME -> SsTimeField.createFormatterFactory(format, digits);
      case TIMESTAMP -> SsTimestampField.createFormatterFactory(format, digits);
      case DATE -> null;
    };
    if (factory == null)
      return;
    setFormatterFactory(factory);
    FormatterAssist.adjustNullFormatter(this);
    revalidate();
  }

  /**
   * Create a date/time formatter factory; a fraction of second follows
   * the mask and edit pattern.
   * @param format format
   * @param kind what the field holds
   * @param mask mask without the fraction
   * @param editPattern edit pattern without the fraction
   * @param fractionDigits for a _FRAC format; -1 for
   *        {@link #DEFAULT_FRACTION_DIGITS}
   * @return factory
   */
  static MaskFormatterFactory createFormatterFactory(SsFormat format, Kind kind, String mask,
                                                     String editPattern, int fractionDigits) {
    int digits = format.fractionDigits();
    if (digits == SsFormat.FRACTION_FROM_COLUMN)
      digits = fractionDigits >= 0 ? fractionDigits : DEFAULT_FRACTION_DIGITS;
    return new MaskFormatterFactory.Builder<>(
        digits == 0 ? mask : mask + "." + "*".repeat(digits))
        .ssFormat(format)
        .stringValidator(DateTimeField::stringValidator)
        .converter(new DateTimeConverter(kind, editPattern, digits))
        .validCharacters(digits == 0 ? null : "0123456789_")
        .placeholderCharacter('_')
        .build();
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
   * column's scale; the database rounds or truncates it.
   * <p>
   * A warning if the format has a fraction of second, such as
   * {@link SsFormat#TIME_HHMMSS_SSS}, and the value has more digits than
   * it shows; an edit would drop them.
   */
  @Override
  public ValidationCheck componentValidate() {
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
    // TODO: whether the database rounds or truncates differs by server;
    //       ask DbSupport once it says.
    if (columnFractionDigits != null) {
      int nanos = switch (value) {
        case LocalDateTime ldt -> ldt.getNano();
        case LocalTime lt -> lt.getNano();
        case LocalDate _ -> 0;
        default -> 0;
      };
      int digits = fractionDigits(nanos);
      if (digits > columnFractionDigits)
        return ValidationCheck.warning(sf("%s: %d second decimals, max %d; DB rounds",
                                          col, digits, columnFractionDigits));
    }
    return ValidationCheck.OK;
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
