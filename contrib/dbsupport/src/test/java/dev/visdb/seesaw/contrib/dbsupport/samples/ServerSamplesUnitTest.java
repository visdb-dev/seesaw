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

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.contrib.dbsupport.samples.mariadb.MariaDbDbSupport;
import dev.visdb.seesaw.contrib.dbsupport.samples.mysql.MySqlDbSupport;
import dev.visdb.seesaw.contrib.dbsupport.samples.oracle.OracleDbSupport;
import dev.visdb.seesaw.contrib.dbsupport.samples.postgresql.PostgreSqlDbSupport;
import dev.visdb.seesaw.datasources.ColumnInfo;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server samples' methods that need no server: MySQL column digits,
 * Oracle date text, the row number queries. The servers themselves are
 * checked by DbSupportVerify in the weekly servers workflow.
 */
class ServerSamplesUnitTest {
  /** OracleDbSupport's constructor checks the driver; this one passes. */
  private static final Connection CONN = CreatorsTest.conn(null, CreatorsTest.TS);

  /** Metadata for one column, as MySQL Connector/J reports it. */
  private static ResultSetMetaData column(int type, int precision, int scale) {
    return (ResultSetMetaData)Proxy.newProxyInstance(
        ServerSamplesUnitTest.class.getClassLoader(),
        new Class<?>[] {ResultSetMetaData.class},
        (p, m, a) -> switch (m.getName()) {
          case "getColumnType" -> type;
          case "getPrecision" -> precision;
          case "getScale" -> scale;
          case "getColumnTypeName" -> JDBCType.valueOf(type).getName();
          case "getCatalogName" -> "db";
          case "getTableName" -> "t";
          case "getColumnName" -> "c" + precision;
          default -> throw new UnsupportedOperationException(m.getName());
        });
  }

  private static Optional<Integer> mysqlFraction(int type, int precision, int scale)
      throws Exception {
    return new MySqlDbSupport(CONN).columnInfo(column(type, precision, scale), 1)
        .fractionDigits();
  }

  @Test
  void mysqlFractionDigitsFromPrecision() throws Exception {
    // As probed: TIME 10, TIME(1) 12, TIME(3) 14; DATETIME 19, (1) 21, (6) 26; scale 0.
    assertThat(mysqlFraction(Types.TIME, 10, 0)).contains(0);
    assertThat(mysqlFraction(Types.TIME, 12, 0)).contains(1);
    assertThat(mysqlFraction(Types.TIME, 14, 0)).contains(3);
    assertThat(mysqlFraction(Types.TIMESTAMP, 19, 0)).contains(0);
    assertThat(mysqlFraction(Types.TIMESTAMP, 21, 0)).contains(1);
    assertThat(mysqlFraction(Types.TIMESTAMP, 26, 0)).contains(6);
    // A driver that reports the scale: used as is.
    assertThat(mysqlFraction(Types.TIMESTAMP, 26, 6)).contains(6);
    // Unknown shapes: empty, with a WARNING, rather than a guess.
    assertThat(mysqlFraction(Types.TIME, 11, 0)).isEmpty();
    assertThat(mysqlFraction(Types.TIMESTAMP, 30, 0)).isEmpty();
    assertThat(mysqlFraction(Types.TIMESTAMP, 8, 0)).isEmpty();
    // Other types: the default.
    ColumnInfo dec = new MySqlDbSupport(CONN).columnInfo(column(Types.DECIMAL, 5, 2), 1);
    assertThat(dec.integerDigits()).contains(3);
    assertThat(dec.fractionDigits()).contains(2);
  }

  @Test
  void oracleDateText() {
    OracleDbSupport sup = new OracleDbSupport(CONN);
    assertThat(sup.parseDateTime("2026-11-23 00:00:00", JDBCType.DATE))
        .isEqualTo(LocalDate.of(2026, 11, 23));
    // A DATE with a time can't be a LocalDate.
    assertThat(sup.parseDateTime("2026-11-23 10:15:30", JDBCType.DATE)).isNull();
    assertThat(sup.parseDateTime("2026-11-23", JDBCType.DATE))
        .isEqualTo(LocalDate.of(2026, 11, 23));
    assertThat(sup.parseDateTime("2026-11-23 10:15:30.123456", JDBCType.TIMESTAMP))
        .isEqualTo(LocalDateTime.of(2026, 11, 23, 10, 15, 30, 123_456_000));
    assertThat(sup.parseDateTime("junk", JDBCType.DATE)).isNull();
  }

  @Test
  void rownumQueries() {
    assertThat(new PostgreSqlDbSupport(CONN)
                   .createRownumQuery("ID, NAME", "rn", "T", "ORDER BY NAME"))
        .isEqualTo("SELECT ID, NAME, rn FROM (SELECT t.*, ROW_NUMBER() OVER () AS rn FROM T t) q"
                   + " ORDER BY NAME");
    assertThat(new MySqlDbSupport(CONN).createRownumQuery("*", "rn", "T", ""))
        .isEqualTo("SELECT * FROM (SELECT t.*, ROW_NUMBER() OVER () AS rn FROM T t) q");
    assertThat(new MariaDbDbSupport(CONN).createRownumQuery("ID", "rn", "T", ""))
        .isEqualTo("SELECT ID, rn FROM (SELECT t.*, ROWNUM() AS rn FROM T t) q");
    assertThat(new OracleDbSupport(CONN).createRownumQuery("ID", "rn", "T", "ORDER BY ID"))
        .isEqualTo("SELECT ID, rn FROM (SELECT t.*, ROWNUM AS rn FROM T t) q ORDER BY ID");
  }
}
// vi: sw=2 ts=8
