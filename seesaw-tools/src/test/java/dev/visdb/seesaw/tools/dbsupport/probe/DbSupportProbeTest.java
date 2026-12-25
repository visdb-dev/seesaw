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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.visdb.seesaw.tools.dbsupport.CommandLine;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Run the probe against an in-memory H2.
 */
class DbSupportProbeTest {
  private static final String URL = "jdbc:h2:mem:probetest;DB_CLOSE_DELAY=-1";

  @TempDir
  Path tmp;

  private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
  private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

  private int run(String... args) {
    outBytes.reset();
    errBytes.reset();
    return DbSupportProbe.run(args, new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                              new PrintStream(errBytes, true, StandardCharsets.UTF_8));
  }

  private String out() {
    return outBytes.toString(StandardCharsets.UTF_8);
  }

  private String err() {
    return errBytes.toString(StandardCharsets.UTF_8);
  }

  @Test
  void probeH2() throws Exception {
    Path out = tmp.resolve("h2");
    Path saved = tmp.resolve("probe-results");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--out", out.toString(),
                   "--save-to", saved.toString())).as(err()).isZero();
    for (String f : List.of("facts.json", "report.md", "probe.log", "H2DbSupport.java",
                            "H2DbSupportCreator.java", "snippets/createRownumQuery.java",
                            "snippets/fractionRounding.java"))
      assertThat(out.resolve(f)).exists();

    Facts facts = Facts.read(out.resolve("facts.json"));
    for (Map<String, Object> c : facts.checks())
      assertThat(c.get("status")).as(c.get("id") + " " + c.get("reason")).isEqualTo("ran");
    assertThat(facts.str("array.elementTypeMethod")).isEqualTo("default");
    assertThat(out()).doesNotContain("ATTENTION", "Needs attention", "--creator")
        .contains("--draft " + out, "To check SeeSaw's built-in DbSupport",
                  "then paste facts.json, and verify.md from checking the built-in DbSupport, into comments.");
    assertThat(facts.dbId()).isEqualTo("h2");
    assertThat(facts.str("rownum.form")).isEqualTo("ROWNUM()");
    assertThat(facts.str("rounding.DECIMAL")).isEqualTo("HALF_UP");
    assertThat(facts.str("rounding.TIME")).isEqualTo("HALF_UP");
    assertThat(facts.str("rounding.TIMESTAMP")).isEqualTo("HALF_UP");
    assertThat(facts.str("time.midnight")).isEqualTo("clamps to 23:59:59.9");
    assertThat(facts.str("timestamp.midnight")).isEqualTo("carries to 2027-01-01 00:00:00");
    assertThat(facts.get("javatime.supported")).isEqualTo(true);
    assertThat(facts.get("getString.isoParses")).isEqualTo(true);
    assertThat(facts.get("text.emptyStringIsNull")).isEqualTo(false);
    assertThat(facts.get("rowset.jdbcRowSetWorks")).isEqualTo(true);
    assertThat(facts.list("o2.candidates")).isEmpty();
    for (String m : List.of("updateRow", "insertRow", "deleteRow"))
      assertThat(facts.str("commit." + m)).as(m).isEqualTo("committed");
    assertThat(facts.str("getRow.afterQuery")).isEqualTo("unchanged");
    assertThat(facts.str("row.cancel")).isEqualTo("restored");
    assertThat(facts.get("key.found")).isEqualTo(true);
    assertThat(facts.str("row.inserted")).isEqualTo("not visible");

    String report = Files.readString(out.resolve("report.md"));
    assertThat(report).containsPattern("\\A# DbSupport probe: H2 .*\\n\\nGenerated "
                                       + "\\d{4}-\\d\\d-\\d\\dT[0-9:]+Z by DbSupportProbe,"
                                       + " seesaw \\S+, JDK \\S+\\.\\n")
        .contains("paste this file; then paste facts.json", "| Driver properties | none |",
                  "| JVM args | ");
    // A facts.json from before driver.properties and jvm.args.
    Facts old = Facts.read(Path.of("../contrib/dbsupport/probe-results/duckdb/2.0.1_1.0.json"));
    assertThat(Report.markdown(old)).contains("| Driver properties | not recorded |",
                                              "| JVM args | not recorded |");
    assertThat(report).contains("## Needs attention\n\nNothing.",
                                "### P2 Array element type (ran)");
    assertThat(Files.readString(out.resolve("H2DbSupport.java"))).doesNotContain("NOT_WRITTEN");
    assertThat(report).contains("## Summary", "## Suggested DbSupport overrides", "### P10");
    assertThat(saved.resolve("h2").resolve(facts.resultName() + ".json")).exists();
    assertThat(saved.resolve("h2").resolve(facts.resultName() + ".md")).exists();

    // The tables are dropped
    try (Connection conn = DriverManager.getConnection(URL, "sa", "");
         ResultSet rs = conn.getMetaData().getTables(null, null, "SSPROBE%", null)) {
      assertThat(rs.next()).isFalse();
    }

    // --emit-from the saved result
    assertThat(run("--emit-from", saved.toString(), "--method", "fractionRounding")).isZero();
    assertThat(out()).contains("// ==== h2", "Optional.of(RoundingMode.HALF_UP)")
        .doesNotContain("older probe");

    // A result from an older P2: no version means version 1.
    Path json = saved.resolve("h2").resolve(facts.resultName() + ".json");
    String text = Files.readString(json);
    String p2 = "\"title\" : \"Array element type\",\n    \"version\" : 2,\n";
    assertThat(text).contains(p2);
    Files.writeString(json, text.replace(p2, "\"title\" : \"Array element type\",\n"));
    assertThat(run("--emit-from", saved.toString(), "--method", "fractionRounding")).isZero();
    assertThat(out()).contains("// P2 from an older probe (v1, now v2); re-run to update")
        .doesNotContain("P1 from");
    assertThat(Report.markdown(Facts.read(json)))
        .contains("**Out of date:** P2 from an older probe (v1, now v2); re-run to update.");
  }

  /**
   * P11 on Derby: the changes aren't committed and the item links to the
   * issue. If this fails, a newer Derby may have fixed issue 129.
   */
  @Test
  void rowUpdatesDerby() throws Exception {
    Path out = tmp.resolve("derby");
    assertThat(run("--url", "jdbc:derby:memory:p11;create=true", "--no-password", "--checks",
                   "P11", "--out", out.toString())).as(err()).isZero();
    Facts facts = Facts.read(out.resolve("facts.json"));
    assertThat(facts.str("commit.updateRow")).startsWith("not committed: the row is locked");
    assertThat(facts.str("getRow.afterQuery")).isEqualTo("0, on row 2");
    assertThat(facts.str("row.cancel")).startsWith("error: ");
    assertThat(facts.get("key.found")).isEqualTo(true);
    assertThat(facts.str("row.inserted")).isEqualTo("last");
    assertThat(Attention.status(facts, "P11")).isEqualTo("attention");
    assertThat(Files.readString(out.resolve("report.md")))
        .contains("https://github.com/visdb-dev/seesaw/issues/129", "#fix-changes-not-committed",
                  "#fix-cancel-an-edit");
  }

  /** A second connection to an unnamed in-memory H2 is another database. */
  @Test
  void rowUpdatesNoSecondConnection() throws Exception {
    Path out = tmp.resolve("private");
    assertThat(run("--url", "jdbc:h2:mem:", "--user", "sa", "--no-password", "--checks", "P11",
                   "--out", out.toString())).as(err()).isZero();
    Facts facts = Facts.read(out.resolve("facts.json"));
    assertThat(facts.str("commit.updateRow")).startsWith("n/a: no second connection");
    assertThat(facts.str("getRow.afterQuery")).isEqualTo("unchanged");
    assertThat(Attention.status(facts, "P11")).isEqualTo("ran");
  }

  /** Every check has a version; the ids are unique. */
  @Test
  void checkVersions() {
    for (Check c : DbSupportProbe.CHECKS)
      assertThat(c.version()).as(c.id()).isPositive();
    assertThat(DbSupportProbe.CHECKS.stream().map(Check::id)).doesNotHaveDuplicates();
  }

  @Test
  void setupOnlyNoSetupCleanup() throws Exception {
    String url = "jdbc:h2:mem:setuptest;DB_CLOSE_DELAY=-1";
    String[] conn = {"--url", url, "--user", "sa", "--no-password"};
    assertThat(run(cat(conn, "--setup-only", "--out", tmp.resolve("a").toString())))
        .as(err()).isZero();
    assertThat(tableCount(url)).isEqualTo(ProbeTables.SPECS.size() + 4);
    assertThat(run(cat(conn, "--no-setup", "--checks", "p1,P4", "--out",
                       tmp.resolve("b").toString()))).as(err()).isZero();
    assertThat(tableCount(url)).isEqualTo(ProbeTables.SPECS.size() + 4);
    Facts facts = Facts.read(tmp.resolve("b").resolve("facts.json"));
    assertThat(facts.checks()).extracting(c -> c.get("id")).containsExactly("P0", "P1", "P4");
    assertThat(facts.str("rownum.form")).isEqualTo("ROWNUM()");
    assertThat(run(cat(conn, "--cleanup"))).isZero();
    assertThat(tableCount(url)).isZero();
  }

  private static int tableCount(String url) throws Exception {
    try (Connection conn = DriverManager.getConnection(url, "sa", "");
         ResultSet rs = conn.getMetaData().getTables(null, null, "SSPROBE%", null)) {
      int n = 0;
      while (rs.next())
        n++;
      return n;
    }
  }

  private static String[] cat(String[] a, String... b) {
    String[] r = new String[a.length + b.length];
    System.arraycopy(a, 0, r, 0, a.length);
    System.arraycopy(b, 0, r, a.length, b.length);
    return r;
  }

  @Test
  void printSetup() {
    assertThat(run("--print-setup", "--db", "mysql")).isZero();
    assertThat(out()).contains("CREATE TABLE SSPROBE_TS1 (ID INTEGER NOT NULL PRIMARY KEY,"
                               + " V DATETIME(1));",
                               "INSERT INTO SSPROBE_ROWS (ID, NAME) VALUES (1, 'd');");
  }

  @Test
  void usage() {
    assertThat(run()).isEqualTo(2);
    assertThat(err()).contains("usage: DbSupportProbe");
    assertThat(run("--bogus")).isEqualTo(2);
    assertThat(err()).contains("unknown option");
    assertThat(run("--url")).isEqualTo(2);
    assertThat(run("--emit-from", tmp.toString(), "--method", "nope")).isEqualTo(2);
    assertThat(err()).contains("unknown method nope");
    assertThat(run("--checks", "P99", "--url", URL, "--no-password")).isEqualTo(2);
  }

  /** Every option is in the help and in the README. */
  @Test
  void helpCoversEveryOption() throws Exception {
    assertThat(run("--help")).isZero();
    String help = out();
    String readme = Files.readString(Path.of("README.md"));
    CommandLine cl = DbSupportProbe.commandLine();
    for (CommandLine.Option o : cl.options()) {
      assertThat(help).contains("--" + o.name());
      assertThat(readme).as("README.md documents --" + o.name()).contains("--" + o.name());
    }
    assertThat(run("-h")).isZero();
    assertThat(out()).isEqualTo(help);
  }

  /** A URL's password isn't shown when the driver's message repeats the URL. */
  @Test
  void noDriverMasked() throws Exception {
    assertThat(run("--url", "jdbc:nosuch://bob:S3cret@h/db?token=T0ken9", "--no-password",
                   "--out", tmp.resolve("x").toString())).isEqualTo(1);
    assertThat(err()).contains("No suitable driver found for jdbc:nosuch://bob:***@h/db?token=***")
        .doesNotContain("S3cret").doesNotContain("T0ken9");
  }

  /** Nothing the probe writes has the URL's password. */
  @Test
  void urlPasswordMasked() throws Exception {
    Path out = tmp.resolve("masked");
    assertThat(run("--url", "jdbc:h2:mem:probemask;DB_CLOSE_DELAY=-1;USER=sa;PASSWORD=S3cret",
                   "--no-password", "--out", out.toString())).isZero();
    assertThat(out() + err()).contains("PASSWORD=***").doesNotContain("S3cret");
    try (java.util.stream.Stream<Path> files = Files.walk(out)) {
      for (Path p : files.filter(Files::isRegularFile).toList())
        assertThat(Files.readString(p)).as(p.toString()).doesNotContain("S3cret");
    }
    assertThat(Files.readString(out.resolve("report.md"))).contains("PASSWORD=***");
  }
}
// vi: sw=2 ts=8
