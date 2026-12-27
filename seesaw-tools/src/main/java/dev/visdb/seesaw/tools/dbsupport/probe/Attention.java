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
package dev.visdb.seesaw.tools.dbsupport.probe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.visdb.seesaw.tools.dbsupport.DriverAdvice;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables.ArrayCase;
import dev.visdb.seesaw.tools.dbsupport.Unsupported;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.RowUpdates;

/**
 * What a probe found that needs a person: a DbSupport method the probe
 * can't write, a driver setting, a driver that can't run SeeSaw. Made
 * from the facts alone, so a saved result gets the same list.
 * <p>
 * Each item names a hint: a subsection of seesaw-tools/README.md,
 * "Fixing what the probe finds", titled "Fix: " and the hint.
 */
public final class Attention {
  /** The README with the hints. */
  public static final String README = "seesaw-tools/README.md";

  /** The README on GitHub, for links in a report. */
  public static final String README_URL
      = "https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md";

  /**
   * One thing to look at.
   * @param check the check's id, such as P2
   * @param hint the README subsection, such as "Array element type"
   * @param text what was found, one line
   */
  public record Item(String check, String hint, String text) {
    /** @return the README subsection's title */
    public String section() {
      return "Fix: " + hint;
    }

    /** @return the README subsection's link */
    public String url() {
      return README_URL + "#fix-" + hint.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
    }

    /** @return where to read more, one line */
    public String more() {
      return "More: report.md, " + check + "; " + README + ", \"" + section() + "\".";
    }
  }

  private Attention() {
  }

  /**
   * @param f the facts
   * @return the items, in check order
   */
  public static List<Item> of(Facts f) {
    List<Item> l = new ArrayList<>();
    if (f.has(Unsupported.FACT))
      l.add(new Item("P0", "Unsupported database", f.str(Unsupported.FACT)));
    for (Map<String, Object> c : f.checks()) {
      if ("error".equals(c.get("status")))
        l.add(new Item(str(c.get("id")), "Check errors",
                       "the check failed: " + c.get("reason") + "; probe.log has the stack trace"));
    }
    if (f.has("rownum.form") && f.get("rownum.form") == null)
      l.add(new Item("P1", "Row numbers",
                     "no row number form numbers rows in their unordered position;"
                     + " createRownumQuery returns null"));
    if (Boolean.FALSE.equals(f.get("rownum.unorderedRepeatable")))
      l.add(new Item("P1", "Unordered order",
                     "two runs of the same unordered query returned different orders"));
    if (needsArrayOverride(f)) {
      List<String> names = new ArrayList<>();
      for (ArrayCase ac : ProbeTables.ARRAYS) {
        String k = ac.key();
        Map<String, Object> a = f.map("array." + k);
        // "ok" is newer; older files only have expected and default
        boolean ok = a.containsKey("ok") ? Boolean.TRUE.equals(a.get("ok"))
                                         : Objects.equals(a.get("expected"), a.get("default"));
        if (!a.isEmpty() && !ok)
          names.add(a.get("expected") + " array \"" + a.get("typeName") + "\"");
      }
      l.add(new Item("P2", "Array element type",
                     "the default resolveArrayElementType doesn't give the element type of "
                     + String.join(", ", names)));
    }
    if (Boolean.FALSE.equals(f.get("rowset.jdbcRowSetWorks")))
      l.add(new Item("P3", "JdbcRowSet",
                     "the JDK's JdbcRowSet doesn't work with this driver; SeeSaw can't run"
                     + " on it"));
    if (Boolean.FALSE.equals(f.get("getString.isoParses")))
      l.add(new Item("P6", "Date and time text",
                     "getString text for dates or times isn't ISO; parseDateTime needs"
                     + " writing"));
    List<Object> types = f.list("columnType.candidates");
    if (!types.isEmpty())
      l.add(new Item("P7", "Column types",
                     types.size() + " column type(s) reported outside the declared family,"
                     + " such as " + types.get(0)));
    List<Object> digits = f.list("columnInfo.digitMismatches");
    if (!digits.isEmpty())
      l.add(new Item("P7", "Column digits",
                     digits.size() + " column(s) where ColumnInfo's digits don't match the"
                     + " declaration, such as " + digits.get(0)));
    List<Object> vendor = f.list("o2.candidates");
    if (!vendor.isEmpty()) {
      String first = str(vendor.get(0));
      String advice = DriverAdvice.forClass(first.replaceFirst(".* returns ", ""));
      l.add(new Item("P7", "Vendor classes",
                     "getObject returns vendor classes, such as " + first
                     + (advice != null ? "; " + advice : "")));
    }
    rowUpdates(f, l);
    return l;
  }

  private static final String KEY_TEXT
      = "the result set metadata's names don't lead to the table's primary key; override"
        + " tableColumn or reportsTableNames";

  /** P11's items; a file from before P11 has none of its facts. */
  private static void rowUpdates(Facts f, List<Item> l) {
    List<String> bad = new ArrayList<>();
    for (RowUpdates.Change c : RowUpdates.Change.values()) {
      String s = f.str("commit." + c.method());
      if (s != null && !s.equals(RowUpdates.COMMITTED) && !s.startsWith("n/a"))
        bad.add(c.method() + "() " + s);
    }
    if (!bad.isEmpty())
      l.add(new Item("P11", "Changes not committed",
                     "with auto commit on, " + String.join("; ", bad)
                     + "; edits can be lost, as in " + RowUpdates.COMMIT_ISSUE));
    String row = f.str("getRow.afterQuery");
    if (row != null && !row.equals(RowUpdates.UNCHANGED))
      l.add(new Item("P11", "Changes not committed",
                     "after another query on the connection getRow() is " + row
                     + "; SeeSaw takes 0 for no row, " + RowUpdates.COMMIT_ISSUE));
    String cancel = f.str("row.cancel");
    if (cancel != null && !cancel.equals(RowUpdates.RESTORED))
      l.add(new Item("P11", "Cancel an edit",
                     "cancelRowUpdates() and refreshRow() don't restore the row: " + cancel));
    if (Boolean.FALSE.equals(f.get("key.found")))
      l.add(new Item("P11", "Primary key",
                     KEY_TEXT));
    String inserted = f.str("row.inserted");
    if (inserted != null && !inserted.equals(RowUpdates.LAST)
        && !inserted.equals(RowUpdates.NOT_VISIBLE))
      l.add(new Item("P11", "Inserted row",
                     "an inserted row is " + inserted + ", not last, where SeeSaw looks; "
                     + RowUpdates.INSERT_ISSUE));
  }

  /**
   * @param f the facts
   * @param checkId a check's id
   * @return the check's status for display: its own, or "attention"
   *         when it has items; "ok" from an older file reads "ran"
   */
  public static String status(Facts f, String checkId) {
    String own = null;
    for (Map<String, Object> c : f.checks()) {
      if (checkId.equals(c.get("id")))
        own = str(c.get("status"));
    }
    if ("ok".equals(own))
      own = "ran";
    if (("ran".equals(own) || "attention".equals(own))
        && of(f).stream().anyMatch(i -> i.check().equals(checkId)))
      return "attention";
    return "attention".equals(own) ? "ran" : own;
  }

  /**
   * @param f the facts
   * @return true if resolveArrayElementType needs an override; older
   *         files say "h2Style" or "neither", newer "override"
   */
  static boolean needsArrayOverride(Facts f) {
    String how = f.str("array.elementTypeMethod");
    return how != null && !how.equals("default") && !how.equals("n/a");
  }

  private static String str(Object o) {
    return o == null ? null : o.toString();
  }
}
// vi: sw=2 ts=8
