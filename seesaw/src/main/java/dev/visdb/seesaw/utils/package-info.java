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
 * The contract shared by all bound components, global options, and helpers.
 *
 * <h2>The component contract</h2>
 * {@link dev.visdb.seesaw.utils.SsComponent} is the interface every bound component
 * implements. Its default methods provide binding, validation, decoration and
 * access to the bound column, so that a component class has little to write.
 * Application code uses it to bind and configure components. Its class
 * documentation explains how to write a new component.
 *
 * <h2>Global options</h2>
 * {@code Globals} holds application-wide options, each identified by its type; for
 * example the decorator style, the default
 * {@link dev.visdb.seesaw.html.SsHtml}, and the
 * {@link dev.visdb.seesaw.datasources.DbSupport}.
 * <p>
 * (TODO: A table of all option types and their defaults belongs here.)
 * <p>
 * {@code SeeSawInitialization} lets an application or an add-on run code during
 * {@link dev.visdb.seesaw.SeeSaw#init()}, before the library sets its defaults.
 *
 * <h2>Other application-facing types</h2>
 * <ul>
 * <li>{@code SyncManager}: keeps a navigation combo box and the current row of a
 *     {@code RowsModel} in step.
 * <li>{@code ImageLimits}: limits applied when an image is decoded, so that a very
 *     large or crafted image cannot exhaust memory.
 * <li>{@code Version}: the library version.
 * <li>{@code SsUtils}: assorted helpers, for example finding the
 *     {@code RowsModel} of a component.
 * </ul>
 *
 * <h2>Internal</h2>
 * {@code LookupDefaults}, {@code SsTextSupport}, {@code ZoomCanvas} and
 * {@code JStuff} support the library's own classes.
 */
package dev.visdb.seesaw.utils;
