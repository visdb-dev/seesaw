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
 * copyright (C) 2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/
package dev.visdb.seesaw.demo;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.reflect.InvocationTargetException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.rowset.spi.SyncFactory;
import javax.sql.rowset.spi.SyncFactoryException;
import javax.sql.rowset.spi.SyncProvider;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.LookAndFeel;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.UnsupportedLookAndFeelException;

import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.raelity.lib.ui.Screens;

import dev.visdb.seesaw.SeeSaw;
import dev.visdb.seesaw.SsTextField;
import dev.visdb.seesaw.contrib.simplevalidation.SVUtils;
import dev.visdb.seesaw.datasources.RowSetOps.ForceConflict;
import dev.visdb.seesaw.decorators.Decorator;
import dev.visdb.seesaw.html.SsHtml;
import dev.visdb.seesaw.navigate.Utils;
import dev.visdb.seesaw.utils.Globals;
import dev.visdb.seesaw.utils.JStuff;
import dev.visdb.seesaw.utils.SsUtils;
import dev.visdb.seesaw.utils.Version;
import gnu.getopt.Getopt;
import gnu.getopt.LongOpt;

import static dev.visdb.seesaw.demo.DemoUtil.configureJavaUtilLogger;
import static dev.visdb.seesaw.utils.JStuff.sf;
import static java.lang.System.Logger.Level.*;

/**
 * A JFrame with buttons to launch each of the SeeSaw example/demo screens.
 */
@SuppressWarnings("serial")
public class MainClass extends JFrame {
  /**
   * database
   */
  public static final String DATABASE_NAME = "suppliers_and_parts";

  static final Map<String, Object> globalHints = new HashMap<>();

  static interface LoadDemoImages {}
  // https://h2database.com/html/features.html#trace_options
  // Globals.setOption(H2Trace.class, new H2Trace(";TRACE_LEVEL_SYSTEM_OUT=3"));
  static class H2Trace {
    private final String flags;
    H2Trace() {
      this.flags = "";
    }
    H2Trace(String flags) {
      this.flags = flags;
    }
    String getTraceUrlFlags() {
      return flags;
    }
  }
  @SuppressWarnings("ClassMayBeInterface")
  static class H2Workaround {}

  /**
   * ActionListener implementation to call code for each button.
   */
  private class MyButtonListener implements ActionListener {
    public MyButtonListener() {
      super();
    }

    @SuppressWarnings({"unused", "ResultOfObjectAllocationIgnored"})
    @Override
    public void actionPerformed(ActionEvent ae) {
      final Map<String, Object> hints = new HashMap<>(globalHints);
      Utils.dumpLatestEvents("New Window:");

      Object source = ae.getSource();

      if (source == btnExample1) {
        logger.log(DEBUG, "**** Opening Example1 ****");
        new Example1(dbConnection);
      } else if (source == btnExample2) {
        logger.log(DEBUG, "**** Opening Example2 ****");
        new Example2(dbConnection);
      } else if (source == btnExample3) {
        logger.log(DEBUG, "**** Opening Example3 ****");
        new Example3(dbConnection);
      } else if (source == btnExample4) {
        logger.log(DEBUG, "**** Opening Example4 ****");
        new Example4(dbConnection);
      } else if (source == btnExample4Advanced) {
        logger.log(DEBUG, "**** Opening Example4Advanced ****");
        new Example4Advanced(dbConnection);
        // } else if (source == btnExample4UsingHelper) {
        //   logger.log(DEBUG, "**** Opening Example4UsingHelper ****");
        //   JFrame e4JFrame = new JFrame("Example4 Using Helper");
        //   e4JFrame.setLocation(DemoUtil.getChildScreenLocation("Example4UsingHelper"));
        //   Example4UsingHelper example4 = new Example4UsingHelper(dbConnection, e4JFrame);
        //   e4JFrame.add(example4);
        //   example4.showUp(e4JFrame);
        //   e4JFrame.pack();
        //   // screen dimensions handled by SSScreenHelperCommon.setScreenSize()
        //   e4JFrame.setVisible(true);
      } else if (source == btnExample5) {
        logger.log(DEBUG, "**** Opening Example5 ****");
        new Example5(dbConnection);
      } else if (source == btnExample6) {
        logger.log(DEBUG, "**** Opening Example6 ****");
        new Example6(dbConnection);
      } else if (source == btnExample7) {
        logger.log(DEBUG, "**** Opening Example7 ****");
        new Example7(dbConnection);
        // } else if (source == btnExample7UsingHelper) {
        //   logger.log(DEBUG, "**** Opening Example7UsingHelper ****");
        //   JFrame e7JFrame = new JFrame("Example7 Using Helper");
        //   Example7UsingHelper example7 = new Example7UsingHelper(dbConnection, null);
        //   e7JFrame.add(example7);
        //   e7JFrame.setLocation(DemoUtil.getChildScreenLocation("Example7UsingHelper"));
        //   example7.showUp(e7JFrame);
        //   //e7JFrame.pack(); // Not using .pack() for data grid screens
        //   e7JFrame.setSize(MainClass.childScreenWidth, MainClass.childScreenHeight);
        //   e7JFrame.setVisible(true);
      } else if (source == btnTestBase) {
        logger.log(DEBUG, "**** Opening TestBaseComponents ****");
        new TestBaseComponents(dbConnection, hints);
      } else if (source == btnTestGrid) {
        logger.log(DEBUG, "**** TestGridComponents not implemented ****");
        // TODO
        // new TestGridComponents(dbConnection);
      } else if (source == btnTestFormatted) {
        logger.log(DEBUG, "**** Opening TestFormattedComponents ****");
        new TestFormattedComponents(dbConnection);
      }
    }
  }

