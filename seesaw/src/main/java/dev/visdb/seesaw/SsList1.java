/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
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
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2024-2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw;


import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.sql.JDBCType;
import java.sql.SQLDataException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EventListener;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import javax.swing.JList;
import javax.swing.ListModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

import com.google.common.reflect.TypeToken;

import dev.visdb.seesaw.datasources.ConvertType;
import dev.visdb.seesaw.datasources.SqlRuntimeException;
import dev.visdb.seesaw.models.AbstractComboBoxListSwingModel;
import dev.visdb.seesaw.models.DbArray;
import dev.visdb.seesaw.models.DbCollection;
import dev.visdb.seesaw.models.DbStringCollection;
import dev.visdb.seesaw.models.Item1;
import dev.visdb.seesaw.models.KeyDisplayValueSwingModel;
import dev.visdb.seesaw.models.ListItem;
import dev.visdb.seesaw.navigate.UndoRedo;
import dev.visdb.seesaw.navigate.UndoRedo.Change;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsUtils;

import static dev.visdb.seesaw.models.DbCollection.convertArrayToObjectList;
import static dev.visdb.seesaw.models.KeyDisplayValueSwingModel.asKeyDisplayValueSwingModel;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * Provides a way to display a list of elements and map them to corresponding
 * database keys. These keys are typically provided by {@code setDisplayValues} method;
 * if param keys are null they default to zero to N-1.
 * The keys for the selected {@code JList} values are typically in a DB as
 * controlled by a {@link dev.visdb.seesaw.models.DbCollection};
 * if not specified {@link dev.visdb.seesaw.models.DbArray} is
 * used by default and this model saves the selected keys in a column of
 * type {@code JDBCType.ARRAY}.
 *
 * K and D must be known at run time: create the list with {@code { }},
 * as in the example, or with a subclass that gives both type arguments.
 * Otherwise the constructor throws {@code IllegalArgumentException}.
 *
 * {@snippet class=ListSnippets region=init1}
 * From the example above, if three values VLarge, medium, small are selected the
 * array element in the database will store {100.0,5.0,1.0}
 *
 * @see KeyDisplayValueSwingModel
 *
 * @param <K>
 * @param <D>
 */
// TODO: Fix inconsistent remodel and getChosenItem?
//       See ComboBox2 for hints. But there's only
//       a basic model (no locking). Either make
//       "correct" or make it simplest, like a single
//       remodel that's never closed.
@SuppressWarnings("serial")
public class SsList1<K, D> extends JList<ListItem> implements SsComponent {
  /**
   * Listener(s) for the component's value used to propagate changes back to bound
   * text field.
   */
  @SuppressWarnings("serial")
  protected class ListListener implements ListSelectionListener {
    /** {@inheritDoc} */
    @Override
    public void valueChanged(ListSelectionEvent e) {
      // While adjusting don't need to update the database.
      if (e.getValueIsAdjusting())
        return;

      try {
        dbChange(() -> updateRowSet());
      } catch (SQLException ex) {
        logger.log(Level.ERROR, ex.getMessage(), ex);
      }
    }
  }

  // Updated based on ComboBox2
  private static class Model<K, D> extends KeyDisplayValueSwingModel<K, D, Object> {
    static <K, D> Model<K, D> install(JList<ListItem> jl) {
      Model<K, D> model = new Model<>();
      AbstractComboBoxListSwingModel.install(jl, model);
      return model;
    }

    private Model() {
      super(HasD2.FALSE);
    }
  }

  private Model<K, D> swingModel;

  /** Logger for component */
  private static final Logger logger = JStuff.getLogger();

  /**
   * This model read/write the database
   */
  private DbCollection dbCollection;
  /**
   * Flag indicating the collection is manually set in the constructor.
   */
  private boolean collectionSet = true;

