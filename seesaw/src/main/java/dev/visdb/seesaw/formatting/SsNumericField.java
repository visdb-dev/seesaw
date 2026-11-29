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

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Objects;

import javax.swing.text.DefaultFormatterFactory;

import static dev.visdb.seesaw.formatting.SsFormat.CUSTOM;

/**
 * Used to link a SSFormattedTextField to a numeric column in a database.
 */

@SuppressWarnings("serial")
public class SsNumericField extends NumberField {
  /**
   * Creates a new instance of SsNumericField, no digit limits
   * other than the column's.
   */
  public SsNumericField() {
    this(createFormatterFactory(CUSTOM, null, null, null));
  }

  /**
   * Creates an instance of SsNumericField with the specified integer and
   * fraction digit limits.
   *
   * @param integerDigits most digits before the decimal point
   * @param fractionDigits most digits after the decimal point
   */
  public SsNumericField(int integerDigits, int fractionDigits) {
    this(createFormatterFactory(CUSTOM, integerDigits, fractionDigits, null));
  }

  /**
   * Creates an instance of SsNumericField with the specified integer and
   * fraction digit limits and locale.
   *
   * @param integerDigits most digits before the decimal point, null for no limit
   * @param fractionDigits most digits after the decimal point, null for no limit
   * @param locale locale, null for the default
   */
  public SsNumericField(Integer integerDigits, Integer fractionDigits, Locale locale) {
    this(createFormatterFactory(CUSTOM, integerDigits, fractionDigits, locale));
  }

  /**
   * Creates an SsNumericField with the specified formatter factory
   *
   * @param factory - formatter factory to be used
   */
  public SsNumericField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /**
   * Create a FormatterFactory using the default locale.
   * @param ssFormat format
   * @param integerDigits most digits before the decimal point, null for no limit
   * @param fractionDigits most digits after the decimal point, null for no limit
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat ssFormat,
                                                               Integer integerDigits,
                                                               Integer fractionDigits) {
    return createFormatterFactory(ssFormat, integerDigits, fractionDigits, null);
  }

  /**
   * Create a FormatterFactory.
   * @param ssFormat format
   * @param integerDigits most digits before the decimal point, null for no limit
   * @param fractionDigits most digits after the decimal point, null for no limit
   * @param locale locale, null for the default
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat ssFormat,
                                                               Integer integerDigits,
                                                               Integer fractionDigits,
                                                               Locale locale) {
    Objects.requireNonNull(ssFormat);
    Locale l = locale != null ? locale : Locale.getDefault(Locale.Category.FORMAT);

    // Same kind of format for edit and display; separate instances
    // since the display may show fewer fraction digits.
    NumberFormat displayFormat = createNumberFormat(() -> NumberFormat.getInstance(l));
    NumberFormat editFormat = createNumberFormat(() -> NumberFormat.getInstance(l));

    return initDigits(new SsFormatterFactory.Builder<>()
        .ssFormat(ssFormat)
        .displayFormatter(new SsNumberFormatter(displayFormat))
        .editFormatter(new SsNumberFormatter(editFormat))
        .build(), integerDigits, fractionDigits);
  }
}
// vi: sw=2 ts=8
