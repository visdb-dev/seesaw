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

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;

import javax.sql.DataSource;

/**
 * A DataSource for the demo's database through {@link DriverManager}, with
 * the URL and driver properties of the main connection; it works with any
 * JDBC driver.
 */
final class DemoDataSource implements DataSource {
  private static volatile DemoConnect connect;

  private int loginTimeout;

  /**
   * Set when the demo connects; see {@link DemoDatabase#run()}.
   * @param connect the main connection's settings
   */
  static void setConnect(DemoConnect connect) {
    DemoDataSource.connect = connect;
  }

  /** @return the settings of the main connection */
  private static DemoConnect connect() throws SQLException {
    DemoConnect c = connect;
    if (c == null)
      throw new SQLException("The demo has not connected to its database yet");
    return c;
  }

  @Override
  public Connection getConnection() throws SQLException {
    DemoConnect c = connect();
    return DriverManager.getConnection(c.url(), c.properties());
  }

  @Override
  public Connection getConnection(String username, String password) throws SQLException {
    DemoConnect c = connect();
    Properties p = c.properties();
    p.setProperty("user", username);
    p.setProperty("password", password);
    return DriverManager.getConnection(c.url(), p);
  }

  @Override
  public PrintWriter getLogWriter() {
    return DriverManager.getLogWriter();
  }

  @Override
  public void setLogWriter(PrintWriter out) {
    DriverManager.setLogWriter(out);
  }

  @Override
  public void setLoginTimeout(int seconds) {
    loginTimeout = seconds;
  }

  @Override
  public int getLoginTimeout() {
    return loginTimeout;
  }

  @Override
  public Logger getParentLogger() throws SQLFeatureNotSupportedException {
    throw new SQLFeatureNotSupportedException();
  }

  @Override
  public <T> T unwrap(Class<T> iface) throws SQLException {
    if (iface.isInstance(this))
      return iface.cast(this);
    throw new SQLException("Not a wrapper for " + iface);
  }

  @Override
  public boolean isWrapperFor(Class<?> iface) {
    return iface.isInstance(this);
  }
}
// vi: sw=2 ts=8
