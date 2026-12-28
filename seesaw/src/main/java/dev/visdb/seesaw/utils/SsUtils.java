/* *****************************************************************************
 * Copyright (C) 2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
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
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2024-2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.utils;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;

import javax.sql.RowSet;
import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.JoinRowSet;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

import org.openide.util.lookup.Lookups;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.KeyLookup;
import dev.visdb.seesaw.decorators.Decorator;
import dev.visdb.seesaw.decorators.Decorator.DecoratorStyle;
import dev.visdb.seesaw.decorators.DecoratorFactory;
import dev.visdb.seesaw.navigate.RowSetState;
import dev.visdb.seesaw.navigate.RowsModel;

import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * General.
 */
public class SsUtils {
  private SsUtils() {}
  private static final Logger logger = JStuff.getLogger();

  /**
   * Temporary for hiding SsCommon; used from SsDBComboBox.
   * @param comp component to update
   */
  public static void updateSsComponent_HACK(SsComponent comp) {
    comp.getSsCommon().updateSsComponent();
  }

  /**
   * Register the given panel for use with SeeSaw decorators that is
   * compatible with the current DecoratorStyle. The uiPanel
   * is used to create the gui. The returned parentPanel wraps the uiPanel
   * and is typically added to a frame. For example
   * {@snippet lang="java" class=Decorators region=decorator_panel_1}
   * @param uiPanel
   * @return
   */
  public static JPanel createDecoratorPanel(Component uiPanel) {
    return findDecoratorFactory().createDecoratorPanel(uiPanel);
  }

  /**
   * Find the decorator factory for the current decorator style.
   * @return current decorator factory
   */
  public static DecoratorFactory findDecoratorFactory() {
    DecoratorFactory decoratorFactory = null;
    DecoratorStyle style = Globals.getOption(Decorator.DecoratorStyle.class);
    if (style == null) {
      logger.log(Level.ERROR, "No current style option specified ");
      throw new IllegalStateException("No current style option specified ");
    }
    var decos = Lookups.forPath(DecoratorFactory.DECORATOR_PATH)
        .lookupAll(DecoratorFactory.class);
    for (var deco : decos) {
      if (deco.getDecoratorStyle() == style) {
        decoratorFactory = deco;
        break;
      }
    }
    if (decoratorFactory == null) {
      String msg = sf("Decorator supplier not found for '%s'", style);
      logger.log(Level.ERROR, msg);
      throw new IllegalStateException(msg);
    }
    return decoratorFactory;
  }

  ////////////////////////////////////////////////////////////////////////////
  //
  // Decorator panel.
  //

  /**
   * This HACK is used to adjust the decorator panel label (where messages go)
   * to avoid layout wiggles for some {@literal Look&Feel}.
   * Put one of these in {@link Globals} as needed.
   * If the chosen decorator infrastructure does not need wiggle room, then
   * this has no effect.
   */
  public static class DecoratorPanelAdjustSOUTH {
    /** The adjustment */
    public final Dimension d;

    /** Create an adjustment.
     * @param d the adjustment
     */
    public DecoratorPanelAdjustSOUTH(Dimension d) {
      this.d = d;
    }
  }

  // TODO: Make this public? And/or create stuct for value
  //       then can easily have more than just style associated with the panel.
  /** JPanel's ClientProperty key to tag a decorator panel. */
  static final Object SEE_SAW_PANEL_KEY = new Object() {
    @Override public String toString() { return "SEE_SAW_PANEL"; }
  };

  /**
   * This method creates and puts a ClientProperty into the decorator panel; this ClientProperty
   * allows the decorator panel to be easily found. The decorator panel contains the ui panel.
   * @param parentPanel
   * @param style
   */
  public static void createDecoratorPanelKey(JPanel parentPanel, DecoratorStyle style) {
    parentPanel.putClientProperty(SEE_SAW_PANEL_KEY, style);
  }

