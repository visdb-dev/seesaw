/* *****************************************************************************
 * Copyright (C) 2023, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 * ****************************************************************************/
package dev.visdb.seesaw.demo;

import java.io.PrintWriter;
import java.lang.System.Logger;
import java.sql.Array;
import java.sql.Blob;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.ConnectionBuilder;
import java.sql.DatabaseMetaData;
import java.sql.NClob;
import java.sql.PreparedStatement;
import java.sql.SQLClientInfoException;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLWarning;
import java.sql.SQLXML;
import java.sql.Savepoint;
import java.sql.ShardingKey;
import java.sql.ShardingKeyBuilder;
import java.sql.Statement;
import java.sql.Struct;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executor;

import javax.sql.DataSource;

import dev.visdb.seesaw.utils.JStuff;

import static dev.visdb.seesaw.utils.JStuff.sf;
import static dev.visdb.seesaw.utils.SsUtils.objectID;
import static java.lang.System.Logger.Level.*;

/**
 * Provides a data source to use with the demo's naming service.
 */
public class DataSourcePool {
  private DataSourcePool() {}

  /** Data source name for binding lookup.  */
  public static final String DATA_SOURCE_NAME = "PoolDataSource";
  private static final Logger logger = JStuff.getLogger();

  private static DataSource ds;
  /** Closed connections, ready to be handed out again. */
  private static final Deque<Connection> idle = new ArrayDeque<>();
  private static int active;

  /**
   * Create a {@linkplain DataSource} object for a connection pool on the
   * demo's database, whatever the server; see {@link DemoDataSource}.
   * @return datasource
   */
  public static synchronized DataSource getDataSource() {
    if (ds == null)
      ds = new DemoDataSource();
    return new MyDataSource(ds);
  }

  /** @return a pooled connection, or a new one */
  private static synchronized Connection take(String username, String password)
      throws SQLException {
    Connection c = username == null ? idle.poll() : null;
    while (c != null && c.isClosed()) {
      Connection dead = c;
      logger.log(INFO, () -> sf("ConnectionPool: dropped closed idle connection %s",
                                objectID(dead)));
      c = idle.poll();
    }
    if (c == null) {
      c = username == null ? ds.getConnection() : ds.getConnection(username, password);
      Connection created = c;
      logger.log(INFO, () -> sf("ConnectionPool: new connection %s%s", objectID(created),
                                username == null ? "" : " for user " + username));
    }
    active++;
    Connection taken = c;
    int nActive = active, nIdle = idle.size();
    logger.log(INFO, () -> sf("ConnectionPool: connection taken %s (active %d, idle %d)",
                              objectID(taken), nActive, nIdle));
    return c;
  }

  /** Back to the pool; connections opened for another user are closed. */
  private static synchronized void giveBack(Connection c, boolean pooled) throws SQLException {
    active--;
    String id = objectID(c);
    if (pooled && !c.isClosed()) {
      if (!c.getAutoCommit())
        c.rollback();
      idle.push(c);
      int nActive = active, nIdle = idle.size();
      logger.log(INFO, () -> sf("ConnectionPool: connection returned %s (active %d, idle %d)",
                                id, nActive, nIdle));
    } else {
      c.close();
      int nActive = active, nIdle = idle.size();
      logger.log(INFO, () -> sf("ConnectionPool: connection closed %s (active %d, idle %d)",
                                id, nActive, nIdle));
    }
  }

  /**
   * The maximum number of connections in the pool is tracked.
   * @return max connection in pool
   */
  public static int cMax() {
    return cMax;
  }

  /**
   * The number of connection opens for connections from the pool is tracked.
   * @return how many opens
   */
  public static int nOpen() {
    return nOpen;
  }

  /**
   * The number of connection closes for connections from the pool is tracked.
   * @return how many closes
   */
  public static int nClose() {
    return nClose;
  }

  private static int cMax; // max active connections
  private static int nOpen;
  private static int nClose;

  // TODO: don't allow changing url, ...
  /** A DataSource wrapper so usage statistics can be gathered. */
  private static class MyDataSource implements DataSource {
    private final DataSource delegate;

    private MyDataSource(DataSource _delegate) {
      this.delegate = _delegate;
    }

    // Count the opens
    @Override
    public Connection getConnection() throws SQLException {
      nOpen++;
      MyConnection conn = new MyConnection(take(null, null), true);
      checkMax();
      return conn;
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
      nOpen++;
      MyConnection conn = new MyConnection(take(username, password), false);
      checkMax();
      return conn;
    }

    private static void checkMax() {
      int activeConnections;
      synchronized (DataSourcePool.class) {
        activeConnections = active;
      }
      if (activeConnections > cMax) {
        cMax = activeConnections;
        logger.log(INFO, () -> sf("ConnectionPool new max: %s", activeConnections));
      }
    }

