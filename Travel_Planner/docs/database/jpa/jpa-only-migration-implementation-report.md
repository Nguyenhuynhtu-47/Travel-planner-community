# JPA-Only Database Migration — Implementation Progress Report

## Final metadata-exporter rehearsal — 2026-12-07

- The old parent canonical TSV files were byte-checked and contain literal backslash + `t` separators (0 actual tab bytes), so the comparator correctly rejects them. This is an escaped-delimiter serialization defect; it is not explained by encoding/newlines. No archived generator provenance sufficient to name the exact historical command was found. Old files remain untouched.
- Exporter format v2 now writes actual tab characters joined in Java, UTF-8, and platform line endings; tabs/newlines embedded in field values are normalized. Column metadata covers full MySQL type, nullability, default, EXTRA, charset/collation, character length, numeric precision/scale, datetime precision, and generation expression. Index metadata includes sequence/order, direction, uniqueness, prefix, type, and expression. Table/schema charset-collation and FK ordering/actions are included.
- Guarded harness run `3eef95e2aa38`: MySQL 8.0.36, Hibernate ORM 7.4.5.Final, Connector/J 9.7.0, Java 22.0.2, Maven 3.9.16. Fresh generated database identity and empty-schema state passed; loopback-only dynamic port, tmpfs/no-mount storage, and ownership labels were verified. Hibernate create produced 41 tables; after `validate`, comparator A/B returned zero drift and the four TSV SHA-256 values matched exactly. The missing-column negative check failed validation as intended. Harness reports **9 tests, 0 failures/errors/skips**, exit 0, cleanup complete.
- Published a separate review artifact at [format-v2 snapshot](reference-metadata-v2.md), with 41 table rows, 345 column rows, 253 index-column rows, and 71 FK-column rows. It is not Local/Test/Production metadata or an approved physical schema contract.
- Strict comparator requires exact v2 widths (5/13/9/8 fields) and its tests cover missing/extra tables and columns, type/nullability changes, index mismatches/order, FK differences, charset/collation, index prefix/type, malformed short/escaped rows, and no output-file/DDL generation. `test-compile` passed (452 main + 119 test sources); final focused comparator/writer suite passed **9/9**. The rehearsal itself ran the previous focused set (8 Surefire + 1 Failsafe); the extra composite-index-order test was subsequently added and passed DB-free. No full Maven suite or protected-environment database was accessed.
- Cutover readiness remains **NOT READY** for Local, Shared Test, and Production pending separate authorized baselines, owner/DBA semantic decisions, backup/restore evidence, approvals, and recovery plans.


## Cutover-readiness and metadata-export follow-up — 2026-12-07

- Added environment-specific cutover, read-only reconciliation, backup/restore, and readiness documents: [cutover runbook](jpa-only-cutover-runbook.md), [reconciliation procedure](jpa-schema-reconciliation-procedure.md), [backup/restore checklist](jpa-backup-restore-checklist.md), and [readiness matrix](jpa-environment-readiness-matrix.md). Local, Shared Test, and Production are separately **NOT READY** because no authorized target metadata, environment-specific reconciliation, DBA approvals, or restore evidence was supplied or collected.
- Completed the test-only disposable exporter so each create/validate capture is written separately below the generated run's backend `target` path. Exports now include schema defaults and table collation/engine, column charset/collation, index prefix length/type/order/direction/uniqueness, and FK column order/update/delete rules. The rehearsal compares create versus post-validate metadata and cannot overwrite canonical TSVs.
- Added comparator regression coverage for extended metadata differences and malformed literal-backslash-t rows. Backend `test-compile` succeeded; the focused metadata tests passed **6/6**, and the broader DB-free schema/config ownership suite passed **31/31** (0 failures/errors/skips). No DB-backed rehearsal or full suite was run in this follow-up; no protected database was accessed.
- Byte-level inspection found the checked-in reference TSV snapshots contain literal `\\t` instead of actual tab bytes. Existing canonical files were not modified; they are invalid comparator inputs pending a separately reviewed refresh. Earlier README language suggesting comparator validity is superseded by the caveat in [reference metadata README](reference-metadata.md).
- The source/schema architecture is not changed by this documentation/exporter follow-up. `create` remains restricted to a positively identified empty disposable schema; existing schemas use `validate`; no `update`, migration framework, or DDL runner is reintroduced.


## Current finalization follow-up — 2026-12-07

Current-source review confirms 41 JPA table entities; the generated reference, mapping contract tests, and repository/service evidence do not support additional column/index/type/unique changes without a schema or owner decision. The four previously disputed relationships remain nullable and the Hibernate-generated MySQL FK behavior remains `NO ACTION`: Place delete is soft-hide; AdministrativeArea delete is soft-inactivation and is rejected while child areas or linked Places exist; administrative-area unlink explicitly sets the association to null. No hard-delete service exists for either parent. No FK action, cascade, enum JDBC type, collation, default, precision, column type, or uniqueness change was made.

The opt-in Destination→canonical Place backfill remains data-only, default-disabled, and fills only NULL canonical links where both legacy destination and place IDs exist. It preserves legacy objects; contraction remains permanently rejected. Its latest concurrency follow-up now acquires a strict MySQL named lock on the same JDBC session for the complete atomic transaction; independent-JVM behavior, rollback, process termination, and rerun idempotency were exercised on the disposable harness (details below). `admin_role_guard` is not referenced by current main application source; category icon is Entity-mapped; no archived SQL is executed.

Implemented safety changes in this follow-up:
- Default application datasource now requires explicit `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`; the localhost/project fallback was removed. `.env` loading remains optional and was not accessed. All profiles continue to use `ddl-auto=validate`.
- `JpaSchemaModeGuard` now requires an explicit datasource URL and blocks implicit database creation in either `spring.datasource.url` or `spring.datasource.hikari.jdbc-url`.
- Test datasource identity is pinned to the disposable launcher's MySQL 8.0.36 line. New focused tests first failed against the missing guards/version restriction and then passed.
- Disposable rehearsal metadata exports now go to the run-specific `backend/target/disposable-test-runs/<runId>/reference-metadata/` directory, avoiding automatic overwrite of the version-pinned reference TSVs.
- The legacy admin guard test label was corrected to describe the Entity-owned index/schema expectation, not a runtime table drop.

Focused DB-free verification passed **36/36** (0 failures/errors/skips) across mapping inventory, relationship/cascade/unique contracts, schema/index contracts, comparator, schema-mode/datasource guard, config, backfill, and runtime-DDL ownership. The subsequent two-run disposable MySQL verification completed successfully; exact run evidence is recorded below. No protected database, `.env`, credentials, or pre-existing Docker resource was accessed.

## Latest update — destination backfill concurrency verification (2026-12-07)

- `DestinationConsolidationMigrationRunner` now acquires MySQL `GET_LOCK('destination_consolidation_lock', 30)` on the exact JDBC connection it uses for the full transaction. Failure to acquire is fail-closed; the lock is explicitly released after commit/rollback, and a session is aborted rather than returned to the pool if explicit release fails. MySQL connection teardown releases the named lock after abrupt JVM termination. No Java monitor or in-memory lock is used.
- The runner's single `UPDATE ... JOIN` remains data-only and transactional: it changes only rows with `canonical_place_id IS NULL`, non-null legacy `destination_id`, and non-null `destinations.place_id`. Exceptions before commit roll back; the query is safe to rerun. No `CREATE`, `ALTER`, `DROP`, delete, or contraction was added.
- The disposable harness provisions a third generated schema, `tp_it_<runId>_backfill`, separate from the Entity-provisioned application schema and the DDL rehearsal schema. It verifies the live schema, user, container hostname, MySQL version, empty-schema precondition, loopback port and tmpfs/no-mount container before the test receives its generated credentials.
- Run `075e92c240aa` on MySQL 8.0.36 passed **395 Surefire + 5 Failsafe = 400 tests**, 0 failures/errors/skips. XML reconciliation: 60 Surefire reports and 2 Failsafe reports agree with `run-summary.json`; bootstrap and Maven exit codes were 0, `cleanupComplete=true`, and only owned container `tp-it-075e92c240aa` was removed. The targeted Failsafe set included both new cross-process scenarios and all 3 existing `AdminNamedLockMySqlTest` cases.
- The cross-process test proves JVM B's actual `GET_LOCK` statement is visible in MySQL `PROCESSLIST` while JVM A owns the named lock; B remains unable to finish until A releases, then acquires and safely reruns. Separate cases force-kill JVM A while it owns the lock, confirm MySQL releases it, inject a failure after the UPDATE and verify transaction rollback, retry successfully, and compare links/unmatched legacy rows before and after repeated runs.
- Source search found no other main-source writer/backfill for `activities.destination_id`; `SampleItineraryPlaceMigrationRunner` is a downstream consumer of `canonical_place_id`, and the application runner order places it after this runner. The advisory lock coordinates instances of this runner only, not arbitrary manual SQL or independently authored future writers.
- This is a focused regression run rather than the full Failsafe suite: all 395 Surefire tests ran, plus the 5 targeted MySQL integration tests. No protected database, `.env`, project credentials, pre-existing Docker resources or canonical metadata TSVs were accessed or changed.

## Latest update — backend test isolation and full-suite verification (2026-12-07)

- The backend Maven Wrapper was verified as Maven 3.9.16 on Java 22.0.2. `test-compile` rebuilt 452 main and 115 test source files successfully.
- A fresh two-run acceptance pass executed the full backend `mvn verify` suite on two independent, newly created MySQL 8.0.36 disposable containers. Each main schema started empty; containers used loopback-only dynamic ports and in-container tmpfs with no mounts.
- Both current runs reported **861 tests** (0 failures, 0 errors, 0 skipped). Each run-summary JSON was reconciled with all 109 archived XML reports. Bootstrap and Maven exit codes were 0; `cleanupComplete` was true and only the matching launcher-owned container was removed.
- Current run IDs and schema names: `02c735f5c28d` / `tp_it_02c735f5c28d_main`; `0f09ac9d5ba8` / `tp_it_0f09ac9d5ba8_main`. Prior recorded full-suite results (860 tests per run) remain historical and are superseded as the latest acceptance-run totals by these 861-test results.
- Fixed the stale seed-password expectation in `AdminSeedIdempotencyTest` to match the existing `DataSeeder` development password contract (`123456`). Fixed `ItineraryControllerTest`'s accented category fixture mapping, which had assigned the preferred and non-preferred itinerary categories to `Khác`; retained the explicit first-result assertion for the preferred category. No production password, recommendation logic, or schema behavior was changed for these test fixes.
- These tests verify the current suite's safe execution on the disposable harness; they do not certify a universal interceptor against arbitrary future direct connections. No `.env`, project credentials, protected database, or pre-existing Docker resource was accessed or modified. See [backend-test-database-isolation.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/backend-test-database-isolation.md) for harness properties, per-run totals, and safety details.


**Date:** 2026-12-07  
**Architecture:** JPA Entity mappings are the only schema definition authority. Hibernate `create` is reserved for a positively verified empty disposable schema; protected schemas use `validate`; no standalone SQL migration system is to be reintroduced.  
**Current overall status (supersedes historical status entries below):** **CODE-LEVEL JPA-ONLY AND DISPOSABLE VERIFICATION PASSED; PROTECTED-ENVIRONMENT CUTOVER NOT READY.** The current source audit found no executable runtime DDL in backend Java, no SQL DDL under application `src/main/resources`, and no SQL migration framework dependency. Default, test, and production properties use Hibernate `validate`; opt-in `create` is confined to a guarded disposable rehearsal. The full `TravelPlannerApplication` started twice against a newly identity-checked tmpfs/loopback disposable after Hibernate `create`; metadata remained unchanged and a deliberately missing mapped column was rejected by `validate`. Existing Local/Test/Production baselines, owner decisions for unresolved physical semantics, and DBA-approved reconciliation/backup/recovery procedure remain outstanding. No protected database or legacy object was accessed or altered.

## Safety and scope

