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

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import dev.visdb.seesaw.datasources.SqlConsumer;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.SqlErrors;
import dev.visdb.seesaw.tools.dbsupport.ToolLog;

/**
 * What a check works with: the connection, the database id, the tables,
 * the log; and small helpers that log the SQL they run.
 */
public final class ProbeContext {
  private final Connection conn;
  private final Connect connect;
  private final String dbId;
  private final ProbeTables tables;
  private final ToolLog log;

  /**
   * @param conn connection, in auto commit mode
   * @param connect how to open another connection, for a row set built
   *        from the URL
   * @param dbId database id, may be null
   * @param tables the tables
   * @param log log
   */
  public ProbeContext(Connection conn, Connect connect, String dbId, ProbeTables tables,
                      ToolLog log) {
    this.conn = conn;
    this.connect = connect;
    this.dbId = dbId;
    this.tables = tables;
    this.log = log;
  }

  /** @return the connection */
  public Connection conn() {
    return conn;
  }

  /** @return how to connect */
  public Connect connect() {
    return connect;
  }

  /** @return the database id, may be null */
  public String dbId() {
    return dbId;
  }

  /** @return the tables */
  public ProbeTables tables() {
    return tables;
  }

  /** @return the log */
  public ToolLog log() {
    return log;
  }

  /**
   * @param key a table key
   * @return the table's name, or null if it isn't there
   */
  public String table(String key) {
    ProbeTables.Ready r = tables.get(key);
    return r == null ? null : r.table();
  }

  /**
   * Run an update.
   * @param sql the SQL
   * @return the update count
   * @throws SQLException from the driver
   */
  public int update(String sql) throws SQLException {
    log.detail(sql);
    try (Statement st = conn.createStatement()) {
      return st.executeUpdate(sql);
    }
  }

  /**
   * Run an update, ignoring an error; for clean up.
   * @param sql the SQL
   */
  public void quietly(String sql) {
    try {
      update(sql);
    } catch (SQLException ex) {
      log.error(sql, ex);
    }
  }

  /**
   * Run a prepared update.
   * @param sql the SQL
   * @param setter sets the parameters
   * @return the update count
   * @throws SQLException from the driver
   */
  public int update(String sql, SqlConsumer<PreparedStatement> setter) throws SQLException {
    log.detail(sql);
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      setter.accept(ps);
      return ps.executeUpdate();
    }
  }

  /**
   * Read rows.
   * @param <T> row type
   * @param sql the query
   * @param row reads one row
   * @return the rows
   * @throws SQLException from the driver
   */
  public <T> List<T> query(String sql, RowReader<T> row) throws SQLException {
    log.detail(sql);
    List<T> l = new ArrayList<>();
    try (Statement st = conn.createStatement();
         ResultSet rs = st.executeQuery(sql)) {
      while (rs.next())
        l.add(row.read(rs));
    }
    return l;
  }

  /**
   * Read the first row.
   * @param <T> row type
   * @param sql the query
   * @param row reads the row
   * @return the row's value, or null if no rows
   * @throws SQLException from the driver
   */
  public <T> T first(String sql, RowReader<T> row) throws SQLException {
    List<T> l = query(sql, row);
    return l.isEmpty() ? null : l.get(0);
  }

  /**
   * Insert a temporal literal into {@code table (ID, V)}, trying the typed
   * literal ({@code TIME '...'}) and then a plain string ({@code '...'}).
   * @param table table
   * @param id the row's id
   * @param keyword TIME, TIMESTAMP or DATE
   * @param text the value's text
   * @return the SQL that worked
   * @throws SQLException the plain string's exception, if both fail
   */
  public String insertLiteral(String table, int id, String keyword, String text)
      throws SQLException {
    String typed = "INSERT INTO " + table + " (ID, V) VALUES (" + id + ", " + keyword + " '"
                   + text + "')";
    try {
      update(typed);
      return typed;
    } catch (SQLException ex) {
      log.error(typed, ex);
    }
    String plain = "INSERT INTO " + table + " (ID, V) VALUES (" + id + ", '" + text + "')";
    update(plain);
    return plain;
  }

  /**
   * The text of {@code V}, as getString returns it.
   * @param table table
   * @param id row id
   * @return the text, or null if no row or NULL
   * @throws SQLException from the driver
   */
  public String text(String table, int id) throws SQLException {
    return first("SELECT V FROM " + table + " WHERE ID = " + id, rs -> rs.getString(1));
  }

  /**
   * Log an exception and record it in the check's attempts.
   * @param rec the check
   * @param what what it was for
   * @param sql the SQL
   * @param ex the exception
   */
  public void failed(CheckRecord rec, String what, String sql, Throwable ex) {
    log.error(what + ": " + sql, ex);
    rec.failed(what, sql, ex);
  }

  /**
   * @param ex the exception
   * @return "error: " and its one line description
   */
  public static String errorFact(Throwable ex) {
    return "error: " + SqlErrors.oneLine(ex);
  }

  /**
   * Reads one row.
   * @param <T> what it reads
   */
  @FunctionalInterface
  public interface RowReader<T> {
    /**
     * @param rs on the row
     * @return the value
     * @throws SQLException from the driver
     */
    T read(ResultSet rs) throws SQLException;
  }
}
// vi: sw=2 ts=8
