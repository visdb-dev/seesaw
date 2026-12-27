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

import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.Samples;

/**
 * The Markdown report, made from facts.json; ready to paste into a
 * "DbSupport report" issue.
 */
public final class Report {
  /** Where a report goes. */
  public static final String ISSUE_URL
      = "https://github.com/visdb-dev/seesaw/issues/new?template=dbsupport-report.yml";

  private Report() {
  }

  /** What a check's facts mean, where the ids don't say it. */
  private static final Map<String, String> EXPLAIN = Map.of(
      "P11", "What the driver does when a row is changed through a result set with auto"
             + " commit on. `commit.*`: does another connection see the change at once?"
             + " `key.lookup`: the names the result set's metadata gives, the key columns"
             + " getPrimaryKeys finds with them, as SeeSaw looks, and with a null catalog and"
             + " schema. `row.inserted`: where the new row is before the query runs again.",
      "P9", "`metadata.reported`: what the driver's DatabaseMetaData methods return, at"
            + " run time, for a scroll insensitive result set. `metadata.observed`: what"
            + " such a result set did when the probe updated, inserted and deleted rows.");

  /** Fact id and label, for the summary table. */
  private static final String[][] SUMMARY = {
    {"rownum.form", "Row number form (createRownumQuery)"},
    {"rounding.DECIMAL", "DECIMAL rounding"},
    {"rounding.TIME", "TIME rounding"},
    {"rounding.TIMESTAMP", "TIMESTAMP rounding"},
    {"time.midnight", "TIME(1) 23:59:59.96"},
    {"timestamp.midnight", "TIMESTAMP(1) 2026-12-31 23:59:59.96"},
    {"javatime.supported", "java.time (supportsJavaTime)"},
    {"getString.isoParses", "getString text is ISO (parseDateTime)"},
    {"text.emptyStringIsNull", "Empty string is NULL (emptyStringIsNull)"},
    {"text.tooLong", "'abcdefgh' into VARCHAR(5)"},
    {"text.lengthUnit", "VARCHAR length counts"},
    {"number.smallintOverflow", "40000 into SMALLINT"},
    {"number.decimalOverflow", "12345.67 into DECIMAL(5,2)"},
    {"array.elementTypeMethod", "Array element type (resolveArrayElementType)"},
    {"columnType.candidates", "Reported types outside the declared family"},
    {"columnInfo.digitMismatches", "ColumnInfo digit mismatches"},
    {"o2.candidates", "O2 candidates (vendor getObject classes)"},
    {"compare.caseInsensitive", "'d' = 'D'"},
    {"generatedKeys", "Generated keys"},
    {"rowset.updatableWithoutKey", "Updatable without a primary key"},
    {"resultset.scrollInsensitiveUpdatable", "Scroll insensitive, updatable result sets"},
    {"rowset.jdbcRowSetWorks", "JdbcRowSet works with this driver"},
    {"commit.updateRow", "updateRow() with auto commit on"},
    {"commit.insertRow", "insertRow() with auto commit on"},
    {"commit.deleteRow", "deleteRow() with auto commit on"},
    {"getRow.afterQuery", "getRow() after another query on the connection"},
    {"row.cancel", "Canceling an edit"},
    {"key.found", "Primary key found with the metadata's names"},
    {"row.inserted", "An inserted row is"},
    {"rownum.unorderedRepeatable", "Unordered query repeats its order"},
    {"seesaw.dbSupport", "DbSupport chosen today"},
  };

