# DbSupport: databases and samples

SeeSaw asks a [`DbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html) how the database differs from what JDBC
promises: how to number rows, how it rounds, whether its driver reads
`java.time`. [`DbSupportFactory`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportFactory.html) finds one by the database's product name.
Those for H2, HSQLDB, PostgreSQL, MySQL, MariaDB and Oracle are **built in**,
in the seesaw jar. For a database with none registered it uses [`DbSupportBase`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportBase.html) defaults and
logs an ERROR.

This directory has **samples** for other databases, and the probe results
behind all of them. A sample is a `DbSupport` and its creator, written from
what [`DbSupportProbe`](../../seesaw-tools/README.md) found and checked with
[`DbSupportVerify`](../../seesaw-tools/README.md#dbsupportverify). Samples are
not registered, so SeeSaw never picks one by itself. They are provided as is; see the
[contrib.dbsupport package](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/contrib/dbsupport/package-summary.html).
The javadoc of the built-in classes, with a table of their versions, is in the
[datasources.products package](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html).
The contrib jar isn't on Maven Central: copy a sample from here, on GitHub.
New samples appear here between releases of SeeSaw.

| Database | Id | Status | Checked on | Source | Probe results |
|---|---|---|---|---|---|
| H2 | `h2` | built in | 2.6.260, 2.5.252 | [H2DbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/H2DbSupport.java) | [h2](probe-results/h2/) |
| HSQLDB | `hsqldb` | built in; [watch out](#hsqldb) | 2.7.4, 2.5.2, 2.4.1 | [HsqldbDbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/HsqldbDbSupport.java) | [hsqldb](probe-results/hsqldb/) |
| PostgreSQL | `postgresql` | built in; [watch out](#postgresql) | 18.7, 17.12, 14.25, 9.6.24 | [PostgreSqlDbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/PostgreSqlDbSupport.java) | [postgresql](probe-results/postgresql/) |
| MySQL | `mysql` | built in; [watch out](#mysql) | 8.4.13, 8.0.46 | [MySqlDbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/MySqlDbSupport.java) | [mysql](probe-results/mysql/) |
| MariaDB | `mariadb` | built in; [watch out](#mariadb) | 12.3.4, 11.4.14, 10.6.28 | [MariaDbDbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/MariaDbDbSupport.java) | [mariadb](probe-results/mariadb/) |
| Oracle | `oracle` | built in; needs a [driver setting](#oracle-driver-setting); [watch out](#oracle) | 26ai Free (23.26.4), 21c XE (21.3), 18c XE (18.4) | [OracleDbSupport](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/OracleDbSupport.java) | [oracle](probe-results/oracle/) |
| Apache Derby | `derby` | sample; [edits can be lost](#derby) | 10.17.1.0, 10.16.1.1, 10.15.2.0 | [derby](src/main/java/dev/visdb/seesaw/contrib/dbsupport/derby/) | [derby](probe-results/derby/) |
| SQLite | `sqlite` | not supported, [#113](https://github.com/visdb-dev/seesaw/issues/113) | | | [sqlite](probe-results/sqlite/) |
| DuckDB | `duckdb` | not supported, [#114](https://github.com/visdb-dev/seesaw/issues/114) | | | [duckdb](probe-results/duckdb/) |
| SQL Server | `sqlserver` | not supported, [#105](https://github.com/visdb-dev/seesaw/issues/105) | | | [sqlserver](probe-results/sqlserver/) |

Db2 is not probed yet ([#117](https://github.com/visdb-dev/seesaw/issues/117)).
"Checked on" lists the versions DbSupportVerify passed on; the first
of each has a saved probe result, and so do the older server versions.
Derby is the exception: verify's V10 and V11 fail on every version listed;
the other checks pass. The verifier also reports ISSUE, a known problem in
SeeSaw itself, for some databases; see [Watch out for](#watch-out-for).

## Using a built-in database

Call `DbSupportFactory.setDbSupportGlobalOption(connection)`, as for any
database; there is nothing to register. Read what to
[watch out for](#watch-out-for) with your database, and once at each site run
[`DbSupportVerify`](../../seesaw-tools/README.md#checking-an-installation)
against the production database and driver. Run it again after upgrading the
database, the driver or SeeSaw.

To change an answer, extend the built-in class, and register a creator for
yours, under the same id (`H2` in capitals for H2), with a position below
1000; it's tried before the built-in one:

```java
@ServiceProvider(path = "SS/DbSupport/postgresql", service = DbSupportCreator.class,
                 position = 500)
```

## Using a sample

1. Copy the `DbSupport` class and its creator into your application.
   They are `final` because a sample may later move into the seesaw jar;
   in your copy, remove `final` if you want to extend them.
2. Add the `@ServiceProvider` line from the creator's javadoc, with a
   position below 1000, so your creator is tried first.
3. Once at each site, run `DbSupportVerify --creator <your creator>`
   against the production database and driver; see
   [seesaw-tools, Samples](../../seesaw-tools/README.md#samples). Run it
   again after upgrading the database, the driver or SeeSaw.

Each creator accepts its database from a minimum version
upward; see [Versions](#versions).

## Watch out for

### PostgreSQL

- Look-alikes (CockroachDB, Amazon Redshift, YugabyteDB, Greenplum) report
  the product "PostgreSQL" but aren't supported; see [Versions](#versions).
- A TIME that rounds up past 23:59:59 is stored as 24:00:00, which
  `java.time` can't hold. SeeSaw reads that as null and the field warns
  "DB holds 24:00:00"
  ([#110](https://github.com/visdb-dev/seesaw/issues/110)).
- SeeSaw doesn't find a table's primary key, so key fields stay editable
  ([#141](https://github.com/visdb-dev/seesaw/issues/141)).

### MySQL

- Connect to a MariaDB server with MariaDB Connector/J, not MySQL's driver;
  see [Versions](#versions).
- A TIME that rounds up past 23:59:59 is stored as 24:00:00, as with
  [PostgreSQL](#postgresql).
- Old data, or a loose `sql_mode`, can hold zero dates, `0000-00-00`. SeeSaw
  reads one as null and the field warns "DB holds 0000-00-00". With
  `zeroDateTimeBehavior=CONVERT_TO_NULL` in the JDBC URL SeeSaw can't tell
  it from NULL, and there's no warning.
- With the SQL mode `TIME_TRUNCATE_FRACTIONAL`, which isn't the default, the
  server truncates fractions of a second. `MySqlDbSupport` says it rounds,
  so a field's warning is then wrong; override `fractionRounding` and
  `endOfDayRounding`.

### MariaDB

- MariaDB Connector/J 4.0.0 encrypts the connection by default, and refuses a
  server without TLS: "Trying to connect with ssl, but ssl not enabled in the
  server". Turn TLS on in the server, or, if an unencrypted connection is
  acceptable, add `sslMode=disable` to the JDBC URL. Checked: 11.4 and 12.3
  connect with no setting, 10.6 without TLS needs one. 3.5.11 doesn't
  encrypt by default.
- The default `sql_mode` accepts zero dates, `0000-00-00`. SeeSaw reads one
  as null and the field warns "DB holds 0000-00-00". To keep them out, add
  `NO_ZERO_DATE` and a strict mode to the server's `sql_mode`.
- With the SQL mode `TIME_ROUND_FRACTIONAL`, which isn't the default, the
  server rounds fractions of a second. `MariaDbDbSupport` says it truncates,
  so a field's warning is then wrong; override `fractionRounding` and
  `endOfDayRounding`.

### HSQLDB

- DECIMAL and NUMERIC round half down: 1.015 in a DECIMAL(5,2) is 1.01.
- Before 2.7.0, moving to another row fails after an insert until the rows
  are read again. [`DbOpsBase`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbOpsBase.html)
  does that; with a `DbOps` of your own that doesn't, the user sees an error
  ([#142](https://github.com/visdb-dev/seesaw/issues/142)).

### Oracle

- The driver needs `oracle.jdbc.J2EE13Compliant=true`, or SeeSaw won't run;
  see [Oracle driver setting](#oracle-driver-setting).
- An empty string is stored as NULL, so it can't go in a NOT NULL column.
- A DATE column holds a time too; SeeSaw treats it as a TIMESTAMP.
- SeeSaw doesn't find a table's primary key, so key fields stay editable
  ([#141](https://github.com/visdb-dev/seesaw/issues/141)).
- After an insert SeeSaw goes to the last row, and the new row may be
  somewhere else ([#142](https://github.com/visdb-dev/seesaw/issues/142)).

### Derby

- **Edits can be lost, without an error message**
  ([#129](https://github.com/visdb-dev/seesaw/issues/129)). Derby's driver
  doesn't commit a row changed through a result set until another statement
  runs on that connection or the result set closes, and if the connection
  closes first the change is gone. When the row set shares its connection,
  another query on it makes SeeSaw skip the change. No `DbSupport` can fix
  that, so Derby stays a sample, and its creator logs an ERROR, also printed
  to stderr, each time an application connects. Fine for trying SeeSaw; don't
  use it for data you need to keep.
- The driver has no `java.time`; `DerbyDbSupport` handles that.

## Versions

Each creator, built in or sample, except H2's, has three version constants,
each a major and minor version, in this order, oldest first:

- `MINIMUM`: the oldest version that has the features its `DbSupport` uses,
  from the vendor's documentation (for HSQLDB, the oldest version that
  passed DbSupportVerify).
- `OLDEST`: the oldest version DbSupportVerify passed on.
- `NEWEST`: the newest version DbSupportVerify passed on.

`MINIMUM` ≤ `OLDEST` ≤ `NEWEST`; `MINIMUM` and `OLDEST` can be equal. The
creator compares the server's version with them:

| The server's version is | What the creator does |
|---|---|
| `OLDEST` or newer | Returns its `DbSupport`. If the server is also newer than `NEWEST`, it logs an INFO line asking you to run DbSupportVerify on it. |
| `MINIMUM` or newer, but older than `OLDEST` | Returns its `DbSupport` with a WARNING: the features should be there, but nobody checked. Run DbSupportVerify and [send the result](../../seesaw-tools/README.md#sending-a-report); in your copy of a sample, lower `OLDEST` if it passes. |
| Older than `MINIMUM` | Logs an ERROR, prints it to stderr and throws `IllegalStateException`: SeeSaw would knowingly give wrong results, so the application stops. |

To run on a server older than `MINIMUM`, run DbSupportProbe on it, finish
the draft it writes, check that with DbSupportVerify `--draft`, and
register its creator in your application under the same id with a position
below 1000, so it's tried before the built-in one. Please send the report;
see
[seesaw-tools, Fixing what the probe finds](../../seesaw-tools/README.md#fixing-what-the-probe-finds)
and [Sending a report](../../seesaw-tools/README.md#sending-a-report).
Register the draft's creator, or, if the probe's facts match the built-in
class's, a creator that returns that class for the older version.

Two more cases, both decided by the creator before the version:

- **MySQL Connector/J on a MariaDB server** reports the product "MySQL"
  and a version such as `11.4.14-MariaDB`. The MySQL creator throws:
  MariaDB rounds TIME and TIMESTAMP differently. Use MariaDB Connector/J,
  with a `jdbc:mariadb:` URL; it reports "MariaDB", which is built in.
- **PostgreSQL look-alikes** (CockroachDB, Amazon Redshift, YugabyteDB,
  Greenplum) report the product "PostgreSQL". The PostgreSQL creator
  recognizes them by `SELECT version()` and returns null with a WARNING,
  so DbSupportFactory falls back to `DbSupportBase` and logs an ERROR.
  Probe the database for a `DbSupport` of its own.

## Oracle driver setting

With `oracle.jdbc.J2EE13Compliant` off, its default, the Oracle driver's
`getObject` returns `oracle.sql.TIMESTAMP` for TIMESTAMP and DATE
columns instead of `java.sql.Timestamp`. SeeSaw's combo box keys and
display, SyncManager keys and conflict values then go wrong. SeeSaw
doesn't work around it, and doesn't change your driver's settings;
[`OracleDbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/OracleDbSupport.html)'s constructor checks it, and if it's off logs an
ERROR, prints it to stderr and throws `IllegalStateException`. Turn it
on, either way:

