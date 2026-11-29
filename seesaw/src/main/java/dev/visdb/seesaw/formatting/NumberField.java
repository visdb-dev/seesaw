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
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.sql.JDBCType;
import java.text.DecimalFormat;
import java.text.Format;
import java.text.NumberFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import javax.swing.SwingConstants;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.NumberFormatter;

import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.formatting.FormatterFactory.NullFormatter;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsComponent;

import static java.lang.System.Logger.Level.WARNING;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Number field; this class has methods to assist in accessing a NumberFormat.
 * Subclasses may create one or more formats for the FormatterFactory;
 * Often subclasses use a single format for the FormatterFactory's Formatters;
 * but they may use more than one and usually they will use the same parameters
 * for precision. In any event, the edit format is assumed the most precise;
 * the "get" methods in this class obtain the returned value from the
 * edit format. The set methods will update all the formats in the associated
 * factory and should be overridden if this is not wanted.
 * <p>
 * Note, the get/set methods do nothing when a Formatter's Format is not a
 * {@linkplain DecimalFormat}.
 */
@SuppressWarnings("serial")
public abstract class NumberField extends Field {
  /**
   * Take the supplied number format and configure it with defaults.
   * A number format that does big decimal.
   * @param f function that returns/creates a Format.
   * @return Format with some defaults
   */
  public static NumberFormat createNumberFormat(Supplier<NumberFormat> f) {
    NumberFormat format = f.get();
    if (format instanceof DecimalFormat df)
      df.setParseBigDecimal(true);
    return format;
  }

  /**
   * Error indicator for get*Param type of  methods.
   */
  enum Error {
    /** Not DefaultFormatterFactory */
    FACTORY,
    /** Not NumberFormatter */
    FORMATTER,
    /** Not NumberFormat */
    FORMAT,
    /** getNullFormatter formatter is neither NullFormatter nor null */
    NULL_FORMATTER,
  }

  /**
   * Check if the param is an error.
   * @param o check this
   * @return true if error
   */
  public static boolean isAccessError(Object o) {
    return o instanceof Error;
  }

  /**
   * Indicators for each {@link Format} for each of
   * a {@link DefaultFormatterFactory}'s formatter's param state.
   * On a read option, the elements are the values which are read;
   * on a write either null or error. A field may be {@linkplain Error}.
   */
  public record Params(Object defaultP, Object displayP, Object editP, Object nullP) {
    /**
     * Check if any of the elements is an error.
     * @return true if any error
     */
    public boolean hasAccessError() {
      return isAccessError(defaultP) || isAccessError(displayP) || isAccessError(editP)
          || isAccessError(nullP);
    }
  }

  /**
   * Constructor.
   * @param factory formatter factory
   */
  @SuppressWarnings("OverridableMethodCallInConstructor")
  public NumberField(AbstractFormatterFactory factory) {
    super(factory);
    setHorizontalAlignment(SwingConstants.RIGHT);
    setValidationMsg(Validation.COMPONENT, componentError);
    applyDigits();
  }

  private static final Function<SsComponent, String> componentError = (ssComp) -> {
    NumberField nf = (NumberField)ssComp;
    if (nf.fitError != null)
      return sf("Doesn't fit %s: %s", nf.getColumnName(), nf.fitError);
    if (nf.getValue() == null)
      return sf("Null not allowed for %s", nf.getColumnName());
    return Validation.COMPONENT + " failed";
  };

  /**
   * Sets the value of the field to an initial state consistent with
   * the AllowNull property. If not AllowNull then 0.
   */
  @Override
  public void cleanField() {
    setValue(getAllowNull() ? null : 0);
  }

  //////////////////////////////////////////////////////////////////////
  //
  // Integer and fraction digits.
  //
  // A limit set by the application is kept in the SsNumberFormatters,
  // so it goes with the factory. A limit from the column's metadata,
  // DECIMAL or NUMERIC precision and scale, is kept here.
  // Limits are checked by componentValidate; they never truncate or round
  // the value. The edit format shows the exact value. The display format
  // shows the fraction digits limit, or all digits if there is no limit.
  //

  /** Column integer digits, precision - scale; null if not known. */
  private Integer columnIntegerDigits;
  /** Column fraction digits, scale; null if not known. */
  private Integer columnFractionDigits;
  /** Why componentValidate failed; null if it did not fail on a limit. */
  private String fitError;
  /** Last fit warning logged, with its value; log only when it changes. */
  private String fitWarning;
  private static final Logger logger = JStuff.getLogger();

