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

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The tables the probe and the verifier use, all named {@code SSPROBE_*}.
 * The tools can create them (the default), print the SQL for a DBA
 * ({@code --print-setup}), or use tables that already exist
 * ({@code --no-setup}).
 * <p>
 * Most tables are {@code SSPROBE_<KEY> (ID INTEGER PRIMARY KEY, V <type>)},
 * one column type each, so a type the database lacks costs one table and
 * not the run. Each spec has candidate DDL types, tried in order; the
 * first that works is used and recorded. Candidates differ only in
 * spelling (DOUBLE PRECISION or DOUBLE), never in meaning, except where
 * a database override puts its own type first (MySQL DATETIME for
 * TIMESTAMP).
 * <p>
 * Temporary tables are not used: a JdbcRowSet built from a URL opens its
 * own connection and wouldn't see them.
 */
public final class ProbeTables {
  /** Every table name starts with this: {@value}. */
  public static final String PREFIX = "SSPROBE_";

  /** The ordered rows table, for the row number and rowset checks. */
  public static final String ROWS = PREFIX + "ROWS";
  /** Same columns as ROWS, no primary key. */
  public static final String NOKEY = PREFIX + "NOKEY";
  /** A table with a generated key. */
  public static final String GEN = PREFIX + "GEN";
  /**
   * The rows of ROWS with a third column and an index on NAME, so a query
   * selecting only ID and NAME can be answered from the index, in name
   * order, while SELECT * reads the table.
   */
  public static final String IDX = PREFIX + "IDX";
  /** The index on IDX's NAME. */
  public static final String IDX_NAME = PREFIX + "IDX_NAME";
  private static final String IDX_COLUMNS
      = "ID INTEGER NOT NULL PRIMARY KEY, NAME VARCHAR(20), NOTE VARCHAR(20)";
  private static final String IDX_INDEX = "CREATE INDEX " + IDX_NAME + " ON " + IDX + " (NAME)";

  /**
   * The names in ROWS, by ID 1 to 6. Sorted by name, the IDs are
   * 4, 2, 6, 1, 5, 3; so the sorted position differs from the unordered one.
   */
  public static final List<String> ROW_NAMES = List.of("d", "b", "f", "a", "e", "c");

  /**
   * A value table spec.
   * @param key short key; the table is SSPROBE_KEY
   * @param candidates DDL types to try, in order
   */
  public record Spec(String key, List<String> candidates) {
    /** @return the table's name */
    public String table() {
      return PREFIX + key.toUpperCase(Locale.ROOT);
    }
  }

  /**
   * A table that's ready to use.
   * @param table its name
   * @param ddlType the column type it was created with, or "existing"
   */
  public record Ready(String table, String ddlType) {
  }

  /** The value table specs, by key. */
  public static final List<Spec> SPECS = List.of(
      spec("dec52", "DECIMAL(5,2)"),
      spec("num102", "NUMERIC(10,2)"),
      spec("numeric", "NUMERIC"),
      spec("decfloat10", "DECFLOAT(10)"),
      spec("smallint", "SMALLINT"),
      spec("integer", "INTEGER"),
      spec("bigint", "BIGINT"),
      spec("float", "FLOAT"),
      spec("real", "REAL"),
      spec("double", "DOUBLE PRECISION", "DOUBLE"),
      spec("date", "DATE"),
      spec("time", "TIME"),
      spec("time1", "TIME(1)"),
      spec("time3", "TIME(3)"),
      spec("ts", "TIMESTAMP"),
      spec("ts1", "TIMESTAMP(1)"),
      spec("ts6", "TIMESTAMP(6)"),
      spec("vc5", "VARCHAR(5)"),
      spec("vc5nn", "VARCHAR(5) NOT NULL"),
      spec("bool", "BOOLEAN", "BIT"),
      spec("intarr", "INTEGER ARRAY", "INTEGER[]"),
      spec("vcarr", "VARCHAR(10) ARRAY", "VARCHAR(10)[]", "VARCHAR[]"),
      spec("chararr", "CHAR(5) ARRAY", "CHAR(5)[]"),
      spec("decarr", "DECIMAL(10,2) ARRAY", "DECIMAL(10,2)[]"),
      spec("tsarr", "TIMESTAMP ARRAY", "TIMESTAMP[]"));

