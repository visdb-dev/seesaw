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
 * <h2>Choosing the database</h2>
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
 * H2, HSQLDB, PostgreSQL, MySQL, MariaDB and Oracle are supported out of the
 * box, from a minimum version upward; an older server, MySQL's driver on a
 * MariaDB server, or Oracle's driver without a setting SeeSaw needs throws
 * {@code IllegalStateException}, with a message that says what to do. For
 * Derby there is a sample to copy. For versions, driver settings and what to
 * watch out for with each database, see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md">contrib/dbsupport
 * README</a>.
 * <h2>Checking an installation</h2>
 * Run DbSupportVerify once at each site, against the production database
 * and with the application's JDBC driver and driver settings, and again
 * after upgrading the database, the driver or SeeSaw. It checks that the
 * {@code DbSupport} the factory picks is the one you expect and that its
 * answers match the database; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#checking-an-installation">seesaw-tools
 * README, Checking an installation</a>.
 *
 * <h2>Adding a database</h2>
 * Extend {@code DbSupportBase}, write a {@code DbSupportCreator} that returns it,
 * and register the creator with
 * {@code @ServiceProvider(path = "SS/DbSupport/<id>",
 * service = DbSupportCreator.class, position = 500)}; an application's creator
 * always takes a position below 1000. {@code PostgreSqlDbSupportCreator} is a
 * good model. To write one for a new database, start with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>,
 * which drafts it.
 * See {@code DbSupportCreator} for the lookup order, what a creator checks
 * (product, server version, driver), and the position ranges.
 *
 * <h2>DbOps base classes</h2>
 * {@code DbOpsBase} implements {@code DbOps} with the common behaviour, including
 * clearing the bound components before a new row is edited. {@code DbOpsCreator}
 * can be set as a global option to supply a {@code DbOps} for every
 * {@code RowsModel} that is created without one.
 */
package dev.visdb.seesaw.datasources.products;
