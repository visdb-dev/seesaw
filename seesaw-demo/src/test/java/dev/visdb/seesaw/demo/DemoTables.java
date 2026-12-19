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
package dev.visdb.seesaw.demo;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Blob;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Reads every demo table into text that is the same on every server for
 * the same data: an array and its "1,2,3" text form read alike, numbers
 * without trailing zeros, times to the second where a server keeps less.
 */
final class DemoTables {
  private DemoTables() {
  }

  /**
   * @param conn the database
   * @param seconds compare times to the second only
   * @return table name to its rows, ordered by the primary key
   */
  static Map<String, List<String>> read(Connection conn, boolean seconds) throws SQLException {
    Map<String, List<String>> tables = new LinkedHashMap<>();
    for (DemoScript table : DemoScript.tables()) {
      List<String> rows = new ArrayList<>();
      try (Statement stmt = conn.createStatement();
           ResultSet rs = stmt.executeQuery("SELECT * FROM " + table.table() + " ORDER BY 1")) {
        ResultSetMetaData md = rs.getMetaData();
        while (rs.next()) {
          List<String> fields = new ArrayList<>();
          for (int i = 1; i <= md.getColumnCount(); i++)
            fields.add(md.getColumnName(i).toLowerCase(Locale.ROOT) + "="
                       + value(rs, i, md.getColumnType(i), seconds));
          rows.add(String.join(" | ", fields));
        }
      }
      tables.put(table.table(), rows);
    }
    return tables;
  }

  private static String value(ResultSet rs, int i, int type, boolean seconds)
      throws SQLException {
    Object o = rs.getObject(i);
    if (o == null)
      return "NULL";
    return switch (type) {
      case Types.ARRAY -> {
        Array a = rs.getArray(i);
        yield Arrays.stream((Object[])a.getArray()).map(String::valueOf)
            .collect(Collectors.joining(","));
      }
      case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT
          -> String.valueOf(rs.getLong(i));
      case Types.DECIMAL, Types.NUMERIC -> {
        BigDecimal d = rs.getBigDecimal(i).stripTrailingZeros();
        yield d.toPlainString();
      }
      case Types.REAL, Types.FLOAT, Types.DOUBLE -> String.valueOf(rs.getDouble(i));
      case Types.DATE -> rs.getDate(i).toLocalDate().toString();
      case Types.TIME -> {
        // getTime drops the fraction; java.time keeps it, where the driver has it
        java.time.LocalTime t;
        try {
          t = rs.getObject(i, java.time.LocalTime.class);
        } catch (SQLException ex) {
          t = rs.getTime(i).toLocalTime();
        }
        yield (seconds ? t.truncatedTo(ChronoUnit.SECONDS) : t).toString();
      }
      case Types.TIMESTAMP -> {
        var t = rs.getTimestamp(i).toLocalDateTime();
        yield (seconds ? t.truncatedTo(ChronoUnit.SECONDS) : t).toString();
      }
      case Types.BLOB, Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY -> {
        byte[] b = o instanceof Blob blob ? blob.getBytes(1, (int)blob.length())
                   : rs.getBytes(i);
        yield "bytes:" + b.length;
      }
      default -> rs.getString(i);
    };
  }
}
// vi: sw=2 ts=8
