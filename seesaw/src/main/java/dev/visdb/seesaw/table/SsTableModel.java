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
 * copyright (C) 2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.table;

import java.awt.Component;
import java.lang.System.Logger;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javax.sql.RowSet;
import javax.swing.JOptionPane;
import javax.swing.table.AbstractTableModel;

import dev.visdb.seesaw.datasources.DateTime;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.datasources.DateTime.getSQLDateTimeObject;
import static dev.visdb.seesaw.datasources.RowSetOps.updateColumnObjectDirect;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * SsTableModel provides an implementation of the TableModel interface. The
 * SsDataGrid uses this class for providing a grid view for a RowSet.
 * SsTableModel can be used without the SsDataGrid (e.g. in conjunction with a
 * JTable), but the cell renderers and hidden columns features of the SsDataGrid
 * will not be available.
 * <p>
 * SsTableModel can be used with a JTable to get a Grid view of the data.
 */
@SuppressWarnings("serial")
public class SsTableModel extends AbstractTableModel {
  /**
   * Log4j Logger for component
   */
  private static final Logger logger = JStuff.getLogger();

  /**
   * Indicator to determine if insertions are allowed.
   */
  private boolean allowInsertion = true;

  /**
   * Implementation of SsCellEditing interface used to determine dynamically if a
   * given cell can be edited and to determine if a given value is valid.
   */
  private SsCellEditing cellEditing = null;

  /**
   * Number of columns in the RowSet.
   */
  protected transient int columnCount = 0;

  private transient List<Class<?>> columnClasses = Collections.emptyList();

  /**
   * Window to parent dialogs.
   */
  private transient Component dialogParent = null;

  /**
   * Implementation of DataGridHandler interface used to determine dynamically if
   * a given row can be deleted, and what to do before and after a row is added or
   * removed.
   */
  transient private SsDataGridHandler dataGridHandler = null;

  /**
   * Implementation of SsDataValue interface used to determine PK value for new
rows.
   */
  transient private SsDataValue dataValue = null;

  /**
   * Map to store the default values of different columns.
   */
  private HashMap<Integer, Object> defaultValuesMap = null;

  /**
   * JTable headers.
   */
  private transient String[] headers = null;

  /**
   * Indicator to determine if the RowSet is on the insertion row.
   */
  private boolean inInsertRow = false;

  /**
   * Column containing primary key.
   */
  private int primaryColumn = -1;

  /**
   * Number of rows in the RowSet.
   */
  // TODO: Can the result set change and invalidate this?
  private transient int rowCount = 0;

  transient private RowSet rowset = null;
  transient private RowsModel rowsModel = null;

  /**
   * List of uneditable columns.
   */
  private int[] uneditableColumns = null;

  /**
   * Constructs a SsTableModel object. If this contructor is used the
   * setRowSet() method has to be used to set the RowSet before constructing
   * the JTable.
   */
  public SsTableModel() {}

  /**
   * Constructs a SsTableModel object with the given RowSet. This will call the
   * execute method on the given RowSet.
   *
   * @param rowset RowSet object whose records has to be displayed in JTable.
   */
  // TODO: If this constructor is used
  //		 then it is unclear how this model
  //		 and the rowset get hookup up to an SsDataGrid.
  public SsTableModel(RowSet rowset) {
    this();
    this.rowset = rowset;
    init(true);
  }

  /** When true, messageDialog records the message instead of showing it. */
  private transient boolean quiet;
  /** First message recorded while quiet. */
  private transient String quietMessage;

  private void messageDialog(String msg, Throwable ex) {
    String text = ex == null ? msg : msg + ex.getMessage();
    if (quiet) {
      if (quietMessage == null)
        quietMessage = text.strip();
      return;
    }
    Component parent = getDialogParent();
    if (parent == null)
      return;
    JOptionPane.showMessageDialog(parent, text);
  }

  /**
   * Deletes the specified JTable row from the database.
   * The rows are numbered as: 0, 1, * ..., n-1
   *
   * @param row the row number to delete.
   *
   * @return returns true on succesful deletion else false.
   */
  public boolean deleteRow(int row) {
    if (dataGridHandler != null) {
      dataGridHandler.performPreDeletionOps(row);
    }
    if (row < rowCount) {
      try {
        if ((dataGridHandler != null) && !dataGridHandler.allowDeletion(row)) {
          return false;
        }
        rowset.absolute(row + 1);
        RowSetOps.deleteRow(rowset);
        rowCount--;
        if (dataGridHandler != null) {
          dataGridHandler.performPostDeletionOps(row);
        }
        fireTableRowsDeleted(row, row);
        return true;
      } catch (final SQLException se) {
        logger.log(ERROR, "SQL Exception while deleting row.", se);
        messageDialog("Error while deleting row.\n", se);
      }
    }

    return false;
  }

