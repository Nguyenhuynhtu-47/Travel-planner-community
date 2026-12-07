# Backend Schema Migration — Pre-Implementation Audit

**Audit date:** 2026-12-06
**Scope:** Read-only pre-implementation audit for the controlled SQL migration proposal in `docs/audit/backend-schema-ownership-migration-plan.md`.
**Disposition:** **Gate A — READY WITH CONDITIONS** for isolated Migration Foundation development; **Gate B — NOT READY** for project-database baseline/adoption or any migration applied to Local/Test/Production.

> [!IMPORTANT]
> No live DB connection was attempted in this audit: the available `.env` application identity did not match the approved `travel_audit` read-only identity, so the safety guard stopped before connecting. Current Local/Test/Production schema, data, grants, MySQL server version and SQL mode remain unverified. This report does not treat source, tests, Git history, or old development-log observations as proof of current database state.

## 1. Executive summary

Readiness is split into two independent gates. **Gate A — Migration Foundation Development: READY WITH CONDITIONS.** The approved plan defines sufficient source-level requirements to develop and test the CLI foundations (raw-byte SHA-256, version/checksum validation, SQL splitter contract, ledger/state machine, lock and recovery behavior) on a separately provisioned disposable MySQL database containing only synthetic data. The disposable target must first be positively identified as isolated, resettable, and unrelated to every project environment. Gate A grants no authority to connect to project databases, use project data, baseline/adopt a database, create a migration intended for an existing project database, or disable/convert current runners.

**Gate B — Database Baseline & Adoption: NOT READY.** The blocking gaps are independently approved read-only evidence for every project environment, current object/data snapshots, attributable deployment/application history, drift classification, and required architecture/compatibility/recovery approvals. No baseline/adoption or project-database migration is authorized until these are closed.

- **[VERIFIED — source/config]** Default/local `application.properties` and test properties use `spring.jpa.hibernate.ddl-auto=update`; production properties use `validate`. Default seed configuration is enabled; test and production seed flags are disabled. Area import/link flags default false.
- **[VERIFIED — local configuration inspection]** The `.env` datasource URLs matched the localhost Local/Test targets, but the configured database username was not `travel_audit`. The credential was not displayed. No connection was attempted using that application identity.
- **[BLOCKED — live DB]** Consequently, current server identity/version, `@@sql_mode`, schema objects, data invariants, grants and runtime migration state are unknown for all environments. The installed MySQL client reports 8.0.37; that is a client version, not server evidence.
- **[HISTORICAL — development log]** Older log entries record Local/Test database actions and snapshots. They are not current snapshots. A past local `travel_planner` observation found duplicate canonical-place FKs and 114 valid references; it did not prove which actor created the constraints.
- **[VERIFIED — source/config]** The backend has 13 custom `ApplicationRunner` migration components, four also implementing `InitializingBean`; plus `AuditSchemaDependsOnPostProcessor`, two manual SQL resources, and `DataSeeder`. There is no single current version ledger controlling these owners.
- **[BLOCKER]** Production endpoint/identity and an approved read-only access route or sanitized object-level export are unavailable. Production is not to be inferred from Local/Test.
- **[BLOCKER]** The default category seeding path in `DataSeeder` executes before the general seed-enabled guard. The production profile flag alone therefore does not establish that startup is write-free; this requires code-owner resolution before cutover.

### Readiness summary

| Gate | Scope | Status | Remaining conditions |
|---|---|---|---|
| Gate A | Develop Migration Foundation independently (CLI, checksum/version rules, SQL splitter, ledger/state machine, locking, recovery and tests) | **READY WITH CONDITIONS** | First prove a dedicated disposable MySQL instance/schema is isolated, synthetic-data-only, resettable, and cannot target project environments. Keep all work/test configuration separate; no project DB connection/data, baseline/adoption, project migration authoring, or automatic runner conversion/removal. |
| Gate B | Baseline/adopt and apply migrations to project Local, Test, Production databases | **NOT READY** | Approved read-only identity and current grants per environment; server/version/sql_mode; object-level schema and data invariants; deployment execution evidence; cross-environment drift review; owner approvals; and representative isolated upgrade/recovery/compatibility tests. |