- Follow-up implementation of [jpa-only-migration-cutover-plan.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/jpa-only-migration-cutover-plan.md), informed by [jpa-entity-audit-report.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/jpa-entity-audit-report.md).
- The independent SQL Migration Foundation remains frozen and was not restored, deleted, wired to the application, or extended.
- No Local, Test, Production, or disposable database was connected to, inspected, reset, or modified. No Hibernate schema generation or application startup was run. No `.env`, credential, Docker resource, or application datasource was accessed.
- No files were staged, committed, or pushed. Pre-existing unrelated worktree changes were preserved.

## Implemented change

`DataSeeder.run` returns immediately when `app.seed.enabled=false`, before transaction creation, lock acquisition, repository calls, or category seeding. The method is no longer annotated `@Transactional`; for the enabled path it requires a `PlatformTransactionManager` and wraps default-category and demo-data seeding in a `TransactionTemplate`, preserving one transaction while avoiding a transaction on the disabled path. The distributed advisory lock is acquired before the transaction and released in `finally`. The startup seed policy for protected environments remains an owner decision.

Database-independent tests verify the disabled category gate and absence of method-level transaction advice. Separate unit tests verify the disabled Administrative Area import and Place/Area linking gates do not touch the DataSource or linking service. A bean-factory test characterizes the two remaining pre-EntityManagerFactory dependencies and verifies that the two admin runners are ApplicationRunner-only. These tests do not start the application context or connect to a database.

## Phase status

| Plan phase | Status | Evidence / remaining gate |
|---|---|---|
| 0 — Decisions and evidence baseline | **BLOCKED** | No fresh per-environment approved object/data snapshots; owner decisions on FK actions, uniqueness scope, defaults, catalog/seed lifecycle, supported provider versions, and legacy objects remain unresolved. No database was accessed. |
| 1 — Entity normalization | **PARTIAL — updated 2026-12-07** | Eight Entities now have documented focused mapping normalization (AuditLog, SystemSetting, User, Itinerary, PasswordResetToken, EmailVerificationToken, UserSession, EmailChangeRequest); all 41 were audited and protected by source-contract tests. Remaining semantic and per-environment gates are in the latest addendum below. |
| 2 — Transfer schema ownership to Entities | **NOT STARTED** | All runner DDL remains; Admin User and Admin Itinerary callback lifecycle changed only. Required Entity-vs-runner structural parity has not been established. |
| 3 — Separate data jobs and seeding | **PARTIAL** | Disabled `DataSeeder` returns before transaction/lock/repository activity; enabled seed operations use an explicit transaction. Handle, email/token, Place/area, itinerary-place, catalog, and system-setting data operations remain as-is pending policy and migration. |
| 4 — Startup lifecycle | **PARTIAL** | Admin User and Admin Itinerary index/legacy operations now run only as ordered post-EMF `ApplicationRunner`s. Audit Log and System Setting retain dual callbacks and are the two remaining postprocessor dependencies. No Spring context startup or database-backed order proof was run; their source/BeanDefinition lifecycle contracts are unit-tested. |
| 5 — Read-only schema comparator | **PARTIAL** | The read-only TSV comparator and DB-free tests exist; no current Local/Test/Production snapshot was available or compared. |
| 6 — Disposable create/validate rehearsal | **PARTIAL — previous isolated evidence only** | A prior newly verified disposable MySQL rehearsal created/validated all 41 Entity tables; this task did not reuse that target or run new DDL. Full application/runners were excluded. |
| 7 — Existing-environment cutover | **BLOCKED / NOT RUN** | No protected target access or schema/data operation is authorized or performed. Requires independent reviewed baselines and approved deployment/recovery decisions. |
| 8 — Legacy cleanup | **NOT STARTED** | No runner, manual SQL resource, legacy object, or other source was removed. Physical legacy-object retirement remains outside this task’s safe boundary. |

## Startup lifecycle inventory and decisions

### Execution model

- There are **13 `ApplicationRunner` implementations** (12 `*MigrationRunner` classes plus `UserHandleBackfillRunner`) and **one `CommandLineRunner`** (`DataSeeder`). After this task, only `AuditLogMigrationRunner` and `SystemSettingMigrationRunner` among the migration runners also implement `InitializingBean`.
- `AuditSchemaDependsOnPostProcessor` adds those two remaining schema-provisioning beans to the EntityManagerFactory bean's `dependsOn`; their `afterPropertiesSet()` callbacks run before EMF and their `ApplicationRunner` callbacks repeat after context refresh at orders 7 and 10. `AdminUserMigrationRunner` and `AdminItineraryMigrationRunner` no longer implement `InitializingBean`; their unchanged SQL operations execute once as ApplicationRunners at orders 8 and 9, after EMF. `@Order` sequences ApplicationRunner callbacks only; it does not move them before EntityManagerFactory.
- Current ApplicationRunner order annotations: UserHandle 1; EmailVerification 2; PasswordReset 3; DestinationConsolidation and UserIdentity 4; AdministrativeArea, SampleItineraryPlace, and SessionAndEmailChange 5; PlaceAdministrativeArea 6; AuditLog 7; AdminUser 8; AdminItinerary 9; SystemSetting 10. `DataSeeder` has no explicit order. Equal-order runners have no stable relative ordering guarantee from these annotations alone.
- Two `@PostConstruct` methods exist: `SystemSettingServiceImpl.refreshCache()` reads `SystemSettingRepository` to prime runtime cache; `PasswordResetServiceImpl.validatePepperForProduction()` is configuration-only. One startup-scanned `@EventListener` (`ChatStompAuthInterceptor`) handles WebSocket disconnect/session cleanup, and six `@TransactionalEventListener` methods are transaction-completion callbacks rather than startup initialization. `AdminLockService` is runtime mutation coordination, not startup work.

### Runner classification

| Component(s) | Work classification / gate observation |
|---|---|
| `AdminItineraryMigrationRunner`, `AdminUserMigrationRunner`, `AuditLogMigrationRunner`, `PasswordResetMigrationRunner`, `SessionAndEmailChangeMigrationRunner`, `UserIdentityMigrationRunner` | Primarily schema DDL; several operations overlap Entity mappings. Audit Log remains pre-EMF. Admin User and Admin Itinerary index/legacy cleanup callbacks now run post-EMF. |
| `AdministrativeAreaMigrationRunner` | Mixed DDL, catalog validation/import/upsert and stale-record reconciliation/deletes. `app.administrative-areas.import.enabled` defaults false; when true it enables both DDL and catalog operations. |
| `PlaceAdministrativeAreaMigrationRunner` | Mixed DDL, trust updates, and service-driven place linking. `app.place-administrative-areas.linking.enabled` defaults false and skips DB/service work when disabled. |
| `DestinationConsolidationMigrationRunner` | Expand DDL/schema checks and canonical-place backfill execute regardless of `app.migration.contract-destination`; that flag gates only destructive contract/drop work. |
| `EmailVerificationMigrationRunner` | DDL plus verification/token state updates. Existing absence-of-token behavior can mark a user verified and remains a security/data-policy blocker. |
| `SystemSettingMigrationRunner` | DDL plus `INSERT IGNORE` defaults; remains pre-EMF and repeats as an ApplicationRunner. |
| `EmailVerificationMigrationRunner`, `UserHandleBackfillRunner`, `DestinationConsolidationMigrationRunner`, `SampleItineraryPlaceMigrationRunner`, `SystemSettingMigrationRunner` | Mixed DDL/DML for the first, second, third and fifth; `SampleItineraryPlaceMigrationRunner` is data-only. UserHandle combines DDL and repository/service backfill; sample-pair insertion does not filter soft-deleted activities/days. |
| `DataSeeder` | Optional demo/catalog seed. `app.seed.enabled` defaults true in the default profile and false in test/production properties; enabled behavior still requires an owner policy for reference-category seeding. |

**Count:** 12 of 13 `ApplicationRunner` components contain schema DDL; `SampleItineraryPlaceMigrationRunner` is the data-only exception. Several runners also perform data migration or initialization. No DDL statement or SQL resource was removed or altered in this task; Admin User/Itinerary lifecycle callbacks alone changed.

### Target lifecycle and postprocessor decision

Target order is: externally approved or Entity-provisioned schema → EntityManagerFactory / Hibernate `validate` → required data defaults and runtime cache readiness → explicitly opt-in backfill/catalog/seed jobs. This target has not been enabled: schema ownership transfer and parity are not yet established.

Retain `AuditSchemaDependsOnPostProcessor` with two edges: Audit Log and System Setting. Their Entity-mapped tables are still created/verified by the pre-EMF callback; without approved external provisioning, production `validate` can fail before their ApplicationRunner callbacks if a table is absent. Admin User and Admin Itinerary were moved post-EMF by removing `InitializingBean` and removing their processor edges—not by merely deleting `dependsOn`. They do not provide mapped tables or columns required for Hibernate validation. Their index DDL remains in Java temporarily because the `User` and `Itinerary` mappings do not declare those indexes; the legacy `admin_role_guard` drop remains unchanged and still requires old binaries to be stopped. Entity-owned indexes and a reviewed legacy retirement decision are still required before removing these runners/DDL. The updated unit test verifies the two remaining BeanDefinition edges and lifecycle interfaces, but does not prove a full Spring startup or runtime order.

## Pre-EntityManagerFactory dependency investigation

All four exact names were explicitly registered with `@Component("...")` and originally added by `AuditSchemaDependsOnPostProcessor`. After this task, only Audit Log and System Setting implement both `InitializingBean` and `ApplicationRunner`; Admin User and Admin Itinerary implement only `ApplicationRunner`. The two remaining `afterPropertiesSet()` callbacks invoke JDBC before EMF, and repeat after refresh at ApplicationRunner time. Admin index/legacy operations now run once after EMF. Direct dependencies are only `DataSource` (with test-compatibility `JdbcTemplate` constructors); none injects a JPA repository or service. The processor's remaining dependency edges establish a guaranteed pre-EMF order for the two table-provisioning callbacks.

### Per-bean inventory

