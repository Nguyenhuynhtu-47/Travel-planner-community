# Duplicate Foreign Keys on `activities.canonical_place_id` — Audit

**Date:** 2026-12-06  
**Scope:** Read-only source, Git history, configuration, and live MySQL audit. No schema/data/source changes were made.

## Executive summary

The duplicate constraints are explained by two independent schema owners acting on the same association:

1. `Activity.place` maps `canonical_place_id` to `Place` with a JPA `@ManyToOne` and `@JoinColumn`, but does not name or configure its FK. The default `spring.jpa.hibernate.ddl-auto=update` is enabled in the default and test properties. If Hibernate encounters the missing column/relationship during schema update, it can create an FK with a generated name and default delete behavior (`NO ACTION` in the observed MySQL schema).
2. `DestinationConsolidationMigrationRunner`, an `ApplicationRunner`, separately creates the explicitly named `fk_activities_canonical_place` with `ON DELETE SET NULL`. Its existence check compares only FK names, so it does not treat a differently named FK over the same columns/referenced key as already satisfying the requirement.

The source/configuration mechanism is verified. The current live database has both constraints and their distinct delete rules, matching that mechanism. There are no historical startup logs proving which exact startup created each live constraint, so the event sequence is a strong, evidence-backed inference rather than a directly observed historical fact.

**Recommendation:** converge on one schema owner. Prefer controlled versioned SQL migrations (or a deliberately ordered pre-JPA migration runner) to own the exact FK, with Hibernate set to `validate` in every environment. Reconcile the existing duplicate constraint by inspecting its full definition before any production DDL; do not simply drop a constraint based on its name. Migrations must execute before ORM validation on a fresh schema, and must detect semantic duplicates by table/column/reference/delete rule rather than name alone.

## Evidence labels

- **[Source verified]** Directly established by current repository code/configuration or Git history.
- **[Live MySQL verified]** Directly read from the local `travel_planner` database using the configured read-only `travel_audit` account.
- **[Inference]** Best explanation of the observed state, not proven by historical runtime logs.
- **[Unresolved]** Requires deployment/startup records or separate operational confirmation.

## 1. Live schema and connection

**[Live MySQL verified]** The read-only connection reported:

- `DATABASE()`: `travel_planner`
- `CURRENT_USER()`: `travel_audit@localhost`
- `@@hostname`: `LAPTOP-06I6CCNO`
- MySQL endpoint: `localhost:3306`
- Grants observed: `SELECT`, `SHOW VIEW` on `travel_planner.*`.

`SHOW CREATE TABLE activities` and `information_schema` metadata confirmed:

| Constraint | Child column | Referenced key | Delete rule |
|---|---|---|---|
| `FK9hr1wllp7504fng6emkgehkqm` | `activities.canonical_place_id` | `places.place_id` | `NO ACTION` |
| `fk_activities_canonical_place` | `activities.canonical_place_id` | `places.place_id` | `SET NULL` |

`activities.canonical_place_id` is nullable `BIGINT`. The observed schema has 114 activity records; all 114 reference an existing Place and zero have an invalid non-null reference. These counts describe the snapshot at audit time, not a permanent invariant.

No DDL or data-changing query was run. The account was not elevated and no root account was used.

## 2. Source paths that declare/create the relationship

### JPA entity mapping

**[Source verified]** `backend/src/main/java/Travel_Planner/Travel_Planner/model/Activity.java` maps `place` as:

```java
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "canonical_place_id", nullable = true)
private Place place;
```

There is no explicit `foreignKey = @ForeignKey(...)`, constraint name, or delete action in this mapping. The mapping therefore asks the ORM to manage a database association when ORM schema generation is active; the entity itself does not express `SET NULL`.

### Explicit consolidation runner

**[Source verified]** `DestinationConsolidationMigrationRunner` is annotated `@Component` and `@Order(4)`, implements Spring Boot `ApplicationRunner`, and invokes its migration from `run(ApplicationArguments)`. In `executeExpandPhase`, it ensures the column exists and then requests:

```sql
ALTER TABLE activities ADD CONSTRAINT fk_activities_canonical_place
FOREIGN KEY (canonical_place_id) REFERENCES places(place_id) ON DELETE SET NULL
```

The helper `foreignKeyExists` iterates `DatabaseMetaData.getImportedKeys(...)` and returns true only if `FK_NAME` equals the expected name. It does not compare child column, referenced table/column, or delete rule. Thus a valid, differently named FK does not satisfy this check.

### Other migrations/runners

**[Source verified]** The repository-wide source search found this runner as the explicit creator of the named `fk_activities_canonical_place` FK. `Activity.java` is the ORM association declaration. `ActivityLocationMigrationRunner` handles location/snapshot fields; it is not the creator of the named canonical-place FK. No separate versioned SQL migration for this FK was found in the searched backend source.

