from audit_runner import *
import collections, xml.etree.ElementTree as ET
def read(p): return p.read_text(encoding='utf-8-sig',errors='replace')
def module(s):
    groups=[('notifications','notification|announcement|device.?token|fcm'),('messaging','messag|conversation|chat|inbox'),('social','friend|follow|block|public_user'),('auth','auth|password|otp|email|session|jwt|clientip'),('places','place|location|geocod|routing|route|geographic|administrative|queryunderstanding'),('comments','comment|reply'),('posts','post|community'),('moderation','report|moderation|media|auditlog|adminlock'),('itinerary','itinerar|activity|favorite|rating|budget|categor|collection|explore'),('users','user|profile|personal'),('schema','schema|entity|jpa|database|migration|runner'),('platform','sync|startup|seed|health|config|app_|theme|widget|dashboard|layout|navigation|security')]
    for name,pattern in groups:
        if re.search(pattern,s,re.I): return name
    return 'platform'
def body_end(s,start):
    # Ignore quoted literals and comments when balancing braces.
    level=0; quote=None; escaped=False; i=start
    while i<len(s):
        c=s[i]
        if quote:
            if escaped: escaped=False
            elif c=='\\': escaped=True
            elif c==quote: quote=None
        elif s.startswith('//',i):
            j=s.find('\n',i); i=len(s) if j<0 else j; continue
        elif s.startswith('/*',i):
            j=s.find('*/',i+2); i=len(s) if j<0 else j+2; continue
        elif c in "\"'": quote=c
        elif c=='{': level+=1
        elif c=='}':
            level-=1
            if level==0: return i+1
        i+=1
    return len(s)
def java_cases(s):
    result=[]
    pattern=r'@(?:[\w.]+\.)?(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b'
    for m in re.finditer(pattern,s):
        nxt=re.search(r'\b(?:void|Stream<[^\n]+>|Collection<[^\n]+>)\s+(\w+)\s*\([^)]*\)[^{]*\{',s[m.end():])
        if not nxt: continue
        st=m.end()+nxt.end()-1; end=body_end(s,st)
        result.append((nxt.group(1),m.start(),end,s[st:end],m.group(1)))
    return result
def dart_cases(s):
    result=[]
    for m in re.finditer(r'\b(testWidgets|test)\s*\(\s*((?:\'(?:\\.|[^\'\\])*\'|"(?:\\.|[^"\\])*")\s*)+',s):
        prefix=m.group(); strings=re.findall(r"'((?:\\.|[^'\\])*)'|\"((?:\\.|[^\"\\])*)\"",prefix)
        name=''.join(a or b for a,b in strings).strip()
        st=s.find('{',m.end()); end=body_end(s,st) if st>=0 else m.end()
        result.append((name,m.start(),end,s[st:end],m.group(1)))
    return result
