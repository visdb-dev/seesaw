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

import javax.swing.text.DefaultFormatterFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.mock.Util;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Random tests mostly examining subclasses and their use of superclass features.
 */
public class NumberFieldTest {
  /** x */
  public NumberFieldTest() {}

  /** x */
  @BeforeAll
  public static void setUpClass() {
    Util.seesawInit();
    Util.initLookup();
  }

  /** x */
  @AfterAll
  public static void tearDownClass() {}

  /** x */
  @BeforeEach
  public void setUp() {}

  /** x */
  @AfterEach
  public void tearDown() {}

  /**
   * Test of cleanField method, of class NumberField.
   */
  @Test
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  public void testParamAccessMethods() {
    System.out.println("accessMethods");

    SsNumericField nf = new SsNumericField();
    int integerDigits = nf.getIntegerDigits();
    int fractionDigits = nf.getFractionDigits();

    // check the defaults, no limits
    assertEquals(-1, integerDigits);
    assertEquals(-1, fractionDigits);

    nf.setIntegerDigits(integerDigits = 100);
    assertEquals(integerDigits, nf.getIntegerDigits());
    assertEquals(fractionDigits, nf.getFractionDigits());

    nf.setFractionDigits(fractionDigits = 5);
    assertEquals(integerDigits, nf.getIntegerDigits());
    assertEquals(fractionDigits, nf.getFractionDigits());

    // Check out percent's multiplier.
    SsPercentField pf = new SsPercentField();
    NumberField.Params params;
    params = pf.getFormatParams((x) -> x.getMultiplier());
    assertEquals(new NumberField.Params(100, 100, 100, null), params);

    assertEquals(100, pf.getMultiplier());
    pf.setMultiplier(1);
    assertEquals(1, pf.getMultiplier());
    params = pf.getFormatParams((x) -> x.getMultiplier());
    assertEquals(new NumberField.Params(1, 1, 1, null), params);
  }

