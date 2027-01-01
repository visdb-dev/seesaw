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

import java.awt.AWTKeyStroke;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.beans.Beans;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.sql.Array;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EventListener;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.sql.RowSet;
import javax.sql.rowset.CachedRowSet;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;

import com.raelity.lib.eventbus.WeakEventBus;
import com.raelity.lib.eventbus.WeakSubscribe;

import dev.visdb.seesaw.SsDbComboBox2;
import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.ConvertType;
import dev.visdb.seesaw.datasources.ColumnInfo;
import dev.visdb.seesaw.datasources.ColumnReader;
import dev.visdb.seesaw.datasources.ColumnUpdater;
import dev.visdb.seesaw.datasources.KeyLookup;
import dev.visdb.seesaw.datasources.SqlFunction;
import dev.visdb.seesaw.datasources.SqlRunnable;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.datasources.RowSetOps.DbUpdate;
import dev.visdb.seesaw.datasources.SqlConversionException;
import dev.visdb.seesaw.datasources.SqlInternalException;
import dev.visdb.seesaw.datasources.SqlNullException;
import dev.visdb.seesaw.datasources.SqlRuntimeException;
import dev.visdb.seesaw.decorators.BorderDecorator;
import dev.visdb.seesaw.decorators.ComponentStateTextDecorator;
import dev.visdb.seesaw.decorators.Decorator;
import dev.visdb.seesaw.decorators.TextDecorator;
import dev.visdb.seesaw.formatting.SsFormat;
import dev.visdb.seesaw.html.SsHtmlPresenter;
import dev.visdb.seesaw.navigate.ColumnChangeDoneEvent;
import dev.visdb.seesaw.navigate.ColumnChangeStartEvent;
import dev.visdb.seesaw.navigate.RowSetState;
import dev.visdb.seesaw.navigate.RowsEvent;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.navigate.RowsModelNewRowSetEvent;
import dev.visdb.seesaw.navigate.UndoRedo;
import dev.visdb.seesaw.navigate.UndoRedo.Change;
import dev.visdb.seesaw.navigate.Utils;
import dev.visdb.seesaw.navigate.ValidationEvent;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;
import dev.visdb.seesaw.utils.SsComponent.ValidationStep;

import static dev.visdb.seesaw.navigate.RowSetState.isAcceptingCachedRowSetChanges;
import static dev.visdb.seesaw.navigate.Utils.getGlobalEventBus;
import static dev.visdb.seesaw.navigate.Utils.postColumnChangeStart;
import static dev.visdb.seesaw.navigate.Utils.postColumnChangeStartError;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static dev.visdb.seesaw.utils.SsUtils.JDBCTypeMismatch;
import static dev.visdb.seesaw.utils.SsUtils.NullabilityMismatch;
import static dev.visdb.seesaw.utils.SsUtils.objectID;
import static java.lang.System.Logger.Level.*;


/**
 * Datasource binding data members and methods common to all SwingSet
 * components.
 * <p>
All SwingSet components should have a ssCommon datamember of type SsCommon
and should implement SsComponentInterface
<p>
 * SwingSet components will implement addComponentListener() and
 * removeComponentListener() to maintain data flow from the JComponent to
 * ssCommon.rowSet and from ssCommon.rowSet to JComponent
 * <p>
 * Generally the developer will need to add an inner class and corresponding
 * data member that implements the appropriate listener for the JComponent
 * involved (e.g., ItemListener for a class extending JCheckBox, ChangeListener
 * for a class extending JSlider, DocumentListener for a class extending
 * JTextField, etc.).
 * <p>
 * It is possible some SwingSet will be unbound where a change to the component
 * should not trigger a database change.
 * <p>
 * A good example of this is SsDdComboBox2, which may be used solely for
 * navigation.
 */
final class SsCommon {
  /**
   * Constructor that has a flag to only "half" initialize; typically half
   * initialization is done iff SsCommon is needed before the constructor finishes.
   * The caller should invoke SsCommon in the constructor.
   *
   * @param ssComponent SwingSet component having this SsCommon instance as a
   *                     data member
   * @param finishInit if false, the SsComponent still needs to call finishSsCommon.
   */
  private SsCommon(SsComponent ssComponent, boolean finishInit) {
    this.ssComponent = ssComponent;
    htmlPresenter = new SsHtmlPresenter(ssComponent instanceof JComponent comp ? comp : null,
                                        this::getColumnForLog);
    decorator = Decorator.nullDecorator;
    textDecorator = TextDecorator.nullTextDecorator;
    validCondition = (ssComp) -> ValidationCheck.OK;
    busReceiver = new BusReceiver();
    if (finishInit)
      finishInit();
  }
  /**
   * Get a partially constructed SsCommon. If {@linkplain partialSsCommon} is not null
   * then return it, otherwise create and return a new partialSsCommon.
   * 
   * Typically partial initialization is done if SsCommon is needed before the
   * constructor finishes. The caller should invoke SsCommon.createFinish()
   * in the constructor.
   * <p>
   * Assert if a non null partialSsCommon doesn't match the ssComponent.
   * See {@link SsTextField#getSsCommon() } for example usage.
   *
   * @param ssComponent SwingSet component to attach to this SsCommon.
   * @return partially constructed ssCommon
   */
  static SsCommon createStart(SsComponent ssComponent) {
    return new SsCommon(ssComponent, false);
  }

  /**
   * Form a fully constructed SsCommon. If {@linkplain partialSsCommon} is not null
   * then finish it's construction, otherwise create and return a new SsCommon.
   * Doing "SsCommon.createFinish(this, null)" is equivalent to "new SsCommon(this)".
   * <p>
   *  Assert if a non null partialSsCommon doesn't match the ssComponent.
   *  See {@link SsTextField#TextField(javax.sql.RowSet, java.lang.String) }
   * for example usage.
   *
   * @param ssComponent SwingSet component to attach to this SsCommon.
   * @param partialSsCommon if non null finish it's construction
   * @return fully constructed SsCommon
   */
  static SsCommon createFinish(SsComponent ssComponent, SsCommon partialSsCommon) {
    if (partialSsCommon != null && ssComponent != partialSsCommon.ssComponent)
      throw new IllegalArgumentException("ssComponent mismatch");
    return partialSsCommon == null ? new SsCommon(ssComponent, true) : partialSsCommon.finishInit();
  }

