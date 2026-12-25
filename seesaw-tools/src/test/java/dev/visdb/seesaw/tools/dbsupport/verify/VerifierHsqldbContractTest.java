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

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.datasources.products.HsqldbDbSupport;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The DbSupport contract, checked against HSQLDB with the DbSupport an
 * application gets: every check passes or is n/a.
 */
class VerifierHsqldbContractTest {
  @Test
  void hsqldbDbSupportContract() throws Exception {
    String url = "jdbc:hsqldb:mem:contract";
    try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
      DbSupport sup = DbSupportFactory.createDbSupport(conn);
      assertThat(sup).isInstanceOf(HsqldbDbSupport.class);
      List<Result> results = Verifier.run(conn, sup, Connect.of(url, "sa", ""));
      for (Result r : results)
        assertThat(r.status()).as(r.toString()).isIn(Status.PASS, Status.NA);
      // These must be checked, not n/a.
      for (String id : List.of("V1", "V3.DECIMAL", "V3.TIME", "V3.TIMESTAMP", "V4", "V2.intarr",
                               "V10.updateRow", "V10.insertRow", "V10.deleteRow", "V10.getRow",
                               "V11", "V12", "V13"))
        assertThat(results).filteredOn(r -> r.id().equals(id)).as(id).isNotEmpty()
            .allMatch(r -> r.status() == Status.PASS);
    }
  }
}
// vi: sw=2 ts=8
