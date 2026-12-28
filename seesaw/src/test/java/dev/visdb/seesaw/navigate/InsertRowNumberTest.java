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

import java.awt.EventQueue;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import javax.sql.RowSet;
import javax.sql.RowSetEvent;
import javax.sql.RowSetListener;
import javax.swing.JPanel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.datasources.products.DbOpsBase;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.TestLogging;
import dev.visdb.seesaw.mock.TinyRS;
import dev.visdb.seesaw.mock.Util;

import static dev.visdb.seesaw.utils.SsUtils.isJunit;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The row number while on the insert row. After moveToInsertRow(),
 * PostgreSQL's getRow() returns 0; the other drivers' return the row that was
 * current. Issue 155.
 */
public class InsertRowNumberTest {
  private final Logger rowsModelLogger = Logger.getLogger("dev.visdb.seesaw.navigate");
  private final List<String> errors = new CopyOnWriteArrayList<>();
  private final Handler handler = new Handler() {
    @Override
    public void publish(LogRecord r) {
      if (r.getLevel().intValue() >= Level.SEVERE.intValue())
        errors.add(r.getMessage());
    }
    @Override
    public void flush() {}
    @Override
    public void close() {}
  };

  /** @throws Exception */
  @BeforeAll
  public static void setUpClass() throws Exception {
    Util.seesawInit();
    isJunit(); // Make sure it's set; when using invokeLater, can be missed.
    TestLogging.load();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  /** Collect the errors that are logged. */
  @BeforeEach
  public void setUp() {
    rowsModelLogger.addHandler(handler);
  }

  /** Stop collecting. */
  @AfterEach
  public void tearDown() {
    rowsModelLogger.removeHandler(handler);
  }

  /** A RowSet whose getRow() is 0 on the insert row, like PostgreSQL's. */
  private static RowSet zeroOnInsertRow(RowSet rs) {
    boolean[] onInsertRow = {false};
    Map<Object, RowSetListener> listeners = new HashMap<>();
    return (RowSet)Proxy.newProxyInstance(
        InsertRowNumberTest.class.getClassLoader(), new Class<?>[] {RowSet.class}, (p, m, a) -> {
          switch (m.getName()) {
            case "hashCode" -> { return System.identityHashCode(p); }
            case "equals" -> { return p == a[0]; }
            case "getRow" -> {
              if (onInsertRow[0])
                return 0;
            }
            case "addRowSetListener" -> {
              // The events must come from the stand-in.
              RowSetListener l = asIfFrom((RowSet)p, (RowSetListener)a[0]);
              listeners.put(a[0], l);
              rs.addRowSetListener(l);
              return null;
            }
            case "removeRowSetListener" -> {
              rs.removeRowSetListener(listeners.remove(a[0]));
              return null;
            }
            default -> {}
          }
          try {
            Object result = m.invoke(rs, a);
            switch (m.getName()) {
              case "moveToInsertRow" -> onInsertRow[0] = true;
              case "moveToCurrentRow", "execute" -> onInsertRow[0] = false;
              default -> {}
            }
            return result;
          } catch (InvocationTargetException ex) {
            throw ex.getCause();
          }
        });
  }

  private static RowSetListener asIfFrom(RowSet source, RowSetListener l) {
    return new RowSetListener() {
      @Override
      public void rowSetChanged(RowSetEvent ev) {
        l.rowSetChanged(new RowSetEvent(source));
      }
      @Override
      public void rowChanged(RowSetEvent ev) {
        l.rowChanged(new RowSetEvent(source));
      }
      @Override
      public void cursorMoved(RowSetEvent ev) {
        l.cursorMoved(new RowSetEvent(source));
      }
    };
  }

  /** Run in the EDT, then let whatever that queued finish. */
  private static void edt(EQ.DBRunnable r) throws Exception {
    Throwable[] thrown = new Throwable[1];
    EventQueue.invokeAndWait(() -> {
      try {
        r.run();
      } catch (Throwable ex) {
        thrown[0] = ex;
      }
    });
    if (thrown[0] != null)
      throw new AssertionError(thrown[0].getMessage(), thrown[0]);
    EventQueue.invokeAndWait(() -> {});
  }

  /**
   * On the insert row the row number is the row before Add, whatever the
   * driver says.
   * @param zero true if the driver's getRow() is 0 on the insert row
   * @throws Exception
   */
  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  public void testRowNumberOnInsertRow(boolean zero) throws Exception {
    H2.clean();
    RowSet h2 = H2.createSimpleSupplierData(7, 5);
    RowSet rs = zero ? zeroOnInsertRow(h2) : h2;
    RowsModel[] model = new RowsModel[1];
    SsTextField name = new SsTextField();
    edt(() -> {
      rs.execute();
      JPanel panel = new JPanel();
      panel.add(name);
      model[0] = RowsModel.create(rs, new DbOpsBase(panel));
      model[0].bind(name, "supplier_name");
    });
    RowsModel rowsModel = model[0];
    edt(rowsModel::next);
    edt(() -> assertEquals(2, rowsModel.getRow()));

    edt(() -> rowsModel.getAction(RowsAction.ACT_ADD).actionPerformed(null));
    edt(() -> name.setText("new"));
    edt(() -> {
      assertTrue(rowsModel.isOnInsertRow());
      assertEquals(zero ? 0 : 2, rs.getRow());
      assertTrue(rowsModel.onActiveRow());
      assertEquals(2, rowsModel.getRow());
      assertEquals(2, rowsModel.syncRowNumber());
      assertEquals(2, rowsModel.getRowNumberModel().getNumber());
    });

    edt(() -> rowsModel.getAction(RowsAction.ACT_REVERT).actionPerformed(null));
    edt(() -> {
      assertFalse(rowsModel.isOnInsertRow());
      assertEquals(2, rowsModel.getRow());
      assertEquals("name72", name.getText());
    });
    assertEquals(List.of(), errors);
  }

  /**
   * With an empty RowSet, the row number is 0, on the insert row too.
   * @throws Exception
   */
  @Test
  public void testEmptyRowSet() throws Exception {
    H2.clean();
    RowSet rs = TinyRS.getRSEmpty();
    RowsModel[] model = new RowsModel[1];
    SsTextField some = new SsTextField();
    edt(() -> {
      rs.execute();
      JPanel panel = new JPanel();
      panel.add(some);
      model[0] = RowsModel.create(rs, new DbOpsBase(panel) {
        @Override
        public void performPreInsertOps() {
          super.performPreInsertOps();
          try {
            rs.updateInt("c_pk", 1);
          } catch (SQLException ex) {
            throw new IllegalStateException(ex);
          }
        }
      });
      model[0].bind(some, "some_int");
    });
    RowsModel rowsModel = model[0];
    edt(() -> assertRow(rowsModel, 0, false));

    edt(() -> rowsModel.getAction(RowsAction.ACT_ADD).actionPerformed(null));
    edt(() -> some.setText("5"));
    edt(() -> assertRow(rowsModel, 0, true));
    edt(() -> rowsModel.getAction(RowsAction.ACT_REVERT).actionPerformed(null));
    edt(() -> assertRow(rowsModel, 0, false));

    edt(() -> rowsModel.getAction(RowsAction.ACT_ADD).actionPerformed(null));
    edt(() -> some.setText("5"));
    edt(() -> assertRow(rowsModel, 0, true));
    edt(() -> rowsModel.getAction(RowsAction.ACT_COMMIT).actionPerformed(null));
    edt(() -> assertRow(rowsModel, 1, false));
    assertEquals(List.of(), errors);
  }

  private static void assertRow(RowsModel rowsModel, int row, boolean inserting)
      throws SQLException {
    assertEquals(inserting, rowsModel.isOnInsertRow());
    assertEquals(inserting || row != 0, rowsModel.onActiveRow());
    assertEquals(row, rowsModel.getRow());
    assertEquals(row, rowsModel.getRowNumberModel().getNumber());
  }

  /**
   * Off the insert row, a cursor that was moved directly is still reported.
   * @throws Exception
   */
  @Test
  public void testMovedCursorIsReported() throws Exception {
    H2.clean();
    RowSet rs = H2.createSimpleSupplierData(7, 5);
    edt(() -> {
      rs.execute();
      RowsModel rowsModel = RowsModel.create(rs, null);
      assertEquals(1, rowsModel.getRow());
      rs.next();
      assertEquals(2, rowsModel.getRow());
    });
    assertEquals(List.of("spinner model, 1, out of sync with row set 2"), errors);
  }
}
