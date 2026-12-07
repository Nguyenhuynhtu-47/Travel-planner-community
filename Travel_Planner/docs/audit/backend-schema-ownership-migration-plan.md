# Backend Schema Ownership Migration Plan

**Original plan date:** 2026-12-06  
**Current status:** **SUPERSEDED — HISTORICAL PROPOSAL, NOT ACTIVE ARCHITECTURE**. The SQL Migration Foundation described here was partially implemented and is now frozen/incomplete.  
**Inputs:** `docs/audit/duplicate-activity-canonical-place-fk-audit.md` and `docs/audit/backend-schema-ownership-audit.md`.

> [!IMPORTANT]
> The current agreed architecture is JPA Entity mappings as the single source of schema definition. Hibernate creates schema for new installs and validates protected environments. The independent versioned-SQL migration system is not to be continued as a DDL authority. This notice supersedes the recommendations and roadmap below; those sections remain for audit/history only. No JPA-only implementation or profile/configuration change was made in the handoff task.

## Historical executive recommendation (superseded)

The original proposal was to adopt a **controlled SQL migration process with no new framework dependency as the first target**:

- Versioned, immutable SQL scripts are the schema history and the only production DDL authority.
- A standalone JDBC-only migration command applies pending migrations under a database-wide advisory lock, records checksums and outcomes in a ledger, and runs **before** the Spring Boot application.
- Hibernate is validation-only (`ddl-auto=validate`) in all profiles after empty-database bootstrap and upgrade paths have been proven.
- Runtime application credentials have no DDL privileges. A separately controlled migration identity has only the DDL and ledger permissions needed by reviewed migrations.
- Data backfills, reference catalog imports, system setting defaults, sample fixtures, and destructive contract changes are classified separately; none is automatically converted to schema DDL or blindly replayed.

This historical proposal did **not** select Flyway/Liquibase by default. The current architecture decision supersedes the controlled SQL migration recommendation; this document is retained as design history. The separately dated freeze addendum at the end describes the current direction and handoff boundary.

## Evidence and decision labels

- **[Verified source]** Confirmed in the two source audits and current repository files.
- **[Verified local DB]** Confirmed in the previous read-only local `travel_planner` audit only; not production evidence.
- **[Inference]** Expected lifecycle or risk derived from source; runtime/deployment evidence is not available.
- **[Decision required]** Product/DBA/operations owner approval is needed before implementation.
- **[Proposed]** Planning recommendation, not existing behavior.

## 1. Current state relevant to the plan

- **[Verified source]** Thirteen `ApplicationRunner` classes contain schema/data migration work. Four (`AuditLogMigrationRunner`, `AdminUserMigrationRunner`, `AdminItineraryMigrationRunner`, `SystemSettingMigrationRunner`) also implement `InitializingBean`.
- **[Verified source]** `AuditSchemaDependsOnPostProcessor` makes only those four beans EntityManagerFactory dependencies. The other ordinary `ApplicationRunner` work happens after the EntityManagerFactory has initialized. Runner `@Order` does not move it before Hibernate.
- **[Verified source]** `application.properties` and test properties use `ddl-auto=update`; `application-prod.properties` uses `validate`.
- **[Verified source]** Two manual SQL resources exist: `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` and `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql`.
- **[Verified local DB]** Local `activities.canonical_place_id` has two FKs (`NO ACTION` and `SET NULL`); 114 activity references were valid in that prior snapshot. **[Not verified]** Other environments may have different schema/data.
- **[Verified source]** `DataSeeder` is a `CommandLineRunner`, seeds default itinerary categories before checking the general `app.seed.enabled` flag, and optionally creates demo users/Places/itineraries/social interactions. It is data seeding, not schema migration. No seed credential values are repeated in this plan.
- **[Inference]** Production `validate` may fail before post-JPA runners can create missing entity tables/columns; conversely, `update` can cause Hibernate and runners to manage the same objects.

## 2. Target architecture

### 2.1 Migration files and ownership

**[Proposed]** Keep migration SQL in the existing resource tree, but impose a controlled structure and execution contract:

```text
backend/src/main/resources/db/migration/
  README.md                         # policy, SQL dialect, supported versions
  V000001__baseline_schema.sql      # only for a clean-install history, not replayed on adopted DBs
  V000002__add_user_identity.sql
  V000003__add_activity_canonical_place.sql
  ...
  data/                             # optional separately invoked reference-data packages
```

Rules:

1. Version numbers are strictly sortable, unique, immutable after release, and accompanied by a concise description. Never edit a released script; add a new corrective version.
2. SQL is reviewed and MySQL-specific where needed. Each file is UTF-8 without BOM; SHA-256 is computed over the exact original file bytes before decoding. The decoder rejects malformed UTF-8. Released files are immutable byte-for-byte; fixes require a new version. Pin and test supported MySQL versions and a canonical connection/session `sql_mode`; do not allow a migration to change parsing mode mid-file. The initial executor accepts only ordinary single-session SQL statements separated by semicolons outside strings, quoted identifiers, and comments. It uses a narrowly specified lexer that understands single/double-quoted strings, backtick identifiers, doubled quote escaping, MySQL backslash escapes, `-- ` / `#` line comments, and `/* ... */` comments under that pinned mode. Stored procedures/functions/events/triggers with compound bodies, `DELIMITER`, custom delimiters, client directives, `SOURCE`, and multi-query protocol features are unsupported unless a trusted parser/execution design is separately approved. Tests must cover comments, several statements in one file, semicolons inside literals/comments, escaped quotes/backslashes, backticks, Unicode/special characters, malformed UTF-8, and unsupported syntax rejection.
3. DDL migrations contain schema changes only. Backfill SQL gets separately identified data-migration versions or jobs with explicit safety properties. Reference imports and dev fixtures are not silently bundled into DDL scripts.
4. No ordinary application startup path executes DDL. Migration execution is a separate, explicit deployment/local command.
5. Hibernate entity mappings remain the application contract, not a schema author. CI compares them to migration-produced schema and boots with `validate`.

### 2.2 Migration ledger

**[Proposed]** One ledger table per database/schema (for example `schema_migration_history`) with at least:

