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

package snippet_files;

import java.util.Locale;

import javax.swing.JButton;
import javax.swing.JLabel;

import com.raelity.lib.eventbus.WeakEventBus;
import com.raelity.lib.eventbus.WeakSubscribe;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.formatting.SsIntegerField;
import dev.visdb.seesaw.navigate.Utils;
import dev.visdb.seesaw.navigate.ValidationEvent;
import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Snippets for the validation API in SsComponent.
 */
public class ValidationSnippets {
  void creating(String text) {
    // @start region=creating
    ValidationCheck ok = ValidationCheck.OK;           // nothing to report
    ValidationCheck err = ValidationCheck.error("Name is required");
    ValidationCheck warn = ValidationCheck.warning("Name is unusually long");
    // From a boolean test; the message is built only when the test fails.
    ValidationCheck check = ValidationCheck.errorUnless(!text.isBlank(),
                                                        () -> "Name is required");
    ValidationCheck check2 = ValidationCheck.warningUnless(text.length() <= 40,
        () -> sf("Name has %d characters, over 40 is cut off in reports",
                 text.length()));
    // @end region=creating
  }

  @SuppressWarnings("serial")
  // @start region=baseValidate
  static class LettersField extends SsTextField {
    @Override
    public ValidationCheck baseValidate() {
      String text = getText();
      return ValidationCheck.errorUnless(text.chars().allMatch(Character::isLetter),
          () -> sf("%s: only letters are allowed", getColumnName()));
    }
  }
  // @end region=baseValidate

  @SuppressWarnings("serial")
  static class QuantityField extends SsIntegerField {
    QuantityField() {
      super(null, Locale.US);
    }

    // @start region=componentValidate
    @Override
    public ValidationCheck componentValidate() {
      ValidationCheck check = super.componentValidate();
      if (check.isError())
        return check;               // an error stops the step
      ValidationCheck mine = ValidationCheck.warningUnless(
          !(getValue() instanceof Number n) || n.longValue() <= 1000,
          () -> sf("%s: more than 1000 is unusual", getColumnName()));
      return check.worse(mine);     // super's warning, or this one
    }
    // @end region=componentValidate
  }

  void appCondition(SsIntegerField ageField) {
    // @start region=appCondition
    ageField.setValidationCondition(ssComp -> {
      if (!(((SsIntegerField)ssComp).getValue() instanceof Number age))
        return ValidationCheck.OK;  // null is handled by AllowNull
      if (age.intValue() < 0 || age.intValue() > 150)
        return ValidationCheck.error("Age must be from 0 to 150");
      return ValidationCheck.warningUnless(age.intValue() <= 110,
                                           () -> "Age over 110, please check");
    });
    // @end region=appCondition
  }

  void textCondition(SsTextField cityField) {
    // @start region=textCondition
    cityField.setTextValidationCondition(
        text -> !text.isBlank(),
        ssComp -> sf("%s is required", ssComp.getColumnName()));
    // @end region=textCondition
  }

  void result(SsComponent ssComp, JButton saveButton, JLabel status) {
    // @start region=result
    ValidationResult result = ssComp.allValidate();
    // A warning never makes the data invalid.
    saveButton.setEnabled(result.isValid());
    // Show the error, else the first warning, else nothing.
    status.setText(result.firstProblem().map(ValidationCheck::msg).orElse(""));
    // All the warnings, in step order.
    for (ValidationCheck warn : result.warnings())
      System.out.println("warning: " + warn.msg());
    // @end region=result
  }

  // @start region=event
  // Show the latest problem of any component in a status line.
  // WeakEventBus holds the receiver weakly; keep a reference to it.
  static class ProblemReporter {
    private final JLabel status;

    ProblemReporter(JLabel status) {
      this.status = status;
      WeakEventBus.register(this, Utils.getGlobalEventBus());
    }

    @WeakSubscribe
    public void validation(ValidationEvent ev) {
      ValidationResult result = ev.getResult();
      status.setText(result.firstProblem()
          .map(check -> ev.getSsComponent().getDisplayColumnName() + ": " + check.msg())
          .orElse(""));
    }
  }
  // @end region=event
}
// vi: sw=2 ts=8