  /**
   * Creates a List1 with default
   * {@link DbArray} or {@link DbStringCollection}
   * depending on RowSet's columnType. For string column type
   * collection, "comma(,)" is used as the elment separator.
   *
   * @param jdbcType type of key of database elements
   */
  public SsList1(JDBCType jdbcType) {
    // TODO: select proper model through the **DbPlugin**.
    this(new DbArray(jdbcType));
    collectionSet = false; // using a default collection
  }

  /**
   * @param dbCollection model to read/write the database
   */
  @SuppressWarnings("LeakingThisInConstructor")
  public SsList1(DbCollection dbCollection) {
    this.dbCollection = dbCollection;
    // Throw now if K or D isn't known; see the class javadoc.
    getKeyType();
    getDisplayValueType();
    checkKeyType(dbCollection.getJDBCType());

    finishSsCommon();

    // Last line of constructor, safe to access this.
    Model<K, D> model = Model.install(this);
    // The renderer shows database text according to this component's SsHtml.
    model.setSsHtmlPresenter(getSsHtmlPresenter());
  }

  /**
   * Check metadata to pick an {@link DbCollection}.
   */
  @Override
  public void metadataChange() {
    if (!collectionSet) {
      try {
        // Note: the JDBCType was specified when constructing "this"
        dbCollection = DbCollection.getSuitableDbCollection(this, dbCollection.getJDBCType());
        checkKeyType(dbCollection.getJDBCType());
        checkKeysFit(swingModel == null ? null : swingModel.getKeys());
      } catch (IllegalArgumentException ex) {
        logger.log(Level.ERROR, ex.getMessage(), ex);
        throw ex;
      } catch (SQLException ex) {
        logger.log(Level.ERROR, ex.getMessage(), ex);
        throw new SqlRuntimeException(ex);
      } finally {
        collectionSet = true;
      }
    }
  }

  /**
   * Returns the underlying values for each of the items in the list box (e.g. the
   * database values that map to the items displayed in the list box)
   *
   * @return the key values for the items displayed in the list box
   */
  public List<K> getKeys() {
    return swingModel.getKeys();
  }

  /**
   * Returns the items displayed in the list box,
   * both selected and not selected, in the list box.
   *
   * @return the items displayed in the list box
   */
  public List<D> getDisplayValues() {
    return swingModel.getDisplayValues();
  }

  /**
   * Leave this here so it's use can be detected.
   * @deprecated Use {@link #getChosenKeys()} instead.
   */
  @Deprecated
  @Override
  public Object[] getSelectedValues() {
    throw new UnsupportedOperationException();
  }

  /**
   * Leave this here so it's use can be detected.
   * @deprecated Use {@link #getChosenKeys()} instead.
   */
  @Deprecated
  @Override
  public List<ListItem> getSelectedValuesList() {
    throw new UnsupportedOperationException();
  }

  // TODO: List<Item> getChosenItems()

  /**
   * Return the chosenItem with methods
   * @return
   */
  // TODO: provide D2
  // TODO: OPTIM: only get the ListItem once.
  public Item1<K, D> getChosenItem() {
    return new Item1<>(getChosenKey(), getChosenDisplayValue());
  }

  /**
   * The Key at the smallest selected index; null if no selection.
   * @return the Key at the smallest selected index
   */
  public K getChosenKey() {
    int idx = getSelectedIndex();
    return idx != -1 ? swingModel.getKeys().get(idx) : null;
  }

  /**
   * @return a list with the Keys corresponding to the selected indices
   */
  public List<K> getChosenKeys() {
    return Arrays.stream(getSelectedIndices())
        .mapToObj((index) -> swingModel.getKeys().get(index))
        .collect(Collectors.toList());
  }

  /**
   * @return a list with the displayValues corresponding to the selected indices
   */
  public D getChosenDisplayValue() {
    int idx = getSelectedIndex();
    return idx != -1 ? swingModel.getDisplayValues().get(idx) : null;
  }

  /**
   * @return a list with the displayValues corresponding to the selected indices
   */
  public List<D> getChosenDisplayValues() {
    return Arrays.stream(getSelectedIndices())
        .mapToObj((index) -> swingModel.getDisplayValues().get(index))
        .collect(Collectors.toList());
  }

