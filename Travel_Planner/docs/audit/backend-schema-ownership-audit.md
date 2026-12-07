# Backend Schema Ownership Audit

**Date:** 2026-12-06  
**Scope:** Read-only inspection of `backend/src/main` entities, configuration, startup hooks, custom migration runners, SQL resources, and existing FK audit evidence. No source/config/migration files were changed; no application, migration, DDL, or DML was executed.

## Executive summary

**[Source verified]** The duplicate `activities.canonical_place_id` FK is not an isolated schema-management pattern. It is a clear example of a broader split-ownership architecture:

- Hibernate owns entity-derived schema in default and test configurations (`ddl-auto=update`).
- Thirteen custom `ApplicationRunner` components also create/alter/drop schema or perform backfills. Four additionally implement `InitializingBean` and run an initialization method before their `ApplicationRunner` callback.
- A bean-factory postprocessor makes only four specific runner beans dependencies of the EntityManagerFactory; most other custom DDL runs after Hibernate has initialized the persistence unit.
- Two SQL scripts in resources document manual DDL, outside a version ledger or automatic migration mechanism.
- Startup seeders and some runners perform DML as well as DDL, making application startup an operational data-change event too.

**[Inference]** With `ddl-auto=update`, ORM schema generation may create or alter mapped tables first and the custom runners may then skip, add a second constraint, or operate against a shape different from their assumed legacy schema. With production `ddl-auto=validate`, EntityManagerFactory validation occurs before ordinary `ApplicationRunner` migrations; missing entity tables/columns needed by JPA can therefore prevent the later runner from executing at all.

**[Live MySQL verified, prior read-only audit only]** The local `travel_planner` database was previously verified to contain two FKs on `activities.canonical_place_id`, one `NO ACTION` and one `SET NULL`. That directly confirms the concrete duplicate. **No comprehensive live-schema comparison was performed for this broader audit**, so findings about other actual DB constraints/columns are source-based risks, not claims about production or every local table.

### Overall assessment

The root issue is **not simply that there are multiple migration classes**. It is that schema ownership, lifecycle timing, idempotency, and deployment state are distributed across Hibernate, runners, manual SQL, and seeders without one authoritative ordered schema history. A controlled in-house migration process can be a viable target and is assessed below; adopting Flyway/Liquibase is not assumed or required by this audit.

## Evidence labels

- **[Source verified]** Directly found in current source/configuration/resources.
- **[Live MySQL verified]** Read from the local database in the prior read-only duplicate-FK audit. It is not an assertion about production.
- **[Inference]** Likely lifecycle or operational consequence derived from source and framework ordering, not observed in a live startup trace.
- **[Not verified / insufficient data]** Cannot be established without a broad live schema snapshot, deployment logs, or environment-specific migration records.

## 1. Inventory scope and ORM relationships

**[Source verified]** Searched Java source under `backend/src/main/java/Travel_Planner/Travel_Planner/model` for `@OneToOne`, `@OneToMany`, `@ManyToOne`, `@ManyToMany`, `@JoinColumn`, and `@JoinTable`.

- 37 entity classes contain relationship/join annotations.
- Occurrence counts: `@OneToOne` 8; `@OneToMany` 2; `@ManyToOne` 66; `@ManyToMany` 0; `@JoinColumn` 71; `@JoinTable` 0. Counts include inverse mappings and association metadata, not necessarily one distinct FK per annotation.
- The inventory is complete for direct matches in the `model` tree. No relationship annotations were found outside that tree in the search.

Entity inventory (relationship-bearing classes):

`Activity`, `AdministrativeArea`, `AnnouncementRead`, `Comment`, `ContentObject`, `Conversation`, `ConversationReadState`, `EmailChangeRequest`, `EmailVerificationToken`, `Favorite`, `Follow`, `Friendship`, `Itinerary`, `ItineraryAccessGrant`, `ItineraryDay`, `ItineraryPlace`, `ItineraryShare`, `MediaAsset`, `Message`, `Notification`, `NotificationLikeActor`, `OfflineDownload`, `PasswordResetToken`, `Place`, `PlaceProviderMapping`, `Post`, `PostLike`, `PostMedia`, `PostReport`, `Rating`, `SavedItinerary`, `SystemAnnouncement`, `UserBlock`, `UserDeviceToken`, `UserIdentity`, `UserMessagingSettings`, and `UserSession`.