| Field | Purpose |
|---|---|
| `version` (primary key, immutable string) | Unique ordered migration identifier; includes baseline marker. |
| `description` | Human-readable purpose, captured from migration metadata. |
| `checksum_sha256` | SHA-256 of the exact original UTF-8 file bytes (no normalization); detects any post-release byte change. |
| `status` | `STARTED`, `APPLIED`, `APPLIED_RECOVERED`, `FAILED`, or `RECONCILIATION_REQUIRED`. Only `APPLIED` / `APPLIED_RECOVERED` advance normal execution. |
| `started_at`, `finished_at` | UTC execution timestamps; finish may be null for interrupted execution. |
| `execution_id`, `applied_by`, `application_release` | Correlate migration run to deployment and migration identity without recording credentials. |
| `duration_ms`, `error_summary` | Operational diagnostics; sanitize errors and exclude secrets/connection URLs. |
| `outcome_class`, `last_statement_no`, `ddl_dispatched`, `data_dispatched` | Distinguishes confirmed pre-execution failure from partial/unknown effects; progress hints are diagnostic and never sufficient alone to authorize retry. |
| `recovery_reference`, `recovered_by`, `recovered_at` | Auditable link to the approved recovery decision/evidence when a version is reconciled. |

Store ledger-engine/table DDL in the migration tool bootstrap so it can be created before application startup. Enforce a database-level unique constraint on `version`, immutable version/description/checksum after release, and strict total ordering. Before execution, compare the complete migration directory with the ledger: reject duplicate versions, unknown applied versions, checksum mismatches, and any gap or unapplied earlier version before a later version. Do not delete failed history; explicit repair/baseline actions are separately audited. Record scripts as `APPLIED` only after all statements and postconditions complete. MySQL DDL can commit implicitly, so the ledger is evidence of process state, not a transactional rollback guarantee.

### 2.3 Locking, retries, and interrupted execution

**[Proposed]** On MySQL, acquire one database-wide `GET_LOCK` using a dedicated connection and hold that same connection for the full migration run; the lock name includes the schema identity in a normalized safe form. Requirements:

- Fail closed if lock acquisition, ledger validation, checksum validation, or permissions fail. Never continue app deployment after migration failure.
- Use bounded wait and log lock owner/elapsed time where supported; always attempt `RELEASE_LOCK` in `finally` and close the connection.
- A ledger version with `STARTED`, `FAILED`, or unknown completion is never automatically replayed. A process crash after `STARTED` is assumed possibly partial, even if statement progress metadata is empty.
- Persist execution phase and last statement index/label, plus `ddl_dispatched` / `data_dispatched` evidence. This is diagnostic only: the executor cannot prove no effect merely because the connection failed or a statement reported an error.
- A completed version with a changed checksum is a hard stop. Do not mutate old SQL to “fix” it.
- Locking does not make all MySQL DDL transactional and does not coordinate direct DBA DDL or Hibernate, so remove runtime DDL and require operational change control.

### 2.3.1 Migration execution state machine and recovery

**[Proposed]** Store both a status and an outcome classification. Status alone must not imply whether MySQL changed schema/data.

| State | Meaning | Automatic behavior |
|---|---|---|
| `STARTED` | Version was claimed and execution began; may be pre-statement, mid-DDL, or process-crash state. | Stop further versions. Never retry automatically; inspect ledger progress and live metadata/data. |
| `FAILED` + `NO_EFFECT_CONFIRMED` | Executor evidence shows failure occurred before any SQL statement was dispatched, and independent verification confirms no schema/data side effect. | Still requires an explicit operator-approved retry transition under lock; never automatic. |
| `FAILED` + `PARTIAL_OR_UNKNOWN` | At least one statement was dispatched, or effect cannot be excluded. | Block normal migration; transition to `RECONCILIATION_REQUIRED` after snapshot/triage. No re-execution. |
| `RECONCILIATION_REQUIRED` | A human has declared the migration state uncertain/partial and recorded a repair plan. | Block later versions until a reviewed recovery action records a terminal disposition. |
| `APPLIED` | All statements and exact postconditions were verified, checksum matches, and completion was recorded. | Eligible for sequence advancement; never rerun. |

**Recovery procedure:**

1. Preserve the ledger row and sanitized logs; capture a fresh read-only schema/data snapshot and identify the last statement that may have been sent. Do not infer execution solely from client output.
2. Compare each expected object and invariant against both the migration precondition and postcondition (tables, columns, constraints, indexes, data predicates). Classify actual state as unchanged, fully applied, partially applied, or conflicting/unknown.
3. If unchanged is positively established and no DDL/DML was dispatched, require authorized operator approval, record who/why, transition to a retry-eligible `FAILED/NO_EFFECT_CONFIRMED` record, and retry under the same global lock. If any SQL was dispatched, do not retry the original file as a whole.
4. If fully applied, verify every postcondition and checksum, then write an audited recovery disposition (`RECONCILIATION_REQUIRED` → `APPLIED_RECOVERED`, or an equivalent append-only recovery event) without rerunning SQL.
5. If partial/conflicting, keep the version blocked. Write a new, reviewed forward-fix/reconciliation migration or a version-specific recovery script with explicit preconditions, repair the partial state, re-verify invariants, and record the original version's final disposition. Do not edit the released migration.
6. If data effects cannot be safely reversed, restore from a verified backup or use an approved compensating/forward-fix plan. Do not promise generic rollback.
7. Resume later versions only after an independent reviewer confirms the recovery record and contiguous version history.

A `FAILED` row is therefore not a safe retry signal. The only retry path is explicit, auditable proof of no dispatched SQL and no effect. `RECONCILIATION_REQUIRED` is a hard gate, not a warning.

### 2.4 Standalone execution before Spring Boot

**[Proposed]** Provide a separate migration entry point that loads only configuration and JDBC/driver support; it must not create a web application context, EntityManagerFactory, repositories, `ApplicationRunner`s, `DataSeeder`, or Hibernate. It can be packaged with the Backend or as a small source-set/CLI module without a new migration framework dependency.

Operational sequence:

1. Select a named target environment and resolve DB endpoint/identity from the approved secret mechanism; never print credentials.
2. Validate database/schema identity, server version, user grants, backup/restore readiness where required, and migration ledger state.
3. Acquire global migration lock; validate checksums, applied versions, baseline marker, and any required preconditions.
4. Display a dry-run plan (pending versions, statements/risks, expected objects, required approval); require explicit confirmation for production and all destructive/data versions.
5. Apply sequentially; record status and run pre/post assertions; emit an auditable sanitized result.
6. Release lock; only if successful start/roll the application, which runs `ddl-auto=validate` and no schema-mutating runner.

No HTTP endpoint, Spring `ApplicationRunner`, `InitializingBean`, or “start app then migrate” sequence is an acceptable execution path.

