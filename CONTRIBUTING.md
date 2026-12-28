# Contributing to SeeSaw

Thanks for helping. This page says where things go and what a pull
request needs. The DbSupport section covers database support, which
has its own tools and process.

## Questions, bugs and ideas

- **Questions** about using SeeSaw: ask in
  [Discussions](https://github.com/visdb-dev/seesaw/discussions).
- **Bugs**: open a [Bug report](https://github.com/visdb-dev/seesaw/issues/new?template=bug-report.yml).
  Give the SeeSaw version, the JDK, and the database and driver if one is
  involved, and include the exception and its stack trace.
- **Ideas**: open a [Feature request](https://github.com/visdb-dev/seesaw/issues/new?template=feature-request.yml).
  Describe the problem first; the solution can come later.
- **Database reports** from DbSupportProbe: see [DbSupport](#dbsupport) below.

## Building

[IDE_SETUP.md](IDE_SETUP.md) has the JDK and Maven versions, the build
commands and IDE setup. From the top of a checkout:

```sh
mvn -DskipTests install
mvn verify
```

## Pull requests

- Keep a pull request to one subject, in a few logical commits.
- Add or update tests for what you change. CI runs `mvn verify`.
- **Behavior changes.** Anything an application would notice (a new
  default, a new exception, a changed message, a component that renders
  differently) goes in [NOTES/NEXT_RELEASE](NOTES/NEXT_RELEASE), in the
  same pull request. Applications built on SeeSaw read it before
  upgrading.
- Public API gets javadoc. How-to material that changes with the tools
  goes in the module's README, and the javadoc links to it.

## DbSupport

SeeSaw asks a [`DbSupport`](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/DbSupport.html)
how a database differs from what JDBC promises. Several are built in, listed in the
[datasources.products javadoc](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases);
there are samples for others in
[contrib/dbsupport](contrib/dbsupport/README.md). They are written from what
[DbSupportProbe](seesaw-tools/README.md) found and checked with
[DbSupportVerify](seesaw-tools/README.md#dbsupportverify). The design and
its reasons are in [NOTES/dbsupport-design.md](NOTES/dbsupport-design.md).

There are two ways to help, depending on what you have.

### Send a probe report (no Java needed)

If you can reach a database, run DbSupportProbe against it (see
[seesaw-tools, Build and run](seesaw-tools/README.md#build-and-run)). Its
last lines link to the
[DbSupport report](https://github.com/visdb-dev/seesaw/issues/new?template=dbsupport-report.yml)
form: paste `report.md` there, then paste `facts.json` and the `verify.md`
of the DbSupportVerify run the probe suggests into comments (see
[Sending a report](seesaw-tools/README.md#sending-a-report)). Reports are most
useful for a database or version that the
[javadoc](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases) doesn't list, a fork or
cloud variant, or a `DbSupport` that fails DbSupportVerify on your version.

A maintainer adds the `db:<id>` label and turns reports into updates of
the built-in classes and samples.

### Send a sample, or a change to a DbSupport (pull request)

A new database starts as a sample, in
`contrib/dbsupport/src/main/java/dev/visdb/seesaw/contrib/dbsupport/<id>/`.
The built-in classes are in
`seesaw/src/main/java/dev/visdb/seesaw/datasources/products/`. A pull
request that adds or changes either includes, in its description:

- the probe report (`report.md`) for each version claimed, and its
  `facts.json` committed under
  [contrib/dbsupport/probe-results/&lt;id&gt;/](contrib/dbsupport/probe-results/)
  (DbSupportProbe `--save-to` writes it there);
- the output of `DbSupportVerify --creator <your creator>`, or without
  `--creator` for a built-in one, for each version claimed: every check passes, is an ISSUE or is not applicable;
- the database and driver versions, and any driver settings needed.

Reviewers check the creator against this list. The existing ones
follow it; [DerbyDbSupportCreator](contrib/dbsupport/src/main/java/dev/visdb/seesaw/contrib/dbsupport/derby/DerbyDbSupportCreator.java)
is the sample to copy.

1. **Identity.** It checks the product name, and anything else needed
   to tell look-alikes apart (PostgreSQL forks, MySQL's driver on a
   MariaDB server). Not its database: return null, with a WARNING if
   the product name claimed it.
2. **Versions.** `MINIMUM`, `OLDEST` and `NEWEST` constants, used as
   described in
   the package javadoc, [Versions](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#versions).
   Below `MINIMUM` it throws.
3. **Driver.** If the driver is misconfigured so that SeeSaw would give
   wrong results (Oracle's `J2EE13Compliant`), it logs an ERROR, prints it
   to stderr and throws `IllegalStateException`. It never changes the
   application's driver settings and never works around them.
4. **Messages.** Every ERROR, WARNING or exception it produces says what
   is wrong and how to fix it, and ends with a link to the javadoc or
   README section that explains it: for a built-in database the javadoc,
   for a sample the contrib/dbsupport README.
5. **No registration.** Sample creators have no `@ServiceProvider`; the javadoc
   shows the line an application adds, with a position below 1000.
6. **Final.** A sample's `DbSupport` and creator classes are `final`; see
   [From sample to built in](#from-sample-to-built-in).

The documentation is updated in the same pull request:

- **A sample:** its row in
  [contrib/dbsupport/README.md](contrib/dbsupport/README.md) and in the
  [contrib.dbsupport](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/contrib/dbsupport/package-summary.html)
  package javadoc.
- **A built-in database:** its class javadoc, "Watch out for" and "Status",
  which lists the versions DbSupportVerify passes on, newest first. Its row in
  the [datasources.products](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases)
  package javadoc takes the versions from its creator's constants; the
  driver version is text.
- **A database SeeSaw doesn't support:** its row in the datasources.products
  package javadoc.

### From sample to built in

H2, HSQLDB, PostgreSQL, MySQL, MariaDB and Oracle are built in: their
classes are in the seesaw jar, and DbSupportFactory picks them without the
application doing anything. Building in a sample needs:

- DbSupportVerify has no failures on at least one named database and driver
  version, recorded in the class javadoc. That includes the checks of the
  driver: Derby stays a sample because its driver can lose edits
  ([#129](https://github.com/visdb-dev/seesaw/issues/129));
- CI runs the verifier for that database, embedded or in a container.
  Where CI can't (Db2, licensed servers), two independent probe reports
  that agree;
- the creator rejects versions and forks it wasn't written for;
- a [NOTES/NEXT_RELEASE](NOTES/NEXT_RELEASE) entry, since a built-in
  creator changes behavior for every application on that database.

The classes move to `dev.visdb.seesaw.datasources.products`, in the same
pull request that removes the sample's package:

- the creator gets `@ServiceProvider(path = "SS/DbSupport/<id>",
  service = DbSupportCreator.class)`, with no `position`, so it's tried
  after everyone else's;
- the classes lose their `final`, and the creator's version checks move to
  the shared [CreatorChecks](seesaw/src/main/java/dev/visdb/seesaw/datasources/products/CreatorChecks.java);
- its row moves to the built-in table in the `datasources.products` package
  javadoc, and its notes from the contrib/dbsupport README to the class
  javadoc;
- `BuiltInCreatorsTest` checks that DbSupportFactory finds it, and
  seesaw-tools' `Samples` lists it as built in.

Applications that copied the sample keep working; their copy,
registered below 1000, is still tried first.

The sample classes are `final` because they may be moved or removed.

A report that a new database version fails becomes an
issue labeled `db:<id>`. The fix widens the creator's version check or
adds a class for that version.
