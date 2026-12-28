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

import static java.lang.System.Logger.Level.WARNING;

/**
 * DbSupport for MySQL, built in; {@link MySqlDbSupportCreator}
 * says which versions it accepts. Before relying on it, read
 * <a href="#watch-out-for">Watch out for</a>, and run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 *
 * <h2 id="watch-out-for">Watch out for</h2>
 * <ul>
 * <li>Connect to a MariaDB server with MariaDB Connector/J, not MySQL's
 *     driver; see
 *     <a href="MySqlDbSupportCreator.html#mariadb-server">MySqlDbSupportCreator</a>.</li>
 * <li>A TIME that rounds up past 23:59:59 is stored as 24:00:00, which
 *     {@code java.time} can't hold. SeeSaw reads that as null and the field
 *     warns "DB holds 24:00:00"
 *     (<a href="https://github.com/visdb-dev/seesaw/issues/110">issue 110</a>).</li>
 * <li>MySQL 8 rejects zero dates, {@code 0000-00-00}, by default, but older
 *     data or a loose {@code sql_mode} can hold them. SeeSaw reads one as
 *     null and the field warns "DB holds 0000-00-00", see
 *     {@code RowSetOps.unheldText}. With
 *     {@code zeroDateTimeBehavior=CONVERT_TO_NULL} in the JDBC URL SeeSaw
 *     can't tell it from NULL, and there's no warning.</li>
 * <li>With the SQL mode {@code TIME_TRUNCATE_FRACTIONAL}, which isn't the
 *     default, the server truncates fractions of a second. This class says
 *     it rounds, so a field's warning is then wrong; override
 *     {@code fractionRounding} and {@code endOfDayRounding}.</li>
 * </ul>
 * Not checked: MariaDB Connector/J on a MySQL server.
 *
 * <h2 id="status">Status</h2>
 * DbSupportVerify passes on MySQL 8.4.13 and 8.0.46. Probed on both with
 * MySQL Connector/J 26.10.0, JDK 21, 2026-12-25, with the same facts; see the
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results/mysql">probe
 * results</a>.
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
 */
public class MySqlDbSupport extends DbSupportBase {
  private static final System.Logger logger
      = System.getLogger(MySqlDbSupport.class.getName());

  /** Where the column digits WARNING points. */
  private static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#sending-a-report";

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
