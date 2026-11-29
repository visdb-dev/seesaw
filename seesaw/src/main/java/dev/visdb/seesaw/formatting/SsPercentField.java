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

import static dev.visdb.seesaw.formatting.NumberField.createNumberFormat;

/**
 * Used to bind a SSFormattedTextField to a percentage column in a database.
 */
@SuppressWarnings("serial")
public class SsPercentField extends NumberField {
  /**
   * Creates a default object of SSPercentField
   */
  public SsPercentField() {
    this(createFormatterFactory(SsFormat.CUSTOM, null, null));
  }

  /**
   * Creates an SsPercentField with integer and fraction digit limits
   * for the percent shown.
   * @param integerDigits most digits before the decimal point
   * @param fractionDigits most digits after the decimal point
   */
  public SsPercentField(int integerDigits, int fractionDigits) {
    this(createFormatterFactory(SsFormat.CUSTOM, integerDigits, fractionDigits));
  }

  /**
   * Creates an SsPercentField with integer and fraction digit limits
   * for the percent shown, and a locale.
   * @param integerDigits most digits before the decimal point, null for no limit
   * @param fractionDigits most digits after the decimal point, null for no limit
   * @param locale locale, null for the default
   */
  public SsPercentField(Integer integerDigits, Integer fractionDigits, Locale locale) {
    this(createFormatterFactory(SsFormat.CUSTOM, integerDigits, fractionDigits, locale));
  }

  /**
   * Creates an object of SSPercentField with the specified formatter factory
   * @param factory - formatter factory to be used
   */
  public SsPercentField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /**
   * Get the multiplier used in percent.
   * @return multiplier
   */
  public int getMultiplier() {
    return getNumberFormatParam((nf) -> nf.getMultiplier());
  }

  /**
   * Sets the multiplier for use in percent. With multiplier 100,
   * 1.23 is formatted as "123", and "123" is parsed into 1.23.
   * @param multiplier the new multiplier
   */
  public void setMultiplier(int multiplier) {
    setFormatParam((nf) -> nf.setMultiplier(multiplier));
  }

  /**
   * Create a FormatterFactory using the default locale.
   * @param ssFormat format
   * @param integerDigits most digits before the decimal point of the percent,
   *                      null for no limit
   * @param fractionDigits most digits after the decimal point of the percent,
   *                       null for no limit
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(
      SsFormat ssFormat, Integer integerDigits, Integer fractionDigits) {
    return createFormatterFactory(ssFormat, integerDigits, fractionDigits, null);
  }

  /**
   * Create a FormatterFactory.
   * @param ssFormat format
   * @param integerDigits most digits before the decimal point of the percent,
   *                      null for no limit
   * @param fractionDigits most digits after the decimal point of the percent,
   *                       null for no limit
   * @param locale locale, null for the default
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(
      SsFormat ssFormat, Integer integerDigits, Integer fractionDigits, Locale locale) {
    Objects.requireNonNull(ssFormat);
    Locale l = locale != null ? locale : Locale.getDefault(Locale.Category.FORMAT);

    NumberFormat displayFormat = createNumberFormat(() -> NumberFormat.getPercentInstance(l));
    NumberFormat editFormat = createNumberFormat(() -> NumberFormat.getInstance(l));
    // Make sure edit format has the multiplier default for percent.
    ((DecimalFormat) editFormat).setMultiplier(((DecimalFormat) displayFormat).getMultiplier());

    return initDigits(new SsFormatterFactory.Builder<>()
        .ssFormat(ssFormat)
        .editFormatter(new SsNumberFormatter(editFormat))
        .displayFormatter(new SsNumberFormatter(displayFormat))
        .build(), integerDigits, fractionDigits);
  }
}
// vi: sw=2 ts=8
