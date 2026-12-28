# Wiki candidates

Material for the [wiki](https://github.com/visdb-dev/seesaw/wiki), collected
until its pages are written. One line each, with where the details are now.
Move an item to the wiki, then delete its line.

## SsComponents

- The existing components, and how to build a new one.

## Databases (one page per database)

Each page: status (built in, sample, unsupported), versions checked and
reported by users, quirks seen, driver settings. Today's status table is in
the [datasources.products javadoc](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases).

- **H2**: built in; `ROWNUM()` numbers in index order when only indexed
  columns are selected, fixed with a `t.*` subquery (`H2DbSupport`).
- **HSQLDB**: built in; DECIMAL rounds HALF_DOWN; 2.3.6 fails java.time, so the
  creator's minimum is 2.4 (`probe-results/hsqldb/`).
- **Derby**: edits can be lost, so it stays a sample
  ([#129](https://github.com/visdb-dev/seesaw/issues/129)); no java.time from the driver; numbers rows in primary key
  index order when only key columns are selected (`probe-results/derby/`).
- **PostgreSQL**: built in; TIME 24:00:00 reads as null, and the field warns
  ([#110](https://github.com/visdb-dev/seesaw/issues/110)); look-alikes
  (CockroachDB, Redshift, YugabyteDB, Greenplum) report "PostgreSQL" and
  are rejected by the built-in creator.
- **MySQL**: built in; Connector/J reports scale 0 for TIME(n) and DATETIME(n); the
  built-in class takes fraction digits from the precision. Numbers rows in index
  order without the `t.*` subquery.
- **MariaDB**: built in; use MariaDB Connector/J; MySQL's driver on a MariaDB server
  reports "MySQL" and the built-in creator throws.
- **Oracle**: built in; needs `oracle.jdbc.J2EE13Compliant=true`
  ([OracleDbSupport, Driver setting](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/OracleDbSupport.html#driver-setting));
  before 23 there is no BOOLEAN type.
- **SQL Server, SQLite, DuckDB**: unsupported, no scroll-insensitive
  updatable result sets ([#105](https://github.com/visdb-dev/seesaw/issues/105),
  [#113](https://github.com/visdb-dev/seesaw/issues/113),
  [#114](https://github.com/visdb-dev/seesaw/issues/114)).
- **Db2**: not probed yet ([#117](https://github.com/visdb-dev/seesaw/issues/117)).

## Tutorial: supporting a new database

Outline, from [seesaw-tools/README.md](../seesaw-tools/README.md) and
[CONTRIBUTING.md](../CONTRIBUTING.md#dbsupport):

1. Run DbSupportProbe; read "Needs attention" in the report.
2. Fix what it found, using the README's "Fix:" sections; finish the draft.
3. Check the draft with DbSupportVerify `--draft`, then `--creator`.
4. Register it in the application (position below 1000).
5. Send the report, or a sample pull request.

## FAQ candidates

- Why does SeeSaw stop at startup instead of running with a warning?
  (A misconfigured driver or a too-old server gives wrong results; see
  [NOTES/dbsupport-design.md](dbsupport-design.md#what-a-creator-does).)
- My database isn't listed; can I use SeeSaw? (`DbSupportBase` defaults,
  an ERROR in the log; run the probe.)
- Why isn't Derby built in? (Its driver can lose edits; see
  [contrib/dbsupport, Derby](../contrib/dbsupport/README.md#derby).)
