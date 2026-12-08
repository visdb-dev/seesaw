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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.google.common.eventbus.Subscribe;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.ValidationEvent;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;

import static dev.visdb.seesaw.navigate.Utils.getGlobalEventBus;
import static org.junit.jupiter.api.Assertions.*;

/**
 * allValidate() posts a ValidationEvent when a component's result changes.
 */
public class ValidationEventTest {
  @BeforeAll
  static void setUpClass() {
    Util.seesawInit();
  }

  /** The base step returns whatever check holds. */
  @SuppressWarnings("serial")
  private static class Field extends SsTextField {
    final AtomicReference<ValidationCheck> check
        = new AtomicReference<>(ValidationCheck.OK);
    @Override
    public ValidationCheck baseValidate() {
      return check.get();
    }
  }

  /** Records the events for one component. */
  private static class Receiver {
    final List<ValidationResult> results = new ArrayList<>();
    SsComponent comp;
    Runnable onEvent = () -> {};
    @Subscribe
    public void validation(ValidationEvent ev) {
      if (ev.getSsComponent() != comp)
        return;
      results.add(ev.getResult());
      onEvent.run();
    }
  }

  private Receiver receiver;
  private Field f;

  @BeforeEach
  void setUp() throws Exception {
    receiver = new Receiver();
    getGlobalEventBus().register(receiver);
    EventQueue.invokeAndWait(() -> {
      f = new Field();
      receiver.comp = f;
    });
  }

  @AfterEach
  void tearDown() {
    getGlobalEventBus().unregister(receiver);
  }

  private ValidationResult validate() throws Exception {
    AtomicReference<ValidationResult> vr = new AtomicReference<>();
    EventQueue.invokeAndWait(() -> vr.set(f.allValidate()));
    return vr.get();
  }

  @Test
  void testPostedOnlyWhenChanged() throws Exception {
    ValidationResult first = validate();
    // Posted by the first validation, during construction or just now.
    assertEquals(List.of(first), receiver.results);
    receiver.results.clear();

    assertEquals(first, validate());
    assertEquals(List.of(), receiver.results, "identical result posted");

    f.check.set(ValidationCheck.error("bad"));
    ValidationResult err = validate();
    assertTrue(err.hasError());
    assertEquals(List.of(err), receiver.results);
    validate();
    assertEquals(List.of(err), receiver.results);

    f.check.set(ValidationCheck.error("worse"));
    ValidationResult err2 = validate();
    assertEquals(List.of(err, err2), receiver.results, "new message not posted");

    f.check.set(ValidationCheck.OK);
    ValidationResult ok = validate();
    assertEquals(first, ok);
    assertEquals(List.of(err, err2, ok), receiver.results, "back to OK not posted");
  }

  @Test
  void testDecorateForUpdatePosted() throws Exception {
    validate();
    receiver.results.clear();
    f.check.set(ValidationCheck.warning("hmm"));
    EventQueue.invokeAndWait(() -> f.decorateForUpdate());
    assertEquals(1, receiver.results.size());
    assertTrue(receiver.results.get(0).hasWarning());
  }

  @Test
  void testSubscriberValidates() throws Exception {
    validate();
    receiver.results.clear();
    receiver.onEvent = () -> f.allValidate();
    f.check.set(ValidationCheck.error("bad"));
    validate();
    assertEquals(1, receiver.results.size());
  }
}
// vi: sw=2 ts=8
