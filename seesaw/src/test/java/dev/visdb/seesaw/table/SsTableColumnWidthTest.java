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
import java.util.List;
import javax.sql.RowSet;
import javax.swing.JScrollPane;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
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
 * Column width policies, column weights and natural widths in SsTable.
 * Headless: the scroll pane is sized and laid out directly.
 */
public class SsTableColumnWidthTest {

  @BeforeAll
  public static void setUpClass() throws ClassNotFoundException, SQLException {
    Util.seesawInit();
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  // Columns: 0 tbl_pk, 1 c_text, 2 c_int, 3 c_date
  private static SsTable ssTable() throws SQLException, ClassNotFoundException {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_text VARCHAR(100),
            c_int INT,
            c_date DATE
        );
        INSERT INTO tbl VALUES (1, 'a much longer text value than the header', 3, '2000-01-11');
        INSERT INTO tbl VALUES (2, 'short', 7, '2000-02-22');
        """);
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    SsTable table = new SsTable(RowsModel.create(rs));
    table.setInsertion(false);
    return table;
  }

  private interface Body {
    void run(SsTable table) throws Exception;
  }

  /** Create the table in one event, run the test in a later one. */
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

  /** Give the scroll pane's viewport this width and lay it all out. */
  private static void layout(SsTable table, int viewportWidth) {
    JScrollPane sp = table.getComponent();
    // Two rows: no vertical scroll bar.
    sp.setSize(viewportWidth + sp.getInsets().left + sp.getInsets().right, 400);
    sp.doLayout();
    sp.getViewport().doLayout();
    table.doLayout();
    assertThat(sp.getViewport().getWidth()).isEqualTo(viewportWidth);
  }

  private static int[] widths(SsTable table) {
    TableColumnModel cm = table.getColumnModel();
    int[] w = new int[cm.getColumnCount()];
    for (int i = 0; i < w.length; i++)
      w[i] = cm.getColumn(i).getWidth();
    return w;
  }

  private static int[] preferred(SsTable table) {
    TableColumnModel cm = table.getColumnModel();
    int[] w = new int[cm.getColumnCount()];
    for (int i = 0; i < w.length; i++)
      w[i] = cm.getColumn(i).getPreferredWidth();
    return w;
  }

  private static int sum(int[] a) {
    int s = 0;
    for (int v : a)
      s += v;
    return s;
  }

  @Test
  void testFitContentIsDefault() throws Exception {
    withSsTable(table -> {
      assertThat(table.getColumnWidthPolicy()).isSameAs(ColumnWidthPolicy.fitContent());
      int[] pref = preferred(table);
      // The long text is wider than the 100 pixels of FIXED, numbers narrower.
      assertThat(pref[1]).isGreaterThan(table.getColumnWidth());
      assertThat(pref[2]).isLessThan(table.getColumnWidth());
      for (int w : pref)
        assertThat(w).isBetween(30, 300);
    });
  }

  @Test
  void testFixedAndMaxWidth() throws Exception {
    withSsTable(table -> {
      table.setColumnWidthPolicy(ColumnWidthPolicy.FIXED);
      assertThat(preferred(table)).containsOnly(table.getColumnWidth());
      table.setColumnWidthPolicy(ColumnWidthPolicy.fitContent().maxWidth(80));
      assertThat(preferred(table)[1]).isEqualTo(80);
      table.setColumnWidthPolicy(null);
      assertThat(table.getColumnWidthPolicy()).isSameAs(ColumnWidthPolicy.FIXED);
    });
  }

  @Test
  void testHiddenColumnsLeftAlone() throws Exception {
    withSsTable(table -> {
      table.setHiddenColumns(List.of(2));
      assertThat(table.getColumnModel().getColumn(2).getPreferredWidth()).isZero();
      table.adjustColumnWidths();
      assertThat(table.getColumnModel().getColumn(2).getPreferredWidth()).isZero();
      table.setHiddenColumns(List.of());
      assertThat(table.getColumnModel().getColumn(2).getPreferredWidth()).isPositive();
    });
  }

  @Test
  void testDefaultWeights() throws Exception {
    withSsTable(table -> {
      assertThat(table.getColumnWeight(0)).isZero(); // number
      assertThat(table.getColumnWeight(1)).isEqualTo(1); // text
      assertThat(table.getColumnWeight(2)).isZero(); // number
      assertThat(table.getColumnWeight(3)).isZero(); // date
      assertThat(table.getColumnWeight("c_text")).isEqualTo(1);
      table.setColumnWeight("c_int", 2.5);
      assertThat(table.getColumnWeight(2)).isEqualTo(2.5);
      table.setColumnWeight(2, -1);
      assertThat(table.getColumnWeight(2)).isZero();
    });
  }

  @Test
  void testExtraWidthByWeight() throws Exception {
    withSsTable(table -> {
      int[] pref = preferred(table);
      int natural = sum(pref);
      layout(table, natural + 200);
      assertThat(table.getScrollableTracksViewportWidth()).isTrue();
      int[] w = widths(table);
      assertThat(sum(w)).isEqualTo(table.getWidth());
      // Only the text column grows.
      assertThat(w).containsExactly(pref[0], pref[1] + 200, pref[2], pref[3]);
      assertThat(preferred(table)).containsExactly(pref);

      table.setColumnWeight(0, 1);
      table.setColumnWeight(1, 3);
      layout(table, natural + 200);
      w = widths(table);
      assertThat(w).containsExactly(pref[0] + 50, pref[1] + 150, pref[2], pref[3]);

      // No weights: equal shares.
      for (int c = 0; c < 4; c++)
        table.setColumnWeight(c, 0);
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(pref[0] + 50, pref[1] + 50, pref[2] + 50, pref[3] + 50);
    });
  }

  @Test
  void testScrollBelowNaturalWidths() throws Exception {
    withSsTable(table -> {
      int[] pref = preferred(table);
      layout(table, sum(pref) - 50);
      assertThat(table.getScrollableTracksViewportWidth()).isFalse();
      assertThat(table.getWidth()).isEqualTo(sum(pref));
      assertThat(widths(table)).containsExactly(pref);
    });
  }

  /** Drag the right edge of a column by dx, as the table header does. */
  private static void drag(SsTable table, int column, int dx) {
    TableColumn col = table.getColumnModel().getColumn(column);
    table.getTableHeader().setResizingColumn(col);
    try {
      col.setWidth(col.getWidth() + dx);
      table.doLayout();
    } finally {
      table.getTableHeader().setResizingColumn(null);
    }
  }

  @Test
  void testDragKeepsNaturalWidths() throws Exception {
    withSsTable(table -> {
      int[] pref = preferred(table);
      int natural = sum(pref);
      layout(table, natural + 200); // the text column, 1, has 200 extra
      // Widen column 0: column 1 gives up its extra width first.
      drag(table, 0, 120);
      int[] w = widths(table);
      assertThat(w).containsExactly(pref[0] + 120, pref[1] + 80, pref[2], pref[3]);
      // Only the dragged column's natural width changed.
      assertThat(preferred(table)).containsExactly(pref[0] + 120, pref[1], pref[2], pref[3]);
      // The window gets narrower but still holds the natural widths: no scrolling.
      layout(table, natural + 130);
      assertThat(table.getScrollableTracksViewportWidth()).isTrue();
      assertThat(sum(widths(table))).isEqualTo(natural + 130);
      // Narrower than the natural widths: scroll.
      layout(table, natural + 100);
      assertThat(table.getScrollableTracksViewportWidth()).isFalse();
    });
  }

  @Test
  void testDragBelowNaturalWidth() throws Exception {
    withSsTable(table -> {
      int[] pref = preferred(table);
      layout(table, sum(pref) + 20);
      // Column 1 has 20 extra; widen column 1 by 50: columns 2 and 3 give 50
      // beyond their natural widths, so they take that as their natural widths.
      drag(table, 1, 50);
      int[] w = widths(table);
      int[] p = preferred(table);
      assertThat(sum(w)).isEqualTo(table.getWidth());
      assertThat(w[1]).isEqualTo(pref[1] + 20 + 50);
      assertThat(w[2] + w[3]).isEqualTo(pref[2] + pref[3] - 50);
      assertThat(p[2]).isEqualTo(w[2]);
      assertThat(p[3]).isEqualTo(w[3]);
      assertThat(p[0]).isEqualTo(pref[0]);
    });
  }

  @Test
  void testLayoutAfterDragKeepsWidths() throws Exception {
    withSsTable(table -> {
      table.setColumnWeight(0, 1);
      table.setColumnWeight(1, 1);
      int[] pref = preferred(table);
      int natural = sum(pref);
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(pref[0] + 100, pref[1] + 100, pref[2], pref[3]);
      // Narrow column 0; column 1, the only weighted column to its right, gets the width.
      drag(table, 0, -40);
      int[] dragged = widths(table);
      assertThat(dragged).containsExactly(pref[0] + 60, pref[1] + 140, pref[2], pref[3]);
      // Another layout, as after the mouse release, leaves the widths alone.
      table.doLayout();
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(dragged);
      // A narrower window takes the width beyond the natural widths.
      layout(table, natural + 100);
      assertThat(widths(table)).containsExactly(pref[0] + 60, pref[1] + 40, pref[2], pref[3]);
      // A wider window gives the difference by weight.
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(pref[0] + 110, pref[1] + 90, pref[2], pref[3]);
    });
  }
}
