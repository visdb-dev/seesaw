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
package dev.visdb.seesaw.contrib.dbsupport.samples.hsqldb;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.util.Optional;

import dev.visdb.seesaw.datasources.products.DbSupportBase;

/**
 * DbSupport for HSQLDB, a sample; see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples} for what that means and
 * {@link HsqldbDbSupportCreator} for the versions it accepts.
 * <p>
 * <b>Status.</b> Probed and verified on HSQL Database Engine 2.7.4 with its
 * own driver 2.7.4, JDK 21, 2026-12-12; facts in
 * {@code contrib/dbsupport/probe-results/hsqldb/2.7.4_2.7.4.md}.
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
 * <p>
 * Known gaps: none found. DbSupportVerify also passes on 2.4.1 and 2.5.2,
 * with these facts; 2.3.6 fails java.time. Not checked: file and
 * server modes (the probe used an in-memory database), compatibility modes
 * such as {@code sql.syntax_ora}.
 * <p>
 * {@code final} because it is a sample: it may be moved to a registered
 * package, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-registered-creator">CONTRIBUTING.md,
 * From sample to registered creator</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class HsqldbDbSupport extends DbSupportBase {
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
