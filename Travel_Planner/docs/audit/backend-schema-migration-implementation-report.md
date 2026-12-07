# Backend Schema Migration Implementation Report

**Date:** 2026-12-07  
**Scope:** Controlled SQL migration foundation for Travel Planner Backend  
**Decision:** The independent SQL Migration System is **FROZEN — INCOMPLETE** following the architecture decision that JPA Entity mappings are the sole schema definition. It is not an operational migration system. No project-database adoption or schema cutover was performed.

## Executive summary

The prior SQL Migration Foundation has bounded synthetic assertion tests, an explicit-target JDBC executor, persistent ledger/state-machine/lock coordination, and partial operator-gated interruption reconciliation. By the new decision, this system is frozen and will not be developed as a DDL authority. Its DB-facing CLI remains fail-closed; `validate` is the only enabled command. No JPA-only implementation was started in this handoff.

Focused database-independent unit tests passed **32 tests**. The tagged disposable-MySQL integration suites passed **14 tests** (5 executor integration + 9 foundation integration). Coverage includes exact target identity, generated read-only assertions, successful synthetic execution with persisted evidence, failed precondition/no dispatch, failed postcondition, partial DDL failure, abrupt JVM termination after committed DDL/DML, lock release after crash, operator interruption event recording, and no automatic replay. Project databases remain unaccessed and unchanged; this does not complete the Foundation.

## Phase status

| Phase | Status | Evidence / boundary |
|---|---|---|
| Phase 0 — Decisions and per-environment evidence | **BLOCKED** | No fresh approved Local/Test/Production object-level snapshots, data-invariant reports, ownership decisions, or recovery approvals were collected in this task. Historical audit/log evidence is not a current baseline. No project database connection was attempted. |
| Phase 1 — Controlled migrator and ledger | **FROZEN — INCOMPLETE** | Synthetic-only assertion DSL and JDBC executor coordinate catalog, exact-target verification, ledger, state machine, lock and SQL dispatch. CLI database commands remain blocked. Executor-level connection-loss windows and some crash boundaries remain untested. Further SQL migration-system implementation is superseded by the JPA-only schema ownership decision. |
| Phase 2 — Baseline and clean bootstrap | **PARTIALLY VERIFIED — TEST INFRASTRUCTURE ONLY** | On the verified disposable MySQL schema, ledger bootstrap and integration test setup succeeded after a clean reset. No canonical Travel Planner schema baseline, project migration, or project clean bootstrap was authored or tested. |
| Phase 3 — Additive schema/data conversion | **NOT STARTED** | Existing runners/resources were not converted. No project DDL/DML migration was created or applied. |
| Phase 4 — Conflict correction and legacy-path retirement | **NOT STARTED** | No FK action decision or environment reconciliation; no runner, SQL resource, seeder, postprocessor, or initializer was removed or disabled. |
| Phase 5 — Validation-only cutover | **NOT STARTED** | Hibernate/profile configuration, runtime grants, startup paths, and deployment processes were not changed. `ddl-auto` remains as-is. |
| Phase 6 — Governance and operations | **NOT STARTED** | This report and migration-directory policy are implementation notes, not approved operational governance or accepted runbooks. |

## Implemented components

Under `backend/src/main/java/Travel_Planner/Travel_Planner/migration/`:

