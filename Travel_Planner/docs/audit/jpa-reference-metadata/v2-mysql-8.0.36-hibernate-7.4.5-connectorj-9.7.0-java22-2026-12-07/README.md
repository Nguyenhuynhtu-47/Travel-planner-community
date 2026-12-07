# Versioned disposable metadata snapshot — format v2

**Status:** Review artifact only. This is generated-reference metadata from a fresh isolated disposable MySQL schema; it is not a Local, Shared Test, or Production baseline, nor an owner-approved schema contract. The prior canonical files in the parent directory remain untouched and retain their documented literal-`\\t` serialization defect.

## Provenance

- Capture date/time: 2026-12-07 (local runner time; see backend run record).
- Harness run ID: `3eef95e2aa38`.
- Target: generated `tp_it_3eef95e2aa38_rehearsal` schema in an isolated `mysql:8.0.36` container.
- Identity/precondition: harness recorded a 64-hex container ID, matching live server hostname, MySQL 8.0.36, generated database/user, zero tables across all generated schemas before bootstrap, loopback-only dynamic port, tmpfs-only MySQL data directory, and zero Docker mounts. Only the harness-owned container was removed after success (`cleanupComplete=true`).
- JDK: Java 22.0.2.
- Hibernate ORM: 7.4.5.Final.
- MySQL Connector/J: 9.7.0.
- Maven Wrapper: Maven 3.9.16.
- Spring Boot: 4.1.1.

The TSV files are a copy of snapshot A (`entity-create`) from the run-specific exports under `backend/target/disposable-test-runs/3eef95e2aa38/reference-metadata/`. Snapshot B (`after-validate`) was retained in `target` for the run; each corresponding file had the same SHA-256 as A, and the opt-in integration test's `SchemaMetadataComparator.compare(A, B)` returned no differences. Hibernate created 41 Entity tables; two minimal create/validate checks and two full-application validate startups were exercised. The test then intentionally dropped `audit_logs.reason` only in the disposable schema and confirmed `validate` rejected it.

## Format v2: UTF-8, actual TAB delimiters, CRLF lines

The exporter uses `SchemaMetadataTsvWriter.encodeRow`, which joins fields using the actual U+0009 tab character. Tab/CR/LF characters inside values are normalized to spaces so a value cannot corrupt the row layout. It writes UTF-8 with the platform line separator (CRLF on this Windows run); line endings are not used as field separators. Per-row field counts are strict and enforced by `SchemaMetadataComparator`.

- `tables.tsv` (5 fields): table, engine, table collation, schema default character set, schema default collation.
- `columns.tsv` (13 fields): table, column, `COLUMN_TYPE`, nullability, default (`<NULL>` sentinel), `EXTRA`, character set, collation, character maximum length, numeric precision, numeric scale, datetime precision, generation expression.
- `indexes.tsv` (9 fields): table, index, sequence, column (`<NULL>` if expression-only), direction, non-unique flag, prefix length, index type, expression.
- `fks.tsv` (8 fields): table, constraint, column sequence, child column, referenced table, referenced column, update rule, delete rule.

Rows are ordered by table and metadata ordinal/name. The comparator performs read-only file comparison; it neither connects to a database nor emits or executes DDL.

## Counts and equality evidence

| File | Rows | Fields per row | SHA-256 (A = B) |
|---|---:|---:|---|
| `tables.tsv` | 41 | 5 | `390A57FD4D79EFCC0251DBEB7F3AC552C2E7E5E377F13B62BB680B0102DD0121` |
| `columns.tsv` | 345 | 13 | `2DDCD002D1EF2A37677139EA44F2B205618460A31F174D03CA7A2904ECAF29B4` |
| `indexes.tsv` | 253 index-column rows | 9 | `C54E61EA09A235D1F7E0CD279D27D1C6C3C35D1DF8D8A16261F5A2878F87F2E9` |
| `fks.tsv` | 71 FK-column rows | 8 | `F77706CBEB83DE5C6A2F2EEF683E09637FAECB9F8AFEC927D7D84D8BD1D16496` |

The versioned TSV copy has actual tab bytes and CRLF line endings. Review it before considering it a reference artifact; do not replace or rename the parent canonical TSVs based on this disposable capture alone.

## Verification record

- `test-compile`: passed (452 main and 119 test sources compiled).
- Harness-time Surefire metadata suite: 8/8 passed (7 comparator + 1 writer); Failsafe `JpaDisposableSchemaRehearsalTest`: 1/1 passed. Harness summary: 9 total, 0 failures/errors/skips; bootstrap/Maven exit codes 0; cleanup complete.
- After the rehearsal, a composite-index-column-order test was added. The final standalone focused Surefire metadata suite passed 9/9 (8 comparator + 1 writer); final `test-compile` also passed.
- No full backend suite was run. No Local, Shared Test, Production, `.env`, or project credentials were accessed.

See [parent metadata README](../README.md), [reconciliation procedure](../../jpa-schema-reconciliation-procedure.md), and [readiness matrix](../../jpa-environment-readiness-matrix.md).
