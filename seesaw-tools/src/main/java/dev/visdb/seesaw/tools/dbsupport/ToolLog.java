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
package dev.visdb.seesaw.tools.dbsupport;

import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The tools' log: a file in the output directory with every SQL statement
 * and full stack traces; the console gets progress, or more with verbose.
 */
public final class ToolLog implements AutoCloseable {
  private final Writer file;
  private final PrintStream console;
  private final boolean verbose;

  /**
   * @param logFile the log file, or null for none
   * @param console the console, or null for none
   * @param verbose if true, the console gets what the file gets
   * @throws IOException if the file can't be created
   */
  public ToolLog(Path logFile, PrintStream console, boolean verbose) throws IOException {
    this.file = logFile == null ? null
                : Files.newBufferedWriter(logFile, StandardCharsets.UTF_8);
    this.console = console;
    this.verbose = verbose;
  }

  /** @param msg progress, to the console and the file */
  public void progress(String msg) {
    if (console != null)
      console.println(msg);
    write(msg);
  }

  /** @param msg detail, to the file; to the console if verbose */
  public void detail(String msg) {
    if (verbose && console != null)
      console.println("  " + msg);
    write("  " + msg);
  }

  /**
   * @param msg what failed
   * @param ex the exception; its stack trace goes to the file
   */
  public void error(String msg, Throwable ex) {
    detail(msg + ": " + SqlErrors.oneLine(ex));
    StringWriter sw = new StringWriter();
    ex.printStackTrace(new PrintWriter(sw));
    write(sw.toString());
  }

  private void write(String s) {
    if (file == null)
      return;
    try {
      file.write(s);
      file.write(System.lineSeparator());
      file.flush();
    } catch (IOException ex) {
      // the log is best effort
    }
  }

  @Override
  public void close() throws IOException {
    if (file != null)
      file.close();
  }
}
// vi: sw=2 ts=8
