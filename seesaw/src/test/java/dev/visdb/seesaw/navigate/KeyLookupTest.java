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

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import javax.sql.RowSet;
import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.JoinRowSet;
import javax.sql.rowset.RowSetProvider;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

import dev.visdb.seesaw.SsTable;
import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.KeyLookupErrors.NoSchemas;
import dev.visdb.seesaw.navigate.KeyLookupErrors.NoTableNames;
import dev.visdb.seesaw.navigate.KeyLookupErrors.Trigger;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.SsUtils;

import static dev.visdb.seesaw.navigate.KeyLookupErrors.rowSet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The primary key lookup and RowsModel's table names. The tests run on the
 * event dispatch thread, which also handles the RowSets' events.
 */
@ExtendWith(KeyLookupTest.OnEdt.class)
public class KeyLookupTest {
  /** Run each test on the event dispatch thread. */
  static class OnEdt implements InvocationInterceptor {
    @Override
    public void interceptTestMethod(Invocation<Void> invocation,
                                    ReflectiveInvocationContext<Method> invocationContext,
                                    ExtensionContext extensionContext) throws Throwable {
      Throwable[] failure = new Throwable[1];
      SwingUtilities.invokeAndWait(() -> {
        try {
          invocation.proceed();
        } catch (Throwable ex) {
          failure[0] = ex;
        }
      });
      if (failure[0] != null)
        throw failure[0];
    }
  }

  private static final String PARTS = "SELECT * FROM part_data";
  private static final String JOIN
      = "SELECT p.part_id, p.part_name, o.part_id AS line_part, o.order_id, o.line_no"
        + " FROM part_data p JOIN order_line o ON o.part_id = p.part_id";

  @BeforeAll
  static void setUpClass() {
    Util.seesawInit();
    SsUtils.isJunit();
    TestLogging.load();
  }

  @BeforeEach
  void setUp() throws Exception {
    KeyLookupErrors.setup();
  }

