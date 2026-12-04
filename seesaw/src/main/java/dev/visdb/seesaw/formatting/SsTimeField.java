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

import javax.swing.text.DefaultFormatterFactory;

import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;

/**
 * Used to link a SsTimeField to a time column in a database.
 * See {@link SsDateTimeFormat} for the format.
 */
@SuppressWarnings("serial")
public class SsTimeField extends DateTimeField {
  /**
   * Create an SsTimeField using the default format; it shows as many
   * fraction of second digits as the column's scale.
   */
  public SsTimeField() {
    this(SsDateTimeFormat.time().build());
  }

  /**
   * Create an SsTimeField with the specified format.
   * @param format a TIME format
   */
  public SsTimeField(SsFormat format) {
    this(toFormat(format, Kind.TIME));
  }

  /**
   * Create an SsTimeField with the specified format.
   * @param format a time format, {@link SsDateTimeFormat#time()}
   * @throws SsFormatException if not a time format
   */
  public SsTimeField(SsDateTimeFormat format) {
    super(format, Kind.TIME);
  }

  /**
   * Creates an object of SsTimeField with the specified formatter factory
   * @param factory - formatter factory to be used
   */
  public SsTimeField(AbstractFormatterFactory factory) {
    super(factory);
  }

  /**
   * Create TIME formatter factory with specified format.
   * The factory has no fraction of second, unless the format sets one.
   * @param format - Format to use for time while in editing mode.
   * @return a DefaultFormatterFactory for the specified time format
   */
  public static DefaultFormatterFactory createFormatterFactory(SsFormat format) {
    return toFormat(format, Kind.TIME).createFormatterFactory(null);
  }
}
// vi: sw=2 ts=8