  /**
   * An array table and the element type it was declared with.
   * @param key the spec's key
   * @param expected the declared element type
   * @param accepted element types that also pass: the same Java class
   *        (the families of {@code DbCollection}), so SeeSaw reads the
   *        array the same way
   */
  public record ArrayCase(String key, JDBCType expected, Set<JDBCType> accepted) {
    /**
     * @param got an answer of resolveArrayElementType
     * @return true if it's the declared type or one in its family
     */
    public boolean matches(JDBCType got) {
      return got == expected || accepted.contains(got);
    }
  }

  private static final Set<JDBCType> CHARACTER
      = EnumSet.of(JDBCType.CHAR, JDBCType.VARCHAR, JDBCType.LONGVARCHAR,
                   JDBCType.NCHAR, JDBCType.NVARCHAR, JDBCType.LONGNVARCHAR);

  /** The array tables, in report order. */
  public static final List<ArrayCase> ARRAYS = List.of(
      new ArrayCase("intarr", JDBCType.INTEGER, Set.of()),
      new ArrayCase("vcarr", JDBCType.VARCHAR, CHARACTER),
      new ArrayCase("chararr", JDBCType.CHAR, CHARACTER),
      new ArrayCase("decarr", JDBCType.DECIMAL, EnumSet.of(JDBCType.NUMERIC)),
      new ArrayCase("tsarr", JDBCType.TIMESTAMP, Set.of()));

  /**
   * Database specific candidates, tried before the spec's own; by
   * database id, then key.
   */
  private static final Map<String, Map<String, List<String>>> OVERRIDES = Map.of(
      "mysql", Map.of("ts", List.of("DATETIME"),
                      "ts1", List.of("DATETIME(1)"),
                      "ts6", List.of("DATETIME(6)")),
      "mariadb", Map.of("ts", List.of("DATETIME"),
                        "ts1", List.of("DATETIME(1)"),
                        "ts6", List.of("DATETIME(6)")),
      "sqlserver", Map.of("ts", List.of("DATETIME2"),
                          "ts1", List.of("DATETIME2(1)"),
                          "ts6", List.of("DATETIME2(6)")),
      "oracle", Map.of("vc5", List.of("VARCHAR2(5)"),
                       "vc5nn", List.of("VARCHAR2(5) NOT NULL"),
                       "bool", List.of("BOOLEAN", "NUMBER(1)")));

  /** Ways to declare an auto generated key, tried in order. */
  public static final List<String> GENERATED_KEY_DDL = List.of(
      "ID INTEGER GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY",
      "ID SERIAL PRIMARY KEY",
      "ID INTEGER PRIMARY KEY AUTO_INCREMENT",
      "ID INT IDENTITY PRIMARY KEY",
      "ID INTEGER PRIMARY KEY AUTOINCREMENT");

  private static Spec spec(String key, String... candidates) {
    return new Spec(key, List.of(candidates));
  }

  private final Connection conn;
  private final String dbId;
  private final ToolLog log;
  private final Map<String, Ready> ready = new LinkedHashMap<>();
  private final Map<String, Object> setupFacts = new LinkedHashMap<>();

  /**
   * @param conn connection
   * @param dbId database id, may be null
   * @param log log
   */
  public ProbeTables(Connection conn, String dbId, ToolLog log) {
    this.conn = conn;
    this.dbId = dbId;
    this.log = log;
  }

  /**
   * @param dbId database id, may be null
   * @param spec the spec
   * @return the DDL types to try, overrides first
   */
  public static List<String> candidates(String dbId, Spec spec) {
    List<String> l = new ArrayList<>();
    Map<String, List<String>> o = dbId == null ? null : OVERRIDES.get(dbId);
    if (o != null && o.containsKey(spec.key()))
      l.addAll(o.get(spec.key()));
    for (String c : spec.candidates()) {
      if (!l.contains(c))
        l.add(c);
    }
    return l;
  }

