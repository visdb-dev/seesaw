# seesaw-tools

Command line tools for SeeSaw's database support.

- **[DbSupportProbe](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/tools/dbsupport/probe/DbSupportProbe.html)** connects to a database, runs a fixed list of checks,
  and reports how the database differs from [`DbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html)'s defaults. It
  writes a Markdown report, a `facts.json` with every result, and a draft
  `DbSupport` class with only the overrides this database needs.
- **[DbSupportVerify](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/tools/dbsupport/verify/DbSupportVerify.html)** checks a `DbSupport`'s answers against a live
  database, and exits non-zero if any is wrong.

The tools run from a checkout; they aren't published to Maven Central.

## Build and run

Once, at the top of the checkout:

```bash
mvn install -DskipTests
```

Then run the tools from `seesaw-tools/work/`. Its `pom.xml` has one
profile per database, each adding that database's JDBC driver, so a normal
build never downloads a dozen drivers. Pass the tool's options in `args`:

```bash
cd seesaw-tools/work
mvn -q -Ph2 exec:exec@probe -Dargs="--help"
mvn -q -Ph2 exec:exec@verify -Dargs="--help"
```

The profiles are `h2`, `hsqldb`, `derby`, `sqlite`, `duckdb`,
`postgresql`, `mysql`, `mariadb`, `sqlserver`, `oracle` and `db2`. Each
driver's version is a property, so `-Dpostgresql.version=42.7.4` tries
another driver without editing the pom.

To run from an IDE instead, the main classes are
`dev.visdb.seesaw.tools.dbsupport.probe.DbSupportProbe` and
`dev.visdb.seesaw.tools.dbsupport.verify.DbSupportVerify`; put the JDBC driver
on the classpath, and add the VM option
`--add-exports java.sql.rowset/com.sun.rowset=ALL-UNNAMED` (check P3 builds a
JdbcRowSet from a connection with it; without it, that half of P3 reports
n/a).

## Derby on Java 17-20

Derby 10.17 needs a newer Java than 17; on JDK 17-20 its driver doesn't load, and
DriverManager only says "No suitable driver found". So a seesaw build on JDK 17-20 uses
Derby 10.16.1.1 instead (profile `derby-jdk17` in the top `pom.xml`), and
`seesaw-demo-runner` does the same. 10.16.1.1 has
[CVE-2022-46337](https://nvd.nist.gov/vuln/detail/CVE-2022-46337), an LDAP authentication
bypass; SeeSaw never uses Derby's LDAP authentication, and Derby 10.17 on JDK 21 has the fix.
The profile follows the JDK that runs Maven: `-Pderby-jdk17` forces 10.16.1.1 on any JDK, and
`-P'!derby-jdk17'` turns it off. If Derby still needs a newer Java than the one that runs it,
for example when Maven runs on JDK 21 but `java` on the `PATH` is 17, probe or verify stops with an `ERROR`
that says so.

## Options

| Option | |
|---|---|
| `-u`, `--url URL` | JDBC URL of the database |
| `-U`, `--user USER` | database user |
| `-p`, `--props FILE` | properties file with `url`, `user` and `connection.<name>` driver properties |
| `--no-password` | connect without a password and don't prompt (embedded databases) |
| `-o`, `--out DIR` | output directory; default `out/<id>-<date-time>` |
| `-c`, `--checks IDS` | run only these checks, such as `P1,P4`; P0 always runs |
| `-k`, `--keep` | leave the `SSPROBE_` tables in place after the run |
| `--no-setup` | use `SSPROBE_` tables that already exist; don't create or drop them |
| `--setup-only` | create and fill the tables, then exit and leave them |
| `--print-setup` | print the setup SQL for a DBA to run, then exit |
| `--db ID` | database id for `--print-setup` without a connection, such as `postgresql` |
| `--cleanup` | drop the `SSPROBE_` tables, then exit |
| `--save-to DIR` | also copy `facts.json` and `report.md` to `DIR/<id>/<db version>_<driver version>` |
| `-e`, `--emit-from DIR` | print overrides from every saved `.json` under `DIR`; no connection |
| `-m`, `--method NAME` | with `--emit-from`, only this `DbSupport` method |
| `-v`, `--verbose` | print every SQL statement |
| `-h`, `--help` | print the help |

### Connection properties file

The tools' `--props` file, and the demo's `-p` file, is a Java properties
file with these keys:

| Key | Value |
|-----|-------|
| `url` | the JDBC URL; required |
| `user` | the database user; without it there is no password either |
| `connection.<name>` | a driver connection property, passed to the driver as `<name>`; see [Driver settings](#driver-settings) |

```properties
url=jdbc:postgresql://localhost:5432/postgres
user=postgres
```

Any other key is ignored with a `WARNING` on stderr that names it, so a
typo such as `conection.x` shows. A key the driver doesn't know, after
`connection.`, goes to the driver as it is. When a key is absent, the
driver's defaults apply: the URL decides the host and port, and there are
no other driver properties.

The password comes from the environment variable `SEESAW_DB_PASSWORD`, or
the tool prompts for it. It is never an option, and a file with a
`password` or `connection.password` key is refused, so it doesn't end up
in shell history or a committed file. Keep properties files in `work/`,
where `*.properties` is ignored.

### Driver settings

Run the tools with the driver settings the application uses. A driver
connection property goes in the `--props` file with the prefix
`connection.`; the tool passes it to the driver, without the prefix, when
it connects (`connection.password` is refused, like `password`):

```properties
url=jdbc:oracle:thin:@//localhost:1521/FREEPDB1
user=system
connection.oracle.jdbc.J2EE13Compliant=true
```

A JDBC setting that the application gives as a system property goes in
`jvm.args`, which the work pom puts on the tool's command line:

```bash
mvn -q -Poracle exec:exec@verify -Djvm.args="-Doracle.jdbc.J2EE13Compliant=true" \
    -Dargs="--url jdbc:oracle:thin:@//localhost:1521/FREEPDB1 --user system"
```

P3 also builds a JdbcRowSet from the URL; the driver sees only the
system properties there, not the `connection.` ones.

## Setup: automatic, manual, or both

The probe works with its own tables, all named `SSPROBE_*`. Most hold one
column type each, so a type the database lacks (Oracle has no `TIME`) costs
one table and makes only its checks "not applicable".

- By default the probe drops any leftover `SSPROBE_` tables, creates
  them, runs the checks, and drops them. `--keep` leaves them.
- `--print-setup` prints the SQL, so a DBA can run it by hand. Where a
  type has another spelling (`DOUBLE PRECISION` or `DOUBLE`), the
  alternative is in a comment. Use `--db ID` to print it without a
  connection.
- `--no-setup` uses tables that already exist, for an account without
  CREATE rights.
- `--setup-only` creates and fills the tables, then exits and leaves them;
  later runs use them with `--no-setup`.
- `--cleanup` only drops the tables, after `--setup-only`, `--keep`, or a
  run that died.

| | Automatic | Manual (`--print-setup`, then `--no-setup`) |
|---|---|---|
| Effort | None | Run a script first |
| Privileges | CREATE and DROP | Read and write on existing tables |
| Column types | The probe tries each type's spellings and records which worked | The DBA writes them, and may pick other types than the probe expects |
| On a shared database | Leftover tables if the run dies; the `SSPROBE_` prefix and `--cleanup` limit it | The DBA controls it |
| Implicit commit | Oracle and MySQL commit on DDL; setup runs before any check | No issue |

Temporary tables aren't used: a JdbcRowSet built from a URL opens its own
connection and wouldn't see them.

## Example: H2

H2 is embedded, so there's nothing to set up:

```bash
cd seesaw-tools/work
mvn -q -Ph2 exec:exec@probe -Dargs="--url jdbc:h2:mem:probe --user sa --no-password"
```

The output names the directory it wrote, such as `out/h2-20261210-101500/`.

## Example: PostgreSQL in Docker

```bash
docker run -d --name ssprobe-pg -e POSTGRES_PASSWORD=probe -p 5432:5432 postgres:17
export SEESAW_DB_PASSWORD=probe
cd seesaw-tools/work
mvn -q -Ppostgresql exec:exec@probe \
    -Dargs="--url jdbc:postgresql://localhost:5432/postgres --user postgres"
docker rm -f ssprobe-pg
```

## What it writes

In the output directory:

- `report.md`: environment, what needs attention, a summary of the
  facts, the suggested overrides, and each check's facts with the SQL it tried and the errors it
  got (message, SQLState, vendor code). Ready to paste into an issue.
- `facts.json`: every result, machine readable, including facts no
  `DbSupport` method uses yet. The report and the draft code are made from
  it.
- `<Db>DbSupport.java`: a draft class with the overrides that differ from
  the defaults. A method marked TODO needs a person, for example a
  `parseDateTime` for text that isn't ISO; until it's written it throws,
  and so does the constructor (see [Writing the draft](#writing-the-draft)).
- `<Db>DbSupportCreator.java`: a draft creator, without
  `@ServiceProvider`; its javadoc shows the annotation to add.
- `snippets/<method>.java`: each override on its own.
- `probe.log`: every statement, each check's notes and attention items,
  and full stack traces.

Each check's status is "ran", "attention" (it ran and found something to
fix), "n/a" (the database can't run it, for example it has no ARRAY type)
or "error" (see `probe.log`). The console prints each attention item as
the check finds it, and a "Needs attention" list at the end that says
where to read more.

## The checks

Each check is a class in `dev.visdb.seesaw.tools.dbsupport.probe.checks`.
A check the database can't run reports "not applicable", never fails the
run. Fact ids never change meaning; a check that changes what it measures
uses a new id.

Each check has a version, recorded in `facts.json`. Whoever changes what a
check measures (new cases, new facts) bumps it. A saved result from an
older version still reads; `--emit-from` and the report say, for example,
"P2 from an older probe (v1, now v2); re-run to update". A result from
before versions counts as version 1.

| Id | Check | Feeds |
|---|---|---|
| P0 | Product, versions, driver, JDBC, identifier case, type names, which `DbSupport` the factory picks | report header, creator |
| P1 | Row number query: tries `ROWNUM()`, `ROWNUM`, `ROW_NUMBER() OVER ()`, `ROW_NUMBER() OVER (ORDER BY (SELECT NULL))` and a MySQL user variable, each numbering the rows in a subquery that selects `t.*`; keeps the first whose numbers are the rows' positions in the unordered `SELECT *`, on a plain table and on one with an index on NAME | `createRownumQuery` |
| P2 | Array element type, from the default, for INTEGER, VARCHAR(10), CHAR(5), DECIMAL(10,2) and TIMESTAMP arrays; an answer in the same family (the same Java class: any character type, DECIMAL or NUMERIC) counts as right | `resolveArrayElementType` |
| P3 | `rowSet.getStatement().getResultSet()` at each stage, from a connection and from the URL; whether JdbcRowSet works at all | `RowSetOps` |
| P4 | Fraction rounding of DECIMAL(5,2), TIME(1), TIMESTAMP(1); TIME(1) at 23:59:59.96 (clamps, rolls to 24:00:00, or errors); TIMESTAMP(1) carry into the next year | `fractionRounding`, `endOfDayRounding` |
| P5 | java.time with setObject and getObject | `supportsJavaTime` |
| P6 | getString text for DATE, TIME, TIMESTAMP, and whether ISO parsing reads it back | `parseDateTime` |
| P7 | Column metadata: JDBC type, precision, scale, classes; [`ColumnInfo`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/ColumnInfo.html) digits, including a DECFLOAT(10) where the database has one (10 significant digits, no integer or fraction limits); types outside the declared family; vendor classes from getObject (O2 candidates) | `columnType`, `columnInfo` |
| P8 | DATE range: year 1, 1500, 1582-10-10, 9999-12-31, 0000-00-00 | |
| P9 | Metadata honesty: `ownUpdatesAreVisible` and friends against what a result set shows | |
| P10 | Empty string as NULL, too long text, overflow, length in characters or bytes, BOOLEAN, updatable without a key, generated keys, case-insensitive `=`, row limit syntax | `emptyStringIsNull` |
| P11 | Changing rows through a result set, with auto-commit on: whether another connection sees an update, insert or delete at once; `getRow()` after another query on the connection; whether canceling an edit restores the row; whether the result set metadata's names lead to the primary key; where an inserted row appears | |

## Fixing what the probe finds

Each "Needs attention" item names one of the sections below. They say
what the finding means and where to look. **They are hints, not code to
copy**: type names, text formats and driver settings differ per database,
version and driver, and a fragment here shows the shape of a fix, not a
finished method. Base the code on your own `facts.json` and `report.md`,
then check it with [`--draft`](#writing-the-draft).

### Fix: Check errors

The check threw something it didn't expect. `probe.log` has the stack
trace. Run that check alone with `--checks P<n> --verbose` to see each
statement. A missing privilege or an unsupported statement is common; if
it looks like a probe bug, send the report.

### Fix: Row numbers

`createRownumQuery` numbers each row by its position in the *unordered*
main query, whatever the trailing ORDER BY; SyncManager uses that number
to find a row again. Number the rows in a subquery that selects every
column, `SELECT cols, rn FROM (SELECT t.*, <number> AS rn FROM table t) q
ORDER BY ...`: a query that selects only indexed columns, such as a combo
box's key and name, may be read from the index, in the index's order,
while the main query reads the table. The probe's forms and the built-in
classes do this. P1 tried several forms; "SQL tried" shows, for each,
which number each ID got. If the database has another way to number rows
in their unordered order, use it. If it has none, the method returns null;
see its javadoc for what that means.

### Fix: Unordered order

Two runs of the same unordered SELECT returned the rows in different
orders, so a row number doesn't stay with its row. No `DbSupport` method
can fix this. Send the report.

### Fix: Array element type

`resolveArrayElementType` gets an ARRAY column's metadata and returns the
JDBC type of its elements. `facts.json` has, under `array.intarr`,
`array.vcarr`, `array.chararr`, `array.decarr` and `array.tsarr`, the
`getColumnTypeName` the driver gave for each array, what the default made
of it, and whether that's right (`ok`). The default already drops a size or
precision and the usual array markers (" ARRAY", "[]", a leading "_",
"ARRAY(...)") and looks the name up in SeeSaw's table of type names, so
often the only problem is a name the table doesn't have. Then send the
report: adding the name to SeeSaw fixes it for everyone. Otherwise write
the mapping in an override: find the element's name in the type name,
drop any length or precision, and map it to a `JDBCType`.

```java
// Illustration only. Do not copy; the names differ per database and driver.
// Type name "CHARACTER VARYING(10) ARRAY": the element is "CHARACTER VARYING",
// which isn't a JDBCType name; this database means VARCHAR.
```

### Fix: Unsupported database

SeeSaw can't run on this database; the report's P0 says why and names the
issue that tracks it. The probe stops after P0 (no tables, no draft
`DbSupport`), and the verifier stops after connecting; both exit with
status 3. Comment on the issue if you need this database, and attach the
report.

### Fix: JdbcRowSet

SeeSaw reads and writes through the JDK's `JdbcRowSet`, which asks for a
scroll insensitive, updatable result set. This driver refused it (a JDK
bug may turn the driver's SQLException into a NullPointerException; P3's
facts explain). No `DbSupport` method can fix this. Look for a driver
setting that allows such result sets; otherwise SeeSaw can't use this
driver. Send the report.

### Fix: Date and time text

`parseDateTime` turns `getString` text into a `java.time` value when
`getObject` can't give one. P6 records the text for each date and time
type (`getString.<key>` in `facts.json`) and whether ISO parsing reads it
back. Parse the shapes you see there, and keep
[`DbSupport.parseIsoDateTime`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html#parseIsoDateTime%28java.lang.String,java.sql.JDBCType%29) for text that is ISO.

```java
// Illustration only. Do not copy; build the pattern from your own texts.
// Text "23-NOV-26": a pattern such as "dd-MMM-yy", parsed case-insensitively.
```

### Fix: Column types

`columnType` says which `JDBCType` SeeSaw treats a column as. P7 lists the
columns whose reported type is outside the declared type's family, such
as an INTEGER reported as NUMERIC. For each, decide whether SeeSaw should
see another type; the type name, precision and scale in P7 tell such
columns apart. Where the reported type is fine, return
`super.columnType(md, column)`.

### Fix: Column digits

`ColumnInfo`'s integer and fraction digits come from the column's precision
and scale. P7 lists the columns where they don't match the declaration,
for example a driver that reports scale 0 for TIME(3). If the precision or
type name still says how many digits there are, override `columnInfo` to
read them from there; if the driver loses them, there's nothing reliable
to read. Send the report either way.

### Fix: Vendor classes

`getObject` returns a vendor class, not a `java.*` one. SeeSaw code that
reads a column with a plain `getObject` (combo box key and display columns,
SyncManager's key, conflict values) expects the standard classes. The fix
is the driver's configuration, which belongs to the application; SeeSaw
never changes it. Where the setting is known, the item names it (Oracle:
`oracle.jdbc.J2EE13Compliant=true`). With it set (see
[Driver settings](#driver-settings)), DbSupportVerify's V8 passes.

### Fix: Changes not committed

SeeSaw writes a row with the result set's `updateRow()`, `insertRow()` and
`deleteRow()`, and relies on auto-commit to commit it. P11 changes a row
while the result set is open and reads it on another connection. If that
one waits for a lock, or reads the old value, the change isn't committed:
other users are blocked, and an edit can be lost when the application ends.
The same item covers a `getRow()` that gives 0 after another query on the
connection; SeeSaw takes 0 for "no row" and doesn't write the edit. No
`DbSupport` method can fix either. Look for a driver setting; otherwise use
SeeSaw only to display this database's data. Derby has both problems, see
[#129](https://github.com/visdb-dev/seesaw/issues/129). Send the report.

### Fix: Cancel an edit

SeeSaw's undo calls `cancelRowUpdates()` and then `refreshRow()`. P11 found
that the driver throws, or doesn't give the stored value back, so undo
doesn't work. No `DbSupport` method can fix this. Send the report.

### Fix: Primary key

SeeSaw disables a field bound to a primary key column. It looks the key up
with the catalog, schema and table names that
[`DbSupport.tableColumn`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html)
gives for the column; its default is the result set's metadata, and with
this driver's names that finds no key, so the user could edit it.
`key.lookup` in `facts.json` has the names, and what a null catalog and
schema find. Look in the driver's documentation for another way to get
the table:

- If there is one, override `tableColumn` to use it, as
  [PostgreSqlDbSupport](../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/PostgreSqlDbSupport.java)
  does.
- If there's none, override `reportsTableNames` to return false, as
  [OracleDbSupport](../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/OracleDbSupport.java)
  does. An application must then give the names of the query's tables to
  [`RowsModel.create`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/navigate/RowsModel.html).

V12 of `DbSupportVerify` checks the result.

### Fix: Inserted row

After an insert, SeeSaw goes to the last row. With this driver the new row
is somewhere else until the query runs again. Use
[`DbOpsBase`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbOpsBase.html), or
a subclass; it runs the query again when the driver says that inserted rows
aren't visible. Even then, the new row is last only if the query's order
puts it there. This is a problem in SeeSaw,
[#142](https://github.com/visdb-dev/seesaw/issues/142); nothing in your
`DbSupport` needs changing.

### Writing the draft

The draft `<Db>DbSupport` lists its unwritten methods in `NOT_WRITTEN`.
While that list isn't empty, the constructor throws
`IllegalStateException`, so an unfinished draft stops an application the
first time it connects instead of giving wrong answers later. Each
unwritten method throws `UnsupportedOperationException` too. Write each
method, using its TODO and the section above, then delete its line from
`NOT_WRITTEN`; one name a line, each with its comma:

```java
private static final List<String> NOT_WRITTEN = List.of(new String[] {
    "resolveArrayElementType",
});
```

To check the draft against the database, edited or not, give DbSupportVerify
the probe's output directory; the probe prints the command at the end:

```bash
mvn -q -Ph2 exec:exec@verify \
    -Dargs="--url jdbc:h2:./out/h2demo --user sa --no-password --draft out/h2-20261210-182547"
```

It compiles the draft, calls the draft's creator (reporting whether it
accepts this database), and checks the class it returns. A draft with
names in `NOT_WRITTEN` isn't checked unless you add `--draft-unfinished`;
then its unwritten methods fail.

## Saved results and `--emit-from`

Probe results are kept in the repository under
`contrib/dbsupport/probe-results/<id>/<db version>_<driver version>.json`,
with the matching `.md`. `--save-to contrib/dbsupport/probe-results` writes
them there with the right names.

When `DbSupport` gets a new method, `--emit-from` prints that method's
override for every saved database, from the recorded facts, without
rerunning each server:

```bash
cd seesaw-tools/work
mvn -q -Ph2 exec:exec@probe \
    -Dargs="--emit-from ../../contrib/dbsupport/probe-results --method fractionRounding"
```

A database whose result doesn't have the fact gets "needs a probe run".

## DbSupportVerify

The verifier loads a `DbSupport` the way an application does, through
[`DbSupportFactory`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportFactory.html), creates the same `SSPROBE_` tables as the probe, and
checks each answer against the database:

```bash
cd seesaw-tools/work
mvn -q -Ppostgresql exec:exec@verify \
    -Dargs="--url jdbc:postgresql://localhost:5432/postgres --user postgres"
```

It prints PASS, FAIL, ISSUE or NA (not applicable) for each check, and writes `verify.md` and
`verify.log` (full stack traces) to the output directory. `verify.md`
starts with when it was generated, the driver, the URL, the driver
properties, the JVM args and what it checked: the factory's choice,
`--creator`, `--draft` or `--dbsupport`. Every check runs;
the exit status is 1 if any failed, so CI can tell. A method the
`DbSupport` doesn't answer (`createRownumQuery` returns null,
`fractionRounding` or `endOfDayRounding` is empty) is n/a. ISSUE is a
known problem in SeeSaw itself that shows up with this driver; the result
links to its issue. It isn't the `DbSupport`'s fault and doesn't change the
exit status.

It also lists every creator registered for the database, in the order
`DbSupportFactory` tries them, with its position and what it returned; so
you can see that your own creator beat the general one.

Options: the connection options, and the setup options (`--keep`,
`--no-setup`, `--setup-only`, `--print-setup`, `--db`, `--cleanup`) as for
the probe, plus:

| Option | |
|---|---|
| `--draft DIR` | check the probe's draft `DbSupport` in `DIR`: compile it and use its creator; see [Writing the draft](#writing-the-draft) |
| `--draft-unfinished` | with `--draft`, check a draft whose `NOT_WRITTEN` isn't empty; its unwritten methods fail |
| `--creator CLASS` | ask this [`DbSupportCreator`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportCreator.html), which has a no-argument constructor, as an application that registers it would; check V0 reports what it returned, then the class it returned is checked. Use it for a sample's creator or your own, before registering it; see [Samples](#samples) |
| `-d`, `--dbsupport CLASS` | check this class, which has a `(Connection)` constructor, instead of the one `DbSupportFactory` picks; the report warns that it was forced and names the one the factory would choose |
| `-o`, `--out DIR` | output directory; default `out/verify-<id>-<date-time>` |
| `-v`, `--verbose` | print every SQL statement |
| `-h`, `--help` | print the help |

| Id | Method | Check |
|---|---|---|
| V0 | creator | With `--creator`: the creator accepts this database and version, and which class it returns. With no option: which class `DbSupportFactory` chose, and whose creator; fails if no creator is registered, so the factory falls back to `DbSupportBase`, or if the creator throws. Not run with `--draft` or `--dbsupport` |
| V1 | `createRownumQuery` | With no trailing clause, `ORDER BY NAME`, `ORDER BY NAME, ID` and `ORDER BY NAME DESC`, before and after a delete and insert, the numbers are the rows' positions in the unordered `SELECT *`, as an application's main query reads them; the same on a table with an index on NAME, selecting `ID, NAME` and `ID` alone, as a combo box does; and SyncManager's `absolute(rown)` on the main query lands on the row |
| V2 | `resolveArrayElementType` | The element type of INTEGER, VARCHAR(10), CHAR(5), DECIMAL(10,2) and TIMESTAMP arrays, or one in the same family |
| V3 | `fractionRounding` | DECIMAL(5,2), TIME(1), TIMESTAMP(1) store values as the mode predicts |
| V4 | `supportsJavaTime` | If true, setObject and getObject with java.time work |
| V5 | `emptyStringIsNull` | An empty string reads back as predicted |
| V6 | `parseDateTime` | Parses getString's text back to the value written |
| V7 | `columnInfo` | Type, integer and fraction digits of DECIMAL, NUMERIC, TIME, TIMESTAMP, DATE and BOOLEAN columns; n/a for BOOLEAN where the database has none, such as Oracle before 23 |
| V8 | `getObject` | DECIMAL, INTEGER, BIGINT, DOUBLE, DATE, TIME, TIMESTAMP, VARCHAR and BOOLEAN values read with a plain getObject are `java.*` classes; a vendor class, such as Oracle's `oracle.sql.TIMESTAMP`, fails, and the result says which driver setting fixes it where that's known |
| V9 | `endOfDayRounding` | TIME(1) and TIMESTAMP(1) at 23:59:59.96 store what the answer says: clamped, 24:00:00, 00:00:00, the next day, or an error. For a truncating database `CLAMPS` passes too; it stores the same value |
| V10 | `updateRow`, `insertRow`, `deleteRow`, `getRow` | With auto-commit on, which the verifier always sets, another connection sees each change at once, while the result set is open; it gets 10 seconds, in case the row is locked. `getRow()` is unchanged after another query on the connection. N/a if a second connection can't see the tables, such as an H2 in-memory database without a name |
| V11 | `cancelRowUpdates` | Then `refreshRow()` gives the stored value, as SeeSaw's undo needs |
| V12 | `tableColumn`, `reportsTableNames` | SeeSaw's lookup finds the table's primary key; if `reportsTableNames` is false, when given the table's name, as an application must |
| V13 | `insertRow` | The new row is last, where SeeSaw looks, or isn't visible and the metadata says so, so [`DbOpsBase`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbOpsBase.html) runs the query again; otherwise ISSUE, [#142](https://github.com/visdb-dev/seesaw/issues/142) |

V8, V10, V11 and V13 check the driver, not the `DbSupport`.

### Samples

`contrib/dbsupport` has sample `DbSupport` classes, with their creators,
for databases that aren't built in, today Derby; see its
[README](../contrib/dbsupport/README.md). The work directory depends on
them, so the verifier can check a sample's creator against your server
and version:

```bash
cd seesaw-tools/work
mvn -q -Pderby exec:exec@verify -Dargs="--url jdbc:derby:memory:v;create=true --user sa \
    --no-password --creator dev.visdb.seesaw.contrib.dbsupport.derby.DerbyDbSupportCreator"
```

The creators are `dev.visdb.seesaw.contrib.dbsupport.<id>.<Name>DbSupportCreator`.
Derby fails V10 and V11; see [Seeing a failure](#seeing-a-failure). A
built-in database needs no `--creator`.

V0, for a sample or a built-in database, fails if the creator returns null, for example for a database it
doesn't handle, or throws, for example for a server older than its
`MINIMUM` or Oracle without the driver setting; the creator's message
says why and links to the fix. After a throw the other checks don't
run: an application stops there too. If a built-in or registered creator throws,
`--draft`, `--creator` and `--dbsupport` still check what you name, and the
report says that the factory would throw. To see a creator throw, leave out the Oracle
`-Djvm.args`, or point MySQL's driver at a MariaDB server
(`-Pmysql`, `jdbc:mysql://...`).

### Seeing a failure

[`BrokenDbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/tools/dbsupport/verify/BrokenDbSupport.html) is deliberately wrong, so you can see what a failing
verify looks like. It fails every check that a `DbSupport` can make fail on
H2 (V1, V2, V3, V5, V6, V7, V9); V4 can't fail there, and V8 and V10 to
V13 check the driver, not the `DbSupport`. Never use it with an application.

```bash
cd seesaw-tools/work
mvn -q -Ph2 exec:exec@verify -Dargs="--url jdbc:h2:mem:verify --user sa --no-password \
    --dbsupport dev.visdb.seesaw.tools.dbsupport.verify.BrokenDbSupport"
```

Derby fails V10 and V11, whatever the `DbSupport`
([#129](https://github.com/visdb-dev/seesaw/issues/129)); it takes about 30
seconds, waiting for locked rows. Leave out `--creator` to see V0 fail too:

```bash
mvn -q -Pderby exec:exec@verify -Dargs="--url jdbc:derby:memory:v;create=true --user sa \
    --no-password --creator dev.visdb.seesaw.contrib.dbsupport.derby.DerbyDbSupportCreator"
```

Each failure prints what was compared, expected and actual; the exit
status is 1 (Maven adds its own ERROR lines for that).

### Checking an installation

Run DbSupportVerify once at each site, against the production database
and with the application's JDBC driver, driver version and driver
settings (see [Driver settings](#driver-settings)). It checks what
SeeSaw relies on: that the `DbSupport` the factory picks is the one you
expect, that its answers match the database, and that the driver is
configured so SeeSaw gets standard Java types. A failure names what is
wrong; fix the configuration, or report it (see
[Sending a report](#sending-a-report)). Run it again after upgrading the
database, the driver or SeeSaw.

The verifier needs to create its `SSPROBE_` tables. If the account can't,
a DBA runs the `--print-setup` SQL, and the verifier runs with
`--no-setup`; `--cleanup` (or the DBA) drops the tables afterward.

To try it on a server in Docker; Oracle needs its
[driver setting](#driver-settings):

```bash
cd seesaw-tools/work
docker run -d --name ss-pg -e POSTGRES_PASSWORD=probe -p 5432:5432 postgres:17
export SEESAW_DB_PASSWORD=probe
mvn -q -Ppostgresql exec:exec@verify \
    -Dargs="--url jdbc:postgresql://localhost:5432/postgres --user postgres"
docker run -d --name ss-ora -e ORACLE_PASSWORD=probe -p 1521:1521 gvenzl/oracle-free:23-slim-faststart
mvn -q -Poracle exec:exec@verify -Djvm.args="-Doracle.jdbc.J2EE13Compliant=true" \
    -Dargs="--url jdbc:oracle:thin:@//localhost:1521/FREEPDB1 --user system"
```

From a test, [`Verifier.run(connection, dbSupport)`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/tools/dbsupport/verify/Verifier.html#run%28java.sql.Connection,dev.visdb.seesaw.datasources.DbSupport%29) runs the same checks
and returns the results; the contract tests, `VerifierH2ContractTest` and
`VerifierHsqldbContractTest`, use it.

## CI

The H2 and HSQLDB contract tests run with every build. The workflow
`dbsupport-servers.yml` runs the probe against PostgreSQL, MySQL,
MariaDB, SQL Server and Oracle in service containers, weekly and on manual
dispatch, never on pull requests, and keeps each run's output as an
artifact. For each one that is built in it then runs DbSupportVerify, with
the `DbSupport` that `DbSupportFactory` picks, as an application gets it; a
failure fails the job.

The workflow `dbsupport-embedded.yml` checks the `contrib/dbsupport`
sample for Derby (JUnit tag `dbsupport-embedded`, left out
of the normal build): weekly, on manual dispatch, and on pushes and pull
requests that change the sample, these tools, or the library's
`datasources` package. Locally, after `mvn install -DskipTests`:
`mvn -pl contrib/dbsupport verify -Pdbsupport-embedded`.

## Sending a report

The probe's last lines link to the
[DbSupport report](https://github.com/visdb-dev/seesaw/issues/new?template=dbsupport-report.yml)
issue form. Paste `report.md` there; after submitting, paste `facts.json`,
and the `verify.md` of a DbSupportVerify run, into comments.
An issue's text is limited to 65,536 characters, too few for both files.
Pasted text, not attachments, so anyone can read and quote it.

Which verify run: the probe prints the command. For a built-in database it
checks the built-in `DbSupport`; for one with a sample in
`contrib/dbsupport` it has `--creator`, which checks the sample; send that
run's `verify.md`. Otherwise send the `--draft` run's. If a check failed,
paste `verify.log` too. Both `report.md` and `verify.md` start with the
date and time they were generated, the tool, and the SeeSaw and JDK
versions, and list the URL, the `connection.*` driver properties and the
work pom's `jvm.args`, so the run can be repeated. Passwords and other
secrets are shown as `***`, there and in error messages: a value whose
name contains `pass`, `pwd`, `secret`, `token` or `credential` or ends
with `key`, and the password in a URL's `//user:password@host` or
Oracle's `user/password@`. A secret with any other name is shown, so look
before you paste. JVM
options from the environment, such as `JAVA_TOOL_OPTIONS`, aren't listed. A maintainer turns reports into updates of the built-in classes and samples.