- `SqlStatementSplitter`: constrained semicolon splitting across quoted strings/identifiers and supported comments; rejects unsupported constructs under its current contract.
- `MigrationDefinition` and `MigrationCatalog`: strict migration filename and contiguous version validation, strict UTF-8 decoding without BOM, and SHA-256 over original file bytes.
- `MigrationStatus`, `MigrationOutcome`, `MigrationExecutionState`, `MigrationStateMachine`, `OperatorApproval`, and `RecoveryEvidence`: database-independent state/recovery model and guarded transitions.
- `MigrationAssertionDefinition`, `MigrationAssertionKind`, `MigrationAssertionEvaluator`, and `MigrationAssertionContract`: closed synthetic-only DSL supports table-existence and row-count predicates on `synthetic_*` identifiers; emits version/id/phase/status/expected/actual/time evidence. No assertion accepts raw SQL; results distinguish `PASSED`, `FAILED`, `UNKNOWN`, and evaluator/query errors become `UNKNOWN`. Query timeout and scalar result shape are enforced. This is a test contract, not approved for Travel Planner schema assertions.
- `MigrationLedger` and `MigrationLedgerEntry`: JDBC bootstrap for history/event tables, unique version, immutable checksum by insert-only history, timestamps, outcome/dispatch markers, sanitized diagnostics, assertion evidence, no-effect failure guard, interruption-to-reconciliation transition, recovery disposition, and catalog/checksum/order verification. The executor uses it; CLI does not. Database privileges do not independently enforce append-only immutability.
- `NoEffectEvidence` and `MigrationInterruptionEvidence`: require explicit no-dispatch/no-effect fields or operator/reference/reason respectively. There is no automatic retry API path; interrupted `STARTED` entries can be marked for reconciliation, but recovery authorization remains outside the CLI.
- `MigrationDatabaseConfig` and `MigrationTargetIdentity`: dedicated `TRAVEL_MIGRATION_*` settings with no Spring/application or `.env` fallback; executor checks exact target name, JDBC URL, configured user before opening JDBC, then verifies database/current user/server version from the connection.
- `MySqlAdvisoryLock`: connection-bound `GET_LOCK`/`IS_USED_LOCK`/`RELEASE_LOCK`; exercised with two independent connections and two separate JVM processes against the disposable MySQL target.
- `MigrationExecutor`: Spring-independent ordered apply engine. It verifies exact identity, catalog/ledger/checksums, acquires and checks the connection-bound advisory lock, evaluates required assertions, persists dispatch intent before SQL, classifies DDL/DML, records outcome and blocks nonterminal history. Failures after dispatch require reconciliation; it does not retry.
- `MigrationCli`: standalone dispatcher with database-free `validate`; all DB commands still return `BLOCKED` before opening JDBC because non-test policy/authority is pending.

Tests under `backend/src/test/java/Travel_Planner/Travel_Planner/migration/` now separate database-independent unit tests from `@Tag("mysql-integration")` tests. The directory policy and disposable-target inventory are documented in `backend/src/main/resources/db/migration/versioned/README.md`; no project-schema migration files exist there.

## Verification performed

### Database-independent unit tests

Command (from repository root):

```powershell
& '.\Travel_Planner\backend\mvnw.cmd' '-f' 'Travel_Planner/backend/pom.xml' '-Dtest=SqlStatementSplitterTest,MigrationCatalogTest,MigrationStateMachineTest,MigrationDatabaseConfigTest,MySqlAdvisoryLockTest,MigrationCliTest,MigrationAssertionResultTest' test
```

Result: **BUILD SUCCESS**, 27 tests, 0 failures, 0 errors, 0 skipped. No Spring context or database connection was used.

### Tagged MySQL integration tests

Command (from repository root; dedicated variables were injected from local DPAPI-protected test credentials into this process only):

```powershell
& '.\Travel_Planner\backend\mvnw.cmd' '-f' 'Travel_Planner/backend/pom.xml' '-Dtest=MySqlDisposableIntegrationTest' '-Dgroups=mysql-integration' test
```

Final result: **BUILD SUCCESS**, 8 tests, 0 failures, 0 errors, 0 skipped on `mysql:8.0.37`, database `migration_test`, host `127.0.0.1:3307`. A clean-slate run also passed immediately after the isolated volume reset.

Not performed: whole Backend suite, Spring Boot startup, actual CLI database commands, application-target migration execution, project baseline comparison, Local/Test/Production DB access, project DDL/DML, or deployment.

## Gate assessment and blockers

### Gate A — Legacy Foundation status

The disposable target was verified and used only for synthetic integration tests. The 32 focused unit tests and 14 MySQL integration tests passed on the disposable target. This foundation is now **FROZEN**, not authorized for extension into a production or project-schema DDL system. Keep the code and test evidence; do not wire database CLI commands or add project migrations.

### Gate B — Project database adoption and cutover

**NOT READY.** Do not connect the new tool to Local `travel_planner`, Test `travel_planner_test`, or Production; do not baseline/adopt, execute, or prepare project-targeted migration SQL; do not change `ddl-auto`, active runners, `.env`, credentials, grants, or deployment sequencing under this work. The earlier audit found outstanding per-environment evidence and owner decisions, including canonical FK delete behavior, catalog lifecycle, seed policy, and production rollout/recovery requirements.

