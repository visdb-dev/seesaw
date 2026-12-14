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
package dev.visdb.seesaw.contrib.dbsupport.samples.mysql;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportBase;

import static java.lang.System.Logger.Level.WARNING;

/**
 * DbSupport for MySQL, a sample; see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples} for what that means and
 * {@link MySqlDbSupportCreator} for the versions it accepts.
 * <p>
 * <b>Status.</b> Probed and verified on MySQL 8.4.13 with MySQL Connector/J
 * 26.10.0, JDK 21, 2026-12-12, and on 8.0.46, which gave the same probe
 * facts; in {@code contrib/dbsupport/probe-results/mysql/}.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROW_NUMBER() OVER ()}
 *     in a subquery that selects every column; see the method for why.</li>
 * <li>{@link #fractionRounding fractionRounding}: DECIMAL, NUMERIC, TIME
 *     and TIMESTAMP round half up.</li>
 * <li>{@link #endOfDayRounding endOfDayRounding}: a TIME that rounds up
 *     past 23:59:59 becomes 24:00:00; a TIMESTAMP becomes midnight of the
 *     next day.</li>
 * <li>{@link #columnInfo columnInfo}: Connector/J reports scale 0 for
 *     TIME(n) and DATETIME(n); the digits come from the precision.</li>
 * </ul>
 * Defaults, because the probe found nothing to change or nothing to ask:
 * {@code supportsJavaTime}, {@code columnType}, {@code emptyStringIsNull},
 * {@code parseDateTime}; MySQL has no ARRAY type.
 * <p>
 * Known gaps: none found. Not checked: the {@code TIME_TRUNCATE_FRACTIONAL}
 * SQL mode, which truncates instead of rounding; MariaDB Connector/J on a
 * MySQL server.
 * <p>
 * Zero dates: MySQL 8 rejects {@code 0000-00-00} by default, but older data
 * or a loose {@code sql_mode} can hold them. Connector/J then throws on
 * read ({@code zeroDateTimeBehavior=EXCEPTION}, the default); SeeSaw reads
 * such a value as null and a date/time field warns "DB holds 0000-00-00",
 * see {@code RowSetOps.unheldText}. To read zero dates as plain nulls
 * instead, add {@code zeroDateTimeBehavior=CONVERT_TO_NULL} to the JDBC URL;
 * then SeeSaw can't tell them from NULL.
 * <p>
 * {@code final} because it is a sample: it may be moved to a registered
 * package, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-registered-creator">CONTRIBUTING.md,
 * From sample to registered creator</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class MySqlDbSupport extends DbSupportBase {
  private static final System.Logger logger
      = System.getLogger(MySqlDbSupport.class.getName());

  /** Where the column digits WARNING points. */
  private static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md"
        + "#your-database-isnt-here-or-a-sample-is-wrong-for-your-version";

  /** TIME's precision with no fraction: {@code -838:59:59}. */
  private static final int TIME_WIDTH = 10;
  /** DATETIME's and TIMESTAMP's precision with no fraction. */
  private static final int TIMESTAMP_WIDTH = 19;
  /** MySQL keeps at most microseconds. */
  private static final int MAX_FRACTION_DIGITS = 6;

  /** Columns already warned about; the WARNING comes once a column. */
  private final Set<String> warned = ConcurrentHashMap.newKeySet();

  /**
   * @param sharedConnection the application's shared connection
   */
  public MySqlDbSupport(Connection sharedConnection) {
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
   * The row numbers must follow the main query's unordered order, and an
   * application's main query, {@code SELECT *}, reads the table. A query
   * whose columns are all in one index, such as the key and an indexed
   * name, can be read from that index, in its order, which differs from
   * the table's order once rows have been deleted and inserted.
   * Selecting {@code t.*} in the subquery makes the database read the
   * table whatever {@code selectColumns} names.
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

  /**
   * The default, except for the fraction of second digits of TIME and
   * TIMESTAMP (DATETIME) columns. Connector/J reports their scale as 0, so
   * the digits come from the precision, the display width: TIME is 10
   * ({@code -838:59:59}) and DATETIME 19, plus a point and the digits;
   * TIME(3) is 14, DATETIME(6) is 26.
   * <p>
   * A precision of another shape gives no fraction digits, rather than a
   * guess, and a WARNING once a column: DateTimeField then can't warn that
   * digits will be lost. A scale above 0, from a driver that reports it,
   * is used as is.
   */
  @Override
  public ColumnInfo columnInfo(ResultSetMetaData md, int column) throws SQLException {
    ColumnInfo info = super.columnInfo(md, column);
    int width = switch (info.type()) {
      case TIME -> TIME_WIDTH;
      case TIMESTAMP -> TIMESTAMP_WIDTH;
      default -> -1;
    };
    if (width < 0 || md.getScale(column) > 0)
      return info;
    int precision = md.getPrecision(column);
    int digits = precision == width ? 0 : precision - width - 1;
    if (precision != width && (digits < 1 || digits > MAX_FRACTION_DIGITS)) {
      String name = md.getTableName(column) + "." + md.getColumnName(column);
      if (warned.add(md.getCatalogName(column) + "." + name))
        logger.log(WARNING, () -> "MySqlDbSupport: column " + name + ", " + info.type()
                   + " precision " + precision + ", scale 0, isn't a shape it knows, so its"
                   + " fraction of second digits are unknown and DateTimeField can't warn"
                   + " that digits will be lost. Run DbSupportProbe and send the report; see "
                   + README);
      return withFractionDigits(info, Optional.empty());
    }
    return withFractionDigits(info, Optional.of(digits));
  }

  private static ColumnInfo withFractionDigits(ColumnInfo info, Optional<Integer> digits) {
    return new ColumnInfo(info.type(), info.integerDigits(), digits, info.significantDigits(),
                          info.rounding(), info.endOfDay());
  }
}
// vi: sw=2 ts=8
