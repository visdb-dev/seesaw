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
 *
 * <h2>Formatter families and constructors</h2>
 * There are two families of formatted fields; each field also has a
 * constructor that takes a formatter factory, for a custom format.
 * <dl>
 * <dt>Mask: SsDateField, SsTimeField, SsTimestampField, SsSSNField</dt>
 * <dd>A {@code MaskFormatterFactory} gives one mask for display and edit;
 * typing fills the mask's places. A date/time field's constructor takes an
 * {@link SsDateTimeFormat}, made with a builder: date order and separator,
 * or a locale, and the fraction of second digits, by default the column's
 * scale. It also takes an {@link SsFormat} constant, a preset, such as
 * {@link SsFormat#DATE_DDMMYYYY_SLASH}; with no argument it uses the
 * default. A paste that does not fit the mask is a warning.
 * SsSSNField has a fixed mask.</dd>
 * <dt>Number: SsIntegerField, SsNumericField, SsCurrencyField, SsPercentField</dt>
 * <dd>An {@code SsFormatterFactory} gives a {@link java.text.DecimalFormat}
 * edit format, and a display format used while the field does not have
 * focus. The constructors take the integer and fraction digit limits,
 * and a locale; a limit not given comes from the column's precision and
 * scale. See {@code NumberField}.</dd>
 * </dl>
 * {@code SsFormattedTextField} itself takes a formatter or a formatter
 * factory.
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
 * database, which rounds or truncates it as the column's
 * {@link dev.visdb.seesaw.datasources.ColumnInfo#rounding() rounding} says.
 * The display format shows what the database will store: it rounds the
 * same way, or half up if the rounding is not known.
 *
 * <h2>Validation messages</h2>
 * A field's checks return a
 * {@link dev.visdb.seesaw.utils.SsComponent.ValidationCheck}: OK, a warning,
 * or an error. A message is short, since it may be shown in a small space. It
 * starts with the column, from
 * {@link dev.visdb.seesaw.utils.SsComponent#getDisplayColumnName()}, then
 * says what is wrong, with the limit after "max". A limit set by the
 * application, or a value that would lose a whole part, is an error. Losing
 * only low order digits to the column is a warning that says what the
 * database does with them, from the column's
 * {@link dev.visdb.seesaw.datasources.ColumnInfo ColumnInfo}: "DB rounds",
 * "DB truncates", or "DB may round" if not known; the value is still sent
 * to the database. A time that would round up to midnight says what the
 * database stores, see
 * {@link dev.visdb.seesaw.datasources.DbSupport#endOfDayRounding
 * endOfDayRounding}, or is an error if the database rejects it.
 * For example:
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
 * <tr><td>Error</td><td>{@code ship_date: year 0000, min 0001}</td></tr>
 * <tr><td>Warning</td><td>{@code ship_date: DB holds 0000-00-00}</td></tr>
 * <tr><td>Warning</td><td>{@code updated: 6 second decimals, max 3; DB rounds}</td></tr>
 * <tr><td>Warning</td><td>{@code updated: 4 second decimals, max 3; DB truncates}</td></tr>
 * <tr><td>Warning</td><td>{@code ship_time: 2 second decimals, max 1; DB stores 24:00:00}</td></tr>
 * <tr><td>Error</td><td>{@code ship_time: 2 second decimals, max 1; DB rejects a time that rounds to midnight}</td></tr>
 * </tbody>
 * </table>
 * "format mismatch" is for text that does not have the field's form, such as
 * an incomplete mask. Text that has the form but is not a date/time, such as
 * 02/30/2020, 24:00:00 or a time in the DST gap, makes the converter throw
 * {@link DateTimeConverter.InvalidDateTimeException}, whose
 * {@code reason()} follows the text in the message. A custom date/time
 * converter can throw it to get the same messages.
 * <p>
 * A date before 0001 or after 9999 is an error when bound; databases
 * reject or change it. A value the database holds that java.time can't,
 * such as MySQL's zero date or a TIME of 24:00:00, shows as an empty field
 * with a warning; nothing is written unless the user enters a value.
 *
 * <h2>Formatter factories</h2>
 * Each field gets its formatters from a formatter factory. {@code FormatterFactory}
 * is the base; {@code SsFormatterFactory} and {@code MaskFormatterFactory} are built
 * with their {@code Builder} and take care of null handling.
 * {@code SsNumberFormatter} accepts a number only if the whole text parses.
 *
 * <h2>Creating a field component</h2>
 * To implement a format that's not offered, you can pass a formatter
 * factory to the field's factory constructor. To make it a class, extend
 * the field and pass the factory to {@code super}, as {@code SsSSNField}
 * does. By family:
 * <dl>
 * <dt>Date/time</dt>
 * <dd>A {@code MaskFormatterFactory} with a {@link DateTimeConverter};
 * the converter's edit pattern is the mask's places, in order. For
 * example, a 2 digit year:
 * <pre>{@code
 * SsDateField field = new SsDateField(new MaskFormatterFactory.Builder<>("##/##/##")
 *     .ssFormat(SsFormat.DATE)
 *     .stringValidator(DateTimeField::stringValidator)
 *     .converter(new DateTimeConverter(DateTimeConverter.Kind.DATE, "MMddyy"))
 *     .placeholderCharacter('_')
 *     .build());
 * }</pre>
 * A 2 digit year is 2000 to 2099, so a 1999 value shows as 99 and an
 * edit makes it 2099. A field made this way does not take its fraction
 * of second digits from the column; that needs an {@link SsDateTimeFormat}.</dd>
 * <dt>Mask</dt>
 * <dd>A {@code MaskFormatterFactory}; the value is a String. For example,
 * a part number such as AB-1234, stored with the '-':
 * <pre>{@code
 * SsFormattedTextField field = new SsFormattedTextField(
 *     new MaskFormatterFactory.Builder<>("UU-####")
 *         .ssFormat(SsFormat.CUSTOM)
 *         .valueContainsLiterals(true)
 *         .placeholderCharacter('_')
 *         .build());
 * }</pre></dd>
 * <dt>Number</dt>
 * <dd>An {@code SsFormatterFactory} with an {@code SsNumberFormatter} for
 * edit and for display. For example, a display with a unit, 1,234.5 kg:
 * <pre>{@code
 * SsNumericField field = new SsNumericField(new SsFormatterFactory.Builder<>()
 *     .ssFormat(SsFormat.CUSTOM)
 *     .displayFormatter(new SsNumberFormatter(new DecimalFormat("#,##0.### kg")))
 *     .editFormatter(new SsNumberFormatter(new DecimalFormat("0.#########")))
 *     .build());
 * }</pre>
 * The field sets the formats' fraction digits from its limits,
 * {@code NumberField.setFractionDigits} or the column's scale; the
 * pattern's fraction digits are not used.</dd>
 * </dl>
 * {@code ssFormat} is required: the type, such as {@link SsFormat#DATE},
 * or {@link SsFormat#CUSTOM}.
 */
package dev.visdb.seesaw.formatting;

// public class package_info
// {
// }
// vi: sw=2 ts=8
