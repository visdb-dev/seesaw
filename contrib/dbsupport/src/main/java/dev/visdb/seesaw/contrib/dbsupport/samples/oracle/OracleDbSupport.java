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
package dev.visdb.seesaw.contrib.dbsupport.samples.oracle;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.Temporal;
import java.util.Optional;

import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportBase;

import static java.lang.System.Logger.Level.ERROR;
import static java.lang.System.Logger.Level.WARNING;

/**
 * DbSupport for Oracle Database, a sample; see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples} for what that means and
 * {@link OracleDbSupportCreator} for the versions it accepts.
 * <p>
 * <b>The driver setting.</b> With {@code oracle.jdbc.J2EE13Compliant} off,
 * its default, the Oracle driver's {@code getObject} returns
 * {@code oracle.sql.TIMESTAMP} for a TIMESTAMP or DATE column instead of
 * {@code java.sql.Timestamp}, and SeeSaw's combo box keys and display,
 * SyncManager keys and conflict values go wrong. SeeSaw doesn't work
 * around it and never changes the application's driver, so the
 * constructor checks it: if it's off, it logs an ERROR, prints it to
 * stderr and throws IllegalStateException. Turn it on with
 * {@code -Doracle.jdbc.J2EE13Compliant=true} on the java command line, or
 * the connection property {@code oracle.jdbc.J2EE13Compliant=true}.
 * <p>
 * <b>Status.</b> Probed and verified on Oracle AI Database 26ai Free
 * 23.26.4 with Oracle JDBC driver 23.26.4.0.0, J2EE13Compliant on, JDK 21,
 * 2026-12-12, and on Oracle XE 21 and 18, which gave the same probe facts;
 * in {@code contrib/dbsupport/probe-results/oracle/}. Before 23 Oracle has
 * no BOOLEAN type.
 * Every method here comes from that probe:
 * <ul>
 * <li>{@link #createRownumQuery createRownumQuery}: {@code ROWNUM} in a
 *     subquery that selects every column; see the method.</li>
 * <li>{@link #fractionRounding fractionRounding}: NUMBER (DECIMAL and
 *     NUMERIC) and TIMESTAMP round half up. Oracle has no TIME type.</li>
 * <li>{@link #endOfDayRounding endOfDayRounding}: a TIMESTAMP that rounds
 *     up past 23:59:59 becomes midnight of the next day.</li>
 * <li>{@link #emptyStringIsNull emptyStringIsNull}: true, Oracle stores ''
 *     as NULL.</li>
 * <li>{@link #parseDateTime parseDateTime}: a DATE's text has a time,
 *     {@code 2026-11-23 00:00:00}.</li>
 * </ul>
 * Defaults: {@code columnType}, so a DATE, which holds a time, is the
 * TIMESTAMP the driver reports and NUMBER columns are NUMERIC;
 * {@code supportsJavaTime}, {@code columnInfo}.
 * <p>
 * Known gaps: none found. Not checked: TIMESTAMP WITH (LOCAL) TIME ZONE,
 * Oracle versions before 18.
 * <p>
 * {@code final} because it is a sample: it may be moved to a registered
 * package, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-registered-creator">CONTRIBUTING.md,
 * From sample to registered creator</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class OracleDbSupport extends DbSupportBase {
  private static final System.Logger logger
      = System.getLogger(OracleDbSupport.class.getName());

  /** Where the driver setting messages point. */
  public static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md"
        + "#oracle-driver-setting";

  /**
   * @param sharedConnection the application's shared connection
   * @throws IllegalStateException if the driver's
   *         {@code oracle.jdbc.J2EE13Compliant} is off
   */
  public OracleDbSupport(Connection sharedConnection) {
    super(sharedConnection);
    checkDriverSetting(sharedConnection);
  }

  /**
   * Check that the driver's {@code getObject} returns
   * {@code java.sql.Timestamp} for a TIMESTAMP, which it does only with
   * {@code oracle.jdbc.J2EE13Compliant} on. If it doesn't, log an ERROR,
   * print it to stderr and throw. If the check's query fails, log a
   * WARNING and go on: nothing is known to be wrong.
   *
   * @param conn the connection; null skips the check
   * @throws IllegalStateException if the setting is off
   */
  public static void checkDriverSetting(Connection conn) {
    if (conn == null)
      return;
    Object value;
    try (Statement stmt = conn.createStatement();
         ResultSet rs = stmt.executeQuery("SELECT CAST(SYSTIMESTAMP AS TIMESTAMP) FROM DUAL")) {
      value = rs.next() ? rs.getObject(1) : null;
    } catch (SQLException ex) {
      logger.log(WARNING, "OracleDbSupport: can't check the driver setting"
                 + " oracle.jdbc.J2EE13Compliant, the query failed. If it's off, SeeSaw's"
                 + " TIMESTAMP and DATE values are wrong. See " + README, ex);
      return;
    }
    if (value instanceof Timestamp)
      return;
    String msg = "OracleDbSupport: the Oracle driver returns "
                 + (value == null ? "null" : value.getClass().getName())
                 + " for a TIMESTAMP, not java.sql.Timestamp: oracle.jdbc.J2EE13Compliant"
                 + " is off. SeeSaw won't run; combo box keys and display, SyncManager keys"
                 + " and conflict values would be wrong for TIMESTAMP and DATE columns. Turn"
                 + " it on with -Doracle.jdbc.J2EE13Compliant=true on the java command line,"
                 + " or the connection property oracle.jdbc.J2EE13Compliant=true. See "
                 + README;
    logger.log(ERROR, msg);
    System.err.println("ERROR: " + msg);
    throw new IllegalStateException(msg);
  }

  /**
   * Number the rows with {@code ROWNUM} in a subquery that selects every
   * column of the table:
   * {@snippet :
   * SELECT part_id, part_name, rown
   * FROM (SELECT t.*, ROWNUM AS rown FROM part_data t) q
   * ORDER BY part_name
   * }
   * Oracle gives {@code ROWNUM} as rows are read, before the trailing
   * ORDER BY, so each row gets its position in the unordered query. The
   * row numbers must follow the main query's order, and an application's
   * main query, {@code SELECT *}, reads the table; a query whose columns
   * are all in one index can be read from that index, in its order.
   * Selecting {@code t.*} in the subquery makes Oracle read the table
   * whatever {@code selectColumns} names.
   * <p>
   * {@code selectColumns} is {@code "*"} or column names without a table
   * name; the trailing clause can name any column of the table.
   */
  @Override
  public String createRownumQuery(String selectColumns, String rownumberColumn,
                                  String tableName, String trailingClause) {
    String cols = selectColumns.strip().equals("*") ? "*"
                  : selectColumns + ", " + rownumberColumn;
    return ("SELECT " + cols + " FROM (SELECT t.*, ROWNUM AS "
            + rownumberColumn + " FROM " + tableName + " t) q " + trailingClause).strip();
  }

  /**
   * DECIMAL, NUMERIC and TIMESTAMP: {@link RoundingMode#HALF_UP}.
   */
  @Override
  public Optional<RoundingMode> fractionRounding(JDBCType type) {
    return switch (type) {
      case DECIMAL, NUMERIC, TIMESTAMP -> Optional.of(RoundingMode.HALF_UP);
      default -> Optional.empty();
    };
  }

  /**
   * TIMESTAMP: {@link EndOfDay#NEXT_DAY}, TIMESTAMP(1)
   * 2026-12-31 23:59:59.96 is stored as 2027-01-01 00:00:00.
   */
  @Override
  public Optional<EndOfDay> endOfDayRounding(JDBCType type) {
    return switch (type) {
      case TIMESTAMP -> Optional.of(EndOfDay.NEXT_DAY);
      default -> Optional.empty();
    };
  }

  /** True: Oracle stores an empty string as NULL. */
  @Override
  public boolean emptyStringIsNull() {
    return true;
  }

  /**
   * ISO, as the default, except that a DATE's text has a time,
   * {@code 2026-11-23 00:00:00}. The driver reports a DATE column as
   * TIMESTAMP, and the default reads that; this handles a column an
   * application treats as DATE. Its value is a LocalDate if the time is
   * midnight; otherwise null, can't parse, since a LocalDate would lose
   * the time.
   */
  @Override
  public Temporal parseDateTime(String text, JDBCType jdbcType) {
    if (jdbcType == JDBCType.DATE && text != null && text.strip().length() > 10) {
      try {
        LocalDateTime ldt = LocalDateTime.parse(text.strip().replace(' ', 'T'));
        return ldt.toLocalTime().equals(LocalTime.MIDNIGHT) ? ldt.toLocalDate() : null;
      } catch (DateTimeParseException ex) {
        return null;
      }
    }
    return super.parseDateTime(text, jdbcType);
  }
}
// vi: sw=2 ts=8