  /** Return the component wrapped by the decorator panel.
   * @param decoratorPanel
   * @return the inner/ui panel
   */
  public static JPanel getInnerComponent(Component decoratorPanel) {
    if (decoratorPanel instanceof JPanel jp
        && jp.getClientProperty(SEE_SAW_PANEL_KEY) != null
        && jp.getLayout() instanceof BorderLayout b)
      return (JPanel)b.getLayoutComponent(jp, BorderLayout.CENTER);
    return null;
  }
  
  /**
   * Search above {@code comp} in the component hierarchy
   * and returns the nearest JComponent, must be a JPanel,
   * that has ClientProperty {@code SEE_SAW_PANEL_KEY}.
   * Returns {@code null} if not found.
   *
   * @param comp the component
   *
   * @return the ancestor of the {@code comp}, or {@code null} if not found.
   */
  public static JPanel findDecoratorPanel(Component comp) {
    if (comp == null)
      return null;
    
    Container parent = comp.getParent();
    while(parent != null
        && !(parent instanceof JPanel jp
             && jp.getClientProperty(SEE_SAW_PANEL_KEY) != null)) {
      parent = parent.getParent();
    }
    return (JPanel)parent;
  }

  ////////////////////////////////////////////////////////////////////////////

  /**
   * Use this if you want a 1-1 correspondence between {@code RowSet} and {@code RowsModel};
   * for 1-1 only this method should be used.
   * If an existing RowsModel for the RowSet is
   * not found, a new RowsModel is created.
   * If {@link RowsModel#create(javax.sql.RowSet) }
   * is used multiple RowsModel can be created for the same RowSet;
   * and see {@link RowsModel#getActiveRowModels(javax.sql.RowSet) }
   * <p>
   * Can also use as a transition aid to RowsModel.
   * @param rs
   * @return
   */
  // TODO: could throw exception if more than one model for specified RowSet.
  public static RowsModel findRowsModel(RowSet rs) {
    RowsModel rowsModel = RowsModel.getActiveRowModel(rs);
    if (rowsModel == null)
      rowsModel = RowsModel.create(rs);
    return rowsModel;
  }

  /**
   * Check if the SsComponent's listener is added for debug/logging.
   * @param comp
   * @return true if the listener is added
   */
  public static boolean isSsComponentListenerAddedDebug(SsComponent comp) {
    return comp.getSsCommon().isSsComponentListenerAdded();
  }

  /** Put this in the global lookup to create debug row set listeners */
  @SuppressWarnings("ClassMayBeInterface")
  public static class DebugRowSetListenerFlag {}

  /**
   * Recursively find the {@link SsComponent}s in container and
   * visit them.
   *
   * @param container
   * @param visitor
   */
  public static void visitSsComponents(Container container, Consumer<SsComponent> visitor) {
    // TODO: should more components have cleanField?
    final Component[] comps = container.getComponents();
    for (Component comp : comps) {
      switch (comp) {
        case SsComponent c ->
          visitor.accept(c);
          // Could also have a VisitAsSsComponent interface
          // Would mark SsComponent, param becomes Consumer<VisitAsSsComponent>
          // case VisitAsSsComponent c -> visitor.accept(c)

        case JRootPane c -> visitSsComponents(c, visitor);
        case JPanel c -> visitSsComponents(c, visitor);
        case JLayeredPane c -> visitSsComponents(c, visitor);
        case JTabbedPane c -> visitSsComponents(c, visitor);
        case JScrollPane c -> visitSsComponents(c.getViewport(), visitor);
        default -> {
          // TODO: have a plugin that take "c" and returns true/false
          //       for whether or not it should be visited;
          //       i.e. if it should be treated like a container.
        }
      }
    }
  }

  // public static Container findRoot(Component c) {
  // 	return null;
  // }

  /**
   * Notify the user of something...
   */
  // TODO: add option to flash window/panel...
  public static void beep() {
    Toolkit.getDefaultToolkit().beep();

    // TODO:
    // UIManager.getLookAndFeel().provideErrorFeedback(JFormattedTextField.this);
  }

