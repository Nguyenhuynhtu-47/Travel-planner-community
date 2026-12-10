import pathlib, subprocess, os, re, json, time, concurrent.futures, hashlib
ROOT=pathlib.Path('D:/TLCN/Travel_Planner'); APP=ROOT/'Travel_Planner'; OUT=pathlib.Path(__file__).parent
def redact(s):
    s=re.sub(r'eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+','[JWT REDACTED]',s)
    s=re.sub(r'(?i)((?:password|secret|api[_-]?key|access[_-]?token|authorization)\s*[=:]\s*)[^\s,;]+',r'\1[REDACTED]',s)
    s=re.sub(r'AIza[\w-]+','[KEY REDACTED]',s)
    return s
def run(name,cmd,cwd):
    env=os.environ.copy()
    removed=[]
    for k in list(env):
        if re.search(r'SPRING_MAIL_|TEST_RECIPIENT|GOOGLE_APPLICATION_CREDENTIALS|FCM_|FIREBASE_|API_KEY|API_SECRET|DB_TEST_|SPRING_DATASOURCE_|DB_PASSWORD|DB_USERNAME|JWT_SECRET',k,re.I):
            removed.append(k); env.pop(k)
    start=time.time()
    try:
        p=subprocess.run(cmd,cwd=cwd,env=env,shell=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=1800)
        output=p.stdout.decode('utf-8',errors='replace'); code=p.returncode
    except Exception as e: output=str(e); code=-1
    (OUT/'logs'/f'{name}.log').write_text(redact(output),encoding='utf-8')
    result=dict(name=name,command=cmd,cwd=str(cwd),exit_code=code,seconds=round(time.time()-start,2),removed_environment_names=removed)
    (OUT/'logs'/f'{name}.json').write_text(json.dumps(result,indent=2),encoding='utf-8')
    print(json.dumps(result),flush=True)
    return result
if __name__=='__main__':
    tracked=subprocess.check_output(['git','ls-files'],cwd=ROOT,text=True).splitlines()
    hashes={p:hashlib.sha256((ROOT/p).read_bytes()).hexdigest() for p in tracked if (ROOT/p).is_file()}
    (OUT/'logs'/'tracked-before.json').write_text(json.dumps(hashes,indent=2))
    run('versions','java -version & .\\mvnw.cmd -version & D:\\Flutter_SDK\\flutter\\bin\\flutter.bat --version',APP/'backend')
    run('docker','docker info --format "{{.ServerVersion}}"',ROOT)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        jobs=[pool.submit(run,'backend-tests','.\\mvnw.cmd -B test -Dsurefire.reportsDirectory='+str(OUT/'logs'/'surefire'),APP/'backend')]
        for app in ['mobile','web']:
            def flutter_suite(app=app):
                cwd=APP/'frontend'/app
                run(app+'-analyze','D:\\Flutter_SDK\\flutter\\bin\\flutter.bat analyze --no-pub',cwd)
                run(app+'-tests','D:\\Flutter_SDK\\flutter\\bin\\flutter.bat test --no-pub --coverage --reporter json',cwd)
                run(app+'-build','D:\\Flutter_SDK\\flutter\\bin\\flutter.bat build '+('apk' if app=='mobile' else 'web')+' --release --no-pub',cwd)
            jobs.append(pool.submit(flutter_suite))
        for j in jobs: j.result()
