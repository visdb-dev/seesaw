/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/

package dev.visdb.seesaw.demo;

import java.io.IOException;
import java.io.Reader;
import java.lang.System.Logger;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.models.DbArray;
import dev.visdb.seesaw.models.DbCollection;
import dev.visdb.seesaw.models.DbStringCollection;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SecretMask;

import static dev.visdb.seesaw.utils.JStuff.sf;
import static dev.visdb.seesaw.utils.SsUtils.objectID;
import static java.lang.System.Logger.Level.*;

/**
 * The demo's database: connect, install the DbSupport, run the schema and
 * load the data. A problem is a {@link DemoSetupException}, already
 * reported; the demo stops before its window opens.
 * <ul>
 * <li>A {@link DbServer}: its schema from the resources, then the dataset's
 *     CSV files; without {@code -p}, the server's default URL.
 * <li>{@code --schema=FILE} with {@code -p}: that schema, then the CSV files.
 * <li>{@code -s} with {@code -p}: the user's scripts, nothing else.
 * </ul>
 * Then the images, unless {@code -i}. With {@code -n} nothing is loaded.
 */
final class DemoDatabase {
  private static final Logger logger = JStuff.getLogger();

  /** Puts the images in base_test_data; see {@link DemoScript#DEMO_IMAGES}. */
  private static final String IMAGES_SQL = "UPDATE base_test_data"
                                           + " SET ss_image = ? WHERE base_test_pk = ?";

  /** Debugging statements, H2 only; see {@link DemoScript#DEBUG}. */
  private static final boolean RUN_DEBUG_SQL_SCRIPTS = false;

  /** The nextval SQL when there is no schema to say, as with {@code -s}. */
  private static final List<String> DEFAULT_NEXTVAL = List.of("SELECT nextval('%s')");

  /** The nextval SQL of the database in use; see {@link #nextKey}. */
  private static volatile List<String> nextval = DEFAULT_NEXTVAL;

  final DemoOptions options;
  private DemoConnect connect;
  private Connection conn;
  private DbServer server;
  private DbSupport dbSupport;

  DemoDatabase(DemoOptions options) {
    this.options = options;
  }

  /**
   * The demo's data files that this setup reads, to find before anything is
   * loaded what a dataset lacks. Empty with {@code -s}.
   * @return the files
   */
  List<DemoScript> demoScripts() {
    List<DemoScript> scripts = new ArrayList<>();
    if (!options.userSqlFiles().isEmpty())
      return scripts;
    if (options.dump()) {
      scripts.addAll(DemoScript.tables());
      if (options.server() == null || options.server() == DbServer.H2)
        scripts.add(DemoScript.COMPONENTS_BLOBS);
      return scripts;
    }
    if (options.noInitializeDb())
      return scripts;
    scripts.addAll(DemoScript.tables());
    if (!options.noLoadImages())
      scripts.add(DemoScript.DEMO_IMAGES);
    return scripts;
  }

  /** Connect, install the DbSupport, load the database. */
  void run() {
    connect = DemoConnect.of(options.server(), options.propertyFile());
    logger.log(INFO, () -> sf("Connecting to %s {%s}", connect.maskedUrl(),
                              SecretMask.properties(connect.properties())));
    conn = connect.open();
    DemoDataSource.setConnect(connect);
    String id = DemoConnect.checkServer(conn, options.server());
    server = options.server() != null ? options.server() : DbServer.forName(id).orElse(null);
    logger.log(INFO, () -> sf("Connected to %s, server %s: %s", connect.maskedUrl(),
                              server == null ? id : server.cmdName(), objectID(conn)));
    dbSupport = DemoDbSupport.install(conn, options.allowDbSupportBase());

    DemoSchema schema = schema();
    if (schema != null && !schema.nextval().isEmpty()) {
      nextval = schema.nextval();
    } else {
      nextval = DEFAULT_NEXTVAL;
      if (schema != null)
        DemoSetupException.warning(sf("%s has no '%snextval:' line; new keys use %s",
                                      schema.name(), DemoSchema.DIRECTIVE, DEFAULT_NEXTVAL));
    }

    if (!options.noInitializeDb()) {
      DemoLoader loader = new DemoLoader(conn, dbSupport.supportsJavaTime(), options.verbose());
      if (!options.userSqlFiles().isEmpty()) {
        for (String file : options.userSqlFiles())
          loader.runSchema(readSchemaFile(file));
      } else {
        if (schema == null)
          throw DemoSetupException.error(sf(
              "The demo has no schema for this database (id %s). Write one with -d for the"
              + " closest server, edit it and use --schema=FILE. See %s",
              id, DemoSetupException.README));
        // Read and check every file before running anything (E10)
        List<DemoCsv> files = new ArrayList<>();
        for (DemoScript table : DemoScript.tables())
          files.add(DemoLoader.readCsv(options.dataset().resolve(table)));
        loader.runSchema(schema);
        List<DemoLoader.Prepared> prepared = new ArrayList<>();
        for (int i = 0; i < files.size(); i++)
          prepared.add(loader.prepare(files.get(i), DemoScript.tables().get(i).table()));
        for (DemoLoader.Prepared p : prepared)
          loader.insert(p);
        if (RUN_DEBUG_SQL_SCRIPTS && server == DbServer.H2)
          loader.runSchema(DemoLoader.readSchema("/" + DemoScript.DEBUG.fileName()));
      }
      if (!options.noLoadImages()) {
        if (!DemoUtil.loadBinaries(conn, options.dataset().resolve(DemoScript.DEMO_IMAGES),
                                   IMAGES_SQL, options.verbose()))
          throw DemoSetupException.error("Loading the images failed, see the log."
                                         + " Use -i to run without them.");
      }
    }
    reportNewConnection();
    setCollectionModel();
  }

