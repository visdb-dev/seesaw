package dev.visdb.seesaw.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The URL fallback of {@link SsUtils#databaseName}. */
public class SsUtilsDatabaseNameTest {
  @Test
  public void urlDatabaseName() {
    assertEquals("seesaw_demo", SsUtils.urlDatabaseName("jdbc:derby:memory:seesaw_demo;create=true"));
    assertEquals("suppliers_and_parts", SsUtils.urlDatabaseName("jdbc:hsqldb:mem:suppliers_and_parts"));
    assertEquals("demo", SsUtils.urlDatabaseName("jdbc:derby:/home/me/db/demo"));
    assertEquals("xdb", SsUtils.urlDatabaseName("jdbc:hsqldb:hsql://localhost:9001/xdb"));
    assertEquals("seesaw_demo", SsUtils.urlDatabaseName("jdbc:derby://host:1527/seesaw_demo;user=a"));
    assertEquals("seesaw_demo", SsUtils.urlDatabaseName("jdbc:postgresql://localhost/seesaw_demo?ssl=false"));
    assertNull(SsUtils.urlDatabaseName("jdbc:mysql://localhost:3306/"));
    assertNull(SsUtils.urlDatabaseName(null));
    // Never a password
    assertEquals("host", SsUtils.urlDatabaseName("jdbc:mysql://bob:S3cret@host"));
    assertEquals("host", SsUtils.urlDatabaseName("jdbc:mysql://bob:S3;cret@host"));
    assertEquals("db", SsUtils.urlDatabaseName("jdbc:mysql://bob:S3cret@host/db"));
  }
}
