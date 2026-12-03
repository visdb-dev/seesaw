# SwingSet: date/time values are java.time

SeeSaw now uses `java.time` for DATE, TIME and TIMESTAMP values. This note is
for the SwingSet wrapper (`SS-5-WRAPPER`) and for applications built on it.

## What changes

| Where | Before | Now |
|---|---|---|
| Date/time field value, `getValue()` | `java.sql.Date`, `Time`, `Timestamp` | `LocalDate`, `LocalTime`, `LocalDateTime` |
| Formatter `stringToValue` of a date/time field | the `java.sql` type | the `java.time` type |
| `getColumnObject()`, undo/redo, events | the `java.sql` type | the `java.time` type |
| SsTable cell value and `getColumnClass()` | the `java.sql` type | the `java.time` type |
| TIME fraction of a second | milliseconds at most | all of it |
| A TIMESTAMP in the JVM's DST gap, a date before 1582 | shifted when read | read as stored |

Values are written to the database as `java.time`; that needs a JDBC 4.2 driver.

## What breaks

- A cast to `java.sql.Date`, `java.sql.Time`, `java.sql.Timestamp` or
  `java.util.Date` fails with `ClassCastException`.
- `instanceof java.util.Date` is false.
- `equals` between a field value and a `java.sql` value is false.

SwingSet's own main code does not depend on the `java.sql` types; its tests did
(see below). `SSLGoodDatePicker` already reads a `LocalDate`.

## Choices

**1. Move to java.time (recommended).** Convert where `java.sql` types are
needed:

```java
java.sql.Date d = java.sql.Date.valueOf(localDate);
LocalDate ld = sqlDate.toLocalDate();
java.sql.Timestamp ts = java.sql.Timestamp.valueOf(localDateTime);
```

`dev.visdb.seesaw.datasources.ConvertType.convertToType(value, Class)` converts
between any of these; a `java.sql.Time` keeps its milliseconds.

**2. Interim: keep the java.sql types.** Call this once, before
`SeeSaw.init()` and before any component is bound:

```java
ConvertType.interimSetJavaDateTimeType(JDBCType.DATE, java.sql.Date.class);
ConvertType.interimSetJavaDateTimeType(JDBCType.TIME, java.sql.Time.class);
ConvertType.interimSetJavaDateTimeType(JDBCType.TIMESTAMP, java.sql.Timestamp.class);
```

It is `@Deprecated(forRemoval = true)` and will be removed soon. With it, a
TIME has only milliseconds again. Reads still go through `java.time`, so the
DST gap and dates before 1582 are read correctly.

## SwingSet tests

Run against this SeeSaw branch, `SS-5-WRAPPER` at 688288f:

| Setting | Result |
|---|---|
| Default, java.time | 21 of 24 pass |
| Interim java.sql types | 24 of 24 pass |

The three failures are in `LegacyCompatibilityTest`;
`assertDateParsing` and `defaultTimestampRoundTrip` assert
`assertInstanceOf(java.util.Date.class, ...)` on a parsed value:

- `dateFormattersAcceptValidDatesAndRejectImpossibleDates`
- `dateFormattersValidateWithDatabaseColumnTypes`
- `defaultTimestampRoundTrip`

For option 1, expect `Temporal` (or the specific `LocalDate`,
`LocalDateTime`) and compare `timestamp.toLocalDateTime()` with the value.

## Also

- `SSDateTimeFormatters.adapt` calls `setLenient(false)` only when the
  converter is a `DateFormatter`; it is now a `DateTimeConverter`, always
  strict, so that branch can be removed.
- Fields that are not a `DateTimeField` get the strict parse but not the
  check that the value fits the column (for example "DATE drops the time").
