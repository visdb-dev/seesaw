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
 * constructor. A date/time field also takes an {@link SsDateTimeFormat},
 * made with a builder.
 *
 * <h2>Behaviour</h2>
 * A formatted field checks the text as it is typed, shows the result through its
 * {@link dev.visdb.seesaw.decorators.Decorator}, and keeps focus while the text is
 * not valid, so an invalid value does not reach the database. If the column allows
 * null, clearing the field stores null.
 * A null value shows as empty text; typing into it switches to the
 * field's formatter.
 * <p>
 * The date/time and masked fields use one mask for display and edit.
 * A date/time field's text is parsed strictly by the field's own type, with
 * {@code DateTimeConverter}; a timestamp in the DST gap is an error. Its
 * value is a {@link java.time.LocalDate}, {@link java.time.LocalTime} or
 * {@link java.time.LocalDateTime}. The
 * value must fit the bound column: losing the time of day, or the date, is
 * an error; more fraction of second digits than the column's scale is a
 * warning.
 * A TIME or TIMESTAMP field shows as many fraction of second digits as the
 * column's scale, none if not bound, or the digits its
 * {@link SsDateTimeFormat} sets. All of the digits are shown;
 * when typing, trailing digits may be left blank. A value with more digits
 * than the field shows is a warning, an edit would drop them.
 * The number fields have two formats: the edit format, used while the field
 * has focus, shows the exact value; the display format may show fewer fraction
 * digits, and SsCurrencyField shows the currency symbol. SsCurrencyField's
 * edit format shows at least the display's fraction digits, so $12.30 edits
 * as 12.30. A number field's
 * integer and fraction digits are limits, set by the application or taken
 * from a DECIMAL or NUMERIC column's precision and scale; the field never
 * truncates or rounds a value. A value that does not fit the application's
 * limits is an error. For the column's limits, too many integer digits is an
 * error, but too many fraction digits is not: the value is sent to the
 * database, which typically rounds it. The display rounds half up.
 *
 * <h2>Validation messages</h2>
 * A field's checks return a
 * {@link dev.visdb.seesaw.utils.SsComponent.ValidationCheck}: OK, a warning,
 * or an error. A message is short, since it may be shown in a small space. It
 * starts with the column, from
 * {@link dev.visdb.seesaw.utils.SsComponent#getDisplayColumnName()}, then
 * says what is wrong, with the limit after "max". A limit set by the
 * application, or a value that would lose a whole part, is an error. Losing
 * only low order digits to the column is a warning, with "DB rounds"; the
 * value is still sent to the database. For example:
 * <table class="striped">
 * <caption>Messages</caption>
 * <thead><tr><th>Severity</th><th>Message</th></tr></thead>
 * <tbody>
 * <tr><td>Error</td><td>{@code price: format mismatch, ##/##/####}</td></tr>
 * <tr><td>Error</td><td>{@code price: null not allowed}</td></tr>
 * <tr><td>Error</td><td>{@code price: 5 integer digits, max 3}</td></tr>
 * <tr><td>Warning</td><td>{@code price: 3 decimals, max 2; DB rounds}</td></tr>
 * <tr><td>Error</td><td>{@code ship_date: 02/30/2020 is not a valid date}</td></tr>
 * <tr><td>Error</td><td>{@code ship_date: DATE drops the time}</td></tr>
 * <tr><td>Warning</td><td>{@code updated: 6 second decimals, max 3; DB rounds}</td></tr>
 * </tbody>
 * </table>
 * "format mismatch" is for text that does not have the field's form, such as
 * an incomplete mask. Text that has the form but is not a date/time, such as
 * 02/30/2020, 24:00:00 or a time in the DST gap, makes the converter throw
 * {@link DateTimeConverter.InvalidDateTimeException}, whose
 * {@code reason()} follows the text in the message. A custom date/time
 * converter can throw it to get the same messages.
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