  /**
   * Returns the type for the column specified for the current view.
   *
   * @param column the column in the view being queried
   *
   * @return type for the specified column (first column is 0)
   */
  @Override
  public Class<?> getColumnClass(int column) {
    try {
      return RowSetOps.getClassColumnType(rowset, column + 1);
    } catch (final SQLException se) {
      logger.log(DEBUG, "SQL Exception.", se);
      return super.getColumnClass(column);
    }
  }

  /**
   * Returns the number of columns in the model. A JTable uses this method to
   * determine how many columns it should create and display by default.
   *
   * @return the number of columns in the SsTableModel
   */
  @Override
  public int getColumnCount() {
    return columnCount;
  }

  /**
   * Returns the name of the column appearing in the view at column position
   * column.
   *
   * @param columnNumber the column in the view being queried
   *
   * @return the name of the column at the position specified for the current vew
   *         where column numbering begins at 0
   */
  @Override
  public String getColumnName(int columnNumber) {
    if (headers != null) {
      if (columnNumber < headers.length) {
        logger.log(DEBUG, () -> "Sending header " + headers[columnNumber]);
        return headers[columnNumber];
      }
    }
    logger.log(WARNING, "Not able to supply header name.");
    return "";
  }

  /**
   * Returns the default value inforce for the requested column.
   * <p>
   * The type of object is same as returned by getColumnClass in JTable.
   *
   * @param columnNumber the column number for which default value is needed.
   *
   * @return returns a object representing the default value.
   */
  public Object getDefaultValue(int columnNumber) {
    Object value = null;
    if (defaultValuesMap != null) {
      value = defaultValuesMap.get(columnNumber);
      if (value instanceof Supplier<?> supplier)
        value = supplier.get();
    }
    return value;
  }

  /**
   * Returns the number of rows in the model. A JTable uses this method to
   * determine how many rows it should display.
   *
   * @return the number of rows in the SsTableModel
   */
  @Override
  public int getRowCount() {
    // Return the number of rows as one greater than those in the database;
    // it's used for inserting new rows
    if (allowInsertion) {
      return rowCount + 1;
    }
    // If insertion is not allowed then return the actual row count
    return rowCount;
  }

  /**
   * Returns the value for the cell at the specified row and column.
   *
   * @param row    the row whose value to be queried.
   * @param column the column whose value to be queried.
   *
   * @return value at the requested cell.
   */
  @Override
  public Object getValueAt(int row, int column) {
    Object value = null;
    if (row == rowCount) {
      value = getDefaultValue(column);
      return value;
    }

    try {
      // Row numbers in SsRowSet start from 1 whereas row numbering for JTable starts
      // from 0
      rowset.absolute(row + 1);

      // If it is null return null
      if (rowset.getObject(column + 1) == null) {
        return null;
      }

      // Column numbers in ssrowset start from 1 where as column numbering
      // for jtable start from 0.
      value = RowSetOps.getColumnObjectDirect(RSC.get(rowsModel, column + 1));
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while retrieving value.", se);
      messageDialog("Error while retrieving value.\n", se);
    }

    return value;
  }

  /**
   * Check if previous Java class column types are different from the rowset;
   * save the new column types.
   * @return true if different types
   * @throws SQLException
   */
  private boolean columnTypesChanged() throws SQLException {
    int newColumnCount = RowSetOps.getColumnCount(rowset);

    List<Class<?>> colClasses = new ArrayList<>();
    for (int col = 1; col <= newColumnCount; ++col) {
      colClasses.add(RowSetOps.getClassColumnType(rowset, col));
    }
    if (colClasses.equals(columnClasses)) {
      return false;
    } else {
      columnClasses = colClasses;
      return true;
    }
  }

