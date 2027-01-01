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
package dev.visdb.seesaw.formatting;

import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.math.BigDecimal;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.text.DecimalFormat;
import java.text.Format;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.EventListener;
import java.util.Objects;

import javax.swing.InputVerifier;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultFormatter;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.DocumentFilter;
import javax.swing.text.InternationalFormatter;
import javax.swing.text.MaskFormatter;

import dev.visdb.seesaw.datasources.RowSetOps;
import dev.visdb.seesaw.decorators.BaseTextDecorator;
import dev.visdb.seesaw.decorators.TextDecorator;
import dev.visdb.seesaw.decorators.TextStyles;
import dev.visdb.seesaw.navigate.RowSetState;
import dev.visdb.seesaw.navigate.Utils;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsUtils;

import static dev.visdb.seesaw.datasources.ConvertType.checkConvertToJdbcType;
import static dev.visdb.seesaw.datasources.ConvertType.convertToType;
import static dev.visdb.seesaw.navigate.Utils.postColumnChangeStartError;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

// TODO: Review state transitions (where it can happen).
//		 Make sure to decorate at these points.
// TODO: Remove extraneous decorate.

/**
 * SSFormattedTextField extends the JFormattedTextField.
 * This is the pivotal class for this package.
 * It operates as a {@link SsComponent}.
 * It locks focus while data is invalid and updates the database while editing.
 *
 * Note {@link #allValidate()} is used to do validation.
 *
 * The component can implement {@link #componentValidate() } to add additional
 * checks (like date validation) beyond what is provided by the
 * Formatter/FormatterFactory (which generally only handles display of values
 * and/or character masks). Add application validity checks with
 * {@link SsComponent#setTextValidationCondition(java.util.function.Function,
 * java.util.function.Function)
 * SsComponent.setTextValidationCondition(Function, Function)}.
 * <br>see {@link FormattedTextFieldVerifier} which locks focus while data is invalid.
 * <br>see {@link SSFormattedTextFieldListener} which may update the database.
 *
 * @see <a href="https://docs.oracle.com/en/java/javase/17/docs/api/java.desktop/javax/swing/JFormattedTextField.html">JFormattedTextField</a>
 */

@SuppressWarnings("serial")
public class SsFormattedTextField extends JFormattedTextField implements SsComponent {
  /**
   * This InputVerifier locks the focus down while the
   * JFormattedTextField has invalid data.If non empty text do stringToValue
   * validation check, then use {@link #allValidate()} for more validation checks.
   * If the data is valid and the value is null then do
   * "setValue(null)" to make sure the null formatter is used subsequently.
   * <p>
   * If weird errors occur, return true to avoid a focus lock hang.
   */
  public class FormattedTextFieldVerifier extends InputVerifier {
    /**
     * Check component text valid; allow focus change if it is.
     * If weird errors are encountered, allow focus to change
     * so focus doesn't get stuck.
     * @param input Component to be validated/verified
     * @return true if the input is valid, otherwise false
     */
    @Override
    public boolean verify(JComponent input) {
      // assert input == SsFormattedTextField.this;
      final SsFormattedTextField ftf = (SsFormattedTextField) input;
      Object value = null;
      String formattedText = ftf.getText();
      AbstractFormatter formatter = ftf.getFormatter();

      logger.log((formatter == null || formattedText == null) ? Level.ERROR : DEBUG,
                 () -> sf("FormattedText %s, Formatter %s", getColumnForLog(),
                          formatter == null ? null : formatter.getClass().getSimpleName()));
      if (formatter == null || formattedText == null)
        return true; // Impossible. Just get out and let focus change.

      boolean ok = true;
      // Suppress "value" property change event if a call is made to setValue()
      verifyingText = true;
      try {
        if (formattedText.isBlank())
          logger.log(DEBUG, "formattedText is blank");
        try {
          // Convert the text looking for ParseError. Not like commitEdit().
          value = formatter.stringToValue(formattedText);
        } catch (ParseException pe) {
          // Generally bad user input.
          String finalFormattedText = formattedText;
          logger.log(DEBUG, () -> sf("%s: '%s' Parse Exception offset %s.", getColumnForLog(),
                                     finalFormattedText, pe.getErrorOffset()));
          ok = false;
        }

        // Perform component and custom validation.
        if (ok)
          ok = allValidate().isValid();
        // If ok with null, make sure to use the null formatter. Needed?
        if (ok && value == null)
          ftf.setValue(null); // Note: "verifyingText" skips pce.
        // Update text decoration, e.g. red for negative.
        if (ok)
          forceTextDecoration();
      } catch (final Exception e) {
        // TODO: Not right. What runtime exceptions should be looked for?
        logger.log(Level.ERROR, () -> getColumnForLog() + ": PROGRAM/RUNTIME ERROR");
        ok = false;
      } finally {
        // Stop supressing "value" property change event handling.
        verifyingText = false;
      }
      decorate();
      return ok;
    }
  }

