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

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.tools.dbsupport.CommandLine;
import dev.visdb.seesaw.tools.dbsupport.CommandLine.Option;
import dev.visdb.seesaw.tools.dbsupport.CommandLine.UsageException;
import dev.visdb.seesaw.tools.dbsupport.Connect;
import dev.visdb.seesaw.tools.dbsupport.ProbeTables;
import dev.visdb.seesaw.tools.dbsupport.Samples;
import dev.visdb.seesaw.tools.dbsupport.SqlErrors;
import dev.visdb.seesaw.tools.dbsupport.ToolLog;
import dev.visdb.seesaw.tools.dbsupport.Unsupported;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P0Environment;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P10Extras;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P11RowUpdates;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P1Rownum;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P2ArrayElement;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P3RowSetResultSet;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P4Rounding;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P5JavaTime;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P6GetStringText;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P7ColumnMetadata;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P8DateRange;
import dev.visdb.seesaw.tools.dbsupport.probe.checks.P9MetadataHonesty;
import dev.visdb.seesaw.utils.SecretMask;

/**
 * Find how a database differs from DbSupport's defaults. Connects with a
 * JDBC URL, runs a fixed list of checks against tables it creates, and
 * writes facts.json, report.md, a draft DbSupport and creator, and each
 * override as a snippet.
 * See
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">
 * seesaw-tools/README.md</a>.
 */
public final class DbSupportProbe {
  /** The program's name. */
  public static final String NAME = "DbSupportProbe";

  /** Every check, in the order they run. */
  public static final List<Check> CHECKS = List.of(
      new P0Environment(), new P1Rownum(), new P2ArrayElement(), new P3RowSetResultSet(),
      new P4Rounding(), new P5JavaTime(), new P6GetStringText(), new P7ColumnMetadata(),
      new P8DateRange(), new P9MetadataHonesty(), new P10Extras(), new P11RowUpdates());

  /** The probe's options, after the connection options. */
  private static final List<Option> OWN_OPTIONS = List.of(
      new Option("out", 'o', "DIR", "output directory (default out/<id>-<date-time>)"),
      new Option("checks", 'c', "IDS", "run only these checks, comma separated, such as P1,P4"),
      new Option("keep", 'k', null, "leave the SSPROBE_ tables in place after the run"),
      new Option("no-setup", (char)0, null,
                 "use SSPROBE_ tables that already exist; don't create or drop them"),
      new Option("setup-only", (char)0, null,
                 "create and fill the SSPROBE_ tables, then exit and leave them"),
      new Option("print-setup", (char)0, null,
                 "print the setup SQL for a DBA to run, then exit"),
      new Option("db", (char)0, "ID",
                 "database id for --print-setup without a connection, such as postgresql"),
      new Option("cleanup", (char)0, null, "drop the SSPROBE_ tables, then exit"),
      new Option("save-to", (char)0, "DIR",
                 "also copy facts.json and report.md to DIR/<id>/<db version>_<driver version>"),
      new Option("emit-from", 'e', "DIR",
                 "print overrides from every facts .json under DIR; no connection"),
      new Option("method", 'm', "NAME",
                 "with --emit-from, only this method; the methods are listed below"),
      new Option("verbose", 'v', null, "print every SQL statement"),
      new Option("help", 'h', null, "print this help"));

  /**
   * @return the command line, with every option
   */
  public static CommandLine commandLine() {
    List<Option> all = new ArrayList<>(Connect.OPTIONS);
    all.addAll(OWN_OPTIONS);
    return new CommandLine(NAME, "find how a database differs from DbSupport's defaults", all,
        List.of("The password comes from " + Connect.PASSWORD_ENV
                + ", or a prompt; never from the command line.",
                "The --props file: " + Connect.PROPS_README,
                "Checks: " + CHECKS.stream().map(c -> c.id() + " " + c.title())
                    .collect(Collectors.joining(", ")) + ".",
                "Methods for --method: " + String.join(", ", Emitter.METHODS) + ".",
                "Examples and the setup choices: seesaw-tools/README.md."));
  }

  private DbSupportProbe() {
  }

