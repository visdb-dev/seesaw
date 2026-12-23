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

import java.awt.GraphicsEnvironment;
import java.io.Console;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import javax.swing.JOptionPane;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

import dev.visdb.seesaw.datasources.products.DbSupportFactory;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.SecretMask;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * How the demo connects: the URL and the driver properties, from a
 * {@code -p} file or from a {@link DbServer}'s defaults. The file has the
 * format the seesaw-tools use, see {@link DemoSetupException#PROPS_README}:
 * {@code url}, {@code user} and {@code connection.<name>} for a driver
 * property. The password comes from {@value #PASSWORD_ENV} or a prompt,
 * never from the file. Embedded servers get no user and no password.
 */
final class DemoConnect {
  /** The environment variable with the password: {@value}. */
  static final String PASSWORD_ENV = "SEESAW_DB_PASSWORD";
  /** The prefix of a driver property in the file: {@value}. */
  static final String CONNECTION_PREFIX = "connection.";
  private static final Set<String> KEYS = Set.of("url", "user");

  private final String url;
  private final Properties props;
  private final String source;

  private DemoConnect(String url, Properties props, String source) {
    this.url = url;
    this.props = props;
    this.source = source;
  }

  /**
   * @param server the server named on the command line, or null
   * @param propertyFile the {@code -p} file, or null
   * @return the connection settings; the password is asked for here if needed
   * @throws DemoSetupException for a bad file (E5, E13)
   */
  static DemoConnect of(DbServer server, String propertyFile) {
    Properties props = new Properties();
    String url;
    String user;
    if (propertyFile != null) {
      Properties p = readFile(propertyFile);
      Set<String> unknown = new TreeSet<>();
      for (String key : p.stringPropertyNames()) {
        if (key.equalsIgnoreCase("password")
            || key.regionMatches(true, 0, CONNECTION_PREFIX, 0, CONNECTION_PREFIX.length())
               && key.substring(CONNECTION_PREFIX.length()).equalsIgnoreCase("password")) {
          // E5
          throw DemoSetupException.error(sf(
              "%s: '%s': passwords don't go in the props file; use %s or the prompt. See %s",
              propertyFile, key, PASSWORD_ENV, DemoSetupException.PROPS_README));
        }
        if (key.startsWith(CONNECTION_PREFIX) && key.length() > CONNECTION_PREFIX.length())
          props.setProperty(key.substring(CONNECTION_PREFIX.length()), p.getProperty(key));
        else if (!KEYS.contains(key))
          unknown.add(key);
      }
      for (String key : unknown) {
        // E15
        DemoSetupException.warning(sf(
            "%s: unknown key '%s', ignored. Known keys: url, user, %s<name>. See %s",
            propertyFile, key, CONNECTION_PREFIX, DemoSetupException.PROPS_README));
      }
      url = p.getProperty("url");
      if (url == null || url.isBlank()) {
        // E13
        throw DemoSetupException.error(sf("%s: no url. See %s", propertyFile,
                                          DemoSetupException.PROPS_README));
      }
      user = p.getProperty("user");
    } else {
      url = server.defaultUrl();
      if (server == DbServer.H2)
        url += Globals.getOption(MainClass.H2Trace.class).getTraceUrlFlags();
      user = server.isEmbedded() ? null : DbServer.USER;
    }
    if (user != null) {
      props.setProperty("user", user);
      String password = password(user, url);
      if (password != null)
        props.setProperty("password", password);
    }
    return new DemoConnect(url, props, propertyFile != null ? propertyFile
                                       : "the defaults for " + server.cmdName());
  }

  private static Properties readFile(String propertyFile) {
    Properties p = new Properties();
    try (Reader r = Files.newBufferedReader(Path.of(propertyFile))) {
      p.load(r);
    } catch (NoSuchFileException ex) {
      throw DemoSetupException.error(sf("Property file '%s' not found. See %s",
                                        propertyFile, DemoSetupException.PROPS_README));
    } catch (IOException ex) {
      throw DemoSetupException.error(sf("Reading property file '%s': %s",
                                        propertyFile, ex.getMessage()), ex);
    }
    return p;
  }

  /**
   * The password from the environment, else a prompt. Cancel exits (E4).
   * @return the password; null without a display or console
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  private static String password(String user, String url) {
    String password = System.getenv(PASSWORD_ENV);
    if (password != null)
      return password;
    String prompt = sf("Password for %s at %s", user, SecretMask.url(url));
    if (GraphicsEnvironment.isHeadless()) {
      Console console = System.console();
      if (console == null) {
        System.err.printf("No %s and no console; connecting without a password%n",
                          PASSWORD_ENV);
        return null;
      }
      char[] pw = console.readPassword("%s: ", prompt);
      if (pw == null)
        cancel();
      return new String(pw);
    }
    String[] result = new String[1];
    try {
      SwingUtilities.invokeAndWait(() -> {
        JPasswordField field = new JPasswordField(20);
        int answer = JOptionPane.showConfirmDialog(
            null, new Object[] {prompt + sf("%n(or set %s)", PASSWORD_ENV), field},
            "SeeSaw Demo: password", JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.QUESTION_MESSAGE);
        if (answer == JOptionPane.OK_OPTION)
          result[0] = new String(field.getPassword());
      });
    } catch (InterruptedException | InvocationTargetException ex) {
      throw DemoSetupException.error("Password dialog: " + ex, ex);
    }
    if (result[0] == null)
      cancel();
    return result[0];
  }

  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  private static void cancel() {
    System.err.println("Canceled. Exiting.");
    System.exit(0);
  }

  /** @return the URL */
  String url() {
    return url;
  }

  /** @return the URL without its passwords and other secrets, to show */
  String maskedUrl() {
    return SecretMask.url(url);
  }

  /** A driver's message without the secrets of this connection. */
  private String mask(String text) {
    return SecretMask.message(text, url, props);
  }

  /** A driver's exception to log, without the secrets of this connection. */
  private Throwable mask(Throwable ex) {
    return SecretMask.exception(ex, url, props);
  }

  /** @return the driver properties, with user and password; a copy */
  Properties properties() {
    Properties p = new Properties();
    p.putAll(props);
    return p;
  }

  /**
   * Open a connection. The first one is checked against the server named on
   * the command line.
   * @return the connection
   * @throws DemoSetupException no driver (E2), can't connect (E3)
   */
  Connection open() {
    try {
      DriverManager.getDriver(url);
    } catch (SQLException ex) {
      String derby = DerbyJavaCheck.problem(url);
      if (derby != null)
        throw DemoSetupException.error(derby, ex);
      // E2
      DbServer guess = serverForUrl(url);
      throw DemoSetupException.error(sf(
          "No JDBC driver for %s (from %s).%s See %s", maskedUrl(), source,
          guess == null ? " Put the driver on the classpath."
          : sf(" Put %s on the classpath; with seesaw-demo-runner, run with -P%s.",
               guess.driverCoordinates(), guess.cmdName()),
          DemoSetupException.README), mask(ex));
    }
    try {
      return DriverManager.getConnection(url, properties());
    } catch (SQLException ex) {
      // E3, never a password
      throw DemoSetupException.error(sf(
          "Can't connect to %s as %s: %s%n"
          + "Is the server running, with database and user %s? The README has a Docker"
          + " command for each server, and the password goes in %s. See %s",
          maskedUrl(), props.getProperty("user", "(no user)"),
          mask(DemoLoader.sqlMessage(ex)),
          DbServer.DATABASE, PASSWORD_ENV, DemoSetupException.README),
          mask(ex));
    }
  }

  /**
   * E6: the server named on the command line must be what the URL connects to.
   * @param conn the connection
   * @param server the server named, or null
   * @return the DbSupport id of the connection, null if SeeSaw doesn't know it
   */
  static String checkServer(Connection conn, DbServer server) {
    String product;
    try {
      product = conn.getMetaData().getDatabaseProductName();
    } catch (SQLException ex) {
      throw DemoSetupException.error("Can't read the connection's metadata: "
                                     + DemoLoader.sqlMessage(ex), ex);
    }
    String id = DbSupportFactory.databaseId(product);
    if (server != null && !server.cmdName().equals(id)) {
      throw DemoSetupException.error(sf(
          "You asked for %s but the URL connects to %s (id %s). Name the server the URL"
          + " connects to, or leave the name out with -p and --schema. See %s",
          server.cmdName(), product, id, DemoSetupException.README));
    }
    return id;
  }

  /** @return the server whose URLs start like this one, or null */
  private static DbServer serverForUrl(String url) {
    for (DbServer server : DbServer.values()) {
      if (url.startsWith("jdbc:" + server.cmdName() + ":"))
        return server;
    }
    return null;
  }
}
// vi: sw=2 ts=8