  // Use a plain combobox to avoid using SS in main demo menu window
  //private class ComboRowSetSource extends SSComboBox {
  @SuppressWarnings("serial")
  private final class ComboRowSetSource extends JComboBox<DemoUtil.RowSetSource> {
    Popup popup;

    public ComboRowSetSource() {
      //super(ModelType.SWING);
      super(DemoUtil.RowSetSource.values());
      setMaximumSize(new Dimension(210, 25));
      //setAllowNull(false);
      DemoUtil.RowSetSource rsSource = DemoUtil.getWhichRowSetDefault();
      //setDisplayValues(DemoUtil.RowSetSource.class);
      //setChosenEnum(rsSource);
      setSelectedItem(rsSource);
      btnRowSetSource.setText("RowSet: " + rsSource.toString());
    }

    //@Override
    public DemoUtil.RowSetSource getChosenEnum() {
      // return (DemoUtil.RowSetSource) super.getChosenEnum();
      return (DemoUtil.RowSetSource) getSelectedItem();
    }

    @Override
    public void setSelectedItem(Object anObject) {
      super.setSelectedItem(anObject);
      DemoUtil.RowSetSource rsSource = getChosenEnum();
      DemoUtil.setWhichRowSetDefault(rsSource);
      btnRowSetSource.setText("RowSet: " + rsSource.toString());
      if (popup == null) {
        return;
      }
      popup.hide();
      popup = null;
    }
  }

  private class RowSetSourceMouseListener extends MouseAdapter {
    @Override
    public void mouseClicked(MouseEvent e) {
      if (comboRowSetSource.popup != null) {
        comboRowSetSource.popup.hide();
        comboRowSetSource.popup = null;
        return;
      }
      Point p = e.getLocationOnScreen();
      Popup popup = PopupFactory.getSharedInstance().getPopup(null, comboRowSetSource, p.x, p.y);
      comboRowSetSource.popup = popup;
      popup.show();
      SwingUtilities.invokeLater(() -> comboRowSetSource.showPopup());
    }
  }

  /** component dimension */
  protected static final int buttonHeight = 25;
  /** component dimension */
  protected static final int buttonWidth = 250;
  /** component dimension */
  protected static final Dimension buttonDim = new Dimension(buttonWidth, buttonHeight);

  /** component dimension */
  protected static final int gridColumnWidth = 60;
  /** empty rows of room below the data when a grid example opens */
  protected static final int gridExtraRows = 5;

  private static final int labelHeight = 20;
  private static final int labelHeightTall = 100; // used for lists, textareas
  private static final int labelHeightVeryTall = 100; // used for images
  private static final int labelWidth = 200;

  /** component dimension default*/
  protected static final Dimension labelDim = new Dimension(labelWidth, labelHeight);
  /** component dimension for lists, text areas */
  protected static final Dimension labelDimTall = new Dimension(labelWidth, labelHeightTall);
  /** component dimension for images */
  protected static final Dimension labelDimVeryTall
      = new Dimension(labelWidth, labelHeightVeryTall);

  private static final int ssHeight = 20;
  private static final int ssHeightTall = 100; // used for lists, textareas
  private static final int ssHeightVeryTall = 200; // used for images
  private static final int ssWidth = 240;

  /** component dimension default*/
  protected static final Dimension ssDim = new Dimension(ssWidth, ssHeight);
  /** component dimension for lists, text areas */
  protected static final Dimension ssDimTall = new Dimension(ssWidth, ssHeightTall);
  /** component dimension for images */
  protected static final Dimension ssDimVeryTall = new Dimension(ssWidth, ssHeightVeryTall);

  /** component dimension */
  protected static final int childScreenHeightTall = 800;
  /** component dimension */
  protected static final int childScreenWidth = 600;
  /** component dimension */
  protected static final int childScreenCount = 10;

  private Connection dbConnection = null;

