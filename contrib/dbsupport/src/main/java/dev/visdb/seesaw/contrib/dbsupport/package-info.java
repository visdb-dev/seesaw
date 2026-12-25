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
 * README</a>. The databases that are built in, with their versions, and those
 * SeeSaw doesn't support are listed in
 * {@link dev.visdb.seesaw.datasources.products}.
 * <p>
 * <b>The samples are provided as is, without warranty of any kind.</b>
 * Each is checked only against the database and driver versions its class
 * javadoc names, with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#dbsupportverify">DbSupportVerify</a>;
 * nothing else about them is tested. If one is wrong, or not checked on your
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
 * The sample classes are {@code final}, because a sample may later move into
 * the seesaw jar and be removed from here. In a copy,
 * remove {@code final} if you want to extend it.
 * <p>
 * A sample for database id {@code <id>}, see
 * {@link dev.visdb.seesaw.datasources.products.DbSupportFactory#databaseId(String)
 * DbSupportFactory.databaseId}, is in
 * {@code dev.visdb.seesaw.contrib.dbsupport.<id>}.
 *
 * <table class="striped">
 * <caption>Samples</caption>
 * <thead>
 * <tr><th>Database</th><th>Id</th><th>Sample</th><th>Notes</th></tr>
 * </thead>
 * <tbody>
 * <tr><td>Apache Derby</td><td>derby</td>
 *     <td>{@link dev.visdb.seesaw.contrib.dbsupport.derby.DerbyDbSupport}</td>
 *     <td>for trying SeeSaw, <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#derby">edits
 *     can be lost</a>;
 *     <a href="https://github.com/visdb-dev/seesaw/issues/129">issue 129</a></td></tr>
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
 * <p>
 * A sample's creator accepts its database from a minimum version upward, and
 * throws below it; see the
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/contrib/dbsupport/README.md#versions">README,
 * Versions</a>.
 * <p>
 * <b>Evidence.</b> A sample implements what
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">DbSupportProbe</a>
 * found; the saved results, for the built-in databases too, are in
 * <a href="https://github.com/visdb-dev/seesaw/tree/main/contrib/dbsupport/probe-results">contrib/dbsupport/probe-results</a>,
 * one directory per database id.
 */
package dev.visdb.seesaw.contrib.dbsupport;
