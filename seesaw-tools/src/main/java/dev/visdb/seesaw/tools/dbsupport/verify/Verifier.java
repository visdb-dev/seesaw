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
package dev.visdb.seesaw.tools.dbsupport.verify;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.KeyLookup;
import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.DriverAdvice;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables.ArrayCase;
import dev.visdb.seesaw.tools.dbsupport.SqlErrors;
import dev.visdb.seesaw.tools.dbsupport.ToolLog;
import dev.visdb.seesaw.tools.dbsupport.probe.Attention;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.Midnight;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.RowUpdates;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.RowUpdates.Change;

/**
 * Check a DbSupport's answers against the database. Every check runs; a
 * failure never stops the others. The checks depend only on the shared
 * {@code SSPROBE_} tables.
 * <p>
 * Use {@link #run(Connection, DbSupport)} in a test: it creates the tables,
 * runs every check, and drops the tables.
 */
public final class Verifier {
  /** A check's outcome. */
  public enum Status {
    /** the DbSupport's answer matches the database */
    PASS,
    /** it doesn't */
    FAIL,
    /**
     * a known problem in SeeSaw itself, with an open issue; the
     * DbSupport can't fix it, so it doesn't count as a failure
     */
    ISSUE,
    /** the database can't run the check, or the DbSupport doesn't answer */
    NA
  }

  /**
   * One check's result.
   * @param id the check's id, such as V3.TIME
   * @param method the DbSupport method checked
   * @param status pass, fail, n/a
   * @param detail what was compared, or why it's n/a
   */
  public record Result(String id, String method, Status status, String detail) {
  }

  private final ProbeContext ctx;
  private final DbSupport sup;
  private final List<Result> results = new ArrayList<>();

  private Verifier(ProbeContext ctx, DbSupport sup) {
    this.ctx = ctx;
    this.sup = sup;
  }

  /**
   * Create the tables, run every check, drop the tables. V10's commit
   * checks need a second connection, so they're n/a; see
   * {@link #run(Connection, DbSupport, Connect)}.
   * @param conn connection, in auto commit mode
   * @param dbSupport the DbSupport to check
   * @return the results
   * @throws SQLException if the metadata can't be read
   */
  public static List<Result> run(Connection conn, DbSupport dbSupport) throws SQLException {
    return run(conn, dbSupport, (Connect)null);
  }

