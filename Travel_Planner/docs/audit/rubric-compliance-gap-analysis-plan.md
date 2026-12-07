# Phân tích khoảng cách đáp ứng rubric — Travel Planner

> Báo cáo audit chỉ đánh giá bằng chứng nhìn thấy trong repository và các kiểm tra được ghi rõ dưới đây. **Không phải điểm chính thức của hội đồng, không xác nhận đồ án đủ điều kiện bảo vệ và không thay thế xác nhận của giảng viên.**

## 1. Thông tin audit

- **Ngày:** 07/12/2026 (giờ địa phương, UTC+07).
- **Rubric:** [Rubric_Do_An_Mon_Hoc_CNPM_v2.docx](file:///C:/Users/ACER/.gemini/antigravity/brain/17cf8d33-1bc2-4681-85a6-25409f159665/.user_uploaded/media_1796636570603_1090d499.docx), đã mở và đọc được nội dung. Tổng trọng số 100 điểm; có G1–G10 và checklist 12 hồ sơ.
- **Repository:** thư mục dự án thực tế là `Travel_Planner/` bên trong workspace `Travel-planner-community`.
- **Git:** nhánh `develop`, `HEAD` tại `a03052a38cd0a1bdf912556c7b4d7ee4ab9781ea` (`feat(backend): finalize JPA-only schema management`, 07/12/2026). Tại lúc audit có thay đổi/untracked có sẵn trong working tree; không stage, commit, push, tạo branch hay sửa mã nguồn. Không diễn giải chúng là minh chứng đã nộp cho hội đồng.
- **Phạm vi đã xem:** `AGENTS.md`; `docs/ai/00–10`, `12-project-status-and-next-steps.md`, đặc tả chức năng, README; backend Spring Boot, Flutter Mobile, Flutter Web/Admin, test, hồ sơ audit/verification/weekly report, cấu hình build/CI được theo dõi bởi Git.
- **Hồ sơ chính đã đọc:** [đặc tả chức năng](../requirements/Travel_Planner_Function_Specification.md), [development log](../ai/09-development-log.md), [báo cáo tiến độ tuần 01–06/12](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md), [backend test isolation](../database/backend-test-database-isolation.md), [JPA-only implementation report](../database/jpa/jpa-only-migration-implementation-report.md).
- **Kiểm tra thực hiện:** `frontend/mobile`: `flutter analyze --no-pub` thành công, không có issue; `flutter test --no-pub` kết thúc exit 1 với 583 pass / 69 fail (652 tổng). `frontend/web`: `flutter analyze --no-pub` kết thúc exit 1 với 1 warning `unused_local_variable` tại `lib/features/layout/presentation/widgets/admin_header.dart:30`; `flutter test --no-pub` kết thúc exit 1 với 148 pass / 18 fail (166 tổng). Trong log Web có request tile CARTO HTTP 400 và test assertion failures; không quy toàn bộ failure cho lỗi môi trường. `backend`: `mvnw.cmd test-compile` thành công (BUILD SUCCESS; mã nguồn hiện hành không cần biên dịch lại). Đã chạy từ đúng thư mục module; không sửa source.
- **Backend tests:** không chạy lại suite DB-backed trong audit này để tránh tạo/xóa container hoặc tương tác database. Báo cáo dự án ngày 07/12 ghi nhận hai lần chạy harness disposable MySQL độc lập, mỗi lần 861 test, 0 failure/error/skipped; đây là bằng chứng báo cáo gần ngày audit, không phải CI và không phải lần chạy do audit này khởi tạo. Xem [báo cáo isolation](../database/backend-test-database-isolation.md).
- **Không thể xác minh từ repo/local:** quyền truy cập repo của hội đồng; trạng thái GitHub Actions/CI từ xa; staging/production URL và deployment run; người dùng thật/số liệu khảo sát; hồ sơ ký với giảng viên; lịch bảo vệ; luận văn và kiểm tra trùng lặp; phản biện/vấn đáp; thiết bị thật. Không đọc/ghi giá trị `.env`, token hay credentials. Không có công cụ `gitleaks`/`trufflehog` khả dụng trong PATH; chưa có kết quả quét secret độc lập.

## 2. Tóm tắt điều hành

### Điểm làm tốt có căn cứ

- Có sản phẩm ba phần thực chất, không chỉ mockup: các controller/service API cho itinerary, hoạt động, place, tuyến đường, hồ sơ, community, thông báo, moderation; Flutter Mobile và Flutter Web/Admin có module và test riêng. Mô tả phạm vi trong [đặc tả chức năng](../requirements/Travel_Planner_Function_Specification.md) vẫn cần được chốt với cam kết Bước 3.
- Tài liệu thiết kế và quy tắc kỹ thuật khá phong phú: kiến trúc, feature specification, API/error rules trong tài liệu dự án, UI/UX, QA, workflow và development log. Backend test có hồ sơ chạy MySQL disposable an toàn và tái lập; có test source đáng kể ở cả ba phần.
- Lần kiểm tra mới của audit: Mobile analyzer sạch; backend `test-compile` thành công. Đây chỉ chứng minh static analysis/compile tại thời điểm kiểm tra, không chứng minh nghiệm thu người dùng, deployment hoặc chất lượng tổng thể.

### Gap/rủi ro lớn nhất

1. **P0 — G1/điều kiện đưa ra bảo vệ:** không thấy trong repo phiếu đăng ký, phân công, bản cam kết sản phẩm + bộ metric có chữ ký/chốt trước 50%, hay phê duyệt Bước 3. Cần xác nhận ngay với giảng viên; không suy ra đã đạt từ code/roadmap.
2. **P0 — G3/G6/G7:** chưa thấy AI Usage Log/cam kết không dùng AI; không tìm thấy pipeline CI/CD được Git theo dõi; không tìm thấy báo cáo thực nghiệm người dùng thật. Nếu thực tế đúng là không có, các giới hạn điểm/chặn G3/G6/G7 của rubric áp dụng.
3. **P1 — kiểm thử UI hiện hành:** backend có hồ sơ 861/861 disposable test gần ngày audit, nhưng đó không phải CI; Flutter Mobile full tests có 69/652 failure; Web có 18/166 failure và 1 analyzer warning. Log Web có request tile CARTO HTTP 400 nhưng cũng có assertion failures; cần phân loại, không quy hết cho môi trường. Không được thay bằng số 953/953 từ status cũ.
4. **P1 — minh chứng chất lượng và vận hành:** chưa có coverage report/module, metric duplication/lint density, secret scan, dependency/license audit, CI history, deployment URL/run/rollback/monitoring. Không thể xếp mức cao chỉ từ test count hoặc file cấu hình.
5. **P2 — hồ sơ thiết kế/nhất quán:** `docs/ai/03-api-contract.md` được nhắc như nguồn chuẩn nhưng file không tìm thấy tại vị trí được khai báo; [status/roadmap cũ](../project/status-and-next-steps.md) mang ngày audit 04/11 và test 12/11 nên có trạng thái module lỗi thời/không khớp code ngày 07/12. Một số security/architecture statement trong [architecture](../ai/01-architecture.md) cũng cần cập nhật theo implementation hiện tại.
6. **P3 — hội đồng và kết quả ngoài repository:** không thể đánh giá chất lượng trình bày/vấn đáp, luận văn/trùng lặp, khảo sát, quyền truy cập của hội đồng hay giải thưởng từ mã nguồn. Cần chuẩn bị minh chứng gốc, không tạo số liệu.

> [!WARNING]
> Hiện chưa có căn cứ để kết luận đồ án hoàn thành rubric hoặc đủ điều kiện bảo vệ. Đặc biệt, G1, G3, G6 và G7 cần xác nhận/khắc phục trước khi dựa vào bất kỳ điểm ước lượng nào.

## 3. Bảng tổng hợp rubric

Không quy đổi ra điểm. “Mức tham khảo” để trống do thiếu metric/hồ sơ gốc hoặc chờ kết quả kiểm thử; đây không phải điểm hội đồng.

| Tiêu chí | Trọng số | Trạng thái | Mức tham khảo | Bằng chứng chính | Gap lớn nhất |
|---|---:|---|---|---|---|
| TC1 — Tính thực tiễn/vấn đề | 10 | CHƯA ĐỦ BẰNG CHỨNG | — | [Đặc tả chức năng](../requirements/Travel_Planner_Function_Specification.md) mô tả mục tiêu/tác nhân/phạm vi dự kiến | Không thấy phỏng vấn/khảo sát, so sánh ≥2/3 sản phẩm, KPI cam kết Bước 3 |
| TC2.1 — Phân tích, yêu cầu, thiết kế | 10 | ĐẠT MỘT PHẦN | — | [Architecture](../ai/01-architecture.md), [functional spec](../requirements/Travel_Planner_Function_Specification.md), mã backend/frontend | Thiếu SRS/SDD hoàn chỉnh, truy vết AC, NFR định lượng, bộ sơ đồ đã đối chiếu; API contract được tham chiếu nhưng thiếu file |
| TC2.2 — Hoàn thiện sản phẩm/khối lượng | 10 | ĐẠT MỘT PHẦN | — | Code thực ba phần; README; backend test report; kiểm tra compile/analyze | Chưa có baseline Bước 3; một số suite Flutter lỗi/đang xác minh; chưa xác nhận deploy công khai/người dùng thật/demo ổn định |
| TC2.3 — Làm chủ LLM/Agentic AI | 5 | CHƯA ĐỦ BẰNG CHỨNG | — | [Agent workflow](../ai/08-agent-workflow.md) là quy định làm việc, không phải AI Usage Log | Thiếu log/cam kết đại diện, mapping phần AI hỗ trợ/sinh viên kiểm tra, vấn đáp |
| TC2.4 — Code/quality management | 10 | ĐẠT MỘT PHẦN | — | Layered source, analyzer và test; Git history; backend isolation report | Không có metric lint/1000 LOC, Blocker/Critical, duplication, secret scan, license, PR review; Web có 1 warning; reproducible clone build chưa làm |
| TC2.5 — Kiểm thử | 5 | ĐẠT MỘT PHẦN | — | Có unit/integration/widget tests; backend report 861/861 disposable run | Flutter suite đang/đã có lỗi; coverage, tự động hóa theo test case, CI pass rate/defect còn mở không có báo cáo |
| TC2.6 — CI/CD/vận hành | 5 | CHƯA ĐẠT | — | [README](../../README.md) mô tả khởi chạy local và health endpoint | Không tìm thấy pipeline file trong Git hoặc lịch sử run/deploy; chưa có URL staging/production, monitoring/rollback evidence |
| TC2.7 — Thực nghiệm người dùng | 5 | CHƯA ĐỦ BẰNG CHỨNG | — | Không tìm thấy hồ sơ thực nghiệm trong các tài liệu được khảo sát | Không có sample/task/SUS-CSAT/success rate/vòng cải tiến; G7 có nguy cơ |
| TC3 — Thuyết trình | 10 | CHƯA ĐỦ BẰNG CHỨNG | — | README cung cấp luồng chạy local; app modules hỗ trợ demo chức năng | Không có slide/script/timing rehearsal hoặc môi trường demo được xác minh |
| TC4 — Luận văn/tài liệu | 10 | CHƯA ĐỦ BẰNG CHỨNG | — | Tài liệu kỹ thuật repo phong phú | Không thấy luận văn, citation/ngoại ngữ, plagiarism report, kiểm lỗi/định dạng/hình bảng |
| TC5 — Trả lời hội đồng | 15 | CHƯA ĐỦ BẰNG CHỨNG | — | Mã nguồn/backend docs cung cấp chủ đề ôn | Không thể đánh giá năng lực vấn đáp trước buổi bảo vệ; cần tự kiểm tra theo danh sách câu hỏi §8 |
| TC6 — Kết quả nổi bật | 5 | CHƯA ĐẠT | — | Không tìm thấy minh chứng thành tích trong repo | Chưa có minh chứng bài báo/giải thưởng/đơn vị dùng/IP; nếu có ở ngoài repo cần bổ sung hồ sơ |

## 4. Đánh giá chi tiết theo từng tiêu chí

### TC1 — Tính thực tiễn và hiểu biết vấn đề (10)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG.
- **Yêu cầu:** Bối cảnh/vấn đề, stakeholder, phạm vi, nghiên cứu người dùng, đối thủ, khoảng trống khác biệt, KPI nhất quán với cam kết Bước 3. Mức 4 cần ≥2 bên liên quan, so sánh 2 giải pháp, ≥3 KPI; Mức 5 cần ≥3 bên liên quan hoặc ≥30 phiếu, so sánh ≥3 giải pháp, ≥5 KPI.
- **Bằng chứng:** [Đặc tả chức năng](../requirements/Travel_Planner_Function_Specification.md) nêu mục tiêu Travel Planner, Guest/User/Admin và danh sách dự kiến; [project context](../ai/00-project-context.md) xác định platform roles. Đây là mô tả nghiệp vụ, không chứng minh đã khảo sát/đối chiếu đối thủ.
- **Thiếu/metric:** Không tìm thấy biên bản/phụ lục khảo sát, dữ liệu gốc, competitor matrix, KPI baseline/target/nguồn đo, hoặc cam kết có ngày ký. Số stakeholder/phiếu, số đối thủ, KPI đo được: **chưa xác minh**.
- **Để lên mức tiếp theo:** xin hồ sơ gốc; nếu chưa làm nghiên cứu thì thực hiện có đồng thuận, ẩn danh và ghi dữ liệu thật; chốt KPI với giảng viên, không hồi tố/tạo số liệu.

### TC2.1 — Phân tích nghiệp vụ, yêu cầu và thiết kế (10)

- **Trạng thái:** ĐẠT MỘT PHẦN.
- **Yêu cầu/metric:** User story/use case + AC, business rules, quy trình, data dictionary; context/component/ERD/class/sequence/deployment; NFR định lượng. Mốc M5: 100% story/use case có AC, ≥4 loại sơ đồ khớp 100%, ≥5 NFR; M4: ≥80%, ≥3 sơ đồ khớp ≥80%, ≥3 NFR; M3: ≥50%, ≥2 sơ đồ khớp ≥60%, ≥1 NFR.
- **Bằng chứng:** [Architecture guideline](../ai/01-architecture.md) mô tả Flutter Mobile/Web → REST → Spring Boot → MySQL và vai trò layer; [functional spec](../requirements/Travel_Planner_Function_Specification.md) mô tả use flows, roles, data/permission rules và một số yêu cầu kỹ thuật. Code hiện tại được truy vết qua [ItineraryController.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/controller/ItineraryController.java), [AuthController.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/controller/AuthController.java), [SecurityConfig.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/security/SecurityConfig.java), [RouteServiceImpl.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/RouteServiceImpl.java), [Mobile ExploreScreen](../../frontend/mobile/lib/features/explore/presentation/screens/explore_screen.dart), [Mobile ItineraryDetailScreen](../../frontend/mobile/lib/features/itinerary/presentation/screens/itinerary_detail_screen.dart), [Web AdminPlacesScreen](../../frontend/web/lib/features/locations/presentation/screens/admin_places_screen.dart) và [Web AdminPostsScreen](../../frontend/web/lib/features/moderation/presentation/screens/admin_posts_screen.dart); các file này là dấu vết implementation, không tự chứng minh mọi luồng đã nghiệm thu.
- **Gap:** Tài liệu tính năng tự nêu đây là tổng hợp trao đổi, nhiều quy tắc “Cần xác nhận”, không khẳng định tất cả màn hình đã code. Chưa thấy bộ SRS/SDD được ký/chốt, acceptance criteria coverage matrix, data dictionary đầy đủ, NFR có ngưỡng đo. `docs/ai/03-api-contract.md` không tồn tại dù được liệt kê trong [AGENTS](../../AGENTS.md), architecture và workflow; vì vậy không thể dùng nó làm bằng chứng hợp đồng API hiện hành. Sơ đồ implementation/design chưa được đối chiếu theo mẫu rubric.
- **Để lên mức tiếp theo:** chốt scope và AC theo Bước 3; bổ sung/khôi phục API contract; tạo sơ đồ đủ loại, chọn mẫu ngẫu nhiên truy vết diagram → endpoint/service/entity/UI/test; đặt NFR có tải/latency/security/availability measurable target.

### TC2.2 — Sản phẩm và khối lượng công việc (10)

- **Trạng thái:** ĐẠT MỘT PHẦN.
- **Yêu cầu:** kiểm tra từng chức năng cam kết trên Mobile, Admin, Backend; E2E, phân quyền, validation, lỗi/timeout/offline/responsive; build từ repository; staging/production công khai, người dùng thật và demo. M5 cần tất cả chức năng cam kết ổn định, đủ ≥100% khối lượng đăng ký và demo trên môi trường công khai không lỗi.
- **Bằng chứng implementation:** [ItineraryController.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/controller/ItineraryController.java) và [SecurityConfig.java](../../backend/src/main/java/Travel_Planner/Travel_Planner/security/SecurityConfig.java) làm căn cứ truy vết API/authorization; [Mobile ItineraryDetailScreen](../../frontend/mobile/lib/features/itinerary/presentation/screens/itinerary_detail_screen.dart), [Mobile ExploreScreen](../../frontend/mobile/lib/features/explore/presentation/screens/explore_screen.dart), [Web AdminPlacesScreen](../../frontend/web/lib/features/locations/presentation/screens/admin_places_screen.dart) và [Web AdminPostsScreen](../../frontend/web/lib/features/moderation/presentation/screens/admin_posts_screen.dart) là dấu vết UI của các luồng tương ứng. Đối chiếu phạm vi với [functional spec](../requirements/Travel_Planner_Function_Specification.md), [weekly report](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md), [README run guide](../../README.md). Đây là bằng chứng code/tài liệu, không thay cho E2E acceptance.
- **Kiểm tra gần nhất:** backend `test-compile` exit 0; mobile analyzer 0 issues; web analyzer 1 warning (xem §1). Backend report ghi 2 lần full disposable suite ×861 pass; audit không chạy DB suite lại. Full Mobile test: 583 pass/69 fail; full Web test: 148 pass/18 fail; cả hai exit 1. Log Web cũng ghi tile CARTO HTTP 400, nhưng suite có nhiều assertion failures nên phải phân loại từng lỗi. Không có build clone-to-device/browser từ clean checkout trong audit.
- **Gap/metric:** chưa tìm thấy Bước 3 baseline khối lượng, truy vết scope→acceptance, staging/prod URL hoặc xác nhận users; các con số “done” trong roadmap/log không tự chứng minh mọi luồng E2E. README chủ yếu hướng dẫn local; API health `/api/health` được mô tả, không có endpoint public đã kiểm tra.
- **Để lên mức tiếp theo:** tạo matrix đã cam kết vs code/API/db/test/demo; chạy luồng chính qua app→API→DB trên môi trường an toàn; sửa full-suite Flutter failures và warning; chứng minh build độc lập từ clone; xác minh deploy/user thật khi có quyền.

### TC2.3 — Làm chủ và kiểm soát LLM/Agentic AI (5)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG.
- **Yêu cầu:** AI Usage Log hoặc cam kết không dùng; nêu công cụ/mục đích/phần hỗ trợ/sinh viên xác minh; khớp Git/tài liệu và giải thích được khi vấn đáp.
- **Bằng chứng:** [Agent workflow](../ai/08-agent-workflow.md) nêu quy trình dùng agent và ghi log task; đây không phải AI Usage Log đại diện cho nhóm. Không tìm thấy hồ sơ AI Usage Log/cam kết độc lập trong tài liệu đã kiểm kê.
- **Gap/điều kiện:** chưa kiểm chứng với sinh viên; G3 có nguy cơ. Không thể kết luận nhật ký mâu thuẫn (G4) khi chưa có log.
- **Việc cần làm:** hỏi từng thành viên/giảng viên; nộp log hoặc cam kết theo yêu cầu; đối chiếu commit và chuẩn bị giải thích module/đoạn AI hỗ trợ, lỗi đã bắt và chỉnh sửa. Không xóa/làm lại lịch sử để “khớp”.

### TC2.4 — Chất lượng mã nguồn và quản lý chất lượng (10)

- **Trạng thái:** ĐẠT MỘT PHẦN.
- **Bằng chứng:** Backend có layered packages; [coding rules](../ai/02-coding-rules.md) quy định separation, validation, security/error handling; source test lớn ở backend/mobile/web. Lần chạy `flutter analyze` Mobile: sạch; Web: một warning `unused_local_variable` tại `admin_header.dart:30`. Backend `test-compile` đạt. Git log chứa lịch sử commit thường xuyên trong thời gian phát triển; [weekly report](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md) ghi 16 commit trong khoảng 1–6/12, nhưng không chứng minh tỷ lệ tuần toàn kỳ hay review PR.
- **Metric rubric:** lint issue/1000 LOC ≤20/≤5/0 cho M3/M4/M5; Blocker/Critical ≤5/≤2/0; duplication ≤10%/≤5%/≤3%; tỷ lệ tuần có commit ≥50%/≥75%/≥90%; PR có review ≥30%/≥60%/≥90%; secret lộ ≤2/≤1/0. Audit chưa có dữ liệu đủ để tính các tỷ lệ này. Một cảnh báo Dart đã quan sát; số issue/1000 LOC và severity toàn codebase chưa đo.
- **Gap:** không thấy báo cáo static analysis tổng hợp backend + 2 frontend, duplication, secret scan, dependency license/SBOM/provenance, PR review ratio. `gitleaks`/`trufflehog` không khả dụng; không có lần quét độc lập. Không xem `test-compile` là clean build từ clone.
- **Việc tiếp theo:** chạy công cụ được phê duyệt, xuất báo cáo redacted; xử lý warning; thu thập Git/PR metrics theo tuần cả kỳ; xác minh secret scanner không in giá trị nhạy cảm; tạo SBOM/license report và build clean clone.

### TC2.5 — Kiểm thử phần mềm (5)

- **Trạng thái:** ĐẠT MỘT PHẦN.
- **Bằng chứng:** backend report [isolation](../database/backend-test-database-isolation.md) ghi full suite 861 test, 0 failure/error/skipped ở hai schema MySQL disposable riêng ngày 07/12; backend test source dưới `backend/src/test/java/`, Mobile test source dưới [`frontend/mobile/test`](../../frontend/mobile/test/), Web test source dưới [`frontend/web/test`](../../frontend/web/test/). Inventory đếm 119 file Java test, 70 Mobile test files, 26 Web test files — đây là số file chứ không phải coverage. Audit chạy analyzer Mobile/Web và `test-compile`; không chạy backend DB suite vì an toàn môi trường.
- **Tầng kiểm thử:** code test source hiện diện unit/integration/widget; không có coverage report tách module được tìm thấy. Chưa chứng minh ≥4 tầng CI end-to-end.
- **Metric rubric:** coverage module lõi ≥30%/50%/70%; automated test cases ≥20%/50%/70%; CI pass ≥80%/95%/100%; defect Critical/Blocker còn ≤3/1/0; số tầng ≥1/2/4. Coverage, tỷ lệ automation, CI pass rate và defect tồn: **không có báo cáo đo**. Kiểm tra hiện hành cho thấy Mobile 583/652 pass (69 fail), Web 148/166 pass (18 fail); do đó không thể tuyên bố hai full suite đang xanh. Ví dụ fail Mobile: [activity_detail_screen_test.dart](../../frontend/mobile/test/activity_detail_screen_test.dart), [bottom_navigation_test.dart](../../frontend/mobile/test/bottom_navigation_test.dart), [profile_post_layout_and_scroll_test.dart](../../frontend/mobile/test/profile_post_layout_and_scroll_test.dart). Web: [admin_dashboard_phase2_test.dart](../../frontend/web/test/admin_dashboard_phase2_test.dart), [admin_itineraries_phase3_test.dart](../../frontend/web/test/admin_itineraries_phase3_test.dart), [admin_moderation_phase3_test.dart](../../frontend/web/test/admin_moderation_phase3_test.dart), [admin_refinement_visual_verification_test.dart](../../frontend/web/test/admin_refinement_visual_verification_test.dart). Log Web cũng ghi lỗi tải tile bên ngoài; cần phân loại từng ca, không coi cả suite fail là do network.
- **Việc cần làm:** lưu log kết thúc từng suite; phân loại lỗi test vs lỗi sản phẩm vs phụ thuộc tile external; sửa/rerun suite; bật coverage và lập báo cáo riêng module core; tạo defect register; thiết kế API/role/ownership/network edge tests và test thực trên thiết bị/browser.

### TC2.6 — CI/CD và vận hành (5)

- **Trạng thái:** CHƯA ĐẠT trong bằng chứng repository.
- **Bằng chứng:** `git ls-files` không tìm thấy workflow/pipeline file theo dõi (`.github/workflows`, GitLab CI, Jenkinsfile, Azure pipeline); README nêu lệnh chạy backend/mobile/web local và health endpoint, không có deployment URL/run history. Backend test disposable là harness local, không phải pipeline CI.
- **Metric rubric:** stage ≥2/4/6; tỷ lệ thành công ≥60%/80%/90%; deploy tự động ≥1/5/10; commit-to-staging ≤60/30/15 phút; cần health check → monitoring/alerting tương ứng. Không có số liệu. **G6 có nguy cơ cao** nếu không có pipeline chạy được tại buổi bảo vệ.
- **Việc cần làm:** hỏi xem pipeline có ở repo/hệ thống ngoài hay không; nếu chưa có, thiết lập tối thiểu chạy analyze/build/test cả ba phần, lưu run history; đưa staging URL, secret management, health/log/monitoring, rollback/backup vào runbook; kiểm tra quyền hội đồng.

### TC2.7 — Thực nghiệm người dùng thật và cải tiến (5)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG.
- **Yêu cầu/metric:** người dùng mục tiêu N≥3/5/10; task success ≥60%/80%/90%; SUS ≥55/68/80; có vòng lặp cải tiến và đo trước/sau theo mức.
- **Bằng chứng:** không tìm thấy báo cáo, task script, participant list ẩn danh, dữ liệu SUS/CSAT/NPS, hoặc before/after. Repo test không thay cho user study.
- **Việc cần làm:** xác nhận có thực nghiệm ngoài repo; nếu có, tập hợp bản gốc đã ẩn danh và consent; nếu chưa, tổ chức usability study có quy trình thật, ghi metric và thay đổi sau feedback. Không tạo phản hồi hay điểm SUS hậu nghiệm. G7 có nguy cơ cao nếu chưa làm.

### TC3 — Chất lượng thuyết trình (10)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG.
- **Bằng chứng hỗ trợ:** README có bước chạy local và endpoint health; cấu trúc app cho phép demo luồng; chưa tìm thấy slide/kịch bản demo/rehearsal log.
- **Gap:** không thể chấm bố cục, thời lượng, độ lệch lịch, hay demo trực tiếp môi trường thật từ repo. Mức 5 yêu cầu demo trực tiếp trên môi trường thật không lỗi.
- **Việc cần làm:** chốt kịch bản theo phạm vi Bước 3, seed demo không chứa dữ liệu cá nhân, diễn tập có bấm giờ/backup clip, test tài khoản/quyền/mạng, chuẩn bị đường lui nếu map/service ngoài lỗi.

### TC4 — Luận văn, tổng hợp kiến thức, trích dẫn/hình thức (10)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG.
- **Bằng chứng:** repository có tài liệu kỹ thuật/audit/architecture; các tài liệu này không thay luận văn.
- **Gap/metric:** không tìm thấy luận văn final, nguồn ngoại ngữ đã vận dụng, báo cáo similarity, thống kê lỗi chính tả/format, bảng hình đánh số/dẫn chiếu. Mốc M3/M4/M5 lần lượt ≥2/3/5 nguồn ngoại ngữ; similarity ≤30/25/20%; lỗi ≤15/5/0; hình-bảng dẫn chiếu ≥70/90/100%.
- **Việc cần làm:** lấy luận văn hiện hành và đối chiếu từng luận điểm với implementation; kiểm citation/reference và nguồn ngoại ngữ; chạy công cụ similarity được trường chấp thuận; proofreading/format audit; cập nhật sơ đồ và số liệu cho đồng nhất với source hiện tại.

### TC5 — Trả lời hội đồng (15)

- **Trạng thái:** CHƯA ĐỦ BẰNG CHỨNG; không thể chấm thay buổi bảo vệ.
- **Rủi ro học thuật:** module lớn/ít phổ biến như JWT + RBAC/ownership, JPA-only schema lifecycle + test DB isolation, place normalization/dedup/geospatial/routing, realtime chat/WebSocket, Firebase, media upload, moderation/audit, transactions/locking phải giải thích được từ request đến DB và test.
- **Việc cần làm:** mỗi thành viên tự vẽ kiến trúc, truy vết API, giải thích lựa chọn và trade-off, nêu failure mode, test chứng minh và module mình phụ trách; dùng câu hỏi §8 để mock viva.

### TC6 — Kết quả nổi bật (5)

- **Trạng thái:** CHƯA ĐẠT theo bằng chứng repository; chưa thấy minh chứng.
- **Gap:** không có bài báo, giải thưởng, văn bản đơn vị sử dụng, IP/chứng nhận hoặc xác nhận của Khoa được tìm thấy. Không tự gán thành tích dựa trên số chức năng/commit.
- **Việc cần làm:** chỉ bổ sung nếu có tài liệu xác thực và được Khoa công nhận; nếu không, ghi rõ “chưa có minh chứng”.

## 5. Rà soát quy tắc chặn G1–G10

| Gate | Trạng thái | Minh chứng/đánh giá | Hành động |
|---|---|---|---|
| G1 — Bước 3 và bộ metric trước mốc 50% | **Có nguy cơ** | Không thấy phiếu cam kết ký, ngày chốt metric hoặc kết luận bộ môn; repository chỉ có đặc tả kỹ thuật và roadmap | Xác nhận ngay với GVHD/bộ môn; lấy bản ký + thời điểm chốt; nếu thiếu, hỏi quy trình xử lý chính thức |
| G2 — Báo cáo tiến độ <0,5 lần/tuần | **Chưa đủ bằng chứng** | Có Git history và weekly technical report nhưng không thấy sổ hằng tuần có xác nhận GVHD; commit không thay sổ | Lấy sổ tiến độ đầy đủ, kiểm tra số lần/tuần theo thời gian và chữ ký |
| G3 — Không AI log và cũng không cam kết không dùng AI | **Có nguy cơ** | Chưa tìm thấy AI Usage Log/cam kết; workflow guide không thay thế hồ sơ cá nhân/nhóm | Sinh viên xác nhận với GVHD; nộp đúng một loại hồ sơ rubric yêu cầu trước bảo vệ |
| G4 — AI log mâu thuẫn Git/vấn đáp | **Chưa đủ bằng chứng** | Chưa có AI log để đối chiếu; không có kết luận vi phạm | Lập log trung thực, đối chiếu commit/diff, luyện giải thích mã; không khẳng định đã mâu thuẫn |
| G5 — Không test tự động và không test thủ công | **Không thấy nguy cơ** | Có nhiều automated test files và backend full-suite report; chưa có manual test plan, nhưng điều kiện gate là thiếu cả hai loại | Bổ sung test plan thủ công và evidence E2E; giữ test tự động chạy được |
| G6 — Không có CI/CD chạy được khi bảo vệ | **Có nguy cơ** | Không tìm thấy pipeline config/run history trong Git; test harness local không phải CI | Xác minh nguồn pipeline ngoài repo; nếu không có, triển khai pipeline tối thiểu và lưu run thành công gần ngày bảo vệ |
| G7 — Không thực nghiệm người dùng thật | **Có nguy cơ** | Không thấy hồ sơ thực nghiệm người dùng; test kỹ thuật không đáp ứng gate | Xác nhận với nhóm/GVHD; nếu chưa thực hiện, lập nghiên cứu thật, báo cáo ẩn danh và vòng cải tiến đo lại |
| G8 — Hội đồng không có quyền repo hoặc không build được từ mã nộp | **Chưa đủ bằng chứng** | Có remote URL trong cấu hình Git cục bộ nhưng audit không xác thực quyền từ tài khoản hội đồng; chưa clean-clone build mọi thành phần | Cấp quyền theo yêu cầu hội đồng; kiểm tra clone sạch trên máy/môi trường độc lập, ghi lệnh và kết quả |
| G9 — Khối lượng không tương xứng đăng ký/thời gian/số SV | **Chưa đủ bằng chứng** | Có nhiều module/code nhưng không có phiếu Bước 1/2, số SV, phân công, scope cam kết để so | Đối chiếu khối lượng actual/committed và phần việc từng thành viên với hồ sơ đăng ký; xin GVHD xác nhận |
| G10 — Vi phạm đạo văn V2+ | **Chưa đủ bằng chứng** | Không tìm thấy kết luận kiểm tra vi phạm của Khoa; không thể tự kết luận từ code | Hỏi GVHD/bộ môn về kết quả kiểm tra chính thức; nộp plagiarism report và giải trình nếu được yêu cầu |

## 6. Checklist 12 hồ sơ minh chứng

Trạng thái mô tả **tình trạng bằng chứng trong repo đã khảo sát**, không kết luận hồ sơ không tồn tại ngoài repo.

| # | Hồ sơ rubric | Trạng thái | Vị trí hiện có/đề xuất lưu | Việc còn thiếu |
|---:|---|---|---|---|
| 1 | Phiếu đăng ký giảng viên + sinh viên; phân công từng thành viên | **Cần xác nhận với giảng viên** | Đề xuất `docs/evidence/01-registration-and-work-allocation/` hoặc kho hồ sơ trường | Không thấy trong repo; cần bản chính thức và chữ ký |
| 2 | Sổ tiến độ hằng tuần có xác nhận GVHD | **Cần xác nhận với giảng viên** | `docs/evidence/02-weekly-progress/` (bản được phép chia sẻ) | Weekly technical report repo không thay sổ ký |
| 3 | Cam kết sản phẩm cuối + metric ký trước mốc 50% | **Chưa có** | `docs/evidence/03-scope-and-metrics/` | Không thấy baseline, ngày ký, tiêu chí nghiệm thu/metric |
| 4 | Link Git có lịch sử commit và quyền hội đồng | **Có một phần** | Remote được cấu hình cục bộ; đề xuất `docs/evidence/04-repository-access/` để ghi URL và xác nhận quyền, không lưu token | Chưa xác minh hội đồng đọc/clone được và build từ clone sạch |
| 5 | AI Usage Log hoặc cam kết không dùng AI | **Chưa có** | `docs/evidence/05-ai-usage/` | Chưa tìm thấy hồ sơ đại diện/đã ký |
| 6 | SRS/SDD + sơ đồ | **Có một phần** | `docs/ai/`, `docs/architecture/`, `docs/verification/`; API contract bị tham chiếu nhưng thiếu | Cần SRS/SDD cuối, AC/NFR/data dictionary/sơ đồ và đối chiếu code |
| 7 | Static analysis, secret scan, coding convention | **Có một phần** | `docs/ai/02-coding-rules.md`, analyzer hiện thời; đề xuất `docs/evidence/07-code-quality/` | Chưa có consolidated metrics/secret scan/dependency-license report; Web warning |
| 8 | Test plan/cases, auto tests, coverage, defects | **Có một phần** | Tests trong ba source trees; [backend isolation report](../database/backend-test-database-isolation.md); đề xuất `docs/evidence/08-testing/` | Thiếu coverage, manual test plan, current all-suite result, CI pass rate, defect register |
| 9 | Pipeline config, run/deploy history, deployed URL | **Chưa có** | Không thấy pipeline trong Git; đề xuất `docs/evidence/09-cicd-deploy/` | Cần pipeline chạy, URL staging/prod hoặc ghi rõ không có, logs, vận hành/rollback |
| 10 | User study: task, participant anonymized, data, metrics, cải tiến | **Chưa có** | `docs/evidence/10-user-study/` (ẩn danh, tuân thủ consent) | Không thấy study evidence/SUS/task success/before-after |
| 11 | Plagiarism report, references có đánh dấu ngoại ngữ | **Cần xác nhận với giảng viên** | Hồ sơ luận văn của trường; bản chia sẻ nếu được phép tại `docs/evidence/11-thesis-integrity/` | Không có luận văn/report/reference list trong repo |
| 12 | Kết quả nổi bật (nếu có) | **Chưa có** | `docs/evidence/12-outcomes/` | Không thấy minh chứng; chỉ thêm tài liệu xác thực nếu có |

## 7. Kế hoạch khắc phục theo ưu tiên

Không đặt deadline giả định. Trước khi mở rộng tính năng, chốt phạm vi Bước 3; không thêm chức năng ngoài sản phẩm đã đăng ký chỉ để tăng số lượng.

| ID | Ưu tiên | Mô tả/task | Tiêu chí | Đầu ra + cách xác minh | Phụ thuộc |
|---|---|---|---|---|---|
| A01 | **P0** | Xác nhận hồ sơ Bước 1–3 và tình trạng G1: đăng ký, phân công, bộ metric ký trước 50%, phạm vi cuối | TC1, TC2.2; G1, G9 | Bản ký + ngày chốt + email/xác nhận GVHD; scope-to-code matrix; đối chiếu rubric | Sinh viên + GVHD/bộ môn |
| A02 | **P0** | Hoàn thiện AI Usage Log hoặc cam kết không dùng AI; đối chiếu Git và chuẩn bị vấn đáp | TC2.3; G3–G4 | Hồ sơ theo mẫu, danh sách công cụ/mục đích/phần kiểm tra, map commit/module; duyệt bởi nhóm/GVHD | Xác nhận từng thành viên |
| A03 | **P0** | Xác minh G7 và hoàn thành thực nghiệm người dùng thật nếu còn thiếu | TC1, TC2.7; G7 | Kịch bản task, participant list ẩn danh/consent, dữ liệu, success/SUS/CSAT, findings và đo trước–sau | Scope Bước 3, nhóm người dùng, quyền đạo đức/đồng thuận |
| A04 | **P0** | Xác minh/triển khai CI/CD có thể chạy tại buổi bảo vệ | TC2.6; G6 | Pipeline ≥2 stage tối thiểu; lưu run link/log và tỷ lệ; test từ clean commit; secret không nằm trong repo | Quyền repo/CI và test environment; A01 |
| A05 | **P0** | Xác minh quyền hội đồng và tái lập build từ clone sạch | TC2.2, TC2.4; G8 | Hội đồng/test account đọc được repo; lệnh build backend/Mobile/Web và logs từ clean clone; không ghi credentials | A01, access từ GVHD/hội đồng |
| A06 | **P1** | Kết thúc, phân loại và sửa các lỗi full Flutter test; điều tra lỗi network tile trong Web tests | TC2.2, TC2.4, TC2.5 | Log hoàn chỉnh, số pass/fail/skipped, defect IDs, suite rerun xanh hoặc giải trình lỗi môi trường; test tile độc lập deterministic | A04/test env; không bỏ qua lỗi không phân loại |
| A07 | **P1** | Xử lý analyzer Web warning và chạy static analysis/build đầy đủ ba phần | TC2.2, TC2.4 | Mobile/Web analyze sạch hoặc issue list; backend build/test-compile; build web/apk; lưu phiên bản tool/output | A06 |
| A08 | **P1** | Lập test strategy theo luồng cam kết; bổ sung coverage và defect evidence | TC2.2, TC2.5 | Matrix acceptance→test; coverage report module core tách backend/mobile/web; test tầng/API/auth/ownership/edge; defect register | A01, A06 |
| A09 | **P1** | Chuẩn bị deployment/runtime evidence nếu có môi trường; nếu chưa deploy, chốt kế hoạch trung thực | TC2.2, TC2.6 | URL/health check/log/monitoring/rollback/backup + deploy run; verify quyền truy cập; hoặc ghi trạng thái “chưa deploy” | A04, chủ sở hữu môi trường/DBA |
| A10 | **P2** | Cập nhật SRS/SDD/API contract và đồng bộ source/architecture | TC2.1, TC2.2, TC4 | API contract tồn tại; diagrams ≥ rubric target; traceability sample; NFR định lượng; sửa statement cũ JWT/schema; review consistency | A01, A05 |
| A11 | **P2** | Đo metric code quality và bảo mật | TC2.4 | Lint issue/1000 LOC, severity, duplication, Git week/PR review ratio, secret scan redacted, SBOM/license/dependency origins | Công cụ scanner đã duyệt, A05 |
| A12 | **P2** | Hoàn thiện hồ sơ tiến độ/học thuật và rubric evidence index | TC1, TC2.3, TC4, TC6; G2, G10 | 12 hồ sơ có index/link/version/chữ ký, weekly log, thesis/plagiarism, references ngoại ngữ, outcome hoặc ghi không có | Sinh viên + GVHD/bộ môn |
| A13 | **P3** | Chuẩn bị demo, slide, timing và phương án dự phòng | TC3, TC2.2 | Demo script theo scope, staging/local fallback rõ ràng, test accounts an toàn, rehearsal time, record backup | A01, A05, A09 |
| A14 | **P3** | Luyện vấn đáp từng module và phân công kiến thức theo thành viên | TC5, TC2.3 | Bộ câu trả lời dựa trên code/test thật; peer mock viva; mỗi thành viên giải thích API/data/security/failure/test của phần mình | A02, A10, A11 |

## 8. Câu hỏi sinh viên cần tự trả lời

1. Bản cam kết sản phẩm và metric Bước 3 ký khi nào? Có trước mốc 50% không? Ai phê duyệt và rubric version nào áp dụng?
2. Phiếu đăng ký Bước 1/2 ghi số sinh viên, khối lượng, phân công và phạm vi nào? Có thay đổi scope đã được duyệt không?
3. Sổ tiến độ tuần nào có xác nhận GVHD? Có tuần nào dưới 0,5 lần báo cáo không?
4. Đã phỏng vấn ai/bao nhiêu stakeholder, hoặc khảo sát bao nhiêu phiếu? Dữ liệu gốc/consent/ẩn danh ở đâu?
5. Đã so sánh Wanderlog/TripIt/Metrip hoặc giải pháp nào? Các tiêu chí so sánh, khoảng trống, điểm khác biệt có nguồn dẫn nào?
6. KPI nào đã chốt ở Bước 3? Định nghĩa, baseline, target, công cụ và số liệu thực đo là gì?
7. Nhóm dùng LLM/Agentic AI nào, ở phần nào, ai kiểm tra/chỉnh sửa? AI Usage Log hoặc cam kết không dùng đã nộp ở đâu?
8. Ai có quyền repository? Hội đồng có thể clone không? Có hướng dẫn truy cập an toàn và clean-build proof không?
9. Full Flutter Mobile/Web test hiện kết thúc ra sao? Các failure là test stale, network, hay lỗi ứng dụng? Ai đang quản lý defects?
10. Pipeline CI nào chạy được hôm nay? Link run gần nhất, pass rate, build/test/package/deploy stages và staging URL ở đâu?
11. Ứng dụng đã deploy môi trường nào, ai truy cập được, có người dùng thật không? Health, logs, alerts, backup/rollback đã thử chưa?
12. Đã thử nghiệm với bao nhiêu người dùng mục tiêu? Task success, SUS/CSAT, phản hồi, thay đổi và số đo sau cải tiến ở đâu?
13. Luận văn final ở đâu; có bao nhiêu nguồn ngoại ngữ chất lượng; báo cáo trùng lặp nào do trường chấp nhận; lỗi format/hình-bảng đã rà chưa?
14. Có giải thưởng/bài báo/xác nhận sử dụng/IP được Khoa thống nhất hay không? Nếu có, chứng từ gốc ở đâu?
15. Khi nào bảo vệ, hội đồng yêu cầu quyền repo/môi trường nào, và ai xác nhận checklist hồ sơ?
16. Các quyết định JPA/schema hiện tại đã có môi trường staging/prod nào xác nhận chưa? (Không dùng local disposable test làm chứng cứ deployment.)

## 9. Kết luận

### Đã hoàn thành có bằng chứng trong audit

- Đã xác nhận và đọc rubric DOCX; đã kiểm tra hướng dẫn dự án, đặc tả, architecture, testing, development history và code cả ba phần.
- Backend `test-compile` thành công; Mobile analyzer sạch; Web analyzer có một warning. Full Flutter suites không pass trong lần chạy audit: Mobile 583/652, Web 148/166 test pass. Hồ sơ backend disposable gần ngày audit ghi hai lần 861/861 pass, nhưng không phải CI.
- Repository có implementation và test thật cho nhiều luồng Travel Planner; codebase và test evidence đáng kể, nhưng chưa được thay thế cho demo/E2E/user study/production evidence.

### Chưa hoàn thành hoặc đang có nguy cơ

- Không thấy bằng chứng G1/Bước 3; AI Usage Log/cam kết, pipeline CI/CD, thực nghiệm người dùng và tài liệu học thuật không được tìm thấy trong repo.
- Coverage/static metrics/secret scanning/PR metrics/CI history/deployment/user acceptance chưa có bằng chứng đo được. Flutter full-suite không xanh (Mobile 69 fail; Web 18 fail); Web analyzer có warning. Cần tạo defect list, sửa và chạy lại.

### Chưa thể kết luận

- Điều kiện chính thức bảo vệ, chữ ký/phê duyệt, tiến độ GVHD, quyền hội đồng, nghiên cứu người dùng bên ngoài repo, deployment và người dùng thực tế, plagiarism report, chất lượng thuyết trình/vấn đáp, kết quả nổi bật.
- Không quy đổi điểm hoặc mức đạt rubric chính thức khi thiếu các hồ sơ này.

### Năm việc nên làm đầu tiên

1. Gặp GVHD/bộ môn, xác nhận ngay G1 và lấy bản cam kết sản phẩm + bộ metric Bước 3 cùng hồ sơ đăng ký/phân công.
2. Chốt AI Usage Log/cam kết không dùng AI và kiểm tra tính trung thực/khả năng giải thích mã nguồn.
3. Xác minh pipeline CI/CD chạy được (G6) và tình trạng thực nghiệm người dùng thật (G7); nếu thiếu, ưu tiên làm thật và giữ evidence.
4. Kết thúc full test Flutter, xử lý và ghi defect; sửa warning Web; có coverage/quality reports cho ba phần.
5. Làm clean-clone build/access check, hoàn thiện SRS/SDD, luận văn và demo theo đúng scope đã đăng ký — không mở rộng chức năng ngoài phạm vi.