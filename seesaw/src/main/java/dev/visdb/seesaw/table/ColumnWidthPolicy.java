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

import javax.swing.table.TableColumn;

import dev.visdb.seesaw.SsTable;

/**
 * Sets the preferred width of each visible column of an {@link SsTable}.
 * <p>
 * The table runs its policy when it is first shown, after columns are
 * hidden or shown, and when the application calls
 * {@link SsTable#adjustColumnWidths()}. The preferred widths a policy sets
 * are the columns' natural widths: when the viewport is wider, the extra
 * width goes to the columns by weight
 * ({@link SsTable#setColumnWeight(int, double)}); when it is narrower, the
 * table scrolls.
 * <p>
 * Implementations should be stateless or immutable; one instance may be
 * used by many tables. Hidden columns
 * ({@link SsTable#getHiddenColumns()}) are left alone.
 * <p>
 * A policy can build on another. For example, fit the columns to their
 * content, but keep the first column narrow:
 * {@snippet :
 * ColumnWidthPolicy fit = ColumnWidthPolicy.fitContent();
 * table.setColumnWidthPolicy(t -> {
 *   fit.adjustWidths(t);
 *   t.getColumnModel().getColumn(0).setPreferredWidth(40);
 * });
 * }
 *
 * @see SsTable#setColumnWidthPolicy(ColumnWidthPolicy)
 */
@FunctionalInterface
public interface ColumnWidthPolicy {
  /**
   * Set the preferred width of each visible column; the minimum and
   * maximum widths may be set as well.
   *
   * @param table the table whose columns to size
   */
  void adjustWidths(SsTable table);

  /**
   * Every visible column at {@link SsTable#getColumnWidth()}. This was the
   * only behavior before column width policies.
   */
  ColumnWidthPolicy FIXED = table -> {
    for (TableColumn col : table.getColumnsList())
      if (!table.getHiddenColumns().contains(col.getModelIndex()))
        col.setPreferredWidth(table.getColumnWidth());
  };

  /**
   * Each column as wide as its header and its widest value, within limits;
   * the default policy. See {@link FitContent} for the limits and how to
   * change them.
   *
   * @return the default content fitting policy
   */
  static FitContent fitContent() {
    return FitContent.DEFAULT;
  }
}
