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
 * SeeSaw doesn't support out of the box; start with the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md">contrib/dbsupport
 * README</a>, which lists each database and its status.
 * <p>
 * <b>Registered and samples.</b> A registered DbSupport would live in
 * {@code dev.visdb.seesaw.contrib.dbsupport.<id>} with a
 * {@code @ServiceProvider} creator, so DbSupportFactory finds it. None is
 * registered yet. The samples, in
 * {@link dev.visdb.seesaw.contrib.dbsupport.samples
 * dev.visdb.seesaw.contrib.dbsupport.samples}{@code .<id>}, are not
 * registered; an application copies one, see below. {@code <id>} is the
 * database id from
 * {@link dev.visdb.seesaw.datasources.products.DbSupportFactory#databaseId(String)
 * DbSupportFactory.databaseId}.
 *
 * <table class="striped">
 * <caption>Embedded databases</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>Status</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>H2</td><td>h2</td><td>built in:
 *     {@link dev.visdb.seesaw.datasources.products.H2DbSupport}</td></tr>
 * <tr><td>HSQLDB</td><td>hsqldb</td><td>sample:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.hsqldb.HsqldbDbSupport}</td></tr>
 * <tr><td>Apache Derby</td><td>derby</td><td>sample:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.derby.DerbyDbSupport}</td></tr>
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
 * <tr><td>PostgreSQL</td><td>postgresql</td><td>sample:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.postgresql.PostgreSqlDbSupport}</td></tr>
 * <tr><td>MySQL</td><td>mysql</td><td>sample:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.mysql.MySqlDbSupport}</td></tr>
 * <tr><td>MariaDB</td><td>mariadb</td><td>sample:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.mariadb.MariaDbDbSupport}</td></tr>
 * <tr><td>Oracle</td><td>oracle</td><td>sample, needs the driver setting
 *     {@code oracle.jdbc.J2EE13Compliant=true}:
 *     {@link dev.visdb.seesaw.contrib.dbsupport.samples.oracle.OracleDbSupport}</td></tr>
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
 *     contrib or built-in creator.</li>
 * <li>Run DbSupportVerify with {@code --creator} once at each site, against
 *     the production database and driver; see
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#samples">seesaw-tools
 *     README, Samples</a>.</li>
 * </ol>
 * Each creator accepts its database from a minimum version upward, and
 * throws below it; see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">README,
 * Versions</a>.
 * <p>
 * <b>Evidence.</b> Each sample implements what
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>
 * found;
 * the saved results are in
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results">contrib/dbsupport/probe-results</a>,
 * one directory per database id.
 */
package dev.visdb.seesaw.contrib.dbsupport;
