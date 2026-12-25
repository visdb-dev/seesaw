# ReadMe file for the SeeSaw DEMO

## DESCRIPTION

SeeSaw is an open source Java toolkit containing data-aware replacements for many of the standard Java Swing components. The seesaw-demo project contains sample/demo source code that uses the SeeSaw library.

By default, the sample/demo programs provided with SeeSaw utilize the h2 database, which is run in memory. The sample database is based on the suppliers-and-parts database referenced in the classic database textbook, "An Introduction to Database Systems," by C. J. Date.

You can view the [aggregated SeeSaw javadoc](https://github.com/visdb-dev/seesaw).

For questions regarding SeeSaw, send an email to: visdb@visdb.dev

## EXECUTION

The SeeSaw samples/demo requires Java 17 or later. The simplest way to run the demo is described on
the [main project's page](https://github.com/visdb-dev/seesaw) README. Essentially you download a
pom.xml into an empty directory and run some maven commands that execute the demo from artifacts
in the local maven repository. The repository does not need to be cloned.

The seesaw-demo uses an in-memory H2 database by default, but can be run using other databases with some effort. See [Running on other databases](#running-on-other-databases) at the end of this document.

Note that the default screen for placement of the demo can be specified using the environment variable: `SEESAW_PREFERRED_SCREEN`. For example, in a dual monitor Linux environment, you can type `export SEESAW_PREFERRED_SCREEN=1` prior to running the demo, and the SeeSaw demo will appear on the right screen (presuming the left monitor is the default). If `SEESAW_PREFERRED_SCREEN` is not found, `JAVA_PREFERRED_SCREEN` is used. If neither environment variable is present, the java/jvm default is used. Screen feature provided by `com.raelity:raelity-lib`.

## COMPILATION

Although you can run the demo without cloning the repository, you can build it yourself.

The SeeSaw samples/demo requires Java 17 or later.

Git/Maven:
  `git clone https://github.com/visdb-dev/seesaw.git`

  After cloning, you can use an IDE, e.g. Eclipse or NetBeans, to compile/run.
  Or you can use mvn directly and then run as shown here. Note that compiled
  jar files will be in the ./target subdirectory. The library must be installed
  into the maven repository; the demo build looks there.
  
  To build the SeeSaw Library, contributed modules, the seesaw-demo and install their artifacts in the local maven repository:

    cd ./seesaw
    mvn clean install

  Now you can `cd seesaw-demo-runner` which has a single pom.xml that supports running the demo from the maven artifacts:

    cd seesaw-demo-runner
    mvn exec:exec

## CLASS DESCRIPTIONS

### (updating documentation in progress)

### MainClass

Brings up a window to select specific demos and options.
- Buttons to launch each of the SeeSaw example/demo screens.
- Combo for type/method for JdbcRowSet creation.
- If `java.util.logging` (`JUL`) is used, there is a button to bring up a dialog to examine and/or set logging levels.

### Example1

This example displays data from the supplier_data table. SSTextFields are used to display supplier id, name, city, and status.

Record navigation is handled with a SSDataNavigator.

### Example2

This example displays data from the supplier_data table. SSTextFields are used to display supplier id, name, and city. SSComboBox is used to display status.

Record navigation is handled with a SSDataNavigator.

### Example3

This example displays data from the supplier_part_data table. SSTextFields are used to display supplier-part id and quantity. SSDBComboBoxes are used to display supplier name and part name based on queries against the supplier_data and part_data tables.

Record navigation is handled with a SSDataNavigator.

### Example4

This example displays data from the part_data table. SSTextFields are used to display part id, name, weight, and city. SSComboBox is used to display color.

Record navigation can be handled with a SSDataNavigator or with a SSDBComboBox.

Since the navigation can take place by multiple methods, the navigation controls have to be synchronized. This is accomplished with the SSSyncManager.

### Example4 Advanced

Extension of Example4, showing:
1. Custom handling of a missing Option (Red) in the Color SSComboBox.
2. Use of InputMap/ActionMap for custom key and extra button handling with F3-F11 mnemonics corresponding to the buttons on Navigator.
3. Use of InputMap/ActionMap to add "extra" First and Last record navigation buttons at the bottom of the screen.

### Example4 Using Helper

Same as Example4, but built by extending the SSFormViewScreenHelper helper class to organize construction.

### Example5

This example demonstrates the use of an SSDataGrid to display a tabular view of the part_data table.

For an editable table, users can delete rows by selecting the row to be deleted and pressing Ctrl-X. By default, a confirmation message is displayed before deletion.

### Example6

This example is similar to Example5, demonstrating the use of an SSDataGrid to display a tabular view of the part_data table. It adds a ComboRenderer for the color column.

### Example7

This example demonstrates the use of an SSDataGrid to display a tabular view of the supplier_part_data table.

It adds a ComboRenderer with a lookup to the supplier_data table for the supplier name, and adds a DateRenderer for the ship date column.

### Example7 Using Helper

Same as Example7, but built by extending the SSDataGridScreenHelper helper class to organize construction.

### Test Base Components

This example demonstrates all of the Base SeeSaw Components except for the SSDataGrid.

There is a separate example screen to demonstrate the Formatted SeeSaw Components.

### Test Formatted Components

This example demonstrates all of the Formatted SeeSaw Components.

There is a separate example screen to demonstrate the Base SeeSaw Components.

## DATASETS AND HTML RULES

The sql scripts that load the demo database come in sets called datasets. With no option, the
demo loads the original scripts. Pick another dataset with `--dataset=NAME`:

    mvn exec:exec -Dargs="--dataset=html-multiline"

| Dataset | Contents |
| --- | --- |
| html-inline | Inline html (`Rules.INLINE`) in names, cities and labels. |
| html-multiline | html-inline plus multiline and block html (`Rules.MULTILINE`): br, p, pre, lists, tables, headings. |
| html-restricted | html-multiline plus html no built-in Rules allows: img, style, form, frameset, deep nesting. |

`--dataset-list` prints the datasets with their descriptions. `--dataset-check` shows, for each
dataset, which files the dataset has and which come from the unnamed dataset. A dataset's files
are in `src/main/resources/datasets/NAME/`, and the datasets are listed in
`src/main/resources/datasets/datasets.txt`. A file missing from a dataset falls back to the
unnamed dataset's file; before loading, the demo then shows a dialog, where Cancel exits.

A dataset is data only, CSV files that every server loads; see
[The data files](#the-data-files). `--dataset` can not be used with `-s`.

`--rules=NAME` picks how database text that may be html is shown, for every component: the
demo sets that SsHtml with `Globals.setOption`, which overrides the library's defaults. Without
`--rules` the library's defaults, by component type, are used (see
`LookupDefaults.getSsHtmlDefaults()`; today the MULTILINE checker for all). `--rules-list` prints
the names.

| Rules | Effect |
| --- | --- |
| PASS | no checking, html is shown as Swing does; for comparison only |
| PLAIN | html is never rendered |
| INLINE, MULTILINE, BROAD | the SsHtml Rules of that name |
| IMG | `Rules.MULTILINE` plus img with src, width and height |
| INLINE-TEXT | `Rules.INLINE`, refused html shown as text only |

Suggested runs:

    --dataset=html-inline --rules=INLINE          all html renders, on one line
    --dataset=html-multiline --rules=INLINE       multiline html is refused, shown literally
    --dataset=html-multiline --rules=MULTILINE    multiline html renders
    --dataset=html-restricted --rules=MULTILINE   img, style, form, deep nesting are refused
    --dataset=html-restricted --rules=IMG         the img in part 5 is fetched and shown

With `--rules=PASS`, html-restricted fetches URLs, and labels 10 and 11 break Swing.

## Running on other databases

The demo runs on H2 (the default), HSQLDB, Derby, MySQL, MariaDB and PostgreSQL. Name the server
as the last argument. Each server has its own schema, in `src/main/resources/schema/`; the data
is the same CSV files for all of them.

| Server | Argument | Runner profile | Setup |
| --- | --- | --- | --- |
| H2 | `h2`, or none | none | none, in memory |
| HSQLDB | `hsqldb` | none | none, in memory |
| Derby | `derby` | `-Pderby` | none, in memory |
| MySQL | `mysql` | `-Pmysql` | a server, see below |
| MariaDB | `mariadb` | `-Pmariadb` | a server, see below |
| PostgreSQL | `postgresql` | `-Ppostgresql` | a server, see below |

In `seesaw-demo-runner`:

    mvn exec:exec -Dargs="hsqldb"
    mvn -Pmariadb exec:exec -Dargs="mariadb"

A server's runner profile adds its JDBC driver. Derby's adds the DbSupport sample from
`contrib/dbsupport`, which is not on Maven Central, so first `mvn install` a seesaw checkout.

From a checkout, in `seesaw-demo`, the Derby sample and the embedded drivers are already on the
classpath: `mvn exec:exec -Dargs="hsqldb"`. A server's driver is added with
`-Dxcp=:/path/to/driver.jar`.

Run one demo per database. At startup the demo drops and reloads its tables, so a second copy
reloads them under the first. If another program holds a lock on a demo table (a second demo,
or an open transaction in a database tool), the setup statements give up after 30 seconds
with an error that says so.

### Servers

Without `-p`, the demo connects to the database `seesaw_demo` on `localhost`, at the driver's
default port, as the user `seesaw_demo`. The password comes from the environment variable
`SEESAW_DB_PASSWORD`, or the demo asks for it. To start a server in Docker:

    docker run -d --name demo-pg -e POSTGRES_DB=seesaw_demo -e POSTGRES_USER=seesaw_demo \
        -e POSTGRES_PASSWORD=demo -p 5432:5432 postgres:17
    docker run -d --name demo-mysql -e MYSQL_DATABASE=seesaw_demo -e MYSQL_USER=seesaw_demo \
        -e MYSQL_PASSWORD=demo -e MYSQL_ROOT_PASSWORD=root -p 3306:3306 mysql:8.4
    docker run -d --name demo-mariadb -e MARIADB_DATABASE=seesaw_demo -e MARIADB_USER=seesaw_demo \
        -e MARIADB_PASSWORD=demo -e MARIADB_ROOT_PASSWORD=root -p 3306:3306 mariadb:11.4
    export SEESAW_DB_PASSWORD=demo

The demo drops and creates its tables each time it starts, unless `-n`.

### A properties file

For another host, port, database or user, or for driver settings, give a connection
properties file with `-p`. It has the format the seesaw-tools use, explained in
[Connection properties file](../seesaw-tools/README.md#connection-properties-file): `url`,
`user`, and `connection.<name>` for a driver property. A password never goes in the file.

    url=jdbc:mariadb://dbhost:3307/demo
    user=me

    mvn -Pmariadb exec:exec -Dargs="-p mariadb.props mariadb"

With `-p` the server name is optional; the demo finds the server from the connection. If you
name one, it must be what the URL connects to.

### DbSupport

The demo uses the DbSupport an application would: `DbSupportFactory` picks the creator
registered for the database. They are built into SeeSaw, except Derby's: the demo registers the
contrib sample, which logs an `ERROR` at startup that edits can be lost, see
[contrib/dbsupport, Derby](../contrib/dbsupport/README.md#derby). If there is no DbSupport for the database,
for example because the Derby sample is not on the classpath, the demo stops and says what may go
wrong with the defaults of `DbSupportBase`. `--allow-dbsupport-base` runs anyway, with a warning,
a warning strip at the top of the main window, and `[DbSupportBase]` at the start of every
window's title. Without the sample, `cd seesaw-demo-runner; mvn exec:exec -Dargs=derby` shows
the stop, and adding `--allow-dbsupport-base` to the args shows the run.

### A database the demo doesn't know

Write the schema for the closest server, edit it, and run it with `--schema`:

    mvn exec:exec -Dargs="-d postgresql"
    # edit dump.postgresql.schema.sql, for example as cockroach.sql
    mvn exec:exec -Dxcp=:/path/to/driver.jar \
        -Dargs="-p cockroach.props --schema=cockroach.sql --allow-dbsupport-base"

The demo runs that schema and then loads the CSV data as usual; only the schema needs editing.
The comment at the top of each schema file explains the `-- seesaw-demo` lines in it: how to get
a new key from a sequence, and which errors to ignore while dropping the old tables.
`--allow-dbsupport-base` is needed when SeeSaw has no DbSupport for the database.

`-s` instead runs SQL scripts of your own, with nothing from the demo:

    mvn exec:exec -Dxcp=:/path/to/driver.jar -Dargs="-p db.props -s schema.sql -s data.sql"

### The data files

The data is CSV, one file per table, in two groups: `suppliers_and_parts/` and `components/`.
A comment table at the top of each file gives each column's name, generic type, whether it may be
NULL, and a note. An empty field is NULL and `""` is the empty string; an array is `"{1,2,3}"`,
and `{}` is empty; dates and times are ISO. The demo checks every file against its table before
it inserts anything. An array goes to an ARRAY column, or as the text `1,2,3` where the server
has no arrays (MySQL, MariaDB, Derby).

`-d server` writes SQL scripts that build the database by hand, in the current directory:
`dump.<server>.schema.sql`, then `dump.<server>.suppliers_and_parts.sql` and
`dump.<server>.components.sql` with INSERT statements; with `--dataset=NAME` the data scripts are
`dump.NAME.<server>.<group>.sql`. Run the schema first. For H2, `-d` also writes the script that
loads the images with `FILE_READ`.

### Derby on Java 17-20

Derby 10.17 needs a newer Java than 17; on JDK 17-20 its driver doesn't load, and
DriverManager only says "No suitable driver found". So a seesaw build on JDK 17-20 uses
Derby 10.16.1.1 instead (profile `derby-jdk17` in the top `pom.xml`), and
`seesaw-demo-runner` does the same. 10.16.1.1 has
[CVE-2022-46337](https://nvd.nist.gov/vuln/detail/CVE-2022-46337), an LDAP authentication
bypass; SeeSaw never uses Derby's LDAP authentication, and Derby 10.17 on JDK 21 has the fix.
The profile follows the JDK that runs Maven: `-Pderby-jdk17` forces 10.16.1.1 on any JDK, and
`-P'!derby-jdk17'` turns it off. If Derby still needs a newer Java than the one that runs it,
for example when Maven runs on JDK 21 but `java` on the `PATH` is 17, the demo stops with an `ERROR`
that says so.

### Errors

Every setup problem stops the demo before its window opens, with an `ERROR` in the log and on
stderr that says what to do. To see how a broken data file is reported, run from a checkout with
a test-only dataset, from `src/test/resources`: `test-broken-row` (a row the database refuses),
`test-broken-value` (a value that doesn't fit its column) or `test-broken-quote` (a malformed
file). The other files come from the unnamed dataset, so the fallback dialog shows first.

    cd seesaw-demo
    mvn exec:exec -Dxcp=:src/test/resources -Dargs="--dataset=test-broken-row hsqldb"