  @AfterAll
  static void tearDownClass() throws Exception {
    H2.clean();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  private static void hideTableNames() throws Exception {
    Globals.setOption(DbSupport.class, new NoTableNames(H2.getCon()));
  }

  /** The labels of the columns whose field is disabled. */
  private static List<String> keys(RowsModel model) throws SQLException {
    List<String> keys = new ArrayList<>();
    var md = model.getRowSet().getMetaData();
    for (int i = 1; i <= md.getColumnCount(); i++) {
      SsTextField field = new SsTextField();
      model.bind(field, md.getColumnLabel(i));
      if (!field.isEnabled())
        keys.add(md.getColumnLabel(i));
    }
    return keys;
  }

  /** The messages logged at this level or above. */
  private static List<String> logged(Level level, ThrowingRunnable run) throws Exception {
    List<String> messages = new ArrayList<>();
    Handler handler = new Handler() {
      @Override
      public void publish(LogRecord record) {
        if (record.getLevel().intValue() >= level.intValue())
          messages.add(record.getMessage());
      }

      @Override
      public void flush() {}

      @Override
      public void close() {}
    };
    Logger root = Logger.getLogger("dev.visdb.seesaw");
    Level old = root.getLevel();
    root.setLevel(level);
    root.addHandler(handler);
    try {
      run.run();
    } finally {
      root.removeHandler(handler);
      root.setLevel(old);
    }
    return messages;
  }

  private interface ThrowingRunnable {
    void run() throws Exception;
  }

  private static CachedRowSet cached(String query) throws SQLException {
    CachedRowSet rs = RowSetProvider.newFactory().createCachedRowSet();
    rs.setUrl(H2.dbUrl());
    rs.setCommand(query);
    rs.execute();
    return rs;
  }

  @Test
  void findsTheKeyWithoutAName() throws Exception {
    assertThat(keys(RowsModel.create(rowSet(PARTS), null))).containsExactly("PART_ID");
    assertThat(keys(RowsModel.create(rowSet("SELECT * FROM no_key"), null))).isEmpty();
    assertThat(keys(RowsModel.create(rowSet("SELECT COUNT(*) AS n FROM part_data"), null)))
        .isEmpty();
    assertThat(keys(RowsModel.create(rowSet("SELECT * FROM other.part_data"), null)))
        .containsExactly("PART_NAME");
  }

  @Test
  void findsARenamedKey() throws Exception {
    RowSet rs = rowSet("SELECT part_id AS k, part_name AS part_id FROM part_data");
    assertThat(keys(RowsModel.create(rs, null))).containsExactly("K");
  }

  @Test
  void joinHasTheKeysOfBothTables() throws Exception {
    assertThat(keys(RowsModel.create(rowSet(JOIN), null)))
        .containsExactly("PART_ID", "ORDER_ID", "LINE_NO");
  }

  @Test
  void joinWithNamesHasTheKeysOfBothTables() throws Exception {
    assertThat(keys(RowsModel.create(rowSet(JOIN), null, "part_data", "public.order_line")))
        .containsExactly("PART_ID", "ORDER_ID", "LINE_NO");
    for (String name : List.of("part_data", "public.order_line"))
      assertThatThrownBy(() -> RowsModel.create(rowSet(JOIN), null, name))
          .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not named");
  }

  @Test
  void theFirstNamedTablesKeyIsTheTableKey() throws Exception {
    RowSet rs = rowSet(JOIN);
    RowsModel.create(rs, null, "order_line", "part_data");
    assertThat(RowSetState.getPrimaryKeyColumns(rs)).containsExactly(4, 5);
    assertThat(RowSetState.getTableNames(rs)).containsExactly("order_line", "part_data");
    rs = rowSet(JOIN);
    RowsModel.create(rs, null, "part_data", "order_line");
    assertThat(RowSetState.getPrimaryKeyColumns(rs)).containsExactly(1);
  }

  @Test
  void aTableWithoutAColumnInTheResult() throws Exception {
    String query = "SELECT p.* FROM part_data p JOIN order_line o ON o.part_id = p.part_id";
    assertThat(keys(RowsModel.create(rowSet(query), null, "part_data")))
        .containsExactly("PART_ID");
    assertThrows(IllegalArgumentException.class,
                 () -> RowsModel.create(rowSet(query), null, "part_data", "order_line"));
  }

  /** H2 reports the subquery's alias as the table. */
  @Test
  void aSubqueryIsNotCompared() throws Exception {
    String query = "SELECT x.part_id, o.order_id, o.line_no FROM (SELECT * FROM part_data) x"
                   + " JOIN order_line o ON o.part_id = x.part_id";
    assertThat(keys(RowsModel.create(rowSet(query), null, "part_data", "order_line")))
        .containsExactly("ORDER_ID", "LINE_NO");
    assertThatThrownBy(() -> RowsModel.create(rowSet(query), null, "part_dat", "order_line"))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not found");
    assertThatThrownBy(() -> RowsModel.create(rowSet(query), null, "part_data"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("[PUBLIC.ORDER_LINE], which is not named");
  }

  @Test
  void aViewIsNamedLikeATable() throws Exception {
    H2.getCon().createStatement().execute("CREATE VIEW part_view AS SELECT * FROM part_data");
    String query = "SELECT * FROM part_view";
    assertThat(keys(RowsModel.create(rowSet(query), null, "part_view"))).isEmpty();
    hideTableNames();
    assertThat(keys(RowsModel.create(rowSet(query), null, "part_view"))).isEmpty();
  }

  @Test
  void withoutTableNamesTheNamedTablesKeys() throws Exception {
    hideTableNames();
    RowsModel[] model = new RowsModel[1];
    String query = "SELECT p.part_id, p.part_name, o.order_id, o.line_no"
                   + " FROM part_data p JOIN order_line o ON o.part_id = p.part_id";
    assertThat(logged(Level.WARNING, () -> model[0] = RowsModel.create(
        rowSet(query), null, "part_data", "order_line"))).isEmpty();
    assertThat(keys(model[0])).containsExactly("PART_ID", "ORDER_ID", "LINE_NO");
  }

  /** The same name twice is right if it's in both keys. */
  @Test
  void aNameInTwoKeysIsNotAWarning() throws Exception {
    H2.getCon().createStatement().execute("CREATE TABLE orders (order_id INT PRIMARY KEY)");
    hideTableNames();
    assertThat(logged(Level.WARNING, () -> RowsModel.create(
        rowSet("SELECT o.order_id, l.order_id, l.line_no FROM orders o"
               + " JOIN order_line l ON l.order_id = o.order_id"),
        null, "orders", "order_line"))).isEmpty();
  }

  @Test
  void aMatchingNameIsAccepted() throws Exception {
    for (String name : List.of("part_data", "PART_DATA", "public.part_data"))
      assertThat(keys(RowsModel.create(rowSet(PARTS), null, name))).containsExactly("PART_ID");
    RowSet mixed = rowSet("SELECT * FROM \"PartData\"");
    assertThat(keys(RowsModel.create(mixed, null, "PartData"))).containsExactly("PartId");
    assertThrows(IllegalArgumentException.class,
                 () -> RowsModel.create(rowSet(PARTS), null, "other.part_data"));
  }

  @Test
  void withoutTableNamesTheNameFindsTheKey() throws Exception {
    hideTableNames();
    for (String name : List.of("part_data", "PART_DATA", "public.part_data"))
      assertThat(keys(RowsModel.create(rowSet(PARTS), null, name))).containsExactly("PART_ID");
    assertThat(keys(RowsModel.create(rowSet("SELECT * FROM \"PartData\""), null, "PartData")))
        .containsExactly("PartId");
    assertThat(keys(RowsModel.create(rowSet("SELECT * FROM other.part_data"), null,
                                     "other.part_data")))
        .containsExactly("PART_NAME");
  }

  /** The gaps described in RowsModel.create. */
  @Test
  void withoutTableNamesTheKeyIsMatchedByColumnName() throws Exception {
    hideTableNames();
    String sameName = "SELECT p.part_id, o.part_id AS part_id2 FROM part_data p"
                      + " JOIN order_line o ON o.part_id = p.part_id";
    // H2's column name is the table's, not the label, so both match.
    assertThat(keys(RowsModel.create(rowSet(sameName), null, "part_data")))
        .containsExactly("PART_ID", "PART_ID2");
  }

  @Test
  void noKeyLookup() throws Exception {
    assertThat(keys(RowsModel.create(rowSet(PARTS), null, RowsModel.NO_KEY_LOOKUP))).isEmpty();
    hideTableNames();
    RowSet rs = rowSet("SELECT COUNT(*) AS n FROM part_data");
    assertThat(keys(RowsModel.create(rs, null, RowsModel.NO_KEY_LOOKUP))).isEmpty();
    assertThat(RowSetState.getTableNames(rs)).isEmpty();
  }

  @Test
  void theNameBelongsToTheRowSet() throws Exception {
    hideTableNames();
    RowSet rs = rowSet(PARTS);
    RowsModel first = RowsModel.create(rs, null, "part_data");
    assertThat(SsUtils.tableName(rs)).isEqualTo("part_data");
    assertThat(keys(RowsModel.create(rs, null))).containsExactly("PART_ID");
    first.setRowSet(null);
    first.setRowSet(rs);
    assertThat(first.getRowSet()).isSameAs(rs);
  }

  @Test
  void setRowSetFailureKeepsTheRowSet() throws Exception {
    hideTableNames();
    RowSet rs = rowSet(PARTS);
    RowsModel model = RowsModel.create(rs, null, "part_data");
    RowSet rs2 = rowSet(PARTS);
    assertThrows(IllegalArgumentException.class, () -> model.setRowSet(rs2));
    assertThrows(IllegalArgumentException.class, () -> model.setRowSet(rs2, null, "part_dat"));
    assertThat(model.getRowSet()).isSameAs(rs);
    // The bad name wasn't kept.
    assertThat(model.setRowSet(rs2, null, "part_data")).isTrue();
    assertThat(model.getRowSet()).isSameAs(rs2);
  }

  @Test
  void aFailedCreateLeavesNoModel() throws Exception {
    RowSet rs = rowSet(PARTS);
    assertThrows(IllegalArgumentException.class, () -> RowsModel.create(rs, null, "part_dat"));
    assertThat(RowsModel.getActiveRowModels(rs)).isEmpty();
    assertThat(RowSetState.getTableNames(rs)).isEmpty();
  }

  @Test
  void theOlderMethodsThrowWithoutTableNames() throws Exception {
    hideTableNames();
    SsTable table = new SsTable();
    for (ThrowingRunnable run : List.<ThrowingRunnable>of(
        () -> RowsModel.create(rowSet(PARTS)),
        () -> new SsTextField().bind(rowSet(PARTS), "part_id"),
        () -> SsUtils.findRowsModel(rowSet(PARTS)),
        () -> table.setRowSet(rowSet(PARTS)))) {
      assertThatThrownBy(run::run).isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("RowsModel.create(rowSet, dbOps, tableNames...)");
    }
  }

  @Test
  void theLookupIsInCreateAndCached() throws Exception {
    RowSet[] rs = {rowSet(PARTS)};
    RowsModel[] model = new RowsModel[1];
    assertThat(keyLogs(() -> model[0] = RowsModel.create(rs[0], null)))
        .singleElement().asString().contains("PUBLIC.PART_DATA, key [PART_ID]");
    assertThat(keyLogs(() -> {
      keys(model[0]);
      RowsModel.create(rs[0], null);
      rs[0].execute(); // the same command
      keys(RowsModel.create(rs[0], null));
    })).isEmpty();
  }

  private static List<String> keyLogs(ThrowingRunnable run) throws Exception {
    return logged(Level.INFO, run).stream().filter(s -> s.startsWith("Primary key for")).toList();
  }

  @Test
  void aNewCommandIsLookedUpAgain() throws Exception {
    RowSet rs = rowSet(PARTS);
    RowsModel model = RowsModel.create(rs, null);
    assertThat(keys(model)).containsExactly("PART_ID");
    rs.setCommand("SELECT qty, line_no FROM order_line");
    rs.execute();
    assertThat(keys(RowsModel.create(rs, null))).containsExactly("LINE_NO");
  }

  @Test
  void severalSchemas() throws Exception {
    Globals.setOption(DbSupport.class, new NoSchemas(H2.getCon()));
    RowsModel[] model = new RowsModel[1];
    List<String> warnings = logged(
        Level.WARNING, () -> model[0] = RowsModel.create(rowSet(PARTS), null));
    assertThat(warnings).singleElement().asString()
        .contains("PART_DATA", "several schemas", "OTHER", "current schema, \"PUBLIC\"");
    assertThat(keys(model[0])).containsExactly("PART_ID");

    // The schema says which.
    assertThat(logged(Level.WARNING, () -> model[0] = RowsModel.create(
        rowSet("SELECT * FROM other.part_data"), null, "other.part_data"))).isEmpty();
    assertThat(keys(model[0])).containsExactly("PART_NAME");
    // Only one schema has it, not the current one.
    assertThat(keys(RowsModel.create(rowSet("SELECT * FROM third.only_here"), null)))
        .containsExactly("ID");

    H2.getCon().setSchema("THIRD");
    try {
      assertThat(logged(Level.WARNING, () -> model[0] = RowsModel.create(
          rowSet("SELECT * FROM other.part_data"), null))).singleElement().asString()
          .contains("can be edited");
      assertThat(keys(model[0])).isEmpty();
    } finally {
      H2.getCon().setSchema("PUBLIC");
    }
  }

  @Test
  void aTableNameIsNotAPattern() throws Exception {
    H2.getCon().createStatement().execute("CREATE TABLE other.partxdata (id INT PRIMARY KEY);"
                                          + "CREATE TABLE a_b (id INT PRIMARY KEY);"
                                          + "CREATE TABLE other.axb (id INT PRIMARY KEY)");
    Globals.setOption(DbSupport.class, new NoSchemas(H2.getCon()));
    assertThat(logged(Level.WARNING, () -> RowsModel.create(rowSet("SELECT * FROM a_b"), null)))
        .isEmpty();
  }

  @Test
  void cachedRowSetKeyColumns() throws Exception {
    CachedRowSet rs = cached("SELECT line_no, qty, order_id FROM order_line");
    RowsModel.create(rs, null).bind(new SsTextField(), "qty");
    assertThat(rs.getKeyColumns()).containsExactly(3, 1); // The key's order.

    // Part of the key, or no key.
    for (String query : List.of("SELECT line_no, qty FROM order_line",
                                "SELECT name, id FROM no_key")) {
      rs = cached(query);
      RowsModel.create(rs, null).bind(new SsTextField(), rs.getMetaData().getColumnName(2));
      assertThat(rs.getKeyColumns()).isEmpty();
    }
  }

  @Test
  void setupDefaultPrimaryKeysRefuses() throws Exception {
    assertThatThrownBy(() -> SsUtils.setupDefaultPrimaryKeys(new SsTextField()))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("is null");

    JoinRowSet join = RowSetProvider.newFactory().createJoinRowSet();
    join.addRowSet(cached("SELECT part_id, part_name FROM part_data"), 1);
    join.addRowSet(cached("SELECT part_id, qty FROM order_line"), 1);
    SsTextField field = new SsTextField();
    RowsModel.create(join, null).bind(field, "qty"); // finishBind skips it.
    assertThatThrownBy(() -> SsUtils.setupDefaultPrimaryKeys(field))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JoinRowSet");
  }

  @Test
  void aRowSetThatIsNotExecuted() throws Exception {
    RowSet rs = RowSetProvider.newFactory().createJdbcRowSet();
    rs.setUrl(H2.dbUrl());
    rs.setCommand(PARTS);
    RowSetState.setupKeys(rs, List.of("part_data")); // As in create; it's looked up later.
    assertThrows(IllegalStateException.class, () -> RowSetState.getPrimaryKeyColumns(rs));
    rs.execute();
    assertThat(RowSetState.getPrimaryKeyColumns(rs)).containsExactly(1);
  }

  @Test
  void everyErrorHasItsMessage() throws Exception {
    for (Trigger trigger : Trigger.values()) {
      switch (trigger) {
        case NO_DBSUPPORT -> {} // See below.
        case NO_NAME -> check(trigger, "doesn't report which table", "NO_KEY_LOOKUP");
        case WRONG_NAME -> check(trigger, "\"part_dat\" is not a table in the query",
                                 "PUBLIC.PART_DATA");
        case UNKNOWN_NAME -> check(trigger, "\"Part_Dat\" not found", "[PUBLIC]",
                                   "[PART_DAT, Part_Dat]");
        case SYNONYM -> check(trigger, "\"part_syn\" is a synonym", "OWNER.TABLE");
        case BLANK_NAME -> check(trigger, "null or blank");
        case TWO_NAMES -> check(trigger, "already has the table names [part_data, order_line]",
                                "[order_line, part_data]");
        case WRONG_SECOND_NAME -> check(trigger, "\"order_lin\" is not a table in the query",
                                        "[PUBLIC.PART_DATA, PUBLIC.ORDER_LINE]");
        case UNKNOWN_SECOND_NAME -> check(trigger, "\"order_lin\" not found");
        case NOT_ALL_NAMES -> check(trigger, "[PUBLIC.ORDER_LINE], which is not named");
        case NO_LOOKUP_AND_NAME -> check(trigger, "Give NO_KEY_LOOKUP alone");
        case MISSING_NAME -> checkWarnings(
            trigger, "Columns [ORDER_ID, LINE_NO] are not in [PUBLIC.PART_DATA]");
        case RENAMED_KEY -> checkWarnings(
            trigger, "Columns [K] are not in [PUBLIC.PART_DATA]",
            "The key columns [PART_ID] of PUBLIC.PART_DATA are not in the query");
        case SAME_NAME_AS_KEY -> checkWarnings(trigger, "2 columns are named \"PART_ID\"");
        case BIND_SAME_NAME -> checkWarnings(
            trigger, "2 columns named \"part_id\", columns [1, 3]. The field uses column 1");
        case NOT_CACHED -> check(trigger, "only for a CachedRowSet", "JdbcRowSet");
        case LOOKUP_FAILS -> check(trigger, "Fake: the metadata can't be read");
        case AMBIGUOUS -> assertThat(logged(Level.WARNING, () -> KeyLookupErrors.cause(trigger)))
            .singleElement().asString().contains("several schemas", "Query: ", "https://");
        case NO_KEY -> assertThat(keyLogs(() -> KeyLookupErrors.cause(trigger)))
            .singleElement().asString().contains("PUBLIC.NO_KEY, no key");
        case EDIT_NO_KEY -> assertThrows(SQLException.class,
                                         () -> KeyLookupErrors.cause(trigger));
      }
    }
    assertThrows(IllegalArgumentException.class, () -> RowsModel.create(null, null, "x"));
    for (String bad : List.of("a.b.c", ".part_data", "part_data."))
      assertThrows(IllegalArgumentException.class,
                   () -> RowsModel.create(rowSet(PARTS), null, bad));
  }

  /** These warnings, in this order, and no others. */
  private static void checkWarnings(Trigger trigger, String... parts) throws Exception {
    List<String> warnings = logged(Level.WARNING, () -> KeyLookupErrors.cause(trigger));
    assertThat(warnings).hasSameSizeAs(parts);
    for (int i = 0; i < parts.length; i++)
      assertThat(warnings.get(i)).contains(parts[i], "Query: ", "https://");
  }

  /** The exception's message is also logged, once, as an ERROR. */
  private static void check(Trigger trigger, String... parts) throws Exception {
    Class<? extends Exception> type = trigger == Trigger.LOOKUP_FAILS
                                      ? IllegalStateException.class
                                      : IllegalArgumentException.class;
    Exception[] ex = new Exception[1];
    List<String> errors = logged(Level.SEVERE, () -> ex[0] = assertThrows(
        type, () -> KeyLookupErrors.cause(trigger), trigger.toString()));
    assertThat(ex[0]).hasMessageContainingAll(parts).hasMessageContainingAll("Query: ",
                                                                             "https://");
    assertThat(errors).containsExactly(ex[0].getMessage());
  }

  @Test
  void noDbSupport() throws Exception {
    // An application can't take the DbSupport away, so this needs a trick.
    Field field = SsUtils.class.getDeclaredField("dbSupport");
    field.setAccessible(true);
    Object old = field.get(null);
    field.set(null, null);
    try {
      for (int i = 0; i < 2; i++) {
        assertThatThrownBy(() -> KeyLookupErrors.cause(Trigger.NO_DBSUPPORT))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DbSupportFactory.setDbSupportGlobalOption(connection)");
      }
      RowsModel.create(null, null); // Doesn't need it.
    } finally {
      field.set(null, old);
    }
  }

  /** H2 is as assumed here. */
  @Test
  void h2StoresUpperCase() throws Exception {
    DatabaseMetaData dbmd = H2.getCon().getMetaData();
    assertThat(dbmd.storesUpperCaseIdentifiers()).isTrue();
    assertThat(new H2DbSupport(H2.getCon()).reportsTableNames()).isTrue();
  }
}
// vi: sw=2 ts=8
