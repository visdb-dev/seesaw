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

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

import static java.lang.System.Logger.Level.ERROR;
import static java.lang.System.Logger.Level.INFO;
import static java.lang.System.Logger.Level.WARNING;

/**
 * Creates a {@link OracleDbSupport} for Oracle 18.0 and newer; a sample, see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples}.
 * <p>
 * {@link OracleDbSupport}'s constructor checks a driver setting SeeSaw
 * needs and throws if it's off; see that class.
 * <p>
 * To use it, copy it with {@link OracleDbSupport} and register it, with a
 * position below 1000 so it is tried before any contrib or built-in creator:
 * {@snippet :
 * @ServiceProvider(path = "SS/DbSupport/oracle", service = DbSupportCreator.class,
 *                  position = 500)
 * }
 * Then run DbSupportVerify with {@code --creator} against your server; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#samples">seesaw-tools
 * README, Samples</a>.
 * <p>
 * <b>Versions.</b> This creator decides which server versions get which
 * class; {@code position} plays no part in that, it only orders creators.
 * <ul>
 * <li>From {@link #OLDEST_MAJOR OLDEST} up, with no upper limit, it
 *     returns a OracleDbSupport. A server newer than {@link #NEWEST_MAJOR NEWEST}
 *     gets an INFO line.
 * <li>From {@link #MINIMUM_MAJOR MINIMUM} up to OLDEST it returns a
 *     OracleDbSupport with a WARNING: the vendor's documentation says the
 *     features it uses are there, but it wasn't checked.
 * <li>Below MINIMUM it logs an ERROR, prints it to stderr and throws
 *     IllegalStateException: SeeSaw would knowingly give wrong results, so
 *     the application must not run.
 * </ul>
 * MINIMUM is 11; DbSupportVerify passes on 18, 21 and 23.
 * If an older version behaves differently, lower the constants to cover it
 * and choose another class for it in step 4, for example
 * {@code if (compare(major, minor, X, Y) < 0) return new OldOracleDbSupport(conn);}.
 * Each message ends with a link to the samples' README,
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">Versions</a>.
 * <p>
 * {@code final} because it is a sample: it may be moved to a registered
 * package, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-registered-creator">CONTRIBUTING.md,
 * From sample to registered creator</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class OracleDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(OracleDbSupportCreator.class.getName());

  /** Where the messages point: the samples' README, "Versions". */
  public static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions";

  /**
   * The oldest version that has what {@link OracleDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 11, MINIMUM_MINOR = 0;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify {@code --creator} passes on an older server.
   */
  public static final int OLDEST_MAJOR = 18, OLDEST_MINOR = 0;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify passes there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 23, NEWEST_MINOR = 26;

  /** A public no-argument constructor, for the service loader. */
  public OracleDbSupportCreator() {
  }

  /**
   * {@inheritDoc}
   * @throws IllegalStateException if SeeSaw must not run with this server;
   *         the message says why and what to do
   */
  @Override
  public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
    String server;
    int major;
    int minor;
    try {
      // 1. Is this my database?
      if (!"oracle".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      major = dbMeta.getDatabaseMajorVersion();
      minor = dbMeta.getDatabaseMinorVersion();
    } catch (SQLException ex) {
      logger.log(WARNING, getClass().getSimpleName()
                 + ": can't read the database metadata; the next creator is tried. See "
                 + README, ex);
      return null;
    }
    // 2. Which server versions?
    if (compare(major, minor, MINIMUM_MAJOR, MINIMUM_MINOR) < 0)
      throw fail(server + " is older than " + getClass().getSimpleName() + ".MINIMUM "
                 + MINIMUM_MAJOR + "." + MINIMUM_MINOR + "; OracleDbSupport needs features it"
                 + " doesn't have, so SeeSaw won't run. To support it, run DbSupportProbe on"
                 + " it, finish the draft it writes, check that with DbSupportVerify --draft,"
                 + " and send the report. See " + README);
    if (compare(major, minor, OLDEST_MAJOR, OLDEST_MINOR) < 0)
      logger.log(WARNING, () -> server + " is older than " + getClass().getSimpleName()
                 + ".OLDEST " + OLDEST_MAJOR + "." + OLDEST_MINOR + ", the oldest version"
                 + " OracleDbSupport was checked on; using it anyway. Run DbSupportVerify"
                 + " --creator on it, then lower OLDEST. See " + README);
    else if (compare(major, minor, NEWEST_MAJOR, NEWEST_MINOR) > 0)
      logger.log(INFO, () -> server + " is newer than " + getClass().getSimpleName()
                 + " was checked on (" + NEWEST_MAJOR + "." + NEWEST_MINOR
                 + "); run DbSupportVerify --creator on it. See " + README);
    // 3. Which driver? The Oracle JDBC driver; OracleDbSupport checks its setting.
    // 4. Pick the class.
    return new OracleDbSupport(sharedConnection);
  }

  /**
   * Log the message as an ERROR, print it to stderr, which a log
   * configuration can't hide, and return the exception to throw.
   */
  private static IllegalStateException fail(String msg) {
    logger.log(ERROR, msg);
    System.err.println("ERROR: " + msg);
    return new IllegalStateException(msg);
  }

  private static int compare(int major, int minor, int otherMajor, int otherMinor) {
    return major != otherMajor ? Integer.compare(major, otherMajor)
                               : Integer.compare(minor, otherMinor);
  }
}
// vi: sw=2 ts=8