Some relationships are inverse `mappedBy` sides (`ContentObject`, `AdministrativeArea`, `Place`); they do not independently create a child FK. Most owning relationships use implicit constraint names/actions. Explicit FK-name exceptions found include `Place.administrative_area_id` (`fk_places_admin_area`) and `Conversation.last_message_id` (`fk_conversations_last_message`).

## 2. All schema-changing owners found in source

### Custom startup runners

**[Source verified]** Thirteen classes implement `ApplicationRunner`; four of these also run an `InitializingBean.afterPropertiesSet()` initialization path. Most use direct JDBC/metadata checks; DDL is not centralized behind a single migration API.

| Component | Schema/data responsibility and notable risk |
|---|---|
| `UserHandleBackfillRunner` (`@Order(1)`) | Adds `users.handle`, backfills handles, alters column nullability, adds unique key. Catches/logs some schema errors and continues startup. The unique-key creation path is not a reliable semantic reconciliation/repair mechanism. |
| `EmailVerificationMigrationRunner` (`@Order(2)`) | Adds/backfills `users.email_verified` and `token_version`; creates `email_verification_tokens`; uses MySQL advisory lock. It checks columns/table existence, not full definitions. |
| `PasswordResetMigrationRunner` (`@Order(3)`) | Creates `password_reset_tokens`; uses advisory lock; table-exists check does not verify expected columns/FK/indexes. |
| `DestinationConsolidationMigrationRunner` (`@Order(4)`) | Adds canonical-place column/FK/index and backfills; optional contract phase drops legacy columns/table. FK and index guards are name-only; destructive contract is controlled by `app.migration.contract-destination`. |
| `UserIdentityMigrationRunner` (`@Order(4)`) | Creates `user_identities`; completion logic primarily checks table existence. Same `@Order` as destination runner gives no declared ordering between the pair. |
| `AdministrativeAreaMigrationRunner` (`@Order(5)`, import disabled by default) | Creates/extends administrative-area schema and imports/updates catalog data when enabled. Has an advisory lock and data freshness checks. Creates `trust_classification` and its index. |
| `SampleItineraryPlaceMigrationRunner` (`@Order(5)`) | Backfills/creates `itinerary_places` links (DML); depends on several existing tables, skips/errors when prerequisites are missing; same order as other runners is not deterministic. |
| `SessionAndEmailChangeMigrationRunner` (`@Order(5)`) | Creates `user_sessions` and `email_change_requests`; advisory lock; completion check is table presence rather than exact schema. |
| `PlaceAdministrativeAreaMigrationRunner` (`@Order(6)`, linking disabled by default) | Repeats administrative-area trust-column/index setup and adds `places.administrative_area_id`, FK and index; may update/link Place data when enabled. Its schema work overlaps the AdministrativeArea runner. |
| `AuditLogMigrationRunner` (`@Order(7)`, also `InitializingBean`) | Creates `audit_logs`, adds `correlation_id`, creates indexes, and verifies selected schema features. A postprocessor forces this runner before JPA; the ApplicationRunner invokes it again. |
| `AdminUserMigrationRunner` (`@Order(8)`, also `InitializingBean`) | Ensures `users` Admin-filter index and performs legacy `admin_role_guard` cleanup/lock-related work. Initialization is forced before JPA; it also runs again as an ApplicationRunner. A manual SQL resource independently drops the same legacy table. |
| `AdminItineraryMigrationRunner` (`@Order(9)`, also `InitializingBean`) | Adds the Admin itinerary composite index. Initialization is forced before JPA and then invoked again by ApplicationRunner. Index presence is guarded by name, not definition. |
| `SystemSettingMigrationRunner` (`@Order(10)`, also `InitializingBean`) | Creates `system_settings` and seeds default settings. Initialization is forced before JPA and then repeated after startup. DDL and DML are coupled in one startup operation. |

`@Order` defines ordering among Boot runners, not ordering before EntityManagerFactory initialization. Equal order values do not establish a stable relative order. Four `InitializingBean` paths can run earlier, but only the postprocessor-selected beans are explicit EntityManagerFactory dependencies.

### Other startup/data and manual schema owners

