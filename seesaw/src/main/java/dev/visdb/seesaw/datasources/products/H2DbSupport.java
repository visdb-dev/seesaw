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
 * For H2 metadata DatabaseProductName.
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
   * It returns a string like {@snippet :
   * SELECT part_id, part_name, ROWNUM() AS rown
   * FROM part_data
   * ORDER BY part_name;
   * }
   *
   * @param selectColumns columns for the combo box, could be "*"
   * @param rownumberColumn name for the row number column
   * @param tableName the table the main RowSet selects from
   * @param trailingClause for example "ORDER BY part_name"
   * @return the query
   */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn, String tableName,
                                  String trailingClause) {
    String query = """
                 SELECT {selectColumns}, ROWNUM() AS {rownumberColumn}
                 FROM {tableName}
                 {trailingClause};
                 """.replace("{selectColumns}", selectColumns)
                       .replace("{rownumberColumn}", rownumberColumn)
                       .replace("{tableName}", tableName)
                       .replace("{trailingClause}", trailingClause);
    return query;
  }

  /**
   * H2 rounds half up: DECIMAL, NUMERIC, TIME and TIMESTAMP; probed on
   * H2 2.5.252. At the end of the day, see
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
   * Probed on H2 2.5.252.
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