  /**
   * buttons to launch code examples
   */
  private JButton btnExample1 = new JButton("Example1");
  private JButton btnExample2 = new JButton("Example2");
  private JButton btnExample3 = new JButton("Example3");
  private JButton btnExample4 = new JButton("Example4");
  private JButton btnExample4Advanced = new JButton("Example4 Advanced");
  // private JButton btnExample4UsingHelper = new JButton("Example4 Using Helper");
  private JButton btnExample5 = new JButton("Example5");
  private JButton btnExample6 = new JButton("Example6");
  private JButton btnExample7 = new JButton("Example7");
  // private JButton btnExample7UsingHelper = new JButton("Example7 Using Helper");
  private JButton btnTestBase = new JButton("Test Base Components");
  private JButton btnTestFormatted = new JButton("Test Formatted Components");
  private JButton btnTestGrid = new JButton("Test Grid Components");
  private JButton btnRowSetSource = new JButton("RowSet: XXXXXXXX");
  private ComboRowSetSource comboRowSetSource = new ComboRowSetSource();
  private JButton btnLogMan = new JButton("Manage Logging");
  private JButton btnValidationLog = new JButton("Validation Events");

  /** Logger */
  private static final Logger logger = JStuff.getLogger();

  static DatabaseMetaData dbMeta;

  /**
   * Constructor for MainClass
   */
  @SuppressWarnings({"LeakingThisInConstructor", "OverridableMethodCallInConstructor", "UseOfSystemOutOrSystemErr"})
  public MainClass() {
    // Setup window
    super(frameTitle());
    setSize(300, 300);
    setDefaultCloseOperation(EXIT_ON_CLOSE);
    addWindowListener(new WindowAdapter() {
      @Override
      public void windowClosing(WindowEvent e) {
        DemoUtil.logConnectionUsage();
      }
    });

    // Echo working directory
    logger.log(INFO, () -> sf("Working Directory = %s", System.getProperty("user.dir")));

    // The database was set up in main, before the window opens.
    dbConnection = databaseSetup.getConnection();

    try {
      dbMeta = dbConnection.getMetaData();
      System.err.printf(
          "Database product '%s', version '%s', MajMin '%s'\n", dbMeta.getDatabaseProductName(),
          dbMeta.getDatabaseProductVersion(),
          "" + dbMeta.getDatabaseMajorVersion() + ":" + dbMeta.getDatabaseMinorVersion());
    } catch (SQLException ex) {
      logger.log(Level.ERROR, "Reading the database metadata", ex);
    }

    // Add action listeners for buttons
    // TODO: can share listener OR add arg that can be switched on.
    btnExample1.addActionListener(new MyButtonListener());
    btnExample2.addActionListener(new MyButtonListener());
    btnExample3.addActionListener(new MyButtonListener());
    btnExample4.addActionListener(new MyButtonListener());
    btnExample4Advanced.addActionListener(new MyButtonListener());
    //btnExample4UsingHelper.addActionListener(new MyButtonListener());
    btnExample5.addActionListener(new MyButtonListener());
    btnExample6.addActionListener(new MyButtonListener());
    btnExample7.addActionListener(new MyButtonListener());
    //btnExample7UsingHelper.addActionListener(new MyButtonListener());
    btnTestBase.addActionListener(new MyButtonListener());
    btnTestGrid.addActionListener(new MyButtonListener());
    btnTestFormatted.addActionListener(new MyButtonListener());
    btnRowSetSource.addMouseListener(new RowSetSourceMouseListener());
    btnValidationLog.addActionListener(e -> ValidationEventLog.showLog(this));

    // Set button dimensions
    btnExample1.setPreferredSize(buttonDim);
    btnExample2.setPreferredSize(buttonDim);
    btnExample3.setPreferredSize(buttonDim);
    btnExample4.setPreferredSize(buttonDim);
    btnExample4Advanced.setPreferredSize(buttonDim);
    //btnExample4UsingHelper.setPreferredSize(buttonDim);
    btnExample5.setPreferredSize(buttonDim);
    btnExample6.setPreferredSize(buttonDim);
    btnExample7.setPreferredSize(buttonDim);
    //btnExample7UsingHelper.setPreferredSize(buttonDim);
    btnTestBase.setPreferredSize(buttonDim);
    btnTestGrid.setPreferredSize(buttonDim);
    btnTestFormatted.setPreferredSize(buttonDim);
    btnRowSetSource.setPreferredSize(buttonDim);
    btnLogMan.setPreferredSize(buttonDim);
    btnValidationLog.setPreferredSize(buttonDim);

    // Layout buttons
    getContentPane().setLayout(new BoxLayout(getContentPane(), BoxLayout.Y_AXIS));
    if (runningOnDbSupportBase())
      getContentPane().add(dbSupportBaseWarning());
    getContentPane().add(btnExample1);
    getContentPane().add(btnExample2);
    getContentPane().add(btnExample3);
    getContentPane().add(btnExample4);
    getContentPane().add(btnExample4Advanced);
    //getContentPane().add(btnExample4UsingHelper);
    getContentPane().add(btnExample5);
    getContentPane().add(btnExample6);
    getContentPane().add(btnExample7);
    //getContentPane().add(btnExample7UsingHelper);
    getContentPane().add(btnTestBase);
    // getContentPane().add(this.btnTestGrid);
    getContentPane().add(btnTestFormatted);
    getContentPane().add(btnRowSetSource);
    getContentPane().add(btnValidationLog);
    if (DemoUtil.isUtilLogging()) {
      btnLogMan.setAction(DemoUtil.getLogManAction());
      getContentPane().add(btnLogMan);
    }

    // Display screen
    setVisible(true);
    pack();
    Screens.translateToPrefScreen(this);
  }