## 3. Configuration and lifecycle

**[Source verified]** Current configuration:

- `backend/src/main/resources/application.properties`: `spring.jpa.hibernate.ddl-auto=update`
- `backend/src/test/resources/application.properties`: `spring.jpa.hibernate.ddl-auto=update`
- `backend/src/main/resources/application-prod.properties`: `spring.jpa.hibernate.ddl-auto=validate`

Git history shows the `update` setting was present by commit `34c6a068` (2026-10-16), before `c171c18` introduced the destination-consolidation runner on 2026-11-11. The relevant feature commit also changed `Activity` to use `canonical_place_id` and added the runner; the two schema-management paths were therefore present together in the resulting implementation.

`ApplicationRunner` work occurs after the Spring application context, including the EntityManagerFactory, has been initialized. `AuditSchemaDependsOnPostProcessor` makes selected audit/admin/system-setting migration beans dependencies of the EntityManagerFactory; it does not add `DestinationConsolidationMigrationRunner` as a pre-JPA dependency. `@Order(4)` orders application runners relative to other runners; it does not make this runner precede Hibernate's EntityManagerFactory schema handling.

## 4. Why the two constraints coexist

**[Inference, high confidence]** A startup path consistent with both current source and live schema is:

1. The `activities` entity declares the nullable association. In a profile with `ddl-auto=update`, Hibernate initializes/updates the schema and creates the missing association FK under a generated name with the database/ORM default delete rule, observed as `NO ACTION`.
2. After context initialization, `DestinationConsolidationMigrationRunner` executes. It checks specifically for `fk_activities_canonical_place`, does not recognize the generated-name FK, and adds the named `SET NULL` FK.

This fully accounts for the two names and delete rules without requiring manual DDL. It is not possible from the live metadata alone to prove the exact startup or actor that first created the generated-name constraint. Manual/schema-tool intervention cannot be ruled out without deployment logs.

## 5. Answers to the audit questions

1. **What created `FK9hr1wllp7504fng6emkgehkqm`?** The likely creator is Hibernate schema update from the `Activity.place` mapping under `ddl-auto=update`, which leaves the constraint unnamed so MySQL assigns a generated name. **[Inference]** The precise past DDL actor cannot be established from the current DB metadata alone.
2. **What created `fk_activities_canonical_place`?** The source explicitly requests it in `DestinationConsolidationMigrationRunner.executeExpandPhase`. **[Source verified]** That the current row was created by that exact historical invocation is not logged/independently proven, but the name and definition match the runner.
3. **Why did both get created?** Hibernate and the runner both manage the same FK relationship; the runner's guard is name-only, so the generated-name equivalent is missed. **[Source verified mechanism; inferred historical sequence].**
4. **Why are delete rules different?** The JPA mapping does not specify an action and produced/observed the default `NO ACTION`; the runner explicitly specifies `ON DELETE SET NULL`. MySQL treats these as separate constraints, not as a single constraint whose action is merged.
5. **What is the exact startup ordering?** Hibernate EntityManagerFactory initialization precedes `ApplicationRunner.run`; the postprocessor does not make this destination runner a pre-JPA dependency. Runner `@Order(4)` only orders application runners. This supports Hibernate-first, runner-second in an `update` profile.
6. **Can production be affected differently?** Yes. Production is configured for `validate`, so Hibernate should not mutate schema. But the consolidation runner remains post-EntityManagerFactory. A fresh production database missing the canonical column/FK may fail validation before this runner can create it. Production rollout must provision the required schema before application startup, or lifecycle ownership must be redesigned.
7. **Do both constraints imply a hard Place delete will succeed?** No. The live metadata also reports Place FKs from `itinerary_places.place_id` and `place_provider_mappings.place_id` with `NO ACTION`. Even dropping the activity `NO ACTION` FK would not guarantee a hard delete. Application-level Place deletion is a soft-hide flow; do not test hard deletion against the live DB.
8. **Could removing one FK alter Activity data?** Dropping a constraint itself does not rewrite activity rows. If a Place is later hard-deleted while only the `SET NULL` FK remains, `canonical_place_id` may become null; the Activity's separate location snapshot fields remain as stored. Other referencing FKs may still block the Place delete. Actual impact depends on those other relationships and transaction behavior.
9. **What is the safe remediation direction?** One schema owner, an explicit migration that establishes the intended named FK and runs before ORM validation, with ORM schema mutation disabled. Repair must first inspect full live definitions and references, then remove/replace the unintended constraint through an approved, backed-up migration. Name-only reconciliation is insufficient.