## Next work under the superseding JPA-only decision

1. Perform an Entity Audit: inventory entity tables, columns, indexes, unique constraints, foreign keys/actions, naming strategies, and non-entity objects; do not change mappings or schema configuration in this handoff.
2. Build an object-level Schema Comparison between Entity expectations and approved sanitized schema snapshots. Distinguish verified present/absent/unknown and document drift; do not use the frozen SQL migrator as schema authority.
3. Decide which Hibernate modes create a new schema and which protected environments use `validate`, by profile and lifecycle. Implement those configuration changes only in a separately authorized task after the audit and test strategy are reviewed.
4. Separately classify the 13 startup runners, two SQL resources and `AuditSchemaDependsOnPostProcessor` as schema DDL versus allowed Java data initialization/backfill. Do not modify them in this handoff.
5. Preserve this SQL Migration Foundation and its reports as historical/reference evidence. No new migrations, executor/CLI work, conversion or deletion is authorized under this task.

## Earlier follow-up snapshot — 2026-12-06 (before executor continuation)

### Disposable database verification

Docker inventory ran before provisioning: `docker ps`, `docker ps -a`, `docker volume ls`, `docker network ls`, `docker context ls`, and a host TCP listener check. Initially no active containers existed, port 3307 was free, and the target names `travel-migration-mysql`, `travel-migration-mysql-data`, and `travel-migration-net` were available. Other old/exited containers, volumes (`book-webstore_mysql_data`, `mysql8_data`, `project_cc-mtptpm_mysql_data`), and networks were left untouched. The pinned `mysql:8.0.37` image was pulled.

The dedicated container now runs `mysql:8.0.37`, database `migration_test`, user `migration_test_user`, host bind `127.0.0.1:3307:3306`, named volume `travel-migration-mysql-data` at `/var/lib/mysql`, and dedicated bridge `travel-migration-net` with only the test container attached. The test user's credentials are encrypted with Windows DPAPI under ignored `backend/target/migration-secrets/` files; no plaintext secret was written to repository or output. The reset procedure was executed and verified using only the target container/volume. Post-reset, the database identity returned `migration_test`, `migration_test_user@%`, MySQL `8.0.37`; the clean schema had no non-ledger tables before synthetic integration fixtures ran. Loopback TCP 3307 was reachable. No other Docker resource was stopped, removed, or modified.

### Requested capability status

| Capability | Status after this session |
|---|---|
| Persistent ledger with migration version/checksum/status/timestamps/outcome/recovery history | **IMPLEMENTED AND TESTED ON DISPOSABLE MYSQL.** History and event tables persist. Unique version, dispatch markers, state, timestamps, sanitized errors, and recovery events are exercised. Append-only behavior is API-level only; direct SQL privilege enforcement and executor coupling remain incomplete. |
| Preconditions/postconditions/assertion contract | **TYPED GATE IMPLEMENTED; SQL CONTRACT NOT APPROVED.** Requires passing pre- and postcondition result records before `APPLIED` and stores assertion evidence events. It does not define or execute assertion SQL; domain/schema-specific assertion definitions still require owner/DBA approval. |
| CLI `status`, `verify`, `plan`, `apply`, failure inspection, reconciliation | **FAIL-CLOSED PLACEHOLDERS.** Commands return `BLOCKED` before reading migration DB config or opening JDBC. Ledger primitives are not wired to commands or execution. |
| Migration version/checksum validation before execution | **CATALOG + LEDGER VERIFICATION IMPLEMENTED.** Ledger verification rejects unknown versions, checksum mismatch, nonterminal states, and noncontiguous applied history; duplicate version insert is DB-rejected. No execution engine calls this yet. |
| Advisory lock / concurrency | **INTEGRATION-TESTED ACROSS CONNECTIONS AND SEPARATE OS PROCESSES.** Lock contention, timeout, release, connection-loss release, and cross-process contention pass against the allowlisted disposable MySQL target.
| Connection loss and DDL failure between statements | **PARTIALLY INTEGRATION-TESTED.** Lock release after connection loss and successful-DDL/failed-DDL transition to `RECONCILIATION_REQUIRED` pass; second dispatch is not replayed. No executor, process-crash test, or executor-level lost-connection recovery exists. |
| No JDBC call from `validate` | **UNIT-TESTED.** Added a test-only recording JDBC driver and synthetic connection configuration; `MigrationCli.validate` returned successfully with zero `Driver.connect` calls and did not print the synthetic password or JDBC URL. This is not a MySQL integration test. |
| Secret/URL log hygiene | **PARTIALLY UNIT-TESTED.** The `validate` path test confirms the supplied synthetic password and URL are not emitted. No database-error logging path exists because DB commands are blocked; redaction across future JDBC exceptions remains unverified. |