  /*
   * defaults for optional command line arguments
   */
  private static boolean verbose = false;
  private static boolean dump = false;
  private static boolean no_load_images = false;
  private static boolean no_initialize_db = false;
  // private static boolean readme = false;
  private static String dbname = null;
  private static String schemaFile = null;
  private static boolean allowDbSupportBase = false;
  private static String laf = null;
  private static String propertyFile = null;
  private static List<String> laflist = new ArrayList<>();
  private static List<String> userSqlFiles = new ArrayList<>();
  /** The dataset to load; see DemoDataset. "" is the files at the top of the resources. */
  private static String dataset = DemoDataset.UNNAMED;
  private static boolean datasetList = false;
  private static boolean datasetCheck = false;
  /**
   * How database text that may be HTML is shown; a name from DemoRules.
   * Null: the library's defaults, by component type. Otherwise the SsHtml
   * is set in Globals, which overrides the default for every component.
   */
  private static String rules = null;
  private static boolean rulesList = false;

  private static DemoDatabase databaseSetup = null;

  /* long option ids, they are not characters */
  private static final int OPT_STYLE = 1000;
  private static final int OPT_DATASET = 1001;
  private static final int OPT_DATASET_LIST = 1002;
  private static final int OPT_DATASET_CHECK = 1003;
  private static final int OPT_RULES = 1004;
  private static final int OPT_RULES_LIST = 1005;
  private static final int OPT_SCHEMA = 1006;
  private static final int OPT_ALLOW_DBSUPPORT_BASE = 1007;
  private static final int OPT_LAF = 1008;

  private static String cmdName = "SeeSawDemo";

  @SuppressWarnings({"ResultOfMethodCallIgnored", "UseOfSystemOutOrSystemErr"})
  private static void usage() {
    // TODO: specify don't load images
    String usage = """

        Run the SeeSaw demo. With no options/args use the self contained
        in memory H2 database.

        CMD_NAME [-h] [-v] [-d] [-n] [-i] [-p fname] [-s sql]* [server]

            -h             help
            --laf=name     Where "name" is the first chars of a L&F name; one of:
                           LAF1
            --style=[SV|BG|BORDER]         BORDER is the default
                           SeeSaw gives visual indication of input field state;
                           there are three decorator styles currently supported.
                           SV is the SimpleValidation framework.
            --dataset=name the dataset of data files to load; the default is
                           the unnamed dataset, the files at the top of the
                           resources. Files a dataset lacks come from there.
            --dataset-list list the datasets with their descriptions, exit
            --dataset-check
                           for each dataset, list the files it has and the
                           files that come from the unnamed dataset, exit
            --rules=name   how database text that may be html is shown, for
                           every component; without it the library's
                           defaults, by component type, are used. PASS shows
                           all html as Swing does, which may fetch URLs.
                           See DemoRules.
            --rules-list   list the names for --rules, exit
            --schema=file  with -p, for a database the demo doesn't know: run
                           this schema, then load the data as usual. Start
                           from "-d <closest server>" and edit its schema.
            --allow-dbsupport-base
                           run even when there is no DbSupport for the
                           database, at your own risk; see the warning
            -v             verbose; output initialization sql as executed
            -d             write the sql scripts in the current directory,
                           exit: dump.<server>.schema.sql, then one INSERT
                           script per group of tables; H2 if no server
            -n             do NOT initialize database, just run demo
            -i             do NOT load images
            -p fname       connection properties file: url, user,
                           connection.<name> for driver properties; see
                           PROPS_README
                           The password comes from SEESAW_DB_PASSWORD, or a
                           prompt; never from the file.
            -s sqlScript   sql file to initialize database, multiple OK;
                           instead of the demo's schema and data

        server is one of SERVERS; the default is h2.
        hsqldb and derby are embedded, like h2: no setup. The others connect
        to database and user seesaw_demo on localhost, unless -p is given.
        With -p and no server, the server comes from the connection.
        After the data is loaded, the images are loaded, unless '-i'.
        Use '-n -p props' to run demo with a previously initialized database.
        '--dataset' can not be used with '-s'.
        See README

        Examples: SeeSawDemo is typically run with a maven command
            mvn exec:exec -Dargs="hsqldb"           # embedded HSQLDB
            mvn -Pmariadb exec:exec -Dargs="mariadb" # MariaDB on localhost
            mvn exec:exec -Dargs="-d postgresql"    # write sql for PostgreSQL
            mvn exec:exec -Dargs="-p db.props --schema=my.schema.sql"

        """;
    usage = usage.replace("CMD_NAME", cmdName).replace("SERVERS", DbServer.names())
        .replace("PROPS_README", DemoSetupException.PROPS_README)
        .replace("See README", "See " + DemoSetupException.README)
        .replace("LAF1", String.join(", ", laflist));
    System.err.println(usage);
    System.exit(1);
  }