  /**
   * @param args the arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /**
   * Run the probe.
   * @param args the arguments
   * @param out normal output
   * @param err errors
   * @return the exit status: 0 done, 1 failed, 2 bad command line,
   *         3 ({@link Unsupported#EXIT}) the database isn't supported
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    CommandLine cl = commandLine();
    if (args.length == 0) {
      err.println(cl.usageLine());
      return 2;
    }
    try {
      cl.parse(args);
    } catch (UsageException ex) {
      err.println(NAME + ": " + ex.getMessage());
      err.println(cl.usageLine());
      return 2;
    }
    if (cl.has("help")) {
      cl.printHelp(out);
      return 0;
    }
    try {
      if (cl.has("emit-from"))
        return emitFrom(Path.of(cl.get("emit-from")), cl.get("method"), out, err);
      if (cl.has("print-setup") && !cl.has("url") && !cl.has("props")) {
        ProbeTables.printSetup(cl.get("db"), out);
        return 0;
      }
      return probe(cl, out, err);
    } catch (UsageException ex) {
      err.println(NAME + ": " + ex.getMessage());
      err.println(cl.usageLine());
      return 2;
    } catch (IOException ex) {
      err.println(NAME + ": " + ex.getMessage());
      return 1;
    }
  }

  private static int probe(CommandLine cl, PrintStream out, PrintStream err)
      throws UsageException, IOException {
    Connect connect = Connect.from(cl);
    SqlErrors.maskWith(connect::mask);
    Set<String> only = null;
    if (cl.has("checks")) {
      only = Arrays.stream(cl.get("checks").split(","))
          .map(s -> s.strip().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
      only.add("P0");
      for (String id : only) {
        if (CHECKS.stream().noneMatch(c -> c.id().equals(id)))
          throw new UsageException("no check " + id);
      }
    }
    try (Connection conn = connect.open()) {
      conn.setAutoCommit(true);
      String dbId = DbSupportFactory.databaseId(conn.getMetaData().getDatabaseProductName());
      if (cl.has("print-setup")) {
        ProbeTables.printSetup(dbId != null ? dbId : cl.get("db"), out);
        return 0;
      }
      if (cl.has("cleanup")) {
        try (ToolLog log = new ToolLog(null, out, false)) {
          new ProbeTables(conn, dbId, log).dropAll(true);
        }
        return 0;
      }
      String unsupported = Unsupported.message(dbId, conn.getMetaData().getDatabaseProductName());
      String idName = dbId != null ? dbId : "unknown";
      Path outDir = Path.of(cl.has("out") ? cl.get("out")
          : "out/" + idName + "-"
            + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
      Files.createDirectories(outDir);
      try (ToolLog log = new ToolLog(outDir.resolve("probe.log"), out, cl.has("verbose"))) {
        log.progress(NAME + ": " + conn.getMetaData().getDatabaseProductName() + " "
                     + conn.getMetaData().getDatabaseProductVersion()
                     + (dbId != null ? " (id " + dbId + ")" : " (unknown database id)"));
        if (unsupported != null)
          return stopUnsupported(conn, connect, dbId, unsupported, outDir, log, err);
        ProbeTables tables = new ProbeTables(conn, dbId, log);
        String mode;
        if (cl.has("no-setup")) {
          mode = "no-setup";
          tables.useExisting();
        } else {
          mode = "auto";
          log.progress("Creating SSPROBE_ tables");
          tables.create();
        }
        log.progress("Tables ready: " + tables.ready().size() + " of "
                     + (ProbeTables.SPECS.size() + 3));
        if (cl.has("setup-only")) {
          log.progress("Setup done; the tables stay. Run the probe with --no-setup.");
          return 0;
        }
        ProbeContext ctx = new ProbeContext(conn, connect, dbId, tables, log);
        List<CheckRecord> records = new ArrayList<>();
        for (Check check : CHECKS) {
          if (only != null && !only.contains(check.id()))
            continue;
          log.progress(check.id() + " " + check.title());
          CheckRecord rec = new CheckRecord(check);
          try {
            check.run(ctx, rec);
          } catch (Exception ex) {
            log.error(check.id() + " failed", ex);
            rec.error(SqlErrors.oneLine(ex));
          }
          for (String n : rec.notes())
            log.detail("note: " + n);
          for (Attention.Item i : Attention.of(Facts.of(List.of(rec), mode, Map.of())))
            log.progress("  ATTENTION: " + i.text());
          records.add(rec);
        }
        if (!cl.has("keep") && !cl.has("no-setup"))
          tables.dropAll(false);
        Facts facts = Facts.of(records, mode, tables.setupFacts());
        writeOutputs(facts, outDir);
        log.progress("");
        log.progress("Wrote " + outDir.resolve("report.md") + ", facts.json, the draft classes"
                     + " and snippets.");
        if (cl.has("save-to")) {
          Path saved = save(facts, outDir, Path.of(cl.get("save-to")));
          log.progress("Saved as " + saved);
        }
        List<Attention.Item> attention = Attention.of(facts);
        if (!attention.isEmpty()) {
          log.progress("");
          log.progress("Needs attention (" + attention.size() + "):");
          for (Attention.Item i : attention) {
            log.progress("  " + i.check() + ": " + i.text());
            log.progress("    " + i.more());
          }
          log.progress("  The hints say what to look at; they are not code to copy.");
        }
        String profile = "  mvn -q -P" + (dbId != null ? dbId : "<db>") + " exec:exec@verify -Dargs=\""
                         + connectArgs(cl);
        String sample = Samples.creator(dbId);
        boolean builtIn = Samples.isBuiltIn(dbId);
        if (builtIn) {
          log.progress("");
          log.progress("To check SeeSaw's built-in DbSupport against the database:");
          log.progress(profile + "\"");
        }
        if (sample != null) {
          log.progress("");
          log.progress("To check the contrib/dbsupport sample against the database:");
          log.progress(profile + " --creator " + sample + "\"");
        }
        log.progress("");
        log.progress("To check the draft DbSupport against the database after editing it:");
        log.progress(profile + " --draft " + outDir + "\"");
        log.progress("");
        log.progress("Please send the report: open a \"DbSupport report\" issue,");
        log.progress("  " + Report.ISSUE_URL);
        log.progress("  and paste report.md; then paste facts.json, and verify.md from checking"
                     + (builtIn ? " the built-in DbSupport" : sample != null ? " the sample" : " the draft")
                     + ", into comments.");
        if (builtIn)
          log.progress("  If the built-in DbSupport refuses this server, send the draft's verify.md too.");
      }
      return 0;
    } catch (SQLException ex) {
      err.println(NAME + ": " + SqlErrors.oneLine(ex));
      return 1;
    }
  }

  /**
   * Run P0 only, record why the database isn't supported, and write
   * facts.json and report.md; no tables, no draft.
   */
  private static int stopUnsupported(Connection conn, Connect connect, String dbId,
                                     String message, Path outDir, ToolLog log,
                                     PrintStream err) throws IOException {
    CheckRecord rec = new CheckRecord(CHECKS.get(0));
    try {
      CHECKS.get(0).run(new ProbeContext(conn, connect, dbId, null, log), rec);
    } catch (Exception ex) {
      log.error(rec.id() + " failed", ex);
      rec.error(SqlErrors.oneLine(ex));
    }
    rec.fact(Unsupported.FACT, message);
    writeOutputs(Facts.of(List.of(rec), "none", Map.of()), outDir);
    log.progress("Wrote " + outDir.resolve("report.md") + " and facts.json.");
    err.println(NAME + ": " + message);
    return Unsupported.EXIT;
  }

