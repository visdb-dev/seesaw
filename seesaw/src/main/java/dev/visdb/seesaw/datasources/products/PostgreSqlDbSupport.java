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
package dev.visdb.seesaw.datasources.products;

import java.lang.reflect.InvocationTargetException;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.Optional;

import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.TableColumn;

/**
 * DbSupport for PostgreSQL, built in; {@link PostgreSqlDbSupportCreator}
 * says which versions it accepts. Before relying on it, read
 * <a href="#watch-out-for">Watch out for</a>, and run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 *
 * <h2 id="watch-out-for">Watch out for</h2>
 * <ul>
 * <li>Look-alikes (CockroachDB, Amazon Redshift, YugabyteDB, Greenplum)
 *     report the product "PostgreSQL" but aren't supported; see
 *     <a href="PostgreSqlDbSupportCreator.html#look-alikes">PostgreSqlDbSupportCreator</a>.</li>
 * <li>A TIME that rounds up past 23:59:59 is stored as 24:00:00, which
 *     {@code java.time} can't hold. SeeSaw reads that as null and the field
 *     warns "DB holds 24:00:00"
 *     (<a href="https://github.com/visdb-dev/seesaw/issues/110">issue 110</a>).</li>
 * </ul>
 * Not checked: TIME and TIMESTAMP WITH TIME ZONE.
 *
 * <h2 id="status">Status</h2>
 * DbSupportVerify passes on PostgreSQL 18.7, 17.12, 14.25 and 9.6.24. Probed
 * on each with PostgreSQL JDBC Driver 42.7.15, JDK 21, 2026-12-25, with the
 * same facts; see the <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results/postgresql">probe
 * results</a>.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROW_NUMBER() OVER ()}
 *     in a subquery that selects every column; see the method.</li>
 * <li>{@link #fractionRounding fractionRounding}: DECIMAL, NUMERIC, TIME
 *     and TIMESTAMP round half up.</li>
 * <li>{@link #endOfDayRounding endOfDayRounding}: a TIME that rounds up
 *     past 23:59:59 becomes 24:00:00; a TIMESTAMP becomes midnight of the
 *     next day.</li>
 * <li>{@link #tableColumn tableColumn}: the schema, table and column come
 *     from the driver's own metadata; the standard metadata has no schema,
 *     and the column's label in place of its name.</li>
 * </ul>
 * Defaults, because the probe found nothing to change:
 * {@code supportsJavaTime}, {@code columnType}, {@code columnInfo},
 * {@code emptyStringIsNull}, {@code parseDateTime} and
 * {@code resolveArrayElementType}.
 */
public class PostgreSqlDbSupport extends DbSupportBase {
  /**
   * @param sharedConnection the application's shared connection
   */
  public PostgreSqlDbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /**
   * Number the rows with {@code ROW_NUMBER() OVER ()} in a subquery that selects every
   * column of the table:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROW_NUMBER() OVER () AS rown FROM part_data t) q
   * ORDER BY part_name
   * }
   * The row numbers must follow the main query's unordered order.
   * PostgreSQL numbered an index-only query in table order when probed, but
   * selecting {@code t.*} makes sure the subquery reads the table whatever
   * {@code selectColumns} names, as the other databases' classes do.
   * <p>
   * {@code selectColumns} is {@code "*"} or column names without a table
   * name; the trailing clause can name any column of the table.
   */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn,
                                  String tableName, String trailingClause) {
    String cols = selectColumns.strip().equals("*") ? "*"
                  : selectColumns + ", " + rownumberColumn;
    return ("SELECT " + cols + " FROM (SELECT t.*, ROW_NUMBER() OVER () AS "
            + rownumberColumn + " FROM " + tableName + " t) q " + trailingClause).strip();
  }

  /**
   * DECIMAL, NUMERIC, TIME and TIMESTAMP: {@link RoundingMode#HALF_UP}.
   */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC, TIME, TIMESTAMP -> Optional.of(RoundingMode.HALF_UP);
      default -> Optional.empty();
    };
  }

  /** The driver's own metadata interface. */
  private static final String PG_METADATA = "org.postgresql.PGResultSetMetaData";

  /**
   * Use the driver's {@code PGResultSetMetaData}, which has the schema, table
   * and column in the database, also in a join, with aliases, and with the
   * same table name in several schemas. The standard metadata has no schema,
   * and has the column's label in place of its name.
   * <p>
   * The standard metadata is used if there's no such object, as with a
   * {@code CachedRowSet}, which copies only the standard metadata.
   */
  // Reflection, so that the library doesn't depend on the driver.
  @Override
  public Optional<TableColumn> tableColumn(ResultSetMetaData md, int column)
      throws SQLException {
    Class<?> pgClass;
    Object pgMetaData;
    try {
      pgClass = Class.forName(PG_METADATA, false, driverClassLoader(md));
      pgMetaData = pgClass.isInstance(md) ? md : md.isWrapperFor(pgClass) ? md.unwrap(pgClass)
                                                                         : null;
    } catch (ClassNotFoundException | LinkageError ex) {
      return super.tableColumn(md, column);
    }
    if (pgMetaData == null)
      return super.tableColumn(md, column);
    String table = pgBaseName(pgClass, pgMetaData, "getBaseTableName", column);
    if (table.isEmpty())
      return Optional.empty();
    String schema = pgBaseName(pgClass, pgMetaData, "getBaseSchemaName", column);
    return Optional.of(new TableColumn(null, schema.isEmpty() ? null : schema, table,
                                       pgBaseName(pgClass, pgMetaData, "getBaseColumnName",
                                                  column)));
  }

  /** The class loader that has the driver. */
  private ClassLoader driverClassLoader(ResultSetMetaData md) throws SQLException {
    ClassLoader loader = md.getClass().getClassLoader();
    if (loader != null)
      return loader;
    // The JDK's metadata, for example a CachedRowSet's.
    return getSharedConnection().getClass().getClassLoader();
  }

  private static String pgBaseName(Class<?> pgClass, Object pgMetaData, String method, int column)
      throws SQLException {
    try {
      String name = (String) pgClass.getMethod(method, int.class).invoke(pgMetaData, column);
      return name == null ? "" : name;
    } catch (InvocationTargetException ex) {
      if (ex.getCause() instanceof SQLException sqlEx)
        throw sqlEx;
      throw new SQLException("PostgreSQL driver: " + method + " failed", ex.getCause());
    } catch (ReflectiveOperationException ex) {
      throw new SQLException("PostgreSQL driver: can't use " + method, ex);
    }
  }

  /**
   * TIME: {@link EndOfDay#ROLLS_TO_24}, TIME(1) 23:59:59.96 is stored as
   * 24:00:00. TIMESTAMP: {@link EndOfDay#NEXT_DAY}, 2026-12-31 23:59:59.96
   * is stored as 2027-01-01 00:00:00.
   */
  @Override
  public Optional<EndOfDay> endOfDayRounding(JDBCType type) {
    return switch (type) {
      case TIME -> Optional.of(EndOfDay.ROLLS_TO_24);
      case TIMESTAMP -> Optional.of(EndOfDay.NEXT_DAY);
      default -> Optional.empty();
    };
  }
}
// vi: sw=2 ts=8
