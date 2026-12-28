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

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import org.openide.util.lookup.ServiceProvider;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.CreatorChecks.Version;

/**
 * Creates an {@link HsqldbDbSupport} for HSQLDB 2.4 and newer. Built in:
 * {@link DbSupportFactory} finds it.
 * <p>
 * <b>Versions.</b> {@link #MINIMUM_MAJOR MINIMUM} is the oldest version
 * checked: HSQLDB 2.3 and older fail java.time (DbSupportVerify V4).
 * What the creator does with a server older than MINIMUM or OLDEST, or newer
 * than {@link #NEWEST_MAJOR NEWEST}, is in the package's
 * <a href="package-summary.html#versions">Versions</a>; the versions checked
 * are in {@link HsqldbDbSupport}.
 * <p>
 * To use another DbSupport, for this or any version, register a creator of
 * your own under {@code SS/DbSupport/hsqldb} with a position below 1000; it is
 * tried before this one. See {@link DbSupportCreator}.
 */
@ServiceProvider(path = "SS/DbSupport/hsqldb", service = DbSupportCreator.class)
public class HsqldbDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(HsqldbDbSupportCreator.class.getName());

  /**
   * The oldest version that has what {@link HsqldbDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 2, MINIMUM_MINOR = 4;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify passes on an older server.
   */
  public static final int OLDEST_MAJOR = 2, OLDEST_MINOR = 4;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify passes there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 2, NEWEST_MINOR = 7;

  /** A public no-argument constructor, for the service loader. */
  public HsqldbDbSupportCreator() {
  }

  /**
   * {@inheritDoc}
   * @throws IllegalStateException if SeeSaw must not run with this server;
   *         the message says why and what to do
   */
  @Override
  public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
    String server;
    Version version;
    try {
      // 1. Is this my database?
      if (!"hsqldb".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      version = new Version(dbMeta.getDatabaseMajorVersion(), dbMeta.getDatabaseMinorVersion());
    } catch (SQLException ex) {
      CreatorChecks.noMetadata(logger, "HsqldbDbSupportCreator", ex);
      return null;
    }
    // 2. Which server versions?
    CreatorChecks.version(logger, "HsqldbDbSupportCreator", "HsqldbDbSupport", server, version,
                          new Version(MINIMUM_MAJOR, MINIMUM_MINOR),
                          new Version(OLDEST_MAJOR, OLDEST_MINOR),
                          new Version(NEWEST_MAJOR, NEWEST_MINOR));
    // 3. Which driver? Nothing here depends on it.
    // 4. Pick the class.
    return new HsqldbDbSupport(sharedConnection);
  }
}
// vi: sw=2 ts=8
