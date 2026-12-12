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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.tools.dbsupport.DriverAdvice;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P7: column metadata, for {@code DbSupport.columnType} and
 * {@code columnInfo}. For each column type: the reported JDBC type, type
 * name, precision, scale, class name, the class getObject returns, and
 * the digits the default {@code ColumnInfo} derives, compared with the
 * declaration.
 * <p>
 * A reported type outside the declared type's family is a columnType
 * candidate. A getObject class outside {@code java.*} is an O2 candidate:
 * a value that needs a type map rather than a corrected type.
 */
public final class P7ColumnMetadata implements Check {
  /**
   * Per key: the accepted JDBC types, the literal to insert (a temporal is
   * "TYPE text"), the integer, fraction and significant digits ColumnInfo
   * should give (-1 for no limit, null for don't check).
   */
  private record Expect(Set<JDBCType> family, String literal, Integer intDigits,
                        Integer fracDigits, Integer sigDigits) {
    Expect(Set<JDBCType> family, String literal, Integer intDigits, Integer fracDigits) {
      this(family, literal, intDigits, fracDigits, -1);
    }
  }

  private static final Set<JDBCType> DECIMALS = Set.of(JDBCType.DECIMAL, JDBCType.NUMERIC);
  private static final Set<JDBCType> FLOATS = Set.of(JDBCType.FLOAT, JDBCType.REAL,
                                                     JDBCType.DOUBLE);

  private static final Map<String, Expect> EXPECT = new LinkedHashMap<>();

  static {
    EXPECT.put("dec52", new Expect(DECIMALS, "1.25", 3, 2));
    EXPECT.put("num102", new Expect(DECIMALS, "12345678.25", 8, 2));
    EXPECT.put("numeric", new Expect(DECIMALS, "123.456", null, null));
    // DECFLOAT(10): 10 significant digits, the decimal point anywhere.
    EXPECT.put("decfloat10", new Expect(DECIMALS, "2.25", -1, -1, 10));
    EXPECT.put("smallint", new Expect(Set.of(JDBCType.SMALLINT), "12", null, null));
    EXPECT.put("integer", new Expect(Set.of(JDBCType.INTEGER), "12", null, null));
    EXPECT.put("bigint", new Expect(Set.of(JDBCType.BIGINT), "12", null, null));
    EXPECT.put("float", new Expect(FLOATS, "1.5", null, null));
    EXPECT.put("real", new Expect(FLOATS, "1.5", null, null));
    EXPECT.put("double", new Expect(FLOATS, "1.5", null, null));
    EXPECT.put("date", new Expect(Set.of(JDBCType.DATE), "DATE 2026-11-23", null, null));
    EXPECT.put("time", new Expect(Set.of(JDBCType.TIME), "TIME 10:15:30", null, null));
    EXPECT.put("time1", new Expect(Set.of(JDBCType.TIME), "TIME 10:15:30.5", null, 1));
    EXPECT.put("time3", new Expect(Set.of(JDBCType.TIME), "TIME 10:15:30.123", null, 3));
    EXPECT.put("ts", new Expect(Set.of(JDBCType.TIMESTAMP), "TIMESTAMP 2026-11-23 10:15:30",
                                null, null));
    EXPECT.put("ts1", new Expect(Set.of(JDBCType.TIMESTAMP),
                                 "TIMESTAMP 2026-11-23 10:15:30.5", null, 1));
    EXPECT.put("ts6", new Expect(Set.of(JDBCType.TIMESTAMP),
                                 "TIMESTAMP 2026-11-23 10:15:30.123456", null, 6));
    EXPECT.put("vc5", new Expect(Set.of(JDBCType.VARCHAR, JDBCType.NVARCHAR), "'abc'",
                                 null, null));
    EXPECT.put("bool", new Expect(Set.of(JDBCType.BOOLEAN, JDBCType.BIT), "TRUE", null, null));
  }

  @Override
  public String id() {
    return "P7";
  }

  @Override
  public int version() {
    return 2;
  }