  /**
   * Write facts.json, report.md, the draft classes and the snippets.
   * For an unsupported database, only facts.json and report.md.
   * @param facts the facts
   * @param outDir where
   * @throws IOException on a write error
   */
  public static void writeOutputs(Facts facts, Path outDir) throws IOException {
    facts.write(outDir.resolve("facts.json"));
    // Read it back, so the report and code come from the file, as with --emit-from.
    Facts saved = Facts.read(outDir.resolve("facts.json"));
    Files.writeString(outDir.resolve("report.md"), Report.markdown(saved),
                      StandardCharsets.UTF_8);
    if (saved.has(Unsupported.FACT))
      return;
    String prefix = Emitter.classPrefix(saved.dbId());
    Files.writeString(outDir.resolve(prefix + "DbSupport.java"), Emitter.draftDbSupport(saved),
                      StandardCharsets.UTF_8);
    Files.writeString(outDir.resolve(prefix + "DbSupportCreator.java"),
                      Emitter.draftCreator(saved), StandardCharsets.UTF_8);
    Path snippets = outDir.resolve("snippets");
    Files.createDirectories(snippets);
    for (Emitter.Snippet s : Emitter.emitAll(saved)) {
      if (s.code() != null)
        Files.writeString(snippets.resolve(s.method() + ".java"), s.code(),
                          StandardCharsets.UTF_8);
    }
  }

