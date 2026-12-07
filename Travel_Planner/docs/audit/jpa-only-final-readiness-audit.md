# JPA-Only Final Readiness Audit

## Final metadata-exporter rehearsal — 2026-12-07

- Added the [cutover runbook](jpa-only-cutover-runbook.md), [metadata reconciliation procedure](jpa-schema-reconciliation-procedure.md), [backup/restore checklist](jpa-backup-restore-checklist.md), and [environment readiness matrix](jpa-environment-readiness-matrix.md). Local, Shared Test, and Production remain independently **NOT READY**; none was accessed.
- Rehearsal run `3eef95e2aa38` used the existing fail-closed harness and fresh `mysql:8.0.36` disposable: 64-hex container identity and live hostname matched; generated schemas were empty; database/user/server identity matched; port was dynamically bound to loopback; MySQL data used tmpfs with no mounts. The harness removed only its run-labeled container and recorded `cleanupComplete=true`.
- Hibernate `create` generated 41 Entity tables. The test captured A, restarted with `validate` and captured B, then compared A/B using the strict v2 comparator: **zero differences**. Two full application `validate` startups also left metadata unchanged; a synthetic missing `audit_logs.reason` column was rejected by `validate` as expected.
- A valid, versioned **format-v2** reference was copied to [snapshot directory](jpa-reference-metadata/v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md), separate from the old parent TSVs. Counts: **41 tables, 345 columns, 253 index-column rows, 71 FK-column rows**. A/B hashes are identical for all four files.
- Canonical parent TSV bytes were checked: 0 actual TAB bytes, with literal backslash-plus-`t` sequences. This is a delimiter serialization defect, not a charset or newline issue. The prior producing script is not present in the repository, so the precise historical command cannot be attributed; the observed defect is that escaped text was written as the delimiter. Parent TSVs were not modified. New exporter uses actual U+0009 delimiters via Java `String.join`, UTF-8, and CRLF line endings on this Windows runner.
- Verification: backend `test-compile` passed (452 main + 119 test source files compiled); final focused comparator/writer tests passed **9/9**; rehearsal Failsafe test passed **1/1**. At rehearsal time the filtered Surefire set was 8 tests, so harness total was **9/9**, no failures/errors/skips; Maven/bootstrap exit codes 0 and cleanup complete. A composite-index-order regression was added after the harness and passed in the final 9-test DB-free suite. The full backend suite was not run.
- No Local/Shared Test/Production DB, `.env`, or project credentials were accessed. The new snapshot is disposable reference evidence only and does not resolve DBA decisions on schema semantics or authorize cutover.


## Implementation follow-up — 2026-12-07

This section supersedes conflicting source/configuration conclusions in the read-only audit below after implementation. Current ordinary/default, test, and production configurations use Hibernate `validate`. The default application datasource now requires explicit `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`; no localhost/project fallback remains. `JpaSchemaModeGuard` also requires an explicit URL and rejects implicit database creation in both Spring datasource URL forms. The integration datasource guard now pins test MySQL to the launcher's exact 8.0.36 line. The disposable rehearsal now archives generated metadata under the run-specific `backend/target/disposable-test-runs/<runId>/reference-metadata` path rather than overwriting the checked-in/reference TSVs.

Source review found the two target relationships remain nullable and use the generated safe `NO ACTION` FK behavior. `PlaceServiceImpl.deletePlace` soft-hides Place; `AdministrativeAreaServiceImpl.delete` marks an area inactive and refuses while it has child areas or linked Places. Administrative-area unlink is an explicit update-to-null operation. No current service hard-deletes either parent, so no mapping/FK action change is justified. The opt-in legacy-destination backfill remains data-only, default-disabled, transaction-wrapped and idempotent (`canonical_place_id IS NULL`); it preserves unmatched rows and never drops legacy tables/columns. Its concurrency was subsequently verified on disposable MySQL: a server-scoped named lock is held on the exact session through the transaction, and two-JVM serialization, abrupt-process lock release, rollback and retry passed. See the dated concurrency addendum below. This evidence does not replace protected-environment data baselines or approvals.

