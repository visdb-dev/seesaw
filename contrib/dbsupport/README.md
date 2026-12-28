# DbSupport samples

SeeSaw asks a [`DbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html) how the database differs from what JDBC
promises: how to number rows, how it rounds, whether its driver reads
`java.time`.

**H2, HSQLDB, PostgreSQL, MySQL, MariaDB and Oracle are built in**, in the
seesaw jar. Their versions, what to watch out for with each, and the
databases SeeSaw doesn't support are in the javadoc of the
[datasources.products package](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases).

This directory has **samples** for other databases, and the
[probe results](probe-results/) behind all of them. A sample is a `DbSupport`
and its creator, written from
what [`DbSupportProbe`](../../seesaw-tools/README.md) found and checked with
[`DbSupportVerify`](../../seesaw-tools/README.md#dbsupportverify). Samples are
not registered, so SeeSaw never picks one by itself. They are provided as is; see the
[contrib.dbsupport package](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/contrib/dbsupport/package-summary.html).
The contrib jar isn't on Maven Central: copy a sample from here, on GitHub.
New samples appear here between releases of SeeSaw.

| Database | Id | Status | Checked on | Source | Probe results |
|---|---|---|---|---|---|
| Apache Derby | `derby` | sample; [edits can be lost](#derby) | 10.17.1.0, 10.16.1.1, 10.15.2.0 | [derby](src/main/java/dev/visdb/seesaw/contrib/dbsupport/derby/) | [derby](probe-results/derby/) |

"Checked on" lists the versions DbSupportVerify was run on. V10 and V11 fail
on every one of them, because of Derby's driver; the other checks pass.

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

## Derby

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

A sample's creator has the same three version constants as a built-in one,
`MINIMUM`, `OLDEST` and `NEWEST`; what it does with an older or newer server
is in the package javadoc, [Versions](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#versions). In your copy:

- Server older than `OLDEST`: run DbSupportVerify on it, and lower `OLDEST` if
  it passes. Please [send the result](../../seesaw-tools/README.md#sending-a-report).
- Server older than `MINIMUM`: run DbSupportProbe on it, finish the draft it
  writes, and check that with DbSupportVerify `--draft`; see
  [seesaw-tools, Fixing what the probe finds](../../seesaw-tools/README.md#fixing-what-the-probe-finds).
  Then register the draft's creator, or, if the probe's facts match the
  sample's, lower `MINIMUM` and `OLDEST`.

## How it is checked

The Derby sample runs through the verifier's checks with
`mvn -pl contrib/dbsupport verify -Pdbsupport-embedded` (after
`mvn install -DskipTests`); CI does the same in
`.github/workflows/dbsupport-embedded.yml`, weekly and when the sample or
the tools change. For the built-in databases see
[seesaw-tools, CI](../../seesaw-tools/README.md#ci).

## Your database isn't here, or a sample is wrong for your version

Run `DbSupportProbe` against it and send the report; see
[seesaw-tools, Sending a report](../../seesaw-tools/README.md#sending-a-report).
To send a new sample, or a fix to one or to a built-in class, see
[CONTRIBUTING.md, DbSupport](../../CONTRIBUTING.md#dbsupport).
