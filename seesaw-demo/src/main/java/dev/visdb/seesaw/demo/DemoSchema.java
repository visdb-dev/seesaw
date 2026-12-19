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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * A schema file: the SQL statements that create the demo's tables and
 * sequences, and the {@code -- seesaw-demo} lines the demo reads.
 * <ul>
 * <li>{@code -- seesaw-demo nextval: SQL} how to get the next key from a
 *     sequence; {@code %s} is the sequence name. With several, they run in
 *     order and the last returns the key.
 * <li>{@code -- seesaw-demo ignore-error: SQLSTATE} the next statement may
 *     fail with that SQLState, and loading goes on.
 * </ul>
 * Statements end with {@code ;}. Comments are {@code --} to the end of the
 * line and {@code /* *}{@code /}; quoted strings may hold either, and
 * {@code ;}.
 */
final class DemoSchema {
  /** The prefix of the lines the demo reads. */
  static final String DIRECTIVE = "-- seesaw-demo ";

  /**
   * A statement.
   * @param line the line it starts on
   * @param sql the statement, without the {@code ;}
   * @param ignoreState an SQLState to ignore, or null
   */
  record Statement(int line, String sql, String ignoreState) {}

  private final String name;
  private final List<Statement> statements;
  private final List<String> nextval;

  private DemoSchema(String name, List<Statement> statements, List<String> nextval) {
    this.name = name;
    this.statements = Collections.unmodifiableList(statements);
    this.nextval = Collections.unmodifiableList(nextval);
  }

  /** @return the file name, for messages */
  String name() {
    return name;
  }

  /** @return the statements, in order */
  List<Statement> statements() {
    return statements;
  }

  /** @return the nextval SQL, in order; empty if the file has none */
  List<String> nextval() {
    return nextval;
  }

  /**
   * Read a schema file.
   * @param name the file name, for messages
   * @param in the text
   * @return the schema
   * @throws DemoSetupException for a directive the demo doesn't know,
   *         or an unclosed comment or string
   * @throws IOException passed through
   */
  static DemoSchema read(String name, Reader in) throws IOException {
    BufferedReader br = new BufferedReader(in);
    List<Statement> statements = new ArrayList<>();
    List<String> nextval = new ArrayList<>();
    StringBuilder sql = new StringBuilder();
    String ignore = null;
    String pendingIgnore = null;
    int start = 0;
    boolean inComment = false;
    boolean inString = false;
    int commentLine = 0;
    int stringLine = 0;
    String line;
    int lineNo = 0;
    while ((line = br.readLine()) != null) {
      lineNo++;
      if (!inComment && !inString && line.strip().startsWith(DIRECTIVE.strip())) {
        String d = line.strip().substring(DIRECTIVE.strip().length()).strip();
        if (d.startsWith("nextval:")) {
          nextval.add(d.substring("nextval:".length()).strip());
        } else if (d.startsWith("ignore-error:")) {
          pendingIgnore = d.substring("ignore-error:".length()).strip();
        } else {
          throw DemoSetupException.fileError(sf("%s:%d: unknown '%s' line: %s",
                                            name, lineNo, DIRECTIVE.strip(), d));
        }
        continue;
      }
      int i = 0;
      while (i < line.length()) {
        char c = line.charAt(i);
        if (inComment) {
          int end = line.indexOf("*/", i);
          if (end < 0) {
            i = line.length();
          } else {
            inComment = false;
            i = end + 2;
          }
          continue;
        }
        if (inString) {
          sql.append(c);
          if (c == '\'')
            inString = false;
          i++;
          continue;
        }
        if (c == '-' && line.startsWith("--", i))
          break;
        if (c == '/' && line.startsWith("/*", i)) {
          inComment = true;
          commentLine = lineNo;
          i += 2;
          continue;
        }
        if (c == ';') {
          String s = sql.toString().strip();
          if (!s.isEmpty())
            statements.add(new Statement(start, s, ignore));
          sql.setLength(0);
          ignore = null;
          i++;
          continue;
        }
        if (sql.toString().isBlank() && !Character.isWhitespace(c)) {
          sql.setLength(0);
          start = lineNo;
          ignore = pendingIgnore;
          pendingIgnore = null;
        }
        if (c == '\'') {
          inString = true;
          stringLine = lineNo;
        }
        sql.append(c);
        i++;
      }
      if (!sql.isEmpty())
        sql.append('\n');
    }
    if (inComment)
      throw DemoSetupException.fileError(sf("%s:%d: a /* comment is not closed",
                                            name, commentLine));
    if (inString)
      throw DemoSetupException.fileError(sf("%s:%d: a quoted string is not closed",
                                        name, stringLine));
    String s = sql.toString().strip();
    if (!s.isEmpty())
      statements.add(new Statement(start, s, ignore));
    return new DemoSchema(name, statements, nextval);
  }
}
// vi: sw=2 ts=8