| Bean / class | Lifecycle and trigger | DDL | DML | Entity and parity | JPA dependency / reason before EMF | If moved after EMF / replacement |
|---|---|---|---|---|---|---|
| `auditLogMigrationRunner` / `AuditLogMigrationRunner` | `InitializingBean.afterPropertiesSet` pre-EMF via processor; repeats as `ApplicationRunner` order 7. Direct `DataSource`; advisory lock `audit_log_migration_lock`. | Creates `audit_logs` when absent; when present, adds only missing `correlation_id VARCHAR(64)` and five named indexes (it does not repair other missing columns). It uses `GET_LOCK(...,15)`; if lock fails it proceeds only when table/correlation/index checks pass, otherwise throws a critical startup exception. Exact CREATE shape/indexes are listed below. No FK; PK is `log_id`. | None. | `AuditLog` maps all 14 SQL columns and same five index names. Column lengths/nullability/TEXT largely match. Index annotations omit SQL `DESC`; DDL has SQL defaults for `result_status` and `created_at` that mapping does not express. **ENTITY_PARTIAL.** | No JPA repository use inside runner. This callback makes the table available to the EntityManagerFactory under production `ddl-auto=validate`; if table is absent and no external provisioner exists, EMF validation fails. It is a duplicate runtime schema author, not a JPA dependency. | EMF validate can fail before a post-EMF callback if table is absent. Replacement: only remove table/index DDL after Entity schema contract and per-environment provisioning are approved; retain any data-independent schema readiness checks outside DDL authority if still justified. No safe replacement proven. |
| `adminUserMigrationRunner` / `AdminUserMigrationRunner` | ApplicationRunner order 8 only, after EMF. Direct `DataSource`; `admin_user_migration_lock`. | Creates named index `idx_users_admin_filter` on existing `users(role, status, created_at DESC)`; drops `admin_role_guard` if present. On lock failure it continues only when the legacy table is absent and the expected index is present (or `users` is absent), otherwise it fails startup. It skips index creation when `users` is absent; because this now runs post-EMF, a fresh Entity-created `users` table is visible to this pass. No users table/column DDL. | None. | `User` maps `users` and those index columns, but has no `@Table(indexes=...)` declaration. `admin_role_guard` has no Entity and no current Java consumer outside this runner/comment. Index **ENTITY_PARTIAL**; legacy table drop **NOT_ENTITY_SCHEMA** and destructive. | Not required for EntityManager validation (index and legacy table are not mapped); no JPA repository call. The legacy lifecycle executed this before EMF; this task moved the unchanged callback to post-EMF order 8. Class comment requires old application versions be stopped because they require the guard table. | Post-EMF index creation is compatible with Hibernate validation, while the DDL remains a temporary Java schema author until index ownership moves to `User`. The drop now occurs after EMF but during the ordered ApplicationRunner phase; the documented old-binary shutdown precondition remains. Whether the embedded server can accept traffic before those runners complete was not verified with a Spring context/readiness probe. Replacement: declare the approved index in Entity normalization, then retire the legacy cleanup only after explicit deployment approval and tests. This task changed lifecycle, not the DROP statement or target database. |
| `adminItineraryMigrationRunner` / `AdminItineraryMigrationRunner` | ApplicationRunner order 9 only, after EMF. Direct `DataSource`; `admin_itinerary_migration_lock`. | Creates `idx_itineraries_admin_query` on existing `itineraries(status, visibility, created_at DESC)`. If the table is absent it is a no-op; a failed lock is tolerated only if the index is already present (or the table is absent), otherwise it fails startup. Post-EMF ordering means the fresh Entity-created table is visible. No table/column DDL. | None. | `Itinerary` maps all three indexed columns but no corresponding `@Table(indexes=...)`. **ENTITY_PARTIAL** for the index; no FK, unique, default, or composite key is created beyond this performance index. | Not required for EntityManager validation; no JPA repository call. The legacy lifecycle ran this before EMF; it now executes as ordered post-EMF runner 9 so the existing index operation is preserved without gating schema validation. | The callback now runs as ApplicationRunner after EMF; validation does not require the performance index. This leaves a temporary Java DDL authority. Replacement: resolve query/ordering intent and declare the index in Entity normalization, then remove this DDL callback. |
| `systemSettingMigrationRunner` / `SystemSettingMigrationRunner` | Pre-EMF `afterPropertiesSet`; repeats at ApplicationRunner order 10. Direct `DataSource`; `system_setting_migration_lock`. | Creates `system_settings` with seven columns: `setting_key VARCHAR(100)` PK, `setting_value TEXT NOT NULL`, `setting_group VARCHAR(50) NOT NULL`, nullable `description VARCHAR(255)`, `value_type VARCHAR(20) NOT NULL DEFAULT 'STRING'`, `updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP`, nullable `updated_by VARCHAR(50)`. No FK/index/composite/other unique constraint. | `INSERT IGNORE` of five defaults, preserving existing keys: moderation threshold `5`, geo confidence `0.85`, max image size `2`, maintenance mode `false`, maintenance message (Vietnamese). No backfill. The five JDBC inserts are sequential and have no explicit transaction, so a later failure can leave a partially seeded set. Lock failure logs and returns without table/seed; other failures throw. | `SystemSetting` maps the same table/columns, lengths, nullability, `TEXT`, and PK; Entity lifecycle sets `updatedAt`, while `@Builder.Default` provides Java default `valueType`. SQL defaults/`ON UPDATE` and timestamp precision are not fully represented. **ENTITY_PARTIAL** for storage metadata; the five inserts are **DATA_OPERATION**. | No repository is called by runner; service `@PostConstruct` reads repository only after EMF/repository creation. This runner supplies table before production `validate` and seeds defaults before cache priming. Missing table makes validate fail. If seed moves after EMF, `refreshCache()` ordering must be addressed; current getters have read-through DB/default fallback, but no post-seed cache refresh is currently triggered. | Replacement: after Entity schema parity and approved table provisioning, remove CREATE TABLE from runtime Java; keep INSERT IGNORE defaults as a post-EMF data initializer, explicitly order it and refresh cache (or prove read-through behavior sufficient) with regression tests. No safe extraction yet because table/default parity and lifecycle are not verified. |

### DDL-to-Entity parity matrix

| DDL operation | Classification | Mapping evidence / gaps | Current disposition |
|---|---|---|---|
| `audit_logs` CREATE TABLE, add `correlation_id`, five indexes | **ENTITY_PARTIAL** | `AuditLog` has `@Entity @Table(name="audit_logs")`; primary-key identity and all fields map to SQL columns. `actor_id` intentionally has no `User` relationship/FK. `@Index.columnList` uses ascending/default direction while SQL uses `created_at DESC`. SQL defaults `result_status='SUCCESS'`, `created_at=CURRENT_TIMESTAMP` are represented as Java `@PrePersist` behavior, not SQL defaults. A `columnDefinition`/SQL default mismatch could affect non-JPA writers. No extra unique/FK/composite key in runner. | Retain dependency pending metadata contract and approved external schema baseline. Hibernate `validate` does not prove index order, FK actions, or defaults. |
| `users` `idx_users_admin_filter(role,status,created_at DESC)` | **ENTITY_PARTIAL** (index); `DROP admin_role_guard` is **NOT_ENTITY_SCHEMA** | `User` maps columns and type fields but declares no index. No `admin_role_guard` Entity found; current Java references are limited to the migration/comment. Index is not checked by Hibernate validate. | Callback now runs post-EMF; DDL remains temporary until index is Entity-owned. Legacy-table drop remains unchanged and deployment-gated; no table was dropped in this task. |
| `itineraries` `idx_itineraries_admin_query(status,visibility,created_at DESC)` | **ENTITY_PARTIAL** (index) | `Itinerary` maps the columns but declares no corresponding index. DDL has no table/column, FK, unique, or default changes. | Callback now runs post-EMF; DDL remains temporary until query/index semantics are accepted and Entity mapping owns it. |
| `system_settings` CREATE TABLE | **ENTITY_PARTIAL** | `SystemSetting` maps table, PK and columns; DDL has SQL default and update-time behavior not fully represented in annotations. No other indexes/FKs/uniques/composite keys. | Keep pre-EMF creation fallback until entity parity and controlled `create`/`validate` provisioning are approved. |
| Five `system_settings` INSERT IGNORE defaults | **DATA_OPERATION** | Data, not schema. Existing values win; no transformation/backfill. | Preserve. Move after EMF only with order/cache-readiness tests. |

### Column-level parity details

**`audit_logs` — runner CREATE shape vs `AuditLog`:**

| SQL column | Runner SQL shape | Entity mapping | Result |
|---|---|---|---|
| `log_id` | `BIGINT AUTO_INCREMENT PRIMARY KEY` | `Long`, `@Id`, `@GeneratedValue(IDENTITY)`, column not updatable | Covered |
| `actor_id` | `INT NOT NULL` | `Integer`, required; intentionally scalar, no `User` relationship/FK | Covered; no FK in runner |
| `actor_username` | `VARCHAR(50) NOT NULL` | `String`, length 50, not null | Covered |
| `action_type` | `VARCHAR(50) NOT NULL` | `AuditActionType`, `EnumType.STRING`, length 50, not null | Covered |
| `target_type` | `VARCHAR(50) NOT NULL` | `AuditTargetType`, `EnumType.STRING`, length 50, not null | Covered |
| `target_id` | `VARCHAR(100) NOT NULL` | `String`, length 100, not null | Covered |
| `reason` | `VARCHAR(255) NULL` | `String`, length 255, nullable | Covered |
| `result_status` | `VARCHAR(30) NOT NULL DEFAULT 'SUCCESS'` | `AuditResultStatus`, string enum, length 30; builder/`@PrePersist` default, no SQL default mapping | Partial: DB default absent in Entity |
| `before_data_json`, `after_data_json` | `TEXT NULL` | `String`, `columnDefinition="TEXT"` | Covered |
| `ip_address` | `VARCHAR(45) NULL` | `String`, length 45 | Covered |
| `user_agent` | `VARCHAR(255) NULL` | `String`, length 255 | Covered |
| `correlation_id` | `VARCHAR(64) NULL`; existing-table path adds this column when absent | `String`, length 64 | Covered by mapping; old schema is upgraded only for this missing column |
| `created_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP` | `LocalDateTime`, not null; `@PrePersist` assigns JVM time, no SQL default | Partial: SQL default/storage precision not mapped |

The table uses InnoDB / `utf8mb4_unicode_ci`, not declared by `AuditLog`. Five same-named non-unique indexes exist in Entity annotations and runner SQL: `(actor_id,created_at)`, `(action_type,created_at)`, `(target_type,target_id,created_at)`, `(created_at)`, `(correlation_id)`. Runner SQL applies `DESC` to created-at keys; Entity `@Index.columnList` does not. There is no FK, additional unique constraint, or other composite key.

**`users` and `itineraries` — index-only operations:** `AdminUserMigrationRunner` creates non-unique `idx_users_admin_filter(role,status,created_at DESC)` only if the `users` table already exists, then drops `admin_role_guard` if present. `User` maps role/status as string enums (length 20) and `created_at` as required `LocalDateTime`, but declares no table index. No `admin_role_guard` Entity or current Java consumer was found; its column schema is not represented and is not needed by current mapped entities. `AdminItineraryMigrationRunner` creates non-unique `idx_itineraries_admin_query(status,visibility,created_at DESC)` only if `itineraries` exists. `Itinerary` maps status and visibility as string enums (length 20) and `created_at` as required `LocalDateTime`, but declares no matching index. Neither runner changes table columns, PKs, FKs, unique constraints, defaults, or data. Both indexes are **ENTITY_PARTIAL** schema objects; `admin_role_guard` retirement is **NOT_ENTITY_SCHEMA**. Index direction/query-plan parity remains unverified without metadata query/baseline evidence; no DB was inspected.

**`system_settings` — runner CREATE shape vs `SystemSetting`:**

