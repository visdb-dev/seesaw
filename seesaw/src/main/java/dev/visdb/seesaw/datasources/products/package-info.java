/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

/**
 * Support for specific database products, and the base classes for an
 * application's {@link dev.visdb.seesaw.datasources.DbOps}.
 *
 * <h2 id="choosing-the-database">Choosing the database</h2>
 * Call {@code DbSupportFactory.setDbSupportGlobalOption(connection)} once the
 * connection exists. It looks up a {@code DbSupportCreator} for the product named in
 * the connection's metadata and installs the resulting
 * {@link dev.visdb.seesaw.datasources.DbSupport} as a global option.
 * It looks in {@code SS/DbSupport/<exact product name>}, then
 * {@code SS/DbSupport/<id>}, a short lowercase id such as {@code sqlserver},
 * then {@code SS/DbSupport/any}. If no creator matches, a plain
 * {@code DbSupportBase} with default behavior is used and an ERROR is logged
 * (issue <a href="https://github.com/visdb-dev/seesaw/issues/116">116</a> asks
 * whether that should throw instead).
 *
 * <h2 id="databases">Databases</h2>
 * SeeSaw supports these out of the box; there is nothing to register.
 * <table class="striped">
 * <caption>Built-in databases</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>DbSupport</th><th>Minimum version</th>
 *     <th>Checked on</th><th>Driver checked</th><th>Notes</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>H2</td><td>h2</td><td>{@link H2DbSupport}</td>
 *     <td>any</td><td>2.5.252 and 2.6.260</td><td>its own</td><td></td></tr>
 * <tr><td>HSQLDB</td><td>hsqldb</td><td>{@link HsqldbDbSupport}</td>
 *     <td>{@value HsqldbDbSupportCreator#MINIMUM_MAJOR}.{@value HsqldbDbSupportCreator#MINIMUM_MINOR}</td>
 *     <td>{@value HsqldbDbSupportCreator#OLDEST_MAJOR}.{@value HsqldbDbSupportCreator#OLDEST_MINOR}
 *     to {@value HsqldbDbSupportCreator#NEWEST_MAJOR}.{@value HsqldbDbSupportCreator#NEWEST_MINOR}</td>
 *     <td>its own, 2.7.4</td>
 *     <td><a href="HsqldbDbSupport.html#watch-out-for">what to watch out for</a></td></tr>
 * <tr><td>PostgreSQL</td><td>postgresql</td><td>{@link PostgreSqlDbSupport}</td>
 *     <td>{@value PostgreSqlDbSupportCreator#MINIMUM_MAJOR}.{@value PostgreSqlDbSupportCreator#MINIMUM_MINOR}</td>
 *     <td>{@value PostgreSqlDbSupportCreator#OLDEST_MAJOR}.{@value PostgreSqlDbSupportCreator#OLDEST_MINOR}
 *     to {@value PostgreSqlDbSupportCreator#NEWEST_MAJOR}.{@value PostgreSqlDbSupportCreator#NEWEST_MINOR}</td>
 *     <td>PostgreSQL JDBC Driver 42.7.15</td>
 *     <td><a href="PostgreSqlDbSupport.html#watch-out-for">what to watch out for</a></td></tr>
 * <tr><td>MySQL</td><td>mysql</td><td>{@link MySqlDbSupport}</td>
 *     <td>{@value MySqlDbSupportCreator#MINIMUM_MAJOR}.{@value MySqlDbSupportCreator#MINIMUM_MINOR}</td>
 *     <td>{@value MySqlDbSupportCreator#OLDEST_MAJOR}.{@value MySqlDbSupportCreator#OLDEST_MINOR}
 *     to {@value MySqlDbSupportCreator#NEWEST_MAJOR}.{@value MySqlDbSupportCreator#NEWEST_MINOR}</td>
 *     <td>MySQL Connector/J 26.10.0</td>
 *     <td><a href="MySqlDbSupport.html#watch-out-for">what to watch out for</a></td></tr>
 * <tr><td>MariaDB</td><td>mariadb</td><td>{@link MariaDbDbSupport}</td>
 *     <td>{@value MariaDbDbSupportCreator#MINIMUM_MAJOR}.{@value MariaDbDbSupportCreator#MINIMUM_MINOR}</td>
 *     <td>{@value MariaDbDbSupportCreator#OLDEST_MAJOR}.{@value MariaDbDbSupportCreator#OLDEST_MINOR}
 *     to {@value MariaDbDbSupportCreator#NEWEST_MAJOR}.{@value MariaDbDbSupportCreator#NEWEST_MINOR}</td>
 *     <td>MariaDB Connector/J 4.0.0, 3.5.11</td>
 *     <td><a href="MariaDbDbSupport.html#watch-out-for">what to watch out for</a></td></tr>
 * <tr><td>Oracle</td><td>oracle</td><td>{@link OracleDbSupport}</td>
 *     <td>{@value OracleDbSupportCreator#MINIMUM_MAJOR}.{@value OracleDbSupportCreator#MINIMUM_MINOR}</td>
 *     <td>{@value OracleDbSupportCreator#OLDEST_MAJOR}.{@value OracleDbSupportCreator#OLDEST_MINOR}
 *     to {@value OracleDbSupportCreator#NEWEST_MAJOR}.{@value OracleDbSupportCreator#NEWEST_MINOR}</td>
 *     <td>Oracle JDBC driver 23.26.4.0.0</td>
 *     <td>needs the driver setting
 *     <a href="OracleDbSupport.html#driver-setting">J2EE13Compliant</a>;
 *     <a href="OracleDbSupport.html#watch-out-for">what to watch out for</a></td></tr>
 * </tbody>
 * </table>
 * "Checked on" is the oldest and the newest server version that passed
 * DbSupportVerify; each class lists every one, with a link to the saved
 * DbSupportProbe results. Below the minimum version, with MySQL's driver on a
 * MariaDB server, or without the setting Oracle's driver needs,
 * {@code setDbSupportGlobalOption} throws {@code IllegalStateException} with a
 * message that says what to do; see <a href="#versions">Versions</a>. For some
 * databases DbSupportVerify also reports ISSUE, a known problem in SeeSaw
 * itself.
 *
 * <table class="striped">
 * <caption>Other databases</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>Status</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>Apache Derby</td><td>derby</td><td>a sample to copy, not built in:
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#derby">edits can be lost</a>,
 *     <a href="https://github.com/visdb-dev/seesaw/issues/129">issue 129</a></td></tr>
 * <tr><td>SQL Server</td><td>sqlserver</td><td>not supported, the driver
 *     refuses a scroll-insensitive updatable result set;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/105">issue 105</a></td></tr>
 * <tr><td>SQLite</td><td>sqlite</td><td>not supported, the driver has no
 *     updatable result sets;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/113">issue 113</a></td></tr>
 * <tr><td>DuckDB</td><td>duckdb</td><td>not supported, the driver has no
 *     updatable result sets;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/114">issue 114</a></td></tr>
 * <tr><td>Db2</td><td>db2</td><td>not probed yet;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/117">issue 117</a></td></tr>
 * </tbody>
 * </table>
 * For a database that isn't built in, see
 * <a href="#adding-a-database">Adding a database</a>.
 *
 * <h2 id="versions">Versions</h2>
 * Each creator, except H2's, has three version constants, each a major and
 * minor version, in this order, oldest first:
 * <ul>
 * <li>{@code MINIMUM}: the oldest version that has the features its
 *     {@code DbSupport} uses, from the vendor's documentation (for HSQLDB, the
 *     oldest version that passed DbSupportVerify).</li>
 * <li>{@code OLDEST}: the oldest version DbSupportVerify passed on.</li>
 * <li>{@code NEWEST}: the newest version DbSupportVerify passed on.</li>
 * </ul>
 * {@code MINIMUM} and {@code OLDEST} can be equal. The creator compares the
 * server's version with them:
 * <table class="striped">
 * <caption>What a creator does with a server's version</caption>
 * <thead>
 * <tr><th>The server's version is</th><th>What the creator does</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>{@code OLDEST} or newer</td>
 *     <td>Returns its {@code DbSupport}. If the server is also newer than
 *     {@code NEWEST}, it logs an INFO line asking you to run DbSupportVerify
 *     on it.</td></tr>
 * <tr><td>{@code MINIMUM} or newer, but older than {@code OLDEST}</td>
 *     <td>Returns its {@code DbSupport} with a WARNING: the features should be
 *     there, but nobody checked. Run DbSupportVerify and
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#sending-a-report">send
 *     the result</a>.</td></tr>
 * <tr><td>Older than {@code MINIMUM}</td>
 *     <td>Logs an ERROR, prints it to stderr and throws
 *     {@code IllegalStateException}: SeeSaw would knowingly give wrong
 *     results, so the application stops.</td></tr>
 * </tbody>
 * </table>
 * To run on a server older than {@code MINIMUM}:
 * <ol>
 * <li>Run DbSupportProbe on it and finish the draft it writes; see
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#fixing-what-the-probe-finds">seesaw-tools
 *     README, Fixing what the probe finds</a>.</li>
 * <li>Check the draft with DbSupportVerify {@code --draft}.</li>
 * <li>Register its creator in your application under the same id, with a
 *     position below 1000, so it's tried before the built-in one. If the
 *     probe's facts match the built-in class's, register instead a creator
 *     that returns that class for the older version.</li>
 * <li>Please
 *     <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#sending-a-report">send
 *     the report</a>.</li>
 * </ol>
 * If a creator can't read the connection's metadata, it logs a WARNING with
 * the exception and returns null, so the next creator is tried.
 * <p>
 * A creator also refuses a server for other reasons:
 * <a href="MySqlDbSupportCreator.html#mariadb-server">MySQL's driver on a
 * MariaDB server</a>,
 * <a href="PostgreSqlDbSupportCreator.html#look-alikes">a database that isn't
 * PostgreSQL but reports that name</a>, and
 * <a href="OracleDbSupport.html#driver-setting">Oracle's driver setting</a>.
 *
 * <h2 id="checking-an-installation">Checking an installation</h2>
 * Run DbSupportVerify once at each site, against the production database
 * and with the application's JDBC driver and driver settings, and again
 * after upgrading the database, the driver or SeeSaw. It checks that the
 * {@code DbSupport} the factory picks is the one you expect and that its
 * answers match the database; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">seesaw-tools
 * README, Checking an installation</a>.
 *
 * <h2 id="adding-a-database">Adding a database</h2>
 * Extend {@code DbSupportBase}, write a {@code DbSupportCreator} that returns it,
 * and register the creator with
 * {@code @ServiceProvider(path = "SS/DbSupport/<id>",
 * service = DbSupportCreator.class, position = 500)}; an application's creator
 * always takes a position below 1000. {@code PostgreSqlDbSupportCreator} is a
 * good model. If there is a sample for the database, copy it; see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#using-a-sample">contrib/dbsupport
 * README, Using a sample</a>. To write one for a new database, start with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>,
 * which drafts it. Without a creator for it, SeeSaw runs on
 * {@code DbSupportBase}, and row numbers, rounding and dates may be wrong.
 * <p>
 * To give other answers than a built-in class does, extend that class and
 * register a creator for yours the same way, under the same id ({@code H2} in
 * capitals for H2); it's tried before the built-in one.
 * <p>
 * See {@code DbSupportCreator} for the lookup order, what a creator checks
 * (product, server version, driver), and the position ranges.
 *
 * <h2 id="dbops-base-classes">DbOps base classes</h2>
 * {@code DbOpsBase} implements {@code DbOps} with the common behaviour, including
 * clearing the bound components before a new row is edited. {@code DbOpsCreator}
 * can be set as a global option to supply a {@code DbOps} for every
 * {@code RowsModel} that is created without one.
 */
package dev.visdb.seesaw.datasources.products;
