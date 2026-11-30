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


package dev.visdb.seesaw.contrib.simplevalidation;

import java.awt.GraphicsEnvironment;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.netbeans.validation.api.ui.swing.ValidationPanel;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SeeSaw;
import dev.visdb.seesaw.SsTextField;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * A component that is decorated before it is in a ValidationPanel
 * reports its problem once it, or a panel holding it, is added to one.
 * ValidationPanel needs a display; skipped when headless.
 */
public class SVDecorateOnPanelAddTest {
  @BeforeAll
  public static void setUpClass() {
    assumeFalse(GraphicsEnvironment.isHeadless(), "ValidationPanel needs a display");
    SeeSaw.init();
  }

  @SuppressWarnings("serial")
  private static SsTextField invalidField() {
    SsTextField field = new SsTextField() {
      @Override
      public ValidationCheck baseValidate() {
        return ValidationCheck.error("always invalid");
      }
    };
    field.setDecorator(new DefaultSVDecorator());
    return field;
  }

  @Test
  public void testWrapPanelAfterDecorate() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      SsTextField field = invalidField();
      JPanel uiPanel = new JPanel();
      uiPanel.add(field);
      field.decorate();
      ValidationPanel valiPanel = SVUtils.createDecoratorPanel(uiPanel);
      assertNotNull(valiPanel.getProblem());
    });
  }

  @Test
  public void testAddToDecoratorPanelAfterDecorate() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      SsTextField field = invalidField();
      field.decorate();
      JPanel uiPanel = new JPanel();
      ValidationPanel valiPanel = SVUtils.createDecoratorPanel(uiPanel);
      assertNull(valiPanel.getProblem(), "not added yet");
      uiPanel.add(field);
      assertNotNull(valiPanel.getProblem());
    });
  }
}
// vi: sw=2 ts=8
