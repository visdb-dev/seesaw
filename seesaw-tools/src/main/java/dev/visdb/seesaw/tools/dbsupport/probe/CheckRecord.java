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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.visdb.seesaw.tools.dbsupport.SqlErrors;

/**
 * What a check found: facts, by fact id; the SQL it tried and what came
 * back; notes for the report.
 */
public final class CheckRecord {
  /** The check's outcome. */
  public enum Status {
    /**
     * it ran; facts.json says "attention" instead when the run found
     * something to fix, see {@link Attention}
     */
    RAN,
    /** the database can't run it, for example it has no TIME type */
    NOT_APPLICABLE,
    /** it failed unexpectedly; see the log */
    ERROR;

    /** @return the name used in facts.json */
    public String json() {
      return switch (this) {
        case RAN -> "ran";
        case NOT_APPLICABLE -> "n/a";
        case ERROR -> "error";
      };
    }
  }

  private final String id;
  private final String title;
  private final int version;
  private Status status = Status.RAN;
  private String reason;
  private final Map<String, Object> facts = new LinkedHashMap<>();
  private final List<Map<String, Object>> attempts = new ArrayList<>();
  private final List<String> notes = new ArrayList<>();

  /**
   * @param id the check's id
   * @param title the check's title
   */
  public CheckRecord(String id, String title) {
    this(id, title, 1);
  }

  /**
   * @param id the check's id
   * @param title the check's title
   * @param version the check's version
   */
  public CheckRecord(String id, String title, int version) {
    this.id = id;
    this.title = title;
    this.version = version;
  }

  /** @param check the check */
  public CheckRecord(Check check) {
    this(check.id(), check.title(), check.version());
  }

  /** @return the check's id */
  public String id() {
    return id;
  }

  /**
   * Record a fact.
   * @param factId the fact's id, such as {@code rounding.DECIMAL}
   * @param value a String, Boolean, Number, List or Map; null is recorded
   */
  public void fact(String factId, Object value) {
    facts.put(factId, value);
  }

  /** @return the facts */
  public Map<String, Object> facts() {
    return facts;
  }

  /**
   * Record that something was tried and worked.
   * @param what what it was for
   * @param sql the SQL, or a description of the JDBC calls
   * @param result what came back
   */
  public void tried(String what, String sql, Object result) {
    Map<String, Object> a = new LinkedHashMap<>();
    a.put("what", what);
    a.put("sql", sql);
    a.put("result", result);
    attempts.add(a);
  }

  /**
   * Record that something was tried and threw.
   * @param what what it was for
   * @param sql the SQL, or a description of the JDBC calls
   * @param ex what it threw
   */
  public void failed(String what, String sql, Throwable ex) {
    Map<String, Object> a = new LinkedHashMap<>();
    a.put("what", what);
    a.put("sql", sql);
    a.put("error", SqlErrors.describe(ex));
    attempts.add(a);
  }

  /** @param note a line for the report */
  public void note(String note) {
    notes.add(note);
  }

  /**
   * Mark the check not applicable.
   * @param why why
   */
  public void notApplicable(String why) {
    status = Status.NOT_APPLICABLE;
    reason = why;
  }

  /**
   * Mark the check failed.
   * @param why why
   */
  public void error(String why) {
    status = Status.ERROR;
    reason = why;
  }

  /** @return the status */
  public Status status() {
    return status;
  }

  /** @return the notes */
  public List<String> notes() {
    return notes;
  }

  /** @return the record for facts.json */
  public Map<String, Object> toMap() {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", id);
    m.put("title", title);
    m.put("version", version);
    m.put("status", status.json());
    if (reason != null)
      m.put("reason", reason);
    m.put("facts", facts);
    if (!notes.isEmpty())
      m.put("notes", notes);
    m.put("attempts", attempts);
    return m;
  }
}
// vi: sw=2 ts=8
