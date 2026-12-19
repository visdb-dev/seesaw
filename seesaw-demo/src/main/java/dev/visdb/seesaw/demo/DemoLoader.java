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
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.System.Logger;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * Loads the demo's database: runs a schema file, then inserts the CSV data
 * through a {@link PreparedStatement}, converting each field to the type
 * the table's column has. Every row of a table is checked before any of
 * it is inserted. Problems are a {@link DemoSetupException}, already
 * reported.
 */
final class DemoLoader {
  private static final Logger logger = JStuff.getLogger();

  /** Dates in the CSV: {@code 2003-01-05}. */
  static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
  /** Times in the CSV: {@code 08:24:30.178}. */
  static final DateTimeFormatter TIME = DateTimeFormatter.ISO_LOCAL_TIME;
  /** Timestamps in the CSV: {@code 2003-01-01 06:17:50.492522}. */
  static final DateTimeFormatter TIMESTAMP = new DateTimeFormatterBuilder()
      .append(DateTimeFormatter.ISO_LOCAL_DATE).appendLiteral(' ')
      .append(DateTimeFormatter.ISO_LOCAL_TIME).toFormatter();

  private final Connection conn;
  private final boolean javaTime;
  private final boolean verbose;

  /**
   * @param conn the database
   * @param javaTime bind dates and times as java.time; else as java.sql
   * @param verbose print each statement as it runs
   */
  DemoLoader(Connection conn, boolean javaTime, boolean verbose) {
    this.conn = conn;
    this.javaTime = javaTime;
    this.verbose = verbose;
  }

  /**
   * Open a resource as UTF-8 text.
   * @param path the resource path
   * @return the reader
   * @throws DemoSetupException if there is no such resource
   */
  static Reader resource(String path) {
    InputStream stream = MainClass.class.getResourceAsStream(path);
    if (stream == null)
      throw DemoSetupException.error(sf("Resource '%s' not found; the demo jar is incomplete",
                                        path));
    return new InputStreamReader(stream, StandardCharsets.UTF_8);
  }

  /**
   * Read a schema from the resources.
   * @param path the resource path
   * @return the schema
   */
  static DemoSchema readSchema(String path) {
    try (Reader in = resource(path)) {
      return DemoSchema.read(path.substring(path.lastIndexOf('/') + 1), in);
    } catch (IOException ex) {
      throw DemoSetupException.error(sf("Reading '%s': %s", path, ex.getMessage()), ex);
    }
  }

  /**
   * Read a CSV file from the resources.
   * @param path the resource path
   * @return the table data
   */
  static DemoCsv readCsv(String path) {
    try (Reader in = resource(path)) {
      return DemoCsv.read(path.startsWith("/") ? path.substring(1) : path, in);
    } catch (IOException ex) {
      throw DemoSetupException.error(sf("Reading '%s': %s", path, ex.getMessage()), ex);
    }
  }

  /**
   * Run every statement of the schema. A statement whose failure the schema
   * allows, with {@code ignore-error}, may fail with that SQLState.
   * @param schema the schema
   */
  void runSchema(DemoSchema schema) {
    try (Statement stmt = conn.createStatement()) {
      stmt.setQueryTimeout(SETUP_TIMEOUT);
      for (DemoSchema.Statement s : schema.statements()) {
        if (verbose)
          System.err.println(s.sql() + ";");
        try {
          stmt.execute(s.sql());
        } catch (SQLException ex) {
          if (s.ignoreState() != null && s.ignoreState().equals(ex.getSQLState())) {
            logger.log(DEBUG, () -> sf("%s:%d: ignored %s: %s", schema.name(), s.line(),
                                       ex.getSQLState(), ex.getMessage()));
            continue;
          }
          throw schemaError(schema, s, ex);
        }
      }
    } catch (SQLException ex) {
      throw DemoSetupException.error(sf("%s: %s", schema.name(), sqlMessage(ex)), ex);
    }
  }

  private static DemoSetupException schemaError(DemoSchema schema, DemoSchema.Statement s,
                                                SQLException ex) {
    String sql = s.sql();
    if (sql.regionMatches(true, 0, "DROP", 0, 4)) {
      // E12
      return DemoSetupException.error(sf(
          "%s:%d: dropping the demo's old table or sequence failed: %s%n    %s%n"
          + "Drop it by hand, or use -n to run on the tables as they are. See %s",
          schema.name(), s.line(), sqlMessage(ex), sql, DemoSetupException.README), ex);
    }
    // E9
    return DemoSetupException.error(sf(
        "%s:%d: the database refused a schema statement: %s%n    %s%nSee %s",
        schema.name(), s.line(), sqlMessage(ex), sql, DemoSetupException.README), ex);
  }

