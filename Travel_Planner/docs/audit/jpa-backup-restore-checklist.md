# JPA Cutover Backup and Restore Checklist

This checklist defines required evidence before any future environment cutover. It does not assert that a backup or restore has been performed. Do not run it against protected data without the database owner/DBA's explicit authorization and approved tooling.

## Before backup

- [ ] Environment, host/cluster, database/schema, engine/version, and data owner positively identified.
- [ ] Change ticket, maintenance window, operator, DBA, application owner, and approvers recorded.
- [ ] Backup method is supported by the DBA and meets recovery-point/recovery-time requirements.
- [ ] Backup destination is access-controlled, encrypted where required, and independent from the source failure domain.
- [ ] Capture start/end time, consistency method, tool/version, scope, and artifact identifier; do not put credentials in evidence.
- [ ] Read-only metadata baseline and approved schema contract retained separately from application data.

## Backup integrity and restore rehearsal

- [ ] Verify artifact completeness, non-zero expected size, checksum/signature, encryption/key availability, and retention policy.
- [ ] Restore only into a separately identified disposable instance with sufficient isolation; verify target identity before import.
- [ ] Confirm restore exit status and inspect logs for warnings/errors.
- [ ] Compare critical table row counts or approved aggregates to source-side values without exporting sensitive rows. Define the tables/aggregates with the owner.
- [ ] Check referential integrity/orphan conditions using approved read-only checks.
- [ ] Run Hibernate `validate` with the exact release artifact/configuration against the restored copy; do not use `create` or `update` for restore verification.
- [ ] Run approved application smoke checks and confirm expected behavior.
- [ ] Record restore duration, data-loss window, discrepancies, operator, reviewer, and evidence locations.
- [ ] Obtain DBA/application-owner acceptance of restore evidence.

## Recovery plan approval

- [ ] Decide in advance whether recovery is restore, rollback to previous artifact, or forward-fix; state decision owner.
- [ ] Document trigger conditions, stop-traffic/feature controls, communication/escalation, sequencing, and verification steps.
- [ ] Confirm restore credentials and encryption keys are available through approved secret handling (never paste them in this document).
- [ ] Ensure a restore does not overwrite the source until the authorized recovery decision is made.
- [ ] Require post-recovery metadata validation, integrity checks, smoke tests, and monitoring.

## Evidence record

| Field | Value |
|---|---|
| Environment / target identity | Pending per environment |
| Change / approval reference | Pending |
| Backup artifact ID and checksum | Pending |
| Backup operator / timestamp | Pending |
| Restore target (disposable) | Pending |
| Restore result / duration | Not performed in this work |
| Integrity and validation results | Pending |
| DBA / application-owner approval | Pending |

Any unchecked critical item means the environment remains **NOT READY**. Related: [cutover runbook](jpa-only-cutover-runbook.md), [environment readiness matrix](jpa-environment-readiness-matrix.md).
