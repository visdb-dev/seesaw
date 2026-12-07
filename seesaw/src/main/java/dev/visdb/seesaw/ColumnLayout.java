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

package dev.visdb.seesaw;

import java.util.Arrays;

import javax.swing.JTable;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;

import static java.lang.System.Logger.Level.WARNING;

/**
 * The column layout of an {@link SsTable} while the table fits its
 * viewport: column drags, and the extra width shared out by weight.
 * <p>
 * The arithmetic is in static functions on arrays, one entry per column
 * in view order, with no Swing involved: {@link #dragWidths},
 * {@link #naturalAfterDrag} and {@link #weightedWidths}. The instance
 * methods read the columns into arrays, keep the little state the layout
 * needs between calls, and set the widths. Natural widths are the
 * columns' preferred widths, as the column width policy or a drag set
 * them.
 */
final class ColumnLayout {

  // Temporary evaluation switches, not API; see NOTES/NEXT_RELEASE and
  // issue #83. Not final, so they can be flipped from a debugger.
  static boolean naturalWidthsEnabled = evaluationSwitch("seesaw.table.naturalWidths");
  static boolean columnWeightsEnabled = evaluationSwitch("seesaw.table.weights");

  private static boolean evaluationSwitch(String name) {
    String value = System.getProperty(name);
    if (value == null)
      return true;
    System.getLogger(SsTable.class.getName()).log(WARNING,
        "{0}={1}: temporary evaluation switch, will be removed (issue #83)", name, value);
    return !"false".equalsIgnoreCase(value.trim());
  }

  private final SsTable table;

  /** True while this class sets column widths. */
  private boolean settingWidths;

  /**
   * True when the weighted layout starts from the natural widths, after
   * they, the weights or the columns changed.
   */
  private boolean fromNatural = true;

  /**
   * The widths the weighted layout starts from, and their columns. With
   * baseFromCurrent, the next weighted layout starts from the current
   * widths instead, after a drag or a layout by JTable.
   */
  private TableColumn[] baseColumns;
  private int[] baseWidths;
  private boolean baseFromCurrent;

  /** The column being dragged, and the columns when the drag started. */
  private TableColumn dragColumn;
  private Columns dragStart;

  ColumnLayout(SsTable table) {
    this.table = table;
  }

  /**
   * True while this class sets column widths; the table then needn't lay
   * out again.
   */
  boolean isSettingWidths() {
    return settingWidths;
  }

  /**
   * The natural widths, the weights or the columns changed: the next
   * weighted layout starts from the natural widths.
   */
  void naturalWidthsChanged() {
    fromNatural = true;
    dragColumn = null;
  }

  /**
   * Lay out while no column is dragged, if the table tracks the viewport
   * and the weights are on.
   *
   * @return false if JTable should lay out the columns
   */
  boolean layoutByWeight() {
    dragColumn = null;
    if (!columnWeightsEnabled || table.getAutoResizeMode() == JTable.AUTO_RESIZE_OFF
        || !table.getScrollableTracksViewportWidth()) {
      baseFromCurrent = true;
      return false;
    }
    Columns c = new Columns(table);
    // Start from the same widths until something else changes them, so
    // the result doesn't depend on how many steps a window resize had.
    if (fromNatural)
      baseWidths = c.natural.clone();
    else if (baseFromCurrent || !Arrays.equals(c.cols, baseColumns))
      baseWidths = c.widths.clone();
    baseColumns = c.cols;
    baseFromCurrent = false;
    fromNatural = false;
    int[] widths = weightedWidths(table.getWidth(), baseWidths, c.natural, c.min, c.max, c.weights);
    if (widths == null) {
      baseFromCurrent = true;
      return false;
    }
    if (!Arrays.equals(widths, c.widths)) {
      setWidths(c.cols, widths, null, 0);
      table.repaint();
    }
    return true;
  }