### Tests actually run in this follow-up

- Docker inventory and target setup: Docker engine was reachable; pre-create inventories confirmed target names and port 3307 free. Pulled `mysql:8.0.37`, provisioned the dedicated container/network/volume, and verified the disposable endpoint and identity. One initial setup attempt stopped before container creation because the Windows PowerShell runtime lacked the first random-byte helper; the method was corrected. Initial internal-network port publishing did not work, so only the newly created test container/network were recreated to a regular dedicated bridge with the same named volume preserved and host binding restricted to 127.0.0.1. The isolated reset was later executed and verified.
- Focused unit command `-Dtest=SqlStatementSplitterTest,MigrationCatalogTest,MigrationStateMachineTest,MigrationDatabaseConfigTest,MySqlAdvisoryLockTest,MigrationCliTest,MigrationAssertionResultTest test`: **27 tests passed, 0 failures, 0 errors, 0 skipped**. These are database-independent tests; they do not start Spring or connect to MySQL.
- Final focused integration command `-Dtest=MySqlDisposableIntegrationTest -Dgroups=mysql-integration test`: **8 tests passed, 0 failures, 0 errors, 0 skipped** on the verified disposable MySQL 8.0.37 target. This includes a clean-slate run after the isolated reset, DB identity, ledger history/checksum mismatch/recovery, assertion evidence storage, no-effect evidence, independent-connection and separate-process lock serialization, connection-loss lock release, DDL implicit commit, and failed second DDL transitioning to reconciliation with no replay.
- No full Backend suite, Spring application context, project DB, Local/Test/Production DB, or deployment was run.

### Decisions and gates still required

DBA/project-owner approval is still needed for: supported MySQL versions and SQL mode; exact ledger schema and append-only attempt/recovery event model; what counts as an applied version and how unknown/gapped history is handled; supported assertion kinds, SQL read scope, expected-result format, and precondition/postcondition failure policy; migration connection target allowlist/identity verification; lock wait/loss policy; operator authority and recovery evidence fields; exact no-effect proof for any retry; terminal reconciliation states; and sanitized diagnostic/log-retention rules. Existing plan decisions on environment-specific baseline, canonical FK action, data seeding/catalog lifecycle, deployment compatibility, and recovery ownership remain open as noted above.

**Legacy Gate A:** test-only implementation and verification are recorded; the foundation is now frozen by architecture decision.  
**Gate B:** no project DB, `.env`, app datasource, project credential, project migration, runner, Hibernate profile, grant, or deployment path was accessed or changed. This report does not authorize any project-schema operation.

## Worktree and safety record

- No Local/Test/Production DB connection, baseline/adoption, project migration, project DDL/DML, application datasource or `.env` access, project credential/grant change, application startup, full Backend suite, stage, commit, push, or deployment occurred. The tagged integration tests intentionally performed synthetic DDL/DML only inside the dedicated disposable `migration_test` schema.
- Existing unrelated worktree changes were preserved. No files were staged.
- The development log was updated with the actual scope, test result, and blockers.


## Architecture freeze and handoff — 2026-12-07

### Superseding architecture decision

The agreed schema ownership is **JPA Entity mappings as the sole schema definition**. Hibernate is to create schemas for new installs and use `validate` in protected environments, with the exact profile/lifecycle configuration to be audited and implemented separately. Java may still own approved data migration, initialization, and seed behavior, but may not introduce a second schema-definition/DDL authority. This decision supersedes the earlier controlled SQL migration proposal in this report and the corresponding sections of the ownership migration plan.

The independent SQL Migration Foundation is **FROZEN — INCOMPLETE**. It is preserved as code/test reference and historical evidence; no bulk deletion, migration-runner conversion, new project migration, CLI DB wiring, JPA-only implementation, `ddl-auto` change, or application configuration change occurred in this handoff.