  /**
   * Get the size of a map taking into account possible weak keys.
   *
   * @param map get size of this map
   * @return map size
   */
  @SuppressWarnings("null")
  public static int size(Map<?, ?> map) {
    if (!(map instanceof ConcurrentMap))
      return map.size();
    // Can't depend on size() method when weakKeys.
    int counter = 0;
    for (Map.Entry<?, ?> _ : map.entrySet()) {
      counter++;
    }
    return counter;
  }

  /**
   * Returns the lookup's current DbSupport.
   * Very fast; it listens.
   * @return DbSupport
   * @throws IllegalStateException if none is set; this is also logged, and
   *         shown in a dialog, see {@link LookupDefaults#PROP_NO_INIT_DIALOG}
   */
  public static DbSupport dbSupport() {
    DbSupport result = dbSupportOrNull();
    if (result == null)
      throw new IllegalStateException(LookupDefaults.reportNoDbSupport());
    return result;
  }

  /**
   * Returns the lookup's current DbSupport, or null if none is set; for
   * use where the library can do without.
   * @return DbSupport or null
   */
  public static DbSupport dbSupportOrNull() {
    if (dbSupport == null && !dbSupportMonitored) {
      dbSupportMonitored = true;
      Globals.notifyOptionChange(DbSupport.class, (optionValue -> {
        if (optionValue != null) // typically two events, one for remove, one for add.
          dbSupport = optionValue;
      }));
    }
    return dbSupport;
  }
  private static boolean dbSupportMonitored;
  private static DbSupport dbSupport;

  /**
   * Setup a {@linkplain CachedRowSet}'s key columns from the primary key of
   * the database table, see {@link RowSetState#getPrimaryKeyColumns(RowSet)}.
   * Do nothing if the key columns are already set. If there's no key, or
   * it isn't all in the query, set an empty list.
   * @param comp component
   * @throws IllegalArgumentException if the component's RowSet is null, is
   *         not a CachedRowSet, or is a JoinRowSet, which doesn't have
   *         one table
   * @throws IllegalStateException if the database refuses the key lookup
   */
  // TODO: Could have an array of primary keys, one entry per column.
  //		 Could this be needed for joins?
  public static void setupDefaultPrimaryKeys(SsComponent comp) {
    RowSet rs = comp.getRowSet();
    if (!(rs instanceof CachedRowSet crs) || rs instanceof JoinRowSet) {
      String msg = KeyLookup.message(
          sf("setupDefaultPrimaryKeys is only for a CachedRowSet that is not a JoinRowSet;"
             + " this RowSet is %s.", rs == null ? "null" : rs.getClass().getName()),
          rs == null ? null : rs.getCommand());
      logger.log(Level.ERROR, msg);
      throw new IllegalArgumentException(msg);
    }
    try {
      if (crs.getKeyColumns() == null)
        crs.setKeyColumns(RowSetState.getPrimaryKeyColumns(crs));
    } catch (SQLException ex) {
      throw new IllegalStateException(
          KeyLookup.message("Can't set the key columns.", crs.getCommand()), ex);
    }
  }

  public record KeyInfo(int keySeq, String columnName) {}

  /**
   * The table's primary key, from the database's metadata.
   * @param dbMetaData
   * @param catalog
   * @param schema
   * @param tableName
   * @return
   * @throws SQLException
   */
  public static List<KeyInfo> getPrimaryKeyInfoForTable(DatabaseMetaData dbMetaData, String catalog,
                                                        String schema, String tableName)
      throws SQLException {
    try (ResultSet pKeys = dbMetaData.getPrimaryKeys(catalog, schema, tableName);) {
      List<KeyInfo> keyInfo = new ArrayList<>(3);
      while (pKeys.next()) {
        keyInfo.add(new KeyInfo(pKeys.getInt("KEY_SEQ"), pKeys.getString("COLUMN_NAME")));
      }
      return keyInfo;
    }
  }

  // https://stackoverflow.com/questions/21328371/get-primary-key-column-from-resultset-java

