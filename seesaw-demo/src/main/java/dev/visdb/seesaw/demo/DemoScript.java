/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.demo;

import java.util.Arrays;
import java.util.List;

/**
 * The data files and load lists in the demo's resources, by what they are
 * for. The data is the same for every server; the schema is per server, see
 * {@link DbServer#schemaResource()}. Renaming a file changes only this enum.
 * Where a file is found is decided by {@link DemoDataset}.
 */
enum DemoScript {
  SUPPLIER_DATA(      Group.SUPPLIERS_AND_PARTS, "supplier_data"),
  PART_DATA(          Group.SUPPLIERS_AND_PARTS, "part_data"),
  SUPPLIER_PART_DATA( Group.SUPPLIERS_AND_PARTS, "supplier_part_data"),
  BASE_TEST_DATA(     Group.COMPONENTS,          "base_test_data"),
  FORMATTED_TEST_DATA(Group.COMPONENTS,          "formatted_test_data"),
  /** Loads the images with H2's FILE_READ; only in the H2 dump. */
  COMPONENTS_BLOBS(   null, "components_load_blobs.sql"),
  /** H2 only, off by default; see {@code DemoDatabase}. */
  DEBUG(              null, "debug.sql"),
  /** The images and the keys they go with in base_test_data. */
  DEMO_IMAGES(        null, "demo-images.txt");

  /**
   * The data comes in two groups; {@code -d} writes an INSERT script for
   * each. The tables of a group are loaded in the order of this enum.
   */
  enum Group {
    SUPPLIERS_AND_PARTS("suppliers_and_parts"),
    COMPONENTS("components");

    private final String dirName;

    Group(String dirName) {
      this.dirName = dirName;
    }

    /** @return the directory of the group's CSV files, also used in dump names */
    String dirName() {
      return dirName;
    }

    /** @return the tables of the group, in load order */
    List<DemoScript> tables() {
      return Arrays.stream(DemoScript.values()).filter(s -> s.group == this).toList();
    }
  }

  private final Group group;
  private final String name;

  DemoScript(Group group, String name) {
    this.group = group;
    this.name = name;
  }

  /** @return the group of a table's data; null if this is not table data */
  Group group() {
    return group;
  }

  /** @return true if this is the CSV data of a table */
  boolean isTable() {
    return group != null;
  }

  /** @return the table name; only for table data */
  String table() {
    if (!isTable())
      throw new IllegalStateException(this + " is not a table");
    return name;
  }

  /**
   * @return the file name relative to the dataset,
   *         such as {@code components/base_test_data.csv}
   */
  String fileName() {
    return isTable() ? group.dirName() + "/" + name + ".csv" : name;
  }

  /** @return every table's data, in load order */
  static List<DemoScript> tables() {
    return Arrays.stream(values()).filter(DemoScript::isTable).toList();
  }
}
// vi: sw=2 ts=8