### 2.5 Database permissions

**[Proposed; DBA approval required]**

- **Migration identity:** scoped to one application schema. Grant only the DDL privileges needed by reviewed scripts (typically `CREATE`, `ALTER`, `INDEX`, `REFERENCES`, `DROP` only if an approved migration requires destructive operations) plus `SELECT` and ledger `INSERT`/`UPDATE`/`SELECT`. Do not grant global privileges or `SUPER`. Consider temporary/just-in-time grants for high-risk contract releases.
- **Runtime application identity:** normal required `SELECT`, `INSERT`, `UPDATE`, `DELETE`, and `EXECUTE` only if the app needs stored routines; no `CREATE`, `ALTER`, `DROP`, `INDEX`, or `REFERENCES`. Confirm existing accounts in each environment before privilege changes.
- **Baseline/read-only audit identity:** metadata and `SELECT` sufficient to produce schema/data health snapshots; no DDL/DML.
- Separate deployment approval for credentials; secret values never enter repository, migration ledger, command output, or report.

## 3. Runner and SQL resource conversion matrix

The table describes an intended disposition, not an instruction to execute any existing logic now. Dependencies are logical prerequisites; the exact version order is to be frozen only after per-environment baselines are collected.

| Existing component | Objects / behavior to account for | Planned conversion and retained behavior | Retire old code only after / dependencies |
|---|---|---|---|
| `UserHandleBackfillRunner` (`@Order(1)`) | `users.handle` nullable add → handle backfill → NOT NULL → unique key; DML changes existing user rows. | DDL becomes one or more versioned schema changes. Backfill becomes a separate guarded data migration: populate only null/blank handles, collision-check before uniqueness, preserve all existing nonblank handles; any collisions produce an exception/report for manual resolution, never silent overwrite. No recurring startup backfill. | After legacy data is inventoried; migration dry-run counts/collision report reviewed; isolated old-schema upgrade preserves handles; app `validate` passes; unique index verified semantically. Then remove runner and its hidden startup DDL/DML. |
| `EmailVerificationMigrationRunner` (`@Order(2)`) | `users.email_verified`, `users.token_version`; `email_verification_tokens`; updates existing values. | Column/table/FK/index definitions become schema migration. Existing-account verification default/backfill becomes a distinct, reviewed data step preserving already-set values and explicitly deciding policy for prior users. Runtime token issue/consume remains service logic. | Confirm current user semantics, null counts, token FK/indexes and data volume per DB; test partially migrated inputs and new schema. Then remove DDL/backfill from runner, retain services/repositories. |
| `PasswordResetMigrationRunner` (`@Order(3)`) | `password_reset_tokens` and FK to users. | Table/constraints/indexes in schema migration. Token lifecycle and cleanup remain application service/job behavior. | Clean install + existing DB schema parity; FK/index semantics validated; `validate` passes. Then remove table-creation startup code. |
| `DestinationConsolidationMigrationRunner` (`@Order(4)`) | `activities.canonical_place_id`; FK and index; backfill from legacy destination; optional drop of legacy `activities.destination_id`, `places.source_destination_id`, `destinations`. | Expand DDL becomes versioned, separately staged. Backfill becomes its own one-time version with null-only updates, join/orphan/ambiguity counts and snapshots; it must never overwrite a non-null canonical ID. Contract drops become an explicitly approved later version after all app versions stop using legacy schema. Reconcile canonical FK via verified object definitions; no startup drop. | Baseline every environment and inspect full definitions/data. Approve FK delete action. Test clean, old schema, partial-run, duplicate-FK cases. Do not remove runner until expand/backfill/contract equivalents are tracked and `validate` succeeds. Never hard-delete Place as a test. |
| `UserIdentityMigrationRunner` (`@Order(4)`) | `user_identities` table, FK/indexes; table-only schema-complete check. | Full table shape becomes versioned SQL. Identity provider/account linking remains application behavior; do not treat table existence as proof of migration. | Compare actual tables to entity definition in every environment; tests include missing column/FK/index on existing table. Remove runner only after migration-created empty DB and upgrade path both validate. |
| `AdministrativeAreaMigrationRunner` (`@Order(5)`, import default false) | `administrative_areas`, self FK/unique/indexes, `trust_classification`; optional authoritative catalog import/update and deletes stale codes. | Schema pieces become migrations. Catalog import/refresh is **not automatically a DDL migration**: move to an explicit catalog import job/command with source version/checksum, staged diff, validation, non-destructive default and separately approved retirement policy. Retain domain validation/service for catalog writes. | Resolve its overlap with PlaceAdministrativeArea runner; compare source catalog, row counts, deletes/reparenting and references. Require preview and rollback/restore plan; regression test stale-code policy before dropping old importer. |
| `SampleItineraryPlaceMigrationRunner` (`@Order(5)`) | Inserts `itinerary_places` associations for sample/demo content, requires itinerary/day/activity/place tables. | Remove production startup insertion. If sample content is wanted, keep as explicit opt-in dev/test fixture or a separately controlled seed command with stable natural keys and no production default. The join table schema belongs to canonical schema migration/JPA parity, not this data runner. | Validate it creates only isolated fixtures, is idempotent, never attaches sample Places to user-owned itineraries, and is excluded from production. Remove runner after fixture tests use explicit setup. |
| `SessionAndEmailChangeMigrationRunner` (`@Order(5)`) | `user_sessions`, `email_change_requests`, user FKs/indexes; table-presence completion test. | Exact table/constraints/indexes become schema migrations. Session revocation and email-change workflow stays in services. | Test empty and partially existing tables, FK cascade semantics and indexes; check `validate`. Then remove DDL runner. |
| `PlaceAdministrativeAreaMigrationRunner` (`@Order(6)`, linking default false) | Repeats `trust_classification`/index work; adds `places.administrative_area_id`, FK/index; may update/link Places. | Move Place column/FK/index DDL into ordered schema migration after `administrative_areas` exists. Link/backfill Places only in a separate null-only, audited data migration or explicit reconciliation job; keep ongoing link behavior in a service if product requires it. Eliminate duplicated trust classification ownership by making one component responsible for catalog data only. | Establish area catalog and parent IDs first; profile/reference matching preview, orphan/null/ambiguous reports, non-overwrite policy, parity check for FK `SET NULL`; no hard delete. Remove old schema portions after clean and upgrade test pass. |
| `AuditLogMigrationRunner` (`@Order(7)`, `InitializingBean`) | `audit_logs`, `correlation_id`, indexes; currently pre-JPA schema dependency and repeats in ApplicationRunner. | Table/column/index DDL becomes versioned migration before app startup. Keep audit writes/query service as runtime code. Remove both lifecycle hooks and dependency registration after schema version is deployed. | Test empty/legacy audit schema, index definitions and audit write/read under runtime grants with no DDL privileges; validate startup on old version and new version. |
| `AdminUserMigrationRunner` (`@Order(8)`, `InitializingBean`) | `users` admin filter index; drops `admin_role_guard`; lock/cleanup behavior. | Index becomes non-destructive migration. Guard-table removal becomes a separately gated contract migration after old application versions are stopped and compatibility is confirmed. Runtime `AdminLockService` remains runtime behavior. Retire duplicate manual SQL only after its applied state is accounted for. | Verify old-version coexistence constraints and all environment table state; ensure lock logic no longer reads table; test old/new rollout window. Never silently drop during normal startup. |
| `AdminItineraryMigrationRunner` (`@Order(9)`, `InitializingBean`) | Composite index on `itineraries(status, visibility, created_at DESC)`. | Exact index becomes schema migration with definition assertion. Query/service functionality remains. Remove initializer and runner invocation once applied to all baselines. | Test exact ordered index metadata, query plan/performance where relevant, partial state and no duplicate equivalent index; validate-only app starts. |
| `SystemSettingMigrationRunner` (`@Order(10)`, `InitializingBean`) | `system_settings` table plus default rows; currently schema and DML coupled and run twice per lifecycle. | Table/index/constraints become schema migration. Keep non-secret defaults in a dedicated idempotent runtime initializer/service only if product requires auto-provisioning; use insert-if-absent semantics that never overwrite operator-edited values. Keep migrations and seed value changes separate. | Test startup twice, preserve customized values, app startup with runtime DML grants only, and pre-JPA dependency removal after table is migrated. |
| `DataSeeder` (`CommandLineRunner`) | Default category rows are created before general seed-enabled check; optional development users/Places/itineraries/days/activities/social content; advisory lock. | Keep fixture generation only as explicit dev/test seed command/profile, not schema migration and not production startup. Decide whether default itinerary categories are required system/reference data: if stable required catalog, use a separate insert-if-absent seed mechanism/migration that never overwrites edits; otherwise manage in Admin UI. Do not move demo account records to production. | Test opt-in gating, repeated run, natural-key collisions, data ownership, no writes when disabled, and isolated test DB. Remove startup `CommandLineRunner` after every caller/CI fixture explicitly invokes the seeder. |
| `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` | Manual `itinerary_categories.icon_code` add/default. JPA model also maps it. | Convert to a versioned schema migration; preserve existing category rows and default value. Record this legacy manual file as an adopted/applied version during baseline; do not blindly execute it against databases where column already exists. | Per-DB column/definition audit and precondition; clean bootstrap and existing-schema tests; then retire/mark old resource so no second execution path remains. |
| `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` | Manual `DROP TABLE IF EXISTS admin_role_guard`. | Convert to gated contract version, with old app compatibility/deployment order check. Never auto-run based merely on `IF EXISTS`. Baseline accounts for already-absent table as a valid state only after verification. | Verify all environments and old app versions; test app no longer requires table; explicit production approval and recovery plan. Remove old manual instructions after ledger adoption. |