  /** @return the SQLState and message, for errors */
  static String sqlMessage(SQLException ex) {
    String msg = sf("SQLState %s: %s", ex.getSQLState(), ex.getMessage());
    if (isTimeout(ex))
      msg += sf("%n    Timed out after %d seconds. Another program may hold a lock on the"
                + " table, for example a second copy of the demo or an open transaction"
                + " in a database tool; run one demo per database.", SETUP_TIMEOUT);
    return msg;
  }

  /**
   * Seconds a setup statement (schema, inserts, images) may wait, so that
   * a table locked by another program gives an error instead of a hang.
   */
  static final int SETUP_TIMEOUT = 30;

  /** @return true if the statement was canceled by its query timeout */
  static boolean isTimeout(SQLException ex) {
    // PostgreSQL reports a canceled statement (57014), not SQLTimeoutException
    return ex instanceof SQLTimeoutException || "57014".equals(ex.getSQLState());
  }

  /** A table column, as the database describes it. */
  record Column(String name, int index, JDBCType type, String typeName,
                        boolean text) {}

  /**
   * A table's rows, checked and converted, ready to insert.
   * @param csv the data
   * @param table the table
   * @param targets the table column of each CSV column
   * @param values the converted rows
   */
  record Prepared(DemoCsv csv, String table, List<Column> targets, List<Object[]> values) {}

  /**
   * Insert a CSV file's rows into its table. Every row is checked and
   * converted first (E10); then the rows are inserted (E9).
   * @param csv the data
   * @param table the table
   * @return the number of rows inserted
   */
  int loadTable(DemoCsv csv, String table) {
    return insert(prepare(csv, table));
  }

  /**
   * Check a CSV file against its table and convert every field (E10).
   * Nothing is inserted.
   * @param csv the data
   * @param table the table
   * @return the rows to insert
   */
  Prepared prepare(DemoCsv csv, String table) {
    Map<String, Column> columns = tableColumns(csv, table);
    List<Column> targets = new ArrayList<>();
    for (String name : csv.columns()) {
      Column col = columns.get(name);
      if (col == null)
        throw csvError(csv, 0, sf("column '%s' is not in table %s, which has %s",
                                  name, table, columns.keySet()));
      targets.add(col);
    }
    for (Column col : columns.values()) {
      if (!csv.columns().contains(col.name()) && csv.type(col.name()) == null)
        throw csvError(csv, 0, sf("table %s has column '%s', which the file neither has"
                                  + " nor describes in its comments", table, col.name()));
    }
    for (String name : csv.columns()) {
      if (csv.type(name) == null)
        throw csvError(csv, 0, sf("column '%s' has no type in the comment table", name));
      checkType(csv, name, columns.get(name));
    }

    List<Object[]> values = new ArrayList<>();
    for (DemoCsv.Row row : csv.rows()) {
      Object[] v = new Object[targets.size()];
      for (int i = 0; i < targets.size(); i++)
        v[i] = convert(csv, row, csv.columns().get(i), row.fields().get(i), targets.get(i));
      values.add(v);
    }
    return new Prepared(csv, table, targets, values);
  }

