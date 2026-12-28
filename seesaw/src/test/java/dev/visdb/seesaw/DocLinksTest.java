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
package dev.visdb.seesaw;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Links to a section of this project's javadoc or of a Markdown file, in
 * error messages, javadoc and Markdown files: the section exists. A browser
 * opens the page at the top if it doesn't, with no error.
 * <p>
 * A javadoc section is an {@code id="..."} in the class's or the package's
 * source. A link to a method or a field isn't checked.
 */
class DocLinksTest {
  private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
  private static final List<String> MODULES = List.of(
      "seesaw", "seesaw-tools", "seesaw-demo", "contrib/dbsupport",
      "contrib/lgooddatepicker", "contrib/simplevalidation", "contrib/contrib-docs");
  private static final String JAVA = "src/main/java";

  private static final Pattern SITE_LINK = Pattern.compile(
      "https://visdb-dev\\.github\\.io/seesaw/([\\w./-]+)\\.html#([a-z][a-z0-9-]*)(?![\\w(%.-])");
  private static final Pattern RELATIVE_HTML = Pattern.compile(
      "href=\"(?!https?:)([\\w./-]*?)(?:\\.html)?#([a-z][a-z0-9-]*)\"");
  private static final Pattern GITHUB_MD = Pattern.compile(
      "https://github\\.com/visdb-dev/seesaw/blob/main/([\\w./-]+\\.md)#([\\w-]+)");
  private static final Pattern RELATIVE_MD = Pattern.compile(
      "\\]\\((?!https?:)([\\w./-]*)#([\\w-]+)\\)");

  @Test
  void sectionsExist() throws IOException {
    List<String> bad = new ArrayList<>();
    int checked = 0;
    for (Path file : files()) {
      String text = Files.readString(file);
      boolean java = file.toString().endsWith(".java");
      if (java)   // a link split over string constants
        text = text.replaceAll("\"\\s*\\+\\s*\"", "");
      checked += check(file, text, SITE_LINK, bad, DocLinksTest::javadocSource, false);
      checked += check(file, text, GITHUB_MD, bad, ROOT::resolve, true);
      if (java) {
        checked += check(file, text, RELATIVE_HTML, bad,
                         page -> page.isEmpty() ? file : page.equals("package-summary")
                                 ? file.resolveSibling("package-info.java")
                                 : file.resolveSibling(page + ".java"), false);
      } else {
        checked += check(file, text, RELATIVE_MD, bad,
                         page -> page.isEmpty() ? file : file.resolveSibling(page), true);
      }
    }
    assertThat(bad).as("links to a section that doesn't exist").isEmpty();
    assertThat(checked).as("links found").isGreaterThan(50);
  }

  /** The main sources and the Markdown files, without build output. */
  private static List<Path> files() throws IOException {
    List<Path> files = new ArrayList<>();
    for (String module : MODULES) {
      Path java = ROOT.resolve(module).resolve(JAVA);
      if (Files.isDirectory(java)) {
        try (Stream<Path> s = Files.walk(java)) {
          s.filter(f -> f.toString().endsWith(".java")).forEach(files::add);
        }
      }
    }
    for (String dir : List.of(".", "NOTES", "seesaw", "seesaw-tools", "seesaw-demo",
                              "seesaw-demo-runner", "contrib/dbsupport",
                              "contrib/dbsupport/probe-results")) {
      Path d = ROOT.resolve(dir).normalize();
      if (Files.isDirectory(d)) {
        try (Stream<Path> s = Files.list(d)) {
          s.filter(f -> f.toString().endsWith(".md")).forEach(files::add);
        }
      }
    }
    return files;
  }

  /** Where a link's page is; null if it can't be found. */
  private interface Finder {
    Path find(String page);
  }

  private static int check(Path file, String text, Pattern link, List<String> bad,
                           Finder finder, boolean markdown) throws IOException {
    int count = 0;
    Matcher m = link.matcher(text);
    while (m.find()) {
      count++;
      Path target = finder.find(m.group(1));
      if (target == null || !Files.isRegularFile(target)
          || !(markdown ? headings(target).contains(m.group(2))
               : Files.readString(target).contains("id=\"" + m.group(2) + "\"")))
        bad.add(ROOT.relativize(file) + ": " + m.group());
    }
    return count;
  }

  /** The source of a page on the javadoc site, such as dev/visdb/x/package-summary. */
  private static Path javadocSource(String page) {
    String source = page.replaceAll("package-summary$", "package-info") + ".java";
    for (String module : MODULES) {
      Path p = ROOT.resolve(module).resolve(JAVA).resolve(source);
      if (Files.isRegularFile(p))
        return p;
    }
    return null;
  }

  /** The anchors GitHub makes from a Markdown file's headings. */
  private static Set<String> headings(Path file) throws IOException {
    Set<String> anchors = new HashSet<>();
    boolean code = false;
    for (String line : Files.readAllLines(file)) {
      if (line.stripLeading().startsWith("```"))
        code = !code;
      if (code || !line.matches("#{1,6} .*"))
        continue;
      String title = line.replaceFirst("^#+ ", "").replaceAll("\\[([^]]*)\\]\\([^)]*\\)", "$1");
      String anchor = title.strip().toLowerCase(Locale.ROOT)
          .replaceAll("[^\\p{L}\\p{N} _-]", "").replace(' ', '-');
      String unique = anchor;
      for (int i = 1; !anchors.add(unique); i++)
        unique = anchor + "-" + i;
    }
    return anchors;
  }
}
// vi: sw=2 ts=8