  /**
   * Set the most digits allowed before the decimal point; a value with
   * more is an error, it is not truncated. For SsPercentField the digits
   * are those of the percent shown.
   * @param integerDigits integer digits, null for no limit
   */
  public void setIntegerDigits(Integer integerDigits) {
    forEachSsNumberFormatter((f) -> f.setIntegerDigits(integerDigits));
    applyDigits();
    decorate();
  }

  /**
   * Set the most digits allowed after the decimal point; a value with
   * more is an error, it is not rounded. For SsPercentField the digits
   * are those of the percent shown. Display shows this many digits,
   * at most; SsCurrencyField shows exactly this many.
   * @param fractionDigits fraction digits, null for no limit
   */
  public void setFractionDigits(Integer fractionDigits) {
    forEachSsNumberFormatter((f) -> f.setFractionDigits(fractionDigits));
    applyDigits();
    decorate();
  }

  /**
   * The most digits allowed before the decimal point: the application's
   * limit, else from the column's precision and scale.
   * @return integer digits, -1 if there is no limit
   */
  public int getIntegerDigits() {
    Integer i = getAppIntegerDigits();
    if (i == null)
      i = columnIntegerDigits;
    return i != null ? i : -1;
  }

  /**
   * The most digits allowed after the decimal point: the application's
   * limit, else the column's scale.
   * @return fraction digits, -1 if there is no limit
   */
  public int getFractionDigits() {
    Integer f = getAppFractionDigits();
    if (f == null)
      f = columnFractionDigits;
    return f != null ? f : -1;
  }

  private Integer getAppIntegerDigits() {
    return getEditSsNumberFormatter() instanceof SsNumberFormatter f
           ? f.getIntegerDigits() : null;
  }

  private Integer getAppFractionDigits() {
    return getEditSsNumberFormatter() instanceof SsNumberFormatter f
           ? f.getFractionDigits() : null;
  }

  private SsNumberFormatter getEditSsNumberFormatter() {
    return getFormatterFactory() instanceof DefaultFormatterFactory ff
               && ff.getEditFormatter() instanceof SsNumberFormatter f ? f : null;
  }

  private void forEachSsNumberFormatter(Consumer<SsNumberFormatter> op) {
    if (getFormatterFactory() instanceof DefaultFormatterFactory ff) {
      for (Function<DefaultFormatterFactory, AbstractFormatter> f : formatterFL.subList(0, 3)) {
        if (f.apply(ff) instanceof SsNumberFormatter snf)
          op.accept(snf);
      }
    }
  }

  /**
   * Set the edit and display formats' fraction digits from the limits.
   * The edit format uses
   * {@link #applyEditFractionDigits(DecimalFormat, Integer)}; the display
   * format uses {@link #applyDisplayFractionDigits(DecimalFormat, Integer)}.
   * The column's scale is used for display only when the format's
   * multiplier is 1.
   */
  protected void applyDigits() {
    if (!(getFormatterFactory() instanceof DefaultFormatterFactory ff))
      return;
    if (ff.getEditFormatter() instanceof NumberFormatter enf
        && enf.getFormat() instanceof DecimalFormat edf)
      applyEditFractionDigits(edf, getAppFractionDigits() != null
                                   ? getAppFractionDigits() : columnFractionDigits);
    Integer fraction = getAppFractionDigits();
    for (AbstractFormatter f : new AbstractFormatter[] {
        ff.getDisplayFormatter(), ff.getDefaultFormatter() }) {
      if (f instanceof NumberFormatter nf && nf.getFormat() instanceof DecimalFormat df
          && df != getFormatParamOrNull(ff.getEditFormatter())) {
        Integer fd = fraction != null ? fraction
                     : df.getMultiplier() == 1 ? columnFractionDigits : null;
        // Most databases round half up.
        // TODO: match the database once DbSupport says how it rounds.
        df.setRoundingMode(RoundingMode.HALF_UP);
        applyDisplayFractionDigits(df, fd);
      }
    }
  }

  private static Format getFormatParamOrNull(AbstractFormatter f) {
    return f instanceof NumberFormatter nf ? nf.getFormat() : null;
  }

  /**
   * Maximum fraction digits for a format that shows every digit; the most
   * a double can have. Not Integer.MAX_VALUE: DecimalFormat.toPattern()
   * writes a '#' for each one.
   */
  public static final int ALL_FRACTION_DIGITS = 340;

