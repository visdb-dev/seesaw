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

import dev.visdb.seesaw.datasources.EndOfDay;

/**
 * DbSupport for H2, built in; {@link H2DbSupportCreator} accepts any version.
 *
 * <h2 id="status">Status</h2>
 * DbSupportVerify passes on H2 2.6.260, the version SeeSaw's tests use, and
 * 2.5.252. Probed on both, each with its own driver, with the same facts; see
 * the <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results/h2">probe
 * results</a>. Other versions
 * aren't checked; run
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">DbSupportVerify</a>
 * once at each site.
 */
public class H2DbSupport extends DbSupportBase {
  /**
   * For H2.
   * @param sharedConnection
   */
  public H2DbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /**
   * Create a query that contains, for each row, its row number in the
   * unordered main query; see {@link dev.visdb.seesaw.datasources.DbSupport#createRownumQuery}.
   * H2's {@code ROWNUM()} numbers rows before ordering, so it gives the
   * row's position in the unordered query, not its sorted position.
   * The rows are numbered in a subquery that selects every column:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROWNUM() AS rown FROM part_data t) q
   * ORDER BY part_name;
   * }
   * The application's main query, {@code SELECT *}, reads the table. H2
   * answers a query whose columns are all in one index, such as the key
   * and an indexed name, from that index, in the index's order; numbering
   * in such a query would give each row the wrong number, and SyncManager
   * would fall back to searching. Selecting {@code t.*} makes H2 read the
   * table whatever {@code selectColumns} names.
   *
   * @param selectColumns columns for the combo box, without a table name;
   *        could be "*"
   * @param rownumberColumn name for the row number column
   * @param tableName the table the main RowSet selects from
   * @param trailingClause for example "ORDER BY part_name"
   * @return the query
   */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn, String tableName,
                                  String trailingClause) {
    String cols = selectColumns.strip().equals("*") ? "*"
                  : selectColumns + ", " + rownumberColumn;
    String query = """
                 SELECT {cols}
                 FROM (SELECT t.*, ROWNUM() AS {rownumberColumn} FROM {tableName} t) q
                 {trailingClause};
                 """.replace("{cols}", cols)
                       .replace("{rownumberColumn}", rownumberColumn)
                       .replace("{tableName}", tableName)
                       .replace("{trailingClause}", trailingClause);
    return query;
  }

  /**
   * H2 rounds half up: DECIMAL, NUMERIC, TIME and TIMESTAMP; probed on
   * H2 2.5.252 and 2.6.260. At the end of the day, see
   * {@link #endOfDayRounding(JDBCType)}.
   */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC, TIME, TIMESTAMP -> Optional.of(RoundingMode.HALF_UP);
      default -> Optional.empty();
    };
  }

  /**
   * A TIME that would round up to the next day is clamped, 23:59:59.96 in
   * a TIME(1) is 23:59:59.9; a TIMESTAMP carries into the next day.
   * Probed on H2 2.5.252 and 2.6.260.
   */
  @Override
  public Optional<EndOfDay> endOfDayRounding(JDBCType type) {
    return switch (type) {
      case TIME -> Optional.of(EndOfDay.CLAMPS);
      case TIMESTAMP -> Optional.of(EndOfDay.NEXT_DAY);
      default -> Optional.empty();
    };
  }
}
// vi: sw=2 ts=8
