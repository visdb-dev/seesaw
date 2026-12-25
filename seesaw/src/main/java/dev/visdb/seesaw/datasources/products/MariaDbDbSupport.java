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
import java.util.Optional;

/**
 * DbSupport for MariaDB, built in; {@link MariaDbDbSupportCreator}
 * says which versions it accepts. Before relying on it, read the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#mariadb">contrib/dbsupport
 * README, Watch out for</a>, and run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 * <p>
 * <b>Status.</b> Probed and verified on MariaDB 11.4.14 with MariaDB
 * Connector/J 3.5.11, JDK 21, 2026-12-25; on 10.6.28, which gave the
 * same probe facts; and on 12.3.4 (LTS), Connector/J 3.5.11, JDK 27,
 * 2026-12-21, same facts again; in
 * {@code contrib/dbsupport/probe-results/mariadb/}.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROWNUM()}
 *     numbers rows in the unordered query, in a subquery that selects every
 *     column; see the method for why.</li>
 * <li>{@link #fractionRounding fractionRounding}: DECIMAL and NUMERIC round
 *     half up; TIME and TIMESTAMP truncate the fraction of a second.</li>
 * </ul>
 * Defaults, because the probe found nothing to change or nothing to ask:
 * {@code endOfDayRounding} (MariaDB truncates, so a value never rounds up
 * to the next day), {@code supportsJavaTime}, {@code columnType},
 * {@code columnInfo} (MariaDB Connector/J reports the scale of TIME(n) and
 * DATETIME(n), unlike MySQL Connector/J), {@code emptyStringIsNull},
 * {@code parseDateTime}; MariaDB has no ARRAY type.
 * <p>
 * Known gaps: none found. Not checked: the {@code TIME_ROUND_FRACTIONAL}
 * SQL mode, which rounds instead of truncating; MySQL Connector/J, which
 * {@link MariaDbDbSupportCreator} never sees (it reports "MySQL").
 * <p>
 * Zero dates: MariaDB's default {@code sql_mode} accepts {@code 0000-00-00}
 * (probe P8). SeeSaw reads it as null and a date/time field warns
 * "DB holds 0000-00-00", see {@code RowSetOps.unheldText}; nothing is written
 * unless the user enters a date. To keep them out, add
 * {@code NO_ZERO_DATE} and a strict mode to the server's {@code sql_mode}.
 */
public class MariaDbDbSupport extends DbSupportBase {
  /**
   * @param sharedConnection the application's shared connection
   */
  public MariaDbDbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /**
   * Number the rows with {@code ROWNUM()} in a subquery that selects every
   * column of the table:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROWNUM() AS rown FROM part_data t) q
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
    return ("SELECT " + cols + " FROM (SELECT t.*, ROWNUM() AS "
            + rownumberColumn + " FROM " + tableName + " t) q " + trailingClause).strip();
  }

  /**
   * DECIMAL and NUMERIC: {@link RoundingMode#HALF_UP}. TIME and TIMESTAMP:
   * {@link RoundingMode#DOWN}, the extra digits are dropped.
   */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC -> Optional.of(RoundingMode.HALF_UP);
      case TIME, TIMESTAMP -> Optional.of(RoundingMode.DOWN);
      default -> Optional.empty();
    };
  }
}
// vi: sw=2 ts=8
