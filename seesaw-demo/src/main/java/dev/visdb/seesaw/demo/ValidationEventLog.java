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

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.Window;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import com.raelity.lib.eventbus.WeakEventBus;
import com.raelity.lib.eventbus.WeakSubscribe;
import com.raelity.lib.ui.Screens;

import dev.visdb.seesaw.navigate.Utils;
import dev.visdb.seesaw.navigate.ValidationEvent;
import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsUtils;
import dev.visdb.seesaw.utils.SsComponent.ValidationCheck;
import dev.visdb.seesaw.utils.SsComponent.ValidationResult;
import dev.visdb.seesaw.utils.SsComponent.ValidationStep;

/**
 * A window that logs every {@link ValidationEvent}, from any demo screen.
 * Each event is one line: time, window, decorator panel (see
 * {@link SsUtils#findDecoratorPanel}), column and every check that
 * is not OK, or "OK". The line at the bottom shows the lead problem
 * of the latest event, blank when it is OK. Events are posted only when
 * a component's result changes, so typing that does not change the
 * result adds nothing.
 * <p>
 * One instance, created on first use; closing it hides it,
 * and it keeps logging.
 */
@SuppressWarnings("serial")
final class ValidationEventLog extends JFrame {
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
  private static ValidationEventLog instance;

  private final JTextArea log = new JTextArea(25, 100);
  private final JLabel status = new JLabel(" ");

  /**
   * Show the log window, creating it the first time.
   * @param owner its top is aligned with this window
   */
  static void showLog(Window owner) {
    if (instance == null) {
      instance = new ValidationEventLog();
      instance.pack();
      // Along the right side of the screen, clear of the child screens.
      Rectangle screen = Screens.getPrefScreen().getBounds();
      instance.setLocation(screen.x + screen.width - instance.getWidth(), owner.getY());
    }
    instance.setVisible(true);
    instance.setExtendedState(Frame.NORMAL);
    instance.toFront();
  }

  private ValidationEventLog() {
    super("Validation Events");
    setDefaultCloseOperation(HIDE_ON_CLOSE);

    log.setEditable(false);
    log.setLineWrap(true);
    log.setWrapStyleWord(true);
    log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, log.getFont().getSize()));

    JButton clear = new JButton("Clear");
    clear.addActionListener(e -> {
      log.setText("");
      status.setText(" ");
    });

    status.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
    JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(status, BorderLayout.CENTER);
    bottom.add(clear, BorderLayout.EAST);

    getContentPane().add(new JScrollPane(log), BorderLayout.CENTER);
    getContentPane().add(bottom, BorderLayout.SOUTH);

    // The frame is held by "instance", so the weak registration is enough.
    WeakEventBus.register(this, Utils.getGlobalEventBus());
  }

  /**
   * Log the event.
   * @param ev validation event
   */
  @WeakSubscribe
  public void validation(ValidationEvent ev) {
    SsComponent comp = ev.getSsComponent();
    ValidationResult result = ev.getResult();
    String displayName = comp.getDisplayColumnName();
    String name = displayName != null ? displayName : comp.getClass().getSimpleName();

    String checks = result.checks().entrySet().stream()
        .filter(e -> !e.getValue().isOk())
        .map(ValidationEventLog::format)
        .collect(Collectors.joining("; "));
    log.append(String.format("%s %s %s %s: %s%n", LocalTime.now().format(TIME),
                             windowTitle(comp), decoratorPanel(comp), name,
                             checks.isEmpty() ? "OK" : checks));
    log.setCaretPosition(log.getDocument().getLength());

    // The messages already name the column.
    status.setText(result.firstProblem().map(ValidationCheck::msg).orElse(" "));
  }

  private static String format(Map.Entry<ValidationStep, ValidationCheck> e) {
    return e.getKey() + " " + e.getValue().severity() + " " + e.getValue().msg();
  }

  /** The panel an app would use to group the component's problems. */
  private static String decoratorPanel(SsComponent comp) {
    JPanel panel = comp instanceof Component c ? SsUtils.findDecoratorPanel(c) : null;
    return "{" + (panel == null ? "no panel" : SsUtils.objectID(panel)) + "}";
  }

  private static String windowTitle(SsComponent comp) {
    Window w = comp instanceof Component c ? SwingUtilities.getWindowAncestor(c) : null;
    String title = w instanceof Frame f ? f.getTitle() : null;
    // A component validated while its screen is built has no window yet.
    return "[" + (title == null || title.isEmpty() ? "no window" : title) + "]";
  }
}
// vi: sw=2 ts=8
