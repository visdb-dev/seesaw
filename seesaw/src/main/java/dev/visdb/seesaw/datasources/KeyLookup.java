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
package dev.visdb.seesaw.datasources;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import dev.visdb.seesaw.utils.SsUtils;
import dev.visdb.seesaw.utils.SsUtils.KeyInfo;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Which columns of a result set are primary key columns, in the table that
 * each comes from. This is used by the library; an application gives the
 * tables' names, if needed, to
 * {@link dev.visdb.seesaw.navigate.RowsModel#create(javax.sql.RowSet, DbOps, String...)
 * RowsModel.create}, which also describes when the lookup can be wrong.
 * <p>
 * {@link DbSupport#tableColumn DbSupport.tableColumn} says where each column
 * comes from. If the driver doesn't report that, see
 * {@link DbSupport#reportsTableNames()}, the given tables' key columns
 * are matched by name.
 */
public final class KeyLookup {
  /** Where the messages point. */
  public static final String HELP_URL
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/navigate/RowsModel.html"
        + "#create(javax.sql.RowSet,dev.visdb.seesaw.datasources.DbOps,java.lang.String...)";

  /** A table; the catalog and schema are null if not known. */
  private record Table(String catalog, String schema, String name) {
    @Override
    public String toString() {
      String prefix = schema != null ? schema : catalog;
      return prefix == null ? name : prefix + "." + name;
    }
  }

  /** The table name that the application gave, "table" or "schema.table". */
  private record GivenName(String prefix, String name) {}

  private final Set<Integer> keyColumns = new TreeSet<>();
  private final List<String> tables = new ArrayList<>();
  private final List<String> warnings = new ArrayList<>();
  private List<Integer> tableKey; // null until the first table is done

  private final String query;

  private KeyLookup(String query) {
    this.query = query;
  }

  /**
   * A lookup that was not done: there are no key columns.
   * @return the empty lookup
   */
  public static KeyLookup none() {
    return new KeyLookup(null);
  }

  /**
   * Find the result set's key columns.
   *
   * @param dbSupport the database
   * @param md the result set's metadata
   * @param tableNames the tables' names, {@code table} or
   *        {@code schema.table}. If the driver reports table names, they're
   *        only checked: they must be the tables in the query. If not, these
   *        tables' key columns are found. Empty for no names, only if the
   *        driver reports table names.
   * @param query the query, for messages; may be null
   * @return the key columns; empty if there's no key
   * @throws IllegalArgumentException if a table name is needed and
   *         missing, or is wrong
   * @throws SQLException from the database
   */
  public static KeyLookup find(DbSupport dbSupport, ResultSetMetaData md,
                               List<String> tableNames, String query) throws SQLException {
    KeyLookup lookup = new KeyLookup(query);
    boolean reported = dbSupport.reportsTableNames();
    if (tableNames.isEmpty() && !reported)
      throw lookup.noTableName();
    List<GivenName> given = new ArrayList<>();
    for (String tableName : tableNames)
      given.add(lookup.parse(tableName));

    // The columns that come from a table; the index is the column - 1.
    List<TableColumn> columns = new ArrayList<>();
    for (int i = 1; i <= md.getColumnCount(); i++) {
      columns.add(reported ? dbSupport.tableColumn(md, i).orElse(null) : null);
    }
    boolean anyTable = columns.stream().anyMatch(Objects::nonNull);
    if (!anyTable && given.isEmpty())
      return lookup;

    dbSupport.runWithConnection(conn -> {
      if (anyTable)
        lookup.byTable(conn, columns, given);
      else
        lookup.byColumnName(conn, md, given, !reported);
      return null;
    });
    return lookup;
  }

  /**
   * Is this column part of its table's primary key?
   * @param column column, starting at 1
   * @return true if it is
   */
  public boolean isKey(int column) {
    return keyColumns.contains(column);
  }

  /**
   * The result set's columns that are key columns, of any table.
   * @return the columns, starting at 1, in order
   */
  public List<Integer> keyColumns() {
    return List.copyOf(keyColumns);
  }

  /**
   * One table's primary key: that of the first table which was given, or
   * else the first in the query.
   * @return the key's columns in the result set, starting at 1, in the key's
   *         order; empty if there's no key, or the query doesn't have all of
   *         it
   */
  public int[] tableKey() {
    return tableKey == null ? new int[0]
                            : tableKey.stream().mapToInt(Integer::intValue).toArray();
  }

  /**
   * What was found, for a log or report: each table with its key.
   * @return for example "APP.PART_DATA, key [PART_ID]"
   */
  public String description() {
    return tables.isEmpty() ? "no table" : String.join("; ", tables);
  }

  /**
   * Problems that may leave a key column unprotected, or protect another
   * column.
   * @return the messages, usually none
   */
  public List<String> warnings() {
    return List.copyOf(warnings);
  }

  //////////////////////////////////////////////////////////////////////////

  /** The driver says which table each column comes from. */
  private void byTable(Connection conn, List<TableColumn> columns, List<GivenName> given)
      throws SQLException {
    DatabaseMetaData dbmd = conn.getMetaData();
    Set<Table> queryTables = new LinkedHashSet<>();
    for (TableColumn tc : columns) {
      if (tc != null)
        queryTables.add(tableOf(tc));
    }
    Map<Table, GivenName> named = checkNames(conn, queryTables, given);
    // Every table's key, the given tables first; see tableKey.
    Set<Table> all = new LinkedHashSet<>(named.keySet());
    all.addAll(queryTables);

    for (Table table : all) {
      Table inDb = table;
      if (table.schema() == null && dbmd.supportsSchemasInTableDefinitions()) {
        GivenName name = named.get(table);
        inDb = name != null && name.prefix() != null ? resolve(conn, name)
                                                     : pickSchema(conn, table);
      }
      if (inDb == null)
        continue; // there's a warning
      addTable(inDb, keyOf(dbmd, inDb), name -> {
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
          TableColumn tc = columns.get(i);
          if (tc != null && tableOf(tc).equals(table) && name.equals(tc.column()))
            found.add(i + 1);
        }
        return found;
      });
    }
  }

  /**
   * If there are names, they must be the query's tables, all of them. But a
   * driver may report a subquery in FROM as a table, with its alias or a made
   * up name; then a name that's not in the query must only be in the database.
   * @return the query's tables that are named, in the order of the names
   */
  private Map<Table, GivenName> checkNames(Connection conn, Set<Table> queryTables,
                                           List<GivenName> given) throws SQLException {
    Map<Table, GivenName> named = new LinkedHashMap<>();
    List<GivenName> notInQuery = new ArrayList<>();
    for (GivenName name : given) {
      Set<Table> found = matching(conn.getMetaData(), queryTables, name);
      found.forEach(table -> named.putIfAbsent(table, name));
      if (found.isEmpty())
        notInQuery.add(name);
    }
    if (given.isEmpty() || notInQuery.isEmpty() && named.size() == queryTables.size())
      return named;

    Set<Table> notNamed = new LinkedHashSet<>(queryTables);
    notNamed.removeAll(named.keySet());
    boolean subquery = false;
    for (Table table : List.copyOf(notNamed)) {
      if (tablesInDb(conn.getMetaData(), table).isEmpty()) {
        subquery = true;
        notNamed.remove(table);
      }
    }
    for (GivenName name : notInQuery) {
      if (!subquery)
        throw error(sf("\"%s\" is not a table in the query, which has %s. Give one of those.",
                       display(name), queryTables));
      resolve(conn, name);
    }
    if (!notNamed.isEmpty())
      throw error(sf("The query also has the table %s, which is not named."
                     + " Name every table, or none.", notNamed));
    return named;
  }

  /**
   * The driver doesn't say, so match the given tables' keys by column name.
   * @param warn warn if it can be wrong
   */
  private void byColumnName(Connection conn, ResultSetMetaData md, List<GivenName> given,
                            boolean warn) throws SQLException {
    List<String> names = new ArrayList<>();
    for (int i = 1; i <= md.getColumnCount(); i++)
      names.add(md.getColumnName(i));

    Map<Table, List<String>> keys = new LinkedHashMap<>();
    for (GivenName name : given) {
      Table table = resolve(conn, name);
      keys.put(table, keyOf(conn.getMetaData(), table));
    }
    keys.forEach((table, key) -> addTable(table, key, name -> {
      List<Integer> found = new ArrayList<>();
      for (int i = 0; i < names.size(); i++) {
        if (name.equals(names.get(i)))
          found.add(i + 1);
      }
      return found;
    }));
    if (warn)
      warnByColumnName(conn, names, keys);
  }

  /** What the names of the query's columns and of the tables' columns show. */
  private void warnByColumnName(Connection conn, List<String> names,
                                Map<Table, List<String>> keys) throws SQLException {
    Set<String> tableColumns = new LinkedHashSet<>();
    boolean known = true;
    for (Table table : keys.keySet()) {
      List<String> columns = columnsInDb(conn.getMetaData(), table);
      known &= !columns.isEmpty();
      tableColumns.addAll(columns);
    }
    Set<String> other = new LinkedHashSet<>(names);
    other.removeAll(tableColumns);
    if (known && !other.isEmpty())
      warn(sf("Columns %s are not in %s. If the query has another table, give its name too;"
              + " its key columns can be edited. If a column is computed or renamed, ignore"
              + " this.", other, keys.keySet()));

    keys.forEach((table, key) -> {
      List<String> missing = new ArrayList<>(key);
      missing.removeAll(names);
      if (!missing.isEmpty())
        warn(sf("The key columns %s of %s are not in the query. If one is renamed with AS, its"
                + " field can be edited.", missing, table));
    });

    Set<String> keyNames = new LinkedHashSet<>();
    keys.values().forEach(keyNames::addAll);
    for (String name : keyNames) {
      int inQuery = Collections.frequency(names, name);
      long inKeys = keys.values().stream().filter(key -> key.contains(name)).count();
      if (inQuery > inKeys)
        warn(sf("%d columns are named \"%s\", and all are taken for key columns. If one isn't,"
                + " rename it with AS.", inQuery, name));
    }
  }

  private void warn(String msg) {
    warnings.add(message(msg));
  }

  private interface ColumnFinder {
    /** The result set's columns that are this column of the table. */
    List<Integer> find(String keyColumnName);
  }

  private void addTable(Table table, List<String> key, ColumnFinder finder) {
    List<Integer> ordered = new ArrayList<>();
    List<String> missing = new ArrayList<>();
    for (String name : key) {
      List<Integer> found = finder.find(name);
      keyColumns.addAll(found);
      if (found.isEmpty())
        missing.add(name);
      else
        ordered.add(found.get(0));
    }
    if (tableKey == null)
      tableKey = missing.isEmpty() ? ordered : List.of();
    tables.add(table + (key.isEmpty() ? ", no key" : ", key " + key)
               + (missing.isEmpty() ? "" : ", not in the query " + missing));
  }

  private static Table tableOf(TableColumn tc) {
    return new Table(tc.catalog(), tc.schema(), tc.table());
  }

  /** The key's column names, in the key's order. */
  private static List<String> keyOf(DatabaseMetaData dbmd, Table table) throws SQLException {
    return SsUtils.getPrimaryKeyInfoForTable(dbmd, table.catalog(), table.schema(), table.name())
        .stream()
        .sorted(Comparator.comparingInt(KeyInfo::keySeq))
        .map(KeyInfo::columnName)
        .toList();
  }

  //////////////////////////////////////////////////////////////////////////
  //
  // The given name
  //

  private GivenName parse(String tableName) {
    String[] parts = tableName.strip().split("\\.", -1);
    for (int i = 0; i < parts.length; i++)
      parts[i] = parts[i].strip();
    if (parts.length > 2 || List.of(parts).contains(""))
      throw error(sf("\"%s\" is not a table name. Give \"table\" or \"schema.table\".",
                     tableName));
    return parts.length == 1 ? new GivenName(null, parts[0]) : new GivenName(parts[0], parts[1]);
  }

  /** The case that the database stores a name in, if it's not quoted. */
  private static String storedCase(DatabaseMetaData dbmd, String name) throws SQLException {
    if (dbmd.storesUpperCaseIdentifiers())
      return name.toUpperCase(Locale.ROOT);
    if (dbmd.storesLowerCaseIdentifiers())
      return name.toLowerCase(Locale.ROOT);
    return name;
  }

  /** The stored case, then as typed. */
  private static Set<String> spellings(DatabaseMetaData dbmd, String name) throws SQLException {
    Set<String> spellings = new LinkedHashSet<>();
    spellings.add(storedCase(dbmd, name));
    spellings.add(name);
    return spellings;
  }

  /** The query's tables with this name; empty if none. */
  private static Set<Table> matching(DatabaseMetaData dbmd, Set<Table> queryTables,
                                     GivenName given) throws SQLException {
    Set<String> prefixes = given.prefix() == null ? null : spellings(dbmd, given.prefix());
    boolean schemas = dbmd.supportsSchemasInTableDefinitions();
    for (String name : spellings(dbmd, given.name())) {
      Set<Table> found = queryTables.stream()
          .filter(t -> t.name().equals(name))
          .filter(t -> {
            String prefix = schemas ? t.schema() : t.catalog();
            return prefixes == null || prefix == null || prefixes.contains(prefix);
          })
          .collect(Collectors.toCollection(LinkedHashSet::new));
      if (!found.isEmpty())
        return found;
    }
    return Set.of();
  }

  private static String display(GivenName given) {
    return (given.prefix() == null ? "" : given.prefix() + ".") + given.name();
  }

  /** Find the given table in the database. */
  private Table resolve(Connection conn, GivenName given) throws SQLException {
    DatabaseMetaData dbmd = conn.getMetaData();
    boolean schemas = dbmd.supportsSchemasInTableDefinitions();
    Set<String> prefixes = new LinkedHashSet<>();
    if (given.prefix() != null)
      prefixes.addAll(spellings(dbmd, given.prefix()));
    else
      prefixes.add(schemas ? conn.getSchema() : conn.getCatalog());

    Set<String> names = spellings(dbmd, given.name());
    for (String name : names) {
      for (String prefix : prefixes) {
        Table table = schemas ? new Table(null, prefix, name) : new Table(prefix, null, name);
        List<DbTable> found = tablesInDb(dbmd, table);
        if (found.stream().anyMatch(t -> !t.isSynonym()))
          return table;
        if (!found.isEmpty())
          throw synonym(given);
      }
    }
    // Oracle: a synonym that everyone can use is in the schema PUBLIC.
    if (given.prefix() == null && schemas) {
      for (String name : names) {
        if (tablesInDb(dbmd, new Table(null, "PUBLIC", name)).stream()
                .anyMatch(DbTable::isSynonym))
          throw synonym(given);
      }
    }
    throw error(sf("Table \"%s\" not found. Looked in %s %s for %s."
                   + " Check the spelling, or give \"schema.table\".",
                   display(given), schemas ? "schema" : "database", prefixes, names));
  }

  /**
   * The driver gives the table's name but not its schema. If several schemas
   * have the table, use the current schema's, with a warning.
   * @return the table; null if it's not known which one
   */
  private Table pickSchema(Connection conn, Table table) throws SQLException {
    Set<String> schemas = new LinkedHashSet<>();
    for (DbTable t : tablesInDb(conn.getMetaData(), table)) {
      if (!t.isSynonym())
        schemas.add(t.schema());
    }
    if (schemas.size() <= 1)
      return schemas.isEmpty() ? table
                               : new Table(table.catalog(), schemas.iterator().next(),
                                           table.name());
    String current = conn.getSchema();
    boolean useCurrent = schemas.contains(current);
    warn(
        sf("Table \"%s\" is in several schemas, %s, and the driver doesn't say which one the"
           + " query uses. %s Give \"schema.table\" to RowsModel.create.",
           table.name(), schemas,
           useCurrent ? sf("Using the primary key of the one in the current schema, \"%s\".",
                           current)
                      : "Its key columns can be edited."));
    if (!useCurrent) {
      tables.add(table.name() + ", unknown schema, no key");
      return null;
    }
    return new Table(table.catalog(), current, table.name());
  }

  /** A table, view or synonym in the database. */
  private record DbTable(String schema, String type) {
    boolean isSynonym() {
      return type.contains("SYNONYM");
    }
  }

  /** The tables with this name; if the schema is null, in any schema. */
  private static List<DbTable> tablesInDb(DatabaseMetaData dbmd, Table table)
      throws SQLException {
    String escape = dbmd.getSearchStringEscape();
    List<DbTable> found = new ArrayList<>();
    try (ResultSet rs = dbmd.getTables(table.catalog(), literal(table.schema(), escape),
                                       literal(table.name(), escape), null)) {
      while (rs.next()) {
        String type = Objects.requireNonNullElse(rs.getString("TABLE_TYPE"), "");
        // Some drivers also list indexes, sequences and types.
        if (type.contains("TABLE") || type.contains("VIEW") || type.contains("SYNONYM"))
          found.add(new DbTable(rs.getString("TABLE_SCHEM"), type));
      }
    }
    return found;
  }

  /** The names of the table's columns. */
  private static List<String> columnsInDb(DatabaseMetaData dbmd, Table table)
      throws SQLException {
    String escape = dbmd.getSearchStringEscape();
    List<String> found = new ArrayList<>();
    try (ResultSet rs = dbmd.getColumns(table.catalog(), literal(table.schema(), escape),
                                        literal(table.name(), escape), null)) {
      while (rs.next())
        found.add(rs.getString("COLUMN_NAME"));
    }
    return found;
  }

  /** A pattern that matches only this name. */
  private static String literal(String name, String escape) {
    if (name == null || escape == null || escape.isEmpty())
      return name;
    return name.replace(escape, escape + escape)
        .replace("_", escape + "_")
        .replace("%", escape + "%");
  }

  //////////////////////////////////////////////////////////////////////////
  //
  // Messages
  //

  private IllegalArgumentException noTableName() {
    return error("This database's driver doesn't report which table a column comes from, so"
                 + " SeeSaw can't find the primary key. Use RowsModel.create(rowSet, dbOps,"
                 + " tableNames...), or setRowSet, with the name of every table in the query;"
                 + " or give RowsModel.NO_KEY_LOOKUP if there's no key to protect.");
  }

  private IllegalArgumentException synonym(GivenName given) {
    return error(sf("\"%s\" is a synonym, and the primary key can't be looked up by a synonym."
                    + " Give the table, \"OWNER.TABLE\".", display(given)));
  }

  private IllegalArgumentException error(String msg) {
    return new IllegalArgumentException(message(msg));
  }

  private String message(String msg) {
    return message(msg, query);
  }

  /**
   * Add the query, and where to read more, to a message.
   * @param msg what's wrong and what to do
   * @param query the RowSet's query; may be null
   * @return the message
   */
  public static String message(String msg, String query) {
    return sf("%s Query: %s. See %s", msg, query == null ? "none" : query, HELP_URL);
  }
}
// vi: sw=2 ts=8
