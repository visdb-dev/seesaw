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

import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P10: the other differences: empty string as NULL, too long text,
 * integer and decimal overflow, text length in characters or bytes,
 * boolean column type, an updatable result set without a primary key,
 * generated keys, case-insensitive comparison, and row limit syntax.
 */
public final class P10Extras implements Check {
  @Override
  public String id() {
    return "P10";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Other differences";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    emptyString(ctx, rec);
    store(ctx, rec, "text.tooLong", "vc5", "'abcdefgh'", "abcdefgh");
    store(ctx, rec, "number.smallintOverflow", "smallint", "40000", "40000");
    store(ctx, rec, "number.decimalOverflow", "dec52", "12345.67", "12345.67");
    lengthUnit(ctx, rec);
    bool(ctx, rec);
    noKey(ctx, rec);
    generatedKeys(ctx, rec);
    caseInsensitive(ctx, rec);
    limits(ctx, rec);
  }

  private void emptyString(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("vc5");
    if (table == null) {
      rec.fact("text.emptyStringIsNull", null);
      return;
    }
    ctx.update("DELETE FROM " + table);
    String sql = "INSERT INTO " + table + " (ID, V) VALUES (1, ?) -- setString(\"\")";
    try {
      ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, ?)", ps -> ps.setString(1, ""));
      String got = Values.text(ctx, table, 1);
      rec.fact("text.emptyStringIsNull", got == null);
      rec.tried("empty string", sql, got == null ? "NULL" : "'" + got + "'");
    } catch (SQLException ex) {
      ctx.failed(rec, "empty string", sql, ex);
      rec.fact("text.emptyStringIsNull", ProbeContext.errorFact(ex));
    }
    String nn = ctx.table("vc5nn");
    if (nn != null) {
      ctx.update("DELETE FROM " + nn);
      String sql2 = "INSERT INTO " + nn + " (ID, V) VALUES (1, '')";
      try {
        ctx.update(sql2);
        rec.fact("text.emptyStringNotNullColumn", "accepted");
      } catch (SQLException ex) {
        ctx.failed(rec, "empty string, NOT NULL", sql2, ex);
        rec.fact("text.emptyStringNotNullColumn", ProbeContext.errorFact(ex));
      }
    }
  }

  /** Write a value that doesn't fit; "error", "keeps" or "stores X". */
  private void store(ProbeContext ctx, CheckRecord rec, String fact, String key, String literal,
                     String asWritten) throws SQLException {
    String table = ctx.table(key);
    if (table == null) {
      rec.fact(fact, "n/a");
      return;
    }
    ctx.update("DELETE FROM " + table);
    String sql = "INSERT INTO " + table + " (ID, V) VALUES (1, " + literal + ")";
    try {
      ctx.update(sql);
      String got = Values.text(ctx, table, 1);
      String r = got == null ? "stores NULL"
                 : got.strip().equals(asWritten) ? "keeps all of it" : "stores " + got.strip();
      rec.fact(fact, r);
      rec.tried(fact, sql, got);
    } catch (SQLException ex) {
      ctx.failed(rec, fact, sql, ex);
      rec.fact(fact, ProbeContext.errorFact(ex));
    }
  }

  private void lengthUnit(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("vc5");
    if (table == null) {
      rec.fact("text.lengthUnit", "n/a");
      return;
    }
    ctx.update("DELETE FROM " + table);
    String five = "ééééé";
    String sql = "INSERT INTO " + table + " (ID, V) VALUES (1, ?) -- 5 characters, 10 UTF-8 bytes";
    try {
      ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, ?)", ps -> ps.setString(1, five));
      String got = Values.text(ctx, table, 1);
      rec.fact("text.lengthUnit", five.equals(got) ? "characters"
                                  : "unknown: stored " + got);
      rec.tried("length unit", sql, got);
    } catch (SQLException ex) {
      ctx.failed(rec, "length unit", sql, ex);
      rec.fact("text.lengthUnit", "bytes? " + ProbeContext.errorFact(ex));
    }
  }

  private void bool(ProbeContext ctx, CheckRecord rec) {
    ProbeTables.Ready r = ctx.tables().get("bool");
    if (r == null) {
      rec.fact("boolean.column", "n/a");
      return;
    }
    String sql = "SELECT V FROM " + r.table() + " WHERE 1=0";
    try {
      String[] t = typeOf(ctx, sql);
      Map<String, Object> f = new LinkedHashMap<>();
      f.put("declared", r.ddlType());
      f.put("jdbcType", t[0]);
      f.put("typeName", t[1]);
      rec.fact("boolean.column", f);
    } catch (SQLException ex) {
      ctx.failed(rec, "boolean", sql, ex);
    }
  }

  private static String[] typeOf(ProbeContext ctx, String sql) throws SQLException {
    ctx.log().detail(sql);
    try (Statement st = ctx.conn().createStatement();
         ResultSet rs = st.executeQuery(sql)) {
      return new String[] {P2ArrayElement.typeName(rs.getMetaData().getColumnType(1)),
                           rs.getMetaData().getColumnTypeName(1)};
    }
  }

  private void noKey(ProbeContext ctx, CheckRecord rec) {
    String table = ctx.table("nokey");
    if (table == null) {
      rec.fact("rowset.updatableWithoutKey", "n/a");
      return;
    }
    String sql = "SELECT ID, NAME FROM " + table;
    ctx.log().detail(sql);
    try (Statement st = ctx.conn().createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                                                   ResultSet.CONCUR_UPDATABLE);
         ResultSet rs = st.executeQuery(sql)) {
      if (rs.getConcurrency() != ResultSet.CONCUR_UPDATABLE) {
        rec.fact("rowset.updatableWithoutKey", false);
        rec.tried("updatable without a key", sql, "driver gave a read only result set");
        return;
      }
      rs.next();
      rs.updateString(2, "nk");
      rs.updateRow();
      rec.fact("rowset.updatableWithoutKey", true);
      rec.tried("updatable without a key", sql, "updateRow worked");
    } catch (SQLException ex) {
      ctx.failed(rec, "updatable without a key", sql, ex);
      rec.fact("rowset.updatableWithoutKey", false);
    } finally {
      ctx.tables().fillRows();
    }
  }

  private void generatedKeys(ProbeContext ctx, CheckRecord rec) {
    ProbeTables.Ready r = ctx.tables().get("gen");
    if (r == null) {
      rec.fact("generatedKeys", "n/a: no generated key column");
      return;
    }
    String sql = "INSERT INTO " + r.table() + " (NAME) VALUES ('g')";
    ctx.log().detail(sql);
    try (PreparedStatement ps = ctx.conn().prepareStatement(sql,
                                                            Statement.RETURN_GENERATED_KEYS)) {
      ps.executeUpdate();
      try (ResultSet keys = ps.getGeneratedKeys()) {
        Object k = keys.next() ? keys.getObject(1) : null;
        rec.fact("generatedKeys", k != null ? "getGeneratedKeys" : "no key returned");
        rec.tried("generated keys", sql + " -- " + r.ddlType(), String.valueOf(k));
      }
    } catch (SQLException ex) {
      ctx.failed(rec, "generated keys", sql, ex);
      rec.fact("generatedKeys", ProbeContext.errorFact(ex));
    }
    rec.fact("generatedKeys.ddl", r.ddlType());
  }

  private void caseInsensitive(ProbeContext ctx, CheckRecord rec) {
    String table = ctx.table("rows");
    if (table == null)
      return;
    String sql = "SELECT COUNT(*) FROM " + table + " WHERE NAME = 'D'";
    try {
      Integer n = ctx.first(sql, rs -> rs.getInt(1));
      rec.fact("compare.caseInsensitive", n != null && n > 0);
      rec.tried("case-insensitive =", sql, n);
    } catch (SQLException ex) {
      ctx.failed(rec, "case-insensitive =", sql, ex);
    }
  }

  private void limits(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("rows");
    if (table == null)
      return;
    Map<String, String> forms = new LinkedHashMap<>();
    forms.put("FETCH FIRST", "SELECT ID FROM " + table + " ORDER BY ID FETCH FIRST 2 ROWS ONLY");
    forms.put("LIMIT", "SELECT ID FROM " + table + " ORDER BY ID LIMIT 2");
    forms.put("TOP", "SELECT TOP 2 ID FROM " + table + " ORDER BY ID");
    Map<String, Object> r = new LinkedHashMap<>();
    for (Map.Entry<String, String> e : forms.entrySet()) {
      try {
        int n = ctx.query(e.getValue(), rs -> rs.getInt(1)).size();
        r.put(e.getKey(), n == 2 ? "works" : "returned " + n + " rows");
      } catch (SQLException ex) {
        ctx.log().error(e.getValue(), ex);
        r.put(e.getKey(), ProbeContext.errorFact(ex));
      }
    }
    rec.fact("limit.forms", r);
    DatabaseMetaData md = ctx.conn().getMetaData();
    rec.fact("resultset.scrollInsensitive",
             md.supportsResultSetType(ResultSet.TYPE_SCROLL_INSENSITIVE));
  }
}
// vi: sw=2 ts=8
