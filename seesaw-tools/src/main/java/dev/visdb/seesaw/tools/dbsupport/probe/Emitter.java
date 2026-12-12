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
package dev.visdb.seesaw.tools.dbsupport.probe;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import dev.visdb.seesaw.datasources.EndOfDay;
import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables.ArrayCase;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.Midnight;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P1Rownum;

/**
 * Turns facts into DbSupport code: one override per DbSupport method that
 * differs from the default, a draft DbSupport class with all of them,
 * and a draft creator. Works from facts.json alone, so
 * {@code --emit-from} can fill in a new method for every saved database.
 */
public final class Emitter {
  /** What the facts say about one method. */
  public enum Kind {
    /** the default is right */
    DEFAULT,
    /** an override, ready to use */
    OVERRIDE,
    /** an override a person must finish */
    TODO,
    /** the facts don't have what this method needs */
    NEEDS_PROBE
  }

  /**
   * One method's result.
   * @param method the method
   * @param kind what kind
   * @param code the override's code, indented for a class body; or null
   * @param imports imports the code needs
   * @param why one line on why
   */
  public record Snippet(String method, Kind kind, String code, Set<String> imports, String why) {
  }

  /** The DbSupport methods the emitter knows, in class order. */
  public static final List<String> METHODS = List.of(
      "createRownumQuery", "columnType", "fractionRounding", "endOfDayRounding",
      "supportsJavaTime",
      "emptyStringIsNull", "parseDateTime", "resolveArrayElementType");

  private static final Map<String, String> PREFIX = Map.ofEntries(
      Map.entry("h2", "H2"), Map.entry("postgresql", "PostgreSql"), Map.entry("mysql", "MySql"),
      Map.entry("mariadb", "MariaDb"), Map.entry("oracle", "Oracle"),
      Map.entry("sqlserver", "SqlServer"), Map.entry("db2", "Db2"),
      Map.entry("hsqldb", "Hsqldb"), Map.entry("derby", "Derby"), Map.entry("sqlite", "Sqlite"),
      Map.entry("duckdb", "DuckDb"));

  /**
   * The draft class's list of methods still to write, up to the "=";
   * DbSupportVerify --draft-unfinished empties it: {@value}.
   */
  public static final String NOT_WRITTEN_DECL
      = "private static final List<String> NOT_WRITTEN";

  private Emitter() {
  }

  /**
   * @param dbId database id
   * @return the class name prefix, such as SqlServer
   */
  public static String classPrefix(String dbId) {
    String p = PREFIX.get(dbId);
    if (p != null)
      return p;
    String s = dbId.replaceAll("[^A-Za-z0-9]", "");
    return s.isEmpty() ? "Unknown" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
  }

  /**
   * @param facts the facts
   * @param method one of {@link #METHODS}
   * @return the snippet
   */
  public static Snippet emit(Facts facts, String method) {
    return switch (method) {
      case "createRownumQuery" -> rownum(facts);
      case "columnType" -> columnType(facts);
      case "fractionRounding" -> rounding(facts);
      case "endOfDayRounding" -> endOfDay(facts);
      case "supportsJavaTime" -> javaTime(facts);
      case "emptyStringIsNull" -> emptyString(facts);
      case "parseDateTime" -> parseDateTime(facts);
      case "resolveArrayElementType" -> array(facts);
      default -> throw new IllegalArgumentException("unknown method " + method + "; one of "
                                                    + METHODS);
    };
  }

  /**
   * @param facts the facts
   * @return a snippet for each method
   */
  public static List<Snippet> emitAll(Facts facts) {
    List<Snippet> l = new ArrayList<>();
    METHODS.forEach(m -> l.add(emit(facts, m)));
    return l;
  }

  private static Snippet needs(String method, String fact) {
    return new Snippet(method, Kind.NEEDS_PROBE, null, Set.of(),
                       "no " + fact + " in this result");
  }

  private static Snippet dflt(String method, String why) {
    return new Snippet(method, Kind.DEFAULT, null, Set.of(), why);
  }

