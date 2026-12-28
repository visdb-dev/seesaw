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
 * says which versions it accepts. Before relying on it, read
 * <a href="#watch-out-for">Watch out for</a>, and run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 *
 * <h2 id="watch-out-for">Watch out for</h2>
 * <ul>
 * <li>MariaDB Connector/J 4.0.0 encrypts the connection by default, and
 *     refuses a server without TLS: "Trying to connect with ssl, but ssl not
 *     enabled in the server". Turn TLS on in the server, or, if an
 *     unencrypted connection is acceptable, add {@code sslMode=disable} to
 *     the JDBC URL. Checked: 11.4 and 12.3 connect with no setting, 10.6
 *     without TLS needs one. 3.5.11 doesn't encrypt by default.</li>
 * <li>The default {@code sql_mode} accepts zero dates, {@code 0000-00-00}.
 *     SeeSaw reads one as null and the field warns "DB holds 0000-00-00",
 *     see {@code RowSetOps.unheldText}; nothing is written unless the user
 *     enters a date. To keep them out, add {@code NO_ZERO_DATE} and a
 *     strict mode to the server's {@code sql_mode}.</li>
 * <li>With the SQL mode {@code TIME_ROUND_FRACTIONAL}, which isn't the
 *     default, the server rounds fractions of a second. This class says it
 *     truncates, so a field's warning is then wrong; override
 *     {@code fractionRounding} and {@code endOfDayRounding}.</li>
 * </ul>
 *
 * <h2 id="status">Status</h2>
 * DbSupportVerify passes on MariaDB 12.3.4, 11.4.14 and 10.6.28. Probed on
 * each with MariaDB Connector/J 4.0.0 and 3.5.11, 2026-12-25 (12.3.4 with
 * 3.5.11: 2026-12-21), with the same facts; see the
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results/mariadb">probe
 * results</a>.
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