  /**
   * SSComponentListener for comp's "things have changed" event handler.
   * Only handles "value" property.
   */
  protected class SSFormattedTextFieldListener implements PropertyChangeListener {
    /**
     * @param pce property change event
     */
    @Override
    public void propertyChange(PropertyChangeEvent pce) {
      if (pce.getPropertyName().equals("value")) {
        // if either value is a null, even if old == new, the property change is fired,
        // so check here and skip if both are null
        if (!Objects.equals(pce.getOldValue(), pce.getNewValue()))
          handleValuePropertyChange(pce);
      }
    }
  }

  /**
   * Handle a "value" property change event; used to propagate changes back to
   * bound database column.Avoid cascading events and always decorate. Does
   * nothing if {@link #allValidate()} via decorate indicates invalid.
   * @param pce "value" from property change event
   */
  private void handleValuePropertyChange(PropertyChangeEvent pce) {
    final SsFormattedTextField ftf = this;

    // OUCH: very weird, if either oldValue or newValue is null
    //		 then "value" property fires even when both are null.

    // Ignore event if triggered by FormattedTextFieldVerifier.
    if (verifyingText)
      return;

    // The first character typed into an empty field, while the null
    // formatter is in place, is committed as a String to switch to the
    // field's formatter. Write it only if the field's formatter makes it a
    // value, for example a one character mask or a number; "1" for a date
    // is not a value yet.
    Object switchValue = null;
    if (pce.getNewValue() instanceof String text
        && getFormatter() instanceof FormatterFactory.NullFormatter) {
      switchValue = nullSwitchValue(text);
      if (switchValue == null)
        return;
    }

    // TODO: listener's bombarded when getting focus and null involved.
    //		 Use a document listener for doing "checkRowOK()";
    //		 then can avoid the Objects.equals stuff.
    if (!checkRowOK(() -> {
          // This short circuit for debugging.
          //if (pce.getOldValue() == null && pce.getNewValue() == null)
          //		return false;

          try {
            // This avoids extra dialogs.
            JDBCType jdbcType = getColumnJDBCType();
            Object v1 = convertToType(pce.getOldValue(), jdbcType);
            Object v2 = convertToType(pce.getNewValue(), jdbcType);
            // Avoid dialog if old and new are equal
            return !Objects.equals(v1, v2);
          } catch (SQLException ex) {
            return true; // Dialog's OK
          }
        })) {
      return;
    }

    final Object currentValue = switchValue != null ? switchValue : ftf.getValue();

    logger.log(DEBUG,
               () -> sf("%s: to database '%s' type %s.", getColumnForLog(), currentValue,
                        currentValue == null ? null : currentValue.getClass().getName()));

    // TODO:  Should "postRowSetModifiedError be covered by dbChange()?

    // The formatter says it's valid, but there's more to check
    boolean someError = true; // set false after successfull database update
    // Like the text components: an error state left by an earlier failed
    // update must not stop this update, which clears it.
    if (decorateForUpdate()) {
      try {
        dbChange(() -> setColumnObject(currentValue));
        someError = false;
      } catch (SQLException ex) {
        logger.log(Level.ERROR, (String) null, ex);
      }
    }
    if (someError)
      postColumnChangeStartError(ftf, currentValue);
  }