def build():
    entries=[]; internals={}; declarations=collections.Counter()
    roots=[APP/'backend/src/test/java',APP/'backend/src/test/resources',APP/'frontend/mobile/test',APP/'frontend/web/test',APP/'frontend/mobile/integration_test',APP/'frontend/web/integration_test',APP/'backend/scripts']
    prod=list((APP/'backend/src/main/java').rglob('*.java'))+list((APP/'frontend').glob('*/lib/**/*.dart'))
    prod_index=collections.defaultdict(list)
    for p in prod: prod_index[p.stem.lower()].append(p.relative_to(APP).as_posix())
    for root in roots:
        if not root.exists(): continue
        for p in sorted(root.rglob('*')):
            if not p.is_file(): continue
            s=read(p); rel=p.relative_to(APP).as_posix(); java=p.suffix=='.java'; dart=p.suffix=='.dart'
            cases=java_cases(s) if java else dart_cases(s) if dart else []
            component=re.search(r'\bclass\s+(\w+)',s)
            component=component.group(1) if component else p.stem
            tags=re.findall(r'@(?:org\.junit\.jupiter\.api\.)?Tag\("([^"]+)"\)',s)
            annotations=sorted(set(re.findall(r'@(?:[\w.]+\.)?(\w+)',s))) if java else []
            mysql='mysql-integration' in tags
            spring=bool(re.search('@SpringBootTest|@WebMvcTest|@DataJpaTest|@ContextConfiguration',s))
            mocks=sorted(set(re.findall(r'(?:@(?:Mock|MockitoBean|Spy)\s+(?:private\s+)?|mock\()([A-Za-z_][\w<>.]*)',s)))
            fake=sorted(set(re.findall(r'\bclass\s+(\w*(?:Fake|Mock)\w*)',s)))
            imports=re.findall(r'import\s+(?:static\s+)?([\w.]+);',s) if java else re.findall(r"import ['\"]([^'\"]+)['\"]",s)
            real=[x for x in imports if (x.startswith('Travel_Planner.') or x.startswith('package:mobile/') or x.startswith('package:travel_planner_web/'))]
            deps=sorted(set(x.rsplit('.',1)[-1] for x in real))
            instantiated=sorted(set(re.findall(r'\bnew\s+([A-Z]\w+)',s)))
            group_names=re.findall(r'''\bgroup\(\s*['"]([^'"\n]+)['"]''',s) if dart else []
            external='SMTP live if credentials present' if p.stem=='ManualSmtpSmokeTest' else 'mock HTTP transport' if re.search(r'MockRestServiceServer|MockClient|MockWebServer',s) else 'no live delivery identified; inspect dependencies in inventory'
            source_cases=[]
            for name,start,end,body,kind in cases:
                typ=('api' if re.search(r'\bmockMvc\.perform|\bmvc\.perform|\bmockMvc\s*\.',body) else 'integration' if mysql or spring or 'buildSessionFactory' in body or 'StandardServiceRegistry' in body else 'unit') if java else ('e2e' if 'IntegrationTestWidgetsFlutterBinding' in s else 'widget' if kind=='testWidgets' else 'integration' if 'global_auto_refresh' in p.stem else 'unit')
                if p.stem=='ManualSmtpSmokeTest': typ='integration'
                mod=module(p.stem)
                issues=[]
                if p.stem=='ManualSmtpSmokeTest': issues+=['early return reports PASS without delivery; live SMTP risk; explicit opt-in and assumptions needed']
                if p.stem=='EntityMappingInventoryContractTest' and name.startswith('stringEnums'): issues+=['stale exact cardinalities 30/5/2; current mapped model must be verified']
                if p.stem=='SchemaModeConfigurationTest': issues+=['literal validate expectation rejects supported default placeholder/local opt-in']
                checks=re.findall(r'\b(assert\w+|verify\w*|expect\w*|andExpect|fail)\s*\(',body)
                if not checks and name!='contextLoads' and p.stem!='AdminLockServiceTest': issues+=['no direct assertion detected; manually review delegated checks before approval']
                if re.search(r'\bThread.sleep|Future.delayed|DateTime.now|LocalDateTime.now|Instant.now',body): issues+=['wall clock/timing sensitivity; review deterministic alternatives']
                naming=any(re.search(r'phase|refactor|^\d+\.|contextLoads|^widget_test$|test\d+_|testCase[A-Z]|_v\d+_|^mobile_ui_updates',v,re.I) for v in [p.stem,name]) or any('phase' in g.lower() for g in group_names)
                actions=['RELOCATE']
                if issues: actions+=['IMPROVE']
                else: actions+=['NEEDS_REVIEW'] # automated structural inspection is not a semantic proof
                if naming: actions+=['RENAME']
                if mysql: actions+=['BLOCKED']
                proposed=p.stem
                rename={'MessagingStorageRefactorTest':'MessagingContentObjectContractTest','NotificationStorageRefactorTest':'NotificationStorageContractTest','TravelPlannerApplicationTests':'TravelPlannerApplicationIT','phase_6a_e2e_integration_test':'itinerary_place_selection_test','messaging_share_phase2_test':'message_share_contract_test','widget_test':'app_startup_test'}
                rename.update({'admin_admin_areas_phase4_test':'admin_administrative_areas_screen_test','admin_audit_logs_phase5_test':'admin_audit_logs_screen_test','admin_dashboard_phase2_test':'admin_dashboard_screen_test','admin_itineraries_phase3_test':'admin_itineraries_screen_test','admin_media_phase4_test':'admin_media_screen_test','admin_moderation_phase3_test':'admin_posts_and_reports_screen_test','admin_phase6_final_consistency_test':'admin_shell_and_account_layout_test','admin_places_phase5_test':'admin_places_screen_test','admin_settings_phase6_test':'admin_settings_screen_test','admin_users_phase2_test':'admin_users_screen_test','mobile_ui_updates_test':'profile_navigation_and_itinerary_actions_test'})
                rename['admin_dashboard_v2_test']='admin_dashboard_summary_analytics_test'
                if p.stem=='widget_test': rename['widget_test']='login_screen_test'
                proposed=rename.get(proposed,proposed)
                if java and mysql: proposed=re.sub(r'(?:Tests?|IntegrationTest|DatabaseTest)$','',proposed)+'IT' if not proposed.endswith('IT') else proposed
                if dart:
                    proposed=re.sub(r'phase_?\d+[a-z]?_?', '',proposed, flags=re.I)
                    proposed=re.sub(r'_e2e_integration_test$','_test',proposed)
                base='backend/src/test/java/Travel_Planner/Travel_Planner' if java else rel.split('/test/')[0]+'/test'
                destination=f'{base}/{typ}/{mod}/{proposed}{p.suffix}'
                ev=[f'{rel}:{s.count(chr(10),0,start)+1}']
                targets=[]
                for d in deps+instantiated:
                    stem=d.removesuffix('.dart').split('/')[-1].lower()
                    targets+=prod_index.get(stem,[])
                c=dict(name=name,line=s.count('\n',0,start)+1,kind=kind,module=mod,true_type=typ,description=name,annotations=annotations,tags=tags,assertion_calls=collections.Counter(checks),mock_dependencies=mocks+fake,real_dependencies=deps,production_evidence=sorted(set(targets)),database_requirement='disposable MySQL' if mysql else 'none identified',spring_context=spring,device_browser='Flutter host test binding' if dart else 'none',external_service=external,discovery='excluded by Surefire tag; Failsafe filename mismatch' if mysql and p.stem.endswith('Tests') else 'mysql blocked: Docker unavailable' if mysql else 'pending runtime reconciliation',executions=[],issues=issues,decision=actions,new_name=proposed+p.suffix,new_path=destination,semantic_review='NEEDS_REVIEW unless explicitly overridden in quality report',evidence=ev,assertion_summary=sorted(set(re.findall(r'\b((?:assert\w+|verify\w*|expect\w*|andExpect)\([^\n]{0,160})',body))),invoked_methods=sorted(set(re.findall(r'\b([a-z]\w*\.[a-zA-Z]\w*)\s*\(',body))),boundary_security_signals=sorted(set(re.findall(r'(?i)\b(?:forbidden|unauthorized|ownership|private|deleted|blocked|rollback|concurrent|invalid|expired|boundary|empty|null|never|zero)\b',name+' '+body))))
                source_cases.append(c); declarations['backend' if java else 'mobile' if '/mobile/' in rel else 'web']+=1
                internals[(rel,name)]=body
            entries.append(dict(path=rel,sha256=hashlib.sha256(p.read_bytes()).hexdigest(),component=component,source_kind='test' if cases else 'helper/resource/script',declarations=len(cases),annotations=annotations,tags=tags,mock_dependencies=mocks+fake,real_dependencies=deps,groups=group_names,cases=source_cases))
    inv=dict(date='2026-12-10',root=str(APP),methodology='Full source text scanned; declarations extracted with balanced bodies. Static classification is provisional for mixed-layer files. See semantic findings and runtime reconciliation; no pass implies correctness.',declaration_totals=dict(declarations),files=entries)
    (OUT/'TEST_INVENTORY.json').write_text(json.dumps(inv,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({'files':len(entries),'declarations':dict(declarations)}))
    return inv,internals
if __name__=='__main__': build()
