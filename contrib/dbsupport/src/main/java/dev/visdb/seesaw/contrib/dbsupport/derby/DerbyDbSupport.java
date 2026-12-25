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
package dev.visdb.seesaw.contrib.dbsupport.derby;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.util.Optional;

import dev.visdb.seesaw.datasources.products.DbSupportBase;

/**
 * DbSupport for Apache Derby, a sample; see
 * {@link dev.visdb.seesaw.contrib.dbsupport} for what that means and
 * {@link DerbyDbSupportCreator} for the versions it accepts.
 * <p>
 * <b>Edits can be lost.</b> Derby's driver doesn't commit a row changed
 * through a result set when SeeSaw expects, and can lose the current row
 * after another query, so an edit in SeeSaw may not be saved, with no error
 * (<a href="https://github.com/visdb-dev/seesaw/issues/129">issue 129</a>).
 * {@link DerbyDbSupportCreator} logs an ERROR that says so. No method of a
 * DbSupport can fix it; that's why Derby is a sample and not built in.
 * Read the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#derby">contrib/dbsupport
 * README, Watch out for</a>.
 * <p>
 * <b>Status.</b> Probed on Apache Derby 10.17.1.0 and 10.16.1.1 with their
 * embedded drivers, JDK 21, 2026-12-25, with the same facts; in
 * {@code contrib/dbsupport/probe-results/derby/}.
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
 * DbSupportVerify's V10 and V11 fail on 10.17.1.0, 10.16.1.1 and 10.15.2.0,
 * because of issue 129; the other checks pass. Not checked: other Derby
 * versions (10.17 needs JDK 21), the network server and client driver (the probe used the
 * embedded driver and an in-memory database).
 * <p>
 * {@code final} because it is a sample: if issue 129 is fixed it may be built
 * into the seesaw jar, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-built-in">CONTRIBUTING.md,
 * From sample to built in</a>.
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
