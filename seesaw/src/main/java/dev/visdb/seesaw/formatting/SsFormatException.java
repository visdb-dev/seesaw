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
package dev.visdb.seesaw.formatting;

/**
 * A format was configured with settings that conflict, or that are not
 * supported; for example a fraction of second on a date. Thrown by
 * {@link SsDateTimeFormat.Builder#build()}. If there are several problems,
 * they are all in the message, separated by "; ".
 */
@SuppressWarnings("serial")
public class SsFormatException extends IllegalStateException {
  /**
   * Create.
   * @param message what is wrong
   */
  public SsFormatException(String message) {
    super(message);
  }
}
// vi: sw=2 ts=8
