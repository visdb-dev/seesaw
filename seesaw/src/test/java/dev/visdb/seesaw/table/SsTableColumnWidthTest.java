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
  void testSetColumnWidthWithFixed() throws Exception {
    withSsTable(table -> {
      int[] fitted = preferred(table);
      table.setColumnWidth(80); // FitContent ignores it
      assertThat(preferred(table)).containsExactly(fitted);
      table.setColumnWidthPolicy(ColumnWidthPolicy.FIXED);
      table.setColumnWidth(90); // FIXED applies it right away
      assertThat(preferred(table)).containsOnly(90);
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
      assertThat(table.getColumnWeight(0)).isEqualTo(0.1); // number
      assertThat(table.getColumnWeight(1)).isEqualTo(1); // text
      assertThat(table.getColumnWeight(2)).isEqualTo(0.1); // number
      assertThat(table.getColumnWeight(3)).isEqualTo(0.1); // date
      assertThat(table.getColumnWeight("c_text")).isEqualTo(1);
      table.setColumnWeight("c_int", 2.5);
      assertThat(table.getColumnWeight(2)).isEqualTo(2.5);
      table.setColumnWeight(2, -1);
      assertThat(table.getColumnWeight(2)).isEqualTo(0.1);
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
      // The text column, weight 1, gets most; the others, 0.1, a little.
      assertThat(w[1]).isEqualTo(pref[1] + 154);
      for (int i : new int[] {0, 2, 3})
        assertThat(w[i] - pref[i]).isBetween(15, 16);
      assertThat(preferred(table)).containsExactly(pref);

      weights(table, 1, 3, 0, 0);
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

  /** Set every column's weight. */
  private static void weights(SsTable table, double... weights) {
    for (int c = 0; c < weights.length; c++)
      table.setColumnWeight(c, weights[c]);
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
      weights(table, 0, 1, 0, 0); // only the text column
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
      weights(table, 0, 1, 0, 0); // only the text column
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
      weights(table, 1, 1, 0, 0);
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
      // Narrowing column 0 didn't raise its natural width.
      assertThat(preferred(table)).containsExactly(pref);
      // A narrower window takes the width beyond the natural widths, by weight.
      layout(table, natural + 100);
      assertThat(widths(table)).containsExactly(pref[0] + 10, pref[1] + 90, pref[2], pref[3]);
      // A wider window gives the difference by weight.
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(pref[0] + 60, pref[1] + 140, pref[2], pref[3]);
    });
  }

  @Test
  void testNarrowingNeverRaisesNaturalWidth() throws Exception {
    withSsTable(table -> {
      weights(table, 0, 1, 0, 0); // only the text column
      int[] pref = preferred(table);
      int natural = sum(pref);
      layout(table, natural + 200); // the text column, 1, has 200 extra
      // Narrow column 1, in two steps of one drag; its natural width stays.
      TableColumn col = table.getColumnModel().getColumn(1);
      table.getTableHeader().setResizingColumn(col);
      try {
        col.setWidth(col.getWidth() - 30);
        table.doLayout();
        col.setWidth(col.getWidth() - 20);
        table.doLayout();
      } finally {
        table.getTableHeader().setResizingColumn(null);
      }
      assertThat(widths(table)[1]).isEqualTo(pref[1] + 150);
      assertThat(preferred(table)).containsExactly(pref);
      // So a narrower window shrinks it before scrolling.
      layout(table, natural + 10);
      assertThat(table.getScrollableTracksViewportWidth()).isTrue();
      assertThat(sum(widths(table))).isEqualTo(natural + 10);
      int[] w = widths(table);
      for (int i = 0; i < w.length; i++)
        assertThat(w[i]).isGreaterThanOrEqualTo(pref[i]);
      // Widening it makes the new width its natural width.
      drag(table, 1, 15);
      assertThat(preferred(table)[1]).isEqualTo(widths(table)[1]);
      // Narrowing below the natural width lowers it.
      drag(table, 1, -40);
      assertThat(preferred(table)[1]).isEqualTo(widths(table)[1]);
    });
  }

  @Test
  void testStepsDontChangeTheResult() throws Exception {
    withSsTable(table -> {
      weights(table, 0, 1, 1, 1);
      int[] pref = preferred(table);
      int natural = sum(pref);
      layout(table, natural + 200); // text 1, int 2 and date 3 share it
      int[] start = widths(table);
      // Narrow column 1 by 61 in 1 pixel steps of one drag: columns 2 and 3
      // get the same share as from one step, not every other pixel.
      TableColumn col = table.getColumnModel().getColumn(1);
      table.getTableHeader().setResizingColumn(col);
      try {
        for (int i = 0; i < 61; i++) {
          col.setWidth(col.getWidth() - 1);
          table.doLayout();
        }
      } finally {
        table.getTableHeader().setResizingColumn(null);
      }
      int[] w = widths(table);
      assertThat(w[1]).isEqualTo(start[1] - 61);
      assertThat(w[2] - start[2]).isBetween(30, 31);
      assertThat(w[3] - start[3]).isBetween(30, 31);
      assertThat(sum(w)).isEqualTo(natural + 200);
      // A window made narrower in 1 pixel steps, then wider again in one
      // step, gives back the same widths.
      for (int vw = natural + 199; vw >= natural + 100; vw--)
        layout(table, vw);
      int[] narrow = widths(table);
      // Column 1 has only 6 beyond its natural width; 2 and 3 give the rest.
      assertThat(narrow).containsExactly(pref[0], pref[1], w[2] - 47, w[3] - 47);
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(w);
    });
  }

  @Test
  void testRoomForSortArrow() throws Exception {
    withSsTable(table -> {
      // A header wider than the int values and the 30 pixel minimum.
      String text = "a long int header";
      table.getColumnModel().getColumn(2).setHeaderValue(text);
      table.adjustColumnWidths();
      int[] before = preferred(table);
      javax.swing.Icon arrow = javax.swing.UIManager.getIcon(
          com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer.getSortIconKey(
              javax.swing.SortOrder.ASCENDING, 0, null));
      assertThat(arrow).isNotNull();
      // The room for the arrow is there with sorting off (#90).
      java.awt.FontMetrics fm = table.getTableHeader()
          .getFontMetrics(table.getTableHeader().getFont());
      assertThat(before[2]).isGreaterThanOrEqualTo(fm.stringWidth(text) + arrow.getIconWidth());
      // Turning sorting on or off changes no widths.
      table.setSorting(true);
      assertThat(preferred(table)).containsExactly(before);
      // Nor does fitting again while the column shows its arrow.
      table.getRowSorter().setSortKeys(
          java.util.List.of(new javax.swing.RowSorter.SortKey(2, javax.swing.SortOrder.ASCENDING)));
      table.adjustColumnWidths();
      assertThat(preferred(table)).containsExactly(before);
      table.setSorting(false);
      assertThat(preferred(table)).containsExactly(before);
    });
  }

  @Test
  void testPolicyRunWhileWide() throws Exception {
    withSsTable(table -> {
      int natural = sum(preferred(table));
      layout(table, natural + 200);
      int[] fresh = widths(table);
      // Drag, then run the policy again: back to a fresh stretch.
      drag(table, 0, 40);
      drag(table, 1, -30);
      table.adjustColumnWidths();
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(fresh);
      // Sorting on: new natural widths, still filling the viewport.
      table.setSorting(true);
      layout(table, natural + 200);
      assertThat(table.getScrollableTracksViewportWidth()).isTrue();
      assertThat(sum(widths(table))).isEqualTo(natural + 200);
      int[] pref = preferred(table);
      for (int i = 0; i < pref.length; i++)
        assertThat(widths(table)[i]).isGreaterThanOrEqualTo(pref[i]);
      // Sorting off: the fresh stretch again.
      table.setSorting(false);
      layout(table, natural + 200);
      assertThat(widths(table)).containsExactly(fresh);
    });
  }
}