  private static Snippet rownum(Facts f) {
    String m = "createRownumQuery";
    if (!f.has("rownum.form"))
      return needs(m, "rownum.form");
    String form = f.str("rownum.form");
    // The probe's current template for the form; results from P1 version 1
    // saved a template without the t.* subquery, which numbers an index's
    // order on some databases.
    String template = form == null ? null
        : P1Rownum.FORMS.getOrDefault(form, f.str("rownum.template"));
    if (form == null || template == null)
      return dflt(m, "no row number form matched the unordered positions; the default"
                     + " returns null");
    String code = """
          /**
           * Row numbers in the unordered query; probed form: %s.
           * Numbered in a subquery that selects every column, so the
           * database reads the table, as the main query does, and not an
           * index of the selected columns.
           */
          @Override
          public String createRownumQuery(String selectColumns, String rownumberColumn,
                                          String tableName, String trailingClause) {
            String cols = selectColumns.strip().equals("*") ? "*"
                          : selectColumns + ", " + rownumberColumn;
            return "%s"
                .replace("{cols}", cols)
                .replace("{rn}", rownumberColumn)
                .replace("{table}", tableName)
                .replace("{trailing}", trailingClause)
                .strip();
          }
        """.formatted(form, template.replace("\"", "\\\""));
    return new Snippet(m, Kind.OVERRIDE, code, Set.of(), "form " + form);
  }

  private static Snippet rounding(Facts f) {
    String m = "fractionRounding";
    if (!f.has("rounding.DECIMAL") && !f.has("rounding.TIME") && !f.has("rounding.TIMESTAMP"))
      return needs(m, "rounding facts");
    Map<String, List<String>> byMode = new LinkedHashMap<>();
    Map<String, String> types = new LinkedHashMap<>();
    types.put("DECIMAL", "DECIMAL, NUMERIC");
    types.put("TIME", "TIME");
    types.put("TIMESTAMP", "TIMESTAMP");
    List<String> doc = new ArrayList<>();
    for (Map.Entry<String, String> e : types.entrySet()) {
      String v = f.str("rounding." + e.getKey());
      doc.add(e.getKey() + ": " + v);
      if (v != null && isMode(v))
        byMode.computeIfAbsent(v, k -> new ArrayList<>()).add(e.getValue());
    }
    if (byMode.isEmpty())
      return dflt(m, "no rounding mode found (" + String.join("; ", doc) + ")");
    StringBuilder cases = new StringBuilder();
    byMode.forEach((mode, ts) -> cases.append("      case ").append(String.join(", ", ts))
        .append(" -> Optional.of(RoundingMode.").append(mode).append(");\n"));
    StringBuilder javadoc = new StringBuilder();
    doc.forEach(d -> javadoc.append("   * ").append(d).append("<br>\n"));
    String code = """
          /**
           * Probed:<br>
        %s   */
          @Override
          public Optional<RoundingMode> fractionRounding(JDBCType type) {
            return switch (type) {
        %s      default -> Optional.empty();
            };
          }
        """.formatted(javadoc, cases);
    return new Snippet(m, Kind.OVERRIDE, code,
                       Set.of("java.math.RoundingMode", "java.sql.JDBCType", "java.util.Optional"),
                       String.join("; ", doc));
  }

  private static Snippet endOfDay(Facts f) {
    String m = "endOfDayRounding";
    if (!f.has("time.midnight") && !f.has("timestamp.midnight"))
      return needs(m, "time.midnight or timestamp.midnight");
    Map<String, String> facts = new LinkedHashMap<>();
    facts.put("TIME", f.str("time.midnight"));
    facts.put("TIMESTAMP", f.str("timestamp.midnight"));
    List<String> doc = new ArrayList<>();
    StringBuilder cases = new StringBuilder();
    facts.forEach((type, fact) -> {
      String value = type.equals("TIME") ? Midnight.TIME : Midnight.TIMESTAMP;
      doc.add(type + "(1) " + value + ": " + fact);
      EndOfDay e = Midnight.endOfDay(fact);
      if (e != null)
        cases.append("      case ").append(type).append(" -> Optional.of(EndOfDay.")
            .append(e.name()).append(");\n");
    });
    if (cases.isEmpty())
      return dflt(m, "no end of day answer (" + String.join("; ", doc) + "); a database that"
                     + " truncates or keeps every digit needs none, otherwise write it by hand");
    StringBuilder javadoc = new StringBuilder();
    doc.forEach(d -> javadoc.append("   * ").append(d).append("<br>\n"));
    String code = """
          /**
           * Probed:<br>
        %s   */
          @Override
          public Optional<EndOfDay> endOfDayRounding(JDBCType type) {
            return switch (type) {
        %s      default -> Optional.empty();
            };
          }
        """.formatted(javadoc, cases);
    return new Snippet(m, Kind.OVERRIDE, code,
                       Set.of("dev.visdb.seesaw.datasources.EndOfDay", "java.sql.JDBCType",
                              "java.util.Optional"),
                       String.join("; ", doc));
  }

