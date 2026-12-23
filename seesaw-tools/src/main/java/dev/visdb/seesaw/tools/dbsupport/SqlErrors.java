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

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Describe exceptions for reports: the message, SQLState and vendor code
 * of each SQLException in the chain. A driver may repeat the URL or a
 * password in a message, see {@link #maskWith}.
 */
public final class SqlErrors {
  private static volatile UnaryOperator<String> mask = UnaryOperator.identity();

  private SqlErrors() {
  }

  /**
   * Pass every exception message through this from now on. A tool sets it
   * when it knows its connection, before it connects.
   * @param mask removes the secrets, such as {@link Connect#mask(String)}
   */
  public static void maskWith(UnaryOperator<String> mask) {
    SqlErrors.mask = mask;
  }

  /**
   * @param ex the exception
   * @return message, sqlState, vendorCode, and "chain" for the rest
   */
  public static Map<String, Object> describe(Throwable ex) {
    Map<String, Object> m = one(ex);
    if (ex instanceof SQLException sqlEx) {
      List<Map<String, Object>> chain = new ArrayList<>();
      SQLException next = sqlEx.getNextException();
      for (int i = 0; next != null && i < 10; i++, next = next.getNextException())
        chain.add(one(next));
      if (!chain.isEmpty())
        m.put("chain", chain);
    }
    return m;
  }

  private static Map<String, Object> one(Throwable ex) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("message", firstLine(ex));
    if (ex instanceof SQLException sqlEx) {
      m.put("sqlState", sqlEx.getSQLState());
      m.put("vendorCode", sqlEx.getErrorCode());
    }
    return m;
  }

  /**
   * @param ex the exception
   * @return its class's simple name and the first line of its message
   */
  public static String firstLine(Throwable ex) {
    String msg = ex.getMessage();
    if (msg == null)
      return ex.getClass().getSimpleName();
    msg = mask.apply(msg);
    int nl = msg.indexOf('\n');
    if (nl >= 0)
      msg = msg.substring(0, nl);
    msg = msg.replaceFirst(";? *SQL statement:\\s*$", "").strip();
    if (msg.length() > 300)
      msg = msg.substring(0, 300) + "...";
    return ex.getClass().getSimpleName() + ": " + msg;
  }

  /**
   * @param ex the exception
   * @return one line: the message, with the SQLState if there is one
   */
  public static String oneLine(Throwable ex) {
    String s = firstLine(ex);
    if (ex instanceof SQLException sqlEx && sqlEx.getSQLState() != null)
      s += " [SQLState " + sqlEx.getSQLState() + "]";
    return s;
  }
}
// vi: sw=2 ts=8
