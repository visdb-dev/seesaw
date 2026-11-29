/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2024-2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.utils;

import java.sql.Array;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.util.EventListener;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.sql.RowSet;
import javax.sql.rowset.CachedRowSet;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.text.JTextComponent;

import dev.visdb.seesaw.SsCheckBox;
import dev.visdb.seesaw.datasources.DbSupport.DbReader;
import dev.visdb.seesaw.datasources.DbSupport.DbUpdater;
import dev.visdb.seesaw.datasources.DbSupport.RunnableSQL;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.decorators.Decorator;
import dev.visdb.seesaw.decorators.TextDecorator;
import dev.visdb.seesaw.formatting.SsFormat;
import dev.visdb.seesaw.formatting.SsFormattedTextField;
import dev.visdb.seesaw.html.SsHtml;
import dev.visdb.seesaw.html.SsHtmlPresenter;
import dev.visdb.seesaw.navigate.ColumnChangeStartEvent;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.navigate.UndoRedo;
import dev.visdb.seesaw.navigate.UndoRedo.Change;

import static dev.visdb.seesaw.utils.SsUtils.findRowsModel;

/**
 * This Interface presents a {@link RowSet} column presented by the visual
 * components in the Seesaw library. It has default methods supporting binding
 * a {@linkplain RowSet} column to this component, DBMS access with type conversion,
 * undo/redo, validation, decoration. Most of these default methods bounce
 * to an internal SsCommon class and would be declared final if java
 * supported that. A database column is associated
 * with this component via {@link RowsModel#bind(SsComponent,String) }.
 * There are only two methods, and the Hook, that need to be implemented
 * by the visual component: {@link #cleanField() }, {@link #getSsComponentHook() }.
 * See {@link Hook} for a complete example.
 * <p>
 * The basic components for application use and/or subclassing are found in
 * <a href="../package-summary.html">core components</a>.
 * They are subclassed into a
 * <a href="../package-summary.html">compatibility layer</a>
 * as a replacement for the
 * <a href="https://github.com/bpangburn/swingset">original SwingSet library</a>.
 * <p>
 * There are several methods that are typically overridden; they
 * perform customization, receive notification, and do verification:
 * {@link #customInit() },
 * {@link #checkColumnType(JDBCType) }, {@link #metadataChange() },
 * {@link #finishBind() }, {@link #baseValidate() }, {@link #componentValidate()},
 * and {@link #createDefaultDecorator()}. Component developers should be aware
 * of the method {@link #isComposite()}; override it to return true if the
 * component contains JComponents and some of these descendant components may
 * be focused.
 * <p>
 * The methods for reading and updating database columns are
 * {@link #getColumnText() getColumn*()} and {@link #setColumnText(String) setColumn*}.
 * With {@link #getColumnText() }, {@link #setColumnText(String) }
 * and {@link #getColumnObject(Class) } values are converted as needed,
 * see {@link dev.visdb.seesaw.datasources.ConvertType}.
 * For unhandled {@code JDBCType}s, {@link #getColumn() }
 * and {@link #setColumn(Object) } are available;
 * see {@link #setColumnReader(DbReader)}
 * and {@link #setColumnUpdater(DbUpdater) }.
 * <p>
 * There are methods about column state, status and metadata;
 * like {@link #getAllowNull() [sg]etAllowNull()}, {@link #isDirty() },
 * {@link #getColumnJDBCType() }.
 * <p>
 * There are multiple levels of validation.
 * Validation is executed in the
 * following order, see {@link allValidate};
 * if there's an error, validation stops, and see {@link ValidationResult}.
 * <ol>
 * <li>{@code baseValidate()} - SsComponent method, defaults true<br>
 * This checks that the SsComponent's value is more or less correct.
 * For example a mask formatter's valid indicator,
 * {@link javax.swing.JFormattedTextField#isEditValid};
 * or a {@link dev.visdb.seesaw.SsTextField} subclass could check that there's
 * only alpha characters.
 * <li>{@code componentValidate()} - SsComponent method default true<br>
 * Typically a subclass of something that does baseValidate, can use this for more
 * specific validation.
 * <li>check rowsModel.hasError(SsComponent)
 * <li>instance validation - Application specific validation, per component instance,
 * specified by {@link #setValidationCondition} or {@link #setTextValidationCondition}.
 * <br>
 * For example check for specific values; or other columns or ...
 * Can check constraints while editing and avoid errors at commit.
 * </ol>
 * <p>
 * There are {@link Decorator}s that visually indicate the components state.
 * <p>
 * When creating an SsComponent, typical usage: {@snippet lang="java":
 *     class MyComponent extends SomeJComponent implements SsComponent {
 *         MyComponent() {
 *             // ...
 *             // finishSsCommon() MUST BE CALLED AT END OF CONSTRUCTOR
 *             finishSsCommon(); // @link substring="finishSsCommon" target="SsComponent#finishSsCommon"
 *         }
 *     }
 * }
 */
