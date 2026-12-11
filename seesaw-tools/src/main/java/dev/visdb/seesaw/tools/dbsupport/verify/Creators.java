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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;

/**
 * Which creators are registered for a database, with their positions,
 * and which one wins; so a user can see that their own creator beat the
 * general one. Reads the {@code META-INF/namedservices} files that
 * {@code @ServiceProvider} writes.
 */
public final class Creators {
  /**
   * A registered creator.
   * @param folder the folder under {@link DbSupportFactory#DBSUPPORT_PATH}
   * @param className the creator's class
   * @param position its position, or null if it has none
   * @param result what create() returned: a DbSupport class name, "null",
   *        or an error
   */
  public record Entry(String folder, String className, Integer position, String result) {
  }

  private Creators() {
  }

  /**
   * The folders the factory searches, in order: exact product name, id,
   * {@code any}.
   * @param productName the product name
   * @return the folders
   */
  public static List<String> folders(String productName) {
    List<String> l = new ArrayList<>();
    l.add(productName);
    String id = DbSupportFactory.databaseId(productName);
    if (id != null && !id.equals(productName))
      l.add(id);
    l.add(DbSupportFactory.ANY);
    return l;
  }

  /**
   * Every registered creator in the folders the factory searches, in the
   * order it tries them, and what each returns for this connection.
   * @param conn the connection
   * @return the creators
   * @throws SQLException from the metadata
   */
  public static List<Entry> list(Connection conn) throws SQLException {
    DatabaseMetaData md = conn.getMetaData();
    List<Entry> l = new ArrayList<>();
    for (String folder : folders(md.getDatabaseProductName())) {
      Map<String, Integer> found = registered(folder);
      List<Map.Entry<String, Integer>> sorted = new ArrayList<>(found.entrySet());
      // Lookup's order: positioned first, ascending; then unpositioned.
      sorted.sort((a, b) -> {
        Integer pa = a.getValue();
        Integer pb = b.getValue();
        if (pa == null && pb == null)
          return 0;
        if (pa == null)
          return 1;
        if (pb == null)
          return -1;
        return Integer.compare(pa, pb);
      });
      for (Map.Entry<String, Integer> e : sorted)
        l.add(new Entry(folder, e.getKey(), e.getValue(), tryCreate(e.getKey(), conn, md)));
    }
    return l;
  }

  private static String tryCreate(String className, Connection conn, DatabaseMetaData md) {
    try {
      DbSupportCreator c = (DbSupportCreator)Class.forName(className)
          .getConstructor().newInstance();
      DbSupport sup = c.create(conn, md);
      return sup == null ? "null" : sup.getClass().getName();
    } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
      return "error: " + ex;
    }
  }

  /** Class name to position, from every namedservices file for the folder. */
  private static Map<String, Integer> registered(String folder) {
    Map<String, Integer> m = new LinkedHashMap<>();
    String res = "META-INF/namedservices/" + DbSupportFactory.DBSUPPORT_PATH + folder + "/"
                 + DbSupportCreator.class.getName();
    try {
      Enumeration<URL> urls = Creators.class.getClassLoader().getResources(res);
      while (urls.hasMoreElements()) {
        try (BufferedReader r = new BufferedReader(
            new InputStreamReader(urls.nextElement().openStream(), StandardCharsets.UTF_8))) {
          String last = null;
          String line;
          while ((line = r.readLine()) != null) {
            line = line.strip();
            if (line.startsWith("#position=") && last != null) {
              m.put(last, Integer.valueOf(line.substring("#position=".length()).strip()));
            } else if (!line.isEmpty() && !line.startsWith("#")) {
              last = line;
              m.putIfAbsent(line, null);
            }
          }
        }
      }
    } catch (IOException | NumberFormatException ex) {
      // report what was found
    }
    return m;
  }
}
// vi: sw=2 ts=8
