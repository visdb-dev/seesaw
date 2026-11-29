/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2024, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.formatting;

import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Objects;

import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.NumberFormatter;

import static dev.visdb.seesaw.formatting.SsFormat.CUSTOM;

/**
 * Used to link a SSFormattedTextField to a currency column in a database.
 */
@SuppressWarnings("serial")
public class SsCurrencyField extends NumberField {
  /**
   * Creates a new instance of SSCurrencyField
   */
  public SsCurrencyField() {
    this(createFormatterFactory(CUSTOM, null, null, null, null));
  }

  /**
   * Creates an instance of SSCurrenyField with the specified number of integer and
   * fraction digits
   *
   * @param integerDigits - most digits before the decimal point
   * @param fractionDigits - digits after the decimal point
   */
  public SsCurrencyField(int integerDigits, int fractionDigits) {
    this(createFormatterFactory(CUSTOM, integerDigits, fractionDigits, null, null));
  }

  /**
   * Creates an instance of SSCurrenyField with the specified number of integer and
   * fraction digits using the given locale
   *
   * @param integerDigits  - most digits before the decimal point
   * @param fractionDigits - digits after the decimal point
   * @param editLocale  - locale to be used while in editing mode;
   *                      if null, displayLocale
   * @param displayLocale - locate to be used for displaying the number
   */
  public SsCurrencyField(int integerDigits, int fractionDigits, Locale editLocale, Locale displayLocale) {
    this(createFormatterFactory(CUSTOM, integerDigits, fractionDigits, editLocale, displayLocale));
  }

  /**
   * Creates an SSCurrencyField with the specified formatter factory
   *
   * @param factory - formatter factory to be used
   */
  public SsCurrencyField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /**
   * Create a FormatterFactory.
   * @param ssFormat
   * @param integerDigits - most digits before the decimal point, null for no limit
   * @param fractionDigits - digits after the decimal point, null for the currency default
   * @param editLocale - locale while editing; if null, displayLocale
   * @param displayLocale - locale while not editing
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat ssFormat, Integer integerDigits,
                                                               Integer fractionDigits, Locale editLocale,
                                                               Locale displayLocale) {
    Objects.requireNonNull(ssFormat);

    Locale defaultLocale = Locale.getDefault(Locale.Category.FORMAT);
    // For display use currency, e.g. might see '$'. TODO: use the same for both?
    NumberFormat displayFormat
        = createNumberFormat(()
                                 -> NumberFormat.getCurrencyInstance(
                                     displayLocale != null ? displayLocale : defaultLocale));
    // For editing use a plain number
    NumberFormat editFormat = createNumberFormat(
        () -> NumberFormat.getInstance(editLocale != null ? editLocale
                                       : displayLocale != null ? displayLocale : defaultLocale));

    return initDigits(new SsFormatterFactory.Builder<>()
        .ssFormat(ssFormat)
        .editFormatter(new SsNumberFormatter(editFormat))
        .displayFormatter(new SsNumberFormatter(displayFormat))
        .build(), integerDigits, fractionDigits);
  }

  /**
   * Display exactly {@code fractionDigits}; if null, the currency's
   * default, for example 2 for dollars.
   * @param displayFormat display format
   * @param fractionDigits fraction digits, null for the currency default
   */
  @Override
  protected void applyDisplayFractionDigits(DecimalFormat displayFormat,
                                            Integer fractionDigits) {
    int fd = currencyFractionDigits(displayFormat, fractionDigits);
    displayFormat.setMinimumFractionDigits(fd);
    displayFormat.setMaximumFractionDigits(fd);
  }

  /**
   * Edit shows at least the digits the display shows, so 12.30 edits as
   * 12.30, and every further digit, so 1.005 edits as 1.005.
   * @param editFormat edit format
   * @param fractionDigits fraction digits, null for the currency default
   */
  @Override
  protected void applyEditFractionDigits(DecimalFormat editFormat,
                                         Integer fractionDigits) {
    DecimalFormat currencyFormat = editFormat;
    if (getFormatterFactory() instanceof DefaultFormatterFactory ff
        && ff.getDisplayFormatter() instanceof NumberFormatter nf
        && nf.getFormat() instanceof DecimalFormat df)
      currencyFormat = df;
    editFormat.setMinimumFractionDigits(
        currencyFractionDigits(currencyFormat, fractionDigits));
    editFormat.setMaximumFractionDigits(ALL_FRACTION_DIGITS);
  }

  private static int currencyFractionDigits(DecimalFormat format,
                                            Integer fractionDigits) {
    int fd = fractionDigits != null ? fractionDigits
             : format.getCurrency() != null
               ? format.getCurrency().getDefaultFractionDigits() : -1;
    return fd < 0 ? 2 : fd;
  }
}
// vi: sw=2 ts=8