### Data lifecycle ownership matrix

**[Proposed]** Keep these lifecycle classes separate; only schema migrations use the schema migration version ledger and migration DDL identity unless an explicitly approved operation is noted.

| Lifecycle class | Owner / versioning | Execution identity and when it runs | Non-negotiable safety rule |
|---|---|---|---|
| Schema migration | Controlled SQL migration history; strictly ordered, immutable version + raw-file checksum. | Migration identity; explicit pre-deployment CLI only. | DDL only (except narrowly inseparable metadata seed explicitly approved); exact pre/postconditions; never application startup. |
| Data migration/backfill | Separate ordered data-change version or job history linked to release; do not conflate with schema status. | Explicit migration operator/job; DML privileges limited to approved tables; preflight and postflight. | Guarded row predicate, preserve valid values, report counts, resumable/repairable; no overwrite or deletes without policy approval. |
| Reference data import/refresh | Dataset release/version + source checksum/import log, independent of schema version. | Explicitly invoked catalog import command/service with dedicated approval; DML identity. | Preview diff; no deletion/reparenting on source absence by default; stable natural keys, provenance and conflict report. |
| Application defaults (for example system settings) | Application-owned defaults/configuration release, not schema migration history. | Runtime service only if business-approved; runtime DML identity; insert-if-absent on a deliberate initialization path. | Never overwrite operator-edited values; seed defaults are not DDL and must be separately observable. |
| Development/demo seed | Explicit fixture package/revision, not production migration history. | Manual dev-only seed command/profile; no automatic production execution; dev-only identity. | `DataSeeder` must not automatically insert demo users/Places/itineraries/social data in production. Its current category seeding occurs before the `app.seed.enabled` check, so that unconditional write path must be removed or separately gated before any production cutover. |
| Test fixture | Test code/build fixture versioned with tests, not deployed migration history. | Isolated disposable test schema, test identity, test setup/teardown. | Never point fixtures at shared, staging, or production databases; assertions prove cleanup/isolation. |
| Contract/destructive migration | Schema migration version explicitly classified `CONTRACT`, with separate approval record. | Migration identity with just-in-time destructive privilege and maintenance/change window as needed. | Only after old app versions stop using old shape; backup, dependency scan, recovery runbook and explicit go/no-go. |

### Runner disposition summary

- **DDL to versioned SQL:** all table/column/index/FK creation, alteration and approved removal above.
- **One-time backfill/data correction:** only data transformations with explicit, guarded, measured rules (user handles, email status/token version, canonical Place, Place-area link where approved). These may be implemented as versioned SQL data migrations, but must be independently reviewed for overwrite safety and resumability.
- **Keep as application operations:** password/session/token lifecycle; audit writes; admin lock service; administrative-area service validation; user-visible ongoing behavior.
- **Keep separately opt-in:** development fixtures and catalog refresh/import. `SystemSetting` non-secret default inserts are not schema changes and must preserve operator edits.
- **Remove old runner DDL only after:** migration history and all environment schemas are reconciled; tests pass; app `validate` starts; runtime DDL rights are revoked; deploy/rollback procedure is proven.

## 4. Ledger, baseline, and existing-database adoption

### 4.1 Do not assume one shared current schema

