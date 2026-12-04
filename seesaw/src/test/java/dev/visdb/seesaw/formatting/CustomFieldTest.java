/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */
package dev.visdb.seesaw.formatting;

import java.awt.EventQueue;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;

import javax.swing.text.DefaultFormatterFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.mock.Util;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The examples in package-info, "Creating a field component".
 */
public class CustomFieldTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
  }

  private interface Body {
    void run() throws Exception;
  }

  private static void onEdt(Body body) throws Exception {
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        body.run();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
  }

  @Test
  void testTwoDigitYear() throws Exception {
    onEdt(() -> {
      SsDateField field = new SsDateField(new MaskFormatterFactory.Builder<>("##/##/##")
          .ssFormat(SsFormat.DATE)
          .stringValidator(DateTimeField::stringValidator)
          .converter(new DateTimeConverter(DateTimeConverter.Kind.DATE, "MMddyy"))
          .placeholderCharacter('_')
          .build());
      field.setValue(LocalDate.of(2026, 12, 31));
      assertEquals("12/31/26", field.getText());
      var edit = ((DefaultFormatterFactory)field.getFormatterFactory()).getDefaultFormatter();
      assertEquals(LocalDate.of(2024, 2, 29), edit.stringToValue("02/29/24"));
      field.setValue(LocalDate.of(1999, 1, 2));
      assertEquals("01/02/99", field.getText());
      assertEquals(LocalDate.of(2099, 1, 2), edit.stringToValue(field.getText()));
      assertThrows(DateTimeConverter.InvalidDateTimeException.class,
                   () -> edit.stringToValue("02/30/26"));
    });
  }

  @Test
  void testMask() throws Exception {
    onEdt(() -> {
      SsFormattedTextField field = new SsFormattedTextField(
          new MaskFormatterFactory.Builder<>("UU-####")
              .ssFormat(SsFormat.CUSTOM)
              .valueContainsLiterals(true)
              .placeholderCharacter('_')
              .build());
      field.setValue("AB-1234");
      assertEquals("AB-1234", field.getText());
      assertEquals("'1' not allowed", field.pasteProblem("1"));
    });
  }

  @Test
  void testNumber() throws Exception {
    onEdt(() -> {
      SsNumericField field = new SsNumericField(new SsFormatterFactory.Builder<>()
          .ssFormat(SsFormat.CUSTOM)
          .displayFormatter(new SsNumberFormatter(new DecimalFormat("#,##0.### kg")))
          .editFormatter(new SsNumberFormatter(new DecimalFormat("0.#########")))
          .build());
      field.setValue(new BigDecimal("1234.5"));
      assertEquals("1,234.5 kg", field.getText());
      var edit = ((SsFormatterFactory)field.getFormatterFactory()).getEditFormatter();
      assertEquals("1234.5", edit.valueToString(new BigDecimal("1234.5")));
    });
  }
}
// vi: sw=2 ts=8
