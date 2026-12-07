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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.sql.RowSet;
import javax.swing.RowSorter.SortKey;
import javax.swing.SortOrder;
import javax.swing.table.TableRowSorter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A combo box column sorts by the text it shows (issue #87).
 */
public class SsTableComboSortTest {

  @BeforeAll
  public static void setUpClass() throws ClassNotFoundException, SQLException {
    Util.seesawInit();
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  // Ids 1..5 show as Smith, Jones, Blake, Clark, Adams; 9 goes with no item.
  private static final Object[] NAMES = {"Smith", "Jones", "Blake", "Clark", "Adams"};
  private static final Object[] IDS = {1, 2, 3, 4, 5};

  // Columns: 0 tbl_pk, 1 supplier_id, 2 c_int
  private static SsTable ssTable() throws SQLException, ClassNotFoundException {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            supplier_id INTEGER,
            c_int INT
        );
        INSERT INTO tbl VALUES (1, 1, 10);
        INSERT INTO tbl VALUES (2, 2, 20);
        INSERT INTO tbl VALUES (3, 9, 30);
        INSERT INTO tbl VALUES (4, 3, 40);
        INSERT INTO tbl VALUES (5, 4, 50);
        INSERT INTO tbl VALUES (6, 5, 60);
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

  /** The primary keys, in view order. */
  private static List<Object> pksInViewOrder(SsTable table) {
    List<Object> pks = new ArrayList<>();
    for (int row = 0; row < table.getRowCount(); row++)
      pks.add(table.getModel().getValueAt(table.convertRowIndexToModel(row), 0));
    return pks;
  }

  private static void sortBy(SsTable table, int modelColumn, SortOrder order) {
    table.getRowSorter().setSortKeys(List.of(new SortKey(modelColumn, order)));
  }

  @Test
  void testComboColumnSortsByDisplayText() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      table.setSorting(true);
      sortBy(table, 1, SortOrder.ASCENDING);
      // Adams(6), Blake(4), Clark(5), Jones(2), Smith(1); 9 shows "Smith"
      // too, the renderer's first item for a value it doesn't know.
      assertThat(pksInViewOrder(table)).containsExactly(6, 4, 5, 2, 1, 3);
      sortBy(table, 1, SortOrder.DESCENDING);
      assertThat(pksInViewOrder(table)).containsExactly(1, 3, 2, 5, 4, 6);
    });
  }

  @Test
  void testIndexComboUnmappedSortsLast() throws Exception {
    withSsTable(table -> {
      // No underlying values: the value is the index of the display item.
      table.setComboRenderer(1, new Object[] {"zero", "one", "two", "three", "four", "five"},
                             null);
      table.setSorting(true);
      sortBy(table, 1, SortOrder.ASCENDING);
      // five(6) four(5) one(1) three(4) two(2); 9 is out of range, last.
      assertThat(pksInViewOrder(table)).containsExactly(6, 5, 1, 4, 2, 3);
    });
  }

  @Test
  void testComboRendererSetAfterSorting() throws Exception {
    withSsTable(table -> {
      table.setSorting(true);
      sortBy(table, 1, SortOrder.ASCENDING);
      assertThat(pksInViewOrder(table)).containsExactly(1, 2, 4, 5, 6, 3);
      table.setComboRenderer(1, NAMES, IDS);
      assertThat(pksInViewOrder(table)).containsExactly(6, 4, 5, 2, 1, 3);
    });
  }

  @Test
  void testNewSorterKeepsComboSort() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      table.setSorting(true);
      table.setSorting(true); // a new sorter
      sortBy(table, 1, SortOrder.ASCENDING);
      assertThat(pksInViewOrder(table)).containsExactly(6, 4, 5, 2, 1, 3);
      // Insert row on and off: the sorter is recreated with the saved keys.
      table.setInsertion(true);
      table.setInsertion(false);
      assertThat(pksInViewOrder(table)).containsExactly(6, 4, 5, 2, 1, 3);
    });
  }

  @Test
  void testExplicitComparatorWins() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      table.setSorting(true);
      TableRowSorter<?> sorter = (TableRowSorter<?>) table.getRowSorter();
      sorter.setComparator(1, Comparator.comparingInt(o -> (Integer) o));
      sortBy(table, 1, SortOrder.ASCENDING);
      assertThat(pksInViewOrder(table)).containsExactly(1, 2, 4, 5, 6, 3);
      sorter.setComparator(1, null);
      sorter.sort();
      assertThat(pksInViewOrder(table)).containsExactly(6, 4, 5, 2, 1, 3);
    });
  }

  @Test
  void testOtherColumnsUnchanged() throws Exception {
    withSsTable(table -> {
      table.setComboRenderer(1, NAMES, IDS);
      table.setSorting(true);
      sortBy(table, 2, SortOrder.DESCENDING);
      assertThat(pksInViewOrder(table)).containsExactly(6, 5, 4, 3, 2, 1);
    });
  }
}
