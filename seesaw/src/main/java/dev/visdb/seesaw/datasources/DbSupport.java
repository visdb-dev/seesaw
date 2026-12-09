/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2024-2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/

package dev.visdb.seesaw.datasources;

import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.Temporal;
import java.util.Locale;

import javax.sql.RowSet;

import dev.visdb.seesaw.SsDbComboBox2;
import dev.visdb.seesaw.datasources.RowSetOps.DbUpdate;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsComponent;

import static dev.visdb.seesaw.datasources.JdbcDataTypeConversionTables.vendorTypeMap;

/**
 * Database specific operations and access mechanisms.
 * An implementation manages and uses a {@code sharedConnection},
 * See {@link dev.visdb.seesaw.utils.SsUtils#dbSupport()} for best access method.
 */
// This needs work, clean up. It evolved as someplace to put stuff that
// shouldn't be in mainline code; and it provides a way to find out where those
// places are.
// TODO: Get rid of the RowSet param since only one database.
//       But then getConnection still needs way to determine DataSource or URL.
public interface DbSupport {
  /**
   * Return an open connection for quick use that
   * connects to the database where the row set comes from.
   * <em>Do not close</em> the returned connection after use.
   * Using this to create a ResultSet/JdbcRowSet that stays open
   * is <em>not quick</em>.
   *
   * @return connection, may be null
   * @throws java.sql.SQLException
   */
  Connection getSharedConnection() throws SQLException;

  // NOT USED
  // /**
  //  * Return a connection to the {@code RowSet}'s database using information
  //  * from the {@code RowSet} to get the connection; <em>close when finished</em>.
  //  * Tries {@code RowSet}'s DataSource then url.
  //  * @param rs row set from target database
  //  * @return connection
  //  * @throws java.sql.SQLException
  //  */
  // Connection getConnection(RowSet rs) throws SQLException;

  /**
   * Create a query that contains, for each row, its row number in the main
   * RowSet's query, which has no ORDER BY.
   * When used in conjunction with a {@link SsDbComboBox2} which is acting as
   * a combobox navigator, the row number is used to avoid sequential
   * searches in {@link dev.visdb.seesaw.utils.SyncManager}.
   * For example, the main RowSet runs {@code SELECT * FROM part_data},
   * and the combo box lists the parts by name: {@snippet lang="java":
   * sup.createRownumQuery("part_id, part_name",
   *                       "rown",
   *                       "part_data",
   *                       "ORDER BY part_name");
   * }
   * Each combo box item carries {@code rown}, the row's position in the
   * <em>unordered</em> main query, not its position in the sorted list.
   * SyncManager moves the main RowSet to {@code absolute(rown)}, and only
   * searches if that row doesn't have the key.
   * <p>
   * The number must be assigned <em>before</em> the ORDER BY. H2's
   * {@code ROWNUM()}, MariaDB's {@code ROWNUM()} and Oracle's {@code ROWNUM}
   * do that; the {@code H2} {@code DbSupport} returns {@snippet :
   * SELECT part_id, part_name, ROWNUM() AS rown
   * FROM part_data
   * ORDER BY part_name;
   * }
   * {@code ROW_NUMBER() OVER (ORDER BY ...)} gives the sorted
   * position, which is wrong here. A portable form numbers rows in an
   * unordered subquery and sorts outside it: {@snippet :
   * SELECT * FROM (
   *     SELECT part_id, part_name, ROW_NUMBER() OVER () AS rown FROM part_data
   *   ) q
   * ORDER BY part_name
   * }
   * SQL Server needs {@code OVER (ORDER BY (SELECT NULL))}.
   * <p>
   * No form guarantees that two separate unordered queries return rows in
   * the same order; that's why SyncManager treats the number as a guess.
   * <p>
   * If {@code trailingClause} has a WHERE, the main RowSet's query must have
   * the same WHERE, or the numbers won't match its rows.
   *
   * @param selectColumns columns for the combo box, could be "*"
   * @param rownumberColumn name for the row number column
   * @param tableName the table the main RowSet selects from
   * @param trailingClause for example "ORDER BY part_name"
   * @return the query, or null if not supported; the combo box then
   *         uses its own order and SyncManager searches
   */
  // Mariadb: ROWNUM(), oracle has ROWNUM.
  default String createRownumQuery(String selectColumns, String rownumberColumn, String tableName,
                                   String trailingClause) {
    return null;
  }

