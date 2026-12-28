/* *****************************************************************************
 * Copyright (C) 2024, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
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
package dev.visdb.seesaw.navigate;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.ref.WeakReference;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import javax.sql.RowSet;
import javax.sql.RowSetEvent;
import javax.sql.RowSetListener;
import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.spi.SyncProviderException;

import org.openide.util.WeakListeners;

import com.google.common.collect.MapMaker;

import dev.visdb.seesaw.datasources.DbSupport;
import dev.visdb.seesaw.datasources.KeyLookup;
import dev.visdb.seesaw.datasources.RSC;
import dev.visdb.seesaw.datasources.SqlException;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsUtils;
import dev.visdb.seesaw.utils.SsUtils.DebugRowSetListenerFlag;

import static dev.visdb.seesaw.navigate.RowsEvent.RowSetEventType.*;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static dev.visdb.seesaw.utils.SsUtils.objectID;

/**
 * Track some global state for a row set.
 * Access to some of this state is delegate to other classes in this package.
 */
public class RowSetState {
  private static final Logger logger = JStuff.getLogger();

  private boolean inserting;
  private boolean acceptingCachedRowSetChanges;
  private boolean preInsertOps;
  //private NavigateState navigateState;
  private final WeakReference<RowSet> rsRef;

  private RowSetState(RowSet rs) {
    rsRef = new WeakReference<>(rs);
    debugRowSetListener = DebugRowSetListener.create(rs); // May be null.
  }

  /** The table names the application gave, or NO_KEY_LOOKUP; empty if none. */
  private List<String> tableNames = List.of();
  /** The key columns; null if not looked up since the command changed. */
  private KeyLookup keys;
  /** The RowSet's command when the keys were looked up. */
  private String keysCommand;

  /**
   * Give the RowSet its table names, and look up its primary key.
   * Nothing is changed if there's an exception.
   * @param rs the RowSet, executed; if it isn't, the key is looked up when
   *        it's first needed
   * @param tableNames the tables' names or {@link RowsModel#NO_KEY_LOOKUP};
   *        empty to use the names that the RowSet already has, if any
   * @throws IllegalArgumentException if a name is missing or wrong
   * @throws IllegalStateException if the database refuses the lookup
   */
  static void setupKeys(RowSet rs, List<String> tableNames) {
    RowSetState state = getRowSetState(rs);
    if (!tableNames.isEmpty() && !tableNames.equals(state.tableNames)) {
      if (!state.tableNames.isEmpty()) {
        throw logged(new IllegalArgumentException(KeyLookup.message(
            sf("The RowSet already has the table names %s, so it can't get %s."
               + " Give the same names, or none.", state.tableNames, tableNames),
            rs.getCommand())));
      }
      state.setKeys(rs, state.findKeys(rs, tableNames));
      state.tableNames = List.copyOf(tableNames);
    } else if (state.keys == null) {
      state.setKeys(rs, state.findKeys(rs, state.tableNames));
    }
  }

  private void setKeys(RowSet rs, KeyLookup newKeys) {
    keys = newKeys;
    keysCommand = rs.getCommand();
  }

  /**
   * @return the key columns; null if the RowSet has no metadata
   */
  private KeyLookup findKeys(RowSet rs, List<String> names) {
    if (names.contains(RowsModel.NO_KEY_LOOKUP))
      return KeyLookup.none();
    DbSupport dbSupport = SsUtils.dbSupport();
    try {
      ResultSetMetaData md = metaData(rs);
      if (md == null && (!names.isEmpty() || dbSupport.reportsTableNames()))
        return null;
      KeyLookup found = KeyLookup.find(dbSupport, md, names, rs.getCommand());
      for (String warning : found.warnings())
        logger.log(Level.WARNING, warning);
      logger.log(Level.INFO,
                 () -> sf("Primary key for %s: %s", objectID(rs), found.description()));
      return found;
    } catch (IllegalArgumentException ex) {
      throw logged(ex);
    } catch (SQLException ex) {
      throw logged(new IllegalStateException(KeyLookup.message(
          sf("The primary key lookup failed: %s.", ex.getMessage()), rs.getCommand()), ex));
    }
  }

