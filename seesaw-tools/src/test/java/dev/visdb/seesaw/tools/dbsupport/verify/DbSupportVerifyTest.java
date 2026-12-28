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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.visdb.seesaw.tools.dbsupport.CommandLine;
import dev.visdb.seesaw.tools.dbsupport.probe.DbSupportProbe;
import dev.visdb.seesaw.tools.dbsupport.probe.Facts;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DbSupportVerify's command line, against an in-memory H2.
 */
class DbSupportVerifyTest {
  private static final String URL = "jdbc:h2:mem:verifytest;DB_CLOSE_DELAY=-1";

  @TempDir
  Path tmp;

  private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
  private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

  private int run(String... args) {
    outBytes.reset();
    errBytes.reset();
    return DbSupportVerify.run(args, new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                               new PrintStream(errBytes, true, StandardCharsets.UTF_8));
  }

  private String out() {
    return outBytes.toString(StandardCharsets.UTF_8);
  }

  @Test
  void verifyH2() throws Exception {
    Path out = tmp.resolve("v");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--out", out.toString()))
        .as(out()).isZero();
    String md = Files.readString(out.resolve("verify.md"));
    assertThat(md).contains("| SS/DbSupport/H2 | dev.visdb.seesaw.datasources.products"
                            + ".H2DbSupportCreator | none | dev.visdb.seesaw.datasources"
                            + ".products.H2DbSupport |",
                            "Checking **dev.visdb.seesaw.datasources.products.H2DbSupport**",
                            "| V0 | creator | PASS | DbSupportFactory chose dev.visdb.seesaw"
                            + ".datasources.products.H2DbSupport, from dev.visdb.seesaw"
                            + ".datasources.products.H2DbSupportCreator |",
                            "| V1 | createRownumQuery | PASS |",
                            "| V10.updateRow | updateRow | PASS | auto commit on: committed |",
                            "| V13 | insertRow | PASS | an inserted row is not visible;",
                            "| V2.vcarr | resolveArrayElementType | PASS |",
                            "No failures.");
    assertThat(md).containsPattern("\\nGenerated \\d{4}-\\d\\d-\\d\\dT[0-9:]+Z by DbSupportVerify,"
                                   + " seesaw \\S+, JDK \\S+\\.\\n")
        .contains("URL `" + URL + "`", "Checks the DbSupport that DbSupportFactory chooses.",
                  "Driver properties: none. JVM args: ");
    assertThat(out.resolve("verify.log")).exists();
    assertThat(out()).contains("paste verify.md into a comment").doesNotContain("verify.log");
  }

