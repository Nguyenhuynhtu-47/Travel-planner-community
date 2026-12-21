# Kế Hoạch Kiểm Thử Phần Mềm (Test Plan) — Travel Planner

## 1. Mục tiêu kiểm thử

Định nghĩa chiến lược, phạm vi, công cụ và tiêu chuẩn chất lượng cho nền tảng cộng đồng chia sẻ và cá nhân hóa lộ trình du lịch (Flutter Mobile, Flutter Web Admin, Spring Boot, MySQL).

- Triển khai **6 tầng kiểm thử**: Unit, API, Integration, E2E (backend) và FE-Unit, UI (Flutter) — vượt mức tối thiểu 4 tầng của rubric.
- Độ phủ dòng lệnh mô-đun cốt lõi ≥ 70%; mục tiêu branch ≥ 70%. Kết quả thực tế ghi trong `execution-evidence.md`.
- Kết hợp 6 tầng kiểm thử tự động với kiểm thử phi chức năng thủ công: MC-01 (NFR-06, vùng chạm trên Android thật) và MC-02 (NFR-07, độ tương phản).
- Tỷ lệ test case được tự động hóa mục tiêu **≥ 70%** theo cam kết TC2.5, tính bằng số ca triển khai bằng mã / tổng số ca bằng mã và ca thủ công độc lập; không tính các bước trong một ca thành ca riêng.
- Tỷ lệ test tự động pass mục tiêu **100% ở lần chạy CI cuối** theo kế hoạch Mức 5; dùng kết quả thực thi của run chốt, không dùng số khai báo test làm số lượt chạy.
- Kết quả thủ công được quản lý riêng tại [Testcase_Manual.xlsx](Testcase_Manual.xlsx), hai sheet MC-01 và MC-02; không suy ra kết quả thủ công từ trạng thái CI.
- Không còn defect Critical/Blocker trước bảo vệ; theo dõi tại `defect-log.md`.
- Test case truy vết tới Acceptance Criteria (US-01..US-23) và Business Rules (BR-01..BR-16) theo Báo cáo Tuần 14, gồm ca Positive / Negative / Boundary.

## 2. Phạm vi và kiến trúc tầng

| Tầng | Mã TC | Mục tiêu | Công cụ | Vị trí / cách chạy |
| :--- | :--- | :--- | :--- | :--- |
| **1. Unit Backend** | `TC-UNIT-*` | Logic nghiệp vụ thuần theo service/config/security/schema: lịch trình, ngày/hoạt động, địa điểm, cộng đồng, nhắn tin, thông báo, quản trị | JUnit 5 + Mockito | `backend/src/test/java/.../unit/<layer>/<module>/*Test.java` — `mvnw test` (offline) |
| **2. API (HTTP contract)** | `TC-API-*` | Hợp đồng REST: validation, phân quyền 401/403, mã lỗi, payload DTO cho từng endpoint | MockMvc + Spring context (nhóm gắn tag MySQL chạy qua profile) | `backend/.../api/<module>/*ApiTest.java` — `mvnw test` + profile `mysql-tests` |
| **3. Integration** | `TC-INT-*` | Luồng nghiệp vụ thật chạm **MySQL disposable**: ghi bảng, ràng buộc, đồng thời (named lock), idempotency, migration | `@SpringBootTest` + JdbcTemplate, `run-disposable-tests.ps1 -TestProfile mysql-tests` | `backend/.../integration/<module>/*IT.java` (`@Tag("mysql-integration")`) |
| **4. E2E** | `TC-E2E-*` | Vòng đời nghiệp vụ đầu-cuối qua HTTP stack đầy đủ trên DB disposable riêng | `run-disposable-tests.ps1 -TestProfile backend-e2e` | `backend/.../e2e/itinerary/` |
| **5. FE Unit** | `TC-FE-UNIT-*` | Provider/repository/notifier/model Flutter không dựng widget | flutter_test | `frontend/{mobile,web}/test/unit/<module>/` — `flutter test` |
| **6. UI / Widget Flow** | `TC-UI-*` | Render màn hình, tương tác, validation form, trạng thái loading/rỗng/lỗi, responsive 320px | flutter_test (`testWidgets`) | `frontend/{mobile,web}/test/widget/<module>/` — `flutter test` |
| NFR / Quality | (truy vết qua tầng) | Contract schema DDL, startup gate, secret scan, image scan, resilience provider | JUnit + Gitleaks + Trivy trong CI | `unit/schema`, `unit/config`, `unit/service/*/ProviderFailureAndResilienceTest`, workflow security job |
| **Kiểm thử phi chức năng thủ công (Manual Non-functional Testing)** | `MC-01`, `MC-02` | MC-01 / NFR-06: vùng chạm hiệu dụng tối thiểu **48 × 48 dp**, phản hồi đúng trên Android thật. MC-02 / NFR-07: tương phản chữ thường **≥ 4,5:1**, chữ lớn **≥ 3:1** | Thiết bị Android thật, APK Release và công cụ kiểm tra giao diện cho MC-01; WebAIM Contrast Checker hoặc công cụ tương đương cho MC-02 | [Testcase_Manual.xlsx](Testcase_Manual.xlsx), sheet MC-01 và MC-02; thực hiện theo điều kiện, dữ liệu và các bước trong từng sheet, ngoài CI/CD |

