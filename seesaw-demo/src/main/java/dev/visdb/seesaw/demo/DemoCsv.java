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

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * One table's data as the demo keeps it: a CSV file.
 * <ul>
 * <li>Lines starting with {@code #} before the header are comments. The
 *     comment table that starts with {@code # column} gives each column's
 *     generic type, such as {@code INTEGER}, {@code DECIMAL(25,2)} or
 *     {@code INTEGER ARRAY}.
 * <li>Then a header with the column names, then one row per record.
 * <li>Fields are separated by commas and quoted as in RFC 4180, so a field
 *     with a comma, a quote or a line break is in double quotes, and a quote
 *     in it is doubled.
 * <li>An empty unquoted field is NULL; {@code ""} is the empty string.
 * <li>An array is a quoted field in braces: {@code "{1,2,3}"}; {@code {}} is
 *     an empty array.
 * <li>Dates and times are ISO: {@code 2003-01-05}, {@code 08:24:30.178},
 *     {@code 2003-01-01 06:17:50.492522}.
 * </ul>
 */
final class DemoCsv {
  /** A data row. */
  record Row(int line, List<String> fields) {}

  private final String name;
  private final List<String> columns;
  private final Map<String, String> types;
  private final List<Row> rows;

  private DemoCsv(String name, List<String> columns, Map<String, String> types,
                  List<Row> rows) {
    this.name = name;
    this.columns = Collections.unmodifiableList(columns);
    this.types = Collections.unmodifiableMap(types);
    this.rows = Collections.unmodifiableList(rows);
  }

  /** @return the file name, for messages */
  String name() {
    return name;
  }

  /** @return the column names from the header, lower case */
  List<String> columns() {
    return columns;
  }

  /**
   * @param column a column name, lower case
   * @return the generic type from the comment table, upper case;
   *         null if the comments don't give one
   */
  String type(String column) {
    return types.get(column);
  }

  /** @return true if the comments declare the column an array */
  boolean isArray(String column) {
    String type = type(column);
    return type != null && type.endsWith("ARRAY");
  }

  /** @return the data rows */
  List<Row> rows() {
    return rows;
  }

  /**
   * @param field an array field, such as {@code {1,2,3}}
   * @return the elements, as text
   * @throws IllegalArgumentException if it is not in braces
   */
  static List<String> arrayElements(String field) {
    String s = field.strip();
    if (s.length() < 2 || s.charAt(0) != '{' || s.charAt(s.length() - 1) != '}')
      throw new IllegalArgumentException("an array is in braces, such as {1,2,3}");
    String inner = s.substring(1, s.length() - 1).strip();
    if (inner.isEmpty())
      return List.of();
    List<String> list = new ArrayList<>();
    for (String e : inner.split(","))
      list.add(e.strip());
    return list;
  }

  /**
   * Read a CSV file.
   * @param name the file name, for messages
   * @param in the text
   * @return the table
   * @throws DemoSetupException naming the file and line, if the file is
   *         malformed: no header, an unclosed quote, a row with the wrong
   *         number of fields
   * @throws IOException passed through
   */
  static DemoCsv read(String name, Reader in) throws IOException {
    Parser p = new Parser(name, in);
    Map<String, String> types = new LinkedHashMap<>();
    List<String> header = null;
    boolean inTypes = false;
    while (header == null) {
      int c = p.peek();
      if (c < 0)
        throw DemoSetupException.fileError(sf("%s: no header line", name));
      if (c == '#') {
        String comment = p.readLine().substring(1).strip();
        if (comment.startsWith("column ")) {
          inTypes = true;
        } else if (inTypes && !comment.isEmpty()) {
          // name, type, null, note; separated by two or more spaces,
          // since a type may have one: INTEGER ARRAY
          String[] w = comment.split("\\s{2,}", 3);
          if (w.length >= 2)
            types.put(w[0].strip().toLowerCase(Locale.ROOT),
                      w[1].strip().toUpperCase(Locale.ROOT));
        }
        continue;
      }
      List<String> fields = p.readRecord();
      header = new ArrayList<>();
      for (String f : fields) {
        if (f == null || f.isBlank())
          throw DemoSetupException.fileError(sf("%s:%d: empty column name in the header",
                                            name, p.recordLine));
        header.add(f.strip().toLowerCase(Locale.ROOT));
      }
    }
    List<Row> rows = new ArrayList<>();
    while (p.peek() >= 0) {
      List<String> fields = p.readRecord();
      int line = p.recordLine;
      if (fields.size() == 1 && fields.get(0) == null)
        continue; // blank line
      if (fields.size() != header.size())
        throw DemoSetupException.fileError(sf("%s:%d: %d fields, the header has %d columns",
                                          name, line, fields.size(), header.size()));
      rows.add(new Row(line, fields));
    }
    return new DemoCsv(name, header, types, rows);
  }

  /** Reads records; tracks line numbers. */
  private static final class Parser {
    private final String name;
    private final Reader in;
    private int pushed = -2;
    private int line = 1;
    /** The line on which the last record started. */
    int recordLine;

    Parser(String name, Reader in) {
      this.name = name;
      this.in = in;
    }

    int peek() throws IOException {
      if (pushed == -2)
        pushed = in.read();
      return pushed;
    }

    int next() throws IOException {
      int c = peek();
      pushed = -2;
      if (c == '\n')
        line++;
      return c;
    }

    String readLine() throws IOException {
      StringBuilder sb = new StringBuilder();
      int c;
      while ((c = next()) >= 0 && c != '\n') {
        if (c != '\r')
          sb.append((char) c);
      }
      return sb.toString();
    }

    /** @return the fields; null for an empty unquoted field */
    List<String> readRecord() throws IOException {
      recordLine = line;
      List<String> fields = new ArrayList<>();
      StringBuilder sb = new StringBuilder();
      boolean quoted = false;
      while (true) {
        int c = next();
        if (c == '"' && sb.isEmpty() && !quoted) {
          quoted = true;
          int start = line;
          while (true) {
            c = next();
            if (c < 0)
              throw DemoSetupException.fileError(sf("%s:%d: a quoted field is not closed",
                                                name, start));
            if (c == '"') {
              if (peek() == '"') {
                next();
                sb.append('"');
                continue;
              }
              break;
            }
            sb.append((char) c);
          }
          continue;
        }
        if (c == ',' || c == '\n' || c < 0) {
          fields.add(quoted ? sb.toString() : sb.isEmpty() ? null : sb.toString());
          sb.setLength(0);
          quoted = false;
          if (c != ',')
            return fields;
          continue;
        }
        if (c == '\r')
          continue;
        if (quoted)
          throw DemoSetupException.fileError(sf("%s:%d: text after a closing quote",
                                            name, line));
        sb.append((char) c);
      }
    }
  }
}
// vi: sw=2 ts=8