  /**
   * Parse the database's text for a DATE, TIME or TIMESTAMP value, as from
   * {@code ResultSet.getString}. Used when a java.time value can't be read
   * directly; the text keeps what a java.sql value can lose: all of the
   * fraction of a second, a time in the JVM's DST gap, and dates before 1582.
   * <p>
   * This default expects ISO: {@code 2026-11-23}, {@code 10:15:30.123456},
   * {@code 2026-11-23 10:15:30.123456}, with a space or a {@code T}.
   * Override for a database whose text is not ISO.
   * @param text the database's text, not null
   * @param jdbcType DATE, TIME or TIMESTAMP
   * @return LocalDate, LocalTime or LocalDateTime; null if it can't parse
   */
  default Temporal parseDateTime(String text, JDBCType jdbcType) {
    return parseIsoDateTime(text, jdbcType);
  }

  /**
   * The default {@link #parseDateTime(String, JDBCType)}, ISO text.
   * @param text the database's text
   * @param jdbcType DATE, TIME or TIMESTAMP
   * @return LocalDate, LocalTime or LocalDateTime; null if it can't parse
   */
  static Temporal parseIsoDateTime(String text, JDBCType jdbcType) {
    if (text == null)
      return null;
    try {
      return switch (jdbcType) {
        case DATE -> LocalDate.parse(text.trim());
        case TIME -> LocalTime.parse(text.trim());
        case TIMESTAMP -> LocalDateTime.parse(text.trim().replace(' ', 'T'));
        default -> null;
      };
    } catch (DateTimeParseException ex) {
      return null;
    }
  }

  /**
   * Examine the specified JDBCType.ARRAY's columns metadata,
   * and return the array's element type.
   * See {@link H2DbSupport} for a database specific
   * example that should also work with HSQLDB and DuckDB.
   * Best to provide a DB specific implementation.
   * <p>
   * This default implementation is based on Google search AI. The AI claims
   * this works with PostgreSQL, H2, HSQLDB, ClickHouse, MySQL/TiDB, Oracle,
   * DuckDB, and SQL Server.
   *
   * @param rmd
   * @param columnIndex
   * @return
   * @throws SQLException
   */
  default JDBCType resolveArrayElementType(ResultSetMetaData rmd, int columnIndex)
      throws SQLException {
    JDBCType columnType = JDBCType.valueOf(rmd.getColumnType(columnIndex));
    if (columnType != JDBCType.ARRAY)
      throw new IllegalArgumentException("Column must be JDBCType.ARRAY, not " + columnType);

    String typeName = getVendorTypeNameForArray(rmd, columnIndex);

    // Lookup metadata type identifier in cross-vendor dictionary mapping
    JDBCType standardType = vendorTypeMap().get(typeName);
    if (standardType != null) {
      return standardType;
    }

    // Fallback strategy:
    // Try to directly instantiate from matching standard JDBCType enum value name.
    try {
      return JDBCType.valueOf(typeName); // Seems hopeless
    } catch (IllegalArgumentException e) {
      // Unresolved dialect or complex user-defined structural type (UDT)
      throw new IllegalArgumentException(JStuff.sf("'%s' is not a JDBCType", typeName));
    }
  }

  /**
   * Run the function using the shared connection, return the result.
   * @param <R>
   * @param func
   * @return
   * @throws java.sql.SQLException
   */
  default<R> R runWithConnection(FunctionSQL<Connection, R> func) throws SQLException {
    return func.apply(getSharedConnection());
  }

  /**
   * Run the column's {@link DbReader} to get the value to return.
   * See {@link SsComponent#getColumnReader()}.
   *
   * @param comp
   * @return the value read by the DbReader
   * @throws java.sql.SQLException
   */
  static Object runDbReader(SsComponent comp) throws SQLException {
    // Note that the columnReader implementations typically ignores the
    // comp argument, but there for special cases.
    return comp.getColumnReader().apply(comp.getRowSet(), comp.getColumnIndex(), comp);
  }

  /**
   * Run the column's {@link DbUpdater} to update the column with the
   * specified value.
   * See {@link SsComponent#getColumnUpdater()}.
   * Throws if nothing written.
   *
   * @param comp
   * @param value
   * @return actual item written to the database, after possible conversions.
   * @throws SQLException
   */
  static DbUpdate runDbUpdater(SsComponent comp, Object value) throws SQLException {
    // Note that the columnUpdater implementations typically ignores the
    // comp argument, but there for special cases.
    return runDbUpdater(comp, value, comp.getColumnUpdater());
  }

