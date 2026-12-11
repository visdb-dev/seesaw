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

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P4: how a value with too many fraction digits is stored, for
 * {@code DbSupport.fractionRounding}. DECIMAL(5,2) with 1.005, 1.015,
 * -1.005, 1.006, 1.004, which tell every RoundingMode apart; TIME(1) and
 * TIMESTAMP(1) with .85, .95, .96, .94 of a second. Written as SQL
 * literals and through setBigDecimal/setObject; the fact is the literal's
 * result, the server's own rounding.
 * <p>
 * Also TIME at midnight: 23:59:59.96 in a TIME(1) clamps to 23:59:59.9,
 * rolls to 24:00:00 or 00:00:00, or is an error; and a TIMESTAMP(1) at
 * 23:59:59.96 on Dec 31, which carries into the next year if it rounds.
 */
public final class P4Rounding implements Check {
  private static final List<String> DECIMALS = List.of("1.005", "1.015", "-1.005", "1.006",
                                                       "1.004");
  private static final List<String> FRACTIONS = List.of(".85", ".95", ".96", ".94");

  @Override
  public String id() {
    return "P4";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Fraction rounding";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    boolean any = false;
    if (ctx.table("dec52") != null) {
      decimal(ctx, rec);
      any = true;
    } else {
      rec.fact("rounding.DECIMAL", "n/a");
    }
    if (ctx.table("time1") != null) {
      time(ctx, rec);
      any = true;
    } else {
      rec.fact("rounding.TIME", "n/a");
      rec.fact("time.midnight", "n/a: no TIME(1)");
    }
    if (ctx.table("ts1") != null) {
      timestamp(ctx, rec);
      any = true;
    } else {
      rec.fact("rounding.TIMESTAMP", "n/a");
      rec.fact("timestamp.midnight", "n/a: no TIMESTAMP(1)");
    }
    if (!any)
      rec.notApplicable("no DECIMAL(5,2), TIME(1) or TIMESTAMP(1) column");
  }

  private void decimal(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("dec52");
    Map<String, String> byMethod = new LinkedHashMap<>();
    List<BigDecimal> inputs = new ArrayList<>();
    DECIMALS.forEach(s -> inputs.add(new BigDecimal(s)));
    for (String method : List.of("literal", "setBigDecimal")) {
      ctx.update("DELETE FROM " + table);
      List<BigDecimal> stored = new ArrayList<>();
      for (int i = 0; i < inputs.size(); i++) {
        BigDecimal x = inputs.get(i);
        int id = i + 1;
        String sql = method.equals("literal")
                     ? "INSERT INTO " + table + " (ID, V) VALUES (" + id + ", " + x + ")"
                     : "INSERT INTO " + table + " (ID, V) VALUES (?, ?) -- " + x;
        try {
          if (method.equals("literal"))
            ctx.update(sql);
          else
            ctx.update("INSERT INTO " + table + " (ID, V) VALUES (?, ?)", ps -> {
              ps.setInt(1, id);
              ps.setBigDecimal(2, x);
            });
          BigDecimal y = ctx.first("SELECT V FROM " + table + " WHERE ID = " + id,
                                   Values::decimal);
          stored.add(y);
          rec.tried("DECIMAL(5,2) " + method, sql, y == null ? null : y.toPlainString());
        } catch (SQLException ex) {
          ctx.failed(rec, "DECIMAL(5,2) " + method, sql, ex);
          stored.add(null);
        }
      }
      byMethod.put(method, Values.classify(inputs, stored, 2));
    }
    rec.fact("rounding.DECIMAL", byMethod.get("literal"));
    rec.fact("rounding.DECIMAL.byMethod", byMethod);
    noteDisagreement(rec, "DECIMAL", byMethod);
  }

  private void time(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("time1");
    Map<String, String> byMethod = new LinkedHashMap<>();
    List<String> texts = new ArrayList<>();
    FRACTIONS.forEach(f -> texts.add("10:00:00" + f));
    List<BigDecimal> inputs = new ArrayList<>();
    texts.forEach(t -> inputs.add(Values.timeSeconds(t)));
    for (String method : List.of("literal", "setObject")) {
      ctx.update("DELETE FROM " + table);
      List<BigDecimal> stored = new ArrayList<>();
      for (int i = 0; i < texts.size(); i++) {
        int id = i + 1;
        String text = texts.get(i);
        String sql = "setObject(LocalTime " + text + ")";
        try {
          if (method.equals("literal"))
            sql = Values.insertLiteral(ctx, table, id, "TIME", text);
          else
            ctx.update("INSERT INTO " + table + " (ID, V) VALUES (?, ?)", ps -> {
              ps.setInt(1, id);
              ps.setObject(2, LocalTime.parse(text));
            });
          String got = Values.text(ctx, table, id);
          stored.add(Values.timeSeconds(got));
          rec.tried("TIME(1) " + method, sql, got);
        } catch (SQLException ex) {
          ctx.failed(rec, "TIME(1) " + method, sql, ex);
          stored.add(null);
        }
      }
      byMethod.put(method, Values.classify(inputs, stored, 1));
    }
    rec.fact("rounding.TIME", byMethod.get("literal"));
    rec.fact("rounding.TIME.byMethod", byMethod);
    noteDisagreement(rec, "TIME", byMethod);

    // Midnight
    ctx.update("DELETE FROM " + table);
    Map<String, String> midnight = new LinkedHashMap<>();
    for (String method : List.of("literal", "setObject")) {
      int id = method.equals("literal") ? 1 : 2;
      String sql = "setObject(LocalTime 23:59:59.96)";
      try {
        if (method.equals("literal"))
          sql = Values.insertLiteral(ctx, table, id, "TIME", "23:59:59.96");
        else
          ctx.update("INSERT INTO " + table + " (ID, V) VALUES (?, ?)", ps -> {
            ps.setInt(1, id);
            ps.setObject(2, LocalTime.of(23, 59, 59, 960_000_000));
          });
        String got = Values.text(ctx, table, id);
        rec.tried("TIME(1) midnight " + method, sql, got);
        midnight.put(method, midnight(got, byMethod.get("literal")));
      } catch (SQLException ex) {
        ctx.failed(rec, "TIME(1) midnight " + method, sql, ex);
        midnight.put(method, ProbeContext.errorFact(ex));
      }
    }
    rec.fact("time.midnight", midnight.get("literal"));
    rec.fact("time.midnight.byMethod", midnight);
  }