**[Decision required]** The prior local audit does not establish production equivalence. Before any baseline:

1. Obtain approved, read-only snapshots separately from each environment: `SHOW CREATE TABLE` for every table plus `information_schema` columns, indexes, FKs/actions, constraints, views, triggers, and row-count/NULL/orphan summaries for affected data.
2. Identify database/schema identity, application release, migration scripts run manually, and whether a runner or Hibernate may have created each object. Mark unknown facts as unknown; never infer applied status from a constraint/index name alone.
3. Compare each snapshot to a canonical target and inventory differences as accepted baseline, safe additive migration, data repair, or unresolved blocker.
4. Back up each environment and rehearse on a sanitized clone. Do not apply baseline or corrective DDL during inventory.

### 4.2 Schema baseline comparison strategy

**[Proposed]** A global fingerprint may be stored for quick drift detection, but it cannot substitute for object-by-object comparison. For each environment/schema:

- Capture raw `SHOW CREATE` output and normalized metadata for every table, column, foreign key, index/unique key, view, and trigger. Also inventory routines/events if present, even if migrations will not manage them initially.
- Compare table existence and engine/charset/collation; column name/order/type/length/precision/nullability/default/extra/generated expression; FK child and referenced columns, referenced schema/table/key and update/delete actions; index uniqueness, ordered columns, prefix lengths and sort direction where supported; view definition/security/check option; trigger timing/event/table/body/order/definer where relevant.
- Keep the raw snapshot for review. Normalize only known non-semantic formatting/metadata (for example display-only formatting or environment-specific definer identity when explicitly approved). Maintain an allowlist specifying object, field, expected difference, reason, owner, and expiry. Never blanket-ignore collation, defaults, index order, FK action, or trigger body differences.
- Classify each difference as (a) harmless metadata variance with an explicit allowlist entry, (b) real drift that needs a forward migration, (c) accepted legacy baseline state pending convergence, or (d) unresolved blocker. Unknown differences are blockers.
- Produce per-object comparison results and per-table fingerprints; an aggregate schema fingerprint is a summary only. Include data invariants separately (orphan counts, null/backfill eligibility, unique collisions, reference counts), not in the schema hash.
- Keep separate baseline snapshots and ledger baseline markers for local/dev, CI/test, staging, and production. Never assert that one environment's schema fingerprint is authoritative for another without reconciliation.

### 4.3 Baseline protocol

**[Proposed]** Baseline is an explicit adoption record, not execution of historical changes:

- Prepare one reviewed baseline version and object-by-object comparison report per approved starting state. A baseline operation writes the ledger marker/checksum and operator/release metadata but does not execute old SQL. Aggregate fingerprints are supplementary.
- Before recording it, run read-only assertions against the exact expected schema and critical data invariants. Reject baseline if required objects are missing, definitions differ, orphan rows exist, or unknown manual changes remain.
- For already-applied manual scripts, record them as adopted only after metadata verifies the exact intended result. A file's presence or a known constraint name is insufficient.
- If local/dev and production differ, baseline each independently with an explicit approved state or first converge via forward migrations. Do not forge one environment's history to match another.
- Keep a signed/exported snapshot and baseline decision record. Existing databases never replay pre-baseline DDL/data changes.

### 4.4 Clean bootstrap

**[Proposed]** The first clean-install migration creates all required tables/columns/keys/indexes/defaults/views needed for the current entity model and any non-entity structures. Then subsequent versions apply sequentially. A new database process must be:

1. Provision an empty database and migration identity.
2. Run the controlled migration CLI through current version.
3. Run explicit optional reference-data initialization only where approved.
4. Start Backend with `validate` and runtime-only grants.
5. Run health and schema parity checks.

Do not use `ddl-auto=create/update` to generate the baseline. Hibernate DDL output may be used as a comparison aid during development, not as an accepted migration without review. A clean database smoke test is a release gate.

### 4.5 Existing databases

For each environment, first baseline only if exact state matches an approved baseline. Otherwise:

- Add forward migrations for additive, safe changes.
- For already-present but semantically wrong objects, use explicit corrective versions after precondition checks and owner approval.
- If the environment has untracked manual changes, reconcile the actual state and history before advancing; no automatic repair/drop based on names.
- If a migration has partly run, mark it `RECONCILIATION_REQUIRED`, snapshot the current state, identify completed statements, and apply a reviewed forward-fix. Do not re-run the whole file blindly.

## 5. Backfill, seed, and destructive change safety

### Data backfill rules

**[Proposed]** Every backfill plan includes: purpose, target rows predicate, null/blank eligibility, expected row count range, collision/ambiguity behavior, batch/lock strategy, before/after queries, and restart procedure.

- Preserve non-null, nonblank values unless an explicitly approved transformation says otherwise.
- Prefer `UPDATE ... WHERE target IS NULL` or equivalent guarded update, but still measure ambiguous joins and duplicate candidates before writing.
- Record completion/version and row counts; if large, use resumable batches with a durable cursor/checkpoint and reconciliation query.
- Do not make source catalog import/backfill destructive by deleting rows that disappear from a source without explicit orphan/reference policy.
- Seed data is not a migration by default. It must have stable keys, explicit environment gating, idempotent insert/no-overwrite behavior, and isolated test fixtures.

### Duplicate canonical FK handling

**[Verified local DB]** The prior local schema has the two named constraints and zero invalid non-null references in the 114-row snapshot. **[Decision required]** The business owner must approve the intended referential action; current runner says `SET NULL`, while the entity does not declare it.

Plan for the corrective version only after per-environment baseline and read-only preflight:

1. Inspect all FK definitions on `activities.canonical_place_id`, actual values/orphans/nulls, and every other FK referencing `places` in that environment.
2. Confirm approved action (`SET NULL` is a candidate, not assumed) and that snapshots remain sufficient if the canonical association is cleared.
3. In the migration, assert exactly the expected starting constraint set and fail if it differs. Remove only the specifically reviewed redundant constraint; then assert one FK remains with exact child/referenced columns and action. Do not use a generic “drop all FKs by name pattern” routine.
4. Because MySQL DDL is not fully transactional, make this corrective change a short, reviewed forward-only unit with a pre-change backup and immediate metadata postcondition. If interrupted, inspect live metadata and resume only through an explicit recovery path.
5. Test deletion behavior only in an isolated disposable database with all related references understood. **Never hard-delete Place in any active/shared database for verification.** The application soft-hide path remains distinct.

### Rollback versus forward-fix

