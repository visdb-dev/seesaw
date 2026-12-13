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
package dev.visdb.seesaw.contrib.dbsupport.samples.derby;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.util.Optional;

import dev.visdb.seesaw.datasources.products.DbSupportBase;

/**
 * DbSupport for Apache Derby, a sample; see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples} for what that means and
 * {@link DerbyDbSupportCreator} for the versions it accepts.
 * <p>
 * <b>Status.</b> Probed and verified on Apache Derby 10.16.1.1 with its
 * embedded driver 10.16.1.1, JDK 21, 2026-12-12; facts in
 * {@code contrib/dbsupport/probe-results/derby/10.16.1.1_10.16.1.1.md}.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROW_NUMBER() OVER ()}
 *     in a subquery that selects every column; see the method for why.</li>
 * <li>{@link #fractionRounding fractionRounding}: DECIMAL and NUMERIC
 *     truncate. TIME has no fraction of a second and TIMESTAMP always has
 *     nine digits, so there is no rounding to report for them.</li>
 * <li>{@link #supportsJavaTime supportsJavaTime}: false; the driver's
 *     {@code getObject(i, LocalDate.class)} and the like fail.</li>
 * </ul>
 * Defaults, because the probe found nothing to change or nothing to ask:
 * {@code endOfDayRounding} (no fractional TIME, nothing rounds),
 * {@code columnType}, {@code columnInfo}, {@code emptyStringIsNull},
 * {@code parseDateTime}; Derby has no ARRAY type.
 * <p>
 * Known gaps: none found. DbSupportVerify also passes on 10.15.2.0. Not
 * checked: other Derby versions (10.17 needs
 * JDK 21), the network server and client driver (the probe used the
 * embedded driver and an in-memory database).
 * <p>
 * {@code final} because it is a sample: it may be moved to a registered
 * package, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-registered-creator">CONTRIBUTING.md,
 * From sample to registered creator</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class DerbyDbSupport extends DbSupportBase {
  /**
   * @param sharedConnection the application's shared connection
   */
  public DerbyDbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /**
   * Number the rows with {@code ROW_NUMBER() OVER ()} in a subquery that
   * selects every column of the table:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROW_NUMBER() OVER () AS rown FROM part_data t) q
   * ORDER BY part_name
   * }
   * The row numbers must follow the main query's unordered order, and an
   * application's main query reads the table. Derby reads a query whose
   * columns are all in one index, such as the key alone, from that index,
   * in key order, which differs from the table's order once rows have been
   * deleted and inserted. Selecting {@code t.*} in the subquery makes
   * Derby read the table whatever {@code selectColumns} names.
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

  /** DECIMAL and NUMERIC: {@link RoundingMode#DOWN}, the extra digits are dropped. */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC -> Optional.of(RoundingMode.DOWN);
      default -> Optional.empty();
    };
  }

  /** False: the Derby driver doesn't read or write java.time values. */
  @Override
  public boolean supportsJavaTime() {
    return false;
  }
}
// vi: sw=2 ts=8
