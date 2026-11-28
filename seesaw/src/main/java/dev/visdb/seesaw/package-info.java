/**
 * Data-aware Swing components that display and edit the columns of a
 * {@link javax.sql.RowSet}.
 * <p>
 * Each component in this package is a standard Swing component that is also an
 * {@link dev.visdb.seesaw.utils.SsComponent}. A component is <em>bound</em> to one
 * column of a {@link dev.visdb.seesaw.navigate.RowsModel}, which wraps the RowSet.
 * The component shows the column's value for the current row, writes the user's
 * edits back to the RowSet, takes part in undo and redo, and shows whether its
 * value is valid.
 *
 * <h2>Getting started</h2>
 * <ol>
 * <li>Call {@link dev.visdb.seesaw.SeeSaw#init()} once, before creating components.
 * <li>Tell the library which database it is talking to, with
 *     {@link dev.visdb.seesaw.datasources.products.DbSupportFactory#setDbSupportGlobalOption}.
 * <li>Create and execute a RowSet, and wrap it with
 *     {@link dev.visdb.seesaw.navigate.RowsModel#create(javax.sql.RowSet)}.
 * <li>Create components and bind each to a column, for example
 *     {@code new SsTextField(rowsModel, "name")} or
 *     {@code rowsModel.bind(component, "name")}.
 * <li>Add an {@link dev.visdb.seesaw.SsDataNavigator} for the same RowsModel so the
 *     user can move between rows, insert, delete, commit and undo.
 * </ol>
 * (TODO: A short compiled example belongs here as a snippet.)
 *
 * <h2>Components</h2>
 * <table class="striped">
 * <caption>Components by kind of column</caption>
 * <thead><tr><th>Component</th><th>Use</th></tr></thead>
 * <tbody>
 * <tr><td>SsTextField, SsTextArea</td><td>Text, and any type that converts to text</td></tr>
 * <tr><td>SsLabel</td><td>Read-only display</td></tr>
 * <tr><td>SsCheckBox</td><td>Boolean or numeric column shown as a check box</td></tr>
 * <tr><td>SsSlider</td><td>Numeric column</td></tr>
 * <tr><td>SsComboBox1, SsComboBox2</td><td>A stored key shown as one or two display values from a fixed list</td></tr>
 * <tr><td>SsDbComboBox2</td><td>A stored key shown as display values read from a query</td></tr>
 * <tr><td>SsList1</td><td>A column holding a collection (SQL ARRAY or a delimited string)</td></tr>
 * <tr><td>SsImage</td><td>Binary column holding an image</td></tr>
 * <tr><td>SsTable</td><td>The whole RowSet as a grid</td></tr>
 * <tr><td>SsDataNavigator</td><td>Navigation and row operations for a RowsModel</td></tr>
 * </tbody>
 * </table>
 * Formatted fields for dates, times, numbers and masks are in
 * {@link dev.visdb.seesaw.formatting}.
 *
 * <h2>Related packages</h2>
 * {@link dev.visdb.seesaw.navigate} (the row model and its events),
 * {@link dev.visdb.seesaw.decorators} (validation and visual state),
 * {@link dev.visdb.seesaw.datasources} (database access and type conversion),
 * {@link dev.visdb.seesaw.html} (how text that may be HTML is shown).
 */
package dev.visdb.seesaw;
