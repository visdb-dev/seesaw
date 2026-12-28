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

import java.math.RoundingMode;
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
import java.util.Optional;

import dev.visdb.seesaw.SsDbComboBox2;
import dev.visdb.seesaw.datasources.products.H2DbSupport;

import static dev.visdb.seesaw.datasources.JdbcDataTypeConversionTables.vendorTypeMap;
import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Database specific operations and access mechanisms.
 * An implementation manages and uses a {@code sharedConnection},
 * See {@link dev.visdb.seesaw.utils.SsUtils#dbSupport()} for best access method.
 * <p>
 * {@link dev.visdb.seesaw.datasources.products.DbSupportFactory} picks one by the
 * database's product name; see {@link dev.visdb.seesaw.datasources.products}.
 * Those for H2, HSQLDB, PostgreSQL, MySQL, MariaDB and Oracle are built in.
 * That package lists their versions and the other databases; for what to
 * watch out for with each, see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md">contrib/dbsupport
 * README</a>, and check an installation with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>.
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
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROWNUM() AS rown FROM part_data t) q
   * ORDER BY part_name;
   * }
   * The subquery selects every column, because a database may answer a query
   * whose columns are all in one index in that index's order, not the main
   * query's.
   * {@code ROW_NUMBER() OVER (ORDER BY ...)} gives the sorted
   * position, which is wrong here. A portable form numbers rows in an
   * unordered subquery and sorts outside it: {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROW_NUMBER() OVER () AS rown FROM part_data t) q
   * ORDER BY part_name;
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
   * The column's type as SeeSaw should treat it. Override when the driver
   * reports a type that doesn't match the column's use; for example Oracle
   * DATE, which holds a time, as TIMESTAMP.
   * <p>
   * Called by {@link #columnInfo(ResultSetMetaData, int)}. Applications and
   * components should call
   * {@link RowSetOps#columnInfo(java.sql.ResultSet, int)} instead, which
   * caches the result.
   *
   * @param md metadata
   * @param column column, starting at 1
   * @return the type; this default is {@code md.getColumnType(column)}
   * @throws SQLException
   */
  default JDBCType columnType(ResultSetMetaData md, int column) throws SQLException {
    return JDBCType.valueOf(md.getColumnType(column));
  }

  /**
   * How the database stores a value of the type that has more fraction
   * digits than the column holds; for DECIMAL and NUMERIC, and the fraction
   * of second of TIME and TIMESTAMP.
   * <p>
   * Called by {@link #columnInfo(ResultSetMetaData, int)}. Applications and
   * components should call
   * {@link RowSetOps#columnInfo(java.sql.ResultSet, int)} instead, which
   * caches the result.
   *
   * @param type the column's type
   * @return usually {@link RoundingMode#HALF_UP}, {@link RoundingMode#HALF_EVEN}
   *         or {@link RoundingMode#DOWN} (truncates), but any mode the
   *         database uses, such as HSQLDB's {@link RoundingMode#HALF_DOWN};
   *         this default is empty, unknown
   */
  default Optional<RoundingMode> fractionRounding(JDBCType type) {
    return Optional.empty();
  }

  /**
   * What the database stores when a TIME or TIMESTAMP rounds up to the
   * end of the day; for example 23:59:59.96 in a TIME(1). This matters
   * only when {@link #fractionRounding(JDBCType)} rounds up; a truncating
   * database never reaches the end of the day.
   * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#the-checks">DbSupportProbe</a>
   * check P4
   * reports it, facts {@code time.midnight} and {@code timestamp.midnight}.
   * <p>
   * Called by {@link #columnInfo(ResultSetMetaData, int)}. Applications and
   * components should call
   * {@link RowSetOps#columnInfo(java.sql.ResultSet, int)} instead, which
   * caches the result.
   *
   * @param type the column's type, TIME or TIMESTAMP
   * @return for TIME {@link EndOfDay#CLAMPS}, {@link EndOfDay#ROLLS_TO_24},
   *         {@link EndOfDay#WRAPS_TO_ZERO} or {@link EndOfDay#ERROR};
   *         for TIMESTAMP {@link EndOfDay#NEXT_DAY}, {@link EndOfDay#CLAMPS}
   *         or {@link EndOfDay#ERROR}; this default is empty, unknown
   */
  default Optional<EndOfDay> endOfDayRounding(JDBCType type) {
    return Optional.empty();
  }

  /**
   * Facts about a column, from the metadata and this DbSupport's per type
   * methods, {@link #columnType(ResultSetMetaData, int)} and
   * {@link #fractionRounding(JDBCType)} and
   * {@link #endOfDayRounding(JDBCType)}; see
   * {@link ColumnInfo#fromMetaData ColumnInfo.fromMetaData}.
   * Override only for a column quirk the type can't express, such as a
   * TIMESTAMP(3) whose scale the driver reports as 0.
   * <p>
   * Called by {@link RowSetOps#columnInfo(java.sql.ResultSet, int)}, which
   * caches the result. Applications and components should call that
   * instead.
   *
   * @param md metadata
   * @param column column, starting at 1
   * @return the column's info
   * @throws SQLException
   */
  default ColumnInfo columnInfo(ResultSetMetaData md, int column) throws SQLException {
    JDBCType type = columnType(md, column);
    return ColumnInfo.fromMetaData(md, column, type, fractionRounding(type),
                                   endOfDayRounding(type));
  }

  /**
   * The table and column in the database that a result set's column comes
   * from; used to find primary key columns.
   * <p>
   * This default uses the standard metadata. Override it if the driver's
   * standard metadata leaves something out that the driver can give in
   * another way, as with PostgreSQL. If the driver can't give the table at
   * all, override {@link #reportsTableNames()} instead.
   *
   * @param md metadata
   * @param column column, starting at 1
   * @return the table and column; empty if the column doesn't come from a
   *         table, such as {@code COUNT(*)}
   * @throws SQLException
   */
  default Optional<TableColumn> tableColumn(ResultSetMetaData md, int column)
      throws SQLException {
    String table = md.getTableName(column);
    if (table == null || table.isEmpty())
      return Optional.empty();
    String catalog = md.getCatalogName(column);
    String schema = md.getSchemaName(column);
    return Optional.of(new TableColumn(catalog == null || catalog.isEmpty() ? null : catalog,
                                       schema == null || schema.isEmpty() ? null : schema,
                                       table, md.getColumnName(column)));
  }

  /**
   * Whether {@link #tableColumn(ResultSetMetaData, int)} can say which table
   * a column comes from. If false, an application must give the tables' names to
   * {@link dev.visdb.seesaw.navigate.RowsModel#create(javax.sql.RowSet, DbOps, String...)
   * RowsModel.create}.
   *
   * @return this default is true
   */
  default boolean reportsTableNames() {
    return true;
  }

  /**
   * Whether the driver handles java.time, JDBC 4.2: LocalDate, LocalTime
   * and LocalDateTime in {@code getObject(int, Class)} and
   * {@code updateObject}. If false, SeeSaw writes java.sql Date, Time and
   * Timestamp, and doesn't try to read java.time from the driver.
   * Note that a java.sql.Time keeps only milliseconds.
   *
   * @return this default is true
   */
  default boolean supportsJavaTime() {
    return true;
  }

  /**
   * Whether the database stores an empty string as NULL, as Oracle does.
   * If true, writing "" to a text column that doesn't allow null is
   * reported as an error at once, rather than when the row is saved.
   *
   * @return this default is false
   */
  default boolean emptyStringIsNull() {
    return false;
  }

  /**
   * Examine the specified JDBCType.ARRAY's columns metadata,
   * and return the array's element type.
   * <p>
   * The default takes the element's name from the column's type name and
   * looks it up in {@link JdbcDataTypeConversionTables#vendorTypeMap()},
   * then tries it as a {@link JDBCType} name. It drops a size or precision,
   * such as "(10)" or "(10, 2)", and the array marker: a trailing " ARRAY"
   * (H2, HSQLDB), a trailing "[]" (DuckDB), a leading "_" (PostgreSQL) or
   * "ARRAY(...)" around it. So "CHARACTER VARYING(10) ARRAY", "VARCHAR[]"
   * and "_varchar" are all VARCHAR. Probed with H2, HSQLDB, DuckDB and
   * PostgreSQL; a database whose names it can't read needs an override.
   *
   * @param rmd the result set's metadata
   * @param columnIndex the ARRAY column
   * @return the element type
   * @throws SQLException from the metadata
   * @throws IllegalArgumentException if the column isn't an ARRAY, is an
   *         array of arrays, or its element type has no JDBCType; the
   *         message has the column's type name
   */
  default JDBCType resolveArrayElementType(ResultSetMetaData rmd, int columnIndex)
      throws SQLException {
    JDBCType columnType = JDBCType.valueOf(rmd.getColumnType(columnIndex));
    if (columnType != JDBCType.ARRAY)
      throw new IllegalArgumentException("Column must be JDBCType.ARRAY, not " + columnType);

    String rawTypeName = rmd.getColumnTypeName(columnIndex);
    String typeName = getVendorTypeNameForArray(rawTypeName);
    if (typeName == null)
      throw new IllegalArgumentException("ARRAY column has no type name");
    if (typeName.endsWith(" ARRAY") || typeName.endsWith("[]") || typeName.startsWith("ARRAY(")
        || typeName.startsWith("_"))
      throw new IllegalArgumentException(
          sf("'%s' is an array of arrays, not handled", rawTypeName));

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
      throw new IllegalArgumentException(
          sf("'%s' (element '%s') is not a JDBCType", rawTypeName, typeName));
    }
  }

  /**
   * Run the function using the shared connection, return the result.
   * @param <R>
   * @param func
   * @return
   * @throws java.sql.SQLException
   */
  default<R> R runWithConnection(SqlFunction<Connection, R> func) throws SQLException {
    return func.apply(getSharedConnection());
  }

  /**
   * Extracts the inner element type name from an array column's type name.
   * The result may be vendor specific.
   * @param rawTypeName the column's type name from the metadata
   * @return the element's type name, upper case, without size or array
   *         marker; or null
   */
  private static String getVendorTypeNameForArray(String rawTypeName) {
    if (rawTypeName == null) {
      return null;
    }

    // Standardize string layout: uppercase, trimmed, and strip parameterized sizes like (255)
    String cleanName
        = rawTypeName.toUpperCase(Locale.ROOT).replaceAll("\\(\\d+(?:,\\s*\\d+)?\\)", "").trim();

    // 1. Handle "INTEGER ARRAY" / "VARCHAR ARRAY" formats (H2, HSQLDB, DuckDB)
    if (cleanName.endsWith(" ARRAY")) {
      cleanName = cleanName.substring(0, cleanName.length() - " ARRAY".length()).trim();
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
