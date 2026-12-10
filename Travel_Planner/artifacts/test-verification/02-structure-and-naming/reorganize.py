"""Stage 2.2 structural changes only. Run python -B; no source backups or caches."""
import pathlib, json, re, subprocess, hashlib, os, sys
ROOT=pathlib.Path('D:/TLCN/Travel_Planner'); APP=ROOT/'Travel_Planner'
OUT=pathlib.Path(__file__).resolve().parent; BASE=OUT.parent/'01-baseline-and-audit'
JROOT='backend/src/test/java/Travel_Planner/Travel_Planner'; PKG='Travel_Planner.Travel_Planner'
INV=json.loads((BASE/'TEST_INVENTORY.json').read_text(encoding='utf-8'))
_originals={}
def text(p): return p.read_text(encoding='utf-8-sig')
def original(path):
    if not _originals:
        paths=[f['path'] for f in INV['files']]
        saved=OUT/'logs/mapping.json'
        baseline_ref=json.loads(text(saved))['head'] if saved.exists() else 'HEAD'
        request=''.join(baseline_ref+':Travel_Planner/'+p+'\n' for p in paths).encode()
        data=subprocess.check_output(['git','cat-file','--batch'],input=request,cwd=ROOT)
        offset=0
        for p in paths:
            end=data.index(b'\n',offset); header=data[offset:end].split(); size=int(header[-1]); offset=end+1
            _originals[p]=data[offset:offset+size].decode('utf-8-sig').replace('\r\n','\n'); offset+=size+1
    return _originals[path]
def sha(s): return hashlib.sha256(s.encode()).hexdigest()
def module(f):
    name=pathlib.Path(f['path']).stem
    known={'schema':'database','places':'place','users':'user','notifications':'notification','posts':'community','comments':'community','social':'social','moderation':'admin','platform':'application'}
    m=known.get(f['cases'][0]['module'],f['cases'][0]['module']) if f['cases'] else 'database'
    if re.search('Entity|Schema|Jpa|DatabaseIdentity|DatabaseContext|RunnerIndex',name): m='database'
    if name.startswith('Admin'): m='admin'
    if 'Activity' in name: m='activity'
    if 'Clone' in name or 'ItineraryPlace' in name or 'SampleItinerary' in name: m='itinerary'
    if 'ProviderFailure' in name or 'DestinationConsolidation' in name: m='place'
    if 'Media' in name or 'Cloudinary' in name: m='media'
    if 'Email' in name or 'Smtp' in name: m='email'
    if name=='SpringBootConfigurationDiscoveryTest': m='database'
    if name.startswith('AuditLog'): m='admin'
    return m
