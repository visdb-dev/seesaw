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
package dev.visdb.seesaw.demo;

import java.awt.BorderLayout;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.function.Supplier;

import javax.sql.RowSet;
import javax.swing.JFrame;

import com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer;

import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.JStuff;

import static java.time.LocalDate.now;

/**
 * This example demonstrates the use of an DataGrid to display a tabular view
 * of the supplier_part_data table.
 * <p>
 * It adds a ComboRenderer with a lookup to the supplier_data table for the supplier name,
 * and adds a DateRenderer for the ship date column.
 */
@SuppressWarnings("serial")
public class Example7 extends JFrame {
  /**
   * Log4j2 Logger
   */
  private static final Logger logger = JStuff.getLogger();

  /**
   * data grid
   */
  SsTable dataGrid = null;
  RowsModel rowsModel;

  /**
   * database component declarations
   */
  Connection connection = null;

  /**
   * Constructor for Example7
   * <p>
   * @param _dbConn - database connection
   */
  @SuppressWarnings("LeakingThisInConstructor")
  public Example7(Connection _dbConn) {
    // Set screen title
    super("SeeSaw Example7");
    DemoUtil.initExampleFrame(this, null);

    // Set connection
    connection = _dbConn;

    // Initialize screen & datagrid
    init();
  }

  /**
   * Initialize the screen & datagrid
   */
  private void init() {
    // Interact with database in try/catch block
    try {
      // Initialize database connection and components
      RowSet rowset = DemoUtil.getNewRowSet(connection);
      rowset.setCommand("SELECT supplier_part_id, supplier_id, part_id, quantity, ordered,"
                        + " ship_date, ship_time FROM supplier_part_data"
                        + " ORDER BY supplier_id, part_id;");
      rowset.execute();
      rowsModel = RowsModel.create(rowset, null);

      // Setup the data grid - set the header before setting the RowSet
      dataGrid = new SsTable();
      dataGrid.setHeaders(
          new String[] {"<html>Supplier<br>Part ID", "<html>Supplier<br>Name",
                        "<html>Part<br>Name", "QTY", "<html>Order<br>Date",
                        "<html>Ship<br>Date", "<html>Ship<br>Time"});
      dataGrid.setRowsModel(rowsModel);
      dataGrid.setDialogParent(this);

      if (Boolean.FALSE) dataGrid.setOutOfOrderIconSet(MultiSortHeaderRenderer.HOLLOW);

      // No insert row at first; a button shows it
      dataGrid.setInsertion(false);

      // Make the supplier-part ID uneditable
      dataGrid.setUneditableColumns(new String[] {"supplier_part_id"});

      // Set a date renderer for ordered, ship_date, ship_time
      dataGrid.setDateRenderer("ordered");
      dataGrid.setDateRenderer("ship_date");
      dataGrid.setDateRenderer("ship_time");

      // Build combo renderers for supplier and part
      // Added statement "scroll insensitivity" for example to be compatible with H2 database default settings.
      try (Statement stmt = connection.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                                                       ResultSet.CONCUR_UPDATABLE)) {
        String[] displayItems;
        Integer[] underlyingNumbers;

        try (ResultSet rs = stmt.executeQuery(
                 "SELECT supplier_name, supplier_id FROM supplier_data ORDER BY supplier_name;")) {
          rs.last();
          displayItems = new String[rs.getRow()];
          underlyingNumbers = new Integer[rs.getRow()];
          rs.beforeFirst();

          for (int i = 0; i < displayItems.length; i++) {
            rs.next();
            displayItems[i] = rs.getString("supplier_name");
            underlyingNumbers[i] = rs.getInt("supplier_id");
          }

          dataGrid.setComboRenderer("supplier_id", displayItems, underlyingNumbers,
                                    MainClass.gridColumnWidth);
        }

        try (ResultSet rs
             = stmt.executeQuery("SELECT part_name, part_id FROM part_data ORDER BY part_name;")) {
          rs.last();
          displayItems = new String[rs.getRow()];
          underlyingNumbers = new Integer[rs.getRow()];
          rs.beforeFirst();

          for (int i = 0; i < displayItems.length; i++) {
            rs.next();
            displayItems[i] = rs.getString("part_name");
            underlyingNumbers[i] = rs.getInt("part_id");
          }

          dataGrid.setComboRenderer("part_id", displayItems, underlyingNumbers,
                                    MainClass.gridColumnWidth);
        }
      }

      // The supplier and part names are combo box columns, which keep their
      // width by default; give them the extra width of a wider window.
      dataGrid.setColumnWeight("supplier_id", 1); // Supplier Name
      dataGrid.setColumnWeight("part_id", 1);     // Part Name

      // Setup the container and add the datagrid
      getContentPane().setLayout(new BorderLayout());
      getContentPane().add(dataGrid.getComponent(), BorderLayout.CENTER);

      // Insert row, sorting and delete buttons. Defaults for the date/time
      // columns; ship_time and ordered are NOT NULL.
      DataGridExampleSupport.setup(logger, getContentPane(), rowset, dataGrid, 0,
                                   () -> getNewPrimaryKey(),
                                   new String[] {"ordered", "ship_date", "ship_time"},
                                   new Object[] {
                                     (Supplier<Object>) () -> now(),
                                     (Supplier<Object>) () -> LocalDate.now(),
                                     (Supplier<Object>) () -> LocalTime.from(now())});

    } catch (final SQLException se) {
      logger.log(Level.ERROR, "SQL Exception.", se);
    }

    // Size the screen from the grid, position it and make the JFrame visible.
    DemoUtil.packGrid(this, dataGrid, MainClass.gridExtraRows);
    setVisible(true);
  }

  private LocalDateTime now() {
    return LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
  }

  private Object getNewPrimaryKey() {
    try (final ResultSet rs = connection.createStatement()
               .executeQuery("SELECT nextval('supplier_part_data_seq') as nextVal;")) {
      rs.next();
      return rs.getInt("nextVal");
    } catch (final SQLException se) {
      logger.log(Level.ERROR, "SQL Exception occured initializing new record.", se);
    }
    return null;
  }
}
// vi: sw=2 ts=8
