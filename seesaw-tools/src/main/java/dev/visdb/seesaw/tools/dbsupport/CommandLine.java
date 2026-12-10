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
package dev.visdb.seesaw.tools.dbsupport;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import gnu.getopt.Getopt;
import gnu.getopt.LongOpt;

/**
 * Command line options for the tools. One table drives both the parser
 * and the help text, so the help can't miss an option.
 */
public final class CommandLine {

  /**
   * One option.
   * @param name long name, without the dashes
   * @param shortName short name, or 0 if none
   * @param argName the argument's name in the help, or null if no argument
   * @param help one line description
   */
  public record Option(String name, char shortName, String argName, String help) {
    /** @return true if the option takes an argument */
    public boolean hasArg() {
      return argName != null;
    }

    /** @return how the option is written in the help */
    public String usage() {
      StringBuilder sb = new StringBuilder();
      if (shortName != 0)
        sb.append('-').append(shortName).append(", ");
      sb.append("--").append(name);
      if (hasArg())
        sb.append(' ').append(argName);
      return sb.toString();
    }
  }

  /** Thrown for a bad command line; the message says what's wrong. */
  public static class UsageException extends Exception {
    private static final long serialVersionUID = 1L;

    /** @param msg what's wrong */
    public UsageException(String msg) {
      super(msg);
    }
  }

  private final String program;
  private final String summary;
  private final List<Option> options;
  private final List<String> footer;
  private final Map<String, String> values = new LinkedHashMap<>();
  private final List<String> operands = new ArrayList<>();

  /**
   * @param program the program's name
   * @param summary one line on what the program does
   * @param options the options
   * @param footer lines printed after the options
   */
  public CommandLine(String program, String summary, List<Option> options,
                     List<String> footer) {
    this.program = program;
    this.summary = summary;
    this.options = List.copyOf(options);
    this.footer = List.copyOf(footer);
  }

  /** @return the options, in help order */
  public List<Option> options() {
    return options;
  }

  /**
   * Parse the arguments.
   * @param args the arguments
   * @throws UsageException for an unknown option, a missing argument,
   *         or an operand
   */
  public void parse(String[] args) throws UsageException {
    LongOpt[] longOpts = new LongOpt[options.size()];
    StringBuilder shortOpts = new StringBuilder(":");
    for (int i = 0; i < options.size(); i++) {
      Option o = options.get(i);
      longOpts[i] = new LongOpt(o.name(), o.hasArg() ? LongOpt.REQUIRED_ARGUMENT
                                                     : LongOpt.NO_ARGUMENT,
                                null, 1000 + i);
      if (o.shortName() != 0)
        shortOpts.append(o.shortName()).append(o.hasArg() ? ":" : "");
    }
    Getopt g = new Getopt(program, args, shortOpts.toString(), longOpts);
    g.setOpterr(false);
    int c;
    while ((c = g.getopt()) != -1) {
      Option o = null;
      if (c >= 1000)
        o = options.get(c - 1000);
      else {
        for (Option t : options) {
          if (t.shortName() == c)
            o = t;
        }
      }
      if (o == null) {
        if (c == ':')
          throw new UsageException("option needs an argument: " + args[g.getOptind() - 1]);
        throw new UsageException("unknown option: "
            + (g.getOptind() > 0 && g.getOptind() <= args.length
               ? args[g.getOptind() - 1] : String.valueOf((char)g.getOptopt())));
      }
      values.put(o.name(), o.hasArg() ? g.getOptarg() : "");
    }
    for (int i = g.getOptind(); i < args.length; i++)
      operands.add(args[i]);
    if (!operands.isEmpty())
      throw new UsageException("unexpected argument: " + operands.get(0));
  }

  /**
   * @param name long name
   * @return true if the option was given
   */
  public boolean has(String name) {
    return values.containsKey(name);
  }

  /**
   * @param name long name
   * @return the option's argument, or null if not given
   */
  public String get(String name) {
    return values.get(name);
  }

  /** @return the options given, by long name */
  public Map<String, String> values() {
    return Collections.unmodifiableMap(values);
  }

  /** @return the one line usage */
  public String usageLine() {
    return "usage: " + program + " [options]; " + program + " --help for the options";
  }

  /**
   * Print the help.
   * @param out where
   */
  public void printHelp(PrintStream out) {
    out.println(program + ": " + summary);
    out.println();
    out.println("usage: " + program + " [options]");
    out.println();
    int width = 0;
    for (Option o : options)
      width = Math.max(width, o.usage().length());
    for (Option o : options)
      out.printf("  %-" + width + "s  %s%n", o.usage(), o.help());
    if (!footer.isEmpty()) {
      out.println();
      footer.forEach(out::println);
    }
  }
}
// vi: sw=2 ts=8
