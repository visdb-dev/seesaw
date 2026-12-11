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
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P8: the DATE range: year 1, 1500, a date in the 1582 Julian to
 * Gregorian gap, 9999-12-31, and the zero date 0000-00-00. Written as a
 * literal and with setObject(LocalDate); read back as text.
 */
public final class P8DateRange implements Check {
  private static final List<String> DATES = List.of("0001-01-01", "1500-06-15", "1582-10-10",
                                                    "9999-12-31");

  @Override
  public String id() {
    return "P8";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Date range";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("date");
    if (table == null) {
      rec.notApplicable("no DATE column");
      return;
    }
    ctx.update("DELETE FROM " + table);
    Map<String, Object> results = new LinkedHashMap<>();
    int id = 0;
    for (String d : DATES) {
      Map<String, String> r = new LinkedHashMap<>();
      int lid = ++id;
      String sql = "DATE '" + d + "'";
      try {
        sql = Values.insertLiteral(ctx, table, lid, "DATE", d);
        r.put("literal", outcome(Values.text(ctx, table, lid), d));
        rec.tried(d + " literal", sql, r.get("literal"));
      } catch (SQLException ex) {
        ctx.failed(rec, d + " literal", sql, ex);
        r.put("literal", ProbeContext.errorFact(ex));
      }
      int sid = ++id;
      try {
        ctx.update("INSERT INTO " + table + " (ID, V) VALUES (?, ?)", ps -> {
          ps.setInt(1, sid);
          ps.setObject(2, LocalDate.parse(d));
        });
        r.put("setObject", outcome(Values.text(ctx, table, sid), d));
      } catch (SQLException ex) {
        ctx.failed(rec, d + " setObject", "setObject(LocalDate " + d + ")", ex);
        r.put("setObject", ProbeContext.errorFact(ex));
      }
      results.put(d, r);
    }
    String zero = "INSERT INTO " + table + " (ID, V) VALUES (" + (++id) + ", '0000-00-00')";
    try {
      ctx.update(zero);
      results.put("0000-00-00", "accepted: " + Values.text(ctx, table, id));
    } catch (SQLException ex) {
      ctx.log().error(zero, ex);
      results.put("0000-00-00", ProbeContext.errorFact(ex));
    }
    rec.fact("dateRange", results);
  }

  private static String outcome(String text, String expected) {
    if (text == null)
      return "null";
    return text.strip().startsWith(expected) ? "stored" : "altered: " + text;
  }
}
// vi: sw=2 ts=8