  /**
   * {@inheritDoc}
   * Set up KeyDisplayValueSwingModel if parameter matches.
   */
  // TODO: Tag the models with an interface, exception if not.
  //		 Then setListData will cause an exception.
  @Override
  @SuppressWarnings("unchecked")
  public void setModel(ListModel<ListItem> model) {
    KeyDisplayValueSwingModel<?, ?, ?> tModel = asKeyDisplayValueSwingModel(model);
    swingModel = tModel instanceof Model ? (Model<K, D>) tModel : null;

    super.setModel(model);
  }

  /**
   * Convenience method for accessing the model with proper casting.
   * <p>
   * TESTING ONLY.
   *
   * @return key list model with proper casting
   */
  //
  // TODO: Don't think this is needed, or desirable, but for testing...
  @SuppressWarnings("unchecked")
  KeyDisplayValueSwingModel<Object, String, Object> getSwingModel() {
    return (KeyDisplayValueSwingModel<Object, String, Object>) swingModel;
  }

  /**
   * Sets the displayValues to be displayed in the list box;
   * zero to N-1 keys are established.
   *
   * @param displayValues  displayValues to be displayed in the list box.
   */
  public void setDisplayValues(List<D> displayValues) {
    setDisplayValues(displayValues, null);
  }

  /**
   * Sets the displayValues to be displayed in the list based on the enum
   * class' value's toString(). Generate {@literal [0-N)} keys, which
   * corresponds to e.ordinal().
   *
   * @param <T> inferred enum type
   * @param enumDisplayValues enum class with values to display
   */
  public <T extends Enum<T>> void setDisplayValues(Class<T> enumDisplayValues) {
    if (getDisplayValueType() != String.class)
      throw new IllegalArgumentException("DisplayValue type must be String for Enum displayValues");

    List<String> l01 = Stream.of(enumDisplayValues.getEnumConstants())
                           .map((t) -> t.toString())
                           .collect(Collectors.toList());

    @SuppressWarnings("unchecked")
    List<D> l02 = (List<D>) l01;
    setDisplayValues(l02, null);
  }

  /**
   * Sets the displayValues to be displayed in the list box along with their
   * corresponding keys to database values. If {@code keys} is null, then zero
   * to N-1 keys are automatically established.
   * <p>
   * If keys is null, then autogenerate the keys; keys type must be Integer or
   * Long.
   *
   * @param displayValues  displayed in the list box.
   * @param keys null or database values that correspond to the displayValues,
   *             1 to 1, in the list box.
   * @throws IllegalArgumentException if lists are not the same size.
   */
  public void setDisplayValues(List<D> displayValues, List<K> keys) {
    setDisplayValuesInternal(displayValues, keys);
  }

  /**
   * Set up the specified keys/displayValues.
   * <p>
   * If _keys is null, then autogenerate the keys; _keys type must be Integer
   * or Long.
   *
   * @param _displayValues
   * @param _keys
   */
  // TODO: Don't allow Object for autogenerated keys
  protected void setDisplayValuesInternal(List<D> _displayValues, List<K> _keys) {
    Objects.requireNonNull(_displayValues);
    if (_keys == null && getKeyType() != Integer.class && getKeyType() != Long.class
        && getKeyType() != Object.class)
      throw new IllegalArgumentException("Auto generated key only avaialable for int/long keys");
    if (_keys != null && _displayValues.size() != _keys.size())
      throw new IllegalArgumentException("_DisplayValues and Keys different length");
    try (Model<K, D>.Remodel remodel = swingModel.getRemodel()) {
      ///// autoGeneratedKeys = false;
      List<K> keys = _keys;
      if (keys == null) {
        // Provide a [0,N) key
        List<Object> autoKeys;
        if (getKeyType() == Long.class)
          autoKeys = LongStream.range(0, _displayValues.size())
                         .collect(ArrayList::new, List::add, List::addAll);
        else // defautl to Integer
          autoKeys = IntStream.range(0, _displayValues.size())
                         .collect(ArrayList::new, List::add, List::addAll);
        @SuppressWarnings("unchecked")
        List<K> xxx = (List<K>) autoKeys;
        keys = xxx;
        ///// autoGeneratedKeys = true;
      }

      checkKeysFit(keys);
      List<D> displayValues = swingModel.getDisconnectedList(_displayValues);
      keys = swingModel.getDisconnectedList(keys);

      remodel.clear();
      remodel.addAll(keys, displayValues);
    }
  }