### Audited component disposition

| Component | Verified status | Disposition under JPA-only |
|---|---|---|
| Assertion contract | Synthetic-only typed contract supports table-existence and row-count checks; expected/actual/version/time evidence; fixed query templates; no raw assertion SQL; timeout and `UNKNOWN` on query failure. Unit/integration tested. | Keep as historical test reference only; not a production entity/schema assertion policy. |
| Executor | Spring-independent, ordered executor verifies an explicit target before JDBC, checks catalog/ledger, obtains the advisory lock, evaluates configured assertions, records dispatch intent, runs DDL/DML and marks results. Synthetic success/failure paths tested. | Frozen; do not use to manage schema or connect it to CLI. |
| Recovery/reconciliation | Partial: no-dispatch failure, postcondition failure, DDL then later statement failure, a child JVM halt after committed DDL/DML, no automatic replay, lock release, explicit interruption-to-reconciliation event, and rejection of incomplete recovery evidence were tested. Executor-level connection loss and all crash windows are not covered. | Frozen as an incomplete reference; no further recovery/CLI work. |
| Ledger | Persistent history/event tables, unique version, checksum/order checks, assertion evidence, dispatch markers, no-effect guard and interruption/reconciliation event are implemented and integration tested. Append-only enforcement against direct SQL is not provided. | Keep source/evidence; no production lifecycle or CLI coupling. |
| MySQL advisory lock | Lock works across independent connections and separate JVM processes; contention, timeout, release and connection-close release were tested. | Keep as reference only; not part of the selected schema ownership. |
| CLI | `validate` is DB-free and tested; DB commands remain blocked before opening JDBC. | Keep fail-closed. Do not implement `status`, `verify`, `plan`, `apply`, or `reconcile`. |
| Schema comparator/baseline tool | No comparator or baseline implementation was found in the migration package/backend inventory. | Future work belongs to Entity Audit and Schema Comparison, not this frozen SQL system. |
| 13 runners, 2 SQL resources, `AuditSchemaDependsOnPostProcessor` | Not changed or converted in this handoff. | Audit/classify separately; no removal or conversion authorized here. |

### Verification and boundaries

- Focused unit tests: **32 passed, 0 failed, 0 errors, 0 skipped**. Command covered catalog, splitter, state machine, config, advisory lock, CLI, assertion result/contract, and interruption evidence tests. No Spring context or database connection was involved.
- Tagged disposable-MySQL integration tests: **14 passed, 0 failed, 0 errors, 0 skipped**: 5 executor integration tests plus 9 foundation tests. Verified outcomes include successful synthetic execution with actual ledger/data inspection; precondition failure with no SQL dispatch; postcondition failure; partial DDL failure; checksum/catalog/ledger evidence; process termination after committed DDL/DML followed by blocked no-replay; cross-process lock release; and operator interruption event capture.
- Immediately before this freeze request, only the exact disposable schema `migration_test` inside `travel-migration-mysql` was dropped and recreated, its disposable test-user grant was restored, identity/version were checked, then the 14 integration tests passed from that clean schema. No Docker container, volume, or network was removed/reset. This was the preceding task's authorized test reset; no database was accessed during the current freeze/documentation task.
- No Local `travel_planner`, Test `travel_planner_test`, or Production database was connected to or changed. No `.env` or application datasource/credential was used. No application startup, runner, SQL resource, `ddl-auto`, Spring profile, grant outside the disposable schema, or deployment config was changed.

### Current operational state

At handoff inspection, branch is `develop`; no migration-related command/test process or background task was running. The Migration Foundation remains **not complete and not operational**. Its database CLI remains fail-closed. `git status --short` showed the development log modified, the unrelated Android problems report modified, and untracked migration source/resource/test directories plus `docs/audit/`, generated JSON and reports directories; no deletions were present. This handoff edited only the implementation report, ownership plan and development log; it did not change migration source or test code. No file was staged, no commit was made, and nothing was pushed. See the latest development-log entry for the proposed next steps.


## Migration Foundation removal — pre-deletion audit — 2026-12-07

### Dependency and file-scope audit