- **Potentially reversible:** additive nullable columns/tables/indexes with no dependent writes, if rollback is explicitly tested and data loss is not involved. Even these may require forward fixes if app versions have written the new field.
- **Normally forward-fix only:** data backfills, uniqueness enforcement, FK replacement, type/default/nullability changes after writes, catalog merge/reparenting, and contract drops. A DDL “rollback” may discard valid data or break a deployed app.
- **Destructive contract:** backup/restore or forward repair is the recovery path unless an explicit inverse migration can preserve data. Mark such versions high-risk and approval-gated.
- Before each release, define recovery by migration status, not a blanket promise that every version can rollback.

## 6. Safe transition of `ddl-auto` to `validate`

Do **not** flip all profiles in one change before proving bootstrap and migrations. Proposed sequence:

1. **Inventory/profile gate:** verify all entities and non-entity tables, test schema isolation, and enumerate external/manual DDL prerequisites.
2. **Migration bootstrap:** build the ledger/CLI and create a clean schema without app startup. Add migration parity tests.
3. **Legacy adoption:** baseline local/dev/test/stage/prod individually; correct drift with approved versions. Test sanitized clones.
4. **Shadow validate:** start a non-mutating app/test process against the migrated clone with `validate`; no runner should require missing entity schema. Resolve every mismatch in migrations, not via Hibernate update.
5. **Disable all startup schema owners:** remove/feature-disable DDL runners and `InitializingBean` hooks; remove `AuditSchemaDependsOnPostProcessor` after its dependencies have no schema role. Keep separate data seed/import commands only.
6. **Profile switch:** set default, test, and production profiles to `validate` in the same release only after clean bootstrap and upgrade tests pass. Runtime account has no DDL grants.
7. **Canary then rollout:** run migration CLI first; verify ledger/schema; start one canary app; monitor; roll remaining instances. Stop before serving traffic if validation fails.
8. **New schema change policy:** every entity schema change requires a migration first and a CI validation test. No developer workaround using `update` on shared databases.

## 7. Phased implementation roadmap and acceptance gates

### Phase 0 — Decision and evidence baseline

**Work:** owner decisions for migration identity, schema naming/versioning, desired FK semantics, old schema support, catalog import lifecycle, seed policy, and production approval; read-only snapshot each environment; record known runner/resource application state.

**Gate:** each environment has a separately approved object-level baseline comparison (tables, columns, FKs, indexes, views, triggers) plus data invariants; every tolerated metadata delta has an owner/reason/expiry; unknown drift is a blocker; restore rehearsal and baseline approval are recorded; no destructive action is authorized by inference.

### Phase 1 — Controlled migrator and ledger

**Work:** implement a separate JDBC-only CLI, ledger bootstrap, checksum verification, advisory lock, dry-run, fail-closed policy, status transitions, sanitized logs, and explicit version handling. No migration runner executes inside Spring Boot.

**Gate:** automated tests prove unique-version and contiguous-order enforcement, exact-byte SHA-256/UTF-8 rules, released-file tamper rejection, supported SQL splitting and unsupported syntax rejection, concurrent lock serialization, lock-loss/failure behavior, each state-machine recovery path, no automatic replay after dispatch, no ORM context startup, and no credential logging. Operator runbook is reviewed and dry-run evidence is captured.

### Phase 2 — Schema baseline and clean bootstrap

**Work:** author/review canonical baseline SQL from approved schema contract; test an empty supported MySQL database and adoption markers for existing environments. Define statement parsing and engine/version compatibility.

**Gate:** empty schema plus all migrations passes table/column/FK/index/view/trigger and data/reference assertions; app starts with `validate`; each existing environment is independently baselined without executing historical SQL; every object-level difference is resolved or explicitly allowlisted; schema diff has no unexplained delta.

### Phase 3 — Convert additive schema and safe data work

**Work:** convert table/column/index/FK creation and non-destructive updates; separate each backfill and seed/import. Introduce guarded transformations, preview/counts, resumability, and postconditions.

**Gate:** for each backfill, reviewed preflight counts reconcile with changed-row counts; pre-existing non-null values remain unchanged; collisions/ambiguous joins stop safely; a second run makes zero unintended changes; interruption resumes only through tested checkpoints or explicit reconciliation; no startup runner is needed for converted objects; runtime-only account can operate the migrated app.

### Phase 4 — Correct conflicts and retire legacy paths

**Work:** staged canonical FK correction; resolve duplicated administrative-area work; migrate icon code/admin indexes/auth/session/system-setting schemas; retire duplicate runner/SQL paths by feature group after each is proven. Handle admin-role guard drop only in explicit contract deployment.

**Gate:** object-level metadata shows exactly one approved FK/action and exact expected indexes; every removed runner/resource has a mapped migration/job/fixture owner and passing regression coverage; every `InitializingBean` schema hook and `AuditSchemaDependsOnPostProcessor` dependency is retired only after replacement migration is proven; old/new app compatibility and data invariants pass; contract changes have separate approval.

### Phase 5 — Validation-only cutover

**Work:** remove all DDL runners and initializer hooks, remove postprocessor dependency wiring, switch all profiles to `validate`, revoke runtime DDL rights, apply pending migration before each app deployment.

**Gate:** clean bootstrap and all supported upgrades pass; canary starts with `validate` under runtime identity and runtime DDL is denied; old/new Backend compatibility matrix passes for each expand release; contract release has separate approval and downtime classification; migration-success/app-failure drill passes; deployment and reconciliation runbooks are accepted.

### Phase 6 — Operational governance

**Work:** migration review checklist, drift monitoring, release artifact retention, read-only metadata audit, on-call recovery procedure, explicit schema change ownership.

**Gate:** ownership and escalation assigned; every production DDL maps to one ledger version/release; no undocumented manual migration remains.

## 8. CI and test strategy

