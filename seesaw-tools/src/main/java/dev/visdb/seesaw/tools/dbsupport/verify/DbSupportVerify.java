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

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.products.DbSupportBase;
import dev.visdb.seesaw.datasources.products.DbSupportCreator;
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
import dev.visdb.seesaw.tools.dbsupport.probe.Facts;
import dev.visdb.seesaw.tools.dbsupport.probe.Report;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Result;
import dev.visdb.seesaw.tools.dbsupport.verify.Verifier.Status;

/**
 * Check a DbSupport against a live database. Loads the DbSupport the way
 * an application does, through DbSupportFactory, or the class named with
 * {@code --dbsupport}; prints pass, fail or n/a for each check, and exits
 * non-zero if any check fails.
 * See
 * <a href="https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md">
 * seesaw-tools/README.md</a>.
 */
public final class DbSupportVerify {
  /** The program's name. */
  public static final String NAME = "DbSupportVerify";

  /** Where V0 points: the products package javadoc, "Adding a database". */
  private static final String ADDING_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "package-summary.html#adding-a-database";

  private static final List<Option> OWN_OPTIONS = List.of(
      new Option("dbsupport", 'd', "CLASS",
                 "check this DbSupport class, not the one DbSupportFactory picks"),
      new Option("creator", (char)0, "CLASS",
                 "ask this DbSupportCreator, as an application would register it (V0),"
                 + " then check the class it returns"),
      new Option("draft", (char)0, "DIR",
                 "check the probe's draft DbSupport in DIR: compile it, use its creator"),
      new Option("draft-unfinished", (char)0, null,
                 "with --draft, check a draft with methods not written; they fail"),
      new Option("out", 'o', "DIR", "output directory (default out/verify-<id>-<date-time>)"),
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
      new Option("verbose", 'v', null, "print every SQL statement"),
      new Option("help", 'h', null, "print this help"));

  private DbSupportVerify() {
  }

  /**
   * @return the command line, with every option
   */
  public static CommandLine commandLine() {
    List<Option> all = new ArrayList<>(Connect.OPTIONS);
    all.addAll(OWN_OPTIONS);
    return new CommandLine(NAME, "check a DbSupport's answers against the database", all,
        List.of("The password comes from " + Connect.PASSWORD_ENV
                + ", or a prompt; never from the command line.",
                "The --props file: " + Connect.PROPS_README,
                "Exit status: 0 no check failed, 1 a check failed or the run did,"
                + " 2 bad command line.",
                "Examples: seesaw-tools/README.md."));
  }

  /**
   * @param args the arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /**
   * Run the verifier.
   * @param args the arguments
   * @param out normal output
   * @param err errors
   * @return 0 no failures, 1 a failure, 2 bad command line,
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
      if (cl.has("help")) {
        cl.printHelp(out);
        return 0;
      }
      if (cl.has("print-setup") && !cl.has("url") && !cl.has("props")) {
        ProbeTables.printSetup(cl.get("db"), out);
        return 0;
      }
      return verify(cl, out, err);
    } catch (UsageException ex) {
      err.println(NAME + ": " + ex.getMessage());
      err.println(cl.usageLine());
      return 2;
    } catch (IOException ex) {
      err.println(NAME + ": " + ex.getMessage());
      return 1;
    }
  }

  /** What this run checks, for verify.md. */
  private static String mode(CommandLine cl) {
    if (cl.has("creator"))
      return "the creator `" + cl.get("creator") + "` (--creator)";
    if (cl.has("draft"))
      return "the probe's draft in `" + cl.get("draft") + "` (--draft)";
    if (cl.has("dbsupport"))
      return "the forced class `" + cl.get("dbsupport") + "` (--dbsupport)";
    return "the DbSupport that DbSupportFactory chooses";
  }