Gate A status is conditional permission for foundation work only—not permission to modify project source/runtime migration owners or execute any migration against a project database. Gate B remains blocked.

## 2. Scope, method, and evidence labels

Reviewed project guidance, the complete migration plan and prior schema-ownership/duplicate-FK audits, backend environment properties, `.env` variable names and safe non-secret target/identity comparisons, migration runner/source inventories, SQL resources, Git history for the listed components, and development-log evidence. A guarded connection check rejected the currently configured application identity before attempting a connection. No passwords, tokens, or secret values are reproduced.

No application, test, build, migration, DDL or DML was executed. No `.env`, source/configuration, SQL, database or permission was changed. Only this report and the development log entry are authorized deliverables.

Labels:

- **VERIFIED — source/config:** directly inspected current repository content or safe configuration metadata.
- **HISTORICAL — log/Git:** evidence of an earlier event or source introduction; not current live state.
- **PARTIALLY VERIFIED:** limited evidence with an explicit scope caveat.
- **NOT VERIFIED:** no adequate evidence.
- **BLOCKED:** verification could not safely proceed with the available authorized access.
- **NEEDS APPROVAL:** a product/DBA/operations decision is required.

## 3. Environment and connectivity matrix

| Environment | Source configuration | Current live connection / schema | Assessment |
|---|---|---|---|
| Local/default | `DB_URL` defaults to local `travel_planner`; properties use `ddl-auto=update`; seed flag defaults true; area import/link default false. `.env` URL target matched localhost, but its username did not match the authorized read-only account. | **BLOCKED.** Guard halted before connecting. No server/version/sql_mode/grants/schema/data queries performed. | Do not use the application credential for this audit. Supply an approved local read-only secret injection path or sanitized metadata/data-invariant export. |
| Test | `DB_TEST_URL` defaults to local `travel_planner_test`; properties use `ddl-auto=update`; seed flag disabled. `.env` target matched localhost but configured username was not the authorized read-only account. | **BLOCKED.** No connection/query attempted. Historical test records are not current verification. | Confirm isolated disposable test schema and provide approved read-only access/export. |
| Production | `application-prod.properties` requires externally supplied `DB_URL` and database credentials; `ddl-auto=validate`; seed flag disabled; area import/link defaults false. | **BLOCKED / NOT VERIFIED.** No approved Production endpoint/credential or metadata export was available. No connection attempted. | Obtain production DBA/operator-provided read-only endpoint/account or sanitized full metadata export. Do not substitute localhost or infer from the profile. |

### Server and privilege facts

- **MySQL client:** installed client reports 8.0.37 (**client only**).
- **MySQL server version, hostname, SQL mode, engine defaults, transaction settings:** **NOT VERIFIED**; no server query was run.
- **Database account grants per environment:** **NOT VERIFIED**. The read-only grant previously confirmed for `travel_audit` is historical user-provided context, not an independent current `SHOW GRANTS` result in this audit.
- **Read-only identity (`travel_audit`):** The user previously reported successful PowerShell login and read-only `SELECT`, `SHOW VIEW` grants on `travel_planner.*`; that is historical user-supplied context only. This audit did not verify that the account still exists, that its current grants remain read-only, or that it can read all required metadata. Re-verify account identity and actual grants through approved read-only evidence separately for each environment. Do not assume earlier privileges remain in force.
- **Authentication plugin:** `caching_sha2_password` was supplied as prior context, not re-queried here.
- **Connection failure detail:** no MySQL connection error code exists because the guarded check declined to attempt a connection after detecting the identity mismatch. It is not accurate to report this as a server/network failure.
- Secret acquisition must use the approved local secret mechanism outside chat, with an explicitly approved read-only identity. Do not modify `.env`, request or print passwords, try root, or alter grants.

## 4. Migration and startup-owner inventory with application evidence

Git history proves when source/resources were introduced or changed, not whether a migration ran in any environment. Historical development-log evidence is labeled separately. Current database application state is unverified for every row below.

