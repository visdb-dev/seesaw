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
package dev.visdb.seesaw;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.beans.Beans;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.reflect.Constructor;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EventObject;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

import javax.sql.RowSet;
import javax.swing.AbstractAction;
import javax.swing.ComboBoxModel;
import javax.swing.DefaultCellEditor;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.RowFilter;
import javax.swing.RowSorter;
import javax.swing.ScrollPaneConstants;
import javax.swing.SortOrder;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.TableColumnModelEvent;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

import com.raelity.jdk.sun.swing.table.TableSortHeaderRenderer;

import dev.visdb.seesaw.datasources.DateTime;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.html.SsHtml;
import dev.visdb.seesaw.html.SsHtmlPresenter;
import dev.visdb.seesaw.models.SimpleComboListSwingModel;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.table.ColumnWidthPolicy;
import dev.visdb.seesaw.table.SsCellEditing;
import dev.visdb.seesaw.table.SsDataValue;
import dev.visdb.seesaw.table.SsTableKeyAdapter;
import dev.visdb.seesaw.table.SsTableModel;
import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.datasources.DateTime.getDateTimeText;
import static dev.visdb.seesaw.datasources.DateTime.getDateTimeValue;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * SsTable provides a way to display information from a database in a table
 * format (aka "spreadsheet" or "datasheet" view). The SsTable takes a
 * RowSet as a source of data. It also provides different cell renderers
 * including a comboboxes renderer and a date renderer.
 * <p>
 * SsTable displays the information from its SsTableModel.
 * SsTable also provides an easy means for displaying headers.
 * Columns can be hidden or made uneditable. In addition, it provides much finer
 * control over which cells can be edited and which cells can't be edited. It
 * uses the SsCellEditing interface for achieving this. The implementation of
 * this interface also provides a way to specify what kind of information is
 * valid for each cell.
 * <p>
 * SsTable maps Control-X to delete multiple selected rows.
 * Adds copy/paste handling of rectangular regions.
 * <p>
 * SsTable uses the isCellEditable() method in SsCellEditing to determine if
 * a cell is editable or not. The cellUpdateRequested() method of SsCellEditing
 * is used to notify a user program when an update is requested. While doing so
 * it provides the present value in the cell and also the new value. Based on
 * this information the new value can be rejected or accepted by the program.
 * <p>
 * SsTable also provides an "extra" row to facilitate the addition of rows to
 * the table. Default values for various columns can be set programmatically. A
 * programmer can also specify which column is the primary key column for the
 * underlying RowSet and supply a primary key for that column when a new row
 * is being added.
 * <p>
 * While using the headers always set them before you set the RowSet.
 * Otherwise the headers will not appear.
 * <p>
 * Also if you are using column names rather than column numbers for different
 * function you have to call them only after setting the RowSet. Because
 * SsTable uses the RowSet to convert the column names to column numbers.
 * If you specify the column numbers you can do before or after setting the
 * RowsModel, it does not matter.
 * <p>
 * You can simply remember this order
 * <ol>
 * <li>Set the headers
 * <li>Set the RowsModel
 * <li>Other configuration.
 * </ol>
 * <b>Simple Example</b>:
 * {@snippet class=DataGridSnippets region=init1}
 *
 * Also See Examples 5, 6, 7 in the demo.
 *
 * <h2>Scroll pane and differences from JTable defaults</h2>
 * An SsTable creates its own {@link JScrollPane}, with both scroll bars
 * shown as needed. Add {@link #getComponent()} to the container,
 * not the table itself. Placed where it can grow, such as
 * {@code BorderLayout.CENTER}, the table follows the container's size.
 * <p>
 * Compared with a new {@link JTable}, an SsTable is configured as follows.
 * <ul>
 * <li>Columns start as wide as their header and content, set by the
 *     {@link #setColumnWidthPolicy(ColumnWidthPolicy) column width policy}
 *     {@link ColumnWidthPolicy#fitContent()}, rather than JTable's 75
 *     pixels. These preferred widths are the columns' natural widths.
 * <li>Auto-resize mode is {@link #AUTO_RESIZE_SUBSEQUENT_COLUMNS}, and
 *     {@link #getScrollableTracksViewportWidth()} is true only while the
 *     viewport is wider than the columns' natural widths. So the columns
 *     stretch to fill a wide viewport, and a narrow viewport shows a
 *     horizontal scroll bar instead of squeezing the columns.
 *     {@code setAutoResizeMode(AUTO_RESIZE_OFF)} keeps the columns at their
 *     widths in any viewport.
 * <li>The extra width of a wide viewport goes to the columns by weight,
 *     see {@link #setColumnWeight(int, double)}: by default mostly to the
 *     text columns, and a little to numbers, dates, check boxes and combo
 *     boxes. JTable shares it equally.
 * <li>Dragging a column edge wider sets that column's natural width;
 *     dragging it narrower never raises it. The other columns keep theirs,
 *     so the table scrolls only when the columns need more than the
 *     viewport. JTable makes every column's current width its preferred
 *     width. To save the widths the user sees, save
 *     {@link TableColumn#getWidth()}, not the preferred width.
 * <li>{@link #getFillsViewportHeight() fillsViewportHeight} is true, so the
 *     table's background fills the viewport below the last row.
 * <li>With {@link #setVisibleRowCount(int)} greater than zero, the preferred
 *     viewport size is computed from the columns and that many rows,
 *     rather than JTable's fixed 450 x 400.
 * <li>{@link #getSurrendersFocusOnKeystroke() surrendersFocusOnKeystroke}
 *     is true: typing in a cell gives the editor focus.
 * <li>Text cells are rendered through {@link SsHtml}, so database text that
 *     looks like HTML is not rendered as HTML by default; see
 *     {@link #setSsHtml(SsHtml)}.
 * <li>The table header draws arrows for multi-key sorting; sorting itself
 *     is off until {@link #setSorting(boolean) setSorting(true)}.
 * <li>An extra row for inserting new rows is shown; see
 *     {@link #setInsertion(boolean)}.
 * <li>Control-X deletes the selected rows after confirming; see
 *     {@link #setAllowDeletion(boolean)}. Copy and paste of rectangular
 *     regions is supported.
 * <li>{@code setComboRenderer} sets the row height to 20 pixels.
 * </ul>
 * <h2>Commonly used settings</h2>
 * <ul>
 * <li>{@link #setVisibleRowCount(int)}: rows shown when the window is packed.
 * <li>{@link #setColumnWidthPolicy(ColumnWidthPolicy)},
 *     {@link #adjustColumnWidths()} and {@link #setColumnWeight(int, double)}:
 *     column widths, and who gets the extra width.
 * <li>{@link #setColumnWidth(int)}: width of each column with
 *     {@link ColumnWidthPolicy#FIXED}.
 * <li>{@link #setAutoResizeMode(int)}: how columns share extra width.
 * <li>{@link #setHiddenColumns(List)} and {@link #setUneditableColumns(String[])}.
 * <li>{@link #setInsertion(boolean)}, {@link #setAllowDeletion(boolean)},
 *     {@link #setSorting(boolean)}.
 * <li>{@link #setDialogParent(java.awt.Component)}: parent for error and
 *     confirmation dialogs.
 * <li>{@link #setRowHeight(int)}, inherited from JTable.
 * </ul>
 */
@SuppressWarnings("serial")
public class SsTable extends JTable {
  // TODO BUG? there's no programatic way to change COPY/PASTE.
  //		For example to do keyAdapter.setAlloowInsertaion false.
  // TODO Add documentation for CUT/PASTE keys/operation.

  // TODO Add support for JFormattedTextField.
  // TODO Add support for GlazedList table features.

  // TODO: make this a visible option?
  private static final boolean REMOVE_KEYS_IF_PRIMARY_UNSORTED = false;

  /**
   * Editor for check box fields.
   */
  protected class CheckBoxEditor extends DefaultCellEditor {
    /** Variable to store the sql type. */
    protected JDBCType columnClass = null;

    /** Grid boolean editor. */
    public CheckBoxEditor() {
      super(new JCheckBox());
    }

    /** @return boolean/int */
    @Override
    public Object getCellEditorValue() {
      // Get the component and check if it is checked or not.
      boolean isSelected = ((JCheckBox) getComponent()).isSelected();

      // Check the column type and return corresponding object.
      // If it is integer then 1 is considered true and 0 false.
      if (columnClass == JDBCType.BOOLEAN) {
        return isSelected;
      } else {
        return isSelected ? 1 : 0;
      }
    }

    /** {@inheritDoc} */
    @Override
    public Component getTableCellEditorComponent(JTable table, Object value, boolean selected,
                                                 int row, int column) {
      // Get the component rendering the value.
      final JCheckBox checkBox = (JCheckBox) getComponent();
      boolean isSelected = false;

      // Check the type of column, it should be the same as the type of value.
      switch (value) {
        case Boolean b -> {
          columnClass = JDBCType.BOOLEAN; // Store the type of column we need
          isSelected = b;
        }
        case Integer i -> {
          columnClass = JDBCType.INTEGER; // Store the column class.
          // A value of 0 is false - any other value is true
          isSelected = i != 0;
        }
        default -> // The column is not boolean or integer, log error message.
          logger.log(Level.ERROR, "Can't set check box value. Unknown data type. Column type "
                                      + "should be Boolean or Integer for check box columns.");
      }

      checkBox.setSelected(isSelected); // Use value to check or uncheck box.
      return checkBox;
    }
  }

  /**
   * Renderer for check box fields.
   */
  protected class CheckBoxRenderer extends JCheckBox implements TableCellRenderer {
    /** {@inheritDoc} */
    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                   boolean hasFocus, int row, int column) {
      boolean isSelected = false;
      switch (value) {
        case Boolean b -> isSelected = b;
        case Integer i -> isSelected = i != 0;
        default ->
          logger.log(Level.ERROR, "Can't set check box value. Unknown data type. Column type "
                                      + "should be Boolean or Integer for check box columns.");
      }
      setSelected(isSelected);

      return this;
    }
  }

  /**
   * Editor for combo box fields.
   */
  protected class ComboEditor extends DefaultCellEditor {
    // Set the # of clicks required to edit the combo to 2.
    final int tmpClickCountToStart = 2;
    final Object[] items;
    final Object[] underlyingValues;

    /**
     * Combo Editor.
     * @param items the combo items
     * @param underlyingValues database values; may be null
     */
    public ComboEditor(Object[] items, Object[] underlyingValues) {
      super(new GridComboEditorComboBox());
      // TODO: copy the arrays? Or just agree that they are never modified.
      //		 Could use guava immutable then not worry about it.
      this.items = Arrays.copyOf(items, items.length);
      this.underlyingValues = Arrays.copyOf(underlyingValues, underlyingValues.length);

      getComponent().setModel(new GridComboModels().getComboModel());
    }

    /** {@inheritDoc} */
    @Override
    @SuppressWarnings("NonPublicExported")
    final public GridComboEditorComboBox getComponent() {
      return (GridComboEditorComboBox) super.getComponent();
    }

    /**
     * Combo editor value.
     * @return value for selected item
     */
    @Override
    public Object getCellEditorValue() {
      final GridComboModels.GridComboItem item = getComponent().getGridSelItem();

      if (item == null) {
        return underlyingValues != null ? underlyingValues[0] : null;
      }

      logger.log(TRACE, () -> sf("Item %s:%s", item.getElem(0), item.getElem(1)));
      return item.getElem(1);
    }

    /**
     * Return index of value in underlyingValues.
     * @param value look for this
     * @return index or -1 if can not find
     */
    protected int getIndexOf(Object value) {
      if (underlyingValues == null) {
        // If the value is null then set the display on the combo to blank (index -1)
        if (value == null) {
          return -1;
        }
        return ((Integer) value);
      }
      for (int i = 0; i < underlyingValues.length; i++) {
        if (underlyingValues[i].equals(value)) {
          return i;
        }
      }

      return -1;
    }

    /** {@inheritDoc} */
    @Override
    public Component getTableCellEditorComponent(JTable table, Object value, boolean selected,
                                                 int row, int column) {
      final JComboBox<?> comboBox = getComponent();
      comboBox.setSelectedIndex(getIndexOf(value));
      return comboBox;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isCellEditable(EventObject event) {
      if (event instanceof MouseEvent mouseEvent) {
        return mouseEvent.getClickCount() >= tmpClickCountToStart;
      }
      return true;
    }

    /**
     * Simple combox model that maps each combobox item to
     * the index into this ComboEditor's items array.
     */
    private final class GridComboModels extends SimpleComboListSwingModel {
      private GridComboModels() {
        super(2, new ArrayList<>(items.length));
        try (Remodel remodel = getRemodel()) {
          for (int i = 0; i < items.length; i++) {
            remodel.add(new GridComboItem(i));
          }
        }
      }

      @SuppressWarnings("unchecked")
      @Override
      public ComboBoxModel<GridComboItem> getComboModel() {
        return (ComboBoxModel<GridComboItem>) super.getComboModel();
      }

      class GridComboItem implements ListItem0, Cloneable {
        private final int listIdx;

        public GridComboItem(int listIdx) {
          this.listIdx = listIdx;
        }

        @Override
        public Object getElem(int index) {
          return index == 0          ? items[listIdx]
          : underlyingValues != null ? underlyingValues[listIdx]
                                     : listIdx;
        }
        @Override
        public Object clone() throws CloneNotSupportedException {
          return super.clone();
        }
        @Override
        public String toString() {
          return items[listIdx].toString();
        }
      }
    }
  }

  private final class GridComboEditorComboBox
      extends JComboBox<ComboEditor.GridComboModels.GridComboItem> {
    public ComboEditor.GridComboModels.GridComboItem getGridSelItem() {
      return (ComboEditor.GridComboModels.GridComboItem) super.getSelectedItem();
    }
  }

  /**
   * Renderer for cells that show text. The text may be HTML; how it is shown
   * is decided by the table's {@link #getSsHtml() SsHtml}.
   * This is the default renderer of an SsTable for text columns; the
   * renderers that SsTable provides extend it.
   * A subclass that sets the text itself should use {@link #setCellText(String)}.
   */
  protected class TextRenderer extends DefaultTableCellRenderer.UIResource {
    /** The presenter for the column of the cell that is being set up. */
    private SsHtmlPresenter presenter;

    /** Create the renderer. */
    public TextRenderer() {}

    /** {@inheritDoc} */
    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                   boolean hasFocus, int row, int column) {
      presenter = getSsHtmlPresenter(table.convertColumnIndexToModel(column));
      return super.getTableCellRendererComponent(table, value, selected, hasFocus, row, column);
    }

    /** {@inheritDoc} */
    @Override
    protected void setValue(Object value) {
      setCellText(value == null ? "" : value.toString());
    }

    /**
     * Set the text of the cell; use this, not {@code setText}.
     * @param text the text for the cell
     */
    protected final void setCellText(String text) {
      setText(presenter != null ? presenter.prepare(this, text) : text);
    }
  }

  /**
   * Renderer for combo box fields.
   */
  protected class ComboRenderer extends TextRenderer {
    Object[] displayValues = null;
    Object[] underlyingValues = null;

    /**
     * Combo renderer.
     * @param items the combo items
     * @param underlyingValues database values; may be null
     */
    public ComboRenderer(Object[] items, Object[] underlyingValues) {
      this.underlyingValues = underlyingValues;
      this.displayValues = items;
    }

    /**
     * Return index of value in underlyingValues.
     * return index of first item if match not found.
     * @param value look for this
     * @return index
     */
    protected int getIndexOf(Object value) {
      if (value == null) {
        return -1;
      }
      if (underlyingValues == null) {
        return ((Integer) value);
      }
      for (int i = 0; i < underlyingValues.length; i++) {
        if (underlyingValues[i].equals(value)) {
          return i;
        }
      }
      return 0;
    }

    /**
     * Show the display value that goes with the underlying value.
     * The underlying value itself is never put in the label.
     * @param value the underlying value
     */
    @Override
    protected void setValue(Object value) {
      int index = -1;
      if (displayValues.length > 0) {
        index = getIndexOf(value);
      } else {
        logger.log(Level.ERROR, () -> "No item in combo that corresponds to " + value);
      }

      if (index == -1) {
        setCellText("");
      } else {
        setCellText(displayValues[index].toString());
      }
    }
  }

  // https://forums.oracle.com/ords/apexds/post/date-editing-in-a-jtable-1380
  private class DateEditor extends DefaultCellEditor {
    int cIdx;
    private DateEditor(int cIdx) {
      super(new JTextField());
      this.cIdx = cIdx;
    }

    @Override
    public Object getCellEditorValue() {
      String strDate = ((JTextField) getComponent()).getText();
      return getDateTimeValue(strDate, RSC.get(rowsModel, cIdx + 1));
    }

    @Override
    public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected,
                                                 int row, int column) {
      JTextField tf = ((JTextField) getComponent());
      tf.setBorder(new LineBorder(Color.black));
      try {
        tf.setText(getDateTimeText(value, RSC.get(rowsModel, cIdx + 1)));
      } catch (Exception e) {
        tf.setText("");
      }
      return tf;
    }

    public boolean parseDate(String value) {
      Object dto = getDateTimeValue(value, RSC.get(rowsModel, cIdx + 1));
      return dto != null;
    }

    @Override
    public boolean stopCellEditing() {
      String value = ((JTextField) getComponent()).getText();
      if (!value.isEmpty()) {
        if (!parseDate(value)) {
          ((JComponent) getComponent()).setBorder(new LineBorder(Color.red));
          return false;
        }
      }
      return super.stopCellEditing();
    }
  } // end DateEditor

  // /**
  //  * Editor for date fields. Used the SSTextField as the editor, but changes the
  //  * format to mm/dd/yyy from yyyy-mm-dd.
  //  */
  // protected class DateEditor extends DefaultCellEditor
  // {
  // 	private final int cIdx;

  // 	/**
  // 	 * Grid date editor.
  // 	 * @param cIdx
  // 	 */
  // 	public DateEditor(int cIdx) {
  // 		//super(new SSTextField(SSTextField.MMDDYYYY));
  // 		super(new SSTextField(""));
  // 		this.cIdx = cIdx;
  // 		getComponent().setFocusTraversalKeysEnabled(false);
  // 		getComponent().addKeyListener(new KeyAdapter() {
  // 			int keyPressed = 0;

  // 			@Override
  // 			public void keyPressed(KeyEvent ke) {
  // 				// changed date key listener to clear date field when a new key is pressed
  // 				if ((ke.getKeyCode() == KeyEvent.VK_UP) || (ke.getKeyCode() == KeyEvent.VK_DOWN)
  // 						|| (ke.getKeyCode() == KeyEvent.VK_LEFT) || (ke.getKeyCode() == KeyEvent.VK_RIGHT)
  // 						|| (ke.getKeyCode() == KeyEvent.VK_ENTER) || (ke.getKeyCode() == KeyEvent.VK_TAB)) {
  // 					return;
  // 				}

  // 				keyPressed++;
  // 			}

  // 			@Override
  // 			public void keyReleased(KeyEvent ke) {
  // 				final JComponent editor = (JComponent) DateEditor.this.getComponent();
  // 				if (editor instanceof JTextField jtf) {
  // 					if (keyPressed == 0) {
  // 						jtf.setText(String.valueOf(ke.getKeyChar()));
  // 					}
  // 				}
  // 				keyPressed--;
  // 				if (keyPressed < 0) {
  // 					keyPressed = 0;
  // 				}
  // 			}
  // 		});
  // 	}

  // 	/**
  // 	 * Returns a date object representing the "MM/dd/yyyy" value in the cell.
  // 	 * @return sql date
  // 	 */
  // 	@Override
  // 	public Object getCellEditorValue() {
  // 		final String strDate = ((JTextField) (DateEditor.this.getComponent())).getText();
  // 		return (Date)getSQLDateTimeObject(strDate, RSC.get(rowSet, cIdx + 1));
  // 	}

  // 	/**
  // 	 * Returns the text field with the given date in the text field
  // 	 * (after the date is changed to "MM/DD/YYYY")
  // 	 * {@inheritDoc}
  // 	 */
  // 	@Override
  // 	public synchronized Component getTableCellEditorComponent(
  // 			JTable table, Object _value, boolean isSelected,
  // 			int row, int column) {

  // 		Object value = _value;
  // 		if (value instanceof Date date) {
  // 			value = getDateTimeText(date, RSC.get(rowSet, cIdx + 1));
  // 		}

  // 		return super.getTableCellEditorComponent(table, value, isSelected, row, column);

  // 	}

  // 	/**
  // 	 * Check if the cell is editable.
  // 	 * <p>
  // 	 * If number of clicks is less than the clickCountToStart return false
  // 	 * for cell editing.
  // 	 * @param event may be mouse event
  // 	 * @return true if editable
  // 	 */
  // 	@Override
  // 	public boolean isCellEditable(EventObject event) {
  // 		if (event instanceof MouseEvent mouseEvent) {
  // 			return mouseEvent.getClickCount() >= getClickCountToStart();
  // 		}

  // 		return true;
  // 	}
  // }

  /**
   * Renderer for date fields. Displays dates using mm/dd/yyyy format.
   */
  protected class DateRenderer extends TextRenderer {
    private final int cIdx;

    private DateRenderer(int cIdx) {
      this.cIdx = cIdx;
    }

    /**
     * Set the value to render. Expect date; if not, give it to super.
     * @param value probably a date
     */
    @Override
    public void setValue(Object value) {
      if (DateTime.toJavaTime(value) != null) {
        String strDate = getDateTimeText(value, RSC.get(rowsModel, cIdx + 1));
        setCellText(strDate);
      } else {
        super.setValue(value);
      }
    }
  }

  /**
   * This is the default editor for Numeric, String and Object column types.
   */
  class DefaultEditor extends DefaultCellEditor {
    /**
     * Implementation of KeyListener and FocusListener for the editor component.
     */
    protected class MyListener implements KeyListener, FocusListener {
      int keyPressed = 0;

      /**
       * Select all text when focus is gained
       */
      @Override
      public void focusGained(FocusEvent fe) {
        ((JTextField) getComponent()).selectAll();
      }

      /**
       * sets the keyPressed variable to zero.
       */
      @Override
      public void focusLost(FocusEvent fe) {
        // Set the key press tracker to 0 when the field loses focus.
        keyPressed = 0;
      }

      /**
       * Increment the key pressed variable when ever there is a key pressed event, other than the Tab key.
       * <p>
       * It is assumed that the editor will not get the keyPressed event for the first key,
       * which triggers the editor. That event is consumed by the JTable.
       */
      @Override
      public void keyPressed(KeyEvent ke) {
        if (ke.getKeyCode() != KeyEvent.VK_TAB) {
          keyPressed++;
        }
      }

      /**
       * Based on if this is first key release event the contents will be cleared
       */
      @Override
      public void keyReleased(KeyEvent ke) {
        final JComponent editor = (JComponent) DefaultEditor.this.getComponent();
        if (editor instanceof JTextField jtf) {
          if ((keyPressed == 0) && Character.isLetterOrDigit(ke.getKeyChar())) {
            jtf.setText(String.valueOf(ke.getKeyChar()));
          }
        }
        keyPressed--;
        if (keyPressed < 0) {
          keyPressed = 0;
        }
      }

      @Override
      public void keyTyped(KeyEvent ke) {
        // do nothing
      }
    }

    /**
     * Constructor to instantiate an object of column type from a string.
     */
    Constructor<?> constructor;

    /**
     * Value of the editor.
     */
    // TODO: get rid of value, see getCellEditorValue/stopCellEditing
    //		 We could probably create a new method getCellValue and use
    //		 initial part of stopCellEditing code in it and then call
    //		 this new funds getCellEditorValue and in stopCellEditing.
    Object value;

    /**
     * Constructs Default Editor.
     */
    public DefaultEditor() {
      super(new SsTextField()); // TODO: just JTextField
      getComponent().setFocusTraversalKeysEnabled(false);
      final MyListener listener = new MyListener();
      getComponent().addFocusListener(listener);
      getComponent().addKeyListener(listener);
    }

    /**
     * Returns the cell value.
     */
    @Override
    public Object getCellEditorValue() {
      return value;
    }

    @Override
    @SuppressWarnings({"UseSpecificCatch", "BroadCatchBlock", "TooBroadCatch"})
    public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected,
                                                 int row, int column) {
      // Set initial value to null.
      this.value = null;

      ((JComponent) getComponent()).setBorder(new LineBorder(Color.black));

      // Get a constructor for an object of the current column type.
      // This is needed for returning the value in column class object
      try {
        Class<?> type = table.getColumnClass(column);
        if (type == Object.class) {
          type = String.class;
        }
        constructor = type.getConstructor(new Class<?>[] {String.class});
      } catch (final Exception e) {
        return null;
      }

      return super.getTableCellEditorComponent(table, value, isSelected, row, column);
    }

    @Override
    @SuppressWarnings({"UseSpecificCatch", "TooBroadCatch"})
    public boolean stopCellEditing() {
      final String s = (String) super.getCellEditorValue();

      if (s.trim().isEmpty()) {
        if (constructor.getDeclaringClass() == String.class) {
          value = s;
        }
      } else {
        try {
          value = constructor.newInstance(new Object[] {s});
        } catch (final Exception e) {
          // Draw a red border if the value object can't be created.
          // Probably the data entered is not right (string in number field or vice-versa)
          ((JComponent) getComponent()).setBorder(new LineBorder(Color.red));
          return false;
        }
      }

      return super.stopCellEditing();
    }
  }

  /**
   * Log4j Logger for component
   */
  private static final Logger logger = JStuff.getLogger();

  /**
   * Variable to indicate if rows can be deleted.
   */
  private boolean allowDeletion = true;

  /**
   * Variable to indicate if execute() should be called on the RowSet.
   */
  private boolean callExecute = true;

  /**
   * Width of each column with ColumnWidthPolicy.FIXED.
   */
  private int columnWidth = 100;

  /**
   * Rows to size the preferred viewport for; 0 uses JTable's behavior.
   */
  private int visibleRowCount = 0;

  /** Sets the columns' preferred (natural) widths. */
  private ColumnWidthPolicy columnWidthPolicy = ColumnWidthPolicy.fitContent();

  /** True when the policy should run again when the table is shown. */
  private boolean columnWidthsPending;

  /** Column weights set by the application, by model column. */
  private final Map<Integer, Double> columnWeights = new HashMap<>();

  /** While true, column width changes don't trigger another layout. */
  private boolean ignoreColumnMarginChanged;

  /**
   * True when the weighted layout should start from the natural widths
   * instead of the current widths, after the natural widths, the weights
   * or the columns changed.
   */
  private boolean layoutFromNatural = true;

  /**
   * The widths the weighted layout starts from, of these columns; see
   * {@link #layoutByWeight()}. True baseFromCurrent: start from the current
   * widths, after any other layout, such as a drag.
   */
  private TableColumn[] baseColumns;
  private int[] baseWidths;
  private boolean baseFromCurrent;

  /**
   * The column being dragged, and the columns with their widths and
   * natural widths when the drag started; see
   * {@link #accommodateDrag(TableColumn)}.
   */
  private TableColumn dragColumn;
  private TableColumn[] dragColumns;
  private int[] dragStartWidths;
  private int[] dragStartNatural;

  // Temporary evaluation switches, not API; see NOTES/NEXT_RELEASE and
  // issue #83. Not final, so they can be flipped from a debugger.
  private static boolean naturalWidthsEnabled = evaluationSwitch("seesaw.table.naturalWidths");
  private static boolean columnWeightsEnabled = evaluationSwitch("seesaw.table.weights");

  private static boolean evaluationSwitch(String name) {
    String value = System.getProperty(name);
    if (value == null)
      return true;
    System.getLogger(SsTable.class.getName()).log(WARNING,
        "{0}={1}: temporary evaluation switch, will be removed (issue #83)", name, value);
    return !"false".equalsIgnoreCase(value.trim());
  }

  /**
   * Column numbers that have to be hidden.
   */
  private List<Integer> hiddenColumnsList = Collections.emptyList();

  /**
   * Variable to indicate if the data grid will display an additional row for
   * inserting new rows.
   */
  private boolean insertion = true;

  /**
   * Variable indicating that sorting, by clicking on column header,
   * is allowed.
   */
  private boolean sorting = false;

  /**
   * Keep rowSorter state here while it's disabled by insertion row.
   * Should be null if sorting not enabled.
   */
  private List<? extends RowSorter.SortKey> savedRowSorterKeys;
  private RowFilter<SsTableModel, Integer> savedRowFilter;

  /**
   * Component where messages should be popped up.
   */
  private Component dialogParent = null;

  /**
   * Scrollpane used to scroll datagrid.
   */
  private JScrollPane scrollPane = null;

  /**
   * RowSet from which component will get/set values.
   */
  private RowSet rowSet = null;
  private RowsModel rowsModel = null;

  /** The table's SsHtml; null for the default. */
  private SsHtml ssHtml;

  /** A presenter for each column, by model index, so reports are by column. */
  private final Map<Integer, SsHtmlPresenter> htmlPresenters = new HashMap<>();

  /**
   * Set how text from the database that may be HTML is shown in the cells
   * of this table. This is used by the default renderer for text columns
   * and by the combo and date renderers.
   * {@link dev.visdb.seesaw.html.Rules#INLINE} is meant for table cells, for example
   * {@snippet :
   * table.setSsHtml(SsHtmlChecker.get(Rules.INLINE));
   * }
   * @param ssHtml the {@code SsHtml} to use;
   *        null to use {@link SsHtml#getDefault(JComponent)}
   */
  public void setSsHtml(SsHtml ssHtml) {
    this.ssHtml = ssHtml;
    htmlPresenters.values().forEach(presenter -> presenter.setSsHtml(ssHtml));
    repaint();
  }

  /**
   * How text from the database that may be HTML is shown in the cells of
   * this table.
   * @return the {@code SsHtml} that was set, or else {@link SsHtml#getDefault(JComponent)}
   */
  public SsHtml getSsHtml() {
    return ssHtml != null ? ssHtml : SsHtml.getDefault(this);
  }

  /**
   * The presenter that a renderer uses to show the text of a column;
   * it applies {@link #getSsHtml()} and logs what is refused, by column.
   * @param modelColumn index of the column in the model
   * @return the presenter for the column, never null
   */
  protected SsHtmlPresenter getSsHtmlPresenter(int modelColumn) {
    return htmlPresenters.computeIfAbsent(modelColumn, column -> {
      SsHtmlPresenter presenter = new SsHtmlPresenter(this, () -> htmlSource(column));
      presenter.setSsHtml(ssHtml);
      return presenter;
    });
  }

  /** Name a column for the log. */
  private String htmlSource(int modelColumn) {
    String name = "";
    if (modelColumn >= 0 && modelColumn < getModel().getColumnCount())
      name = getModel().getColumnName(modelColumn);
    return sf("SsTable[%s:%d]", name, modelColumn);
  }

  /**
   * Constructs an empty data grid.
   */
  public SsTable() {
    dialogParent = this;
    init();
  }

  /** {@inheritDoc} */
  @Override
  protected SsTableModel createDefaultDataModel() {
    return new SsTableModel();
  }

  /**
   * {@inheritDoc }
   * <p>
   * This override installs a JTableHeader with a configurable
   * TableCellRender,
   * <a href="https://github.com/errael/jdk-assist#table-sort-header-renderer">
   * TableSortHeaderRenderer</a>,
   * for displaying arrows for multikey soriting.
   */
  @Override
  protected JTableHeader createDefaultTableHeader() {
    return new JTableHeader(columnModel) {
      @Override
      protected TableCellRenderer createDefaultRenderer() {
        return new TableSortHeaderRenderer();
      }
    };
  }

  /**
   * {@inheritDoc}
   * <p>
   * Track the viewport width only while the viewport is wider than the
   * columns' preferred widths, their natural widths. So the columns stretch
   * to fill a wide viewport, by weight, and a narrow viewport gets a
   * horizontal scroll bar instead of squeezed columns. With
   * {@link #AUTO_RESIZE_OFF} the viewport width is never tracked.
   */
  @Override
  public boolean getScrollableTracksViewportWidth() {
    if (getAutoResizeMode() == AUTO_RESIZE_OFF)
      return false;
    return getParent() instanceof JViewport viewport
           && getPreferredSize().width < viewport.getWidth();
  }

  /**
   * True while the user drags a column edge and the table is wider than
   * its viewport, so it scrolls. Then a drag acts as with
   * {@link #AUTO_RESIZE_OFF}: the column changes and the table grows or
   * shrinks, rather than squeezing the columns to its right.
   */
  private boolean dragWhileScrolling() {
    JTableHeader header = getTableHeader();
    return autoResizeMode != AUTO_RESIZE_OFF
           && header != null && header.getResizingColumn() != null
           && getParent() instanceof JViewport
           && !getScrollableTracksViewportWidth();
  }

  /** {@inheritDoc} The weighted layout starts again from the natural widths. */
  @Override
  public void columnAdded(TableColumnModelEvent e) {
    layoutFromNatural = true;
    super.columnAdded(e);
  }

  /** {@inheritDoc} The weighted layout starts again from the natural widths. */
  @Override
  public void columnRemoved(TableColumnModelEvent e) {
    layoutFromNatural = true;
    super.columnRemoved(e);
  }

  /** {@inheritDoc} See {@link #dragWhileScrolling()}. */
  @Override
  public void columnMarginChanged(ChangeEvent e) {
    if (ignoreColumnMarginChanged)
      return;
    if (!dragWhileScrolling()) {
      super.columnMarginChanged(e);
      return;
    }
    int mode = autoResizeMode;
    autoResizeMode = AUTO_RESIZE_OFF;
    try {
      super.columnMarginChanged(e);
    } finally {
      autoResizeMode = mode;
    }
  }

  /**
   * JDK 27's {@code JTable.doLayout()} treats the layout as an initial one,
   * and ignores the column being dragged, whenever any column's width is
   * exactly 75 while its preferred width is not 75 (a check added by
   * JDK-8375573; current JDK master no longer has it). While dragging, the
   * squeezed columns often land on 75, and then no column edge can be
   * dragged until the window is resized.
   */
  private static final boolean JDK27_LAYOUT_BUG = Runtime.version().feature() == 27;

  /**
   * Defeat JDK 27's 75 pixel check during a column drag by making such a
   * column's preferred width 75 too. Harmless: at the end of a drag
   * layout, JTable recomputes every preferred width from the widths.
   */
  private void avoidJdk27LayoutBug() {
    JTableHeader header = getTableHeader();
    if (header == null || header.getResizingColumn() == null)
      return;
    for (int i = 0; i < columnModel.getColumnCount(); i++) {
      TableColumn col = columnModel.getColumn(i);
      if (col.getWidth() == 75 && col.getPreferredWidth() != 75)
        col.setPreferredWidth(75);
    }
  }

  /**
   * {@inheritDoc}
   * <p>
   * While the table tracks the viewport, the extra width goes to the
   * columns by weight, see {@link #setColumnWeight(int, double)}. A column
   * drag sets the dragged column's preferred width, its natural width; see
   * {@link #accommodateDrag(TableColumn)} and {@link #dragWhileScrolling()}.
   */
  @Override
  public void doLayout() {
    JTableHeader header = getTableHeader();
    TableColumn resizing = header == null ? null : header.getResizingColumn();
    boolean scrolling = dragWhileScrolling();
    if (resizing == null)
      dragColumn = null;
    if (resizing == null && layoutByWeight())
      return;
    baseFromCurrent = true;
    if (resizing != null && !scrolling && naturalWidthsEnabled
        && autoResizeMode == AUTO_RESIZE_SUBSEQUENT_COLUMNS) {
      accommodateDrag(resizing);
      return;
    }
    if (JDK27_LAYOUT_BUG)
      avoidJdk27LayoutBug();
    if (!scrolling) {
      super.doLayout();
      return;
    }
    int mode = autoResizeMode;
    autoResizeMode = AUTO_RESIZE_OFF;
    try {
      super.doLayout();
    } finally {
      autoResizeMode = mode;
    }
  }

  /**
   * A column drag while the table fits the viewport, in
   * {@link #AUTO_RESIZE_SUBSEQUENT_COLUMNS} mode. As with JTable, the
   * columns to the right of the dragged column give or take the width, so
   * the edge follows the mouse. Unlike JTable, the columns to the right
   * first give up the width they have beyond their preferred widths, their
   * natural widths, and only then get narrower than that; a column made
   * narrower than its natural width gets that width as its natural width.
   * The dragged column's width becomes its natural width when the drag
   * makes it wider; a drag that makes it narrower never raises its natural
   * width, so a narrower window can still take the width the column has
   * beyond it. Width given back goes to the columns to the right by weight. JTable
   * would instead make every preferred width the current width, so the
   * stretched widths, and the table would scroll in a narrower viewport
   * even though no data is hidden.
   */
  private void accommodateDrag(TableColumn resizing) {
    TableColumn[] cols = columns();
    int n = cols.length;
    int dragged = Arrays.asList(cols).indexOf(resizing);
    if (dragged < 0)
      return;
    // Each step starts from the widths when the drag started, so the
    // result doesn't depend on how many mouse events the drag had.
    if (dragColumn != resizing || !Arrays.equals(cols, dragColumns)) {
      dragColumn = resizing;
      dragColumns = cols;
      dragStartWidths = new int[n];
      dragStartNatural = new int[n];
      for (int i = 0; i < n; i++) {
        dragStartWidths[i] = cols[i].getWidth();
        dragStartNatural[i] = cols[i].getPreferredWidth();
      }
      // The header already changed the dragged column's width.
      dragStartWidths[dragged] += getWidth() - columnModel.getTotalColumnWidth();
    }
    int[] widths = dragStartWidths.clone();
    int[] natural = dragStartNatural.clone();
    int change = resizing.getWidth() - widths[dragged];
    double[] weights = new double[n];
    int[] limits = new int[n];
    if (change > 0) { // wider; take from the columns to the right
      int need = change;
      for (int pass = 0; pass < 2 && need > 0; pass++) {
        for (int i = dragged + 1; i < n; i++) {
          int min = cols[i].getMinWidth();
          int floor = Math.max(natural[i], min);
          // First the width beyond the natural width, then down to the minimum.
          limits[i] = pass == 0 ? Math.max(0, widths[i] - floor)
                      : Math.max(0, Math.min(widths[i], floor) - min);
          weights[i] = limits[i];
        }
        need -= distribute(widths, weights, limits, -1, need);
      }
      widths[dragged] += change - need; // what the others can't give
    } else if (change < 0) { // narrower; give to the columns to the right
      for (int pass = 0; pass < 2; pass++) {
        for (int i = dragged + 1; i < n; i++) {
          limits[i] = Math.max(0, cols[i].getMaxWidth() - widths[i]);
          if (limits[i] > 0)
            weights[i] = pass == 0 ? Math.max(0, getColumnWeight(cols[i].getModelIndex())) : 1;
        }
        if (Arrays.stream(weights).sum() > 0)
          break;
      }
      int given = distribute(widths, weights, limits, +1, -change);
      widths[dragged] -= given; // what the others can't take stays
    }
    // Wider than at the start of the drag: that's the natural width.
    // Narrower: the natural width only goes down, never up.
    natural[dragged] = widths[dragged] > dragStartWidths[dragged] ? widths[dragged]
                       : Math.min(natural[dragged], widths[dragged]);
    for (int i = dragged + 1; i < n; i++)
      natural[i] = Math.min(natural[i], widths[i]);
    ignoreColumnMarginChanged = true; // the drag already laid out the table
    try {
      for (int i = 0; i < n; i++) {
        cols[i].setWidth(widths[i]);
        if (i >= dragged)
          cols[i].setPreferredWidth(natural[i]);
      }
    } finally {
      ignoreColumnMarginChanged = false;
    }
  }

  private TableColumn[] columns() {
    TableColumn[] cols = new TableColumn[columnModel.getColumnCount()];
    for (int i = 0; i < cols.length; i++)
      cols[i] = columnModel.getColumn(i);
    return cols;
  }

  private int[] preferredWidths() {
    int[] widths = new int[columnModel.getColumnCount()];
    for (int i = 0; i < widths.length; i++)
      widths[i] = columnModel.getColumn(i).getPreferredWidth();
    return widths;
  }

  /**
   * While the table tracks the viewport, start from the base widths, the
   * widths after the last drag or other layout, and change them by the
   * difference between the table width and their total; the widths the
   * user dragged stay as they are except for that difference. Since every
   * step of a window resize starts from the same base widths, making the
   * window wider and then narrower again gives back the same widths.
   * Extra width goes to the columns by weight, a column stops at its
   * maximum width; if no column has a weight, they share it equally. Width
   * to give up comes from the width the columns have beyond their natural
   * widths, by weight first, then in proportion to that width. After the
   * natural widths, the weights or the columns change, the layout starts
   * from the natural widths.
   *
   * @return false if JTable should lay out the columns
   */
  private boolean layoutByWeight() {
    if (!columnWeightsEnabled || autoResizeMode == AUTO_RESIZE_OFF
        || !getScrollableTracksViewportWidth())
      return false;
    TableColumn[] cols = columns();
    int n = cols.length;
    int[] natural = preferredWidths();
    // Start from the same widths until something else changes them, so
    // the result doesn't depend on how many steps a window resize had.
    if (layoutFromNatural)
      baseWidths = natural.clone();
    else if (baseFromCurrent || !Arrays.equals(cols, baseColumns)) {
      baseWidths = new int[n];
      for (int i = 0; i < n; i++)
        baseWidths[i] = cols[i].getWidth();
    }
    baseColumns = cols;
    baseFromCurrent = false;
    layoutFromNatural = false;
    for (int i = 0; i < n; i++) {
      if (baseWidths[i] < natural[i]) {
        baseWidths = natural.clone();
        break;
      }
    }
    boolean fromNatural = Arrays.equals(baseWidths, natural);
    int[] widths = baseWidths.clone();
    int delta = getWidth() - Arrays.stream(widths).sum();
    if (delta < 0 && fromNatural)
      return false;
    double[] weights = new double[n];
    int[] limits = new int[n];
    if (delta > 0) {
      for (int i = 0; i < n; i++) {
        TableColumn col = columnModel.getColumn(i);
        limits[i] = Math.max(0, col.getMaxWidth() - widths[i]);
        if (limits[i] > 0)
          weights[i] = Math.max(0, getColumnWeight(col.getModelIndex()));
      }
      if (Arrays.stream(weights).sum() == 0)
        for (int i = 0; i < n; i++)
          weights[i] = limits[i] > 0 ? 1 : 0;
      distribute(widths, weights, limits, +1, delta);
    } else if (delta < 0) {
      for (int i = 0; i < n; i++) {
        TableColumn col = columnModel.getColumn(i);
        limits[i] = Math.max(0, widths[i] - Math.max(natural[i], col.getMinWidth()));
        if (limits[i] > 0)
          weights[i] = Math.max(0, getColumnWeight(col.getModelIndex()));
      }
      int taken = distribute(widths, weights, limits, -1, -delta);
      for (int i = 0; i < n; i++) {
        TableColumn col = columnModel.getColumn(i);
        limits[i] = Math.max(0, widths[i] - Math.max(natural[i], col.getMinWidth()));
        weights[i] = limits[i];
      }
      taken += distribute(widths, weights, limits, -1, -delta - taken);
      if (taken < -delta)
        return false; // not enough width beyond the natural widths
    }
    boolean changed = false;
    boolean ignoring = ignoreColumnMarginChanged;
    ignoreColumnMarginChanged = true; // no need to lay out again
    try {
      for (int i = 0; i < n; i++) {
        TableColumn col = columnModel.getColumn(i);
        if (col.getWidth() != widths[i]) {
          col.setWidth(widths[i]);
          changed = true;
        }
      }
    } finally {
      ignoreColumnMarginChanged = ignoring;
    }
    if (changed)
      repaint();
    return true;
  }

  /**
   * Change widths by up to amount in total, sign +1 to add or -1 to take,
   * each column in proportion to its weight and by no more than its limit.
   * A column that reaches its limit stops, and the others share the rest.
   *
   * @return the width given or taken
   */
  private static int distribute(int[] widths, double[] weights, int[] limits,
                                int sign, int amount) {
    double[] w = weights.clone();
    int done = 0;
    while (done < amount) {
      int left = amount - done;
      double total = Arrays.stream(w).sum();
      if (total == 0)
        break;
      int[] shares = new int[widths.length];
      double sofar = 0;
      int given = 0;
      int atLimit = -1;
      for (int i = 0; i < widths.length; i++) {
        if (w[i] == 0)
          continue;
        sofar += w[i];
        int upTo = (int)Math.round(left * sofar / total);
        shares[i] = upTo - given;
        given = upTo;
        if (shares[i] >= limits[i]) {
          atLimit = i;
          break;
        }
      }
      if (atLimit < 0) {
        for (int i = 0; i < widths.length; i++)
          widths[i] += sign * shares[i];
        done += given;
        break;
      }
      // This column stops at its limit; share again without it.
      widths[atLimit] += sign * limits[atLimit];
      done += limits[atLimit];
      limits[atLimit] = 0;
      w[atLimit] = 0;
    }
    return done;
  }

  /** Space inside each cell, left and right, so values don't touch the grid. */
  private static final int CELL_PADDING = 3;

  /** Renderer borders with the cell padding added, by renderer border. */
  private final Map<Border, Border> paddedBorders = new IdentityHashMap<>();

  /**
   * {@inheritDoc}
   * <p>
   * Adds {@value #CELL_PADDING} pixels of empty space inside the cell, on
   * the left and right, to renderers that are a {@link JComponent},
   * except check boxes.
   */
  @Override
  public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
    Component c = super.prepareRenderer(renderer, row, column);
    if (c instanceof JComponent jc && !(c instanceof JCheckBox)) {
      Border border = jc.getBorder();
      if (!paddedBorders.containsValue(border)) // padded already
        jc.setBorder(paddedBorders.computeIfAbsent(border, b -> new CompoundBorder(
            b, new EmptyBorder(0, CELL_PADDING, 0, CELL_PADDING))));
    }
    return c;
  }

  /**
   * Returns the weight of a column: its share of the extra width when the
   * viewport is wider than the columns' natural widths.
   * Unless set with {@link #setColumnWeight(int, double)}, the weight is
   * 0.1 for columns of numbers, dates and times, check boxes and combo
   * boxes, which gain little from more width, and 1 for the others, text.
   * So text gets most of the extra width, and the other columns a little.
   * If every column's weight is 0, the columns share the extra width
   * equally.
   *
   * @param column the column, in the model
   * @return the column's weight
   */
  public double getColumnWeight(int column) {
    Double weight = columnWeights.get(column);
    return weight != null ? weight : defaultColumnWeight(column);
  }

  /**
   * Sets the weight of a column: its share of the extra width when the
   * viewport is wider than the columns' natural widths. A column with
   * weight 2 gets twice the extra width of one with weight 1; a column
   * with weight 0 stays at its natural width. For example, in demo
   * Example 7 the supplier and part names are combo box columns, weight 0.1
   * by default; there they get the extra width like text:
   * {@snippet :
   * table.setColumnWeight("supplier_id", 1); // Supplier Name
   * table.setColumnWeight("part_id", 1);     // Part Name
   * }
   *
   * @param column the column, in the model
   * @param weight the weight, 0 or more; a negative weight restores the
   *        default, see {@link #getColumnWeight(int)}
   */
  public void setColumnWeight(int column, double weight) {
    if (weight < 0 || Double.isNaN(weight))
      columnWeights.remove(column);
    else
      columnWeights.put(column, weight);
    layoutFromNatural = true;
    revalidate();
    repaint();
  }

  /**
   * Returns the weight of a column, by its name in the RowSet.
   *
   * @param column name of the column
   * @return the column's weight, see {@link #getColumnWeight(int)}
   * @throws SQLException SQLException
   */
  public double getColumnWeight(String column) throws SQLException {
    return getColumnWeight(RowSetOps.getColumnIndex(rowSet, column) - 1);
  }

  /**
   * Sets the weight of a column, by its name in the RowSet.
   *
   * @param column name of the column
   * @param weight the weight, see {@link #setColumnWeight(int, double)}
   * @throws SQLException SQLException
   */
  public void setColumnWeight(String column, double weight) throws SQLException {
    setColumnWeight(RowSetOps.getColumnIndex(rowSet, column) - 1, weight);
  }

  /** Default weight of columns that gain little from more width. */
  private static final double MINOR_WEIGHT = 0.1;

  private double defaultColumnWeight(int column) {
    int viewColumn = convertColumnIndexToView(column);
    if (viewColumn >= 0) {
      TableCellRenderer renderer = columnModel.getColumn(viewColumn).getCellRenderer();
      if (renderer instanceof ComboRenderer || renderer instanceof DateRenderer
          || renderer instanceof CheckBoxRenderer)
        return MINOR_WEIGHT;
    }
    if (column < 0 || column >= getModel().getColumnCount())
      return 1;
    Class<?> type = getModel().getColumnClass(column);
    if (type == null)
      return 1;
    return Number.class.isAssignableFrom(type) || Boolean.class.isAssignableFrom(type)
           || java.util.Date.class.isAssignableFrom(type)
           || Temporal.class.isAssignableFrom(type) ? MINOR_WEIGHT : 1;
  }

  /**
   * Returns the policy that sets the columns' preferred widths.
   *
   * @return the column width policy
   * @see #setColumnWidthPolicy(ColumnWidthPolicy)
   */
  public ColumnWidthPolicy getColumnWidthPolicy() {
    return columnWidthPolicy;
  }

  /**
   * Sets the policy that sets the columns' preferred widths, their natural
   * widths, and applies it. The default is
   * {@link ColumnWidthPolicy#fitContent()}; {@link ColumnWidthPolicy#FIXED}
   * makes every column {@link #getColumnWidth()} wide.
   * <p>
   * The policy runs when the table is first shown, after columns are hidden
   * or shown, and on {@link #adjustColumnWidths()}.
   *
   * @param policy the policy; null for {@link ColumnWidthPolicy#FIXED}
   */
  public void setColumnWidthPolicy(ColumnWidthPolicy policy) {
    final ColumnWidthPolicy oldValue = columnWidthPolicy;
    columnWidthPolicy = policy != null ? policy : ColumnWidthPolicy.FIXED;
    firePropertyChange("columnWidthPolicy", oldValue, columnWidthPolicy);
    adjustColumnWidths();
  }

  /**
   * Runs the column width policy now. Call it after a requery or after
   * loading rows, when the columns should fit the new data; it isn't run
   * automatically when the data changes, since columns that jump while the
   * user works are worse than a clipped value. It resets the widths the
   * user dragged, so call it right after loading, not while the user edits.
   *
   * @see #setColumnWidthPolicy(ColumnWidthPolicy)
   */
  public void adjustColumnWidths() {
    runColumnWidthPolicy();
    revalidate();
    repaint();
  }

  private void runColumnWidthPolicy() {
    if (columnModel.getColumnCount() > 0)
      columnWidthPolicy.adjustWidths(this);
    layoutFromNatural = true;
    dragColumn = null;
    // Renderers are usually set after the rows model, so measure again
    // when the table is shown.
    columnWidthsPending = !isDisplayable();
  }

  /**
   * {@inheritDoc}
   * <p>
   * The first time the table is shown after its columns were created, the
   * column width policy runs again, now that the renderers are set.
   */
  @Override
  public void addNotify() {
    super.addNotify();
    if (columnWidthsPending)
      runColumnWidthPolicy();
  }

  /**
   * {@inheritDoc}
   * <p>
   * When {@link #getVisibleRowCount()} is greater than zero, the size is
   * the table's preferred width, every column, by that many rows of
   * {@link #getRowHeight()}; any size given to
   * {@link #setPreferredScrollableViewportSize(Dimension)} is not used.
   * Otherwise JTable's behavior.
   */
  @Override
  public Dimension getPreferredScrollableViewportSize() {
    if (visibleRowCount <= 0)
      return super.getPreferredScrollableViewportSize();
    return new Dimension(getPreferredSize().width, getRowHeight() * visibleRowCount);
  }

  /**
   * Returns the number of rows the preferred viewport size is computed for.
   *
   * @return the visible row count; 0 means JTable's behavior
   * @see #setVisibleRowCount(int)
   */
  public int getVisibleRowCount() {
    return visibleRowCount;
  }

  /**
   * Sets the number of rows the scroll pane asks room for, much like
   * {@link javax.swing.JList#setVisibleRowCount(int)}. With a count greater
   * than zero, the preferred viewport size is every column's preferred
   * width by that many rows, so a packed window shows all columns and
   * those rows. With 0, the default, the preferred viewport size is
   * JTable's, as set by
   * {@link #setPreferredScrollableViewportSize(Dimension)}.
   *
   * @param visibleRowCount rows to show; 0 for JTable's behavior
   */
  public void setVisibleRowCount(int visibleRowCount) {
    final int oldValue = this.visibleRowCount;
    this.visibleRowCount = Math.max(0, visibleRowCount);
    firePropertyChange("visibleRowCount", oldValue, this.visibleRowCount);
    revalidate();
  }

  /**
   * Constructs a data grid with the data source set to the given RowsModel.
   *
   * @param rowsModel RowSet from which values have to be retrieved.
   */
  public SsTable(RowsModel rowsModel) {
    this();
    this.rowsModel = rowsModel;
    this.rowSet = rowsModel.getRowSet();
    bind();
  }

  /**
   * {@inheritDoc}
   * <p>
   * A cell may stop being editable while it is being edited, for example
   * {@link SsCellEditing#isCellEditable(int, int) } gives a different answer
   * than when the edit started. In that case the edit is discarded, the
   * editor is removed, and {@link #cellNoLongerEditable(int, int) } tells
   * the user.
   * <p>
   * If setting the value throws an exception, the editor is removed before
   * the exception continues; the editor is not left open on a value that can
   * not be set.
   */
  @Override
  public void editingStopped(ChangeEvent e) {
    if (getCellEditor() != null && !isCellEditable(editingRow, editingColumn)) {
      final int row = editingRow;
      final int column = editingColumn;
      removeEditor();
      cellNoLongerEditable(row, column);
      return;
    }
    try {
      super.editingStopped(e);
    } catch (RuntimeException ex) {
      removeEditor();
      throw ex;
    }
  }

  /**
   * Invoked when an edit is discarded because the cell stopped being
   * editable while it was being edited. This logs it and shows a message.
   *
   * @param row the row, in the view, of the cell
   * @param column the column, in the view, of the cell
   */
  protected void cellNoLongerEditable(int row, int column) {
    logger.log(Level.WARNING, () -> sf("Cell %d,%d is no longer editable; edit discarded.",
                                       row, column));
    JOptionPane.showMessageDialog(dialogParent,
                                  "The cell is no longer editable.\nThe change was discarded.");
  }

  /**
   * Cast model for use.
   * @return the model
   */
  @Override
  public SsTableModel getModel() {
    return (SsTableModel) super.getModel();
  }

  /**
   * Do not use; can not change the model.
   * @param dataModel not used
   * @throws IllegalStateException if would change SsTableModel
   */
  @Override
  public void setModel(TableModel dataModel) {
    if (Beans.isDesignTime()) {
      // if (getModel() == null)
      super.setModel(dataModel instanceof SsTableModel ssTableModel
                     ? ssTableModel : new SsTableModel());
      return;
    }

    if (!(dataModel instanceof SsTableModel))
      throw new IllegalArgumentException("Must be an SsTableModel");

    if (getModel() == null) {
      super.setModel(dataModel);
    } else {
      throw new IllegalStateException("Can not change SsTableModel");
    }

    // Alternate implementation (untested) that allows changing
    // an existing SsTable model.
    // must also propogate messageWindow
    // super.setModel(dataModel);
  }

  private class Sorter extends TableRowSorter<SsTableModel> {
    public Sorter(SsTableModel model) {
      super(model);
    }

    /** Cycle: {@literal ASC --> DESC --> UNSORTED --> ASC} ... */
    @Override
    public void toggleSortOrder(int column) {
      List<SortKey> keys = new ArrayList<>(getSortKeys());
      // The primary sorting key may get some special handling
      if (!keys.isEmpty() && keys.get(0).getColumn() == column) {
        if (keys.get(0).getSortOrder() == SortOrder.DESCENDING) {
          // cycle from descending no sort on primary key
          if (REMOVE_KEYS_IF_PRIMARY_UNSORTED) {
            // Like removing all keys.
            // Next toggle restores sorts.
            keys.set(0, new SortKey(column, SortOrder.UNSORTED));
          } else {
            // Remove the primary key, any remaining keys will sort.
            // Like backing out key by key.
            keys.remove(0);
          }
          setSortKeys(keys);
          return;
        }
      }
      super.toggleSortOrder(column);
    }
  }

  /** Note: toggling insertion on/off/on/off does not create new sorter. */
  // TODO: both setInsertion/setSorting toggle; is that the right thing?
  private void checkCreateAddSorter(boolean clearFirst) {
    logger.log(
        DEBUG,
        () -> sf("clear: %b, sorting %b, insert %b", clearFirst, getSorting(), getInsertion()));
    if (clearFirst || !getSorting()) {
      RowSorter<?> rowSorter = getRowSorter();

      if (rowSorter != null) // clear column sorted indicators
        rowSorter.setSortKeys(null);
      setRowSorter(null);
      savedRowSorterKeys = null;
      savedRowFilter = null;
    }
    if (!getSorting())
      return;

    // sorting's enabled, save or restore state as needed

    if (getInsertion()) { // save rowSorter state: keys, filter
      RowSorter<?> rowSorter = getRowSorter();
      if (rowSorter == null) {
        savedRowSorterKeys = null; // to be sure
        savedRowFilter = null;
        return;
      }
      // make sure the types are OK
      if (!(rowSorter instanceof Sorter) || !(rowSorter.getModel() instanceof SsTableModel)) {
        logger.log(Level.ERROR, () -> "Wrong sorter type: " + rowSorter);
        return;
      }
      // cast to correct types
      Sorter sorter = (Sorter) rowSorter;
      @SuppressWarnings("unchecked")
      RowFilter<SsTableModel, Integer> t = (RowFilter<SsTableModel, Integer>) sorter.getRowFilter();
      // and save the state
      savedRowFilter = t;
      savedRowSorterKeys = sorter.getSortKeys();
      // and clear current
      sorter.setSortKeys(null);
      sorter.setRowFilter(null);
      setRowSorter(null);
    } else { // restore sorting/filtering
      Sorter rowSorter = new Sorter(getModel());
      setRowSorter(rowSorter);
      rowSorter.setSortKeys(savedRowSorterKeys);
      rowSorter.setRowFilter(savedRowFilter);
    }
  }

  /**
   * Initializes the data grid control. Collects metadata information about the
   * given RowSet.
   */
  // TODO: does this need to be overridable? It's called from constructor.
  protected final void bind() {
    try {
      // Execute the query
      if (callExecute) {
        rowSet.execute();
      }

      // Specify the SsRowSet to the table model.
      getModel().setRowsModel(rowsModel);

    } catch (final SQLException se) {
      logger.log(Level.ERROR, "SQL Exception.", se);
    }

    // This is needed if the number of columns in the new SsRowSet
    // does not match with the old columns.
    createDefaultColumnModel();

    // Hide columns as needed
    hideColumns();
  } // end protected void bind() {

  /**
   * Returns the callExecute property. If set to true causes the navigator to skip
   * the execute function call on the specified RowSet. (See FAQ for further
   * details).
   *
   * @return true if execute function call has to be skipped else false
   */
  public boolean getCallExecute() {
    return callExecute;
  }

  /**
   * Return the enumeration of
   * {@linkplain #getColumnModel()}.{@linkplain TableColumnModel#getColumns()}
   * as a List.
   * @return the List
   */
  public List<TableColumn> getColumnsList() {
    return Collections.list(getColumnModel().getColumns());
  }

  /**
   * Returns the column width used by {@link ColumnWidthPolicy#FIXED}.
   *
   * @return width of each column with {@code FIXED}
   */
  public int getColumnWidth() {
    return columnWidth;
  }

  /**
   * Returns scroll pane with the JTable embedded in it.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @return scroll pane with embedded JTable
   */
  public JScrollPane getComponent() {
    return scrollPane;
  }

  /**
   * Returns the default value being used for the specified column. Returns null
   * if a default is not in use.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNumber the column number for which default value is to be
   *                      returned.
   *
   * @return returns an object containing the default value for the requested
   *         column.
   */
  public Object getDefaultValue(int columnNumber) {
    return getModel().getDefaultValue(columnNumber);
  }

  /**
   * Returns the default value being used for the specified column. Returns null
   * if a default is not in use.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnName the column name for which default value is to be returned.
   *
   * @return returns an object containing the default value for the requested
   *         column.
   *
   * @throws SQLException is the specified column name is not present in the
   *                      RowSet
   */
  public Object getDefaultValue(String columnName) throws SQLException {
    //final int columnNumber = rowSet.getColumnIndex(columnName);
    final int columnNumber = RowSetOps.getColumnIndex(rowSet, columnName);
    return getModel().getDefaultValue(columnNumber - 1);
  }

  /**
   * Returns the allowInsertion property of the table. If set to true an
   * additional row for inserting new rows will be displayed
   *
   * @return true if new rows can be added else false.
   */
  public boolean getInsertion() {
    return insertion;
  }

  /**
   * Returns number of selected columns.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @return number of selected columns
   */
  @Override
  public int getSelectedColumnCount() {
    final int[] selectedColumns = getSelectedColumns();
    if (selectedColumns == null) {
      return 0;
    }

    return selectedColumns.length;
  }

  /**
   * Returns the list of selected, visible columns. This function gets the list of selected
   * columns from parent class and removes any columns which are present in hidden
   * columns.
   * <p>
   * This was needed because when doing a copy/paste operation, hidden columns were included
   * with the initial selection.
   *
   * @return array of selected columns
   */
  @Override
  public int[] getSelectedColumns() {
    // If there are no hidden columns then return the same list
    if (hiddenColumnsList.isEmpty()) {
      return super.getSelectedColumns();
    }

    return IntStream.of(super.getSelectedColumns())
        .filter((selCol) -> !hiddenColumnsList.contains(convertColumnIndexToModel(selCol)))
        .toArray();
  }

  /**
   * Returns the RowSet being used to get the values.
   *
   * @return returns the RowSet being used.
   */
  public final RowSet getRowSet() {
    return rowsModel.getRowSet();
  }

  /**
   * Returns the RowSet being used to get the values.
   *
   * @return returns the RowSet being used.
   */
  public final RowsModel getRowsModel() {
    return rowsModel;
  }

  /**
   * Get whether or not sorting is enable.
   *
   * @return true if sorting enabled
   */
  public boolean getSorting() {
    return sorting;
  }

  /**
   * Hides the columns specified in the hidden columns list.
   */
  protected void hideColumns() {
    // Set width of hidden columns to 0
    // TODO: maybe remove the column instead, with ability to restore.

    for (TableColumn col : getColumnsList()) {
      if (hiddenColumnsList.contains(col.getModelIndex())) {
        // Set hidden column width to 0
        col.setMinWidth(0);
        col.setMaxWidth(0);
        col.setPreferredWidth(0);
      } else {
        // Restore the column to some visibility
        if (col.getMinWidth() == 0 && col.getMaxWidth() <= 15) {
          // If the column used to be hidden, then restore it to defaults
          // TODO: not sure where the 15 comes from, but ...
          col.setMaxWidth(Integer.MAX_VALUE);
          col.setPreferredWidth(columnWidth);
          col.setMinWidth(15);
        }
      }
    }
    runColumnWidthPolicy();
  }

  /**
   * Initialization code.
   */
  protected final void init() {
    // Force JTable to surrender to the editor when keystrokes cause the editor to
    // be activated
    setSurrendersFocusOnKeystroke(true);
    setDefaultEditor(Number.class, new DefaultEditor());
    setDefaultEditor(String.class, new DefaultEditor());
    setDefaultEditor(Object.class, new DefaultEditor());
    // Text cells go through SsHtml; JTable's own renderer would put
    // database text that is HTML into a label as it is.
    setDefaultRenderer(Object.class, new TextRenderer());

    // Handle Control-X for selected rows deletion
    KeyStroke ks = KeyStroke.getKeyStroke("control released X");
    String key = "GridDeleteSelectedRows";
    getInputMap(WHEN_FOCUSED).put(ks, key);
    getActionMap().put(key, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        if (!allowDeletion)
          return;
        final int numRows = getSelectedRowCount();
        if (numRows == 0) {
          return;
        }
        final int[] rows = getSelectedRows();
        // Confirm the deletion
        final int returnValue = JOptionPane.showConfirmDialog(getDialogParent(), sf(
            "You are about to delete %d rows.\nAre you sure you want to delete the rows?",
            rows.length));
        if (returnValue != JOptionPane.YES_OPTION) {
          return;
        }
        // Convert visual row numbers to model row numbers
        for (int i = 0; i < rows.length; ++i) {
          rows[i] = convertRowIndexToModel(rows[i]);
        }
        Arrays.sort(rows);
        // Delete in reverse order so row numbers don't change while deleting
        for (int i = rows.length - 1; i >= 0; i--) {
          getModel().deleteRow(rows[i]);
        }
      }
    });

    // Create an instance of key adapter add provide the preset grid to the adapter.
    // This is for copy and paste support
    final SsTableKeyAdapter keyAdapter = new SsTableKeyAdapter(this);
    keyAdapter.setAllowInsertion(true);

    // Specify the message window to which the table model has to pop up
    // error messages.
    getModel().setDialogParent(dialogParent);

    // Columns stretch to fill a viewport wider than the table; in a narrower
    // viewport they keep their widths and the horizontal scroll bar shows.
    // See getScrollableTracksViewportWidth().
    setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);

    // The table's background, not the viewport's, below the last row.
    setFillsViewportHeight(true);

    // Add the JTable to a scroll bar
    scrollPane = new JScrollPane(this, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                                 ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);

  } // end protected void init()

  /**
   * @return the allowDeletion flag
   */
  public boolean isAllowDeletion() {
    return allowDeletion;
  }

  /**
   * @param allowDeletion boolean indicating if deletions are allowed
   */
  public void setAllowDeletion(boolean allowDeletion) {
    this.allowDeletion = allowDeletion;
  }

  /**
   * Sets the callExecute property. If set to true causes the navigator to skip
   * the execute function call on the specified RowSet. (See FAQ for further
   * details)
   *
   * @param callExecute true if execute function call has to be skipped else
   *                     false
   */
  public void setCallExecute(boolean callExecute) {
    final boolean oldValue = this.callExecute;
    this.callExecute = callExecute;
    firePropertyChange("callExecute", oldValue, this.callExecute);
  }

  /**
   * Sets a check box renderer for the specified column.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column - column number for which check box rendering is needed.
   */
  public void setCheckBoxRenderer(int column) {
    final TableColumnModel tmpColumnModel = getColumnModel();
    final TableColumn tmpTableColumn = tmpColumnModel.getColumn(column);
    tmpTableColumn.setCellRenderer(new CheckBoxRenderer());
    tmpTableColumn.setCellEditor(new CheckBoxEditor());
  }

  /**
   * Sets a check box renderer for the specified column.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param _column - name of the column for which check box rendering is needed.
   * @throws SQLException	SQLException
   */
  public void setCheckBoxRenderer(String _column) throws SQLException {
    //final int column = rowSet.getColumnIndex(_column) - 1;
    final int column = RowSetOps.getColumnIndex(rowSet, _column) - 1;
    setCheckBoxRenderer(column);
  }

  /**
   * Sets the column width used by {@link ColumnWidthPolicy#FIXED}; the
   * default policy, {@link ColumnWidthPolicy#fitContent()}, doesn't use it.
   *
   * @param columnWidth width of each column with {@code FIXED}
   */
  public void setColumnWidth(int columnWidth) {
    final int oldValue = this.columnWidth;
    this.columnWidth = columnWidth;
    firePropertyChange("columnWidth", oldValue, this.columnWidth);
  }

  /**
   * Sets a combo box renderer for the specified column. This is use full to limit
   * the values that go with a column or if an underlying code is do be displayed
   * in a more meaningfull manner.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column           column number for which combo renderer is to be
   *                          provided.
   * @param displayItems     the actual Objects to be displayed in the combo box.
   * @param underlyingValues the values that have to be written to the database
   *                          when an item in the combo box is selected.
   */
  public void setComboRenderer(int column, Object[] displayItems, Object[] underlyingValues) {
    setComboRenderer(column, displayItems, underlyingValues, 250);
  }

  /**
   * Sets a combo box renderer for the specified column. This is use full to limit
   * the values that go with a column or if an underlying code is do be displayed
   * in a more meaningful manner.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column           column number for which combo renderer is to be
   *                          provided.
   * @param displayItems     the actual Objects to be displayed in the combo box.
   * @param underlyingValues the values that have to be written to the database
   *                          when an item in the combo box is selected.
   * @param columnWidth		minimium width for table column
   */
  public void setComboRenderer(int column, Object[] displayItems, Object[] underlyingValues,
                               int columnWidth) {
    setRowHeight(20);
    final TableColumnModel tmpColumnModel = getColumnModel();
    final TableColumn tmpTableColumn = tmpColumnModel.getColumn(column);
    tmpTableColumn.setCellRenderer(new ComboRenderer(displayItems, underlyingValues));
    tmpTableColumn.setCellEditor(new ComboEditor(displayItems, underlyingValues));
    tmpTableColumn.setMinWidth(columnWidth);
  }

  /**
   * Sets a combo box renderer for the specified column. This is use full to limit
   * the values that go with a column or if an underlying code is do be displayed
   * in a more meaningfull manner.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column           column name for which combo renderer is to be
   *                          provided.
   * @param displayItems     the actual Objects to be displayed in the combo box.
   * @param underlyingValues the values that have to be written to the database
   *                          when an item in the combo box is selected.
   * @throws SQLException	SQLException
   */
  public void setComboRenderer(String column, Object[] displayItems, Object[] underlyingValues)
      throws SQLException {
    setComboRenderer(column, displayItems, underlyingValues, 250);
  }

  /**
   * Sets a combo box renderer for the specified column. This is use full to limit
   * the values that go with a column or if an underlying code is do be displayed
   * in a more meaningfull manner.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param _column           column name for which combo renderer is to be
   *                          provided.
   * @param displayItems     the actual Objects to be displayed in the combo box.
   * @param underlyingValues the values that have to be written to the database
   *                          when an item in the combo box is selected.
   * @param columnWidth      required minimum width for this column
   * @throws SQLException	SQLException
   */
  public void setComboRenderer(String _column, Object[] displayItems, Object[] underlyingValues,
                               int columnWidth) throws SQLException {
    //final int column = rowSet.getColumnIndex(_column) - 1;
    final int column = RowSetOps.getColumnIndex(rowSet, _column) - 1;
    setComboRenderer(column, displayItems, underlyingValues, columnWidth);
  }

  /**
   * Sets a date renderer for the specified column. The date will be displayed in
   * mm/dd/yyyy format. If a date renderer is not requested then the date will be
   * displayed in a standard format(yyyy-mm-dd).
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column column number for which a date renderer is needed.
   */
  public void setDateRenderer(int column) {
    final TableColumnModel tmpColumnModel = getColumnModel();
    final TableColumn tmpTableColumn = tmpColumnModel.getColumn(column);
    tmpTableColumn.setCellRenderer(new DateRenderer(column));
    tmpTableColumn.setCellEditor(new DateEditor(column));
  }

  /**
   * Sets a date renderer for the specified column. The date will be displayed in
   * mm/dd/yyyy format. If a date renderer is not requested then the date will be
   * displayed in a standard format(yyyy-mm-dd).
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param column column name for which a date renderer is needed.
   * @throws SQLException	SQLException
   */
  public void setDateRenderer(String column) throws SQLException {
    setDateRenderer(RowSetOps.getColumnIndex(rowSet, column) - 1);
  }

  /**
   * Sets the default values for different columns. When a new row is added these
   * default values will be added to the columns. Make sure that the object
   * specified for each column is of the same type as that of the column in the
   * database. Use the getColumnClass function in JTable to determine the exact
   * data type.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNumbers array containing the column numbers for which the
   *                       defaults apply.
   * @param values        the values for the column numbers specified in
                      columnNumbers.
   */
  // TODO: Use List not Array
  public void setDefaultValues(int[] columnNumbers, Object[] values) {
    getModel().setDefaultValues(columnNumbers, values);
  }

  /**
   * Sets the default values for different columns. When a new row is added these
   * default values will be added to the columns. Please make sure that the object
   * specified for each column is of the same type as that of the column in the
   * database. Use the getColumnClass function in JTable to determine the exact
   * data type.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNames array containing the column names for which the defaults apply.
   * @param values      the values for the column names specified in columnNames.
   *
   * @throws SQLException if the specified column name is not present in the RowSet
   */
  // TODO: Use List not Array
  public void setDefaultValues(String[] columnNames, Object[] values) throws SQLException {
    int[] columnNumbers = null;

    if (columnNames != null) {
      columnNumbers = new int[columnNames.length];

      for (int i = 0; i < columnNames.length; i++) {
        //columnNumbers[i] = rowSet.getColumnIndex(columnNames[i]) - 1;
        columnNumbers[i] = RowSetOps.getColumnIndex(rowSet, columnNames[i]) - 1;
      }
    }

    getModel().setDefaultValues(columnNumbers, values);
  }

  /**
   * Sets the header for the JTable. This function has to be called before setting
   * the RowSet for SsTable.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param headers array of string objects representing the header of each
   *                 column.
   */
  // TODO: Use List not Array
  public void setHeaders(String[] headers) {
    getModel().setHeaders(headers);
  }

  /**
   * Sets the column numbers that should be hidden. The SsTable sets the column
   * width of these columns to 0. The columns are set to zero width rather than
   * removing the column from the table. Thus preserving the column numbering. If a
   * column is removed then the column numbers for columns after the removed
   * column will change. Make sure that you specify the hidden column numbers in
   * the uneditable column list.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNumbers array specifying the column numbers which should be
   *                       hidden
   */
  public void setHiddenColumns(List<Integer> columnNumbers) {
    Objects.requireNonNull(columnNumbers);

    hiddenColumnsList = new ArrayList<>(columnNumbers);
    hideColumns();
  }

  /**
   * Sets the columns, by name, that should be hidden. The SsTable sets the column
   * width of these columns to 0. The columns are set to zero width rather than
   * removing the column from the table. Thus preserving the column numbering. If a
   * column is removed then the column numbers for columns after the removed
   * column will change. Make sure that you specify the hidden column numbers in
   * the uneditable column list.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNames array specifying the column names which should be hidden
   * @throws SQLException	SQLException
   */
  public void setHiddenColumnsByName(List<String> columnNames) throws SQLException {
    Objects.requireNonNull(columnNames);
    List<Integer> hiddenCols = new ArrayList<>(columnNames.size());
    for (String colName : columnNames) {
      hiddenCols.add(RowSetOps.getColumnIndex(rowSet, colName) - 1);
    }
    setHiddenColumns(hiddenCols);
  }

  /**
   * Retrieve the hidden columns.
   * @return an unmodifiable list of the columns
   */
  public List<Integer> getHiddenColumns() {
    return Collections.unmodifiableList(hiddenColumnsList);
    // TODO: if need int[] getHiddenColumns
    //		int[] array = new int[list.size()];
    //		array = list.toArray(array);
  }

  /**
   * Sets the allowInsertion property of the table. If set to true an additional
   * row for inserting new rows will be displayed
   *
   * @param insertion true if new rows can be added else false.
   */
  public void setInsertion(boolean insertion) {
    final boolean oldValue = this.insertion;
    this.insertion = insertion;
    if (this.insertion) // remove sorter before events for adding row
      checkCreateAddSorter(false);
    getModel().setInsertion(insertion);
    if (!this.insertion) // add sorter after events for removing rows
      checkCreateAddSorter(false);
    firePropertyChange("insertion", oldValue, this.insertion);
  }

  /**
   * A dialog, like when there's an error, uses this component as its parent.
   *
   * @return component component to parent dialogs.
   */
  public Component getDialogParent() {
    return dialogParent;
  }

  /**
   * A dialog, e.g. error, uses this component as its parent.
   * The dialogParent is forwarded to the current SsTableModel.
   *
   * @param component component to parent dialogs, if null use this SsTable.
   */
  public void setDialogParent(Component component) {
    final Component oldValue = this.dialogParent;
    this.dialogParent = component != null ? component : this;
    firePropertyChange("messageWindow", oldValue, this.dialogParent);
    getModel().setDialogParent(this.dialogParent);
  }

  /**
   * @return the component that should be used when displaying error messages
   * @deprecated use getDialogParent
   */
  @Deprecated
  public Component getMessageWindow() {
    return getDialogParent();
  }
  
  /**
   * @param messageWindow
   * @deprecated use setDialogParent
   */
  @Deprecated
  public void setMessageWindow(Component messageWindow) {
    setDialogParent(messageWindow);
  }

  /**
   * Sets the column number which is the primary column for the table. This is
   * required if new rows have to be added to the JTable. For this to properly
   * work the SSDataValue object should also be provided SSDataValue is used to
   * get the value for the primary column.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNumber the column which is the primary column.
   */
  public void setPrimaryColumn(int columnNumber) {
    getModel().setPrimaryColumn(columnNumber);
  }

  /**
   * Sets the column number which is the primary column for the table. This is
   * required if new rows have to be added to the JTable. For this to properly
   * work the SSDataValue object should also be provided SSDataValue is used to
   * get the value for the primary column.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnName the column which is the primary column.
   * @throws SQLException	SQLException
   */
  public void setPrimaryColumn(String columnName) throws SQLException {
    //final int columnNumber = rowSet.getColumnIndex(columnName) - 1;
    final int columnNumber = RowSetOps.getColumnIndex(rowSet, columnName) - 1;

    getModel().setPrimaryColumn(columnNumber);
  }

  /**
   * Sets the new RowSet for the combo box.
   *
   * @param rowSet RowSet to which the combo has to update values.
   * @deprecated use RowsModel.setRowSet
   */
  // TODO: handle RowsModel.setRowSet()
  @Deprecated
  public void setRowSet(RowSet rowSet) {
    this.rowsModel = RowsModel.create(rowSet);
    this.rowSet = rowSet;
    bind();
  }

  /**
   * Sets the new RowSet for the combo box.
   *
   * @param rowsModel RowsModel to which the combo has to update values.
   */
  // TODO: handle RowsModel.setRowSet()
  public void setRowsModel(RowsModel rowsModel) {
    this.rowsModel = rowsModel;
    this.rowSet = rowsModel.getRowSet();
    bind();
  }

  /**
   * Enable/disable sorting by column gesture;
   * when true, always create new sorter.
   * Note that if insertRow, then the sorter is not applied.
   * A change runs the column width policy again, see
   * {@link #adjustColumnWidths()}; FitContent leaves room in the headers
   * for the sort arrow while sorting is enabled.
   * @param sorting
   */
  // TODO: support a getCreatedSorter to
  //		 allow getting the sorter while insert row.
  //		 Not absolutely required, since can get the
  //		 sorter directly from the JTable; just turn off insert row.
  public void setSorting(boolean sorting) {
    boolean oldValue = this.sorting;
    this.sorting = sorting;
    checkCreateAddSorter(true);
    if (oldValue != sorting)
      adjustColumnWidths(); // FitContent leaves room for the sort arrow

    firePropertyChange("sorting", oldValue, this.sorting);
  }

  /**
   * If the user has to decide on which cell has to be editable and which is not
   * then SsCellEditing interface has to be implemented and set it for the
   * SsTableModel.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param cellEditing implementation of SsCellEditable interface.
   */
  public void setSsCellEditing(SsCellEditing cellEditing) {
    getModel().setSsCellEditing(cellEditing);
  }

  /**
   * Sets the SsDataValue interface implemention. This interface specifies
   * function to retrieve primary column values for a new row to be added.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param dataValue implementation of SsDataValue
   */
  public void setSsDataValue(SsDataValue dataValue) {
    getModel().setSsDataValue(dataValue);
  }

  /**
   * Sets the uneditable columns. The columns specified as uneditable will not be
   * available for user to edit. This overrides the isCellEditable function in
   * SsCellEditing.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNumbers array specifying the column numbers which should be
   *                       uneditable.
   */
  // TODO: Use List not Array
  public void setUneditableColumns(int[] columnNumbers) {
    getModel().setUneditableColumns(columnNumbers);
  }

  /**
   * Sets the uneditable columns. The columns specified as uneditable will not be
   * available for user to edit. This overrides the isCellEditable function in
   * SsCellEditing.
   * <p>
   * Currently not a bean property since there is no associated variable.
   *
   * @param columnNames array specifying the column names which should be
   *                     uneditable.
   * @throws SQLException	SQLException
   */
  // TODO: Use List not Array
  public void setUneditableColumns(String[] columnNames) throws SQLException {
    int[] columnNumbers = null;
    if (columnNames != null) {
      columnNumbers = new int[columnNames.length];

      for (int i = 0; i < columnNames.length; i++) {
        //columnNumbers[i] = rowSet.getColumnIndex(columnNames[i]) - 1;
        columnNumbers[i] = RowSetOps.getColumnIndex(rowSet, columnNames[i]) - 1;
      }
    }

    getModel().setUneditableColumns(columnNumbers);
  }

} // end public class SsTable extends JTable {
//  vi: ts=4 sw=4
// vi: sw=2 ts=8
