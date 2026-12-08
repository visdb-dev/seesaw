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

import java.awt.Component;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SortOrder;
import javax.swing.UIManager;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;

import com.raelity.jdk.sun.swing.table.MultiSortHeaderRenderer;

import dev.visdb.seesaw.SsTable;

/**
 * A {@link ColumnWidthPolicy} that makes each visible column as wide as its
 * header and its widest value.
 * <p>
 * Widths are measured with the table's own renderers, so a combo column
 * measures the names it shows and a date column its formatted text, not
 * the underlying values, including the space the table puts around them;
 * the header gets 3 pixels on each side too, and room for the sort arrow,
 * whether or not {@link SsTable#getSorting() sorting} is enabled, so
 * turning sorting on or off doesn't change the widths. A column's width
 * is the widest of its header and its cells, plus the table's intercell
 * spacing; at least 30 pixels and at most {@link #maxWidth(int) maxWidth},
 * but never outside the column's own minimum and maximum width. At most
 * {@link #maxRows(int) maxRows} rows are measured, and the row for
 * inserting is skipped.
 * <p>
 * A FitContent is immutable; each setting returns a new one, for example
 * {@snippet :
 * table.setColumnWidthPolicy(ColumnWidthPolicy.fitContent().maxRows(500).maxWidth(400));
 * }
 */
public final class FitContent implements ColumnWidthPolicy {
  /** The default: 100 rows, 300 pixels. */
  static final FitContent DEFAULT = new FitContent(100, 300);

  private static final int MIN_WIDTH = 30;
  /** Room on each side of a header's centered text, like the cells' padding. */
  private static final int HEADER_PADDING = 3;

  private final int maxRows;
  private final int maxWidth;

  private FitContent(int maxRows, int maxWidth) {
    this.maxRows = maxRows;
    this.maxWidth = maxWidth;
  }

  /**
   * Returns a FitContent that measures at most this many rows.
   *
   * Measuring is mostly reading the values: about 0.1 ms a row for a
   * table of four columns in H2.
   *
   * @param maxRows rows to measure, 100 by default; 0 measures only the header
   * @return a FitContent with that setting
   */
  public FitContent maxRows(int maxRows) {
    return new FitContent(Math.max(0, maxRows), maxWidth);
  }

  /**
   * Returns a FitContent that makes no column wider than this.
   *
   * @param maxWidth the widest a fitted column gets, 300 pixels by default
   * @return a FitContent with that setting
   */
  public FitContent maxWidth(int maxWidth) {
    return new FitContent(maxRows, Math.max(MIN_WIDTH, maxWidth));
  }

  /**
   * Set each visible column's preferred width to fit its header and up to
   * {@link #maxRows(int) maxRows} values, within the limits described in
   * the class javadoc.
   *
   * @param table the table whose columns to size
   */
  @Override
  public void adjustWidths(SsTable table) {
    TableColumnModel cm = table.getColumnModel();
    // Assumes the rows model has fetched every row, so measuring never
    // triggers a fetch; see issue #84 (lazy row fetching).
    int rows = table.getRowCount();
    if (table.getInsertion() && rows > 0)
      rows--; // the row for inserting is empty
    rows = Math.min(rows, maxRows);
    int extra = table.getIntercellSpacing().width;
    for (int column = 0; column < cm.getColumnCount(); column++) {
      TableColumn col = cm.getColumn(column);
      if (table.getHiddenColumns().contains(col.getModelIndex()))
        continue;
      int width = headerWidth(table, col, column);
      for (int row = 0; row < rows; row++) {
        Component c = table.prepareRenderer(table.getCellRenderer(row, column), row, column);
        width = Math.max(width, c.getPreferredSize().width);
      }
      // TableColumn keeps it within the column's minimum and maximum.
      col.setPreferredWidth(Math.max(MIN_WIDTH, Math.min(width + extra, maxWidth)));
    }
  }

  private static int headerWidth(SsTable table, TableColumn col, int column) {
    TableCellRenderer renderer = col.getHeaderRenderer();
    if (renderer == null) {
      JTableHeader header = table.getTableHeader();
      if (header == null)
        return 0;
      renderer = header.getDefaultRenderer();
    }
    Component c = renderer.getTableCellRendererComponent(
        table, col.getHeaderValue(), false, false, -1, column);
    int width = c.getPreferredSize().width + 2 * HEADER_PADDING;
    // Room for the sort arrow, unless the column is sorted now and the
    // renderer already shows it.
    if (c instanceof JLabel label && label.getIcon() == null) {
      Icon arrow = UIManager.getIcon(MultiSortHeaderRenderer.getSortIconKey(
          SortOrder.ASCENDING, 0, null));
      if (arrow != null)
        width += arrow.getIconWidth() + label.getIconTextGap();
    }
    return width;
  }

  @Override
  public String toString() {
    return "FitContent{maxRows=" + maxRows + ", maxWidth=" + maxWidth + '}';
  }
}