public interface SsComponent extends RSC {
  /**
   * Initialize component to an empty or default value.
   * Action could be conditioned on getAllowNull() or whatever.
   */
  void cleanField();

  /**
   * Return the {@linkplain Hook} used by SsCommon.
   * An SsComponent must create a Hook.
   * See {@link Hook} for a complete example.
   * <p>
   * <b>Generally should not be used except by SsCommon</b>.
   * @return Hook
   */
  Hook getSsComponentHook();

  /**
   * An SsComponent must create a Hook. The hook is used by the Seesaw library
   * to tell the component to read and display the current database value.
   * Here's a complete example based on {@link SsCheckBox}.
   * {@snippet lang="java" class=MyCheckBox region=hook_example}
   * <p>
   * <b>Generally should not be used except by SsCommon</b>.
   */
  abstract class Hook {
    private final SsComponent ssComponent;

    /**
     * Create.
     * @param ssComponent
     */
    protected Hook(SsComponent ssComponent) {
      this.ssComponent = ssComponent;
    }

    /**
     * Updates the value stored and displayed in the SwingSet component
     * based on value obtained from the database with getColumn*().
     * <p>
     * Before this method, invoked by SsCommon, is called the component's
     * listener is removed; it is restored when the call returns.
     * The idea is to prevent event loops.
     */
    protected abstract void updateSsComponent();

    /**
     * Return the listener used by this SsComponent to detect changes
     * in value for the current component.
     * <p>
     * A component generally has exactly one listener for
     * detecting JComponent changes related to a database column, so this method
     * will only be called one time in the SsCommon constructor to obtain
     * that listener.
     * <p>
     * Usually the developer returns an instance of an inner class
     * that implements the appropriate listener for the superclass
     * JComponent, for example ItemListener for an SsComponent class
     * extending JCheckBox, ChangeListener for a class extending JSlider.
     * <p>
     * If the component is JTextComponent then the implementation can return
     * an instance of {@link SsTextSupport#getSsDocumentListener(JTextComponent) }
     * which helps with per keystroke component decoration.
     * For example: {@snippet :
     *     protected SsDocumentListener getSsComponentListener() {
     *     	   return SsTextSupport.getSsDocumentListener(TextField.this);
     *     }
     * }
     * But typically, just subclass {@link dev.visdb.seesaw.SsTextField}
     * and it's taken care of.
     *
     * @return event listener that triggers database column update
     */
    protected abstract EventListener getSsComponentListener();

    /**
     * Method to add SsComponent's listener.
     *
     * @param eventListener
     */
    protected abstract void addSsComponentListener(EventListener eventListener);

    /**
     * Method to remove SsComponent's listener.
     *
     * @param eventListener
     */
    protected abstract void removeSsComponentListener(EventListener eventListener);

    private SsCommon ssCommon;
    /**
     * Returns ssCommon for the current Swingset component.
     *
     * @return common SwingSet component data and methods
     */
    final SsCommon getSsCommon() {
      if (ssCommon == null)
        ssCommon = SsCommon.createStart(ssComponent);
      return ssCommon;
    }

    /**
     * Invoked by ssComponent.finishSsCommon.
     */
    final void finishSsCommon() {
      // Make sure ssCommon is initialized before doing createFinish.
      // createFinish invokes the SsComponent to initialize some
      // things; and SsComponent may use getSsCommon. Don't want to
      // construct a 2nd SsCommon.
      getSsCommon();
      SsCommon ssCommon2 = SsCommon.createFinish(ssComponent, ssCommon);
      if (ssCommon != ssCommon2) {
        throw new IllegalStateException("Multiple SsCommon created");
      }
    }
  }