| SQL column | Runner SQL shape | Entity mapping | Result |
|---|---|---|---|
| `setting_key` | `VARCHAR(100) PRIMARY KEY` | `String`, `@Id`, length 100, not null | Covered |
| `setting_value` | `TEXT NOT NULL` | `String`, `columnDefinition="TEXT"`, not null | Covered |
| `setting_group` | `VARCHAR(50) NOT NULL` | `String`, length 50, not null | Covered |
| `description` | `VARCHAR(255) NULL` | `String`, length 255 | Covered |
| `value_type` | `VARCHAR(20) NOT NULL DEFAULT 'STRING'` | `String`, length 20, not null; Lombok builder default only | Partial: DB default is not mapped and `@PrePersist` does not enforce it |
| `updated_at` | `DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | `LocalDateTime`, not null; `@PrePersist/@PreUpdate` assign JVM time | Partial: SQL default/ON UPDATE and precision are not mapped |
| `updated_by` | `VARCHAR(50) NULL` | `String`, length 50 | Covered |

No non-PK index, FK, composite key, or additional unique constraint is created. Engine/charset/collation are also not represented by the Entity. All five default inserts explicitly supply `updated_at=NOW()` and `updated_by='SYSTEM'`; they are data operations and preserve existing values with `INSERT IGNORE`.

> [!IMPORTANT]
> Production uses `spring.jpa.hibernate.ddl-auto=validate`; this validates Hibernate-mapped schema compatibility, not that index definitions/order, FK actions, engine/collation, or SQL defaults match runner SQL. The default/test property remains `update`, but was not changed or executed in this task.

### Call-chain and lifecycle findings

- The four runner callbacks use JDBC and metadata only. No constructor/service injection reaches a JPA repository before EMF. `SystemSettingServiceImpl.refreshCache()` is the only relevant database-reading `@PostConstruct`; it runs after the EntityManagerFactory/repositories are available. It reads already seeded rows under the current pre-EMF setup. `getCachedOrDb()` falls back to repository lookup and application defaults when cache entries are missing; whether this is sufficient after post-EMF seeding must be tested before reordering.
- Other startup hooks remain outside these four explicit dependencies: `PasswordResetServiceImpl.validatePepperForProduction()` is configuration-only; `DataSeeder` is a `CommandLineRunner` and runs after all `ApplicationRunner`s; WebSocket and transactional event listeners are runtime callbacks. No other `@DependsOn` or pre-EMF JPA repository access was identified in the scanned backend source.
- Current order is datasource → two forced runner initialization callbacks (Audit Log and System Setting) → EntityManagerFactory initialization/production validation → context refresh → `ApplicationRunner`s: user/data jobs at orders 1–6, Audit Log recheck at 7, Admin User index/legacy action at 8, Admin Itinerary index at 9, System Setting recheck at 10 → `CommandLineRunner` seed. The exact runtime order has not been proven with a Spring context.
- Target order remains datasource → EntityManagerFactory create/validate from the approved schema contract → post-EMF data migrations/default catalog → cache readiness → opt-in seed/runtime initialization. It is not yet safe to move the Audit Log/System Setting table provisioning or System Setting defaults until table metadata, defaults, cache behavior and production baselines are resolved.

### Decision and blockers

**Two callbacks moved; two dependencies remain.** `AdminUserMigrationRunner` and `AdminItineraryMigrationRunner` no longer execute from `InitializingBean`; they retain their same ordered ApplicationRunner callback after EMF, and all SQL behavior is unchanged. This is a lifecycle separation only, not JPA schema ownership: the two index DDLs remain Java-owned until Entity Mapping Normalization. The User migration's legacy drop remains deployment-gated. `AuditLogMigrationRunner` and `SystemSettingMigrationRunner` remain pre-EMF because each creates an Entity-mapped table that production `validate` currently expects; table ownership/provisioning and full metadata parity have not yet transferred. Thus the postprocessor is still needed and cannot yet be removed.

No DDL/DML statement, data transformation, seed, catalog synchronization, SQL resource, entity mapping, datasource setting, or physical legacy object was changed. Two runner lifecycle callbacks were moved from `InitializingBean` to the existing post-EMF ApplicationRunner phase. No database, `.env`, Docker volume, or project credential was accessed. Existing DB-backed runner tests were not run because their Spring contexts target configured MySQL databases; use only a verified synthetic disposable target if integration proof is later required.

### Conditions before Entity Mapping Normalization

1. Resolve owner/DBA decisions from the cutover plan: index/query intent and sort direction; SQL default/update-time semantics; supported MySQL/Hibernate versions; whether `admin_role_guard` is retired and old binaries are stopped; required system-setting seed/cache behavior.
2. Obtain an approved, read-only per-environment schema/object baseline without reading `.env` or connecting to a protected DB in this task.
3. Specify the explicit one-time schema provisioning/cutover path so Production `validate` does not depend on runtime Java DDL.
4. For any disposable create/validate test, independently verify database identity, emptiness, synthetic-only data and volume isolation before use; otherwise continue with mocks/fixtures only.
5. During Entity normalization, add the approved index/default metadata and mapping-level regression tests; do not remove the remaining Audit Log/System Setting pre-EMF callbacks or the postprocessor until parity and lifecycle order tests pass. Remove or redesign the admin runners only after their DDL is Entity-owned and legacy retirement is approved.

### Feature gates and limitations

- `app.seed.enabled`: default false in `DataSeeder`, default profile config sets `${APP_SEED_ENABLED:true}`, test/production set false. Disabled path now returns before transaction/DB work; enabled path seeds default categories and demo data atomically. Whether reference categories belong in Production is unresolved.
- `app.administrative-areas.import.enabled`: defaults false; disabled gate was tested to make no DataSource call. Enabled path includes DDL and catalog import/reconciliation, not merely data import.
- `app.place-administrative-areas.linking.enabled`: defaults false; disabled gate was tested to make no DataSource or service calls. Enabled path also performs DDL and trust updates.
- `app.migration.contract-destination`: defaults false in code and is not a general off switch; expand checks and backfill still run. No synthetic global gate was invented.
- `spring.jpa.hibernate.ddl-auto` remains unchanged (`update` in default/test, `validate` in production); changing it was outside this task.

## Verification actually performed

**TDD evidence:** The prior seeder gate test first failed for its `@Transactional` assertion, then passed after moving enabled work into `TransactionTemplate` (see the prior dated log entry). For this task, first changed the lifecycle contract test to expect only the Audit Log/System Setting edges and Admin User/Itinerary ApplicationRunner-only classes. RED: 3 tests, 1 failure because the processor still added four edges. After removing the two admin `InitializingBean` callbacks and their processor edges while retaining their ApplicationRunner callbacks, the selected suite passed.

```powershell
& '.\Travel_Planner\backend\mvnw.cmd' '-f' 'Travel_Planner/backend/pom.xml' '-Dtest=DataSeederStartupGateTest,StartupLifecycleGateTest' test
```

- **GREEN:** 5 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`. Covered disabled seeding, absence of transaction annotation, disabled catalog import with no DataSource interaction, disabled place-area linking with no DataSource/service interaction, the two remaining EntityManagerFactory `dependsOn` names, and ApplicationRunner-only lifecycle for the two admin runners.
- Maven compiled 98 test sources. Existing deprecation/unchecked warnings and Mockito/JDK dynamic-agent warnings were informational.
- Tests were isolated unit tests only: no Spring Boot context, project datasource, database, application startup, Hibernate DDL, full test suite, or create/validate rehearsal was run. `DestinationConsolidationMigrationRunner` semantics were confirmed from source; no unsafe characterization test invoked its SQL path. No dedicated safe `SystemSettingMigrationRunner` behavior test or Entity-vs-DDL metadata parity test exists yet. Admin runner SQL integration tests and audit production-validation tests use Spring contexts/configured database paths and were intentionally not run.
- **Compile:** `& '.\Travel_Planner\backend\mvnw.cmd' '-f' 'Travel_Planner/backend/pom.xml' 'test-compile'` completed with `BUILD SUCCESS` (main and test compile phases; Maven reported sources up to date after the preceding test compile). `git diff --check` exited 0; it emitted only the existing line-ending warning for the unrelated Android `problems-report.html`.

## Remaining readiness gates

The implementation is not a completed JPA-only transition. Before attempting further schema-authority changes, resolve the owner decisions in plan § open questions and obtain the required authorized read-only environment evidence. Then continue with mapping-contract tests, runner-by-runner DDL/data separation, a replacement lifecycle for required defaults/cache initialization, comparator tests, and a positively identified synthetic-only disposable MySQL create/validate rehearsal. Do not remove `AuditSchemaDependsOnPostProcessor` or infer the disposable target from historical logs. Do not tou# TASK: Resolve Pre-EntityManagerFactory Dependencies — JPA-Only Transition

## 1. Mục tiêu

Tiếp tục triển khai kế hoạch JPA-only cho Travel Planner.

Tình trạng hiện tại:

- `DataSeeder` đã có startup gate.
- Khi `app.seed.enabled=false`, không thực hiện transaction hoặc advisory-lock work.
- Khi bật seed, category và demo-data seeding sử dụng `TransactionTemplate` để bảo đảm atomicity.
- Các regression tests liên quan đã đạt 5/5.
- `AuditSchemaDependsOnPostProcessor` vẫn được giữ lại.
- Bốn dependency trước EntityManagerFactory vẫn cần thiết theo lifecycle hiện tại.
- Chưa thực hiện Spring Context startup, database rehearsal hoặc Hibernate DDL verification.

**Mục tiêu nhiệm vụ:** Điều tra và xử lý an toàn bốn dependency đang khiến `AuditSchemaDependsOnPostProcessor` phải tồn tại.

Không được mặc định rằng phải xóa post processor. Chỉ loại bỏ khi đã chứng minh các dependency không còn cần thiết.

## 2. Đọc tài liệu trước khi triển khai

Đọc:

- `AGENTS.md`.
- `docs/database/jpa/only-migration-cutover-plan.md`.
- `docs/database/jpa/only-migration-implementation-report.md`.
- `docs/database/jpa/entity-audit-report.md`.
- `docs/ai/09-development-log.md`.

Kiểm tra toàn bộ source code liên quan:

- `AuditSchemaDependsOnPostProcessor`.
- Bốn bean dependency mà post processor đang xử lý.
- Các `*MigrationRunner`.
- `UserHandleBackfillRunner`.
- Các JPA Entity tương ứng.
- Các Repository và Service được gọi gián tiếp.
- Hibernate và datasource configuration.
- Các `@DependsOn`, `@PostConstruct`, `InitializingBean`, `ApplicationRunner`, `CommandLineRunner`.

Không chỉ đọc riêng bốn runner. Phải truy vết đầy đủ call chain và side effects.

## 3. Phase A — Dependency investigation

Đối với từng dependency, lập bảng:

| Nội dung | Yêu cầu |
|---|---|
| Bean | Tên bean chính xác |
| Class | Class triển khai |
| Lifecycle | Thời điểm được gọi |
| Trigger | Thành phần nào kích hoạt |
| DDL | Những thao tác schema |
| DML | Những thao tác dữ liệu |
| Entity mapping | Entity tương ứng |
| Repository dependency | Có phụ thuộc JPA không |
| Reason for pre-JPA | Vì sao phải chạy trước EntityManagerFactory |
| Consequence | Điều gì xảy ra nếu chuyển sang post-JPA |
| Replacement | Cơ chế thay thế đề xuất |

Phải xác định rõ:

1. Runner đang tạo bảng hoặc cột nào?
2. Những bảng/cột đó đã được Entity biểu diễn đầy đủ chưa?
3. Runner có tạo index, FK, unique constraint hoặc default mà Entity chưa khai báo không?
4. Runner có thực hiện backfill hoặc data transformation không?
5. Có thành phần nào đang truy cập bảng trước khi Hibernate tạo schema không?
6. Có service nào vô tình khởi tạo JPA repository trước EntityManagerFactory không?
7. Có dependency nào chỉ tồn tại do thiết kế lifecycle cũ?

Không suy đoán dựa trên tên class.

## 4. Phase B — Schema parity analysis

Với từng DDL operation, đối chiếu:

- Entity table mapping.
- Column name.
- SQL data type.
- Length và precision.
- Nullable.
- Primary key.
- Foreign key.
- FK delete/update behavior.
- Index.
- Unique constraint.
- SQL default.
- Composite key.
- Các annotation Hibernate đặc biệt.

Phân loại từng DDL:

- `ENTITY_COVERED`: Entity đã biểu diễn đầy đủ.
- `ENTITY_PARTIAL`: Entity mới biểu diễn một phần.
- `NOT_ENTITY_SCHEMA`: Object không thuộc phạm vi Entity.
- `DATA_OPERATION`: Không phải DDL, thuộc data migration hoặc seed.
- `UNKNOWN`: Chưa đủ bằng chứng.

Đặc biệt không được coi Hibernate `validate` là công cụ xác minh đầy đủ index, FK actions, SQL defaults hoặc các thuộc tính metadata khác.

Nếu cần, xây dựng bảng đối chiếu metadata dự kiến. Không thực hiện DDL để kiểm tra.

## 5. Phase C — Thiết kế lifecycle thay thế

Đề xuất execution order mục tiêu:

1. Datasource initialization.
2. Hibernate EntityManagerFactory initialization và schema validation/creation theo môi trường.
3. Data migration/backfill sau khi schema readiness được xác nhận.
4. Catalog synchronization và seed theo feature flags.
5. Runtime initialization.

Đây là execution order mục tiêu, không được áp dụng máy móc nếu dependency thực tế không phù hợp.

Với mỗi dependency, chọn một trong các hướng:

### Option A — Chuyển sang post-EntityManagerFactory

Áp dụng khi:

- DDL đã được Entity quản lý đầy đủ hoặc không còn cần thiết.
- Runner chỉ còn DML.
- Data migration có thể chạy sau khi schema sẵn sàng.
- Không phát sinh vòng lặp dependency.

### Option B — Tách DDL và DML

Áp dụng khi runner vừa tạo schema vừa chuyển đổi dữ liệu.

Tách thành:

- Schema ownership: chuyển sang JPA Entity.
- Data operation: giữ lại dưới dạng service/runner riêng.

Không được xóa backfill hoặc data transformation chỉ vì phần DDL đã chuyển sang Entity.

### Option C — Giữ pre-JPA dependency tạm thời

Áp dụng khi:

- Entity chưa thể biểu diễn đầy đủ schema.
- Có dependency thực sự cần thiết trước EntityManagerFactory.
- Chưa có phương án thay thế đã kiểm chứng.

Nếu chọn Option C, phải ghi rõ blocker và điều kiện để loại bỏ dependency trong tương lai.

### Option D — Loại bỏ dependency

Chỉ áp dụng khi chứng minh:

- Không còn DDL/DML cần thực hiện ở lifecycle đó.
- Không có thành phần nào phụ thuộc vào side effect của bean.
- Không gây lỗi startup.
- Không làm mất chức năng nghiệp vụ.

