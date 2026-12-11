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
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P2: ARRAY element type for {@code DbSupport.resolveArrayElementType}.
 * Compares the default and the H2 style ("INTEGER ARRAY") answers with
 * the declared element type.
 */
public final class P2ArrayElement implements Check {
  private static final Map<String, JDBCType> EXPECTED = Map.of(
      "intarr", JDBCType.INTEGER,
      "vcarr", JDBCType.VARCHAR);

  @Override
  public String id() {
    return "P2";
  }

  @Override
  public String title() {
    return "Array element type";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    DbSupport base = new DbSupportBase(ctx.conn());
    DbSupport h2 = new H2DbSupport(ctx.conn());
    boolean any = false;
    boolean defaultOk = true;
    boolean h2Ok = true;
    for (String key : new String[] {"intarr", "vcarr"}) {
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
        f.put("expected", EXPECTED.get(key).getName());
        if (md.getColumnType(1) != java.sql.Types.ARRAY) {
          f.put("default", "not reported as ARRAY");
          rec.fact("array." + key, f);
          continue;
        }
        any = true;
        String d = answer(base, md);
        String h = answer(h2, md);
        f.put("default", d);
        f.put("h2Style", h);
        defaultOk &= sameFamily(d, EXPECTED.get(key));
        h2Ok &= sameFamily(h, EXPECTED.get(key));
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
    rec.fact("array.elementTypeMethod", defaultOk ? "default" : h2Ok ? "h2Style" : "neither");
    if (!defaultOk && !h2Ok)
      rec.note("Neither the default nor the H2 style resolveArrayElementType gives the"
               + " declared element type; write one from the type names above.");
  }

  private static boolean sameFamily(String got, JDBCType expected) {
    if (got.equals(expected.getName()))
      return true;
    return expected == JDBCType.VARCHAR
           && (got.equals("NVARCHAR") || got.equals("CHAR") || got.equals("LONGVARCHAR"));
  }

  private static String answer(DbSupport sup, ResultSetMetaData md) {
    try {
      return sup.resolveArrayElementType(md, 1).getName();
    } catch (SQLException | RuntimeException ex) {
      return ProbeContext.errorFact(ex);
    }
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
