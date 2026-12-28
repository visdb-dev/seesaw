# DbSupport: design notes

Why DbSupport, its tools and its samples are the way they are. How to
use them is in the javadoc and the READMEs:
[datasources.products](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html),
[contrib/dbsupport](../contrib/dbsupport/README.md),
[seesaw-tools](../seesaw-tools/README.md),
[CONTRIBUTING.md](../CONTRIBUTING.md#dbsupport).

## The pieces

- **Library** (`dev.visdb.seesaw.datasources`, `.products`):
  `DbSupport` answers how a database differs from what JDBC promises;
  `DbSupportFactory` picks one by the connection's product name;
  `DbSupportBase` holds the defaults; H2, HSQLDB, PostgreSQL, MySQL,
  MariaDB and Oracle are built in, a `DbSupport` and its creator each.
- **Tools** (`seesaw-tools`, checkout only): `DbSupportProbe` runs a fixed
  list of checks against a live database and writes `facts.json`, a
  Markdown report and a draft `DbSupport`. `DbSupportVerify` checks a
  `DbSupport`, or a creator, against a live database.
- **Samples** (`contrib/dbsupport`, not published): a `DbSupport` and its
  creator for a database that isn't built in, unregistered, to copy from
  GitHub, where one can appear between releases. Today only Derby, whose
  driver can lose edits
  ([#129](https://github.com/visdb-dev/seesaw/issues/129)). Also the saved
  probe results, the evidence for the built-in classes and the samples.

## Database ids

Packages, class names, labels and lookup use a short lowercase id
(`postgresql`, `sqlserver`, `db2`), from
`DbSupportFactory.databaseId(productName)`. Raw product names don't work
as ids: `Microsoft SQL Server` has spaces, Db2 reports
`DB2/LINUXX8664` (a slash, which makes a nested lookup path), and
the name varies by platform.

## Finding a creator

`DbSupportFactory` looks in `SS/DbSupport/<exact product name>`, then
`SS/DbSupport/<id>`, then `SS/DbSupport/any`. If no creator returns a
`DbSupport`, it uses `DbSupportBase` and logs an ERROR that links to the
package javadoc, "Adding a database". The exact name comes first so an application can target
one product precisely; the id catches the usual case; `any` is for
a creator that reads the metadata itself, such as for a fork. A built-in
creator returns null only for a database that isn't its own, so `any` isn't
reached for a built-in database: an application replaces a built-in creator
under `SS/DbSupport/<id>`, not under `any`. Whether the fallback should throw
instead is [#116](https://github.com/visdb-dev/seesaw/issues/116).

`position` only orders creators; the creator itself decides which
versions it accepts. Ranges: an application below 1000, creators from
another jar 5000 to 6999, the built-in creators unpositioned (so
last). A creator someone publishes in a jar of its own then beats the
built-in one, and the application still beats both.

## What a creator does

In order: identity (product, plus whatever tells look-alikes apart),
version, driver, then return a `DbSupport` or null. Each creator but H2's has
`MINIMUM` (the vendor's documented floor), `OLDEST` and `NEWEST` (the
range DbSupportVerify passed on). From `OLDEST` up it is used; between
`MINIMUM` and `OLDEST` with a WARNING; below `MINIMUM` it throws.

**SeeSaw doesn't run when it knows the results will be wrong.** A
misconfigured driver (Oracle with `J2EE13Compliant` off) or a server
too old is an ERROR, printed to stderr too, and an
`IllegalStateException`. SeeSaw never changes an application's driver
settings and never works around them. Every such message says how to
fix it and ends with a link to the javadoc or README section that explains the fix.

## Row numbers

`createRownumQuery` numbers each row by its position in the **unordered**
main query, not the sorted combo box list. `SyncManager` calls
`absolute(rown)` on the main row set and searches only if that misses.
Databases that answer from an index (H2, HSQLDB, MySQL, MariaDB, Derby
when only indexed columns are selected) number rows in index order, so
every row number query selects `t.*` in a subquery. The probe (P1) and
the verifier (V1) test this on an indexed table.

## Column facts

`DbSupport` methods take `ResultSetMetaData` and answer per column, with
per-type defaults; `RowSetOps.columnInfo(ResultSet, int)` is the cached
entry point. `ColumnInfo` carries the corrected column type, fraction
and integer digits, rounding, end of day and significant digits.
Rounding is `Optional<RoundingMode>`: empty means unknown, and the field
says "may round". How a field words the message is a formatting
decision, not DbSupport's.

A `DbSupport` method is added only when SeeSaw calls it. Until then the
probe records the fact, so the method can be filled in later from saved
results.

## Saved probe results

`contrib/dbsupport/probe-results/<id>/<db version>_<driver version>.json`
and `.md`, committed. When a method is added, `DbSupportProbe
--emit-from` reads them and prints that method's override for each
database; a database with no result for the fact is listed as needing
a run. A check that changes meaning gets a new version, and old
results are flagged "re-run to update".

## Unsupported databases

SeeSaw edits through a scroll-insensitive, updatable `JdbcRowSet`. Drivers
that can't give one are unsupported, and the probe stops early (exit 3)
and names the issue: SQL Server
([#105](https://github.com/visdb-dev/seesaw/issues/105)), SQLite
([#113](https://github.com/visdb-dev/seesaw/issues/113)), DuckDB
([#114](https://github.com/visdb-dev/seesaw/issues/114)). Db2 isn't
probed yet ([#117](https://github.com/visdb-dev/seesaw/issues/117)).

## CI

H2's and HSQLDB's contract tests run in every build. The Derby sample runs
in `dbsupport-embedded.yml`, weekly and on changes to the
sample, tools or `datasources`. Server databases run in Docker in
`dbsupport-servers.yml`, weekly and on manual dispatch, never on pull
requests, because they are slow.

## Later

Issues labeled `later`:

- [#119](https://github.com/visdb-dev/seesaw/issues/119) SyncManager: build the key-to-row map lazily
- [#120](https://github.com/visdb-dev/seesaw/issues/120) DbSupport: a column's collation
- [#121](https://github.com/visdb-dev/seesaw/issues/121) Application-side configuration for installation facts
- [#122](https://github.com/visdb-dev/seesaw/issues/122) Publish seesaw-tools and contrib/dbsupport to Maven Central
- [#124](https://github.com/visdb-dev/seesaw/issues/124) DbSupport: type map hook
- [#125](https://github.com/visdb-dev/seesaw/issues/125) INTERVAL and JSON columns
- [#116](https://github.com/visdb-dev/seesaw/issues/116) DbSupportFactory: throw instead of falling back
- [#110](https://github.com/visdb-dev/seesaw/issues/110) TIME stored as 24:00:00 reads back differently per driver
