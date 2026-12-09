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
 * {@code DbSupportBase} with default behavior is used.
 * H2 is supported out of the box ({@code H2DbSupport}).
 *
 * <h2>Adding a database</h2>
 * Extend {@code DbSupportBase}, write a {@code DbSupportCreator} that returns it,
 * and register the creator with
 * {@code @ServiceProvider(path = "SS/DbSupport/<id>",
 * service = DbSupportCreator.class, position = 500)}; an application's creator
 * always takes a position below 1000. {@code H2DbSupportCreator} is the model to
 * copy. See {@code DbSupportCreator} for the lookup order, what a creator checks
 * (product, server version, driver), and the position ranges.
 *
 * <h2>DbOps base classes</h2>
 * {@code DbOpsBase} implements {@code DbOps} with the common behaviour, including
 * clearing the bound components before a new row is edited. {@code DbOpsCreator}
 * can be set as a global option to supply a {@code DbOps} for every
 * {@code RowsModel} that is created without one.
 */
package dev.visdb.seesaw.datasources.products;
