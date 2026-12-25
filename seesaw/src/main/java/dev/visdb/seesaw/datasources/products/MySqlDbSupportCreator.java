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
 * Creates a {@link MySqlDbSupport} for MySQL 8.0 and newer. Built in:
 * {@link DbSupportFactory} finds it.
 * <p>
 * MySQL Connector/J connected to a MariaDB server reports the product
 * name "MySQL" and a version such as {@code 11.4.14-MariaDB}. The two
 * servers differ in ways SeeSaw sees, such as how TIME and TIMESTAMP
 * round, so the creator throws: use MariaDB Connector/J, which gets a
 * {@link MariaDbDbSupport}.
 * <p>
 * <b>Versions.</b> The creator compares the server's version with three
 * constants:
 * <ul>
 * <li>From {@link #OLDEST_MAJOR OLDEST} up, with no upper limit, it
 *     returns a MySqlDbSupport. A server newer than {@link #NEWEST_MAJOR NEWEST}
 *     gets an INFO line.
 * <li>From {@link #MINIMUM_MAJOR MINIMUM} up to OLDEST it returns a
 *     MySqlDbSupport with a WARNING: the vendor's documentation says the
 *     features it uses are there, but it wasn't checked.
 * <li>Below MINIMUM it logs an ERROR, prints it to stderr and throws
 *     IllegalStateException: SeeSaw would knowingly give wrong results, so
 *     the application must not run.
 * </ul>
 * MINIMUM is 8.0, which added {@code ROW_NUMBER() OVER ()}. DbSupportVerify
 * passes on MySQL 8.0.46 and 8.4.13.
 * <p>
 * To use another DbSupport, for this or any version, register a creator of
 * your own under {@code SS/DbSupport/mysql} with a position below 1000; it is
 * tried before this one. See {@link DbSupportCreator} and the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">contrib/dbsupport
 * README, Versions</a>.
 */
@ServiceProvider(path = "SS/DbSupport/mysql", service = DbSupportCreator.class)
public class MySqlDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(MySqlDbSupportCreator.class.getName());

  /**
   * The oldest version that has what {@link MySqlDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 8, MINIMUM_MINOR = 0;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify passes on an older server.
   */
  public static final int OLDEST_MAJOR = 8, OLDEST_MINOR = 0;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify passes there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 8, NEWEST_MINOR = 4;

  /** A public no-argument constructor, for the service loader. */
  public MySqlDbSupportCreator() {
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
      if (!"mysql".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      if (dbMeta.getDatabaseProductVersion().contains("MariaDB"))
        throw CreatorChecks.fail(logger, server
            + ": MySQL Connector/J is connected to a MariaDB server; SeeSaw won't run with"
            + " MySqlDbSupport there, MariaDB rounds TIME and TIMESTAMP differently. Use"
            + " MariaDB Connector/J with a jdbc:mariadb: URL; SeeSaw has a DbSupport for it."
            + " See " + CreatorChecks.README);
      version = new Version(dbMeta.getDatabaseMajorVersion(), dbMeta.getDatabaseMinorVersion());
    } catch (SQLException ex) {
      CreatorChecks.noMetadata(logger, "MySqlDbSupportCreator", ex);
      return null;
    }
    // 2. Which server versions?
    CreatorChecks.version(logger, "MySqlDbSupportCreator", "MySqlDbSupport", server, version,
                          new Version(MINIMUM_MAJOR, MINIMUM_MINOR),
                          new Version(OLDEST_MAJOR, OLDEST_MINOR),
                          new Version(NEWEST_MAJOR, NEWEST_MINOR));
    // 3. Which driver? Connector/J; MariaDB Connector/J on a MySQL server
    // also reports "MySQL" and wasn't checked.
    // 4. Pick the class.
    return new MySqlDbSupport(sharedConnection);
  }
}
// vi: sw=2 ts=8