  ////////////////////////////////////////////////////////////////////////////
  //
  // The methods beyond this point have default implementations.
  //
  // The first group are commonly overriden.
  //
  // There are also some validation/decoration related methods near the end
  // of this file that are commonly overridden:
  //			baseValidate, componentValidate, createDefaultDecorator.
  //

  /**
   * Method to allow Developer to add functionality when SwingSet component is
   * instantiated.
   * <p>
   * It will actually be called from SsCommon.init() once the SsCommon data member
   * is instantiated.
   */
  default void customInit() {}

  /**
   * Invoked during bind, component should verify that the database column's
   * JDBCType is ok and handled by this component.
   *
   * @param jdbcType column JDBCType
   * @throws IllegalArgumentException if can't handle JDBCType
   */
  default void checkColumnType(JDBCType jdbcType) throws IllegalArgumentException {}

  /**
   * Override this to return true by components that are made up of
   * other components; and some of those contained components might get
   * the focus. Examples are
   * {@link dev.visdb.seesaw.SsImage} and
   * {@link dev.visdb.seesaw.contrib.lgooddatepicker.SsLGoodDatePicker}.
   * <p>
   * This is most meaningful when it comes to determining
   * if an SsComponent is focused.
   * @return
   */
  default boolean isComposite() {
    // textField inside comboBox may get focus.
    return this instanceof JComboBox;
  }

  /**
   * Override this method for notification of a change in metadata.
   * Typically from setRowSet() or bind().
   */
  default void metadataChange() {}

  /**
   * Invoked by the infrastructure at the end of bind;
   * default sets up primary keys for CachedRowSet.
   * Invoke super if override.
   */
  // TODO: currently called once per column, only needed once per RowSet?
  default void finishBind() {
    // Primary keys for SyncResolver, joins
    if (getRowSet() instanceof CachedRowSet)
      SsUtils.setupDefaultPrimaryKeys(this);
  }

  ////////////////////////////////////////////////////////////////////////////
  //
  // The rest of these methods are convenience methods that bounce
  // to SsCommon and typically are not overridden.
  //

  /**
   * Returns the SsCommon associated with this Swingset component.
   *
   * <b>Generally only used by SsComponent and SsCommon.
   * This method is exporting a non public class.</b>.
   *
   * @return common SwingSet component data and methods
   */
  @SuppressWarnings("NonPublicExported")
  default SsCommon getSsCommon() {
    return getSsComponentHook().getSsCommon();
  }

  /**
   * This should be invoked as the last statement
in the SsComponent's constructor, but before bind.
   */
  default void finishSsCommon() {
    getSsComponentHook().finishSsCommon();
  }

  /**
   * Sets the RowsModel and column name to which the component is to be bound.
   * <p>
   * Takes care of setting RowSet and Column Name for ssCommon and then calls
   * bind(this.ssCommon);
   *
   * @param rowsModel holds RowSet to be used.
   * @param columnName Name of the column to which this check box should be bound
   *
   * @deprecated Use {@link RowsModel#bind(Map) RowsModel.bind(...)}
   */
  @Deprecated
  default void bind(RowsModel rowsModel, String columnName) {
    getSsCommon().bind(rowsModel, columnName);
  }

  /**
   * Indicate whether or not the Component has been bound to a RowSet.
   * A fully bound component has information based on RowSet's metadata,
   * for example jdbc column type and isNullable.
   * @return true if fullyBound
   */
  default boolean isFullyBound() {
    return getSsCommon().isFullyBound();
  }

  /**
   * Transition support.
   * @param rowSet
   * @param columnName
   * @deprecated Use {@link RowsModel#bind(Map) RowsModel.bind(...)}
   */
  @Deprecated
  default void bind(RowSet rowSet, String columnName) {
    bind(findRowsModel(rowSet), columnName);
  }

