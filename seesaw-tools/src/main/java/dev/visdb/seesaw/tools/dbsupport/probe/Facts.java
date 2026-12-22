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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.core.util.Separators;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import dev.visdb.seesaw.utils.Version;

/**
 * A probe's results, as written to and read from facts.json.
 * <p>
 * The file has a format version, {@value #FORMAT}. Each check's record
 * holds its facts, keyed by fact id such as {@code rounding.DECIMAL}.
 * A check that changes what a fact means gives it a new id, so old files
 * stay readable.
 * <p>
 * A check's status is "ran", "attention" (it ran and found something to
 * fix, see {@link Attention}), "n/a" or "error". Files from before
 * "attention" say "ok" for "ran".
 */
public final class Facts {
  /** The facts.json format version: {@value}. */
  public static final int FORMAT = 1;

  private static final JsonMapper MAPPER = JsonMapper.builder()
      .enable(SerializationFeature.INDENT_OUTPUT).build();

  private final Map<String, Object> root;
  private final Map<String, Object> facts = new LinkedHashMap<>();

  private Facts(Map<String, Object> root) {
    this.root = root;
    for (Map<String, Object> c : checks()) {
      @SuppressWarnings("unchecked")
      Map<String, Object> f = (Map<String, Object>)c.get("facts");
      if (f != null)
        facts.putAll(f);
    }
  }