  /**
   * @param key a spec's key
   * @return the table if it is ready, else null
   */
  public Ready get(String key) {
    return ready.get(key);
  }

  /** @return the ready tables by key, including "rows", "nokey", "gen", "idx" */
  public Map<String, Ready> ready() {
    return Collections.unmodifiableMap(ready);
  }

  /** @return what setup did, for facts.json */
  public Map<String, Object> setupFacts() {
    return setupFacts;
  }

  /**
   * Drop leftovers, create every table, and fill ROWS and NOKEY.
   * A table that can't be created is recorded, and checks that need it
   * report "not applicable".
   */
  public void create() {
    boolean ac = autoCommitOn();
    dropAll(false);
    createFixed(ROWS, "ID INTEGER NOT NULL PRIMARY KEY, NAME VARCHAR(20)", "rows");
    createFixed(NOKEY, "ID INTEGER, NAME VARCHAR(20)", "nokey");
    if (createFixed(IDX, IDX_COLUMNS, "idx"))
      createIndex();
    for (String ddl : GENERATED_KEY_DDL) {
      if (createFixed(GEN, ddl + ", NAME VARCHAR(20)", "gen"))
        break;
    }
    for (Spec spec : SPECS) {
      Map<String, Object> tried = new LinkedHashMap<>();
      for (String type : candidates(dbId, spec)) {
        String sql = "CREATE TABLE " + spec.table() + " (ID INTEGER NOT NULL PRIMARY KEY, V "
                     + type + ")";
        try (Statement st = conn.createStatement()) {
          log.detail(sql);
          st.executeUpdate(sql);
          ready.put(spec.key(), new Ready(spec.table(), type));
          tried.put(type, "created");
          break;
        } catch (SQLException ex) {
          log.error("create " + spec.table() + " " + type, ex);
          tried.put(type, SqlErrors.oneLine(ex));
        }
      }
      setupFacts.put(spec.key(), tried);
    }
    fillRows();
    restoreAutoCommit(ac);
  }

  /**
   * Use tables that already exist; one that's missing is recorded and its
   * checks are "not applicable".
   */
  public void useExisting() {
    find(ROWS, "rows");
    find(NOKEY, "nokey");
    find(GEN, "gen");
    find(IDX, "idx");
    for (Spec spec : SPECS)
      find(spec.table(), spec.key());
  }

  private void createIndex() {
    try (Statement st = conn.createStatement()) {
      log.detail(IDX_INDEX);
      st.executeUpdate(IDX_INDEX);
      setupFacts.put("idx.index", "NAME");
    } catch (SQLException ex) {
      // Without the index the table still works; the checks just can't
      // see an index's order.
      log.error("create index " + IDX_NAME, ex);
      setupFacts.put("idx.index", "failed: " + SqlErrors.oneLine(ex));
    }
  }

  private void find(String table, String key) {
    try (Statement st = conn.createStatement()) {
      st.executeQuery("SELECT * FROM " + table + " WHERE 1=0").close();
      ready.put(key, new Ready(table, "existing"));
      setupFacts.put(key, "existing");
    } catch (SQLException ex) {
      setupFacts.put(key, "missing: " + SqlErrors.oneLine(ex));
    }
  }

  private boolean createFixed(String table, String columns, String key) {
    String sql = "CREATE TABLE " + table + " (" + columns + ")";
    try (Statement st = conn.createStatement()) {
      log.detail(sql);
      st.executeUpdate(sql);
      ready.put(key, new Ready(table, columns));
      setupFacts.put(key, columns);
      return true;
    } catch (SQLException ex) {
      log.error("create " + table, ex);
      if (!setupFacts.containsKey(key))
        setupFacts.put(key, "failed: " + SqlErrors.oneLine(ex));
      return false;
    }
  }