The prior focused DB-free regression passed 36 tests, and two full disposable acceptance runs passed 861 tests each (run IDs `02c735f5c28d` and `0f09ac9d5ba8`). The later backfill-concurrency run `075e92c240aa` passed 395 Surefire plus 5 targeted Failsafe tests (400 total; 0 failures/errors/skips), including real independent-JVM process coordination and failure recovery. No protected database or `.env` was accessed. The main readiness conclusion remains unchanged: source-level architecture is ready with conditions; protected cutover is not ready until owner/DBA environment baselines and recovery evidence exist.

**Audit date:** 2026-12-07  
**Scope:** Read-only source, configuration, documentation, and archived disposable-test evidence review.  
**Verdicts:** **Architecture: READY WITH CONDITIONS** · **Local/shared Test/Production cutover: NOT READY**

> [!IMPORTANT]
> The original readiness audit was read-only and contacted no Local, shared Test, or Production database. The later concurrency follow-up performed DDL/DML only in a newly created, identity-verified disposable schema and removed only its launcher-owned container. No `.env` or project credentials were read. The schema snapshot cited below is generated-reference evidence, not an environment baseline.

## 1. Executive summary

The application source has a JPA-only schema-ownership shape: default/test/production Hibernate modes are `validate`; destructive `create` is confined to the identity-checked disposable rehearsal/provisioning path; no active SQL migration framework or runtime schema DDL is found in backend source/resources. Default datasource coordinates/credentials are required explicitly, with no local fallback. Data seeding, data backfills, and metadata checks remain distinct from schema ownership.

That source-level conclusion is not a cutover authorization. Physical semantics are not reconciled against any protected environment. The previously conflicting FK DDL is no longer active; current service paths support nullable links, soft-delete/soft-inactivation, and retaining generated `NO ACTION`, while protected physical FK state remains unknown. Decisions about MySQL/provider versions, enum representation, collation, defaults, timestamps, indexes, cascades, and legacy objects remain open. Backup/restore and one-time reconciliation evidence is also absent. `ddl-auto=validate` and successful disposable tests do not prove parity of all these semantics.

**Status tally (unique findings):** 5 PASS, 5 WARNING, 3 BLOCKER, 7 DECISION REQUIRED, 3 NOT VERIFIED. Totals are by finding ID; one finding is assigned one primary classification only.

## 2. Target architecture and conformance

| ID | Status | Finding / evidence | Impact and next step |
|---|---|---|---|
| P-01 | PASS | Current source/config is consistent with Entity/Hibernate schema ownership: `application.properties` and `application-prod.properties` use validation; no Flyway/Liquibase dependency or active SQL migration resources were found in backend resources. | Preserve this invariant with contract tests and code review. |
| P-02 | PASS | Existing disposable run evidence records two independently provisioned fresh schemas, loopback-only endpoints, tmpfs/no mounts, cleanup completion, and successful Maven exit codes. | Evidence applies only to those generated disposable schemas and tested paths. |
| P-03 | PASS | `JpaSchemaModeGuard` requires `validate` and an explicit datasource URL, rejects known schema-action overrides and implicit database creation; test identity guard pins the disposable identity/version before use. | These are fail-closed safeguards, not a universal protected-target allowlist for ordinary application startup. |
| P-04 | PASS | Main-source DDL scan found no active schema DDL runner/resource. Test-only destructive DDL is confined to an explicitly verified disposable rehearsal schema or temporary test tables. | Keep test DDL isolated and review new direct JDBC paths. |
| P-05 | PASS | 49 Spring Boot integration test classes are explicitly grouped under `mysql-integration`; Surefire excludes and Failsafe includes that group. | Continue using the dedicated disposable launcher for integration execution. |

## 3. Entity and schema ownership