  private static boolean isMode(String v) {
    return Arrays.stream(RoundingMode.values()).anyMatch(r -> r.name().equals(v));
  }

  private static Snippet javaTime(Facts f) {
    String m = "supportsJavaTime";
    if (!f.has("javatime.supported"))
      return needs(m, "javatime.supported");
    Object v = f.get("javatime.supported");
    if (v == null)
      return dflt(m, "no DATE, TIME or TIMESTAMP column was probed");
    if (Boolean.TRUE.equals(v))
      return dflt(m, "the driver reads and writes java.time");
    String code = """
          /**
           * Probed: the driver doesn't handle java.time for every type.
           */
          @Override
          public boolean supportsJavaTime() {
            return false;
          }
        """;
    return new Snippet(m, Kind.OVERRIDE, code, Set.of(), "java.time failed");
  }

  private static Snippet emptyString(Facts f) {
    String m = "emptyStringIsNull";
    if (!f.has("text.emptyStringIsNull"))
      return needs(m, "text.emptyStringIsNull");
    if (!Boolean.TRUE.equals(f.get("text.emptyStringIsNull")))
      return dflt(m, "an empty string stays an empty string");
    String code = """
          /**
           * Probed: an empty string is stored as NULL.
           */
          @Override
          public boolean emptyStringIsNull() {
            return true;
          }
        """;
    return new Snippet(m, Kind.OVERRIDE, code, Set.of(), "empty string read back as NULL");
  }

  private static Snippet parseDateTime(Facts f) {
    String m = "parseDateTime";
    if (!f.has("getString.isoParses"))
      return needs(m, "getString.isoParses");
    if (Boolean.TRUE.equals(f.get("getString.isoParses")))
      return dflt(m, "getString text is ISO");
    StringBuilder examples = new StringBuilder();
    for (String k : List.of("date", "time", "time3", "ts", "ts6")) {
      Map<String, Object> g = f.map("getString." + k);
      if (!g.isEmpty())
        examples.append("   * ").append(k).append(": \"").append(g.get("text")).append("\"")
            .append(Boolean.TRUE.equals(g.get("isoParses")) ? "" : " (not ISO)")
            .append("<br>\n");
    }
    String code = """
          /**
           * Probed getString texts:<br>
        %s   */
          @Override
          public Temporal parseDateTime(String text, JDBCType jdbcType) {
            // TODO: parse this database's text; see the examples above, and
            // seesaw-tools/README.md, "Fix: Date and time text".
            throw new UnsupportedOperationException(NOT_WRITTEN_MSG + "parseDateTime");
          }
        """.formatted(examples);
    return new Snippet(m, Kind.TODO, code,
                       Set.of("java.sql.JDBCType", "java.time.temporal.Temporal"),
                       "getString text isn't ISO");
  }

  private static Snippet array(Facts f) {
    String m = "resolveArrayElementType";
    if (!f.has("array.elementTypeMethod"))
      return needs(m, "array.elementTypeMethod");
    String how = f.str("array.elementTypeMethod");
    if ("default".equals(how) || "n/a".equals(how))
      return dflt(m, "default".equals(how) ? "the default resolves the element type"
                                           : "no ARRAY type");
    StringBuilder names = new StringBuilder();
    for (ArrayCase ac : ProbeTables.ARRAYS) {
        String k = ac.key();
      Map<String, Object> a = f.map("array." + k);
      if (!a.isEmpty())
        names.append("   * ").append(a.get("expected")).append(" array: type name \"")
            .append(a.get("typeName")).append("\"<br>\n");
    }
    String code = """
          /**
           * Probed: the default doesn't give the element type.<br>
        %s   */
          @Override
          public JDBCType resolveArrayElementType(ResultSetMetaData rmd, int columnIndex)
              throws SQLException {
            // TODO: map this database's array type names to the element type;
            // see seesaw-tools/README.md, "Fix: Array element type".
            throw new UnsupportedOperationException(NOT_WRITTEN_MSG + "resolveArrayElementType");
          }
        """.formatted(names);
    return new Snippet(m, Kind.TODO, code,
                       Set.of("java.sql.JDBCType", "java.sql.ResultSetMetaData",
                              "java.sql.SQLException"),
                       "array element type unresolved");
  }

