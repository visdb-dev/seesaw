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
import java.util.List;
import javax.sql.RowSet;
import javax.swing.RowSorter.SortKey;
import javax.swing.SortOrder;
import javax.swing.event.TableModelEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer;
import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;

import static com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer.DIMMED;
import static com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer.HOLLOW;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * After an edit to a sorted column, the rows are sorted again when the
 * user leaves the row (issue #90).
 */
public class SsTableResortTest {

  @BeforeAll
  public static void setUpClass() throws ClassNotFoundException, SQLException {
    Util.seesawInit();
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  // Columns: 0 tbl_pk, 1 c_int, 2 c_text
  private static SsTable ssTable() throws SQLException, ClassNotFoundException {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_int INT,
            c_text VARCHAR(20)
        );
        INSERT INTO tbl VALUES (1, 10, 'a');
        INSERT INTO tbl VALUES (2, 20, 'b');
        INSERT INTO tbl VALUES (3, 30, 'c');
        INSERT INTO tbl VALUES (4, 40, 'd');
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    SsTable table = new SsTable(RowsModel.create(rs));
    table.setInsertion(false);
    table.setSorting(true);
    table.getRowSorter().setSortKeys(List.of(new SortKey(1, SortOrder.ASCENDING)));
    return table;
  }

  private interface Step {
    void run(SsTable table) throws Exception;
  }

  /** Create the table, then run each step in its own event. */
  private static void withSsTable(Step... steps) throws Exception {
    SsTable[] table = new SsTable[1];
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        table[0] = ssTable();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    for (Step step : steps) {
      EventQueue.invokeAndWait(() -> {
        try {
          if (ex[0] == null)
            step.run(table[0]);
        } catch (Exception ex01) {
          ex[0] = ex01;
        }
      });
    }
    if (ex[0] != null)
      throw ex[0];
  }

  /** The primary keys, in view order. */
  private static List<Object> pks(SsTable table) {
    List<Object> pks = new ArrayList<>();
    for (int row = 0; row < table.getRowCount(); row++)
      pks.add(table.getModel().getValueAt(table.convertRowIndexToModel(row), 0));
    return pks;
  }

  /** Select a view row, like the user clicking it. */
  private static void select(SsTable table, int row) {
    table.changeSelection(row, 1, false, false);
  }

  @Test
  void testResortOnLeavingTheRow() throws Exception {
    withSsTable(table -> {
      assertThat(pks(table)).containsExactly(1, 2, 3, 4);
      select(table, 1); // pk 2
      table.setValueAt(35, 1, 1);
      // The edited row stays put, out of order.
      assertThat(pks(table)).containsExactly(1, 2, 3, 4);
      assertThat(table.isSortOutOfOrder()).isTrue();
      // Another column of the same row: still no sort.
      table.setValueAt("x", 1, 2);
      select(table, 1);
    }, table -> {
      assertThat(table.isSortOutOfOrder()).isTrue();
      assertThat(pks(table)).containsExactly(1, 2, 3, 4);
      select(table, 0); // leave the row: pk 1
    }, table -> {
      assertThat(table.isSortOutOfOrder()).isFalse();
      assertThat(pks(table)).containsExactly(1, 3, 2, 4);
      // The selection stays with pk 1.
      assertThat(table.getSelectedRow()).isEqualTo(0);
    });
  }

  @Test
  void testSelectionFollowsTheRow() throws Exception {
    withSsTable(table -> {
      select(table, 0); // pk 1
      table.setValueAt(45, 0, 1);
      select(table, 2); // pk 3
    }, table -> {
      assertThat(pks(table)).containsExactly(2, 3, 4, 1);
      assertThat(table.getModel().getValueAt(
          table.convertRowIndexToModel(table.getSelectedRow()), 0)).isEqualTo(3);
    });
  }

  @Test
  void testEditOfOtherColumnKeepsOrder() throws Exception {
    withSsTable(table -> {
      select(table, 1);
      table.setValueAt("z", 1, 2);
      assertThat(table.isSortOutOfOrder()).isFalse();
    });
  }

  @Test
  void testHeaderClickSortsAgainInSameOrder() throws Exception {
    withSsTable(table -> {
      select(table, 1);
      table.setValueAt(35, 1, 1);
      assertThat(table.isSortOutOfOrder()).isTrue();
      table.getRowSorter().toggleSortOrder(1);
      assertThat(table.isSortOutOfOrder()).isFalse();
      assertThat(pks(table)).containsExactly(1, 3, 2, 4);
      assertThat(List.<SortKey>copyOf(table.getRowSorter().getSortKeys()))
          .containsExactly(new SortKey(1, SortOrder.ASCENDING));
      // Next click toggles as usual.
      table.getRowSorter().toggleSortOrder(1);
      assertThat(pks(table)).containsExactly(4, 2, 3, 1);
    });
  }

  @Test
  void testSecondaryHeaderClickSortsAgainWithSameKeys() throws Exception {
    withSsTable(table -> {
      List<SortKey> keys = List.of(new SortKey(1, SortOrder.ASCENDING),
                                   new SortKey(2, SortOrder.DESCENDING));
      table.getRowSorter().setSortKeys(keys);
      select(table, 1);
      table.setValueAt(35, 1, 1);
      assertThat(table.isSortOutOfOrder()).isTrue();
      table.getRowSorter().toggleSortOrder(2); // the secondary key
      assertThat(table.isSortOutOfOrder()).isFalse();
      assertThat(pks(table)).containsExactly(1, 3, 2, 4);
      assertThat(List.<SortKey>copyOf(table.getRowSorter().getSortKeys()))
          .containsExactlyElementsOf(keys);
    });
  }

  @Test
  void testNewSortKeysAreInOrder() throws Exception {
    withSsTable(table -> {
      select(table, 1);
      table.setValueAt(35, 1, 1);
      assertThat(table.isSortOutOfOrder()).isTrue();
      // Not a sort key: becomes the primary key and sorts.
      table.getRowSorter().toggleSortOrder(2);
      assertThat(table.isSortOutOfOrder()).isFalse();
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isNull();
      table.setValueAt("zz", 0, 2);
      assertThat(table.isSortOutOfOrder()).isTrue();
      table.getRowSorter().setSortKeys(List.of(new SortKey(0, SortOrder.DESCENDING)));
      assertThat(table.isSortOutOfOrder()).isFalse();
      assertThat(pks(table)).containsExactly(4, 3, 2, 1);
    });
  }

  @Test
  void testNewSorterIsInOrder() throws Exception {
    withSsTable(table -> {
      select(table, 1);
      table.setValueAt(35, 1, 1);
      assertThat(table.isSortOutOfOrder()).isTrue();
      table.setSorting(true);
      assertThat(table.isSortOutOfOrder()).isFalse();
    });
  }

  @Test
  void testOutOfOrderIconSet() throws Exception {
    withSsTable(table -> {
      assertThat(table.getOutOfOrderIconSet()).isEqualTo(DIMMED);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isNull();
      select(table, 1);
      table.setValueAt(35, 1, 1);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isEqualTo(DIMMED);
      // A change while out of order shows right away.
      List<Object> fired = new ArrayList<>();
      table.addPropertyChangeListener("outOfOrderIconSet", e -> fired.add(e.getNewValue()));
      table.setOutOfOrderIconSet(HOLLOW);
      assertThat(fired).containsExactly(HOLLOW);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isEqualTo(HOLLOW);
      table.setOutOfOrderIconSet(null);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isNull();
      table.setOutOfOrderIconSet(DIMMED);
      // Sorting again shows the base set.
      table.getRowSorter().toggleSortOrder(1);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isNull();
      // A new sorter shows the base set.
      table.setValueAt(5, 1, 1);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isEqualTo(DIMMED);
      table.setSorting(true);
      assertThat(MultiSortHeaderRenderer.getIconSet(table)).isNull();
    });
  }

  @Test
  void testModelFiresCellUpdated() throws Exception {
    withSsTable(table -> {
      List<TableModelEvent> events = new ArrayList<>();
      table.getModel().addTableModelListener(events::add);
      table.getModel().setValueAt(99, 2, 1);
      assertThat(events).hasSize(1);
      TableModelEvent e = events.get(0);
      assertThat(e.getType()).isEqualTo(TableModelEvent.UPDATE);
      assertThat(e.getFirstRow()).isEqualTo(2);
      assertThat(e.getColumn()).isEqualTo(1);
    });
  }
}