  /**
   * Insert checked rows (E9).
   * @param prepared from {@link #prepare}
   * @return the number of rows inserted
   */
  int insert(Prepared prepared) {
    DemoCsv csv = prepared.csv();
    String table = prepared.table();
    List<Column> targets = prepared.targets();
    List<Object[]> values = prepared.values();
    String sql = sf("INSERT INTO %s (%s) VALUES (%s)", table, String.join(", ", csv.columns()),
                    String.join(", ", csv.columns().stream().map(c -> "?").toList()));
    if (verbose)
      System.err.println(sql + "  -- " + csv.name());
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setQueryTimeout(SETUP_TIMEOUT);
      for (int r = 0; r < values.size(); r++) {
        Object[] v = values.get(r);
        for (int i = 0; i < v.length; i++) {
          if (v[i] == null)
            ps.setNull(i + 1, targets.get(i).type().getVendorTypeNumber());
          else
            ps.setObject(i + 1, v[i]);
        }
        try {
          ps.executeUpdate();
        } catch (SQLException ex) {
          DemoCsv.Row row = csv.rows().get(r);
          // E9
          throw DemoSetupException.error(sf(
              "%s:%d: the database refused the row: %s%n    %s%nSee %s",
              csv.name(), row.line(), sqlMessage(ex), String.join(",", nulls(row.fields())),
              DemoSetupException.README), ex);
        }
      }
    } catch (SQLException ex) {
      throw DemoSetupException.error(sf("%s: %s%n    %s", csv.name(), sqlMessage(ex), sql), ex);
    }
    logger.log(DEBUG, () -> sf("%s: %d rows into %s", csv.name(), values.size(), table));
    return values.size();
  }

  private static List<String> nulls(List<String> fields) {
    return fields.stream().map(f -> f == null ? "" : f).toList();
  }

  private Map<String, Column> tableColumns(DemoCsv csv, String table) {
    Map<String, Column> map = new LinkedHashMap<>();
    try (Statement stmt = conn.createStatement()) {
      stmt.setQueryTimeout(SETUP_TIMEOUT);
      try (ResultSet rs = stmt.executeQuery("SELECT * FROM " + table + " WHERE 1 = 0")) {
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
          String name = md.getColumnName(i).toLowerCase(Locale.ROOT);
          JDBCType type = jdbcType(md.getColumnType(i));
          map.put(name, new Column(name, i, type, md.getColumnTypeName(i), isText(type)));
        }
      }
    } catch (SQLException ex) {
      throw DemoSetupException.error(sf("%s: can't read table %s: %s; did the schema run?",
                                        csv.name(), table, sqlMessage(ex)), ex);
    }
    return map;
  }

  private static JDBCType jdbcType(int type) {
    try {
      return JDBCType.valueOf(type);
    } catch (IllegalArgumentException ex) {
      return JDBCType.OTHER;
    }
  }

  static boolean isText(JDBCType type) {
    return switch (type) {
      case CHAR, VARCHAR, LONGVARCHAR, NCHAR, NVARCHAR, LONGNVARCHAR, CLOB, NCLOB -> true;
      default -> false;
    };
  }

  /** What a CSV generic type or a column type holds, for checking one against the other. */
  enum Kind { TEXT, INTEGER, DECIMAL, FLOAT, BOOLEAN, DATE, TIME, TIMESTAMP, ARRAY,
                      BINARY, OTHER }

  private static Kind kind(JDBCType type) {
    return switch (type) {
      case CHAR, VARCHAR, LONGVARCHAR, NCHAR, NVARCHAR, LONGNVARCHAR, CLOB, NCLOB -> Kind.TEXT;
      case TINYINT, SMALLINT, INTEGER, BIGINT -> Kind.INTEGER;
      case DECIMAL, NUMERIC -> Kind.DECIMAL;
      case REAL, FLOAT, DOUBLE -> Kind.FLOAT;
      case BOOLEAN, BIT -> Kind.BOOLEAN;
      case DATE -> Kind.DATE;
      case TIME -> Kind.TIME;
      case TIMESTAMP -> Kind.TIMESTAMP;
      case ARRAY -> Kind.ARRAY;
      case BINARY, VARBINARY, LONGVARBINARY, BLOB -> Kind.BINARY;
      default -> Kind.OTHER;
    };
  }

  /** @return the kind of a CSV generic type such as {@code DECIMAL(25,2)} */
  static Kind kind(String csvType) {
    if (csvType.endsWith("ARRAY"))
      return Kind.ARRAY;
    String base = csvType.replaceFirst("\\s*\\(.*", "").strip();
    if (base.equals("DOUBLE PRECISION"))
      return Kind.FLOAT;
    try {
      return kind(JDBCType.valueOf(base));
    } catch (IllegalArgumentException ex) {
      return Kind.OTHER;
    }
  }

  /** @return the element type of a CSV array type: {@code INTEGER} for {@code INTEGER ARRAY} */
  static String elementType(String csvType) {
    return csvType.substring(0, csvType.length() - "ARRAY".length()).strip();
  }

  private static void checkType(DemoCsv csv, String name, Column col) {
    Kind want = kind(csv.type(name));
    Kind have = kind(col.type());
    boolean ok = want == have
                 || want == Kind.ARRAY && have == Kind.TEXT
                 || want == Kind.TEXT && have == Kind.OTHER
                 || (want == Kind.INTEGER || want == Kind.DECIMAL || want == Kind.FLOAT)
                    && (have == Kind.INTEGER || have == Kind.DECIMAL || have == Kind.FLOAT);
    if (!ok)
      throw csvError(csv, 0, sf("column '%s' is %s in the file, but %s (%s) in the table",
                                name, csv.type(name), col.typeName(), col.type()));
  }

  private Object convert(DemoCsv csv, DemoCsv.Row row, String name, String field, Column col) {
    if (field == null)
      return null;
    String csvType = csv.type(name);
    Kind want = kind(csvType);
    try {
      if (want == Kind.ARRAY) {
        List<String> elements = DemoCsv.arrayElements(field);
        String elementType = elementType(csvType);
        Object[] array = new Object[elements.size()];
        for (int i = 0; i < array.length; i++)
          array[i] = kind(elementType) == Kind.INTEGER
                     ? (Object)Integer.valueOf(elements.get(i)) : elements.get(i);
        if (col.text())
          return String.join(",", elements);
        return conn.createArrayOf(elementType, array);
      }
      return switch (kind(col.type())) {
        case TEXT, OTHER -> field;
        case INTEGER -> col.type() == JDBCType.BIGINT ? (Object)Long.valueOf(field)
                        : (Object)Integer.valueOf(field);
        case DECIMAL -> new BigDecimal(field);
        case FLOAT -> Double.valueOf(field);
        case BOOLEAN -> parseBoolean(field);
        case DATE -> {
          LocalDate d = LocalDate.parse(field, DATE);
          yield javaTime ? d : java.sql.Date.valueOf(d);
        }
        case TIME -> {
          LocalTime t = LocalTime.parse(field, TIME);
          yield javaTime ? t : java.sql.Time.valueOf(t);
        }
        case TIMESTAMP -> {
          LocalDateTime ts = LocalDateTime.parse(field, TIMESTAMP);
          yield javaTime ? ts : java.sql.Timestamp.valueOf(ts);
        }
        case ARRAY, BINARY -> throw new IllegalArgumentException(
            sf("the demo can't load %s columns from CSV", col.typeName()));
      };
    } catch (NumberFormatException | DateTimeParseException ex) {
      throw csvError(csv, row.line(), sf("column '%s': '%s' is not %s", name, field, csvType));
    } catch (IllegalArgumentException ex) {
      throw csvError(csv, row.line(), sf("column '%s': '%s': %s", name, field, ex.getMessage()));
    } catch (SQLException ex) {
      throw csvError(csv, row.line(), sf("column '%s': '%s': the driver can't make an array: %s",
                                         name, field, sqlMessage(ex)));
    }
  }

  private static Boolean parseBoolean(String field) {
    return switch (field.toLowerCase(Locale.ROOT)) {
      case "true", "1" -> Boolean.TRUE;
      case "false", "0" -> Boolean.FALSE;
      default -> throw new IllegalArgumentException("not a boolean: true, false, 1 or 0");
    };
  }

  /** E10: the file doesn't match its table; nothing of the table was inserted. */
  private static DemoSetupException csvError(DemoCsv csv, int line, String what) {
    String where = line > 0 ? sf("%s:%d", csv.name(), line) : csv.name();
    return DemoSetupException.error(sf("%s: %s. Nothing was inserted. See %s",
                                       where, what, DemoSetupException.README));
  }

  /**
   * Get the next key from a sequence, the way the schema's {@code nextval}
   * lines say.
   * @param conn the database
   * @param nextval the schema's nextval SQL
   * @param sequence the sequence name
   * @return the key
   * @throws SQLException passed through
   */
  static int nextKey(Connection conn, List<String> nextval, String sequence)
      throws SQLException {
    int key = -1;
    try (Statement stmt = conn.createStatement()) {
      for (int i = 0; i < nextval.size(); i++) {
        String sql = sf(nextval.get(i), sequence);
        if (i < nextval.size() - 1) {
          stmt.execute(sql);
        } else {
          try (ResultSet rs = stmt.executeQuery(sql)) {
            if (!rs.next())
              throw new SQLException(sf("'%s' returned no row", sql));
            key = rs.getInt(1);
          }
        }
      }
    }
    return key;
  }
}
// vi: sw=2 ts=8