  /**
   * @param f the facts
   * @return the report
   */
  public static String markdown(Facts f) {
    StringBuilder sb = new StringBuilder();
    sb.append("# DbSupport probe: ").append(f.str("db.productName")).append(' ')
        .append(f.str("db.productVersion")).append("\n\n");
    Object tool = f.root().get("tool");
    String toolName = tool instanceof Map<?, ?> m ? String.valueOf(m.get("name")) : "DbSupportProbe";
    String seesaw = tool instanceof Map<?, ?> m ? String.valueOf(m.get("seesaw")) : "unknown";
    sb.append(Samples.generated(String.valueOf(f.root().get("date")), toolName, seesaw,
                                f.str("jdk.version"))).append(".\n\n");
    sb.append("To send this report, open a [DbSupport report](").append(ISSUE_URL)
        .append(") issue and paste this file; then paste facts.json, and the verify.md of a"
                + " DbSupportVerify run, into comments.\n\n");

    sb.append("## Environment\n\n| | |\n|---|---|\n");
    row(sb, "Database id", f.str("db.id"));
    row(sb, "Product", f.str("db.productName") + " " + f.str("db.productVersion"));
    row(sb, "Version", f.str("db.majorVersion") + "." + f.str("db.minorVersion"));
    row(sb, "Driver", f.str("driver.name") + " " + f.str("driver.version"));
    row(sb, "JDBC", f.str("jdbc.majorVersion") + "." + f.str("jdbc.minorVersion"));
    row(sb, "JDK", f.str("jdk.version"));
    row(sb, "URL", f.str("url"));
    row(sb, "Driver properties", f.has("driver.properties") ? f.str("driver.properties")
                                 : "not recorded");
    row(sb, "JVM args", f.has("jvm.args") ? f.str("jvm.args") : "not recorded");
    row(sb, "Probe", Facts.compact(tool) + ", " + f.root().get("date"));
    sb.append('\n');

    List<Attention.Item> attention = Attention.of(f);
    sb.append("## Needs attention\n\n");
    if (attention.isEmpty())
      sb.append("Nothing.\n\n");
    for (Attention.Item i : attention) {
      sb.append("- **").append(i.check()).append("**: ").append(i.text()).append(". See [")
          .append(i.section()).append("](").append(i.url()).append(").\n");
    }
    if (!attention.isEmpty())
      sb.append("\nThe hints say what to look at; they are not code to copy.\n\n");

    sb.append("## Summary\n\n| Fact | Result |\n|---|---|\n");
    for (String[] s : SUMMARY) {
      if (f.has(s[0]))
        row(sb, s[1], Facts.compact(f.get(s[0])));
    }
    sb.append('\n');

    sb.append("## Suggested DbSupport overrides\n\n");
    for (Emitter.Snippet s : Emitter.emitAll(f)) {
      sb.append("- **").append(s.method()).append("**: ")
          .append(switch (s.kind()) {
            case DEFAULT -> "default";
            case OVERRIDE -> "override";
            case TODO -> "override, to finish";
            case NEEDS_PROBE -> "needs a probe run";
          })
          .append("; ").append(cell(s.why())).append('\n');
    }
    sb.append('\n');
    for (Emitter.Snippet s : Emitter.emitAll(f)) {
      if (s.code() != null)
        sb.append("```java\n").append(s.code()).append("```\n\n");
    }

    sb.append("## Checks\n\n");
    for (Map<String, Object> c : f.checks()) {
      sb.append("### ").append(c.get("id")).append(' ').append(c.get("title")).append(" (")
          .append(Attention.status(f, String.valueOf(c.get("id")))).append(")\n\n");
      for (Attention.Item i : attention) {
        if (i.check().equals(c.get("id")))
          sb.append("**Attention:** ").append(i.text()).append(". See [").append(i.section())
              .append("](").append(i.url()).append(").\n\n");
      }
      String stale = f.staleness(c);
      if (stale != null)
        sb.append("**Out of date:** ").append(stale).append(".\n\n");
      String explain = EXPLAIN.get(String.valueOf(c.get("id")));
      if (explain != null)
        sb.append(explain).append("\n\n");
      if (c.get("reason") != null)
        sb.append(c.get("reason")).append("\n\n");
      if (c.get("facts") instanceof Map<?, ?> facts) {
        for (Map.Entry<?, ?> e : facts.entrySet()) {
          sb.append("- `").append(e.getKey()).append("`: ").append(Facts.compact(e.getValue()))
              .append('\n');
        }
        sb.append('\n');
      }
      if (c.get("notes") instanceof List<?> notes) {
        for (Object n : notes)
          sb.append("> ").append(n).append("\n");
        sb.append('\n');
      }
      if (c.get("attempts") instanceof List<?> attempts && !attempts.isEmpty()) {
        sb.append("<details><summary>SQL tried (").append(attempts.size())
            .append(")</summary>\n\n");
        for (Object o : attempts) {
          if (!(o instanceof Map<?, ?> a))
            continue;
          sb.append("- ").append(a.get("what")).append(": `").append(a.get("sql"))
              .append("`\n  ");
          if (a.get("error") != null)
            sb.append("error: ").append(Facts.compact(a.get("error")));
          else
            sb.append("-> ").append(Facts.compact(a.get("result")));
          sb.append('\n');
        }
        sb.append("\n</details>\n\n");
      }
    }

    setup(sb, f.root().get("setup"));
    return sb.toString();
  }

  /** The setup facts: one row per table and column type tried. */
  private static void setup(StringBuilder sb, Object setup) {
    sb.append("## Setup\n\n");
    if (!(setup instanceof Map<?, ?> m)) {
      sb.append("No setup facts.\n");
      return;
    }
    sb.append("Mode: ").append(m.get("mode")).append(".\n\n");
    if (!(m.get("tables") instanceof Map<?, ?> tables))
      return;
    sb.append("| Table | Columns | Result |\n|---|---|---|\n");
    for (Map.Entry<?, ?> e : tables.entrySet()) {
      String table = "SSPROBE_" + String.valueOf(e.getKey()).toUpperCase(java.util.Locale.ROOT);
      if (e.getValue() instanceof Map<?, ?> tried) {
        for (Map.Entry<?, ?> t : tried.entrySet())
          tableRow(sb, table, "ID, V " + t.getKey(), String.valueOf(t.getValue()));
      } else {
        String v = String.valueOf(e.getValue());
        if (v.startsWith("failed: ") || v.startsWith("missing: ") || v.equals("existing"))
          tableRow(sb, table, "", v);
        else
          tableRow(sb, table, v, "created");
      }
    }
  }

  private static void tableRow(StringBuilder sb, String a, String b, String c) {
    sb.append("| ").append(cell(a)).append(" | ").append(cell(b)).append(" | ").append(cell(c))
        .append(" |\n");
  }

  private static void row(StringBuilder sb, String k, String v) {
    sb.append("| ").append(k).append(" | ").append(cell(v)).append(" |\n");
  }

  private static String cell(String v) {
    return v == null ? "" : v.replace("|", "\\|").replace("\n", " ");
  }
}
// vi: sw=2 ts=8
