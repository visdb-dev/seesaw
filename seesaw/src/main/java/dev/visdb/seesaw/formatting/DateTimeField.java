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
import java.time.temporal.ChronoUnit;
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
   * and/or time, to the second.
   */
  @Override
  public void cleanField() {
    if (getAllowNull()) {
      setValue(null);
      return;
    }
    LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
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
   * TIMESTAMP column.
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
   */
  @Override
  public ValidationCheck componentValidate() {
    ValidationCheck check = super.componentValidate();
    if (check.isError())
      return check;
    return check.worse(checkColumnFit());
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
        case LocalDate ld -> 0;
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
  private static int fractionDigits(int nanos) {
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
