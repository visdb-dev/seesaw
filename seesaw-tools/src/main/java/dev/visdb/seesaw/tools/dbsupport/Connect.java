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

import java.io.Console;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import dev.visdb.seesaw.tools.dbsupport.CommandLine.Option;
import dev.visdb.seesaw.tools.dbsupport.CommandLine.UsageException;
import dev.visdb.seesaw.utils.SecretMask;

/**
 * How the tools connect: a JDBC URL and user from the command line or a
 * properties file; the password from the environment variable
 * {@value #PASSWORD_ENV} or a prompt, never from the command line or the
 * file. A properties file can also give the driver's own connection
 * properties, as {@code connection.<name>=value}, so the tools connect the
 * way the application does.
 */
public final class Connect {
  /** The environment variable with the password: {@value}. */
  public static final String PASSWORD_ENV = "SEESAW_DB_PASSWORD";

  /** The connection options. */
  public static final List<Option> OPTIONS = List.of(
      new Option("url", 'u', "URL", "JDBC URL of the database"),
      new Option("user", 'U', "USER", "database user"),
      new Option("props", 'p', "FILE",
                 "properties file: url, user, connection.<name> driver properties"),
      new Option("no-password", (char)0, null,
                 "connect without a password, don't prompt (embedded databases)"));

  /** The prefix of a driver connection property in a properties file: {@value}. */
  public static final String CONNECTION_PREFIX = "connection.";

  /** Where the properties file is explained: the README section. */
  public static final String PROPS_README
      = "https://github.com/visdb-dev/seesaw/blob/main/seesaw-tools/README.md"
        + "#connection-properties-file";

  private final String url;
  private final String user;
  private final String password;
  private final Properties driverProps;

  private Connect(String url, String user, String password, Properties driverProps) {
    this.url = url;
    this.user = user;
    this.password = password;
    this.driverProps = driverProps;
  }

  /**
   * From the parsed command line.
   * @param cl command line
   * @return the connection details
   * @throws UsageException if there's no URL, or the properties file
   *         can't be read
   */
  public static Connect from(CommandLine cl) throws UsageException {
    String url = cl.get("url");
    String user = cl.get("user");
    Properties driverProps = new Properties();
    if (cl.has("props")) {
      Properties p = new Properties();
      try (Reader r = Files.newBufferedReader(Path.of(cl.get("props")))) {
        p.load(r);
      } catch (IOException ex) {
        throw new UsageException("can't read " + cl.get("props") + ": " + ex.getMessage());
      }
      if (p.containsKey("password"))
        throw new UsageException(cl.get("props") + ": a password doesn't go in the file; use "
            + PASSWORD_ENV + " or the prompt. See " + PROPS_README);
      if (url == null)
        url = p.getProperty("url");
      if (user == null)
        user = p.getProperty("user");
      for (String name : new java.util.TreeSet<>(p.stringPropertyNames())) {
        if (!name.equals("url") && !name.equals("user")
            && !(name.startsWith(CONNECTION_PREFIX)
                 && name.length() > CONNECTION_PREFIX.length())) {
          // A typo such as "conection.x" would otherwise be lost silently.
          System.err.println("WARNING: " + cl.get("props") + ": unknown key '" + name
              + "', ignored. Known keys: url, user, " + CONNECTION_PREFIX + "<name>. See "
              + PROPS_README);
          continue;
        }
        if (name.startsWith(CONNECTION_PREFIX)) {
          String driverName = name.substring(CONNECTION_PREFIX.length());
          if (driverName.equalsIgnoreCase("password"))
            throw new UsageException(cl.get("props") + ": a password doesn't go in the file");
          driverProps.setProperty(driverName, p.getProperty(name));
        }
      }
    }
    if (url == null)
      throw new UsageException("no --url and no url in --props. See " + PROPS_README);
    String password = System.getenv(PASSWORD_ENV);
    if (password == null && !cl.has("no-password")) {
      Console console = System.console();
      if (console != null) {
        char[] pw = console.readPassword("Password for %s: ",
                                           user != null ? user : SecretMask.url(url));
        password = pw == null ? null : new String(pw);
      }
    }
    return new Connect(url, user, password, driverProps);
  }

  /**
   * For tests.
   * @param url URL
   * @param user user, may be null
   * @param password password, may be null
   * @return the connection details
   */
  public static Connect of(String url, String user, String password) {
    return new Connect(url, user, password, new Properties());
  }

  /** @return the driver connection properties from the properties file */
  public Properties driverProperties() {
    return driverProps;
  }

  /** @return the URL */
  public String url() {
    return url;
  }

  /** @return the user, may be null */
  public String user() {
    return user;
  }