**Mốc danh mục sinh từ mã (xem `test-cases.md`, 2026-12-18):** **1.306 test declarations/calls** — Unit BE 473 · API 156 · Integration 97 · E2E 2 · FE-Unit 47 · UI 527 · INT-FE 4. Đây là số method/`test()` call, không bung parameterized invocations.

**Đối chiếu chỉ đọc ngày 21/12/2026:** cả 1.306 dòng danh mục đều tham chiếu tới file mã kiểm thử hiện có; không có MC-01/MC-02 trong danh mục này. Mã nguồn hiện có thêm 2 `@ParameterizedTest` trong `backend/src/test/java/Travel_Planner/Travel_Planner/unit/service/social/SocialPrivacyRatingCombinedTest.java`: `acceptingFriendshipImmediatelyUnlocksExistingConversation` (dòng 167) và `relationshipContextAllowsRejectedFriendRequestRetryImmediately` (dòng 252). Hai khai báo này chưa có ID TC trong danh mục, nên số ca bằng mã hiện tại là **1.308**, trong đó Unit BE **475**; các nhóm khác giữ nguyên số lượng. Không chạy test để thực hiện phép đối chiếu này.

| Phạm vi thống kê | Ca bằng mã / tự động hóa | Ca thủ công độc lập | Tổng số ca | Tỷ lệ tự động hóa |
| :--- | ---: | ---: | ---: | ---: |
| Mốc danh mục 18/12/2026 + Excel | 1.306 | 2 | 1.308 | 99,85% |
| Mã nguồn hiện có 21/12/2026 + Excel | 1.308 | 2 | 1.310 | 99,85% |

Tỷ lệ ở dòng hiện tại là `1.308 / 1.310 × 100`, làm tròn hai chữ số; không phải tỷ lệ pass hoặc số test thực thi trên CI. Nhóm bằng mã có `TC-INT-MAIL-09` (`ManualSmtpSmokeIT.sendSmokeEmail`, tag `manual-smtp`): đây là ca JUnit có assertion, chạy theo yêu cầu khi cung cấp cấu hình SMTP sandbox, bị loại khỏi các profile CI thông thường; không phải ca thủ công thao tác giao diện và không trùng MC-01/MC-02. Chưa xác minh kết quả thực thi SMTP trong đợt cập nhật này. Giữ nguyên danh mục và ID test tự động; chênh lệch 2 khai báo được ghi nhận để đối soát riêng.

**Quản lý kiểm thử thủ công**

| Test Case ID | Requirement ID | Nội dung kiểm thử | Phương thức | Tài liệu minh chứng |
| :--- | :--- | :--- | :--- | :--- |
| MC-01 | NFR-06 | Vùng chạm cảm ứng hiệu dụng tối thiểu 48 × 48 dp và thao tác đúng trên Android thật | Manual | [Testcase_Manual.xlsx](Testcase_Manual.xlsx) – Sheet MC-01 |
| MC-02 | NFR-07 | Độ tương phản văn bản thường ≥ 4,5:1; văn bản lớn ≥ 3:1 trên nền thực tế | Manual | [Testcase_Manual.xlsx](Testcase_Manual.xlsx) – Sheet MC-02 |

Mỗi sheet có **6 bước**, tổng cộng 12 bước thuộc **2 test case**. Cả hai sheet ghi người kiểm thử **Tự**, ngày **21/12/2026**, kết quả ca **Pass**; từng bước ghi Actual Results **“Như mong đợi”** và **Pass**. Đây là kết quả được ghi nhận trong Excel. Workbook chưa ghi kích thước dp cụ thể của từng điều khiển, tỷ lệ tương phản đo được của từng cặp màu, định danh thiết bị/bản APK hoặc ảnh/báo cáo đo kèm theo; vì vậy đợt đọc tài liệu này **chưa xác minh độc lập bằng số đo thực tế** và không kết luận toàn bộ giao diện đã đạt các ngưỡng. Ô Reviewed By của hai sheet chưa có người duyệt.

## 3. Mô-đun cốt lõi đo coverage

- **Backend**: `service/impl/**` (Itinerary, Post, Messaging, Location, LocationRanking, Friendship, Notification...), `security/**`, `controller/**`.
- **Frontend**: `lib/features/**` (mobile), `lib/features/**` (web admin) đo bằng LCOV mỗi package.
- **Loại trừ khỏi báo độ phủ** (đã duyệt — `docs/plans/test-refactor-plan.md` §7.4): `seeder/**`, `config/*MigrationRunner*`, `config/*DataInitializer*` — code bootstrap một lần, được kiểm chứng thật bởi IT nhóm `mysql-integration` (`AdministrativeAreaSeederIT`, `AdminSeedIdempotencyIT`, `AuditLogMigrationRunnerIT`), không phải code nghiệp vụ.