  /** Report anything interesting about the connection. */
  private void reportNewConnection() {
    // TODO: create a DbSupport method "reportNewConnection"?
    if (server == DbServer.MARIADB)
      try (Statement s = conn.createStatement()) {
        // For mariadb, check if connected with unix domain socket.
        ResultSet rs = s.executeQuery(
            "SELECT host FROM information_schema.processlist WHERE id = CONNECTION_ID()");
        rs.next();
        // "localhost" (no port number) means unix domain socket.
        Object host = rs.getObject("host");
        String uds = "localhost".equals(host) ? " (Unix domain socket)" : "";
        logger.log(INFO, () -> sf("Connection host: %s%s", host, uds));
      } catch(SQLException ex) {
        logger.log(ERROR, (String)null, ex);
      }
  }

  /** @return the schema to run: {@code --schema}, else the server's; null if neither */
  private DemoSchema schema() {
    if (options.schemaFile() != null)
      return readSchemaFile(options.schemaFile());
    if (server != null)
      return DemoLoader.readSchema(server.schemaResource());
    return null;
  }

  private static DemoSchema readSchemaFile(String file) {
    try (Reader in = Files.newBufferedReader(Path.of(file))) {
      return DemoSchema.read(file, in);
    } catch (NoSuchFileException ex) {
      throw DemoSetupException.error(sf("Script '%s' not found", file));
    } catch (IOException ex) {
      throw DemoSetupException.error(sf("Reading '%s': %s", file, ex.getMessage()), ex);
    }
  }

  /**
   * Pick the collection model for {@code ss_list} from its column type:
   * ARRAY gives DbArray, text gives a comma separated DbStringCollection (E11).
   */
  private void setCollectionModel() {
    JDBCType type;
    String typeName;
    try (Statement stmt = conn.createStatement();
         ResultSet rs = stmt.executeQuery("SELECT ss_list FROM base_test_data WHERE 1 = 0")) {
      int t = rs.getMetaData().getColumnType(1);
      typeName = rs.getMetaData().getColumnTypeName(1);
      try {
        type = JDBCType.valueOf(t);
      } catch (IllegalArgumentException ex) {
        type = JDBCType.OTHER;
      }
    } catch (SQLException ex) {
      throw DemoSetupException.error(sf("Can't read base_test_data.ss_list: %s;"
                                        + " is the demo's database loaded? See %s",
                                        DemoLoader.sqlMessage(ex), DemoSetupException.README),
                                     ex);
    }
    Supplier<DbCollection> model;
    if (type == JDBCType.ARRAY) {
      model = () -> new DbArray(JDBCType.INTEGER);
    } else if (DemoLoader.isText(type)) {
      model = () -> new DbStringCollection(JDBCType.INTEGER, DbStringCollection.COMMA_SEP);
    } else {
      // E11
      throw DemoSetupException.error(sf(
          "base_test_data.ss_list is %s (%s); the demo needs an ARRAY or a character"
          + " column (text such as 1,2,3). See %s", typeName, type, DemoSetupException.README));
    }
    String found = typeName;
    logger.log(INFO, () -> sf("ss_list is %s: %s", found,
                              model.get().getClass().getSimpleName()));
    MainClass.globalHints.put("collectionModel", model);
  }

  /** @return the connection; after {@link #run()} */
  Connection getConnection() {
    return conn;
  }

  /** @return the connection settings; after {@link #run()} */
  DemoConnect getConnect() {
    return connect;
  }

  /** @return the server, null if the database isn't one the demo knows */
  DbServer getServer() {
    return server;
  }

  /** @return the DbSupport in use */
  DbSupport getDbSupport() {
    return dbSupport;
  }

  /**
   * The next key for a new row, from a sequence, the way the schema says.
   * @param conn the connection
   * @param sequence the sequence name, such as {@code supplier_data_seq}
   * @return the key
   * @throws SQLException passed through
   */
  static int nextKey(Connection conn, String sequence) throws SQLException {
    return DemoLoader.nextKey(conn, nextval, sequence);
  }

  /** {@code -d}: write the scripts in the current directory. */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  void dump() {
    DbServer s = options.server() != null ? options.server() : DbServer.H2;
    for (Path p : new DemoDump(s, options.dataset(), Path.of(".")).write())
      System.err.println("Wrote " + p);
  }
} // end final class DemoDatabase
// vi: sw=2 ts=8
