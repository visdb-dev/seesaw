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
  public int version() {
    return 1;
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
    Map<String, Object> reported = new LinkedHashMap<>();
    reported.put("ownUpdatesAreVisible", claim(() -> md.ownUpdatesAreVisible(TYPE)));
    reported.put("ownInsertsAreVisible", claim(() -> md.ownInsertsAreVisible(TYPE)));
    reported.put("ownDeletesAreVisible", claim(() -> md.ownDeletesAreVisible(TYPE)));
    reported.put("deletesAreDetected", claim(() -> md.deletesAreDetected(TYPE)));
    Map<String, Object> observed = new LinkedHashMap<>();
    ctx.log().detail(sql);
    try (Statement st = ctx.conn().createStatement(TYPE, ResultSet.CONCUR_UPDATABLE);
         ResultSet rs = st.executeQuery(sql)) {
      observed.put("concurrency", rs.getConcurrency() == ResultSet.CONCUR_UPDATABLE
                                ? "updatable" : "read only");
      observed.put("type", rs.getType() == TYPE ? "scroll insensitive"
                         : rs.getType() == ResultSet.TYPE_FORWARD_ONLY ? "forward only"
                         : "scroll sensitive");
      if (rs.getConcurrency() != ResultSet.CONCUR_UPDATABLE || rs.getType() != TYPE) {
        rec.fact("metadata.reported", reported);
        rec.fact("metadata.observed", observed);
        rec.notApplicable("the driver gave a " + observed.get("type") + ", "
                          + observed.get("concurrency") + " result set");
        return;
      }
      rs.absolute(1);
      rs.updateString(2, "upd");
      rs.updateRow();
      rs.absolute(2);
      rs.absolute(1);
      observed.put("ownUpdatesAreVisible", "upd".equals(rs.getString(2)));

      rs.last();
      int before = rs.getRow();
      rs.moveToInsertRow();
      rs.updateInt(1, 100);
      rs.updateString(2, "ins");
      rs.insertRow();
      rs.moveToCurrentRow();
      rs.last();
      observed.put("ownInsertsAreVisible", rs.getRow() > before);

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
      observed.put("deletesAreDetected", detected);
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
      observed.put("ownDeletesAreVisible", gone);
      rec.tried("update, insert, delete", sql, observed);
    } catch (SQLException ex) {
      ctx.failed(rec, "updatable result set", sql, ex);
      observed.put("error", ProbeContext.errorFact(ex));
    } finally {
      ctx.tables().fillRows();
    }
    rec.fact("metadata.reported", reported);
    rec.fact("metadata.observed", observed);
    for (String k : reported.keySet()) {
      if (observed.containsKey(k) && !reported.get(k).equals(observed.get(k)))
        rec.note(k + ": the metadata says " + reported.get(k) + ", the result set shows "
                 + observed.get(k));
    }
  }
}
// vi: sw=2 ts=8