The project’s mapping audit and implementation report inventory **41 table-owning entities/tables** and describe explicit mapping/relationship/index contracts. The reference metadata README records a generated disposable baseline with 41 tables, 345 columns, 253 index-column rows, and 71 FK-column rows. Those are generated-schema figures, not a current protected database state.

Entity annotations express ORM-level mappings, but do not alone establish every intended physical detail. A source scan is not a replacement for the approved entity inventory or generated metadata: helper classes and nested/annotation matches can inflate naïve file counts. Reconcile the source inventory and the reference snapshot after mapping changes before declaring the physical schema complete.

Outstanding semantics include FK delete/update actions; DB-level defaults and `ON UPDATE CURRENT_TIMESTAMP`; temporal precision/timezone; native enum type evolution; index ordering, direction and uniqueness; collation/charset; and the distinction between ORM cascade behavior and database FK actions. Java initializers/builders/`@PrePersist` are not database defaults.

## 4. Hibernate configuration

- `application.properties` and `application-prod.properties` select `ddl-auto=validate`; test properties also validate.
- Hibernate `create` is supplied only in the disposable schema provisioning/rehearsal path, where generated database identity and emptiness are checked.
- No `ddl-auto=update` configuration was found; it must remain prohibited as a long-term migration mechanism.
- `JpaSchemaModeGuard` checks the effective schema action and known override properties, rejects `spring.jpa.generate-ddl=true`, and rejects a datasource URL containing `createDatabaseIfNotExist=true`.
- **WARNING:** ordinary startup now requires explicit datasource URL and credentials and has no localhost/project fallback, but an explicit `DB_URL` is not a target allowlist. The optional `.env` import remains for operator configuration; this audit did not read `.env` or credentials. The guard does not cover every conceivable JVM-level override, alternate datasource, or manually constructed datasource.

## 5. DDL, runners, SQL resources, and runtime work

The reviewed backend source/resources contain no active `schema.sql`, `data.sql`, Flyway/Liquibase migration directory, or schema-owning Java runner. Archived SQL under `docs/audit/jpa-legacy-sql-archive/` is documentation/history and is not auto-executed. Current runner names may retain “Migration” while their present responsibilities are data compatibility/backfill or metadata verification; names alone are not evidence of DDL.

`DestinationConsolidationMigrationRunner` is a data-only compatibility backfill in the current implementation; it reads legacy `destinations` / `activities.destination_id` and writes canonical place links. Contraction/drop behavior is disabled. Metadata verification and optional seeding/catalog initialization are not schema ownership, but their DML effects and eligibility must be independently gated and approved for each environment.

Test-only DDL noted in source review: `JpaDisposableSchemaRehearsalTest` deliberately alters an isolated `_rehearsal` disposable schema; `PasswordResetAndChangePasswordTest` uses temporary-table fixtures. No application runtime schema DDL was found.

## 6. Test isolation and destructive-test controls

- `TestDatabaseContextCustomizerFactory` wraps Spring-managed data sources and checks generated run/schema identity, URL, database, user, host, and MySQL version; mismatches are closed and unwrap is blocked.
- `TestDatabaseCleaner` validates the target identity before explicit FK-safe deletion; it does not disable FK checks. The cleaner is called by **18** test classes, not all integration tests.
- All **49** `@SpringBootTest` classes carry the `mysql-integration` tag. The audited test configuration routes them to Failsafe; 394 unit/Surefire tests and 466 integration/Failsafe tests formed each full historical run.
- **WARNING:** cleaner invocation is selective, not automatic. Fresh per-run schemas prevent cross-run reuse, but tests without cleanup may depend on test order or their own fixture discipline.
- **WARNING:** datasource interception applies to Spring-managed paths, not arbitrary future raw JDBC or manually constructed datasource paths. Current direct `DriverManager` paths are limited to the disposable provisioner and opt-in rehearsal, both of which apply explicit identity/emptiness checks.
- No `@Sql` annotations were found in the reviewed test sources.

