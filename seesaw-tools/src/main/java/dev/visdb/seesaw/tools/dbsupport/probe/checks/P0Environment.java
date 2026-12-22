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
package dev.visdb.seesaw.tools.dbsupport.probe.checks;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.probe.Check;
import dev.visdb.seesaw.tools.dbsupport.probe.CheckRecord;
import dev.visdb.seesaw.tools.dbsupport.probe.ProbeContext;

/**
 * P0: product, versions, driver, JDBC, identifiers, which DbSupport the
 * factory picks today. The probe fills the report header and the facts
 * file name from it.
 */
public final class P0Environment implements Check {
  @Override
  public String id() {
    return "P0";
  }

  @Override
  public int version() {
    return 1;
  }

  @Override
  public String title() {
    return "Environment";
  }

  @Override
  public void run(ProbeContext ctx, CheckRecord rec) throws SQLException {
    DatabaseMetaData md = ctx.conn().getMetaData();
    rec.fact("db.productName", md.getDatabaseProductName());
    rec.fact("db.productVersion", md.getDatabaseProductVersion());
    rec.fact("db.id", DbSupportFactory.databaseId(md.getDatabaseProductName()));
    rec.fact("db.majorVersion", safeInt(() -> md.getDatabaseMajorVersion()));
    rec.fact("db.minorVersion", safeInt(() -> md.getDatabaseMinorVersion()));
    rec.fact("driver.name", md.getDriverName());
    rec.fact("driver.version", md.getDriverVersion());
    rec.fact("driver.majorVersion", md.getDriverMajorVersion());
    rec.fact("driver.minorVersion", md.getDriverMinorVersion());
    rec.fact("jdbc.majorVersion", safeInt(() -> md.getJDBCMajorVersion()));
    rec.fact("jdbc.minorVersion", safeInt(() -> md.getJDBCMinorVersion()));
    rec.fact("jdk.version", System.getProperty("java.version"));
    rec.fact("url", ctx.connect().redactedUrl());
    rec.fact("driver.properties", ctx.connect().driverPropertiesText());
    rec.fact("jvm.args", Connect.jvmArgsText());
    rec.fact("identifiers.quote", md.getIdentifierQuoteString());
    rec.fact("identifiers.case", md.storesUpperCaseIdentifiers() ? "upper"
                                 : md.storesLowerCaseIdentifiers() ? "lower"
                                 : md.storesMixedCaseIdentifiers() ? "mixed" : "unknown");
    rec.fact("transactions.defaultIsolation", md.getDefaultTransactionIsolation());
    List<String> types = new ArrayList<>();
    try (ResultSet rs = md.getTypeInfo()) {
      while (rs.next())
        types.add(rs.getString("TYPE_NAME"));
    } catch (SQLException ex) {
      ctx.failed(rec, "type names", "DatabaseMetaData.getTypeInfo()", ex);
    }
    rec.fact("typeInfo.names", types);
    try {
      DbSupport sup = DbSupportFactory.createDbSupport(ctx.conn());
      rec.fact("seesaw.dbSupport", sup == null ? null : sup.getClass().getName());
    } catch (RuntimeException ex) {
      ctx.failed(rec, "DbSupportFactory", "DbSupportFactory.createDbSupport(conn)", ex);
    }
  }

  private interface IntCall {
    int get() throws SQLException;
  }

  private static Integer safeInt(IntCall c) {
    try {
      return c.get();
    } catch (SQLException | RuntimeException | AbstractMethodError ex) {
      return null;
    }
  }
}
// vi: sw=2 ts=8
