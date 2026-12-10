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
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * Helpers for the value checks: SQL literals with a fallback, reading
 * temporal values back from their text, classifying rounding.
 */
final class Values {
  private Values() {
  }

  /** Rounding modes, in the order a result names them. */
  static final List<RoundingMode> MODES = List.of(
      RoundingMode.HALF_UP, RoundingMode.HALF_EVEN, RoundingMode.DOWN,
      RoundingMode.HALF_DOWN, RoundingMode.UP, RoundingMode.FLOOR, RoundingMode.CEILING);

  /** What a rounding test found. */
  static final String KEEPS_ALL = "keeps all digits";

  /**
   * Insert a temporal literal, trying the typed literal
   * ({@code TIME '...'}) and then a plain string ({@code '...'}).
   * @param ctx probe
   * @param table table
   * @param id the row's id
   * @param keyword TIME, TIMESTAMP or DATE
   * @param text the value's text
   * @return the SQL that worked
   * @throws SQLException the plain string's exception, if both fail
   */
  static String insertLiteral(ProbeContext ctx, String table, int id, String keyword,
                              String text) throws SQLException {
    String typed = "INSERT INTO " + table + " (ID, V) VALUES (" + id + ", " + keyword + " '"
                   + text + "')";
    try {
      ctx.update(typed);
      return typed;
    } catch (SQLException ex) {
      ctx.log().error(typed, ex);
    }
    String plain = "INSERT INTO " + table + " (ID, V) VALUES (" + id + ", '" + text + "')";
    ctx.update(plain);
    return plain;
  }

  /**
   * The column's text, as getString returns it.
   * @param ctx probe
   * @param table table
   * @param id row id
   * @return the text, or null if no row or NULL
   * @throws SQLException from the driver
   */
  static String text(ProbeContext ctx, String table, int id) throws SQLException {
    return ctx.first("SELECT V FROM " + table + " WHERE ID = " + id, rs -> rs.getString(1));
  }

  /**
   * A TIME as seconds of the day, from text; "24:00:00" is 86400.
   * @param text the text
   * @return seconds, or null if it doesn't parse
   */
  static BigDecimal timeSeconds(String text) {
    if (text == null)
      return null;
    String t = text.strip();
    if (t.startsWith("24:00:00"))
      return BigDecimal.valueOf(86400);
    try {
      LocalTime lt = LocalTime.parse(t);
      return BigDecimal.valueOf(lt.toSecondOfDay())
          .add(BigDecimal.valueOf(lt.getNano(), 9)).stripTrailingZeros();
    } catch (DateTimeParseException ex) {
      return null;
    }
  }

  /**
   * A TIMESTAMP as seconds since the epoch, as UTC, from text with a space
   * or a T.
   * @param text the text
   * @return seconds, or null if it doesn't parse
   */
  static BigDecimal timestampSeconds(String text) {
    LocalDateTime ldt = parseTimestamp(text);
    if (ldt == null)
      return null;
    return BigDecimal.valueOf(ldt.toEpochSecond(ZoneOffset.UTC))
        .add(BigDecimal.valueOf(ldt.getNano(), 9)).stripTrailingZeros();
  }

  /**
   * @param text text with a space or T between date and time
   * @return the value, or null if it doesn't parse
   */
  static LocalDateTime parseTimestamp(String text) {
    if (text == null)
      return null;
    String t = text.strip().replace(' ', 'T');
    try {
      return LocalDateTime.parse(t);
    } catch (DateTimeParseException ex) {
      return null;
    }
  }

  /**
   * @param ldt a timestamp
   * @return seconds since the epoch, as UTC
   */
  static BigDecimal seconds(LocalDateTime ldt) {
    return BigDecimal.valueOf(ldt.toEpochSecond(ZoneOffset.UTC))
        .add(BigDecimal.valueOf(ldt.getNano(), 9)).stripTrailingZeros();
  }

  /**
   * @param lt a time
   * @return seconds of the day
   */
  static BigDecimal seconds(LocalTime lt) {
    return BigDecimal.valueOf(lt.toSecondOfDay())
        .add(BigDecimal.valueOf(lt.getNano(), 9)).stripTrailingZeros();
  }

  /**
   * @param ld a date
   * @return ISO text
   */
  static String iso(LocalDate ld) {
    return ld.toString();
  }

  /**
   * Which rounding mode explains every stored value.
   * @param inputs what was written
   * @param stored what came back, null where it failed
   * @param scale the column's digits after the point
   * @return a mode's name, {@value #KEEPS_ALL}, or "other: ..."
   */
  static String classify(List<BigDecimal> inputs, List<BigDecimal> stored, int scale) {
    boolean keeps = true;
    List<RoundingMode> consistent = new ArrayList<>(MODES);
    for (int i = 0; i < inputs.size(); i++) {
      BigDecimal x = inputs.get(i);
      BigDecimal y = stored.get(i);
      if (y == null)
        return "unknown: value " + x + " not read back";
      if (x.compareTo(y) != 0)
        keeps = false;
      consistent.removeIf(m -> x.setScale(scale, m).compareTo(y) != 0);
    }
    if (keeps)
      return KEEPS_ALL;
    if (consistent.isEmpty()) {
      List<String> pairs = new ArrayList<>();
      for (int i = 0; i < inputs.size(); i++)
        pairs.add(inputs.get(i).toPlainString() + "->" + stored.get(i).toPlainString());
      return "other: " + pairs;
    }
    return consistent.get(0).name();
  }

  /**
   * Read a BigDecimal column.
   * @param rs on the row
   * @return the value
   * @throws SQLException from the driver
   */
  static BigDecimal decimal(ResultSet rs) throws SQLException {
    return rs.getBigDecimal(1);
  }
}
// vi: sw=2 ts=8