- Audited all 26 Java files in `backend/src/main/java/Travel_Planner/Travel_Planner/migration/`, all 13 test files in `backend/src/test/java/Travel_Planner/Travel_Planner/migration/`, and the only resource in `backend/src/main/resources/db/migration/versioned/`.
- Search of backend Java source/tests found **no imports or references outside the dedicated `migration` package** to its package/classes. Internal references are confined to that package and its dedicated tests.
- The Maven configuration contains no migration-specific framework/dependency/build profile. `mysql-connector-j` is an application runtime dependency and will be preserved; Maven Surefire and JUnit are used by the rest of the backend and will be preserved.
- `versioned/` contains only a migration policy README; no versioned SQL migration files exist. `backend/src/main/resources/db/migration/add_itinerary_category_icon_code.sql` and `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` are separate legacy application resources and are explicitly excluded from deletion.
- The 13 `*MigrationRunner` classes, `AuditSchemaDependsOnPostProcessor`, `DataSeeder`, all JPA Entities and other application code are outside the dedicated package and explicitly excluded.
- The source package, tests and README are untracked in Git at the pre-deletion snapshot. The exact inventory below is recorded before deletion. No other untracked or modified files are included in the deletion scope.

### Exact deletion inventory

**Main source (26):**

- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionContract.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionDefinition.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionEvaluator.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionKind.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionPhase.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionResult.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionStatus.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationCatalog.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationCli.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationDatabaseConfig.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationDefinition.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationExecutionException.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationExecutionState.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationExecutor.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationInterruptionEvidence.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationLedger.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationLedgerEntry.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationOutcome.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationStateMachine.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationStatus.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MigrationTargetIdentity.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/MySqlAdvisoryLock.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/NoEffectEvidence.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/OperatorApproval.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/RecoveryEvidence.java`
- `backend/src/main/java/Travel_Planner/Travel_Planner/migration/SqlStatementSplitter.java`

**Tests (13):**

- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionContractTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationAssertionResultTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationCatalogTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationCliTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationCrashWorker.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationDatabaseConfigTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationExecutorIntegrationTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationInterruptionEvidenceTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MigrationStateMachineTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MySqlAdvisoryLockProcess.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MySqlAdvisoryLockTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/MySqlDisposableIntegrationTest.java`
- `backend/src/test/java/Travel_Planner/Travel_Planner/migration/SqlStatementSplitterTest.java`

**Resource (1):** `backend/src/main/resources/db/migration/versioned/README.md`. No POM dependency, build profile, application configuration, legacy runner, or legacy SQL resource is authorized for deletion.


## Authorized removal outcome — 2026-12-07

- Removed exactly the audited deprecated standalone Migration Foundation inventory listed above: 26 main-source Java files, 13 dedicated test files, and `backend/src/main/resources/db/migration/versioned/README.md`. The three Foundation-only directories are absent. The removal is limited to the audited untracked Foundation files; no other untracked or modified work was deleted.
- Post-removal search of backend `src/main/java` and `src/test/java` found no reference to the deleted Foundation package or its principal types.
- Preserved unchanged: all 13 active application migration/data runners (12 `*MigrationRunner` classes plus `UserHandleBackfillRunner`); `AuditSchemaDependsOnPostProcessor`; `DataSeeder`; the two legacy SQL resources `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` and `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql`; entities, repositories, services, application datasource/profile settings, and Hibernate configuration. No Maven dependency, build profile, or application setting was removed.
- Database safety: this removal task made no database connection and ran no DDL/DML. No `.env` was read, and no Local, Test, Production, or disposable database/container/volume/network was accessed or reset. This cleanup does not change schemas or convert any schema owner.
- Verification: `Travel_Planner/backend/mvnw.cmd -f Travel_Planner/backend/pom.xml test-compile` completed with `BUILD SUCCESS`, compiling 451 main and 96 test Java files. Compiler output included deprecated API and unchecked-operation notes. No application test suite, Spring startup, integration test, or database operation was run as part of this removal.
- The current architecture decision remains JPA Entity mappings as the sole schema-definition source, with Hibernate create/validate behavior to be addressed only in a separately authorized Entity Audit/implementation. This removal is cleanup only; it does not implement JPA-only behavior.
- Worktree safety: no files were staged, committed, or pushed. Pre-existing unrelated Android report modification, generated JSON, reports, and other untracked content were preserved.
