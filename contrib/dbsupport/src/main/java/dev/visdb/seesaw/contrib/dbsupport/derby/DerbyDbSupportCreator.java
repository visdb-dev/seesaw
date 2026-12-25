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
 * Creates a {@link DerbyDbSupport} for Apache Derby 10.15 and newer; a sample, see
 * {@link dev.visdb.seesaw.contrib.dbsupport}.
 * <p>
 * For every Derby it accepts, it logs an ERROR, also printed to stderr:
 * edits can be lost
 * (<a href="https://github.com/visdb-dev/seesaw/issues/129">issue 129</a>).
 * It doesn't throw, so SeeSaw can be tried on Derby.
 * <p>
 * To use it, copy it with {@link DerbyDbSupport} and register it, with a
 * position below 1000 so it is tried before any other creator:
 * {@snippet :
 * @ServiceProvider(path = "SS/DbSupport/derby", service = DbSupportCreator.class,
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
 *     returns a DerbyDbSupport. A server newer than {@link #NEWEST_MAJOR NEWEST}
 *     gets an INFO line.
 * <li>From {@link #MINIMUM_MAJOR MINIMUM} up to OLDEST it returns a
 *     DerbyDbSupport with a WARNING: the vendor's documentation says the
 *     features it uses are there, but it wasn't checked.
 * <li>Below MINIMUM it logs an ERROR, prints it to stderr and throws
 *     IllegalStateException: SeeSaw would knowingly give wrong results, so
 *     the application must not run.
 * </ul>
 * MINIMUM is 10.4, which added {@code ROW_NUMBER() OVER ()}.
 * If an older version behaves differently, lower the constants to cover it
 * and choose another class for it in step 4, for example
 * {@code if (compare(major, minor, X, Y) < 0) return new OldDerbyDbSupport(conn);}.
 * Each message ends with a link to the contrib/dbsupport README,
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">Versions</a>.
 * <p>
 * {@code final} because it is a sample: if issue 129 is fixed it may be built
 * into the seesaw jar, and this copy removed; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/CONTRIBUTING.md#from-sample-to-built-in">CONTRIBUTING.md,
 * From sample to built in</a>.
 * In your own copy, remove {@code final} if you want to extend it.
 */
public final class DerbyDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(DerbyDbSupportCreator.class.getName());

  /** Where the version messages point: the README, "Versions". */
  public static final String README
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions";

  /** Where the lost edits ERROR points: the README, "Watch out for", Derby. */
  private static final String WATCH_OUT
      = "https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#derby";

  /**
   * The oldest version that has what {@link DerbyDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 10, MINIMUM_MINOR = 4;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify {@code --creator} passes on an older server.
   */
  public static final int OLDEST_MAJOR = 10, OLDEST_MINOR = 15;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify gives the same results there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 10, NEWEST_MINOR = 17;

  /** A public no-argument constructor, for the service loader. */
  public DerbyDbSupportCreator() {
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
      if (!"derby".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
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
                 + MINIMUM_MAJOR + "." + MINIMUM_MINOR + "; DerbyDbSupport needs features it"
                 + " doesn't have, so SeeSaw won't run. To support it, run DbSupportProbe on"
                 + " it, finish the draft it writes, check that with DbSupportVerify --draft,"
                 + " and send the report. See " + README);
    if (compare(major, minor, OLDEST_MAJOR, OLDEST_MINOR) < 0)
      logger.log(WARNING, () -> server + " is older than " + getClass().getSimpleName()
                 + ".OLDEST " + OLDEST_MAJOR + "." + OLDEST_MINOR + ", the oldest version"
                 + " DerbyDbSupport was checked on; using it anyway. Run DbSupportVerify"
                 + " --creator on it, then lower OLDEST. See " + README);
    else if (compare(major, minor, NEWEST_MAJOR, NEWEST_MINOR) > 0)
      logger.log(INFO, () -> server + " is newer than " + getClass().getSimpleName()
                 + " was checked on (" + NEWEST_MAJOR + "." + NEWEST_MINOR
                 + "); run DbSupportVerify --creator on it. See " + README);
    // 3. Which driver? Every one checked loses edits, so say so, loudly.
    error(server + ": SeeSaw runs on Derby, but edits can be lost, without an error"
          + " message. Derby's driver doesn't commit a changed row when SeeSaw expects,"
          + " and may skip a change after another query on the connection. Don't use it for"
          + " data you need to keep. See https://github.com/visdb-dev/seesaw/issues/129 and "
          + WATCH_OUT);
    // 4. Pick the class.
    return new DerbyDbSupport(sharedConnection);
  }

  /**
   * Log the message as an ERROR, print it to stderr, which a log
   * configuration can't hide, and return the exception to throw.
   */
  private static IllegalStateException fail(String msg) {
    error(msg);
    return new IllegalStateException(msg);
  }

  private static void error(String msg) {
    logger.log(ERROR, msg);
    System.err.println("ERROR: " + msg);
  }

  private static int compare(int major, int minor, int otherMajor, int otherMinor) {
    return major != otherMajor ? Integer.compare(major, otherMajor)
                               : Integer.compare(minor, otherMinor);
  }
}
// vi: sw=2 ts=8