## 6. Phase D — Refactor có kiểm soát

Sau khi hoàn thành investigation và parity analysis:

- Triển khai những thay đổi có đủ bằng chứng an toàn.
- Tách DDL khỏi DML khi phù hợp.
- Chuyển data-only runner sang post-JPA khi dependency cho phép.
- Chuẩn hóa dependency injection và lifecycle.
- Loại bỏ các dependency không còn cần thiết.
- Giữ nguyên các dependency chưa đủ điều kiện thay thế.

Không xóa hoặc thay đổi đồng loạt bốn runner.

Không tạo thêm migration framework hoặc SQL DDL runner mới.

Không chuyển DDL sang một service Java khác rồi coi đó là đã hoàn thành JPA-only.

## 7. Phase E — Xử lý AuditSchemaDependsOnPostProcessor

Đánh giá lại post processor sau khi refactor.

Chỉ được loại bỏ khi:

- Không còn bean nào cần chạy trước EntityManagerFactory do schema dependency.
- Không có DDL runner cần chạy trước Hibernate.
- Các data migration đã được chuyển sang lifecycle phù hợp.
- Không có circular dependency.
- Có regression tests chứng minh execution order mới.
- Không làm mất chức năng startup hiện có.

Nếu chưa đạt, giữ lại và cập nhật tài liệu về các dependency còn tồn tại.

Không được xóa post processor chỉ để làm code sạch hơn.

## 8. Phase F — Testing

Viết regression tests phù hợp với kiến trúc thực tế.

### Unit tests

- Kiểm tra runner không còn thực hiện DDL thuộc Entity.
- Kiểm tra data migration vẫn được gọi đúng.
- Kiểm tra feature disabled không truy vấn hoặc ghi dữ liệu không cần thiết.
- Kiểm tra lỗi migration không bị nuốt.
- Kiểm tra transaction boundary nếu runner có nhiều thao tác DML.

### Lifecycle tests

Nếu có thể thực hiện an toàn, bổ sung test xác minh:

- Hibernate schema initialization hoàn tất trước data migration.
- Data migration không chạy trước schema readiness.
- Seed chạy theo đúng feature flag.
- Runtime initialization không chạy sai thứ tự.
- Không có circular dependency.
- Post processor có thể được loại bỏ nếu đã đủ điều kiện.

Ưu tiên test độc lập, có thể mock hoặc sử dụng test fixture.

Không giả lập thành công bằng assertion không kiểm tra behavior thực tế.

## 9. Giới hạn an toàn

Trong nhiệm vụ này:

- Không đọc `.env`.
- Không kết nối database Local `travel_planner`.
- Không kết nối Test `travel_planner_test`.
- Không kết nối Production.
- Không chạy DDL hoặc DML trên database dự án.
- Không chạy Hibernate `create`, `create-drop`, `update`.
- Không reset Docker database hoặc volume.
- Không xóa bảng/cột/index/FK.
- Không xóa SQL resources khi chưa xác minh vai trò.
- Không thay đổi nghiệp vụ hoặc dữ liệu hiện có.

Nếu cần database integration test, chỉ sử dụng disposable MySQL đã xác minh:

- Database độc lập.
- Không chứa dữ liệu dự án.
- Không dùng chung volume với database dự án.
- Kết nối và credentials được xác minh rõ ràng.

Nếu không chứng minh được tính cô lập, không chạy test cần database.

## 10. Cập nhật tài liệu

Cập nhật:

`docs/database/jpa/only-migration-implementation-report.md`

Bổ sung:

1. Bốn dependency được điều tra.
2. Dependency inventory.
3. DDL/DML breakdown.
4. Schema parity matrix.
5. Lifecycle cũ và lifecycle mục tiêu.
6. Những dependency đã chuyển.
7. Những dependency còn giữ.
8. Trạng thái `AuditSchemaDependsOnPostProcessor`.
9. Regression tests.
10. Blocker còn lại.

Cập nhật:

`docs/ai/09-development-log.md`

Không tạo thêm nhiều báo cáo nhỏ không cần thiết.

## 11. Acceptance Criteria

Chỉ đánh dấu DONE khi:

- Đã xác định chính xác cả bốn dependency.
- Đã truy vết đầy đủ side effects.
- Đã đối chiếu DDL với Entity.
- Đã phân biệt DDL và DML.
- Đã có lifecycle thay thế được kiểm chứng hoặc có lý do rõ ràng để giữ dependency.
- Không mất backfill, seed hoặc catalog synchronization.
- Regression tests đạt.
- Không có database dự án bị truy cập hoặc thay đổi.
- Báo cáo phản ánh đúng mức độ xác minh.

Nếu chưa đạt, ghi `PARTIAL` hoặc `BLOCKED`.

## 12. Final Report

Báo cáo ngắn gọn:

- Bốn dependency là những bean nào?
- DDL/DML của từng bean?
- Schema parity hiện tại?
- Dependency nào đã chuyển sang post-JPA?
- Dependency nào vẫn phải giữ pre-JPA?
- `AuditSchemaDependsOnPostProcessor` còn cần không? Vì sao?
- Các thay đổi source code.
- Test results.
- Git status.
- Những blocker trước Entity Mapping Normalization.

**Không stage, commit hoặc push.**

Bảo toàn toàn bộ thay đổi có sẵn trong worktree, bao gồm cả file untracked và các thay đổi không thuộc phạm vi nhiệm vụ.

Không tuyên bố JPA-only hoàn thành chỉ vì post processor đã được xóa.

**Sau khi hoàn tất, dừng lại và cập nhật điều kiện bắt đầu Phase Entity Mapping Normalization.**ch Local/Test/Production.


## Entity Mapping Normalization — AuditLog and SystemSetting (2026-12-07)

**Status: PARTIAL; schema ownership transfer is not verified.** Scope was limited to `AuditLog` and `SystemSetting`; no other Entity was modified.

### Implemented

- `AuditLog` now declares the same five named indexes and `DESC` direction on each `created_at` index column as `AuditLogMigrationRunner`. The correlation index remains unchanged; no query-plan or index removal inference was made.
- Added Hibernate `@ColumnDefault` metadata for `result_status='SUCCESS'` and `created_at=CURRENT_TIMESTAMP`. Existing builder and `@PrePersist` behavior remains, including the strict-action check and append-only restrictions.
- `SystemSetting.value_type` now declares the SQL default `'STRING'` and its save callback supplies `STRING` when the field is explicitly null. `updated_at` now carries the runner's MySQL column definition, `DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP`; the Java callback still assigns `LocalDateTime.now()` for JPA writes.
- Added `EntitySchemaContractTest` to assert the named/directed indexes, SQL defaults, SQL timestamp definition, and retained Java lifecycle defaults.

### Setting seed, cache, and runner disposition

The existing five `INSERT IGNORE` setting seeds, values, descriptions, advisory-lock behavior, and pre-EntityManagerFactory timing were not changed. The seed runner remains pre-EMF and retains its ApplicationRunner callback; `SystemSettingServiceImpl.refreshCache()` continues to initialize after those seeds. This preserves the currently observed seed-before-cache order and avoids introducing an EMF/repository dependency cycle while the schema runner is still an EMF dependency. The inserts remain sequential without an explicit all-or-nothing transaction; that existing partial-seed-on-failure risk is not represented as fixed or tested here.

Neither `AuditLogMigrationRunner` nor `SystemSettingMigrationRunner` Java DDL was removed. Both still provision tables required by the current `ddl-auto=validate` startup path when external provisioning is absent. Mapping parity is improved, but a static contract test cannot verify emitted physical MySQL metadata or replace a controlled empty-disposable-schema create/validate rehearsal. Consequently `AuditSchemaDependsOnPostProcessor` remains required for these two beans; its earlier AuditLog/SystemSetting `dependsOn` edges are not changed.

### Evidence and verification status

- **IMPLEMENTED:** Entity mapping corrections and focused test source described above.
- **TESTED:** TDD RED ran before the mapping edits (3 tests; missing annotation/direction contracts failed). GREEN: `& '.\\Travel_Planner\\backend\\mvnw.cmd' -f 'Travel_Planner/backend/pom.xml' '-Dtest=EntitySchemaContractTest' test` passed **3/3**, 0 failures/errors/skips. `test-compile` completed with `BUILD SUCCESS`.
- **VERIFIED:** Source-to-runner contract comparison and Maven dependency resolution identify Hibernate ORM `7.4.5.Final`. This is code/dependency evidence only, not proof of generated schema.
- **BLOCKED / NOT RUN:** No MySQL metadata verification, Hibernate `create`/`validate`, application startup, DB-backed test, or query-plan analysis was performed. The MySQL runtime version and an approved, isolated disposable target remain unverified. No protected or project database was accessed.

The existing seed lifecycle and DDL are intentionally retained until the target MySQL/provider contract, provisioning/cutover path, and disposable create/validate results are reviewed. Do not mark the JPA-only transition complete or proceed to the remaining Entities based on these mapping tests alone.


## End-to-end implementation continuation — 2026-12-07

> [!WARNING]
> **PARTIAL, not a JPA-only cutover.** This dated section supersedes older status statements above where source/configuration has changed. Existing Local, Test and Production databases were not connected to or modified. The full application, runtime runners, seed/cache and existing-environment reconciliation have not yet passed an end-to-end rehearsal.

### Implemented in this continuation

- Added exact non-unique `@Index` mappings for `User.idx_users_admin_filter(role,status,created_at DESC)` and `Itinerary.idx_itineraries_admin_query(status,visibility,created_at DESC)`. These still have temporary duplicate Java DDL owners in the admin runners until existing-environment reconciliation.
- Corrected `AuditLog.createdAt` from Hibernate's invalid `datetime(6) DEFAULT CURRENT_TIMESTAMP` output to the runner's `DATETIME DEFAULT CURRENT_TIMESTAMP`, retaining Java `@PrePersist` assignment. Explicitly pinned `action_type`, `target_type` and `result_status` to JDBC `VARCHAR`; Hibernate 7 otherwise generated native MySQL enums, unlike the AuditLog runner's `VARCHAR(50/50/30)`. The five previously normalized directed indexes and defaults were preserved.
- Replaced default/test `ddl-auto=update` with `validate`, changed their fallback JDBC URL from `createDatabaseIfNotExist=true` to `false`, and added `JpaSchemaModeGuard` as an ordinary-app BeanFactoryPostProcessor. It rejects non-`validate` mode, alternate Hibernate/JPA schema-generation overrides, `spring.jpa.generate-ddl=true`, and effective datasource URLs requesting implicit database creation. The guarded disposable minimal JPA context deliberately does not scan this ordinary-app component. This guard does **not** disable the still-present Java DDL runners.
- Removed only the automatic `DROP TABLE admin_role_guard` branch from `AdminUserMigrationRunner` and stopped treating a retained legacy guard table as incomplete schema. The `users` admin index DDL remains. Physical retirement of that non-Entity legacy table is a separate approved one-time operation, not startup behavior.
- Fixed a full-recompile error in the pre-existing uncommitted `DataSeeder` change: `@Transactional` remains on `seedData()`, but its import had been removed. Restored the import only; startup gate and transaction-template behavior were not rewritten.
- Added a read-only TSV `SchemaMetadataComparator` comparing table engine/collation, column physical type/null/default/extra, ordered index columns/direction/non-unique flag, and ordered FK columns/update/delete rules. It reports absent/different rows without DB access or DDL. It is a reference-versus-candidate snapshot comparator, **not** a parallel desired-schema specification. Added database-free tests and an opt-in, identity-gated disposable JPA rehearsal test.

### Actual disposable create/validate evidence and limits

