# Kế Hoạch Kiểm Thử Phần Mềm (Test Plan) — Travel Planner

> Phiên bản: 2026-12-18 · Căn cứ rubric TC2.5 Mức 5 và `docs/plans/test-refactor-plan.md`

## 1. Mục tiêu kiểm thử

Định nghĩa chiến lược, phạm vi, công cụ và tiêu chuẩn chất lượng cho nền tảng cộng đồng chia sẻ và cá nhân hóa lộ trình du lịch (Flutter Mobile, Flutter Web Admin, Spring Boot, MySQL).

- Triển khai **6 tầng kiểm thử**: Unit, API, Integration, E2E (backend) và FE-Unit, UI (Flutter) — vượt mức tối thiểu 4 tầng của rubric.
- Độ phủ dòng lệnh mô-đun cốt lõi ≥ 70%; mục tiêu branch ≥ 70%. Kết quả thực tế ghi trong `execution-evidence.md`.
- 100% test case tự động hóa; pass 100% ở lần chạy CI cuối.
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

**Số liệu hiện tại (sinh từ mã, xem `test-cases.md`, 2026-12-18):** **1.306 test declarations/calls** — Unit BE 473 · API 156 · Integration 97 · E2E 2 · FE-Unit 47 · UI 527 · INT-FE 4. Đây là số method/`test()` call, không bung parameterized invocations.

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