  /**
   * Initializes the SsTableModel. (Gets the column count and row count for the
   * given RowSet.)
   */
  private void init(boolean inConstructor) {
    try {
      // If columnsChanged is true then will fireTableStructureChanged
      boolean columnsChanged = columnTypesChanged();

      columnCount = RowSetOps.getColumnCount(rowset);
      rowset.last();
      // Rows in the SsRowSet are numbered from 1, so the last row number gives the
      // row count
      rowCount = rowset.getRow();
      rowset.first();

      if (!inConstructor) {
        // *** Following code added 11-01-2004 per forum suggestion from Diego Gil (dags).
        // If data changes, alert listeners
        if (columnsChanged) {
          fireTableStructureChanged();
        } else {
          fireTableDataChanged();
        }
        // *** End addition
      }

    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception.", se);
    }
  }

  /**
   * Inserts a new row into the database. While doing so it inserts all the
   * defaults provided by user and if the primary column is specified along with
   * an SsDataValue implementation then the primary column value will be inserted.
   *
   * @param value  value entererd of a column
   * @param column the column number for which the value is entered.
   */
  protected void insertRow(Object value, int column) {
    if (value == null) {
      return;
    }
    insertRow(Map.of(column, value));
  }

  /**
   * Inserts a new row into the database with the values for several
   * columns, using a single insert. The defaults and the primary column
   * are set as for {@link #insertRow(Object, int) }; a column that has
   * no value in the map gets its default value, if it has one.
   *
   * <p>
   * An {@link SsDataGridHandler} is required, see
   * {@link #setSsDataGridHandler }; without one this is an internal
   * error, which is reported, and no row is inserted.
   *
   * @param values the value for each column, by column number;
   *               there are no null values
   */
  protected void insertRow(Map<Integer, Object> values) {
    if (dataGridHandler == null) {
      logger.log(ERROR, "Internal error: can not insert a row, there is no SsDataGridHandler.");
      messageDialog("Internal error: can not insert a row;\nthere is no SsDataGridHandler.", null);
      return;
    }
    if (dataGridHandler != null) {
      dataGridHandler.performPreInsertOps(rowCount);
    }

    try {
      // If not on the insert row, move to the insert row.
      if (!inInsertRow) {
        rowset.moveToInsertRow();
        // Set the defaults
        setDefaults();
        inInsertRow = true;
        // IS SsDATAVALUE IS PROVIDED SET PRIMARY KEY VALUE
        if (dataValue != null) {
          setPrimaryColumn();
        }
      }

      for (Map.Entry<Integer, Object> entry : values.entrySet()) {
        updateColumnObjectDirect(rowset, entry.getKey() + 1, entry.getValue());
      }

      RowSetOps.insertRow(rowset);
      if (rowCount != 0) {
        rowset.moveToCurrentRow();
      } else {
        rowset.first();
      }
      // There may be no current row, for example after the query is
      // executed again; the row has been inserted in any case.
      if (rowset.getRow() != 0)
        rowset.refreshRow();

      Supplier<String> text = () -> {
        try {
          return String.valueOf(rowset.getRow());
        } catch (SQLException e) {
          return "*** getRow() threw an SQLException ***";
        }
      };
      logger.log(DEBUG, () -> sf("Row number of inserted row : %s", text.get()));

      inInsertRow = false;
      rowCount++;

      if (dataGridHandler != null) {
        dataGridHandler.performPostInsertOps(rowCount - 1);
      }
      // With some databases a RowSet does not see its own inserts;
      // the handler is expected to take care of that.
      if (!rowset.absolute(rowCount)) {
        final int rowCountF = rowCount;
        logger.log(ERROR, () -> sf("After inserting a row, the RowSet has no row %d."
                                   + " One possible cause: SsDataGridHandler.performPostInsertOps"
                                   + " does not execute the query again.", rowCountF));
      }
      // If allowInsertion then add another empty insert row.
      int newRow = allowInsertion ? rowCount : rowCount - 1;
      fireTableRowsInserted(newRow, newRow);

    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while inserting row.", se);
      inInsertRow = false;
      messageDialog("Error while inserting row.\n", se);
      return;
    }

    logger.log(DEBUG, "Successfully added row.");
  }

  /** Returns the column's name, or its number if the name is not available. */
  private String columnLabel(int column) {
    try {
      return RowSetOps.getColumnName(rowset, column + 1);
    } catch (final SQLException se) {
      return String.valueOf(column + 1);
    }
  }