  /**
   * Write verify.md and say how to send it.
   * @param failed whether a check failed, so verify.log is wanted too
   */
  private static void writeMd(Path outDir, StringBuilder md, ToolLog log, boolean failed)
      throws IOException {
    Path file = outDir.resolve("verify.md");
    Files.writeString(file, md.toString(), StandardCharsets.UTF_8);
    log.progress("Wrote " + file);
    log.progress("To send with a DbSupport report (" + Report.ISSUE_URL + "),");
    log.progress("  paste verify.md" + (failed ? " and verify.log" : "")
                 + " into a comment on the issue.");
  }

  /** V0 failed and there's nothing to check: an application stops there too. */
  private static int stopped(String detail, Path outDir, StringBuilder md, ToolLog log)
      throws IOException {
    log.progress("  FAIL V0: " + detail);
    md.append("\n## Results\n\n| Check | Method | Result | Detail |\n|---|---|---|---|\n")
        .append("| V0 | creator | FAIL | ").append(detail.replace("|", "\\|"))
        .append(" |\n\nAn application stops here; the other checks weren't run.\n");
    writeMd(outDir, md, log, true);
    return 1;
  }

  private static int verify(CommandLine cl, PrintStream out, PrintStream err)
      throws UsageException, IOException {
    if ((cl.has("draft") ? 1 : 0) + (cl.has("dbsupport") ? 1 : 0)
        + (cl.has("creator") ? 1 : 0) > 1)
      throw new UsageException("--draft, --dbsupport and --creator: only one of them");
    if (cl.has("draft-unfinished") && !cl.has("draft"))
      throw new UsageException("--draft-unfinished goes with --draft");
    Connect connect = Connect.from(cl);
    SqlErrors.maskWith(connect::mask);
    try (Connection conn = connect.open()) {
      conn.setAutoCommit(true);
      String product = conn.getMetaData().getDatabaseProductName();
      String dbId = DbSupportFactory.databaseId(product);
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
      String unsupported = Unsupported.message(dbId, product);
      if (unsupported != null) {
        err.println(NAME + ": " + unsupported);
        return Unsupported.EXIT;
      }
      Path outDir = Path.of(cl.has("out") ? cl.get("out")
          : "out/verify-" + (dbId != null ? dbId : "unknown") + "-"
            + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
      Files.createDirectories(outDir);
      try (ToolLog log = new ToolLog(outDir.resolve("verify.log"), out, cl.has("verbose"))) {
        StringBuilder md = new StringBuilder();
        md.append("# DbSupport verify: ").append(product).append(' ')
            .append(conn.getMetaData().getDatabaseProductVersion()).append("\n\n");
        md.append(Samples.generated(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(),
                                    NAME, Facts.seesawVersion(),
                                    System.getProperty("java.version")))
            .append(".\n\n");
        md.append("Driver ").append(conn.getMetaData().getDriverName()).append(' ')
            .append(conn.getMetaData().getDriverVersion()).append(", URL `")
            .append(connect.redactedUrl()).append("`.\n\n");
        md.append("Driver properties: ").append(connect.driverPropertiesText())
            .append(". JVM args: ").append(Connect.jvmArgsText()).append(".\n\n");
        md.append("Checks ").append(mode(cl)).append(".\n\n");
        log.progress(NAME + ": " + product + " " + conn.getMetaData().getDatabaseProductVersion());

        // Which creator wins, and which DbSupport to check.
        md.append("## Creators\n\n| Folder | Creator | Position | Returns |\n|---|---|---|---|\n");
        String winner = null;
        for (Creators.Entry e : Creators.list(conn)) {
          if (winner == null && !e.result().equals("null"))
            winner = e.className();
          md.append("| ").append(DbSupportFactory.DBSUPPORT_PATH).append(e.folder())
              .append(" | ").append(e.className()).append(" | ")
              .append(e.position() == null ? "none" : e.position()).append(" | ")
              .append(e.result()).append(" |\n");
          log.progress("creator " + e.className() + " in " + DbSupportFactory.DBSUPPORT_PATH
                       + e.folder() + ", position "
                       + (e.position() == null ? "none" : e.position()) + ": " + e.result());
        }
        String what = product + " " + conn.getMetaData().getDatabaseProductVersion();
        DbSupport chosen = null;
        String factoryThrew = null;
        try {
          chosen = DbSupportFactory.createDbSupport(conn);
        } catch (RuntimeException ex) {
          // As with --creator below: SeeSaw must not run here. A draft or
          // a class named on the command line can still be checked; that's
          // how a server a registered creator refuses gets its DbSupport.
          log.error("DbSupportFactory", ex);
          factoryThrew = message(connect, ex);
        }
        DbSupport sup = chosen;
        String chosenName = chosen == null ? "none" : chosen.getClass().getName();
        if (chosen != null && chosen.getClass() == DbSupportBase.class)
          chosenName += " (no creator registered for " + product + ")";
        String wouldChoose = "would choose " + chosenName;
        if (factoryThrew != null)
          wouldChoose = "would throw, so an application stops: " + factoryThrew;
        Result creatorResult = null;
        if (cl.has("draft")) {
          Draft draft = Draft.load(Path.of(cl.get("draft")), outDir.resolve("draft"),
                                   cl.has("draft-unfinished"));
          if (draft.creator == null) {
            String msg = "The draft " + draft.source + " isn't finished; not written: "
                         + draft.notWritten + ". Write each one and remove it from NOT_WRITTEN,"
                         + " or add --draft-unfinished to check it as it is.";
            log.progress(msg);
            md.append("\n**").append(msg).append("**\n");
            writeMd(outDir, md, log, true);
            return 1;
          }
          sup = draft.creator.create(conn, conn.getMetaData());
          String draftName = "the draft " + draft.source + " ("
                             + draft.creator.getClass().getName() + ")";
          if (sup == null) {
            String msg = "FAIL: the draft's creator returned null for " + product
                         + "; its \"Is this my database?\" test doesn't match";
            log.progress(msg);
            md.append("\n**").append(msg).append("**\n");
            writeMd(outDir, md, log, true);
            return 1;
          }
          String warn = "Checking " + draftName + "; DbSupportFactory " + wouldChoose;
          if (!draft.notWritten.isEmpty())
            warn += ". UNFINISHED: " + draft.notWritten + " not written; they fail";
          log.progress(warn);
          md.append("\n**").append(warn).append("**\n");
        } else if (cl.has("creator")) {
          String name = cl.get("creator");
          DbSupport made;
          try {
            made = creator(name).create(conn, conn.getMetaData());
          } catch (RuntimeException ex) {
            // A creator throws when SeeSaw must not run, such as a server
            // older than it can handle or a misconfigured driver; an
            // application stops there, so the other checks don't apply.
            return stopped(name + " threw for " + what + ": " + message(connect, ex), outDir, md, log);
          }
          if (made == null && sup == null)
            return stopped(name + " returned null for " + what + "; DbSupportFactory "
                           + wouldChoose, outDir, md, log);
          if (made == null) {
            creatorResult = new Result("V0", "creator", Status.FAIL,
                name + " returned null for " + what + ": not its database, or a version it"
                + " doesn't accept (it may log why). The checks below"
                + " are for " + chosenName + ", which DbSupportFactory chooses");
          } else {
            sup = made;
            creatorResult = new Result("V0", "creator", Status.PASS,
                name + " accepted " + what + " and returned " + made.getClass().getName());
          }
        } else if (cl.has("dbsupport")) {
          sup = forced(cl.get("dbsupport"), conn);
          String warn = "WARNING: " + cl.get("dbsupport") + " was forced; DbSupportFactory "
                        + wouldChoose;
          log.progress(warn);
          md.append("\n**").append(warn).append("**\n");
        } else if (sup == null) {
          return stopped("DbSupportFactory "
                         + (factoryThrew != null ? "threw for " + what + ": " + factoryThrew
                            : "returned null for " + what + "; its log says why"),
                         outDir, md, log);
        } else if (sup.getClass() == DbSupportBase.class) {
          creatorResult = new Result("V0", "creator", Status.FAIL,
              "no creator registered for " + product + ", so DbSupportFactory falls back to "
              + DbSupportBase.class.getName() + "; row numbers, rounding and dates may be"
              + " wrong. Use a sample or write one, see " + ADDING_DOC
              + ". To check a sample before registering it, use --creator");
        } else {
          creatorResult = new Result("V0", "creator", Status.PASS,
              "DbSupportFactory chose " + sup.getClass().getName()
              + (winner == null ? "" : ", from " + winner));
        }
        if (creatorResult != null)
          log.progress("  " + creatorResult.status() + " V0: " + creatorResult.detail());
        md.append("\nChecking **").append(sup.getClass().getName()).append("**.\n\n");
        log.progress("Checking " + sup.getClass().getName());

        ProbeTables tables = new ProbeTables(conn, dbId, log);
        if (cl.has("no-setup")) {
          tables.useExisting();
        } else {
          tables.create();
        }
        if (cl.has("setup-only")) {
          log.progress("Setup done; the tables stay. Run with --no-setup.");
          return 0;
        }
        List<Result> results = new ArrayList<>();
        if (creatorResult != null)
          results.add(creatorResult);
        try {
          results.addAll(Verifier.run(conn, sup, connect, tables, log));
        } finally {
          if (!cl.has("keep") && !cl.has("no-setup"))
            tables.dropAll(false);
        }
        long fails = results.stream().filter(r -> r.status() == Status.FAIL).count();
        md.append("## Results\n\n| Check | Method | Result | Detail |\n|---|---|---|---|\n");
        for (Result r : results) {
          md.append("| ").append(r.id()).append(" | ").append(r.method()).append(" | ")
              .append(r.status()).append(" | ").append(r.detail().replace("|", "\\|"))
              .append(" |\n");
        }
        long issues = results.stream().filter(r -> r.status() == Status.ISSUE).count();
        md.append("\n").append(fails == 0 ? "No failures." : fails + " failed.");
        if (issues > 0)
          md.append(" ISSUE: ").append(issues).append("; known problems in SeeSaw, not in the"
                    + " DbSupport; see each one's link.");
        md.append('\n');
        log.progress("");
        log.progress(results.size() + " checks: "
                     + results.stream().filter(r -> r.status() == Status.PASS).count()
                     + " passed, " + fails + " failed, "
                     + (issues > 0 ? issues + (issues == 1 ? " known issue, " : " known issues, ") : "")
                     + results.stream().filter(r -> r.status() == Status.NA).count()
                     + " n/a.");
        writeMd(outDir, md, log, fails > 0);
        return fails == 0 ? 0 : 1;
      }
    } catch (SQLException ex) {
      err.println(NAME + ": " + SqlErrors.oneLine(ex));
      return 1;
    }
  }

  /** All of a creator's message, one line; its end says how to go on. */
  private static String message(Connect connect, RuntimeException ex) {
    return connect.mask(ex.toString()).replaceAll("\\s*\\R\\s*", " ");
  }

  private static DbSupportCreator creator(String className) throws UsageException {
    try {
      return (DbSupportCreator)Class.forName(className).getConstructor().newInstance();
    } catch (ReflectiveOperationException | ClassCastException ex) {
      throw new UsageException("can't make a DbSupportCreator " + className + ": " + ex);
    }
  }

  private static DbSupport forced(String className, Connection conn) throws UsageException {
    try {
      return (DbSupport)Class.forName(className).getConstructor(Connection.class)
          .newInstance(conn);
    } catch (InvocationTargetException ex) {
      throw new UsageException("the " + className + " constructor threw: " + ex.getCause());
    } catch (ReflectiveOperationException | ClassCastException ex) {
      throw new UsageException("can't make a " + className + " from a Connection: " + ex);
    }
  }
}
// vi: sw=2 ts=8