- on the java command line: `-Doracle.jdbc.J2EE13Compliant=true`
- as a connection property: `oracle.jdbc.J2EE13Compliant=true`

To run the tools with it, see
[seesaw-tools, Driver settings](../../seesaw-tools/README.md#driver-settings).

## How they are checked

H2 and HSQLDB run through the verifier's checks in every build of
`seesaw-tools`, with the `DbSupport` an application gets. The Derby sample
runs through them with `mvn -pl contrib/dbsupport verify
-Pdbsupport-embedded` (after `mvn install -DskipTests`); CI does the same in
`.github/workflows/dbsupport-embedded.yml`, weekly and when the samples or
the tools change.

PostgreSQL, MySQL, MariaDB and Oracle are checked in Docker containers by
`.github/workflows/dbsupport-servers.yml`,
weekly and on manual dispatch; see
[seesaw-tools, CI](../../seesaw-tools/README.md#ci). To check one
yourself, see
[seesaw-tools, Checking an installation](../../seesaw-tools/README.md#checking-an-installation).

## Your database isn't here, or a sample is wrong for your version

Run `DbSupportProbe` against it and send the report; see
[seesaw-tools, Sending a report](../../seesaw-tools/README.md#sending-a-report).
To send a new sample, or a fix to one or to a built-in class, see
[CONTRIBUTING.md, DbSupport](../../CONTRIBUTING.md#dbsupport).