| Component/resource | Source-level responsibility | Historical application evidence | Current status |
|---|---|---|---|
| `UserHandleBackfillRunner` | Adds/backfills `users.handle`, changes nullability, unique key. | No attributable live run evidence found. | **NOT VERIFIED** |
| `EmailVerificationMigrationRunner` | `users.email_verified`, `token_version`, token table and backfill. | No attributable live run evidence found. | **NOT VERIFIED** |
| `PasswordResetMigrationRunner` | Password-reset token table/FK/indexes. | No attributable live run evidence found. | **NOT VERIFIED** |
| `DestinationConsolidationMigrationRunner` | Canonical-place column/FK/index, backfill; optional destructive contract cleanup. | Historical local DB audit observed two FKs on `activities.canonical_place_id` (`NO ACTION`, `SET NULL`) and 114 valid references (development log lines 12963–12966). Log explicitly says exact DDL creation events/actor were not proven (line 12965). | **PARTIALLY VERIFIED historically; NOT VERIFIED now** |
| `UserIdentityMigrationRunner` | Creates `user_identities` schema. | No attributable live run evidence found. | **NOT VERIFIED** |
| `AdministrativeAreaMigrationRunner` | Area schema and optional catalog import/refresh. | Historical log lines 12870–12874 record a 3,355-row catalog comparison and `administrative_catalog_metadata` dropped from `travel_planner` and `travel_planner_test`; two later startups recorded both area runners skipped and catalog retained. This proves only those historical operations/state. | **HISTORICAL evidence; current status NOT VERIFIED** |
| `SampleItineraryPlaceMigrationRunner` | DML backfill for sample itinerary-place associations. | Test names/references in log (12879, 12882) only; no live runner execution evidence. | **NOT VERIFIED** |
| `SessionAndEmailChangeMigrationRunner` | Creates sessions and email-change request schema. | No attributable live run evidence found. | **NOT VERIFIED** |
| `PlaceAdministrativeAreaMigrationRunner` | Adds Place-area schema and optionally links Places. | Historical startup was recorded as skipped with the area runner in the two starts above; no link/backfill execution established. | **HISTORICAL skip only; current status NOT VERIFIED** |
| `AuditLogMigrationRunner` | Audit table/column/index DDL; also `InitializingBean`. | No attributable live run evidence found. | **NOT VERIFIED** |
| `AdminUserMigrationRunner` | Admin index and legacy `admin_role_guard` cleanup; also `InitializingBean`. | Log line 12894 explicitly records no `DROP TABLE` in that safety-gate session; no applied cleanup evidence. | **NOT VERIFIED** |
| `AdminItineraryMigrationRunner` | Itinerary index; also `InitializingBean`. | No attributable live run evidence found. | **NOT VERIFIED** |
| `SystemSettingMigrationRunner` | Settings table and default-row writes; also `InitializingBean`. | No attributable live run evidence found. | **NOT VERIFIED** |
| `AuditSchemaDependsOnPostProcessor` | Makes four initializer runners EntityManagerFactory dependencies. | Source-level ordering is verified; runtime ordering/application logs do not establish schema state. | **VERIFIED source; application state NOT VERIFIED** |
| `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` | Manual `ALTER TABLE` for mapped category field. | Log lines 12919–12925 explicitly say created but not executed; no live DB change in that session. | **HISTORICAL not-executed statement; current DB state NOT VERIFIED** |
| `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` | Manual destructive table drop. | No execution evidence; log line 12894 says no drop occurred in that session. | **NOT VERIFIED** |
| `DataSeeder` | Startup DML for default categories and optional demo data. | Log line 12846 describes idempotent nine-category insert behavior, not invocation; lines 12850–12851 state no direct DB operation/change in that schema-edit session. | **Source verified; invocation/current rows NOT VERIFIED** |

**Git-history limitation:** first relevant commits were located for all listed runner/resources (including runner commits `f1aed6a`, `74e9fc8`, `c171c18`, `b8508ab`, `e5cdf78`, `1ccf0cb`, `1d794cd`, `2fa9fcb`, `1543cee`, `d593457`, `cb32126`, `11b3a27`, and SQL resource commits `620d99c`, `c7f7e4d`). These dates establish source history only. No deployment ledger or attributable execution record links those commits to current Local, Test, or Production schemas.