  /** @return the password, may be null */
  public String password() {
    return password;
  }

  /**
   * The URL without its passwords and other secrets, for reports; see
   * {@link SecretMask#url(String)}.
   * @return the URL
   */
  public String redactedUrl() {
    return SecretMask.url(url);
  }

  /**
   * A message, such as a driver's, without the secrets of this connection;
   * see {@link SecretMask#message(String, String, Properties)}.
   * @param text the message
   * @return the message to show
   */
  public String mask(String text) {
    return SecretMask.message(text, url, connectProperties());
  }

  /**
   * The driver connection properties from the properties file, for
   * reports: {@code name=value, ...} sorted by name, a secret's value
   * shown as {@code ***}; {@code none} if there are none.
   * @return the text
   */
  public String driverPropertiesText() {
    if (driverProps.isEmpty())
      return "none";
    return SecretMask.properties(driverProps);
  }

  /** The environment variable the work pom sets to its {@code jvm.args}: {@value}. */
  public static final String JVM_ARGS_ENV = "SEESAW_TOOLS_JVM_ARGS";

  /**
   * The work pom's {@code jvm.args}, the JVM options the user gave, for
   * reports: a secret's value shown as {@code ***}, also in a URL that is a
   * value; {@code none} if empty,
   * {@code unknown} when not run through the work pom. Options from the
   * environment, such as {@code JAVA_TOOL_OPTIONS}, are left out.
   * @return the text
   */
  public static String jvmArgsText() {
    return jvmArgsText(System.getenv(JVM_ARGS_ENV));
  }

  /**
   * @param jvmArgs the value of {@code jvm.args}, or null
   * @return the text, as {@link #jvmArgsText()} gives it
   */
  static String jvmArgsText(String jvmArgs) {
    if (jvmArgs == null)
      return "unknown";
    List<String> args = splitArgs(jvmArgs);
    if (args == null)
      return "not shown, a quote is not closed";
    return args.isEmpty() ? "none"
           : args.stream().map(Connect::maskJvmArg).collect(Collectors.joining(" "));
  }

  /**
   * Split as the exec plugin does, at whitespace outside single or double
   * quotes. The quotes are kept.
   * @return the arguments, null if a quote is not closed
   */
  private static List<String> splitArgs(String line) {
    List<String> args = new ArrayList<>();
    StringBuilder arg = new StringBuilder();
    char quote = 0;
    for (char c : line.toCharArray()) {
      if (quote == 0 && Character.isWhitespace(c)) {
        if (!arg.isEmpty())
          args.add(arg.toString());
        arg.setLength(0);
        continue;
      }
      if (quote == 0 && (c == '"' || c == '\''))
        quote = c;
      else if (c == quote)
        quote = 0;
      arg.append(c);
    }
    if (quote != 0)
      return null;
    if (!arg.isEmpty())
      args.add(arg.toString());
    return args;
  }

  /** The argument as given, or without its quotes if something is masked. */
  private static String maskJvmArg(String arg) {
    String plain = unquote(arg);
    int eq = plain.indexOf('=');
    if (plain.startsWith("-D") && eq > 0 && SecretMask.isSecret(plain.substring(2, eq)))
      return plain.substring(0, eq + 1) + SecretMask.MASK;
    // A value may be a URL
    String masked = SecretMask.url(plain);
    if (masked.equals(plain))
      return arg;
    return masked.chars().anyMatch(Character::isWhitespace) ? '"' + masked + '"' : masked;
  }

  /** Without the quotes that group; a quote inside the other kind stays. */
  private static String unquote(String arg) {
    StringBuilder sb = new StringBuilder();
    char quote = 0;
    for (char c : arg.toCharArray()) {
      if (quote == 0 && (c == '"' || c == '\''))
        quote = c;
      else if (quote != 0 && c == quote)
        quote = 0;
      else
        sb.append(c);
    }
    return sb.toString();
  }

  /** What the driver gets: its own properties, the user and the password. */
  private Properties connectProperties() {
    Properties p = new Properties();
    p.putAll(driverProps);
    if (user != null)
      p.setProperty("user", user);
    if (password != null)
      p.setProperty("password", password);
    return p;
  }

  /**
   * Open a new connection.
   * @return the connection
   * @throws SQLException from the driver; for a Derby that needs a newer
   *         Java, one that says so
   */
  public Connection open() throws SQLException {
    try {
      return DriverManager.getConnection(url, connectProperties());
    } catch (SQLException ex) {
      String derby = DerbyJavaCheck.problem(url);
      if (derby != null)
        throw new SQLException(derby, ex.getSQLState(), ex);
      throw ex;
    }
  }
}
// vi: sw=2 ts=8
