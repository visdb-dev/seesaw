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

/**
 * Sample {@link dev.visdb.seesaw.datasources.DbSupport} classes for databases
 * SeeSaw doesn't support out of the box, one package per database id; start
 * with the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md">contrib/dbsupport
 * README</a>, which lists each database, its status and what to watch out for.
 * <p>
 * <b>The samples are provided as is, without warranty of any kind.</b>
 * Each is checked only against the database and driver versions its class
 * javadoc names, with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#dbsupportverify">DbSupportVerify</a>;
 * nothing else about them is tested. If one is wrong or untested for your
 * version, send a DbSupportProbe report; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#sending-a-report">seesaw-tools
 * README, Sending a report</a>.
 * <p>
 * The sample creators have no {@code @ServiceProvider}, so DbSupportFactory
 * never picks them; an application copies one from
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/src/main/java/dev/visdb/seesaw/contrib/dbsupport">GitHub</a>
 * and registers it. This jar isn't on Maven Central. New samples appear on
 * GitHub, between releases of SeeSaw.
 * <p>
 * The sample classes are {@code final}: once a sample has proven itself it
 * moves into the seesaw jar and is removed from here. In a copy,
 * remove {@code final} if you want to extend it.
 * <p>
 * A sample for database id {@code <id>}, see
 * {@link dev.visdb.seesaw.datasources.products.DbSupportFactory#databaseId(String)
 * DbSupportFactory.databaseId}, is in
 * {@code dev.visdb.seesaw.contrib.dbsupport.<id>}.
 *
 * <table class="striped">
 * <caption>Embedded databases</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>Status</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>H2</td><td>h2</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.H2DbSupport}</td></tr>
 * <tr><td>HSQLDB</td><td>hsqldb</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.HsqldbDbSupport}</td></tr>
 * <tr><td>Apache Derby</td><td>derby</td><td>sample, edits can be lost,
 *     <a href="https://github.com/visdb-dev/seesaw/issues/129">issue 129</a>:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.derby.DerbyDbSupport}</td></tr>
 * <tr><td>SQLite</td><td>sqlite</td><td>not supported, the driver has no
 *     updatable result sets;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/113">issue 113</a></td></tr>
 * <tr><td>DuckDB</td><td>duckdb</td><td>not supported, the driver has no
 *     updatable result sets;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/114">issue 114</a></td></tr>
 * </tbody>
 * </table>
 *
 * <table class="striped">
 * <caption>Server databases</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>Status</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>PostgreSQL</td><td>postgresql</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.PostgreSqlDbSupport}</td></tr>
 * <tr><td>MySQL</td><td>mysql</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.MySqlDbSupport}</td></tr>
 * <tr><td>MariaDB</td><td>mariadb</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.MariaDbDbSupport}</td></tr>
 * <tr><td>Oracle</td><td>oracle</td><td>built in, needs the driver setting
 *     {@code oracle.jdbc.J2EE13Compliant=true}:
 *     {@link dev.visdb.seesaw.datasources.products.OracleDbSupport}</td></tr>
 * <tr><td>SQL Server</td><td>sqlserver</td><td>not supported, the driver
 *     refuses a scroll-insensitive updatable result set;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/105">issue 105</a></td></tr>
 * <tr><td>Db2</td><td>db2</td><td>not probed yet;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/117">issue 117</a></td></tr>
 * </tbody>
 * </table>
 *
 * <p>
 * <b>Adopting a sample.</b>
 * <ol>
 * <li>Copy the DbSupport class and its creator into the application.</li>
 * <li>Add the {@code @ServiceProvider} line that the creator's javadoc
 *     shows, with a position below 1000, so it is tried before any
 *     other creator.</li>
 * <li>Run DbSupportVerify with {@code --creator} once at each site, against
 *     the production database and driver; see
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#samples">seesaw-tools
 *     README, Samples</a>.</li>
 * </ol>
 * To give other answers than a built-in class does, extend that class and
 * register a creator for yours the same way.
 * <p>
 * Each creator, built in or sample, accepts its database from a minimum
 * version upward, and throws below it; see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">README,
 * Versions</a>.
 * <p>
 * <b>Evidence.</b> Each DbSupport, built in or sample, implements what
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>
 * found;
 * the saved results are in
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results">contrib/dbsupport/probe-results</a>,
 * one directory per database id.
 */
package dev.visdb.seesaw.contrib.dbsupport;