  /** Classify what came back for 23:59:59.96 in a TIME(1). */
  static String midnight(String got, String mode) {
    if (got == null)
      return "null";
    String t = got.strip();
    if (t.startsWith("24:00:00"))
      return "rolls to 24:00:00";
    if (t.startsWith("00:00:00"))
      return "wraps to 00:00:00";
    BigDecimal s = Values.timeSeconds(t);
    if (s == null)
      return "other: " + t;
    if (s.compareTo(new BigDecimal("86399.96")) == 0)
      return Values.KEEPS_ALL;
    if (s.compareTo(new BigDecimal("86399.9")) == 0)
      return "DOWN".equals(mode) ? "truncates" : "clamps to 23:59:59.9";
    return "other: " + t;
  }

  private void timestamp(ProbeContext ctx, CheckRecord rec) throws SQLException {
    String table = ctx.table("ts1");
    Map<String, String> byMethod = new LinkedHashMap<>();
    List<String> texts = new ArrayList<>();
    FRACTIONS.forEach(f -> texts.add("2026-01-02 10:00:00" + f));
    List<BigDecimal> inputs = new ArrayList<>();
    texts.forEach(t -> inputs.add(Values.timestampSeconds(t)));
    for (String method : List.of("literal", "setObject")) {
      ctx.update("DELETE FROM " + table);
      List<BigDecimal> stored = new ArrayList<>();
      for (int i = 0; i < texts.size(); i++) {
        int id = i + 1;
        String text = texts.get(i);
        String sql = "setObject(LocalDateTime " + text + ")";
        try {
          if (method.equals("literal"))
            sql = Values.insertLiteral(ctx, table, id, "TIMESTAMP", text);
          else
            ctx.update("INSERT INTO " + table + " (ID, V) VALUES (?, ?)", ps -> {
              ps.setInt(1, id);
              ps.setObject(2, Values.parseTimestamp(text));
            });
          String got = Values.text(ctx, table, id);
          stored.add(Values.timestampSeconds(got));
          rec.tried("TIMESTAMP(1) " + method, sql, got);
        } catch (SQLException ex) {
          ctx.failed(rec, "TIMESTAMP(1) " + method, sql, ex);
          stored.add(null);
        }
      }
      byMethod.put(method, Values.classify(inputs, stored, 1));
    }
    rec.fact("rounding.TIMESTAMP", byMethod.get("literal"));
    rec.fact("rounding.TIMESTAMP.byMethod", byMethod);
    noteDisagreement(rec, "TIMESTAMP", byMethod);

    ctx.update("DELETE FROM " + table);
    String sql = "TIMESTAMP '2026-12-31 23:59:59.96'";
    try {
      sql = Values.insertLiteral(ctx, table, 1, "TIMESTAMP", "2026-12-31 23:59:59.96");
      String got = Values.text(ctx, table, 1);
      rec.tried("TIMESTAMP(1) midnight", sql, got);
      LocalDateTime ldt = Values.parseTimestamp(got);
      String r;
      if (ldt == null)
        r = "other: " + got;
      else if (ldt.equals(LocalDateTime.of(2027, 1, 1, 0, 0)))
        r = "carries to 2027-01-01 00:00:00";
      else if (ldt.equals(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 900_000_000)))
        r = "DOWN".equals(byMethod.get("literal")) ? "truncates" : "clamps to 23:59:59.9";
      else if (ldt.equals(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 960_000_000)))
        r = Values.KEEPS_ALL;
      else
        r = "other: " + got;
      rec.fact("timestamp.midnight", r);
    } catch (SQLException ex) {
      ctx.failed(rec, "TIMESTAMP(1) midnight", sql, ex);
      rec.fact("timestamp.midnight", ProbeContext.errorFact(ex));
    }
  }

  private static void noteDisagreement(CheckRecord rec, String type,
                                       Map<String, String> byMethod) {
    if (byMethod.values().stream().distinct().count() > 1)
      rec.note(type + ": the methods disagree " + byMethod
               + "; the driver may round before sending the value.");
  }
}
// vi: sw=2 ts=8
