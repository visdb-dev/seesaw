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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.openide.util.lookup.ServiceProvider;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.CreatorChecks.Version;

import static java.lang.System.Logger.Level.WARNING;

/**
 * Creates a {@link PostgreSqlDbSupport} for PostgreSQL 9.0 and newer.
 * Built in: {@link DbSupportFactory} finds it.
 *
 * <h2 id="look-alikes">Look-alikes</h2>
 * Databases that speak PostgreSQL's protocol and report its product name,
 * such as CockroachDB, Amazon Redshift, YugabyteDB and Greenplum, aren't
 * PostgreSQL: the creator recognizes them by {@code SELECT version()} and
 * returns null with a WARNING, so the next creator is tried. If there is none,
 * {@link DbSupportFactory} uses {@link DbSupportBase} and logs an ERROR.
 * Run <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>
 * on one of them for a DbSupport of its own, and register its creator under
 * {@code SS/DbSupport/postgresql}, with a position below 1000, or under
 * {@code SS/DbSupport/any}; the creator must recognize the database, as this
 * one does.
 * <p>
 * If {@code SELECT version()} fails, the creator logs a WARNING and takes the
 * server as PostgreSQL. If it is one of the databases above, SeeSaw's answers
 * may be wrong.
 *
 * <h2 id="versions">Versions</h2>
 * {@link #MINIMUM_MAJOR MINIMUM} is 9.0.
 * What the creator does with a server older than MINIMUM or OLDEST, or newer
 * than {@link #NEWEST_MAJOR NEWEST}, is in the package's
 * <a href="package-summary.html#versions">Versions</a>; the versions checked
 * are in {@link PostgreSqlDbSupport}.
 * <p>
 * To use another DbSupport, for this or any version, register a creator of
 * your own under {@code SS/DbSupport/postgresql} with a position below 1000; it is
 * tried before this one. See {@link DbSupportCreator}.
 */
@ServiceProvider(path = "SS/DbSupport/postgresql", service = DbSupportCreator.class)
public class PostgreSqlDbSupportCreator implements DbSupportCreator {
  private static final System.Logger logger
      = System.getLogger(PostgreSqlDbSupportCreator.class.getName());

  /** Where the look-alike messages point: this class's javadoc. */
  private static final String LOOK_ALIKES_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "PostgreSqlDbSupportCreator.html#look-alikes";

  /**
   * The oldest version that has what {@link PostgreSqlDbSupport} uses, from the
   * vendor's documentation, major and minor. Below it the creator throws.
   */
  public static final int MINIMUM_MAJOR = 9, MINIMUM_MINOR = 0;

  /**
   * The oldest version this class was checked on, major and minor; from
   * MINIMUM up to here it's used with a WARNING. Lower it once
   * DbSupportVerify passes on an older server.
   */
  public static final int OLDEST_MAJOR = 9, OLDEST_MINOR = 6;

  /**
   * The newest version this class was checked on. A newer server is
   * accepted; raise this once DbSupportVerify passes there, which also
   * stops the INFO line.
   */
  public static final int NEWEST_MAJOR = 18, NEWEST_MINOR = 7;

  /** A public no-argument constructor, for the service loader. */
  public PostgreSqlDbSupportCreator() {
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
      if (!"postgresql".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName())))
        return null;
      server = dbMeta.getDatabaseProductName() + " " + dbMeta.getDatabaseProductVersion();
      String fork = fork(sharedConnection);
      if (fork != null) {
        logger.log(WARNING, () -> server + " is " + fork + ", not PostgreSQL, so "
                   + getClass().getSimpleName() + " doesn't accept it and the next creator"
                   + " is tried. Run DbSupportProbe on it; see " + LOOK_ALIKES_DOC);
        return null;
      }
      version = new Version(dbMeta.getDatabaseMajorVersion(), dbMeta.getDatabaseMinorVersion());
    } catch (SQLException ex) {
      CreatorChecks.noMetadata(logger, "PostgreSqlDbSupportCreator", ex);
      return null;
    }
    // 2. Which server versions?
    CreatorChecks.version(logger, "PostgreSqlDbSupportCreator", "PostgreSqlDbSupport",
                          server, version, new Version(MINIMUM_MAJOR, MINIMUM_MINOR),
                          new Version(OLDEST_MAJOR, OLDEST_MINOR),
                          new Version(NEWEST_MAJOR, NEWEST_MINOR));
    // 3. Which driver? Nothing here depends on it.
    // 4. Pick the class.
    return new PostgreSqlDbSupport(sharedConnection);
  }

  /**
   * Which PostgreSQL look-alike this is, from {@code SELECT version()}.
   * @return its name; null for PostgreSQL, for no connection, or if the
   *         query fails (logged as a WARNING)
   */
  private static String fork(Connection conn) {
    if (conn == null)
      return null;
    try (Statement stmt = conn.createStatement();
         ResultSet rs = stmt.executeQuery("SELECT version()")) {
      String version = rs.next() ? rs.getString(1) : null;
      if (version == null)
        return null;
      for (String fork : FORKS)
        if (version.contains(fork))
          return fork.equals("-YB-") ? "YugabyteDB" : fork;
      return null;
    } catch (SQLException ex) {
      logger.log(WARNING, "PostgreSqlDbSupportCreator: SELECT version() failed; taking the"
                 + " server as PostgreSQL. See " + LOOK_ALIKES_DOC, ex);
      return null;
    }
  }

  /** What {@code version()} says for the look-alikes; "-YB-" is YugabyteDB. */
  private static final String[] FORKS = { "CockroachDB", "Redshift", "-YB-", "Greenplum" };
}
// vi: sw=2 ts=8
