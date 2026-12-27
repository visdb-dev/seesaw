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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
 * table's name, if needed, to
 * {@link dev.visdb.seesaw.navigate.RowsModel#create(javax.sql.RowSet, DbOps, String)
 * RowsModel.create}, which also describes when the lookup can be wrong.
 * <p>
 * {@link DbSupport#tableColumn DbSupport.tableColumn} says where each column
 * comes from. If the driver doesn't report that, see
 * {@link DbSupport#reportsTableNames()}, the given table's key columns
 * are matched by name.
 */
public final class KeyLookup {
  /** Where the messages point. */
  public static final String HELP_URL
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/navigate/RowsModel.html"
        + "#create(javax.sql.RowSet,dev.visdb.seesaw.datasources.DbOps,java.lang.String)";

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
   * @param tableName the table's name, {@code table} or {@code schema.table}.
   *        If the driver reports table names, it's only checked: it must be a
   *        table in the query, and the key columns of every table are found.
   *        If not, only this table's key columns are found. May be null if
   *        the driver reports table names.
   * @param query the query, for messages; may be null
   * @return the key columns; empty if there's no key
   * @throws IllegalArgumentException if the table name is needed and
   *         missing, or is wrong
   * @throws SQLException from the database
   */
  public static KeyLookup find(DbSupport dbSupport, ResultSetMetaData md, String tableName,
                               String query) throws SQLException {
    KeyLookup lookup = new KeyLookup(query);
    if (tableName == null && !dbSupport.reportsTableNames())
      throw lookup.noTableName();
    GivenName given = tableName == null ? null : lookup.parse(tableName);

    // The columns that come from a table; the index is the column - 1.
    List<TableColumn> columns = new ArrayList<>();
    for (int i = 1; i <= md.getColumnCount(); i++) {
      columns.add(dbSupport.reportsTableNames() ? dbSupport.tableColumn(md, i).orElse(null)
                                                : null);
    }
    boolean anyTable = columns.stream().anyMatch(Objects::nonNull);
    if (!anyTable && given == null)
      return lookup;

    dbSupport.runWithConnection(conn -> {
      if (anyTable)
        lookup.byTable(conn, columns, given);
      else
        lookup.byColumnName(conn, md, given);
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
   * One table's primary key: that of the table which was given, or else the
   * first in the query.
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
   * Problems that leave it unknown which table is meant.
   * @return the messages, usually none
   */
  public List<String> warnings() {
    return List.copyOf(warnings);
  }

  //////////////////////////////////////////////////////////////////////////

  /** The driver says which table each column comes from. */
  private void byTable(Connection conn, List<TableColumn> columns, GivenName given)
      throws SQLException {
    DatabaseMetaData dbmd = conn.getMetaData();
    Set<Table> queryTables = new LinkedHashSet<>();
    for (TableColumn tc : columns) {
      if (tc != null)
        queryTables.add(tableOf(tc));
    }
    Set<Table> givenTables = given == null ? Set.of() : matching(dbmd, queryTables, given);
    // Every table's key, the given table first; see tableKey.
    Set<Table> all = new LinkedHashSet<>(givenTables);
    all.addAll(queryTables);

    for (Table table : all) {
      Table inDb = table;
      if (table.schema() == null && dbmd.supportsSchemasInTableDefinitions())
        inDb = givenTables.contains(table) && given.prefix() != null ? resolve(conn, given)
                                                                     : pickSchema(conn, table);
      if (inDb == null)
        continue; // there's a warning
      List<String> key = keyOf(dbmd, inDb);
      addTable(inDb, key, name -> {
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

  /** The driver doesn't say, so match the given table's key by column name. */
  private void byColumnName(Connection conn, ResultSetMetaData md, GivenName given)
      throws SQLException {
    List<String> names = new ArrayList<>();
    for (int i = 1; i <= md.getColumnCount(); i++)
      names.add(md.getColumnName(i));
    Table table = resolve(conn, given);
    addTable(table, keyOf(conn.getMetaData(), table), name -> {
      List<Integer> found = new ArrayList<>();
      for (int i = 0; i < names.size(); i++) {
        if (name.equals(names.get(i)))
          found.add(i + 1);
      }
      return found;
    });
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

  private Set<Table> matching(DatabaseMetaData dbmd, Set<Table> queryTables, GivenName given)
      throws SQLException {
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
    throw error(sf("\"%s\" is not a table in the query, which has %s. Give one of those.",
                   display(given), queryTables));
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
    warnings.add(message(
        sf("Table \"%s\" is in several schemas, %s, and the driver doesn't say which one the"
           + " query uses. %s Give \"schema.table\" to RowsModel.create.",
           table.name(), schemas,
           useCurrent ? sf("Using the primary key of the one in the current schema, \"%s\".",
                           current)
                      : "Its key columns can be edited.")));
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
                 + " tableName), or setRowSet with a table name; or give"
                 + " RowsModel.NO_KEY_LOOKUP if there's no key to protect.");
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