- Provisioned a new MySQL 8.0.37 Docker container with a unique `travel-jpa-only-*` name, `--tmpfs /var/lib/mysql:rw,size=1g`, no mounted volumes, and an ephemeral loopback-only host port. Verified `DATABASE()=jpa_only_disposable`, `CURRENT_USER()=jpa_rehearsal@%`, hostname equal to the container ID prefix, MySQL version 8.0.37, and zero tables before Hibernate DDL. A random credential was held in a Windows DPAPI scratch file, never printed; that secret was removed after the owned disposable was stopped. No existing Docker container or project database was reset.
- The first mapping-only `create` rehearsal produced 40/41 tables: `audit_logs` failed with `Invalid default value for 'created_at'`. After the timestamp correction, a **new** positively isolated empty target created 41/41 tables; a subsequent `validate` context succeeded and a JDBC metadata snapshot remained identical before/after validation. The final snapshot contains 41 tables, 345 columns, 246 index-column rows, 71 FK-column rows. The successful create log had 142 warnings from Hibernate attempting to drop nonexistent FKs on the empty schema, but zero non-drop-FK DDL errors. This was a minimal JPA context without the application's component-scanned runners/services, not a full Travel Planner startup.
- On a separate newly isolated synthetic target, the same create/validate flow passed; the test then deliberately removed the empty synthetic `audit_logs.reason` column and confirmed `validate` failed with `Schema validation: missing column [reason] in table [audit_logs]`. This negative DDL was **only** on the verified disposable schema. The owned disposable container was stopped after the test.
- Generated `information_schema` TSV exports are in [reference-metadata.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/reference-metadata.md). The comparator reported exactly three AuditLog enum storage-column changes between pre- and post-`VARCHAR` synthetic snapshots, and zero drift when comparing the final reference to itself. No current Local/Test/Production snapshot was supplied or compared.
- The generated schema reveals unresolved semantic differences: `activities.canonical_place_id` and `places.administrative_area_id` FKs are `NO ACTION`, while Java runner SQL requests `ON DELETE SET NULL`; other string enum mappings still render native MySQL `enum(...)`; generated collation is `utf8mb4_0900_ai_ci` while audit/settings runner SQL specifies `utf8mb4_unicode_ci`. Hibernate `validate` does not check those properties. Do not unilaterally alter FK delete behavior, uniqueness, collation or enum storage without owner decisions and protected-target baselines.

### Current completion matrix

| Hạng mục | Trạng thái | Bằng chứng |
|---|---|---|
| Entity schema contract | **PARTIAL** | 41 mappings booted and tables generated; only AuditLog, SystemSetting, User and Itinerary had focused corrections. FK action, enum, collation, default/unique/cascade decisions remain. |
| DDL ownership transfer | **BLOCKED** | Eleven of the twelve `*MigrationRunner` classes plus `UserHandleBackfillRunner` still contain Entity-overlapping DDL; `SampleItineraryPlaceMigrationRunner` is data-only. Admin User automatic legacy DROP alone was removed. No Entity DDL runner was retired. |
| Runner lifecycle | **PARTIAL** | Prior Admin User/Itinerary post-EMF changes retained; AuditLog/SystemSetting still pre-EMF and postprocessor retains two edges. No full startup/readiness proof. |
| Data lifecycle | **PARTIAL** | Prior DataSeeder gate/transaction retained; five SystemSetting `INSERT IGNORE` defaults still run with pre-EMF schema creation. Backfill/catalog/seed ordering, atomicity and multi-process behavior not verified. |
| Hibernate create | **PARTIAL** | 41/41 tables generated on positively verified empty MySQL 8.0.37 through minimal JPA context; not the full application and semantic drift remains. |
| Hibernate validate | **PARTIAL** | Passed on the generated schema without metadata changes; intentional missing `audit_logs.reason` was rejected. No existing-environment validate. |
| Metadata comparison | **PARTIAL** | Read-only comparator and synthetic snapshot comparison tested; no authorized protected-target snapshot or resolved drift policy. |
| Regression tests | **PARTIAL** | 19 selected DB-free unit tests and one explicit disposable rehearsal test passed. Destructive/shared-DB legacy tests and full suite intentionally not run. |
| Production cutover readiness | **BLOCKED** | No per-environment baseline, reviewed DBA one-time delta, backup/restore proof, compatible rollout, data semantics approvals or DDL-free full startup. |

### Runner disposition and next safe work

- **Still pre-EMF:** `AuditLogMigrationRunner` (table, correlation column and indexes), `SystemSettingMigrationRunner` (table plus five default inserts). `AuditSchemaDependsOnPostProcessor` remains with these two dependencies. Removing them now could break `validate` on an unreconciled existing schema and move setting seeds behind cache initialization.
- **Still post-EMF DDL:** `AdminUserMigrationRunner` (admin index only, no legacy drop), `AdminItineraryMigrationRunner` (admin index), `PasswordResetMigrationRunner`, `SessionAndEmailChangeMigrationRunner`, `UserIdentityMigrationRunner`. The latter three remain pure schema bootstrap/repair; no data portion was removed by this task.
- **Mixed DDL/data still present:** `DestinationConsolidationMigrationRunner`, `EmailVerificationMigrationRunner`, `AdministrativeAreaMigrationRunner`, `PlaceAdministrativeAreaMigrationRunner`, `UserHandleBackfillRunner`. Their backfills/catalog operations must not be deleted with DDL; destructive destination contract remains disabled by default, but other expand/data work is still active. `SampleItineraryPlaceMigrationRunner` is data-only. Manual `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` overlaps an Entity column, while `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` is a legacy one-time cleanup resource; neither was executed or removed.
- **High-risk blockers:** `EmailVerificationMigrationRunner` can infer user verification from absence of token and can query the token table before ensuring it exists; `AdministrativeAreaMigrationRunner` can delete stale catalog rows when enabled; the default/test mode change may make unreconciled schemas fail closed. Existing DB-backed tests include `AuditLogProductionValidationTest`, which explicitly drops an audit table on its configured datasource: never run it against a shared/project schema. A full integration suite must be re-harnessed to target separately identified disposable databases before execution.

**Safe verification commands actually executed:** selected Maven suite `-Dtest=AdminUserLegacySafetyTest,JpaSchemaModeGuardTest,SchemaMetadataComparatorTest,EntitySchemaContractTest,SchemaModeConfigurationTest,DataSeederStartupGateTest,StartupLifecycleGateTest test` → **19/19 passed**; `test-compile` → **BUILD SUCCESS**. Opt-in `-Dtest=JpaDisposableSchemaRehearsalTest test` → **1/1 passed** on the positively isolated target including deliberate negative validate. Expected TDD RED failures preceded each focused mapping/guard/comparator/legacy-safety correction. `git diff --check` exited 0 (only a pre-existing unrelated Android report line-ending warning). No `.env`, protected database, project credential, full application startup, Git staging, commit or push occurred.

**Next handoff:** Resolve the FK/enum/collation/uniqueness/data-policy decisions; obtain approved read-only target snapshots and backup/restore evidence; separate data work and eliminate runner DDL one component at a time with tests; then re-run a full DDL-free application lifecycle on a fresh isolated MySQL and a protected-schema `validate` rehearsal. Do not call JPA-only complete until the matrix can be promoted with real evidence.

## Schema reconciliation and DDL ownership transfer investigation — 2026-12-07

**Status: PARTIAL / BLOCKED for existing environments. No existing database was connected to or changed during this investigation.** This is a source-and-disposable-reference comparison, not a completed Local/Test/Production reconciliation or authorization to retire a runner.

### Read-only environment baselines

| Environment | Current identity / metadata baseline | Comparison to Hibernate reference | Result |
|---|---|---|---|
| Local | No current approved endpoint, schema and read-only connection identity supplied in this task. The 2026-12-06 local `travel_audit` snapshot in `duplicate-activity-canonical-place-fk-audit.md` is historical and narrowly scoped; it cannot certify current state. | Not run. | **NOT VERIFIED** |
| Test | No distinct approved read-only target or independently captured current metadata snapshot supplied. | Not run. | **NOT VERIFIED** |
| Production | No production access grant or operator-produced metadata snapshot supplied. | Not run. | **NOT VERIFIED** |

Only `DB_PASSWORD` was present among the inspected connection-variable *names* in the current process environment; no value was printed, and its presence does not identify or authorize any target. Project `.env` and project credentials were not opened. The reference exports under `artifacts/database/reference-metadata/` are from an isolated, now-stopped MySQL 8.0.37 disposable schema, **not** any of these environments. Thus no table/column/PK/index/FK/default/collation or legacy-object state is established for a current existing database. A comparator cannot legitimately report an existing-environment delta without separate per-environment snapshots.

### Known reference-versus-source semantic gaps (not target-environment drift)

| Object | Hibernate-generated reference | Existing Runner SQL / historical observation | Classification and gate |
|---|---|---|---|
| `activities.canonical_place_id → places.place_id` | Named `FK9hr1wllp7504fng6emkgehkqm`, `NO ACTION` update/delete. | `DestinationConsolidationMigrationRunner` requests `fk_activities_canonical_place ON DELETE SET NULL`. Historical local audit observed both differently named constraints; current presence unknown. | **Owner decision + data-risk gate.** Normal Place delete soft-hides; Activity keeps independent location snapshots. Decide whether hard-delete fallback should detach or prohibit; inventory *all* Place references and duplicate FK definitions in each target before a reviewed repair. Do not add a second FK by name-only check. |
| `places.administrative_area_id → administrative_areas.area_id` | Named `fk_places_admin_area`, `NO ACTION` update/delete. | `PlaceAdministrativeAreaMigrationRunner` requests the same FK name with `ON DELETE SET NULL`. | **Owner decision + data-risk gate.** Admin-area deletion soft-inactivates and refuses linked Places, so hard-delete action is not exercised by normal API. Decide fallback policy; inspect each target's actual FK definition and linked-row policy before any replacement. |
| `@Enumerated(STRING)` physical storage | All 30 string-enumerated fields across 19 model files were inventoried: 27 native MySQL `enum(...)` columns remain after the three AuditLog fields were pinned to `varchar`. Examples: `users.role/status`, `itineraries.status/visibility`, `administrative_areas.area_type/status/trust_classification`, and `user_sessions.status`. | Area and session/email-change runner CREATE statements specify `VARCHAR` and some literal SQL defaults; no current target-column baseline or approved cross-environment enum conversion. | **Compatibility gate.** Native enum ordering/accepted values, JDBC behavior, collation-sensitive comparison, SQL defaults and future enum evolution may differ. Do not mass-pin to `VARCHAR` or change existing storage until each exact column and consumer is reviewed. |
| Table collation | The disposable schema inherited `utf8mb4_0900_ai_ci`, including `audit_logs` and `system_settings`. | Those runners' CREATE statements specify `utf8mb4_unicode_ci`. | **Owner decision.** Confirm supported MySQL versions, per-target table/column collation, and case/accent uniqueness/query behavior; an inheritance difference is not proof of an intended default. No automatic conversion. |

The enum audit also identified adjacent non-enum/default drift: `administrative_areas.source` is an Entity `String` and generated nullable `varchar(50)` without a SQL default, while the area runner declares `NOT NULL DEFAULT 'GSO_2025'`; `email_verification_tokens.token_type` has a runner SQL default; generated `system_settings.value_type` retains its explicitly mapped `'STRING'` default. Java initializer values are not proof of a database default. The 27 native-enum reference columns have `<NULL>` SQL defaults, including fields for which runners specify `ACTIVE`, `PENDING`, or trust defaults. These need per-column baseline and owner review; neither defaults nor collation may be normalized merely to silence comparison.

Source tracing confirms `PlaceServiceImpl` uses status `HIDDEN` rather than hard deletion and `AdministrativeAreaServiceImpl` uses `INACTIVE` while rejecting linked Places. `Activity` holds nullable canonical association plus independent location snapshots. These facts narrow the normal-service impact but do not approve a hard-delete FK action. The historical duplicate-FK audit recommended a versioned migration owner under the *former* architecture; its live observation remains useful history, but that recommendation is superseded by the agreed Entity-only ownership decision. Any one-time target repair is separately reviewed DBA work, not a restarted migration framework.

### Ownership gate and verification boundary

The source still contains the eleven DDL-bearing `*MigrationRunner` classes plus `UserHandleBackfillRunner`; `SampleItineraryPlaceMigrationRunner` remains data-only. The exact retirement gates are:

