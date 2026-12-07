# Backend Test Database Isolation — Verification Report

## Current implementation follow-up — 2026-12-07

The ordinary application datasource no longer falls back to localhost/project defaults: `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` are mandatory. Test properties still require the separate generated `DB_TEST_*` values and do not import `.env`. `JpaSchemaModeGuard` requires explicit datasource URL plus `ddl-auto=validate` and rejects `createDatabaseIfNotExist=true` in both Spring datasource URL forms. `TestDatabaseIdentityGuard` now accepts only the launcher-pinned MySQL 8.0.36 line and verifies schema/user/host/JDBC URL for every Spring-managed test connection. The disposable rehearsal saves its information-schema exports in the per-run output directory, leaving the canonical versioned reference metadata untouched.

The disposable launcher creates newly named, label-owned MySQL containers with loopback-only ports and tmpfs data, checks identity and zero-table preconditions, and cleanup removes only the matching container created by that run. The two latest acceptance runs have completed; their evidence is recorded in the current verification addendum below. No pre-existing Docker resource or protected database was in scope.

**Date:** 2026-12-07  
**Status:** Disposable harness executed; full backend suite passed twice on independent fresh MySQL containers.

## Test isolation and launcher

`backend/scripts/run-disposable-tests.ps1` provisions a new labeled `mysql:8.0.36` container for every run, allocates a dynamic loopback-only published port, stores MySQL data on in-container `/var/lib/mysql` tmpfs (1 GiB), creates generated schema/user names, confirms live `DATABASE()` and `@@hostname` identity, and checks schema emptiness before JPA schema provisioning. It uses the repository Maven Wrapper, runs `test-compile`, provisions the JPA-owned main schema, executes `mvn verify`, archives per-run Surefire/Failsafe reports and JSON metadata, then removes only the run-owned container after matching Docker labels. No volume is mounted.

The launcher also deletes only generated `target/classes` and `target/test-classes` before compilation so modified sources are rebuilt. It supports a validated optional Failsafe filter for focused regression runs; the two acceptance runs below used the full suite with no integration filter.

## Full-suite verification

Environment: Maven Wrapper **3.9.16**, Java **22.0.2**, Docker client/server **29.10.1**, image **MySQL 8.0.36**. The launcher compiled 452 main source files and 115 test source files before container creation.

Both full `mvn verify` runs used independent fresh disposable containers and initially empty main schemas. XML totals were independently summed from each run's archived Surefire and Failsafe reports and agree with the run JSON summaries.

| Run | Generated schema | Surefire | Failsafe | Total | Failures / errors / skipped | Maven | Cleanup |
|---|---|---:|---:|---:|---:|---|---|
| `12ac64b0e26f` | `tp_it_12ac64b0e26f_main` | 394 | 466 | 860 | 0 / 0 / 0 | `BUILD SUCCESS` | Verified; owned container removed |
| `c5c5e50267b7` | `tp_it_c5c5e50267b7_main` | 394 | 466 | 860 | 0 / 0 / 0 | `BUILD SUCCESS` | Verified; owned container removed |

Both run summaries record a fresh, empty schema, loopback-only port binding, no mounts, successful bootstrap/Maven exit codes, and `cleanupComplete: true`. Archived XML contains 60 Surefire and 49 Failsafe report files per run; all test totals reconcile to 860.

A focused disposable run on the final source `147690833ce8` passed all 26 `ItineraryControllerTest` Failsafe tests and all 394 Surefire tests (420 total; 0 failures/errors/skips). It also completed cleanup successfully.

## Failures fixed before full verification

- `AdminSeedIdempotencyTest` expected the wrong development seed password. The production contract is `DataSeeder.DEFAULT_DEV_PASSWORD = "123456"`; the test now checks that contract rather than changing production behavior.
- `ItineraryControllerTest` used a category fixture helper that failed to recognize accented Vietnamese names and silently assigned those itineraries to `Khác`. The helper now maps the accented category labels correctly, and the test retains its explicit first-result assertion for the preferred `Nghỉ dưỡng` itinerary while also asserting the user's own itinerary is excluded.
- The focused disposable regression run passed after these corrections; the full suite subsequently passed twice without skipped tests.

## Safety boundary and remaining limitations

No Local, shared Test, or Production database was accessed. No `.env` file or project database credentials were read or used. No pre-existing Docker container, network, or volume was removed or changed; cleanup targeted only containers created by this launcher and matched by their generated ownership labels. DDL/DML was confined to the fresh disposable MySQL schemas.

The suite results demonstrate this harness's end-to-end execution for the current test suite; they do not establish a universal runtime interceptor for arbitrary future test-created connections. Any new datasource override or direct JDBC integration test must continue to honor the generated disposable identity contract. See `TestDatabaseIdentityGuard` and `TestDatabaseCleaner` for the existing guarded test paths.


## Latest full-suite rerun — 2026-12-07

The acceptance launcher was run for two independent full-suite passes. For both run IDs, the JSON summary reports MySQL `8.0.36`, initially empty main schema, loopback-only port, zero mounts, tmpfs database storage, bootstrap exit code 0, Maven exit code 0, and `cleanupComplete: true`:

| Run | Generated schema | XML report files | Tests | Failures / errors / skipped | Result |
|---|---|---:|---:|---:|---|
| `02c735f5c28d` | `tp_it_02c735f5c28d_main` | 109 | 861 | 0 / 0 / 0 | `BUILD SUCCESS`; owned container removed |
| `0f09ac9d5ba8` | `tp_it_0f09ac9d5ba8_main` | 109 | 861 | 0 / 0 / 0 | `BUILD SUCCESS`; owned container removed |

For each run, archived Surefire/Failsafe XML reports were independently totaled and reconciled with `run-summary.json` (861 tests, no failures/errors/skips). Each run produced a per-run `reference-metadata/` export; canonical reference TSVs were not overwritten by these reruns. This supplements, and as the latest evidence supersedes the total counts in, earlier full-suite run records above. No protected database, `.env`, project credentials, or pre-existing Docker resource was accessed or modified.


## Destination backfill concurrency harness — 2026-12-07

The launcher now creates a third, unique schema (`tp_it_<runId>_backfill`) for the direct-JDBC child-JVM test, separate from both the Hibernate-provisioned main schema and the disposable DDL-rehearsal schema. The schema is checked empty and its live database, user, container hostname, and MySQL version are verified before the integration test receives the generated target variables. Test code re-verifies those identity fields before fixture writes and before launching either child JVM. The normal label-scoped container `finally` cleanup remains responsible for removal on pass or failure.

Run `075e92c240aa` used that schema on the newly created MySQL 8.0.36 tmpfs-only, no-mount, loopback-only disposable. It completed with 395 Surefire + 5 targeted Failsafe tests = **400**, 0 failures/errors/skips. The 60 Surefire and 2 Failsafe XML files reconcile with the JSON summary; both exit codes were 0 and `cleanupComplete` was true. The Failsafe selection included the existing 3-test `AdminNamedLockMySqlTest` and the new 2-test `DestinationConsolidationCrossProcessMySqlTest`. Canonical reference metadata files were not written by this test.