## 5. Schema and data reconciliation status

| Evidence item | Result |
|---|---|
| Current `SHOW CREATE TABLE` / information_schema inventory | **BLOCKED** for Local, Test, Production. No connection made. |
| Current tables, columns, types, nullability, defaults, keys, FKs/actions, indexes | **NOT VERIFIED**. |
| Current views and triggers | **NOT VERIFIED**. No trigger metadata export was available. |
| CHECK constraints and generated columns | **NOT VERIFIED**. Must inspect definitions, expressions, enforcement/state and dependencies; do not confuse mapped/source declarations with live database objects. |
| Stored procedures and functions | **NOT VERIFIED**. Inventory definitions, security/definer metadata and call dependencies if present; current source/doc mentions do not establish existence. |
| Events and other database objects (for example partitions, sequences where supported, synonyms or scheduled objects) | **NOT VERIFIED**. Determine actual object types in use from approved metadata/deployment evidence; record absent versus uninspected distinctly. |
| Current data counts, null/blank distributions, FK orphans, duplicate-key candidates, backfill eligibility | **NOT VERIFIED**. |
| Cross-environment comparison | **BLOCKED**. No claims of equivalence/difference can be made. |
| Prior Local duplicate FK snapshot | **HISTORICAL/PARTIAL**: two canonical-place FKs and 114 valid references observed in the prior audit; not a current snapshot and not evidence of runner authorship. |
| Prior administrative-area snapshot | **HISTORICAL/PARTIAL**: 3,355 catalog rows and metadata-table removal were logged for Local and Test; not current schema proof or proof of which process created the remaining objects. |
| MySQL version compatibility and DDL algorithm/lock behavior | **BLOCKED/UNKNOWN** until the server version, SQL mode, table sizes and metadata are measured. |

The migration plan's object-level baseline requirements remain appropriate: per-environment table/column/FK/index/view/trigger comparison plus independent data invariants, exact schema identity, explicit drift classification and approved allowlists. Extend the inventory to CHECK constraints, generated columns, procedures, functions, events, and any other object types actually used. Record whether each object is verified present, verified absent, or not inspected; a source declaration or document mention is not evidence that an object exists in a live database. A single fingerprint or matching object name is not sufficient.

## 6. Deployment and execution-history evidence

The available development log contains historical local/test startup and DB-operation notes (including those called out in the runner table), but it is not a CI/CD deployment ledger and does not establish complete release history. Git commit history records source changes only. No environment-attributable CI/CD pipeline artifacts, deployment logs, release records, or complete application startup logs were available/reviewed for this audit. Therefore whether each runner or manual SQL resource actually executed on Local, Test, or Production is **NOT VERIFIED** except for the bounded historical events explicitly listed above. Do not infer execution from a commit, test mention, source/resource presence, or current-looking object name. Obtain authenticated deployment evidence per environment and correlate release/build, timestamp, target schema, runner output and outcome; absent records remain `NOT VERIFIED`.

## 7. Security finding — password-like value in development log

- **Location/scope:** `docs/ai/09-development-log.md`, lines 5217 and 5289, in two historical `Live API HTTP Verification` entries describing `POST /api/auth/login` for the same test/user handles. A password-like value appears inline as a `pwd:` field in each entry. The second occurrence appears to repeat the same verification note; no value is copied into this report.
- **Classification:** `NEEDS SECURITY REVIEW`. The available evidence does not establish whether the value is synthetic, a test-only credential, or a real/current credential. Do not treat the field label as proof either way.
- **Recommended handling:** An authorized security/credential owner should privately verify provenance and whether the value remains valid. If it is or may be a real credential, rotate/revoke through the approved secret-management channel and review exposure/access scope. This audit did not edit the log, rewrite Git history, or attempt credential validation.

## 8. Data lifecycle and rollout risks

