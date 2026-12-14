/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

package dev.visdb.seesaw.datasources;

import java.lang.reflect.Proxy;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import javax.sql.RowSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.mock.Util;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A value the database holds but java.time can't, a zero date or a TIME
 * of 24:00:00, reads as null and its text is kept (#110).
 * H2 stores neither, so the row set is a stand-in.
 */
public class UnheldTextTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
  }

  /** What the stand-in row set's column 1 returns. */
  private static class Column {
    int type = Types.DATE;
    int row = 1;
    String text;
    /** getObject(int, Class); an SQLException to throw it. */
    Object typed;
    /** getObject(int); an SQLException to throw it. */
    Object plain;
  }

  private static RowSet rowSet(Column c) {
    ResultSetMetaData md = (ResultSetMetaData)Proxy.newProxyInstance(
        UnheldTextTest.class.getClassLoader(), new Class<?>[] { ResultSetMetaData.class },
        (p, m, a) -> switch (m.getName()) {
          case "getColumnType" -> c.type;
          case "getColumnCount" -> 1;
          default -> throw new SQLException("not in stand-in: " + m.getName());
        });
    return (RowSet)Proxy.newProxyInstance(
        UnheldTextTest.class.getClassLoader(), new Class<?>[] { RowSet.class },
        (p, m, a) -> switch (m.getName()) {
          case "getMetaData" -> md;
          case "getRow" -> c.row;
          case "getStatement" -> null;
          case "getString" -> c.text;
          case "getObject" -> {
            Object o = a.length == 2 ? c.typed : c.plain;
            if (o instanceof SQLException ex)
              throw ex;
            yield o;
          }
          case "hashCode" -> System.identityHashCode(p);
          case "equals" -> p == a[0];
          case "toString" -> "stand-in";
          default -> throw new SQLException("not in stand-in: " + m.getName());
        });
  }

  @Test
  void testZeroDateThrows() throws Exception {
    Column c = new Column();
    c.text = "0000-00-00";
    c.typed = new SQLException("zero date");
    c.plain = new SQLException("zero date");
    RowSet rs = rowSet(c);
    assertNull(RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.of("0000-00-00"), RowSetOps.unheldText(rs, 1));
    c.row = 2;
    assertEquals(Optional.empty(), RowSetOps.unheldText(rs, 1));
  }

  @Test
  void testZeroDateReadsNull() throws Exception {
    Column c = new Column();
    c.text = "0000-00-00";
    RowSet rs = rowSet(c);
    assertNull(RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.of("0000-00-00"), RowSetOps.unheldText(rs, 1));

    // Same row, now a date: the text is gone.
    c.text = "2026-12-14";
    c.typed = LocalDate.of(2026, 12, 14);
    assertEquals(LocalDate.of(2026, 12, 14), RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.empty(), RowSetOps.unheldText(rs, 1));
  }

  @Test
  void testNull() throws Exception {
    Column c = new Column();
    RowSet rs = rowSet(c);
    assertNull(RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.empty(), RowSetOps.unheldText(rs, 1));
  }

  /** PostgreSQL's driver reads 24:00:00 as 23:59:59.999999999. */
  @Test
  void testEndOfDay() throws Exception {
    Column c = new Column();
    c.type = Types.TIME;
    c.text = "24:00:00";
    c.typed = LocalTime.MAX;
    RowSet rs = rowSet(c);
    assertNull(RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.of("24:00:00"), RowSetOps.unheldText(rs, 1));

    c.text = "23:59:59";
    c.typed = LocalTime.of(23, 59, 59);
    assertEquals(LocalTime.of(23, 59, 59), RowSetOps.readColumn(rs, 1));
    assertEquals(Optional.empty(), RowSetOps.unheldText(rs, 1));
  }
}
