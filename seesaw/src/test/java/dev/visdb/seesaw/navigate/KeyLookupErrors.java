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
package dev.visdb.seesaw.navigate;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Optional;

import javax.sql.RowSet;
import javax.sql.rowset.JdbcRowSet;
import javax.sql.rowset.RowSetProvider;

import dev.visdb.seesaw.SeeSaw;
import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.TableColumn;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.SsUtils;

/**
 * Cause each failure of the primary key lookup, to see its message and log.
 * It uses H2 in memory; for the Oracle cases, with a DbSupport that hides
 * the table names as Oracle's driver does. From the top directory:
 * {@snippet :
 * mvn -q -pl seesaw test-compile exec:java -Dexec.classpathScope=test \
 *     -Dexec.mainClass=dev.visdb.seesaw.navigate.KeyLookupErrors -Dexec.args=no-name
 * }
 * Without a trigger it does them all. {@link KeyLookupTest} checks them.
 */
public class KeyLookupErrors {
  private KeyLookupErrors() {}

  /** What to do to cause a failure. */
  enum Trigger {
    /** This one must be first: a DbSupport can't be taken away again. */
    NO_DBSUPPORT,
    NO_NAME,
    WRONG_NAME,
    UNKNOWN_NAME,
    SYNONYM,
    BLANK_NAME,
    TWO_NAMES,
    WRONG_SECOND_NAME,
    UNKNOWN_SECOND_NAME,
    NOT_ALL_NAMES,
    NO_LOOKUP_AND_NAME,
    MISSING_NAME,
    RENAMED_KEY,
    SAME_NAME_AS_KEY,
    BIND_SAME_NAME,
    NOT_CACHED,
    LOOKUP_FAILS,
    AMBIGUOUS,
    NO_KEY,
    EDIT_NO_KEY;

    @Override
    public String toString() {
      return name().toLowerCase().replace('_', '-');
    }
  }

  /** H2, without the table names, like Oracle. */
  static class NoTableNames extends H2DbSupport {
    NoTableNames(Connection conn) {
      super(conn);
    }

    @Override
    public boolean reportsTableNames() {
      return false;
    }

    @Override
    public Optional<TableColumn> tableColumn(ResultSetMetaData md, int column) {
      throw new AssertionError("not used if reportsTableNames is false");
    }
  }

  /** H2, without the schemas, like a CachedRowSet with PostgreSQL. */
  static class NoSchemas extends H2DbSupport {
    NoSchemas(Connection conn) {
      super(conn);
    }

    @Override
    public Optional<TableColumn> tableColumn(ResultSetMetaData md, int column)
        throws SQLException {
      return super.tableColumn(md, column)
          .map(tc -> new TableColumn(tc.catalog(), null, tc.table(), tc.column()));
    }
  }

  static final String JOIN
      = "SELECT p.part_id, p.part_name, o.order_id, o.line_no"
        + " FROM part_data p JOIN order_line o ON o.part_id = p.part_id";
  static final String SAME_NAME
      = "SELECT p.part_id, p.part_name, o.part_id, o.order_id, o.line_no"
        + " FROM part_data p JOIN order_line o ON o.part_id = p.part_id";

  static final String TABLES = """
      CREATE TABLE part_data (part_id INT PRIMARY KEY, part_name VARCHAR(20));
      CREATE TABLE "PartData" ("PartId" INT PRIMARY KEY, part_name VARCHAR(20));
      CREATE TABLE no_key (id INT, name VARCHAR(20));
      CREATE TABLE order_line (line_no INT, part_id INT, order_id INT, qty INT,
                               PRIMARY KEY (order_id, line_no));
      CREATE SCHEMA other;
      CREATE TABLE other.part_data (part_id INT, part_name VARCHAR(20) PRIMARY KEY);
      CREATE SCHEMA third;
      CREATE TABLE third.only_here (id INT PRIMARY KEY);
      CREATE SYNONYM part_syn FOR part_data;
      INSERT INTO part_data VALUES (1, 'bolt');
      INSERT INTO "PartData" VALUES (1, 'bolt');
      INSERT INTO no_key VALUES (1, 'nut');
      INSERT INTO other.part_data VALUES (1, 'bolt');
      INSERT INTO order_line VALUES (1, 1, 10, 5);
      """;

  /** Start with the tables above and H2's own DbSupport. */
  static void setup() throws SQLException, ClassNotFoundException {
    H2.getRowSetCleanDB(TABLES);
    Globals.setOption(DbSupport.class, new H2DbSupport(H2.getCon()));
  }

