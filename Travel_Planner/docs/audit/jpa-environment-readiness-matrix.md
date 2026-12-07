# JPA-Only Environment Readiness Matrix

**Assessment date:** 2026-12-07  
**Decision:** JPA-only architecture/code preparation is documented, but no protected-environment cutover is authorized or ready. This work did not connect to Local, Shared Test, or Production databases.

| Gate | Local | Shared Test | Production |
|---|---|---|---|
| Environment-specific authorized target identity | NOT VERIFIED | NOT PROVIDED | NOT PROVIDED |
| Read-only actual metadata baseline | NOT CAPTURED | NOT CAPTURED | NOT CAPTURED |
| Entity/reference reconciliation and approved semantic decisions | BLOCKED | BLOCKED | BLOCKED |
| Owner/DBA approval | PENDING | PENDING | PENDING |
| Backup artifact integrity evidence | NOT PROVIDED | NOT PROVIDED | NOT PROVIDED |
| Restore rehearsal on isolated disposable target | NOT PERFORMED / NOT VERIFIED | NOT PERFORMED / NOT VERIFIED | NOT PERFORMED / NOT VERIFIED |
| Hibernate `validate` against exact environment | NOT RUN | NOT RUN | NOT RUN |
| Deployment, rollback/recovery, and smoke-test sign-off | PENDING | PENDING | PENDING |
| Overall cutover readiness | **NOT READY** | **NOT READY** | **NOT READY** |

## Evidence boundary

Current code-level checks and disposable-database rehearsals are not environment-specific readiness evidence. Earlier sessions reported two full disposable Maven runs at 861/861 and a destination concurrency verification at 400 tests; those are historical evidence from prior work, not runs performed during the current documentation/exporter task. The current focused metadata tests are recorded separately in the development log. None imply the readiness of any real environment.

The checked-in parent reference TSVs are malformed as comparator input because they contain literal `\\t` instead of tab delimiters. They have not been edited. A separate [format-v2 disposable snapshot](jpa-reference-metadata/v2-mysql-8.0.36-hibernate-7.4.5-connectorj-9.7.0-java22-2026-12-07/README.md) is now valid for review/comparison but is still not a Local/Test/Production baseline. Any refresh of the parent files requires a separately reviewed and approved process; do not copy disposable evidence into an environment baseline.

## Conditions to change a status

Change an environment from NOT READY only after its authorized owner supplies: target identity; metadata-only baseline and reconciliation; resolution of enum/collation/timestamp/FK/index/default/legacy-object decisions; signed approvals; verified backup and disposable restore evidence; exact-release Hibernate `validate`; and approved deployment/recovery/smoke-test evidence. See [cutover runbook](jpa-only-cutover-runbook.md), [reconciliation procedure](jpa-schema-reconciliation-procedure.md), and [backup/restore checklist](jpa-backup-restore-checklist.md).