## 7. Full-suite evidence

The following is **historical, recorded evidence** from the implementation/isolation documentation and archived run summaries; the suite was not rerun for this read-only audit because no source/config changes were made.

| Run | Disposable schema | Surefire | Failsafe | Total | Failures/errors/skips | Maven / cleanup |
|---|---|---:|---:|---:|---|---|
| 1 | `tp_it_12ac64b0e26f_main` | 394 | 466 | 860 | 0 / 0 / 0 | Exit 0; cleanup complete |
| 2 | `tp_it_c5c5e50267b7_main` | 394 | 466 | 860 | 0 / 0 / 0 | Exit 0; cleanup complete |
| Focused | `147690833ce8` | 394 | 26 selected integration tests | 420 | 0 / 0 / 0 | Exit 0; cleanup verified |

Recorded toolchain: Maven Wrapper 3.9.16, Java 22.0.2, Docker 29.10.1, MySQL 8.0.36. XML totals were independently reconciled with run-summary JSON. These runs show repeatability of the tested disposable harness; they do not validate Local/Test/Production schemas, data compatibility, or every possible external datasource path.

## 8. Schema blockers and unresolved physical semantics

1. **FK actions — current mapping safely retains `NO ACTION`; environment reconciliation remains DECISION REQUIRED:** both Entity associations are nullable; current Place deletion is soft-hide, AdministrativeArea deletion is soft-inactivation blocked while child areas/Places remain, and unlink is an explicit nullable update. No current service hard-deletes these parents, so no FK action was changed and historical runner `SET NULL` intent is not current schema ownership. Existing protected physical actions remain unverified and must be reconciled by owner/DBA before cutover; any future hard-delete workflow requires an explicit policy.
2. **Enum and version policy — DECISION REQUIRED:** source has 30 string-enum fields; disposable MySQL output uses native enums for 27 non-AuditLog fields while three AuditLog fields are pinned to VARCHAR. Agree supported MySQL/Hibernate/Connector/J matrix and enum evolution policy. Full tests used MySQL 8.0.36; reference snapshot was generated with MySQL 8.0.37, Hibernate 7.4.5.Final, Connector/J 9.7.0.
3. **Collation/default/time semantics — DECISION REQUIRED:** disposable output uses `utf8mb4_0900_ai_ci`; historical audit/settings runner SQL used `utf8mb4_unicode_ci`. Resolve per-column collation, defaults, timestamp precision/timezone, and update-on-write behavior.
4. **Indexes, constraints, cascade behavior — DECISION REQUIRED:** confirm index uniqueness/order/direction, normalized-name constraints, composite key order, and intended DB FK actions. ORM cascades/orphan removal and Hibernate `@OnDelete` are not interchangeable with physical constraints.
5. **Legacy objects/data — BLOCKER / NOT VERIFIED:** `destinations` and `activities.destination_id` remain read by compatibility backfill but are unmapped in current Entity inventory. The archived `admin_role_guard` drop script does not prove the object was dropped or exists. Archived category-icon SQL does not prove its application state in any environment.
6. **Metadata comparator — WARNING:** `SchemaMetadataComparator` compares exported TSV tables/columns/indexes/FKs only. It does not collect database metadata, execute DDL, or compare views/triggers/routines/permissions, omitted fields, or data invariants. It cannot certify full schema parity.

## 9. Legacy object disposition

| Object / path | Current evidence | Required disposition |
|---|---|---|
| `destinations` and `activities.destination_id` | Compatibility runner reads legacy values and backfills canonical place links; contraction is disabled. | Read-only per-environment object/data inventory; verify backfill completeness and rollback; separate authorized retirement plan. |
| `admin_role_guard` | Not mapped/referenced by current cleanup code; only archived manual drop script found. | Establish existence and dependencies with authorized read-only metadata; do not infer execution from archived script. |
| Category icon legacy SQL | Historical archived script; current mapping/report references icon state. | Confirm physical column and data state per environment before any retirement/reconciliation. |
| Historical migration SQL | Archived under audit docs; not active runtime resources. | Preserve as historical evidence; do not reactivate as schema authority. |

