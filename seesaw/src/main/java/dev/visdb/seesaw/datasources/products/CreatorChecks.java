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
package dev.visdb.seesaw.datasources.products;

import java.sql.SQLException;

import static java.lang.System.Logger.Level.ERROR;
import static java.lang.System.Logger.Level.INFO;
import static java.lang.System.Logger.Level.WARNING;

/**
 * What the built-in creators share: which server versions they accept, and
 * what they say about the others. The rules are in the
 * package javadoc, <a href="package-summary.html#versions">Versions</a>.
 */
final class CreatorChecks {
  /** Where the version messages point: the package javadoc, "Versions". */
  static final String VERSIONS_DOC
      = "https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/"
        + "package-summary.html#versions";

  private CreatorChecks() {
  }

  /** A server version, major and minor. */
  record Version(int major, int minor) implements Comparable<Version> {
    @Override
    public int compareTo(Version o) {
      return major != o.major ? Integer.compare(major, o.major)
                              : Integer.compare(minor, o.minor);
    }

    @Override
    public String toString() {
      return major + "." + minor;
    }
  }

  /**
   * Check a server's version against a creator's MINIMUM, OLDEST and
   * NEWEST. Older than OLDEST logs a WARNING, newer than NEWEST an INFO.
   *
   * @param logger the creator's logger
   * @param creator the creator's simple name
   * @param dbSupport the simple name of the class it creates
   * @param server the server's product name and version text
   * @param version the server's version
   * @param minimum the oldest version that has the features needed
   * @param oldest the oldest version checked
   * @param newest the newest version checked
   * @throws IllegalStateException if the version is older than minimum
   */
  static void version(System.Logger logger, String creator, String dbSupport, String server,
                      Version version, Version minimum, Version oldest, Version newest) {
    if (version.compareTo(minimum) < 0)
      throw fail(logger, server + " is older than " + creator + ".MINIMUM " + minimum + "; "
                 + dbSupport + " needs features it doesn't have, so SeeSaw won't run. To"
                 + " support it, run DbSupportProbe on it, finish the draft it writes, check"
                 + " that with DbSupportVerify --draft, and register the draft's creator in"
                 + " your application with a position below 1000, so it's tried before "
                 + creator + ". See " + VERSIONS_DOC);
    if (version.compareTo(oldest) < 0)
      logger.log(WARNING, () -> server + " is older than " + creator + ".OLDEST " + oldest
                 + ", the oldest version " + dbSupport + " was checked on; using it anyway."
                 + " Run DbSupportVerify on it and send the result. See " + VERSIONS_DOC);
    else if (version.compareTo(newest) > 0)
      logger.log(INFO, () -> server + " is newer than " + creator + " was checked on ("
                 + newest + "); run DbSupportVerify on it. See " + VERSIONS_DOC);
  }

  /** Log that a creator can't read the metadata, so it returns null. */
  static void noMetadata(System.Logger logger, String creator, SQLException ex) {
    logger.log(WARNING, creator + ": can't read the database metadata; the next creator is"
               + " tried. See " + VERSIONS_DOC, ex);
  }

  /**
   * Log the message as an ERROR and print it to stderr, which a log
   * configuration can't hide.
   * @return the exception to throw
   */
  static IllegalStateException fail(System.Logger logger, String msg) {
    logger.log(ERROR, msg);
    System.err.println("ERROR: " + msg);
    return new IllegalStateException(msg);
  }
}
// vi: sw=2 ts=8