  /**
   * Inserts a new row with the values for several columns, using a
   * single insert; so the row is inserted with all the values or it is
   * not inserted. Like {@link #trySetValueAt(Object, int, int) } this
   * does not show a dialog and does not throw. A column that is not in
   * the map, or whose value is null, gets its default value if it has one,
   * see {@link #getDefaultValue(int) }. If there are no values, other
   * than null, then no row is inserted; that is not a problem.
   * <p>
   * If any of the values is not allowed, either the cell is not editable
   * or SsCellEditing does not permit the value, then the row is not inserted.
   *
   * @param values the value for each column, by column number
   * @return null if there was no problem, otherwise a description of
   *         why the row was not inserted
   */
  public String tryInsertRow(Map<Integer, Object> values) {
    final Map<Integer, Object> rowValues = new LinkedHashMap<>();
    quiet = true;
    quietMessage = null;
    try {
      for (Map.Entry<Integer, Object> entry : values.entrySet()) {
        final int column = entry.getKey();
        Object value = entry.getValue();
        if (value == null)
          continue;
        if (!isCellEditable(rowCount, column))
          return sf("Column '%s' is not editable in this row (SsCellEditing).",
                    columnLabel(column));

        // A date may come as a string, see setValueAt.
        final JDBCType type = RowSetOps.getJDBCColumnType(rowset, column + 1);
        if (DateTime.isHandledDateTimeJDBCType(type) && value instanceof String string) {
          value = getSQLDateTimeObject(string, RSC.get(rowsModel, column + 1));
          if (value == null && !string.isBlank())
            return sf("'%s' is not a valid %s for column '%s'.", string, type.getName(),
                      columnLabel(column));
        }
        if (cellEditing != null
            && !cellEditing.cellUpdateRequested(rowCount, column, null, value))
          return sf("Value not allowed for column '%s' (SsCellEditing).",
                    columnLabel(column));
        rowValues.put(column, value);
      }
      if (!rowValues.isEmpty())
        insertRow(rowValues);
      return quietMessage;
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while inserting row.", se);
      return "Error while inserting row.\n" + se.getMessage();
    } finally {
      quiet = false;
      quietMessage = null;
    }
  }

  /**
   * Returns true if the cell at rowIndex and columnIndex is editable. Otherwise,
   * a call to setValueAt() on the cell throws IllegalStateException.
   *
   * @param row    the row whose value to be queried
   * @param column the column whose value to be queried
   *
   * @return editable indicator for cell at row and column specified
   */
  @Override
  public boolean isCellEditable(int row, int column) {
    if (!isColumnEditable(column))
      return false;

    if (cellEditing != null) {
      return cellEditing.isCellEditable(row, column);
    }

    return true;
  }

  /**
   * Returns true if the column is not one of the uneditable columns,
   * see {@link #setUneditableColumns(int[]) }. Unlike
   * {@link #isCellEditable(int, int) } this does not consult SsCellEditing,
   * so it can be used for a row that does not exist yet.
   *
   * @param column the column to be queried
   * @return false if the column is in the uneditable columns list
   */
  public boolean isColumnEditable(int column) {
    if (uneditableColumns != null) {
      for (int uneditableColumn : uneditableColumns) {
        if (column == uneditableColumn)
          return false;
      }
    }
    return true;
  }

  /**
   * Returns true if the row is the row used for inserting a new row,
   * which is the row after the last database row.
   *
   * @param row the row to be queried
   * @return true if a value set in this row inserts a new row
   */
  public boolean isInsertRow(int row) {
    return row == rowCount;
  }

  /**
   * This function sets the default values for the present row.
   */
  protected void setDefaults() {
    if (defaultValuesMap == null) {
      return;
    }

    final Set<Integer> keySet = defaultValuesMap.keySet();
    final Iterator<?> iterator = keySet.iterator();
    try {
      while (iterator.hasNext()) {
        final Integer column = (Integer) iterator.next();

        logger.log(DEBUG, () -> "Column number is:" + column);

        // Columns specified start from 0 but for SsRowSet they start from 1
        //final int type = rowset.getColumnType(column.intValue() + 1);
        updateColumnObjectDirect(rowset, column + 1, defaultValuesMap.get(column));

      } // end of while

    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while setting defaults for row.", se);
      messageDialog("Error while setting defaults for row.\n", se);
    }
  } // end protected void setDefaults() {