  private static Snippet columnType(Facts f) {
    String m = "columnType";
    if (!f.has("columnType.candidates"))
      return needs(m, "columnType.candidates");
    Map<String, Object> bool = f.map("column.bool");
    List<Object> candidates = f.list("columnType.candidates");
    String jdbc = Objects.toString(bool.get("jdbcType"), null);
    boolean boolFix = jdbc != null && !jdbc.equals("BOOLEAN") && !jdbc.equals("BIT");
    if (candidates.isEmpty())
      return dflt(m, "every reported type is in its declared family");
    StringBuilder doc = new StringBuilder();
    candidates.forEach(c -> doc.append("   * ").append(c).append("<br>\n"));
    String body;
    Kind kind;
    if (boolFix && candidates.size() == 1) {
      kind = Kind.OVERRIDE;
      body = """
                // A BOOLEAN column is declared as %s; this assumes every such column
                // is a boolean.
                if ("%s".equalsIgnoreCase(md.getColumnTypeName(column))
                    && md.getPrecision(column) == %s)
                  return JDBCType.BOOLEAN;
                return super.columnType(md, column);
            """.formatted(bool.get("declared"), bool.get("typeName"), bool.get("precision"));
    } else {
      kind = Kind.TODO;
      body = """
                // TODO: correct the types listed above, where SeeSaw should treat them
                // as another type; see seesaw-tools/README.md, "Fix: Column types".
                throw new UnsupportedOperationException(NOT_WRITTEN_MSG + "columnType");
            """;
    }
    String code = """
          /**
           * Probed: reported types outside the declared type's family:<br>
        %s   */
          @Override
          public JDBCType columnType(ResultSetMetaData md, int column) throws SQLException {
        %s  }
        """.formatted(doc, body);
    return new Snippet(m, kind, code,
                       Set.of("java.sql.JDBCType", "java.sql.ResultSetMetaData",
                              "java.sql.SQLException"),
                       candidates.size() + " reported type(s) outside the declared family");
  }

