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
 * Creates an {@link OracleDbSupport} for Oracle 11 and newer. Built in:
 * {@link DbSupportFactory} finds it.
 * <p>
 * {@link OracleDbSupport}'s constructor checks a driver setting SeeSaw
 * needs and throws if it's off; see that class.
 * <p>
 * <b>Versions.</b> {@link #MINIMUM_MAJOR MINIMUM} is Oracle 11. The driver
 * reports 18.4 as version 18.0, so {@link #OLDEST_MAJOR OLDEST} is 18.0.
 * What the creator does with a server older than MINIMUM or OLDEST, or newer
 * than {@link #NEWEST_MAJOR NEWEST}, is in the package's
 * <a href="package-summary.html#versions">Versions</a>; the versions checked
 * are in {@link OracleDbSupport}.
 * <p>
 * To use another DbSupport, for this or any version, register a creator of
 * your own under {@code SS/DbSupport/oracle} with a position below 1000; it is
 * tried before this one. See {@link DbSupportCreator}.
 */
@ServiceProvider(path = "SS/DbSupport/oracle", service = DbSupportCreator.class)
public class OracleDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(OracleDbSupportCreator.class.getName());

  /**
   * The oldest version that has what {@link OracleDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 11, MINIMUM_MINOR = 0;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify passes on an older server.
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
    Version version;
    try {
      // 1. Is this my database?
      if (!"oracle".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      version = new Version(dbMeta.getDatabaseMajorVersion(), dbMeta.getDatabaseMinorVersion());
    } catch (SQLException ex) {
      CreatorChecks.noMetadata(logger, "OracleDbSupportCreator", ex);
      return null;
    }
    // 2. Which server versions?
    CreatorChecks.version(logger, "OracleDbSupportCreator", "OracleDbSupport", server, version,
                          new Version(MINIMUM_MAJOR, MINIMUM_MINOR),
                          new Version(OLDEST_MAJOR, OLDEST_MINOR),
                          new Version(NEWEST_MAJOR, NEWEST_MINOR));
    // 3. Which driver? The Oracle JDBC driver; OracleDbSupport checks its setting.
    // 4. Pick the class.
    return new OracleDbSupport(sharedConnection);
  }
}
// vi: sw=2 ts=8
