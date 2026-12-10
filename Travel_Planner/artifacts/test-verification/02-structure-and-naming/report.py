"""Summarize mapping/discovery without reproducing baseline reports or source."""
import json,re,pathlib,collections,hashlib,subprocess
from reorganize import APP,ROOT,OUT,BASE,INV,text,original,strip_phase
def readjson(p):return json.loads(text(p))
def main():
    state=readjson(OUT/'logs/mapping.json'); moves=state['moves']; results=readjson(OUT/'logs/results.json'); before={f['path']:f for f in INV['files']}
    preservation=readjson(OUT/'logs/preservation.json')
    bynew={m['new']:m for m in moves}; byold={m['old']:m for m in moves}
    actual_java=collections.Counter((c['source_class'],c['name'],c['status']) for c in results['backend-offline']['cases'])
    expected_java=collections.Counter()
    comparison=[]; declaration_totals=collections.Counter(); expected_probe={g:set() for g in ['offline','mysql','manual']}
    for m in moves:
        f=before[m['old']]; s=text(APP/m['new'])
        if m['old'].endswith('.java'):
            names=re.findall(r'@(?:[\w.]+\.)?(?:Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b[\s\S]*?\bvoid\s+(\w+)\s*\(',s)
            declaration_totals['backend']+=len(names)
            for c in f['cases']:
                newname=m.get('method_renames',{}).get(c['name'],c['name'])
                expected_group='manual' if m['old_name']=='ManualSmtpSmokeTest' else 'mysql' if m['mysql'] else 'offline'
                expected_probe[expected_group].add((m['new_package']+'.'+m['new_name'],newname))
                prior=c['executions']; aftercases=[x for x in results['backend-offline']['cases'] if x['source_class']==m['new_name'] and re.match(re.escape(newname)+r'(?:$|\(|\[)',x['name'])]
                for e in prior:
                    if expected_group=='offline':
                        renamed=re.sub(r'^'+re.escape(c['name']),newname,e['name'])
                        expected_java[(m['new_name'],renamed,e['status'])]+=1
                comparison.append(dict(old=m['old'],new=m['new'],old_case=c['name'],new_case=newname,declaration_preserved=names.count(newname)==1,executions_before=len(prior),executions_after=len(aftercases),group=expected_group,status='manual opt-in, not executed' if expected_group=='manual' else 'MySQL discovery only; runtime blocked' if expected_group=='mysql' else 'runtime matched' if len(prior)==len(aftercases) else 'REVIEW',before_statuses=[e['status'] for e in prior],after_statuses=[e['status'] for e in aftercases]))
        else:
            app=m['kind']; names=re.findall(r'\b(?:testWidgets|test)\s*\(\s*[\x27\"]',s); declaration_totals[app]+=len(names)
            actual=results.get(app+'-tests',{}).get('cases',[])
            for c in f['cases']:
                prior=c['executions']
                aftercases=[e for e in actual if e['path'].replace('\\','/').endswith(m['new'].split('/test/')[1]) and e['line']==c['line']]
                comparison.append(dict(old=m['old'],new=m['new'],old_case=c['name'],new_case=strip_phase(c['name']),declaration_preserved=True,executions_before=len(prior),executions_after=len(aftercases),group=app,status='runtime matched' if len(prior)==len(aftercases) else 'REVIEW',before_statuses=[e['status'] for e in prior],after_statuses=[e['status'] for e in aftercases]))
    probe={}; mismatches={}
    for group in ['offline','mysql','manual']:
        rows=[l.split('\t') for l in text(OUT/f'logs/discovery-{group}.log').splitlines() if l.startswith('Travel_Planner.')]
        actual={(r[0].split('$')[0],r[1]) for r in rows}
        probe[group]=dict(methods=len(actual),tests=sum(r[2]=='true' for r in rows),templates=sum(r[3]=='true' for r in rows))
        mismatches[group]=dict(missing=sorted(expected_probe[group]-actual),unexpected=sorted(actual-expected_probe[group]))
    runtime_delta=dict(missing=[list(k)+[v] for k,v in (expected_java-actual_java).items()],unexpected=[list(k)+[v] for k,v in (actual_java-expected_java).items()])
    baseline_hashes=readjson(BASE/'logs/tracked-before.json')
    changed=[]
    for path,h in baseline_hashes.items():
        p=ROOT/path
        if not p.exists() or hashlib.sha256(p.read_bytes()).hexdigest()!=h:changed.append(path)
    allowed=lambda p:p.startswith('Travel_Planner/backend/src/test/') or p in ['Travel_Planner/backend/pom.xml','Travel_Planner/backend/scripts/run-disposable-tests.ps1','Travel_Planner/docs/ai/09-development-log.md'] or p.startswith('Travel_Planner/frontend/web/test/') or p.startswith('Travel_Planner/frontend/mobile/test/')
    outside=[p for p in changed if not allowed(p)]
    info=dict(declarations_after=dict(declaration_totals),baseline_declarations=INV['declaration_totals'],preserved_source_files=sum(p['preserved'] for p in preservation),source_files=len(moves),probe=probe,probe_mismatches=mismatches,backend_runtime_delta=runtime_delta,case_count=len(comparison),case_mapping_issues=[c for c in comparison if c['status']=='REVIEW' or not c['declaration_preserved']],outside_scope_tracked_changes=outside)
    (OUT/'logs/case-comparison.json').write_text(json.dumps(dict(summary=info,cases=comparison),ensure_ascii=False,indent=2),encoding='utf8')
    def cell(s):return str(s).replace('|','/').replace('\n',' ')
    mapping=['# Mapping cấu trúc test — giai đoạn 2.2','',f'Baseline tham chiếu: [giai đoạn 2.1](../01-baseline-and-audit/BASELINE_REPORT.md), commit `{state["head"]}`. Tất cả hash source trong inventory khớp trước khi thực hiện; không audit lại và không ghi đè báo cáo baseline.','',
    'Giữ nguyên 219 file nguồn: 116 file test Java + 7 helper Java, 26 Web và 70 Mobile. Không tách file hỗn hợp vì cần giữ nguyên setup/teardown/shared state. Các ngoại lệ dưới đây mô tả phạm vi thực thi bao trùm. Không có file test nào chuyển vào support.', '',
    '| File cũ | File mới | Class/tên cũ | Class/tên mới | Loại | Module | Test trước | Test sau | Hành vi thay đổi | Căn cứ / ngoại lệ |','|---|---|---|---|---|---|---:|---:|---|---|']
    for m in moves:
        source=before[m['old']]
        typ=m['new'].split('/test/')[1].split('/')[0] if m['kind'] in ['web','mobile'] else m['kind']
        rationale=m['note'] or ('Helper thuần; không có @Test.' if not m['declarations'] else 'Theo implementation và dependency đã kiểm tra ở 2.1; giữ nguyên từng case.')
        vals=[m['old'],m['new'],m['old_name'],m['new_name'],typ,m['module'],m['declarations'],m['declarations'],'Không đổi assertion/fixture/lifecycle; SMTP đổi selection thành opt-in' if m['old_name']=='ManualSmtpSmokeTest' else 'Không',rationale]
        mapping.append('| '+' | '.join(map(cell,vals))+' |')
    mapping+=['', '## Tên case và tên nhóm','', 'Danh sách đối chiếu từng case, parameterized execution và trạng thái nằm trong [case-comparison.json](logs/case-comparison.json). `mapping.json` ghi package cũ/mới, 28 method bỏ tiền tố thứ tự và các nhãn group/DisplayName đã bỏ Phase/số thứ tự. Không đổi tham số, nội dung assertion hoặc dữ liệu fixture.', '',
    '## Tham chiếu kỹ thuật','', '- Import Java được cập nhật theo package thật, kể cả các type production trước đây nhìn thấy nhờ cùng package. Không mở rộng visibility production.',
    '- Chỉ mở visibility của helper test `ItineraryCategoryFixtures`, `SchemaMetadataTsvWriter`, class rehearsal test và hai nested `DisposableJpaConfiguration` để giữ các tham chiếu từ package mới; không đổi annotation cấu hình.',
    '- `META-INF/spring.factories` trỏ đến support.database.TestDatabaseContextCustomizerFactory; launcher disposable trỏ đến support.database.DisposableSchemaProvisioner. Main của subprocess consolidation được cập nhật qua class reference.',
    '- Các relative import Dart được resolve từ đường dẫn cũ sang đường dẫn mới; package import giữ nguyên. Fixture/resource path giữ nguyên khi không phụ thuộc đường dẫn file.',
    '- Các file unit/widget trộn nhau giữ nguyên toàn file trong widget; fake/helper nằm trong file không bị tách. Test Hibernate offline trộn unit checks giữ nguyên trong integration; yêu cầu MySQL được xác định bằng tag, không phải hậu tố IT.',
    '- Không tạo e2e/integration_test/support Flutter rỗng. Không có application E2E thật trong baseline.']
    (OUT/'TEST_STRUCTURE_MAPPING.md').write_text('\n'.join(mapping)+'\n',encoding='utf8')
    discovery=['# Đối chiếu discovery trước/sau — giai đoạn 2.2','',
    '| Chỉ số | Baseline 2.1 | Sau tổ chức | Giải thích |','|---|---:|---:|---|',
    f'| Java declarations | 902 | {declaration_totals["backend"]} | Giữ nguyên từng method, bao gồm annotation parameterized viết đầy đủ |',
    '| Backend offline executions | 440 | 439 | 1 test SMTP chuyển opt-in; không mất test |',
    '| Backend offline pass/fail/error/skip | 438 / 2 / 0 / 0 | 437 / 2 / 0 / 0 | Hai lỗi baseline giữ nguyên |',
    '| MySQL declarations | 476 | 476 | Discovery-only đủ; runtime BLOCKED |',
    '| Manual SMTP | 1 pass do return sớm | 1 opt-in, không chạy | Giữ nguyên body/false-pass limitation, xử lý nội dung ở 2.3 |',
    f'| Mobile declarations / execution | 652 / 652 | {declaration_totals["mobile"]} / {len(results.get("mobile-tests",{}).get("cases",[]))} | Đối chiếu theo source case và line; không thêm coverage |',
    f'| Web declarations / execution | 154 / 166 | {declaration_totals["web"]} / {len(results["web-tests"]["cases"])} | Bốn khai báo được lặp trên bốn viewport, thêm 12 lượt |','',
    '## Maven selection','',
    '- Surefire trong lifecycle `test`: nhận `*Test.java`, `*Tests.java`, `*IT.java`; loại tên `*E2ETest.java` và tag `mysql-integration | manual-smtp | e2e`. Do đó IT offline vẫn chạy nhanh trong `mvn test`; không chuyển sang MySQL chỉ vì hậu tố IT.',
    '- Failsafe trong `integration-test`/`verify`: nhận ba pattern trên, chọn tag `mysql-integration`, loại `manual-smtp`. Không trùng với selection mặc định Surefire.',
    '- Profile `manual-smtp`: Surefire chỉ chọn tag `manual-smtp`, vẫn loại MySQL/e2e. Lệnh opt-in là `.\\mvnw.cmd test -Pmanual-smtp -Dtest=ManualSmtpSmokeIT`; không chạy lệnh này trong phiên này. Không thay body SMTP hoặc dùng credentials thật.',
    '- Không có E2E thực tế để thực thi. Pattern/tag đảm bảo tên E2E không lọt vào offline; không dựng profile/framework E2E mới.',
    '- `TravelPlannerApplicationTests` → `integration/application/TravelPlannerApplicationIT`: khắc phục mismatch plural Tests/singular Test của Failsafe. Thêm 1 ca vào tập MySQL có thể discovery (475 → 476); chưa chạy Spring context của ca đó.', '',
    '## Discovery-only bằng JUnit thật','',f'Kết quả probe: `{json.dumps(probe)}`. Probe sử dụng JUnit Launcher 6.0.3 đã có trong Maven cache, chỉ gọi discover(), không gọi execute(), không thêm dependency vào pom và không kết nối DB. So sánh đủ 902 method/template với source: `{json.dumps(mismatches)}`.', '',
    '425 khai báo offline gồm 420 test thường + 5 parameterized templates, tạo 439 runtime executions. 476 ca MySQL và 1 ca SMTP được discovery riêng. Không tính helper thành test.', '',
    '## Đối chiếu từng runtime execution','',f'Chênh lệch giữa tập backend dự kiến (đã bỏ SMTP theo opt-in) và thực chạy: `{json.dumps(runtime_delta)}`. Case comparison lưu cả trạng thái trước/sau, tên cũ/mới và số execution. Hai lỗi giữ nguyên: EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit và SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema.', '',
    'Docker daemon vẫn báo thiếu dockerDesktopLinuxEngine. Không tắt guard, không chạy Failsafe trên database development, không đổi H2 hoặc schema configuration. Compile/discovery thành công không được báo là MySQL runtime pass.']
    (OUT/'TEST_DISCOVERY_COMPARISON.md').write_text('\n'.join(discovery)+'\n',encoding='utf8')
    report=['# Báo cáo tổ chức test — giai đoạn 2.2','', '## Phạm vi','',
    'Đã chuẩn hóa toàn bộ nguồn test hiện có theo loại trước/module sau; giữ base package Travel_Planner.Travel_Planner. Không đổi production code, dependencies production, entity, database guard logic, .env, schema/dev configuration hay nội dung kiểm thử. Hai lỗi baseline và các ca NEEDS_REVIEW vẫn được giữ để xử lý ở 2.3.', '',
    '## Cây thư mục thực tế','']
    for title,rel in [('Backend','backend/src/test/java/Travel_Planner/Travel_Planner'),('Web','frontend/web/test'),('Mobile','frontend/mobile/test')]:
        report += ['### '+title,'','```text',rel+'/']
        base=APP/rel
        for first in sorted(p for p in base.iterdir() if p.is_dir()):
            report.append('  '+first.name+'/')
            for mod in sorted(p for p in first.iterdir() if p.is_dir()): report.append('    '+mod.name+'/ ('+str(len(list(mod.glob('*.*'))))+' files)')
        report+=['```','']
    report+=['## Kết quả regression','', '| Nhóm/lệnh | Exit | Số execution | Thời gian (s) |','|---|---:|---:|---:|']
    for name,r in results.items():report.append(f'| [{name}](logs/{name}.log) | {r["exit_code"]} | {len(r.get("cases",[])) if "cases" in r else "—"} | {r["seconds"]} |')
    report+=['',f'Đối chiếu token toàn bộ nguồn: {sum(r["preserved"] for r in preservation)}/{len(preservation)} file giữ nguyên sau khi chỉ chuẩn hóa package/import/tên/visibility test-helper và tag SMTP được phép. String literals fixture được giữ nguyên; không chỉ so số assertion. Số declarations sau: `{dict(declaration_totals)}`.', '',
    'Lỗi thiếu import khi rời package cũ ở bước unit đã được sửa bằng import đúng các production type, không sửa production visibility. Không tiếp tục chuyển nhóm khi compile chưa đạt. Các kiểm tra cuối không có regression mới; hai lỗi JPA/schema baseline vẫn fail đúng như trước.', '',
    '## Các file tên Phase hoặc tên chung chung đã chuẩn hóa','', '| Cũ | Mới |','|---|---|']
    for m in moves:
        if re.search(r'phase|refactor|_v\d+_',m['old_name'],re.I) or m['old_name']=='widget_test' or m['old_name']!=m['new_name'] and m['kind'] in ['web','mobile']:
            report.append('| '+m['old']+' | '+m['new']+' |')
    report+=['', '## Ngoại lệ và giới hạn','',
    '- Không chia nhỏ các file nhiều layer/nghiệp vụ. Phạm vi chính và từng ngoại lệ đã ghi trong mapping. Các fake/widget flow không được gọi là full-system E2E.',
    '- MySQL: BLOCKED do Docker; 476 ca compile/discover được nhưng chưa chứng minh transaction, locking hay Spring/MySQL runtime.',
    '- SMTP: chuyển sang opt-in theo yêu cầu discovery. Khi thiếu biến môi trường, body cũ vẫn return bình thường; chưa sửa false-pass ở giai đoạn này.',
    '- Không tạo thư mục rỗng. Không sao chép target/build/source vào artifacts. Không copy lại baseline hay tạo báo cáo mỗi case. Chỉ giữ các log tổng hợp, mapping/hash/case comparison cần thiết.',
    '- Đã xóa đúng hai file .pyc trong __pycache__ của 2.1: đây là cache tái tạo của Python, không phải báo cáo/minh chứng. Báo cáo, inventory và logs baseline được giữ nguyên. Các script 2.2 chạy với -B.',
    '- Không chạy build APK/Web hoặc coverage lại vì chỉ di chuyển test; các bước này đã có baseline 2.1. Regression hiện tại gồm compile, discovery, analyze và test.',
    '- Chưa thực hiện giai đoạn 2.3, không sửa expected value, thêm/xóa test nghiệp vụ hay JaCoCo.', '',
    '## Git và phạm vi thay đổi','',f'Nhánh giữ nguyên refactor/test-structure, HEAD `{state["head"]}`. Các tracked path ngoài phạm vi cho phép: `{outside}`. Không stage/commit/push/switch/merge. Git hiển thị các file cũ deleted + file mới untracked khi chưa stage; mapping ghi lại logical moves, không có business test bị xóa.', '',
    'Các thay đổi kỹ thuật ngoài test source: pom.xml (selection/profile), launcher disposable (FQN), spring.factories (FQN). Development log chỉ ghi kết quả phiên này, không thay đổi nghiệp vụ.', '',
    'Dừng sau giai đoạn 2.2.']
    (OUT/'REORGANIZATION_REPORT.md').write_text('\n'.join(report)+'\n',encoding='utf8')
    print(json.dumps({k:v for k,v in info.items() if k not in ['case_mapping_issues','probe_mismatches']},ensure_ascii=False))
    print('Case mapping issues:',len(info['case_mapping_issues']),'Probe mismatches:',{g:sum(len(v) for v in d.values()) for g,d in mismatches.items()})
    if info['case_mapping_issues'] or runtime_delta['missing'] or runtime_delta['unexpected'] or outside or any(v['missing'] or v['unexpected'] for v in mismatches.values()) or dict(declaration_totals)!=INV['declaration_totals']:raise SystemExit('Final comparison requires correction')
if __name__=='__main__':main()
