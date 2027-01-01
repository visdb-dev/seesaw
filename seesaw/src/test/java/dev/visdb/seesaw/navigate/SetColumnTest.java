/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2027 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.navigate;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

import javax.sql.RowSet;
import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.SqlRunnable;
import dev.visdb.seesaw.datasources.products.DbOpsBase;
import dev.visdb.seesaw.formatting.SsIntegerField;
import dev.visdb.seesaw.mock.H2;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link RowsModel#setColumn(String, Object)}: set a column, with or without
 * a component, in the current row or a new one. Issue 142.
 */
public class SetColumnTest extends FormTest {
  private static final String SELECT = "SELECT * FROM set_test ORDER BY 1, 2";
  private SsTextField name;

  /** A form with only the name; preInsert runs after the fields are cleaned. */
  private void create(SqlRunnable preInsert) throws Exception {
    edt(() -> {
      RowSet rs = H2.getRowSet("SELECT 1");
      rs.setCommand(SELECT);
      rs.execute();
      JPanel panel = new JPanel();
      name = new SsTextField();
      panel.add(name);
      rowsModel = RowsModel.create(rs, new DbOpsBase(panel) {
        @Override
        public void performPreInsertOps() {
          super.performPreInsertOps();
          try {
            preInsert.run();
          } catch (SQLException ex) {
            throw new AssertionError(ex);
          }
        }
      });
      rowsModel.bind(name, "name");
    });
  }

  private static void createTable() throws Exception {
    sql("DROP TABLE IF EXISTS set_test",
        "CREATE TABLE set_test(grp INT, id INT, name VARCHAR(9), cnt INT, PRIMARY KEY(grp, id))",
        "INSERT INTO set_test VALUES(1, 1, 'a', 5)");
  }

  /**
   * The key of a new row has no component; 0 and a String work too.
   * @throws Exception
   */
  @Test
  public void testKeyNotDisplayed() throws Exception {
    createTable();
    create(() -> {
      rowsModel.setColumn("grp", "7");
      rowsModel.setColumn("id", 0);
    });
    action(RowsAction.ACT_ADD);
    edt(() -> {
      assertEquals(7, rowsModel.getUndoRow().fetchCurrentChange(
                          RSC.getEx(rowsModel, "grp")).value());
      name.setText("new");
    });
    action(RowsAction.ACT_COMMIT);
    assertEquals("1,1,a,5;7,0,new,null;", query(SELECT));
  }

  /**
   * A component that's bound to the column shows the value, once it's set by
   * the application and not as if the component changed it.
   * @throws Exception
   */
  @Test
  public void testKeyDisplayed() throws Exception {
    createTable();
    create(() -> {
      rowsModel.setColumn("grp", 7);
      rowsModel.setColumn("id", 8);
      rowsModel.setColumn("name", "preset");
    });
    SsIntegerField[] id = new SsIntegerField[1];
    edt(() -> {
      id[0] = new SsIntegerField();
      name.getParent().add(id[0]);
      rowsModel.bind(id[0], "id");
    });
    action(RowsAction.ACT_ADD);
    edt(() -> {
      assertEquals("8", id[0].getText());
      assertEquals("preset", name.getText());
      assertTrue(id[0].allValidate().isValid());
    });
    action(RowsAction.ACT_COMMIT);
    assertEquals("1,1,a,5;7,8,preset,null;", query(SELECT));
  }

  /**
   * In an existing row: the row can be committed or reverted, and the user
   * can undo it, back to what was typed.
   * @throws Exception
   */
  @Test
  public void testCurrentRow() throws Exception {
    createTable();
    create(() -> {});
    edt(() -> {
      assertFalse(rowsModel.getAction(RowsAction.ACT_COMMIT).isEnabled());
      rowsModel.setColumn("cnt", 6);
    });
    edt(() -> assertTrue(rowsModel.getAction(RowsAction.ACT_COMMIT).isEnabled()));
    action(RowsAction.ACT_REVERT);
    assertEquals("1,1,a,5;", query(SELECT));

    edt(() -> {
      name.setText("typed");
    });
    edt(() -> {
      rowsModel.setColumn("name", "set");
      rowsModel.setColumn("cnt", 7);
      assertEquals("set", name.getText());
      UndoRedo.undoRedo(name, UndoRedo.UNDO);
    });
    edt(() -> assertEquals("typed", name.getText()));
    edt(() -> UndoRedo.undoRedo(name, UndoRedo.REDO));
    edt(() -> assertEquals("set", name.getText()));
    action(RowsAction.ACT_COMMIT);
    assertEquals("1,1,set,7;", query(SELECT));
  }

  /**
   * Values of several types, and null.
   * @throws Exception
   */
  @Test
  public void testTypes() throws Exception {
    sql("DROP TABLE IF EXISTS set_test",
        "CREATE TABLE set_test(id UUID PRIMARY KEY, name VARCHAR(9), d DATE, n DECIMAL(5,2),"
            + " ar INT ARRAY, nul INT)");
    UUID uuid = UUID.randomUUID();
    Array array = H2.getCon().createArrayOf("INTEGER", new Object[] {1, 2});
    create(() -> {
      rowsModel.setColumn("id", uuid);
      rowsModel.setColumn("d", LocalDate.of(2020, 2, 3));
      rowsModel.setColumn("n", new BigDecimal("1.25"));
      rowsModel.setColumn("ar", array);
      rowsModel.setColumn("nul", null);
    });
    action(RowsAction.ACT_ADD);
    edt(() -> name.setText("new"));
    action(RowsAction.ACT_COMMIT);
    assertEquals(uuid + ",new,2020-02-03,1.25,[1, 2],null;", query(SELECT));
  }

  /**
   * An error is an exception; the column isn't changed, and the row can
   * still be committed.
   * @throws Exception
   */
  @Test
  public void testErrors() throws Exception {
    createTable();
    create(() -> {});
    edt(() -> {
      assertThrows(SQLException.class, () -> rowsModel.setColumn("nope", 1));
      assertThrows(SQLException.class, () -> rowsModel.setColumn("cnt", "x"));
      assertThrows(SQLException.class, () -> rowsModel.setColumn("id", null));
      rowsModel.setColumn("name", "ok");
    });
    action(RowsAction.ACT_COMMIT);
    assertEquals("1,1,ok,5;", query(SELECT));

    sql("DELETE FROM set_test");
    edt(() -> {
      rowsModel.getRowSet().execute();
      assertThrows(IllegalStateException.class, () -> rowsModel.setColumn("cnt", 1));
    });
  }
}