  /**
   * Sets the default values for different columns. These values will be used
   * while inserting a new row.
   * <p>
   * <b>A value may be a {@link java.util.function.Supplier}.</b> It is evaluated
   * when the value is requested, {@link #getDefaultValue(int)}.
   * This works well with something like the current time.
   *
   * @param columnNumbers the column numbers for which defaults are required
   * @param values        the values for all the columns specified in first
   *                       argument
   */
  public void setDefaultValues(int[] columnNumbers, Object[] values) {
    if ((columnNumbers == null) || (values == null)) {
      defaultValuesMap = null;
    }

    if (defaultValuesMap == null) {
      defaultValuesMap = new HashMap<>();
    } else {
      defaultValuesMap.clear();
    }
    if ((columnNumbers != null) && (values != null)) {
      for (int i = 0; i < columnNumbers.length; i++) {
        defaultValuesMap.put(columnNumbers[i], values[i]);
      }
    }
  }

  /**
   * Sets the headers for the JTable. This function has to be called before
   * setting the RowSet for SsDataGrid.
   *
   * @param headers array of string objects representing the header for each
   *                 column.
   */
  public void setHeaders(String[] headers) {
    this.headers = Arrays.copyOf(headers, headers.length);
  }

  /**
   * Sets row insertion indicator; fireEvent so insertion row
   * is displayed. Note: must not be called directly, only through
   * SsDataGrid.
   *
   * @param insert true if user can insert new rows, else false.
   */
  public void setInsertion(boolean insert) {
    boolean change = allowInsertion != insert;
    allowInsertion = insert;
    // rowCount is the JTABLE index of the row after the database rows
    if (change) {
      if (insert)
        fireTableRowsInserted(rowCount, rowCount);
      else
        fireTableRowsDeleted(rowCount, rowCount);
    }
  }

  /**
   * A dialog, like when there's an error, uses this component as its parent.
   *
   * @param component component to parent dialogs.
   */
  public void setDialogParent(Component component) {
    this.dialogParent = component;
  }

  /**
   * Get the component to use as the parent for any dialogs,
   * typically error, generated from this SsTableModel.
   * @return parent for my dialogs.
   */
  protected Component getDialogParent() {
    return this.dialogParent;
  }

  /**
   * Sets the message window. This is used as parent component for pop up message
   * dialogs.
   *
   * @param component the component that should be used for message dialogs.
   * @deprecated use setDialogParent()
   */
  @Deprecated
  public void setMessageWindow(Component component) {
    setDialogParent(component);
  }

  /**
   * Updates the primary key column based on the SsDataValue implementation
specified for the SsTableModel and the underlying SQL data type.
   */
  protected void setPrimaryColumn() {
    try {
      //final int type = rowset.getColumnType(primaryColumn + 1);
      updateColumnObjectDirect(rowset, primaryColumn + 1, dataValue.getPrimaryColumnValue());
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while insering Primary Key value.", se);
      messageDialog("Error while inserting Primary Key value.\n", se);
    }
  }

  /**
   * Sets the column number which is the primary column for the table. This is
   * required if new rows have to be added to the JTable. For this to properly
   * work the SsDataValue object should also be provided SsDataValue is used to
   * get the value for the primary column.
   *
   * @param columnNumber the column which is the primary column.
   */
  public void setPrimaryColumn(int columnNumber) {
    primaryColumn = columnNumber;
  }

  /**
   * Sets the RowSet for SsTableModel to the given RowSet. This RowSet will
   * be used to get the data for JTable.
   *
   * @param rowsModel
   */
  // TODO: handle RowsModel.setRowSet()
  public void setRowsModel(RowsModel rowsModel) {
    this.rowsModel = rowsModel;
    this.rowset = rowsModel.getRowSet();
    init(false);
  }

  /**
   * Used to set an implementation of SsCellEditing interface which can be used to
determine dynamically if a given cell can be edited and to determine if a
given value is valid.
   *
   * @param cellEditing implementation of SsCellEditing interface.
   */
  public void setSsCellEditing(SsCellEditing cellEditing) {
    this.cellEditing = cellEditing;
  }

  /**
   * Used to set an implementation of SsDataGridHandler interface which can be
used to determine dynamically if a given row can be deleted, and what should
be done after row insertion, and deletion.
   * <p>
   * An SsDataGridHandler is required for inserting rows; inserting a row
   * without one is reported as an internal error and the row is not inserted.
   *
   * @param dataGridHandler implementation of SsDataGridHandler interface.
   */
  public void setSsDataGridHandler(SsDataGridHandler dataGridHandler) {
    this.dataGridHandler = dataGridHandler;
  }

  /**
   * Sets the SsDataValue interface implemention. This interface specifies
   * function to retrieve primary column values for a new row to be added.
   *
   * @param dataValue implementation of SsDataValue for determining PK
   */
  public void setSsDataValue(SsDataValue dataValue) {
    this.dataValue = dataValue;
  }

