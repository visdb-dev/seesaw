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
package dev.visdb.seesaw;

import java.awt.EventQueue;
import java.math.BigDecimal;
import java.sql.JDBCType;
import java.util.List;

import javax.sql.RowSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.mock.H2;
import dev.visdb.seesaw.mock.Util;
import dev.visdb.seesaw.navigate.RowsModel;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;

import static dev.visdb.seesaw.utils.SsComponent.ValidationSeverity.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * SsList1 matches stored values to its keys by family (issue 101): CHAR
 * padding, DECIMAL scale, Long elements and Integer keys. A stored value
 * that matches no key is a validation error; key types that can't fit the
 * column throw.
 */
public class List1KeyMatchTest {
  @BeforeAll
  static void setUpClass() throws Exception {
    Util.seesawInit();
    DbSupportFactory.setDbSupportGlobalOption(H2.getCon());
  }

  private interface Body {
    void run() throws Exception;
  }

  private static void onEdt(Body body) throws Exception {
    Exception[] ex = new Exception[1];
    EventQueue.invokeAndWait(() -> {
      try {
        body.run();
      } catch (Exception ex01) {
        ex[0] = ex01;
      }
    });
    if (ex[0] != null)
      throw ex[0];
  }

  @SuppressWarnings("serial")
  static class StringList extends SsList1<String, String> {
    StringList(JDBCType type) {
      super(type);
    }
  }

  @SuppressWarnings("serial")
  static class DecimalList extends SsList1<BigDecimal, String> {
    DecimalList() {
      super(JDBCType.DECIMAL);
    }
  }

  @SuppressWarnings("serial")
  static class IntegerList extends SsList1<Integer, String> {
    IntegerList(JDBCType type) {
      super(type);
    }
  }

  @SuppressWarnings("serial")
  static class LongList extends SsList1<Long, String> {
    LongList(JDBCType type) {
      super(type);
    }
  }

  @Test
  void testIndexOfKey() {
    List<String> s = List.of("ab", "abcde");
    assertEquals(0, SsList1.indexOfKey(s, "ab   "));
    assertEquals(1, SsList1.indexOfKey(s, "abcde"));
    assertEquals(-1, SsList1.indexOfKey(s, " ab"));
    // An equal key wins over a family match; else the first.
    assertEquals(1, SsList1.indexOfKey(List.of("ab", "ab "), "ab "));
    assertEquals(0, SsList1.indexOfKey(List.of("ab", "ab "), "ab  "));
    List<BigDecimal> d = List.of(new BigDecimal("1.5"), new BigDecimal("2"));
    assertEquals(0, SsList1.indexOfKey(d, new BigDecimal("1.50")));
    assertEquals(1, SsList1.indexOfKey(d, new BigDecimal("2.00")));
    assertEquals(-1, SsList1.indexOfKey(d, new BigDecimal("1.51")));
    List<Integer> i = List.of(1, 2);
    assertEquals(1, SsList1.indexOfKey(i, 2L));
    assertEquals(-1, SsList1.indexOfKey(i, 1L << 40));
    assertEquals(-1, SsList1.indexOfKey(i, new BigDecimal("1.5")));
    assertEquals(-1, SsList1.indexOfKey(i, "1"));
    assertEquals(-1, SsList1.indexOfKey(i, null));
  }

  private static RowSet rowSet(String chars, String decs, String bigs) throws Exception {
    RowSet rs = H2.getRowSetCleanDB("""
        CREATE TABLE tbl
        (
            tbl_pk INTEGER PRIMARY KEY,
            c_char CHARACTER(5) ARRAY,
            c_dec DECIMAL(10,2) ARRAY,
            c_big BIGINT ARRAY
        );
        INSERT INTO tbl VALUES (1, %s, %s, %s);
        """.formatted(chars, decs, bigs));
    rs.setCommand("SELECT * FROM tbl ORDER BY tbl_pk");
    return rs;
  }