- **[Source verified]** `seeder/DataSeeder.java` implements `CommandLineRunner` and writes seed/demo data. It is a startup DML owner, not a discovered schema DDL owner; its writes still mean startup is not read-only.
- **[Source verified]** `AuditSchemaDependsOnPostProcessor` makes `auditLogMigrationRunner`, `adminUserMigrationRunner`, `adminItineraryMigrationRunner`, and `systemSettingMigrationRunner` dependencies of the EntityManagerFactory when present. It does not include the other DDL runners.
- **[Source verified]** `src/main/resources/db/migration/add_itinerary_category_icon_code.sql` is a manual `ALTER TABLE itinerary_categories ADD COLUMN icon_code ...` script. Its field is also represented by the JPA model, so Hibernate `update` can be a second schema owner for the same column.
- **[Source verified]** `src/main/resources/db/migration/drop_admin_role_guard_table.sql` is a manual destructive script. `AdminUserMigrationRunner` also has startup cleanup for `admin_role_guard`; release sequencing and whether the script was applied are not recorded here.
- No Flyway/Liquibase configuration or central migration-history ledger was found in the inspected backend source/resources. **[Source verified within the inspected tree; not a claim about external deployment tooling].**

## 3. Hibernate modes by configuration

**[Source verified]**

| Configuration | `spring.jpa.hibernate.ddl-auto` | Consequence |
|---|---|---|
| `src/main/resources/application.properties` | `update` | ORM may mutate entity tables/columns/constraints during persistence-unit startup. |
| `src/test/resources/application.properties` | `update` | Tests can create/update schemas in their configured datasource; test isolation must be explicit. |
| `src/main/resources/application-prod.properties` | `validate` | ORM checks the mapping/schema but does not create/alter it. Required schema must pre-exist before EntityManagerFactory validation. |

No additional `ddl-auto` profile override was found by searching `application*.properties`, `.yml`, and `.yaml` under `backend/src`.

## 4. Entity/migration overlap and schema ownership conflicts

| Schema object | Entity / ORM side | Runner or SQL side | Assessment |
|---|---|---|---|
| `activities.canonical_place_id` FK | `Activity.place` maps an unnamed nullable ManyToOne. | Destination runner creates named `fk_activities_canonical_place ... ON DELETE SET NULL`, with name-only guard. | **[Source verified]** Direct duplicate ownership. **[Live MySQL verified]** The local DB has both `NO ACTION` and `SET NULL` FKs. |
| `places.administrative_area_id` | `Place` declares the association and explicit FK name `fk_places_admin_area`. | `PlaceAdministrativeAreaMigrationRunner` adds the same-named FK/index. | **[Source verified]** Intended to be aligned by constraint name, but runner conditions and name existence must be reviewed; it is not a single-owner arrangement. A live duplicate was not checked in this audit. |
| `administrative_areas.trust_classification` + index | Entity field/index mapping is ORM-managed when `update` is active. | Both `AdministrativeAreaMigrationRunner` and `PlaceAdministrativeAreaMigrationRunner` ensure/add the same column and index. | **[Source verified]** Three-way ownership (Hibernate plus two runners); two runners share the same order value. Existing-column checks may cause one runner to skip associated index repair. |
| `administrative_areas` self-parent FK | `AdministrativeArea.parent` is a ManyToOne; `children` is inverse. | AdministrativeArea runner's `CREATE TABLE IF NOT EXISTS` declares a self FK. | **[Source verified]** ORM can create the mapped table first under `update`; runner's `IF NOT EXISTS` does not reconcile an already-existing table's FK definition. |
| Entity-backed auth/session tables | Entities map verification/reset tokens, sessions, email-change requests, and identities. | Dedicated runners `CREATE TABLE IF NOT EXISTS` for the same tables. | **[Source verified]** Hibernate may create mapped structures first in `update`; `IF NOT EXISTS` does not validate shape. In `validate`, these tables must exist before JPA initialization, before ordinary ApplicationRunner execution. |
| `users.handle` and unique key | User entity maps the handle field/constraints. | UserHandle runner adds/backfills/modifies it and adds a unique key. | **[Source verified]** ORM and runner both own mapped schema; startup also performs data migration. A failed uniqueness addition can leave incomplete rollout. |
| `audit_logs` and indexes | No conventional AuditLog entity is identified in the model inventory; accessed through its custom implementation. | AuditLog runner creates table/column/indexes before JPA and verifies again after. | Dedicated custom owner is appropriate if its lifecycle is kept explicit; still ad hoc rather than versioned and shape checks are incomplete. |
| `itinerary_categories.icon_code` | JPA model maps the column. | Manual `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` adds it. | **[Source verified]** Overlap. In prod, this manual script must be applied before `validate`; in dev Hibernate may add it independently. |
| `admin_role_guard` | Legacy locking infrastructure; no entity identified in relation inventory. | AdminUser startup cleanup and manual `DROP TABLE IF EXISTS` script. | **[Source verified]** Two DDL paths govern removal; deployment order relative to old app versions matters. |
| Admin indexes on `users`/`itineraries` | Hibernate may create entity indexes declared by JPA. | AdminUser/AdminItinerary runners create named indexes. | **[Source verified]** ORM and runner may overlap; the custom checks generally recognize names rather than compare column sequence/order/uniqueness. |

