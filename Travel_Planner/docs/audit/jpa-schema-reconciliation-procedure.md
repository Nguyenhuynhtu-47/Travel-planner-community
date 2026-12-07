# JPA Schema Reconciliation Procedure

## Scope and safety

This is a read-only metadata procedure. It must not execute DDL/DML, repair a schema, change settings, read application rows, or export secrets. Run only with environment-owner approval and a metadata-only account where available. A reconciliation report is evidence, not an instruction to apply changes.

Inputs must be kept separate and labeled by environment and capture time:

1. Reviewed Entity/schema contract for the exact release.
2. A fresh Hibernate-generated schema from a verified-empty disposable database using the pinned MySQL/Hibernate/Connector versions.
3. Authorized actual Local, Shared Test, or Production metadata, captured independently for each environment.
4. Historical parent reference TSVs only as contextual evidence. They contain literal `\\t` rather than tab delimiters and are not valid comparator inputs; see [reference metadata README](jpa-reference-metadata/README.md). A separate valid [format-v2 disposable snapshot](jpa-reference-metadata/v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md) now exists for review, but it is not a Local/Test/Production baseline. Do not rewrite the old files in place.

## Capture checklist

Record server/version, schema identity, capture timestamp, session charset/time zone, tool version, and operator. Capture only metadata from `information_schema` / database catalog:

- Schema defaults: default character set and collation.
- Tables: name, engine, table collation.
- Columns in ordinal order: name, full type, nullability, default, generated/extra attributes, character set/collation, length/precision/scale where applicable.
- Primary keys and unique/non-unique indexes: name, column order, direction, prefix length, index type.
- Foreign keys: ordered child/referenced columns, referenced table, update/delete rules.
- Other relevant objects: views, triggers, routines, events, checks, sequences, partitions, and vendor-specific objects. Record names/definitions only when authorized and redact literals/secrets.
- Defaults and timestamps: distinguish absent default, explicit `NULL`, expression defaults, fractional precision, generated values, and session/time-zone assumptions.

The disposable rehearsal exporter writes UTF-8 TSV using actual U+0009 field delimiters beneath `backend/target/disposable-test-runs/<run-id>/reference-metadata/`, with separate `entity-create` and `after-validate` directories. Format v2 has fixed row widths (tables 5, columns 13, indexes 9, FKs 8) and exports schema/table charset-collation, column charset/collation/length/precision/default/generation details, index prefix/type/expression/order/direction/uniqueness, and ordered FK actions. On MySQL 8.0.36 run `3eef95e2aa38`, A/B hashes matched for all four files and the comparator returned an empty drift list. This is only disposable verification, not a protected-environment collector or baseline.

## Comparison and classification

Compare independently captured metadata with the reviewed contract and fresh disposable Hibernate output. The comparator is read-only and compares full rows; it is not an auto-fixer or DDL generator. Validate delimiter/field completeness before interpreting output. Never compare environments by assuming parity.

Classify every difference:

- **SAFE TO ACCEPT** — demonstrably equivalent provider metadata or approved non-contractual difference, with evidence and reviewer.
- **REQUIRES DBA REVIEW** — engine/version, collation/charset, enum representation, timestamp/default behavior, FK action, index method/order, or legacy object decision is not explicitly approved.
- **DATA RECONCILIATION REQUIRED** — schema compatibility depends on legacy values, nulls, duplicates, orphan rows, or conversion/backfill.
- **BLOCKS CUTOVER** — entity-vs-database incompatibility, missing/unexplained objects, unsafe constraint enforcement, failed validation, absent baseline, or incomplete recovery/approval evidence.

No change is safe merely because Hibernate `validate` succeeds: it does not prove index semantics, defaults, FK actions, collation, or application-level data compatibility. For every discrepancy, retain the source rows, classification, rationale, owner, decision, and resolution evidence. Unknowns remain blockers.

## Acceptance gate

Cutover can be considered only when the exact environment has an authorized metadata baseline; all differences have signed classification/resolution; entity-generated schema is rehearsed on a pinned disposable server; Hibernate `validate` passes against the approved target; backup restore is demonstrated; and the environment-specific approvals and smoke/rollback criteria are complete. Otherwise remain **NOT READY**.

Related: [schema contract](jpa-schema-contract.md), [cutover runbook](jpa-only-cutover-runbook.md), [readiness matrix](jpa-environment-readiness-matrix.md).