  /** @return true if the demo's main database is H2, as for the table-loop buttons */
  static boolean mainServerIsH2() {
    return databaseSetup == null || databaseSetup.getServer() == DbServer.H2;
  }

  /** @return the main database's server name, for messages */
  static String mainServerName() {
    DbServer server = databaseSetup == null ? null : databaseSetup.getServer();
    return server != null ? server.cmdName() : "an unknown database";
  }

  private static String frameTitle() {
    DemoDataset ds = databaseSetup == null ? null : databaseSetup.options.dataset();
    String title = ds == null || ds.isUnnamed() ? "SeeSaw Demo" : "SeeSaw Demo [" + ds.name() + "]";
    if (databaseSetup != null) {
      DbServer server = databaseSetup.getServer();
      if (server != null && server != DbServer.H2)
        title += " " + server.cmdName();
    }
    return title(title);
  }

  /** @return true if the demo runs on DbSupportBase (--allow-dbsupport-base) */
  static boolean runningOnDbSupportBase() {
    return databaseSetup != null && DemoDbSupport.isBase(databaseSetup.getDbSupport());
  }

  /**
   * The title for a demo window. On DbSupportBase it starts with
   * "[DbSupportBase] ", first so that a narrow window doesn't cut it off.
   * @param title the window's own title
   * @return the title to use
   */
  static String title(String title) {
    return runningOnDbSupportBase() ? "[DbSupportBase] " + title : title;
  }

