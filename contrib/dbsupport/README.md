# DbSupport samples

SeeSaw asks a `DbSupport` how the database differs from what JDBC
promises: how to number rows, how it rounds, whether its driver reads
`java.time`. `DbSupportFactory` finds one by the database's product name.
H2's is built in; for other databases it uses `DbSupportBase` defaults and
logs an ERROR.

This directory has **samples**: a `DbSupport` and its creator for a
database, written from what `DbSupportProbe` found and checked with
`DbSupportVerify`. They are not registered, so SeeSaw never picks one by
itself. They are provided as is; see the
[samples package](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/package-info.java).

| Database | Id | Status | Checked on | Source | Probe results |
|---|---|---|---|---|---|
| H2 | `h2` | built in, `H2DbSupport` | 2.5.252 | [seesaw](../../seesaw/src/main/java/dev/visdb/seesaw/datasources/products/H2DbSupport.java) | [h2](probe-results/h2/) |
| HSQLDB | `hsqldb` | sample | 2.7.4 | [samples/hsqldb](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/hsqldb/) | [hsqldb](probe-results/hsqldb/) |
| Apache Derby | `derby` | sample | 10.16.1.1 | [samples/derby](src/main/java/dev/visdb/seesaw/contrib/dbsupport/samples/derby/) | [derby](probe-results/derby/) |
| SQLite | `sqlite` | not supported, [#113](https://github.com/visdb-dev/seesaw/issues/113) | | | [sqlite](probe-results/sqlite/) |
| DuckDB | `duckdb` | not supported, [#114](https://github.com/visdb-dev/seesaw/issues/114) | | | [duckdb](probe-results/duckdb/) |
| SQL Server | `sqlserver` | not supported, [#105](https://github.com/visdb-dev/seesaw/issues/105) | | | [sqlserver](probe-results/sqlserver/) |

PostgreSQL, MySQL, MariaDB and Oracle have probe results but no samples
yet.

## Using a sample

1. Copy the `DbSupport` class and its creator into your application.
2. Add the `@ServiceProvider` line from the creator's javadoc, with a
   position below 1000, so your creator is tried first.
3. Once at each site, run `DbSupportVerify --creator <your creator>`
   against the production database and driver; see
   [seesaw-tools, Samples](../../seesaw-tools/README.md#samples). Run it
   again after upgrading the database, the driver or SeeSaw.

Each creator accepts its database from the oldest version it was checked
on, upward; an older server gets a WARNING and the next creator. Its
constants say how to change that.

## Checking the samples

`mvn -pl contrib/dbsupport verify -Pdbsupport-embedded` (after
`mvn install -DskipTests`) runs the verifier's checks for each sample
against its embedded database. CI runs the same in
`.github/workflows/dbsupport-embedded.yml`, weekly and when the samples or
the tools change.

## Your database isn't here, or a sample is wrong for your version

Run `DbSupportProbe` against it and send the report; see
[seesaw-tools, Sending a report](../../seesaw-tools/README.md#sending-a-report).