  /**
   * Setup additional focus transfer keys.
   * Typically invoke super if override.
   */
  default void configureTraversalKeys() {
    SsCommon.configureTraversalKeys((JComponent) this);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Read/Write column data
  //

  /**
   * Returns a String representation of the value in the bound database column.
   * <p>
   * If null, it will return an empty string.
   *
   * @return the database value as String to display in the SsComponent, may be from undo/redo stack.
   */
  @Override
  default String getColumnText() {
    return getSsCommon().getColumnText();
  }

  /**
   * Returns the Object for the bound database column
   * as returned by {@link RowSet#getObject(int) }.
   * <p>
   * Note a null is never converted into ""; use getColumnText for that.
   * @return the value to display in the SsComponent, may be from undo/redo stack.
   */
  // TODO: put this in RSC?
  default Object getColumnObject() {
    return getSsCommon().getColumnObject();
  }

  /** {@inheritDoc } */
  @Override
  default<T> T getColumnObject(Class<T> clazz) {
    return getSsCommon().getColumnObject(clazz);
  }

  /**
   * Returns the Array for the bound database column
   * as returned by {@link RowSet#getArray(int) }.
   * <p>
   * @return the value to display in the SsComponent, may be from undo/redo stack.
   */
  default Array getColumnArray() {
    return getSsCommon().getColumnArray();
  }

  /**
   * Return the value of the bound database column using the SsComponent's
   * {@link DbReader}. See {@link #getColumnReader() }.
   * NPE if no columnReader. Useful for dealing with JDBCTypes not handled
   * internally.
   *
   * @return the value to display in the SsComponent, may be from undo/redo stack.
   * @throws java.sql.SQLException
   */
  default Object getColumn() throws SQLException {
    return getSsCommon().getColumn();
  }

  /**
   * Get the columnReader used by {@link #getColumn()} and internally,
   * when not null, for capturing initial value for undo/redo.
   * This is useful for dealing with ColumnTypes that are are not
   * handled internally, like BLOB and VARBINARY.
   * For exampe, see {@link dev.visdb.seesaw.SsImage} source code.
   *
   * The {@code columnReader} is typically invoked like
   * {@code .apply(comp.getRowSet(), comp.getColumnIndex(), comp)}.
   * The comp is rarely used, and provided for complex situations. The
   * columnReader return the value fetched from the datbase.
   *
   * @return the DbReader used to fetch values from the database
   */
  default DbReader<RowSet, Integer, SsComponent> getColumnReader() {
    return getSsCommon().getColumnReader();
  }

  /**
   * Set the columnReader used by {@link #getColumn()} and internally for capturing
   * initial value. This is useful for dealing with ColumnTypes that are are not
   * handled internally, like BLOB and VARBINARY.
   * For exampe, see {@link dev.visdb.seesaw.SsImage} source code.
   *
   * The {@code columnReader} is typically invoked like
   * {@code .apply(comp.getRowSet(), comp.getColumnIndex(), comp)}.
   * The comp is rarely used, and provided just in case.
   * For example with a BLOB or BINARY column
   * {@snippet lang="java" class=DbReaderDbUpdater region=setColumnReader}
   * @param columnReader the DbReader used to fetch values from the database
   */
  default void setColumnReader(DbReader<RowSet, Integer, SsComponent> columnReader) {
    getSsCommon().setColumnReader(columnReader);
  }

  /**
   * Used when making a change to the database.
   * Typically used by a component listener. It avoids extra RowSet events.
   * See {@link Hook} for example usage.
   * May bring up a dialog if there is no row to change, which would
   * usually indicate some kind of internal error.
   * @param r code that changes the database
   * @throws java.sql.SQLException
   */
  default void dbChange(RunnableSQL r) throws SQLException {
    getSsCommon().dbChange(r);
  }

  /**
   * Updates the value of the bound database column;
   * method used by SwingSet component listeners to update the underlying RowSet.
   * The real action, like null handling and conversion checking, happens
   * in {@link RowSetOps#updateColumnText(dev.visdb.seesaw.utils.SsComponent, java.lang.String) }.
   * Does not commit the update row.
   *
   * @param columnText the value to set in the bound database column
   * @return true if no error
   */
  default boolean setColumnText(String columnText) {
    return getSsCommon().setColumnText(columnText);
  }

  /**
   * Updates the value of the bound database column;
   * method used by SwingSet component listeners to update the underlying RowSet.
   * Does not commit the update row.
   *
   * @param columnObject the value to set in the bound database column
   * @return true if no error
   */
  default boolean setColumnObject(Object columnObject) {
    return getSsCommon().setColumnObject(columnObject);
  }

  /**
   * Updates the bound database column with the specified Array.
   * <p>
   * Used for List or other component where multiple items can be selected.
   * See {@link dev.visdb.seesaw.SsList1} and
   * {@link dev.visdb.seesaw.models.DbCollection} for low level
   * details on how arrays are read and written.
   * Does not commit the update row.
   *
   * @param columnArray Array to write to bound database column
   * @return true if no error
   * @throws SQLException thrown if there is a problem writing the array to the
   *                      RowSet
   */
  default boolean setColumnArray(Array columnArray) throws SQLException {
    return getSsCommon().setColumnArray(columnArray);
  }

  /**
   * Updates the value of the bound database column;
   * method used by SwingSet component listeners to update the underlying RowSet.
   * Sets the value of the bound database column using the SsComponent's
   * {@link DbUpdater}. See {@link #getColumnUpdater() }.
   * NPE if no columnUpdater. Useful for dealing with JDBCTypes not handled
   * internally.
   * Does not commit the update row.
   *
   * @param value to write to the database, may write to the undo/redo stack.
   * @return true if no error
   */
  default boolean setColumn(Object value) {
    return getSsCommon().setColumn(value);
  }

  /**
   * Get the columnUpdater used by {@link #setColumn(Object)}.
   * This is useful for dealing with ColumnTypes that are are not
   * handled internally, like BLOB and VARBINARY.
   * For exampe, see {@link dev.visdb.seesaw.SsImage} source code.
   *
   * The {@code columnUpdater} is typically invoked like
   * {@code .apply(comp.getRowSet(), comp.getColumnIndex(), comp, value)}.
   * The comp is rarely used, and provided for complex situations.
   *
   * @return the DbUpdater used to update to the database
   */
  default DbUpdater<RowSet, Integer, SsComponent, Object> getColumnUpdater() {
    return getSsCommon().getColumnUpdater();
  }

  /**
   * Set the columnUpdater used by {@link #setColumn(Object)}.
   * This is useful for dealing with ColumnTypes that are are not
   * handled internally, like BLOB and VARBINARY.
   * For exampe, see {@link dev.visdb.seesaw.SsImage} source code.
   *
   * The {@code columnUpdater} is typically invoked like
   * {@code .apply(comp.getRowSet(), comp.getColumnIndex(), comp, value)}.
   * The comp is rarely used, and provided just in case.
   * For example with a BLOB or BINARY column:
   * {@snippet lang="java" class=DbReaderDbUpdater region=setColumnUpdater}
   *
   * @param columnUpdater the DbUpdater used to update the database
   */
  default void setColumnUpdater(DbUpdater<RowSet, Integer, SsComponent, Object> columnUpdater) {
    getSsCommon().setColumnUpdater(columnUpdater);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Column information, like index/name, some derived from metadata
  //

  /**
   * Retrieves the allowNull flag for the bound database column.
   * Initialized from RowSet metadata. May be overridden.
   *
   * @return true if bound database column can contain null values, otherwise
   *         returns false
   */
  @Override
  default boolean getAllowNull() {
    return getSsCommon().getAllowNull();
  }

  /**
   * Sets the allowNull flag for the bound database column.
   * This overrides the RowSet metadata.
   * Set to null to go back to the database metadata.
   *
   * @param allowNull flag to indicate if the bound database column can be null
   */
  default void setAllowNull(boolean allowNull) {
    getSsCommon().setAllowNull(allowNull);
  }

  /**
   * @return true if this component's value is different from what's in the database
   */
  default boolean isDirty() {
    return getRowsModel() != null && getRowsModel().isDirty(this);
  }

  /**
   * A component may have a display/parse format. Especially used in
   * conjunction with, but not limited to, {@link SsFormattedTextField}.
   * @param format format for this component
   */
  default void setSsFormat(SsFormat format) {
    getSsCommon().setSsFormat(format);
  }

  /**
   * {@inheritDoc }
   */
  @Override
  default SsFormat getSsFormat() {
    return getSsCommon().getSsFormat();
  }

  /**
   * Set how text from the database that may be HTML is shown by this
   * component. This matters for components that show text in a label
   * or with a renderer, for example {@code SsLabel} and the combo and list
   * components; a text field never renders HTML.
   * @param ssHtml the {@code SsHtml} to use;
   *        null to use {@link SsHtml#getDefault(javax.swing.JComponent)}
   */
  default void setSsHtml(SsHtml ssHtml) {
    getSsHtmlPresenter().setSsHtml(ssHtml);
  }

  /**
   * How text from the database that may be HTML is shown by this component.
   * @return the {@code SsHtml} that was set, or else {@link SsHtml#getDefault(javax.swing.JComponent)}
   */
  default SsHtml getSsHtml() {
    return getSsHtmlPresenter().getSsHtml();
  }

  /**
   * The presenter that this component uses to show database text;
   * it applies {@link #getSsHtml()} and logs what is refused.
   * A component, or its renderer, does
   * {@snippet :
   * setText(getSsHtmlPresenter().prepare(this, text));
   * }
   * @return the presenter, never null
   */
  default SsHtmlPresenter getSsHtmlPresenter() {
    return getSsCommon().getSsHtmlPresenter();
  }

  /**
   * Returns the index of the database column to which the SwingSet component is
   * bound.
   *
   * @return returns the index of the column to which the SwingSet component is
   *         bound
   */
  @Override
  default int getColumnIndex() {
    return getSsCommon().getColumnIndex();
  }

  /**
   * Returns the database column name bound to the Swingset component
   *
   * @return the bound column name
   */
  @Override
  default String getColumnName() {
    return getSsCommon().getColumnName();
  }

  /**
   * Returns the JDBCType representing the bound database column data type.
   *
   * @return the enum value corresponding to the data type of the bound column
   */
  @Override
  default JDBCType getColumnJDBCType() {
    return getSsCommon().getColumnJDBCType();
  }

  /**
   * Returns the integer code representing the bound database column data type.
   * <p>
   * Based on java.sql.Types
   *
   * @return the data type of the bound column
   * @deprecated use {@link #getColumnJDBCType}
   */
  @Deprecated
  default int getBoundColumnType() {
    return getColumnJDBCType().getVendorTypeNumber();
  }

  /**
   * Returns the bound column name in square brackets
   *
   * @return the bound column name in square brackets
   */
  @Override
  default String getColumnForLog() {
    return getSsCommon().getColumnForLog();
  }

  /**
   * Get the backup text for log entries which is only used if columnName is null.
   *
   * @return text for log entries, null if never set
   */
  default String getLogColumnName() {
    return getSsCommon().getLogColumnName();
  }

  /**
   * Set the text for log entries which is only used if columnName is null.
   * @param logColumnName show this in log entry if columnName is null
   */
  default void setLogColumnName(String logColumnName) {
    getSsCommon().setLogColumnName(logColumnName);
  }

  /**
   * Sets the database column name bound to the Swingset component
   *
   * @param boundColumnName the columnName to set
   * @deprecated Use {@link RowsModel#bind(Map) RowsModel.bind(...)}
   */
  @Deprecated
  default void setBoundColumnName(String boundColumnName) {
    getSsCommon().setBoundColumnName(boundColumnName);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // General state, like around the RowSet.
  //

  /**
   * Returns the RowsModel, encapulating a RowSet, associated with this
   * components column.
   *
   * @return the rowsModel
   */
  @Override
  default RowsModel getRowsModel() {
    return getSsCommon().getRowsModel();
  }

  /**
   * Returns the RowSet containing queried data from the database.
   *
   * @return the rowSet
   */
  // TODO: deprecate in favor of RowsModel, it's widely used.
  @Override
  default RowSet getRowSet() {
    return getSsCommon().getRowSet();
  }

  /**
   * Determine if there's a row that can be modified; dialog if not.
   * Typically used in an SsComponent's listener.
   * @return true if there's a row
   */
  // TODO: move to Utils or SsUtils. Around onActiveRow.
  default boolean checkRowOK() {
    return getSsCommon().checkRowOK();
  }

  /**
   * Determine if there's a row that can be modified; optionally dialog if not.
   * If there's no row, only dialog if dialogOK is true.
   * A nested check never does the dialog.
   * Typically used in an SsComponent's listener.
   *
   * @param dialogOK if null or evaluates true then dialog if no row.
   * @return true if there's a row
   */
  default boolean checkRowOK(Supplier<Boolean> dialogOK) {
    return getSsCommon().checkRowOK(dialogOK);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Undo/Redo related
  //

  /**
   * Setup action bindings for undo/redo.
   */
  default void setupUndoRedoKeys() {
    SsCommon.setupUndoRedoKeys(this);
  }

  /**
   * Add a change to this components undo/redo stack.
   * @param ev modification event
   * @throws java.sql.SQLException
   */
  default void addUndoableChange(ColumnChangeStartEvent ev) throws SQLException {
    getSsCommon().addUndoableChange(ev);
  }

  /**
   * Set the component to the new value.
   * <p>
   * WARNING: do not override unless ...
   * @param cmd undo or redo
   * @param change new value
   * @throws java.sql.SQLException
   */
  default void undoRedoUpdateObject(UndoRedo cmd, Change change) throws SQLException {
    getSsCommon().undoRedoUpdateObject(cmd, change);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Validation/Decoration
  //

  /**
   * Typically an SsComponent is both the decorate component and focus component
   * for use with decorators.
   * But an SsComponent may be grouped with other components, and some
   * other component may be the the focused component.
   * @return the component to decorate
   */
  default JComponent getDecorateTarget() {
    return getSsCommon().getDecorateTarget();
  }

  /**
   * Typically an SsComponent is both the decorate component and focus component
   * for use with decorators.
   * But an SsComponent may be grouped with other components, and some
   * other component may be decorate decorated.
   * @param decorateTarget
   */
  default void setDecorateTarget(JComponent decorateTarget) {
    getSsCommon().setDecorateTarget(decorateTarget);
  }

  /**
   * There are levels of validation; they execute in order.
   * BASE and COMPONENT are specified through overriding.
   * COLUMN database related error. INSTANCE may be set per
   * instantiated component.
   */
  public enum Validation {
    /** */
    BASE("BaseValidate"),
    /** */
    COMPONENT("ComponentValidate"),
    /** */
    COLUMN("ColumnValidate"),
    /** */
    INSTANCE("InstanceValidate");

    final String toString;

    private Validation(String toString) { this.toString = toString; }

    /** {@inheritDoc } */
    @Override
    public String toString() {
      return toString;
    }
  }

  /**
   * Retrieve the error msg. Should only be invoked if there was an error.
   * @param validation
   * @return
   */
  default String validationMsg(Validation validation) {
    Function<SsComponent, String> msg = getSsCommon().validationErrorMsg.get(validation);
    return msg != null ? msg.apply(this) : (validation.toString() + " failed");
  }

  /** set an error message for the specified validation.
   * @param validation
   * @param msg
   */
  default void setValidationMsg(Validation validation, Function<SsComponent, String> msg) {
    getSsCommon().validationErrorMsg.put(validation, msg);
  }

  /**
   * Convenience method that first wraps
   * {@code Function<String, Boolean> validCondition} in a
   * {@code Function<SsComponent, Boolean>} and then calls
   * {@link #setValidationCondition(Function, Function) }.
   * @param validCondition
   * @param validationMsg
   */
  default void setTextValidationCondition(Function<String, Boolean> validCondition,
                                          Function<SsComponent, String> validationMsg) {
    getSsCommon().setValidationCondition(
        ssComp -> validCondition.apply(((JTextComponent)ssComp).getText()),
        validationMsg);
  }

  /**
   * Use {@code validCondition} to validate the instance after the other
   * validation steps.
   * @param validCondition
   * @param validationMsg
   */
  default void setValidationCondition(Function<SsComponent, Boolean> validCondition,
                                      Function<SsComponent, String> validationMsg) {
    getSsCommon().setValidationCondition(validCondition, validationMsg);
  }

  /**
   * The final validation, aka instanceValidation.
   * @return 
   */
  default Function<SsComponent, Boolean> getValidationCondition() {
    return getSsCommon().getValidationCondition();
  }

  /**
   * Override this to do a low level validation of whether or not the
   * component data is valid.
   * For example, a mask formatter indicates valid; generally simple
   * constraints that are context independent; e.g. {@literal month <= 12}.
   * There may be additional checks defined by {@link #componentValidate() }
   * and/or a {@link #setValidationCondition(java.util.function.Function,
   * java.util.function.Function) setValidationCondition(Function, Function) }.
   * The default implementation returns true.
   *
   * @return false for error in data, otherwise true
   */
  //{@link #setPluginValidator(dev.visdb.seesaw.decorators.Validator) }; those are check after baseValidate.
  default boolean baseValidate() {
    return true;
  }

  /**
   * This has component specific validation, it is called after baseValidate.
   * @return true if successful validation for the type of component
   */
  default boolean componentValidate() {
    return true;
  }

  /**
   * The results of doing SsComponent validations.
   *
   * @param base result of baseValidate()
   * @param comp result of base and componentValidate()
   * @param other false if this component is the target of an error event,
   * see {@link RowsModel#hasError(SsComponent) }
   * @param instance result of instanceValidate
   */
  record ValidationResult(boolean base, boolean comp, boolean other, boolean instance) {
    /**
     * The first validation that failed.
     */
    public Optional<Validation> firstFail() {
      Validation fail = null;
      if (!base) fail = Validation.BASE;
      else if (!comp) fail = Validation.COMPONENT;
      else if (!other) fail = Validation.COLUMN;
      else if (!instance) fail = Validation.INSTANCE;
      return Optional.ofNullable(fail);
    }
    public boolean result(Validation which) {
      return switch (which) {
        case BASE -> base;
        case COMPONENT -> comp;
        case COLUMN -> other;
        case INSTANCE -> instance;
      };
    }
    /** @return true if everything validated */
    public boolean all() {
      return instance;
    }
  }

  /**
   * Run the validators: baseValidate, componentValidate,
   * check RowsModel.hasError(), instanceValidate.
   * The checks are done in order, they stop with any failure.
   * @return result
   */
  default ValidationResult allValidate() {
    boolean baseValid = baseValidate();
    boolean compValid = baseValid && componentValidate();
    boolean otherValid = compValid;
    if (compValid && !getSsCommon().skipValidateHasError) {
      RowsModel rowsModel = getRowsModel();
      if (rowsModel != null && rowsModel.getRowSet() != null)
        otherValid = !rowsModel.hasError(this);
    }
    boolean instanceValid = otherValid && getValidationCondition().apply(this);

    return new ValidationResult(baseValid, compValid, otherValid, instanceValid);
  }

  /**
   * Create and return the default {@link Decorator}
   * setup during construction. The default is generally good for
   * a single {@linkplain JComponent},
   * for example a {@link dev.visdb.seesaw.SsTextField}.
   * When a visual component is made up of multiple components a custom
   * decorator may be required.
   *
   * @return decorator
   */
  default Decorator createDefaultDecorator() {
    return SsCommon.createDefaultDecorator();
  }

  /**
   * Return the decorator used by this component.
   * @return the decorator
   */
  default Decorator getDecorator() {
    return getSsCommon().getDecorator();
  }

  /**
   * Install the given decorator.
   * @param deco decorator to install
   */
  default void setDecorator(Decorator deco) {
    getSsCommon().setDecorator(deco);
  }

  /**
   * Run the decorator.
   * @return true if component data valid
   */
  default boolean decorate() {
    return getSsCommon().decorate();
  }

  /**
   * Run the decorator before updating the bound column with the
   * component's new value. The validation does not include an error state
   * left by an earlier failed update of this component, see
   * {@link dev.visdb.seesaw.navigate.RowsModel#hasError(SsComponent)};
   * that state is cleared by a successful update. Otherwise, once in
   * the error state, a component could never update its column.
   * @return true if component data valid
   */
  default boolean decorateForUpdate() {
    return getSsCommon().decorateForUpdate();
  }

  /**
   * Create and return this components {@link TextDecorator};
   * setup during construction.
   * If this method is not overriden, a textDecorator that does nothing.
   *
   * @return textDecorator
   */
  default TextDecorator createDefaultTextDecorator() {
    return SsCommon.createDefaultTextDecorator();
  }

  /**
   * Flag specifying if the Decorator should invoke the TextDecorator.
   * @return flag
   */
  default boolean isTextDecoratorEnabled() {
    return getSsCommon().isTextDecoratorEnabled();
  }

  /**
   * Decorators typically invoke a component's TextDecorator as as well;
   * use this method to control that behavior. Enabled defaults true.
   * <p>
   * A decorator may choose to never decorate text; should document this.
   * @param flag
   */
  default void setTextDecoratorEnabled(boolean flag) {
    getSsCommon().setTextDecoratorEnabled(flag);
  }

  /**
   * Return the text decorator used by this component.
   * @return the textDecorator
   */
  default TextDecorator getTextDecorator() {
    return getSsCommon().getTextDecorator();
  }

  /**
   * Install the specified text decorator.
   * @param textDeco decorator to install
   */
  default void setTextDecorator(TextDecorator textDeco) {
    getSsCommon().setTextDecorator(textDeco);
  }

  /**
   * Run the textDecorator or ComponentStateTextDecorator as possible.
   * By default this is is a no-op.
   * This usually, but not exclusively, does something if SsComponent
   * is a subclass of JTextComponent.
   * @param valid may be null
   */
  default void decorateText(ValidationResult valid) {
    getSsCommon().decorateText(valid);
  }
}
// vi: sw=2 ts=8
