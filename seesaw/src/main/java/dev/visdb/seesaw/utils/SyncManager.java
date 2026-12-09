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
 * copyright (C) 2025-2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.utils;

import java.awt.EventQueue;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.lang.System.Logger;
import java.sql.SQLException;
import java.util.Objects;

import javax.sql.RowSet;
import javax.sql.RowSetEvent;
import javax.sql.RowSetListener;
import javax.swing.SwingUtilities;

import dev.visdb.seesaw.SsDbComboBox2;
import dev.visdb.seesaw.datasources.ConvertType;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.navigate.RowsModel;

import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * Used to synchronize a data navigator and a navigation ComboBox.
 * The combobox may contain the original row number, see
 * {@link DbSupport#createRownumQuery(String, String, String, String) },
 * {@link SsDbComboBox2#setD2ColumnName(String)}
 * and {@link #setComboHasRowNum(boolean)}<br>
 * <b>Otherwise</b>: The SsDbComboBox2 and the RowSet queries should select the same
 * records and in the same order; if not, the SyncManager will spend a lot of
 * time looping through records to match.
 * <p>
 * Either way the row number is a guess; when the row it names doesn't have
 * the key, SyncManager searches. An alternative that needs no database
 * support would be a map from key to row number, built by reading the main
 * RowSet once (for example lazily, on the first miss) and dropped when the
 * RowSet changes; it's exact. It is not implemented.
 *
 * @param <K> java type of RowSet's key; same as {@literal <K>} in associated SsDbComboBox2
 */
public class SyncManager<K> {
  /**
   * Listener for combo box to update data navigator when combo box-based
   * navigation occurs.
   */
  protected class SyncComboListener implements ActionListener {
    // When there is a change in this value, move the RowSet so that
    // it's positioned at the right record.
    /** {@inheritDoc } */
    @Override
    public void actionPerformed(ActionEvent ae) {
      // Let the combo box close to avoid NetBeans breakpoint hang.
      EventQueue.invokeLater(() -> handleComboEvent(ae));
    }
  } // protected class SyncComboListener implements ActionListener {

  private int actionPerformedCount = 0;
  private void handleComboEvent(@SuppressWarnings("unused") ActionEvent ae) {
    if (!rowsModel.canNavigate()) {
      logger.log(ERROR, "Attempting to navigate when canNavigate is false",
                 new Exception("canNavigate false"));
      return;
    }

    removeRowsetListener();
    try {
      rowsModel.rsOp(comboBox, () -> handleComboEvent01());
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception.", se);
    } finally {
      logger.log(DEBUG,
                 () -> sf("SyncComboListener actionPerformedCount=%s", actionPerformedCount++));
      addRowsetListener();
    }
  }

  K getSyncColumn() throws SQLException {
    // This get not implemented yet from java's rowSetImpl
    // getRowSet().getObject(syncColumnName, comboBox.getKeyType());

    Object o = getRowSet().getObject(syncColumnName);
    return ConvertType.convertToType(o, comboBox.getKeyType());
  }

  // direct use of getRowSet()
  private void handleComboEvent01() throws SQLException {
    // Nothing to do for an empty/null rowset.
    if ((getRowSet() == null) || !rowsModel.containsRows()) {
      return;
    }

    K comboPK = comboBox.getChosenKey();
    logger.log(DEBUG, () -> sf("COMBO NAVIGATOR: getChosenKey() returned: %s.", comboPK));

    // getChosenKey() could return null during initialization.
    // We check for null/empty rowset in the prior block.
    if (comboPK == null) {
      logger.log(WARNING, "Null selected in Combo Navigator.");
      return;
    }

    // Note that the rowset count starts at 1 whereas combobox index starts at 0.

    final K rowsetPK = getSyncColumn();

    try {
      if (comboPK != rowsetPK) {
        // Update the present row before moving to another row.
        // This code was removed to improve performance.
        //
        // 2020-12-02_BP: adding back
        // 2021-02-26_BP: moving inside 'if (comboPK != rowsetPK) {' block
        // TODO: does autocommit/canModify/dirty need to be checked?
        rowsModel.commit();

        final int guessRowNumber = comboHasRowNum ? ((Long) comboBox.getChosenD2()).intValue()
                                                  : comboBox.getKeys().indexOf(comboPK) + 1;
        logger.log(DEBUG,
                   () -> sf("Rowset PK=%s, Combo PK=%s, Target rowset record # should be %s.",
                            rowsetPK, comboPK, guessRowNumber));

        getRowSet().absolute(guessRowNumber);

        final int numRecords = comboBox.getItemCount();
        int count = 0;

        // If after positioning the rowset, the values
        // don't match, perform a manual loop to try to find a match presuming
        // records could be added/deleted by other connections, don't loop through
        // all of the records more than once plus a cushion of "OFFSET_TO_CHECK"
        while (comboPK != getSyncColumn()) {
          if (!getRowSet().next()) {
            getRowSet().beforeFirst();
            getRowSet().next();
          }

          count++;

          final int tcount = count;
          logger.log(WARNING,
                     () -> "SSSyncManager RowSet and DBComboBox2 values "
                                + "do not match for the same index. This can be caused by "
                                + "DBComboBox2 and RowSet queries not selecting the same "
                                + "records in the same order. Looping through each record "
                                + "for a match. Check # " + tcount + ".");

          // Often records are just slightly out of order so a better
          // strategy would be to move backwards by some small offset
          // and then search forward rather than potentially searching
          // through all records to make a full loop.
          // TODO: sorting alphabetically things slightly out of order?
          if (count == 1) {
            // If there are only a few records, just start at first record
            int rowsetSearchFrom = 1;

            if (numRecords > OFFSET_TO_CHECK) {
              rowsetSearchFrom = guessRowNumber - OFFSET_TO_CHECK;
            }
            if (rowsetSearchFrom < 1) {
              rowsetSearchFrom += numRecords;
            }
            if (rowsetSearchFrom > numRecords) {
              rowsetSearchFrom -= numRecords;
            }
            getRowSet().absolute(rowsetSearchFrom);
          }

          // number of items in combo is the number of records in resultset.
          // so if for some reason item is in combo but deleted in rowset
          // To avoid infinite loop in such scenario
          if (count > (numRecords + OVERLAP_TO_CHECK)) {
            // TODO: is this needed?
            comboBox.repaint();
            logger.log(WARNING,
                       () -> sf("SSSyncManager unable to find a record matching"
                                     + " the selection in the dropdown list: %s.",
                                comboBox.getSelectedStringValue()));
            // JOptionPane.showInternalMessageDialog(comboBox,
            // 		"Record deleted. Info the admin about this",
            // 		"Row not found",JOptionPane.OK_OPTION);
            break;
          }
        }
      }
    } finally {
      // TODO: would be nice not to need this; but...
      // There is direct RowSet cursor positioning (not through RowsModel),
      // so sync the RowsModel/spinner
      rowsModel.syncRowNumber();
    }
  }

  /**
   * Listener for rowset.
   */
  protected class SyncRowSetListener implements RowSetListener {
    /**
     * variables needed to consolidate multiple calls
     */
    private int lastChange = 0;
    private int lastNotifiedChange = 0;

    /**
     * {@inheritDoc}
     */
    @Override
    public void cursorMoved(RowSetEvent event) {
      logger.log(TRACE, "Rowset cursor moved.");
      performUpdates();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void rowChanged(RowSetEvent rse) {
      logger.log(TRACE, "Rowset row changed.");
      // Do nothing as there is no navigation involved
      //performUpdates();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void rowSetChanged(RowSetEvent rse) {
      logger.log(TRACE, "Rowset changed.");
      performUpdates();
    }

    private void performUpdates() {
      lastChange++;
      logger.log(TRACE,
                 () -> sf("performUpdates(): lastChange=%s, lastNotifiedChange=%s", lastChange,
                          lastNotifiedChange));

      // Delay execution of logic until all listener methods are called for current event
      // Based on: https://stackoverflow.com/questions/3953208/value-change-listener-to-jtextfield
      SwingUtilities.invokeLater(() -> {
        if (lastNotifiedChange != lastChange) {
          lastNotifiedChange = lastChange;

          adjustValue();
        }
      });
    }
  }

  /**
   * Method to update combo box based on rowset.
   */
  protected void adjustValue() {
    //		// Ignore rowset listener calls triggered during row insertion or while navigator is calling updateRow() on rowset.
    //		if (dataNavigator.isOnInsertRow()) {
    //			return;
    //		}

    removeComboListener();

    try {
      if ((getRowSet() != null) && (getRowSet().getRow() > 0)) {
        // Get the primary key for the current record in the RowSet
        final K currentRowPK = getSyncColumn();

        logger.log(DEBUG,
                   () -> sf("SSSyncManager().adjustValue() - RowSet value: %s", currentRowPK));

        // Check if the combo box is displaying the same one.
        if ((comboBox.getSelectedStringValue() == null)
            || !Objects.equals(comboBox.getChosenKey(), currentRowPK)) {
          // If not, change the selection of the combo box.
          // this.comboBox.setSelectedStringValue(this.rowset.getString(this.columnName));
          comboBox.setChosenKey(currentRowPK);
        }
      } else {
        //comboBox.setSelectedIndex(-1);
        comboBox.setChosenKey(null);
      }
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception.", se);
    }

    comboBox.setEnabled(true);
    addComboListener();
  }

  /** Logger for component */
  private static final Logger logger = JStuff.getLogger();

  /**
   * # of records to step back if doing a sequential search because
SsDbComboBox2 and RowSet results don't match.
   */
  private static final int OFFSET_TO_CHECK = 7;

  /**
   * # of records of overlap to check if SsDbComboBox2 and RowSet results
don't match due to record additions/deletions.
   */
  private static final int OVERLAP_TO_CHECK = 7;

  /** SsDbComboBox2 used for record navigation. */
  private SsDbComboBox2<K, ?, ?> comboBox;

  /** Listener on combo box to detect combo-based navigations. */
  private final SyncComboListener comboListener = new SyncComboListener();

  /** Indicates if combo navigator listener is added (or removed) */
  private boolean comboListenerAdded = false;

  private RowsModel rowsModel;

  /** Listener on RowSet to detect data navigator-based navigations. */
  private final SyncRowSetListener rowsetListener = new SyncRowSetListener();

  /** Indicates if rowset listener is added (or removed) */
  private boolean rowsetListenerAdded = false;

  /** RowSet column used as basis for synchronization. */
  private boolean comboHasRowNum;

  /** RowSet column used as basis for synchronization. */
  private String syncColumnName;

  /**
   * Creates a SSSyncManager with the specified combo box and data navigator.
   *
   * @param comboBox   SsDbComboBox2 used for record navigation
   * @param rowsModel  RowsModel to synchronize with navigation combo box
   */
  @SuppressWarnings("deprecation")
  public SyncManager(SsDbComboBox2<K, ?, ?> comboBox, RowsModel rowsModel) {
    this.comboBox = comboBox;
    this.rowsModel = rowsModel;
    rowsModel.setNavCombo(comboBox, this);
    if (comboBox.getLogColumnName() == null) {
      comboBox.setLogColumnName(sf("**ComboBoxNavigator@%x**", System.identityHashCode(comboBox)));
    }
  }

  /**
   * Set the rowSet's column name to use as a basis for synchronization
   * with the the comboBox item's key.
   *
   * @param syncColumnName RowSet column used as basis for synchronization.
   */
  // TODO: put in constructor?
  public void setSyncColumnName(String syncColumnName) {
    this.syncColumnName = syncColumnName;
  }

  /**
   * Set this to true if the combobox item element has the rownumber
   * of the RowSet in {@code <D2>}.
   * @param comboHasRowNum
   */
  public void setComboHasRowNum(boolean comboHasRowNum) {
    this.comboHasRowNum = comboHasRowNum;
  }

  /**
   * Stop synchronization between navigation components.
   */
  public void async() {
    logger.log(DEBUG, "");
    removeListeners();
  }

  /**
   * Start synchronization between navigation components.
   *
   * This aligns the combo navigator with the data navigator and turns on the listeners.
   */
  public void sync() {
    // 2020-12-02_BP:
    //   Seems we should adjustValue() and then call addListeners() because adjustValue() starts by removing the combo listener.
    //   However since adjustValue() was removing/adding the combo listener, it was getting called twice.
    //   Added methods for adding/removing combo and rowset listeners along with booleans to indicate state.
    logger.log(DEBUG, "");
    adjustValue();
    addListeners();
  }

  /**
   * Sets combo box to be synchronized.
   *
   * @param comboBox combo box to be synchronized
   * @deprecated just create another SSSyncManager
   */
  @Deprecated
  public void setComboBox(SsDbComboBox2<K, ?, ?> comboBox) {
    this.comboBox = comboBox;
  }

  /**
   * Sets RowsModel actions to synchronize.
   *
   * @param rowsModel rowsModel to be synchronized
   * @deprecated just create another SSSyncManager
   */
  @Deprecated
  public void setRowsModel(RowsModel rowsModel) {
    this.rowsModel = rowsModel;
  }

  private RowSet getRowSet() {
    return rowsModel.getRowSet();
  }

  /**
   * Adds listeners to combobox & rowset.
   */
  private void addListeners() {
    addComboListener();
    addRowsetListener();
  }

  /**
   * Removes listeners from combobox & rowset.
   */
  private void removeListeners() {
    removeComboListener();
    removeRowsetListener();
  }

  /**
   * Adds listener to the combo navigator
   */
  private void addComboListener() {
    if (!comboListenerAdded) {
      comboBox.addActionListener(comboListener);
      comboListenerAdded = true;
    }
  }

  /**
   * Removes listener from the combo navigator
   */
  private void removeComboListener() {
    if (comboListenerAdded) {
      comboBox.removeActionListener(comboListener);
      comboListenerAdded = false;
    }
  }

  /**
   * Adds listener to the rowset
   */
  private void addRowsetListener() {
    if (!rowsetListenerAdded) {
      getRowSet().addRowSetListener(rowsetListener);
      rowsetListenerAdded = true;
    }
  }

  /**
   * Removes listener from the rowset
   */
  private void removeRowsetListener() {
    if (rowsetListenerAdded) {
      getRowSet().removeRowSetListener(rowsetListener);
      rowsetListenerAdded = false;
    }
  }
}
// vi: sw=2 ts=8