  //public static Set<Integer> getPrimaryKeyColumnsForTable(RowSet rs, int columnIndex)
  //		throws SQLException
  //{
  //	String tableName = rs.getMetaData().getTableName(2);
  //	DataSource ds = null;
  //	try {
  //		ds = InitialContext.doLookup(rs.getDataSourceName());
  //	} catch (NamingException ex) {
  //		ex.printStackTrace();
  //	}
  //	if(ds == null)
  //		return Collections.emptySet();
  //	try (Connection conn = ds.getConnection()) {
  //		return SsUtils.getPrimaryKeyColumnsForTable(conn, tableName);
  //	}
  //}

  ////////////////////////////////////////////////////////////////////////////
  //
  // Common Messages
  //

  /**
   * Error msg.
   * @param oldType
   * @param newType
   * @return
   */
  public static String JDBCTypeMismatch(JDBCType oldType, JDBCType newType) {
    return sf("JDBCType mismatch: old %s, new %s", oldType, newType);
  }

  /**
   * Error msg.
   * @param oldVal
   * @param newVal
   * @return
   */
  public static String NullabilityMismatch(boolean oldVal, boolean newVal) {
    return sf("Nullability mismatch: old %s, new %s", oldVal, newVal);
  }

  /**
   * An unexpected/impossible SQL exception.
   * Send mail; Dialog: contact admin; ...?
   * @param ex
   * @param logger
   */
  public static void randomSQLException(Exception ex, Logger logger) {
    logger.log(Level.ERROR, ex.getMessage(), ex);
    beep();
  }

  /**
   * Report problem accessing image file to user.
   * @param logger
   * @param comp
   * @param title dialog title
   * @param path file path
   * @param ex error
   */
  // TODO: Only used from Image.java. Does this belong in Image.java?
  public static void reportError(Logger logger, SsComponent comp, String title, Path path,
                                 Exception ex) {
    String pathName = path != null ? path.toAbsolutePath().toString() : "";
    logger.log(Level.ERROR,
               () -> sf("%s: IO Exception %s: file %s: %s", comp.getColumnForLog(),
                        ex.getClass().getSimpleName(), pathName, ex.getMessage()));

    // TODO: Alter message according to parameters.
    //		 For example, if path is null, leave out "file: 'xxx'"

    String msg = sf("<html>"
                        + "<center>%s</center>"
                        + "<br/>Details:<br/>"
                        + "<center>DB column: %s</center>"
                        + "<center>File: '%s'</center>"
                        + "<center>Exception: %s</center>",
                    ex.getLocalizedMessage(), comp.getColumnForLog(), pathName,
                    ex.getClass().getSimpleName());
    JOptionPane.showMessageDialog((Component) comp, msg, title, JOptionPane.ERROR_MESSAGE);
  }

  ////////////////////////////////////////////////////////////////////////////
  //
  // HTML
  //

  /**
   * Allow the component to render text that starts with {@code <html>}
   * as HTML, or make it show such text literally.
   * See {@link dev.visdb.seesaw.html.SsHtml.Display#renderHtml()}.
   * <p>
   * This sets Swing's {@code "html.disable"} client property. It works for
   * components whose look and feel honours that property: {@code JLabel}
   * and its subclasses, which include the default table, list and combo
   * renderers, {@code AbstractButton} and {@code JToolTip}.
   * <p>
   * Call this before {@code setText}; Swing reads the property only when
   * the text changes. A renderer is used for many cells,
   * so call this for every cell, not only to disable.
   *
   * @param comp the component
   * @param enabled false to show HTML text literally
   */
  public static void setHtmlEnabled(JComponent comp, boolean enabled) {
    comp.putClientProperty("html.disable", enabled ? null : Boolean.TRUE);
  }

  ////////////////////////////////////////////////////////////////////////////
  //
  // Debug Support
  //

  /**
   * This is for toString() of an SsComponent, rather than the JComponents string.
   * @param comp string for this
   * @return string from component
   */
  public static String ssComponentToString(SsComponent comp) {
    return sf("%s, column=%s", objectID(comp.getRowSet()), comp.getColumnName());
  }