  @Override
  public String title() {
    return "Column metadata and digits";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    DbSupport base = new DbSupportBase(ctx.conn());
    List<String> typeCandidates = new ArrayList<>();
    List<String> o2Candidates = new ArrayList<>();
    List<String> digitMismatches = new ArrayList<>();
    boolean any = false;
    String lastAdvice = null;
    for (Map.Entry<String, Expect> e : EXPECT.entrySet()) {
      String key = e.getKey();
      Expect x = e.getValue();
      String table = ctx.table(key);
      if (table == null)
        continue;
      any = true;
      insertSample(ctx, rec, key, table, x.literal());
      String sql = "SELECT V FROM " + table;
      Map<String, Object> f = new LinkedHashMap<>();
      ProbeTables.Ready ready = ctx.tables().get(key);
      f.put("declared", ready.ddlType());
      ctx.log().detail(sql);
      try (Statement st = ctx.conn().createStatement();
           ResultSet rs = st.executeQuery(sql)) {
        ResultSetMetaData md = rs.getMetaData();
        int t = md.getColumnType(1);
        String jdbcType = P2ArrayElement.typeName(t);
        f.put("jdbcType", jdbcType);
        f.put("typeName", md.getColumnTypeName(1));
        f.put("precision", md.getPrecision(1));
        f.put("scale", md.getScale(1));
        f.put("columnClassName", md.getColumnClassName(1));
        boolean inFamily = false;
        try {
          inFamily = x.family().contains(JDBCType.valueOf(t));
        } catch (IllegalArgumentException ex) {
          // vendor type
        }
        if (!inFamily) {
          typeCandidates.add(key + ": declared " + ready.ddlType() + ", reported " + jdbcType
                             + " " + md.getColumnTypeName(1));
        }
        try {
          ColumnInfo ci = base.columnInfo(md, 1);
          f.put("integerDigits", ci.integerDigits().orElse(-1));
          f.put("fractionDigits", ci.fractionDigits().orElse(-1));
          f.put("significantDigits", ci.significantDigits().orElse(-1));
          if (x.intDigits() != null && !x.intDigits().equals(ci.integerDigits().orElse(-1))
              || x.fracDigits() != null
                 && !x.fracDigits().equals(ci.fractionDigits().orElse(-1))
              || x.sigDigits() != null
                 && !x.sigDigits().equals(ci.significantDigits().orElse(-1))) {
            digitMismatches.add(key + ": declared " + ready.ddlType()
                                + ", ColumnInfo digits (integer/fraction/significant) "
                                + ci.integerDigits().orElse(-1) + "/"
                                + ci.fractionDigits().orElse(-1) + "/"
                                + ci.significantDigits().orElse(-1) + " from precision "
                                + md.getPrecision(1) + ", scale " + md.getScale(1));
          }
        } catch (SQLException | RuntimeException ex) {
          f.put("columnInfo", ProbeContext.errorFact(ex));
        }
        if (rs.next()) {
          Object v = rs.getObject(1);
          String cls = v == null ? null : v.getClass().getName();
          f.put("getObjectClass", cls);
          if (cls != null && !cls.startsWith("java."))
            o2Candidates.add(key + ": getObject returns " + cls);
          String advice = DriverAdvice.forClass(cls);
          if (advice != null && !advice.equals(lastAdvice)) {
            rec.note(cls + ": " + advice + ".");
            lastAdvice = advice;
          }
        }
        rec.fact("column." + key, f);
        rec.tried(key, sql, f);
      } catch (SQLException ex) {
        ctx.failed(rec, key, sql, ex);
      }
    }
    if (!any) {
      rec.notApplicable("no value tables");
      return;
    }
    rec.fact("columnType.candidates", typeCandidates);
    rec.fact("columnInfo.digitMismatches", digitMismatches);
    rec.fact("o2.candidates", o2Candidates);
    if (!typeCandidates.isEmpty())
      rec.note("Reported types outside the declared family; review columnType.");
    if (!digitMismatches.isEmpty())
      rec.note("ColumnInfo's digits don't match the declaration; review columnInfo.");
    if (!o2Candidates.isEmpty())
      rec.note("O2 candidates: getObject returns vendor classes; a type map hook may be"
               + " needed.");
  }

  private static void insertSample(ProbeContext ctx, CheckRecord rec, String key, String table,
                                   String literal) {
    ctx.quietly("DELETE FROM " + table);
    int sp = literal.indexOf(' ');
    String sql = "INSERT INTO " + table + " (ID, V) VALUES (1, " + literal + ")";
    try {
      if (sp > 0 && Character.isLetter(literal.charAt(0)) && !literal.equals("TRUE"))
        Values.insertLiteral(ctx, table, 1, literal.substring(0, sp), literal.substring(sp + 1));
      else
        ctx.update(sql);
    } catch (SQLException ex) {
      if (literal.equals("TRUE")) {
        try {
          ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, 1)");
          return;
        } catch (SQLException ex2) {
          // fall through
        }
      }
      ctx.failed(rec, key + " sample", sql, ex);
    }
  }
}
// vi: sw=2 ts=8
