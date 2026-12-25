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

import dev.visdb.seesaw.datasources.DbSupport;

/**
 * Should be at least one of these for a supported database. It creates a
 * {@link DbSupport} that works with the database specified by the
 * DatabaseMetaData.
 * These are placed in {@code META-INF} using an annotation like
 * {@snippet lang="java":
 * @ServiceProvider(path = "SS/DbSupport/postgresql", service = DbSupportCreator.class,
 *                  position = 500)
 * }
 *
 * <h2>Where to register</h2>
 * {@link DbSupportFactory} searches these folders, in order; within a folder
 * the creators are tried in {@code position} order. The first creator that
 * returns non null ends the search.
 * <ol>
 * <li>{@code SS/DbSupport/<exact product name>}, the
 *     {@code getDatabaseProductName()} string; for example
 *     {@code SS/DbSupport/H2}.
 * <li>{@code SS/DbSupport/<id>}, the short lowercase id from
 *     {@link DbSupportFactory#databaseId(String)}; for example
 *     {@code sqlserver} for "Microsoft SQL Server" and {@code db2} for
 *     "DB2/LINUXX8664".
 * <li>{@code SS/DbSupport/any}, for a creator that recognizes its database
 *     from the metadata itself, such as a fork that reports another product's
 *     name (CockroachDB reports "PostgreSQL").
 * </ol>
 * To replace a built-in creator, register yours in its {@code <id>} folder;
 * {@code any} isn't reached unless the built-in returns null.
 * <p>
 * If no creator matches, the factory uses a plain {@link DbSupportBase}.
 * <p>
 * Register under the id. Use the exact product name only when it is plain
 * letters and digits, as with H2; a "/" in the name makes nested folders,
 * and spaces or other characters in a path are untested.
 *
 * <h2>What a creator does</h2>
 * A creator decides whether the connection is a database, and version, that
 * it was written for, then picks the class:
 * <ol>
 * <li>Is this my database? Check the product name; for a fork, also
 *     {@code getDatabaseProductVersion()}. For example MariaDB through
 *     MySQL's driver reports "MySQL" with a version like
 *     "5.5.5-10.11.6-MariaDB".
 * <li>Which server versions? Prefer {@code getDatabaseMajorVersion()} and
 *     {@code getDatabaseMinorVersion()} to parsing the version string.
 * <li>Which driver? Check {@code getDriverName()} and
 *     {@code getDriverMajorVersion()} when a method depends on the driver,
 *     such as java.time support.
 * <li>Pick the class, or return null so the next creator is tried.
 *     A difference of a method or two is a constructor flag; a larger one is
 *     a subclass.
 * </ol>
 * A creator only selects; it does not set global state, or run queries
 * other than one that tells a fork from its original, or checks a driver
 * setting. Return null for a database it wasn't written for; throw
 * IllegalStateException, after logging an ERROR that says what to do, for a
 * server or driver setting SeeSaw would give wrong results with. The DbSupport may keep the version numbers
 * it was built for, but not the DatabaseMetaData, which belongs to the
 * connection.
 *
 * <h2>position</h2>
 * Lower {@code position} values are tried first, and creators without a
 * position are tried after all positioned ones.
 * <table class="striped">
 * <caption>position ranges</caption>
 * <thead><tr><th>Who<th>position</thead>
 * <tbody>
 * <tr><td>An application's own creator<td>below 1000
 * <tr><td>A creator from another jar, version specific<td>5000 to 5999
 * <tr><td>A creator from another jar, general<td>6000 to 6999
 * <tr><td>Built in, in the seesaw jar<td>none
 * </tbody>
 * </table>
 * Always give your creator a position below 1000; without one it ties with
 * the built in creator, and which is tried first depends on the class path.
 * To replace one specific creator, {@code supersedes} is an alternative.
 * <a href="https://bits.netbeans.org/dev/javadoc/org-openide-util-lookup/org/openide/util/lookup/ServiceProvider.html">
 * See @ServiceProvider javadoc</a>.
 */
public interface DbSupportCreator {
  /**
   * Create a DbSupport for the connection. The DatabaseMetaData belongs
   * to the connection; use it to check the product, versions and driver.
   * If this creator can't construct a DbSupport for the metadata, return null.
   *
   * @param sharedConnection
   * @param dbMeta
   * @return may be null
   */
  DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta);
}
// vi: sw=2 ts=8