    ////////////////////////////////////////////////////////////////////////
    //
    // "MyDataSource implements DataSource" unmodified delegation
    //

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
      return delegate.unwrap(iface);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
      return delegate.isWrapperFor(iface);
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
      return delegate.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
      delegate.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
      delegate.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
      return delegate.getLoginTimeout();
    }

    // JDK-9
    @Override
    public ConnectionBuilder createConnectionBuilder() throws SQLException {
      return delegate.createConnectionBuilder();
    }

    @Override
    public java.util.logging.Logger getParentLogger() throws SQLFeatureNotSupportedException {
      return delegate.getParentLogger();
    }

    // JDK-9
    @Override
    public ShardingKeyBuilder createShardingKeyBuilder() throws SQLException {
      return delegate.createShardingKeyBuilder();
    }
  }

  private static class MyConnection implements Connection {
    private final Connection delegate;
    private final boolean pooled;
    private boolean closed;

    public MyConnection(Connection _delegate, boolean pooled) {
      this.delegate = _delegate;
      this.pooled = pooled;
      logger.log(TRACE, () -> sf("open connection: %s - %s", objectID(delegate), delegate));
    }

    // Count the closes
    @Override
    @SuppressWarnings("ConvertToTryWithResources")
    public void close() throws SQLException {
      if (closed)
        return;
      closed = true;
      nClose++;
      logger.log(TRACE,
                 () -> sf("close connection: %s - %s", objectID(delegate), delegate));
      giveBack(delegate, pooled);
    }

    @Override
    //@SuppressWarnings("unchecked")
    public <T> T unwrap(Class<T> iface) throws SQLException {
      return delegate.unwrap(iface);
      //try {
      //	if (isWrapperFor(iface)) {
      //		return (T) this;
      //	}
      //	throw DbException.getInvalidValueException("iface", iface);
      //} catch (Exception e) {
      //	throw logAndConvert(e);
      //}
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
      return delegate.isWrapperFor(iface);
      // if (iface == null)
      // 	return false;
      // return iface.isAssignableFrom(getClass()) || delegate.isWrapperFor(iface);
    }

    ////////////////////////////////////////////////////////////////////////
    //
    // "MyConnection implements Connection" unmodified delegation
    //

    @Override
    public Statement createStatement() throws SQLException {
      return delegate.createStatement();
    }

    @Override
    public PreparedStatement prepareStatement(String sql) throws SQLException {
      return delegate.prepareStatement(sql);
    }

    @Override
    public CallableStatement prepareCall(String sql) throws SQLException {
      return delegate.prepareCall(sql);
    }

    @Override
    public String nativeSQL(String sql) throws SQLException {
      return delegate.nativeSQL(sql);
    }

    @Override
    public void setAutoCommit(boolean autoCommit) throws SQLException {
      delegate.setAutoCommit(autoCommit);
    }

    @Override
    public boolean getAutoCommit() throws SQLException {
      return delegate.getAutoCommit();
    }

    @Override
    public void commit() throws SQLException {
      delegate.commit();
    }

    @Override
    public void rollback() throws SQLException {
      delegate.rollback();
    }

    @Override
    public boolean isClosed() throws SQLException {
      return closed || delegate.isClosed();
    }

    @Override
    public DatabaseMetaData getMetaData() throws SQLException {
      return delegate.getMetaData();
    }

    @Override
    public void setReadOnly(boolean readOnly) throws SQLException {
      delegate.setReadOnly(readOnly);
    }

    @Override
    public boolean isReadOnly() throws SQLException {
      return delegate.isReadOnly();
    }

    @Override
    public void setCatalog(String catalog) throws SQLException {
      delegate.setCatalog(catalog);
    }

    @Override
    public String getCatalog() throws SQLException {
      return delegate.getCatalog();
    }

    @Override
    public void setTransactionIsolation(int level) throws SQLException {
      delegate.setTransactionIsolation(level);
    }

    @Override
    public int getTransactionIsolation() throws SQLException {
      return delegate.getTransactionIsolation();
    }

    @Override
    public SQLWarning getWarnings() throws SQLException {
      return delegate.getWarnings();
    }

    @Override
    public void clearWarnings() throws SQLException {
      delegate.clearWarnings();
    }

    @Override
    public Statement createStatement(int resultSetType, int resultSetConcurrency)
        throws SQLException {
      return delegate.createStatement(resultSetType, resultSetConcurrency);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int resultSetType,
                                              int resultSetConcurrency) throws SQLException {
      return delegate.prepareStatement(sql, resultSetType, resultSetConcurrency);
    }

    @Override
    public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency)
        throws SQLException {
      return delegate.prepareCall(sql, resultSetType, resultSetConcurrency);
    }

    @Override
    public Map<String, Class<?>> getTypeMap() throws SQLException {
      return delegate.getTypeMap();
    }

    @Override
    public void setTypeMap(Map<String, Class<?>> map) throws SQLException {
      delegate.setTypeMap(map);
    }

    @Override
    public void setHoldability(int holdability) throws SQLException {
      delegate.setHoldability(holdability);
    }

    @Override
    public int getHoldability() throws SQLException {
      return delegate.getHoldability();
    }

    @Override
    public Savepoint setSavepoint() throws SQLException {
      return delegate.setSavepoint();
    }

    @Override
    public Savepoint setSavepoint(String name) throws SQLException {
      return delegate.setSavepoint(name);
    }

    @Override
    public void rollback(Savepoint savepoint) throws SQLException {
      delegate.rollback(savepoint);
    }

    @Override
    public void releaseSavepoint(Savepoint savepoint) throws SQLException {
      delegate.releaseSavepoint(savepoint);
    }

    @Override
    public Statement createStatement(int resultSetType, int resultSetConcurrency,
                                     int resultSetHoldability) throws SQLException {
      return delegate.createStatement(resultSetType, resultSetConcurrency, resultSetHoldability);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int resultSetType,
                                              int resultSetConcurrency, int resultSetHoldability)
        throws SQLException {
      return delegate.prepareStatement(sql, resultSetType, resultSetConcurrency,
                                       resultSetHoldability);
    }

    @Override
    public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency,
                                         int resultSetHoldability) throws SQLException {
      return delegate.prepareCall(sql, resultSetType, resultSetConcurrency, resultSetHoldability);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int autoGeneratedKeys)
        throws SQLException {
      return delegate.prepareStatement(sql, autoGeneratedKeys);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int[] columnIndexes) throws SQLException {
      return delegate.prepareStatement(sql, columnIndexes);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, String[] columnNames)
        throws SQLException {
      return delegate.prepareStatement(sql, columnNames);
    }

    @Override
    public Clob createClob() throws SQLException {
      return delegate.createClob();
    }

    @Override
    public Blob createBlob() throws SQLException {
      return delegate.createBlob();
    }

    @Override
    public NClob createNClob() throws SQLException {
      return delegate.createNClob();
    }

    @Override
    public SQLXML createSQLXML() throws SQLException {
      return delegate.createSQLXML();
    }

    @Override
    public boolean isValid(int timeout) throws SQLException {
      return delegate.isValid(timeout);
    }

    @Override
    public void setClientInfo(String name, String value) throws SQLClientInfoException {
      delegate.setClientInfo(name, value);
    }

    @Override
    public void setClientInfo(Properties properties) throws SQLClientInfoException {
      delegate.setClientInfo(properties);
    }

    @Override
    public String getClientInfo(String name) throws SQLException {
      return delegate.getClientInfo(name);
    }

    @Override
    public Properties getClientInfo() throws SQLException {
      return delegate.getClientInfo();
    }

    @Override
    public Array createArrayOf(String typeName, Object[] elements) throws SQLException {
      return delegate.createArrayOf(typeName, elements);
    }

    @Override
    public Struct createStruct(String typeName, Object[] attributes) throws SQLException {
      return delegate.createStruct(typeName, attributes);
    }

    @Override
    public void setSchema(String schema) throws SQLException {
      delegate.setSchema(schema);
    }

    @Override
    public String getSchema() throws SQLException {
      return delegate.getSchema();
    }

    @Override
    public void abort(Executor executor) throws SQLException {
      delegate.abort(executor);
    }

    @Override
    public void setNetworkTimeout(Executor executor, int milliseconds) throws SQLException {
      delegate.setNetworkTimeout(executor, milliseconds);
    }

    @Override
    public int getNetworkTimeout() throws SQLException {
      return delegate.getNetworkTimeout();
    }

    // JDK-9
    @Override
    public void beginRequest() throws SQLException {
      delegate.beginRequest();
    }

    @Override
    public void endRequest() throws SQLException {
      delegate.endRequest();
    }

    // JDK-9
    @Override
    public boolean setShardingKeyIfValid(ShardingKey shardingKey, ShardingKey superShardingKey,
                                         int timeout) throws SQLException {
      return delegate.setShardingKeyIfValid(shardingKey, superShardingKey, timeout);
    }

    @Override
    public boolean setShardingKeyIfValid(ShardingKey shardingKey, int timeout) throws SQLException {
      return delegate.setShardingKeyIfValid(shardingKey, timeout);
    }

    @Override
    public void setShardingKey(ShardingKey shardingKey, ShardingKey superShardingKey)
        throws SQLException {
      delegate.setShardingKey(shardingKey, superShardingKey);
    }

    @Override
    public void setShardingKey(ShardingKey shardingKey) throws SQLException {
      delegate.setShardingKey(shardingKey);
    }
  }
}
// vi: sw=2 ts=8
