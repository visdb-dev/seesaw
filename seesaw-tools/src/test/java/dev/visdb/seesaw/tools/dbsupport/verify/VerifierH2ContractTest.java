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
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.datasources.products.H2DbSupport;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The DbSupport contract, checked against H2 with the DbSupport an
 * application gets: every check passes or is n/a.
 */
class VerifierH2ContractTest {
  /**
   * Checks known to fail, by id. Each one is asserted to still fail, so
   * the entry is removed when the bug is fixed. None now; issue 99, a
   * VARCHAR array, was the last.
   */
  private static final Set<String> KNOWN_FAILURES = Set.of();

  @Test
  void h2DbSupportContract() throws Exception {
    try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:contract", "sa", "")) {
      DbSupport sup = DbSupportFactory.createDbSupport(conn);
      assertThat(sup).isInstanceOf(H2DbSupport.class);
      List<Result> results = Verifier.run(conn, sup,
                                          Connect.of("jdbc:h2:mem:contract", "sa", ""));
      assertThat(results).extracting(Result::id)
          .contains("V1", "V2.intarr", "V3.DECIMAL", "V3.TIME", "V3.TIMESTAMP", "V4", "V5",
                    "V6.date", "V7.dec52", "V9.TIME", "V9.TIMESTAMP", "V10.updateRow", "V10.insertRow",
                    "V10.deleteRow", "V10.getRow", "V11", "V12", "V13");
      for (Result r : results) {
        if (KNOWN_FAILURES.contains(r.id()))
          assertThat(r.status()).as("known failure fixed? remove it: " + r).isEqualTo(Status.FAIL);
        else
          assertThat(r.status()).as(r.toString()).isIn(Status.PASS, Status.NA);
      }
      // H2DbSupport answers these, and H2 can run V10 to V13, so they're checked, not n/a.
      assertThat(results).filteredOn(r -> r.id().startsWith("V3.")
                                          || r.id().startsWith("V9.") || r.id().startsWith("V1"))
          .allMatch(r -> r.status() == Status.PASS);
    }
  }
}
// vi: sw=2 ts=8
