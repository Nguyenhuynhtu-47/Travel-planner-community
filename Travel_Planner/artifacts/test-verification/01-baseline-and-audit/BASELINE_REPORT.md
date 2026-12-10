# Baseline testing — 2026-12-10

Git root: `D:\TLCN\Travel_Planner`. Application root: `D:\TLCN\Travel_Planner\Travel_Planner`. Branch `refactor/test-structure`, HEAD `996e6cc1debf753f2053324dad41ae09903286fd`. Initial working tree clean. Test source diff against develop empty. This confirms tracked baseline equality, not unsaved IDE buffers or recovery of untracked files from the discarded option C. No branch/index/history operation performed.

Tracked file hash changes after verification: []. New reports/scripts/logs are confined to this audit folder. Normal build/coverage outputs excluded from source changes.

## Technology verified now

Java 22.0.2; Maven Wrapper 3.9.16; Spring Boot 4.1.1; Surefire/Failsafe 3.5.6. Runtime classpath confirms Hibernate 7.4.5.Final, MySQL Connector/J 9.7.0, JUnit Jupiter 6.0.3, Mockito 5.23.0, Spring Security 7.1.1. Flutter 3.47.7 stable / Dart 3.13.5 for both Flutter projects; both pubspecs declare Dart ^3.13.5 and app 1.0.0+1. Both pubspec.lock files are tracked (135 resolved mobile packages, 58 web). No JaCoCo plugin in current pom; backend coverage unavailable. See versions.log and inventory for full dependency basenames/lock versions.

Android: AGP 9.1.0, Kotlin 2.4.0, Google Services 4.6.0; app com.example.mobile; release uses debug signing. A successful APK build is not a production signing or device delivery check.

## Current execution results

| Check | Exit | Seconds | Evidence |
|---|---:|---:|---|
| backend-tests | 1 | 64.45 | [log](logs/backend-tests.log) |
| docker | 1 | 1.04 | [log](logs/docker.log) |
| mobile-analyze | 0 | 84.1 | [log](logs/mobile-analyze.log) |
| mobile-build | 0 | 59.66 | [log](logs/mobile-build.log) |
| mobile-tests | 0 | 181.77 | [log](logs/mobile-tests.log) |
| versions | 0 | 5.28 | [log](logs/versions.log) |
| web-analyze | 0 | 66.96 | [log](logs/web-analyze.log) |
| web-build | 0 | 89.51 | [log](logs/web-build.log) |
| web-tests | 0 | 126.44 | [log](logs/web-tests.log) |

Backend runtime: `{"total": 440, "results": {"passed": 438, "failed": 2}, "mysql_not_executed_declarations": 476, "mapped_executions": 440, "errors": 0, "skipped": 0}`.

Flutter runtime: `{"mobile": {"runtime_cases": 652, "results": {"success": 652}, "infrastructure_events": 72, "done": {"success": true, "type": "done", "time": 167890}, "errors": []}, "web": {"runtime_cases": 166, "results": {"success": 166}, "infrastructure_events": 26, "done": {"success": true, "type": "done", "time": 122040}, "errors": []}}`.

Fresh Flutter coverage: `{"mobile": {"lines_found": 20018, "lines_hit": 13727, "percent": 68.57, "sha256": "fdd90b683142f1b32fa5ace9d4a6e7e4aaca1d8b796ac7478793b944d8b9415f", "mtime": 1796873129.950179}, "web": {"lines_found": 9554, "lines_hit": 7588, "percent": 79.42, "sha256": "6a73a71648d6cfcd8c35712fba0965f78806c2d70c54cd97dcfda10975338e98", "mtime": 1796873057.2506166}}`.

## Discovery and safety

Source declarations: `{"backend": 902, "mobile": 652, "web": 154}`. Helpers/resources/scripts are listed separately and not counted as tests. Runtime/source links appear per case in TEST_INVENTORY.json; loop-generated cases may produce more executions than declarations. Loading/setup/teardown events are excluded from Flutter business-test totals.

Backend ran the complete default Surefire selection, unchanged exclusions. Only reportsDirectory was redirected into logs/. Failsafe was not run: Docker daemon connection fails. mysql-integration tests are NOT EXECUTED, not JUnit skipped. TravelPlannerApplicationTests.contextLoads is tagged mysql-integration but Failsafe includes only **/*Test.java: this plural Tests class is also undiscoverable there. Default Surefire recognizes it but excludes its tag.

ManualSmtpSmokeTest was discovered and reported passed although missing environment caused an early return. This is not SMTP verification. Runner strips credential-related environment variables from child processes, does not print values, and mail/FCM are disabled by existing Surefire properties. No matching credential environment variables were present in this run. Firebase SDK and provider HTTP tests use mocks. No live push/email/device interaction was performed.

Disposable launcher was inspected: per-run MySQL 8.0.36 container, loopback port, tmpfs data, ownership labels, no host data mounts, scoped random credentials, container hostname/version check, identity-guarded provisioning and cleanup. Docker failed before any database action. No fallback to H2 or development schema; no schema change.

## Existing failures, not repaired

- EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit expects 30 enum fields; runtime finds 28. Source has 7 @MapsId and 3 @EmbeddedId versus later assertions 5 and 2. The first failure prevents those later assertions executing. Preserve STRING/composite-key contracts but replace obsolete exact totals after review.
- SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema expects literal validate; current default is ${DB_SCHEMA_MODE:validate}. Current JpaSchemaModeGuard supports explicit local bootstrap. Validate default/prod/test safety and separately test the opt-in path; do not blindly change expected text.

## Scope limits

Passing host tests/builds do not establish native permissions, foreground/background/terminated FCM, browser rendering, real MySQL locking or deployment readiness. No full-system E2E was executed. Full case inventory is structural evidence plus targeted semantic review; unproven semantic decisions remain NEEDS_REVIEW rather than invented KEEP/REMOVE conclusions. No source/config/test changed; no commit/push. Development log left unchanged per explicit output-only constraint. Stop at stage 2.1.

Final scanner includes fully qualified org.junit.jupiter.params.ParameterizedTest annotations: 902 Java declarations, including 476 MySQL-tagged declarations not executed. Backend runtime mapping accounts for 440/440 executions. Parameterized invocations explain additional runtime cases; preliminary commentary counts excluded three fully qualified parameterized declarations. Web viewport loop adds 12 executions to 154 declarations.

Fresh LCOV snapshots are retained at logs/mobile-lcov.info and logs/web-lcov.info. Android APK release completed successfully (60.4 MB); package_info_plus still emits the existing Kotlin Gradle Plugin future-compatibility warning. No upgrade was attempted.
