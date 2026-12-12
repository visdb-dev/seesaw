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
package dev.visdb.seesaw.contrib.dbsupport.samples;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.contrib.dbsupport.samples.derby.DerbyDbSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Why DerbyDbSupport's row number query selects {@code t.*}: Derby reads a
 * query whose columns are all in one index from that index, so the plain
 * {@code ROW_NUMBER() OVER ()} form numbers such a query in index order,
 * not in the order {@code SELECT *} reads the table.
 */
@Tag("dbsupport-embedded")
class DerbyRownumOrderTest {
  /** ID to row number, from a query with ID and RN columns. */
  private static Map<Integer, Integer> numbers(Statement st, String sql) throws SQLException {
    Map<Integer, Integer> m = new HashMap<>();
    try (ResultSet rs = st.executeQuery(sql)) {
      while (rs.next())
        m.put(rs.getInt("ID"), rs.getInt("RN"));
    }
    return m;
  }

  @Test
  void numbersFollowTheTable() throws Exception {
    try (Connection conn = DriverManager.getConnection("jdbc:derby:memory:rownum;create=true");
         Statement st = conn.createStatement()) {
      st.execute("CREATE TABLE R (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), NOTE VARCHAR(20))");
      st.execute("CREATE INDEX R_NAME ON R (NAME)");
      for (int i = 1; i <= 6; i++)
        st.execute("INSERT INTO R VALUES (" + i + ", 'n" + (7 - i) + "', 'x')");
      // Change the table's order: ID 2 now comes last.
      st.execute("DELETE FROM R WHERE ID = 2");
      st.execute("INSERT INTO R VALUES (7, 'aa', 'x')");
      st.execute("INSERT INTO R VALUES (2, 'b', 'x')");

      // Positions as the main query reads the rows.
      Map<Integer, Integer> position = new HashMap<>();
      try (ResultSet rs = st.executeQuery("SELECT * FROM R")) {
        int n = 0;
        while (rs.next())
          position.put(rs.getInt("ID"), ++n);
      }
      assertThat(position).containsEntry(2, 7);

      DerbyDbSupport sup = new DerbyDbSupport(conn);
      for (String cols : new String[] {"ID", "ID, NAME", "*"}) {
        for (String trailing : new String[] {"", "ORDER BY NAME", "ORDER BY ID DESC"}) {
          String sql = sup.createRownumQuery(cols, "RN", "R", trailing);
          assertThat(numbers(st, sql)).as(sql).isEqualTo(position);
        }
      }

      // The plain form, key only: Derby reads the key's index.
      String plain = "SELECT * FROM (SELECT ID, ROW_NUMBER() OVER () AS RN FROM R) q";
      assertThat(numbers(st, plain)).as(plain).isNotEqualTo(position).containsEntry(2, 2);
    }
  }
}
// vi: sw=2 ts=8