  // TODO: public void setChosenKey(K chosenKey) {

  /**
   * Selects appropriate elements in the list box
   *
   * @param chosenKeys Values to be selected in list
   */
  // TODO: list<M>
  // TODO: K[]
  public void setChosenKeys(Object[] chosenKeys) {
    List<K> keys = swingModel.getKeys();
    List<Object> missing = new ArrayList<>();
    int[] indices = Arrays.stream(chosenKeys).mapToInt(o -> {
      int index = indexOfKey(keys, o);
      if (index < 0)
        missing.add(o);
      return index;
    }).filter(i -> i >= 0).toArray();
    setSelectedIndices(indices);
    unmatchedKeys = List.copyOf(missing);
    if (!missing.isEmpty())
      logger.log(WARNING, () -> sf("%s: stored %s not in list; saving drops %s",
                                   getColumnForLog(), missingText(), missing.size() == 1
                                                                      ? "it" : "them"));
  }

  /** Stored values that matched no key at the last update; never null. */
  private List<Object> unmatchedKeys = List.of();

  private String missingText() {
    return unmatchedKeys.stream().map(String::valueOf).collect(Collectors.joining(", "));
  }

  /**
   * The index of the key that matches a stored value. A key that equals
   * it; otherwise one that matches it by its type's family: two numbers
   * with the same value (1.5 and 1.50, Integer 1 and Long 1), two
   * strings that differ only by trailing blanks (a CHAR pads), or a
   * date/time that converts to the key's type.
   * @param keys the keys
   * @param stored a value read from the database
   * @return the index, or -1 if none matches
   */
  static int indexOfKey(List<?> keys, Object stored) {
    if (stored == null)
      return -1;
    int index = keys.indexOf(stored);
    if (index >= 0)
      return index;
    for (int i = 0; i < keys.size(); i++) {
      if (sameKey(stored, keys.get(i))) {
        int i01 = i;
        logger.log(DEBUG, () -> sf("stored %s matches key %s", stored, keys.get(i01)));
        return i;
      }
    }
    return -1;
  }

  private static boolean sameKey(Object stored, Object key) {
    if (key == null)
      return false;
    if (stored instanceof String s && key instanceof String k)
      return stripBlanks(s).equals(stripBlanks(k));
    if (stored instanceof Number s && key instanceof Number k) {
      BigDecimal bs = toBigDecimal(s);
      BigDecimal bk = toBigDecimal(k);
      return bs != null && bk != null && bs.compareTo(bk) == 0;
    }
    if (!ConvertType.sameKind(stored.getClass(), key.getClass()))
      return false;
    try {
      return key.equals(ConvertType.convertToType(stored, key.getClass()));
    } catch (SQLException | RuntimeException ex) {
      return false;
    }
  }

  private static String stripBlanks(String s) {
    int end = s.length();
    while (end > 0 && s.charAt(end - 1) == ' ')
      end--;
    return s.substring(0, end);
  }

  private static BigDecimal toBigDecimal(Number n) {
    try {
      return n instanceof BigDecimal bd ? bd : new BigDecimal(n.toString());
    } catch (NumberFormatException ex) {
      return null; // NaN, Infinity
    }
  }

  /**
   * {@inheritDoc }
   * An error if a value stored in the column matches no item in the
   * list: it isn't selected, so saving drops it.
   */
  @Override
  public ValidationCheck componentValidate() {
    ValidationCheck check = SsComponent.super.componentValidate();
    if (check.isError() || unmatchedKeys.isEmpty())
      return check;
    return ValidationCheck.error(sf("%s: stored %s not in list; saving drops %s",
                                    getDisplayColumnName(), missingText(),
                                    unmatchedKeys.size() == 1 ? "it" : "them"));
  }

