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

import java.lang.System.Logger;
import java.lang.System.Logger.Level;

import javax.swing.text.DefaultFormatterFactory;

import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Used to link a SsTimeField to a time column in a database.
 */
@SuppressWarnings("serial")
public class SsTimeField extends DateTimeField {
  /** Logger for component */
  private static final Logger logger = JStuff.getLogger();

  /**
   * Create an SSTimeField using the default format.
   */
  public SsTimeField() {
    this(SsFormat.TIME);
  }

  /**
   *  Creates an SSTimeField with the specified format.
   *  @param format - an enum format to be used while the date field is in edit mode
   */
  public SsTimeField(SsFormat format) {
    this(createFormatterFactory(format));
  }

  /**
   * Creates an object of SSTimeField with the specified formatter factory
   * @param factory - formatter factory to be used
   */
  public SsTimeField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /**
   * Create TIME formatter factory with specified format pattern.
   * A _FRAC format starts with 3 fraction digits; the field sets the
   * column's scale when it is bound.
   * @param _format - Format to use for time while in editing mode.
   * @return a DefaultFormatterFactory for the specified time format
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat _format) {
    return createFormatterFactory(_format, -1);
  }

  /**
   * Create TIME formatter factory.
   * @param _format format
   * @param fractionDigits for a _FRAC format; -1 for the default
   * @return factory
   */
  @SuppressWarnings("LoggerStringConcat")
  static DefaultFormatterFactory createFormatterFactory(SsFormat _format, int fractionDigits) {
    SsFormat format = _format;
    if (_format.getType() != SsFormat.TIME) {
      logger.log(Level.ERROR, () -> sf("%s is not a TIME, using default", _format.toString()));
      format = SsFormat.TIME;
    }
    format = SsFormat.getActualFormat(format);
    String formatMask;
    String editPattern;
    switch (format) {
      case TIME_HHMMSS, TIME_HHMMSS_SSS, TIME_HHMMSS_SSSSSS, TIME_HHMMSS_FRAC -> {
        formatMask = "##:##:##";
        editPattern = "HHmmss";
      }
      default -> {
        logger.log(Level.ERROR, "Unknown date format type of " + format);
        return null;
      }
    }
    return DateTimeField.createFormatterFactory(format, DateTimeConverter.Kind.TIME,
                                                formatMask, editPattern, fractionDigits);
  }
}
// vi: sw=2 ts=8