  /**
   * Sets the uneditable columns. The columns specified as uneditable will not be
   * available for user to edit. This overrides the isCellEditable function in
   * SsCellEditing.
   *
   * @param columnNumbers array specifying the column numbers which should be uneditable.
   */
  public void setUneditableColumns(int[] columnNumbers) {
    uneditableColumns = Arrays.copyOf(columnNumbers, columnNumbers.length);
  }

  /**
   * Like {@link #setValueAt(Object, int, int) } but does not show a dialog
   * and does not throw if the value is not written. This is for setting
   * many cells, for example paste, where the caller reports the cells
   * that were not written.
   *
   * @param value  the new value
   * @param row    the row whose value is to be changed
   * @param column the column whose value is to be changed
   * @return null if there was no problem, otherwise a description of
   *         why the value was not written
   */
  public String trySetValueAt(Object value, int row, int column) {
    if (!isCellEditable(row, column))
      return "Not editable.";
    quiet = true;
    quietMessage = null;
    try {
      setValueAt(value, row, column);
      return quietMessage;
    } finally {
      quiet = false;
      quietMessage = null;
    }
  }

  /**
   * Sets the value in the cell at row and column to value.
   *
   * @param _value  the new value
   * @param row    the row whose value is to be changed
   * @param column the column whose value is to be changed
   * @throws IllegalStateException if the cell is not editable,
   *         see {@link #isCellEditable(int, int) }
   */
  @Override
  public void setValueAt(Object _value, int row, int column) {
    if (!isCellEditable(row, column))
      throw new IllegalStateException(sf("Cell %d,%d is not editable", row, column));

    // Make local copy of object for date manipulations
    Object value = _value;

    // Get the type of the column
    JDBCType type;
    try {
      type = RowSetOps.getJDBCColumnType(rowset, column + 1);
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while updating value.", se);
      messageDialog("Error while updating value.\n", se);
      return;
    }

    // TODO Clean this up. Utilize java.util.Time.

    // If copying values the date will come as string so convert it to date object.
    if (DateTime.isHandledDateTimeJDBCType(type) && value instanceof String string) {
      value = getSQLDateTimeObject(string, RSC.get(rowsModel, column + 1));
      // Text that is not a date/time is an error; do not write null.
      if (value == null && !string.isBlank()) {
        messageDialog(sf("'%s' is not a valid %s.\n", string, type.getName()), null);
        return;
      }
    }

    // If cell editing interface implementation is provided info the user
    // that an update for cell has been requested.
    if (cellEditing != null) {
      boolean allowEdit;

      // If its new row send a null for the old value
      Object oldValue = row != rowCount ? getValueAt(row, column) : null;
      allowEdit = cellEditing.cellUpdateRequested(row, column, oldValue, value);

      // If the update is not permitted by SsCellEditing return; 
      // else go ahead and update the database.
      if (!allowEdit) {
        messageDialog("Value, or editing in general, not allowed for this cell.\n", null);
        return;
      }
    }

    // If a change is made in the insert row, add the row to the database;
    // the insertRow function also increments the row count
    if (row == rowCount) {
      insertRow(value, column);
      return;
    }

    var valueF = value;
    logger.log(DEBUG, () -> sf("Set value at %d,%d with %s", row, column, valueF));

    // The row and column numbering starts from 0 for jtable
    // but the columns and rows are numbered from 1 for RowSet.

    try {
      // You should be on the right row in the SsRowSet
      if (rowset.getRow() != (row + 1)) {
        rowset.absolute(row + 1);
      }
      if (value == null)
        rowset.updateNull(column + 1);
      else
        updateColumnObjectDirect(rowset, column + 1, value);

      RowSetOps.updateRow(rowset);
      // Tell the listeners, such as the table's sorter, that the cell changed.
      fireTableCellUpdated(row, column);

      logger.log(DEBUG, () -> sf("Updated value: %s.", getValueAt(row, column)));
    } catch (final SQLException se) {
      logger.log(ERROR, "SQL Exception while updating value.", se);
      // Discard the value that failed; otherwise it stays pending for the
      // row and is sent again with the next update of the row.
      try {
        rowset.cancelRowUpdates();
      } catch (final SQLException se2) {
        logger.log(DEBUG, "SQL Exception while cancelling update.", se2);
      }
      messageDialog("Error while updating value.\n", se);
    }
  }
}
// vi: sw=2 ts=8
