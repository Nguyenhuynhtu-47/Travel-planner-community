# Bằng chứng thực thi kiểm thử (Execution Evidence) — Travel Planner

> Cập nhật: 2026-12-18 · Mỗi lần CI chạy cuối trước bảo vệ, sao kê run + số liệu vào file này.

## 1. Local verification as of 2026-12-18 (after partial checkpoint consolidation)

| Command | Result |
| :--- | :--- |
| `mvnw test-compile` | BUILD SUCCESS |
| `mvnw test` (offline profile/default exclusions) | **507 test run (96 lớp), 0 failures, 0 errors** — BUILD SUCCESS (exit 0, 2026-12-18 23:52) sau khi thêm `ClientIpResolverBehaviorTest` (AUTH-63..69) + `QueryUnderstandingEdgeBranchTest` (PL-107..110) |
| `mvnw test -P mysql-tests` (MySQL disposable) | **232/232 pass, BUILD SUCCESS** (vòng 2 lô 2–4 chốt, 2026-12-19 01:26 — sau gộp api/itinerary + api/place + api/auth theo class, re-seed setUp+tearDown giữa bước; offline chốt **536/536**) |
| `mvnw verify -P backend-e2e` | **2/2 pass, BUILD SUCCESS** (2026-12-18 22:28, chạy lại sau DEF-09; `jacoco-e2e.exec` mới) |
| Targeted community + itinerary + auth tests | Green when last run: community 31, itinerary unit 38, itinerary API 48, auth unit 49; MySQL-tagged API/auth classes were validated separately by their agents (not all re-run after agents were stopped) |
| `flutter analyze --no-pub` (mobile) | No issues found |
| `flutter analyze --no-pub` (web) | No issues found |
| `flutter test --no-pub` (mobile) | **490/490 passed** (lô C8 mở rộng: 26 file gộp checkpoint các nhóm test() thuần; `flutter analyze` sạch) |
| `flutter test --no-pub` (web) | **122/122 passed** (gộp 3 file admin/unit; analyze sạch) |

## 2. Coverage (sau khi exclude seeder/migration runner — Giai đoạn D)

Báo cáo offline đơn lẻ trên máy dev (chưa gồm nhóm MySQL/E2E):

| Report | Line | Branch | Ghi chú |
| :--- | :--- | :--- | :--- |
| jacoco-offline (2026-12-18 22:34, 568 test) | — (lẻ tẻ) | — (lẻ tẻ) | Con số chốt là bản gộp bên dưới |
| **jacoco-combined (offline+mysql+e2e, merge 23:52)** | **89.7%** (11,433/12,740 dòng) | **70.7%** (5,551/7,847 nhánh) | ĐẠT cả hai ngưỡng 70% · exclude seeder/migration-runner/data-initializer đang bật |
| LCOV mobile | **71.6% line** (14.765/20.631) | — | `frontend/mobile/coverage/lcov.info` (flutter test --coverage 23:47, 490/490 pass) |
| LCOV web | **84.9% line** (8.173/9.630) | — | `frontend/web/coverage/lcov.info` (23:48, 122/122 pass) |

**Branch ≥70%: ✅ ĐẠT (70.7%)** — lộ trình: 56.8% → 66.1 → 68.2 → 69.3 (12 lớp branch batch + DEF-09 fix) → 70.1% (AUTH-63..69 + PL-107..110) → 70.3% (MED-18..23) → **70.7%** (`PostFeedBranchMatrixTest` COMM-31..35). Margin +57 nhánh nên cần giữ nguyên các lớp test này trong mọi đợt gộp sau; CI report-only sẽ in lại con số này ở run kế tiếp.


## 2b. Coverage theo mô-đun cốt lõi (từ jacoco-combined, gộp offline+mysql+e2e, 2026-12-18 23:33)

| Mô-đun (lớp service/security/resolver liên quan) | Line | Branch |
| :--- | :--- | :--- |
| place / location | 86.6% (2.791/3.222) | 69.5% (1.693/2.435) |
| itinerary | 92.2% (1.729/1.875) | 76.8% (796/1.037) |
| community (post/comment/report) | 86.7% (1.125/1.297) | 59.5% (395/664) |
| messaging / social | 86.4% (1.277/1.478) | 63.5% (690/1.086) |
| auth / security | 92.4% (1.428/1.546) | 74.2% (571/770) |
| notification | 88.8% (685/771) | 77.0% (432/561) |
| admin | 97.2% (829/853) | 80.7% (276/342) |
| user / profile | 89.7% (453/505) | 64.4% (206/320) |
| media | 87.2% (232/266) | 59.7% (80/134) |

**Kết luận rubric Mục 3:** line coverage MỌI mô-đun cốt lõi ≥ 86% (yêu cầu ≥70%) ✅; branch toàn dự án 70.1% ✅ — các module branch thấp hơn trung bình (community/media/messaging) được bù bởi place/auth/itinerary/admin và không còn nằm trong nhóm chặn rubric. Nếu giảng viên yêu cầu branch ≥70 THEO TỪNG module, ưu tiên bổ sung tiếp: MessagingServiceImpl (166 nhánh lẻ), PostServiceImpl (178), CloudinaryImageUploadService (46).

## 3. Bằng chứng CI (cần bổ sung trước bảo vệ)

- [x] URL Actions run xanh: https://github.com/Nguyenhuynhtu-47/Travel-planner-community/actions/runs/50417724855 — commit 4e97872, pull_request, hoàn tất 2026-12-19 00:39Z (~6,5 phút), 5/5 job success: Backend tests+coverage+JAR, Flutter mobile, Flutter web, Secrets/HIGH-CRITICAL scan, Java static analysis. Lần chạy đầu fail ở clean package do Maven Central 429 (hạ tầng), re-run tự động xanh. Bảng coverage in ở bước report-only trong log job Backend + Summary tab.
- [x] Bước "Coverage summary in job log" đã dry-run thành công trên máy dev (exit 0, in bảng 4 report offline/mysql/e2e/combined vào log + GITHUB_STEP_SUMMARY); chờ attached vào run CI thật.
- [ ] Danh sách artefact: `backend-tests-coverage-jar`, `flutter-mobile-tests-coverage-build`, `flutter-web-tests-coverage-build`.
- [ ] Tỉ lệ test pass = 100% ở run chốt (rubric TC2.5 Mức 5).

## 4. Định danh môi trường test

- MySQL disposable: container gắn nhãn `travel-planner.test-disposable=true`, URL loopback `jdbc:mysql://127.0.0.1:<port>/…` — có guard test chặn DB ngoài loopback (`TestDatabaseIdentityGuard`).
- Không secret hardcode: credentials test cấp qua biến môi trường theo run (`run-disposable-tests.ps1`).