  /**
   * Test the precision initialization.
   */
  @Test
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  public void testFieldFormatsInit() {
    System.out.println("fieldFormatsInit");

    NumberField ssnf;
    NumberField.Params params;
    // Integer digits are a limit, never a format setting that truncates.
    NumberField.Params noTruncate = new NumberField.Params(MAX, MAX, MAX, null);

    ssnf = new SsIntegerField(11);
    assertEquals(11, ssnf.getIntegerDigits());
    assertEquals(-1, ssnf.getFractionDigits());
    params = ssnf.getFormatParams((nf) -> nf.getMaximumIntegerDigits());
    assertEquals(noTruncate, params);

    ssnf = new SsNumericField(11, 5);
    assertEquals(11, ssnf.getIntegerDigits());
    assertEquals(5, ssnf.getFractionDigits());
    params = ssnf.getFormatParams((nf) -> nf.getMaximumIntegerDigits());
    assertEquals(noTruncate, params);
    // display at most 5, edit shows every digit
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, null), params);
    params = ssnf.getFormatParams((nf) -> nf.getMinimumFractionDigits());
    assertEquals(new NumberField.Params(0, 0, 0, null), params);

    ssnf = new SsCurrencyField(11, 5);
    params = ssnf.getFormatParams((nf) -> nf.getMaximumIntegerDigits());
    assertEquals(noTruncate, params);
    // display exactly 5, edit at least 5
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, null), params);
    params = ssnf.getFormatParams((nf) -> nf.getMinimumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, 5, null), params);

    ssnf = new SsPercentField(11, 5);
    params = ssnf.getFormatParams((nf) -> nf.getMaximumIntegerDigits());
    assertEquals(noTruncate, params);
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, null), params);
  }

  private static final int MAX = Integer.MAX_VALUE;
  private static final int ALL = NumberField.ALL_FRACTION_DIGITS;

  /**
   * For each formatter.
   */
  @Test
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  public void testFactoryParamsAccessMethods() {
    System.out.println("factoryParamsAccessMethods");

    SsNumericField ssnf = new SsNumericField(15, 5);
    NumberField.Params params;
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, null), params);
    assertFalse(params.hasAccessError());
    assertFalse(NumberField.isAccessError(params.editP()));
    assertFalse(NumberField.isAccessError(params.nullP()));

    ssnf.setAllowNull(true);
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, null), params);
    assertFalse(params.hasAccessError());
    assertFalse(NumberField.isAccessError(params.editP()));
    assertFalse(NumberField.isAccessError(params.nullP()));

    DefaultFormatterFactory ff = (DefaultFormatterFactory) ssnf.getFormatterFactory();
    ff.setNullFormatter(ff.getDefaultFormatter());

    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(5, 5, ALL, NumberField.Error.NULL_FORMATTER), params);
    assertTrue(params.hasAccessError());
    assertTrue(NumberField.isAccessError(params.nullP()));

    // Change the limit, the display formats follow.
    ssnf.setFractionDigits(7);
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(7, 7, ALL, NumberField.Error.NULL_FORMATTER), params);
    assertTrue(params.hasAccessError());
    assertTrue(NumberField.isAccessError(params.nullP()));

    // Test the internal function making the change
    params = ssnf.setFormatParam((nf) -> nf.setMaximumFractionDigits(11));
    assertEquals(new NumberField.Params(null, null, null, null), params);
    assertFalse(params.hasAccessError());
    assertFalse(NumberField.isAccessError(params.nullP()));

    // and check that the change did happen
    params = ssnf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(11, 11, 11, NumberField.Error.NULL_FORMATTER), params);
    assertTrue(params.hasAccessError());
    assertTrue(NumberField.isAccessError(params.nullP()));

    // Currency has two formats.
    SsCurrencyField sscf = new SsCurrencyField(15, 5);
    params = sscf.setFormatParam((nf) -> nf.setMaximumFractionDigits(7));
    assertEquals(new NumberField.Params(null, null, null, null), params);
    assertFalse(params.hasAccessError());
    assertFalse(NumberField.isAccessError(params.nullP()));

    // and check that the change did happen
    params = sscf.getFormatParams((nf) -> nf.getMaximumFractionDigits());
    assertEquals(new NumberField.Params(7, 7, 7, null), params);
    assertFalse(params.hasAccessError());
    assertFalse(NumberField.isAccessError(params.nullP()));
  }

  // /**
  //  * Test of cleanField method, of class NumberField.
  //  */
  // @Test
  // public void testCleanField()
  // {
  // 	System.out.println("cleanField");
  // 	NumberField instance = null;
  // 	instance.cleanField();
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of getPrecision method, of class NumberField.
  //  */
  // @Test
  // public void testGetPrecision()
  // {
  // 	System.out.println("getPrecision");
  // 	NumberField instance = null;
  // 	int expResult = 0;
  // 	int result = instance.getPrecision();
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of getDecimals method, of class NumberField.
  //  */
  // @Test
  // public void testGetDecimals()
  // {
  // 	System.out.println("getDecimals");
  // 	NumberField instance = null;
  // 	int expResult = 0;
  // 	int result = instance.getDecimals();
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of getNumberFormatParam method, of class NumberField.
  //  */
  // @Test
  // public void testGetNumberFormatParam()
  // {
  // 	System.out.println("getNumberFormatParam");
  // 	Function<NumberFormat, Object> param = null;
  // 	NumberField instance = null;
  // 	int expResult = 0;
  // 	int result = instance.getNumberFormatParam(param);
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of getFormatParam method, of class NumberField.
  //  */
  // @Test
  // public void testGetFormatParam()
  // {
  // 	System.out.println("getFormatParam");
  // 	Function<NumberFormat, Object> param = null;
  // 	NumberField instance = null;
  // 	Object expResult = null;
  // 	Object result = instance.getFormatParam(param);
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of createFormat method, of class NumberField.
  //  */
  // @Test
  // public void testCreateFormat()
  // {
  // 	System.out.println("createFormat");
  // 	Supplier<NumberFormat> f = null;
  // 	NumberFormat expResult = null;
  // 	NumberFormat result = NumberField.createFormat(f);
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }

  // /**
  //  * Test of parseBigDecimal method, of class NumberField.
  //  */
  // @Test
  // public void testParseBigDecimal()
  // {
  // 	System.out.println("parseBigDecimal");
  // 	NumberFormat format = null;
  // 	boolean flag = false;
  // 	boolean expResult = false;
  // 	boolean result = NumberField.parseBigDecimal(format, flag);
  // 	assertEquals(expResult, result);
  // 	// TODO review the generated test code and remove the default call to fail.
  // 	fail("The test case is a prototype.");
  // }
}
// vi: sw=2 ts=8