  /**
   * A warning strip for the top of the main window when running on
   * DbSupportBase; the title alone is easy to miss.
   * @return the warning
   */
  // The html width: Swing renders a CSS px about 4/3 of a pixel, so 3/4 of
  // the button width less the border keeps the strip as wide as the buttons.
  private static JComponent dbSupportBaseWarning() {
    String product;
    try {
      product = databaseSetup.getConnection().getMetaData().getDatabaseProductName();
    } catch (SQLException ex) {
      product = mainServerName();
    }
    JLabel label = new JLabel(sf("""
        <html><div style='width:%dpx'><b>No DbSupport for %s.</b><br>
        Running on DbSupportBase: row numbers, rounding and dates may be wrong.
        </div></html>""", (buttonWidth - 16) * 3 / 4, escapeHtml(product)));
    label.setToolTipText("<html><pre>" + escapeHtml(DemoDbSupport.RISKS) + "\n\nSee "
        + DemoDbSupport.DBSUPPORT_README + "</pre></html>");
    label.setOpaque(true);
    label.setBackground(new Color(0xFF, 0xF0, 0xB0));
    label.setForeground(Color.BLACK);
    label.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(new Color(0xC0, 0x30, 0x00), 2),
        BorderFactory.createEmptyBorder(4, 6, 4, 6)));
    label.setAlignmentX(Component.LEFT_ALIGNMENT);
    return label;
  }

  private static String escapeHtml(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  /** For --dataset-list. */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  private static void printDatasets() {
    for (DemoDataset ds : DemoDataset.available()) {
      System.out.printf("%-20s %s\n", ds.isUnnamed() ? "\"\"" : ds.name(), ds.description());
    }
  }

  /** For --dataset-check. */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  private static void checkDatasets() {
    for (DemoDataset ds : DemoDataset.available()) {
      if (ds.isUnnamed())
        continue;
      System.out.printf("%s: %s\n", ds.name(), ds.description());
      List<String> own = new ArrayList<>();
      List<String> fallback = new ArrayList<>();
      for (DemoScript script : DemoScript.values()) {
        if (script == DemoScript.DEBUG)
          continue;
        (ds.hasOwn(script) ? own : fallback).add(script.fileName());
      }
      System.out.printf("    own:      %s\n", String.join(" ", own));
      System.out.printf("    fallback: %s\n", String.join(" ", fallback));
    }
  }

  /**
   * Report the files that a named dataset lacks, which come from the unnamed
   * dataset. They are logged, and also shown in a dialog, since a log line
   * is easy to miss; with -d, or without a display, they go to stderr.
   * @return false if the user canceled
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  private static boolean confirmFallbacks(DemoDataset ds, List<String> fallbacks,
                                          boolean dump) {
    if (ds.isUnnamed() || fallbacks.isEmpty())
      return true;
    for (String fileName : fallbacks) {
      logger.log(WARNING, () -> sf("Dataset %s has no '%s'; using the unnamed dataset's",
                                   ds.name(), fileName));
    }
    StringBuilder sb = new StringBuilder();
    sb.append(sf("Dataset '%s' does not have these files;\n", ds.name()))
        .append("the files of the unnamed dataset are used instead:\n\n");
    for (String fileName : fallbacks) {
      sb.append("    ").append(fileName).append('\n');
    }
    if (dump || GraphicsEnvironment.isHeadless()) {
      System.err.println(sb);
      return true;
    }
    sb.append("\nOK to continue, Cancel to exit.");
    int[] answer = new int[1];
    try {
      SwingUtilities.invokeAndWait(() -> answer[0] = JOptionPane.showConfirmDialog(
          null, sb.toString(), "SeeSaw Demo: dataset " + ds.name(),
          JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE));
    } catch (InterruptedException | InvocationTargetException ex) {
      logger.log(Level.ERROR, "Dataset fallback dialog", ex);
      return true;
    }
    return answer[0] == JOptionPane.OK_OPTION;
  }

  private static void setDecoratorStyle(Decorator.DecoratorStyle style) {
    Globals.setOption(Decorator.DecoratorStyle.class, style);
  }

  /**
   * Main method for SeeSaw samples/demo
   * <p>
   *
   * @param _args - optional command line arguments, which are ignored by this
   *              program
   */
  @SuppressWarnings("UseOfSystemOutOrSystemErr")
  public static void main(String[] _args) {
    UIManager.installLookAndFeel("Light", FlatLightLaf.class.getName());
    UIManager.installLookAndFeel("Dark", FlatDarkLaf.class.getName());
    UIManager.installLookAndFeel("IntelliJ", FlatIntelliJLaf.class.getName());
    UIManager.installLookAndFeel("Darcula", FlatDarculaLaf.class.getName());
    for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
      laflist.add(info.getName());
    }
    logger.log(INFO, () -> sf("Available L&F: %s\n", laflist));
    //System.out.printf("Available L&F: %s\n", laflist);
    configureJavaUtilLogger();
    Screens.setPrefScreen("SEESAW_PREFERRED_SCREEN");

    Globals.setOption(LoadDemoImages.class, new LoadDemoImages(){});
    Globals.setOption(H2Trace.class, new H2Trace());

    // To allow forcing baseValidate() and componentValidate() errors.
    if(Boolean.FALSE) Globals.setOption(SsTextField.DebugBaseComponentValidate.class,
                                        new SsTextField.DebugBaseComponentValidate() {});
    // disable simplevalidation border
    if(Boolean.FALSE) Globals.setOption(SVUtils.SimpleValidationBorderEnable.class,
                                        new SVUtils.SimpleValidationBorderEnable(false));

    // Override the library's html defaults for every component; null keeps them.
    // After options processed: Globals.setOption(SsHtml.class, DemoRules.get(rules)),
    // html handling for demo:  "PASS", "PLAIN", "INLINE", "MULTILINE",
    //                          "BROAD", "IMG", "INLINE-TEXT"
    if(Boolean.FALSE) rules = "MULTILINE";
    if(Boolean.FALSE) rules = "PLAIN-TEXT";
    // Specify which dataset to use for this run. Points to scripts to load database.
    // html data: "", "html-inline", "html-multiline", "html-restricted"
    if(Boolean.FALSE) dataset = "html-multiline";

    //
    // Pick decorator style, BORDER is default
    // May be overriden by command line option: --style=[SV|BG|BORDER]
    //
    if(Boolean.FALSE)setDecoratorStyle(SVUtils.SIMPLE_VALIDATION);
    if(Boolean.FALSE)setDecoratorStyle(Decorator.DecoratorStyle.BACKGROUND);

    if(Boolean.FALSE) Globals.setOption(H2Trace.class,
                                        new H2Trace(";TRACE_LEVEL_SYSTEM_OUT=3"));
    if(Boolean.FALSE) Globals.setOption(SsUtils.DebugRowSetListenerFlag.class,
                                        new SsUtils.DebugRowSetListenerFlag());
    // For debug, enable this to force CachedRowSet conflict
    if(Boolean.FALSE) Globals.setOption(ForceConflict.class,
                                        new ForceConflict(1));

    // SELECT VALUE FROM INFORMATION_SCHEMA.SETTINGS WHERE NAME = 'info.VERSION';
    // fixed in H2 Version 2.3.230 (2024-07-15)
    // Globals.setOption(H2Workaround.class, new H2Workaround());


    SeeSaw.init();


    boolean some_error = false;
    System.err.printf("java:%s vm:%s date:%s os:%s\n", System.getProperty("java.version"),
                      System.getProperty("java.vm.version"),
                      System.getProperty("java.version.date"), System.getProperty("os.name"));
    System.err.printf("SeeSaw: %s\n", Version.get().toString());

    try {
      for (SyncProvider sp : Collections.list(SyncFactory.getRegisteredProviders())) {
        Class<?> c = sp.getClass();
        System.err.printf("SyncProvider: %s\n", c.getName());
        for (Class<?> iface : c.getInterfaces()) {
          System.err.println("    " + iface.getName());
        }
      }
    } catch (SyncFactoryException ex) {
      logger.log(DEBUG, "SyncFactory.getRegisteredProviders()", ex);
    }


    // longopts.add(new LongOpt("help", LongOpt.NO_ARGUMENT, null, 'h'));
    // longopts.add(new LongOpt("outputdir", LongOpt.REQUIRED_ARGUMENT, sb, 'o'));
    // longopts.add(new LongOpt("maximum", LongOpt.OPTIONAL_ARGUMENT, null, 2));

    ArrayList<LongOpt> longopts = new ArrayList<>();
    longopts.add(new LongOpt("style", LongOpt.REQUIRED_ARGUMENT, null, OPT_STYLE));
    longopts.add(new LongOpt("dataset", LongOpt.REQUIRED_ARGUMENT, null, OPT_DATASET));
    longopts.add(new LongOpt("dataset-list", LongOpt.NO_ARGUMENT, null, OPT_DATASET_LIST));
    longopts.add(new LongOpt("dataset-check", LongOpt.NO_ARGUMENT, null, OPT_DATASET_CHECK));
    longopts.add(new LongOpt("rules", LongOpt.REQUIRED_ARGUMENT, null, OPT_RULES));
    longopts.add(new LongOpt("rules-list", LongOpt.NO_ARGUMENT, null, OPT_RULES_LIST));
    longopts.add(new LongOpt("schema", LongOpt.REQUIRED_ARGUMENT, null, OPT_SCHEMA));
    longopts.add(new LongOpt("allow-dbsupport-base", LongOpt.NO_ARGUMENT, null,
                             OPT_ALLOW_DBSUPPORT_BASE));
    longopts.add(new LongOpt("laf", LongOpt.REQUIRED_ARGUMENT, null, OPT_LAF));
    Getopt g = new Getopt(cmdName, _args, "hvdinrp:s:", longopts.toArray(LongOpt[]::new));

    String decoStyleString = null;
    boolean datasetSpecified = false;
    Decorator.DecoratorStyle decoStyle = null;
    int c;
    while ((c = g.getopt()) != -1) {
      switch (c) {
        case OPT_STYLE: decoStyleString = g.getOptarg(); break;
        case OPT_DATASET: dataset = g.getOptarg(); datasetSpecified = true; break;
        case OPT_DATASET_LIST: datasetList = true; break;
        case OPT_DATASET_CHECK: datasetCheck = true; break;
        case OPT_RULES: rules = g.getOptarg(); break;
        case OPT_RULES_LIST: rulesList = true; break;
        case OPT_SCHEMA: schemaFile = g.getOptarg(); break;
        case OPT_ALLOW_DBSUPPORT_BASE: allowDbSupportBase = true; break;
        case OPT_LAF: laf = g.getOptarg(); break;
        case 'v': verbose = true; break;
        case 'd': dump = true; break;
        case 'n': no_initialize_db = true; break;
        case 'i': no_load_images = true; break;
        // case 'r': readme = true; break;
        case 'p': propertyFile = g.getOptarg(); break;
        case 's': userSqlFiles.add(g.getOptarg()); break;
        case '?':
        case 'h':
        default: // TODO: not sure if default is OK here meaning all other characters indicate an
          // error??
          some_error = true;
          break; // getopt() already printed an error
      }
      if (decoStyleString != null) {
        decoStyle = switch(decoStyleString) {
          case "BORDER" -> Decorator.DecoratorStyle.BORDER;
          case "BG" -> Decorator.DecoratorStyle.BACKGROUND;
          case "SV" -> SVUtils.SIMPLE_VALIDATION;
          default -> {
            System.err.printf("Unknown style option value '%s'\n", decoStyleString);
            yield null;
          }
        };
      }
    }

    if (laf != null) {
      try {
        List<LookAndFeelInfo> l = Arrays.stream(UIManager.getInstalledLookAndFeels())
            .filter(info -> info.getName().toLowerCase().startsWith(laf.toLowerCase()))
            .toList();
        if (l.size() == 1) {
          UIManager.setLookAndFeel(l.get(0).getClassName());
        } else {
          if (l.isEmpty()) {
            logger.log(Level.ERROR, () -> sf("Unknown L&F: %s.", laf));
          }
          if (l.size() > 1) {
            logger.log(Level.ERROR, () -> sf("Ambiguous L&F: %s matches %s.", laf,
                       String.join(", ", l.stream().map(info -> info.getName()).toList())));
          }
        }
      } catch(ClassNotFoundException | InstantiationException | IllegalAccessException
          | UnsupportedLookAndFeelException ex) {
        // Should be impossible.
        logger.log(Level.ERROR, ex);
        some_error = true;
      }
      logger.log(INFO, () -> sf("Using L&F: %s", UIManager.getLookAndFeel().getName()));
    }

    // if (longo != null)
    //   System.err.printf("*** longopt: '%s'\n", longo);

    if (decoStyle != null)
      setDecoratorStyle(decoStyle);

    if (verbose) {
      StringBuilder sb = new StringBuilder();
      sb.setLength(0);
      sb.append('\n').append(cmdName);
      for (String arg : _args) {
        sb.append(' ').append(arg);
      }
      System.err.println(sb.toString());
    }

    if (some_error) {
      usage();
    }

    if (datasetList) {
      printDatasets();
      System.exit(0);
    }
    if (datasetCheck) {
      checkDatasets();
      System.exit(0);
    }
    if (rulesList) {
      System.out.println(String.join(" ", DemoRules.names()));
      System.exit(0);
    }

    // if (readme) {
    // return;
    // }

    boolean databaseServerSpecified = false;

    int i = g.getOptind();
    if (i != _args.length) {
      // There are positional arguemnts. Can only be one.
      if (i + 1 != _args.length) {
        usage();
      }
      dbname = _args[i];
      databaseServerSpecified = true;
    }

    boolean useInternalSql = userSqlFiles.isEmpty();

    if (!useInternalSql) {
      if (propertyFile == null) {
        System.err.println("-p required if -s is used. Exiting.");
        some_error = true;
      } else {
        // there's both a property file and sql files
        if (databaseServerSpecified) {
          System.err.println("-s not allowed if database specified. Exiting.");
          some_error = true;
        }
      }
      if (dump) {
        System.err.println("-d not allowed when -s is used. Exiting.");
        some_error = true;
      }
      if (datasetSpecified && !dataset.isEmpty()) {
        System.err.println("--dataset not allowed when -s is used. Exiting.");
        some_error = true;
      }
      if (schemaFile != null) {
        System.err.println("--schema not allowed when -s is used. Exiting.");
        some_error = true;
      }
    }
    if (schemaFile != null && propertyFile == null) {
      System.err.println("--schema needs -p, the database to run it on. Exiting.");
      some_error = true;
    }
    if (schemaFile != null && dump) {
      System.err.println("--schema not allowed with -d. Exiting.");
      some_error = true;
    }

    DemoDataset demoDataset = null;
    try {
      demoDataset = DemoDataset.of(dataset);
    } catch (IllegalArgumentException ex) {
      System.err.printf("%s. Known datasets: %s. Exiting.\n", ex.getMessage(),
                        DemoDataset.available().stream().filter(d -> !d.isUnnamed())
                            .map(DemoDataset::name).toList());
      some_error = true;
    }

    SsHtml ssHtml = null;
    try {
      if (rules != null)
        ssHtml = DemoRules.get(rules);
    } catch (IllegalArgumentException ex) {
      System.err.println(ex.getMessage() + ". Exiting.");
      some_error = true;
    }

    DbServer server = null;
    if (dbname != null) {
      server = DbServer.forName(dbname).orElse(null);
      if (server == null) {
        // E1
        System.err.printf("Unknown database server '%s'. Known: %s.\n", dbname,
                          DbServer.names());
        usage();
      }
    } else if (propertyFile == null || dump) {
      server = DbServer.H2;
    }

    if (some_error) {
      System.exit(1);
    }
    assert demoDataset != null;

    if (ssHtml == null) {
      System.err.println("Rules: the library's defaults, by component type");
    } else {
      // An override of the library's defaults, for every component.
      Globals.setOption(SsHtml.class, ssHtml);
      System.err.printf("Rules: %s, SsHtml: %s, for every component\n",
                        rules, ssHtml.getName());
    }
    if (SsHtml.pass().equals(ssHtml)) {
      System.err.println("""
          WARNING: --rules=PASS shows database html as Swing does. Html from the
          html-restricted dataset fetches URLs, and two of its records make
          Swing throw or overflow the stack.""");
    }

    DemoOptions options = new DemoOptions(verbose, dump, no_load_images, no_initialize_db,
                                          propertyFile, userSqlFiles, demoDataset,
                                          server, schemaFile, allowDbSupportBase);
    databaseSetup = new DemoDatabase(options);

    List<String> fallbacks = demoDataset.fallbacks(databaseSetup.demoScripts());
    if (!confirmFallbacks(demoDataset, fallbacks, dump)) {
      System.err.println("Canceled. Exiting.");
      System.exit(0);
    }

    try {
      if (dump) {
        databaseSetup.dump();
        return;
      }
      // Connect and load before the window opens; a problem stops the demo.
      databaseSetup.run();
    } catch (DemoSetupException ex) {
      // Already logged and printed.
      System.err.println("Exiting.");
      System.exit(1);
    }

    // create application screen
    SwingUtilities.invokeLater(() -> new MainClass());
  }
} // end public class MainClass extends JFrame {
// vi: sw=2 ts=8