def make_plan():
    moves=[]
    helpers={'TestItineraryCategoryFixtures':('fixtures','ItineraryCategoryFixtures'),'SchemaMetadataTsvWriter':('database','SchemaMetadataTsvWriter'),'TestDatabaseCleaner':('database','TestDatabaseCleaner'),'TestDatabaseIdentityGuard':('database','TestDatabaseIdentityGuard'),'TestDatabaseContextCustomizerFactory':('database','TestDatabaseContextCustomizerFactory'),'DisposableSchemaProvisioner':('database','DisposableSchemaProvisioner'),'DestinationConsolidationRunnerJvmProcess':('database','DestinationConsolidationRunnerJvmProcess')}
    for f in INV['files']:
        old=f['path']; p=pathlib.Path(old)
        if p.suffix not in ['.java','.dart']: continue
        s=text(APP/old); stem=p.stem; note=''
        if p.suffix=='.java':
            oldpkg=re.search(r'^package ([\w.]+);',s,re.M).group(1)
            if not f['cases']:
                mod,new=helpers[stem]; kind='support'
            else:
                mod=module(f); mysql='mysql-integration' in f['tags']
                kind='api' if re.search(r'(?:mockMvc|mvc)\.perform\(',s) else 'integration' if mysql or any(c['true_type']=='integration' for c in f['cases']) else 'unit'
                if stem in ['AuditLogRepositoryTest','NotificationDatabaseIntegrationTest','PostServiceJpaIntegrationTest']: kind='integration'; note='Mixed persistence and HTTP cases retained together; primary scope database integration.'
                if stem in ['MessagingStorageRefactorTest','NotificationStorageRefactorTest']: kind='integration'; note='Mixed isolated behavior and offline Hibernate contracts retained together; no JDBC required.'
                new=stem
                if stem=='MessagingStorageRefactorTest': new='MessagingContentObjectContractTest'
                if stem=='NotificationStorageRefactorTest': new='NotificationStorageContractTest'
                if kind=='integration' or (kind=='api' and mysql): new=re.sub(r'(?:IntegrationTest|DatabaseTest|Tests|Test)$','',new)+'IT'
                if stem=='TravelPlannerApplicationTests': mod='application'; new='TravelPlannerApplicationIT'
                if stem=='AuthSecurityUnitTest': new='AuthSecurityTest'
                if stem=='ManualSmtpSmokeTest': mod='email'; new='ManualSmtpSmokeIT'; note='Explicit manual-smtp opt-in; body/early-return unchanged, quality improvement deferred to 2.3.'
            dest=f'{JROOT}/{kind}/{mod}/{new}.java'; newpkg=f'{PKG}.{kind}.{mod}'
            moves.append(dict(old=old,new=dest,old_name=stem,new_name=new,old_package=oldpkg,new_package=newpkg,kind=kind,module=mod,note=note,declarations=f['declarations'],mysql='mysql-integration' in f['tags']))
        else:
            types={c['true_type'] for c in f['cases']}; kind='widget' if 'widget' in types else 'integration' if 'integration' in types else 'unit'
            mod={'notifications':'notification','places':'place','users':'user','posts':'community','comments':'community','moderation':'admin','platform':'application','schema':'database'}.get(f['cases'][0]['module'],f['cases'][0]['module'])
            mod={'day_picker_test':'itinerary','share_bottom_sheet_widget_test':'messaging','social_ui_sync_test':'social','filter_bottom_sheet_test':'itinerary','google_sign_in_test':'auth','image_upload_test':'media','map_api_key_test':'map','map_smoke_test':'map','map_view_test':'map','web_map_api_key_test':'map','login_flow_integration_test':'auth','widget_test':'auth'}.get(stem,mod)
            if stem.startswith('admin_'): mod='admin'
            if 'audit_log' in stem: mod='admin'
            if 'phase_6a' in stem: mod='itinerary'
            new=next((c['new_name'].removesuffix('.dart') for c in f['cases']),stem)
            if stem=='login_flow_integration_test':new='admin_login_flow_test'
            if len(types)>1: note='Mixed unit/widget cases kept intact with their shared setup/fakes; widget is the containing execution layer.'
            app=old.split('/')[1]; dest=f'frontend/{app}/test/{kind}/{mod}/{new}.dart'
            moves.append(dict(old=old,new=dest,old_name=stem,new_name=new,kind=app,module=mod,note=note,declarations=f['declarations'],mysql=False))
    assert len({m['new'] for m in moves})==len(moves),'Destination collision'
    for f in INV['files']:
        if sha(text(APP/f['path']).replace('\r\n','\n'))!=sha(original(f['path'])) and f['path'].endswith(('.java','.dart')): raise RuntimeError('Source differs from tracked baseline: '+f['path'])
        if hashlib.sha256((APP/f['path']).read_bytes()).hexdigest()!=f['sha256']: raise RuntimeError('Source differs from 2.1 inventory: '+f['path'])
    state=dict(head=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip(),moves=moves,completed=[],description_changes=[])
    (OUT/'logs/mapping.json').write_text(json.dumps(state,ensure_ascii=False,indent=2),encoding='utf8')
    print(json.dumps(dict(files=len(moves),groups={g:sum(m['kind']==g for m in moves) for g in ['unit','integration','api','support','web','mobile']})))