  /** @return null if the RowSet is not executed */
  private static ResultSetMetaData metaData(RowSet rs) {
    try {
      ResultSetMetaData md = rs.getMetaData();
      return md != null && md.getColumnCount() > 0 ? md : null;
    } catch (SQLException ex) {
      return null;
    }
  }

  private static <T extends RuntimeException> T logged(T ex) {
    logger.log(Level.ERROR, ex.getMessage(), ex);
    return ex;
  }

  /** The key columns; look them up if needed. */
  private KeyLookup getKeys() {
    RowSet rs = rsRef.get();
    if (rs == null)
      throw new IllegalStateException("must be a rowset");
    if (keys == null)
      setKeys(rs, findKeys(rs, tableNames));
    if (keys == null)
      throw new IllegalStateException(sf("%s: no metadata, not executed", objectID(rs)));
    return keys;
  }

  /**
   * The RowSet may have a new query; if so, forget the key columns.
   * They're looked up again when needed.
   * @param rs
   */
  static void rowSetChanged(RowSet rs) {
    RowSetState state = getExistingRowSetState(rs);
    // No command, for example a populated CachedRowSet: can't tell.
    if (state != null
        && (rs.getCommand() == null || !rs.getCommand().equals(state.keysCommand)))
      state.keys = null;
  }

  /**
   * The table names that were given for this RowSet, see
   * {@link RowsModel#create(RowSet, dev.visdb.seesaw.datasources.DbOps, String...)}.
   * @param rs
   * @return the names as given, in the same order; empty if none, or
   *         {@link RowsModel#NO_KEY_LOOKUP}
   */
  public static List<String> getTableNames(RowSet rs) {
    RowSetState state = rs == null ? null : getExistingRowSetState(rs);
    return state == null || state.tableNames.contains(RowsModel.NO_KEY_LOOKUP)
           ? List.of() : state.tableNames;
  }

  /**
   * The primary key of the RowSet's table: the first one that was given, or
   * else the first in the query.
   * @param rs
   * @return the key's columns, starting at 1, in the key's order; empty if
   *         there's no key, or the query doesn't have all of it
   */
  public static int[] getPrimaryKeyColumns(RowSet rs) {
    return getRowSetState(rs).getKeys().tableKey();
  }

  /**
   * Find out if this RowSet is on the insert row.
   * @return true if on the insert row
   */
  private boolean isInserting() {
    return inserting;
  }

  /**
   * Find out if this RowSet is
   * a {@linkplain CachedRowSet} doing {@linkplain CachedRowSet#acceptChanges}.
   * @return true if executing acceptingChanges
   */
  private boolean isAcceptingCachedRowSetChanges() {
    return acceptingCachedRowSetChanges;
  }

  /**
   * Is the current row of the RowSet dirty?
   * @return is dirty
   */
  private boolean isDirty() {
    return getNavigateState() != null && getNavigateState().undoRow.isDirty();
  }

  NavigateState getNavigateState() {
    return NavigateState.get(rsRef.get());
  }

  // TODO: make more stuff instance accessible.

  @SuppressWarnings("unused")
  private final RowSetListener debugRowSetListener; // Strong reference needed.
  private static class DebugRowSetListener implements RowSetListener {
    static RowSetListener create(RowSet rs) {
      if (Globals.getOption(DebugRowSetListenerFlag.class) == null)
        return null;
      DebugRowSetListener l = new DebugRowSetListener();
      rs.addRowSetListener(WeakListeners.create(RowSetListener.class, l, rs));
      return l;
    }

    @Override
    @SuppressWarnings("UseOfSystemOutOrSystemErr")
    public void rowSetChanged(RowSetEvent event) {
      String s = sf("DEBUG: %s: %s", ROW_SET_CHANGED, objectID(event.getSource()));
      System.err.println(s);
    }

    @Override
    @SuppressWarnings("UseOfSystemOutOrSystemErr")
    public void rowChanged(RowSetEvent event) {
      String s = sf("DEBUG: %s: %s", ROW_CHANGED, objectID(event.getSource()));
      System.err.println(s);
    }

    @Override
    @SuppressWarnings("UseOfSystemOutOrSystemErr")
    public void cursorMoved(RowSetEvent event) {
      String s = sf("DEBUG: %s: %s", CURSOR_MOVED, objectID(event.getSource()));
      System.err.println(s);
    }
  }

