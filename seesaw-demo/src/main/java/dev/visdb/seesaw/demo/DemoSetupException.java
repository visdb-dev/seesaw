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
package dev.visdb.seesaw.demo;

import java.lang.System.Logger;

import dev.visdb.seesaw.utils.JStuff;

import static java.lang.System.Logger.Level.ERROR;
import static java.lang.System.Logger.Level.WARNING;

/**
 * A setup or configuration problem that stops the demo before its window
 * opens. {@link #error} logs the message at ERROR and prints it to stderr,
 * then returns the exception for the caller to throw; {@link MainClass#main}
 * catches it and exits with status 1.
 */
@SuppressWarnings("serial")
final class DemoSetupException extends RuntimeException {
  private static final Logger logger = JStuff.getLogger();

  /** Where the fixes for setup errors are explained. */
  static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/seesaw-demo/README.md"
        + "#running-on-other-databases";

  /** The section on the connection properties file. */
  static final String PROPS_README
      = "https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md"
        + "#connection-properties-file";

  private DemoSetupException(String message, Throwable cause) {
    super(message, cause);
  }

  /**
   * Log the message at ERROR, print it to stderr.
   * @param message what failed and how to fix it
   * @return the exception to throw
   */
  static DemoSetupException error(String message) {
    return error(message, null);
  }

  /**
   * Log the message at ERROR, print it to stderr.
   * @param message what failed and how to fix it
   * @param cause the exception that caused it, or null
   * @return the exception to throw
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  static DemoSetupException error(String message, Throwable cause) {
    logger.log(ERROR, message, cause);
    System.err.println("ERROR: " + message);
    return new DemoSetupException(message, cause);
  }

  /**
   * A malformed data or schema file: {@link #error(String)}, with the README
   * link added.
   * @param message the file, the line, and what is wrong
   * @return the exception to throw
   */
  static DemoSetupException fileError(String message) {
    return error(message + ". See " + README);
  }

  /**
   * Log the message at WARNING and print it to stderr; the demo goes on.
   * @param message the warning
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  static void warning(String message) {
    logger.log(WARNING, message);
    System.err.println("WARNING: " + message);
  }
}
// vi: sw=2 ts=8