  /**
   * The value the field's own formatter makes of the text typed while the
   * null formatter is in place.
   * @param text the typed text
   * @return the value, null if the text is not a value
   */
  private Object nullSwitchValue(String text) {
    if (!(getFormatterFactory() instanceof DefaultFormatterFactory ff))
      return null;
    AbstractFormatter formatter = ff.getEditFormatter() != null
                                  ? ff.getEditFormatter() : ff.getDefaultFormatter();
    if (formatter == null)
      return null;
    try {
      return formatter.stringToValue(text);
    } catch (ParseException ex) {
      return null;
    }
  }

  /**
   * Indicates if text is current being validated by InputVerifier. This allows
   * suppression of second property change if a call is made to setValue().
   */
  private boolean verifyingText = false;

  /** Logger for component */
  private static final Logger logger = JStuff.getLogger();

  // We don't want to replicate the JFormattedTextField constructor that accepts
  // an object. For SwingSet that should be handled separately with binding.

  /** Creates a new instance of SSFormattedTextField */
  public SsFormattedTextField() {
    // There is little reason to use this constructor,
    // maybe if there's a custom validator, and verify locks focus.
    // Provide this formatter so that modified visual state works.
    this(new DecoratingFormatter());
  }

  /**
   * Creates a new instance of SSFormattedTextField
   *
   * @param formatter AbstractFormatter to use for formatting.
   *
   * TODO: Consider using this() to force all constructors through one method
   * so that any constructor customizations don't have to be duplicated.
   */
  public SsFormattedTextField(AbstractFormatter formatter) {
    this(new DefaultFormatterFactory(formatter));
  }

  /**
   * Creates a new instance of SSFormattedTextField
   *
   * @param factory AbstractFormatterFactory used for formatting.
   */
  @SuppressWarnings("OverridableMethodCallInConstructor")
  public SsFormattedTextField(AbstractFormatterFactory factory) {
    super(factory);
    finishSsCommon();
  }

  /**
   * Creates a new instance of SSFormattedTextField
   *
   * @param format Format used to look up an AbstractFormatter
   */
  public SsFormattedTextField(SsFormat format) {
    this(lookupAbstractFormatter(format));
  }
  private static AbstractFormatter lookupAbstractFormatter(
      @SuppressWarnings("unused") SsFormat format) {
    // For this to work need a way to register/lookup AbstractFormatter
    if (Boolean.TRUE)
      throw new IllegalCallerException("Not implemented");
    return null;
  }

  /**
   * Decorate after each text change.
   * This is only so that the no arg constructor acts as expected.
   * Any custom formatter is expected to decorate as needed.
   */
  @SuppressWarnings("CloneableImplementsClone")
  private static class DecoratingFormatter extends DefaultFormatter {
    private SsFormattedTextField ftf;

    @Override
    public void install(JFormattedTextField ftf) {
      super.install(ftf);
      this.ftf = ftf instanceof SsFormattedTextField comp ? comp : null;
    }

    @Override
    protected DocumentFilter getDocumentFilter() {
      return new DocumentFilter() {
        @Override
        public void replace(DocumentFilter.FilterBypass fb, int offset, int length, String text,
                            AttributeSet attrs) throws BadLocationException {
          super.replace(fb, offset, length, text, attrs);
          modified();
        }

        @Override
        public void insertString(DocumentFilter.FilterBypass fb, int offset, String string,
                                 AttributeSet attr) throws BadLocationException {
          super.insertString(fb, offset, string, attr);
          modified();
        }

        @Override
        public void remove(DocumentFilter.FilterBypass fb, int offset, int length)
            throws BadLocationException {
          super.remove(fb, offset, length);
          modified();
        }

        private void modified() {
          if (ftf == null)
            return;
          Utils.postColumnChangeStart(ftf, ftf.getText());
        }
      };
    }
  }