- Use disposable MySQL instances, not developer/shared/production databases. Pin supported major/minor MySQL versions.
- Test the migrator independently from Spring Boot. Include exact-byte SHA-256, UTF-8 decode/BOM policy, immutable released scripts, duplicate/gap/out-of-order versions, SQL parser/encoding behavior, and checksum tampering. Parser fixtures must cover comments, multiple statements, semicolons inside quoted values/comments, quote/backslash escaping, backticks, Unicode/special characters, and explicit rejection of `DELIMITER`/routine bodies.
- Test clean install and each supported baseline upgrade from sanitized snapshots. Assert per-table/object results; aggregate fingerprint equality alone is insufficient.
- Test expected and unexpected partial schemas; fail safely on same-name/wrong-definition constraints and indexes. Test baseline object-by-object comparison for tables, columns, FKs/actions, indexes, views, and triggers, including explicitly allowlisted benign metadata deltas versus real drift.
- Test all data backfills on representative fixtures with nulls, pre-existing values, collisions, orphans, multiple candidates, and restart boundaries.
- Compare `information_schema` to expected column/FK/index/unique definitions after every path.
- Boot Spring with `ddl-auto=validate` only after migration and assert application runner list contains no DDL execution.
- Add static source check or review rule forbidding DDL tokens in application lifecycle components and requiring migration companion tests for entity schema changes.
- Test app runtime grants cannot create/alter/drop/index, while API CRUD and non-schema startup functions still work.
- Keep catalog import and DataSeeder tests explicitly separate from schema migration tests.
- Test every execution-state recovery: `STARTED` after process crash; `FAILED/NO_EFFECT_CONFIRMED` with and without operator approval; `FAILED/PARTIAL_OR_UNKNOWN`; `RECONCILIATION_REQUIRED` resolved as fully applied, unchanged, and partially applied; prove no automatic retry after any statement dispatch.
- Test app deployment failure after migrations succeed: additive schema stays `APPLIED`, old compatible Backend can run, contract versions are not coupled to ordinary rolling deploy, and recovery never rewrites migration history.

## 9. Environment deployment plan

| Environment | Proposed execution |
|---|---|
| Local development | Disposable local DB: run CLI against `local` config, then boot app with `validate`. Fixture seeding is an explicit dev-only command. Never let the app auto-upgrade a shared local DB. |
| CI/test | Create isolated MySQL schema/container, apply all migrations, run migration tests and app tests with `validate`; destroy schema after. Do not rely on `src/test/resources` `update` to create test tables. |
| Staging | Snapshot/restore production-like DB, record baseline and drift, rehearse migration duration and recovery, apply with migration identity before canary app; verify read-only metadata and `validate`. |
| Production | Approved backup/restore checkpoint and release approval; use the expand/migrate/contract sequence below; apply migration CLI once under lock with migration identity; verify ledger + object-level postconditions; start one canary with runtime-only identity and `validate`; roll remaining instances only after health checks. No migration through each app replica. |

### 9.1 Expand → Migrate → Contract deployment strategy

**[Proposed]** Schema and application releases are a compatibility protocol, not one atomic deployment. For every change, document old/new app compatibility against pre-expand, expanded, and contracted schemas.

1. **Expand:** add only backward-compatible structures first (nullable columns, additive tables/indexes, optional fields). Confirm old Backend versions can still read/write safely. For a new required value, use nullable/default-safe expansion first; do not enforce `NOT NULL` until all writers are compatible and data is populated.
2. **Deploy compatibility release:** deploy a Backend version that supports both old and new schema/data representations. Keep old columns/constraints while old instances may be active. Use dual-read/dual-write only when explicitly designed and tested; define precedence and conflict reconciliation.
3. **Migrate data:** run a separate guarded, measurable, resumable backfill. Ensure both old and new app versions can operate during the backfill; monitor lag/counts and stop safely on ambiguity.
4. **Verify:** compare object-level schema and data invariants, application behavior, error metrics, and query path. Require a release gate that confirms no old app instances or old-shape writes remain.
5. **Contract:** drop legacy columns/tables/constraints or tighten nullability only in a later, separately approved release. It may require downtime if MySQL version/operation/volume cannot meet online DDL requirements or if old and new application versions cannot coexist. Do not assume `ALTER TABLE` is online; rehearse exact MySQL version, table size, lock behavior, replication lag, and rollback time. If safe online execution is not proven, schedule maintenance downtime and stop writes as required.
6. **Finalize:** remove compatibility code only after contract completion; verify app startup with `validate` and exact postconditions.

**Downtime classification:** Before approval, each migration must be labeled `ONLINE_VERIFIED`, `MAINTENANCE_WINDOW_REQUIRED`, or `UNKNOWN_BLOCKING`. `UNKNOWN_BLOCKING` is not deployable. Table rebuilds, large backfills, unique/FK validation on large populated tables, and contract drops are candidates for downtime but need per-version MySQL-engine/version and data-volume assessment. No blanket online guarantee is made.

**Backend deployment failure after migration success:** Do not roll back a successfully applied migration automatically. If the migration is additive and the old Backend is verified compatible, halt rollout and roll back/redeploy the application version while leaving the expanded schema in place; record the release incident and reconcile ledger state (migration remains `APPLIED`). If the new app requires a destructive/incompatible migration, such migration must not be released in the same step as app rollout: use a separate contract release after a compatibility period. If an app failure exposes data corruption or incompatible state, stop writes/traffic, preserve evidence, and use the migration-specific forward-fix or verified backup restore plan; never rewrite the ledger to pretend the migration did not happen.

Compatibility tests must cover old app + expanded schema, new app + expanded schema, both versions concurrently when rolling deployment requires it, and new app + contracted schema. If any required pair cannot coexist, use a maintenance deployment with explicit downtime and a tested restore procedure.

```mermaid
stateDiagram-v2
    [*] --> STARTED
    STARTED --> APPLIED: all statements and postconditions pass
    STARTED --> FAILED: execution error
    STARTED --> RECONCILIATION_REQUIRED: process crash or completion unknown
    FAILED --> RETRY_APPROVED: no SQL dispatched and no effect independently confirmed
    FAILED --> RECONCILIATION_REQUIRED: any statement dispatched or effect uncertain
    RETRY_APPROVED --> STARTED: operator-approved retry under lock
    RECONCILIATION_REQUIRED --> APPLIED_RECOVERED: exact post-state verified; no SQL replay
    RECONCILIATION_REQUIRED --> FORWARD_FIX: partial/conflicting state
    FORWARD_FIX --> APPLIED_RECOVERED: repair verified and audited
```

`RETRY_APPROVED` and `FORWARD_FIX` above are operator actions/recovery events, not normal migration statuses. The ledger retains the original status history and recovery reference; normal version ordering advances only after `APPLIED` or `APPLIED_RECOVERED`.

## 10. Risks, mitigations, and open decisions