1. **Default categories:** Source inspection confirms `DataSeeder.seedDefaultCategories()` precedes the general `app.seed.enabled` guard. A disabled production seed flag is therefore not proof of no startup DML. Resolve/gate this behavior before production cutover; do not run the seeder during this audit.
2. **Demo/sample records:** Optional fixture path is separate from schema migration. Its actual environment gating and existing data effects require source-level implementation work and isolated test evidence; historical tests do not prove production safety.
3. **Area catalog import/link:** Properties default the import/link features off, and historical starts recorded skips. Current property overrides and live catalog/link state remain unknown. Any future refresh policy needs preview, non-destructive defaults, provenance and explicit stale-code deletion approval.
4. **Backfills:** Existing values, null counts, collisions, ambiguities, references and expected update counts are unknown without data queries. No backfill can be approved from source or object existence alone.
5. **Destructive contract:** Admin guard cleanup and destination legacy drops have no complete current application-state evidence. Treat as gated forward-only changes; no drop based on history/name alone.

## 9. Compatibility, downtime, and recovery classification

| Change class | Current assessment | Required evidence before scheduling |
|---|---|---|
| Additive DDL / index creation | **UNKNOWN_BLOCKING**: server version, table sizes, engine, lock algorithm and production workload are unmeasured. | Exact metadata, row/table sizes, supported MySQL version, online DDL behavior, lock impact, replica/backup/recovery plan, and rehearsal on sanitized representative clone. |
| Backfill/data rewrite | **UNKNOWN_BLOCKING**: candidate row counts and ambiguity/orphan rates are unknown. | Read-only preflight counts, predicates, collision handling, batch/lock plan, restart/reconciliation procedure and measured clone execution. |
| FK replacement / duplicate cleanup | **UNKNOWN_BLOCKING; approval required**: intended delete action is unresolved and current FK definitions unknown. | Per-environment FK/data snapshot; business approval of referential action; exact preconditions/postconditions; tested forward recovery. Never test with hard delete in a shared/active DB. |
| Contract/drop operations | **UNKNOWN_BLOCKING; separate approval**: legacy consumers and current object state unknown. | All deployed app versions/dependencies inventoried, backup/restore rehearsal, explicit maintenance/compatibility decision, forward-recovery plan and go/no-go. |
| Validation-only cutover | **NOT READY**: current default/test still use `update`; full canonical bootstrap and production baseline are unproven. | Empty-database bootstrap, legacy upgrade rehearsal, `validate` startup, runner retirement, runtime DDL-denial test, environment-specific baseline approval. |

No downtime estimate is given: current server/table/workload measurements are unavailable. Do not infer that an operation is online or instantaneous from its SQL shape.

## 10. Blockers and required approvals before Gate B

### Evidence/access blockers

- Provide an approved secret-injection method for a dedicated read-only identity separately for each environment, without sending secrets in chat or changing `.env`; alternatively provide a sanitized, sufficiently complete snapshot.
- For each environment, verify identity (`SELECT DATABASE(), CURRENT_USER(), @@hostname`), MySQL server version, `@@sql_mode`, grants and schema identity. Do not use root or application credentials.
- Capture raw `SHOW CREATE TABLE` and normalized metadata for tables, columns, FKs, indexes, CHECK constraints, generated columns, views and triggers; inventory procedures, functions, events and other object types actually used. If required metadata is inaccessible to the approved read-only identity, have the DBA provide a sanitized export rather than broadening privileges.
- Capture read-only data invariants for affected backfills and references: row counts, null/blank counts, orphans, unique collisions and relationship counts.
- Obtain Production configuration and access through the Production DBA/operator; do not treat localhost or profile defaults as Production evidence.

### Owner decisions

- Approve intended `activities.canonical_place_id` referential action and the canonical schema contract.
- Select migration owner/identity and runtime-versus-migration privilege model.
- Approve versioning, ledger, checksum, locking, failure/reconciliation and baseline adoption policy (the plan proposes these; they are not implemented).
- Decide how category defaults, system settings, reference-area imports, sample fixtures and demo seeding are owned and gated.
- Identify release/compatibility policy for each destructive contract operation and assign backup/restore and recovery owners.