## 10. Reference metadata and comparator limits

The reference snapshot is a synthetic Hibernate-generated disposable schema, not Local/Test/Production metadata. It was generated with MySQL 8.0.37, Hibernate 7.4.5.Final, Connector/J 9.7.0. It must be regenerated on a verified disposable schema after mapping changes; prior implementation notes explicitly call existing TSV metadata stale after added Entity indexes.

The comparator is read-only file-to-file TSV comparison for selected tables, columns, indexes, and FKs. It cannot certify omitted metadata categories or the presence/absence of legacy objects outside its export. Any comparison result must state snapshot provenance, tool/version, schema identity, and field coverage.

## 11. Local / Test / Production cutover checklist

Do not cut over any target until its own checklist is complete:

1. Obtain owner-approved target identity and authorized read-only metadata collection; never use application startup as an exploratory schema operation.
2. Export tables/columns/types/lengths/precision, PK/FK plus delete/update rules, indexes and order/direction/uniqueness, defaults, collation/charset, views/triggers/routines, and legacy objects. Do not export sensitive row data.
3. Compare against a freshly generated, version-pinned disposable reference and document all differences and exclusions.
4. Reconcile data invariants and compatibility-backfill eligibility, including legacy destination links and seeded/catalog data; produce recovery/rollback steps.
5. Obtain explicit owner/DBA decisions for FK semantics, enum/provider support, collation/default/time semantics, index/cascade semantics, and object retirement.
6. Prove backup restoration and agree on maintenance/change window and approvals. These records were not available in the reviewed evidence.
7. Apply only an authorized, reviewed, one-time reconciliation plan. This audit does not authorize or perform it.
8. Start with `validate` on the protected schema and verify runtime behavior, application logs, and expected data; retain a tested recovery path.

**Local:** NOT READY — actual schema and legacy state not inspected.  
**Shared Test:** NOT READY — actual schema/state and ownership boundary not inspected.  
**Production:** NOT READY — no authorized metadata or recovery evidence reviewed.

## 12. Risk register

