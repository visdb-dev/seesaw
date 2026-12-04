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

import java.lang.System.Logger;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;
import dev.visdb.seesaw.utils.JStuff;

import static java.lang.System.Logger.Level.DEBUG;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * The format of a date, time or timestamp field: the order of the date's
 * parts and their separator, and the fraction of second digits. Made with
 * a builder:
 * <pre>{@code
 * SsDateTimeFormat format = SsDateTimeFormat.timestamp()
 *     .dateOrder(DateOrder.YMD).separator('-')  // or .locale(Locale.UK)
 *     .fraction(3)                              // or .fractionFromColumn()
 *     .build();
 * SsTimestampField field = new SsTimestampField(format);
 * }</pre>
 * The year always has 4 digits and the time is 24 hour. Display and edit use
 * the same mask.
 * <p>
 * The fraction of second is shown with all of its digits; when typing,
 * trailing digits may be left blank. By default a TIME or TIMESTAMP shows as
 * many fraction digits as the bound column's scale, none if the field is
 * not bound.
 * <p>
 * A format is immutable. {@link Builder#build()} throws
 * {@link SsFormatException} if settings conflict.
 */
public final class SsDateTimeFormat {
  /** The order of the parts of a date. */
  public enum DateOrder {
    /** month, day, year; for example 12/31/2026 */
    MDY,
    /** day, month, year; for example 31/12/2026 */
    DMY,
    /** year, month, day; for example 2026-12-31 */
    YMD;
  }

  private static final Logger logger = JStuff.getLogger();

  private static final String MASK_SPECIAL = "#ULA?*H'";

  private final Kind kind;
  private final DateOrder dateOrder;
  private final char separator;
  /** null: from the column. */
  private final Integer fraction;
  private final boolean hasTime;

  private SsDateTimeFormat(Builder b, DateOrder dateOrder, char separator) {
    this.kind = b.kind;
    this.dateOrder = dateOrder;
    this.separator = separator;
    this.fraction = b.fraction;
    this.hasTime = b.hasTime;
  }

  /** @return a builder for a date; default MDY with '/' */
  public static Builder date() {
    return new Builder(Kind.DATE);
  }

  /** @return a builder for a time */
  public static Builder time() {
    return new Builder(Kind.TIME);
  }

  /** @return a builder for a timestamp; default YMD with '-' */
  public static Builder timestamp() {
    return new Builder(Kind.TIMESTAMP);
  }

  /**
   * The format of an {@link SsFormat} date/time constant, such as
   * {@link SsFormat#DATE_DDMMYYYY_SLASH}; the type, such as
   * {@link SsFormat#TIME}, gives the default.
   * @param _format a DATE, TIME or TIMESTAMP format
   * @return the format
   * @throws SsFormatException if not a date/time format, or not supported
   */
  @SuppressWarnings("deprecation") // TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ
  public static SsDateTimeFormat of(SsFormat _format) {
    SsFormat format = SsFormat.getActualFormat(Objects.requireNonNull(_format));
    return switch (format) {
      case DATE_MMDDYYYY_SLASH -> date().dateOrder(DateOrder.MDY).separator('/').build();
      case DATE_DDMMYYYY_SLASH -> date().dateOrder(DateOrder.DMY).separator('/').build();
      case DATE_YYYYMMDD_STROKE -> date().dateOrder(DateOrder.YMD).separator('-').build();
      case TIME_HHMMSS -> time().build();
      case TIMESTAMP_YYYYMMDD_STROKE_HHMMSS -> timestamp().build();
      case TIMESTAMP_YYYYMMDD_STROKE -> timestamp().dateOnly().build();
      case TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ ->
        throw new SsFormatException(sf("%s: not supported", format));
      default -> throw new SsFormatException(sf("%s: not a date/time format", format));
    };
  }

  /** @return what the field holds: date, time or timestamp */
  public Kind getKind() {
    return kind;
  }

  /** @return the date order; null for a time */
  public DateOrder getDateOrder() {
    return dateOrder;
  }

  /** @return the date separator; 0 for a time */
  public char getSeparator() {
    return separator;
  }

  /**
   * The fraction of second digits.
   * @return 0 to 9; null if the digits come from the column's scale
   */
  public Integer getFraction() {
    return fraction;
  }

  /** @return true if the format shows a time of day, with seconds */
  public boolean hasTime() {
    return hasTime;
  }

  /**
   * The {@link SsFormat} that matches this format, else its type such as
   * {@link SsFormat#DATE}. The fraction of second is not considered.
   * @return the format
   */
  public SsFormat getSsFormat() {
    return switch (kind) {
      case DATE -> separator == '/' && dateOrder == DateOrder.MDY ? SsFormat.DATE_MMDDYYYY_SLASH
                   : separator == '/' && dateOrder == DateOrder.DMY ? SsFormat.DATE_DDMMYYYY_SLASH
                   : separator == '-' && dateOrder == DateOrder.YMD ? SsFormat.DATE_YYYYMMDD_STROKE
                   : SsFormat.DATE;
      case TIME -> SsFormat.TIME_HHMMSS;
      case TIMESTAMP -> separator != '-' || dateOrder != DateOrder.YMD ? SsFormat.TIMESTAMP
                        : hasTime ? SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS
                        : SsFormat.TIMESTAMP_YYYYMMDD_STROKE;
    };
  }

  /**
   * The fraction of second digits shown, given the column's.
   * @param columnFraction the column's scale; null if not known
   * @return 0 to 9
   */
  int fractionDigits(Integer columnFraction) {
    if (!hasTime)
      return 0;
    if (fraction != null)
      return fraction;
    return columnFraction == null ? 0 : Math.min(9, Math.max(0, columnFraction));
  }

  /** @return the mask, without a fraction of second */
  String mask() {
    StringBuilder sb = new StringBuilder();
    if (kind != Kind.TIME) {
      String sep = MASK_SPECIAL.indexOf(separator) >= 0 ? "'" + separator : "" + separator;
      sb.append(switch (dateOrder) {
        case MDY, DMY -> "##" + sep + "##" + sep + "####";
        case YMD -> "####" + sep + "##" + sep + "##";
      });
    }
    if (hasTime)
      sb.append(sb.isEmpty() ? "" : " ").append("##:##:##");
    return sb.toString();
  }

  /** @return the edit pattern, without a fraction of second */
  String editPattern() {
    String date = kind == Kind.TIME ? "" : switch (dateOrder) {
      case MDY -> "MMddyyyy";
      case DMY -> "ddMMyyyy";
      case YMD -> "yyyyMMdd";
    };
    return hasTime ? date + "HHmmss" : date;
  }

  /**
   * Create the formatter factory.
   * @param columnFraction the column's scale; null if not known
   * @return factory
   */
  MaskFormatterFactory createFormatterFactory(Integer columnFraction) {
    int digits = fractionDigits(columnFraction);
    String mask = digits == 0 ? mask() : mask() + "." + "*".repeat(digits);
    logger.log(DEBUG, () -> sf("%s: column fraction %s, mask '%s', edit pattern %s, %d digits",
                               this, columnFraction, mask, editPattern(), digits));
    return new MaskFormatterFactory.Builder<>(mask)
        .ssFormat(getSsFormat())
        .stringValidator(DateTimeField::stringValidator)
        .converter(new DateTimeConverter(kind, editPattern(), digits))
        .validCharacters(digits == 0 ? null : "0123456789_")
        .placeholderCharacter('_')
        .build();
  }

  /** {@inheritDoc} */
  @Override
  public boolean equals(Object obj) {
    return obj instanceof SsDateTimeFormat o && kind == o.kind && dateOrder == o.dateOrder
           && separator == o.separator && Objects.equals(fraction, o.fraction)
           && hasTime == o.hasTime;
  }

  /** {@inheritDoc} */
  @Override
  public int hashCode() {
    return Objects.hash(kind, dateOrder, separator, fraction, hasTime);
  }

  /** {@inheritDoc} */
  @Override
  public String toString() {
    return sf("%s(%s%s%s%s)", kind, kind == Kind.TIME ? "" : dateOrder + " '" + separator + "'",
              kind == Kind.TIMESTAMP ? " " : "",
              hasTime ? "time" : "",
              hasTime ? " fraction " + (fraction == null ? "column" : fraction) : "");
  }

  /**
   * Build an {@link SsDateTimeFormat}. Settings that conflict, or are not
   * supported, throw {@link SsFormatException} from {@link #build()}.
   */
  public static final class Builder {
    private final Kind kind;
    private DateOrder dateOrder;
    private Character separator;
    private Locale locale;
    private Integer fraction;
    private boolean fractionSet;
    private boolean hasTime;
    private boolean masked = true;

    private Builder(Kind kind) {
      this.kind = kind;
      this.hasTime = kind != Kind.DATE;
    }

    /**
     * The order of the parts of the date.
     * @param val order
     * @return this
     */
    public Builder dateOrder(DateOrder val) {
      dateOrder = Objects.requireNonNull(val);
      return this;
    }

    /**
     * The separator between the parts of the date, such as '/', '-' or '.'.
     * @param val not a letter or digit
     * @return this
     */
    public Builder separator(char val) {
      separator = val;
      return this;
    }

    /**
     * Take the date order and separator from the locale's short date
     * format; the year still has 4 digits.
     * @param val locale
     * @return this
     */
    public Builder locale(Locale val) {
      locale = Objects.requireNonNull(val);
      return this;
    }

    /**
     * The fraction of second digits; this overrides the column's scale.
     * @param val 0 to 9
     * @return this
     */
    public Builder fraction(int val) {
      fraction = val;
      fractionSet = true;
      return this;
    }

    /**
     * Show as many fraction of second digits as the bound column's scale,
     * none if not bound. This is the default.
     * @return this
     */
    public Builder fractionFromColumn() {
      fraction = null;
      fractionSet = true;
      return this;
    }

    /**
     * Whether the field uses a mask. Only masked, the default, is
     * supported now; {@code false} is reserved for a plain text field.
     * @param val masked
     * @return this
     */
    public Builder masked(boolean val) {
      masked = val;
      return this;
    }

    /** A timestamp with a date and no time; TIMESTAMP_YYYYMMDD_STROKE. */
    Builder dateOnly() {
      hasTime = false;
      return this;
    }

    /**
     * Create the format.
     * @return the format
     * @throws SsFormatException if settings conflict or are not supported
     */
    public SsDateTimeFormat build() {
      List<String> errors = new ArrayList<>();
      if (!masked)
        errors.add("masked(false) is not yet supported");
      if (kind == Kind.TIME) {
        if (dateOrder != null || separator != null || locale != null)
          errors.add("a time has no date order, separator or locale");
      } else if (locale != null && (dateOrder != null || separator != null))
        errors.add("locale with dateOrder or separator");
      if (separator != null && (Character.isLetterOrDigit(separator)
                                || Character.isWhitespace(separator)))
        errors.add(sf("separator '%c' is a letter, digit or space", separator));
      if (fractionSet && !hasTime)
        errors.add(kind == Kind.DATE ? "a date has no fraction of second"
                                     : "a timestamp without a time has no fraction of second");
      if (fraction != null && (fraction < 0 || fraction > 9))
        errors.add(sf("fraction %d, must be 0 to 9", fraction));
      if (!errors.isEmpty())
        throw new SsFormatException(sf("%s: %s", kind, String.join("; ", errors)));

      if (kind == Kind.TIME)
        return new SsDateTimeFormat(this, null, (char)0);
      if (locale != null)
        return fromLocale();
      DateOrder order = dateOrder;
      char sep;
      if (order == null)
        order = kind == Kind.DATE ? DateOrder.MDY : DateOrder.YMD;
      if (separator != null)
        sep = separator;
      else
        sep = order == DateOrder.YMD ? '-' : '/';
      return new SsDateTimeFormat(this, order, sep);
    }

    private SsDateTimeFormat fromLocale() {
      String pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
          FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale);
      int y = pattern.indexOf('y');
      int m = pattern.indexOf('M');
      int d = pattern.indexOf('d');
      if (y < 0 || m < 0 || d < 0)
        throw new SsFormatException(sf("%s: locale %s, date pattern \"%s\" not supported",
                                       kind, locale, pattern));
      DateOrder order = y < m && m < d ? DateOrder.YMD
                        : d < m && m < y ? DateOrder.DMY
                        : m < d && d < y ? DateOrder.MDY
                        : null;
      Character sep = null;
      for (char c : pattern.toCharArray()) {
        if (c != '\'' && !Character.isLetterOrDigit(c) && !Character.isWhitespace(c)) {
          sep = c;
          break;
        }
      }
      if (order == null || sep == null)
        throw new SsFormatException(sf("%s: locale %s, date pattern \"%s\" not supported",
                                       kind, locale, pattern));
      return new SsDateTimeFormat(this, order, sep);
    }
  }
}
// vi: sw=2 ts=8