  ///////////////////////////////////////////////////////////////////////////
  // Instance above, static below

  // /**
  //  * Find the data navigator for the specified RowSet.
  //  * <p>
  //  * Originally added to support SSComponentInterface.getSSDataNavigator(),
  //  * see discussion #93,
  //  * but may come in handy when implementing ActionMap interface.
  //  * @param rs get information for this RowSet
  //  * @return the associated data navigator
  //  */
  // static NavigateState getNavigateState(RowSet rs) {
  // 	return rs == null ? null : getRowSetState(rs).getNavigateState();
  // }

  private static final Map<RowSet, RowSetState> rowSetState = new MapMaker().weakKeys().makeMap();
  //= new MapMaker().weakKeys().weakValues().makeMap();

  /**
   * @return
   */
  public static int count() {
    // Can't depend on size() method when weakKeys.
    return SsUtils.size(rowSetState);
  }

  /**
   * Only use the returned RowSetState's methods while RowSet has a reference.
   * @param rs
   * @return RowSetState kept alive by RowSet reference
   */
  public static RowSetState getRowSetState(RowSet rs) {
    return rowSetState.computeIfAbsent(rs, k -> new RowSetState(rs));
  }

  /**
   * Only use the returned RowSetState's methods while RowSet has a reference.
   * @param rs
   * @return RowSetState kept alive by RowSet reference
   */
  public static RowSetState getExistingRowSetState(RowSet rs) {
    return rowSetState.get(rs);
  }

  // /**
  //  * True if this is a known rowset.
  //  * @param rs
  //  * @return
  //  */
  // public static boolean hasRowSetState(RowSet rs) {
  // 	return rowSetState.containsKey(rs);
  // }

  static void setInserting(RowSet rs, boolean flag) {
    if (rs != null) {
      getRowSetState(rs).inserting = flag;
    }
  }

  // // NOTE: only invoked from one method which is syncronized.
  // static void setNavigateState(RowSet rs, NavigateState navState) {
  // 	if (rs != null) {
  // 		getRowSetState(rs).navigateState = navState;
  // 	}
  // }

  /**
   * Determine if the column in our rowset is a primary key column of the
   * table it comes from; for Oracle see
   * {@link dev.visdb.seesaw.datasources.products.OracleDbSupport
   * OracleDbSupport}.
   * @param comp
   * @return true if primary key else false
   * @throws IllegalArgumentException if a table name is missing or wrong
   * @throws IllegalStateException if the database refuses the lookup
   */
  public static boolean isKey(RSC comp) {
    return getRowSetState(comp.getRowSet()).getKeys().isKey(comp.getColumnIndex());
  }

  /**
   * Is the current row of the RowSet dirty?
   * @param rs
   * @return is dirty
   */
  public static boolean isDirty(RowSet rs) {
    //return navigateState != null && navigateState.undoRow.isDirty();
    return rs == null ? false : getRowSetState(rs).isDirty();
  }

  /**
   * Find out if the specified RowSet is on the insert row.
   * @param rs get state for this RowSet
   * @return true if on the insert row
   */
  public static boolean isInserting(RowSet rs) {
    return rs == null ? false : getRowSetState(rs).isInserting();
  }

  static void setPreInsertOps(RowSet rs, boolean flag) {
    if (rs != null) {
      getRowSetState(rs).preInsertOps = flag;
    }
  }

  static boolean isPreInsertOps(RowSet rs) {
    return rs == null ? false : getRowSetState(rs).preInsertOps;
  }

  /**
   * Set or clear the state indicating that the CachedRowSet is accepting changes.
   * @param crs modify state for this.
   * @param flag state set to this.
   */
  private static void setAcceptingCachedRowSetChanges(CachedRowSet crs, boolean flag) {
    if (crs != null) {
      getRowSetState(crs).acceptingCachedRowSetChanges = flag;
    }
  }

  /**
   * Find out if the specified RowSet is
   * a {@linkplain CachedRowSet} doing {@linkplain CachedRowSet#acceptChanges}.
   * @param rs check this rowset
   * @return true if executing acceptingChanges
   */
  public static boolean isAcceptingCachedRowSetChanges(RowSet rs) {
    return rs == null ? false : getRowSetState(rs).isAcceptingCachedRowSetChanges();
  }