  /**
   * The draft DbSupport class: every OVERRIDE and TODO snippet.
   * @param facts the facts
   * @return the class's source
   */
  public static String draftDbSupport(Facts facts) {
    String id = facts.dbId();
    String cls = classPrefix(id) + "DbSupport";
    List<Snippet> snippets = emitAll(facts);
    Set<String> imports = new TreeSet<>();
    imports.add("java.sql.Connection");
    imports.add("dev.visdb.seesaw.datasources.products.DbSupportBase");
    StringBuilder body = new StringBuilder();
    List<String> todo = new ArrayList<>();
    for (Snippet s : snippets) {
      if (s.kind() == Kind.TODO)
        todo.add('"' + s.method() + '"');
    }
    if (!todo.isEmpty())
      imports.add("java.util.List");
    for (Snippet s : snippets) {
      if (s.code() == null)
        continue;
      imports.addAll(s.imports());
      body.append('\n').append(s.code());
    }
    StringBuilder sb = new StringBuilder();
    sb.append("package dev.visdb.seesaw.contrib.dbsupport.samples.").append(id).append(";\n\n");
    String last = null;
    for (String imp : imports) {
      String group = imp.startsWith("java.") ? "java" : "other";
      if (last != null && !last.equals(group))
        sb.append('\n');
      sb.append("import ").append(imp).append(";\n");
      last = group;
    }
    sb.append("\n/**\n * DbSupport for ").append(facts.str("db.productName")).append(".\n");
    sb.append(" * <p>\n * Draft from DbSupportProbe ").append(facts.root().get("date"))
        .append(":\n * ").append(facts.str("db.productName")).append(' ')
        .append(facts.str("db.productVersion")).append(", driver ")
        .append(facts.str("driver.name")).append(' ').append(facts.str("driver.version"))
        .append(".\n */\n");
    sb.append("public class ").append(cls).append(" extends DbSupportBase {\n");
    if (!todo.isEmpty()) {
      sb.append("""
            /**
             * The methods still to write. While this isn't empty, the
             * constructor throws, so an unfinished draft can't run in an
             * application. Delete each name's line once its method is
             * written; every name has its comma, so any line can go.
             */
            %s = List.of(new String[] {
          %s  });

            private static final String NOT_WRITTEN_MSG = "%s: not written: ";

          """.formatted(NOT_WRITTEN_DECL,
                       todo.stream().map(t -> "      " + t + ",\n").collect(Collectors.joining()),
                       cls));
    }
    sb.append("  /**\n   * @param sharedConnection the shared connection\n");
    if (!todo.isEmpty())
      sb.append("   * @throws IllegalStateException while a method isn't written\n");
    sb.append("   */\n");
    sb.append("  public ").append(cls).append("(Connection sharedConnection) {\n");
    sb.append("    super(sharedConnection);\n");
    if (!todo.isEmpty()) {
      sb.append("""
              if (!NOT_WRITTEN.isEmpty())
                throw new IllegalStateException("%s is a DbSupportProbe draft; not written: "
                    + NOT_WRITTEN + ". Write each one (see its TODO), then remove it from"
                    + " NOT_WRITTEN.");
          """.formatted(cls));
    }
    sb.append("  }\n");
    sb.append(body);
    sb.append("}\n");
    return sb.toString();
  }

  /**
   * The draft creator, without {@code @ServiceProvider}; its javadoc
   * shows the annotation to add.
   * @param facts the facts
   * @return the class's source
   */
  public static String draftCreator(Facts facts) {
    String id = facts.dbId();
    String prefix = classPrefix(id);
    String product = Objects.toString(facts.str("db.productName"), "unknown");
    Object major = facts.get("db.majorVersion");
    boolean known = DbSupportFactory.databaseId(product) != null;
    String why = known
        ? "The factory's rule for the folder's id;\n      //    check the version string too for a fork."
        : "No database id for this product; the exact name.";
    String test = known
        ? "\"" + id + "\".equals(DbSupportFactory.databaseId(dbMeta.getDatabaseProductName()))"
        : "\"" + product.replace("\"", "\\\"") + "\".equals(dbMeta.getDatabaseProductName())";
    return """
        package dev.visdb.seesaw.contrib.dbsupport.samples.%1$s;

        import java.sql.Connection;
        import java.sql.DatabaseMetaData;
        import java.sql.SQLException;

        import dev.visdb.seesaw.datasources.DbSupport;
        import dev.visdb.seesaw.datasources.products.DbSupportCreator;
        import dev.visdb.seesaw.datasources.products.DbSupportFactory;

        /**
         * Creates a {@link %2$sDbSupport}.
         * <p>
         * To use it, add {@snippet :
         * @ServiceProvider(path = "SS/DbSupport/%1$s", service = DbSupportCreator.class,
         *                  position = 500)
         * }
         * An application's own creator takes a position below 1000.
         * <p>
         * Probed on %3$s %4$s (major version %5$s).
         */
        public class %2$sDbSupportCreator implements DbSupportCreator {
          @Override
          public DbSupport create(Connection sharedConnection, DatabaseMetaData dbMeta) {
            try {
              // 1. Is this my database? %6$s
              if (!%7$s)
                return null;
              // 2. Which server versions? Probed on major version %5$s.
              // 3. Which driver? Check getDriverName/getDriverMajorVersion when a
              //    method depends on the driver.
              // 4. Pick the class, or return null so the next creator is tried.
              return new %2$sDbSupport(sharedConnection);
            } catch (SQLException ex) {
              return null;
            }
          }
        }
        """.formatted(id, prefix, product, facts.str("db.productVersion"), major, why, test);
  }
}
// vi: sw=2 ts=8
