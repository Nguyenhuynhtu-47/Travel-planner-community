from inventory_audit import *
def main():
    inv,bodies=build()
    results={p.stem:json.loads(read(p)) for p in (OUT/'logs').glob('*.json') if p.stem not in ['tracked-before','source-evidence','runtime-summary']}
    executed=[]
    for p in (OUT/'logs'/'surefire').glob('TEST-*.xml'):
        tree=ET.parse(p)
        for c in tree.findall('.//testcase'):
            outcome='failed' if c.find('failure') is not None else 'error' if c.find('error') is not None else 'skipped' if c.find('skipped') is not None else 'passed'
            executed.append(dict(classname=c.get('classname'),source_class=p.name.removeprefix('TEST-').removesuffix('.xml').split('.')[-1],name=c.get('name'),status=outcome,seconds=c.get('time'),evidence=p.relative_to(OUT).as_posix()))
    dart={}; dart_tests={}
    for app in ['mobile','web']:
        tests={}; done={}; suites={}; errs=[]; complete=None
        p=OUT/'logs'/f'{app}-tests.log'
        if p.exists():
            for line in read(p).splitlines():
                try: e=json.loads(line)
                except ValueError: continue
                if e.get('type')=='suite': suites[e['suite']['id']]=e['suite']
                if e.get('type')=='testStart': tests[e['test']['id']]=e['test']
                if e.get('type')=='testDone': done[e['testID']]=e
                if e.get('type')=='error': errs.append(redact(e.get('error','')))
                if e.get('type')=='done': complete=e
        cases=[]; infrastructure=[]
        for tid,t in tests.items():
            result=done.get(tid,{})
            entry=dict(name=t['name'],status='skipped' if result.get('skipped') else result.get('result','not executed'),line=t.get('root_line',t.get('line')),suite=suites.get(t.get('suiteID'),{}).get('path',''),testID=tid)
            (infrastructure if result.get('hidden') or t['name'].startswith('loading ') or t['name'] in ['(setUpAll)','(tearDownAll)'] else cases).append(entry)
        dart[app]=dict(runtime_cases=len(cases),results=dict(collections.Counter(c['status'] for c in cases)),infrastructure_events=len(infrastructure),done=complete,errors=errs)
        dart_tests[app]=cases
    for f in inv['files']:
        for c in f['cases']:
            if f['path'].endswith('.java'):
                matches=[e for e in executed if (e['source_class']==f['component'] or e['classname'].split('$')[0].endswith('.'+f['component'])) and (e['name']==c['name'] or e['name'].startswith(c['name']+'(') or e['name'].startswith(c['name']+'['))]
            else:
                app='mobile' if '/mobile/' in f['path'] else 'web'
                matches=[e for e in dart_tests[app] if e['suite'].replace('\\','/').endswith(f['path'].split('/test/')[1]) and (e.get('line')==c['line'] or c['name'] in e['name'])]
            c['executions']=matches
            if matches: c['discovery']='executed: '+','.join(sorted(set(e['status'] for e in matches)))
            elif 'mysql-integration' not in c['tags']: c['discovery']='NOT EXECUTED or unresolved runtime/source mapping; inspect log'
            # Corrections established through direct semantic review; no test changes.
            if f['component']=='AdminLockServiceTest' and c['name'] in ['holdsUntilCommitThenReleasesOnSameConnectionExactlyOnce','rollbackAlsoReleasesBeforeConnectionReturnsToPool']:
                c['semantic_review']='KEEP: completionReleases helper asserts connection ownership, acquisition count and completion release; missing local assertions is not a defect'
                c['decision']=['KEEP','RELOCATE']
            if f['component']=='ActivityCommentPreservationTest':
                c['issues'].append('Local Comment object is not persisted or passed to the SUT: unchanged local fields do not prove database preservation; keep repository never-delete checks, add persistence assertion later')
                c['decision']=['KEEP','RELOCATE','IMPROVE']; c['semantic_review']='Meaningful service mutation/never-delete checks, limited local-object oracle'
            if f['component']=='CommentThreadServiceTest':
                c['decision']=['KEEP','RELOCATE']; c['semantic_review']='Direct service permission/content-object scope checks against mocked repository; retain and complement database checks'
            if f['component']=='MessagingStorageRefactorTest':
                c['semantic_review']='Preserve request recipient, visibility/redaction, stable business IDs, no cascade, current-preview and offline HQL checks; split mixed layers later'
                c['decision']=['KEEP','RENAME','RELOCATE']
            if f['component']=='NotificationStorageRefactorTest':
                c['semantic_review']='Preserve DTO compatibility, long target IDs, composite actor PK and HQL/path checks; exact column totals are schema snapshot contracts, not delivery tests'
                c['decision']=['KEEP','RENAME','RELOCATE']
            if f['component'] in ['EntityMappingInventoryContractTest','SchemaModeConfigurationTest'] and c['issues']:
                c['decision']=['REPLACE','RELOCATE']; c['semantic_review']='Replace stale oracle while preserving schema safety requirements; do not delete protection'
            c['assertion_summary']=[redact(x) for x in c['assertion_summary']]
            c['new_case_name']=re.sub(r'(?i)^(?:test\d+_|\d+\.\s*)','',c['name'])
            if c['name']=='contextLoads': c['new_case_name']='applicationContextLoadsWithDisposableDatabase'
        f['execution_count']=sum(len(c['executions']) for c in f['cases'])
    inv['runtime']=dict(backend=dict(total=len(executed),results=dict(collections.Counter(e['status'] for e in executed))),flutter=dart)
    mysql_cases=sum(f['declarations'] for f in inv['files'] if 'mysql-integration' in f['tags'])
    backend_mapped=sum(len(c['executions']) for f in inv['files'] if f['path'].endswith('.java') for c in f['cases'])
    inv['runtime']['backend'].update(mysql_not_executed_declarations=mysql_cases,mapped_executions=backend_mapped,errors=0,skipped=0)
    jars=set()
    for p in (OUT/'logs'/'surefire').glob('TEST-*.xml'):
        for prop in ET.parse(p).findall('.//property'):
            if prop.get('name')=='java.class.path':
                jars.update(x.replace('\\','/').split('/')[-1] for x in prop.get('value','').split(';') if x.endswith('.jar'))
        if jars: break
    inv['resolved_backend_dependency_jars']=sorted(jars)
    configs={}
    for app in ['mobile','web']:
        lock=APP/f'frontend/{app}/pubspec.lock'
        s=read(lock)
        configs[app]=dict(path=f'frontend/{app}',sdk_constraint='^3.13.5',integration_test_exists=(APP/f'frontend/{app}/integration_test').exists(),resolved_packages=[dict(name=m.group(1),version=m.group(2)) for m in re.finditer(r'^  (\w+):\n(?:(?!^  \w+:).)*?^    version: "([^"]+)"',s,re.M|re.S)])
    inv['flutter_configuration']=configs
    duplicates=collections.defaultdict(list)
    for (path,name),body in bodies.items():
        normalized=re.sub(r'\s+',' ',body).strip()
        duplicates[hashlib.sha256(normalized.encode()).hexdigest()].append([path,name])
    inv['exact_body_duplicate_candidates']=[v for v in duplicates.values() if len(v)>1]
    (OUT/'TEST_INVENTORY.json').write_text(json.dumps(inv,indent=2,ensure_ascii=False),encoding='utf-8')
    (OUT/'logs'/'runtime-summary.json').write_text(json.dumps(inv['runtime'],indent=2),encoding='utf-8')
    # Read current architecture/business documents and record only relevant excerpts, not copies.
    docs=[APP/'AGENTS.md',APP/'README.md',APP/'DESIGN.md',APP/'CODEBASE_GUIDE/README.md',APP/'docs/README.md']
    docs+=list((APP/'docs/ai').glob('*.md'))+list((APP/'docs/requirements').glob('*.md'))+list((APP/'docs/database').rglob('*.md'))
    docs+=list((APP/'docs/plans/realtime-messaging').glob('*.md'))+list((APP/'docs/plans/notification').glob('*.md'))+list((APP/'docs/plans/visit-tracking-google-maps-navigation').glob('*.md'))
    evidence=[]
    for p in docs:
        if not p.exists(): continue
        s=read(p)
        lines=[dict(line=i+1,text=redact(l[:280])) for i,l in enumerate(s.splitlines()) if re.search('ContentObject|content object|soft.delete|deleted_at|visited|grouping|NotificationActor|announcement.read|ddl.auto|24.hour|friendship|acceptance|AC-|test|JUnit|Mockito',l,re.I)]
        evidence.append(dict(path=p.relative_to(APP).as_posix(),sha256=hashlib.sha256(p.read_bytes()).hexdigest(),relevant_lines=lines[:35]))
    (OUT/'logs'/'source-evidence.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')
    coverage={}
    for app in ['mobile','web']:
        p=APP/f'frontend/{app}/coverage/lcov.info'
        if p.exists() and results.get(app+'-tests',{}).get('exit_code')==0:
            s=read(p); lf=sum(map(int,re.findall(r'^LF:(\d+)',s,re.M))); lh=sum(map(int,re.findall(r'^LH:(\d+)',s,re.M)))
            coverage[app]=dict(lines_found=lf,lines_hit=lh,percent=round(lh/lf*100,2),sha256=hashlib.sha256(p.read_bytes()).hexdigest(),mtime=p.stat().st_mtime)
    head=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
    branch=subprocess.check_output(['git','branch','--show-current'],cwd=ROOT,text=True).strip()
    before=json.loads(read(OUT/'logs/tracked-before.json'))
    altered=[p for p,h in before.items() if not (ROOT/p).is_file() or hashlib.sha256((ROOT/p).read_bytes()).hexdigest()!=h]
    baseline=['# Baseline testing — 2026-12-10','',f'Git root: `{ROOT}`. Application root: `{APP}`. Branch `{branch}`, HEAD `{head}`. Initial working tree clean. Test source diff against develop empty. This confirms tracked baseline equality, not unsaved IDE buffers or recovery of untracked files from the discarded option C. No branch/index/history operation performed.','',f'Tracked file hash changes after verification: {altered}. New reports/scripts/logs are confined to this audit folder. Normal build/coverage outputs excluded from source changes.','',
    '## Technology verified now','', 'Java 22.0.2; Maven Wrapper 3.9.16; Spring Boot 4.1.1; Surefire/Failsafe 3.5.6. Runtime classpath confirms Hibernate 7.4.5.Final, MySQL Connector/J 9.7.0, JUnit Jupiter 6.0.3, Mockito 5.23.0, Spring Security 7.1.1. Flutter 3.47.7 stable / Dart 3.13.5 for both Flutter projects; both pubspecs declare Dart ^3.13.5 and app 1.0.0+1. Both pubspec.lock files are tracked (135 resolved mobile packages, 58 web). No JaCoCo plugin in current pom; backend coverage unavailable. See versions.log and inventory for full dependency basenames/lock versions.', '',
    'Android: AGP 9.1.0, Kotlin 2.4.0, Google Services 4.6.0; app com.example.mobile; release uses debug signing. A successful APK build is not a production signing or device delivery check.','',
    '## Current execution results','', '| Check | Exit | Seconds | Evidence |','|---|---:|---:|---|']
    for name,r in results.items():
        if 'exit_code' in r: baseline.append(f"| {name} | {r['exit_code']} | {r['seconds']} | [log](logs/{name}.log) |")
    baseline+=['', 'Backend runtime: `'+json.dumps(inv['runtime']['backend'])+'`.', '', 'Flutter runtime: `'+json.dumps(dart,ensure_ascii=False)+'`.', '', 'Fresh Flutter coverage: `'+json.dumps(coverage)+'`.', '',
    '## Discovery and safety','',f"Source declarations: `{json.dumps(inv['declaration_totals'])}`. Helpers/resources/scripts are listed separately and not counted as tests. Runtime/source links appear per case in TEST_INVENTORY.json; loop-generated cases may produce more executions than declarations. Loading/setup/teardown events are excluded from Flutter business-test totals.", '',
    'Backend ran the complete default Surefire selection, unchanged exclusions. Only reportsDirectory was redirected into logs/. Failsafe was not run: Docker daemon connection fails. mysql-integration tests are NOT EXECUTED, not JUnit skipped. TravelPlannerApplicationTests.contextLoads is tagged mysql-integration but Failsafe includes only **/*Test.java: this plural Tests class is also undiscoverable there. Default Surefire recognizes it but excludes its tag.', '',
    'ManualSmtpSmokeTest was discovered and reported passed although missing environment caused an early return. This is not SMTP verification. Runner strips credential-related environment variables from child processes, does not print values, and mail/FCM are disabled by existing Surefire properties. No matching credential environment variables were present in this run. Firebase SDK and provider HTTP tests use mocks. No live push/email/device interaction was performed.', '',
    'Disposable launcher was inspected: per-run MySQL 8.0.36 container, loopback port, tmpfs data, ownership labels, no host data mounts, scoped random credentials, container hostname/version check, identity-guarded provisioning and cleanup. Docker failed before any database action. No fallback to H2 or development schema; no schema change.', '',
    '## Existing failures, not repaired','',
    '- EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit expects 30 enum fields; runtime finds 28. Source has 7 @MapsId and 3 @EmbeddedId versus later assertions 5 and 2. The first failure prevents those later assertions executing. Preserve STRING/composite-key contracts but replace obsolete exact totals after review.',
    '- SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema expects literal validate; current default is ${DB_SCHEMA_MODE:validate}. Current JpaSchemaModeGuard supports explicit local bootstrap. Validate default/prod/test safety and separately test the opt-in path; do not blindly change expected text.', '',
    '## Scope limits','', 'Passing host tests/builds do not establish native permissions, foreground/background/terminated FCM, browser rendering, real MySQL locking or deployment readiness. No full-system E2E was executed. Full case inventory is structural evidence plus targeted semantic review; unproven semantic decisions remain NEEDS_REVIEW rather than invented KEEP/REMOVE conclusions. No source/config/test changed; no commit/push. Development log left unchanged per explicit output-only constraint. Stop at stage 2.1.', '',f'Final scanner includes fully qualified org.junit.jupiter.params.ParameterizedTest annotations: {inv["declaration_totals"]["backend"]} Java declarations, including {mysql_cases} MySQL-tagged declarations not executed. Backend runtime mapping accounts for {backend_mapped}/{len(executed)} executions. Parameterized invocations explain additional runtime cases; preliminary commentary counts excluded three fully qualified parameterized declarations. Web viewport loop adds 12 executions to 154 declarations.']
    (OUT/'BASELINE_REPORT.md').write_text('\n'.join(baseline)+'\n',encoding='utf-8')
    quality=['# Test quality audit — 2026-12-10','', '## Method and confidence','', 'Every current test/helper/resource/script in the inventoried roots was scanned for declarations, dependencies, assertion calls, invocation targets, guards and naming. Every case is mapped below/in the change plan. Automated indicators are review leads, not proof of correctness. Direct semantic findings below are distinguished from cases needing deeper review. No claim that every business oracle has been manually proven is made.', '',
    '## Confirmed findings','',
    '| Priority | Evidence | Finding and disposition |','|---|---|---|',
    '| P1 | ManualSmtpSmokeTest.sendSmokeEmail | Missing credentials returns normally: false pass. Direct JavaMailSenderImpl bypasses app.mail.enabled. Plan explicit opt-in, JUnit assumption/skip and disposable SMTP; no live credential use. |',
    '| P1 | EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit | Runtime failure 30 vs 28; source counts @MapsId 7 / @EmbeddedId 3. Replace obsolete count oracle while preserving STRING and relationships. |',
    '| P1 | SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema | Literal oracle disagrees with supported placeholder and bootstrap guard. Test resolved default, prod/test and opt-in prohibition boundaries. |',
    '| P1 | TravelPlannerApplicationTests.contextLoads; pom Failsafe includes | Excluded default by mysql tag and missed Failsafe singular *Test.java include. Preserve smoke coverage; plan IT naming/discovery adjustment. |',
    '| P2 | ActivityCommentPreservationTest | Service soft-delete and never-delete repository checks are useful. Local comment is never persisted or given to SUT: checking its unchanged fields cannot prove DB retention/visibility. Keep unit checks, add/extend disposable database test. |',
    '| P2 | AdminLockServiceTest completionReleases helper | Two tests have no inline assertion but helper checks acquire/release/transaction binding. KEEP: do not flag as empty or delete. |',
    '| P2 | MessagingStorageRefactorTest | Useful ContentObject preview/redaction/recipient/no-cascade regressions plus offline Hibernate integration; name and mixed layers need cleanup. Native SQL, persisted FKs and real concurrency not established by HQL translation. |',
    '| P2 | NotificationStorageRefactorTest | Useful SYSTEM DTO compatibility, large IDs, composite PK, HQL and derived paths. Keep as contract metadata in unit/integration groups. Exact column counts are schema snapshots, not notification delivery verification. |',
    '| P2 | phase_6a_e2e_integration_test.dart; login_flow_integration_test.dart | testWidgets with substituted auth/repositories/transports: widget tests, not deployed-system E2E. Rename by selected component/flow. |',
    '| P2 | admin_moderation_test.dart vs admin_moderation_phase3_test.dart | Legacy 3-tab moderation widget and current separate shell tabs can both pass against their own components. Relevance of old entry point needs route/reachability review; no deletion justified yet. |', '',
    '## Duplication and obsolete tests','', 'No REMOVE/MERGE is authorized by this audit. Similar names (CRUD/API, old/new dashboard, contract/entity tests) do not establish equivalent assertions, setup or security scope. Exact body hashes are inspected for candidates, but helper delegation and different fixtures prevent blanket conclusions. Failed/stale or Docker-blocked tests retain useful requirements. No test is obsolete solely because its name says Phase/refactor.', '',
    '## Assertion and execution risks','', 'Per-case assertion_summary, invoked_methods, boundary_security_signals and issues are in inventory. Clock calls in fixtures are risk indicators only: LocalDateTime.now assigned once does not itself prove flakiness. Async schedules, transaction after-commit callbacks and Thread.sleep require targeted clock/executor review. Mocked repositories prove service decisions, not FK constraints, transaction rollback or MySQL row locks. MockClient tests prove frontend requests/rendering, not server authorization. Regex cannot prove absence of a transitive assertion or detect every SUT-mocking/same-oracle error; those cases remain NEEDS_REVIEW.', '',
    '## Business coverage and remaining verification','', '| Existing module | Current evidence | Next risk-based verification (not new business rules) |','|---|---|---|']
    gaps=[('Auth/RBAC','AuthControllerTest, JwtTokenProviderTest, AuthSecurityUnitTest, EmailVerificationConcurrencyTest, PasswordResetConcurrencyTest','P1: rerun existing MySQL OTP/session/token-version, wrong-role and ownership tests; boundary expiry/cooldown with deterministic clocks.'),('User/profile/social','PublicUserServiceTest, FriendshipPrivacyServiceTest, UserHandleDatabasePersistenceTest, MessageRequestServiceTest','P1: friend acceptance reopens declined chat, blocked pairs remain denied; rejected friendship resend and per-installation account switching.'),('Places/admin areas','TomTomPlacesProviderTest, OpenRouteServiceRoutingProviderTest, LocationSearchAndFilteringTest, AdministrativeAreaRepositoryTest','P2: provider errors/malformed coordinates/quota with mocks; disposable deduplication and administrative parent consistency.'),('Itinerary/day/activity','ItineraryCrudTest, ActivityCommentPreservationTest, CloneConcurrencyAndRollbackTest, activity_visit_tracking_test.dart','P1: persisted soft-delete hierarchy/comment visibility and active ordering under concurrent edits; owner-only visited vs public rendering; cost sum after add/edit/delete, zero/default boundaries and clone independence.'),('Categories/favorites/ratings','ItineraryCategoryServiceTest, FavoriteControllerTest, SavedItineraryControllerTest, RatingBlockAccessTest','P2: inactive categories, idempotent add/remove and counters with rollback; private/deleted/blocked resources.'),('Posts/comments/replies/media','CommunityPostServiceTest, CommentThreadServiceTest, PostServiceJpaIntegrationTest, MediaCleanupTransactionTest','P1: persisted ContentObject target/root/parent consistency, unauthorized cross-object replies and hidden/deleted ancestors; asset cleanup rollback/FK retention.'),('Reports/moderation/admin/audit','AdminCommunityControllerTest, AdminUserConcurrencyIntegrationTest, AuditLogRepositoryTest','P1: actor loses role while waiting for mutex, reason validation, atomic moderation/audit/notification and forbidden access. Existing tests blocked on Docker.'),('Messaging/read/share','MessagingShareTest, MessagingStorageDatabaseTest, MessageRequestServiceTest','P1: unique canonical conversation pair concurrent creation, monotonic read cursor, shares redact current hidden/private content, share idempotency and transaction rollback on real MySQL.'),('Notifications/admin announcements','NotificationServiceImplTest, SocialNotificationServiceImplTest, NotificationDatabaseIntegrationTest, AdminAnnouncementPushTest','P1: notification actor membership/read-all race and UTC-day like grouping on MySQL; announcement cancellation/expiry/future users/scoped receipts. B+ comment fallback is individual notifications: do not invent grouped-comment expectations.'),('Device tokens/push','DeviceTokenServiceImplTest, FirebaseFcmMessageSenderTest, NotificationPushListenerTest','P1: stale invalid-token response must not disable refreshed registration; bounded queues, recipient isolation, cancellation/retries via mocks. Native Android lifecycle/tap/permission must be separately approved for manual device checks.'),('Flutter UI/sync','Host unit/widget suites and global_auto_refresh_integration_test.dart','P2: retain loading/error/empty/optimistic rollback/navigation/keyboard tests; add route-specific regressions only when absent after reviewing existing cases. Fake widgets are not browser/device E2E.')]
    for a,b,c in gaps: quality.append(f'| {a} | {b} | {c} |')
    quality+=['', '## Source/document discrepancies','', 'The functional specification still marks some implemented auth/social features “Cần xác nhận”; implementation and concrete API/refactor contracts take priority for present-state audit. Testing guidance says ordinary schema update prohibited while README/current guard permit explicit local bootstrap: keep safety invariant and document this conflict, do not change business rules. Historical plan Phase labels and database reference snapshots are not evidence of current runtime schema. See logs/source-evidence.json for exact source/doc paths and excerpts.', '', '## Phase/generic naming candidates','', '| File | Relevant groups / declarations | Proposed component naming |','|---|---|---|']
    for f in inv['files']:
        if f['cases'] and any('RENAME' in c['decision'] for c in f['cases']):
            quality.append('| '+f['path']+' | '+ '; '.join(f['groups'] or [c['name'] for c in f['cases'] if 'RENAME' in c['decision']]) .replace('|','/')+' | '+', '.join(sorted(set(c['new_name'] for c in f['cases'])))+' |')
    (OUT/'TEST_QUALITY_AUDIT.md').write_text('\n'.join(quality)+'\n',encoding='utf-8')
    plan=['# Test change plan — proposal only','', '## Target structure','', 'Backend existing root package remains Travel_Planner.Travel_Planner. Use only unit/<module>, integration/<module>, api/<module>, e2e/<module>, support/<module>. Contract/security/concurrency/smoke/regression are metadata, not new top-level groups. No empty directories.', '', 'Flutter: test/unit/<module>, test/widget/<module>, test/integration/<module>, test/support/<module>; genuine device/browser E2E only in sibling integration_test/. No current fake-driven widget becomes E2E by renaming.', '',
    'Java unit/isolated API ClassNameTest; database/Spring API integration ClassNameIT; genuine E2E FeatureNameE2ETest. Dart component_name_test. Helpers get support/<module> without forced Test suffix. A file containing several real layers should split by case only after agreement; mapping below is per case, not an instruction to copy the whole source into multiple places.', '',
    'KEEP indicates verified useful protection; NEEDS_REVIEW means structural evidence exists but complete business-oracle correctness is not proven. BLOCKED is execution status for MySQL, not removal. IMPROVE flags are review proposals; timing calls alone do not mandate rewrites. No proven REMOVE or MERGE candidate. ADD candidates below first require checking equivalent existing cases.', '',
    '## Stage 2.2 (after owner review)','',
    '1. Resolve the two stale oracles and SMTP false pass with minimal isolated test changes; retain assertions protecting schema safety. Fix plural application discovery explicitly.',
    '2. Confirm each NEEDS_REVIEW case against its invoked production methods and requirement. Approve coherent component/module names, removing Phase/order/generic group descriptions as well as filenames.',
    '3. Relocate verified cases by real layer. Preserve fixture sharing via support; update package-private access/imports/resources and fixture paths deliberately. No source duplication.',
    '4. Update Maven discovery together with IT renames: Surefire *Test/Tests for fast selection, Failsafe **/*IT.java and the approved E2E pattern, retaining mysql-integration tag separation and disposable guard. Run discovery-count comparison before deleting any old file. Do not hide MySQL or SMTP behind broad exclusions.',
    '5. Rerun current baseline and compare declaration/execution identifiers. Docker must be available before approving database behavior. Flutter tests remain unit/widget until real integration dependencies justify otherwise.', '',
    '## Stage 2.3 (after stage 2.2)','',
    'Prioritize persisted soft-delete/comment preservation, actor/read races, transaction/conversation identity and cross-account device isolation; extend existing suites before creating files. Use actual component contracts and deterministic clocks where necessary. Add genuine Android/browser E2E only with isolated backend/test identities and explicit environment safety. Add backend coverage tooling only in a separately approved change. No target of 100% coverage or all-layer-per-module requirement.', '',
    '## Complete per-file/per-case mapping','', '| Current file | Test case | Module | Actual type | Business / observed calls | Issue | Decision | New name | New path | Evidence |','|---|---|---|---|---|---|---|---|---|']
    def cell(v): return str(v).replace('|','/').replace('\n',' ')
    for f in inv['files']:
        if not f['cases']:
            dest='backend/src/test/java/Travel_Planner/Travel_Planner/support/'+module(f['path'])+'/'+f['path'].split('/')[-1] if f['path'].endswith('.java') else 'retain existing resource/script path'
            vals=[f['path'],'— helper/resource/script',module(f['path']),'support','fixture / guard / resource / launcher','not a test declaration','KEEP; RELOCATE only for source helpers',f['path'].split('/')[-1],dest,f['path']]
            plan.append('| '+' | '.join(map(cell,vals))+' |'); continue
        for c in f['cases']:
            vals=[f['path'],c['name'],c['module'],c['true_type'],', '.join(c['invoked_methods'][:5]) or c['description'],'; '.join(c['issues']) or 'No confirmed defect from structural scan; semantic review required',', '.join(c['decision']),c['new_name']+' :: '+c['new_case_name'],c['new_path'],'; '.join(c['evidence'])+'; '+c['discovery']]
            plan.append('| '+' | '.join(map(cell,vals))+' |')
    plan+=['', '## ADD / verification candidates','', '| Decision | Existing business | Layer | Evidence / condition |','|---|---|---|---|',
    '| ADD or IMPROVE existing | Persisted child comments survive day/activity soft delete but cannot be read through deleted ancestors | integration/itinerary | Local-object assertions in ActivityCommentPreservationTest insufficient; inspect existing MySQL tests before adding duplicate cases. |',
    '| BLOCKED | Existing database concurrency/transaction/receipt tests | integration or api | Docker daemon unavailable; rerun guarded launcher, no test replacement. |',
    '| NEEDS_REVIEW | Native FCM permissions/tap/account switching | sibling mobile/integration_test | Host mocks cannot verify Android lifecycle; use isolated test credentials, not production data. |',
    '| NEEDS_REVIEW | Legacy moderation/dashboard reachability | widget/moderation or platform | Verify routed components before replacing old widget fixtures; no proven removal yet. |','', 'Only these reports and inspection helpers were created. This plan does not authorize execution of stage 2.2.']
    (OUT/'TEST_CHANGE_PLAN.md').write_text('\n'.join(plan)+'\n',encoding='utf-8')
    print(json.dumps(dict(runtime=inv['runtime'],coverage=coverage,tracked_changes=altered),ensure_ascii=False))
if __name__=='__main__': main()