  /**
   * Lay out a step of a column drag, in
   * {@link JTable#AUTO_RESIZE_SUBSEQUENT_COLUMNS} mode while the table fits
   * the viewport; see {@link #dragWidths} and {@link #naturalAfterDrag}.
   * The table header already set the dragged column's width to where the
   * mouse is. Each step starts from the widths when the drag started, so
   * the result doesn't depend on how many mouse events the drag had.
   *
   * @param resizing the column being dragged
   * @param scrolling true if the table is wider than its viewport; then
   *        JTable lays out the drag
   * @return false if JTable should lay out the columns
   */
  boolean layoutDrag(TableColumn resizing, boolean scrolling) {
    baseFromCurrent = true;
    if (scrolling || !naturalWidthsEnabled
        || table.getAutoResizeMode() != JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS)
      return false;
    Columns c = new Columns(table);
    int dragged = Arrays.asList(c.cols).indexOf(resizing);
    if (dragged < 0)
      return true;
    if (dragColumn != resizing || !Arrays.equals(c.cols, dragStart.cols)) {
      dragColumn = resizing;
      dragStart = c;
      // The header already changed the dragged column's width.
      c.widths[dragged] += table.getWidth() - Arrays.stream(c.widths).sum();
    }
    Columns s = dragStart;
    int[] widths = dragWidths(dragged, resizing.getWidth(), s.widths, s.natural,
                              s.min, s.max, s.weights);
    int[] natural = naturalAfterDrag(dragged, s.widths, s.natural, widths);
    setWidths(c.cols, widths, natural, dragged);
    return true;
  }

  /**
   * Set the widths, and from column from on the natural widths, if any.
   */
  private void setWidths(TableColumn[] cols, int[] widths, int[] natural, int from) {
    boolean setting = settingWidths;
    settingWidths = true;
    try {
      for (int i = 0; i < cols.length; i++) {
        cols[i].setWidth(widths[i]);
        if (natural != null && i >= from)
          cols[i].setPreferredWidth(natural[i]);
      }
    } finally {
      settingWidths = setting;
    }
  }

  /** The table's columns, in view order, read into arrays. */
  private static final class Columns {
    final TableColumn[] cols;
    final int[] widths;
    final int[] natural;
    final int[] min;
    final int[] max;
    final double[] weights;

    Columns(SsTable table) {
      TableColumnModel cm = table.getColumnModel();
      int n = cm.getColumnCount();
      cols = new TableColumn[n];
      widths = new int[n];
      natural = new int[n];
      min = new int[n];
      max = new int[n];
      weights = new double[n];
      for (int i = 0; i < n; i++) {
        TableColumn col = cm.getColumn(i);
        cols[i] = col;
        widths[i] = col.getWidth();
        natural[i] = col.getPreferredWidth();
        min[i] = col.getMinWidth();
        max[i] = col.getMaxWidth();
        weights[i] = Math.max(0, table.getColumnWeight(col.getModelIndex()));
      }
    }
  }

  /**
   * The widths after dragging a column's right edge, starting from the
   * widths when the drag started. As with JTable, the columns to the right
   * of the dragged column give or take the width, so the edge follows the
   * mouse. Unlike JTable, the columns to the right first give up the width
   * they have beyond their natural widths, in proportion to it, and only
   * then go below their natural widths, down to their minimums. Width the
   * dragged column gives up goes to the columns to the right by weight,
   * equally if none of them has a weight, up to their maximums. The
   * dragged column gets what the others can't give, or keeps what they
   * can't take.
   *
   * @param dragged the dragged column
   * @param width the width the mouse asks for
   * @param start the widths when the drag started
   * @param natural the natural widths when the drag started
   * @param min the minimum widths
   * @param max the maximum widths
   * @param weights the weights
   * @return the widths
   */
  static int[] dragWidths(int dragged, int width, int[] start, int[] natural,
                          int[] min, int[] max, double[] weights) {
    int n = start.length;
    int[] widths = start.clone();
    int change = width - start[dragged];
    double[] portions = new double[n];
    int[] limits = new int[n];
    if (change > 0) { // wider; take from the columns to the right
      int need = change;
      for (int pass = 0; pass < 2 && need > 0; pass++) {
        for (int i = dragged + 1; i < n; i++) {
          int floor = Math.max(natural[i], min[i]);
          // First the width beyond the natural width, then down to the minimum.
          limits[i] = pass == 0 ? Math.max(0, widths[i] - floor)
                      : Math.max(0, Math.min(widths[i], floor) - min[i]);
          portions[i] = limits[i];
        }
        need -= distribute(widths, portions, limits, -1, need);
      }
      widths[dragged] += change - need;
    } else if (change < 0) { // narrower; give to the columns to the right
      for (int i = dragged + 1; i < n; i++)
        limits[i] = Math.max(0, max[i] - widths[i]);
      shareByWeight(portions, weights, limits, dragged + 1);
      widths[dragged] -= distribute(widths, portions, limits, +1, -change);
    }
    return widths;
  }

