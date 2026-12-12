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
package dev.visdb.seesaw.tools.dbsupport.verify;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V1 on Derby. Derby answers {@code SELECT ID} from the primary key's
 * index, in key order, but {@code SELECT *} from the table, in the order
 * rows are stored; after a delete and insert the two differ. V1 compares
 * row numbers with the {@code SELECT *} order, as an application's main
 * query reads the rows; it used {@code SELECT ID} and so failed a correct
 * query.
 */
class VerifierDerbyRownumTest {
  /** The probe's ROW_NUMBER() form, which numbers the table's own order. */
  private static final class DerbyRownum extends DbSupportBase {
    DerbyRownum(Connection conn) {
      super(conn);
    }

    @Override
    public String createRownumQuery(String selectColumns, String rownumberColumn,
                                    String tableName, String trailingClause) {
      return ("SELECT * FROM (SELECT " + selectColumns + ", ROW_NUMBER() OVER () AS "
              + rownumberColumn + " FROM " + tableName + ") q " + trailingClause).strip();
    }

    @Override
    public boolean supportsJavaTime() {
      return false;
    }
  }

  /**
   * The probe's old plain form numbers the table's own order, so it passes
   * on SSPROBE_ROWS; on SSPROBE_IDX, selecting only ID, Derby reads the
   * key's index, in key order, and after a delete and insert the numbers
   * are wrong.
   */
  @Test
  void rownumAfterDeleteAndInsert() throws Exception {
    try (Connection conn = DriverManager.getConnection("jdbc:derby:memory:v1rownum;create=true")) {
      List<Result> results = Verifier.run(conn, new DerbyRownum(conn));
      List<Result> v1 = results.stream().filter(r -> r.id().equals("V1")).toList();
      assertThat(v1).hasSize(17);
      assertThat(v1.stream().filter(r -> !r.detail().contains("indexed NAME")))
          .hasSize(9)
          .allSatisfy(r -> assertThat(r.status()).as(r.toString()).isEqualTo(Status.PASS));
      assertThat(v1).anyMatch(r -> r.detail().equals("ORDER BY NAME after delete and insert"));
      assertThat(v1).anyMatch(r -> r.detail().startsWith(
                                       "ORDER BY NAME, ID only, indexed NAME after delete")
                                   && r.status() == Status.FAIL);
    }
  }
}
// vi: sw=2 ts=8