This matrix identifies source-level overlap; except for the canonical-place FK, it does **not** claim those conflicts are present in the current or production database.

## 5. Execution order and production compatibility

### Unsafe/fragile ordering

1. **[Source verified]** Most migration DDL is in `ApplicationRunner.run`, after Spring has built the application context and EntityManagerFactory. `@Order(1..10)` sorts runners after that point; it cannot precede ORM schema processing.
2. **[Source verified]** Only AuditLog, AdminUser, AdminItinerary, and SystemSetting migration beans are explicitly made EntityManagerFactory dependencies by `AuditSchemaDependsOnPostProcessor`. The postprocessor comment describes the audit log use case, but the selected list expands beyond audit; other migration runners are not listed.
3. **[Inference]** Under `ddl-auto=update`, Hibernate can create/update mapped schema before other runners. A runner can then add the same constraint/index under another name, or skip checking an object that exists with the wrong shape.
4. **[Inference]** Under production `validate`, any missing mapped table/column/constraint required by Hibernate validation can stop startup before post-JPA runners can create it. Runners that are pre-JPA dependencies are exceptions, but they are not a comprehensive bootstrap schema for all entities.
5. **[Source verified]** `DestinationConsolidationMigrationRunner` has an opt-in contract phase that drops legacy columns/table. It executes as a startup runner, so enabling the property turns app startup into a destructive migration operation.
6. **[Source verified]** Administrative-area and sample-itinerary runners share `@Order(5)`. Their relative sequence is not specified. The former can be disabled by default while another runner at the same order assumes existing tables, so the order number is not a dependency graph.
7. **[Inference]** Multiple application replicas can enter startup runners concurrently. Named advisory locks mitigate some migration runners, but there is no single global migration lock/ledger coordinating all runners and Hibernate; a lock in one runner does not serialize another runner or ORM schema updates.

### Compatibility matrix

| Environment/mode | Current behavior | Assessment |
|---|---|---|
| Default/dev (`update`) | Hibernate modifies entity schema; later startup runners also modify schema and data. | Convenient but split ownership can drift and duplicate objects. Do not treat as production-safe schema management. |
| Tests (`update`) | ORM auto-updates the test datasource; runners/seeders can still run, depending on test context. | Requires isolated disposable schemas and tests that deliberately exercise clean and partial schemas. Existing test annotations/config do not prove all test DBs are isolated. |
| Production (`validate`) | Hibernate expects schema to be complete before EntityManagerFactory initialization; four selected custom runners can initialize first. | Safe from Hibernate DDL, but not intrinsically deployable: manual SQL and unselected startup migrations must be applied in correct order before app startup. |

## 6. Idempotency, locking, and schema-check weaknesses

### Guards that are name/presence-only

- **[Source verified]** Destination runner's FK helper tests only `FK_NAME`; index helper tests only `INDEX_NAME`. It does not compare source/target columns, referenced key, delete/update rule, index columns/order, or uniqueness.
- **[Source verified]** Generic `tableExists`/`columnExists` checks are presence checks. `CREATE TABLE IF NOT EXISTS` only suppresses “already exists”; it does not verify or repair an existing object's shape.
- **[Source verified]** UserIdentity runner's schema-complete check is table existence; SessionAndEmailChange checks table presence. Email/password runners check the mapped column/table presence and do not prove all expected constraints/indexes/definitions.
- **[Source verified]** AuditLog checks the table, selected column, and expected index names, but name presence does not prove each index definition. Admin index migrations use name-oriented checks. An object with a matching name but wrong definition may be reported as complete.
- **[Source verified]** UserHandle runner catches some DDL failures and logs a warning. This can leave the schema incomplete while startup proceeds; name existence for the unique key does not by itself prove correct uniqueness semantics.

### Partial-schema and rerun risks

