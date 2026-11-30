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

package dev.visdb.seesaw.utils;

import java.awt.EventQueue;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;
import dev.visdb.seesaw.utils.SsComponent.ValidationStep;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The validation API: each step returns a ValidationCheck; a warning
 * never makes the data invalid; validation stops at the first error
 * and keeps earlier warnings.
 */
public class ValidationTest {
  @BeforeAll
  static void setUpClass() {
    Util.seesawInit();
  }

  /** A text field whose base and component steps return the given checks. */
  @SuppressWarnings("serial")
  private static SsTextField field(ValidationCheck base, ValidationCheck comp) {
    return new SsTextField() {
      @Override
      public ValidationCheck baseValidate() {
        return base;
      }

      @Override
      public ValidationCheck componentValidate() {
        return comp;
      }
    };
  }

  private static ValidationResult onEdt(SsTextField[] f, Supplier<SsTextField> make,
                                        Consumer<SsTextField> setup)
      throws Exception {
    AtomicReference<ValidationResult> vr = new AtomicReference<>();
    EventQueue.invokeAndWait(() -> {
      f[0] = make.get();
      setup.accept(f[0]);
      vr.set(f[0].allValidate());
    });
    return vr.get();
  }

  @Test
  void testCheckInvariant() {
    assertTrue(ValidationCheck.OK.isOk());
    assertNull(ValidationCheck.OK.msg());
    assertThrows(IllegalArgumentException.class, () -> new ValidationCheck(OK, "x"));
    assertThrows(IllegalArgumentException.class, () -> new ValidationCheck(ERROR, null));
    assertThrows(IllegalArgumentException.class, () -> ValidationCheck.warning(null));
    assertThrows(NullPointerException.class, () -> new ValidationCheck(null, null));
  }

  @Test
  void testUnlessBuildsMessageOnlyOnFailure() {
    assertSame(ValidationCheck.OK,
               ValidationCheck.errorUnless(true, () -> fail("message built")));
    ValidationCheck err = ValidationCheck.errorUnless(false, () -> "bad");
    assertEquals(new ValidationCheck(ERROR, "bad"), err);
    assertSame(ValidationCheck.OK,
               ValidationCheck.warningUnless(true, () -> fail("message built")));
    assertEquals(new ValidationCheck(WARNING, "hmm"),
                 ValidationCheck.warningUnless(false, () -> "hmm"));
  }

  @Test
  void testWorse() {
    ValidationCheck w1 = ValidationCheck.warning("w1");
    ValidationCheck w2 = ValidationCheck.warning("w2");
    ValidationCheck e = ValidationCheck.error("e");
    assertSame(w1, ValidationCheck.OK.worse(w1));
    assertSame(w1, w1.worse(ValidationCheck.OK));
    assertSame(e, w1.worse(e));
    assertSame(w1, w1.worse(w2)); // on a tie, this
    assertEquals(ERROR, WARNING.worse(ERROR));
    assertEquals(WARNING, WARNING.worse(OK));
  }

  @Test
  void testAllOk() throws Exception {
    SsTextField[] f = new SsTextField[1];
    ValidationResult vr = onEdt(f, () -> field(ValidationCheck.OK, ValidationCheck.OK), c -> {});
    assertTrue(vr.isValid());
    assertFalse(vr.hasError());
    assertFalse(vr.hasWarning());
    assertEquals(OK, vr.severity());
    assertEquals(Optional.empty(), vr.firstProblem());
    assertEquals(Optional.empty(), vr.error());
    assertEquals(List.of(), vr.warnings());
    // every step ran
    assertEquals(List.of(ValidationStep.values()), List.copyOf(vr.checks().keySet()));
  }

  @Test
  void testWarningsAreValidAndInStepOrder() throws Exception {
    SsTextField[] f = new SsTextField[1];
    ValidationCheck baseWarn = ValidationCheck.warning("base");
    ValidationCheck appWarn = ValidationCheck.warning("app");
    ValidationResult vr = onEdt(f, () -> field(baseWarn, ValidationCheck.OK),
                                c -> c.setValidationCondition(comp -> appWarn));
    assertTrue(vr.isValid());
    assertTrue(vr.hasWarning());
    assertEquals(WARNING, vr.severity());
    assertEquals(List.of(baseWarn, appWarn), vr.warnings());
    assertEquals(Optional.of(baseWarn), vr.firstProblem());
    assertEquals(Optional.of(appWarn), vr.check(ValidationStep.APP));
  }

  @Test
  void testStopsAtErrorAndKeepsEarlierWarning() throws Exception {
    SsTextField[] f = new SsTextField[1];
    ValidationCheck baseWarn = ValidationCheck.warning("base");
    ValidationCheck compErr = ValidationCheck.error("comp");
    ValidationResult vr = onEdt(f, () -> field(baseWarn, compErr),
                                c -> c.setValidationCondition(comp -> fail("APP ran")));
    assertFalse(vr.isValid());
    assertTrue(vr.hasError());
    assertTrue(vr.hasWarning());
    assertEquals(ERROR, vr.severity());
    assertEquals(Optional.of(ValidationStep.COMPONENT), vr.errorStep());
    assertEquals(Optional.of(compErr), vr.error());
    assertEquals(Optional.of(compErr), vr.firstProblem());
    assertEquals(List.of(baseWarn), vr.warnings());
    assertTrue(vr.check(ValidationStep.COLUMN).isEmpty());
    assertTrue(vr.check(ValidationStep.APP).isEmpty());
  }

  @Test
  void testTextValidationCondition() throws Exception {
    SsTextField[] f = new SsTextField[1];
    ValidationResult vr = onEdt(f, SsTextField::new, c -> {
      c.setTextValidationCondition(text -> !text.isEmpty(),
                                   comp -> "empty " + comp.getColumnName());
      c.setText("");
    });
    assertEquals(Optional.of(ValidationStep.APP), vr.errorStep());
    assertTrue(vr.error().get().msg().startsWith("empty"));
    EventQueue.invokeAndWait(() -> f[0].setText("x"));
    AtomicReference<ValidationResult> vr2 = new AtomicReference<>();
    EventQueue.invokeAndWait(() -> vr2.set(f[0].allValidate()));
    assertTrue(vr2.get().isValid());
  }

  @Test
  void testResultIsImmutableCopy() {
    EnumMap<ValidationStep, ValidationCheck> m
        = new EnumMap<>(ValidationStep.class);
    m.put(ValidationStep.BASE, ValidationCheck.OK);
    ValidationResult vr = new ValidationResult(m);
    m.put(ValidationStep.COMPONENT, ValidationCheck.error("x"));
    assertTrue(vr.isValid());
    assertThrows(UnsupportedOperationException.class,
                 () -> vr.checks().put(ValidationStep.APP, ValidationCheck.OK));
    assertTrue(new ValidationResult(Map.of()).isValid());
  }
}
// vi: sw=2 ts=8