  /** The connection options as given, a secret in the URL masked, for a command line to copy. */
  private static String connectArgs(CommandLine cl) {
    StringBuilder sb = new StringBuilder();
    for (String o : List.of("url", "user", "props")) {
      if (cl.has(o))
        sb.append(sb.isEmpty() ? "" : " ").append("--").append(o).append(' ')
            .append(o.equals("url") ? SecretMask.url(cl.get(o)) : cl.get(o));
    }
    if (cl.has("no-password"))
      sb.append(" --no-password");
    return sb.toString();
  }

  private static Path save(Facts facts, Path outDir, Path dir) throws IOException {
    Path target = dir.resolve(facts.dbId());
    Files.createDirectories(target);
    String name = facts.resultName();
    Files.copy(outDir.resolve("facts.json"), target.resolve(name + ".json"),
               StandardCopyOption.REPLACE_EXISTING);
    Files.copy(outDir.resolve("report.md"), target.resolve(name + ".md"),
               StandardCopyOption.REPLACE_EXISTING);
    return target.resolve(name + ".json");
  }

  /**
   * Print each saved database's override for a method, or for all.
   * @param dir a probe-results directory
   * @param method the method, or null for all
   * @param out where
   * @param err errors
   * @return exit status
   * @throws UsageException for an unknown method
   * @throws IOException if the directory can't be read
   */
  static int emitFrom(Path dir, String method, PrintStream out, PrintStream err)
      throws UsageException, IOException {
    if (method != null && !Emitter.METHODS.contains(method))
      throw new UsageException("unknown method " + method + "; one of " + Emitter.METHODS);
    if (!Files.isDirectory(dir))
      throw new UsageException("not a directory: " + dir);
    List<Path> files;
    try (Stream<Path> s = Files.walk(dir)) {
      files = s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
    }
    List<String> needs = new ArrayList<>();
    List<String> methods = method != null ? List.of(method) : Emitter.METHODS;
    for (Path p : files) {
      Facts facts;
      try {
        facts = Facts.read(p);
      } catch (IOException ex) {
        err.println("skipped " + ex.getMessage());
        continue;
      }
      out.println("// ==== " + facts.dbId() + ": " + facts.str("db.productName") + " "
                  + facts.str("db.productVersion") + ", driver " + facts.str("driver.version")
                  + " (" + dir.relativize(p) + ")");
      for (String stale : facts.staleChecks())
        out.println("// " + stale);
      for (String m : methods) {
        Emitter.Snippet s = Emitter.emit(facts, m);
        switch (s.kind()) {
          case DEFAULT -> out.println("// " + m + ": default; " + s.why());
          case NEEDS_PROBE -> {
            out.println("// " + m + ": needs a probe run; " + s.why());
            needs.add(facts.dbId() + " " + dir.relativize(p) + " (" + m + ")");
          }
          default -> {
            out.println("// " + m + (s.kind() == Emitter.Kind.TODO ? ": to finish" : ""));
            out.print(s.code());
          }
        }
      }
      out.println();
    }
    if (!needs.isEmpty()) {
      out.println("// Needs a probe run:");
      needs.forEach(n -> out.println("//   " + n));
    }
    return 0;
  }
}
// vi: sw=2 ts=8