  /**
   * Finish the initialization, used if "half" construction.
   */
  private SsCommon finishInit() {
    if (!isFullyInitialized) {
      isFullyInitialized = true;
      init();
      initDecorators();

      // TODO: Get rid of this; use rowsModel.register
      WeakEventBus.register(busReceiver, getGlobalEventBus());
    }
    return this;
  }

  /**
   * Method called from Constructor to perform one-time setup tasks including
   * field traversal and any custom initialization method specific to the SwingSet
   * component.
   */
  protected void init() {
    getSsComponent().configureTraversalKeys();
    getSsComponent().setupUndoRedoKeys();
    getSsComponent().customInit();
  }

  /**
   * Check if this SsCommon is initialized.
   * Throw {@linkplain IllegalStateException} if not ready for prime time.
   */
  void verifyInitialized() {
    if (!isFullyInitialized)
      throw new IllegalStateException("Missing SsComponent's finishSsCommon");
  }

  /**
   * @return the parent/calling SwingSet JComponent implementing SsComponentInterface
   */
  SsComponent getSsComponent() {
    return ssComponent;
  }

  /**
   * Check if this SsCommon is initialized.
   * Throw {@linkplain IllegalStateException} if not ready for prime time.
   * @return
   */
  @SuppressWarnings("unused")
  boolean isInitialized() {
    return isFullyInitialized;
  }

  /** Logger for component */
  private static final Logger logger = JStuff.getLogger();

  /** Constant to indicate that no RowSet column index has been specified. */
  static final int NO_COLUMN_INDEX = -1;

  /** Index of RowSet column to which the SwingSet component will be bound. */
  private int columnIndex = NO_COLUMN_INDEX;

  /** Column JDBCType enum. */
  private JDBCType columnJDBCType = java.sql.JDBCType.NULL;

  /** Name of RowSet column to which the SwingSet component will be bound. */
  private String columnName = null;

  /** EventListener use for detecting component changes for RowSet column binding. */
  private EventListener eventListener = null;

  /** Name for log if columnName is not set. */
  private String logColumnName = null;

  /** true for component bound with RowSet not null. */
  boolean fullyBound;

  private ColumnReader columnReader;
  private ColumnUpdater columnUpdater;

  private Decorator decorator;

  // For error handling.
  // TODO: handle initialization through a plugin. When retrieving
  //       value, pass table name, column name, comp. So need to wait
  //       for bind/rowset. Have a flag to indicate been initialized.

  // DO NOT CHANGE restoreOnError WITHOUT VISITING setColumn
  // AND if(!isResotreOnError()). Flag must be controlled in
  // conjunction with SsTextSupport and any other callers
  // to setColumn(ColumnUpdater
  private final boolean restoreOnError = false; // easiest/safest?

  private boolean beepOnError = true;
  private boolean dialogOnError = true;

  boolean skipValidateHasError;

  //
  // isNullable is cached state of metadata.
  // TODO: Incorporate into a more formal metadata cache
  //       if/when there is one.
  //

  /**
   * Flag to indicate if the bound database column can be null.
   * <p>
   * Adds in a blank item being added to SsCombobox and SsDBComboBox.
   * <p>
   * Usage determines default when allowNull.isPresent() == false.
   */
  private Optional<Boolean> allowNull = Optional.empty();

  /**
   * Reflects the state of the data source metadata about nullability
   * of the bound column. False when there's a "NOT NULL" constraint.
   * Empty if the metadata specifies unknown.
   */
  private Optional<Boolean> isNullable = Optional.empty();

  /** parent SwingSet component */
  private final SsComponent ssComponent;

  /** RowsModel from which component will get/set values. */
  private RowsModel rowsModel;

  /** Indicates if swingset component listener is added (or removed) */
  private boolean ssComponentListenerAdded = false;

  //
  // TODO: long term get rid of this half init stuff. Maybe a builder...???
  //

  /** Can use this to error if doing something that required fully constructed. */
  private boolean isFullyInitialized;

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Listeners related and their enable/disable
  //

  /**
   * Method used by RowSet listeners to update the bound SwingSet component.
   * <p>
   * Handles removal of Component listener before update and addition of listener
   * after update.
   */
  void updateSsComponent() {
    updateSsComponent(false);
  }

  /**
   * Update the component from its column.
   * @param insertRow if true, update on the insert row too; the value comes
   *                  from the undo/redo stack.
   */
  private void updateSsComponent(boolean insertRow) {
    // If you see this in the logs back to back for the same component
    // a listener is likely not handled properly.
    // Maybe incorporate SwingUtilities.invokeLater()?
    logger.log(TRACE, () -> sf("Updating component %s", getColumnForLog()));
    verifyInitialized();

    removeSsComponentListener();
    if (rowsModel.getRowSet() == null)
      getSsComponent().cleanField();
    else if (insertRow || !getRowsModel().isOnInsertRow())
      ssComponent.getSsComponentHook().updateSsComponent();
    addSsComponentListener();
    decorate();
  }

  /**
   * Show the component as empty, without writing the column.
   * @see SsComponent#cleanKeyField()
   */
  void cleanKeyField() {
    verifyInitialized();

    boolean hadListener = ssComponentListenerAdded;
    removeSsComponentListener();
    try {
      // cleanField could show a 0, or the current time; that's not the key.
      if (getSsComponent() instanceof JFormattedTextField ftf)
        ftf.setValue(null);
      else
        getSsComponent().cleanField();
    } finally {
      if (hadListener)
        addSsComponentListener();
    }
    decorate();
  }

  private final BusReceiver busReceiver; // Must have a strong reference.