  /**
   * Return a unique name for an Object, for example "String@89AB".
   * Name is SimpleClassName followed by identityHashCode in hex.
   * A {@link RowSet} adds its {@linkplain #tableName(RowSet) table name},
   * for example "JdbcRowSetImpl[SUPPLIERS]@89AB"; a {@link Connection}
   * adds its {@linkplain #databaseName(Connection) database name},
   * for example "JdbcConnection[SEESAW_DEMO]@89AB".
   * Used primarily for debug messages.
   * @param o The Object
   * @return unique name for the object or "null"
   */
  // TODO: put this in utils/SsUtil
  public static String objectID(Object o) {
    if (o == null) {
      return "null";
    }
    String s = switch (o) {
      case RowSet rs ->
        sf("%s[%s]@%X", o.getClass().getSimpleName(), tableName(rs), System.identityHashCode(o));
      case Connection conn ->
        sf("%s[%s]@%X", o.getClass().getSimpleName(), databaseName(conn),
           System.identityHashCode(o));
      default -> sf("%s@%X", o.getClass().getSimpleName(), System.identityHashCode(o));
    };
    return s;
  }

  /**
   * Return the first table name that was given for the RowSet, see
   * {@link RowSetState#getTableNames(RowSet)}; if none, the name of the table
   * where column 1 came from.
   * @param rs
   * @return
   */
  public static String tableName(RowSet rs) {
    List<String> names = RowSetState.getTableNames(rs);
    if (!names.isEmpty())
      return names.get(0);
    try {
      return rs.getMetaData().getTableName(1);
    } catch (SQLException ex) {
    }
    return null;
  }

  /**
   * Return the name of the database the connection is using, for messages.
   * This is {@link Connection#getCatalog()}, except where that says nothing:
   * when it is null or empty (Derby) or {@code PUBLIC} (HSQLDB's fixed
   * catalog name), the name is the last part of the connection's URL,
   * for example "seesaw_demo" from {@code jdbc:derby:memory:seesaw_demo;create=true}.
   * @param conn the connection
   * @return the database name, or null if it can't be read
   */
  public static String databaseName(Connection conn) {
    String name = null;
    try {
      name = conn.getCatalog();
    } catch (SQLException ex) {
    }
    if (name != null && !name.isBlank() && !"PUBLIC".equals(name))
      return name;
    try {
      String url = urlDatabaseName(conn.getMetaData().getURL());
      if (url != null)
        return url;
    } catch (SQLException ex) {
    }
    return name;
  }

  /**
   * The database part of a JDBC URL: the text after the last '/' or ':',
   * with any ';' or '?' parameters removed. Never a password: if the URL is
   * {@code //user:password@host}, without a database, it's what follows the '@'.
   * @param url JDBC URL
   * @return database name, or null if there isn't one
   */
  static String urlDatabaseName(String url) {
    if (url == null)
      return null;
    url = SecretMask.url(url);
    int end = url.length();
    for (char c : new char[] {';', '?'}) {
      int i = url.indexOf(c);
      if (i >= 0 && i < end)
        end = i;
    }
    String s = url.substring(0, end);
    int start = Math.max(s.lastIndexOf('/'), s.lastIndexOf(':')) + 1;
    s = s.substring(start);
    s = s.substring(s.lastIndexOf('@') + 1);
    return s.isBlank() ? null : s;
  }

  private static boolean isJunit;
  private static boolean didJunitCheck;
  /**
   * @return true if junit is running.
   */
  public static boolean isJunit() {
    if (!didJunitCheck) {
      isJunit = "true".equals(System.getProperty("seesaw.running.junit"));
      didJunitCheck = true;
    }
    return isJunit;
  }

  /** Set when junit tests set up a logger. */
  public static String JUNIT_TEST_LOGGING = "JUNIT_TEST_LOGGING";

  /**
   * true if in JUnit and NOT using JUnit logging
   * @return
   */
  public static boolean isJunitPrint() {
    if (!isJunit())
      return false;
    return !"true".equals(System.getProperty(JUNIT_TEST_LOGGING));
  }
}
// vi: sw=2 ts=8