  @Test
  void testPaddingScaleAndLong() throws Exception {
    SsList1<?, ?>[] l = new SsList1<?, ?>[3];
    onEdt(() -> {
      StringList c = new StringList(JDBCType.CHAR);
      c.setDisplayValues(List.of("AB", "ABCDE", "X"), List.of("ab", "abcde", "x"));
      DecimalList d = new DecimalList();
      d.setDisplayValues(List.of("one and a half", "two"),
                         List.of(new BigDecimal("1.5"), new BigDecimal("2")));
      IntegerList b = new IntegerList(JDBCType.BIGINT);
      b.setDisplayValues(List.of("one", "two", "three"), List.of(1, 2, 3));
      RowsModel rowsModel = RowsModel.create(rowSet("ARRAY['ab', 'abcde']", "ARRAY[1.5, 2]",
                                                    "ARRAY[1, 3]"));
      rowsModel.bind(c, "c_char");
      rowsModel.bind(d, "c_dec");
      rowsModel.bind(b, "c_big");
      l[0] = c;
      l[1] = d;
      l[2] = b;
    });
    onEdt(() -> {
      assertEquals(List.of("ab", "abcde"), l[0].getChosenKeys());
      assertEquals(List.of(new BigDecimal("1.5"), new BigDecimal("2")), l[1].getChosenKeys());
      assertEquals(List.of(1, 3), l[2].getChosenKeys());
      for (SsList1<?, ?> list : l)
        assertEquals(OK, list.componentValidate().severity(), list.toString());
    });
  }

  @Test
  void testUnmatchedIsAnError() throws Exception {
    SsList1<?, ?>[] l = new SsList1<?, ?>[1];
    onEdt(() -> {
      IntegerList b = new IntegerList(JDBCType.BIGINT);
      b.setDisplayValues(List.of("one", "two", "three"), List.of(1, 2, 3));
      RowsModel rowsModel = RowsModel.create(rowSet("NULL", "NULL",
                                                    "ARRAY[1, 9, 1099511627776]"));
      rowsModel.bind(b, "c_big");
      l[0] = b;
    });
    onEdt(() -> {
      assertEquals(List.of(1), l[0].getChosenKeys());
      ValidationCheck check = l[0].componentValidate();
      assertEquals(ERROR, check.severity());
      assertEquals("c_big: stored 9, 1099511627776 not in list; saving drops them",
                   check.msg());
      l[0].cleanField();
      assertEquals(OK, l[0].componentValidate().severity());
    });
  }

  @Test
  void testKeyTypeThrows() throws Exception {
    onEdt(() -> {
      IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                                                 () -> new StringList(JDBCType.INTEGER));
      assertTrue(ex.getMessage().contains("key type java.lang.String can't hold INTEGER"),
                 ex.getMessage());
      assertThrows(IllegalArgumentException.class, () -> new IntegerList(JDBCType.VARCHAR));
      // Numbers of another size are fine; each key's value is checked.
      LongList big = new LongList(JDBCType.INTEGER);
      big.setDisplayValues(List.of("small"), List.of(5L));
      ex = assertThrows(IllegalArgumentException.class,
                        () -> big.setDisplayValues(List.of("big"), List.of(1L << 40)));
      assertTrue(ex.getMessage().contains("key 1099511627776 doesn't fit INTEGER"),
                 ex.getMessage());
    });
  }

  @Test
  void testKeyFits() {
    assertTrue(SsList1.keyFits(Integer.class, Integer.class));
    assertTrue(SsList1.keyFits(Short.class, Integer.class));
    assertTrue(SsList1.keyFits(Integer.class, Long.class));
    assertTrue(SsList1.keyFits(Long.class, BigDecimal.class));
    assertTrue(SsList1.keyFits(Float.class, Double.class));
    assertTrue(SsList1.keyFits(String.class, String.class));
    // Wider: each key is looked at.
    assertFalse(SsList1.keyFits(Long.class, Integer.class));
    assertFalse(SsList1.keyFits(BigDecimal.class, Integer.class));
    assertFalse(SsList1.keyFits(Double.class, Float.class));
    assertFalse(SsList1.keyFits(Integer.class, Short.class));
  }

  static class GenericList<K> extends SsList1<K, String> {
    GenericList() {
      super(JDBCType.INTEGER);
    }
  }

  @Test
  void testUnresolvedTypeThrows() throws Exception {
    onEdt(() -> {
      IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                                                 () -> new SsList1<Integer, String>(JDBCType.INTEGER));
      System.out.println("Unresolved type message: " + ex.getMessage());
      assertTrue(ex.getMessage().startsWith("'K' unresolved"), ex.getMessage());
      assertTrue(ex.getMessage().contains("use '{ }'"), ex.getMessage());
      ex = assertThrows(IllegalArgumentException.class, () -> new GenericList<Integer>());
      assertTrue(ex.getMessage().startsWith("'K' unresolved"), ex.getMessage());
      // Resolved with "{ }", including Object.
      new SsList1<Integer, String>(JDBCType.INTEGER) { };
      new SsList1<Object, String>(JDBCType.INTEGER) { };
    });
  }
}
// vi: sw=2 ts=8
