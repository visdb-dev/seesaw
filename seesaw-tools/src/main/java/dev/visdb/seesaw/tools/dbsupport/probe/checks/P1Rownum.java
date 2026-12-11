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
package dev.visdb.seesaw.tools.dbsupport.probe.checks;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P1: the row number query for {@code DbSupport.createRownumQuery}.
 * The number must be each row's position in the unordered query, not in
 * the sorted list. Tries each form in order and keeps the first whose
 * numbers match the positions from a separate {@code SELECT ID FROM t}.
 */
public final class P1Rownum implements Check {
  /**
   * The forms tried, by name; the template's placeholders are
   * {cols}, {rn}, {table} and {trailing}.
   */
  public static final Map<String, String> FORMS = new LinkedHashMap<>();

  static {
    FORMS.put("ROWNUM()", "SELECT {cols}, ROWNUM() AS {rn} FROM {table} {trailing}");
    FORMS.put("ROWNUM", "SELECT {cols}, ROWNUM AS {rn} FROM {table} {trailing}");
    FORMS.put("ROW_NUMBER() OVER ()",
              "SELECT * FROM (SELECT {cols}, ROW_NUMBER() OVER () AS {rn} FROM {table}) q"
              + " {trailing}");
    FORMS.put("ROW_NUMBER() OVER (ORDER BY (SELECT NULL))",
              "SELECT * FROM (SELECT {cols}, ROW_NUMBER() OVER (ORDER BY (SELECT NULL))"
              + " AS {rn} FROM {table}) q {trailing}");
    FORMS.put("user variable",
              "SELECT * FROM (SELECT {cols}, @ssprobe_rn := @ssprobe_rn + 1 AS {rn}"
              + " FROM {table}, (SELECT @ssprobe_rn := 0) r0) q {trailing}");
  }

  @Override
  public String id() {
    return "P1";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Row number query";
  }

  /**
   * @param template a form's template
   * @param cols columns
   * @param rn row number column
   * @param table table
   * @param trailing trailing clause
   * @return the SQL
   */
  public static String fill(String template, String cols, String rn, String table,
                            String trailing) {
    return template.replace("{cols}", cols).replace("{rn}", rn).replace("{table}", table)
        .replace("{trailing}", trailing).strip();
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("rows");
    if (table == null) {
      rec.notApplicable("no " + ProbeTables.ROWS + " table");
      return;
    }
    ctx.tables().fillRows();
    String refSql = "SELECT ID FROM " + table;
    List<Integer> ref = ctx.query(refSql, rs -> rs.getInt(1));
    List<Integer> ref2 = ctx.query(refSql, rs -> rs.getInt(1));
    rec.tried("unordered positions", refSql, ref);
    rec.fact("rownum.unorderedRepeatable", ref.equals(ref2));
    Map<Integer, Integer> position = new LinkedHashMap<>();
    for (int i = 0; i < ref.size(); i++)
      position.put(ref.get(i), i + 1);
    List<Integer> sortedIds = ctx.query("SELECT ID FROM " + table + " ORDER BY NAME",
                                        rs -> rs.getInt(1));
    Map<String, String> results = new LinkedHashMap<>();
    String chosen = null;
    for (Map.Entry<String, String> e : FORMS.entrySet()) {
      String sql = fill(e.getValue(), "ID, NAME", "RN", table, "ORDER BY NAME");
      try {
        List<int[]> rows = ctx.query(sql, rs -> new int[] {rs.getInt("ID"), rs.getInt("RN")});
        List<String> got = new ArrayList<>();
        boolean match = rows.size() == ref.size();
        boolean sorted = rows.size() == ref.size();
        for (int i = 0; i < rows.size(); i++) {
          int[] r = rows.get(i);
          got.add(r[0] + "->" + r[1]);
          if (position.get(r[0]) == null || position.get(r[0]) != r[1])
            match = false;
          if (r[1] != sortedIds.indexOf(r[0]) + 1)
            sorted = false;
        }
        String verdict = match ? "match" : sorted ? "sorted position (wrong)" : "wrong";
        results.put(e.getKey(), verdict);
        rec.tried(e.getKey(), sql, verdict + ": ID->RN " + got);
        if (match && chosen == null)
          chosen = e.getKey();
      } catch (SQLException ex) {
        results.put(e.getKey(), ProbeContext.errorFact(ex));
        ctx.failed(rec, e.getKey(), sql, ex);
      }
    }
    rec.fact("rownum.forms", results);
    rec.fact("rownum.form", chosen);
    rec.fact("rownum.template", chosen == null ? null : FORMS.get(chosen));
    if (chosen == null)
      rec.note("No form numbered rows in their unordered position; createRownumQuery"
               + " keeps its default, null, and SyncManager searches.");
    if (!ref.equals(ref2))
      rec.note("Two runs of the same unordered query returned different orders.");
  }
}
// vi: sw=2 ts=8
