"""Compact, credential-redacted execution evidence. Use python -B."""
import os,sys,re,json,pathlib,subprocess,time,xml.etree.ElementTree as ET
ROOT=pathlib.Path('D:/TLCN/Travel_Planner'); APP=ROOT/'Travel_Planner'; OUT=pathlib.Path(__file__).resolve().parent
def redact(s):
    s=re.sub(r'eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+','[JWT REDACTED]',s)
    s=re.sub(r'(?i)((?:password|secret|api[_-]?key|access[_-]?token|authorization)\s*[=:]\s*)[^\s,;]+',r'\1[REDACTED]',s)
    return re.sub(r'AIza[\w-]+','[KEY REDACTED]',s)
def run(name,cwd,command):
    env=os.environ.copy(); env['PYTHONDONTWRITEBYTECODE']='1'
    for k in list(env):
        if re.search(r'SPRING_MAIL_|TEST_RECIPIENT|GOOGLE_APPLICATION_CREDENTIALS|FCM_|FIREBASE_|API_KEY|API_SECRET|DB_TEST_|SPRING_DATASOURCE_|DB_PASSWORD|DB_USERNAME|JWT_SECRET',k,re.I):env.pop(k)
    start=time.time()
    p=subprocess.run(command,shell=True,cwd=APP/cwd,env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=1800)
    output=redact(p.stdout.decode('utf8',errors='replace'))
    (OUT/'logs'/f'{name}.log').write_text(output,encoding='utf8')
    result=dict(command=command,cwd=cwd,exit_code=p.returncode,seconds=round(time.time()-start,2))
    # Source-indexed runtime cases retained in one compact file, not 100+ XML copies.
    if 'mvnw' in command and 'test' in command and 'test-compile' not in command:
        cases=[]
        folder=APP/'backend/target'/('structure-'+name)
        for xml in folder.glob('TEST-*.xml'):
            for c in ET.parse(xml).findall('.//testcase'):
                outcome='failed' if c.find('failure') is not None else 'error' if c.find('error') is not None else 'skipped' if c.find('skipped') is not None else 'passed'
                cases.append(dict(classname=c.get('classname'),source_class=xml.name.removeprefix('TEST-').removesuffix('.xml').split('.')[-1],name=c.get('name'),status=outcome))
        result['cases']=cases
    if 'flutter' in command and 'test ' in command:
        tests={}; done={}; suites={}
        for line in output.splitlines():
            try:e=json.loads(line)
            except ValueError:continue
            if e.get('type')=='suite':suites[e['suite']['id']]=e['suite']['path']
            if e.get('type')=='testStart':tests[e['test']['id']]=e['test']
            if e.get('type')=='testDone':done[e['testID']]=e
        cases=[]
        for tid,t in tests.items():
            d=done.get(tid,{})
            if d.get('hidden') or t['name'].startswith('loading ') or t['name'] in ['(setUpAll)','(tearDownAll)']:continue
            cases.append(dict(name=t['name'],path=suites.get(t['suiteID']),line=t.get('root_line',t.get('line')),status='skipped' if d.get('skipped') else d.get('result','not executed')))
        result['cases']=cases
    file=OUT/'logs/results.json'; results=json.loads(file.read_text(encoding='utf8')) if file.exists() else {}
    results[name]=result; file.write_text(json.dumps(results,indent=2,ensure_ascii=False),encoding='utf8')
    print(json.dumps(dict(name=name,exit_code=result['exit_code'],seconds=result['seconds'],cases=len(result.get('cases',[])))))
    print('\n'.join(output.splitlines()[-12:]))
if __name__=='__main__':run(sys.argv[1],sys.argv[2],sys.argv[3])
