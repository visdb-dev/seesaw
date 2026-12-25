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

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.SqlErrors;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * What the driver does with a row that's changed through a scroll
 * insensitive, updatable result set, the kind SeeSaw uses; shared by P11
 * and the verifier's V10 to V13. All of it is about the driver and the
 * database, not a DbSupport.
 * <p>
 * Each method fills {@code SSPROBE_ROWS} first. The connection must be in
 * auto commit mode, as SeeSaw needs.
 */
public final class RowUpdates {
  /** The Derby problems: an edit isn't committed, getRow is 0. */
  public static final String COMMIT_ISSUE = "https://github.com/visdb-dev/seesaw/issues/129";
  /** SeeSaw doesn't find the primary key. */
  public static final String KEY_ISSUE = "https://github.com/visdb-dev/seesaw/issues/141";
  /** SeeSaw takes the last row for an inserted row. */
  public static final String INSERT_ISSUE = "https://github.com/visdb-dev/seesaw/issues/142";

  /** The system property for {@link #WAIT_SECONDS}; the tests set it: {@value}. */
  static final String WAIT_PROPERTY = "seesaw.tools.lockWaitSeconds";
  /**
   * Seconds another connection gets to read a changed row. Some databases
   * would wait for a locked row much longer, or forever.
   */
  static final int WAIT_SECONDS = Math.max(1, Integer.getInteger(WAIT_PROPERTY, 10));

  /** A fact: the change was committed. */
  public static final String COMMITTED = "committed";
  /** A fact: getRow stayed right. */
  public static final String UNCHANGED = "unchanged";
  /** A fact: cancel gave the stored value back. */
  public static final String RESTORED = "restored";
  /** A fact: the inserted row is the last one. */
  public static final String LAST = "last";
  /** A fact: the inserted row follows the row that was current. */
  public static final String AFTER_CURRENT = "right after the current row";
  /** A fact: the inserted row isn't in the result set. */
  public static final String NOT_VISIBLE = "not visible";

  /** A fact: after insertRow the result set can't be scrolled; old HSQLDB. */
  public static final String NO_SCROLL = "in a result set that can't be scrolled any more";

  private static final int NEW_ID = 100;

  /** A change made through a result set. */
  public enum Change {
    /** updateRow() */
    UPDATE("updateRow"),
    /** insertRow() */
    INSERT("insertRow"),
    /** deleteRow() */
    DELETE("deleteRow");

    private final String method;

    Change(String method) {
      this.method = method;
    }

    /** @return the ResultSet method */
    public String method() {
      return method;
    }
  }

  /**
   * The primary key lookup.
   * @param catalog the first column's getCatalogName
   * @param schema its getSchemaName
   * @param table its getTableName
   * @param columns the key columns getPrimaryKeys gave for those names
   * @param anySchema the key columns with the catalog and schema null
   */
  public record Key(String catalog, String schema, String table, List<String> columns,
                    List<String> anySchema) {
    /** @return true if the key of SSPROBE_ROWS, ID, was found */
    public boolean found() {
      return columns.size() == 1 && columns.get(0).equalsIgnoreCase("ID");
    }

    /** @return the names the driver gave, for a message */
    public String names() {
      return "catalog " + quoted(catalog) + ", schema " + quoted(schema) + ", table "
             + quoted(table);
    }

    private static String quoted(String s) {
      return s == null ? "null" : "\"" + s + "\"";
    }
  }

  private RowUpdates() {
  }

  /** Not SELECT *; Oracle makes that read only. */
  private static String query(ProbeContext ctx) {
    return "SELECT ID, NAME FROM " + ctx.table("rows");
  }

  /**
   * @param ctx the probe
   * @return why these can't run on this database, or null if they can
   * @throws SQLException from the driver
   */
  public static String notApplicable(ProbeContext ctx) throws SQLException {
    if (ctx.table("rows") == null)
      return "no rows table";
    try (Statement st = statement(ctx.conn());
         ResultSet rs = st.executeQuery(query(ctx))) {
      if (rs.getType() == ResultSet.TYPE_FORWARD_ONLY
          || rs.getConcurrency() != ResultSet.CONCUR_UPDATABLE)
        return "the driver has no scroll insensitive, updatable result sets";
    }
    return null;
  }

