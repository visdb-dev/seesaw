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

import org.junit.jupiter.api.Test;

import static dev.visdb.seesaw.ColumnLayout.distribute;
import static dev.visdb.seesaw.ColumnLayout.dragWidths;
import static dev.visdb.seesaw.ColumnLayout.naturalAfterDrag;
import static dev.visdb.seesaw.ColumnLayout.weightedWidths;
import static org.assertj.core.api.Assertions.assertThat;

/** The column layout arithmetic, on arrays, without a table. */
public class ColumnLayoutTest {
  private static int[] a(int... v) {
    return v;
  }

  private static double[] d(double... v) {
    return v;
  }

  private static int[] all(int n, int value) {
    int[] r = new int[n];
    java.util.Arrays.fill(r, value);
    return r;
  }

  @Test
  void testDistribute() {
    int[] w = a(10, 10, 10);
    assertThat(distribute(w, d(1, 1, 2), a(100, 100, 100), +1, 8)).isEqualTo(8);
    assertThat(w).containsExactly(12, 12, 14);
    // The first column stops at its limit; the others share the rest.
    w = a(10, 10, 10);
    assertThat(distribute(w, d(1, 1, 2), a(1, 100, 100), +1, 8)).isEqualTo(8);
    assertThat(w).containsExactly(11, 12, 15);
    // Taking more than the limits allow takes what they allow.
    w = a(10, 10);
    assertThat(distribute(w, d(1, 1), a(2, 3), -1, 10)).isEqualTo(5);
    assertThat(w).containsExactly(8, 7);
  }

  private static final int[] START = a(100, 150, 80, 60);
  private static final int[] NATURAL = a(100, 100, 60, 60);
  private static final int[] MIN = all(4, 15);
  private static final int[] MAX = all(4, 1000);

  @Test
  void testDragWider() {
    // The width beyond natural first, in proportion: 50 and 20 for 30.
    assertThat(dragWidths(0, 130, START, NATURAL, MIN, MAX, d(1, 1, 0, 0)))
        .containsExactly(130, 129, 71, 60);
    // Then below natural, in proportion to the room down to the minimum.
    assertThat(dragWidths(0, 200, START, NATURAL, MIN, MAX, d(1, 1, 0, 0)))
        .containsExactly(200, 85, 53, 52);
    // The dragged column gets only what the others can give.
    assertThat(dragWidths(0, 1000, START, NATURAL, MIN, MAX, d(1, 1, 0, 0)))
        .containsExactly(345, 15, 15, 15);
  }

  @Test
  void testDragNarrower() {
    // By weight to the columns to the right.
    assertThat(dragWidths(0, 70, START, NATURAL, MIN, MAX, d(1, 1, 0, 0)))
        .containsExactly(70, 180, 80, 60);
    // No weight to the right: equal shares.
    assertThat(dragWidths(0, 70, START, NATURAL, MIN, MAX, d(1, 0, 0, 0)))
        .containsExactly(70, 160, 90, 70);
    // What the others can't take, the dragged column keeps.
    assertThat(dragWidths(0, 70, START, NATURAL, MIN, a(1000, 155, 1000, 1000), d(1, 1, 0, 0)))
        .containsExactly(95, 155, 80, 60);
  }

  @Test
  void testNaturalAfterDrag() {
    // Wider: the dragged column's width; the others keep theirs.
    assertThat(naturalAfterDrag(0, START, NATURAL, a(130, 129, 71, 60)))
        .containsExactly(130, 100, 60, 60);
    // Columns squeezed below natural take that as their natural width.
    assertThat(naturalAfterDrag(0, START, NATURAL, a(200, 85, 53, 52)))
        .containsExactly(200, 85, 53, 52);
    // Narrower, below natural: lowered.
    assertThat(naturalAfterDrag(0, START, NATURAL, a(70, 180, 80, 60)))
        .containsExactly(70, 100, 60, 60);
    // Narrower, still above natural: never raised.
    assertThat(naturalAfterDrag(1, START, NATURAL, a(100, 120, 110, 60)))
        .containsExactly(100, 100, 60, 60);
  }

  @Test
  void testWeightedWider() {
    int[] natural = a(100, 100, 50);
    int[] min = all(3, 15);
    int[] max = all(3, 1000);
    assertThat(weightedWidths(361, natural, natural, min, max, d(1, 0.1, 0)))
        .containsExactly(201, 110, 50);
    // No weights: equal shares.
    assertThat(weightedWidths(400, natural, natural, min, max, d(0, 0, 0)))
        .containsExactly(150, 150, 100);
    // A base below a natural width: start from the natural widths.
    assertThat(weightedWidths(300, a(90, 150, 50), natural, min, max, d(1, 1, 0)))
        .containsExactly(125, 125, 50);
  }

  @Test
  void testWeightedNarrower() {
    int[] natural = a(100, 100, 50);
    int[] min = all(3, 15);
    int[] max = all(3, 1000);
    // By weight from the width beyond natural.
    assertThat(weightedWidths(311, a(201, 110, 50), natural, min, max, d(1, 0.1, 0)))
        .containsExactly(156, 105, 50);
    assertThat(weightedWidths(250, a(201, 110, 50), natural, min, max, d(1, 0.1, 0)))
        .containsExactly(100, 100, 50);
    // Then in proportion to the width beyond natural, weight or not.
    assertThat(weightedWidths(280, a(150, 150, 50), natural, min, max, d(1, 0, 0)))
        .containsExactly(100, 130, 50);
    // Narrower than the natural widths: JTable lays it out.
    assertThat(weightedWidths(220, a(201, 110, 50), natural, min, max, d(1, 0.1, 0))).isNull();
  }
}
