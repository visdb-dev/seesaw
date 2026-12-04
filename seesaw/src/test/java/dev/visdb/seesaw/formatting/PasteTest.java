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
import java.time.LocalTime;

import javax.swing.text.MaskFormatter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Paste into a masked field: text that does not fit is a warning.
 */
public class PasteTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
  }

  private static String problem(String mask, String validChars, int start, String text)
      throws Exception {
    MaskFormatter mf = new MaskFormatter(mask);
    mf.setValidCharacters(validChars);
    return SsFormattedTextField.pasteProblem(mf, start, text);
  }

  @Test
  void testPasteProblem() throws Exception {
    // digits only, or with the literals
    assertNull(problem("##:##:##", null, 0, "101530"));
    assertNull(problem("##:##:##", null, 0, "10:15:30"));
    assertNull(problem("##:##:##", null, 3, "1530"));
    assertNull(problem("##:##:##", null, 3, "15:30"));
    assertNull(problem("##:##:##", null, 0, ""));
    assertEquals("2 characters too many", problem("##:##:##", null, 0, "10153012"));
    assertEquals("1 character too many", problem("##:##:##", null, 3, "15:30:1"));
    assertNull(problem("##:##:##", null, 0, "10:15:30:"));
    assertEquals("'x' not allowed", problem("##:##:##", null, 0, "10x530"));
    assertEquals("'.' not allowed", problem("##:##:##", null, 0, "10.15.30"));
    // fraction of second
    assertNull(problem("##:##:##.***", "0123456789_", 0, "10:15:30.12"));
    assertEquals("3 characters too many",
                 problem("##:##:##.***", "0123456789_", 0, "10:15:30.123456"));
    assertEquals("'a' not allowed", problem("##:##:##.***", "0123456789_", 0, "101530a"));
    // a quoted mask character is a literal
    assertNull(problem("####'*##", null, 0, "2026*12"));
    assertNull(problem("####'*##", null, 0, "202612"));
    // other mask characters
    assertNull(problem("UU-HH", null, 0, "ab-0f"));
    assertEquals("'g' not allowed", problem("UU-HH", null, 0, "abg"));
  }

  @Test
  void testField() throws Exception {
    Exception[] ex = new Exception[1];
    SsTimeField[] tf = new SsTimeField[1];
    EventQueue.invokeAndWait(() -> {
      try {
        tf[0] = new SsTimeField(SsDateTimeFormat.time().fraction(3).build());
        SsTimeField t = tf[0];
        t.setValue(LocalTime.of(10, 15, 30));
        t.setCaretPosition(0);
        assertNull(t.pasteProblem("11:16:31.5"));
        assertEquals("2 characters too many", t.pasteProblem("11:16:31.12345"));
        t.setSelectionStart(9);
        t.setSelectionEnd(12);
        assertEquals("1 character too many", t.pasteProblem("1234"));
        // not masked
        assertNull(new SsIntegerField().pasteProblem("12345678901234567890x"));

        t.setPasteWarning("2 characters too many");
        ValidationCheck check = t.baseValidate();
        assertEquals(WARNING, check.severity());
        assertEquals("null: paste, 2 characters too many", check.msg());
        // the same text again, as a commit or a reload sets it
        t.setValue(t.getValue());
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
    EventQueue.invokeAndWait(() -> {}); // the later check
    EventQueue.invokeAndWait(() -> {
      assertEquals(WARNING, tf[0].baseValidate().severity());
      // a click dismisses it
      tf[0].dispatchEvent(new java.awt.event.MouseEvent(tf[0], java.awt.event.MouseEvent.MOUSE_PRESSED,
                                                        0, 0, 1, 1, 1, false));
      assertTrue(tf[0].baseValidate().isOk());
      tf[0].setPasteWarning("again");
      tf[0].setValue(LocalTime.of(11, 0));
    });
    EventQueue.invokeAndWait(() -> {});
    EventQueue.invokeAndWait(() -> assertTrue(tf[0].baseValidate().isOk()));
  }
}
// vi: sw=2 ts=8