  private static Statement statement(Connection conn) throws SQLException {
    return conn.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE, ResultSet.CONCUR_UPDATABLE);
  }

  /**
   * Another connection, for {@link #commit}, that sees the tables.
   * @param ctx the probe
   * @return the connection, in auto commit mode; the caller closes it
   * @throws SQLException it can't be opened, or doesn't see the tables,
   *         such as an H2 in-memory database without a name
   */
  public static Connection other(ProbeContext ctx) throws SQLException {
    if (ctx.connect() == null)
      throw new SQLException("not told how to open one");
    Connection other = ctx.connect().open();
    try (Statement st = other.createStatement()) {
      other.setAutoCommit(true);
      st.executeQuery("SELECT ID FROM " + ctx.table("rows") + " WHERE 1=0").close();
      return other;
    } catch (SQLException ex) {
      other.close();
      throw ex;
    }
  }

  /**
   * Change a row through a result set; does another connection see it at
   * once, while the result set is open?
   * @param ctx the probe
   * @param change the change
   * @return {@link #COMMITTED}, or "not committed: " and what the other
   *         connection saw
   * @throws SQLException the change failed, or there's no other
   *         connection; see {@link #other}
   */
  public static String commit(ProbeContext ctx, Change change) throws SQLException {
    ctx.tables().fillRows();
    String table = ctx.table("rows");
    String read = change == Change.INSERT
                  ? "SELECT NAME FROM " + table + " WHERE ID = " + NEW_ID
                  : "SELECT NAME FROM " + table + " WHERE ID = 2";
    String want = change == Change.DELETE ? null : "new";
    Connection other = other(ctx);
    FutureTask<String> reader = new FutureTask<>(() -> {
      try (Statement st = other.createStatement();
           ResultSet rs = st.executeQuery(read)) {
        return rs.next() ? rs.getString(1) : null;
      }
    });
    boolean locked = false;
    try {
      try (Statement st = statement(ctx.conn());
           ResultSet rs = st.executeQuery(query(ctx))) {
        ctx.log().detail(query(ctx) + "; " + change.method());
        change(rs, change);
        Thread t = new Thread(reader, "other connection");
        t.setDaemon(true);
        t.start();
        try {
          String got = await(ctx, reader);
          if (want == null ? got == null : want.equals(got))
            return COMMITTED;
          return "not committed: another connection "
                 + (got == null ? "doesn't see the row" : "reads '" + got + "'");
        } catch (TimeoutException ex) {
          locked = true;
          return "not committed: the row is locked, another connection waited "
                 + WAIT_SECONDS + " s to read it";
        }
      }
    } finally {
      // Closing the result set released the lock, or nothing will.
      if (locked)
        release(ctx, reader, other);
      other.close();
    }
  }

  private static void change(ResultSet rs, Change change) throws SQLException {
    if (change == Change.INSERT) {
      rs.absolute(1);
      insert(rs);
      return;
    }
    toId(rs, 2);
    if (change == Change.UPDATE) {
      rs.updateString(2, "new");
      rs.updateRow();
    } else {
      rs.deleteRow();
    }
  }

  private static void insert(ResultSet rs) throws SQLException {
    rs.moveToInsertRow();
    rs.updateInt(1, NEW_ID);
    rs.updateString(2, "new");
    rs.insertRow();
    rs.moveToCurrentRow();
  }

  private static void toId(ResultSet rs, int id) throws SQLException {
    rs.beforeFirst();
    while (rs.next()) {
      if (rs.getInt(1) == id)
        return;
    }
    throw new SQLException("no row with ID " + id);
  }

  /** The reader's result; says so on the console when it's slow. */
  private static String await(ProbeContext ctx, FutureTask<String> reader)
      throws SQLException, TimeoutException {
    try {
      try {
        return reader.get(1, TimeUnit.SECONDS);
      } catch (TimeoutException ex) {
        ctx.log().progress("  another connection is waiting to read the row; giving it "
                           + WAIT_SECONDS + " s");
        return reader.get(WAIT_SECONDS - 1, TimeUnit.SECONDS);
      }
    } catch (ExecutionException ex) {
      if (ex.getCause() instanceof SQLException sql)
        throw sql;
      throw new SQLException(ex.getCause());
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new SQLException("interrupted", ex);
    }
  }

  private static void release(ProbeContext ctx, FutureTask<String> reader, Connection other)
      throws SQLException {
    try {
      reader.get(WAIT_SECONDS, TimeUnit.SECONDS);
    } catch (TimeoutException ex) {
      other.abort(Runnable::run);
    } catch (ExecutionException ex) {
      ctx.log().error("read after the lock", ex);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }

  /**
   * Run another query on the same connection while on row 2.
   * @param ctx the probe
   * @return {@link #UNCHANGED}, or what getRow gives
   * @throws SQLException from the driver
   */
  public static String getRowAfterQuery(ProbeContext ctx) throws SQLException {
    ctx.tables().fillRows();
    try (Statement st = statement(ctx.conn());
         ResultSet rs = st.executeQuery(query(ctx))) {
      rs.absolute(2);
      ctx.query("SELECT COUNT(*) FROM " + ctx.table("rows"), r -> r.getInt(1));
      int row = rs.getRow();
      return row == 2 ? UNCHANGED : row + ", on row 2";
    }
  }

  /**
   * Edit a row, then cancelRowUpdates and refreshRow, as SeeSaw's undo does.
   * @param ctx the probe
   * @return {@link #RESTORED}, or the value it shows
   * @throws SQLException from the driver
   */
  public static String cancel(ProbeContext ctx) throws SQLException {
    ctx.tables().fillRows();
    try (Statement st = statement(ctx.conn());
         ResultSet rs = st.executeQuery(query(ctx))) {
      toId(rs, 2);
      rs.updateString(2, "edit");
      rs.cancelRowUpdates();
      rs.refreshRow();
      String got = rs.getString(2);
      return ProbeTables.ROW_NAMES.get(1).equals(got) ? RESTORED : "shows '" + got + "'";
    }
  }

  /**
   * Look up the primary key as SeeSaw does, see
   * SsUtils.getPrimaryKeyInfoForTable: getPrimaryKeys with the names the
   * result set's metadata gives.
   * @param ctx the probe
   * @return what was found
   * @throws SQLException from the driver
   */
  public static Key primaryKey(ProbeContext ctx) throws SQLException {
    try (Statement st = statement(ctx.conn());
         ResultSet rs = st.executeQuery(query(ctx))) {
      ResultSetMetaData md = rs.getMetaData();
      String catalog = md.getCatalogName(1);
      String schema = md.getSchemaName(1);
      String table = md.getTableName(1);
      boolean named = table != null && !table.isEmpty();
      return new Key(catalog, schema, table, keys(ctx, catalog, schema, table),
                     named ? keys(ctx, null, null, table) : List.of());
    }
  }

  private static List<String> keys(ProbeContext ctx, String catalog, String schema,
                                   String table) {
    List<String> l = new ArrayList<>();
    try {
      DatabaseMetaData md = ctx.conn().getMetaData();
      try (ResultSet rs = md.getPrimaryKeys(catalog, schema, table)) {
        while (rs.next())
          l.add(rs.getString("COLUMN_NAME"));
      }
    } catch (SQLException ex) {
      // Some drivers refuse an empty table name; SeeSaw finds no key then.
      ctx.log().error("getPrimaryKeys " + SqlErrors.oneLine(ex), ex);
    }
    return l;
  }

  /**
   * Insert a row while on row 1; where is it, without running the query
   * again?
   * @param ctx the probe
   * @return {@link #LAST}, {@link #AFTER_CURRENT}, {@link #NOT_VISIBLE},
   *         "row N of M", or {@link #NO_SCROLL} and the driver's message
   * @throws SQLException from the driver
   */
  public static String insertedRow(ProbeContext ctx) throws SQLException {
    ctx.tables().fillRows();
    try (Statement st = statement(ctx.conn());
         ResultSet rs = st.executeQuery(query(ctx))) {
      rs.absolute(1);
      insert(rs);
      List<Integer> ids = new ArrayList<>();
      try {
        rs.beforeFirst();
        while (rs.next())
          ids.add(rs.getInt(1));
      } catch (SQLException ex) {
        ctx.log().error("scroll after insertRow", ex);
        return NO_SCROLL + ": " + SqlErrors.oneLine(ex);
      }
      int at = ids.indexOf(NEW_ID);
      if (at < 0)
        return NOT_VISIBLE;
      if (at == ids.size() - 1)
        return LAST;
      return at == 1 ? AFTER_CURRENT : "row " + (at + 1) + " of " + ids.size();
    }
  }
}
// vi: sw=2 ts=8