- **[Source verified]** In AdministrativeArea and PlaceAdministrativeArea migration paths, index creation is coupled to adding `trust_classification`; an existing column with a missing index can skip index repair. In the opposite partial state (index exists but column check says absent), the unconditional index attempt may fail.
- **[Inference]** Check-then-DDL is not atomic. Even if a runner has a MySQL `GET_LOCK`, metadata checks and DDL can fail due to concurrent ORM updates, another runner, interrupted prior execution, or a different app instance not sharing the same lock protocol.
- **[Source verified]** Some runners acquire `GET_LOCK`; not all schema-mutating paths share the same lock. Several lock-failure/error paths differ (some throw, some warn/return, some continue). This creates inconsistent fail-closed vs fail-open behavior.
- **[Source verified]** MySQL DDL commonly commits implicitly; multi-step migrations spanning DDL and DML should not be assumed atomic merely because a Java method has a connection or transaction context. The runners contain sequences where partial completion is possible.
- **[Source verified]** Contract cleanup drops columns/table conditionally, but without a central applied-version record there is no global record tying that irreversible step to application build compatibility.
- **[Inference]** A fresh database does not have one deterministic bootstrap path: `update` can create JPA objects, custom runners can create non-JPA objects/backfill data, SQL scripts are manual, and `DataSeeder` may populate data. The result can differ depending on which starting schema and release order are used.

## 7. Database verification boundary

- **[Live MySQL verified]** The previously audited local database `travel_planner` had two `activities.canonical_place_id → places.place_id` FKs (`NO ACTION` and `SET NULL`). This validates that at least one source-level ownership conflict has materialized in a database.
- **[Not verified / insufficient data]** This audit did not run `SHOW CREATE TABLE`/`information_schema` for every backend table and did not connect to production. Therefore no statement is made that other matrix overlaps exist in the live DB, that every entity relation has a physical FK, or that production has the same migration state.
- **[Not verified / insufficient data]** No deployment logs, schema snapshots, or records of manual SQL application were available to confirm which migrations have been applied in every environment.

## 8. Recommended target architecture

### Decision criteria

The target must define exactly one schema authority; produce ordered, reviewable changes; support clean database creation and incremental upgrades; run before application ORM validation; serialize multiple deployment actors; detect drift; and make failure stop rollout. It must not let every API instance silently perform broad schema mutation at startup.

### Option A — Controlled migrations in the existing architecture (viable near-term target)

This is the lower-dependency path and is compatible with current project conventions if implemented as a deliberate process rather than as the current scattered runners:

1. Use immutable, ordered SQL migration files as the canonical history (the repository already contains manually applied SQL examples), with a lightweight schema-version ledger maintained by a single migration command or controlled deployment job.
2. Apply migrations explicitly before starting/upgrading the Backend, using a deployment identity with only the required migration privileges. App runtime credentials should not need DDL privileges.
3. Require exact version/checksum tracking, a single migration lock, fail-fast behavior, and pre/post assertions. Existing-state adoption needs a reviewed baseline process.
4. Keep entity mappings descriptive; set Hibernate to `validate` in dev/test/prod once each environment has a reproducible schema bootstrap. No Hibernate `update` in shared/production data stores.
5. Backfill data and destructive contract migrations as separate, explicitly approved stages with compatibility windows, backup/rollback or forward-repair plans, and observability.
6. Test migration SQL against empty and representative legacy schemas. Do not have regular application instances run the DDL automatically.

This could be implemented with plain SQL plus a small internal CLI/controlled runner. If retained as Java, it should be a dedicated pre-ORM/deployment process with immutable versioned scripts—not ordinary `ApplicationRunner`s in the web app. Avoid using Spring `InitializingBean` as a hidden migration phase.

### Option B — Adopt a migration framework after evaluation

A framework may provide migration history, checksums, ordering, locking, and CLI integration, but it is **not the default recommendation by assumption**. Evaluate adoption only if the team wants its operational tooling and verifies compatibility with MySQL, existing unversioned schemas, deployment permissions, rollback/forward-fix policies, CI, and baseline adoption. It must still run before `ddl-auto=validate`; a framework does not by itself reconcile undocumented historical drift safely.

### Recommendation

**[Recommendation based on source audit]** First consolidate the existing custom approach into controlled, versioned, pre-deployment SQL with a ledger/lock and explicit environment workflow. This offers the smallest conceptual jump from the project's current SQL resources and avoids extending the current startup-runner pattern. Decide later whether a migration framework reduces ongoing operational burden enough to justify introducing it. In either case, Hibernate should validate only after the migration step is complete.