  /**
   * The edit format shows every fraction digit.
   * @param editFormat edit format
   * @param fractionDigits fraction digits limit, null if no limit;
   *        not used here
   */
  protected void applyEditFractionDigits(DecimalFormat editFormat,
                                         Integer fractionDigits) {
    editFormat.setMinimumFractionDigits(0);
    editFormat.setMaximumFractionDigits(ALL_FRACTION_DIGITS);
  }

  /**
   * Set the display format's fraction digits: at most {@code fractionDigits},
   * or all digits if null.
   * @param displayFormat display format
   * @param fractionDigits fraction digits, null if no limit
   */
  protected void applyDisplayFractionDigits(DecimalFormat displayFormat,
                                            Integer fractionDigits) {
    displayFormat.setMinimumFractionDigits(0);
    displayFormat.setMaximumFractionDigits(fractionDigits != null ? fractionDigits
                                                                  : ALL_FRACTION_DIGITS);
  }

  /**
   * Read the column's precision and scale for DECIMAL and NUMERIC columns.
   */
  @Override
  public void metadataChange() {
    super.metadataChange();
    columnIntegerDigits = null;
    columnFractionDigits = null;
    if (getRowSet() != null && getColumnName() != null) {
      JDBCType type = getColumnJDBCType();
      if (type == JDBCType.DECIMAL || type == JDBCType.NUMERIC) {
        Optional<Integer> precision = RowSetOps.getPrecision(getRowSet(), getColumnName());
        Optional<Integer> scale = RowSetOps.getScale(getRowSet(), getColumnName());
        if (precision.isPresent() && scale.isPresent()) {
          columnIntegerDigits = Math.max(0, precision.get() - scale.get());
          columnFractionDigits = scale.get();
        }
      }
    }
    applyDigits();
  }

  /**
   * {@inheritDoc }
   * Also check the value against the integer and fraction digit limits.
   */
  @Override
  public boolean componentValidate() {
    fitError = null;
    if (!super.componentValidate())
      return false;
    fitError = checkFit(getValue());
    return fitError == null;
  }

  /**
   * The application's limits are errors. The column's limits come from
   * metadata: too many integer digits is an error, the database would
   * reject it; too many fraction digits is a warning and the value is sent
   * as is, the database rounds or truncates it.
   */
  private String checkFit(Object value) {
    BigDecimal bd = toBigDecimal(value);
    if (bd == null) {
      fitWarning = null;
      return null;
    }
    // The application's limits are for the number shown.
    Object m = getFormatParam((df) -> df.getMultiplier(), (ff) -> ff.getDisplayFormatter());
    BigDecimal shown = m instanceof Integer mult && mult != 1
                       ? bd.multiply(BigDecimal.valueOf(mult)) : bd;
    String err = checkFit(shown, getAppIntegerDigits(), getAppFractionDigits());
    if (err == null)
      err = checkFit(bd, columnIntegerDigits, null);
    String warning = err == null ? checkFit(bd, null, columnFractionDigits) : null;
    String key = warning != null ? bd.toPlainString() + ": " + warning : null;
    if (key != null && !key.equals(fitWarning))
      logFitWarning(bd, warning);
    fitWarning = key;
    return err;
  }

  // TODO: report the fit warning through the validate API once it
  //       supports warnings; until then it is only logged.
  private void logFitWarning(BigDecimal value, String warning) {
    logger.log(WARNING, () -> sf("""

        ********************************************************************
        *** NumberField fit WARNING, not shown to the user
        ***   column '%s', value %s: %s
        ***   the value is sent to the database as is; it may be rounded
        ***   warnings are not yet supported by the validate API
        ********************************************************************""",
        getColumnName(), value.toPlainString(), warning));
  }

  private static String checkFit(BigDecimal bd, Integer integerDigits,
                                 Integer fractionDigits) {
    BigDecimal stripped = bd.stripTrailingZeros();
    int fd = Math.max(0, stripped.scale());
    int id = stripped.signum() == 0 ? 0 : Math.max(0, stripped.precision() - stripped.scale());
    if (integerDigits != null && id > integerDigits)
      return sf("%d digits before the decimal point, at most %d", id, integerDigits);
    if (fractionDigits != null && fd > fractionDigits)
      return sf("%d digits after the decimal point, at most %d", fd, fractionDigits);
    return null;
  }