  /**
   * Build from a run.
   * @param records the checks' records, in order
   * @param setupMode auto, no-setup
   * @param setup what setup did
   * @return the facts
   */
  public static Facts of(List<CheckRecord> records, String setupMode,
                         Map<String, Object> setup) {
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("format", FORMAT);
    Map<String, Object> tool = new LinkedHashMap<>();
    tool.put("name", "DbSupportProbe");
    tool.put("seesaw", seesawVersion());
    root.put("tool", tool);
    root.put("date", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
    Map<String, Object> s = new LinkedHashMap<>();
    s.put("mode", setupMode);
    s.put("tables", setup);
    root.put("setup", s);
    List<Map<String, Object>> checks = new ArrayList<>();
    records.forEach(r -> checks.add(r.toMap()));
    root.put("checks", checks);
    Facts f = new Facts(root);
    List<Attention.Item> items = Attention.of(f);
    for (Map<String, Object> c : checks) {
      if ("ran".equals(c.get("status"))
          && items.stream().anyMatch(i -> i.check().equals(c.get("id"))))
        c.put("status", "attention");
    }
    return f;
  }

  /** @return SeeSaw's version, or "unknown" */
  public static String seesawVersion() {
    try {
      return Version.get().toString();
    } catch (RuntimeException ex) {
      return "unknown";
    }
  }

  /**
   * Read a facts.json.
   * @param file the file
   * @return the facts
   * @throws IOException if it can't be read or isn't facts.json
   */
  @SuppressWarnings("unchecked")
  public static Facts read(Path file) throws IOException {
    Map<String, Object> root;
    try {
      root = MAPPER.readValue(Files.readString(file, StandardCharsets.UTF_8), Map.class);
    } catch (RuntimeException ex) {
      throw new IOException(file + ": " + ex.getMessage(), ex);
    }
    if (!(root.get("format") instanceof Number n) || n.intValue() > FORMAT)
      throw new IOException(file + ": not a facts.json of format " + FORMAT + " or older");
    return new Facts(root);
  }

  /**
   * Write as JSON.
   * @param file where
   * @throws IOException on a write error
   */
  public void write(Path file) throws IOException {
    Files.writeString(file, MAPPER.writeValueAsString(root) + System.lineSeparator(),
                      StandardCharsets.UTF_8);
  }

  private static final JsonMapper COMPACT = JsonMapper.builder().build();

  /** One line, with a space after each "," and ":". */
  private static final DefaultPrettyPrinter ONE_LINE = new DefaultPrettyPrinter(
      new Separators()
          .withObjectNameValueSpacing(Separators.Spacing.AFTER)
          .withObjectEntrySpacing(Separators.Spacing.AFTER)
          .withArrayElementSpacing(Separators.Spacing.AFTER)
          .withObjectEmptySeparator("")
          .withArrayEmptySeparator(""))
      .withArrayIndenter(new DefaultPrettyPrinter.NopIndenter())
      .withObjectIndenter(new DefaultPrettyPrinter.NopIndenter());

  /**
   * @param value a fact's value
   * @return a string as is; anything else as one line of JSON, with a
   *         space after each "," and ":"
   */
  public static String compact(Object value) {
    if (value == null)
      return "null";
    if (value instanceof String s)
      return s;
    return COMPACT.writer().with(ONE_LINE).writeValueAsString(value);
  }

  /** @return the checks' records, as maps */
  @SuppressWarnings("unchecked")
  public List<Map<String, Object>> checks() {
    Object c = root.get("checks");
    return c instanceof List ? (List<Map<String, Object>>)c : List.of();
  }

  /**
   * Whether a check's record comes from an older version of the check. A
   * record without a version, from before versions, is version 1.
   * @param check a record from {@link #checks()}
   * @return what to say, such as "P2 from an older probe (v1, now v2);
   *         re-run to update"; null if it's current or the check is unknown
   */
  public String staleness(Map<String, Object> check) {
    String id = String.valueOf(check.get("id"));
    int saved = check.get("version") instanceof Number n ? n.intValue() : 1;
    for (Check c : DbSupportProbe.CHECKS) {
      if (c.id().equals(id) && c.version() > saved)
        return id + " from an older probe (v" + saved + ", now v" + c.version()
               + "); re-run to update";
    }
    return null;
  }

  /** @return {@link #staleness} of each check that's out of date */
  public List<String> staleChecks() {
    List<String> l = new ArrayList<>();
    for (Map<String, Object> c : checks()) {
      String s = staleness(c);
      if (s != null)
        l.add(s);
    }
    return l;
  }

  /** @return the root, as maps */
  public Map<String, Object> root() {
    return root;
  }

  /**
   * @param id fact id
   * @return true if some check recorded the fact, even as null
   */
  public boolean has(String id) {
    return facts.containsKey(id);
  }

  /**
   * @param id fact id
   * @return the value, a String, Boolean, Number, List or Map; or null
   */
  public Object get(String id) {
    return facts.get(id);
  }

  /**
   * @param id fact id
   * @return the value as a string, or null
   */
  public String str(String id) {
    Object v = facts.get(id);
    return v == null ? null : v.toString();
  }

  /**
   * @param id fact id
   * @return the map value, or an empty map
   */
  @SuppressWarnings("unchecked")
  public Map<String, Object> map(String id) {
    Object v = facts.get(id);
    return v instanceof Map ? (Map<String, Object>)v : Map.of();
  }

  /**
   * @param id fact id
   * @return the list value, or an empty list
   */
  @SuppressWarnings("unchecked")
  public List<Object> list(String id) {
    Object v = facts.get(id);
    return v instanceof List ? (List<Object>)v : List.of();
  }

  /** @return the database id, or "unknown" */
  public String dbId() {
    String id = str("db.id");
    return id == null ? "unknown" : id;
  }

  /**
   * The name for this result in probe-results, from the database and
   * driver versions: {@code <db version>_<driver version>}, each the first
   * dotted number in the version text.
   * @return the name, without extension
   */
  public String resultName() {
    return clean(str("db.productVersion")) + "_" + clean(str("driver.version"));
  }

  /**
   * The first dotted version number in the text, such as 23.26.4.0.0 in
   * "Oracle AI Database 26ai Free Release 23.26.4.0.0"; else the first
   * word, cleaned.
   */
  static String clean(String s) {
    if (s == null)
      return "unknown";
    Matcher m = VERSION.matcher(s);
    if (m.find())
      return m.group();
    String first = s.strip().split("\\s+")[0];
    String c = first.replaceAll("[^A-Za-z0-9.]+", "-").replaceAll("^-+|-+$", "");
    if (c.length() > 40)
      c = c.substring(0, 40);
    return c.isEmpty() ? "unknown" : c;
  }

  private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+)+");
}
// vi: sw=2 ts=8
