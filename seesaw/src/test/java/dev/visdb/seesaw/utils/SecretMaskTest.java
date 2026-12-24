package dev.visdb.seesaw.utils;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.SQLException;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** Passwords and other secrets in URLs, driver properties and messages. */
public class SecretMaskTest {
  @ParameterizedTest
  @CsvSource(delimiter = ' ', quoteCharacter = '`', value = {
    "jdbc:x://h/db?user=u&sslPassword=S3cret&ssl=true jdbc:x://h/db?user=u&sslPassword=***&ssl=true",
    "jdbc:mysql://h:3306/db?user=u&password1=S3cret jdbc:mysql://h:3306/db?user=u&password1=***",
    "jdbc:x://h/db?password=S3;cret&a=b jdbc:x://h/db?password=***&a=b",
    "jdbc:mysql://bob:S3cret@h:3306/db?a=b jdbc:mysql://bob:***@h:3306/db?a=b",
    "jdbc:mysql://bob:S3/cr@et@h/db jdbc:mysql://bob:***@h/db",
    "jdbc:mysql://bob:S3?cr;et@h/db jdbc:mysql://bob:***@h/db",
    "jdbc:mysql://bob:1234@h/db?x=a@b jdbc:mysql://bob:***@h/db?x=a@b",
    "jdbc:mysql://:S3cret@h/db jdbc:mysql://:***@h/db",
    "jdbc:mysql://a:S3cret@h1:1,b:S3cret@h2:2/db jdbc:mysql://a:***@h2:2/db",
    "jdbc:mysql://address=(host=h)(password=S3cret)/db jdbc:mysql://address=(host=h)(password=***",
    "jdbc:mysql://(host=h,password=S3cret,port=1)/db?a=b jdbc:mysql://(host=h,password=***",
    "jdbc:oracle:thin:scott/S3cret@//h:1521/x jdbc:oracle:thin:scott/***@//h:1521/x",
    "jdbc:oracle:thin:scott/S3cret@h:1521:x jdbc:oracle:thin:scott/***@h:1521:x",
    "jdbc:oracle:thin:scott/`S3/cr@et`@tns jdbc:oracle:thin:scott/***@tns",
    "jdbc:sqlserver://h;password={S3;cr}}et};x=y jdbc:sqlserver://h;password=***;x=y",
    "jdbc:sqlserver://h:1433;password=S3&cret;x=y jdbc:sqlserver://h:1433;password=***;x=y",
    "jdbc:sqlserver://h;accessToken=S3cret;clientKeyPassword=S3cret jdbc:sqlserver://h;accessToken=***;clientKeyPassword=***",
    "jdbc:h2:mem:x;PASSWORD=S3\\;cret;MODE=DB2 jdbc:h2:mem:x;PASSWORD=***;MODE=DB2",
    "jdbc:derby:dd;dataEncryption=true;encryptionKey=S3cret jdbc:derby:dd;dataEncryption=true;encryptionKey=***",
    "jdbc:hsqldb:file:hs;crypt_key=S3cret;crypt_type=AES jdbc:hsqldb:file:hs;crypt_key=***;crypt_type=AES",
  })
  public void url(String url, String shown) {
    assertEquals(shown, SecretMask.url(url));
    assertEquals(shown, SecretMask.url(shown), "again");
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "jdbc:h2:mem:seesaw;DB_CLOSE_DELAY=-1", "jdbc:h2:tcp://h:9092/~/db;USER=a@b",
    "jdbc:mysql://h:3306/db?user=bob@x&allowPublicKeyRetrieval=true",
    "jdbc:mariadb://h1:3306,h2:3307/db?user=a@b", "jdbc:postgresql://[::1]:5432/db?user=a@b",
    "jdbc:oracle:thin:@//h:1521/x", "jdbc:oracle:thin:@h:1521:x",
    "jdbc:derby:memory:seesaw_demo;create=true", "jdbc:hsqldb:hsql://localhost:9001/xdb", "",
  })
  public void nothingSecret(String url) {
    assertEquals(url, SecretMask.url(url));
  }

  @Test
  public void names() {
    for (String s : new String[] {"password", "trustStorePassword", "PWD", "client_secret",
                                  "accessToken", "credentials", "encryptionKey", "ssl.key"})
      assertTrue(SecretMask.isSecret(s), s);
    for (String s : new String[] {"user", "ssl", "allowPublicKeyRetrieval", "keyStoreType", ""})
      assertFalse(SecretMask.isSecret(s), s);
  }

  @Test
  public void properties() {
    Properties p = new Properties();
    assertEquals("", SecretMask.properties(p));
    p.setProperty("user", "bob");
    p.setProperty("sslPassword", "S3cret");
    assertEquals("sslPassword=***, user=bob", SecretMask.properties(p));
  }

  @Test
  public void message() {
    assertNull(SecretMask.message(null, null, null));
    assertNull(SecretMask.url(null));
    assertEquals("x", SecretMask.message("x", null, null));
    String url = "jdbc:x://bob:S3cret@h:1/db";
    assertEquals("No driver for jdbc:x://bob:***@h:1/db",
                 SecretMask.message("No driver for " + url, url, null));
    assertEquals("Incorrect port value : ***@h",
                 SecretMask.message("Incorrect port value : S3cret@h", url, null));
    // As the driver decodes it, and without the ')' that is masked too
    assertEquals("bad ***", SecretMask.message("bad S3 cret", "jdbc:x://h?password=S3%20cret", null));
    assertEquals("bad ***", SecretMask.message("bad S3cret", "jdbc:x://(password=S3cret)/db", null));
    // Each host's own password
    for (String hosts : new String[] {
        "jdbc:mysql://a:First1@h1:1,b:Second2@h2:2/db",
        "jdbc:mysql://a:First1@h1:1,h3:3,b:Second2@h2/db",
        "jdbc:mysql://(host=h1,password=First1),(host=h2,password=Second2)/db",
        "jdbc:mysql://address=(host=h1)(password=First1),address=(host=h2)(password=Second2)/db"})
      assertEquals("bad ***@h1 or ***@h2",
                   SecretMask.message("bad First1@h1 or Second2@h2", hosts, null), hosts);
    // The first host may be masked along with its password
    assertEquals("bad *** or ***@h2 or ***@h3",
                 SecretMask.message("bad First1@h1 or Second2@h2 or Third3@h3",
                                    "jdbc:mysql://a:First1@h1,b:Second2@h2,c:Third3@h3/db", null));
    Properties p = new Properties();
    p.setProperty("user", "seesaw_demo");
    p.setProperty("password", "demo");
    url = "jdbc:x://h/seesaw_demo";
    assertEquals("no access to seesaw_demo",
                 SecretMask.message("no access to seesaw_demo", url, p), "shown anyway");
    p.setProperty("password", "S3cret");
    assertEquals("*** refused", SecretMask.message("S3cret refused", url, p));
  }

  private static final String URL = "jdbc:x://bob:java@h/db";

  private static String trace(Throwable ex) {
    StringWriter sw = new StringWriter();
    ex.printStackTrace(new PrintWriter(sw, true));
    return sw.toString();
  }

  @Test
  public void exceptionNoSecret() {
    assertNull(SecretMask.exception(null, URL, null));
    Exception ex = new SQLException("refused", new IOException("closed"));
    assertSame(ex, SecretMask.exception(ex, URL, null));
    assertSame(ex, SecretMask.exception(ex, null, null));
  }

  /** The password is "java": the messages are masked, class names and frames aren't. */
  @Test
  public void exceptionMasked() {
    IOException plain = new IOException("closed");
    SQLException cause = new SQLException("bad java@h", plain);
    RuntimeException ex = new RuntimeException("No driver for " + URL, cause);
    IllegalStateException suppressed = new IllegalStateException("java too");
    ex.addSuppressed(suppressed);
    ex.addSuppressed(plain);

    Throwable m = SecretMask.exception(ex, URL, null);
    assertEquals("No driver for jdbc:x://bob:***@h/db", m.getMessage());
    assertEquals("java.lang.RuntimeException: No driver for jdbc:x://bob:***@h/db", m.toString());
    assertArrayEquals(ex.getStackTrace(), m.getStackTrace());
    assertEquals("java.sql.SQLException: bad ***@h", m.getCause().toString());
    assertFalse(m.getCause() instanceof SQLException);
    assertSame(plain, m.getCause().getCause(), "no secret, the original");
    assertEquals("*** too", m.getSuppressed()[0].getMessage());
    assertSame(plain, m.getSuppressed()[1]);
    // The whole trace differs only in the messages
    assertEquals(trace(ex).replace("bob:java@", "bob:***@").replace("bad java@", "bad ***@")
                     .replace("java too", "*** too"), trace(m));
    assertEquals("No driver for " + URL, ex.getMessage(), "the original is as it was");
  }

  /** The secret is only in a cause: what is above it is copied too. */
  @Test
  public void exceptionMaskedCause() {
    Exception ex = new Exception("outer", new SQLException("java"));
    Throwable m = SecretMask.exception(ex, URL, null);
    assertNotSame(ex, m);
    assertEquals("outer", m.getMessage());
    assertEquals("***", m.getCause().getMessage());
  }

  /** Exceptions that cause each other: the copies do too. */
  @Test
  public void exceptionLoop() {
    Exception a = new Exception("java a");
    Exception b = new Exception("b", a);
    a.initCause(b);
    Throwable m = SecretMask.exception(a, URL, null);
    assertEquals("*** a", m.getMessage());
    assertEquals("b", m.getCause().getMessage());
    assertSame(m, m.getCause().getCause());
    assertTrue(trace(m).contains("CIRCULAR REFERENCE"));
  }
}