| Risk / unresolved item | Mitigation / decision needed |
|---|---|
| Local DB differs from production or other environments | Separate read-only baseline for each; no shared assumption; migrate clones first. |
| Existing untracked manual SQL/runner changes | Reconcile schema and logs before baseline; adopted marker only after exact verification. |
| FK delete semantics unsettled | Product/DB owner approves desired action. Candidate is runner's `SET NULL`; do not infer it from existing code alone. |
| MySQL DDL partial completion | Persistent STARTED/FAILED ledger states, inspect before recovery, forward-fix and postconditions; no blind retries. |
| Backfills overwrite user-maintained data | Null-only/eligibility predicates, preflight counts, preserve existing values, explicit collision review. |
| Catalog import deletes/reparents live administrative areas | Separate preview/approval/import process; retain rows with references unless an approved policy says otherwise. |
| Multiple replicas or manual DDL race | One global connection-scoped advisory lock, pre-deploy CLI, no runtime DDL, restricted grants. |
| Runtime `validate` mismatch blocks release | Canary validation and schema parity gate; fix with migration, not reverting to shared `update`. |
| Baseline falsely claims history | Fingerprint/schema/data assertions, signed approval, per-environment marker, no name-only assumptions. |
| New migration tool implementation becomes fragile | Keep SQL intentionally simple, constrain syntax, integration-test MySQL behavior, revisit framework only with explicit decision. |
| DataSeeder is accidentally enabled in non-dev | Keep fixtures explicit and environment-gated; no auto-seed on production; test disabled behavior. |
| Hidden DDL outside scanned runners | CI grep/review enforcement and periodic source audit, including `@PostConstruct`, bean init hooks, SQL resources, startup listeners. |

## 11. Decisions required before implementation

1. Approve controlled SQL process and its CLI owner/release gate; decide whether an internal Java migrator is acceptable.
2. Confirm supported MySQL versions and whether all schema objects use the same schema/database.
3. Approve target definition for canonical FK delete action and duplicate-FK repair window.
4. Decide the canonical administrative-area catalog source and retirement/deletion policy.
5. Decide if default itinerary categories and system settings are required catalog data, app defaults, or admin-managed data.
6. Decide which environments receive dev/demo seed fixtures and prohibit credentials/demo records in production.
7. Approve runtime/migration identities, privilege process, backup/restore expectations, and contract migration approval owner.
8. Identify every environment and its owner; obtain independent baseline snapshots and deployment history.
9. Approve the migration ledger/state-transition model, exact SQL grammar/splitting and UTF-8 policy, and recovery authority.
10. Approve baseline metadata normalization/allowlist ownership and expiry policy.
11. Require a per-migration `ONLINE_VERIFIED`, `MAINTENANCE_WINDOW_REQUIRED`, or `UNKNOWN_BLOCKING` classification. `UNKNOWN_BLOCKING` blocks deployment until assessed and reclassified; if online safety cannot be proven, approve a maintenance window.

## 12. Planning-only verification and boundaries

- Read both requested audit reports, `AGENTS.md`, current development-log context, `DataSeeder`, runner inventories, profile settings, and SQL resource names/content.
- No source, config, migration SQL, `.env`, or database was changed. No app, test, migration, DDL, or DML was run. No external secrets or `.env` values were read or written; seed credential values from source were not reproduced in this plan.
- Existing worktree changes were preserved. No staging, commit, or push was performed.


## 13. Superseding architecture decision and migration-system freeze — 2026-12-07

### Decision

**JPA Entity mappings are the sole source of schema definition.** Hibernate creates the schema for new installs; Hibernate `validate` checks schemas in protected environments. The exact environment/profile lifecycle and transition sequence require a separate Entity Audit and implementation plan. This addendum is an architecture decision, not an implementation authorization.

Java may continue to perform approved **data-only** migrations, initialization, and seed work. Those operations must not establish a second schema contract or perform schema DDL. Entity metadata and the JPA provider own schema shape; the SQL Migration Foundation described earlier in this plan is not an active DDL path.

### Freeze and preservation boundary

- Freeze the partially implemented SQL Migration Foundation as **INCOMPLETE / NON-OPERATIONAL**. Keep its source, tests, and reports as historical/reference evidence; do not bulk-delete or move them.
- Do not add versioned migration SQL, connect CLI `apply`, continue executor/ledger/recovery work, or convert the 13 existing `MigrationRunner`s in this handoff.
- Do not change `ddl-auto`, profiles, application datasource, `DataSeeder`, the two existing SQL resources, or `AuditSchemaDependsOnPostProcessor` in this handoff.
- No JPA-only implementation was started here. No database project environment was accessed. The only database operations in the immediately preceding test task were synthetic fixture execution and a clean reset of the exact disposable `migration_test` schema, followed by passing tagged tests.

### Next work (separately authorized)

1. Perform an Entity Audit of mappings, constraints, relationships, naming strategy, non-entity objects, and startup DDL/data paths.
2. Define a schema comparison method between approved Entity expectations and schema snapshots; classify missing/extra/drifted objects without applying changes.
3. Decide how new schema creation and protected-environment `validate` are selected per environment/profile; implement only after audit and review.
4. Classify each runner/resource as schema DDL or data-only operation. Propose remediation separately; preserve all current behavior until a dedicated implementation task is approved.
5. Test clean entity-driven schema creation and validation in an isolated environment. Never use Local/Test/Production for exploratory schema creation or comparison.


## 14. Authorized deprecated Foundation cleanup — 2026-12-07

This addendum supersedes only the earlier freeze instruction to retain the standalone Migration Foundation source and dedicated tests. The owner authorized deletion after an explicit dependency and file-scope audit. The historic plan, prior implementation report, and test evidence remain preserved; the earlier sections are retained as an accurate record of the proposal and its disposition.

- Removed the audited Foundation-only package, its 13 package-specific tests, and the empty versioned-migrations policy README (26 source files + 13 test files + 1 resource). No backend Java source/test references were found outside the Foundation package.
- Preserved all 13 active application migration/data runners (12 `*MigrationRunner` classes plus `UserHandleBackfillRunner`), both legacy SQL resources, `DataSeeder`, `AuditSchemaDependsOnPostProcessor`, all application code/configuration, and all Maven dependencies/build configuration. No DDL owner or runtime behavior was converted or modified.
- This was source cleanup only. No database connection, schema change, data change, Docker reset, or `.env` access occurred. No files were staged, committed, or pushed.
- Backend `test-compile` completed successfully after removal; it compiles main and test sources without running Spring or connecting to a database. See the implementation report for details.

The JPA-only architecture decision remains a separate future implementation concern. Entity Audit may proceed as analysis, but changes to Hibernate DDL settings, profiles, application runners/resources, datasources, or real databases remain outside this cleanup authorization and require their own approved task.