  /**
   * {@inheritDoc }
   */
  @Override
  public void setFormatterFactory(AbstractFormatterFactory factory) {
    super.setFormatterFactory(factory);
    if (getFormatterFactory() instanceof FormatterFactory ff) {
      setSsFormat(ff.getSSFormat());
    }
    adjustFont();
  }

  // TODO: plugin for default mono font and/or if should be used.
  // Use Courier New?
  private void adjustFont() {
    if (getFormatterFactory() instanceof MaskFormatterFactory) {
      Font currentFont = getFont();
      Font monoFont = new Font(Font.MONOSPACED, currentFont.getStyle(), currentFont.getSize());
      setFont(monoFont);
    }
  }

  /**
   * Add custom focus behavior: gain selectAll, lose COMMIT_OR_REVERT.
   * Related behavior.
   */
  @Override
  public void customInit() {
    // COMMIT_OR_REVERT should already be the default
    setFocusLostBehavior(JFormattedTextField.COMMIT_OR_REVERT);

    // Adding focus listener to assist with highlighting and text selection
    // addFocusListener(this);
    addFocusListener(new FocusAdapter() {
      @Override
      public void focusGained(FocusEvent fe) {
        // While focused, editing, show regular
        // This assumes that decorate() is not invoked while this has
        // focus, a JFormatterTextField characteristic.
        if (getTextDecorator() instanceof NegativeNumberTextDecorator)
          TextStyles.applyStyle((JComponent) SsFormattedTextField.this, TextStyles.RESET);
        SwingUtilities.invokeLater(() -> { selectAll(); });
      }
    });

    // A click in the field dismisses a paste warning.
    addMouseListener(new MouseAdapter() {
      @Override
      public void mousePressed(MouseEvent e) {
        if (pasteWarning == null)
          return;
        pasteWarning = null;
        pasteWarningText = null;
        decorate();
      }
    });

    // Setting inputVerifier to lock focus until valid.
    setInputVerifier(new FormattedTextFieldVerifier());

    addPropertyChangeListener("editValid", (e) -> {
      logger.log(TRACE, sf("editValid: isValid %s", e.getNewValue()));
      decorate();
    });
    // While the text is not valid, editValid does not change as typing
    // goes on, but the message can, for example from "format mismatch"
    // to "not a valid time"; decorate after each change.
    getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        clearPasteWarning();
        decorateIfInvalid();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        clearPasteWarning();
        decorateIfInvalid();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
      }
    });
  }

  /**
   * The document changed, other than by a paste; if the text is not the
   * same, the warning goes. A commit, such as when focus is lost, sets
   * the same text again.
   */
  private void clearPasteWarning() {
    if (pasting || pasteWarning == null)
      return;
    // check after the change is complete; a set text removes then inserts
    SwingUtilities.invokeLater(() -> {
      if (pasteWarning == null || getText().equals(pasteWarningText))
        return;
      pasteWarning = null;
      pasteWarningText = null;
      decorate();
    });
  }

  /** After the formatter has handled the edit, decorate if not valid. */
  private void decorateIfInvalid() {
    SwingUtilities.invokeLater(() -> {
      if (!isEditValid())
        decorate();
    });
  }

  /**
   * Sets the value that will be formatted to null. Subclasses may chose to do
   * something else; for example, the current date could be set possibly
   * conditioned on getAllowNull() false.
   */
  @Override
  public void cleanField() {
    setValue(null);
  }

  private Hook hook;

  /** {@inheritDoc } */
  @Override
  public final Hook getSsComponentHook() {
    if (hook == null)
      hook = new Hook(this) {
        @Override
        protected void updateSsComponent() {
          updateJComponent();
        }

        /** {@inheritDoc } */
        @Override
        protected SSFormattedTextFieldListener getSsComponentListener() {
          return new SSFormattedTextFieldListener();
        }

        /** {@inheritDoc } */
        @Override
        protected void addSsComponentListener(EventListener eventListener) {
          addPropertyChangeListener("value", ((PropertyChangeListener) eventListener));
        }

        /** {@inheritDoc } */
        @Override
        protected void removeSsComponentListener(EventListener eventListener) {
          removePropertyChangeListener("value", ((PropertyChangeListener) eventListener));
        }
      };
    return hook;
  }

  /**
   * {@inheritDoc }
   * <p>
   * Only numeric, boolean and date types are handled.
   *
   * @see <a href="https://download.oracle.com/otn-pub/jcp/jdbc-4_3-mrel3-eval-spec/jdbc4.3-fr-spec.pdf">JDBC 4.3 Specification</a> Appendix B.3 JDBC Types Mapped to Java Object Types
   */
  private void updateJComponent() {
    // TODO: put discussion of type handling/mapping elsewhere,
    //		 and reference it from here.

    // It is OK to pass a String to SsFormattedTextField or a child class expecting a string (e.g., SSCuitField), but for
    // child classes expecting a number format (e.g., SSCurrencyField) then it will not accept a string an an exception will be thrown.
    //
    // Previously, data type conversions for the component and rowset were handled with DbToFm() and updateRowSet().

    // TODO Review date/time handling: https://stackoverflow.com/questions/21162753/jdbc-resultset-i-need-a-getdatetime-but-there-is-only-getdate-and-gettimestamp

    // SQL TO JAVA CONVERSIONS: https://stackoverflow.com/questions/5251140/map-database-type-to-concrete-java-class
    //
    // 2020-09-14: Will use java <-> SQL mapping in JDBC to get appropriate Java object and then exclude ones that would cause a problem for JFormattedTextField
    // Based on: https://docs.oracle.com/javase/8/docs/api/java/sql/ResultSet.html#getObject-java.lang.String-
    //
    // getObject() will return the given column as a Java object. JDBC specification should contain the mappings for built in types.

    try {
      do {
        // If no records, no columns, bail.
        // TODO: is this check needed?

        if (!getRowsModel().onActiveRow() || RowSetOps.getColumnCount(getRowSet()) == 0) {
          // TODO: should this check allow null?
          setValue(null);
          break;
        }

        final Object dbValue = getColumnObject();

        // If record field null then set value null, bail.
        if (dbValue == null) {
          // TODO: should this check allow null?
          setValue(null);
          break;
        }

        final JDBCType jdbcType = getColumnJDBCType();
        if (!(checkConvertToJdbcType(jdbcType, dbValue.getClass(), null)))
          logger.log(Level.ERROR,
                     () -> sf("%s CAN'T CONVERT %s to %s", getColumnForLog(), jdbcType,
                              dbValue.getClass().getName()));

        // NOTE: H2's "rx.updateObject(idx, obj)" converts Date
        //		 to sql.Timestamp which is converted on commit (I guess)
        //		 to sql.Date
        // Avoid need for "(newValue instanceof Date) ||".
        // See RowSetOps.updateColumnObject().
        final Object newValue = Boolean.TRUE ? convertToType(dbValue, jdbcType) : dbValue;

        // Only support some Java types for JFormattedTextFields.
        // TODO: Wonder if "newValue instanceof Number" would work.
        // TODO: What if an installed formatter doesn't handle the type?
        //		 Where is that checked.
        if ((newValue instanceof String) || (newValue instanceof Boolean)
            || (newValue instanceof Float) || (newValue instanceof Double)
            || (newValue instanceof Integer) || (newValue instanceof Long)
            || (newValue instanceof java.math.BigDecimal) || (newValue instanceof java.sql.Date)
            || (newValue instanceof java.sql.Time) || (newValue instanceof java.sql.Timestamp)
            || (newValue instanceof java.time.LocalDate) || (newValue instanceof java.time.LocalTime)
            || (newValue instanceof java.time.LocalDateTime)) {
          Object finalNewValue = newValue;
          logger.log(DEBUG, () -> sf("%s: getObject() - %s", getColumnForLog(), finalNewValue));
          setValue(newValue);
        } else {
          logger.log(Level.ERROR,
                     sf("%s: JDBCType %s to %s not supported", getColumnForLog(), jdbcType,
                        newValue != null ? newValue.getClass().getName() : null));
          //
          // TODO: there is no "setValue()". Should do "setValue(null)"?
          //
        }
      } while (false);
    } catch (SQLException sqe) {
      logger.log(Level.ERROR, sf("%s: Exception updating rowset.", getColumnForLog(), sqe));
      setValue(null);
    }
    forceTextDecoration();// For example: color red for negative number
    decorate();
  }

  private void forceTextDecoration() {
    getTextDecorator().decorateText();
  }

  /**
   * Decorate text based on current value of this component.
   * The following default text decorator distinguishes negative
   * numbers. Typically red for negative numbers, otherwise black.
   * Non numeric values are ignored.
   * Override this method to do other things.
   */
  // Note: this might make more sense in NumberField.
  // TODO: should this be updated while focused and any value change?
  // TODO: should this be in SSComponentInterface?

  static class NegativeNumberTextDecorator extends BaseTextDecorator {
    @Override
    public void decorateText() {
      if (!(getSsComponent() instanceof SsFormattedTextField ftf))
        return;

      // TODO: if SsFormattedTextField not focus locked,
      //       something special needed?

      Object value = ftf.getValue();
      boolean isNeg = switch (value) {
        case Double val -> val < 0.0;
        case Float val -> val < 0.0;
        case Long val -> val < 0;
        case Integer val -> val < 0;
        case BigDecimal val -> val.signum() < 0;
        case null, default -> false;
      };
      TextStyles.applyStyle(decoComp(),
                            isNeg ? TextStyles.getStyle("negative_number") : TextStyles.RESET);
    }
  }

  /**
   * {@inheritDoc }
   * @return negative number decorator
   */
  @Override
  public TextDecorator createDefaultTextDecorator() {
    // SsFormattedTextField handles its own text decoration
    setTextDecoratorEnabled(false);
    return new NegativeNumberTextDecorator();
  }

  /**
   * A key may be empty in a new row, even if the column doesn't allow null:
   * it isn't set yet, or the database generates it.
   * @return true if on the insert row, this is a key and it's empty
   * @see #cleanKeyField()
   */
  boolean isEmptyNewRowKey() {
    return getValue() == null && getRowSet() != null && getRowsModel().isOnInsertRow()
           && !containsUserText() && RowSetState.isKey(this);
  }

  /**
   * {@inheritDoc}
   * A warning if the last paste did not fit the mask, until the text
   * changes or the field is clicked.
   */
  @Override
  public ValidationCheck baseValidate() {
    if (!isEditValid() && !isEmptyNewRowKey())
      return ValidationCheck.error(sf("%s: format mismatch, %s", getDisplayColumnName(),
                                      getFormatPattern()));
    return pasteWarning == null ? ValidationCheck.OK
           : ValidationCheck.warning(sf("%s: paste, %s", getDisplayColumnName(), pasteWarning));
  }

  /** Why the last paste did not fit the mask; null if it did. */
  private String pasteWarning;
  /** The text when the paste warning was set. */
  private String pasteWarningText;
  private boolean pasting;

  /**
   * {@inheritDoc}
   * With a mask, see {@link MaskFormatterFactory}, text that does not fit
   * the mask from the caret, too long or with a character the mask does
   * not allow, beeps and is a warning; the mask drops what does not fit.
   * A paste into an empty field, a null value, uses the mask; before, it
   * was dropped.
   */
  @Override
  public void paste() {
    pasteWarning = null;
    if (!(getFormatterFactory() instanceof MaskFormatterFactory ff)) {
      super.paste();
      return;
    }
    String text = clipboardText();
    pasting = true;
    try {
      // An empty field has the null formatter, which does not take a
      // paste; use the mask. The null formatter is not switched to until
      // the paste is done.
      if (getFormatter() instanceof FormatterFactory.NullFormatter) {
        setFormatter(ff.getDefaultFormatter());
        setCaretPosition(0);
      }
      String problem = text == null ? null : pasteProblem(text);
      super.paste();
      if (problem != null)
        setPasteWarning(problem);
      if (getAllowNull() && !containsUserText())
        setValue(null);
      if (pasteWarning != null)
        pasteWarningText = getText();
    } finally {
      pasting = false;
    }
  }

  /**
   * In a paste; the null formatter is not switched to while the text is
   * empty.
   * @return true if in a paste
   */
  boolean isPasting() {
    return pasting;
  }

  /**
   * Beep and show a paste warning; for tests.
   * @param problem what did not fit
   */
  void setPasteWarning(String problem) {
    logger.log(DEBUG, () -> sf("%s: paste, %s", getColumnForLog(), problem));
    SsUtils.beep();
    pasteWarning = problem;
    pasteWarningText = getText();
    decorate();
  }

  @SuppressWarnings({"BroadCatchBlock", "TooBroadCatch", "UseSpecificCatch"})
  private String clipboardText() {
    try {
      return (String)getToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
    } catch (Exception ex) {
      return null;
    }
  }

  /**
   * Why text pasted at the caret does not fit the mask.
   * @param text text to paste
   * @return why, null if it fits or there is no mask
   */
  String pasteProblem(String text) {
    MaskFormatter mf = getFormatter() instanceof MaskFormatter f ? f
                       : getFormatterFactory() instanceof MaskFormatterFactory ff
                         && ff.getDefaultFormatter() instanceof MaskFormatter f ? f
                       : null;
    return mf == null ? null : pasteProblem(mf, getSelectionStart(), text);
  }

  /**
   * Why text, put in the mask at start, does not fit. A character that
   * matches a literal of the mask, such as the ':' of a time, is the
   * literal; other literals are skipped.
   * @param mf mask formatter
   * @param start position in the text
   * @param text text to put
   * @return why, null if it fits
   */
  @SuppressWarnings("AssignmentToForLoopParameter")
  static String pasteProblem(MaskFormatter mf, int start, String text) {
    String mask = mf.getMask();
    StringBuilder chars = new StringBuilder();
    StringBuilder literal = new StringBuilder(); // 'y' or 'n' per position
    for (int i = 0; i < mask.length(); i++) {
      char m = mask.charAt(i);
      if (m == '\'' && i + 1 < mask.length()) {
        chars.append(mask.charAt(++i)); // "AssignmentToForLoopParameter"
        literal.append('y');
      } else {
        chars.append(m);
        literal.append("#ULA?*H".indexOf(m) >= 0 ? 'n' : 'y');
      }
    }
    int pos = Math.max(0, start);
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      while (pos < chars.length() && literal.charAt(pos) == 'y' && chars.charAt(pos) != c)
        pos++;
      if (pos >= chars.length()) {
        // the rest is too many; a literal of the mask is not counted
        long excess = text.substring(i).chars()
            .filter(ch -> !isLiteral(chars, literal, (char)ch)).count();
        return excess == 0 ? null
               : sf("%d character%s too many", excess, excess == 1 ? "" : "s");
      }
      if (literal.charAt(pos) == 'n' && !maskAccepts(mf, chars.charAt(pos), c))
        return sf("'%c' not allowed", c);
      pos++;
    }
    return null;
  }

  private static boolean isLiteral(CharSequence chars, CharSequence literal, char c) {
    for (int i = 0; i < chars.length(); i++)
      if (literal.charAt(i) == 'y' && chars.charAt(i) == c)
        return true;
    return false;
  }

  private static boolean maskAccepts(MaskFormatter mf, char m, char c) {
    boolean ok = switch (m) {
      case '#' -> Character.isDigit(c);
      case 'U', 'L', '?' -> Character.isLetter(c);
      case 'A' -> Character.isLetterOrDigit(c);
      case 'H' -> Character.digit(c, 16) >= 0;
      default -> true;
    };
    String valid = mf.getValidCharacters();
    String invalid = mf.getInvalidCharacters();
    return ok && (valid == null || valid.indexOf(c) >= 0)
           && (invalid == null || invalid.indexOf(c) < 0);
  }

  private static final int MAX_PATTERN_FRACTION_DIGITS = 9;

  /**
   * Extracts the active format or mask pattern string from the formatter.
   * Overridable by custom subclasses using exotic formatters.
   *
   * @return The pattern string, or null if no pattern is available.
   */
  // Thanks to Google search AI.
  public String getFormatPattern() {
    AbstractFormatter formatter = this.getFormatter();
    if (formatter == null) {
      return null;
    }
    
    // 1. Handle character/input masks (e.g., "###-####")
    if (formatter instanceof MaskFormatter maskFormatter) {
      return maskFormatter.getMask();
    }
    
    // 2. Handle International formatters (Dates, Numbers, Percentages)
    if (formatter instanceof InternationalFormatter intFormatter) {
      Format format = intFormatter.getFormat();
      if (format == null) {
        return null;
      }
      
      // Extract from Date formatters
      if (format instanceof SimpleDateFormat simpleDateFormat) {
        return simpleDateFormat.toPattern();
      }
      
      // Extract from Number formatters
      if (format instanceof DecimalFormat decimalFormat) {
        // A format that shows every fraction digit has hundreds of '#'.
        if (decimalFormat.getMaximumFractionDigits() > MAX_PATTERN_FRACTION_DIGITS) {
          DecimalFormat df = (DecimalFormat)decimalFormat.clone();
          df.setMaximumFractionDigits(Math.max(MAX_PATTERN_FRACTION_DIGITS,
                                               df.getMinimumFractionDigits()));
          return df.toPattern() + "...";
        }
        return decimalFormat.toPattern();
      }
    }
    
    // Fallback for unrecognized formatters (can be overridden by subclasses)
    return null;
  }

  /**
   * Determine if there are user input characters. A formatted text field might
   * contain only the format pattern and no input characters. If there is
   * insufficient information to determine the result, true is returned.
   * @return true if there is user input
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  public boolean containsUserText() {
    AbstractFormatter f = getFormatter();
    return switch (f) {
      case MaskFormatter mf -> FormatterAssist.containsUserText(getText(), mf);
      default -> {
        if (f instanceof FormatterAssist fa) {
          System.err.printf("**************\nNOTICE ME HERE: %s\n**************\n", fa);
        }
        yield !getText().isEmpty(); // TODO: isBlank()?
      }
    };
  }

  //
  // Handle changes that might affect value/AllowNull
  //

  /**
   * Set the text fields value.
   * @param value set text field to this value
   */
  @Override
  public void setValue(Object value) {
    logger.log(TRACE, () -> sf("new value %s", value));
    checkNeedsNullFormatter(); // TODO: not needed? depends on metadata change
    super.setValue(value);
    decorate();
  }

  /**
   * If metadataChange, might affect AllowNull.
   */
  @Override
  public void metadataChange() {
    SsComponent.super.metadataChange();
    checkNeedsNullFormatter();
  }

  /**
   * Whether or not this component accepts NULL.
   * @param allowNull if true, null is allowed
   */
  @Override
  public void setAllowNull(boolean allowNull) {
    SsComponent.super.setAllowNull(allowNull);
    checkNeedsNullFormatter();
  }

  private void checkNeedsNullFormatter() {
    FormatterAssist.adjustNullFormatter(this);
  }

  /** {@inheritDoc} */
  @Override
  public String toString() {
    return sf("%s{text=%s, %s}", getClass().getSimpleName(), getText(),
              SsUtils.ssComponentToString(this));
  }
}
// vi: sw=2 ts=8
