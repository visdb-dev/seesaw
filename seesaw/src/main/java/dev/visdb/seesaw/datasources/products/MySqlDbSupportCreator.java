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
 *
 * <h2 id="mariadb-server">MySQL's driver on a MariaDB server</h2>
 * MySQL Connector/J connected to a MariaDB server reports the product
 * name "MySQL" and a version such as {@code 11.4.14-MariaDB}. The two
 * servers differ in ways SeeSaw sees, such as how TIME and TIMESTAMP
 * round, so the creator throws. Use MariaDB Connector/J, with a
 * {@code jdbc:mariadb:} URL; it reports "MariaDB", and gets a
 * {@link MariaDbDbSupport}.
 *
 * <h2 id="versions">Versions</h2>
 * {@link #MINIMUM_MAJOR MINIMUM} is 8.0, which added
 * {@code ROW_NUMBER() OVER ()}.
 * What the creator does with a server older than MINIMUM or OLDEST, or newer
 * than {@link #NEWEST_MAJOR NEWEST}, is in the package's
 * <a href="package-summary.html#versions">Versions</a>; the versions checked
 * are in {@link MySqlDbSupport}.
 * <p>
 * To use another DbSupport, for this or any version, register a creator of
 * your own under {@code SS/DbSupport/mysql} with a position below 1000; it is
 * tried before this one. See {@link DbSupportCreator}.
 */
@ServiceProvider(path = "SS/DbSupport/mysql", service = DbSupportCreator.class)
public class MySqlDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(MySqlDbSupportCreator.class.getName());

  /** Where the MariaDB server message points: this class's javadoc. */
  private static final String MARIADB_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "MySqlDbSupportCreator.html#mariadb-server";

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
            + " See " + MARIADB_DOC);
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
