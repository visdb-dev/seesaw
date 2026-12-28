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

import java.sql.Connection;
import java.sql.SQLException;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Installs the DbSupport for the demo's connection the way an application
 * does: {@link DbSupportFactory#setDbSupportGlobalOption}. SeeSaw's
 * jar has one for each of the demo's databases except Derby; the demo
 * registers the contrib Derby sample in its resources, under
 * {@code META-INF/namedservices/SS/DbSupport/derby/}, at position 5000. The
 * contrib jar is an optional dependency. Without a DbSupport for the database the demo stops (E7),
 * unless {@code --allow-dbsupport-base} is given (E16).
 */
final class DemoDbSupport {
  /** The products package javadoc, "Adding a database": the samples, how to write one. */
  static final String ADDING_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "package-summary.html#adding-a-database";

  /** The products package javadoc, "Versions": why a creator refuses a server. */
  static final String VERSIONS_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "package-summary.html#versions";

  /** What may go wrong on DbSupportBase; for E7 and E16. */
  static final String RISKS = """
          What may go wrong with DbSupportBase:
            - row numbers: Example4's combo box and SyncManager may go to the wrong row;
            - rounding: how the database rounds fractions is unknown, so the
              fields can't warn about digits that would be lost;
            - dates and times: java.time is assumed to work with the driver.""";

  private DemoDbSupport() {
  }

  /**
   * @param conn the connection
   * @param allowBase run on DbSupportBase if nothing better is found
   * @return the DbSupport, which is in Globals
   * @throws DemoSetupException E7, E8, or unreadable metadata
   */
  static DbSupport install(Connection conn, boolean allowBase) {
    String product = product(conn);
    String id = DbSupportFactory.databaseId(product);
    DbSupport dbSupport;
    try {
      dbSupport = DbSupportFactory.setDbSupportGlobalOption(conn);
    } catch (RuntimeException ex) {
      // E8: the creator logged and printed why
      throw DemoSetupException.error(sf("DbSupport refused this server (%s), see above."
                                        + " See %s", product, VERSIONS_DOC), ex);
    }
    if (dbSupport == null)
      throw DemoSetupException.error(sf("Can't read the metadata of the connection to %s",
                                        product));
    if (dbSupport.getClass() == DbSupportBase.class) {
      String what = sf("No DbSupport for %s (id %s).", product, id == null ? "unknown" : id);
      String how = sf("""
          SeeSaw has one built in for H2, HSQLDB, MySQL, MariaDB, PostgreSQL and Oracle.
          For Derby the demo uses the contrib sample, when the contrib jar is on the
          classpath: build from a checkout with "mvn install", and run
          seesaw-demo-runner with -Pderby.
          For another database, see %s""", ADDING_DOC);
      if (!allowBase) {
        // E7
        throw DemoSetupException.error(sf("%s%n%s%n%s%nTo run anyway, at your own risk,"
                                          + " use --allow-dbsupport-base.",
                                          what, RISKS, how));
      }
      // E16
      DemoSetupException.warning(sf("%s Running on DbSupportBase"
                                    + " (--allow-dbsupport-base).%n%s%n%s", what, RISKS, how));
    }
    return dbSupport;
  }

  /** @return true if the DbSupport in use is plain DbSupportBase */
  static boolean isBase(DbSupport dbSupport) {
    return dbSupport != null && dbSupport.getClass() == DbSupportBase.class;
  }

  private static String product(Connection conn) {
    try {
      return conn.getMetaData().getDatabaseProductName();
    } catch (SQLException ex) {
      throw DemoSetupException.error("Can't read the connection's metadata: "
                                     + DemoLoader.sqlMessage(ex), ex);
    }
  }
}
// vi: sw=2 ts=8