  /**
   * For the typical simple cases run the columnUpdater to set the value.
   * Note that the columnUpdater typically ignores the comp argument, but
   * there for special cases.
   *
   * @param comp
   * @param value
   * @param columnUpdater
   * @return actual item written to the database, throws if nothing written
   * @throws SQLException
   */
  // TODO: any reason to make this public?
  private static DbUpdate runDbUpdater(
      SsComponent comp, Object value, DbUpdater<RowSet, Integer, SsComponent, Object> columnUpdater)
      throws SQLException {
    return columnUpdater.apply(comp.getRowSet(), comp.getColumnIndex(), comp, value);
  }

  /**
   * Like Runnable, but throws.
   */
  interface RunnableSQL {
    /**
     * @throws SQLException
     */
    void run() throws SQLException;
  }

  /**
   *
   * @param <T>
   */
  interface ConsumerSQL<T> {
    /**
     *
     * @param t
     * @throws SQLException
     */
    public void accept(T t) throws SQLException;
  }

  /**
   * Like Function, but only has apply method that throws SQLException.
   * @param <T>
   * @param <R>
   */
  interface FunctionSQL<T, R> {
    /**
     * Run the function.
     * @param t
     * @return
     * @throws SQLException
     */
    public R apply(T t) throws SQLException;
  }

  /**
   * Like BiFunction, but throws SQLException.
   *
   * @param <T>
   * @param <U>
   * @param <R>
   */
  interface BiFuncSQL<T, U, R> {
    /**
     * Run the function
     * @param t
     * @param u
     * @return
     * @throws SQLException
     */
    public R apply(T t, U u) throws SQLException;
  }

  /**
   * Three arg function taking rowSet,colIdx,comp that throws SQLException
   * and returns an Object.
   *
   * @param <T>
   * @param <U>
   * @param <V>
   */

  interface DbReader<T, U, V> {
    /**
     * Run the function
     *
     * @param t
     * @param u
     * @param v
     * @return value read from database
     * @throws SQLException
     */

    public Object apply(T t, U u, V v) throws SQLException;
  }

  /**
   * Four arg function taking rowSet,colIdx,comp,value that throws SQLException
   * and returns an Object.
   *
   * @param <T>
   * @param <U>
   * @param <V>
   * @param <W>
   */
  interface DbUpdater<T, U, V, W> {
    /**
     * Run the function
     *
     * @param t
     * @param u
     * @param v
     * @param w
     * @return The actual item written to the database
     * @throws SQLException
     */

    public DbUpdate apply(T t, U u, V v, W w) throws SQLException;
  }

  /**
   * Extracts the inner element type of an array column using meta data.
   * The result may be vendor specific.
   * @param metaData
   * @param columnIndex
   * @return
   * @throws SQLException
   */
  private static String getVendorTypeNameForArray(ResultSetMetaData metaData, int columnIndex)
      throws SQLException {
    String rawTypeName = metaData.getColumnTypeName(columnIndex);
    if (rawTypeName == null) {
      return null;
    }

    // Standardize string layout: uppercase, trimmed, and strip parameterized sizes like (255)
    String cleanName
        = rawTypeName.toUpperCase(Locale.ROOT).replaceAll("\\(\\d+(?:,\\s*\\d+)?\\)", "").trim();

    // 1. Handle "INTEGER ARRAY" / "VARCHAR ARRAY" formats (H2, HSQLDB, DuckDB)
    if (cleanName.endsWith(" ARRAY")) {
      cleanName = cleanName.substring(0, cleanName.indexOf(" ARRAY")).trim();
    }

    // 2. Handle standard suffix arrays like "varchar[]" or "int4[]"
    if (cleanName.endsWith("[]")) {
      cleanName = cleanName.substring(0, cleanName.length() - 2).trim();
    }

    // 3. Handle PostgreSQL legacy array prefix representation ("_int4", "_text")
    if (cleanName.startsWith("_")) {
      cleanName = cleanName.substring(1).trim();
    }

    // 4. Handle functional notation wrapper syntax like ClickHouse "Array(Int32)"
    if (cleanName.startsWith("ARRAY(") && cleanName.endsWith(")")) {
      cleanName = cleanName.substring(6, cleanName.length() - 1).trim();
    }
    return cleanName;
  }
}
// vi: sw=2 ts=8
