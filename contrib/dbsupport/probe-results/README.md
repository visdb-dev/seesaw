# DbSupportProbe results

Saved results from `DbSupportProbe` (see `seesaw-tools/README.md`), one
directory per database id: `<id>/<db version>_<driver version>.json` with
the matching `.md` report.

They are the evidence behind each DbSupport, built in or sample. The
databases and their status are listed in the
[datasources.products javadoc](https://visdb-dev.github.io/seesaw/dev/visdb/seesaw/datasources/products/package-summary.html#databases),
the samples in [contrib/dbsupport](../README.md). When `DbSupport` gets a
new method, `DbSupportProbe --emit-from contrib/dbsupport/probe-results
--method <name>` prints that method's override for every database here.

A report's "DbSupport chosen today" is the one SeeSaw picked on the day of the
run; some runs are from before that database was built in.

Add a result with `--save-to contrib/dbsupport/probe-results`. These are
source files only; nothing here is packaged.
