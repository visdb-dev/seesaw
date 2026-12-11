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

import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables.ArrayCase;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P2: ARRAY element type for {@code DbSupport.resolveArrayElementType}.
 * Compares the default answer with the declared element type; an answer
 * in the same family (the same Java class) counts as right. The fact
 * array.elementTypeMethod is "default" when it's right, "override" when a
 * DbSupport needs its own; files from before say "h2Style" or "neither"
 * for that.
 */
public final class P2ArrayElement implements Check {
  @Override
  public String id() {
    return "P2";
  }

  /** Version 2: CHAR, DECIMAL and TIMESTAMP arrays, and "ok" per array. */
  @Override
  public int version() {
    return 2;
  }

  @Override
  public String title() {
    return "Array element type";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    DbSupport base = new DbSupportBase(ctx.conn());
    boolean any = false;
    boolean defaultOk = true;
    for (ArrayCase ac : ProbeTables.ARRAYS) {
      String key = ac.key();
      String table = ctx.table(key);
      if (table == null)
        continue;
      String sql = "SELECT V FROM " + table + " WHERE 1=0";
      ctx.log().detail(sql);
      try (Statement st = ctx.conn().createStatement();
           ResultSet rs = st.executeQuery(sql)) {
        ResultSetMetaData md = rs.getMetaData();
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("jdbcType", typeName(md.getColumnType(1)));
        f.put("typeName", md.getColumnTypeName(1));
        f.put("expected", ac.expected().getName());
        if (md.getColumnType(1) != java.sql.Types.ARRAY) {
          f.put("default", "not reported as ARRAY");
          rec.fact("array." + key, f);
          continue;
        }
        any = true;
        JDBCType got = null;
        String d;
        try {
          got = base.resolveArrayElementType(md, 1);
          d = got.getName();
        } catch (SQLException | RuntimeException ex) {
          d = ProbeContext.errorFact(ex);
        }
        f.put("default", d);
        boolean ok = got != null && ac.matches(got);
        f.put("ok", ok);
        defaultOk &= ok;
        rec.fact("array." + key, f);
        rec.tried(key, sql, f);
      } catch (SQLException ex) {
        ctx.failed(rec, key, sql, ex);
      }
    }
    if (!any) {
      rec.notApplicable("no ARRAY column could be created");
      rec.fact("array.elementTypeMethod", "n/a");
      return;
    }
    rec.fact("array.elementTypeMethod", defaultOk ? "default" : "override");
    if (!defaultOk)
      rec.note("The default resolveArrayElementType doesn't give the declared element"
               + " type; write one from the type names above.");
  }

  static String typeName(int type) {
    try {
      return JDBCType.valueOf(type).getName();
    } catch (IllegalArgumentException ex) {
      return "vendor " + type;
    }
  }
}
// vi: sw=2 ts=8