| ID | Classification | Risk | Consequence | Mitigation / owner |
|---|---|---|---|---|
| B-01 | BLOCKER | No authorized per-environment schema/data baselines were collected. | Cannot establish current physical parity or safe reconciliation. | DBA/platform owner supplies read-only metadata exports for Local/Test/Production. |
| B-02 | BLOCKER | Backup/restore proof and approved change/recovery process were not evidenced. | No demonstrated recovery if reconciliation or startup validation fails. | Environment owner/DBA documents and rehearses restore plus change approval. |
| B-03 | BLOCKER | Legacy backfill eligibility and data invariants have not been proven for protected targets. | Startup data work or later legacy retirement could cause missing/mislinked records. | Data owner validates read-only inventory, idempotency, and rollback before any write. |
| D-01 | DECISION REQUIRED | Two FK delete actions differ from historical intent. | Runtime deletion behavior may diverge from expected behavior. | Product/data owner and DBA approve actions. |
| D-02 | DECISION REQUIRED | Supported MySQL/provider version and native enum policy are not approved. | `validate` behavior or enum compatibility may differ across versions. | Platform owner pins and tests a supported matrix. |
| D-03 | DECISION REQUIRED | Collation and case/accent comparison policy is unresolved. | Uniqueness, lookup, and comparison behavior may change. | Data/product owner approves charset/collation semantics. |
| D-04 | DECISION REQUIRED | Defaults, timestamp precision/timezone, and `ON UPDATE` semantics lack full approval. | Inserts/updates can behave differently between ORM and direct SQL clients. | Entity/data owner approves field-by-field contract. |
| D-05 | DECISION REQUIRED | Index/unique/composite-key/cascade semantics are not fully signed off. | Query behavior, integrity, and delete outcomes can differ. | DBA and application owner review generated-vs-desired metadata. |
| D-06 | DECISION REQUIRED | Seed, catalog synchronization, and backfill policy by environment is not settled. | Runtime data writes may be inappropriate for protected targets. | Product/data owner documents per-environment enablement and idempotency. |
| D-07 | DECISION REQUIRED | Legacy object retirement policy is open. | Premature drop or indefinite compatibility debt. | Data owner approves retain/retire timeline after read-only discovery. |
| W-01 | WARNING | Datasource URL and credentials are now explicit, but ordinary application startup does not enforce an environment-specific host/schema allowlist; optional `.env` import remains. | A deliberately or accidentally misconfigured explicit URL can still target the wrong schema, and runners include data operations. | Keep deployment target selection controlled outside the app; consider allowlists where operationally compatible; retain `validate`. |
| W-02 | WARNING | Schema-mode guard checks known overrides, not every alternate/JVM/manual datasource path. | Future configuration paths could evade current guard coverage. | Add tests for datasource variants and effective Hibernate settings; avoid arbitrary raw JDBC. |
| W-03 | WARNING | Cleaner is used by 18 classes; not all 49 integration tests. | Potential test-order dependence within a fresh run. | Audit fixture reset needs and add cleanup only where required; retain fresh schema isolation. |
| W-04 | WARNING | Datasource guard is Spring-managed-path protection, not a universal JDBC firewall. | New raw JDBC path could bypass the central identity checks. | Require disposable identity helper for every direct JDBC integration-test path. |
| W-05 | WARNING | Snapshot is MySQL 8.0.37/Hibernate 7.4.5/Connector-J 9.7; full suite was MySQL 8.0.36. | Results may not be directly comparable across versions. | Pin and regenerate reference under approved supported matrix. |
| N-01 | NOT VERIFIED | Current Local schema/legacy-object/data state. | No Local cutover conclusion can be made. | Authorized read-only metadata baseline. |
| N-02 | NOT VERIFIED | Current shared Test schema/legacy-object/data state. | No shared Test cutover conclusion can be made. | Authorized read-only metadata baseline. |
| N-03 | NOT VERIFIED | Current Production schema/legacy-object/data and backup status. | No Production cutover conclusion can be made. | DBA-provided read-only baseline and recovery evidence. |

## 13. Decisions required

1. Approve FK delete/update actions, especially the two `SET NULL` vs generated `NO ACTION` differences.
2. Approve supported MySQL, Hibernate, and Connector/J versions; decide native MySQL enum versus VARCHAR policy and evolution approach.
3. Approve charset/collation and case/accent semantics.
4. Approve database defaults, `ON UPDATE`, timestamp precision, and timezone contracts.
5. Approve index ordering/direction/uniqueness, composite key order, and DB versus ORM cascade semantics.
6. Approve per-environment seed/catalog/backfill execution policy and data invariants.
7. Decide retain/retire conditions and timing for legacy objects after read-only discovery.
8. Approve backup/restore and reconciliation change controls before any schema/data write.

## 14. Prioritized action plan

**P0 — Establish evidence and authority**
- Assign DBA/data owners for Local, shared Test, and Production baselines.
- Obtain read-only metadata exports and legacy-object inventories for each environment.
- Obtain restore evidence and formal reconciliation/change approvals.

**P1 — Resolve schema contract**
- Generate a fresh disposable Hibernate reference with pinned versions.
- Reconcile each exported field and explicitly record non-exported categories.
- Resolve the eight owner decisions listed above; update Entity mappings only after approval.

**P2 — Rehearse and verify**
- Validate data/backfill eligibility and recovery plan on an approved disposable copy.
- Run `validate` and behavioral checks against authorized non-production target only after approval.
- Improve startup datasource identity policy and integration test fixture isolation where justified.

