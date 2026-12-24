/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

package dev.visdb.seesaw.utils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Replaces the secrets in how a program connects to a database, such as a
 * password in a JDBC URL, with {@value #MASK}, for logs, reports and error
 * messages.
 * <p>
 * A secret is found by where it is, or by its name, see
 * {@link #isSecret(String)}. Where a URL is ambiguous, too much is masked
 * rather than too little. A secret with a name that doesn't look like one
 * is not found.
 */
public final class SecretMask {
  /** What is shown in place of a secret: {@value}. */
  public static final String MASK = "***";

  /** A shorter secret isn't looked for in a message, it matches ordinary text. */
  private static final int MIN_IN_MESSAGE = 4;

  /** The name of a secret setting, and the "=". */
  private static final String NAME
      = "(?:(?:[\\w.\\-]*(?:pass|pwd|secret|token|credential)[\\w.\\-]*|[\\w.\\-]*key)\\s*=\\s*)";
  /** SQL Server: {a;b}, with }} for a }. */
  private static final String BRACES = "\\{(?:[^}]|\\}\\})*+\\}";

  // In each pattern group 1 is kept, group 2 is the secret.
  /** ;name=value, where a value may have &amp;, or a ';' in braces or as H2's \; */
  private static final Pattern SEMICOLON = Pattern.compile(
      "(?i)(?<=;)(\\s*" + NAME + ")(" + BRACES + "[^;]*|(?:\\\\;|[^;])*+)");
  /** ?name=value and &amp;name=value, where a value may have ';' */
  private static final Pattern QUERY = Pattern.compile("(?i)(?<=[?&])(" + NAME + ")([^&]*)");
  /** Anywhere else, such as MySQL's (host=h,password=x) */
  private static final Pattern OTHER = Pattern.compile(
      "(?i)(" + NAME + ")(?!\\*\\*\\*(?:[;&]|$))([^;&]*)");
  /** One of the settings in MySQL's (host=h,password=x); group 1 is the secret. */
  private static final Pattern HOST_SETTING = Pattern.compile("(?i)" + NAME + "([^,)&;]*)");
  /** //user:password@host, one or more hosts */
  private static final Pattern USER_INFO = Pattern.compile("(//[^/:@?;,()\\[\\s]*:)([^?;]*)(?=@)");
  /** The same, for a password with a '?' or ';'; not //host:port */
  private static final Pattern USER_INFO_ODD = Pattern.compile(
      "(//[^/:@?;,()\\[\\s]*:)(?!\\d+(?:[/?;,]|$)|\\*\\*\\*@)(.*)(?=@)");
  /** jdbc:oracle:thin:user/password@... */
  private static final Pattern ORACLE = Pattern.compile(
      "(?i)(jdbc:oracle:\\w+:[^/@]*/)(.*)(?=@)");

  private SecretMask() {
  }

  /**
   * Whether a setting is a secret, by its name: it contains {@code pass},
   * {@code pwd}, {@code secret}, {@code token} or {@code credential}, or ends
   * with {@code key}, in any case.
   * @param name the name of a driver property, URL setting or similar
   * @return true if the value should not be shown
   */
  public static boolean isSecret(String name) {
    return Pattern.matches("(?is)" + NAME, name + "=");
  }

  /**
   * A JDBC URL without its secrets: the value of a setting for which
   * {@link #isSecret(String)} is true, the password in
   * {@code //user:password@host} and in Oracle's {@code user/password@}.
   * @param url the URL, may be null
   * @return the URL to show, null if url is null
   */
  public static String url(String url) {
    return maskUrl(url, new HashSet<>());
  }

  /**
   * Driver properties as {@code name=value, ...}, sorted by name, without the
   * values for which {@link #isSecret(String)} is true.
   * @param props the properties
   * @return the text, empty if there are no properties
   */
  public static String properties(Properties props) {
    return props.stringPropertyNames().stream().sorted()
        .map(n -> n + "=" + (isSecret(n) ? MASK : props.getProperty(n)))
        .collect(Collectors.joining(", "));
  }

  /**
   * A message, such as a driver's when it can't connect, without the secrets
   * of the connection: the URL is shown as {@link #url(String)} does, and
   * any secret of the URL or the properties is masked where it appears by
   * itself. Not masked by itself: a secret with less than 4 characters, or
   * one that is the same as something shown anyway, the {@code user} property
   * or part of the masked URL.
   * @param text the message, may be null
   * @param url the URL used to connect, may be null
   * @param props the driver properties used to connect, may be null
   * @return the message to show, null if text is null
   */
  public static String message(String text, String url, Properties props) {
    if (text == null)
      return null;
    Set<String> secrets = new HashSet<>();
    String shown = maskUrl(url, secrets);
    String user = null;
    if (props != null) {
      user = props.getProperty("user");
      for (String name : props.stringPropertyNames()) {
        if (isSecret(name))
          secrets.add(props.getProperty(name));
      }
    }
    String s = text;
    if (url != null && !url.isEmpty())
      s = s.replace(url, shown);
    for (String secret : secrets.stream()
        .sorted(Comparator.comparingInt(String::length).reversed()).toList()) {
      if (secret.length() >= MIN_IN_MESSAGE && !secret.equals(user)
          && (shown == null || !shown.contains(secret)))
        s = s.replace(secret, MASK);
    }
    return s;
  }

  /**
   * An exception to give to a logger, without the secrets of the connection.
   * If no message in it, its causes or its suppressed exceptions has a secret
   * then it is {@code ex} itself. Otherwise it is a copy where the messages are
   * masked as {@link #message(String, String, Properties)} does; the stack
   * frames are not changed.
   * {@snippet :
   * logger.log(ERROR, "Can't connect", SecretMask.exception(ex, url, props));
   * }
   * To discard an exception that has a secret, rather than mask it, check
   * whether the result is {@code ex}.
   * <p>
   * The copy is only for a logger; don't throw it. It prints with the name of
   * the original's class, but it isn't of that class: a cause that was copied
   * isn't an {@code instanceof SQLException}, and has no SQLState or
   * {@code getNextException()}. {@code getCause()} and {@code getSuppressed()}
   * never lead to an exception with a secret.
   * @param ex the exception, may be null
   * @param url the URL used to connect, may be null
   * @param props the driver properties used to connect, may be null
   * @return the exception to log, null if ex is null
   */
  public static Throwable exception(Throwable ex, String url, Properties props) {
    return masked(ex, s -> message(s, url, props), new IdentityHashMap<>());
  }

  /** @param copies the copies so far, by original; exceptions may form a loop */
  private static Throwable masked(Throwable ex, UnaryOperator<String> mask,
                                  Map<Throwable, Masked> copies) {
    if (ex == null || !hasSecret(ex, mask, Collections.newSetFromMap(new IdentityHashMap<>())))
      return ex;
    Masked copy = copies.get(ex);
    if (copy == null) {
      copy = new Masked(mask.apply(ex.getMessage()), maskedText(ex, mask));
      copies.put(ex, copy);
      copy.setStackTrace(ex.getStackTrace());
      copy.cause = masked(ex.getCause(), mask, copies);
      for (Throwable t : ex.getSuppressed())
        copy.addSuppressed(masked(t, mask, copies));
    }
    return copy;
  }

  private static boolean hasSecret(Throwable ex, UnaryOperator<String> mask,
                                   Set<Throwable> seen) {
    if (ex == null || !seen.add(ex))
      return false;
    if (!Objects.equals(ex.getMessage(), mask.apply(ex.getMessage()))
        || !ex.toString().equals(maskedText(ex, mask))
        || hasSecret(ex.getCause(), mask, seen))
      return true;
    for (Throwable t : ex.getSuppressed()) {
      if (hasSecret(t, mask, seen))
        return true;
    }
    return false;
  }

  /** What toString() gives, masked, but for the class name at its start. */
  private static String maskedText(Throwable ex, UnaryOperator<String> mask) {
    String s = ex.toString();
    String name = ex.getClass().getName();
    return s.startsWith(name) ? name + mask.apply(s.substring(name.length())) : mask.apply(s);
  }

  /** The copy of an exception; see {@link #exception}. */
  @SuppressWarnings("serial")
  private static final class Masked extends Exception {
    private final String text;
    private Throwable cause;

    Masked(String message, String text) {
      super(message);
      this.text = text;
    }

    @Override
    public synchronized Throwable getCause() {
      return cause;
    }

    @Override
    public String toString() {
      return text;
    }
  }

  /** @param secrets gets what was masked, in the forms a message may have it */
  private static String maskUrl(String url, Collection<String> secrets) {
    if (url == null)
      return null;
    String s = url;
    for (Pattern p : new Pattern[] {ORACLE, USER_INFO, USER_INFO_ODD, SEMICOLON, QUERY, OTHER})
      s = p.matcher(s).replaceAll(m -> {
        addForms(m.group(2), secrets);
        return Matcher.quoteReplacement(m.group(1) + MASK);
      });
    return s;
  }

  /**
   * With several hosts, what was masked has more than one password:
   * {@code pw1@h1,user2:pw2} or {@code pw1),(host=h2,password=pw2)/db}.
   */
  private static void addHosts(String value, Collection<String> secrets) {
    String[] hosts = value.split(",");
    for (int i = 0; i < hosts.length && hosts.length > 1; i++) {
      // The first starts with its password, the last ends with it
      int start = i == 0 ? 0 : hosts[i].indexOf(':') + 1;
      int end = hosts[i].lastIndexOf('@');
      if (end < 0 && i == hosts.length - 1)
        end = hosts[i].length();
      if (end > start && (i == 0 || start > 0))
        secrets.add(hosts[i].substring(start, end));
    }
    Matcher m = HOST_SETTING.matcher(value);
    while (m.find())
      secrets.add(m.group(1));
  }

  private static void addForms(String value, Collection<String> secrets) {
    secrets.add(value);
    // Too much may have been masked: (password=x)/db or (password=x,port=1)
    secrets.add(value.split("[),]", 2)[0]);
    addHosts(value, secrets);
    if (value.startsWith("{") && value.endsWith("}"))
      secrets.add(value.substring(1, value.length() - 1).replace("}}", "}"));
    try {
      secrets.add(URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8));
    } catch (IllegalArgumentException ex) {
      // A '%' that isn't an encoding, the value is as it stands
    }
  }
}
