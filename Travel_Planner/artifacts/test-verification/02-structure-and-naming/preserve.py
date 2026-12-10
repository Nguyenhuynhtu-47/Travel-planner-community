"""Validate complete source token preservation, not only assertion counts."""
import json,re,hashlib,sys,pathlib
from reorganize import OUT,APP,INV,original,text,PKG
def tokens(s):
    # Keep string contents exactly (including SQL/text block fixtures), skip only comments/spacing.
    pattern=r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|\x27(?:\\.|[^\x27\\])*\x27|//[^\n]*|/\*[\s\S]*?\*/|[A-Za-z_$][\w$]*|\d+(?:\.\d+)?|[^\s]'
    return [m.group() for m in re.finditer(pattern,s) if not m.group().startswith(('//','/*'))]
def check():
    state=json.loads(text(OUT/'logs/mapping.json')); complete=state['completed']; result=[]
    for m in state['moves']:
        current=m['new'] if m['kind'] in complete else m['old']; after=text(APP/current).replace('\r\n','\n'); before=original(m['old'])
        for ref in state['moves']:
            if 'new_package' in ref and ref['kind'] in complete:
                after=after.replace(ref['new_package']+'.'+ref['new_name'],ref['old_package']+'.'+ref['old_name'])
        for ref in state['moves']:
            if 'new_package' in ref and ref['kind'] in complete and ref['new_name']!=ref['old_name']:
                after=re.sub(r'\b'+re.escape(ref['new_name'])+r'\b',ref['old_name'],after)
        for change in state['description_changes']:
            if change['path']==m['old']:
                # Restore only quoted descriptions, not substrings of data literals.
                for q in ['"',"'"]:
                    after=after.replace(q+change['after']+q,q+change['before']+q)
        for before_name,after_name in m.get('method_renames',{}).items():
            after=re.sub(r'\b'+re.escape(after_name)+r'\b',before_name,after)
        after=re.sub(r'@org\.junit\.jupiter\.api\.Tag\("manual-smtp"\)\s*','',after)
        def normalize(s):
            s=re.sub(r'^(?:package|import|export|part)\s+[^;]+;','',s,flags=re.M)
            # Access widened only for test helper/nested configuration references across packages.
            s=re.sub(r'\bpublic\s+','',s)
            return tokens(s)
        a,b=normalize(before),normalize(after)
        same=a==b
        if not same:
            pos=next((i for i,(x,y) in enumerate(zip(a,b)) if x!=y),min(len(a),len(b)))
            print('DIFFERENCE',m['old'],pos,a[max(0,pos-5):pos+8],b[max(0,pos-5):pos+8])
        result.append(dict(old=m['old'],new=current,declarations=m['declarations'],tokens_before=len(a),tokens_after=len(b),before_sha256=hashlib.sha256(json.dumps(a,ensure_ascii=False).encode()).hexdigest(),after_sha256=hashlib.sha256(json.dumps(b,ensure_ascii=False).encode()).hexdigest(),preserved=same))
    (OUT/'logs/preservation.json').write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf8')
    print(json.dumps(dict(files=len(result),preserved=sum(r['preserved'] for r in result),groups=complete)))
    if not all(r['preserved'] for r in result):sys.exit(1)
if __name__=='__main__':check()
