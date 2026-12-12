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

import java.io.StringWriter;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The emitter's code, from facts that need every override, compiles.
 */
class EmitterTest {
  @TempDir
  Path tmp;

  /** Facts that need every override, as a probe of an odd database would write them. */
  static Facts oddDatabase(Path tmp) throws Exception {
    CheckRecord p0 = new CheckRecord("P0", "Environment");
    p0.fact("db.productName", "Odd DB");
    p0.fact("db.productVersion", "3.1 (build 7)");
    p0.fact("db.id", "odd");
    p0.fact("db.majorVersion", 3);
    p0.fact("driver.name", "Odd JDBC");
    p0.fact("driver.version", "3.1.0");
    CheckRecord p1 = new CheckRecord("P1", "Row number query");
    p1.fact("rownum.form", "ROW_NUMBER() OVER ()");
    p1.fact("rownum.template", "SELECT * FROM (SELECT {cols}, ROW_NUMBER() OVER () AS {rn}"
                               + " FROM {table}) q {trailing}");
    CheckRecord p2 = new CheckRecord("P2", "Array element type");
    p2.fact("array.elementTypeMethod", "h2Style");
    CheckRecord p4 = new CheckRecord("P4", "Fraction rounding");
    p4.fact("rounding.DECIMAL", "HALF_EVEN");
    p4.fact("rounding.TIME", "DOWN");
    p4.fact("rounding.TIMESTAMP", "HALF_EVEN");
    p4.fact("time.midnight", "truncates");
    p4.fact("timestamp.midnight", "clamps to 23:59:59.9");
    CheckRecord p5 = new CheckRecord("P5", "java.time");
    p5.fact("javatime.supported", false);
    CheckRecord p6 = new CheckRecord("P6", "getString text");
    p6.fact("getString.date", Map.of("text", "23.11.2026", "isoParses", false));
    p6.fact("getString.isoParses", false);
    CheckRecord p7 = new CheckRecord("P7", "Column metadata");
    p7.fact("column.bool", Map.of("declared", "NUMBER(1)", "jdbcType", "NUMERIC",
                                  "typeName", "NUMBER", "precision", 1));
    p7.fact("columnType.candidates", List.of("bool: declared NUMBER(1), reported NUMERIC"));
    CheckRecord p10 = new CheckRecord("P10", "Other");
    p10.fact("text.emptyStringIsNull", true);
    Facts f = Facts.of(List.of(p0, p1, p2, p4, p5, p6, p7, p10), "auto", Map.of());
    Path file = tmp.resolve("facts.json");
    f.write(file);
    return Facts.read(file);
  }

  @Test
  void everyOverrideCompiles() throws Exception {
    Facts f = oddDatabase(tmp);
    for (String m : Emitter.METHODS)
      assertThat(Emitter.emit(f, m).kind()).as(m).isNotIn(Emitter.Kind.DEFAULT,
                                                           Emitter.Kind.NEEDS_PROBE);
    String sup = Emitter.draftDbSupport(f);
    String creator = Emitter.draftCreator(f);
    assertThat(sup).contains("class OddDbSupport extends DbSupportBase",
                             "case DECIMAL, NUMERIC, TIMESTAMP -> Optional.of(RoundingMode.HALF_EVEN);",
                             "case TIME -> Optional.of(RoundingMode.DOWN);",
                             "case TIMESTAMP -> Optional.of(EndOfDay.CLAMPS);",
                             "return JDBCType.BOOLEAN;");
    assertThat(f.resultName()).isEqualTo("3.1_3.1.0");
    assertThat(Facts.clean("Oracle AI Database 26ai Free Release 23.26.4.0.0 - Develop"))
        .isEqualTo("23.26.4.0.0");
    assertThat(Facts.clean("mysql-connector-j-26.10.0 (Revision: fac92011)"))
        .isEqualTo("26.10.0");
    assertThat(Facts.clean("v2.0.1")).isEqualTo("2.0.1");
    assertThat(Facts.clean("beta")).isEqualTo("beta");
    compile(Map.of("OddDbSupport", sup, "OddDbSupportCreator", creator));
  }

  @Test
  void emptyFactsNeedAProbe() throws Exception {
    Facts f = Facts.of(List.of(new CheckRecord("P0", "Environment")), "auto", Map.of());
    for (String m : Emitter.METHODS)
      assertThat(Emitter.emit(f, m).kind()).as(m).isEqualTo(Emitter.Kind.NEEDS_PROBE);
  }

  /** A midnight fact the emitter doesn't know leaves the default, and says why. */
  @Test
  void unknownMidnightFact() throws Exception {
    CheckRecord p4 = new CheckRecord("P4", "Fraction rounding");
    p4.fact("time.midnight", "other: 23:59:59");
    p4.fact("timestamp.midnight", "truncates");
    Facts f = Facts.of(List.of(new CheckRecord("P0", "Environment"), p4), "auto", Map.of());
    Emitter.Snippet s = Emitter.emit(f, "endOfDayRounding");
    assertThat(s.kind()).isEqualTo(Emitter.Kind.DEFAULT);
    assertThat(s.why()).contains("TIME(1) 23:59:59.96: other: 23:59:59",
                                 "TIMESTAMP(1) 2026-12-31 23:59:59.96: truncates",
                                 "write it by hand");
  }

  private void compile(Map<String, String> sources) {
    JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
    List<JavaFileObject> files = sources.entrySet().stream()
        .map(e -> (JavaFileObject)new SimpleJavaFileObject(
            URI.create("string:///" + e.getKey() + ".java"), JavaFileObject.Kind.SOURCE) {
          @Override
          public CharSequence getCharContent(boolean ignore) {
            return e.getValue();
          }
        }).toList();
    StringWriter diag = new StringWriter();
    boolean ok = javac.getTask(diag, null, null,
                               List.of("-d", tmp.toString(), "-proc:none", "-classpath",
                                       System.getProperty("java.class.path")),
                               null, files).call();
    assertThat(ok).as(diag.toString() + "\n" + sources).isTrue();
  }
}
// vi: sw=2 ts=8