  /** Put ROWS, NOKEY and IDX back to their six rows. */
  public void fillRows() {
    for (String table : List.of(ROWS, NOKEY, IDX)) {
      String key = table.equals(ROWS) ? "rows" : table.equals(NOKEY) ? "nokey" : "idx";
      if (!ready.containsKey(key))
        continue;
      try (Statement st = conn.createStatement()) {
        st.executeUpdate("DELETE FROM " + table);
        for (int i = 0; i < ROW_NAMES.size(); i++)
          st.executeUpdate(insertRow(table, i));
        if (!conn.getAutoCommit())
          conn.commit();
      } catch (SQLException ex) {
        log.error("fill " + table, ex);
      }
    }
  }

  /**
   * Drop every SSPROBE_ table, ignoring errors.
   * @param report if true, say which were dropped
   */
  public void dropAll(boolean report) {
    boolean ac = autoCommitOn();
    List<String> all = new ArrayList<>(List.of(ROWS, NOKEY, GEN, IDX));
    for (Spec spec : SPECS)
      all.add(spec.table());
    for (String table : all) {
      try (Statement st = conn.createStatement()) {
        st.executeUpdate("DROP TABLE " + table);
        if (report)
          log.progress("dropped " + table);
        else
          log.detail("dropped leftover " + table);
      } catch (SQLException ex) {
        // not there
      }
    }
    restoreAutoCommit(ac);
  }

  /**
   * Print the setup SQL, for a DBA to run by hand.
   * @param dbId database id, may be null
   * @param out where
   */
  public static void printSetup(String dbId, PrintStream out) {
    out.println("-- SeeSaw DbSupportProbe tables" + (dbId != null ? " for " + dbId : "") + ".");
    out.println("-- A statement that fails only makes its checks \"not applicable\".");
    out.println("-- Where an alternative type is listed, use it if the first fails.");
    out.println("-- Run the probe afterwards with --no-setup.");
    out.println();
    out.println("CREATE TABLE " + ROWS + " (ID INTEGER NOT NULL PRIMARY KEY, NAME VARCHAR(20));");
    out.println("CREATE TABLE " + NOKEY + " (ID INTEGER, NAME VARCHAR(20));");
    out.println("-- alternatives: " + String.join(" | ", GENERATED_KEY_DDL.subList(1,
        GENERATED_KEY_DDL.size())));
    out.println("CREATE TABLE " + GEN + " (" + GENERATED_KEY_DDL.get(0) + ", NAME VARCHAR(20));");
    out.println("CREATE TABLE " + IDX + " (" + IDX_COLUMNS + ");");
    out.println(IDX_INDEX + ";");
    for (Spec spec : SPECS) {
      List<String> c = candidates(dbId, spec);
      if (c.size() > 1)
        out.println("-- alternatives: " + String.join(" | ", c.subList(1, c.size())));
      out.println("CREATE TABLE " + spec.table() + " (ID INTEGER NOT NULL PRIMARY KEY, V "
                  + c.get(0) + ");");
    }
    out.println();
    for (String table : List.of(ROWS, NOKEY, IDX)) {
      for (int i = 0; i < ROW_NAMES.size(); i++)
        out.println(insertRow(table, i) + ";");
    }
    out.println("COMMIT;");
  }

  private static String insertRow(String table, int i) {
    return table.equals(IDX)
           ? "INSERT INTO " + table + " (ID, NAME, NOTE) VALUES (" + (i + 1) + ", '"
             + ROW_NAMES.get(i) + "', 'x')"
           : "INSERT INTO " + table + " (ID, NAME) VALUES (" + (i + 1) + ", '"
             + ROW_NAMES.get(i) + "')";
  }

  private boolean autoCommitOn() {
    try {
      boolean ac = conn.getAutoCommit();
      if (!ac)
        conn.setAutoCommit(true);
      return ac;
    } catch (SQLException ex) {
      return true;
    }
  }

  private void restoreAutoCommit(boolean ac) {
    try {
      if (!ac)
        conn.setAutoCommit(false);
    } catch (SQLException ex) {
      // leave it
    }
  }
}
// vi: sw=2 ts=8