| Component | Present startup work / disposition gate |
|---|---|
| `AdminItineraryMigrationRunner`, `AdminUserMigrationRunner` | Pure index DDL remains despite new Entity index annotations; confirm actual ordered/directed non-unique index definition in every environment before removal. The latter no longer auto-drops the legacy `admin_role_guard`. |
| `AuditLogMigrationRunner` | Pre-EMF table/correlation/index DDL; remove only after exact field/default/index parity and independent provisioning. Preserve audit services and existing rows. |
| `PasswordResetMigrationRunner`, `SessionAndEmailChangeMigrationRunner`, `UserIdentityMigrationRunner` | Table/FK/index bootstrap checked mostly by table existence; require entire metadata contract plus session/token/identity compatibility, not a table-presence shortcut. |
| `DestinationConsolidationMigrationRunner` | Expand column/FK/index DDL and canonical-link backfill; optional contract can drop destination FKs/columns/table. Keep contract disabled; inspect snapshots/provider IDs, unmapped rows, old client use, backups and full FK equivalence separately. Its FK check is name-only and creation errors can be logged as warnings. |
| `EmailVerificationMigrationRunner` | User/token DDL plus verification backfill; existing-column path can read token table before creation and infer verification from missing token. Security-approved data semantics and token-table readiness precede retirement. |
| `AdministrativeAreaMigrationRunner` | Opt-in table/index DDL plus catalog import/upsert and possible stale-code deletion. Require approved source checksum, linked/child-row policy, preserved manual values and no implicit deletion. |
| `PlaceAdministrativeAreaMigrationRunner` | Opt-in trust/Place-area DDL and classification/linking updates; existing-column path may leave FK absent. Require verified trust/link coverage and an explicit ongoing resolution policy. |
| `SystemSettingMigrationRunner` | Pre-EMF table DDL plus five `INSERT IGNORE` defaults; preserve operator-modified settings, type/key presence and seed-before-cache order through a tested non-DDL lifecycle before removing its postprocessor edge. |
| `SampleItineraryPlaceMigrationRunner` | Data-only `INSERT ... SELECT` still runs at startup; verify zero missing eligible pairs, soft-delete eligibility and concurrency/unique-pair protection before retiring. |
| `UserHandleBackfillRunner` | Nullable-add/NOT NULL/unique DDL plus handle generation; verify zero null/blank/collision candidates and all new-user write paths. Do not lose the backfill when transferring constraints to Entity/one-time provisioning. |
| Manual SQL resources | `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` duplicates an Entity column/default; `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` is destructive legacy cleanup, not Entity DDL. Neither was executed or retired. |

`AuditSchemaDependsOnPostProcessor` still orders AuditLog and SystemSetting before EMF; removing these edges without an independently provisioned schema and seed/cache lifecycle test is unsafe. **No DDL owner was retired and no Entity mapping or executable source was changed in this investigation.**

The TSV comparator checks exact named metadata rows in four categories; it does not collect target metadata, compare semantic FK equivalence across different names, prove PKs/legacy objects independently, or normalize MySQL-version-dependent representations. A pass of Hibernate `validate` would not prove FK action, index/unique direction, defaults or collation. Next required inputs are independently authorized read-only Local/Test/Production metadata exports (or scoped connection details for read-only collection), a supported-server/version decision, product approval of both hard-delete fallback semantics and enum/collation policies, and reviewed data-compatibility/backup evidence. Until then, schema reconciliation and DDL ownership transfer remain **BLOCKED**. No existing-database DDL/DML, cutover, backup restore, full application startup, staging, commit or push was performed.


## Entity Mapping Normalization — 41-Entity implementation — 2026-12-07

**Status: PARTIAL.** All 41 Entity classes were inspected against their source mappings, the disposable Hibernate reference TSVs, relevant runner DDL, and focused Repository/Service callsites for runner indexes. Implemented the evidenced index mappings below. No Local/Test/Production database or schema was accessed; no cutover is implied.

### Entity inventory checked

`Activity`, `AdministrativeArea`, `AnnouncementRead`, `AuditLog`, `Comment`, `ContentObject`, `Conversation`, `ConversationReadState`, `EmailChangeRequest`, `EmailVerificationToken`, `Favorite`, `Follow`, `Friendship`, `Itinerary`, `ItineraryAccessGrant`, `ItineraryCategory`, `ItineraryDay`, `ItineraryPlace`, `ItineraryShare`, `MediaAsset`, `Message`, `Notification`, `NotificationLikeActor`, `OfflineDownload`, `PasswordResetToken`, `Place`, `PlaceProviderMapping`, `Post`, `PostLike`, `PostMedia`, `PostReport`, `Rating`, `SavedItinerary`, `SystemAnnouncement`, `SystemSetting`, `User`, `UserBlock`, `UserDeviceToken`, `UserIdentity`, `UserMessagingSettings`, `UserSession` (**41 total**). The auxiliary `CachedRouteResult` and `WaypointCoordinate` model files are not `@Entity` table mappings.

### Implemented `SAFE_TO_FIX` mappings

Added the exact non-unique index definitions already specified by the respective existing runner DDL and supported by current query paths; no index uniqueness, ordering or business constraint was invented:

| Entity/table | Entity metadata added | Evidence |
|---|---|---|
| `PasswordResetToken` / `password_reset_tokens` | `idx_prt_token_hash(token_hash)`; `idx_prt_user(user_id)` | Runner CREATE TABLE clauses; repository token-hash lookup and per-user latest-token lookup. |
| `EmailVerificationToken` / `email_verification_tokens` | `idx_evt_token_hash(token_hash)`; `idx_evt_user_type(user_id, token_type)` | Runner CREATE TABLE clauses; repository token-hash and user/type lookups. |
| `UserSession` / `user_sessions` | `idx_us_user_id(user_id)`; `idx_us_status(status)`; `idx_us_expires_at(expires_at)` | Runner CREATE TABLE clauses; session list/revoke and expiry cleanup queries. |
| `EmailChangeRequest` / `email_change_requests` | `idx_ecr_user_id(user_id)`; `idx_ecr_new_email(new_email)`; `idx_ecr_status(status)` | Runner CREATE TABLE clauses; pending request lookup/update by user/status/new email. |

These are schema metadata additions only. The existing runner DDL remains in place and still owns a competing bootstrap/repair path until separate environment evidence and approved retirement. In a database already created solely from the previous reference TSV, these ten indexes are currently **absent from that snapshot**; the TSV was not hand-edited or regenerated. A fresh, positively isolated disposable rehearsal is required to generate an updated reference snapshot before claiming Hibernate/MySQL physical parity. Existing schemas are not repaired by Hibernate `validate`, and the runner's table-exists checks may not add missing indexes to already-present tables.

Existing worktree mappings for `AuditLog`, `SystemSetting`, `User` and `Itinerary` were preserved; their previous normalization and test evidence are recorded in earlier dated sections. This task did not rework or claim fresh physical-schema verification for them.

### Regression contracts added

- `RunnerIndexOwnershipContractTest`: exact names and ordered column lists for the ten newly Entity-declared indexes.
- `EntityMappingInventoryContractTest`: runtime classpath discovery asserts exactly 41 `@Entity` classes, one explicit unique `@Table` name and exactly one identifier mapping per class; verifies the audited 30 enum declarations remain `EnumType.STRING`, five `@MapsId`, and two `@EmbeddedId` declarations.
- `EntityRelationshipAndConstraintContractTest`: protects representative composite/shared-key mappings, unique keys, nullable Activity→Place relationship, ORM cascade declarations and the one explicit Hibernate DB cascade annotation without conflating ORM cascade with FK actions.
- Existing `EntitySchemaContractTest` continues to verify AuditLog/SystemSetting defaults and directed indexes plus User/Itinerary admin indexes.

### Full mapping disposition

| Classification | Result from this task |
|---|---|
| `MATCHED` | Table names, identifier shapes, mapped scalar columns/lengths/precision/nullability, existing declared indexes/unique constraints, enum values, and relationships generally agree with the generated reference for the inspected mappings. Reference is generated-only evidence, not any protected environment. Existing provider-generated FK names/indexes remain provider artifacts. |
| `SAFE_TO_FIX` | The ten runner-defined query indexes above were absent from the Entity declarations and now have exact Entity annotations. |
| `OWNER_DECISION_REQUIRED` | `activities.canonical_place_id` and `places.administrative_area_id` hard-delete actions; four other runner-requested user-FK `ON DELETE CASCADE` actions versus generated `NO ACTION`; native enum versus runner VARCHAR for selected area/session fields; collation; runner SQL defaults/precision; `AdministrativeArea.children` ORM remove cascade; `ConversationReadState` physical composite-PK order; redundant/prefix indexes; uniqueness semantics beyond existing annotations. No such semantics were changed. |
| `ENVIRONMENT_EVIDENCE_REQUIRED` | Whether Local/Test/Production currently have the added indexes, matching columns/types/defaults/collations, exact FK definitions/actions/counts, duplicate/legacy objects, or safe data for uniqueness. All three environment baselines remain **NOT VERIFIED**. |
| `NOT_ENTITY_SCHEMA` | `admin_role_guard`, legacy `destinations`/columns and manual retirement steps; Entity normalization cannot replace their compatibility/data cleanup. |

**Not changed:** No FK delete action/name, enum JDBC storage, collation, unique key, column nullability/default, time precision, cascade/orphan-removal, PK order, table/column name, SQL resource or business/data behavior was changed. In particular the 27 native MySQL ENUM fields were not bulk-converted; token/session/status SQL defaults were not inferred from Java initializers; FK and cascade behavior remains unchanged pending approved semantics and actual environment evidence.

### DDL Runner coverage after normalization

| Runner/resource | Entity coverage after this task | Remaining reason not to remove the runner/resource |
|---|---|---|
| `AdminUserMigrationRunner`, `AdminItineraryMigrationRunner` | Admin indexes are Entity-declared (including User/Itinerary prior changes). | Temporary duplicate index DDL; legacy admin cleanup and actual environment equivalence need separate approval/evidence. |
| `AuditLogMigrationRunner` | AuditLog fields and five exact directed indexes/defaults normalized in prior work. | Table/correlation/index DDL still active; keep pre-EMF lifecycle until independently provisioned parity and seed/lifecycle gates pass. |
| `PasswordResetMigrationRunner`, `EmailVerificationMigrationRunner`, `SessionAndEmailChangeMigrationRunner` | Entity owns named runner query indexes after this change. | Table/column/FK/default/collation/timestamp definitions still differ or remain unresolved; EmailVerification includes risky DML inference; session/email status enum physical storage unresolved. |
| `UserIdentityMigrationRunner` | Entity already declares its user index and provider-subject uniqueness. | Runner FK asks CASCADE while reference generates NO ACTION; environment and user-delete policy unresolved. |
| `AdministrativeAreaMigrationRunner`, `PlaceAdministrativeAreaMigrationRunner` | Entity maps the catalog/link tables, mapped indexes and area fields. | DDL action/default/enum/collation mismatch plus catalog synchronization, trust transformations and place linking data behavior remain. |
| `DestinationConsolidationMigrationRunner` | Entity maps nullable canonical-place column/index. | FK action unresolved; canonical backfill and optional destructive legacy contract are data/compatibility work. |
| `UserHandleBackfillRunner` | User Entity represents non-null unique handle. | Existing-user backfill remains necessary unless environment-specific null/blank/collision invariants prove otherwise; no runner DDL removed. |
| `SystemSettingMigrationRunner` | SystemSetting Entity covers table columns/defaults from prior work. | Five `INSERT IGNORE` defaults and pre-EMF seed/cache order are runtime data initialization; preserve. |
| `SampleItineraryPlaceMigrationRunner` | Entity maps affected relationship/table only. | Data-only link backfill remains. |
| `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql`, `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` | Category icon is Entity-mapped; guard table is not an Entity. | Both manual resources retained pending applied-state/legacy-compatibility evidence; neither executed or removed. |

### Verification and remaining limits

