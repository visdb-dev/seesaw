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
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.visdb.seesaw.contrib.dbsupport.samples.derby.DerbyDbSupportCreator;
import dev.visdb.seesaw.contrib.dbsupport.samples.hsqldb.HsqldbDbSupportCreator;
import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DbSupportVerify's checks for each embedded sample, through its creator,
 * against an in-memory database. Left out of the normal build; run by
 * {@code -Pdbsupport-embedded} and the dbsupport-embedded workflow.
 */
@Tag("dbsupport-embedded")
class EmbeddedSamplesVerifyTest {
  private static List<Result> verify(String url, DbSupportCreator creator) throws Exception {
    try (Connection conn = DriverManager.getConnection(url)) {
      DbSupport sup = creator.create(conn, conn.getMetaData());
      assertThat(sup).as(creator.getClass().getSimpleName() + " accepts " + url).isNotNull();
      List<Result> results = Verifier.run(conn, sup);
      for (Result r : results)
        assertThat(r.status()).as(r.toString()).isIn(Status.PASS, Status.NA);
      return results;
    }
  }

  private static void passes(List<Result> results, String... ids) {
    for (String id : ids)
      assertThat(results).filteredOn(r -> r.id().equals(id)).as(id).isNotEmpty()
          .allMatch(r -> r.status() == Status.PASS);
  }

  @Test
  void hsqldb() throws Exception {
    List<Result> results = verify("jdbc:hsqldb:mem:samples", new HsqldbDbSupportCreator());
    passes(results, "V1", "V3.DECIMAL", "V3.TIME", "V3.TIMESTAMP", "V4", "V2.intarr");
  }

  @Test
  void derby() throws Exception {
    List<Result> results = verify("jdbc:derby:memory:samples;create=true",
                                  new DerbyDbSupportCreator());
    passes(results, "V1", "V3.DECIMAL");
  }
}
// vi: sw=2 ts=8
