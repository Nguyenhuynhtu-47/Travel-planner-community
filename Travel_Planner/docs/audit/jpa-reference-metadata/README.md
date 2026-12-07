# Disposable JPA reference metadata — 2026-12-07

This is an **observed schema snapshot**, not a second desired-schema source and not an approved production cutover. It was captured after a guarded minimal Spring Boot/JPA `ddl-auto=create` bootstrap and `ddl-auto=validate` restart using Hibernate ORM 7.4.5.Final, MySQL Connector/J 9.7.0, MySQL 8.0.37. The target was a newly created `travel-jpa-only-*` container with `--tmpfs /var/lib/mysql` (1 GiB), no mounted volumes, a dynamically assigned loopback-only host port, and an initially empty `jpa_only_disposable` schema. Its database, user, hostname, version and zero-table precondition were independently checked before DDL. The normal application component scan and all migration/seed runners were excluded from this mapping rehearsal. No project datasource or `.env` was used.

The **parent TSV files are the historical generated-reference snapshot** (no application rows) and are not machine-readable as stored because their separators were escaped. The current strict format-v2 field layouts are documented here for reference; see the separate [valid v2 snapshot](v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md).

- `tables.tsv` (v2, 5 fields): table, engine, table collation, schema default character set, schema default collation.
- `columns.tsv` (v2, 13 fields): table, column, full `COLUMN_TYPE`, nullability, default, `EXTRA`, character set/collation, character length, numeric precision/scale, datetime precision, generation expression.
- `indexes.tsv` (v2, 9 fields): table, index, sequence, column, direction, uniqueness, prefix length, index type, expression.
- `fks.tsv` (8 fields): table, constraint, column sequence, child column, referenced table/column, update/delete rules.

The v2 disposable snapshot has **41 tables, 345 columns, 253 index-column rows, and 71 FK-column rows**. The `SchemaMetadataComparator` compares strict v2 exports read-only, reporting missing/extra/different rows; it has no database connection or DDL execution API. The parent files' matching historic counts do not make their malformed bytes valid comparator input. No current Local, Shared Test, or Production snapshot was compared.

Notable generated-versus-runner gaps requiring an owner decision and environment evidence:

- `activities.canonical_place_id` FK is generated with `NO ACTION`, while the old runner requests `ON DELETE SET NULL`.
- `places.administrative_area_id` FK is generated with `NO ACTION`, while its old runner requests `ON DELETE SET NULL`.
- Hibernate 7 produces native MySQL `enum(...)` for other `@Enumerated(STRING)` fields, e.g. `users.role/status` and `itineraries.status/visibility`; old runner SQL uses `VARCHAR` for some Entity-backed tables. No broad enum storage change was assumed.
- This disposable database inherited `utf8mb4_0900_ai_ci`; legacy runner CREATE statements for audit/settings specify `utf8mb4_unicode_ci`. There is no approved canonical collation yet.
- Successful Hibernate `validate` does not check all these details. The comparator has no protected-target input and cannot conclude production parity.

`ddl-auto=create` on a proven empty schema emitted 142 warnings while attempting to drop nonexistent foreign keys as part of Hibernate's create lifecycle; there were **zero non-drop FK DDL errors** in the successful final rehearsal. The first rehearsal failed at 40/41 tables because `AuditLog.createdAt` produced `datetime(6) DEFAULT CURRENT_TIMESTAMP` (invalid precision pairing in this MySQL target). The mapping was corrected to the runner's `DATETIME DEFAULT CURRENT_TIMESTAMP` and a new isolated target then created all 41 tables and passed `validate` without metadata changes. The rehearsal test remains opt-in and refuses missing identity/emptiness preconditions.

> [!WARNING]
> These exports are generated-reference evidence only. They do not prove compatibility with an existing or protected schema, resolved physical semantics, or production cutover readiness. Do not apply them as SQL or assume the disposable container and port still exist.


## Latest disposable refresh — 2026-12-07

The four TSVs above were regenerated from `information_schema` by the opt-in `JpaDisposableSchemaRehearsalTest` on a newly created `mysql:8.0.37` container. The container had a unique name and task label, a tmpfs-only data directory, no bind or named-volume mounts, and a dynamically assigned `127.0.0.1`-only port. The test verified the database name, current user, container hostname, server version, and zero initial tables before Hibernate DDL. Hibernate `create` produced all 41 Entity tables; the refreshed export contains 41 tables, 345 columns, 253 index-column rows, and 71 FK-column rows. The ten newly normalized runner-owned indexes are present with their expected names/columns. Hibernate `validate` passed, and the existing metadata comparison before/after validate was unchanged. A missing-column negative validation then failed as expected on `audit_logs.reason`. The disposable was removed after the test; the pre-existing `travel-migration-mysql` container was left untouched.

The schema TSVs were emitted immediately after Entity-only `create`/`validate`; the disposable was subsequently used by an updated rehearsal that booted the full `TravelPlannerApplication` twice with `ddl-auto=validate`. Both full startups succeeded and left the metadata unchanged; a synthetic dropped-column check then failed validation as expected. This verifies this source revision's full startup path on the disposable, but does not prove protected-environment compatibility or cutover readiness. No Local, Test, or Production database was accessed.


## Implementation follow-up — reference preservation

The disposable rehearsal now writes fresh per-run exports to `backend/target/disposable-test-runs/<runId>/reference-metadata/` instead of overwriting these canonical reference TSVs automatically. The canonical snapshot above remains the recorded MySQL 8.0.37 / Hibernate 7.4.5.Final / Connector/J 9.7.0 export. The ordinary full-suite launcher uses MySQL 8.0.36 and its run-specific exports are evidence for that test environment, not an implicit replacement for this version-pinned reference. No JPA Entity mappings were changed during the 2026-12-07 finalization follow-up; this canonical snapshot was therefore intentionally not regenerated.

## Serialization caveat and exporter follow-up — 2026-12-07

A byte-level inspection during the cutover-readiness follow-up found that the checked-in canonical TSV rows contain literal `\\t` sequences rather than actual tab characters. This conflicts with the historical prose above describing successful TSV comparisons: those earlier recorded runs do not establish that the checked-in files are valid comparator inputs. The files remain untouched; decode them for human inspection only and do not pass them to `SchemaMetadataComparator` until a separately reviewed refresh is approved. The regression test now confirms malformed escaped-delimiter rows are rejected.

The disposable exporter now includes schema defaults, per-column charset/collation and size/precision/generation details, index prefix/type/expression, and FK update/delete rules. It emits to run-specific `target` subdirectories and compares `entity-create` with `after-validate`. The final rehearsal completed on a fresh MySQL 8.0.36 tmpfs-only, loopback disposable; see the new [versioned v2 snapshot](v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md) for provenance, schema-format widths, counts and hashes. The old parent TSVs remain untouched and invalid comparator inputs; the new v2 snapshot is a separate review artifact, not a protected-environment baseline.