  static RowSet rowSet(String query) throws SQLException {
    JdbcRowSet rs = RowSetProvider.newFactory().createJdbcRowSet();
    rs.setUrl(H2.dbUrl());
    rs.setCommand(query);
    rs.execute();
    return rs;
  }

  /**
   * Cause the failure.
   * @throws Exception as the application would get it
   */
  static void cause(Trigger trigger) throws Exception {
    if (trigger != Trigger.NO_DBSUPPORT)
      setup();
    String parts = "SELECT * FROM part_data";
    switch (trigger) {
      case NO_DBSUPPORT -> {
        H2.getRowSetCleanDB(TABLES);
        RowsModel.create(rowSet(parts), null);
      }
      case NO_NAME -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet(parts), null);
      }
      case WRONG_NAME -> RowsModel.create(rowSet(parts), null, "part_dat");
      case UNKNOWN_NAME -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet(parts), null, "Part_Dat");
      }
      case SYNONYM -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet("SELECT * FROM part_syn"), null, "part_syn");
      }
      case BLANK_NAME -> RowsModel.create(rowSet(parts), null, " ");
      case TWO_NAMES -> {
        RowSet rs = rowSet(JOIN);
        RowsModel.create(rs, null, "part_data", "order_line");
        RowsModel.create(rs, null, "order_line", "part_data");
      }
      case WRONG_SECOND_NAME -> RowsModel.create(rowSet(JOIN), null, "part_data", "order_lin");
      case UNKNOWN_SECOND_NAME -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet(JOIN), null, "part_data", "order_lin");
      }
      case NOT_ALL_NAMES -> RowsModel.create(rowSet(JOIN), null, "part_data");
      case NO_LOOKUP_AND_NAME ->
        RowsModel.create(rowSet(parts), null, "part_data", RowsModel.NO_KEY_LOOKUP);
      case MISSING_NAME -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet(JOIN), null, "part_data");
      }
      case RENAMED_KEY -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        // Oracle gives the new name; H2 does only for a subquery.
        RowsModel.create(
            rowSet("SELECT * FROM (SELECT part_id AS k, part_name FROM part_data)"), null,
            "part_data");
      }
      case SAME_NAME_AS_KEY -> {
        Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
        RowsModel.create(rowSet(SAME_NAME), null, "part_data", "order_line");
      }
      case BIND_SAME_NAME ->
        RowsModel.create(rowSet(SAME_NAME), null).bind(new SsTextField(), "part_id");
      case NOT_CACHED -> {
        SsTextField field = new SsTextField();
        RowsModel.create(rowSet(parts), null).bind(field, "part_name");
        SsUtils.setupDefaultPrimaryKeys(field);
      }
      case LOOKUP_FAILS -> {
        RowSet rs = rowSet(parts);
        Globals.setOption(DbSupport.class, new H2DbSupport(H2.getCon()) {
          @Override
          public Optional<TableColumn> tableColumn(ResultSetMetaData md, int column)
              throws SQLException {
            throw new SQLException("Fake: the metadata can't be read");
          }
        });
        RowsModel.create(rs, null);
      }
      case AMBIGUOUS -> {
        Globals.setOption(DbSupport.class, new NoSchemas(H2.getCon()));
        RowsModel.create(rowSet(parts), null);
      }
      case NO_KEY -> RowsModel.create(rowSet("SELECT * FROM no_key"), null);
      case EDIT_NO_KEY -> {
        // JDBC alone; what the user sees is issue 140.
        try (Statement st = H2.getCon().createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                                                        ResultSet.CONCUR_UPDATABLE);
             ResultSet rs = st.executeQuery("SELECT * FROM no_key")) {
          rs.next();
          rs.updateString("name", "washer");
          rs.updateRow();
        }
      }
    }
  }

  /**
   * @param args the triggers, none for all
   */
  @SuppressWarnings({"UseOfSystemOutOrSystemErr", "CallToPrintStackTrace"})
  public static void main(String[] args) {
    if (args.length == 0)
      args = Arrays.stream(Trigger.values()).map(Trigger::toString).toArray(String[]::new);
    SeeSaw.init();
    for (String arg : args) {
      Trigger trigger = Arrays.stream(Trigger.values())
          .filter(t -> t.toString().equals(arg))
          .findAny()
          .orElse(null);
      if (trigger == null) {
        System.err.println("Unknown trigger " + arg + ", use one of "
                           + Arrays.toString(Trigger.values()));
        return;
      }
      System.err.println("\n===== " + trigger);
      try {
        cause(trigger);
        System.err.println("===== no exception");
      } catch (Exception ex) {
        System.err.println("===== the application gets " + ex);
      }
    }
  }
}
// vi: sw=2 ts=8