  /**
   * A {@linkplain CachedRowSet} requires an extra step to effect changes
   * in its underlying data source;
   * this method does {@link CachedRowSet#acceptChanges() } on the
   * specified {@linkplain CachedRowSet}.
   * Set the state for the CachedRowSet so that it's listeners can ignore
   * the extra events while the changes are accepted.
   * @param crs accept change on this.
   * @throws SQLException
   */
  public static void acceptCachedRowSetChanges(CachedRowSet crs) throws SQLException {
    try {
      setAcceptingCachedRowSetChanges(crs, true);
      crs.acceptChanges();
    } finally {
      setAcceptingCachedRowSetChanges(crs, false);
    }
  }

  /**
   * A {@linkplain CachedRowSet} requires an extra step to effect changes
   * in its underlying data source;
   * this method does {@link CachedRowSet#acceptChanges() } on the
   * specified {@linkplain CachedRowSet}.
   * Set the state for the CachedRowSet so that it's listeners can ignore
   * the extra events while the changes are accepted.
   * The runnable {@code runAfterChanges}, if not null, is executed after
   * acceptChanges on the CachedRowSet is successful.
   * @param crs accept change on this.
   * @param runAfterCachedRowSetChanges execute if not null
   * @throws SQLException
   */
  //
  // TODO: Flag to always runAfterChanges - if not then skip if SQL error,
  //		 Maybe instead of runnable,
  //		 something that contains the flag,
  //		 something that can throw SQLException,
  //		 something that gets sqlEx,
  //
  @SuppressWarnings("unused")
  private static void NOT_USED_acceptCachedRowSetChanges(CachedRowSet crs,
                                                         Runnable runAfterCachedRowSetChanges)
      throws SQLException {
    SyncProviderException syncEx = null;
    Exception afterEx = null;
    try {
      setAcceptingCachedRowSetChanges(crs, true);
      crs.acceptChanges();
      //if (runAfterChanges != null) {
      //	runAfterChanges.run();		// assume if acceptChanges throws, don't need "code"
      //}
    } catch (SyncProviderException ex) {
      syncEx = ex;
    } finally {
      if (runAfterCachedRowSetChanges != null) {
        try {
          runAfterCachedRowSetChanges.run();
        } catch (Exception ex) {
          afterEx = ex;
        }
      }
      setAcceptingCachedRowSetChanges(crs, false);
    }
    if (syncEx != null) {
      if (afterEx == null)
        throw syncEx;
      else
        throw new NOT_USED_SqlSyncProviderException("Exception after Sync", syncEx, afterEx);
    }

    if (syncEx != null || afterEx != null)
      throw new NOT_USED_SqlSyncProviderException("handling aceptChanges", syncEx, afterEx);
  }

  /**
   *
   * A wrapper exception for exceptions that occur while the SS library is
   * accepting changes to a {@link javax.sql.rowset.CachedRowSet},
   * see {@link dev.visdb.seesaw.navigate.RowSetState#acceptingCachedRowSetChanges}.
   * This may contain two exceptions; one from {@code crs.acceptChanges()}, the
   * other from {@code runAfterCachedRowSetChanges}
   */
  // TODO: handle flags argument to acceptCachedRowSetChanges.
  @SuppressWarnings("serial")
  private static class NOT_USED_SqlSyncProviderException extends SqlException {
    private final Throwable causeAfter;

    /**
     *
     * @param reason
     * @param cause
     * @param causeAfter
     */
    public NOT_USED_SqlSyncProviderException(String reason, SyncProviderException cause,
                                               Throwable causeAfter) {
      super(reason, cause);
      this.causeAfter = causeAfter;
    }

    /**
     * May be null.
     * @return
     */
    @Override
    public SyncProviderException getCause() {
      return (SyncProviderException) super.getCause();
    }

    /**
     * Throwable that occurred while executing after {@code crs.acceptChanges}.
     * @return may be null
     */
    public Throwable getCauseAfter() {
      return causeAfter;
    }
  }
}
// vi: sw=2 ts=8