  private static BigDecimal toBigDecimal(Object value) {
    return switch (value) {
      case BigDecimal bd -> bd;
      case BigInteger bi -> new BigDecimal(bi);
      case Long l -> BigDecimal.valueOf(l);
      case Integer i -> BigDecimal.valueOf(i);
      case Short s -> BigDecimal.valueOf(s);
      case Byte b -> BigDecimal.valueOf(b);
      case Double d when Double.isFinite(d) -> new BigDecimal(d.toString());
      case Float f when Float.isFinite(f) -> new BigDecimal(f.toString());
      case null, default -> null;
    };
  }

  /**
   * Sets the number of digits needed for integer part of the number.
   * @param precision - number of digits needed for integer part of the number
   * @deprecated Use {@link #setIntegerDigits(Integer)}, which is a limit;
   * it no longer truncates. Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  public void setPrecision(int precision) {
    setIntegerDigits(precision);
  }

  /**
   * Sets the number of digits needed for fraction part of the number.
   * @param decimals - number of digits needed for fraction part of the number
   * @deprecated Use {@link #setFractionDigits(Integer)}.
   * Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  public void setDecimals(int decimals) {
    setFractionDigits(decimals);
  }

  /**
   * Returns the max number digits used for integer part of the number.
   * @return integer digits, -1 if no limit
   * @deprecated Use {@link #getIntegerDigits()}.
   * Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  public int getPrecision() {
    return getIntegerDigits();
  }

  /**
   * Returns the number of digits used for fraction part of the number.
   * @return fraction digits, -1 if no limit
   * @deprecated Use {@link #getFractionDigits()}.
   * Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  public int getDecimals() {
    return getFractionDigits();
  }

  /**
   * Sets whether the parse method returns big decimal.
   * <p>
   * <b>NOTE:</b> This does not preserve a previously set locale.
   *
   * @param val true to return BigDecimal
   */
  public void setParseBigDecimal(boolean val) {
    setFormatParam((nf) -> nf.setParseBigDecimal(val));
  }

  /**
   * Set the application's integer and fraction digit limits in the
   * factory's SsNumberFormatters; used when creating a factory.
   * @param factory the factory
   * @param integerDigits integer digits, null for no limit
   * @param fractionDigits fraction digits, null for no limit
   * @return the factory
   */
  protected static DefaultFormatterFactory initDigits(DefaultFormatterFactory factory,
                                                      Integer integerDigits,
                                                      Integer fractionDigits) {
    for (Function<DefaultFormatterFactory, AbstractFormatter> f : formatterFL.subList(0, 3)) {
      if (f.apply(factory) instanceof SsNumberFormatter snf) {
        snf.setIntegerDigits(integerDigits);
        snf.setFractionDigits(fractionDigits);
      }
    }
    return factory;
  }

  /**
   * During initialization set the precision for the specified formats,
   * do nothing if precision is null.
   * @param precision precision
   * @param formats initialize these formats
   * @deprecated Does nothing; integer digits are a limit that is checked,
   * see {@link #setIntegerDigits(Integer)}.
   * Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  protected static void initPrecision(Integer precision, NumberFormat... formats) {
  }

  /**
   * During initialization set exactly this many fraction digits for the
   * specified formats, do nothing if decimals is null.
   * @param decimals fraction digits
   * @param formats initialize these formats
   * @deprecated See {@link #setFractionDigits(Integer)}.
   * Scheduled for removal in the next release.
   */
  @Deprecated(forRemoval = true)
  protected static void initDecimals(Integer decimals, NumberFormat... formats) {
    if (decimals == null)
      return;
    for (NumberFormat format : formats) {
      format.setMaximumFractionDigits(decimals);
      format.setMinimumFractionDigits(decimals);
    }
  }
  /**
   * Retrieve a value from this' FormatterFactory's DisplayFormatter's Format.
   * @param param function that access the param value
   * @return the value from the NumberFormat or -1 if no NumberFormat
   */
  protected int getNumberFormatParam(Function<DecimalFormat, Object> param) {
    Object p = getFormatParam(param);
    if (p instanceof Integer i)
      return i;
    return -1;
  }

  /**
   * Retrieve a value from this' FormatterFactory's DisplayFormatter's Format.
   * The argument is like {@code (df) -> df.getMaximumIntegerDigits()} where
   * {@code df} is a {@linkplain DecimalFormat}.
   * @param paramF function that access the param value
   * @return the value from the NumberFormat or -1 if no NumberFormat
   */
  protected Object getFormatParam(Function<DecimalFormat, Object> paramF) {
    return getFormatParam(paramF, (ff) -> ff.getEditFormatter());
  }