  /**
   * RowSet Listeners to update the bound SwingSet component.
   * When working with a {@linkplain javax.sql.rowset.CachedRowSet} there are
   * extra steps involved which require the listener to ignore some events, see
   * {@link RowsModel#addRowSetEvent(
   * dev.visdb.seesaw.navigate.NavigationRowSetEvent.RowSetEventType,
   * javax.sql.RowSetEvent)} and
   * {@link RowSetState#acceptCachedRowSetChanges(javax.sql.rowset.CachedRowSet, java.lang.Runnable)}.
   */
  class BusReceiver {
    /**
     * Catch RowSet events; update the component's display.
     * Ignore events that came from this component; they are handled internally.
     * Only events from "our" RowSet are handled;
     * this includes events from other {@link RowsModel}s.
     * @param ev
     */
    @WeakSubscribe
    public void handleRowSetEvent(RowsEvent ev) {
      logger.log(TRACE,
                 () -> sf("%s %s %s", getColumnForLog(), objectID(getRowSet()), ev.toString()));

      // XXX needs testing
      if (isAcceptingCachedRowSetChanges(getRowSet()))
        return;

      // Check not generated by this component, but for this components rowSet.
      if (ev.getOperComponent() != getSsComponent() && ev.matches(getRowSet())) {
        handleComponentEnableDisable();
        updateSsComponent();
      }
    }

    @WeakSubscribe
    public void handleNewRowSetEvent(RowsModelNewRowSetEvent ev) {
      if (ev.getRowsModel() != rowsModel)
        return;

      // XXX needs testing
      if (isAcceptingCachedRowSetChanges(getRowSet()))
        return;

      updateBindingForNewRowSet();
      handleComponentEnableDisable();
      // TODO: catch exceptions for bus
      updateSsComponent();
    }

    // From RowSetOps.updateColumn*
    @WeakSubscribe
    public void handleColumnChangeDone(ColumnChangeDoneEvent ev) {
      // Looking for same RowSet, same Column, different component.
      // Mirror the SsComponent that the user changed.
      if (ev.matches(getRowSet()) && ev.getColumnIndex() == getColumnIndex()
          && ev.getSource() != getSsComponent()) {
        try {
          logger.log(DEBUG, sf("Different component: %s <-- %s",
                               RowSetOps.getColumnObject(getSsComponent()), ev.getValue()));
          updateSsComponent(UndoRedo.isUndoRedoEnabled(getSsComponent()));
          getRowsModel().adjustErrorState(getSsComponent(), ev.isError());
        } catch (SQLException ex) {
          logger.log(Level.ERROR, (String) null, ex);
        }
      }
    }
  }

  private void handleComponentEnableDisable() {
    // Don't enable if primary key or there's no RowSet
    // Might want API for component disable, with a temporary override when RS null.
    // TODO: is it required that an SsCompo be JComponent?

    if (getSsComponent() instanceof JComponent jc) {
      // if (rowsModel.getRowSet() == null)
      if (rowsModel.getRowSet() == null || !rowsModel.containsRows() && !rowsModel.isOnInsertRow()
          // Visually, disabling component makes it harder to read
          // not a good idea if you want to look at row data.
          // Maybe a badge that says can not edit row.
          // || rowsModel.containsRows() && !rowsModel.getAllowUpdate()
      )
        jc.setEnabled(false);
      else {
        // TODO: not null return protection.
        Boolean isKey = RowSetState.isKey(getSsComponent());
        jc.setEnabled(!isKey);
      }
    }
  }

  /**
   * Indicates if the components value change listener is currently added/enabled.
   *
   * @return true if the components value change listener is added/enabled, otherwise false
   */
  boolean isSsComponentListenerAdded() {
    return ssComponentListenerAdded;
  }

  /**
   * Method to add any SwingSet Component listener(s).
   */
  void addSsComponentListener() {
    // Probably should not have a null eventListener here, but just in case
    if (eventListener == null) {
      return;
    }
    verifyInitialized();

    if (!ssComponentListenerAdded) {
      getSsComponent().getSsComponentHook().addSsComponentListener(eventListener);
      ssComponentListenerAdded = true;
    }
    if (ssComponentListenerAdded) {
      logger.log(TRACE, () -> sf("%s - Component Listener added.", getColumnForLog()));
    }
  }

  /**
   * Method to add any SwingSet Component listener(s).
   */
  void removeSsComponentListener() {
    // Probably should not have a null eventListener here, but just in case
    if (eventListener == null) {
      return;
    }
    verifyInitialized();

    if (ssComponentListenerAdded) {
      ssComponentListenerAdded = false;
      getSsComponent().getSsComponentHook().removeSsComponentListener(eventListener);
    }
    if (!ssComponentListenerAdded) {
      logger.log(TRACE, () -> sf("%s - Component Listener removed.", getColumnForLog()));
    }
  }

