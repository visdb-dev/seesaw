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

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P9: does the metadata tell the truth about updatable, scroll
 * insensitive result sets? Compares ownUpdatesAreVisible,
 * ownInsertsAreVisible, ownDeletesAreVisible and deletesAreDetected with
 * what a result set shows after updateRow, insertRow and deleteRow.
 */
public final class P9MetadataHonesty implements Check {
  private static final int TYPE = ResultSet.TYPE_SCROLL_INSENSITIVE;

  private interface Claim {
    boolean get() throws SQLException;
  }

  /** The metadata's answer, or "unsupported: ..." */
  private static Object claim(Claim c) {
    try {
      return c.get();
    } catch (SQLException | RuntimeException ex) {
      return "unsupported: " + ex.getClass().getSimpleName();
    }
  }

  @Override
  public String id() {
    return "P9";
  }

  @Override
  public String title() {
    return "Metadata honesty";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("rows");
    if (table == null) {
      rec.notApplicable("no rows table");
      return;
    }
    DatabaseMetaData md = ctx.conn().getMetaData();
    Object supported = claim(() -> md.supportsResultSetConcurrency(TYPE,
                                                                   ResultSet.CONCUR_UPDATABLE));
    rec.fact("resultset.scrollInsensitiveUpdatable", supported);
    ctx.tables().fillRows();
    String sql = "SELECT ID, NAME FROM " + table;
    Map<String, Object> claimed = new LinkedHashMap<>();
    claimed.put("ownUpdatesAreVisible", claim(() -> md.ownUpdatesAreVisible(TYPE)));
    claimed.put("ownInsertsAreVisible", claim(() -> md.ownInsertsAreVisible(TYPE)));
    claimed.put("ownDeletesAreVisible", claim(() -> md.ownDeletesAreVisible(TYPE)));
    claimed.put("deletesAreDetected", claim(() -> md.deletesAreDetected(TYPE)));
    Map<String, Object> actual = new LinkedHashMap<>();
    try (Statement st = ctx.conn().createStatement(TYPE, ResultSet.CONCUR_UPDATABLE);
         ResultSet rs = st.executeQuery(sql)) {
      actual.put("concurrency", rs.getConcurrency() == ResultSet.CONCUR_UPDATABLE
                                ? "updatable" : "read only");
      actual.put("type", rs.getType() == TYPE ? "scroll insensitive"
                         : rs.getType() == ResultSet.TYPE_FORWARD_ONLY ? "forward only"
                         : "scroll sensitive");
      if (rs.getConcurrency() != ResultSet.CONCUR_UPDATABLE || rs.getType() != TYPE) {
        rec.fact("metadata.claimed", claimed);
        rec.fact("metadata.actual", actual);
        rec.notApplicable("the driver gave a " + actual.get("type") + ", "
                          + actual.get("concurrency") + " result set");
        return;
      }
      rs.absolute(1);
      rs.updateString(2, "upd");
      rs.updateRow();
      rs.absolute(2);
      rs.absolute(1);
      actual.put("ownUpdatesAreVisible", "upd".equals(rs.getString(2)));

      rs.last();
      int before = rs.getRow();
      rs.moveToInsertRow();
      rs.updateInt(1, 100);
      rs.updateString(2, "ins");
      rs.insertRow();
      rs.moveToCurrentRow();
      rs.last();
      actual.put("ownInsertsAreVisible", rs.getRow() > before);

      rs.absolute(2);
      int id2 = rs.getInt(1);
      rs.deleteRow();
      boolean detected = false;
      try {
        rs.absolute(2);
        detected = rs.rowDeleted();
      } catch (SQLException ex) {
        // not detected
      }
      actual.put("deletesAreDetected", detected);
      boolean gone = true;
      rs.beforeFirst();
      while (rs.next()) {
        try {
          if (!rs.rowDeleted() && rs.getInt(1) == id2)
            gone = false;
        } catch (SQLException ex) {
          // a deleted row may throw
        }
      }
      actual.put("ownDeletesAreVisible", gone);
      rec.tried("update, insert, delete", sql, actual);
    } catch (SQLException ex) {
      ctx.failed(rec, "updatable result set", sql, ex);
      actual.put("error", ProbeContext.errorFact(ex));
    } finally {
      ctx.tables().fillRows();
    }
    rec.fact("metadata.claimed", claimed);
    rec.fact("metadata.actual", actual);
    for (String k : claimed.keySet()) {
      if (actual.containsKey(k) && !claimed.get(k).equals(actual.get(k)))
        rec.note(k + ": the metadata says " + claimed.get(k) + ", the result set shows "
                 + actual.get(k));
    }
  }
}
// vi: sw=2 ts=8