- **TDD RED:** `RunnerIndexOwnershipContractTest` initially failed as expected because `PasswordResetToken` declared no runner indexes (`expected idx_prt_*; actual {}`). The first Maven invocation used an incorrect relative wrapper path from repository root and did not execute; corrected invocation produced the expected RED.
- **GREEN:** Focused mapping command `& '.\\Travel_Planner\\backend\\mvnw.cmd' '-f' '.\\Travel_Planner\\backend\\pom.xml' '-Dtest=RunnerIndexOwnershipContractTest,EntityMappingInventoryContractTest,EntityRelationshipAndConstraintContractTest,EntitySchemaContractTest' test` — **12 passed**, 0 failures/errors/skips, `BUILD SUCCESS`; test compilation rebuilt 107 test sources. Follow-up combined database-free regression command with the new mapping tests plus existing admin-safety, JPA guard, comparator, configuration, seeder and lifecycle tests — **26 passed**, 0 failures/errors/skips, `BUILD SUCCESS`. Existing Mockito/JDK dynamic-agent and deprecation/unchecked warnings were informational.
- **Not run:** Hibernate/MySQL create/validate, schema metadata export, DB-backed integration suite, application startup, query plans/EXPLAIN, Local/Test/Production baseline comparison, or full Maven suite. The previous disposable was not reused or assumed live; no new disposable identity was verified in this task. Consequently these assertions are annotation/source contract tests, not proof of generated physical indexes or current DB parity.
- **Safety:** No database, `.env`, project credentials, DDL/DML, data migration, DDL runner deletion, SQL resource deletion, Git staging, commit or push occurred. Existing edits and untracked files were preserved.

**Next gates:** Reconcile a newly generated disposable reference snapshot with the ten new indexes; collect authorized read-only Local/Test/Production baselines; decide FK actions/cascade, enum/collation/default/precision and PK/index semantics; preserve all data backfills/catalog/settings seeding; retire each runner's DDL only under separate parity and lifecycle tests. JPA-only ownership transfer and existing-environment cutover remain incomplete.


## 2026-12-07 execution addendum — bounded data-lifecycle and startup changes

This addendum supersedes older statements in the report that `AuditLogMigrationRunner` and `SystemSettingMigrationRunner` still execute pre-EntityManagerFactory callbacks. Current changes made in this execution:

- Removed `AuditSchemaDependsOnPostProcessor.java` and removed `InitializingBean` from the AuditLog schema runner and the former SystemSetting runner. The latter DDL runner was replaced by `SystemSettingDataInitializer`, which performs only transactional `INSERT IGNORE` default seeding after Hibernate initialization; existing/operator-edited setting rows are preserved.
- `UserHandleBackfillRunner` no longer contains column/constraint DDL and is gated by `app.user-handle.backfill.enabled` (default `false`). Its transaction-backed backfill retains the null/blank query and unique-handle generation, and no longer logs users' full names.
- Administrative Area catalog synchronization no longer creates/alter schema or deletes rows absent from the source dataset. Its audit now occurs before commit so detected mismatch can roll back the import. The Place/Area linking runner no longer creates schema; it requires Entity-managed columns. Linking failures now propagate instead of being logged and swallowed.
- Sample itinerary/place linking filters soft-deleted activities, days, and itineraries; its insert is conflict-safe against the Entity's unique itinerary/place pair, and advisory-lock failure is strict by default.
- The email verification runner no longer marks false/null users verified based on missing tokens when `email_verified` already exists. Other schema DDL and null `token_version` normalization remain in that legacy runner and are not accepted as final JPA-only ownership.
- Test datasource configuration no longer imports `.env` or falls back to localhost/project credentials. Database-backed test contexts now require explicit `DB_TEST_URL`, `DB_TEST_USERNAME`, and `DB_TEST_PASSWORD` values, so they can be directed only at a separately verified disposable target.

### Verification in this addendum

- TDD RED for the initial broad runtime-DDL ownership contract failed as expected, identifying DDL in `AdminUserMigrationRunner`; the broad contract is not reported as green because runtime DDL still remains in multiple runners.
- Focused DB-free verification after the lifecycle/data changes and unique `@Order` assignments: the selected mapping, schema guard/configuration, lifecycle, handle backfill, and seeder regression suite — **45 passed, 0 failures, 0 errors, 0 skipped**; `BUILD SUCCESS`.
- `test-compile` completed with `BUILD SUCCESS` before the final test datasource isolation edit; the focused suite subsequently recompiled the changed tests and passed. A fresh opt-in `JpaDisposableSchemaRehearsalTest` then passed **1/1** on a newly created MySQL 8.0.37 disposable with unique name, tmpfs-only storage, no host volume mounts, and loopback-only dynamic port. It verified initially zero tables, Hibernate `create` (41/41 tables), `validate`, unchanged metadata before/after validation, and expected failure after intentionally removing `audit_logs.reason`; the container was removed afterward.
- The rehearsal regenerated the four reference TSVs from `information_schema`: 41 tables, 345 columns, 253 index-column rows, 71 FK-column rows. All ten normalized runner-owned index names/column sets are present. This was minimal Entity-scan verification only, not full application startup. `git diff --check` exited 0 (Git emitted line-ending notices for existing files). No Local/Test/Production database, `.env`, credentials, or existing Docker container/volume was accessed.

### Incomplete / blocked acceptance

The final JPA-only architecture is **not complete**. Runtime DDL remains in `AdminUserMigrationRunner`, `AdminItineraryMigrationRunner`, `AuditLogMigrationRunner`, `DestinationConsolidationMigrationRunner`, `EmailVerificationMigrationRunner`, `PasswordResetMigrationRunner`, `SessionAndEmailChangeMigrationRunner`, and `UserIdentityMigrationRunner`. These must be removed or converted to data-only behavior with schema preconditions and regression tests. No full Spring Boot startup, new disposable MySQL create/validate/full-app rehearsal, second-start metadata comparison, negative validate run on a new target, or full Maven suite was performed. FK actions, enum representation, collation, SQL defaults/timestamp behavior, protected-environment baselines, legacy-object retirement, and DBA recovery/cutover remain unresolved. Current code-level and protected-environment acceptance must be tracked separately.


## 2026-12-07 correction — DDL ownership audit and full-application disposable rehearsal

This section is the current evidence/status record and supersedes the older execution addendum above wherever they conflict. Earlier sections remain as historical audit context.

### Current implementation and source audit

- The latest scan of `backend/src/main/java` found **no executable DDL statements**. A DDL-signature scan of runner classes produced one comment-only match; inspection confirmed it is not executable SQL. No `*.sql` files remain under `backend/src/main/resources`; the two legacy manual SQL scripts remain archived under `artifacts/database/legacy-sql/` and were not executed.
- No Flyway/Liquibase dependency or active migration resource reference was found in backend build/configuration source. `spring.jpa.hibernate.ddl-auto=validate` is configured in default, test, and production properties. `JpaSchemaModeGuard` restricts runtime overrides; `create` was supplied only explicitly by the opt-in, identity-guarded disposable test.
- Runtime data jobs, backfills, catalog synchronization and initializers remain. Their data behavior is not treated as schema ownership. `AuditSchemaDependsOnPostProcessor` is absent; `SystemSettingDataInitializer` is data-only. The source audit does not establish that every data job's policy is suitable for a protected environment.

### Latest verification evidence

- `backend\\mvnw.cmd -q -DskipTests test-compile`: **BUILD SUCCESS**.
- Focused database-free command covering `DestinationConsolidationMigrationRunnerTest`, `JpaRuntimeDdlOwnershipContractTest`, `JpaSchemaModeGuardTest`, `StartupLifecycleGateTest`, `DataSeederStartupGateTest`, `SchemaModeConfigurationTest`, and `RunnerIndexOwnershipContractTest`: **24 passed, 0 failures, 0 errors, 0 skipped**.
- Opt-in `JpaDisposableSchemaRehearsalTest`: **1 passed, 0 failures/errors/skips** against a newly created MySQL 8.0.37 container with unique task label, verified container identity, loopback-only dynamic port, `/var/lib/mysql` confirmed as in-container `tmpfs` (1 GiB), no bind/named mounts, and a test-enforced empty schema precondition. Hibernate `create` produced 41 mapped tables; Hibernate `validate` passed; full `TravelPlannerApplication` startup succeeded twice using an isolated no-defaults config location; schema metadata before/after those startups was identical; dropping `audit_logs.reason` on this disposable caused the expected `validate` failure. The container was removed after the test. No `.env` was loaded by the rehearsal invocation.
- The metadata export generated by that rehearsal contains **41 tables, 345 columns, 253 index-column rows, and 71 FK-column rows**, including the ten normalized Entity indexes. Full startup did not change the exported schema. These TSVs remain generated-reference evidence, not a declaration of production intent or a protected-database baseline.
- Full Maven suite was **not run**. Read-only review found database-safety bypasses and destructive tests: `AdminNamedLockMySqlTest` hardcodes a localhost URL with `createDatabaseIfNotExist=true`; `AuditLogProductionValidationTest` executes `DROP TABLE IF EXISTS audit_logs` and builds a separate application context without explicit DB_TEST datasource arguments; `TestDatabaseCleaner` deletes rows across many tables; additional tests disable FK checks and delete/reseed content. Thus DB_TEST_* alone does not prove full-suite isolation. Before running the suite, those bypass paths must be contained and the suite must be pointed only at an independently verified, disposable database whose contents may be destroyed.
- `git diff --check` and final worktree review are recorded in the session log when completed. No Local/Test/Production datasource, project credential, `.env`, existing Docker container/volume, or valued database was accessed; no protected database DDL/DML was performed; no staging/commit/push occurred.

### Acceptance level

1. **Code-level schema ownership:** verified by source/config/resource scan and the ownership regression test: JPA mappings are the only in-repository application schema definition authority; Java startup components do not issue DDL.
2. **Disposable end-to-end verification:** verified for Hibernate create/validate, full app startup twice, metadata stability, and negative validation on the isolated MySQL disposable.
3. **Protected-environment cutover readiness:** **not complete**. Current Local/Test/Production object baselines remain unavailable; physical FK actions, enum representation, collation, defaults/timestamp behavior, legacy object consumers, backup/restore evidence, and owner/DBA-approved one-time reconciliation/recovery procedure remain unresolved. Do not point the new architecture at valued databases until these gates are closed.

### Next steps

- Obtain separately authorized, read-only Local/Test/Production schema metadata and legacy-object consumer evidence.
- Resolve owner decisions for FK delete/update actions, enum storage, collation, SQL defaults/timestamp precision, PK/index ordering and uniqueness semantics; do not infer them from the generated reference.
- Prepare and review the DBA provisioning/reconciliation and backup/restore procedure; rehearse it only on separately verified disposables.
- Make the full test suite's datasource overrides explicit and isolate its destructive cleanup before running it on a disposable schema.
- Keep data jobs independently gated and transaction-tested; do not reintroduce runtime DDL or Hibernate `update`.


## 2026-12-07 — Test database isolation follow-up

- Audited the backend test tree: 108 Java test files and 48 `@SpringBootTest` classes. Removed the three fixed localhost datasource overrides; replaced fixed database identity assumptions with generated-disposable validation. Replaced the stale AuditLog test that dropped `audit_logs` and launched unisolated contexts with a read-only assertion that JPA `validate` observes the existing mapped table. Reworked broad cleanup in `AdminItineraryControllerTest`, `AdminSeedIdempotencyTest`, and `DataSeederTest` to use the fail-closed shared cleaner; removed their FK-check disabling and exception suppression.
- `TestDatabaseCleaner` now rejects destructive cleanup unless generated run/schema/loopback URL evidence is present and live `DATABASE()` / `@@hostname` match. Added a disposable MySQL PowerShell launcher that provisions a new labeled loopback-only tmpfs container and schema-scoped user, runs Maven `verify` twice on fresh targets by default, and removes only containers whose ownership labels still match.
- **Validation:** `git diff --check` passed (line-ending warnings only); PowerShell parser accepted the launcher. Maven test compilation and the full suite were not run: `mvn` is unavailable on `PATH`, and no Maven wrapper exists in the backend or repository root. No disposable container was started. Full-suite pass/fail/error/skip totals and cleanup evidence are therefore unavailable.
- **Acceptance limitation:** this follow-up does not yet provide a universal datasource/connection interceptor or explicit Surefire/Failsafe unit-vs-integration grouping; other database-capable tests must still be considered in the next iteration. The harness has not been executed and must not be treated as runtime-verified. See [backend-test-database-isolation.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/backend-test-database-isolation.md) for the inventory, design, and blockers. No protected datasource, `.env`, project credential, or pre-existing Docker resource was accessed; no files were staged, committed, or pushed.
