/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

package dev.visdb.seesaw.table;

import java.awt.EventQueue;
import java.sql.SQLException;
import javax.sql.RowSet;
import javax.swing.table.TableCellEditor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import dev.visdb.seesaw.SsComboBox1;
import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The combo box cell editor is an SsComboBox1 with a blank item when the
 * column allows null.
 */
public class SsTableComboEditorTest {

  @BeforeAll
  public static void setUpClass() throws ClassNotFoundException, SQLException {
    Util.seesawInit();
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  private static final Object[] NAMES = {"Smith", "Jones", "Blake"};
  private static final Object[] IDS = {1, 2, 3};

  // Columns: 0 tbl_pk, 1 nullable_id, 2 required_id
  private static SsTable ssTable() throws SQLException, ClassNotFoundException {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            nullable_id INTEGER,
            required_id INTEGER NOT NULL
        );
        INSERT INTO tbl VALUES (1, 2, 2);
        INSERT INTO tbl VALUES (2, NULL, 3);
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    SsTable table = new SsTable(RowsModel.create(rs));
    table.setInsertion(false);
    return table;
  }

  private interface Body {
    void run(SsTable table) throws Exception;
  }

  private static void withSsTable(Body body) throws Exception {
    SsTable[] table = new SsTable[1];
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        table[0] = ssTable();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    EventQueue.invokeAndWait(() -> {
      try {
        if (ex[0] == null)
          body.run(table[0]);
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
  }

  @SuppressWarnings("unchecked")
  private static SsComboBox1<Object, Object> startEdit(SsTable table, int row, int column) {
    assertThat(table.editCellAt(row, column)).isTrue();
    return (SsComboBox1<Object, Object>) table.getEditorComponent();
  }

  /** Choosing an item ends the edit, as with a JComboBox editor. */
  private static void finishEdit(SsTable table) {
    if (table.isEditing())
      assertThat(table.getCellEditor().stopCellEditing()).isTrue();
  }

  @Test
  void testNullableColumnHasBlankItem() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      SsComboBox1<Object, Object> combo = startEdit(table, 0, 1);
      assertThat(combo.getAllowNull()).isTrue();
      assertThat(combo.getItemCount()).isEqualTo(4);
      assertThat(combo.getChosenKey()).isEqualTo(2);
      assertThat(combo.getChosenDisplayValue()).isEqualTo("Jones");
      // Choose the blank item: the cell becomes null.
      combo.setSelectedItem(combo.getNullItem());
      finishEdit(table);
      assertThat(table.getModel().getValueAt(0, 1)).isNull();
    });
  }

  @Test
  void testNullValueSelectsBlankItem() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      SsComboBox1<Object, Object> combo = startEdit(table, 1, 1);
      assertThat(combo.getSelectedItem()).isSameAs(combo.getNullItem());
      combo.setChosenKey(3);
      finishEdit(table);
      assertThat(table.getModel().getValueAt(1, 1)).isEqualTo(3);
    });
  }

  @Test
  void testNotNullColumnHasNoBlankItem() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(2, NAMES, IDS);
      SsComboBox1<Object, Object> combo = startEdit(table, 0, 2);
      assertThat(combo.getAllowNull()).isFalse();
      assertThat(combo.getNullItem()).isNull();
      assertThat(combo.getItemCount()).isEqualTo(3);
      combo.setChosenKey(1);
      finishEdit(table);
      assertThat(table.getModel().getValueAt(0, 2)).isEqualTo(1);
    });
  }

  @Test
  void testIndexValues() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(2, new Object[] {"zero", "one", "two", "three"}, null);
      SsComboBox1<Object, Object> combo = startEdit(table, 1, 2);
      assertThat(combo.getChosenDisplayValue()).isEqualTo("three");
      combo.setChosenDisplayValue("one");
      finishEdit(table);
      assertThat(table.getModel().getValueAt(1, 2)).isEqualTo(1);
    });
  }

  @Test
  void testAllowNullCanBeChanged() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      TableCellEditor editor = table.getColumnModel().getColumn(1).getCellEditor();
      @SuppressWarnings("unchecked")
      SsComboBox1<Object, Object> combo =
          (SsComboBox1<Object, Object>) editor.getTableCellEditorComponent(table, 1, false, 0, 1);
      combo.setAllowNull(false);
      assertThat(combo.getItemCount()).isEqualTo(3);
    });
  }
}
