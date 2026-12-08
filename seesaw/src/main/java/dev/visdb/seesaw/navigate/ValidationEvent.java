/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.navigate;

import java.util.Objects;

import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;

/**
 * An SsComponent's validation result changed.
 * {@link SsComponent#allValidate()} posts this on the global event bus
 * when its result differs from the result it last posted for that
 * component. Every result is meaningful; in particular a valid result
 * without warnings, after a problem, means the problem is gone.
 * <p>
 * The event is posted synchronously, on the thread that did the
 * validation, normally the EDT.
 */
@SuppressWarnings("serial")
public class ValidationEvent extends EventObjectBacktrace {
  private final transient ValidationResult result;

  /**
   * @param source the validated component
   * @param result the validation result
   */
  public ValidationEvent(SsComponent source, ValidationResult result) {
    super(Objects.requireNonNull(source));
    this.result = Objects.requireNonNull(result);
  }

  /**
   * @return the validated component, same as getSource()
   */
  public SsComponent getSsComponent() {
    return (SsComponent) getSource();
  }

  /**
   * @return the validation result
   */
  public ValidationResult getResult() {
    return result;
  }

  @Override
  public String toString() {
    return "ValidationEvent{" + getSsComponent().getColumnForLog() + ", " + result + "}";
  }
}
// vi: sw=2 ts=8