**P3 — Cutover by environment**
- Execute separately approved, environment-specific reconciliation/cutover; capture before/after metadata, logs, validation results, and recovery outcome.
- Do not use Hibernate `update`; do not reintroduce SQL/Java schema authority.

## 15. Final verdict

### Architecture: READY WITH CONDITIONS

The reviewed source and test evidence supports JPA/Hibernate as the sole active schema-definition mechanism, with validation for existing environments and guarded creation on disposable databases. Close the **architecture implementation** only after the physical semantics and supported version contract are owner-approved, the mapping/reference inventory is reconciled, and guard/test limitations are explicitly accepted or mitigated. This verdict is not a claim that any real environment matches the Entity model.

### Cutover: NOT READY

Local, shared Test, and Production remain **not ready**. No protected database was inspected, and no per-environment schema/data baseline, legacy-object state, backup/restore proof, or approved reconciliation plan is evidenced. Do not run a protected-environment cutover based solely on `ddl-auto=validate` or the successful disposable suite.

### Finding totals

- PASS: 5 (`P-01`–`P-05`)
- WARNING: 5 (`W-01`–`W-05`)
- BLOCKER: 3 (`B-01`–`B-03`)
- DECISION REQUIRED: 7 (`D-01`–`D-07`)
- NOT VERIFIED: 3 (`N-01`–`N-03`)

### Evidence references

- [Implementation report](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/jpa-only-migration-implementation-report.md)
- [Cutover plan](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/jpa-only-migration-cutover-plan.md)
- [Entity audit](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/jpa-entity-audit-report.md)
- [Test isolation report](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/backend-test-database-isolation.md)
- [Reference metadata README](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/jpa-reference-metadata/README.md)
- [Disposable test launcher](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/scripts/run-disposable-tests.ps1)
- [Backend POM](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/pom.xml)


## Destination backfill concurrency addendum — 2026-12-07

The finalizer now uses MySQL's server-scoped `GET_LOCK` named `destination_consolidation_lock` with a 30-second acquisition timeout. It acquires and releases the lock on the same JDBC session that executes the transaction; lock-acquisition failure stops the backfill rather than silently continuing. The transaction contains the metadata checks and one conditional `UPDATE ... JOIN`; an exception before commit rolls it back. Explicit release failure aborts the session so a potentially lock-owning pooled connection is not reused. MySQL releases the lock when the owning connection is terminated.

Disposable run `075e92c240aa` (MySQL 8.0.36) passed 395 Surefire and 5 Failsafe integration tests (400 total, 0 failures/errors/skips); 60 Surefire and 2 Failsafe XML files reconcile with `run-summary.json`. Bootstrap/Maven exit codes were 0, cleanup was complete, and the harness removed only its owned container. The Failsafe cases include `DestinationConsolidationCrossProcessMySqlTest` (2 tests) and existing `AdminNamedLockMySqlTest` (3 tests). The new tests used two independent child JVMs: MySQL `PROCESSLIST` showed B's actual `GET_LOCK` statement waiting while A held the lock; B then acquired after release. A separate forced-JVM-termination case confirmed automatic release; an injected post-UPDATE exception rolled back all candidate rows, after which a retry linked the two eligible rows. A third legacy row with NULL place remained unlinked, and an additional rerun preserved the already-correct links.

The disposable launcher now provisions a separate generated `<runId>_backfill` schema, verifies its database/user/container/version identity and empty state, and retains loopback-only/tmpfs/no-mount boundaries. No project/protected database, `.env`, project credential, canonical metadata TSV, or pre-existing Docker resource was accessed or modified.

> [!NOTE]
> This named lock serializes only participating instances of this runner on one MySQL server. It is server-scoped (so separate schemas on the same server may harmlessly serialize) and does not coordinate arbitrary manual SQL or future writers that do not take this lock. The conditional NULL predicate protects already-populated canonical links; network partitions, multi-primary topologies, and protected-environment execution were not tested. Existing Local/Test/Production baselines, DBA approval, and backup/restore/reconciliation evidence remain required before any protected cutover.