## 6. Impact on application behavior and data

Activities keep location snapshot fields (`location_name`, `location_address`, coordinates, provider/place ID, and related image data) separately from the nullable JPA association. A `SET NULL` action would detach `canonical_place_id` if the referenced Place were actually deleted, but would not itself clear those independent columns. Conversely, the `NO ACTION` constraint blocks deletion through that association. The additional `itinerary_places` and provider-mapping references can independently prevent hard deletion.

Repository tests cover nullable canonical Place behavior, itinerary association preservation, and cloning canonical Place references. They do not establish that the live FK pair is intentionally required, nor do they replace a migration-level test for idempotent semantic FK reconciliation.

## 7. Remediation options

| Option | Assessment |
|---|---|
| **Hibernate-only**: keep JPA ownership and remove FK DDL from the custom runner | Could eliminate duplicate ownership, but does not guarantee the desired stable name or `SET NULL` behavior through the current mapping. Not recommended without explicit Hibernate mapping and tested schema generation. |
| **Runner-only**: custom runner owns the FK; Hibernate uses `validate` | Preferred architecture if the runner is converted to a true pre-JPA migration and covers every environment. Current runner is post-JPA, so simply switching all profiles to `validate` can make fresh/missing-schema startup fail. |
| **Hybrid**: Hibernate creates an unnamed/default FK and runner creates a named/action-specific FK | Current hazardous arrangement; the name-only guard permits duplicates. Do not retain. |
| **Versioned SQL migration + Hibernate `validate`** | Preferred long-term approach. A migration tool or controlled migration pipeline should create/repair the exact FK before app startup. It avoids application-startup schema mutation and makes rollout order explicit. |

The project currently documents a deliberate no-Flyway/Liquibase pattern in `AuditSchemaDependsOnPostProcessor`; selecting a versioned migration system requires an explicit architecture decision rather than assuming a library is already in use.

## 8. Required safeguards for a repair

1. Export/backup schema and validate the intended delete semantics with product/data owners.
2. Inspect `information_schema` for all constraints on `activities.canonical_place_id`, including names, referenced keys, and delete/update rules; verify all child values resolve.
3. Decide whether the intended rule is truly `SET NULL`. The current source runner says yes, but the JPA mapping does not document that rule.
4. Use one schema migration owner and run the schema step before application EntityManagerFactory validation.
5. Detect semantic FK equivalence (child table/column, referenced table/column, actions), not only the constraint name; fail loudly on conflicting definitions rather than silently adding another FK.
6. In a reviewed migration, remove the unwanted constraint and retain/create exactly one intended constraint. Do not perform ad hoc DDL on production.
7. Deploy with ORM schema mutation disabled and verify startup, metadata, Activity persistence, and Place soft-hide behavior.

## 9. Regression test cases

- Fresh schema: migration creates `canonical_place_id` and exactly one FK with the expected name and delete rule before ORM validation.
- Existing schema with Hibernate-generated equivalent FK under a different name: migration recognizes/reconciles it without adding a duplicate.
- Existing schema with the expected named FK: migration is idempotent.
- Existing schema with a same-name but wrong-reference or wrong-delete-rule FK: migration fails safely or repairs through a deliberate migration; it must not falsely pass by name alone.
- Nullable Place association: create and read an Activity with null `canonical_place_id`.
- Valid Place association: create/update Activity and verify reference integrity and snapshot fields.
- Deletion semantics in an isolated integration database: if the approved rule is `SET NULL`, deleting a Place with no other blocking references clears only the association and preserves snapshots; separately assert other Place FK dependencies block deletion as expected.
- Production-profile startup: required migration has completed before `ddl-auto=validate` initializes.
- Existing-data migration: zero orphaned/non-null invalid references before and after FK repair.
- Concurrent/multiple application startup: migration lock and idempotency prevent duplicate DDL attempts.

## 10. Verification performed and boundaries

- Read project `AGENTS.md`, architecture guidance, relevant entity, consolidation runner, schema-dependency postprocessor, configuration, and migration tests.
- Inspected Git history for the named FK and Hibernate `ddl-auto=update`.
- Queried live schema and referential metadata read-only with `travel_audit`.
- Preserved all pre-existing worktree changes.
- Did not start the application, execute tests, run migrations, alter schema/data/config/source, stage, commit, or push.

## 11. Remaining unknowns

- Historical server logs/audit records identifying exactly which startup created the generated-name FK are unavailable.
- Whether the production database has the same duplicate constraints must be verified separately; this report confirms only the local `travel_planner` instance.
- The approved business semantics for hard Place deletion must be decided explicitly; current application flow uses soft hide and other foreign keys make hard deletion nontrivial.
