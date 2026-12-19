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

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * A database server the demo knows: its schema file in the resources,
 * its default URL, and the driver's Maven coordinates for messages.
 * The command line name is the DbSupport id, see
 * {@link dev.visdb.seesaw.datasources.products.DbSupportFactory#databaseId}.
 * A database given with {@code --schema} or {@code -s} is not a {@code DbServer}.
 */
enum DbServer {
  //         id            schema file         default URL
  H2(        "h2",         "h2.sql",           "jdbc:h2:mem:" + MainClass.DATABASE_NAME,
             "com.h2database:h2"),
  HSQLDB(    "hsqldb",     "hsqldb.sql",       "jdbc:hsqldb:mem:" + MainClass.DATABASE_NAME,
             "org.hsqldb:hsqldb"),
  DERBY(     "derby",      "derby.sql",
             "jdbc:derby:memory:" + MainClass.DATABASE_NAME + ";create=true",
             "org.apache.derby:derby"),
  MYSQL(     "mysql",      "mysql.sql",        "jdbc:mysql://localhost/" + DbServer.DATABASE,
             "com.mysql:mysql-connector-j"),
  MARIADB(   "mariadb",    "mysql.sql",        "jdbc:mariadb://localhost/" + DbServer.DATABASE,
             "org.mariadb.jdbc:mariadb-java-client"),
  POSTGRESQL("postgresql", "postgresql.sql",   "jdbc:postgresql://localhost/" + DbServer.DATABASE,
             "org.postgresql:postgresql");

  /** The database and the user on a server, when there is no {@code -p} file. */
  static final String DATABASE = "seesaw_demo";
  /** The user on a server, when there is no {@code -p} file. */
  static final String USER = "seesaw_demo";

  private final String id;
  private final String schemaFile;
  private final String defaultUrl;
  private final String driverCoordinates;

  DbServer(String id, String schemaFile, String defaultUrl, String driverCoordinates) {
    this.id = id;
    this.schemaFile = schemaFile;
    this.defaultUrl = defaultUrl;
    this.driverCoordinates = driverCoordinates;
  }

  /** @return the name used on the command line, the DbSupport id */
  String cmdName() {
    return id;
  }

  /** @return the resource path of the schema file */
  String schemaResource() {
    return "/schema/" + schemaFile;
  }

  /** @return the URL used when there is no {@code -p} file */
  String defaultUrl() {
    return defaultUrl;
  }

  /** @return groupId:artifactId of the JDBC driver */
  String driverCoordinates() {
    return driverCoordinates;
  }

  /** @return true if the database runs inside the demo; no user or password */
  boolean isEmbedded() {
    return this == H2 || this == HSQLDB || this == DERBY;
  }

  /** @return true if the server has SQL {@code ARRAY} columns */
  boolean hasArrays() {
    return this == H2 || this == HSQLDB || this == POSTGRESQL;
  }

  /** @return the names, for messages: {@code h2, hsqldb, ...} */
  static String names() {
    return Arrays.stream(values()).map(DbServer::cmdName).collect(Collectors.joining(", "));
  }

  /**
   * @param cmdName a name from the command line, or a DbSupport id
   * @return the server, empty if there is none with that name
   */
  static Optional<DbServer> forName(String cmdName) {
    if (cmdName == null)
      return Optional.empty();
    String name = cmdName.toLowerCase(Locale.ROOT);
    for (DbServer server : values()) {
      if (server.id.equals(name))
        return Optional.of(server);
    }
    return Optional.empty();
  }
}
// vi: sw=2 ts=8