def strip_phase(s):
    # Only human test/group/display names and comments; never fixture strings.
    t=re.sub(r'(?i)\b(?:refactor\s+)?phase\s*\d+[a-z]?(?:\.\d+)*\s*[-–:.]?\s*','',s)
    t=re.sub(r'^\d+\.\s*','',t)
    t=re.sub(r'\s*\(&\s*\d+-Step Refactor\)','',t,flags=re.I)
    return t.strip()
def rename_descriptions(s,is_java,changes,path):
    pat=r'(@DisplayName\(\s*)("(?:\\.|[^"\\])*")' if is_java else r'''(\b(?:group|test|testWidgets)\(\s*)(['"])([^'"\n]*)(\2)'''
    def sub(m):
        old=m.group(2)[1:-1] if is_java else m.group(3)
        new=strip_phase(old)
        if old==new:return m.group()
        changes.append(dict(path=path,before=old,after=new))
        return m.group(1)+'"'+new+'"' if is_java else m.group(1)+m.group(2)+new+m.group(4)
    return re.sub(pat,sub,s)
def write_group(group):
    state=json.loads(text(OUT/'logs/mapping.json'))
    completed=state['completed']+([group] if group not in state['completed'] else []); moves=state['moves']; current={m['old']:m['new'] if m['kind'] in completed else m['old'] for m in moves}
    aliases={m['old_name']:m['new_name'] if m['kind'] in completed else m['old_name'] for m in moves if m['old'].endswith('.java')}
    fqns={m['old_package']+'.'+m['old_name']:(m['new_package']+'.'+m['new_name'] if m['kind'] in completed else m['old_package']+'.'+m['old_name']) for m in moves if m['old'].endswith('.java')}
    java_moves=[m for m in moves if m['old'].endswith('.java')]
    changes=[c for c in state['description_changes'] if c['path'].endswith('.java')] if group in ['web','mobile'] else []
    for m in moves:
        # During Java phases Dart sources stay untouched; after each group imports stay compilable.
        if m['kind'] in ['web','mobile'] and m['kind'] not in completed: continue
        if group in ['web','mobile'] and m['old'].endswith('.java'): continue
        old=APP/m['old']; dest=APP/current[m['old']]; oldcurrent=APP/(m['new'] if m['kind'] in state['completed'] else m['old'])
        s=original(m['old'])
        if m['old'].endswith('.java'):
            package=m['new_package'] if m['kind'] in completed else m['old_package']
            s=re.sub(r'^package [\w.]+;',f'package {package};',s,count=1,flags=re.M)
            for before,after in sorted(fqns.items(),key=lambda x:-len(x[0])):
                s=re.sub(r'(?<![\w.])'+re.escape(before)+r'(?!\w)',after,s)
            for before,after in aliases.items():
                if before!=after:s=re.sub(r'\b'+before+r'\b',after,s)
            # Java test-only helpers need access across the new packages.
            if m['old_name']=='TestItineraryCategoryFixtures':
                s=s.replace('final class '+aliases[m['old_name']],'public final class '+aliases[m['old_name']]).replace('    static void ensureDefaultCategories','    public static void ensureDefaultCategories')
            if m['old_name']=='SchemaMetadataTsvWriter':
                s=s.replace('final class SchemaMetadataTsvWriter','public final class SchemaMetadataTsvWriter').replace('    static String encodeRow','    public static String encodeRow')
            if m['old_name']=='JpaDisposableSchemaRehearsalTest':
                s=s.replace('class '+aliases[m['old_name']]+' {','public class '+aliases[m['old_name']]+' {')
            if m['old_name'] in ['JpaDisposableSchemaRehearsalTest','DisposableSchemaProvisioner']:
                s=s.replace('    static class DisposableJpaConfiguration','    public static class DisposableJpaConfiguration')
            imports=[]
            # Resolve production types that used to be visible through the original package.
            olddir=APP/'backend/src/main/java'/m['old_package'].replace('.','/')
            if package!=m['old_package'] and olddir.exists():
                for prod in olddir.glob('*.java'):
                    if re.search(r'\b'+re.escape(prod.stem)+r'\b',s) and 'import '+m['old_package']+'.'+prod.stem+';' not in s: imports.append(m['old_package']+'.'+prod.stem)
            for ref in java_moves:
                name=aliases[ref['old_name']]; refpkg=ref['new_package'] if ref['kind'] in completed else ref['old_package']
                if name!=aliases[m['old_name']] and refpkg!=package and re.search(r'\b'+re.escape(name)+r'\b',s) and not re.search(r'import\s+'+re.escape(refpkg+'.'+name)+r';',s): imports.append(refpkg+'.'+name)
            # Root application was formerly accessible via same-package lookup.
            if re.search(r'\bTravelPlannerApplication\b',s) and package!=PKG and 'import '+PKG+'.TravelPlannerApplication;' not in s: imports.append(PKG+'.TravelPlannerApplication')
            if imports:s=s.replace('package '+package+';','package '+package+';\n\n'+'\n'.join('import '+i+';' for i in sorted(set(imports))),1)
            if m['old_name']=='ManualSmtpSmokeTest' and m['kind'] in completed:
                s=s.replace('public class '+aliases[m['old_name']], '@org.junit.jupiter.api.Tag("manual-smtp")\npublic class '+aliases[m['old_name']])
                s=s.replace('mvnw.cmd test -Dtest=', 'mvnw.cmd test -Pmanual-smtp -Dtest=')
            if m['kind'] in completed:
                cases=next(f['cases'] for f in INV['files'] if f['path']==m['old'])
                renames={c['name']:re.sub(r'^test(?:\d+|Case[A-Z](?:_andCase[A-Z])?)_', '',c['name']) for c in cases if re.match(r'^test(?:\d+|Case[A-Z](?:_andCase[A-Z])?)_',c['name'])}
                assert len(set(renames.values()))==len(renames)
                m['method_renames']=renames
                for before,after in renames.items(): s=re.sub(r'\b'+re.escape(before)+r'\b',after,s)
            if m['kind'] in completed:s=rename_descriptions(s,True,changes,m['old'])
        else:
            def imported(match):
                prefix,q,uri=match.group(1),match.group(2),match.group(3)
                if ':' in uri:return match.group()
                target=(APP/m['old']).parent.joinpath(uri).resolve(); rel=target.relative_to(APP).as_posix()
                mapped=APP/current.get(rel,rel)
                replacement=os.path.relpath(mapped,dest.parent).replace('\\','/')
                return prefix+q+replacement+q
            s=re.sub(r'''(\b(?:import|export|part)\s+)(['"])([^'"]+)\2''',imported,s)
            s=rename_descriptions(s,False,changes,m['old'])
        dest.parent.mkdir(parents=True,exist_ok=True)
        dest.write_text(s,encoding='utf8',newline='\n')
        if oldcurrent!=dest and oldcurrent.exists():
            assert oldcurrent.resolve().is_relative_to(APP.resolve()) and dest.resolve().is_relative_to(APP.resolve())
            oldcurrent.unlink()
    # Exact classpath references used by discovery and disposable launcher.
    for rel in ['backend/src/test/resources/META-INF/spring.factories','backend/scripts/run-disposable-tests.ps1']:
        s=original(rel)
        for before,after in fqns.items():s=s.replace(before,after)
        (APP/rel).write_text(s,encoding='utf8',newline='\n')
    state['completed']=completed; state['description_changes']=changes
    (OUT/'logs/mapping.json').write_text(json.dumps(state,ensure_ascii=False,indent=2),encoding='utf8')
    print('Moved group '+group+'; namespace references refreshed.')
if __name__=='__main__':
    if sys.argv[1]=='plan': make_plan()
    else: write_group(sys.argv[1])
