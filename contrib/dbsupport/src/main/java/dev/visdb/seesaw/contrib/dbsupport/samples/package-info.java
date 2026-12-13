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
 * Sample DbSupport classes, one package per database id; see
 * {@link dev.visdb.seesaw.contrib.dbsupport} for the list and how to adopt one.
 * <p>
 * <b>The samples are provided as is, without warranty of any kind.</b>
 * Each is checked only against the database and driver versions its class
 * javadoc names, with
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#dbsupportverify">DbSupportVerify</a>;
 * nothing else about them is tested.
 * Check one against your own database before relying on it, and if it
 * is wrong or untested for your version, send a DbSupportProbe report; see
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md#sending-a-report">seesaw-tools
 * README, Sending a report</a>.
 * <p>
 * The sample creators have no {@code @ServiceProvider}, so DbSupportFactory
 * never picks them; an application that copies one registers it.
 * <p>
 * The sample classes are {@code final}: once a sample has proven itself it
 * moves to a registered package and is removed from here. In a copy,
 * remove {@code final} if you want to extend it.
 */
package dev.visdb.seesaw.contrib.dbsupport.samples;
