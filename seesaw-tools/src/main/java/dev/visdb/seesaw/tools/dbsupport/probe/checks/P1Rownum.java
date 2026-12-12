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
 * numbers match the positions from a separate {@code SELECT *}, on
 * SSPROBE_ROWS and on SSPROBE_IDX, which has an index on NAME.
 * <p>
 * Every form numbers the rows in a subquery that selects {@code t.*}, so
 * the database reads the table, as the application's {@code SELECT *}
 * main query does. Numbering in a query that selects only indexed
 * columns, such as the key and NAME, lets some databases (Derby, MySQL,
 * MariaDB) read the index instead, in its order.
 */
public final class P1Rownum implements Check {
  /**
   * The forms tried, by name; the template's placeholders are
   * {cols}, {rn}, {table} and {trailing}. See {@link #fill fill} for
   * {cols}.
   */
  public static final Map<String, String> FORMS = new LinkedHashMap<>();

  static {
    FORMS.put("ROWNUM()", numbered("ROWNUM()"));
    FORMS.put("ROWNUM", numbered("ROWNUM"));
    FORMS.put("ROW_NUMBER() OVER ()", numbered("ROW_NUMBER() OVER ()"));
    FORMS.put("ROW_NUMBER() OVER (ORDER BY (SELECT NULL))",
              numbered("ROW_NUMBER() OVER (ORDER BY (SELECT NULL))"));
    FORMS.put("user variable",
              "SELECT {cols} FROM (SELECT t.*, @ssprobe_rn := @ssprobe_rn + 1 AS {rn}"
              + " FROM {table} t, (SELECT @ssprobe_rn := 0) r0) q {trailing}");
  }

  private static String numbered(String expr) {
    return "SELECT {cols} FROM (SELECT t.*, " + expr + " AS {rn} FROM {table} t) q {trailing}";
  }

  @Override
  public String id() {
    return "P1";
  }

  @Override
  public int version() {
    return 2;
  }

  @Override
  public String title() {
    return "Row number query";
  }

  /**
   * @param template a form's template
   * @param cols columns: {@code *}, or names without a table name
   * @param rn row number column
   * @param table table
   * @param trailing trailing clause
   * @return the SQL; {cols} is {@code *}, or the columns and the row number
   *         column
   */
  public static String fill(String template, String cols, String rn, String table,
                            String trailing) {
    String outer = cols.strip().equals("*") ? "*" : cols + ", " + rn;
    return template.replace("{cols}", outer).replace("{rn}", rn).replace("{table}", table)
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
    String refSql = "SELECT * FROM " + table;
    List<Integer> ref = ctx.query(refSql, rs -> rs.getInt("ID"));
    List<Integer> ref2 = ctx.query(refSql, rs -> rs.getInt("ID"));
    rec.tried("unordered positions", refSql, ref);
    rec.fact("rownum.unorderedRepeatable", ref.equals(ref2));
    List<Integer> sortedIds = ctx.query("SELECT ID FROM " + table + " ORDER BY NAME",
                                        rs -> rs.getInt(1));
    String idx = ctx.table("idx");
    List<Integer> idxRef = null;
    if (idx != null) {
      idxRef = ctx.query("SELECT * FROM " + idx, rs -> rs.getInt("ID"));
      rec.tried("unordered positions, indexed NAME", "SELECT * FROM " + idx, idxRef);
    }
    Map<String, String> results = new LinkedHashMap<>();
    Map<String, String> indexed = new LinkedHashMap<>();
    String chosen = null;
    for (Map.Entry<String, String> e : FORMS.entrySet()) {
      String verdict = tryForm(ctx, rec, e.getKey(), e.getValue(), table, ref, sortedIds);
      results.put(e.getKey(), verdict);
      String verdictIdx = idx == null ? "n/a"
          : tryForm(ctx, rec, e.getKey() + ", indexed NAME", e.getValue(), idx, idxRef,
                    sortedIds);
      indexed.put(e.getKey(), verdictIdx);
      if (verdict.equals("match") && (idx == null || verdictIdx.equals("match"))
          && chosen == null)
        chosen = e.getKey();
    }
    rec.fact("rownum.forms", results);
    rec.fact("rownum.formsIndexed", indexed);
    rec.fact("rownum.form", chosen);
    rec.fact("rownum.template", chosen == null ? null : FORMS.get(chosen));
    if (chosen == null)
      rec.note("No form numbered rows in their unordered position; createRownumQuery"
               + " keeps its default, null, and SyncManager searches.");
    if (!ref.equals(ref2))
      rec.note("Two runs of the same unordered query returned different orders.");
  }

  /** @return "match", "sorted position (wrong)", "wrong", or the error */
  private static String tryForm(ProbeContext ctx, CheckRecord rec, String name, String template,
                                String table, List<Integer> ref, List<Integer> sortedIds) {
    Map<Integer, Integer> position = new LinkedHashMap<>();
    for (int i = 0; i < ref.size(); i++)
      position.put(ref.get(i), i + 1);
    String sql = fill(template, "ID, NAME", "RN", table, "ORDER BY NAME");
    try {
      List<int[]> rows = ctx.query(sql, rs -> new int[] {rs.getInt("ID"), rs.getInt("RN")});
      List<String> got = new ArrayList<>();
      boolean match = rows.size() == ref.size();
      boolean sorted = rows.size() == ref.size();
      for (int[] r : rows) {
        got.add(r[0] + "->" + r[1]);
        if (position.get(r[0]) == null || position.get(r[0]) != r[1])
          match = false;
        if (r[1] != sortedIds.indexOf(r[0]) + 1)
          sorted = false;
      }
      String verdict = match ? "match" : sorted ? "sorted position (wrong)" : "wrong";
      rec.tried(name, sql, verdict + ": ID->RN " + got);
      return verdict;
    } catch (SQLException ex) {
      ctx.failed(rec, name, sql, ex);
      return ProbeContext.errorFact(ex);
    }
  }
}
// vi: sw=2 ts=8
