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
package dev.visdb.seesaw.tools.dbsupport.verify;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Optional;

import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportBase;

/**
 * A DbSupport that is deliberately wrong, to see how DbSupportVerify
 * reports failures. Never use it with an application. On H2:
 * <pre>
 * cd seesaw-tools/work
 * mvn -q -Ph2 exec:exec@verify -Dargs="--url jdbc:h2:mem:verify --user sa --no-password \
 *     --dbsupport dev.visdb.seesaw.tools.dbsupport.verify.BrokenDbSupport"
 * </pre>
 * Every check fails that a DbSupport can make fail on H2: V1, V2, V3, V5,
 * V6, V7 and V9.TIME. V4 can't fail on H2, since its java.time works whatever a
 * DbSupport says; V8 and V10 to V13 check the driver, not the DbSupport.
 */
public class BrokenDbSupport extends DbSupportBase {
  /** @param sharedConnection connection */
  public BrokenDbSupport(Connection sharedConnection) {
    super(sharedConnection);
  }

  /** Wrong: numbers the rows by ID, not by their unordered position. */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn,
                                  String tableName, String trailingClause) {
    return "SELECT " + selectColumns + ", ID + 100 AS " + rownumberColumn
           + " FROM " + tableName + " " + trailingClause;
  }

  /** Wrong: every array is an array of CHAR. */
  @Override
  public JDBCType resolveArrayElementType(ResultSetMetaData rmd, int columnIndex) {
    return JDBCType.CHAR;
  }

  /** Wrong: H2 rounds half up; this says it truncates. */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return Optional.of(RoundingMode.DOWN);
  }

  /** Wrong: H2 clamps a TIME at the end of the day. */
  @Override
  public Optional<EndOfDay> endOfDayRounding(JDBCType type) {
    return type == JDBCType.TIME ? Optional.of(EndOfDay.ROLLS_TO_24)
                                 : super.endOfDayRounding(type);
  }

  /** Wrong: H2 keeps an empty string. */
  @Override
  public boolean emptyStringIsNull() {
    return true;
  }

  /** Wrong: a day later for dates and timestamps, a second later for times. */
  @Override
  public Temporal parseDateTime(String text, JDBCType jdbcType) {
    Temporal t = super.parseDateTime(text, jdbcType);
    if (t == null)
      return null;
    return jdbcType == JDBCType.TIME ? t.plus(1, ChronoUnit.SECONDS)
                                     : t.plus(1, ChronoUnit.DAYS);
  }

  /** Wrong: one more fraction digit than the column has. */
  @Override
  public ColumnInfo columnInfo(ResultSetMetaData md, int column) throws SQLException {
    ColumnInfo ci = super.columnInfo(md, column);
    return new ColumnInfo(ci.type(), ci.integerDigits(),
                          Optional.of(ci.fractionDigits().orElse(0) + 1),
                          ci.significantDigits(), ci.rounding(),
                          ci.endOfDay());
  }
}
// vi: sw=2 ts=8
