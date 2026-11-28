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
 * Formatted fields: bound components based on
 * {@link javax.swing.JFormattedTextField} for dates, times, numbers and masked
 * text.
 *
 * <h2>Fields</h2>
 * <table class="striped">
 * <caption>Formatted fields</caption>
 * <thead><tr><th>Component</th><th>Column</th></tr></thead>
 * <tbody>
 * <tr><td>SsDateField, SsTimeField, SsTimestampField</td><td>DATE, TIME, TIMESTAMP</td></tr>
 * <tr><td>SsIntegerField</td><td>Integer types</td></tr>
 * <tr><td>SsNumericField, SsCurrencyField, SsPercentField</td><td>Decimal and floating types</td></tr>
 * <tr><td>SsSSNField</td><td>Text in US social security number form</td></tr>
 * <tr><td>SsFormattedTextField</td><td>Anything, with a formatter you supply</td></tr>
 * </tbody>
 * </table>
 * {@code SsFormat} names the built-in formats and can be passed to a field's
 * constructor.
 *
 * <h2>Behaviour</h2>
 * A formatted field checks the text as it is typed, shows the result through its
 * {@link dev.visdb.seesaw.decorators.Decorator}, and keeps focus while the text is
 * not valid, so an invalid value does not reach the database. If the column allows
 * null, clearing the field stores null.
 * (Say here what is displayed for null, and how display and edit formats differ.)
 *
 * <h2>Formatter factories</h2>
 * Each field gets its formatters from a formatter factory. {@code FormatterFactory}
 * is the base; {@code SsFormatterFactory} and {@code MaskFormatterFactory} are built
 * with their {@code Builder} and take care of null handling.
 * {@code SsNumberFormatter} accepts a number only if the whole text parses.
 *
 * <h2>Writing a field</h2>
 * Extend {@code SsFormattedTextField}, or {@code NumberField} for numbers, and
 * supply a formatter factory. {@code SsDateField} is a short example.
 */
package dev.visdb.seesaw.formatting;

// public class package_info
// {
// }
// vi: sw=2 ts=8