  /**
   * The natural widths after a drag. A drag that makes the dragged column
   * wider than at its start makes its width its natural width; one that
   * makes it narrower never raises its natural width. A column to the
   * right that went below its natural width gets that width as its
   * natural width.
   *
   * @param dragged the dragged column
   * @param start the widths when the drag started
   * @param natural the natural widths when the drag started
   * @param widths the widths after the drag, see {@link #dragWidths}
   * @return the natural widths
   */
  static int[] naturalAfterDrag(int dragged, int[] start, int[] natural, int[] widths) {
    int[] result = natural.clone();
    result[dragged] = widths[dragged] > start[dragged] ? widths[dragged]
                      : Math.min(natural[dragged], widths[dragged]);
    for (int i = dragged + 1; i < widths.length; i++)
      result[i] = Math.min(natural[i], widths[i]);
    return result;
  }

  /**
   * The widths that fill a table of the given width, changed from the base
   * widths only by the difference. Extra width goes to the columns by
   * weight, equally if no column has a weight, up to their maximums.
   * Width to give up comes from the width the columns have beyond their
   * natural widths, by weight first, then in proportion to that width.
   * Base widths below a natural width are not a base: then the layout
   * starts from the natural widths.
   *
   * @param total the table width
   * @param base the widths to start from
   * @param natural the natural widths
   * @param min the minimum widths
   * @param max the maximum widths
   * @param weights the weights
   * @return the widths, or null if the columns can't give up enough width
   *         beyond their natural widths
   */
  static int[] weightedWidths(int total, int[] base, int[] natural, int[] min,
                              int[] max, double[] weights) {
    int n = base.length;
    int[] widths = base.clone();
    for (int i = 0; i < n; i++) {
      if (base[i] < natural[i]) {
        widths = natural.clone();
        break;
      }
    }
    int delta = total - Arrays.stream(widths).sum();
    double[] portions = new double[n];
    int[] limits = new int[n];
    if (delta > 0) {
      for (int i = 0; i < n; i++)
        limits[i] = Math.max(0, max[i] - widths[i]);
      shareByWeight(portions, weights, limits, 0);
      distribute(widths, portions, limits, +1, delta);
    } else if (delta < 0) {
      int need = -delta;
      for (int pass = 0; pass < 2 && need > 0; pass++) {
        for (int i = 0; i < n; i++) {
          limits[i] = Math.max(0, widths[i] - Math.max(natural[i], min[i]));
          portions[i] = limits[i] == 0 ? 0 : pass == 0 ? weights[i] : limits[i];
        }
        need -= distribute(widths, portions, limits, -1, need);
      }
      if (need > 0)
        return null;
    }
    return widths;
  }

  /**
   * Set portions from column from on to the weights of the columns with a
   * limit above 0; if all of those weights are 0, to 1.
   */
  private static void shareByWeight(double[] portions, double[] weights, int[] limits,
                                    int from) {
    double sum = 0;
    for (int i = from; i < portions.length; i++) {
      portions[i] = limits[i] > 0 ? weights[i] : 0;
      sum += portions[i];
    }
    if (sum == 0)
      for (int i = from; i < portions.length; i++)
        portions[i] = limits[i] > 0 ? 1 : 0;
  }

  /**
   * Change widths by up to amount in total, sign +1 to add or -1 to take,
   * each column in proportion to its portion and by no more than its
   * limit. A column that reaches its limit stops, and the others share the
   * rest. The limits are used up as the width is given or taken.
   *
   * @return the width given or taken
   */
  static int distribute(int[] widths, double[] portions, int[] limits, int sign, int amount) {
    double[] w = portions.clone();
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
        for (int i = 0; i < widths.length; i++) {
          widths[i] += sign * shares[i];
          limits[i] -= shares[i];
        }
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
}
