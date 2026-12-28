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
 * DbSupport for HSQLDB, built in; {@link HsqldbDbSupportCreator}
 * says which versions it accepts. Before relying on it, read
 * <a href="#watch-out-for">Watch out for</a>, and run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 *
 * <h2 id="watch-out-for">Watch out for</h2>
 * <ul>
 * <li>DECIMAL and NUMERIC round half down: 1.015 in a DECIMAL(5,2) is 1.01.</li>
 * <li>Before 2.7.0, moving to another row fails after an insert until the
 *     rows are read again. {@link DbOpsBase} does that; with a
 *     {@code DbOps} of your own that doesn't, the user sees an error
 *     (<a href="https://github.com/visdb-dev/seesaw/issues/142">issue 142</a>).</li>
 * </ul>
 * Not checked: file and server modes (the probe used an in-memory
 * database), compatibility modes such as {@code sql.syntax_ora}.
 *
 * <h2 id="status">Status</h2>
 * DbSupportVerify passes on HSQLDB 2.7.4, 2.5.2 and 2.4.1. Probed on 2.7.4
 * with its own driver, JDK 21, 2026-12-25; see the <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results/hsqldb">probe
 * results</a>.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROWNUM()}
 *     numbers rows in the unordered query, as H2's does, in a subquery that
 *     selects every column; see the method for why.</li>
 * <li>{@link #fractionRounding fractionRounding}: DECIMAL and NUMERIC round
 *     half down, 1.015 in a DECIMAL(5,2) is 1.01 and 1.006 is 1.01; TIME and
 *     TIMESTAMP truncate the fraction of a second.</li>
 * </ul>
 * Defaults, because the probe found nothing to change:
 * {@code endOfDayRounding} (HSQLDB truncates, so a value never rounds up
 * to the next day), {@code supportsJavaTime}, {@code columnType},
 * {@code columnInfo}, {@code emptyStringIsNull}, {@code parseDateTime} and
 * {@code resolveArrayElementType} (types such as "INTEGER ARRAY").
 */
public class HsqldbDbSupport extends DbSupportBase {
  /**
   * @param sharedConnection the application's shared connection
   */
  public HsqldbDbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /**
   * HSQLDB's {@code ROWNUM()} numbers the rows before the trailing ORDER BY,
   * so each row gets its position in the unordered query. The rows are
   * numbered in a subquery that selects every column:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROWNUM() AS rown FROM part_data t) q
   * ORDER BY part_name
   * }
   * The row numbers must follow the main query's order, and an
   * application's main query, {@code SELECT *}, reads the table. HSQLDB
   * reads a query whose columns are all in one index, such as the key and
   * an indexed name, from that index, in its order. Selecting {@code t.*}
   * in the subquery makes HSQLDB read the table whatever
   * {@code selectColumns} names.
   * <p>
   * {@code selectColumns} is {@code "*"} or column names without a table
   * name; the trailing clause can name any column of the table.
   */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn,
                                  String tableName, String trailingClause) {
    String cols = selectColumns.strip().equals("*") ? "*"
                  : selectColumns + ", " + rownumberColumn;
    return ("SELECT " + cols + " FROM (SELECT t.*, ROWNUM() AS " + rownumberColumn
            + " FROM " + tableName + " t) q " + trailingClause).strip();
  }

  /**
   * DECIMAL and NUMERIC: {@link RoundingMode#HALF_DOWN}. TIME and TIMESTAMP:
   * {@link RoundingMode#DOWN}, the extra digits are dropped.
   */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC -> Optional.of(RoundingMode.HALF_DOWN);
      case TIME, TIMESTAMP -> Optional.of(RoundingMode.DOWN);
      default -> Optional.empty();
    };
  }
}
// vi: sw=2 ts=8