  /**
   * The key type, or null if it's Object.
   */
  private Class<?> keyClassOrNull() {
    Class<K> k = getKeyType();
    return k == Object.class ? null : k;
  }

  /**
   * Throw if K can't hold values of the type.
   * @throws IllegalArgumentException if not
   */
  private void checkKeyType(JDBCType type) {
    Class<?> k = keyClassOrNull();
    Class<?> elem = elementClassOrNull(type);
    if (k == null || elem == null || ConvertType.sameKind(k, elem))
      return;
    throw new IllegalArgumentException(sf("%s: key type %s can't hold %s values (%s)",
                                          getClass().getName(), k.getName(), type,
                                          elem.getName()));
  }

  private static Class<?> elementClassOrNull(JDBCType type) {
    try {
      return type == null ? null : ConvertType.findJavaTypeClass(type);
    } catch (SQLException ex) {
      return null;
    }
  }

  /**
   * Throw if a key can't be written as the collection's type; for example
   * a Long key too big for an INTEGER ARRAY.
   * @throws IllegalArgumentException if one can't
   */
  private void checkKeysFit(List<?> keys) {
    if (keys == null || dbCollection == null)
      return;
    JDBCType type = dbCollection.getJDBCType();
    Class<?> elem = elementClassOrNull(type);
    if (elem == null)
      return;
    Class<?> k = keyClassOrNull();
    if (k != null && keyFits(k, elem))
      return; // every K value fits; no need to look at each key
    for (Object key : keys) {
      if (key == null || !ConvertType.sameKind(key.getClass(), elem))
        continue;
      try {
        ConvertType.convertToType(key, elem);
      } catch (SQLException ex) {
        throw new IllegalArgumentException(sf("%s: key %s doesn't fit %s: %s",
                                              getColumnForLog(), key, type, ex.getMessage()),
                                           ex);
      }
    }
  }

  private static final List<Class<?>> INTEGER_WIDENING
      = List.of(Byte.class, Short.class, Integer.class, Long.class);

  /**
   * Can every value of class k be written as elem without loss?
   * True if k is elem or narrower: Byte &lt; Short &lt; Integer &lt; Long,
   * Float &lt; Double, an integer type into BigDecimal,
   * String into a character type.
   */
  static boolean keyFits(Class<?> k, Class<?> elem) {
    if (elem.isAssignableFrom(k))
      return true;
    int ik = INTEGER_WIDENING.indexOf(k);
    if (ik >= 0) {
      if (elem == BigDecimal.class)
        return true;
      int ie = INTEGER_WIDENING.indexOf(elem);
      return ie >= ik;
    }
    return k == Float.class && elem == Double.class;
  }

  /**
   * The class of a type parameter.
   * @throws IllegalArgumentException if it's still a type variable,
   *         as in {@code new SsList1<>(type)} without {@code { }}
   */
  @SuppressWarnings("unchecked")
  private <T> Class<T> resolveTypeParameter(TypeToken<T> typeToken) {
    Type type = typeToken.getType();
    boolean concrete = type instanceof Class
        || type instanceof ParameterizedType pType
           && Arrays.stream(pType.getActualTypeArguments()).allMatch(a -> a instanceof Class);
    if (!concrete)
      throw new IllegalArgumentException(sf("'%s' unresolved in %s, non generic subclass required,"
                                                + " see SsList1 javadoc, use '{ }' like"
                                                + " 'new SsList1<Integer, String>(JDBCType.INTEGER) { }'",
                                            type, getClass().getName()));
    return (Class<T>) typeToken.getRawType();
  }

  private Class<K> keyType;

  /**
   * Return the actual type of the Key parameter.
   * @return the type
   * @throws IllegalArgumentException if K is unresolved
   */
  final public Class<K> getKeyType() {
    if (keyType == null) {
      keyType = resolveTypeParameter(new TypeToken<K>(getClass()) {});
    }
    return keyType;
  }