  /**
   * Create the tables, run every check, drop the tables.
   * @param conn connection, in auto commit mode
   * @param dbSupport the DbSupport to check
   * @param connect how to open a second connection to the same database,
   *        or null
   * @return the results
   * @throws SQLException if the metadata can't be read
   */
  public static List<Result> run(Connection conn, DbSupport dbSupport, Connect connect)
      throws SQLException {
    String dbId = DbSupportFactory.databaseId(conn.getMetaData().getDatabaseProductName());
    try (ToolLog log = new ToolLog(null, null, false)) {
      ProbeTables tables = new ProbeTables(conn, dbId, log);
      tables.create();
      try {
        return run(conn, dbSupport, connect, tables, log);
      } finally {
        tables.dropAll(false);
      }
    } catch (java.io.IOException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /**
   * Run every check with tables that are ready.
   * @param conn connection, in auto commit mode
   * @param dbSupport the DbSupport to check
   * @param connect how to open a second connection, or null
   * @param tables the tables
   * @param log the log
   * @return the results
   */
  public static List<Result> run(Connection conn, DbSupport dbSupport, Connect connect,
                                 ProbeTables tables, ToolLog log) {
    String dbId = null;
    try {
      dbId = DbSupportFactory.databaseId(conn.getMetaData().getDatabaseProductName());
    } catch (SQLException ex) {
      // no id
    }
    Verifier v = new Verifier(new ProbeContext(conn, connect, dbId, tables, log), dbSupport);
    v.check("V1", "createRownumQuery", v::rownum);
    v.check("V2", "resolveArrayElementType", v::arrays);
    v.check("V3", "fractionRounding", v::rounding);
    v.check("V4", "supportsJavaTime", v::javaTime);
    v.check("V5", "emptyStringIsNull", v::emptyString);
    v.check("V6", "parseDateTime", v::parseDateTime);
    v.check("V7", "columnInfo", v::columnInfo);
    v.check("V8", "getObject", v::standardClasses);
    v.check("V9", "endOfDayRounding", v::endOfDay);
    v.check("V10", "commit", v::commit);
    v.check("V11", "cancelRowUpdates", v::cancel);
    v.check("V12", "tableColumn", v::primaryKey);
    v.check("V13", "insertRow", v::insertedRow);
    tables.fillRows();
    return v.results;
  }

  private interface Body {
    void run(String id, String method) throws Exception;
  }

  private void check(String id, String method, Body body) {
    ctx.log().progress(id + " " + method);
    int before = results.size();
    try {
      body.run(id, method);
    } catch (Exception ex) {
      ctx.log().error(id + " " + method, ex);
      add(id, method, Status.FAIL, "unexpected: " + SqlErrors.oneLine(ex));
    }
    for (Result r : results.subList(before, results.size()))
      ctx.log().progress("  " + r.status() + " " + r.id() + ": " + r.detail());
  }

  private void add(String id, String method, Status status, String detail) {
    results.add(new Result(id, method, status, detail));
  }

  // ---------------------------------------------------------------- V1

  private static final List<String> TRAILING = List.of(
      "", "ORDER BY NAME", "ORDER BY NAME, ID", "ORDER BY NAME DESC");

  private void rownum(String id, String method) throws SQLException {
    String table = ctx.table("rows");
    if (table == null) {
      add(id, method, Status.NA, "no rows table");
      return;
    }
    if (sup.createRownumQuery("ID, NAME", "RN", table, "") == null) {
      add(id, method, Status.NA, "returns null; SyncManager searches");
      return;
    }
    ctx.tables().fillRows();
    rownumCases(id, method, table, "");
    indexedCases(id, method, "");
    // Change the physical order, then check again.
    for (String t : new String[] {table, ctx.table("idx")}) {
      if (t == null)
        continue;
      String cols = t.equals(table) ? "(ID, NAME)" : "(ID, NAME, NOTE)";
      String extra = t.equals(table) ? "" : ", 'x'";
      ctx.update("DELETE FROM " + t + " WHERE ID = 2");
      ctx.update("INSERT INTO " + t + " " + cols + " VALUES (7, 'aa'" + extra + ")");
      ctx.update("INSERT INTO " + t + " " + cols + " VALUES (2, 'b'" + extra + ")");
    }
    rownumCases(id, method, table, " after delete and insert");
    indexedCases(id, method, " after delete and insert");
    syncManagerPath(id, method);
    ctx.tables().fillRows();
  }

  /**
   * Cases on a table with an index on NAME, selecting only indexed columns,
   * as a combo box does: ID and NAME, which a database can read from the
   * NAME index in name order (H2, MySQL), and ID alone, which it can read
   * from the key's index in key order (Derby).
   */
  private void indexedCases(String id, String method, String when) throws SQLException {
    String idx = ctx.table("idx");
    if (idx == null) {
      add(id, method, Status.NA, "indexed NAME" + when + ": no " + ProbeTables.IDX + " table");
      return;
    }
    rownumCases(id, method, idx, "ID, NAME", INDEXED_TRAILING, ", indexed NAME" + when);
    rownumCases(id, method, idx, "ID", INDEXED_TRAILING, ", ID only, indexed NAME" + when);
  }

  private static final List<String> INDEXED_TRAILING = List.of("", "ORDER BY NAME");

  private void rownumCases(String id, String method, String table, String when)
      throws SQLException {
    rownumCases(id, method, table, "ID, NAME", TRAILING, when);
  }

  private void rownumCases(String id, String method, String table, String cols,
                           List<String> trailings, String when) throws SQLException {
    Map<Integer, Integer> position = positions(table);
    for (String trailing : trailings) {
      String sql = sup.createRownumQuery(cols, "RN", table, trailing);
      String label = (trailing.isEmpty() ? "no trailing clause" : trailing) + when;
      try {
        List<int[]> rows = ctx.query(sql, rs -> new int[] {rs.getInt("ID"), rs.getInt("RN")});
        List<String> wrong = new ArrayList<>();
        for (int[] r : rows) {
          if (!Integer.valueOf(r[1]).equals(position.get(r[0])))
            wrong.add("ID " + r[0] + " RN " + r[1] + " position " + position.get(r[0]));
        }
        if (rows.size() != position.size())
          wrong.add(rows.size() + " rows, expected " + position.size());
        add(id, method, wrong.isEmpty() ? Status.PASS : Status.FAIL,
            label + (wrong.isEmpty() ? "" : ": " + wrong));
      } catch (SQLException ex) {
        ctx.log().error(sql, ex);
        add(id, method, Status.FAIL, label + ": " + SqlErrors.oneLine(ex));
      }
    }
  }

  private Map<Integer, Integer> positions(String table) throws SQLException {
    // SELECT *, as an application's main query: a database may answer
    // SELECT ID from the key's index, in key order (Derby does).
    List<Integer> ids = ctx.query("SELECT * FROM " + table, rs -> rs.getInt("ID"));
    Map<Integer, Integer> m = new HashMap<>();
    for (int i = 0; i < ids.size(); i++)
      m.put(ids.get(i), i + 1);
    return m;
  }

  /** What SyncManager does: absolute(rown) on the main query has the row's key. */
  private void syncManagerPath(String id, String method) throws SQLException {
    String table = ctx.table("rows");
    String sql = sup.createRownumQuery("ID, NAME", "RN", table, "ORDER BY NAME");
    List<int[]> combo = ctx.query(sql, rs -> new int[] {rs.getInt("ID"), rs.getInt("RN")});
    String main = "SELECT * FROM " + table;
    try (Statement st = ctx.conn().createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                                                   ResultSet.CONCUR_READ_ONLY);
         ResultSet rs = st.executeQuery(main)) {
      if (rs.getType() == ResultSet.TYPE_FORWARD_ONLY) {
        add(id, method, Status.NA, "SyncManager path: forward only result set");
        return;
      }
      int hits = 0;
      List<String> misses = new ArrayList<>();
      for (int[] c : combo) {
        if (rs.absolute(c[1]) && rs.getInt("ID") == c[0])
          hits++;
        else
          misses.add("ID " + c[0] + " at row " + c[1]);
      }
      add(id, method, misses.isEmpty() ? Status.PASS : Status.FAIL,
          "SyncManager path, absolute(rown) on " + main + ": " + hits + " of " + combo.size()
          + " hit" + (misses.isEmpty() ? "" : "; missed " + misses));
    }
  }

  // ---------------------------------------------------------------- V2

  private void arrays(String id, String method) throws SQLException {
    boolean any = false;
    for (ArrayCase ac : ProbeTables.ARRAYS) {
      String key = ac.key();
      String table = ctx.table(key);
      if (table == null)
        continue;
      JDBCType expected = ac.expected();
      try (Statement st = ctx.conn().createStatement();
           ResultSet rs = st.executeQuery("SELECT V FROM " + table + " WHERE 1=0")) {
        ResultSetMetaData md = rs.getMetaData();
        if (md.getColumnType(1) != java.sql.Types.ARRAY)
          continue;
        any = true;
        String label = expected.getName() + " array, type name \"" + md.getColumnTypeName(1)
                       + "\"";
        try {
          JDBCType got = sup.resolveArrayElementType(md, 1);
          boolean ok = ac.matches(got);
          add(id + "." + key, method, ok ? Status.PASS : Status.FAIL, label + ": " + got);
        } catch (RuntimeException ex) {
          add(id + "." + key, method, Status.FAIL, label + ": " + SqlErrors.oneLine(ex));
        }
      }
    }
    if (!any)
      add(id, method, Status.NA, "no ARRAY column");
  }

  // ---------------------------------------------------------------- V3

  private void rounding(String id, String method) throws SQLException {
    roundingCase(id + ".DECIMAL", method, "dec52", JDBCType.DECIMAL, 2, null,
                 List.of("1.005", "1.015", "-1.005", "1.006", "1.004"));
    roundingCase(id + ".TIME", method, "time1", JDBCType.TIME, 1, "TIME",
                 List.of("10:00:00.85", "10:00:00.95", "10:00:00.96", "10:00:00.94"));
    roundingCase(id + ".TIMESTAMP", method, "ts1", JDBCType.TIMESTAMP, 1, "TIMESTAMP",
                 List.of("2026-01-02 10:00:00.85", "2026-01-02 10:00:00.95",
                         "2026-01-02 10:00:00.96", "2026-01-02 10:00:00.94"));
  }

  private void roundingCase(String id, String method, String key, JDBCType type, int scale,
                            String keyword, List<String> values) throws SQLException {
    String table = ctx.table(key);
    if (table == null) {
      add(id, method, Status.NA, "no " + type + " column");
      return;
    }
    Optional<RoundingMode> mode = sup.fractionRounding(type);
    if (mode.isEmpty()) {
      add(id, method, Status.NA, "unknown (empty)");
      return;
    }
    ctx.update("DELETE FROM " + table);
    List<String> wrong = new ArrayList<>();
    for (int i = 0; i < values.size(); i++) {
      String v = values.get(i);
      int rid = i + 1;
      if (keyword == null)
        ctx.update("INSERT INTO " + table + " (ID, V) VALUES (" + rid + ", " + v + ")");
      else
        ctx.insertLiteral(table, rid, keyword, v);
      String text = ctx.text(table, rid);
      BigDecimal x = number(v, type);
      BigDecimal y = number(text, type);
      BigDecimal want = x.setScale(scale, mode.get());
      if (y == null || want.compareTo(y) != 0)
        wrong.add(v + " stored " + text + ", " + mode.get() + " gives " + text(want, type));
    }
    add(id, method, wrong.isEmpty() ? Status.PASS : Status.FAIL,
        mode.get() + (wrong.isEmpty() ? "" : ": " + wrong));
  }

  /** The inverse of {@link #number}, for messages. */
  private static String text(BigDecimal n, JDBCType type) {
    long seconds = n.setScale(0, RoundingMode.FLOOR).longValueExact();
    int nanos = n.subtract(BigDecimal.valueOf(seconds)).movePointRight(9).intValue();
    return switch (type) {
      case TIME -> seconds >= 86400 ? "24:00:00"
                                    : LocalTime.ofSecondOfDay(seconds).withNano(nanos).toString();
      case TIMESTAMP -> LocalDateTime.ofEpochSecond(seconds, nanos, ZoneOffset.UTC).toString()
          .replace('T', ' ');
      default -> n.toPlainString();
    };
  }

  /** DECIMAL as is; TIME as seconds of the day; TIMESTAMP as epoch seconds. */
  private static BigDecimal number(String text, JDBCType type) {
    if (text == null)
      return null;
    String t = text.strip();
    try {
      return switch (type) {
        case TIME -> {
          if (t.startsWith("24:00:00"))
            yield BigDecimal.valueOf(86400);
          LocalTime lt = LocalTime.parse(t);
          yield BigDecimal.valueOf(lt.toSecondOfDay()).add(BigDecimal.valueOf(lt.getNano(), 9));
        }
        case TIMESTAMP -> {
          LocalDateTime ldt = LocalDateTime.parse(t.replace(' ', 'T'));
          yield BigDecimal.valueOf(ldt.toEpochSecond(ZoneOffset.UTC))
              .add(BigDecimal.valueOf(ldt.getNano(), 9));
        }
        default -> new BigDecimal(t);
      };
    } catch (RuntimeException ex) {
      return null;
    }
  }

  // ---------------------------------------------------------------- V4

  private void javaTime(String id, String method) throws SQLException {
    boolean claim = sup.supportsJavaTime();
    Map<String, Object> values = Map.of("date", LocalDate.of(2026, 11, 23),
                                        "time", LocalTime.of(10, 15, 30),
                                        "ts", LocalDateTime.of(2026, 11, 23, 10, 15, 30));
    boolean any = false;
    List<String> failures = new ArrayList<>();
    for (String key : List.of("date", "time", "ts")) {
      String table = ctx.table(key);
      if (table == null)
        continue;
      any = true;
      Object v = values.get(key);
      ctx.update("DELETE FROM " + table);
      try {
        ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, ?)", ps -> ps.setObject(1, v));
        Object got = ctx.first("SELECT V FROM " + table + " WHERE ID = 1",
                               rs -> rs.getObject(1, v.getClass()));
        if (!v.equals(got))
          failures.add(key + " read back " + got);
      } catch (SQLException | RuntimeException ex) {
        failures.add(key + ": " + SqlErrors.oneLine(ex));
      }
    }
    if (!any) {
      add(id, method, Status.NA, "no DATE, TIME or TIMESTAMP column");
      return;
    }
    boolean works = failures.isEmpty();
    if (claim)
      add(id, method, works ? Status.PASS : Status.FAIL,
          "true" + (works ? "" : ", but " + failures));
    else
      add(id, method, Status.PASS, "false" + (works ? "; java.time works, true would be"
                                                      + " right too" : ""));
  }

