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

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.RowUpdates.Change;

/**
 * P11: with auto commit on, is a row changed through a result set
 * committed; does getRow stay right; does cancel restore the row; is the
 * primary key found; and where does an inserted row appear? The verifier
 * checks the same as V10 to V13; see {@link RowUpdates}.
 */
public final class P11RowUpdates implements Check {
  @Override
  public String id() {
    return "P11";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Changing rows, auto commit on";
  }

  private interface Fact {
    Object get() throws SQLException;
  }

  private static void fact(ProbeContext ctx, CheckRecord rec, String id, String what, Fact f) {
    Object value;
    try {
      value = f.get();
      rec.tried(id, what, value);
    } catch (SQLException | RuntimeException ex) {
      ctx.failed(rec, id, what, ex);
      value = ProbeContext.errorFact(ex);
    }
    rec.fact(id, value);
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String why = RowUpdates.notApplicable(ctx);
    if (why != null) {
      rec.notApplicable(why);
      return;
    }
    try {
      String noOther = null;
      try {
        RowUpdates.other(ctx).close();
      } catch (SQLException ex) {
        noOther = "n/a: no second connection that sees the tables; "
                  + ProbeContext.errorFact(ex);
        ctx.log().error("second connection", ex);
      }
      for (Change c : Change.values()) {
        String id = "commit." + c.method();
        if (noOther != null)
          rec.fact(id, noOther);
        else
          fact(ctx, rec, id, c.method() + "(), then read the row on another connection",
               () -> RowUpdates.commit(ctx, c));
      }
      fact(ctx, rec, "getRow.afterQuery",
           "absolute(2), another query on the connection, getRow()",
           () -> RowUpdates.getRowAfterQuery(ctx));
      fact(ctx, rec, "row.cancel", "updateString, cancelRowUpdates(), refreshRow(), getString",
           () -> RowUpdates.cancel(ctx));
      fact(ctx, rec, "key.lookup",
           "getPrimaryKeys with the result set metadata's catalog, schema and table",
           () -> {
             RowUpdates.Key k = RowUpdates.primaryKey(ctx);
             Map<String, Object> m = new LinkedHashMap<>();
             m.put("catalog", k.catalog());
             m.put("schema", k.schema());
             m.put("table", k.table());
             m.put("keys", k.columns());
             m.put("keysAnySchema", k.anySchema());
             rec.fact("key.found", k.found());
             return m;
           });
      fact(ctx, rec, "row.inserted", "absolute(1), insertRow(), then read every row",
           () -> RowUpdates.insertedRow(ctx));
    } finally {
      ctx.tables().fillRows();
    }
  }
}
// vi: sw=2 ts=8
