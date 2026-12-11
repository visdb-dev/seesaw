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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P5: java.time through the driver, for {@code DbSupport.supportsJavaTime}.
 * For DATE, TIME and TIMESTAMP: {@code setObject} with LocalDate,
 * LocalTime, LocalDateTime, and {@code getObject(i, LocalX.class)}, each
 * compared with the value written.
 */
public final class P5JavaTime implements Check {
  @Override
  public String id() {
    return "P5";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "java.time";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("date", LocalDate.of(2026, 11, 23));
    values.put("time", LocalTime.of(10, 15, 30));
    values.put("ts", LocalDateTime.of(2026, 11, 23, 10, 15, 30));
    Map<String, String> types = Map.of("date", "DATE", "time", "TIME", "ts", "TIMESTAMP");
    boolean all = true;
    boolean any = false;
    for (Map.Entry<String, Object> e : values.entrySet()) {
      String table = ctx.table(e.getKey());
      String type = types.get(e.getKey());
      if (table == null) {
        rec.fact("javatime." + type, "n/a");
        continue;
      }
      any = true;
      Object v = e.getValue();
      Map<String, String> r = new LinkedHashMap<>();
      ctx.update("DELETE FROM " + table);
      String set = "INSERT INTO " + table + " (ID, V) VALUES (1, ?) -- setObject("
                   + v.getClass().getSimpleName() + ")";
      try {
        ctx.update("INSERT INTO " + table + " (ID, V) VALUES (1, ?)", ps -> ps.setObject(1, v));
        r.put("setObject", "ok");
      } catch (SQLException ex) {
        ctx.failed(rec, type + " setObject", set, ex);
        r.put("setObject", ProbeContext.errorFact(ex));
        all = false;
        // Put a value there for getObject
        try {
          Values.insertLiteral(ctx, table, 1, type, v.toString().replace('T', ' '));
        } catch (SQLException ex2) {
          ctx.failed(rec, type + " literal", "INSERT ... " + v, ex2);
        }
      }
      String get = "SELECT V FROM " + table + " -- getObject(1, "
                   + v.getClass().getSimpleName() + ".class)";
      try {
        Object got = ctx.first("SELECT V FROM " + table + " WHERE ID = 1",
                               rs -> rs.getObject(1, v.getClass()));
        if (v.equals(got)) {
          r.put("getObject", "ok");
        } else {
          r.put("getObject", "wrong value: " + got);
          all = false;
        }
        rec.tried(type + " getObject", get, String.valueOf(got));
      } catch (SQLException | RuntimeException ex) {
        ctx.failed(rec, type + " getObject", get, ex);
        r.put("getObject", ProbeContext.errorFact(ex));
        all = false;
      }
      rec.fact("javatime." + type, r);
    }
    if (!any) {
      rec.notApplicable("no DATE, TIME or TIMESTAMP column");
      rec.fact("javatime.supported", null);
      return;
    }
    rec.fact("javatime.supported", all);
  }
}
// vi: sw=2 ts=8
