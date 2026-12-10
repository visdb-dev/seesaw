# seesaw-tools

Command line tools for SeeSaw's database support.

- **DbSupportProbe** connects to a database, runs a fixed list of checks,
  and reports how the database differs from `DbSupport`'s defaults. It
  writes a Markdown report, a `facts.json` with every result, and a draft
  `DbSupport` class with only the overrides this database needs.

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
```

The profiles are `h2`, `hsqldb`, `derby`, `sqlite`, `duckdb`,
`postgresql`, `mysql`, `mariadb`, `sqlserver`, `oracle` and `db2`. Each
driver's version is a property, so `-Dpostgresql.version=42.7.4` tries
another driver without editing the pom.

To run from an IDE instead, the main class is
`dev.visdb.seesaw.tools.dbsupport.probe.DbSupportProbe`; put the JDBC driver
on the classpath, and add the VM option
`--add-exports java.sql.rowset/com.sun.rowset=ALL-UNNAMED` (check P3 builds a
JdbcRowSet from a connection with it; without it, that half of P3 reports
n/a).

## Options

| Option | |
|---|---|
| `-u`, `--url URL` | JDBC URL of the database |
| `-U`, `--user USER` | database user |
| `-p`, `--props FILE` | properties file with `url` and `user` |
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

### The password

The password comes from the environment variable `SSPROBE_PASSWORD`, or
the tool prompts for it. It is never an option, and a `--props` file with
a `password` is refused, so it doesn't end up in shell history or a
committed file. Keep properties files in `work/`, where `*.properties` is
ignored:

```properties
url=jdbc:postgresql://localhost:5432/postgres
user=postgres
```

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
export SSPROBE_PASSWORD=probe
cd seesaw-tools/work
mvn -q -Ppostgresql exec:exec@probe \
    -Dargs="--url jdbc:postgresql://localhost:5432/postgres --user postgres"
docker rm -f ssprobe-pg
```

## What it writes

In the output directory:

- `report.md`: environment, a summary of the facts, the suggested
  overrides, and each check's facts with the SQL it tried and the errors it
  got (message, SQLState, vendor code). Ready to paste into an issue.
- `facts.json`: every result, machine readable, including facts no
  `DbSupport` method uses yet. The report and the draft code are made from
  it.
- `<Db>DbSupport.java`: a draft class with the overrides that differ from
  the defaults. An override marked TODO needs a person, for example a
  `parseDateTime` for text that isn't ISO.
- `<Db>DbSupportCreator.java`: a draft creator, without
  `@ServiceProvider`; its javadoc shows the annotation to add.
- `snippets/<method>.java`: each override on its own.
- `probe.log`: every statement and full stack traces.

## The checks

Each check is a class in `dev.visdb.seesaw.tools.dbsupport.probe.checks`.
A check the database can't run reports "not applicable", never fails the
run. Fact ids never change meaning; a check that changes what it measures
uses a new id.

| Id | Check | Feeds |
|---|---|---|
| P0 | Product, versions, driver, JDBC, identifier case, type names, which `DbSupport` the factory picks | report header, creator |
| P1 | Row number query: tries `ROWNUM()`, `ROWNUM`, `ROW_NUMBER() OVER ()`, `ROW_NUMBER() OVER (ORDER BY (SELECT NULL))` and a MySQL user variable; keeps the first whose numbers are the rows' positions in the unordered query | `createRownumQuery` |
| P2 | Array element type, default and H2 style | `resolveArrayElementType` |
| P3 | `rowSet.getStatement().getResultSet()` at each stage, from a connection and from the URL; whether JdbcRowSet works at all | `RowSetOps` |
| P4 | Fraction rounding of DECIMAL(5,2), TIME(1), TIMESTAMP(1); TIME(1) at 23:59:59.96 (clamps, rolls to 24:00:00, or errors); TIMESTAMP(1) carry into the next year | `fractionRounding` |
| P5 | java.time with setObject and getObject | `supportsJavaTime` |
| P6 | getString text for DATE, TIME, TIMESTAMP, and whether ISO parsing reads it back | `parseDateTime` |
| P7 | Column metadata: JDBC type, precision, scale, classes; `ColumnInfo` digits; types outside the declared family; vendor classes from getObject (O2 candidates) | `columnType`, `columnInfo` |
| P8 | DATE range: year 1, 1500, 1582-10-10, 9999-12-31, 0000-00-00 | |
| P9 | Metadata honesty: `ownUpdatesAreVisible` and friends against what a result set shows | |
| P10 | Empty string as NULL, too long text, overflow, length in characters or bytes, BOOLEAN, updatable without a key, generated keys, case-insensitive `=`, row limit syntax | `emptyStringIsNull` |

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

## Sending a report

The probe's last lines link to a "DbSupport report" issue form. Paste
`report.md` there and attach `facts.json`; no Java is needed. A maintainer
turns reports into sample updates.
