# DbSupport samples

SeeSaw asks a [`DbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html) how the database differs from what JDBC
promises: how to number rows, how it rounds, whether its driver reads
`java.time`. [`DbSupportFactory`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportFactory.html) finds one by the database's product name.
H2's is built in; for other databases it uses [`DbSupportBase`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/DbSupportBase.html) defaults and
logs an ERROR.

This directory has **samples**: a `DbSupport` and its creator for a
database, written from what [`DbSupportProbe`](../../seesaw-tools/README.md) found and checked with
[`DbSupportVerify`](../../seesaw-tools/README.md#dbsupportverify). They are not registered, so SeeSaw never picks one by
itself. They are provided as is; see the
[samples package](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/contrib/dbsupport/samples/package-summary.html).

| Database | Id | Status | Checked on | Source | Probe results |
|---|---|---|---|---|---|
| H2 | `h2` | built in, `H2DbSupport` | 2.5.252 | [seesaw](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/H2DbSupport.java) | [h2](probe-results/h2/) |
| HSQLDB | `hsqldb` | sample | 2.7.4, 2.5.2, 2.4.1 | [samples/hsqldb](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/hsqldb/) | [hsqldb](probe-results/hsqldb/) |
| Apache Derby | `derby` | sample; [edits can be lost](https://github.com/visdb-dev/seesaw/issues/129) | 10.17.1.0, 10.16.1.1, 10.15.2.0 | [samples/derby](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/derby/) | [derby](probe-results/derby/) |
| PostgreSQL | `postgresql` | sample | 17.12, 14.25, 9.6.24 | [samples/postgresql](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/postgresql/) | [postgresql](probe-results/postgresql/) |
| MySQL | `mysql` | sample | 8.4.13, 8.0.46 | [samples/mysql](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/mysql/) | [mysql](probe-results/mysql/) |
| MariaDB | `mariadb` | sample | 12.3.4, 11.4.14, 10.6.28 | [samples/mariadb](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/mariadb/) | [mariadb](probe-results/mariadb/) |
| Oracle | `oracle` | sample; needs a [driver setting](#oracle-driver-setting) | 23.26, 21, 18 | [samples/oracle](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/oracle/) | [oracle](probe-results/oracle/) |
| SQLite | `sqlite` | not supported, [#113](https://github.com/visdb-dev/seesaw/issues/113) | | | [sqlite](probe-results/sqlite/) |
| DuckDB | `duckdb` | not supported, [#114](https://github.com/visdb-dev/seesaw/issues/114) | | | [duckdb](probe-results/duckdb/) |
| SQL Server | `sqlserver` | not supported, [#105](https://github.com/visdb-dev/seesaw/issues/105) | | | [sqlserver](probe-results/sqlserver/) |

Db2 is not probed yet ([#117](https://github.com/visdb-dev/seesaw/issues/117)).
"Checked on" lists the versions DbSupportVerify passed on; the first
of each has a saved probe result, and so do the older server versions.
Derby is the exception: its driver doesn't commit an edit when SeeSaw
expects, so verify's V10 and V11 fail on every version listed; the other
checks pass. The verifier also reports ISSUE, a known problem in SeeSaw
itself, on PostgreSQL ([#141](https://github.com/visdb-dev/seesaw/issues/141)),
Oracle (#141 and [#142](https://github.com/visdb-dev/seesaw/issues/142))
and HSQLDB before 2.7.0 (#142).

## Using a sample

1. Copy the `DbSupport` class and its creator into your application.
   They are `final` because a sample may later move to a registered
   package; in your copy, remove `final` if you want to extend them.
2. Add the `@ServiceProvider` line from the creator's javadoc, with a
   position below 1000, so your creator is tried first.
3. Once at each site, run `DbSupportVerify --creator <your creator>`
   against the production database and driver; see
   [seesaw-tools, Samples](../../seesaw-tools/README.md#samples). Run it
   again after upgrading the database, the driver or SeeSaw.

Each creator accepts its database from the oldest version it was checked
on, upward; see [Versions](#versions).

## Versions

Each sample's creator has three version constants, each a major and
minor version, in this order, oldest first:

- `MINIMUM`: the oldest version that has the features the sample uses,
  from the vendor's documentation (for HSQLDB, the oldest version that
  passed DbSupportVerify).
- `OLDEST`: the oldest version DbSupportVerify passed on.
- `NEWEST`: the newest version DbSupportVerify passed on.

`MINIMUM` ≤ `OLDEST` ≤ `NEWEST`; `MINIMUM` and `OLDEST` can be equal. The
creator compares the server's version with them:

| The server's version is | What the creator does |
|---|---|
| `OLDEST` or newer | Returns the sample. If the server is also newer than `NEWEST`, it logs an INFO line asking you to run DbSupportVerify `--creator` on it. |
| `MINIMUM` or newer, but older than `OLDEST` | Returns the sample with a WARNING: the features should be there, but nobody checked. Run DbSupportVerify `--creator`; if it passes, lower `OLDEST` in your copy. |
| Older than `MINIMUM` | Logs an ERROR, prints it to stderr and throws `IllegalStateException`: SeeSaw would knowingly give wrong results, so the application stops. |

To run on a server older than `MINIMUM`, run DbSupportProbe on it, finish
the draft it writes, check that with DbSupportVerify `--draft`, and send
the report; see
[seesaw-tools, Fixing what the probe finds](../../seesaw-tools/README.md#fixing-what-the-probe-finds)
and [Sending a report](../../seesaw-tools/README.md#sending-a-report).
Use the draft, or the sample with lower constants if the facts match.

Two more cases, both decided by the creator before the version:

- **MySQL Connector/J on a MariaDB server** reports the product "MySQL"
  and a version such as `11.4.14-MariaDB`. The MySQL creator throws:
  MariaDB rounds TIME and TIMESTAMP differently. Use MariaDB Connector/J,
  which reports "MariaDB", with the MariaDB sample.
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
[`OracleDbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/contrib/dbsupport/samples/oracle/OracleDbSupport.html)'s constructor checks it, and if it's off logs an
ERROR, prints it to stderr and throws `IllegalStateException`. Turn it
on, either way:

- on the java command line: `-Doracle.jdbc.J2EE13Compliant=true`
- as a connection property: `oracle.jdbc.J2EE13Compliant=true`

To run the tools with it, see
[seesaw-tools, Driver settings](../../seesaw-tools/README.md#driver-settings).

## Checking the samples

`mvn -pl contrib/dbsupport verify -Pdbsupport-embedded` (after
`mvn install -DskipTests`) runs the verifier's checks for each sample
against its embedded database. CI runs the same in
`.github/workflows/dbsupport-embedded.yml`, weekly and when the samples or
the tools change.

The server samples are checked against PostgreSQL, MySQL, MariaDB and
Oracle in Docker containers by `.github/workflows/dbsupport-servers.yml`,
weekly and on manual dispatch; see
[seesaw-tools, CI](../../seesaw-tools/README.md#ci). To check one
yourself, see [seesaw-tools, Samples](../../seesaw-tools/README.md#samples).

## Your database isn't here, or a sample is wrong for your version

Run `DbSupportProbe` against it and send the report; see
[seesaw-tools, Sending a report](../../seesaw-tools/README.md#sending-a-report).
To send a new sample or a fix to one, see
[CONTRIBUTING.md, DbSupport](../../CONTRIBUTING.md#dbsupport).