### Gate A conditions and hard boundaries

Gate A may proceed only on a dedicated disposable MySQL instance/schema created for this purpose, positively verified as isolated from Local/Test/Production and safe to reset. Use synthetic data only and separate connection configuration/secrets. Do not connect to project databases or use project data; do not perform baseline/adoption; do not author or execute a migration intended for an existing project database; do not automatically convert, disable, or remove any current `MigrationRunner`, SQL resource, Hibernate schema behavior, or seeder. Foundation unit/integration tests can exercise isolated sample schemas only. If isolation cannot be proven, stop before connecting and Gate A becomes `NOT READY` until corrected. This report-refinement task itself implemented none of the foundation.

### Sequenced implementation roadmap

This sequencing adds readiness boundaries to the approved architecture; it does not replace or authorize execution of the migration plan:

1. **Complete this Pre-Implementation Audit** with separate Gate A/Gate B decisions and explicit evidence limits.
2. **Develop the Migration Foundation** only if Gate A isolation conditions are satisfied. Build CLI/checksum/version/splitter/ledger/lock/failure-recovery behavior and test exclusively on disposable MySQL with synthetic data. Do not alter existing runners or target project databases.
3. **Complete a separate baseline per environment** under Gate B: verify read-only identity and grants, capture server/version/sql_mode, deployment history, expanded object inventory and data invariants; classify drift and obtain approvals.
4. **Test upgrade, failure recovery and compatibility** on isolated representative snapshots for each approved starting-state class; test clean bootstrap independently. No project database is a test target.
5. **Convert MigrationRunners and SQL resources incrementally** only after baselines and tests establish exact preconditions, with per-component approval and controlled rollout; preserve existing paths until replacements are proven and explicitly approved for retirement.
6. **Move Hibernate to `ddl-auto=validate`** only after clean bootstrap and each supported upgrade path pass, the application starts successfully in validate-only mode, and startup schema owners are retired under an approved release sequence.
7. **Complete DDL privilege and Production deployment controls**: separate runtime/migration identities, deny runtime DDL, rehearse pre-start migration/canary/recovery, and require Production change approvals and evidence.

Steps 1–2 can be developed independently within Gate A boundaries. Steps 3–7 require Gate B and the plan's phase-specific approval/acceptance gates; passing Gate A does not waive any Gate B prerequisite.

### Gate B preconditions

Do not begin project database baseline/adoption or any migration against a project environment until every environment has an independently reviewed object-level schema and data-invariant baseline; current read-only identity/account existence/grants and metadata access are re-verified; server version and SQL mode are known; deployment/execution history has been correlated or explicitly recorded as `NOT VERIFIED`; all drift is classified; required business/DBA/operations approvals are documented; and clean-bootstrap, representative upgrade, failure-recovery and compatibility rehearsals pass in an isolated environment. The plan's checksum, SQL lexer, lock, ledger state machine, runtime-privilege, runner-retirement and `ddl-auto=validate` gates remain mandatory at their respective phases.

## 11. Final readiness decision

### Gate A — Migration Foundation Development: **READY WITH CONDITIONS**

The plan specifies enough independent foundation work to proceed, but only after isolation and reset-safety of a dedicated disposable MySQL target are demonstrated. This status does not permit access to project environments/data, baseline/adoption, project-targeted migration creation/execution, or automatic changes to existing schema owners. If no isolated disposable target can be proven, Gate A is `NOT READY`.

### Gate B — Database Baseline & Adoption: **NOT READY**

No current project database environment was safely verified; the prior Local/Test configured identities did not match the approved read-only identity, Production access/configuration is not verified, and the current existence/grants/metadata-read scope of `travel_audit` have not been re-confirmed. Current schema/data invariants, expanded object inventory, deployment execution history, cross-environment drift classification, and owner decisions are missing. This is an evidence/access blocker—not a reported MySQL connection error. Historical DB snapshots and logs are leads, not substitutes for current baseline proof. No database, application, migration, DDL or DML operation was performed.