  /**
   * Retrieve a value from this' FormatterFactory's DisplayFormatter's Format.
   * Does nothing if the formatter is not a NumberFormatter.
   * The argument formatterF is like {@code (ff)->ff.getEditFormatter()} where
   * {@code ff} is a {@linkplain DefaultFormatterFactory}.
   *
   * @param paramF accesses the param value
   * @param formatterF access the formatter
   * @return the value from the NumberFormat or -1 if no NumberFormat
   */
  protected Object getFormatParam(Function<DecimalFormat, Object> paramF,
                                  Function<DefaultFormatterFactory, AbstractFormatter> formatterF) {
    Object o = getNumberFormat(formatterF);
    if (o instanceof DecimalFormat nf)
      return paramF.apply(nf);
    return o;
  }

  private Object getNumberFormat(Function<DefaultFormatterFactory, AbstractFormatter> formatterF) {
    if (!(getFormatterFactory() instanceof DefaultFormatterFactory ff))
      return Error.FACTORY;
    if (!(formatterF.apply(ff) instanceof NumberFormatter nfer))
      return Error.FORMATTER;
    if (!(nfer.getFormat() instanceof NumberFormat nf))
      return Error.FORMAT;
    return nf;
  }

  private static final List<Function<DefaultFormatterFactory, AbstractFormatter>> formatterFL
      = List.of((ff)
                    -> ff.getDefaultFormatter(),
                (ff)
                    -> ff.getDisplayFormatter(),
                (ff) -> ff.getEditFormatter(), (ff) -> ff.getNullFormatter());

  /**
   * Set the param in each of the FormatterFactory's Format.
   * The argument is like {@code (df) -> df.setMaximumIntegerDigits(123)} where
   * {@code df} is a {@linkplain DecimalFormat}.
   * @param paramF function that writes the param value
   * @return param status from each factory/formatter/format
   */
  protected Params setFormatParam(Consumer<DecimalFormat> paramF) {
    // Note: if the same format is in more than one formatter,
    // then it is adjusted more than once.
    // Ignore the null formatter.
    List<Object> l = formatterFL.subList(0, 3)
                         .stream()
                         .map((f) -> {
                           Object rv = getNumberFormat(f);
                           if (rv instanceof DecimalFormat df) {
                             paramF.accept(df); // write the parameter to "df"
                             rv = null; // all is well
                           }
                           return rv;
                         })
                         .collect(Collectors.toList());
    return new Params(l.get(0), l.get(1), l.get(2), null);
  }
  // If it's important to avoid doing the same format more than once...
  ///// // Track formats that are adjusted so they're only adjusted once.
  ///// List<NumberFormat> formats = new ArrayList<>(3);
  ///// // Want: "if (!formats.contains(nf))", but require identity.
  ///// // Actually, it still works with equals, but weirdly so.
  ///// boolean contains = false;
  ///// for (Iterator<NumberFormat> it = formats.iterator(); it.hasNext();)
  ///// 	if (df == it.next()) { contains = true; break; }
  ///// if (!contains) {
  ///// 	paramF.accept(df);	// write the parameter to "df"
  ///// 	formats.add(df);	// keep track of "df"
  ///// }

  /**
   * Get the param for each of the FormatterFactory's Format.
   * <p>
   * Reading all the values is primarily for testing.
   * @param paramF function to access param
   * @return param from each format
   */
  protected Params getFormatParams(Function<DecimalFormat, Object> paramF) {
    List<Object> l
        = formatterFL.stream().map((f) -> getFormatParam(paramF, f)).collect(Collectors.toList());

    // The return for null formatter
    Error nullFormatterError = null; // no error
    switch (l.get(3)) {
      case Error.FACTORY -> {
        nullFormatterError = Error.FACTORY;
      }
      case Error.FORMATTER -> { // the null formatter should get this error
        AbstractFormatter nullFormatter
            = ((DefaultFormatterFactory) getFormatterFactory()).getNullFormatter();
        // leave it as null unless...
        if (nullFormatter != null && !(nullFormatter instanceof NullFormatter))
          nullFormatterError = Error.NULL_FORMATTER;
      }
      case null, default -> nullFormatterError = Error.NULL_FORMATTER;
    }

    return new Params(l.get(0), l.get(1), l.get(2), nullFormatterError);
  }
}
// vi: sw=2 ts=8