## 9. Phased transition plan

### Phase 0 — Freeze and baseline

- Inventory entity mappings, runner DDL, SQL resources, and environment schema snapshots.
- Capture full `SHOW CREATE TABLE` and `information_schema` metadata for all environments using read-only credentials.
- Identify every unmigrated/manual change and compare exact definitions, including actions, index columns/order, nullability, defaults, collations, and uniqueness.
- Do not drop constraints or infer applied migrations from a matching object name alone.

### Phase 1 — Define schema contract

- Select one canonical migration owner and runtime/deployment privilege split.
- Establish the migration ledger format, ordering/version naming, checksum policy, lock, failure behavior, and clean-install bootstrap.
- Record the intended FK/delete behavior and index semantics for all entity mappings.

### Phase 2 — Baseline existing environments

- Create a reviewed baseline corresponding to each known database state; identify drift explicitly.
- Add a corrective migration for existing duplicates, including a validation query and staged deployment plan. Do not auto-drop on app startup.
- Document one-time manual SQL files as applied migrations or retire them after equivalent migrations are tracked.

### Phase 3 — Move schema work out of app startup

- Convert each startup DDL operation into a versioned migration. Keep true data seeding separate from schema changes and make it opt-in/idempotent.
- Split expand/backfill/contract changes. Require an explicit release gate before contract/destructive steps.
- Remove duplicate schema logic and ordinary runtime DDL privileges after each migration is proven.

### Phase 4 — Enforce validation-only ORM

- Set `ddl-auto=validate` consistently for developer/test/prod profiles once bootstrap works from empty schema.
- Ensure migration command completes before persistence unit/app startup in local, CI, staging, and production workflows.
- Deploy with expand-first compatibility, verify, then contract only after old app versions are gone.

### Phase 5 — Operate and prevent regression

- Add CI that applies migrations to an empty database and representative previous schema snapshots, then validates ORM startup.
- Add drift detection and review gates for entity changes without matching migration changes.
- Keep a periodic read-only metadata audit for production and retain migration logs/releases.

## 10. Tests to add before changing ownership

1. **Clean bootstrap:** apply the migration set to an empty supported MySQL version; assert every mapped entity table, column, FK, index, unique constraint, nullability, and default; then start Hibernate with `validate`.
2. **Upgrade path:** migrate a sanitized snapshot at each supported baseline/version to current, preserving rows and establishing exact schema.
3. **Partial migration:** interrupt/fail after each DDL/DML boundary and verify retry either safely resumes or fails with a precise repair instruction.
4. **Duplicate FK reconciliation:** existing generated-name FK, exact named FK, conflicting delete rule, same name/wrong target, and duplicate equivalent constraints; assert one intended definition and no accidental row mutation.
5. **Semantic index validation:** same name/wrong columns/order/uniqueness and right definition/different name cases.
6. **Concurrent execution:** two migration processes against the same DB; verify one serialized application and no duplicate DDL or data corruption.
7. **Runtime privilege test:** normal app account cannot execute DDL; migration identity can perform only required operations.
8. **Profile matrix:** `validate` succeeds after migration in dev, test, staging, prod; fails clearly when migration is deliberately omitted.
9. **Migration DML:** backfills preserve existing values, are restart-safe, and report counts; catalog import and sample-link seeding are isolated from schema migrations.
10. **Expand/contract compatibility:** old and new application versions operate against expand schema; contract is blocked until old version is absent.
11. **Manual script accounting:** every resource SQL file is tracked/applied exactly once through the migration history and absent from untracked operational instructions.
12. **Entity/migration parity check:** compare the Hibernate metadata/expected schema with the migration-produced schema; fail CI when entity changes have no migration counterpart.

## 11. Review limitations and files inspected

**[Source verified]** Inspected `AGENTS.md`, `docs/ai/01-architecture.md`, the development log for historical context, the complete model relationship annotation inventory, all backend `config/*Runner.java` components found by source scan, `AuditSchemaDependsOnPostProcessor`, `application*.properties`/YAML profiles, SQL migration resources, and the existing duplicate-FK audit.

No application startup, test suite, migration, DDL, DML, `.env` inspection, or comprehensive live database query was performed. No production schema was accessed. Database conclusions are limited to the previously verified local duplicate FK snapshot.
