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
package dev.visdb.seesaw.contrib.dbsupport.derby;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DbSupportVerify's checks for the Derby sample, through its creator,
 * against an in-memory database. Left out of the normal build; run by
 * {@code -Pdbsupport-embedded} and the dbsupport-embedded workflow.
 */
@Tag("dbsupport-embedded")
class DerbyVerifyTest {
  /**
   * Derby doesn't commit a row changed through a result set, getRow is 0
   * after another query, and refreshRow isn't implemented; see
   * https://github.com/visdb-dev/seesaw/issues/129.
   */
  private static final Set<String> KNOWN_FAILURES
      = Set.of("V10.updateRow", "V10.insertRow", "V10.deleteRow", "V10.getRow", "V11");

  @Test
  void derby() throws Exception {
    String url = "jdbc:derby:memory:samples;create=true";
    try (Connection conn = DriverManager.getConnection(url)) {
      DbSupport sup = new DerbyDbSupportCreator().create(conn, conn.getMetaData());
      assertThat(sup).isInstanceOf(DerbyDbSupport.class);
      List<Result> results = Verifier.run(conn, sup, Connect.of(url, null, null));
      for (Result r : results) {
        if (KNOWN_FAILURES.contains(r.id()))
          assertThat(r.status()).as("known failure fixed? remove it: " + r)
              .isEqualTo(Status.FAIL);
        else
          assertThat(r.status()).as(r.toString()).isIn(Status.PASS, Status.NA);
      }
      for (String id : List.of("V1", "V3.DECIMAL", "V12", "V13"))
        assertThat(results).filteredOn(r -> r.id().equals(id)).as(id).isNotEmpty()
            .allMatch(r -> r.status() == Status.PASS);
    }
  }
}
// vi: sw=2 ts=8
