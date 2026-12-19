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

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * {@code -d [server]}: write SQL scripts that create and load the demo's
 * database by hand, in the current directory.
 * <ul>
 * <li>{@code dump.<server>.schema.sql}, a copy of the server's schema;
 * <li>{@code dump.<server>.<group>.sql}, or {@code dump.<dataset>.<server>.<group>.sql}
 *     with {@code --dataset}: INSERT statements made from the CSV files, with
 *     the server's literals;
 * <li>for H2, also the script that loads the images with {@code FILE_READ}.
 * </ul>
 * Run the schema first, then the groups in order.
 */
final class DemoDump {
  private final DbServer server;
  private final DemoDataset dataset;
  private final Path dir;

  /**
   * @param server the server the scripts are for
   * @param dataset where the data comes from
   * @param dir where the files go
   */
  DemoDump(DbServer server, DemoDataset dataset, Path dir) {
    this.server = server;
    this.dataset = dataset;
    this.dir = dir;
  }

  /** @return the dump file names, in the order they run */
  List<String> fileNames() {
    List<String> names = new ArrayList<>();
    names.add(schemaName());
    for (DemoScript.Group group : DemoScript.Group.values())
      names.add(dataName(group.dirName()));
    if (server == DbServer.H2)
      names.add(dataName(blobsBaseName()));
    return names;
  }

  private String schemaName() {
    return sf("dump.%s.schema.sql", server.cmdName());
  }

  private String dataName(String what) {
    return dataset.isUnnamed() ? sf("dump.%s.%s.sql", server.cmdName(), what)
           : sf("dump.%s.%s.%s.sql", dataset.name(), server.cmdName(), what);
  }

  private static String blobsBaseName() {
    String name = DemoScript.COMPONENTS_BLOBS.fileName();
    return name.substring(0, name.length() - ".sql".length());
  }

  /**
   * Write the files.
   * @return the paths written
   */
  List<Path> write() {
    List<Path> written = new ArrayList<>();
    try {
      Path schema = dir.resolve(schemaName());
      try (Reader in = DemoLoader.resource(server.schemaResource());
           Writer out = Files.newBufferedWriter(schema, StandardCharsets.UTF_8)) {
        in.transferTo(out);
      }
      written.add(schema);
      for (DemoScript.Group group : DemoScript.Group.values()) {
        Path path = dir.resolve(dataName(group.dirName()));
        try (Writer out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
          out.write(sf("-- The %s data of the seesaw-demo, dataset %s, for %s.%n"
                       + "-- Written by seesaw-demo -d from the CSV files;"
                       + " run %s first.%n%n",
                       group.dirName(), dataset.displayName(), server.cmdName(),
                       schemaName()));
          for (DemoScript table : group.tables()) {
            String resource = dataset.resolve(table);
            writeInserts(out, DemoLoader.readCsv(resource), table.table());
          }
        }
        written.add(path);
      }
      if (server == DbServer.H2) {
        Path path = dir.resolve(dataName(blobsBaseName()));
        try (Reader in = DemoLoader.resource(dataset.resolve(DemoScript.COMPONENTS_BLOBS));
             Writer out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
          in.transferTo(out);
        }
        written.add(path);
      }
    } catch (IOException ex) {
      throw DemoSetupException.error(sf("-d: writing in %s: %s", dir.toAbsolutePath(),
                                        ex.getMessage()), ex);
    }
    return written;
  }

  private void writeInserts(Writer out, DemoCsv csv, String table) throws IOException {
    out.write(sf("-- %s%n", csv.name()));
    String prefix = sf("INSERT INTO %s (%s) VALUES (", table, String.join(", ", csv.columns()));
    for (DemoCsv.Row row : csv.rows()) {
      List<String> literals = new ArrayList<>();
      for (int i = 0; i < csv.columns().size(); i++) {
        String column = csv.columns().get(i);
        String type = csv.type(column);
        if (type == null)
          throw DemoSetupException.error(sf("%s: column '%s' has no type in the comment table",
                                            csv.name(), column));
        literals.add(literal(csv, row, type, row.fields().get(i)));
      }
      out.write(prefix + String.join(", ", literals) + ");\n");
    }
    out.write("\n");
  }

  /**
   * @param csvType the CSV generic type
   * @param field the CSV field, null for NULL
   * @return the SQL literal for this server
   */
  String literal(DemoCsv csv, DemoCsv.Row row, String csvType, String field) {
    if (field == null)
      return "NULL";
    DemoLoader.Kind kind = DemoLoader.kind(csvType);
    return switch (kind) {
      case INTEGER, DECIMAL, FLOAT -> field;
      case BOOLEAN -> Boolean.parseBoolean(field) || field.equals("1") ? "TRUE" : "FALSE";
      case DATE -> typed("DATE", field);
      case TIME -> typed("TIME", server == DbServer.DERBY ? field.replaceFirst("\\..*", "")
                                 : field);
      case TIMESTAMP -> typed("TIMESTAMP", field);
      case ARRAY -> array(csv, row, csvType, field);
      default -> string(field);
    };
  }

  private String typed(String type, String value) {
    // Derby has no typed literals; it converts a string on assignment.
    return server == DbServer.DERBY ? string(value) : type + " " + string(value);
  }

  private String array(DemoCsv csv, DemoCsv.Row row, String csvType, String field) {
    List<String> elements;
    try {
      elements = DemoCsv.arrayElements(field);
    } catch (IllegalArgumentException ex) {
      throw DemoSetupException.error(sf("%s:%d: '%s': %s", csv.name(), row.line(), field,
                                        ex.getMessage()));
    }
    if (!server.hasArrays())
      return string(String.join(",", elements));
    if (elements.isEmpty())
      return server == DbServer.POSTGRESQL ? "'{}'" : "ARRAY[]";
    boolean numeric = DemoLoader.kind(DemoLoader.elementType(csvType)) != DemoLoader.Kind.TEXT;
    List<String> literals = numeric ? elements : elements.stream().map(this::string).toList();
    return "ARRAY[" + String.join(",", literals) + "]";
  }

  /** @return a quoted string; MySQL and MariaDB also need backslashes doubled */
  String string(String value) {
    String s = value.replace("'", "''");
    if (server == DbServer.MYSQL || server == DbServer.MARIADB)
      s = s.replace("\\", "\\\\");
    return "'" + s + "'";
  }
}
// vi: sw=2 ts=8