  EventListener getEventListener() {
    return eventListener;
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Bindings related
  //

  boolean isFullyBound() {
    return fullyBound;
  }

  void bind(RowsModel rowsModel, String columnName) {
    bind(rowsModel, columnName, true);
  }

  /**
   * Sets the RowsModel and column name to which the component is to be bound.
   * <p>
   * Takes care of setting RowSet and Column Name for ssCommon and then calls
   * bind(this.ssCommon);
   *
   * @param rowsModel holds RowSet to be used.
   * @param columnName Name of the column to which this check box should be bound
   * @param doStart true means do everything, false means just do last step
   */
  private void bind(RowsModel rowsModel, String columnName, boolean doStart) {
    Objects.requireNonNull(rowsModel);
    RowSet rs = rowsModel.getRowSet();
    if (rs != null) {
      try {
        getSsComponent().checkColumnType(RowSetOps.getJDBCColumnType(rs, columnName));
      } catch (SQLException ex) {
        // TODO: This should invalidate the RowsModel
        throw new IllegalArgumentException("SQLException getting column type", ex);
      }
    }

    if (doStart)
      startBind(rowsModel, columnName);
    else
      completeBind();

    if (rs != null)
      getSsComponent().finishBind(); // Primary keys for SyncResolver, joins
  }

  /**
   * Takes care of setting RowSet and Column Name for ssCommon and then calls
   * startBind() to update Component;
   *
   * @param rowsModel        datasource to be used
   * @param columnName name of the column to which this check box should be
   *                         bound
   */
  private void startBind(RowsModel rowsModel, String columnName) {
    Objects.requireNonNull(rowsModel);
    verifyInitialized();

    // Insure not already bound and columnName OK.
    if (this.rowsModel != null)
      throw new IllegalStateException(sf("Component already bound to a model: %s %s %s/%s",
                                         objectID(getSsComponent()), objectID(this.rowsModel),
                                         objectID(rowsModel), objectID(rowsModel.getRowSet())));
    if (this.columnName != null)
      throw new IllegalStateException(
          getColumnForLog() + " already has columnName: " + objectID(rowsModel.getRowSet()));
    // TODO: what's the meaning of an empty columnName? should this be an error?
    if (columnName.isEmpty())
      throw new IllegalStateException("Emply columnName: " + objectID(rowsModel.getRowSet()));

    // Stash the model and columnName and housecleaning and get out if no RowSet

    this.columnName = columnName;
    this.rowsModel = rowsModel;
    if (eventListener == null)
      eventListener = getSsComponent().getSsComponentHook().getSsComponentListener();

    if (rowsModel.getRowSet() == null) {
      // TODO: combine this with some of the code in handleNewRowSetEvent.
      if (getSsComponent() instanceof JComponent jc)
        jc.setEnabled(false);
      return;
    }
    completeBind();

    // Update component.
    // For an SsDBComboBox, we have likely not yet called execute to populate the
    // combo lists so the text for the first record will be blank, but
    // updateSsComponent() for SsDBComboBox checks for a null list and returns.
    handleComponentEnableDisable();
    updateSsComponent();
  }

  /**
   * The bound column's type, as DbSupport says to treat it; see
   * {@link RowSetOps#columnInfo(java.sql.ResultSet, int)}.
   */
  private JDBCType boundColumnType() throws SQLException {
    int idx = RowSetOps.getColumnIndex(getRowSet(), columnName);
    Optional<ColumnInfo> info = RowSetOps.columnInfo(getRowSet(), idx);
    return info.isPresent() ? info.get().type()
           : JDBCType.valueOf(RowSetOps.getColumnType(getRowSet(), columnName));
  }

  private void completeBind() {
    try {
      columnJDBCType = boundColumnType();

      // isNullable used a lot. Do it here.
      isNullable = RowSetOps.isNullable(getRowSet(), columnName);
      logger.log(TRACE, () -> sf("Column isNullable: %s.", isNullable));
      logger.log(TRACE,
                 () -> sf("Column bind succeeded: name=%s %s.", columnName,
                          getRowSet() == null ? ", rowset=null" : ""));

      warnSameName();
      ssComponent.metadataChange();
      fullyBound = true;
    } catch (SQLException ex) {
      logger.log(ERROR, getColumnForLog() + " - SQL Exception.", ex);
    }
  }

  /** The first column is used if the query has several with the bound name. */
  private void warnSameName() throws SQLException {
    ResultSetMetaData md = getRowSet().getMetaData();
    // The JDK's CachedRowSet finds a column by its name, not its label.
    boolean byName = getRowSet() instanceof CachedRowSet;
    List<Integer> same = new ArrayList<>();
    for (int i = 1; i <= md.getColumnCount(); i++) {
      if (columnName.equalsIgnoreCase(byName ? md.getColumnName(i) : md.getColumnLabel(i)))
        same.add(i);
    }
    if (same.size() > 1)
      logger.log(Level.WARNING, KeyLookup.message(
          sf("The query has %d columns named \"%s\", columns %s. The field uses column %d."
             + " If that's the wrong one, rename one with AS.", same.size(), columnName, same,
             getColumnIndex()), getRowSet().getCommand()));
  }

  private void updateBindingForNewRowSet() {
    columnIndex = NO_COLUMN_INDEX; // In case the field is in a different position

    if (rowsModel.getRowSet() == null) {
      getSsComponent().metadataChange();
      return;
    }

    if (!fullyBound) {
      bind(rowsModel, columnName, false);
      return;
    }

    // Verify same ColumnType and nullability
    try {
      JDBCType typ = boundColumnType();
      if (columnJDBCType != typ)
        throw new IllegalArgumentException(JDBCTypeMismatch(columnJDBCType, typ));
      boolean nulbl = RowSetOps.isNullable(getRowSet(), columnName).get();
      if (isNullable.get() != nulbl)
        throw new IllegalArgumentException(NullabilityMismatch(getAllowNull(), nulbl));
    } catch (SQLException ex) {
      logger.log(Level.ERROR, (String) null, ex);
    }
    getSsComponent().metadataChange();
  }

  // /**
  //  * When the database row changes we want to trigger a change to the bound
  //  * Component display/value.
  //  * <p>
  //  * In {@link RowsModel}, when a navigation is performed (first, previous,
  //  * next, last) a call may be made to updateRow() to flush the rowset to the
  //  * underlying database prior to a call to first(), previous(), next(),
  //  * or last(). updateRow() triggers rowChanged, but we don't want to update
  //  * the components for the database flush.
  //  * <p>
  //  * Calls to first(), previous(), next(), and last() trigger cursorMoved.
  //  * For a navigation we will updated the components following cursorMoved.
  //  * <p>
  //  * In JdbcRowSetImpl, notifyRowChanged() is called for insertRow(),
  //  * updateRow(), deleteRow(), &amp; cancelRowUpdates(). We only want to block
  //  * component updates for calls resulting from updateRow().
  //  */

  // protected class SSRowSetListener implements RowSetListener
  // ...

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Read/Write column data
  //

  /**
   * Returns a String representing the value in the bound database column.
   * <p>
   * New functionality added (2020) to allow this method to return a null String
   * if allowNull==true.
   *
   * @return String containing the value in the bound database column
   */
  String getColumnText() {
    // TODO Consider checking for a null RowSet. This would be the case for an unbound SsDBComboBox used for navigation.

    String value = "";

    try {
      if (getRowsModel().onActiveRow()) {
        value = RowSetOps.getColumnObjectText(ssComponent);
        if (!getAllowNull() && (value == null)) {
          value = "";
        }
      }
    } catch (SQLException se) {
      logger.log(ERROR, getColumnForLog() + " - SQL Exception.", se);
    }

    return value;
  }

  /**
   * Returns an Object
   * representing the value in the bound database column.
   * <p>
   * Note a null is never converted into ""; use getColumnText for that.
   * @return value
   */
  Object getColumnObject() {
    Object value = null;

    try {
      if (getRowsModel().onActiveRow()) {
        value = RowSetOps.getColumnObject(ssComponent);
      }
    } catch (SQLException se) {
      logger.log(ERROR, getColumnForLog() + " - SQL Exception.", se);
    }

    return value;
  }

  /**
   * Returns an Object of the specified type
   * representing the value in the bound database column.
   *
   * Note a null is never converted into ""; use getColumnText for that.
   * @param <T> type to return
   * @param type Class of returned type
   * @return value
   */
  <T> T getColumnObject(Class<T> type) {
    T value = null;

    try {
      if (getRowsModel().onActiveRow()) {
        value = RowSetOps.getColumnObject(ssComponent, type);
      }
    } catch (SQLException se) {
      // TODO: Shouldn't an error be propogated? Related methods as well.
      logger.log(ERROR, getColumnForLog() + " - SQL Exception.", se);
    }

    return value;
  }

  /**
   * Returns an Array from the bound database column.
   * <p>
   * @return value
   */
  Array getColumnArray() {
    Array value = null;

    try {
      if (getRowsModel().onActiveRow()) {
        value = RowSetOps.getColumnArray(ssComponent);
      }
    } catch (SQLException se) {
      logger.log(ERROR, getColumnForLog() + " - SQL Exception.", se);
    }

    return value;
  }

  Object getColumn() throws SQLException {
    Objects.requireNonNull(getColumnReader(), "No ColumnReader for column");
    return RowSetOps.getColumn(ssComponent);
  }

  ColumnReader getColumnReader() {
    return columnReader;
  }

  void setColumnReader(ColumnReader columnReader) {
    // TODO: Want some checking like this, but there may be special circumstances.
    //       For example, handling LONGVARCHAR may want stream.
    // TODO: Need plugin support?
    // if (ConvertType.isHandledType(getSsComponent().getColumnJDBCType()))
    // 	throw new IllegalArgumentException("Known JDBCType %s should not have columnReader");
    this.columnReader = columnReader;
  }

  /**
   * Used by an SsComponent when making a change to the database.
   * Typically used by a component listener. It avoids extra RowSet events.
   * @param r code that changes the database
   */
  void dbChange(SqlRunnable r) throws SQLException {
    if (rowsModel.getRowSet() == null)
      return;
    if (!checkRowOK())
      return;
    RowsModel.startRowsEvent(getRowsModel(), getSsComponent());
    try {
      r.run();
    } finally {
      RowsModel.finishRowsEvent(getRowsModel());
    }
  }

  /**
   * Updates the bound database column with the specified String.
   *
   * @param columnText value to write to bound database column
   * @return true if no error
   */
  boolean setColumnText(String columnText) {
    return setColumn(columnText,
                     (value) -> RowSetOps.updateColumnText(getSsComponent(), (String) value));
  }

  /**
   * Updates the bound database column with the specified Object.
   *
   * @param columnObject value to write to bound database column
   * @return true if no error
   */
  boolean setColumnObject(Object columnObject) {
    return setColumn(columnObject,
                     (value) -> RowSetOps.updateColumnObject(getSsComponent(), value));
  }

  /**
   * Updates the bound database column with the specified Array.
   * <p>
   * Used for SsList or other component where multiple items can be selected.
   *
   * @param columnArray Array to write to bound database column
   * @return true if no error
   * @throws SQLException thrown if there is a problem writing the array to the
   *                      RowSet
   */
  boolean setColumnArray(Array columnArray) throws SQLException {
    return setColumn(columnArray,
                     (value) -> RowSetOps.updateColumnArray(getSsComponent(), (Array) value));
  }

  /**
   * Updates the bound database column with the specified value.
   * <p>
   *
   * @return true if no error
   * @throws SQLException thrown if there is a problem writing the array to the
   *                      RowSet
   */
  boolean setColumn(Object val) {
    Objects.requireNonNull(getColumnUpdater(), "No ColumnUpdater for column");
    return setColumn(val, (value) -> RowSetOps.updateColumn(getSsComponent(), value));
  }

  /**
   * Update the database column with the specified consumer.
   * Common method to do RowSetOps.updateColumn*.
   *
   * @param value value to write to bound database column
   * @return true if no error
   */
  private boolean setColumn(Object value, SqlFunction<Object, DbUpdate> updater) {
    logger.log(DEBUG, () -> sf("%s: '%s' {%s}", getColumnForLog(), value, JStuff.getCaller(4)));
    try {
      UndoRedo.captureInitialValue(getSsComponent());
    } catch (SQLException ex) {
      String msg = sf("%s undo/redo initial capture failed", getColumnForLog());
      logger.log(Level.ERROR, msg, ex);
      throw new SqlRuntimeException(msg, ex);
    }

    boolean ok = false;
    try {
      DbUpdate dbUpdate = updater.apply(value);
      postColumnChangeStart(getSsComponent(), dbUpdate.value());
      ok = true;
    } catch (SQLException | NumberFormatException ex) {
      if (isDialogOnError())
        userErrorReporting(value, ex);
    } finally {
      if (!ok) {
        if (isBeepOnError())
          SsUtils.beep();
        postColumnChangeStartError(getSsComponent(), value); //!isRestoreOnError())
      }
    }
    boolean fOK = ok;
    logger.log(DEBUG, () -> sf("return ok: %b", fOK));
    return ok;
  }

  ColumnUpdater getColumnUpdater() {
    return columnUpdater;
  }

  void setColumnUpdater(ColumnUpdater columnUpdater) {
    this.columnUpdater = columnUpdater;
  }

  private void userErrorReporting(Object value, Exception ex) {
    String ex_title = null;
    String ex_msg = null;
    switch (ex) {
      case SqlInternalException e -> {
        ex_title = "Ss Internal Error";
        ex_msg = sf("%s: %s", getColumnName(), e.getMessage());
      }
      case SqlConversionException e -> {
        ex_title = "Conversion Error";
        ex_msg = e.getLocalizedMessage();
      }
      case SqlNullException _ -> {
        ex_title = "Null Exception";
        ex_msg = "Null values are not allowed for " + getColumnName();
      }
      case SQLException _ -> {
        ex_title = "SQL Exception";
        ex_msg = "SQL Exception encountered for " + getColumnName();
      }
      case NumberFormatException _ -> {
        ex_title = "Number Format Exception";
        ex_msg = "Number Format Exception encountered for " + getColumnName() + " converting "
                 + value + " to a number.";
      }
      default -> {
      }
    }
    logger.log(WARNING, getColumnName() + " - " + ex_title + ".", ex);
    JOptionPane.showMessageDialog((JComponent) getSsComponent(), ex_msg, ex_title,
                                  JOptionPane.ERROR_MESSAGE);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Column information, like index/name, some derived from metadata
  //

  /**
   * Retrieves the allowNull flag for the bound database column.
   * If setAllowNull() wasn't used, then the database metadata is used
   * to determine nullability; if database state unknown then return true;
   *
   * @return true if bound database column can contain null values, otherwise
   *         returns false
   */
  boolean getAllowNull() {
    return allowNull.orElseGet(() -> isNullable.orElse(true));
  }

  /**
   * Sets the allowNull flag for the bound database column, this
   * overrides the database metadata for isNullable. Set to null
   * to use the database metadata.
   *
   * @param allowNull flag to indicate if the bound database column can be null
   */
  void setAllowNull(Boolean allowNull) {
    this.allowNull = allowNull == null ? Optional.empty() : Optional.of(allowNull);
  }

  private SsFormat ssFormat;

  /**
   * @param ssFormat
   * @see SsComponent#setFormat(dev.visdb.seesaw.formatting.SsFormat)
   */
  void setSsFormat(SsFormat ssFormat) {
    this.ssFormat = ssFormat;
  }

  /**
   * @return
   * @see SsComponent#getSsFormat()
   */
  SsFormat getSsFormat() {
    return ssFormat;
  }

  /** Shows this component's database text; holds its SsHtml. */
  private final SsHtmlPresenter htmlPresenter;

  /**
   * @return
   * @see SsComponent#getSsHtmlPresenter()
   */
  SsHtmlPresenter getSsHtmlPresenter() {
    return htmlPresenter;
  }

  /**
   * Returns the index of the database column to which the SwingSet component is
   * bound.
   *
   * @return returns the index of the column to which the SwingSet component is
   *         bound
   */
  int getColumnIndex() {
    if (columnIndex == NO_COLUMN_INDEX) {
      try {
        columnIndex = RowSetOps.getColumnIndex(getRowSet(), columnName);
      } catch (SQLException ex) {
        // TODO: Ex should be impossible, wrap in runtime error (see google Ex)
        logger.log(Level.ERROR, (String) null, ex);
      }
    }
    return columnIndex;
  }

  /**
   * Returns the name of the database column to which the SwingSet component is
   * bound.
   * <p>
   * Note: In {@link SsDbComboBox2} if this returns null, then it's a
   * ComboBoxNavigator.
   *
   * @return the bound columnName
   */
  String getColumnName() {
    return columnName;
  }

  /**
   * Returns the JDBCType enum representing the bound database column data type.
   * <p>
   * Based on java.sql.JDBCType
   *
   * @return the enum corresponding to the data type of the bound column
   */
  JDBCType getColumnJDBCType() {
    return columnJDBCType;
  }

  /**
   * Returns the bound column name in square brackets.
   *
   * @return the bound columnName in square brackets
   */
  String getColumnForLog() {
    return sf("[%s:%d]", columnName != null ? columnName : logColumnName, columnIndex);
  }

  /**
   * Name/text to display in log messages if bound columnName is not set.
   * @return text for log entries, null if never set
   */
  String getLogColumnName() {
    return logColumnName;
  }

  /**
   * Name/text to display in log messages if bound columnName is not set.
   * @param logColumnName text
   */
  void setLogColumnName(String logColumnName) {
    Objects.requireNonNull(logColumnName);
    this.logColumnName = logColumnName;
  }

  /**
   * Sets the name of the bound database column.
   *
   * @param boundColumnName column name to which the Component is to be bound.
   * @deprecated use bind()
   */
  @Deprecated
  void setBoundColumnName(String boundColumnName) {
    throw new IllegalAccessError("use bind()");
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // General state, like around the RowSet.
  //

  /**
   * Returns the RowsModel to which the SwingSet component is bound.
   * @return
   */
  RowsModel getRowsModel() {
    return rowsModel;
  }

  /**
   * Returns the RowSet to which the SwingSet component is bound.
   *
   * @return RowSet to which the SwingSet component is bound
   */
  RowSet getRowSet() {
    return rowsModel != null ? getRowsModel().getRowSet() : null;
  }

  /**
   * Determine if there's a row that can be modified; dialog if not.
   * Typically used in an SsComponent's listener.
   * @return true if there's a row
   */
  boolean checkRowOK() {
    return checkRowOK(null);
  }

  /** part of avoiding multiple dialogs for same user action */
  private boolean doingCheckRowOK;

  /**
   * Determine if there's a row that can be modified; optionally dialog if not.
   * If there's no row, only dialog if dialogOK is true.
   * A nested check never does the dialog.
   * Typically used in an SsComponent's listener.
   *
   * @param dialogOK if null or evaluates true then dialog
   * @return true if there's a row
   */
  // TODO: check RowsModel.setAllowWrite and dbOps.allow*
  boolean checkRowOK(Supplier<Boolean> dialogOK) {
    // Focus change events may cause listeners to trigger. Don't want
    // to give multiple dialogs.
    if (doingCheckRowOK)
      try {
        return getRowsModel().onActiveRow();
      } catch (SQLException ex) {
        return false;
      }

    doingCheckRowOK = true;
    try {
      try {
        if (getRowsModel().onActiveRow())
          return true;
      } catch (SQLException ex) {
      }
      if (dialogOK == null || dialogOK.get())
        reportNeedRow();
    } finally {
      doingCheckRowOK = false;
    }
    return false;
  }

  //public enum SSMessage { NO_ROW }
  // public void userErrorReporting(SSMessage msg)
  /**
   * Entering data into black hole.
   */
  private void reportNeedRow() {
    JOptionPane.showMessageDialog((JComponent) getSsComponent(),
                                  "Please add a row before entering data.", "",
                                  JOptionPane.WARNING_MESSAGE);
  }

  // TODO: make these three available through SsComponent.
  boolean isBeepOnError() {
    return beepOnError;
  }
  @SuppressWarnings("unused")
  void setBeepOnError(boolean beepOnError) {
    this.beepOnError = beepOnError;
  }

  boolean isDialogOnError() {
    return dialogOnError;
  }
  @SuppressWarnings("unused")
  void setDialogOnError(boolean dialogOnError) {
    this.dialogOnError = dialogOnError;
  }

  boolean isRestoreOnError_NOT_USED() {
    return restoreOnError;
  }

  /**
   * Transfers focus to next Swing Component on the screen when either
   * Shift-Down-Arrow or Enter are pressed; previous is Shift-Up-Arrow.
   *
   * @param jc configure this JComponent
   */
  static void configureTraversalKeys(JComponent jc) {
    // Forward traversal keys.
    final Set<AWTKeyStroke> forwardKeys
        = jc.getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS);
    final Set<AWTKeyStroke> newForwardKeys = new HashSet<>(forwardKeys);
    if (!(jc instanceof JTextArea)) {
      newForwardKeys.add(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
    }
    newForwardKeys.add(
        KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, java.awt.event.InputEvent.SHIFT_DOWN_MASK));
    jc.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, newForwardKeys);

    // Backwards traversal keys.
    final Set<AWTKeyStroke> backwardKeys
        = jc.getFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS);
    final Set<AWTKeyStroke> newBackwardKeys = new HashSet<>(backwardKeys);
    newBackwardKeys.add(
        KeyStroke.getKeyStroke(KeyEvent.VK_UP, java.awt.event.InputEvent.SHIFT_DOWN_MASK));
    jc.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, newBackwardKeys);
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Undo/Redo related
  //