## 4. Chiến lược mock và chạy offline

- Unit: constructor injection + `@Mock` Mockito; không khởi động Spring context, không cần mạng/DB — chạy máy trần.
- API: MockMvc; 27/29 file dùng Spring context + MySQL disposable (tag `mysql-integration`) để giữ độ thật của hợp đồng, 2 file còn lại chạy offline thuần.
- Integration/E2E: MySQL disposable loopback (`DB_TEST_URL` bắt buộc biến môi trường, `ddl-auto=validate`, không fallback DB local — see `backend/src/test/resources/application.properties`); không hardcode secret.
- FE: mock API client nội bộ; widget test pump màn hình thật bằng `flutter_test`, không golden image phụ thuộc mạng.

## 5. Tiêu chí nghiệm thu

1. `mvnw test-compile` và `mvnw test` offline: 0 failure.
2. `run-disposable-tests.ps1 -TestProfile mysql-tests` và `backend-e2e`: pass toàn bộ (CI).
3. `flutter analyze` sạch; `flutter test` mobile + web pass 100%.
4. Coverage chốt (2026-12-18 23:41, gộp offline+mysql+e2e, đã exclude): **line 89.7% / branch 70.7%** (margin +57 nhánh) — đạt cả hai ngưỡng; 9 mô-đun cốt lõi line ≥86% (bảng §2b execution-evidence). FE LCOV: mobile **71.6%**, web **84.9%** line.
5. `defect-log.md`: không dòng nào trạng thái Mở mức Critical/Blocker (cần đối chiếu GitHub Issues trước bảo vệ).
6. Quy ước `TC-*` có mặt trên 100% test declarations/calls (đã sinh 1.306 dòng trong `test-cases.md`; cần rà soát AC/BR mapping heuristic).
7. Tỷ lệ ca được tự động hóa **≥ 70%**; thống kê theo phạm vi và mốc ở mục 2, tách biệt tỷ lệ test tự động pass trên CI (mục tiêu 100%). Hai khai báo mới chưa có ID TC cần được đối soát khi đánh giá tiêu chí 6; chưa cập nhật danh mục trong đợt bổ sung manual này.
8. **MC-01 / NFR-06:** các điều khiển trong phạm vi sheet MC-01 có vùng chạm hiệu dụng tối thiểu **48 × 48 dp**, phản hồi đúng thao tác; thực hiện trên thiết bị Android thật theo điều kiện trong Excel.
9. **MC-02 / NFR-07:** các cặp màu trong phạm vi sheet MC-02 đạt tương phản **≥ 4,5:1** cho văn bản thường và **≥ 3:1** cho văn bản lớn. Cách phân loại cỡ chữ theo `docs/ai/07-testing-quality.md`; không suy rộng kết quả sang mọi cặp màu hoặc toàn bộ mức tuân thủ WCAG.

Kết quả thực hiện tiêu chí 8–9 được quản lý tại [Testcase_Manual.xlsx](Testcase_Manual.xlsx). Workbook hiện ghi Pass cho cả hai ca ngày 21/12/2026, người kiểm thử Tự; trạng thái ghi nhận này được phân biệt với việc kiểm chứng số đo, như giới hạn minh chứng ở mục 2.

## 6. Ánh xạ CI ↔ tầng

| Bước CI (`ci-pipeline.yml`) | Tầng tương ứng |
| :--- | :--- |
| Job "Backend tests, coverage and JAR" — bước offline | Unit + API (nhóm offline) + schema/config contract |
| `run-disposable-tests.ps1 -TestProfile mysql-tests` | API + Integration (`@Tag("mysql-integration")`) |
| `-TestProfile backend-e2e` | E2E |
| Merge coverage + `report-combined` + **bước "Coverage summary in job log"** | Báo cáo line/branch % hiển thị ngay trong log job (report-only, không chặn build — quyết định chủ dự án) |
| Job Flutter matrix (`analyze` + `flutter test --coverage --machine`) | FE-Unit + UI (mobile, web) |
| Job security (Gitleaks, image scan) | NFR |

Artefact: `backend-tests-coverage-jar` (surefire/failsafe XML + `target/site/jacoco-*/`), `flutter-<module>-tests-coverage-build` (JSONL + LCOV).

**Ngoài CI/CD:** MC-01 và MC-02 được thực hiện thủ công, kết quả lưu tại [Testcase_Manual.xlsx](Testcase_Manual.xlsx), sheet tương ứng. Không cộng 2 ca này hoặc 12 bước của chúng vào số test thực thi hay mẫu số tỷ lệ test pass của CI; không dùng kết quả manual để thay đổi coverage hoặc trạng thái workflow.
