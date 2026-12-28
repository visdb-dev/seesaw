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
package dev.visdb.seesaw.datasources.products;

import java.lang.System.Logger.Level;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.openide.util.lookup.Lookups;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsUtils;

import static java.lang.System.Logger.Level.ERROR;

/**
 * Generate DbSupport instances;
 * Searches for classes that can create them.
 * See {@link DbSupportCreator}.
 * <p>
 * Creators are looked up in these folders, in order, and the first
 * creator that returns non null wins:
 * <ol>
 * <li>{@code SS/DbSupport/<exact product name>}, the
 *     {@link DatabaseMetaData#getDatabaseProductName()} string.
 * <li>{@code SS/DbSupport/<id>}, the short lowercase id from
 *     {@link #databaseId(String)}, for example {@code sqlserver}.
 *     Skipped when there is no id, or when it is the same as the
 *     product name.
 * <li>{@code SS/DbSupport/any}, for creators that examine the metadata
 *     themselves; for example a fork that reports another product's name.
 * <li>If no creator matched, a plain {@link DbSupportBase} with default
 *     behavior is used, and an error is logged.
 * </ol>
 */
// Would be nice to have this run automatically. Might need a "using" method
// somewhere that initializes database related stuff.
public class DbSupportFactory {
  private DbSupportFactory() {}
  private static final System.Logger logger = JStuff.getLogger();

  /** The folder that holds the creator folders: {@value}. */
  public static final String DBSUPPORT_PATH = "SS/DbSupport/";
  /** The folder, under {@link #DBSUPPORT_PATH}, searched last: {@value}. */
  public static final String ANY = "any";

  /** Where the no creator message points: the package javadoc, "Adding a database". */
  private static final String ADDING_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "package-summary.html#adding-a-database";

  /**
   * Product name prefix, compared ignoring case, to database id.
   * More specific prefixes must come first.
   */
  private static final List<Map.Entry<String, String>> PRODUCT_IDS = List.of(
      Map.entry("H2", "h2"),
      Map.entry("PostgreSQL", "postgresql"),
      Map.entry("MySQL", "mysql"),
      Map.entry("MariaDB", "mariadb"),
      Map.entry("Oracle", "oracle"),
      Map.entry("Microsoft SQL Server", "sqlserver"),
      Map.entry("DB2", "db2"),
      Map.entry("HSQL Database Engine", "hsqldb"),
      Map.entry("Apache Derby", "derby"),
      Map.entry("SQLite", "sqlite"),
      Map.entry("DuckDB", "duckdb"));

  /**
   * The short lowercase id for a database product, used as the folder name
   * for its creators, see {@link DbSupportCreator}.
   * The product name is matched by prefix, ignoring case; for example
   * "Microsoft SQL Server" is {@code sqlserver}, and both "Db2" and
   * "DB2/LINUXX8664" are {@code db2}.
   * <p>
   * Note that MariaDB reports "MySQL" through MySQL's driver, and several
   * PostgreSQL forks report "PostgreSQL"; the id doesn't tell them apart.
   *
   * @param productName from {@link DatabaseMetaData#getDatabaseProductName()}
   * @return the id, or null if the product is not known
   */
  public static String databaseId(String productName) {
    if (productName == null)
      return null;
    String name = productName.strip().toLowerCase(Locale.ROOT);
    for (Map.Entry<String, String> e : PRODUCT_IDS) {
      if (name.startsWith(e.getKey().toLowerCase(Locale.ROOT)))
        return e.getValue();
    }
    return null;
  }

  /**
   * Create a DbSupport that works with the specified connection according
   * to its metadata; put it into the CentralLookup.
   * It replaces any
   * {@code DbSupport} that might already be in there.
   * See {@link SsUtils#dbSupport()} for best access method.
   * The connection is used as the shared connection and to
   * examine DatabaseMetaData.
   * See {@link #createDbSupport(Connection)}.
   * @param sharedConnection
   * @return the DbSupport instance that is put into CentralLookup;
   *         null only if the connection's metadata can't be read
   */
  public static DbSupport setDbSupportGlobalOption(Connection sharedConnection) {
    DbSupport dbSupport = createDbSupport(sharedConnection);
    if (dbSupport != null)
      Globals.setOption(DbSupport.class, dbSupport);
    return dbSupport;
  }

  /**
   * Create a DbSupport that works with the specified connection according
   * to its metadata.
   * The connection is used as the shared connection and to
   * examine DatabaseMetaData.
   * The creators are searched as described in {@link DbSupportFactory};
   * if none matches, a {@link DbSupportBase} is returned.
   * @param sharedConnection
   * @return the DbSupport instance;
   *         null only if the connection's metadata can't be read
   */
  public static DbSupport createDbSupport(Connection sharedConnection) {
    DatabaseMetaData dbMeta;
    String productName;
    try {
      dbMeta = sharedConnection.getMetaData();
      productName = dbMeta.getDatabaseProductName();
    } catch (SQLException ex) {
      logger.log(ERROR, (String) null, ex);
      return null;
    }
    String id = databaseId(productName);
    logger.log(Level.INFO, () -> "Creating DbSupport for " + productName
        + (id != null ? " (id " + id + ")" : ""));

    DbSupport dbSupport = tryCreators(productName, sharedConnection, dbMeta);
    if (dbSupport == null && id != null && !id.equals(productName))
      dbSupport = tryCreators(id, sharedConnection, dbMeta);
    if (dbSupport == null)
      dbSupport = tryCreators(ANY, sharedConnection, dbMeta);
    if (dbSupport == null) {
      logger.log(ERROR, () -> "No DbSupportCreator for " + productName
          + ", using DbSupportBase defaults; row numbers, rounding and dates may be"
          + " wrong. Use a sample or write one; see " + ADDING_DOC);
      dbSupport = new DbSupportBase(sharedConnection);
    }
    return dbSupport;
  }

  private static DbSupport tryCreators(String folder, Connection sharedConnection,
                                       DatabaseMetaData dbMeta) {
    if (folder == null || folder.isEmpty())
      return null;
    for (DbSupportCreator creator
        : Lookups.forPath(DBSUPPORT_PATH + folder).lookupAll(DbSupportCreator.class)) {
      DbSupport dbSupport = creator.create(sharedConnection, dbMeta);
      if (dbSupport != null) {
        logger.log(Level.INFO, () -> "DbSupport " + dbSupport.getClass().getName()
            + " from " + creator.getClass().getName() + " in " + DBSUPPORT_PATH + folder);
        return dbSupport;
      }
    }
    return null;
  }
}
// vi: sw=2 ts=8
