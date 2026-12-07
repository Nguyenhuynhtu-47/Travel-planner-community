# JPA-Only Cutover Runbook

## Purpose and non-negotiable controls

This runbook governs a future cutover. It is not authorization to connect to or change any shared or production database. JPA Entities remain the only schema definition; Hibernate `create` is allowed only against a positively identified, empty disposable database. Existing or protected databases must use `validate`. Hibernate `update`, SQL migration frameworks, Java DDL runners, and automatic schema repair are prohibited.

Stop immediately if the target identity cannot be independently confirmed, the environment owner/DBA has not approved the operation, a required backup/restore proof is missing, or metadata reconciliation has unexplained differences. Never infer environment parity from another environment.

The format-v2 [disposable metadata snapshot](jpa-reference-metadata/v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md) is valid for review and comparator use, but it is not an approved Local, Shared Test, or Production baseline. The older canonical TSVs in the parent directory remain untouched and malformed.

## Common preflight (all environments)

1. Obtain written authorization, named operators/approvers, a maintenance window, and an environment-specific target identifier. Use approved secret injection; do not put credentials in logs or command history.
2. Verify database host, port, database/schema, account, server/version, and the application datasource resolve to the same approved target. Do not rely on a profile name alone.
3. Record a read-only metadata baseline using `jpa-schema-reconciliation-procedure.md`. Store an access-controlled, redacted report; do not export application rows or secrets.
4. Resolve all `BLOCKS CUTOVER`, `REQUIRES DBA REVIEW`, and `DATA RECONCILIATION REQUIRED` findings. Obtain explicit owner/DBA decisions for enum representation, charset/collation, timestamps/defaults, FK actions, uniqueness/indexes, and legacy objects.
5. Produce and verify an independently stored backup; rehearse restore on a separate disposable instance using `jpa-backup-restore-checklist.md`.
6. Confirm the exact release artifact, entity/schema contract, Hibernate mode, rollback/forward-fix plan, monitoring, smoke tests, and abort conditions. For an existing schema, use `validate` before application traffic is admitted.

## Local developer database

- Local is not presumed disposable. Confirm the owner and exact local instance/database before any reset.
- For a new local schema, use the documented disposable/local provisioning path and `create` only after confirming the schema is empty and its identity is generated/isolated. Never point the rehearsal at a developer's existing database.
- For an existing local database, capture metadata first and use `validate`; do not use `create` or `update` to repair it. Reconcile differences and preserve/backup local data before any owner-approved rebuild.
- Run local smoke checks and record the server/version and target identity. Status remains **NOT VERIFIED** until the individual local target is explicitly identified and checked.

## Shared Test database

- The test owner/DBA must approve the maintenance window, target, backup, restore proof, and any data lifecycle impact.
- Capture the authorized Shared Test baseline and compare it against the reviewed Entity-generated reference for the exact release. Do not use this repository's historical disposable snapshots as the environment baseline.
- Ensure test data is reproducible or has an approved preservation plan. Apply no ad hoc DDL. Existing schema uses `validate`; a necessary correction requires a separately authorized, reviewed operational procedure outside this JPA-only ownership mechanism.
- Run integration/smoke tests against the approved isolated target, verify expected data and FK integrity, observe logs/metrics, and retain evidence. Status is **NOT READY** until all gates are signed off.

## Production database

- Require formal change approval, DBA and service-owner sign-off, an on-call operator, maintenance/traffic plan, tested backup restore, and a rollback or forward-fix decision before scheduling.
- Capture production metadata read-only in a least-privilege session; compare to the exact approved contract. Do not copy production data into reports or disposable environments.
- Deploy with Hibernate `validate` and fail closed on mismatch. Do not run `create`, `update`, migrations, DDL runners, or automatic repair against production.
- Admit traffic only after validation and approved smoke tests. Monitor application/database health and error rates. If validation or smoke checks fail, stop rollout and execute the approved recovery plan; do not improvise schema changes.
- Production is **NOT READY** absent environment-specific metadata, backup/restore evidence, reconciliation decisions, and approvals.

## Recovery and evidence

Stop before any change if recovery has not been demonstrated. In an incident, pause rollout/traffic as approved, preserve logs and the pre-change snapshot, notify the owner/DBA, and use only the pre-approved restore or forward-fix procedure. Record timestamps, artifact/release identity, environment, operator, approvers, commands, validation output, smoke-test results, and deviations. Never describe an unperformed cutover, backup, or restore as completed.

Related: [schema contract](jpa-schema-contract.md), [reconciliation procedure](jpa-schema-reconciliation-procedure.md), [backup/restore checklist](jpa-backup-restore-checklist.md), [readiness matrix](jpa-environment-readiness-matrix.md), [cutover plan](jpa-only-migration-cutover-plan.md).
