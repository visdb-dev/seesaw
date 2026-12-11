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
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import dev.visdb.seesaw.datasources.products.DbSupportCreator;
import dev.visdb.seesaw.tools.dbsupport.CommandLine.UsageException;
import dev.visdb.seesaw.tools.dbsupport.probe.Emitter;

/**
 * A probe's draft DbSupport and creator, compiled from a directory, as
 * DbSupportProbe wrote them or as edited. The creator isn't registered;
 * the verifier calls it directly.
 */
final class Draft {
  /** The declaration and its initializer, up to the first ");". */
  private static final Pattern NOT_WRITTEN = Pattern.compile(
      Pattern.quote(Emitter.NOT_WRITTEN_DECL) + "\\s*=.*?\\)\\s*;", Pattern.DOTALL);
  private static final Pattern PACKAGE = Pattern.compile("(?m)^package\\s+([\\w.]+)\\s*;");

  /** The draft DbSupport's source file. */
  final Path source;
  /** Its NOT_WRITTEN list, empty when finished. */
  final List<String> notWritten;
  /** The creator, or null if not compiled. */
  final DbSupportCreator creator;

  private Draft(Path source, List<String> notWritten, DbSupportCreator creator) {
    this.source = source;
    this.notWritten = notWritten;
    this.creator = creator;
  }

  /**
   * Find the draft in a directory, compile it, and read its NOT_WRITTEN
   * list from the class. If the list is empty, or unfinished is true,
   * load the creator.
   * @param dir the directory with {@code *DbSupport.java} and
   *        {@code *DbSupportCreator.java}
   * @param work a directory for the compiled classes
   * @param unfinished if true, compile with NOT_WRITTEN emptied, so the
   *        unwritten methods throw when checked
   * @return the draft; its creator is null when it isn't finished and
   *         unfinished is false
   * @throws UsageException if the directory doesn't hold one draft, or it
   *         doesn't compile
   * @throws IOException on a read or write error
   */
  static Draft load(Path dir, Path work, boolean unfinished) throws UsageException, IOException {
    if (!Files.isDirectory(dir))
      throw new UsageException("--draft: not a directory: " + dir);
    Path sup = one(dir, "DbSupport.java");
    Path creator = one(dir, "DbSupportCreator.java");
    String text = Files.readString(sup, StandardCharsets.UTF_8);

    // Compile it as written, and read NOT_WRITTEN from the class.
    ClassLoader loader = compile(text, sup, creator, work.resolve("as-written"));
    List<String> notWritten = notWritten(loader, className(sup));
    if (!notWritten.isEmpty() && !unfinished)
      return new Draft(sup, notWritten, null);
    if (!notWritten.isEmpty()) {
      // Again with NOT_WRITTEN emptied, so the constructor lets it be checked.
      Matcher m = NOT_WRITTEN.matcher(text);
      if (!m.find())
        throw new UsageException("--draft-unfinished: can't find \"" + Emitter.NOT_WRITTEN_DECL
                                 + " = ...;\" in " + sup);
      text = text.substring(0, m.start()) + Emitter.NOT_WRITTEN_DECL + " = List.of();"
             + text.substring(m.end());
      loader = compile(text, sup, creator, work.resolve("unfinished"));
    }
    String creatorName = className(creator);
    try {
      Object c = loader.loadClass(creatorName).getConstructor().newInstance();
      return new Draft(sup, notWritten, (DbSupportCreator)c);
    } catch (ReflectiveOperationException | ClassCastException ex) {
      throw new UsageException("--draft: can't make a " + creatorName + ": " + ex);
    }
  }

  /** The class's NOT_WRITTEN, or empty if it has none. */
  private static List<String> notWritten(ClassLoader loader, String className)
      throws UsageException {
    try {
      Class<?> c = loader.loadClass(className);
      Field f;
      try {
        f = c.getDeclaredField("NOT_WRITTEN");
      } catch (NoSuchFieldException ex) {
        return List.of();
      }
      f.setAccessible(true);
      List<String> l = new ArrayList<>();
      if (f.get(null) instanceof Collection<?> names)
        names.forEach(n -> l.add(String.valueOf(n)));
      return l;
    } catch (ReflectiveOperationException | LinkageError ex) {
      throw new UsageException("--draft: can't load " + className + ": " + ex);
    }
  }

  private static ClassLoader compile(String supText, Path sup, Path creator, Path work)
      throws UsageException, IOException {
    Path src = work.resolve("src");
    Path classes = work.resolve("classes");
    Files.createDirectories(src);
    Files.createDirectories(classes);
    Path supCopy = src.resolve(sup.getFileName());
    Path creatorCopy = src.resolve(creator.getFileName());
    Files.writeString(supCopy, supText, StandardCharsets.UTF_8);
    Files.copy(creator, creatorCopy, StandardCopyOption.REPLACE_EXISTING);

    JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
    if (javac == null)
      throw new UsageException("--draft needs a JDK, to compile the draft");
    StringWriter errors = new StringWriter();
    boolean ok = javac.getTask(errors, null, null,
        List.of("-d", classes.toString(), "-classpath", System.getProperty("java.class.path"),
                "-proc:none"),
        null, javac.getStandardFileManager(null, null, StandardCharsets.UTF_8)
                   .getJavaFileObjects(supCopy, creatorCopy)).call();
    if (!ok)
      throw new UsageException("--draft: the draft doesn't compile:\n" + errors);
    return new URLClassLoader(new URL[] {classes.toUri().toURL()},
                              Draft.class.getClassLoader());
  }

  private static Path one(Path dir, String suffix) throws UsageException, IOException {
    List<Path> l;
    try (Stream<Path> s = Files.list(dir)) {
      l = s.filter(p -> p.getFileName().toString().endsWith(suffix)
                        && (suffix.equals("DbSupportCreator.java")
                            || !p.getFileName().toString().endsWith("DbSupportCreator.java")))
          .toList();
    }
    if (l.size() != 1)
      throw new UsageException("--draft: " + dir + " needs one *" + suffix + ", has "
                               + l.size());
    return l.get(0);
  }

  private static String className(Path file) throws IOException {
    String text = Files.readString(file, StandardCharsets.UTF_8);
    Matcher m = PACKAGE.matcher(text);
    String simple = file.getFileName().toString().replaceFirst("\\.java$", "");
    return m.find() ? m.group(1) + "." + simple : simple;
  }
}
// vi: sw=2 ts=8