  private static final String UNDO_ACTION_KEY = "SwingSetColumnUndo";
  private static final String REDO_ACTION_KEY = "SwingSetColumnRedo";
  private static final String ESC_ACTION_KEY = "SSEscCancelColumnEdit";
  // ftf.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), new Object())
  // "reset-field-edit", is JFormattedTextField.CancelAction
  // does: ftf.setValue(ftf.getValue())
  private static void addInputMap(JComponent jc, int cond, Map<String, KeyStroke> map) {
    InputMap im = new InputMap();
    for (Map.Entry<String, KeyStroke> entry : map.entrySet()) {
      if (entry.getValue() != null)
        im.put(entry.getValue(), entry.getKey());
    }
    im.setParent(jc.getInputMap(cond));
    jc.setInputMap(cond, im);
  }

  /**
   * Setup undo/redo action bindings for a component.
   * @param comp
   */
  static void setupUndoRedoKeys(SsComponent comp) {
    logger.log(DEBUG, () -> sf("UndoRedoKeys: %s", comp.getClass().getSimpleName()));
    JComponent jc = (JComponent) comp;
    KeyStroke ksUndo = KeyStroke.getKeyStroke("ctrl Z");
    KeyStroke ksRedo = KeyStroke.getKeyStroke("ctrl Y");
    KeyStroke ksEsc = KeyStroke.getKeyStroke("ESCAPE");

    Map<String, KeyStroke> map;
    if (Boolean.TRUE /*&& !(comp instanceof SsFormattedTextField)*/)
      map = Map.of(UNDO_ACTION_KEY, ksUndo, REDO_ACTION_KEY, ksRedo, ESC_ACTION_KEY, ksEsc);
    else
      map = Map.of(UNDO_ACTION_KEY, ksUndo, REDO_ACTION_KEY, ksRedo);

    addInputMap(jc, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, map);
    addInputMap(jc, JComponent.WHEN_FOCUSED, map);
    ActionMap am = new ActionMap();
    am.put(UNDO_ACTION_KEY, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        UndoRedo.undoRedo(comp, UndoRedo.UNDO);
      }
    });
    am.put(REDO_ACTION_KEY, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        UndoRedo.undoRedo(comp, UndoRedo.REDO);
      }
    });
    am.put(ESC_ACTION_KEY, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        UndoRedo.undoRedo(comp, UndoRedo.ESC);
      }
    });
    am.setParent(jc.getActionMap());
    jc.setActionMap(am);
  }

  /**
   * Add a modification to the undo/redo stack.
   * @param ev
   * @throws SQLException
   */
  public void addUndoableChange(ColumnChangeStartEvent ev) throws SQLException {
    if (ev.getSource() != ssComponent)
      throw new IllegalStateException(
          sf("%s != %s", objectID(ev.getSource()), objectID(ssComponent)));
    UndoRedo.addUndoableChange(ev);
    decorate();
  }

  /**
   * Use the specified argument, which comes from an undo or redo command,
   * to set the components value.
   * Goes directly to RowSet, does <em>not</em> go through RowSetOps.
   * Whether the command was undo or redo generally doesn't matter.
   * @param cmd undo or redo
   * @param change the new value
   * @throws java.sql.SQLException if...
   */
  void undoRedoUpdateObject(UndoRedo cmd, Change change) throws SQLException {
    if (!UndoRedo.isUndoRedoEnabled(ssComponent))
      throw new IllegalStateException("UNDO/REDO disabled");
    logger.log(DEBUG, () -> sf("%s: %s", cmd, change));

    // TODO: put following in RowSetOps?

    Object obj = change.value();
    try {
      // throw shouldn't be a problem because value fetched from undo/redo stack.
      if (ConvertType.isHandledType(getColumnJDBCType()))
        obj = ConvertType.convertToType(obj, getColumnJDBCType()); // may throw
      // NOTE: following does not generate any events
      getRowSet().updateObject(getColumnIndex(), obj); // TODO: Use RowSetOps?
    } catch (SQLException ex) {
      if (!change.isError())
        throw new IllegalStateException("EXCEPTION BUT NOT ERROR", ex);
    }
    updateSsComponent();
  }

  //////////////////////////////////////////////////////////////////////
  //////////////////////////////////////////////////////////////////////
  //
  // Validation/Decoration
  //

  ///////////////////////////////////////////////////////////////////////////
  //
  // Validator
  // Component Value Change
  //

  // TODO:	Implement a way to select when to do validation.
  //			For example, OnChangeOrAction, InputVerifier, OnFocusChange, ...?
  //
  // TODO:	May need a plugin for whether or not to allow decorate().
  //			Incorporate check into Validator? Decorator? ChangeHandler?

  private JComponent decorateTarget;

  JComponent getDecorateTarget() {
    return decorateTarget != null ? decorateTarget : (JComponent) getSsComponent();
  }

  void setDecorateTarget(JComponent decorateTarget) {
    this.decorateTarget = decorateTarget;
  }

  private Function<SsComponent, ValidationCheck> validCondition;
  void setValidationCondition(Function<SsComponent, ValidationCheck> validCondition) {
    this.validCondition = validCondition;
  }

  Function<SsComponent, ValidationCheck> getValidationCondition() {
    return validCondition;
  }

  /** The result most recently posted by {@link #postValidation}. */
  private ValidationResult postedValidation;

  /**
   * Post a {@link ValidationEvent} with the result,
   * unless it equals the result last posted for this component.
   * @param result from {@link SsComponent#allValidate()}
   */
  void postValidation(ValidationResult result) {
    if (result.equals(postedValidation))
      return;
    postedValidation = result;
    Utils.postValidation(getSsComponent(), result);
  }

  /**
   * The {@link ValidationStep#COLUMN} step: an error if this component is
   * the target of a database error event, see
   * {@link RowsModel#hasError(SsComponent)}.
   * Skipped, OK, during {@link #decorateForUpdate()}.
   */
  ValidationCheck columnValidate() {
    if (skipValidateHasError)
      return ValidationCheck.OK;
    if (getRowsModel() == null || getRowsModel().getRowSet() == null)
      return ValidationCheck.OK;
    return ValidationCheck.errorUnless(!getRowsModel().hasError(getSsComponent()),
        () -> sf("%s: DB update failed", getSsComponent().getDisplayColumnName()));
  }


  ///////////////////////////////////////////////////////////////////////////
  //
  // The idea is to extend the decorators to handle a variety of component
  // types and ways to decorate. Wonder how to do that?
  //
  // TODO: Could have one interface that is both pluginValidator and decorator
  //		 and whatever else is needed: InputVerifier, ???.
  //

  /** Use lookup to find the default decorator */
  static Decorator createDefaultDecorator() {
    if (Beans.isDesignTime())
      return new BorderDecorator();
    return SsUtils.findDecoratorFactory().get();
  }

  /**
   * Return the decorator used by this component.
   * @return the decorator
   */
  Decorator getDecorator() {
    return decorator;
  }

  /**
   * Install the given decorator.
   * @param deco decorator to install
   */
  void setDecorator(Decorator deco) {
    decorator.uninstall();
    deco.install(getSsComponent());
    decorator = deco;
  }

  /**
   * Run the decorator.
   * @return true if component data valid
   */
  boolean decorate() {
    return decorator.decorate();
  }

  /**
   * Run the decorator, ignoring an error state from an earlier failed
   * update of this component's column; see {@link SsComponent#decorateForUpdate()}.
   * @return true if component data valid
   */
  boolean decorateForUpdate() {
    try {
      skipValidateHasError = true;
      return decorate();
    } finally {
      skipValidateHasError = false;
    }
  }

  /**
   * Find the default decorator for this component type and set it.
   */
  private void initDecorators() {
    setDecorator(getSsComponent().createDefaultDecorator());
    // setDecorator must be first
    // so text deco creation can disable being called from it.
    setTextDecorator(getSsComponent().createDefaultTextDecorator());
  }

  static TextDecorator createDefaultTextDecorator() {
    return TextDecorator.nullTextDecorator;
  }

  private boolean textDecoratorEnabled = true;

  boolean isTextDecoratorEnabled() {
    return textDecoratorEnabled;
  }

  void setTextDecoratorEnabled(boolean flag) {
    textDecoratorEnabled = flag;
  }

  private TextDecorator textDecorator;
  /**
   * Return the decorator used by this component.
   * @return the decorator
   */
  TextDecorator getTextDecorator() {
    return textDecorator;
  }

  /**
   * Install the given decorator.
   * @param deco decorator to install
   */
  void setTextDecorator(TextDecorator textDeco) {
    textDecorator.uninstall();
    textDeco.install(getSsComponent());
    textDecorator = textDeco;
  }

  /**
   * Deal with a TextDecorator for this component.
   * @param valid
   */
  void decorateText(ValidationResult valid) {
    if (!isTextDecoratorEnabled())
      return;
    logger.log(DEBUG, () -> sf("column '%s', valid '%s'", getColumnForLog(), valid));
    TextDecorator td = getTextDecorator();
    assert td != null;
    if (td instanceof ComponentStateTextDecorator std && valid != null)
      std.decorateText(valid);
    else
      td.decorateText();
  }

  // This is after the static fields, so that they are initialized before
  // anything that the library initialization does can refer to this class.
  static {
    LookupDefaults.checkInit();
  }
}
// vi: sw=2 ts=8