  // ---------------------------------------------------------------- V5

  private void emptyString(String id, String method) throws SQLException {
    String table = ctx.table("vc5");
    if (table == null) {
      add(id, method, Status.NA, "no VARCHAR column");
      return;
    }
    ctx.update("DELETE FROM " + table);
    ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, ?)", ps -> ps.setString(1, ""));
    boolean isNull = ctx.text(table, 1) == null;
    boolean claim = sup.emptyStringIsNull();
    add(id, method, claim == isNull ? Status.PASS : Status.FAIL,
        claim + "; the database stores " + (isNull ? "NULL" : "''"));
  }

  // ---------------------------------------------------------------- V6

  private void parseDateTime(String id, String method) throws SQLException {
    String[][] cases = {
      {"date", "DATE", "2026-11-23", "2026-11-23"},
      {"time3", "TIME", "10:15:30.123", "10:15:30.123"},
      {"time", "TIME", "10:15:30", "10:15:30"},
      {"ts6", "TIMESTAMP", "2026-11-23 10:15:30.123456", "2026-11-23T10:15:30.123456"},
      {"ts", "TIMESTAMP", "2026-11-23 10:15:30", "2026-11-23T10:15:30"},
    };
    boolean any = false;
    for (String[] c : cases) {
      String table = ctx.table(c[0]);
      if (table == null)
        continue;
      any = true;
      ctx.update("DELETE FROM " + table);
      ctx.insertLiteral(table, 1, c[1], c[2]);
      String text = ctx.text(table, 1);
      Temporal t = sup.parseDateTime(text, JDBCType.valueOf(c[1]));
      boolean ok = t != null && t.toString().equals(c[3]);
      add(id + "." + c[0], method, ok ? Status.PASS : Status.FAIL,
          "\"" + text + "\" -> " + t + (ok ? "" : ", expected " + c[3]));
    }
    if (!any)
      add(id, method, Status.NA, "no DATE, TIME or TIMESTAMP column");
  }

  // ---------------------------------------------------------------- V7

  private void columnInfo(String id, String method) throws SQLException {
    // key, family, integer digits, fraction digits (null: don't check)
    Object[][] cases = {
      {"dec52", Set.of(JDBCType.DECIMAL, JDBCType.NUMERIC), 3, 2},
      {"num102", Set.of(JDBCType.DECIMAL, JDBCType.NUMERIC), 8, 2},
      {"time1", Set.of(JDBCType.TIME), null, 1},
      {"time3", Set.of(JDBCType.TIME), null, 3},
      {"ts1", Set.of(JDBCType.TIMESTAMP), null, 1},
      {"ts6", Set.of(JDBCType.TIMESTAMP), null, 6},
      {"date", Set.of(JDBCType.DATE, JDBCType.TIMESTAMP), null, null},
      {"bool", Set.of(JDBCType.BOOLEAN, JDBCType.BIT), null, null},
    };
    boolean any = false;
    for (Object[] c : cases) {
      String key = (String)c[0];
      String table = ctx.table(key);
      if (table == null)
        continue;
      any = true;
      String declared = ctx.tables().get(key).ddlType();
      if (key.equals("bool") && !declared.equalsIgnoreCase("BOOLEAN")) {
        // No BOOLEAN type, such as Oracle before 23: the stand-in, NUMBER(1),
        // is a number, and a DbSupport shouldn't call every one a boolean.
        add(id + "." + key, method, Status.NA, "no BOOLEAN type; the setup used " + declared);
        continue;
      }
      @SuppressWarnings("unchecked")
      Set<JDBCType> family = (Set<JDBCType>)c[1];
      try (Statement st = ctx.conn().createStatement();
           ResultSet rs = st.executeQuery("SELECT V FROM " + table + " WHERE 1=0")) {
        ColumnInfo ci = sup.columnInfo(rs.getMetaData(), 1);
        List<String> wrong = new ArrayList<>();
        if (!family.contains(ci.type()))
          wrong.add("type " + ci.type());
        if (c[2] != null && !c[2].equals(ci.integerDigits().orElse(-1)))
          wrong.add("integer digits " + ci.integerDigits().orElse(-1) + ", expected " + c[2]);
        if (c[3] != null && !c[3].equals(ci.fractionDigits().orElse(-1)))
          wrong.add("fraction digits " + ci.fractionDigits().orElse(-1) + ", expected " + c[3]);
        add(id + "." + key, method, wrong.isEmpty() ? Status.PASS : Status.FAIL,
            declared + ": " + (wrong.isEmpty() ? ci.toString() : String.join("; ", wrong)));
      }
    }
    if (!any)
      add(id, method, Status.NA, "no value tables");
  }

  // ---------------------------------------------------------------- V8

  /**
   * getObject returns java.* classes. A vendor class, such as Oracle's
   * oracle.sql.TIMESTAMP, breaks the code that reads a column with a plain
   * getObject: combo box key and display columns, SyncManager's key,
   * conflict values. The fix is the driver's configuration, the app's job;
   * the result says what to set where it's known.
   */
  private void standardClasses(String id, String method) throws SQLException {
    // key, a literal; a temporal is "TYPE text"
    String[][] cases = {
      {"dec52", "1.25"}, {"integer", "12"}, {"bigint", "12"}, {"double", "1.5"},
      {"date", "DATE 2026-11-23"}, {"time", "TIME 10:15:30"},
      {"ts", "TIMESTAMP 2026-11-23 10:15:30"}, {"ts6", "TIMESTAMP 2026-11-23 10:15:30.123456"},
      {"vc5", "'abc'"}, {"bool", "TRUE"},
    };
    boolean any = false;
    for (String[] c : cases) {
      String table = ctx.table(c[0]);
      if (table == null)
        continue;
      ctx.update("DELETE FROM " + table);
      String lit = c[1];
      int sp = lit.indexOf(' ');
      try {
        if (sp > 0 && Character.isLetter(lit.charAt(0)))
          ctx.insertLiteral(table, 1, lit.substring(0, sp), lit.substring(sp + 1));
        else
          ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, " + lit + ")");
      } catch (SQLException ex) {
        if (!lit.equals("TRUE"))
          throw ex;
        ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, 1)");
      }
      any = true;
      Object o = ctx.first("SELECT V FROM " + table + " WHERE ID = 1", rs -> rs.getObject(1));
      String cls = o == null ? null : o.getClass().getName();
      String declared = ctx.tables().get(c[0]).ddlType();
      if (cls == null || cls.startsWith("java.")) {
        add(id + "." + c[0], method, Status.PASS, declared + ": " + cls);
      } else {
        String advice = DriverAdvice.forClass(cls);
        add(id + "." + c[0], method, Status.FAIL, declared + ": " + cls
            + (advice != null ? "; " + advice : "; a vendor class"));
      }
    }
    if (!any)
      add(id, method, Status.NA, "no value tables");
  }

  // ---------------------------------------------------------------- V9

  /**
   * A TIME(1) and a TIMESTAMP(1) at 23:59:59.96 store what
   * endOfDayRounding says. If the insert fails, ERROR is right. For a
   * truncating database CLAMPS passes too; it stores the same value.
   */
  private void endOfDay(String id, String method) throws SQLException {
    endOfDayCase(id + ".TIME", method, "time1", JDBCType.TIME, Midnight.TIME);
    endOfDayCase(id + ".TIMESTAMP", method, "ts1", JDBCType.TIMESTAMP, Midnight.TIMESTAMP);
  }

  private void endOfDayCase(String id, String method, String key, JDBCType type,
                            String value) throws SQLException {
    String table = ctx.table(key);
    if (table == null) {
      add(id, method, Status.NA, "no " + type + "(1) column");
      return;
    }
    Optional<EndOfDay> claim = sup.endOfDayRounding(type);
    if (claim.isEmpty()) {
      add(id, method, Status.NA, "unknown (empty)");
      return;
    }
    ctx.update("DELETE FROM " + table);
    String fact;
    try {
      ctx.insertLiteral(table, 1, type.getName(), value);
      String got = ctx.text(table, 1);
      // No rounding mode: 23:59:59.9 reads as clamps, which a truncating
      // database also stores.
      fact = type == JDBCType.TIME ? Midnight.time(got, null) : Midnight.timestamp(got, null);
    } catch (SQLException ex) {
      fact = ProbeContext.errorFact(ex);
    }
    EndOfDay stored = Midnight.endOfDay(fact);
    add(id, method, stored == claim.get() ? Status.PASS : Status.FAIL,
        "claims " + claim.get() + "; " + value + " " + fact);
  }

  // ---------------------------------------------------------------- V10

  /** True, and an n/a result, if the driver's result sets can't do V10 to V13. */
  private boolean cantUpdateRows(String id, String method) throws SQLException {
    String why = RowUpdates.notApplicable(ctx);
    if (why != null)
      add(id, method, Status.NA, why);
    return why != null;
  }

  /**
   * With auto commit on, another connection sees a change made through a
   * result set at once; and getRow survives another query. This checks the
   * driver, not the DbSupport.
   */
  private void commit(String id, String method) throws SQLException {
    if (cantUpdateRows(id, method))
      return;
    String noOther = null;
    try {
      RowUpdates.other(ctx).close();
    } catch (SQLException ex) {
      ctx.log().error("second connection", ex);
      noOther = "no second connection that sees the tables: " + SqlErrors.oneLine(ex);
    }
    for (Change c : Change.values()) {
      if (noOther != null) {
        add(id + "." + c.method(), c.method(), Status.NA, noOther);
        continue;
      }
      driverCase(id + "." + c.method(), c.method(), "auto commit on: ", RowUpdates.COMMITTED,
                 "; edits can be lost, see " + RowUpdates.COMMIT_ISSUE,
                 () -> RowUpdates.commit(ctx, c));
    }
    driverCase(id + ".getRow", "getRow", "auto commit on, after another query: ",
               RowUpdates.UNCHANGED,
               "; SeeSaw takes 0 for no row and writes nothing, see " + RowUpdates.COMMIT_ISSUE,
               () -> RowUpdates.getRowAfterQuery(ctx));
  }

  private interface DriverFact {
    String get() throws SQLException;
  }

  /** Pass if the fact is the right one; an exception fails this case only. */
  private void driverCase(String id, String method, String label, String right, String advice,
                          DriverFact fact) {
    String got;
    try {
      got = fact.get();
    } catch (SQLException | RuntimeException ex) {
      ctx.log().error(id + " " + method, ex);
      got = SqlErrors.oneLine(ex);
    }
    boolean ok = right.equals(got);
    add(id, method, ok ? Status.PASS : Status.FAIL, label + got + (ok ? "" : advice));
  }

  // ---------------------------------------------------------------- V11

  /** SeeSaw's undo: cancelRowUpdates and refreshRow give the stored value. */
  private void cancel(String id, String method) throws SQLException {
    if (cantUpdateRows(id, method))
      return;
    driverCase(id, method, "then refreshRow: ", RowUpdates.RESTORED,
               "; SeeSaw's undo doesn't work, see " + Attention.README_URL + "#fix-cancel-an-edit",
               () -> RowUpdates.cancel(ctx));
  }

  // ---------------------------------------------------------------- V12

  /**
   * The primary key, looked up as SeeSaw does, with the DbSupport's
   * tableColumn; with the table's name if reportsTableNames is false, as an
   * application must then give it.
   */
  private void primaryKey(String id, String method) throws SQLException {
    if (cantUpdateRows(id, method))
      return;
    String table = ctx.table("rows");
    String query = "SELECT NAME, ID FROM " + table;
    boolean reported = sup.reportsTableNames();
    KeyLookup lookup;
    try (Statement st = ctx.conn().createStatement();
         ResultSet rs = st.executeQuery(query)) {
      lookup = KeyLookup.find(sup, rs.getMetaData(), reported ? List.of() : List.of(table), query);
    }
    boolean ok = lookup.keyColumns().equals(List.of(2));
    String with = reported ? "" : "given the table's name: ";
    add(id, method, ok ? Status.PASS : Status.FAIL, with + lookup.description()
        + (ok ? "" : "; the key is ID, so key fields can be edited; see "
                     + Attention.README_URL + "#fix-primary-key"));
  }

  // ---------------------------------------------------------------- V13

  /**
   * Where an inserted row is before the query runs again; SeeSaw goes to
   * the last row. Not visible passes if the metadata says so, because
   * DbOpsBase then runs the query again. An ISSUE, not a failure: SeeSaw
   * should look for the row.
   */
  private void insertedRow(String id, String method) throws SQLException {
    if (cantUpdateRows(id, method))
      return;
    String where = RowUpdates.insertedRow(ctx);
    boolean claimsVisible = ctx.conn().getMetaData()
        .ownInsertsAreVisible(ResultSet.TYPE_SCROLL_INSENSITIVE);
    String detail = "an inserted row is " + where + "; ownInsertsAreVisible is " + claimsVisible;
    if (where.equals(RowUpdates.LAST))
      add(id, method, Status.PASS, detail);
    else if (where.equals(RowUpdates.NOT_VISIBLE) && !claimsVisible)
      add(id, method, Status.PASS, detail + ", so DbOpsBase runs the query again");
    else
      add(id, method, Status.ISSUE, detail + "; SeeSaw goes to the last row"
          + (claimsVisible ? "" : ", which goes wrong unless DbOps runs the query again")
          + ", see " + RowUpdates.INSERT_ISSUE);
  }
}
// vi: sw=2 ts=8