  /** BrokenDbSupport fails every check a DbSupport can fail on H2. */
  @Test
  void brokenDbSupport() throws Exception {
    Path out = tmp.resolve("b");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--out", out.toString(),
                   "--dbsupport", BrokenDbSupport.class.getName()))
        .as(out()).isEqualTo(1);
    String md = Files.readString(out.resolve("verify.md"));
    assertThat(md).contains("| V1 | createRownumQuery | FAIL |",
                            "| V2.intarr | resolveArrayElementType | FAIL |",
                            "| V2.decarr | resolveArrayElementType | FAIL |",
                            "| V2.tsarr | resolveArrayElementType | FAIL |",
                            "| V3.DECIMAL | fractionRounding | FAIL |",
                            "| V3.TIME | fractionRounding | FAIL |",
                            "| V3.TIMESTAMP | fractionRounding | FAIL |",
                            "| V5 | emptyStringIsNull | FAIL |",
                            "| V6.date | parseDateTime | FAIL |",
                            "| V7.dec52 | columnInfo | FAIL |",
                            "| V9.TIME | endOfDayRounding | FAIL | claims ROLLS_TO_24;"
                            + " 23:59:59.96 clamps to 23:59:59.9",
                            "| V9.TIMESTAMP | endOfDayRounding | NA |",
                            "DOWN gives 10:00:00.900");
    assertThat(md).doesNotContain("| V4 | supportsJavaTime | FAIL |",
                                  "No failures.")
        .contains("Checks the forced class `" + BrokenDbSupport.class.getName()
                  + "` (--dbsupport).");
    assertThat(out()).contains("paste verify.md and verify.log into a comment");
  }

  @Test
  void forcedDbSupport() throws Exception {
    Path out = tmp.resolve("f");
    run("--url", URL, "--user", "sa", "--no-password", "--out", out.toString(),
        "--dbsupport", "dev.visdb.seesaw.datasources.products.DbSupportBase");
    String md = Files.readString(out.resolve("verify.md"));
    assertThat(md).contains("was forced; DbSupportFactory would choose"
                            + " dev.visdb.seesaw.datasources.products.H2DbSupport",
                            "| V1 | createRownumQuery | NA | returns null",
                            "| V3.DECIMAL | fractionRounding | NA |");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--dbsupport",
                   "no.such.Class")).isEqualTo(2);
  }

  /** With no registered creator, the factory's choice says so. */
  @Test
  void forcedNoCreator() throws Exception {
    Path out = tmp.resolve("n");
    run("--url", "jdbc:derby:memory:nocreator;create=true", "--user", "sa", "--no-password",
        "--out", out.toString(), "--dbsupport", RejectingCreator.class.getName());
    assertThat(errBytes.toString(StandardCharsets.UTF_8)).contains("can't make a");
    run("--url", "jdbc:derby:memory:nocreator;create=true", "--user", "sa", "--no-password",
        "--out", out.toString(), "--creator", RejectingCreator.class.getName());
    assertThat(Files.readString(out.resolve("verify.md")))
        .contains("are for dev.visdb.seesaw.datasources.products.DbSupportBase"
                  + " (no creator registered for Apache Derby), which DbSupportFactory chooses");
  }

  /** No creator for the database: V0 fails, though the checks may pass. */
  @Test
  void fallbackFails() throws Exception {
    Path out = tmp.resolve("fb");
    assertThat(run("--url", "jdbc:derby:memory:fallback;create=true", "--no-password",
                   "--out", out.toString())).isEqualTo(1);
    assertThat(out()).contains("FAIL V0: no creator registered for Apache Derby");
    assertThat(Files.readString(out.resolve("verify.md")))
        .contains("| V0 | creator | FAIL | no creator registered for Apache Derby, so"
                  + " DbSupportFactory falls back to dev.visdb.seesaw.datasources.products"
                  + ".DbSupportBase;", "products/package-summary.html#adding-a-database",
                  "| V10.updateRow | updateRow | FAIL | auto commit on: not committed: the row"
                  + " is locked", "| V10.getRow | getRow | FAIL |", "| V11 | cancelRowUpdates | FAIL |",
                  "https://github.com/visdb-dev/seesaw/issues/129");
  }

  /** The factory's creator throws: V0 fails and nothing else runs. */
  @Test
  void factoryThrows() throws Exception {
    String url = "jdbc:h2:mem:" + ThrowingCreator.THROWS + ";DB_CLOSE_DELAY=-1";
    Path out = tmp.resolve("t");
    assertThat(run("--url", url, "--user", "sa", "--no-password", "--out", out.toString()))
        .isEqualTo(1);
    assertThat(Files.readString(out.resolve("verify.md")))
        .contains("| V0 | creator | FAIL | DbSupportFactory threw for H2 ",
                  ThrowingCreator.MESSAGE + " |", "the other checks weren't run")
        .doesNotContain("| V1 |");

    // A class named on the command line is still checked.
    Path forced = tmp.resolve("tf");
    assertThat(run("--url", url, "--user", "sa", "--no-password", "--out", forced.toString(),
                   "--creator", "dev.visdb.seesaw.datasources.products.H2DbSupportCreator"))
        .as(out()).isZero();
    assertThat(run("--url", url, "--user", "sa", "--no-password", "--out", forced.toString(),
                   "--dbsupport", "dev.visdb.seesaw.datasources.products.H2DbSupport"))
        .as(out()).isZero();
    assertThat(out()).contains("DbSupportFactory would throw, so an application stops: ",
                               ThrowingCreator.MESSAGE);

    Path probed = tmp.resolve("tp");
    assertThat(DbSupportProbe.run(new String[] {"--url", url, "--user", "sa", "--no-password",
                                                "--checks", "P1,P2,P4", "--out",
                                                probed.toString()},
                                  new PrintStream(new ByteArrayOutputStream()),
                                  new PrintStream(new ByteArrayOutputStream()))).isZero();
    assertThat(run("--url", url, "--user", "sa", "--no-password", "--out", forced.toString(),
                   "--draft", probed.toString())).as(out()).isZero();
    assertThat(out()).contains("Checking the draft ", "DbSupportFactory would throw");
  }

  /** --creator: V0 says what the creator did, then its class is checked. */
  @Test
  void creator() throws Exception {
    Path out = tmp.resolve("c");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--out", out.toString(),
                   "--creator", "dev.visdb.seesaw.datasources.products.H2DbSupportCreator"))
        .as(out()).isZero();
    assertThat(Files.readString(out.resolve("verify.md")))
        .contains("| V0 | creator | PASS | dev.visdb.seesaw.datasources.products"
                  + ".H2DbSupportCreator accepted H2 ",
                  "Checking **dev.visdb.seesaw.datasources.products.H2DbSupport**",
                  "No failures.");

    Path rejected = tmp.resolve("r");
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--out", rejected.toString(),
                   "--creator", RejectingCreator.class.getName()))
        .as(out()).isEqualTo(1);
    assertThat(out()).contains("FAIL V0: " + RejectingCreator.class.getName()
                               + " returned null for H2 ");
    assertThat(Files.readString(rejected.resolve("verify.md")))
        .contains("| V0 | creator | FAIL |", "which DbSupportFactory chooses",
                  "Checking **dev.visdb.seesaw.datasources.products.H2DbSupport**", "1 failed.",
                  "Checks the creator `" + RejectingCreator.class.getName() + "` (--creator).");
    assertThat(out()).contains("paste verify.md and verify.log into a comment");

    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--creator",
                   "no.such.Creator")).isEqualTo(2);
    assertThat(run("--url", URL, "--user", "sa", "--no-password", "--creator",
                   RejectingCreator.class.getName(), "--dbsupport", "x.Y")).isEqualTo(2);
  }

  /** The probe's draft: refused while unfinished, checked when written. */
  @Test
  void draft() throws Exception {
    String url = "jdbc:h2:mem:drafttest;DB_CLOSE_DELAY=-1";
    String[] conn = {"--url", url, "--user", "sa", "--no-password"};
    Path probed = tmp.resolve("probed");
    assertThat(DbSupportProbe.run(cat(conn, "--checks", "P1,P2,P4", "--out", probed.toString()),
                                  new PrintStream(new ByteArrayOutputStream()),
                                  new PrintStream(new ByteArrayOutputStream()))).isZero();
    // H2 needs no override now; pretend the probe found that it does, and
    // remake the outputs, so the draft has a method to write.
    Path json = probed.resolve("facts.json");
    String facts = Files.readString(json);
    assertThat(facts).contains("\"array.elementTypeMethod\" : \"default\"");
    Files.writeString(json, facts.replace("\"array.elementTypeMethod\" : \"default\"",
                                          "\"array.elementTypeMethod\" : \"override\""));
    DbSupportProbe.writeOutputs(Facts.read(json), probed);

    assertThat(run(cat(conn, "--draft", probed.toString(), "--out",
                       tmp.resolve("v1").toString()))).isEqualTo(1);
    assertThat(out()).contains("isn't finished; not written: [resolveArrayElementType]");

    Path v2 = tmp.resolve("v2");
    assertThat(run(cat(conn, "--draft", probed.toString(), "--draft-unfinished", "--out",
                       v2.toString()))).isEqualTo(1);
    assertThat(Files.readString(v2.resolve("verify.md")))
        .contains("Checking **dev.visdb.seesaw.contrib.dbsupport.h2.H2DbSupport**",
                  "UNFINISHED: [resolveArrayElementType]",
                  "| V2.intarr | resolveArrayElementType | FAIL |",
                  "| V1 | createRownumQuery | PASS |",
                  "5 failed.");

    // Write the method, as a person would.
    Path src = probed.resolve("H2DbSupport.java");
    Files.writeString(src, Files.readString(src)
        // Commented out, not deleted: the class's list is what counts.
        .replace("      \"resolveArrayElementType\",\n", "      // \"resolveArrayElementType\",\n")
        .replace("throw new UnsupportedOperationException(NOT_WRITTEN_MSG"
                 + " + \"resolveArrayElementType\");",
                 "return super.resolveArrayElementType(rmd, columnIndex);"));
    assertThat(run(cat(conn, "--draft", probed.toString(), "--out",
                       tmp.resolve("v3").toString()))).as(out()).isZero();

    assertThat(run(cat(conn, "--draft", probed.toString(), "--dbsupport", "x.Y"))).isEqualTo(2);
  }

  private static String[] cat(String[] a, String... b) {
    String[] r = java.util.Arrays.copyOf(a, a.length + b.length);
    System.arraycopy(b, 0, r, a.length, b.length);
    return r;
  }

  /** Every option is in the help and in the README. */
  @Test
  void helpCoversEveryOption() throws Exception {
    assertThat(run("--help")).isZero();
    String help = out();
    String readme = Files.readString(Path.of("README.md"));
    CommandLine cl = DbSupportVerify.commandLine();
    for (CommandLine.Option o : cl.options()) {
      assertThat(help).contains("--" + o.name());
      assertThat(readme).as("README.md documents --" + o.name()).contains("--" + o.name());
    }
    assertThat(run()).isEqualTo(2);
  }

  /** A URL's password isn't shown when the driver's message repeats the URL. */
  @Test
  void noDriverMasked() throws Exception {
    assertThat(run("--url", "jdbc:nosuch://bob:S3cret@h/db?token=T0ken9", "--no-password",
                   "--out", tmp.resolve("x").toString())).isEqualTo(1);
    assertThat(errBytes.toString(StandardCharsets.UTF_8))
        .contains("No suitable driver found for jdbc:nosuch://bob:***@h/db?token=***")
        .doesNotContain("S3cret").doesNotContain("T0ken9");
  }
}
// vi: sw=2 ts=8
