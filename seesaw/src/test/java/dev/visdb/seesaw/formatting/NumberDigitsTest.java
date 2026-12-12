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
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.sql.RowSet;
import javax.swing.text.DefaultFormatterFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;
import dev.visdb.seesaw.utils.SsComponent.ValidationStep;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Integer and fraction digit limits of the number fields: a value is
 * never truncated or rounded by them. A value that does not fit the
 * application's limits, or has too many integer digits for the column,
 * is an error; too many fraction digits for the column is only a warning.
 */
public class NumberDigitsTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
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

  private static String editText(NumberField f, Object value) throws Exception {
    return ((DefaultFormatterFactory)f.getFormatterFactory())
        .getEditFormatter().valueToString(value);
  }

  private static String displayText(NumberField f, Object value) throws Exception {
    return ((DefaultFormatterFactory)f.getFormatterFactory())
        .getDisplayFormatter().valueToString(value);
  }

  @Test
  void testIntegerDigitsDoNotTruncate() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(3, 2, Locale.US);
      BigDecimal v = new BigDecimal("12345.678");
      f.setValue(v);
      // Before, both showed 345.68 and an edit wrote that.
      assertEquals("12,345.678", editText(f, v));
      assertEquals("12,345.68", displayText(f, v));
      ValidationCheck check = f.componentValidate();
      assertEquals(ERROR, check.severity());
      assertTrue(check.msg().contains("5 integer digits, max 3"),
                 check.msg());
      f.setValue(new BigDecimal("123.4"));
      assertEquals(OK, f.componentValidate().severity());
    });
  }

  @Test
  void testFractionDigits() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(5, 2, Locale.US);
      f.setValue(new BigDecimal("3.14159"));
      ValidationCheck check = f.componentValidate();
      assertEquals(ERROR, check.severity());
      assertTrue(check.msg().contains("5 decimals, max 2"),
                 check.msg());
      // Trailing zeros are not digits.
      f.setValue(new BigDecimal("3.100"));
      assertEquals(OK, f.componentValidate().severity());
      // Numeric display is at most, not exactly.
      assertEquals("3.1", displayText(f, new BigDecimal("3.1")));
    });
  }

  @Test
  void testNoLimitsShowFullValue() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(null, null, Locale.US);
      BigDecimal v = new BigDecimal("3.14159265");
      f.setValue(v);
      assertEquals(OK, f.componentValidate().severity());
      assertEquals("3.14159265", displayText(f, v));
      assertEquals("3.14159265", editText(f, v));
    });
  }

  /** The pattern is shown in validation messages; it must stay short. */
  @Test
  void testFormatPatternWithNoLimit() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(null, null, Locale.US);
      String pattern = f.getFormatPattern();
      assertTrue(pattern.length() < 30, pattern);
      f.setText("abc");
      ValidationCheck check = f.baseValidate();
      assertEquals(ERROR, check.severity());
      assertTrue(check.msg().length() < 100, check.msg());
    });
  }

  @Test
  void testCurrencyExact() throws Exception {
    onEdt(() -> {
      SsCurrencyField f = new SsCurrencyField(10, 2, Locale.US, Locale.US);
      assertEquals("$3.10", displayText(f, new BigDecimal("3.1")));
      assertEquals("3.10", editText(f, new BigDecimal("3.1")));
      f.setValue(new BigDecimal("1.005"));
      assertEquals(ERROR, f.componentValidate().severity());
      // No limit: the currency's default for display.
      SsCurrencyField d = new SsCurrencyField(
          SsCurrencyField.createFormatterFactory(SsFormat.CUSTOM, null, null,
                                                 Locale.US, Locale.US));
      assertEquals("$3.10", displayText(d, new BigDecimal("3.1")));
      assertEquals("1.005", editText(d, new BigDecimal("1.005")));
      assertEquals("12.30", editText(d, new BigDecimal("12.3")));
    });
  }

  @Test
  void testPercentLimitsAreForPercentShown() throws Exception {
    onEdt(() -> {
      SsPercentField f = new SsPercentField(3, 1, Locale.US);
      f.setValue(new BigDecimal("0.125"));
      assertEquals(OK, f.componentValidate().severity());
      assertEquals("12.5%", displayText(f, new BigDecimal("0.125")));
      f.setValue(new BigDecimal("0.12345"));
      assertEquals(ERROR, f.componentValidate().severity());
      f.setValue(new BigDecimal("12.5"));
      assertEquals(ERROR, f.componentValidate().severity()); // 1250%
    });
  }

  @Test
  void testLocale() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(null, null, Locale.GERMANY);
      DefaultFormatterFactory ff = (DefaultFormatterFactory)f.getFormatterFactory();
      assertEquals(new BigDecimal("1234.5"), ff.getEditFormatter().stringToValue("1.234,5"));
      SsIntegerField i = new SsIntegerField(null, Locale.GERMANY);
      assertEquals("1.234", displayText(i, 1234));
    });
  }

  @Test
  void testSetters() throws Exception {
    onEdt(() -> {
      SsNumericField f = new SsNumericField(null, null, Locale.US);
      f.setValue(new BigDecimal("123.456"));
      assertEquals(OK, f.componentValidate().severity());
      f.setIntegerDigits(2);
      assertEquals(2, f.getIntegerDigits());
      assertEquals(ERROR, f.componentValidate().severity());
      f.setIntegerDigits(null);
      f.setFractionDigits(2);
      assertEquals(2, f.getFractionDigits());
      assertEquals(ERROR, f.componentValidate().severity());
      assertEquals("123.46", displayText(f, new BigDecimal("123.456")));
    });
  }

  private static RowSet rowSet() throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_num NUMERIC(5, 2),
            c_dbl DOUBLE PRECISION,
            c_df DECFLOAT(10)
        );
        INSERT INTO tbl VALUES (1, 123.45, 1.5, 2.25);
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    return rs;
  }

  @Test
  void testColumnPrecisionAndScale() throws Exception {
    SsNumericField[] f = new SsNumericField[2];
    onEdt(() -> {
      f[0] = new SsNumericField(null, null, Locale.US);
      f[1] = new SsNumericField(null, null, Locale.US);
      RowsModel rowsModel = RowsModel.create(rowSet());
      rowsModel.bind(f[0], "c_num");
      rowsModel.bind(f[1], "c_dbl");
    });
    onEdt(() -> {
      SsNumericField num = f[0];
      assertEquals(3, num.getIntegerDigits());
      assertEquals(2, num.getFractionDigits());
      // display uses the column's scale, at most
      assertEquals("1.5", displayText(num, new BigDecimal("1.5")));
      num.setValue(new BigDecimal("1234.5"));
      assertEquals(ERROR, num.componentValidate().severity());
      // too many fraction digits for the column: a warning, not an error
      num.setValue(new BigDecimal("1.234"));
      ValidationCheck warn = num.componentValidate();
      assertEquals(WARNING, warn.severity());
      assertEquals("c_num: 3 decimals, max 2; DB rounds", warn.msg());
      ValidationResult vr = num.allValidate();
      assertTrue(vr.isValid());
      assertTrue(vr.hasWarning());
      assertEquals(WARNING, vr.severity());
      assertEquals(List.of(warn), vr.warnings());
      assertEquals(Optional.of(warn), vr.firstProblem());
      assertTrue(vr.check(ValidationStep.APP).isPresent());
      // display rounds half up, as most databases do
      assertEquals("1.23", displayText(num, new BigDecimal("1.225")));
      num.setValue(new BigDecimal("999.99"));
      assertEquals(OK, num.componentValidate().severity());
      // the application's limit wins
      num.setIntegerDigits(4);
      assertEquals(4, num.getIntegerDigits());
      // the application's fraction limit is an error
      num.setFractionDigits(2);
      num.setValue(new BigDecimal("1.234"));
      assertEquals(ERROR, num.componentValidate().severity());

      // DOUBLE has no limits from the column
      assertEquals(-1, f[1].getIntegerDigits());
      assertEquals(-1, f[1].getFractionDigits());
    });
  }

  /**
   * DECFLOAT(10): no integer or fraction limits, 10 significant digits.
   * H2 rounds DECFLOAT half up, probed 2.5.252.
   */
  @Test
  void testDecfloatSignificantDigits() throws Exception {
    SsNumericField[] f = new SsNumericField[1];
    onEdt(() -> {
      f[0] = new SsNumericField(null, null, Locale.US);
      RowsModel.create(rowSet()).bind(f[0], "c_df");
    });
    onEdt(() -> {
      SsNumericField df = f[0];
      assertEquals(-1, df.getIntegerDigits());
      assertEquals(-1, df.getFractionDigits());
      df.setValue(new BigDecimal("2.25"));
      assertEquals(OK, df.componentValidate().severity());
      df.setValue(new BigDecimal("1234567890"));
      assertEquals(OK, df.componentValidate().severity());
      df.setValue(new BigDecimal("1.234567890000"));
      assertEquals(OK, df.componentValidate().severity());
      df.setValue(new BigDecimal("12345678901"));
      ValidationCheck warn = df.componentValidate();
      assertEquals(WARNING, warn.severity());
      assertEquals("c_df: 11 significant digits, max 10; DB rounds", warn.msg());
      df.setValue(new BigDecimal("0.00012345678901"));
      assertEquals("c_df: 11 significant digits, max 10; DB rounds",
                   df.componentValidate().msg());
    });
  }

  /**
   * A value that does not fit is not written and puts the component in
   * the error state; a value that fits is written and clears it.
   */
  @Test
  void testErrorStateClearsWhenValueFits() throws Exception {
    SsNumericField[] f = new SsNumericField[1];
    RowsModel[] rm = new RowsModel[1];
    onEdt(() -> {
      f[0] = new SsNumericField(null, null, Locale.US);
      rm[0] = RowsModel.create(rowSet());
      rm[0].bind(f[0], "c_num");
    });
    onEdt(() -> f[0].setValue(new BigDecimal("1234.5")));
    onEdt(() -> {
      assertTrue(rm[0].hasError(f[0]));
      assertTrue(f[0].componentValidate().msg().contains("4 integer digits"));
      ValidationResult vr = f[0].allValidate();
      assertFalse(vr.isValid());
      assertEquals(Optional.of(ValidationStep.COMPONENT), vr.errorStep());
      // stopped at the error
      assertTrue(vr.check(ValidationStep.COLUMN).isEmpty());
    });
    onEdt(() -> f[0].setValue(new BigDecimal("1.23")));
    onEdt(() -> {
      assertFalse(rm[0].hasError(f[0]));
      assertTrue(f[0].allValidate().isValid());
    });
  }
}
// vi: sw=2 ts=8
