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
package dev.visdb.seesaw.tools.dbsupport.probe.checks;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.sql.rowset.JdbcRowSet;
import javax.sql.rowset.RowSetProvider;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P3: does {@code rowSet.getStatement().getResultSet()} give the driver's
 * ResultSet, on the row set's row? RowSetOps.driverResultSet relies on it.
 * Tried with a JdbcRowSet built from a connection and from the URL, at
 * each stage: after execute(), after next(), after execute() again, after
 * updateRow() and after insertRow().
 * <p>
 * The row set from a connection gets a connection of its own, since
 * closing a JdbcRowSetImpl closes its connection.
 * Building a JdbcRowSetImpl from a connection needs
 * {@code --add-exports java.sql.rowset/com.sun.rowset=ALL-UNNAMED}; the
 * work directory's pom passes it. Without it, that half reports n/a.
 */
public final class P3RowSetResultSet implements Check {
  @Override
  public String id() {
    return "P3";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "rowSet.getStatement().getResultSet()";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws Exception {
    String table = ctx.table("rows");
    if (table == null) {
      rec.notApplicable("no rows table");
      return;
    }
    String cmd = "SELECT ID, NAME FROM " + table;
    boolean any = false;
    JdbcRowSet fromConn = null;
    try {
      // Its own connection: closing the row set closes the connection.
      Connection own = ctx.connect().open();
      try {
        fromConn = (JdbcRowSet)Class.forName("com.sun.rowset.JdbcRowSetImpl")
            .getConstructor(Connection.class).newInstance(own);
      } finally {
        if (fromConn == null)
          own.close();
      }
    } catch (ReflectiveOperationException | RuntimeException ex) {
      rec.fact("rowset.fromConnection", "n/a: " + ex.getClass().getSimpleName()
               + " (needs --add-exports java.sql.rowset/com.sun.rowset=ALL-UNNAMED)");
    }
    if (fromConn != null) {
      ctx.tables().fillRows();
      rec.fact("rowset.fromConnection", stages(ctx, rec, fromConn, cmd, "from connection"));
      any = true;
    }
    ctx.tables().fillRows();
    try (JdbcRowSet fromUrl = RowSetProvider.newFactory().createJdbcRowSet()) {
      fromUrl.setUrl(ctx.connect().url());
      if (ctx.connect().user() != null)
        fromUrl.setUsername(ctx.connect().user());
      if (ctx.connect().password() != null)
        fromUrl.setPassword(ctx.connect().password());
      rec.fact("rowset.fromUrl", stages(ctx, rec, fromUrl, cmd, "from URL"));
      any = true;
    } catch (SQLException | RuntimeException ex) {
      ctx.failed(rec, "row set from URL", cmd, ex);
      rec.fact("rowset.fromUrl", ProbeContext.errorFact(ex));
    }
    ctx.tables().fillRows();
    rec.fact("rowset.jdbcRowSetWorks", works(rec.facts().get("rowset.fromConnection"))
                                       || works(rec.facts().get("rowset.fromUrl")));
    if (!any)
      rec.notApplicable("no JdbcRowSet could be built");
  }

  private static Map<String, Object> stages(ProbeContext ctx, CheckRecord rec, JdbcRowSet rowSet,
                                            String cmd, String how) {
    Map<String, Object> m = new LinkedHashMap<>();
    try {
      rowSet.setCommand(cmd);
      rowSet.execute();
      m.put("afterExecute", look(rowSet, false));
      rowSet.next();
      m.put("afterNext", look(rowSet, true));
      rowSet.execute();
      rowSet.next();
      m.put("afterReExecute", look(rowSet, true));
      try {
        rowSet.updateString(2, "x");
        rowSet.updateRow();
        m.put("afterUpdateRow", look(rowSet, true));
      } catch (SQLException | RuntimeException ex) {
        m.put("afterUpdateRow", ProbeContext.errorFact(ex));
      }
      try {
        rowSet.moveToInsertRow();
        rowSet.updateInt(1, 100);
        rowSet.updateString(2, "zz");
        rowSet.insertRow();
        rowSet.moveToCurrentRow();
        m.put("afterInsertRow", look(rowSet, true));
      } catch (SQLException | RuntimeException ex) {
        m.put("afterInsertRow", ProbeContext.errorFact(ex));
      }
      rec.tried(how, cmd, m);
    } catch (SQLException | RuntimeException ex) {
      ctx.failed(rec, how, cmd, ex);
      m.put("error", ProbeContext.errorFact(ex));
      if (ex instanceof NullPointerException
          && String.valueOf(ex.getMessage()).contains("JdbcRowSetResourceBundle"))
        m.put("explanation", "JdbcRowSetImpl.execute failed; the driver refused the row"
              + " set's statement, probably TYPE_SCROLL_INSENSITIVE and CONCUR_UPDATABLE,"
              + " and a JDK bug replaced its SQLException with this NullPointerException");
    } finally {
      try {
        rowSet.close();
      } catch (SQLException | RuntimeException ex) {
        // done with it
      }
    }
    return m;
  }

  private static boolean works(Object stages) {
    return stages instanceof Map<?, ?> m && !m.containsKey("error");
  }

  /** "null", "same row", or "different row". */
  private static String look(JdbcRowSet rowSet, boolean onRow) {
    try {
      Statement st = rowSet.getStatement();
      if (st == null)
        return "no statement";
      ResultSet rs = st.getResultSet();
      if (rs == null)
        return "null";
      if (!onRow)
        return "non-null";
      if (rs.getRow() == rowSet.getRow() && rs.getRow() != 0
          && rs.getInt(1) == rowSet.getInt(1))
        return "same row";
      return "different row (" + rs.getRow() + " vs " + rowSet.getRow() + ")";
    } catch (SQLException | RuntimeException ex) {
      return ProbeContext.errorFact(ex);
    }
  }
}
// vi: sw=2 ts=8
