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

import static dev.visdb.seesaw.formatting.SsFormat.CUSTOM;

/**
 * Typically used to bind a SSFormattedTextField to an integer column in a database.
 */
@SuppressWarnings("serial")
public class SsIntegerField extends NumberField {
  /**
   * Creates a new instance of SsIntegerField, no digit limit
   * other than the column's.
   */
  public SsIntegerField() {
    this(createFormatterFactory(CUSTOM, null, null));
  }

  /**
   * Creates an instance of SsIntegerField with the specified digit limit.
   *
   * @param integerDigits most digits
   */
  public SsIntegerField(int integerDigits) {
    this(createFormatterFactory(CUSTOM, integerDigits, null));
  }

  /**
   * Creates an instance of SsIntegerField with the specified digit limit
   * and locale.
   *
   * @param integerDigits most digits, null for no limit
   * @param locale locale, null for the default
   */
  public SsIntegerField(Integer integerDigits, Locale locale) {
    this(createFormatterFactory(CUSTOM, integerDigits, locale));
  }

  /**
   * Creates an SsIntegerField with the specified formatter factory
   *
   * @param factory - formatter factory to be used
   */
  public SsIntegerField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /** An integer has no fraction digits; this does nothing. */
  @Override
  public void setFractionDigits(Integer fractionDigits) {}

  /** The integer format is not changed. */
  @Override
  protected void applyEditFractionDigits(DecimalFormat editFormat,
                                         Integer fractionDigits) {}

  /** The integer format is not changed. */
  @Override
  protected void applyDisplayFractionDigits(DecimalFormat displayFormat,
                                            Integer fractionDigits) {}

  /**
   * Create a FormatterFactory using the default locale.
   * @param ssFormat format
   * @param integerDigits most digits, null for no limit
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat ssFormat,
                                                               Integer integerDigits) {
    return createFormatterFactory(ssFormat, integerDigits, null);
  }

  /**
   * Create a FormatterFactory.
   * @param ssFormat format
   * @param integerDigits most digits, null for no limit
   * @param locale locale, null for the default
   * @return FormatterFactory.
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat ssFormat,
                                                               Integer integerDigits,
                                                               Locale locale) {
    Objects.requireNonNull(ssFormat);
    Locale l = locale != null ? locale : Locale.getDefault(Locale.Category.FORMAT);
    NumberFormat displayFormat = createNumberFormat(() -> NumberFormat.getIntegerInstance(l));
    NumberFormat editFormat = createNumberFormat(() -> NumberFormat.getIntegerInstance(l));
    return initDigits(new SsFormatterFactory.Builder<>()
        .ssFormat(ssFormat)
        .displayFormatter(new SsNumberFormatter(displayFormat))
        .editFormatter(new SsNumberFormatter(editFormat))
        .build(), integerDigits, null);
  }
}
// vi: sw=2 ts=8
