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

import java.text.SimpleDateFormat;

import javax.swing.text.DateFormatter;
import javax.swing.text.DefaultFormatterFactory;

import dev.visdb.seesaw.formatting.DateTimeConverter.Kind;

/**
 * Used to link a SsTimestampField to a timestamp column in a database.
 * See {@link SsDateTimeFormat} for the format.
 */
@SuppressWarnings("serial")
public class SsTimestampField extends DateTimeField {
  /**
   * Create an SsTimestampField using the default format; it shows as many
   * fraction of second digits as the column's scale.
   */
  public SsTimestampField() {
    this(SsDateTimeFormat.timestamp().build());
  }

  /**
   * Create an SsTimestampField using the specified format.
   *  @param format a TIMESTAMP format
   */
  @SuppressWarnings("deprecation") // TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ
  public SsTimestampField(SsFormat format) {
    this(format == SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ ? null
         : toFormat(format, Kind.TIMESTAMP), createFormatterFactory(format));
  }

  /**
   * Create an SsTimestampField with the specified format.
   * @param format a timestamp format, {@link SsDateTimeFormat#timestamp()}
   * @throws SsFormatException if not a timestamp format
   */
  public SsTimestampField(SsDateTimeFormat format) {
    super(format, Kind.TIMESTAMP);
  }

  /**
   * Creates an instance of SsTimestampField with the specified formatter factory
   * @param factory - formatter factory to be used
   */
  public SsTimestampField(AbstractFormatterFactory factory) {
    super(factory);
  }

  private SsTimestampField(SsDateTimeFormat format, AbstractFormatterFactory factory) {
    super(format, factory);
  }

  /**
   * Create TIMESTAMP formatter factory with specified format.
   * The factory has no fraction of second, unless the format sets one.
   * @param format - Format to use for timestamp while in editing mode.
   * @return a DefaultFormatterFactory for the specified time format
   */
  @SuppressWarnings("deprecation") // TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ
  public static DefaultFormatterFactory createFormatterFactory(SsFormat format) {
    if (format == SsFormat.TIMESTAMP_YYYYMMDD_STROKE_HHMMSS_SSSZ)
      // deprecated, not implemented; java.time can't format a
      // timestamp's offset, there is none
      // TODO: try "xxx" not "Z".
      return new MaskFormatterFactory.Builder<>("####-##-## ##:##:##.### *##:##")
          .ssFormat(format)
          .stringValidator(DateTimeField::stringValidator)
          .converter(new DateFormatter(new SimpleDateFormat("yyyyMMddHHmmssSSSZ")))
          .placeholderCharacter('_')
          .build();
    return toFormat(format, Kind.TIMESTAMP).createFormatterFactory(null);
  }
}
// vi: sw=2 ts=8