  // The actual type of a displayValue.
  private Class<D> visualType;

  /**
   * Return the actual type of the Visual parameter.
   * @return the type
   */
  final public Class<D> getDisplayValueType() {
    if (visualType == null) {
      visualType = resolveTypeParameter(new TypeToken<D>(getClass()) {});
    }
    return visualType;
  }

  /**
   * updates the corresponding column of the rowset with the values selected in
   * the list
   */
  // TODO: quiet failure.
  protected void updateRowSet() {
    try {
      dbCollection.writeData(this, getChosenKeys().toArray());
    } catch (final SQLException se) {
      logger.log(Level.ERROR, () -> sf("%s: SQL Exception.", getColumnForLog()), se);
    }
  }

  /** {@inheritDoc } */
  @Override
  public void undoRedoUpdateObject(UndoRedo cmd, Change change) throws SQLException {
    SsComponent.super.undoRedoUpdateObject(cmd, change);
    // TODO: does the following seem right
    // - If there is a selection, and none of the selection is visible
    //   then pick something an make sure it's visible.
    // - Diff the selection change and do a highlight based on that.
    //   If change adds something, then disply it.
    //   If change takes something away, what's the right thing.

    // After doing the undo/redo, make sure something selected is visible
    //SwingUtilities.invokeLater(() -> this.hidePopup());
  }

  /** {@inheritDoc } */
  @Override
  public void cleanField() {
    unmatchedKeys = List.of();
    clearSelection();
  }

  /**
   * Updates the value stored and displayed in the SwingSet component based on
   * getColumnText()
   * <p>
   * Call to this method should be coming from SSCommon and should already have
   * the Component listener removed
   */
  public void updateComponent() {
    if (swingModel == null) {
      return;
    }

    Object array = null;
    //
    // TODO: Should getColumnObject() be used here?
    //		 Seems like it, it's used just about everywhere else.
    //
    try {
      if (getRowsModel().onActiveRow())
        array = dbCollection.readData(SsList1.this);
    } catch (final SQLException se) {
      logger.log(Level.ERROR, () -> sf("%s: SQL Exception.", getColumnForLog()), se);
    }

    if (array == null) {
      logger.log(DEBUG, () -> sf("%s: Array is null. Clearing selection.", getColumnForLog()));
      unmatchedKeys = List.of();
      clearSelection();
      return;
    }

    try {
      Object[] objArray = convertArrayToObjectList(array).toArray();
      setChosenKeys(objArray);
      logger.log(DEBUG,
                 () -> sf("%s: Updating component with array of %s.", getColumnForLog(),
                          Arrays.toString(
                               Arrays.copyOfRange(objArray, 0, Math.min(5, objArray.length)))));
    } catch (IllegalArgumentException | SQLDataException ex) {
      logger.log(Level.ERROR, ex.getMessage(), ex);
    }
  }

  private Hook hook;

  /** {@inheritDoc } */
  @Override
  public final Hook getSsComponentHook() {
    if (hook == null)
      hook = new Hook(this) {
        @Override
        protected void updateSsComponent() {
          updateComponent();
        }

        /** {@inheritDoc } */
        @Override
        protected ListListener getSsComponentListener() {
          return new ListListener();
        }

        /** {@inheritDoc } */
        @Override
        protected void addSsComponentListener(EventListener eventListener) {
          addListSelectionListener((ListSelectionListener) eventListener);
        }

        /** {@inheritDoc } */
        @Override
        protected void removeSsComponentListener(EventListener eventListener) {
          removeListSelectionListener((ListSelectionListener) eventListener);
        }
      };
    return hook;
  }

  /** {@inheritDoc} */
  @Override
  public String toString() {
    return sf("%s{items=%s, %s}", getClass().getSimpleName(), getChosenKeys(),
              SsUtils.ssComponentToString(this));
  }
}
// vi: sw=2 ts=8
