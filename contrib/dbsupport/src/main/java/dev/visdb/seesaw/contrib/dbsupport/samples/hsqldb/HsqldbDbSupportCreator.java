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

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

import static java.lang.System.Logger.Level.INFO;
import static java.lang.System.Logger.Level.WARNING;

/**
 * Creates a {@link HsqldbDbSupport} for HSQLDB 2.7 and newer; a sample, see
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples}.
 * <p>
 * To use it, copy it with {@link HsqldbDbSupport} and register it, with a
 * position below 1000 so it is tried before any contrib or built-in creator:
 * {@snippet :
 * @ServiceProvider(path = "SS/DbSupport/hsqldb", service = DbSupportCreator.class,
 *                  position = 500)
 * }
 * Then run DbSupportVerify with {@code --creator} against your server; see
 * the seesaw-tools README, "Samples".
 * <p>
 * <b>Versions.</b> This creator decides which server versions get which
 * class; {@code position} plays no part in that, it only orders creators.
 * It accepts HSQLDB from {@link #OLDEST_MAJOR}.{@link #OLDEST_MINOR} up, with
 * no upper limit. An older server gets a WARNING and null, so the factory
 * tries the next creator; a server newer than
 * {@link #NEWEST_MAJOR}.{@link #NEWEST_MINOR} is accepted with an INFO line.
 * If an older version behaves differently, lower the constants to cover it
 * and choose another class for it in step 4, for example
 * {@code if (compare(major, minor, X, Y) < 0) return new OldHsqldbDbSupport(conn);}.
 */
public class HsqldbDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(HsqldbDbSupportCreator.class.getName());

  /**
   * The oldest version this class was checked on, major and minor. Lower
   * it to use an older server once DbSupportVerify {@code --creator}
   * passes there.
   */
  public static final int OLDEST_MAJOR = 2, OLDEST_MINOR = 7;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify passes there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 2, NEWEST_MINOR = 7;

  /** A public no-argument constructor, for the service loader. */
  public HsqldbDbSupportCreator() {
  }

  @Override
  public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
    try {
      // 1. Is this my database?
      if (!"hsqldb".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      // 2. Which server versions?
      int major = dbMeta.getDatabaseMajorVersion();
      int minor = dbMeta.getDatabaseMinorVersion();
      String server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      if (compare(major, minor, OLDEST_MAJOR, OLDEST_MINOR) < 0) {
        logger.log(WARNING, () -> server + " is older than " + getClass().getSimpleName()
                   + ".OLDEST_MAJOR/MINOR " + OLDEST_MAJOR + "." + OLDEST_MINOR
                   + ", so this creator doesn't accept it and the next creator is tried."
                   + " To use this one, run DbSupportVerify --creator on it, then lower them.");
        return null;
      }
      if (compare(major, minor, NEWEST_MAJOR, NEWEST_MINOR) > 0)
        logger.log(INFO, () -> server + " is newer than " + getClass().getSimpleName()
                   + " was checked on (" + NEWEST_MAJOR + "." + NEWEST_MINOR
                   + "); run DbSupportVerify --creator on it");
      // 3. Which driver? Nothing here depends on it.
      // 4. Pick the class.
      return new HsqldbDbSupport(sharedConnection);
    } catch (SQLException ex) {
      logger.log(WARNING, getClass().getSimpleName()
                 + ": can't read the database metadata; using the next creator", ex);
      return null;
    }
  }

  private static int compare(int major, int minor, int otherMajor, int otherMinor) {
    return major != otherMajor ? Integer.compare(major, otherMajor)
                               : Integer.compare(minor, otherMinor);
  }
}
// vi: sw=2 ts=8
