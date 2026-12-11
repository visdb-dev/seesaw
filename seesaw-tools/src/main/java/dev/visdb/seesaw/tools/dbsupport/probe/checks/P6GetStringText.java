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

import java.sql.JDBCType;
import java.sql.SQLException;
import java.time.temporal.Temporal;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P6: the text {@code getString} returns for DATE, TIME and TIMESTAMP, and
 * whether the default {@code DbSupport.parseDateTime} (ISO) parses it
 * back to the value written.
 */
public final class P6GetStringText implements Check {
  @Override
  public String id() {
    return "P6";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "getString text";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    // key, type, literal text, the value ISO parsing should give
    String[][] cases = {
      {"date", "DATE", "2026-11-23", "2026-11-23"},
      {"time", "TIME", "10:15:30", "10:15:30"},
      {"time3", "TIME", "10:15:30.123", "10:15:30.123"},
      {"ts", "TIMESTAMP", "2026-11-23 10:15:30", "2026-11-23T10:15:30"},
      {"ts6", "TIMESTAMP", "2026-11-23 10:15:30.123456", "2026-11-23T10:15:30.123456"},
    };
    boolean any = false;
    boolean allParse = true;
    for (String[] c : cases) {
      String table = ctx.table(c[0]);
      if (table == null)
        continue;
      any = true;
      Map<String, Object> f = new LinkedHashMap<>();
      ctx.update("DELETE FROM " + table);
      String sql = c[1] + " '" + c[2] + "'";
      try {
        sql = Values.insertLiteral(ctx, table, 1, c[1], c[2]);
        String text = Values.text(ctx, table, 1);
        Temporal parsed = DbSupport.parseIsoDateTime(text, JDBCType.valueOf(c[1]));
        boolean ok = parsed != null && parsed.toString().equals(c[3]);
        f.put("text", text);
        f.put("isoParses", ok);
        if (!ok) {
          allParse = false;
          f.put("parsed", parsed == null ? null : parsed.toString());
        }
        rec.tried(c[0], sql, text);
      } catch (SQLException ex) {
        ctx.failed(rec, c[0], sql, ex);
        f.put("text", ProbeContext.errorFact(ex));
      }
      rec.fact("getString." + c[0], f);
    }
    if (!any) {
      rec.notApplicable("no DATE, TIME or TIMESTAMP column");
      return;
    }
    rec.fact("getString.isoParses", allParse);
    if (!allParse)
      rec.note("getString text isn't ISO, or loses digits; the DbSupport needs a"
               + " parseDateTime override for the texts above.");
  }
}
// vi: sw=2 ts=8
