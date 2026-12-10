# Giai đoạn 2.3 — Chất lượng kiểm thử và regression

Ngày: 10/12/2026. Nhánh `refactor/test-structure`, HEAD `996e6cc1debf753f2053324dad41ae09903286fd`.

**Trạng thái: triển khai một phần, chưa đạt nghiệm thu toàn bộ.** Web đạt mục tiêu line coverage. Backend/Mobile chưa đạt; Mobile có lỗi production do test mới phát hiện. MySQL Integration và Backend E2E chưa chạy vì Docker daemon không hoạt động. Không coi compile hoặc coverage là bằng chứng các test bị chặn đã đạt.

> Latest Mobile verification: section 13 records 705 passing tests, clean analyze and successful release APK after fixing all eight reported widget failures. Latest targeted Backend service verification is in section 12. Earlier sections preserve historical Stage 2.3/2.3.1 results and limits; MySQL/E2E remain unverified.

## 1. Baseline và phạm vi

- Dùng lại inventory, quality audit, change plan giai đoạn 2.1 và mapping/discovery 2.2; không kiểm toán hay di chuyển lại 219 file. Giữ nguyên các minh chứng cũ.
- Java 22.0.2, Maven Wrapper 3.9.16, Spring Boot 4.1.1; hai app dùng Flutter 3.47.7 / Dart 3.13.5. Đường dẫn: `backend`, `frontend/web`, `frontend/mobile` trong application root `Travel_Planner`.
- Baseline tương thích source đầu phiên: offline 439 lượt, 437 đạt/2 lỗi expectation; Web 166 đạt; Mobile 652 đạt. Con số 440 của 2.1 có thêm SMTP false pass khi thiếu cấu hình.
- Sau sửa hai oracle, đã chạy toàn bộ 439 test offline đạt và đo baseline JaCoCo trước khi mở rộng test. Flutter cũng đo lại baseline mới, không dùng số cũ để giả làm lần đo mới.
- Java tăng 902 → 946 khai báo (gồm parameterized template): thêm 41 offline, 2 E2E và 1 MySQL rollback. Offline tăng 45 lượt do parameterization: 439 → 484. 946 khai báo không đồng nghĩa đã chạy 946 lượt.
- Backend hiện có 127 file Java test/helper: unit 63, integration 29, api 27, e2e 1, support 7. Web 28 file `_test.dart`, Mobile 73. Không tạo thư mục rỗng.

## 2. Các thay đổi test thực tế

Đường dẫn Java trong bảng tính từ `backend/src/test/java/Travel_Planner/Travel_Planner`; Flutter tính từ `frontend/<app>/test`.

| File/suite | Nghiệp vụ và thay đổi | Kết quả |
|---|---|---|
| `unit/database/EntityMappingInventoryContractTest.java` | Bỏ oracle tổng số enum/MapsId/EmbeddedId lỗi thời. Kiểm tra enum thực tế dùng STRING; shared key chính xác của ConversationReadState, AnnouncementRead, NotificationActor, UserMessagingSettings; composite key/type và thuộc tính MapsId tham chiếu. Giữ kiểm tra Entity, PK và bảng duy nhất. | Đạt |
| `unit/database/SchemaModeConfigurationTest.java` | Kiểm tra placeholder và default resolve thành validate trong Environment không nhận system env/properties; giữ các rào chắn datasource/profile. Không thay development configuration. | Đạt |
| `integration/email/ManualSmtpSmokeIT.java` | Thay early return bằng JUnit assumption khi thiếu host/user/password/recipient; bỏ log thông tin giao nhận. Vẫn manual opt-in. | 1 skipped thật; không gửi mail |
| `unit/activity/ActivityCommentPreservationTest.java` | Bỏ Comment fixture không đi qua SUT và assertion chỉ kiểm tra đối tượng local. Giữ xóa mềm/thứ tự/budget và dùng verifyNoInteractions(comments). Test unit không còn giả làm bằng chứng lưu DB. | 2 đạt |
| `unit/itinerary/ItineraryCategoryServiceTest.java` | Thêm thiếu nguồn/thay thế, tự thay thế, activate giữ số gán; InOrder xác minh chuyển lịch trình trước disable. Mock không được coi là rollback DB. | 16 đạt, 4 mới |
| `unit/itinerary/ItineraryServiceTest.java` — mới | Auth/account status, ownership, category inactive, tạo ngày độc lập; budget 0 và chi phí add/edit/delete; ngày cuối, xóa mềm, reorder không ghi dở khi ID/order sai; visited chỉ chủ; clone ngày/activity/ContentObject độc lập và reset metrics/progress; chặn clone private; khách tăng view atomic còn chủ tự xem không tăng. | 28 đạt |
| `unit/itinerary/SavedItineraryServiceTest.java` — mới | Save theo user, idempotency ID/timestamp; duplicate insert rollback/retry transaction mới; lỗi integrity khác không bị nuốt; private/deleted/banned/inactive; unsave chỉ xóa quan hệ của user; pagination, rating/category/creator. Transaction manager mock chỉ chứng minh orchestration. | 13 đạt |
| `integration/itinerary/ItineraryCategoryRollbackIT.java` — mới | Transaction và MySQL thật; spy repository category để tiêm lỗi cuối. SQL xác minh bulk UPDATE đã chuyển category trong transaction, sau exception assignment/trạng thái phải rollback. Không mock service. | Compile đạt, runtime BLOCKED |
| `e2e/itinerary/ItineraryLifecycleE2ETest.java` — mới | 2 luồng HTTP thật ở random port, login qua Security và service/repository thật: tạo itinerary/activity/comment, budget, IDOR, xóa mềm itinerary/day/activity; SQL kiểm tra comment/ContentObject còn, HTTP không cho xem nội dung đã xóa. | Compile đạt, runtime BLOCKED |
| Web `unit/notification/announcement_admin_repository_test.dart` — mới | URL/query tiếng Việt, auth, pagination/filter, response sai, summary num/null, create/update/publish/cancel đúng endpoint/body, lỗi quyền. Repository thật, mock HTTP boundary. | 7 đạt |
| Web `widget/notification/admin_announcements_screen_test.dart` — mới | Session hết hạn, detail/retry, debounce/clear, validation/trim, create/edit/close; timestamp và lịch hết hạn; xác nhận publish/cancel, lỗi quyền, action published/expired. | 14 đạt |
| Web `widget/itinerary/itinerary_category_icons_test.dart` | Tái sử dụng suite cũ; thêm activate/deactivate thành công/thất bại, bắt buộc replacement khi có lịch trình, chưa xác nhận không POST, payload và reload. | Cả suite 7 đạt, 4 mới |
| Mobile `widget/community/post_detail_screen_test.dart` — mới | Detail/comments, 403/404 không lộ comments; like/unlike/guest; root/reply parent đúng; submit lỗi không tăng count; retry sau 503. | 8 đạt, 1 lỗi thật |
| Mobile `widget/messaging/user_search_screen_test.dart` — mới | Suggestions, min query, debounce/trim/clear, response cũ không ghi đè mới; retry và lỗi suggestions không chặn search. | 5 đạt |
| Mobile `widget/user/personal_info_screen_test.dart` — mới | View→edit→save, validation/normalize handle, session, giữ input khi lỗi và retry. Các luồng bị assertion render chặn, không được tính đạt. | 7 lỗi thật |

Không xóa suite nghiệp vụ cũ hoặc merge hai ứng dụng chỉ vì body giống nhau. Các suite đúng về auth/RBAC, friendship/privacy/block, conversation identity/read/share, notification grouping/read/actor/device-token isolation và schema guard được giữ. Không tuyên bố đã đóng mọi gap của quality audit; concurrency/persistence và nhiều nhánh service còn thiếu bằng chứng.

## 3. Discovery và các tầng kiểm thử

- Surefire vẫn gồm `*Test`, `*Tests`, `*IT`, loại filename E2ETest và tag `mysql-integration | manual-smtp | e2e`. IT không cần MySQL vẫn chạy offline.
- Failsafe chọn mysql-integration và các pattern trên; E2ETest khớp `*Test`, có cả mysql-integration/e2e nên không bị mất discovery hoặc chạy trùng offline. SMTP chỉ chạy bằng profile opt-in.
- Có 479 khai báo thuộc MySQL, bao gồm 2 E2E mới. Runtime chưa chạy; không có failsafe XML/exec mới. `clean test` đã biên dịch toàn bộ 127 file, loại stale classes từ đường dẫn cũ; regression cuối có 484 lượt.
- Flutter giữ phân loại unit/widget/integration theo scope thực tế. MockClient ở boundary không biến widget test thành E2E. Không tạo `integration_test/` rỗng hay dependency chỉ để đủ tầng.
- Chưa có application integration/device/browser mới. Entrypoint thật có Firebase/platform startup; môi trường backend dùng riêng và thiết bị/browser chưa được kiểm chứng. Không thêm production hook. Các component integration có sẵn trong Flutter test runner vẫn không phải full-system E2E.

## 4. Rà soát support và tính tương thích CI

| Helper hiện có | Consumer và quyết định |
|---|---|
| TestDatabaseCleaner | API/DB suites và E2E mới; giữ kiểm tra URL/schema/hostname trước DELETE và thứ tự FK, không tắt FK. |
| TestDatabaseIdentityGuard | Context customizer và guard tests; giữ run ID/user/loopback URL/hostname/version, cấm unwrap bypass. |
| TestDatabaseContextCustomizerFactory | Nạp gián tiếp qua META-INF/spring.factories, bọc DataSource trước singleton. Giữ. |
| DisposableSchemaProvisioner | Launcher gọi fully qualified name qua exec Maven; giữ identity/empty checks trước JPA create. |
| DestinationConsolidationRunnerJvmProcess | Child JVM kiểm tra named lock; giữ identity riêng và coordination. Không phải helper chết hoặc unit test. |
| SchemaMetadataTsvWriter | Schema rehearsal/contract tests; giữ literal-tab/null format. |
| ItineraryCategoryFixtures | Các API/DB suites, fixture idempotent; không phải DataSeeder runtime. |

Đã kiểm tra direct references, Spring factory, reflection/child process và launcher; không xóa helper chỉ vì MySQL bị chặn. Không tạo helper/framework mới, không mở visibility production. Launcher chỉ đổi Maven mặc định `.cmd` trên Windows / `mvnw` trên Unix; parser PowerShell đạt. DB/container guards và cleanup không bị nới.

Ubuntu/GitHub Actions chưa chạy thực tế. Wrapper có mode 100644 nên CI Linux cần chmod +x. Đây là readiness về source/command, chưa phải runtime chứng minh Ubuntu thành công.

## 5. Coverage mới, không thu hẹp mẫu số

JaCoCo 0.8.16 chỉ là Maven test tooling. Agent dùng property riêng Surefire/Failsafe và late evaluation, bảo toàn argLine hiện có. Mỗi nhóm có exec/report riêng; append=false tránh tích lũy lượt cũ. Không thêm business exclusion, không loại controller/entity/config/seeder để nâng tỷ lệ; giữ bộ lọc generated code mặc định của công cụ.

| Phạm vi | Trước 2.3 | Sau | Tăng điểm % | Kết luận |
|---|---:|---:|---:|---|
| Backend offline line | 5795/14713 = 39,39% | 6288/14713 = 42,74% | +3,35 | Chưa đạt 85–90% |
| Backend offline branch | 2636/8464 = 31,14% | 2819/8464 = 33,31% | +2,17 | Chưa đạt 75–85% |
| Backend MySQL Integration | Chưa đo | Chưa đo | N/A | BLOCKED |
| Backend combined | Chưa đo | Không tạo | N/A | Không merge với dataset thiếu/stale |
| Web line | 7588/9554 = 79,42% | 8138/9554 = 85,18% | +5,76 | Đạt khoảng 85–90% |
| Mobile line | 13728/20469 = 67,07% | 14434/20473 = 70,50% | +3,43 | Chưa đạt; lượt đo có 8 failure |

Flutter branch chưa đo, không ghi nhầm là đạt. Mobile coverage từ lượt lỗi chỉ dùng chẩn đoán, không được coi là bộ test nghiệm thu xanh.

Hai `test/flutter_test_config.dart` chỉ import toàn bộ lib và gọi testMain, không tạo test hoặc fake hits. Cần cập nhật danh sách import khi thêm/xóa thư viện. Mobile 2.1 có 68,57% trên 20018 dòng; baseline mới đưa thư viện chưa được nạp vào mẫu số 20469 dòng, nên không so trực tiếp phần trăm cũ với số mới. Chênh 4 dòng DA cuối Mobile do VM/LCOV thu được; không sửa source hoặc tự loại dòng để chuẩn hóa tỷ lệ.

Đối chiếu lib/SF: Web 77 file, 76 có LCOV; Mobile 172 file, 169 có LCOV. Các file thiếu chỉ chứa constants: Web app_colors.dart; Mobile app_colors.dart, app_spacing.dart, app_text_styles.dart. Không có dòng thực thi do VM báo; không tự gán chúng thành coverage hits. Không bỏ qua file nghiệp vụ chưa import.

### Backend core services (offline)

| Service | Before | After | 85% target |
|---|---:|---:|---|
| `AuthServiceImpl` | 67.50% | 81/120 = 67.50% | NOT MET |
| `ItineraryServiceImpl` | 23.13% | 559/947 = 59.03% | NOT MET |
| `ItineraryCategoryServiceImpl` | 74.32% | 59/74 = 79.73% | NOT MET |
| `SavedItineraryServiceImpl` | 0.00% | 142/145 = 97.93% | PASS |
| `PostServiceImpl` | 66.98% | 633/945 = 66.98% | NOT MET |
| `CommentServiceImpl` | 62.92% | 112/178 = 62.92% | NOT MET |
| `MessagingServiceImpl` | 72.94% | 469/643 = 72.94% | NOT MET |
| `NotificationServiceImpl` | 60.52% | 141/233 = 60.52% | NOT MET |
| `SocialNotificationServiceImpl` | 70.47% | 105/149 = 70.47% | NOT MET |

### Flutter web: production modules

| Module | Before | After | Delta (pp) |
|---|---:|---:|---:|
| `administrative_areas` | 82.54% | 1087/1317 = 82.54% | +0.00 |
| `audit_logs` | 91.55% | 542/592 = 91.55% | +0.00 |
| `auth` | 96.52% | 333/345 = 96.52% | +0.00 |
| `core` | 85.86% | 164/191 = 85.86% | +0.00 |
| `dashboard` | 93.72% | 582/621 = 93.72% | +0.00 |
| `itineraries` | 87.70% | 613/699 = 87.70% | +0.00 |
| `itinerary_categories` | 67.58% | 339/401 = 84.54% | +16.96 |
| `layout` | 90.35% | 459/508 = 90.35% | +0.00 |
| `locations` | 75.98% | 699/920 = 75.98% | +0.00 |
| `main.dart` | 80.56% | 29/36 = 80.56% | +0.00 |
| `moderation` | 78.07% | 1168/1496 = 78.07% | +0.00 |
| `notifications` | 0.00% | 481/556 = 86.51% | +86.51 |
| `profile` | 83.76% | 361/431 = 83.76% | +0.00 |
| `settings` | 92.02% | 219/238 = 92.02% | +0.00 |
| `shared` | 91.37% | 435/475 = 91.58% | +0.21 |
| `users` | 86.13% | 627/728 = 86.13% | +0.00 |

### Flutter mobile: production modules

| Module | Before | After | Delta (pp) |
|---|---:|---:|---:|
| `auth` | 67.34% | 1068/1586 = 67.34% | +0.00 |
| `collection` | 68.89% | 248/360 = 68.89% | +0.00 |
| `comments` | 60.18% | 340/565 = 60.18% | +0.00 |
| `core` | 81.95% | 412/493 = 83.57% | +1.62 |
| `explore` | 78.49% | 1372/1748 = 78.49% | +0.00 |
| `itinerary` | 77.95% | 4869/6246 = 77.95% | +0.00 |
| `location` | 78.08% | 513/657 = 78.08% | +0.00 |
| `main.dart` | 0.79% | 1/126 = 0.79% | +0.00 |
| `messaging` | 40.33% | 1181/2432 = 48.56% | +8.23 |
| `notifications` | 76.36% | 323/423 = 76.36% | +0.00 |
| `profile` | 43.64% | 929/1714 = 54.20% | +10.56 |
| `saved_itineraries` | 0.00% | 0/4 = 0.00% | +0.00 |
| `shared` | 89.55% | 985/1100 = 89.55% | +0.00 |
| `social` | 53.51% | 1595/2392 = 66.68% | +13.17 |
| `splash` | 95.37% | 598/627 = 95.37% | +0.00 |

## 6. Kết quả regression và build

| Kiểm tra | Passed | Failed | Errors | Skipped | Trạng thái |
|---|---:|---:|---:|---:|---|
| Backend offline, regression cuối | 484 | 0 | 0 | 0 | PASS, gồm unit/API offline/IT offline |
| SMTP opt-in, bỏ biến giao nhận khỏi child process | 0 | 0 | 0 | 1 | SKIPPED đúng, không gửi mail |
| MySQL, 479 khai báo | — | — | — | — | NOT EXECUTED / BLOCKED Docker |
| Backend E2E, 2 khai báo trong nhóm MySQL | — | — | — | — | NOT EXECUTED / BLOCKED Docker |
| Flutter Web | 191 | 0 | 0 | 0 | PASS |
| Flutter Mobile | 665 | 8 | 0 lỗi compile | 0 | FAIL; 652 test cũ vẫn đạt |
| Flutter analyze Web / Mobile | — | — | — | — | Cả hai PASS, no issues |
| Flutter pub get Web / Mobile | — | — | — | — | Cả hai PASS; không đổi pubspec/lock |
| flutter build web --release | — | — | — | — | PASS, build/web |
| flutter build apk --release | — | — | — | — | PASS, app-release.apk khoảng 60,4 MB |
| Launcher syntax | — | — | — | — | PASS trên Windows; chưa runtime Ubuntu |

Đã chạy clean compile/test-compile qua `mvnw clean test`; regression cuối `mvnw -B test`. Các lượt toàn bộ tiếp theo chỉ chạy sau bổ sung/sửa test hoặc analyze cần xác minh, không lấy lượt test chọn riêng làm coverage toàn hệ thống.

Build warnings Web về Wasm dry run và Android Kotlin migration không được dùng để tự nâng SDK/Gradle. APK build không xác nhận production signing hoặc app chạy đúng trên điện thoại. Không chạy điện thoại, SMTP/FCM hoặc API dịch vụ production thật; không khởi động backend development hoặc tác động DB development.

## 7. Defect và công việc chưa hoàn thành

1. **TP-TEST-UI-01 — PersonalInfoScreen:** mở tại 440×1600, theme thật và profile HTTP giả. Flutter báo 4 assertion ListTile nền/ink bị DecoratedBox màu nền che; dòng email tràn ngang ở viewport này. Nguồn là Container có BoxDecoration bao các ListTile bảo mật và `_readonlyRow` có Row không co giãn giá trị email. Cả 7 test mới ở màn hình này gặp lỗi render trước khi hoàn tất luồng. Không override FlutterError, nuốt exception hoặc skip/quarantine. Chưa sửa vì cấm production/UI changes.
2. **TP-TEST-UI-02 — PostDetailScreen:** GET lần đầu trả 503, `_post` còn null; `_buildBody` xét `(_isNotFound || _post == null)` trước `_errorMessage`, hiện không khả dụng/Quay lại nên nhánh Thử lại không tới được. Test `transient load failure can retry the same post` giữ expectation đúng về retry và đang fail; 8 test còn lại của suite đạt. Không sửa assertion để hợp thức hóa lỗi.
3. Docker Desktop Linux engine named pipe không tồn tại. Chỉ kiểm tra Docker info, không cài/sửa Docker/WSL, không thay bằng MySQL development hoặc H2. Compile không chứng minh rollback/concurrency/persisted E2E đạt.
4. Backend/Mobile và nhiều core module chưa đạt 85%; một số core Backend còn dưới 70%. Đây còn là gap unit/offline, **không quy toàn bộ cho Docker**: auth/current-user/password, itinerary location/filters/recommendations/visibility, notification read/grouping race, controller còn nhiều nhánh chưa chạm. Web tổng đạt nhưng không có nghĩa mọi module đều đạt.
5. Application integration/full-system E2E Flutter chưa có bằng chứng mới. Không gọi widget dùng fake/MockClient là E2E.

Không thể đánh dấu toàn bộ 2.3 hoàn tất hoặc CI green. Cần xử lý hai lỗi production theo phạm vi được phép, tiếp tục bổ sung gap test có giá trị, chạy lại Mobile, chạy MySQL/E2E trên môi trường dùng riêng rồi đo combined thật. Không tự động triển khai giai đoạn tiếp theo.

## 8. Lệnh CI có thể tái sử dụng, chưa tạo workflow

Dùng Java 22, Flutter SDK/lockfiles hiện tại và không đọc `.env` development. Hai Flutter app có thể dùng chung bước cài SDK/cache pub nhưng tách working-directory, test và LCOV.

Backend offline, từ `Travel_Planner/backend` trên Ubuntu:

```bash
chmod +x mvnw
./mvnw -B clean test
```

Output: target/surefire-reports, target/jacoco-offline.exec, target/site/jacoco-offline/{index.html,jacoco.xml,jacoco.csv}. Unit/API/IT offline thuộc lệnh này; không coi mọi IT đều cần MySQL.

MySQL + E2E **chỉ khi Docker khả dụng**, PowerShell 7 từ backend:

```powershell
./scripts/run-disposable-tests.ps1 -Runs 1
```

Ubuntu dùng `pwsh -NoProfile -File scripts/run-disposable-tests.ps1 -Runs 1`, sau chmod wrapper. Launcher tự cấp container/schema/user, từ chối DB override kế thừa, giữ ownership/loopback/tmpfs/identity/cleanup. Không gọi verify với JDBC development. Lệnh này chưa runtime thành công trong phiên.

Sau offline và integration **cùng source, cùng lượt verify an toàn** thực sự tạo đủ hai exec, kiểm tra tồn tại/timestamp rồi mới merge:

```powershell
./mvnw.cmd -B jacoco:merge@merge-executed jacoco:report@report-combined
```

Linux dùng ./mvnw. Merge execution data, không cộng tỷ lệ; trong phiên không chạy merge vì thiếu integration dataset. Chưa bật gate giả hoặc ignore failures.

Mỗi app Flutter tại frontend/web hoặc frontend/mobile:

```bash
flutter pub get
flutter analyze
flutter test --coverage
```

Web: `flutter build web --release`; Mobile: `flutter build apk --release`. CI vẫn đỏ ở 8 Mobile test mới, không dùng continue-on-error. SMTP/FCM thật để ngoài CI mặc định và chỉ opt-in riêng.

Nguồn công cụ: [JaCoCo prepare-agent](https://www.jacoco.org/jacoco/trunk/doc/prepare-agent-mojo.html), [JaCoCo release changes](https://www.jacoco.org/jacoco/trunk/doc/changes.html). Ubuntu/GitHub Actions/emulator/browser/deploy chưa kiểm chứng; không tạo workflow, Dockerfile hoặc triển khai hosting.

## 9. Minh chứng và Git

- Giữ raw evidence ở backend/target/surefire-reports, target/site/jacoco-offline, target/quality-{initial,regression,smtp-opt-in}.log; hai frontend/*/coverage và build/quality-*.log. XML/LCOV baseline giữ trong output tương ứng để so trước/sau; không chép toàn bộ target/build/source vào artifacts. Tool clean có thể tái tạo/xóa output; baseline chính thức 2.1/2.2 được bảo toàn.
- Đây là báo cáo tổng hợp mới duy nhất. Chỉ append development log tiếng Anh theo AGENTS.md; không tạo catalog/report từng case, audit framework/script hoặc cache Python.
- So SHA-256 743 file Backend/src/main, Mobile/lib, Web/lib với đầu phiên: 0 thay đổi. Git diff production, .env/.env.example/.gitignore rỗng; pubspec/lock không đổi. 2.3 chỉ sửa pom test tooling, launcher executable mặc định, tests/config, báo cáo và log.
- 219 đường dẫn xóa/thư mục test mới từ 2.2 có trước phiên, được giữ nguyên, không phải 2.3 xóa hàng loạt test. 2.3 có 4 Java test file và 5 Flutter test file mới; tái sử dụng suite cũ, không dựng framework.
- git diff --check đạt; cảnh báo LF→CRLF là cảnh báo line ending. Không đổi Git configuration; không stage, commit, push, merge, reset, clean hoặc switch branch.

## 10. Stage 2.3.1 - Test Pyramid rebalance (2026-12-10)

This section supersedes earlier numbers for the current source. Earlier 2.1, 2.2 and 2.3 evidence is preserved. **Acceptance is not complete:** the whole-backend/mobile 85-90% targets and every important service's 80% target have not all been achieved. MySQL/E2E runtime and full combined coverage remain blocked by the missing Docker daemon; this is not reported as a runtime pass or as the reason for the remaining independent unit-coverage gaps.

### 10.1 Scope, reuse and execution boundaries

- Branch: `refactor/test-structure`; baseline commit `996e6cc1debf753f2053324dad41ae09903286fd`. Existing uncommitted reorganization/artifacts retained. No stage, commit, push, merge, branch switch, reset or git clean.
- Official backend roots are now only unit, integration, e2e and support. All 27 previous api suites moved into integration with package updates and their HTTP/database assertions preserved. The previous api package does not survive as stale compiled classes: Maven clean was run before regression.
- Existing suites extended first: AuthSecurityTest, AdministrativeAreaValidatorTest, ClientIpResolverTest, CommentThreadServiceTest, ItineraryServiceTest, MessagingShareTest, CommunityPostServiceTest, NotificationServiceImplTest, SocialNotificationServiceImplTest, ProviderFailureAndResilienceTest, LocationRankingServiceTest and PlaceServiceTest.
- Existing RatingBlockAccessTest renamed and expanded as RatingServiceTest; AdminAnnouncementPushTest renamed and expanded as AdminAnnouncementServiceTest. The publication test no longer claims that a mock event verifies after-commit delivery: it verifies publication for the real after-commit listener. The DB transaction boundary remains an integration concern.
- New unit suites are limited to previously uncovered responsibilities: SystemSettingService, AdminAuditLogService (reader; the existing AuditLogServiceTest is the writer), UserSessionService, PasswordResetService, EmailVerificationService, EmailService, RouteService, LocationRateLimiter, FavoriteService and ItineraryPlaceService. LocationServiceTest is a cohesive split of a provider/resilience suite that mixed provider transport and service orchestration; its three existing unit cases were moved, not copied indefinitely. No Additional/Extra/Coverage/Phase test files.
- Mobile reuses comments_notifier_test.dart, message_share_contract_test.dart and chat_screen_test.dart. It tests pagination/retry/authentication, in-flight duplicate submission, disposal safety, comment tombstones, exact API method/path/token/payload, read cursors, request permissions, settings and independent badge responses. No production UI or API changes.
- Three misleading message tests previously tested locally copied merge/sort/read-cursor algorithms. Their scenarios now execute the real ChatScreen with repository/realtime fakes: REST/realtime deduplication, out-of-order realtime delivery and monotonic peer-read cursors. All three passed before the local algorithm copies were removed. The ordering scenario respects the backend REST ordering contract and exercises the production realtime merge.
- Real local MIME/template rendering uses SpringTemplateEngine, matching the existing application dialect; a bare TemplateEngine initially failed because OGNL is not a production dependency. No dependency was added. JavaMailSender is mocked and no email was delivered. Missing mock-generated Activity IDs were corrected in the new fixtures rather than changing production mapping.

### 10.2 Proven conversions and scope preserved

39 MySQL-tagged declarations were transferred only after the unit destination passed. Assertions and scenario data were retained; deterministic unit IDs replace a generated database fixture ID where the numeric value is irrelevant. Original copies were then removed. This does not remove transaction, query, native SQL, constraint, lock, rollback, race, HTTP security or application-startup coverage.

| Original integration suite | Cases transferred | Unit destination | Remaining integration purpose |
|---|---:|---|---|
| AdministrativeAreaMigrationRunnerIT | 5 | AdministrativeAreaValidatorTest | Native import, persisted checksum/corruption, idempotency and independent-connection locks |
| LocationServiceIT | 14 provider transport/failure/parsing cases | ProviderFailureAndResilienceTest | HTTP validation, rate-limit filter and response secret protection |
| LocationServiceIT | 6 service cache/fallback cases | LocationServiceTest | Endpoint behavior retained; no cache test requires persisted rows |
| LocationServiceIT | 3 Bucket4j capacity/key isolation cases | LocationRateLimiterTest | Actual HTTP 429/filter integration retained |
| LocationServiceIT | 5 trusted proxy parsing cases | ClientIpResolverTest | Security filter wiring remains covered by HTTP tests |
| RouteServiceIT | 1 deterministic cache-key case | RouteServiceTest | Persisted waypoint queries, authorization, snapshots and HTTP endpoints retained |
| LocationSearchAndFilteringIT | 1 pure ranking + 1 radius validation | LocationRankingServiceTest / PlaceServiceTest | Real spatial query, hierarchy expansion, quarantine and endpoint tests retained |
| EmailVerificationDeliveryIT | 3 local mail adapter cases | EmailServiceTest | Registration token persistence, resend replacement, verified state/JWT and expiry deletion retained |

The other three LocationService unit scenarios were split out of ProviderFailureAndResilienceTest after all nine destination cases passed; they are not counted as MySQL conversions. Database fixtures, cleanup and @Nested lifecycle of retained cases were preserved. Empty nested holders after conversion were removed. No tests were hidden under support.

Precise transferred method IDs:

- **CONVERT_TO_UNIT** AdministrativeAreaMigrationRunnerIT: `testValidateSourceData_RejectsProvinceWithParent`, `testValidateSourceData_RejectsCommuneWithoutParent`, `testValidateSourceData_RejectsDuplicateProvinceCode`, `testValidateSourceData_RejectsMissingParent`, `testValidateSourceData_RejectsInvalidAreaType`.
- **CONVERT_TO_UNIT** LocationServiceIT: `provider_nearbyDisabled_returnsServiceUnavailable`, `provider_searchCoordinates_missingDroppedZeroPreserved`, `provider_upstream429_throwsRateLimitExceeded`, `provider_upstream5xx_throwsBadGateway`, `provider_upstreamTimeout_throwsGatewayTimeout`, `search_sendsVietnameseLanguageParam`, `search_withCoordinates_generatesProximityViewbox`, `searchParser_prioritizesVietnameseName`, `searchParser_preservesNativeBrandNames`, `search_deduplicatesIdenticalResults`, `reverseGeocode_sendsVietnameseLanguageParam`, `search_handlesUnaccentedVietnameseQuery`, `provider_unconfiguredKey_returnsEmptyList`, `provider_upstream404_returnsEmptyList`, `search_caching_hit`, `reverse_caching_hit`, `reverse_coordinateRounding_cacheHitAndProviderConsistency`, `unconfiguredProvider_doesNotPopulateCache`, `search_twoStage_decomposesComTamLongXuyen_andFiltersOutDistantSaigonResults`, `search_twoStage_returnsFallbackLocalityWhenNoPoiInArea`, `rateLimiter_guestThreshold`, `rateLimiter_authenticatedThreshold`, `rateLimiter_keyIsolation`, `resolveIp_trustedProxy_usesForwardedHeader`, `resolveIp_untrustedDirectIp_ignoresForwardedHeader`, `resolveIp_ipv6Loopback_trusted`, `resolveIp_portsAndQuotesAndBrackets_cleaned`, `resolveIp_malformedAndUnknownParts_skipsToFirstValid`.
- **CONVERT_TO_UNIT** RouteServiceIT: `testCacheKeyDeterminism`.
- **CONVERT_TO_UNIT** LocationSearchAndFilteringIT: `testPoiQueryRanking_AdministrativePenalizedAndNoSystemBoost`, `testSpatialDiscovery_RadiusValidation`.
- **CONVERT_TO_UNIT** EmailVerificationDeliveryIT: `testEmailSender_invokedWithCorrectRecipient`, `testSmtpFailure_handledGracefullyWithoutCrashing`, `testSimulationMode_whenMailDisabled`.

### 10.3 Retained MySQL case decisions

The following compact per-file inventory names every retained case, so a class-level decision does not silently drop a case. KEEP_INTEGRATION means preserve its current database/application boundary, not that MySQL runtime passed. Preservation is provisional where runtime cannot be confirmed. Policy-only coverage has been added independently without replacing persisted assertions. NEEDS_REVIEW cases remain executable under the original opt-in group: no safe deletion or offline-context conversion is claimed.


<details>
<summary>KEEP_E2E - ItineraryLifecycleE2ETest (2 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `loginCreateActivityBudgetOwnershipAndSoftDeletion` - KEEP_E2E.
- `deletingActivityThenDayPreservesStoredDiscussionButHidesItFromHttp` - KEEP_E2E.

</details>

<details>
<summary>KEEP_INTEGRATION - ActivityLocationIT (30 declarations)</summary>

Canonical snapshot persistence and hierarchy/owner/visited isolation across API and stored entities.

- `createActivity_canonicalPlace_success` - KEEP_INTEGRATION.
- `createActivity_customLocation_success` - KEEP_INTEGRATION.
- `createActivity_customLocation_coordinatesOnly_success` - KEEP_INTEGRATION.
- `createActivity_noLocation_success` - KEEP_INTEGRATION.
- `activityImage_createAndLegacyUpdate_preservesImage` - KEEP_INTEGRATION.
- `createActivity_conflictDestinationAndCustomCoords_throwsBadRequest` - KEEP_INTEGRATION.
- `createActivity_unpairedLatitude_throwsBadRequest` - KEEP_INTEGRATION.
- `createActivity_unpairedLongitude_throwsBadRequest` - KEEP_INTEGRATION.
- `createActivity_customNameWithoutCoordinates_throwsBadRequest` - KEEP_INTEGRATION.
- `createActivity_latitudeOutOfBounds_throwsBadRequest` - KEEP_INTEGRATION.
- `createActivity_longitudeOutOfBounds_throwsBadRequest` - KEEP_INTEGRATION.
- `updateActivity_transitionCustomToCatalogDestination_clearsStaleCustomFields` - KEEP_INTEGRATION.
- `updateActivity_transitionCatalogToCustomLocation_clearsStaleDestination` - KEEP_INTEGRATION.
- `updateActivity_transitionCustomToNoLocation_clearsAllLocationFields` - KEEP_INTEGRATION.
- `updateActivity_partialUpdateWithoutLocation_preservesExistingSnapshot` - KEEP_INTEGRATION.
- `updateActivity_changeLocation_updatesSnapshot` - KEEP_INTEGRATION.
- `activityWithHiddenDestination_viewableAndEditable` - KEEP_INTEGRATION.
- `destinationModifiedOrDeleted_activitySnapshotRemainsUnchanged` - KEEP_INTEGRATION.
- `existingActivityWithNullCustomFields_retrievedSuccessfully` - KEEP_INTEGRATION.
- `createActivity_nonOwner_forbidden` - KEEP_INTEGRATION.
- `updateAndDeleteActivity_nonOwner_forbidden` - KEEP_INTEGRATION.
- `createActivity_dayMismatch_notFound` - KEEP_INTEGRATION.
- `createActivity_unauthenticated_unauthorized` - KEEP_INTEGRATION.
- `updateActivity_withSameDestinationId_preservesSnapshotCoordinates` - KEEP_INTEGRATION.
- `activityEntity_usesCanonicalLocationFields` - NEEDS_REVIEW.
- `activityVisitStatus_isOwnerOnlyAndHiddenFromOtherViewers` - KEEP_INTEGRATION.
- `copiedItinerary_visitProgressIsIndependent` - KEEP_INTEGRATION.
- `activityFromSavedPlace_visitProgressIsIndependent` - KEEP_INTEGRATION.
- `activityVisitStatus_mismatchedDay_notFound` - KEEP_INTEGRATION.
- `activityVisitStatus_privateGrantCannotChangeOwnerProgress` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminAuditLogControllerIT (5 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `security_RbacEnforced` - KEEP_INTEGRATION.
- `pagination_StableCompoundOrder` - KEEP_INTEGRATION.
- `filters_IndividualCombinedAndDateValidation` - KEEP_INTEGRATION.
- `detail_MasksSnapshotsAndDoesNotMutate` - KEEP_INTEGRATION.
- `immutability_NoMutationEndpoints` - KEEP_INTEGRATION.

</details>

<details>
<summary>NEEDS_REVIEW - AdminCommunityControllerIT (11 declarations)</summary>

Full Spring HTTP context has a mocked business service or no direct DB assertion. A future isolated HTTP slice should prove security/filter parity before removing MySQL opt-in; retained unchanged here.

- `getPosts_admin_success` - NEEDS_REVIEW.
- `getPosts_regularUser_forbidden` - NEEDS_REVIEW.
- `getPostById_admin_success` - NEEDS_REVIEW.
- `moderatePost_admin_success` - NEEDS_REVIEW.
- `purgePost_admin_success` - NEEDS_REVIEW.
- `getReports_admin_success` - NEEDS_REVIEW.
- `getReportById_admin_success` - NEEDS_REVIEW.
- `resolveReport_viaQueryParam_success` - NEEDS_REVIEW.
- `resolveReport_viaJsonBody_success` - NEEDS_REVIEW.
- `getMediaAssets_admin_success` - NEEDS_REVIEW.
- `retryMediaAsset_admin_success` - NEEDS_REVIEW.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminDashboardControllerIT (2 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `security_RbacEnforced` - KEEP_INTEGRATION.
- `summaryAndAnalytics_ExactDatabaseCountsAndRangeValidation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdministrativeAreaControllerIT (8 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testGetAllProvinces_Returns34Provinces` - KEEP_INTEGRATION.
- `testGetChildren_ValidParentCode_ReturnsChildren` - KEEP_INTEGRATION.
- `testGetChildren_InvalidParentCode_Returns404` - KEEP_INTEGRATION.
- `testSearch_ExactAndNormalized` - KEEP_INTEGRATION.
- `testSearch_Disambiguation_IncludesParentContext` - KEEP_INTEGRATION.
- `testSearch_EmptyOrBlankQuery_ReturnsEmptyList` - KEEP_INTEGRATION.
- `testGetByCode_ValidCode_ReturnsDetail` - KEEP_INTEGRATION.
- `testGetByCode_NotFound_Returns404` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdministrativeAreaMigrationRunnerIT (11 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testMigrationAndImport_ImportsAllProvincesAndCommunes` - KEEP_INTEGRATION.
- `testOfficialSubdivisionDistribution_matchesDecree388` - KEEP_INTEGRATION.
- `testCriticalMappings_HanoiHcmcAndSpecialZones` - KEEP_INTEGRATION.
- `testDetectsDatabaseCorruption_WhenNameDirectlyModifiedInDbWithoutMetadataChange` - KEEP_INTEGRATION.
- `testDetectsDatabaseCorruption_WhenParentDirectlyModifiedInDbWithoutMetadataChange` - KEEP_INTEGRATION.
- `testDefaultDisabledAndNoMetadataTableCreated` - KEEP_INTEGRATION.
- `testMigrationRunner_IsIdempotentOnRepeatedExecutions` - KEEP_INTEGRATION.
- `testAdvisoryLockAcquisitionAndRelease` - KEEP_INTEGRATION.
- `testAdvisoryLock_TwoConnections_SecondConnectionBlocksOrTimesOut` - KEEP_INTEGRATION.
- `testDatabaseCorruption_TamperProvinceNameAndVerifyRejectionAndRestoration` - KEEP_INTEGRATION.
- `testTwoIndependentRunners_ConcurrentExecution_OneAcquiresAndOtherWaitsOrBypasses` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdministrativeAreaRepositoryIT (5 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testOfficialCodeUniqueness` - KEEP_INTEGRATION.
- `testEntityMappingAndLifecycleHooks` - KEEP_INTEGRATION.
- `testParentChildRelationship` - KEEP_INTEGRATION.
- `testFindByCodeAndParentCode` - KEEP_INTEGRATION.
- `testSearchDisambiguation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminItineraryControllerIT (8 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `security_nonAdminAndAnonymous_rejected` - KEEP_INTEGRATION.
- `listAndFilter_returnsPublicOnly_andRejectsPrivateList` - KEEP_INTEGRATION.
- `publicDetail_returnsReadOnlyDetails` - KEEP_INTEGRATION.
- `moderateItinerary_hideAndRestore_successAndValidation` - KEEP_INTEGRATION.
- `moderateItinerary_whenAuditFails_rollsBackStatus` - KEEP_INTEGRATION.
- `privateInspection_enforcesReportAndReason_andLogsStrictAudit` - KEEP_INTEGRATION.
- `privateInspection_whenAuditFails_neverLeaksPayload` - KEEP_INTEGRATION.
- `migrationRunner_isIdempotent` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminNamedLockMySqlIT (3 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `otherSessionCannotEnterUntilCommitAndPoolReuseDoesNotLeak` - KEEP_INTEGRATION.
- `unrelatedProfileWriteCannotRestoreStaleAdminRole` - KEEP_INTEGRATION.
- `exceptionRollsBackBeforeOtherSessionCanAcquire` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminPlaceAdministrativeAreaControllerIT (10 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testPreviewResolution_Admin` - KEEP_INTEGRATION.
- `testResolveAndLink_Admin` - KEEP_INTEGRATION.
- `testLinkManually_Success` - KEEP_INTEGRATION.
- `testLinkManually_QuarantinedBacNinh_Rejected` - KEEP_INTEGRATION.
- `testUnlink_Success` - KEEP_INTEGRATION.
- `testBatchResolve_Admin` - KEEP_INTEGRATION.
- `testSecurity_Unauthenticated` - KEEP_INTEGRATION.
- `testSecurity_NonAdmin` - KEEP_INTEGRATION.
- `testGetCoverageStats_AdminAndSecurity` - KEEP_INTEGRATION.
- `testBatchResolve_MaxChunkAndIdempotentRetry` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminSeedIdempotencyIT (4 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testSeedAdminWhenDatabaseEmpty` - KEEP_INTEGRATION.
- `testSeedAdminWhenNamAdminAlreadyExists` - KEEP_INTEGRATION.
- `testMultipleStartupRunsIdempotency` - KEEP_INTEGRATION.
- `testInconsistentDataHandledSafely` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminSettingsControllerIT (4 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `security_RbacAndAllowlist` - KEEP_INTEGRATION.
- `validation_RejectsInvalidValuesAndUnknownKeys` - KEEP_INTEGRATION.
- `updateSetting_PersistsAndRecordsStrictAudit` - KEEP_INTEGRATION.
- `maintenanceMode_Enforces503AndAdminBypass` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminUserConcurrencyIT (9 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `selfDemotionWithAnotherActiveAdmin_succeeds` - KEEP_INTEGRATION.
- `antiSelfBan_rejected` - KEEP_INTEGRATION.
- `lastAdminDemotion_rejected` - KEEP_INTEGRATION.
- `lastAdminBan_rejected` - KEEP_INTEGRATION.
- `concurrentDemotion_actorPrivilegeMaintained_invariantMaintained` - KEEP_INTEGRATION.
- `concurrentPromoteAndDemote_success` - KEEP_INTEGRATION.
- `concurrentBanAndDemote_lastAdminProtected` - KEEP_INTEGRATION.
- `actorLosesPrivilegeWhileWaitingForMutex_rejected` - KEEP_INTEGRATION.
- `retryableOrchestration_retriesLockContentionAcrossAopProxy` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AdminUserControllerIT (8 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `entityOwnedAdminIndexIsAvailableWithoutLegacyGuardTable` - KEEP_INTEGRATION.
- `rbac_blocksUnauthenticatedAndRegularUsers` - KEEP_INTEGRATION.
- `getUsers_admin_supportsFiltersAndHidesSensitiveFields` - KEEP_INTEGRATION.
- `getUserDetail_admin_returnsDetailAndSessions` - KEEP_INTEGRATION.
- `banAndUnban_revokesJwtAndRecordsStrictAudit` - KEEP_INTEGRATION.
- `promoteAndDemote_revokesSessionsAndRecordsAudit` - KEEP_INTEGRATION.
- `revokeSessions_endpoint_invalidatesJwtAndAudits` - KEEP_INTEGRATION.
- `strictAuditFailure_rollsBackUserStatusAndSessionRevocation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AuditLogMigrationRunnerIT (3 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `testSchemaCompleteness` - KEEP_INTEGRATION.
- `testIdempotency` - KEEP_INTEGRATION.
- `testAdvisoryLockIsolation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AuditLogProductionValidationIT (1 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `existingAuditLogMappingIsValidatedWithoutSchemaMutation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AuditLogRepositoryIT (6 declarations)</summary>

HTTP/RBAC with persisted audit/admin mutations, catalog/lock/metadata invariants; mock service HTTP suites explicitly flagged below.

- `strictAudit_persistsEndToEndToDatabase` - KEEP_INTEGRATION.
- `strictAudit_realTransactionBoundary_rollsBackBusinessChangeOnAuditFailure` - KEEP_INTEGRATION.
- `bestEffortTelemetry_failureDoesNotRollbackBusinessTransaction` - KEEP_INTEGRATION.
- `appendOnly_repositoryAndEntity_preventDeleteAndUpdate` - KEEP_INTEGRATION.
- `stablePagination_ordersByCreatedAtDescLogIdDesc` - KEEP_INTEGRATION.
- `securityBoundary_noPublicOrMutationAuditEndpointsExposed` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - DataSeederIT (8 declarations)</summary>

Full application startup/health or persisted seed idempotency and mapping preservation.

- `shouldSeedAllTablesSuccessfully` - KEEP_INTEGRATION.
- `shouldBeIdempotentOnRepeatedRuns` - KEEP_INTEGRATION.
- `shouldPreservePreExistingUser` - KEEP_INTEGRATION.
- `shouldHandleDuplicatePlaceNamesSafely` - KEEP_INTEGRATION.
- `sameNameDifferentAddressAt30Meters_neverMerged` - KEEP_INTEGRATION.
- `multipleProvidersForSamePlace_preserved` - KEEP_INTEGRATION.
- `proximityFallbackUnderAndOver50Meters` - KEEP_INTEGRATION.
- `repeatedSeedingPreservesExactMappingCount` - KEEP_INTEGRATION.

</details>

<details>
<summary>NEEDS_REVIEW - HealthControllerIT (1 declarations)</summary>

Full Spring HTTP context has a mocked business service or no direct DB assertion. A future isolated HTTP slice should prove security/filter parity before removing MySQL opt-in; retained unchanged here.

- `healthCheckShouldReturnOkAndJson` - NEEDS_REVIEW.

</details>

<details>
<summary>KEEP_INTEGRATION - TravelPlannerApplicationIT (1 declarations)</summary>

Full application startup/health or persisted seed idempotency and mapping preservation.

- `contextLoads` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - AuthControllerIT (40 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `register_validData_shouldReturn201AndRequiresVerification` - KEEP_INTEGRATION.
- `register_blankFields_shouldReturn400AndValidationErrors` - KEEP_INTEGRATION.
- `register_invalidEmailAndShortPassword_shouldReturn400` - KEEP_INTEGRATION.
- `register_duplicateUsername_shouldReturn409Conflict` - KEEP_INTEGRATION.
- `register_duplicateEmail_shouldReturn409Conflict` - KEEP_INTEGRATION.
- `login_withUsername_shouldReturn200AndToken` - KEEP_INTEGRATION.
- `login_withEmail_shouldReturn200AndToken` - KEEP_INTEGRATION.
- `login_wrongPassword_shouldReturn401` - KEEP_INTEGRATION.
- `login_nonExistentUser_shouldReturn401` - KEEP_INTEGRATION.
- `login_bannedUser_shouldReturn403Forbidden` - KEEP_INTEGRATION.
- `login_inactiveUser_shouldReturn403Forbidden` - KEEP_INTEGRATION.
- `security_healthEndpoint_shouldRemainPublic` - KEEP_INTEGRATION.
- `security_otherEndpointsWithoutToken_shouldBeProtectedAndReturn401` - KEEP_INTEGRATION.
- `security_adminEndpoint_withoutToken_shouldReturn401` - KEEP_INTEGRATION.
- `security_adminEndpoint_withUserRole_shouldReturn403Forbidden` - KEEP_INTEGRATION.
- `security_adminEndpoint_withAdminRole_shouldPassSecurity` - KEEP_INTEGRATION.
- `getCurrentUser_withValidToken_shouldReturn200AndUserResponseAndNoPassword` - KEEP_INTEGRATION.
- `getCurrentUser_withoutToken_shouldReturn401` - KEEP_INTEGRATION.
- `getCurrentUser_withExpiredToken_shouldReturn401` - KEEP_INTEGRATION.
- `getCurrentUser_withTamperedToken_shouldReturn401` - KEEP_INTEGRATION.
- `getCurrentUser_whenUserBannedAfterTokenIssued_shouldReturn401` - KEEP_INTEGRATION.
- `register_whenUsernameContainsSpaces_shouldReturn400` - KEEP_INTEGRATION.
- `register_whenUsernameContainsSpecialCharacters_shouldReturn400` - KEEP_INTEGRATION.
- `cors_whenAllowedOrigin_shouldReturnCorsHeaders` - KEEP_INTEGRATION.
- `cors_whenUntrustedOrigin_shouldNotAllowCorsHeaders` - KEEP_INTEGRATION.
- `login_rateLimiting_shouldReturn429WhenLimitExceeded` - KEEP_INTEGRATION.
- `register_rateLimiting_shouldReturn429WhenLimitExceeded` - KEEP_INTEGRATION.
- `login_nonExistentUser_shouldHaveIdenticalErrorMessageToWrongPassword` - KEEP_INTEGRATION.
- `login_unverifiedUser_shouldReturn403Forbidden` - KEEP_INTEGRATION.
- `verifyEmail_validOtp_shouldReturn200AndToken` - KEEP_INTEGRATION.
- `verifyEmail_invalidOtp_shouldReturn400AndIncrementAttempts` - KEEP_INTEGRATION.
- `verifyEmail_maxAttemptsExceeded_shouldBurnTokenAndReturn400` - KEEP_INTEGRATION.
- `verifyEmail_expiredOtp_shouldReturn400` - KEEP_INTEGRATION.
- `verifyEmail_alreadyVerifiedUser_shouldReturn400Or409` - KEEP_INTEGRATION.
- `resendVerification_validEmail_shouldReturn200AndCooldown` - KEEP_INTEGRATION.
- `resendVerification_cooldownNotElapsed_shouldReturn429TooManyRequests` - KEEP_INTEGRATION.
- `resendVerification_nonExistentEmail_shouldReturn200GenericSuccess` - KEEP_INTEGRATION.
- `rateLimiting_verifyEmail_exceedsCapacity_shouldReturn429` - KEEP_INTEGRATION.
- `rateLimiting_resendVerification_exceedsCapacity_shouldReturn429` - KEEP_INTEGRATION.
- `database_foreignKeyChecks_shouldRemainStrictlyEnabled` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - GoogleAuthControllerIT (6 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `googleAuth_missingIdToken_returns400` - KEEP_INTEGRATION.
- `googleAuth_newUser_returns200AndJwt` - KEEP_INTEGRATION.
- `googleAuth_existingLocalAccount_returns409Conflict` - KEEP_INTEGRATION.
- `googleAuth_existingLinkedUser_returns200` - KEEP_INTEGRATION.
- `googleLink_unauthenticated_returns401` - KEEP_INTEGRATION.
- `googleLink_authenticated_returns200` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PasswordResetAndChangePasswordIT (12 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `testForgotPassword_antiEnumeration` - KEEP_INTEGRATION.
- `testForgotPassword_resendCooldown` - KEEP_INTEGRATION.
- `testResetPassword_success` - KEEP_INTEGRATION.
- `testResetPassword_wrongOtpAndBurn` - KEEP_INTEGRATION.
- `testResetPassword_passwordPolicyAndSamePassword` - KEEP_INTEGRATION.
- `testChangePassword_jwtRevocation` - KEEP_INTEGRATION.
- `testLegacyTokenCompatibility` - KEEP_INTEGRATION.
- `testJwtTokenVersion_strictEqualityScenarios` - KEEP_INTEGRATION.
- `testResetPassword_exactOtpExpirationBoundaryClock` - KEEP_INTEGRATION.
- `testEmailVerification_exactOtpExpirationBoundaryClock` - KEEP_INTEGRATION.
- `testLegacyUserMigrationAndAuthentication` - KEEP_INTEGRATION.
- `testThreeStepForgotPasswordFlow_andRelaxedPasswordPolicy` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PasswordResetConcurrencyIT (2 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `testConcurrentReset_onlyOneSucceeds` - KEEP_INTEGRATION.
- `testConcurrentWrongOtp_burnsToken` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PasswordResetMigrationRunnerIT (3 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `testSchemaCompleteness` - KEEP_INTEGRATION.
- `testIdempotency` - KEEP_INTEGRATION.
- `testAdvisoryLockIsolation` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - SessionManagementIT (9 declarations)</summary>

HTTP/JWT/session state, persisted OTP attempts, replay/expiry/token revocation or migration locks; transaction/concurrency kept.

- `login_createsSessionAndValidToken` - KEEP_INTEGRATION.
- `logout_revokesSession_subsequentRequestsReturn401` - KEEP_INTEGRATION.
- `getSessions_returnsSessionsWithCurrentSessionFlag` - KEEP_INTEGRATION.
- `revokeSession_revokesOnlyTargetDevice` - KEEP_INTEGRATION.
- `revokeSession_crossUser_returnsForbidden` - KEEP_INTEGRATION.
- `revokeOthers_revokesAllExceptCurrent` - KEEP_INTEGRATION.
- `revokeAll_revokesAllSessions` - KEEP_INTEGRATION.
- `changePassword_revokesAllOldSessions_andSyncsStatus` - KEEP_INTEGRATION.
- `resetPassword_revokesAllOldSessions_andSyncsStatus` - KEEP_INTEGRATION.

</details>

<details>
<summary>NEEDS_REVIEW - CommunityControllerIT (9 declarations)</summary>

Full Spring HTTP context has a mocked business service or no direct DB assertion. A future isolated HTTP slice should prove security/filter parity before removing MySQL opt-in; retained unchanged here.

- `getPublicFeed_publicAccess_success` - NEEDS_REVIEW.
- `getUnreadTotal_authenticated_success` - NEEDS_REVIEW.
- `createPost_authenticated_success` - NEEDS_REVIEW.
- `likePost_authenticated_success` - NEEDS_REVIEW.
- `addComment_authenticated_success` - NEEDS_REVIEW.
- `getPostCommentReplies_authenticated_success` - NEEDS_REVIEW.
- `getPostCommentRoots_authenticated_success` - NEEDS_REVIEW.
- `moderatePost_admin_success` - NEEDS_REVIEW.
- `moderatePost_nonAdmin_forbidden` - NEEDS_REVIEW.

</details>

<details>
<summary>KEEP_INTEGRATION - JpaDisposableSchemaRehearsalIT (1 declarations)</summary>

Live disposable datasource identity, Hibernate/schema contracts and real JPA/media persistence.

- `createThenValidateDoesNotChangeDisposableMetadata` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PostServiceJpaIT (2 declarations)</summary>

Live disposable datasource identity, Hibernate/schema contracts and real JPA/media persistence.

- `testCreatePostHttp` - KEEP_INTEGRATION.
- `testUpdatePostKeepOldAndAddNewMedia` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - TestDatabaseContextCustomizerIT (1 declarations)</summary>

Live disposable datasource identity, Hibernate/schema contracts and real JPA/media persistence.

- `wrapsSpringDatasourceAndVerifiesLiveDisposableIdentity` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - EmailChangeIT (6 declarations)</summary>

Persisted pending/verified email identities, token replacement/burn and race behavior; pure adapter cases converted separately.

- `requestEmailChange_unauthenticated_returns401` - KEEP_INTEGRATION.
- `requestEmailChange_wrongPassword_returns401` - KEEP_INTEGRATION.
- `requestEmailChange_sameEmail_returns400` - KEEP_INTEGRATION.
- `requestEmailChange_alreadyTaken_returns409` - KEEP_INTEGRATION.
- `requestEmailChange_validRequest_createsPendingRequest` - KEEP_INTEGRATION.
- `verifyEmailChange_validOtp_updatesEmailAndPreservesGoogleIdentity` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - EmailVerificationConcurrencyIT (4 declarations)</summary>

Persisted pending/verified email identities, token replacement/burn and race behavior; pure adapter cases converted separately.

- `testConcurrentVerification_onlyOneSucceeds` - KEEP_INTEGRATION.
- `testConcurrentWrongOtp_burnsToken` - KEEP_INTEGRATION.
- `testConcurrentResend_enforcesCooldown` - KEEP_INTEGRATION.
- `testExpiredOtp_cannotBeVerified` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - EmailVerificationDeliveryIT (4 declarations)</summary>

Persisted pending/verified email identities, token replacement/burn and race behavior; pure adapter cases converted separately.

- `testRegistration_triggersOtpCreationAndPersistence` - KEEP_INTEGRATION.
- `testResendVerification_enforcesCooldownAndGeneratesNewToken` - KEEP_INTEGRATION.
- `testVerificationSuccess_activatesAccountAndIssuesJwt` - KEEP_INTEGRATION.
- `testExpirationBoundary_rejectsExpiredToken` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - CloneConcurrencyAndRollbackIT (2 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testConcurrentClone_TenSimultaneousRequests_IncrementsReuseCountExactlyTen` - KEEP_INTEGRATION.
- `testCloneRollback_FailureMidWay_RollsBackAllDataAndPreservesBaseline` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - FavoriteControllerIT (11 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `addFavorite_Success_Returns201AndIncrementsCounter` - KEEP_INTEGRATION.
- `addFavorite_AlreadyFavorited_Returns200Idempotent` - KEEP_INTEGRATION.
- `addFavorite_SelfFavorite_Returns400` - KEEP_INTEGRATION.
- `addFavorite_PrivateItinerary_Returns404` - KEEP_INTEGRATION.
- `addFavorite_DeletedItinerary_Returns404` - KEEP_INTEGRATION.
- `removeFavorite_Success_Returns200AndDecrementsCounter` - KEEP_INTEGRATION.
- `removeFavorite_NotFavorited_Returns200Idempotent` - KEEP_INTEGRATION.
- `getUserFavorites_Success_ReturnsPaginatedList` - KEEP_INTEGRATION.
- `getUserFavorites_ExcludesDeletedItineraries` - KEEP_INTEGRATION.
- `favorite_Unauthenticated_Returns401` - KEEP_INTEGRATION.
- `duplicateFavoriteRequestsKeepOneRelationshipAndStableCounter` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - ItineraryCategoryRollbackIT (1 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `failedCategorySaveRollsBackAlreadyMovedItineraries` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - ItineraryCloneIT (11 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testClonePublicItinerary_Success` - KEEP_INTEGRATION.
- `testCloneAnonymous_ReturnsUnauthorized` - KEEP_INTEGRATION.
- `testClonePrivateItinerary_OtherUser_ReturnsForbidden` - KEEP_INTEGRATION.
- `testClonePrivateItinerary_Owner_Success` - KEEP_INTEGRATION.
- `testCloneNonExistent_ReturnsNotFound` - KEEP_INTEGRATION.
- `testCloneDeleted_ReturnsNotFound` - KEEP_INTEGRATION.
- `testCloneBannedUser_ReturnsUnauthorized` - KEEP_INTEGRATION.
- `testCloneDaysAndActivities_DeepCopy` - KEEP_INTEGRATION.
- `testCloneItineraryPlaces_PreservedWithoutDuplicatingPlaces` - KEEP_INTEGRATION.
- `testModifyClone_DoesNotAffectOriginal` - KEEP_INTEGRATION.
- `testCloneMultipleTimes_IncrementsReuseCount` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - ItineraryControllerIT (26 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testPublicDiscoveryAsGuest` - KEEP_INTEGRATION.
- `testPublicDiscoveryAsAuthenticatedUser` - KEEP_INTEGRATION.
- `testExclusionOfPrivateItineraries` - KEEP_INTEGRATION.
- `testExclusionOfHiddenAndDeletedItineraries` - KEEP_INTEGRATION.
- `testExclusionOfBannedUserItineraries` - KEEP_INTEGRATION.
- `testKeywordSearchAcrossFields` - KEEP_INTEGRATION.
- `testEmptyAndWhitespaceKeyword` - KEEP_INTEGRATION.
- `testIndividualFilters` - KEEP_INTEGRATION.
- `testMultiFilterCombination` - KEEP_INTEGRATION.
- `testInvalidFilterValidation` - KEEP_INTEGRATION.
- `testSorting` - KEEP_INTEGRATION.
- `testPaginationBoundaries` - KEEP_INTEGRATION.
- `testDtoDoesNotLeakSensitiveFields` - KEEP_INTEGRATION.
- `testAverageRatingCalculation` - KEEP_INTEGRATION.
- `testSecurityRegression` - KEEP_INTEGRATION.
- `testMinRatingFilterAndValidation` - KEEP_INTEGRATION.
- `testWildcardCharacterEscaping` - KEEP_INTEGRATION.
- `testVietnameseSearch` - KEEP_INTEGRATION.
- `testInvalidTokenHandling` - KEEP_INTEGRATION.
- `testFutureSubPathsRequireAuthentication` - KEEP_INTEGRATION.
- `testStablePaginationSorting` - KEEP_INTEGRATION.
- `testRecommendationsForGuest` - KEEP_INTEGRATION.
- `testRecommendationsForAuthenticatedUser` - KEEP_INTEGRATION.
- `testGetItineraryDetail_WhenAuthenticated_IncludesContextualFlags` - KEEP_INTEGRATION.
- `testGetItineraryDetail_WhenAnonymous_ContextualFlagsAreDefault` - KEEP_INTEGRATION.
- `testGetOwnItineraryDetail_DoesNotIncrementViewCount` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - ItineraryCrudIT (11 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testUnauthenticatedAccessRejected` - KEEP_INTEGRATION.
- `testCreateItinerarySuccess` - KEEP_INTEGRATION.
- `testCreateItineraryValidationErrors` - KEEP_INTEGRATION.
- `testGetMyItineraries` - KEEP_INTEGRATION.
- `testUpdateItineraryOwnership` - KEEP_INTEGRATION.
- `testSoftDeleteItinerary` - KEEP_INTEGRATION.
- `testDayManagement` - KEEP_INTEGRATION.
- `testCannotDeleteLastDay` - KEEP_INTEGRATION.
- `testActivityWithAndWithoutPlace` - KEEP_INTEGRATION.
- `testCrossResourceTamperingRejected` - KEEP_INTEGRATION.
- `testReorderActivitiesSuccess` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - ItineraryPlaceIT (21 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testSavePlace_Success` - KEEP_INTEGRATION.
- `testGetSavedPlaces_Success` - KEEP_INTEGRATION.
- `testGetAllSavedPlaces_Success` - KEEP_INTEGRATION.
- `testRemovePlace_Success` - KEEP_INTEGRATION.
- `testSavePlace_DuplicateConflict_Throws409` - KEEP_INTEGRATION.
- `testSamePlaceInMultipleItineraries` - KEEP_INTEGRATION.
- `testItineraryMultiplePlaces` - KEEP_INTEGRATION.
- `testSavePlace_Unauthorized_NonOwner_Throws403` - KEEP_INTEGRATION.
- `testRemovePlace_Unauthorized_NonOwner_Throws403` - KEEP_INTEGRATION.
- `testSavePlace_Anonymous_Throws401` - KEEP_INTEGRATION.
- `testRemovePlace_Anonymous_Throws401` - KEEP_INTEGRATION.
- `testSavePlace_ItineraryNotFound_Throws404` - KEEP_INTEGRATION.
- `testSavePlace_PlaceNotFound_Throws404` - KEEP_INTEGRATION.
- `testSavePlace_PlaceInactiveOrHidden_Throws400` - KEEP_INTEGRATION.
- `testRemovePlace_NotSaved_Throws404` - KEEP_INTEGRATION.
- `testDeleteItineraryPlace_DoesNotDeletePlaceEntity` - KEEP_INTEGRATION.
- `testDeleteItineraryPlace_DoesNotAlterActivity` - KEEP_INTEGRATION.
- `testDeleteItineraryPlace_DoesNotAffectOtherItineraries` - KEEP_INTEGRATION.
- `testGetSavedPlaces_PrivateItineraryAccessControl` - KEEP_INTEGRATION.
- `testAddActivity_AutomaticallyLinksItineraryPlace` - KEEP_INTEGRATION.
- `testGetAllSavedPlaces_GracefullyBackfillsFromActivitiesWhenEmpty` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - RatingControllerIT (15 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `rateItinerary_Success_FirstTime_Returns201AndIncrementsCounter` - KEEP_INTEGRATION.
- `rateItinerary_Success_ReRating_Returns200AndUpdatesScore` - KEEP_INTEGRATION.
- `rateItinerary_SelfRating_Returns400` - KEEP_INTEGRATION.
- `rateItinerary_InvalidScore_Zero_Returns400` - KEEP_INTEGRATION.
- `rateItinerary_InvalidScore_Six_Returns400` - KEEP_INTEGRATION.
- `rateItinerary_PrivateItinerary_Returns404` - KEEP_INTEGRATION.
- `rateItinerary_DeletedItinerary_Returns404` - KEEP_INTEGRATION.
- `rateItinerary_Unauthenticated_Returns401` - KEEP_INTEGRATION.
- `rateItinerary_BannedUser_Returns401` - KEEP_INTEGRATION.
- `getUserRating_WhenRated_ReturnsScoreAndDetails` - KEEP_INTEGRATION.
- `getUserRating_WhenNotRated_ReturnsRatedFalse` - KEEP_INTEGRATION.
- `getRatingSummary_Public_ReturnsAverageAndDistribution` - KEEP_INTEGRATION.
- `deleteRating_Success_Returns200AndDecrementsCounter` - KEEP_INTEGRATION.
- `deleteRating_NotRated_Returns404` - KEEP_INTEGRATION.
- `repeatedRatingUpdatesKeepOneRelationshipAndStableCounter` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - SampleItineraryPlaceMigrationRunnerIT (2 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `testBackfillSampleItineraryPlaces_SuccessAndIdempotency` - KEEP_INTEGRATION.
- `testRun_ApplicationArguments` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - SavedItineraryControllerIT (12 declarations)</summary>

Persisted ownership/filtering, deep-copy independence, counters, rollback, saved associations and cross-resource HTTP behavior.

- `saveItinerary_Success_Returns201` - KEEP_INTEGRATION.
- `saveItinerary_AlreadySaved_Returns200Idempotent` - KEEP_INTEGRATION.
- `saveItinerary_OwnItinerary_Success_Returns201` - KEEP_INTEGRATION.
- `saveItinerary_OwnItinerary_PrivateOrHidden_Returns400` - KEEP_INTEGRATION.
- `saveItinerary_PrivateItinerary_OtherUser_Returns404` - KEEP_INTEGRATION.
- `saveItinerary_DeletedItinerary_Returns404` - KEEP_INTEGRATION.
- `unsaveItinerary_Success_Returns200` - KEEP_INTEGRATION.
- `unsaveItinerary_NotSaved_Returns200Idempotent` - KEEP_INTEGRATION.
- `getSavedItineraries_Success_ReturnsPaginatedList` - KEEP_INTEGRATION.
- `getSavedItineraries_SilentFilter_HidesUnavailableItineraries` - KEEP_INTEGRATION.
- `getSavedItineraries_Preservation_RestoredItineraryReappears` - KEEP_INTEGRATION.
- `saveItinerary_Unauthenticated_Returns401` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - MediaCleanupTransactionIT (6 declarations)</summary>

Transactional row claims, unique concurrent ownership and persisted retries/dead-letter state.

- `testScheduledCleanup_claimsBatchInsideTransactionAndDeletes` - KEEP_INTEGRATION.
- `testClaimBatch_runsModifyingQueryInsideTransaction` - KEEP_INTEGRATION.
- `testEmptyBatch_handlesGracefully` - KEEP_INTEGRATION.
- `testConcurrentCleanup_noCollisions` - KEEP_INTEGRATION.
- `testExternalDeletionFailure_schedulesRetryAndDoesNotMarkDeleted` - KEEP_INTEGRATION.
- `testExternalDeletionExhaustedRetries_marksDeadLetter` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - MessagingStorageIT (5 declarations)</summary>

Exact schema/FKs, share identity, redaction and grant persistence; cannot prove these with mocked repositories.

- `freshSchemaHasOnlyRequestedColumns` - KEEP_INTEGRATION.
- `shareKeepsObjectIdentityDistinctBatchCountAndBusinessIds` - KEEP_INTEGRATION.
- `softDeletionRedactsHistoryWithoutDeletingMessageOrObject` - KEEP_INTEGRATION.
- `revokingPrivateItineraryGrantRedactsPreviewButKeepsShareHistory` - KEEP_INTEGRATION.
- `existingPurgeCascadeIsBlockedByNewShareForeignKeyInsteadOfDeletingHistory` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - NotificationDatabaseIT (17 declarations)</summary>

Persistent feed/receipt/grouping/query behavior, ownership watermarks and concurrent retry/read races.

- `activeAnnouncementIsVisibleToFutureUsersAndOnlyExplicitOpenCreatesReceipt` - KEEP_INTEGRATION.
- `cancelledAndExpiredAnnouncementsAreExcludedFromFeedAndUnreadCount` - KEEP_INTEGRATION.
- `adminActionNotificationPersistsActionActorTargetAndPublicReason` - KEEP_INTEGRATION.
- `systemFilterAndApiNormalizeLegacyModerationRows` - KEEP_INTEGRATION.
- `adminOnlyActionHistoryQueryReturnsMatchingActionRows` - KEEP_INTEGRATION.
- `announcementReadApiRequiresAuthenticationAndAdminMutationIsRoleProtected` - KEEP_INTEGRATION.
- `adminCanCreatePublishAndCancelAnnouncementWithAuditedLifecycle` - KEEP_INTEGRATION.
- `adminAnnouncementSearchMatchesBodyWithoutStatusFilter` - KEEP_INTEGRATION.
- `mysqlSchemaSupportsCreateIdempotentFeedAndReadOperations` - KEEP_INTEGRATION.
- `postLikesGroupByUtcDayAndUnlikeOnlyChangesUnreadGroups` - KEEP_INTEGRATION.
- `unlikingFinalActorDeletesOnlyTheUnreadLikeGroup` - KEEP_INTEGRATION.
- `readAllMarksOnlyRowsOwnedByTheCurrentUser` - KEEP_INTEGRATION.
- `cursorPagesAreStableAndTypeFilterIsAppliedInDatabase` - KEEP_INTEGRATION.
- `concurrentRetriesForSameRecipientAndEventCreateOneRow` - KEEP_INTEGRATION.
- `concurrentFirstLikesCreateOneGroupAndOneMembershipPerActor` - KEEP_INTEGRATION.
- `readAllRacingWithLikeKeepsBothActorsAndAValidReadBoundary` - KEEP_INTEGRATION.
- `httpApiRequiresAuthenticationAndScopesReadOperationsToPrincipal` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - DestinationConsolidationCrossProcessMySqlIT (2 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `independentProcessesSerializeThenRerunIdempotently` - KEEP_INTEGRATION.
- `abruptJvmTerminationReleasesLockAndFailedTransactionRollsBackForRetry` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - LocationSearchAndFilteringIT (15 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `testAdministrativeAreaSearch_ExactCode` - KEEP_INTEGRATION.
- `testAdministrativeAreaSearch_NormalizedDiacritics` - KEEP_INTEGRATION.
- `testAdministrativeAreaSearch_QuarantinedExclusion` - KEEP_INTEGRATION.
- `testAdministrativeAreaChildren_QuarantinedExclusion` - KEEP_INTEGRATION.
- `testPlaceFiltering_ProvinceLevelExpansion` - KEEP_INTEGRATION.
- `testPlaceFiltering_CommuneLevel` - KEEP_INTEGRATION.
- `testPlaceFiltering_QuarantinedCode_ReturnsEmpty` - KEEP_INTEGRATION.
- `testPlaceFiltering_AmbiguousPlacesIsolation` - KEEP_INTEGRATION.
- `testAdministrativeAreaPlacesEndpoint` - KEEP_INTEGRATION.
- `testPlaceFiltering_CombinedCategoryKeyword` - KEEP_INTEGRATION.
- `testLocationSearch_InternalCanonicalPriority` - KEEP_INTEGRATION.
- `testLocationSearch_InternalAdministrativeAreas` - KEEP_INTEGRATION.
- `testSpatialDiscovery_RadiusFiltering` - KEEP_INTEGRATION.
- `testSpatialDiscovery_PolarCoordinateClamping` - KEEP_INTEGRATION.
- `testSpatialEndpoint_InvalidRadiusThrowsBadRequest` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - LocationServiceIT (11 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `search_queryTooShort_badRequest` - KEEP_INTEGRATION.
- `search_queryBlank_badRequest` - KEEP_INTEGRATION.
- `search_queryTooLong_badRequest` - KEEP_INTEGRATION.
- `search_invalidLimit_badRequest` - KEEP_INTEGRATION.
- `search_clientCoordinatesIgnored_ok` - KEEP_INTEGRATION.
- `search_validQuery_ok` - KEEP_INTEGRATION.
- `reverse_missingCoordinates_badRequest` - KEEP_INTEGRATION.
- `reverse_latitudeOutOfBounds_badRequest` - KEEP_INTEGRATION.
- `reverse_longitudeOutOfBounds_badRequest` - KEEP_INTEGRATION.
- `endpoint_rateLimitExceeded_returns429` - KEEP_INTEGRATION.
- `apiKey_neverExposedInOutput` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PlaceAdministrativeAreaMigrationRunnerIT (4 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `testEnsureSchemaExists` - KEEP_INTEGRATION.
- `testTrustClassificationPopulated` - KEEP_INTEGRATION.
- `testAdvisoryLockAcquisitionAndRelease` - KEEP_INTEGRATION.
- `testRun_Idempotency` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - PlaceControllerIT (8 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `testPublicSearchPlaces` - KEEP_INTEGRATION.
- `testPublicGetPlaceById` - KEEP_INTEGRATION.
- `testAdminCreatePlaceAuthorization` - KEEP_INTEGRATION.
- `testAdminUpdatePlace` - KEEP_INTEGRATION.
- `testAdminDeletePlace` - KEEP_INTEGRATION.
- `testAdminGetPlacesFilter` - KEEP_INTEGRATION.
- `testResolvePlace_NewPlace_Success` - KEEP_INTEGRATION.
- `testResolvePlace_ExistingPlace_ReturnsExisting` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - RouteServiceIT (14 declarations)</summary>

SQL-backed catalog/spatial/snapshot consistency, mapping/migration locks and HTTP/filter wiring; independent provider/cache cases converted separately.

- `testExtractsValidCoordinatesInDisplayOrder` - KEEP_INTEGRATION.
- `testRoutingSucceedsWhenPlaceIsHidden` - KEEP_INTEGRATION.
- `testInsufficientWaypoints` - KEEP_INTEGRATION.
- `testCacheHitAvoidsDuplicateProviderCall` - KEEP_INTEGRATION.
- `testDynamicAssemblyStaleNameImmunity` - KEEP_INTEGRATION.
- `testCacheHitStillEnforcesAuthorizationAndIntegrity` - KEEP_INTEGRATION.
- `testHaversineFallbackOnProviderFailure` - KEEP_INTEGRATION.
- `testRejectsUnsupportedMode` - KEEP_INTEGRATION.
- `testRejectsCrossItineraryDay` - KEEP_INTEGRATION.
- `testUnauthenticatedAccess` - KEEP_INTEGRATION.
- `testNonOwnerCannotAccessPrivateItinerary` - KEEP_INTEGRATION.
- `testGetRouteEndpointWithoutAuth` - KEEP_INTEGRATION.
- `testGetRouteEndpointWithAuth` - KEEP_INTEGRATION.
- `testGetRouteEndpointCrossDayMismatch` - KEEP_INTEGRATION.

</details>

<details>
<summary>KEEP_INTEGRATION - UserHandleDatabasePersistenceIT (7 declarations)</summary>

Preserve current integration boundary pending runtime verification.

- `testFirstMessagingSettingsUpdatePersistsWithMapsId` - KEEP_INTEGRATION.
- `testRegistrationPersistsHandleInMySQL` - KEEP_INTEGRATION.
- `testLoginRetrievesPersistedHandle` - KEEP_INTEGRATION.
- `testSearchMatchesVietnameseNameWithoutDiacritics` - KEEP_INTEGRATION.
- `testUpdateProfileUpdatesHandleInMySQL` - KEEP_INTEGRATION.
- `testDuplicateHandleRejected` - KEEP_INTEGRATION.
- `testPublicProfileReadsHandleFromDatabaseAndHidesUsername` - KEEP_INTEGRATION.

</details>

The entity getter-only `activityEntity_usesCanonicalLocationFields` is explicitly NEEDS_REVIEW rather than being advertised as useful business coverage. No automatic removal was performed. The mocked-service HTTP contexts are also a remaining architectural gap, not evidence of a complete semantic audit or a fully minimized integration suite.

### 10.4 Commands and coverage separation

From backend:

```powershell
./mvnw.cmd -B test -Punit-tests
./mvnw.cmd -B test -Poffline-integration-tests
./mvnw.cmd -B test
# Only after Docker is available; launcher creates and checks its own disposable database:
./scripts/run-disposable-tests.ps1 -Runs 1 -TestProfile mysql-tests
./scripts/run-disposable-tests.ps1 -Runs 1 -TestProfile backend-e2e
```

Unit and offline integration use distinct Surefire includes and distinct JaCoCo exec/report paths. Mysql-tests disables offline execution and excludes e2e/manual-smtp; backend-e2e selects only the e2e tag. Default test remains the offline union; default verify preserves the previous MySQL/E2E opt-in and failsafe behavior. Integration is not synonymous with MySQL. Profiles must be selected separately, not combined in one Maven invocation. No failures are ignored, no business test is skipped to obtain green status and no threshold is falsely declared achieved.

`jacoco-unit`, `jacoco-offline-integration` and `jacoco-offline` are measured independently. MySQL/E2E/full-combined are NOT MEASURED. The existing explicit merge goals require actual default offline/integration data from the same production source; they were not invoked with missing/stale database data. Adding percentages from separate reports is invalid.


Two misleading integration method names were corrected without changing their bodies: FavoriteControllerIT.concurrentFavorite_HandledIdempotentlyWithoutCounterDrift -> duplicateFavoriteRequestsKeepOneRelationshipAndStableCounter; RatingControllerIT.concurrentRating_HandledIdempotently -> repeatedRatingUpdatesKeepOneRelationshipAndStableCounter. These are sequential duplicate HTTP calls, not concurrency proofs. Genuine lock/transaction/concurrent clone, OTP and notification tests remain retained.

### 10.5 Final regression and measured coverage

| Scope | Actual executions | Passed | Failed | Errors | Skipped | Status |
|---|---:|---:|---:|---:|---:|---|
| Backend true unit | 741 | 741 | 0 | 0 | 0 | PASS |
| Backend offline integration | 9 | 9 | 0 | 0 | 0 | PASS |
| Backend offline union (not all unit) | 750 | 750 | 0 | 0 | 0 | PASS |
| Backend MySQL integration | Not executed | - | - | - | - | BLOCKED: Docker daemon unavailable |
| Backend E2E | Not executed | - | - | - | - | BLOCKED: same disposable MySQL requirement |
| Flutter Web | 191 | 191 | 0 | 0 | 0 | PASS |
| Flutter Mobile | 701 | 693 | 8 | 0 | 0 | FAIL: same 8 production defects exposed in 2.3 |

Both Flutter analyze commands passed with no issues after fixing four braces-only lint findings in the newly added test code. Existing Stage 2.3 release APK/Web build evidence remains valid for unchanged production source; those release builds were not rerun for the subsequent test-only edits. No phone, emulator, live SMTP, real FCM or real provider API was used.

| Coverage dataset | Line coverage | Branch coverage | Interpretation |
|---|---|---|---|
| True unit before 2.3.1 | 6237/14713 = 42.39% | 2795/8464 = 33.02% | Same whole-production denominator; no DTO/entity/controller exclusion |
| True unit after 2.3.1 | 8521/14713 = 57.91% | 3859/8464 = 45.59% | Same whole-production denominator; no DTO/entity/controller exclusion |
| Offline integration alone | 354/14713 = 2.41% | 82/8464 = 0.97% | Same whole-production denominator; no DTO/entity/controller exclusion |
| Offline union | 8568/14713 = 58.23% | 3881/8464 = 45.85% | Same whole-production denominator; no DTO/entity/controller exclusion |
| MySQL / E2E / full combined | NOT MEASURED | NOT MEASURED | No synthetic percentage or stale merge |
| Mobile | 14594/20473 = 71.28% | Not measured by current LCOV | Includes unchanged production libraries through existing coverage harness |
| Web | 8138/9554 = 85.18% | Not measured by current LCOV | Maintained Stage 2.3 coverage |

No class or line was excluded to raise these percentages. All offline datasets include 282 JaCoCo-analyzed production classes and the same 14713 executable lines / 8464 branches. Do not compare the runtime count of parameterized Unit cases with a declaration count for unexecuted MySQL tests.

| Declaration scope | Java files | Test declarations | Actual runtime |
|---|---:|---:|---|
| Unit | 74 | 654 | 741 passed |
| Offline integration | 2 | 9 | 9 passed |
| MySQL integration (excluding E2E) | 53 | 438 | Blocked |
| E2E | 1 | 2 | Blocked |
| Manual SMTP | 1 | 1 | Opt-in, not executed in 2.3.1 |
| Support | 7 | 0 | Helpers only |

Total declarations: 1104, compared with 946 after 2.3. Unit declarations grew from 457 to 654; MySQL-tagged declarations including E2E decreased from 479 to 440 after 39 proven transfers. Actual offline Unit executions grew from 475 to 741; the offline union grew from 484 to 750. The 158 net new declarations include parameterized boundaries, not 158 new files. These counts are supporting evidence only; the assertions and remaining gaps below determine quality.

### 10.6 Business-class unit coverage and remaining gaps

The table lists important services with at least 75 executable lines. Values are measured from the final **unit-only** report, not from MySQL or the offline union. Zero/below-target classes are deliberately visible.

| Business class | Unit lines covered/total | Line coverage | Against 80% minimum |
|---|---:|---:|---|
| AdminAnnouncementServiceImpl | 80/81 | 98.77% | Met |
| AdminDashboardServiceImpl | 0/122 | 0.00% | Not met |
| AdminItineraryServiceImpl | 0/225 | 0.00% | Not met |
| AdminUserOrchestrationServiceImpl | 0/86 | 0.00% | Not met |
| AdministrativeAreaServiceImpl | 69/106 | 65.09% | Not met |
| AuditLogServiceImpl | 70/80 | 87.50% | Met |
| AuthServiceImpl | 111/120 | 92.50% | Met |
| CloudinaryImageUploadService | 30/151 | 19.87% | Not met |
| CommentServiceImpl | 173/178 | 97.19% | Met |
| EmailChangeServiceImpl | 0/102 | 0.00% | Not met |
| EmailServiceImpl | 130/134 | 97.01% | Met |
| EmailVerificationServiceImpl | 136/136 | 100.00% | Met |
| FavoriteServiceImpl | 146/146 | 100.00% | Met |
| FriendshipServiceImpl | 129/299 | 43.14% | Not met |
| GeographicFilterServiceImpl | 57/75 | 76.00% | Not met |
| GoogleAuthServiceImpl | 113/128 | 88.28% | Met |
| ItineraryPlaceServiceImpl | 114/126 | 90.48% | Met |
| ItineraryServiceImpl | 826/947 | 87.22% | Met |
| LocationRankingServiceImpl | 181/204 | 88.73% | Met |
| LocationServiceImpl | 245/399 | 61.40% | Not met |
| MediaCleanupService | 65/88 | 73.86% | Not met |
| MessagingServiceImpl | 518/643 | 80.56% | Met |
| NotificationServiceImpl | 200/233 | 85.84% | Met |
| PasswordResetServiceImpl | 163/167 | 97.60% | Met |
| PlaceAdministrativeAreaServiceImpl | 92/167 | 55.09% | Not met |
| PlaceNormalizationServiceImpl | 128/142 | 90.14% | Met |
| PlaceServiceImpl | 225/283 | 79.51% | Not met |
| PostServiceImpl | 823/945 | 87.09% | Met |
| PublicUserServiceImpl | 101/152 | 66.45% | Not met |
| QueryUnderstandingServiceImpl | 141/175 | 80.57% | Met |
| RatingServiceImpl | 165/168 | 98.21% | Met |
| RouteServiceImpl | 146/153 | 95.42% | Met |
| SavedItineraryServiceImpl | 142/145 | 97.93% | Met |
| SocialNotificationServiceImpl | 147/149 | 98.66% | Met |
| SystemSettingServiceImpl | 103/104 | 99.04% | Met |

Important remaining independent work includes AdminItineraryService, AdminDashboardService, AdminUserOrchestrationService, EmailChangeService, FriendshipService and the still-uncovered location/catalog/privacy branches. These gaps are not caused by Docker and are not marked complete. Messaging exceeds the 80% minimum but remains below the 85-90% core-service aspiration. Mobile remains substantially short of 85-90%; its widget-heavy test distribution has not been falsely relabeled as unit coverage. This delivery does not satisfy all acceptance criteria of 2.3.1.

The eight Mobile failures were re-executed and remain visible: seven personal_info_screen_test cases encounter the production ListTile/colored DecoratedBox diagnostic (and the account email row can overflow at narrow width); the post-detail retry case exposes the production null-post/unavailable branch taking precedence over the transient-error/retry branch. None is swallowed, skipped, weakened, or repaired by changing production code. Detailed earlier 2.3 root-cause evidence remains in this report.

### 10.7 Evidence, preservation and handoff

- Raw logs: backend/target/quality-231-{cycle1..cycle10,unit-final,offline-integration-final,offline-final}.log where generated; final scope totals in target/quality-231-final-results.json; JaCoCo XML/HTML under target/site/jacoco-{unit,offline-integration,offline}. Initial unit/full-offline snapshots remain target/quality-231-{unit,offline}-before.xml. Logs include intermediate test-fixture/configuration failures and their corrected final reruns; an intermediate failure is not the final result.
- Flutter raw output: frontend/{mobile,web}/build/quality-231-{analyze,tests}.log and coverage/lcov.info. Web 191/191, Mobile 693/701, analyzes clean. No duplicate baseline copies, per-case report files, copied build/target trees, Python dependencies or Python cache were added.
- SHA-256 comparison against 743 production files: zero changes. API, DTO, entity, UI, schema, development configuration, .env, .env.example, .gitignore and dependency lockfiles are unchanged. Guards remain enabled and no development database was accessed. Docker info failed at the missing dockerDesktopLinuxEngine named pipe; Docker was not installed, restarted or reconfigured.
- Maven clean removed stale compiled classes; every retained Java integration/E2E source compiles. That is not a runtime pass for blocked groups. New profile selection was verified by actual Unit/offline-integration/union execution and static configuration; MySQL/E2E profile runtime remains unverified. PowerShell launcher parser check passed.
- git diff --check passed. The working tree remains uncommitted and unstaged, with earlier user changes preserved. Development log appended in English as required by AGENTS.md; this is the only consolidated test report updated.
- Next safe verification when the environment is available: run the two disposable launcher profiles independently, inspect real DB failures, and produce full combined coverage only from matching executed datasets. Production fixes for the eight Mobile failures require a separate authorized scope. The remaining safe unit-coverage work listed above is still pending.


## 11. Backend business-test refactor - 2026-12-10

### 11.1 Scope and verified outcome

Follow-up to section 10, on the same branch `refactor/test-structure`, HEAD `996e6cc1debf753f2053324dad41ae09903286fd`. Existing inventory, source mappings and business requirements were reused; the baseline reports were not rewritten or duplicated. Current entities, services, controllers and DTOs were used to validate expectations. This follow-up changes Backend tests only, plus this existing report and the mandatory English development-log entry.

- Pure Unit: **839 passed**, zero failures/errors/skips; no Spring Boot/application-context test remains under `unit/`.
- Offline integration: **40 passed**, zero failures/errors/skips.
- Default offline regression: **879 passed**, zero failures/errors/skips.
- Packaging: `package -Punit-tests` passed on final test source; a clean compile/package was also executed during verification. All retained MySQL/E2E sources compile.
- Whole-Backend Unit line coverage: **10794/14713 (73.36%)**, up from **8521/14713 (57.91%)**. Unit branch coverage: **4445/8464 (52.52%)**, up from **3859/8464 (45.59%)**.
- Offline union line coverage: **11017/14713 (74.88%)**, up from 8568/14713 (58.23%); branch coverage **4508/8464 (53.26%)**.
- Full Unit+MySQL+E2E Combined coverage: **NOT MEASURED / BLOCKED**. The offline union is not relabeled as full Combined coverage. The 85-90% Combined aspiration is not claimed achieved.

The whole-Backend Unit target of at least 70% is met without changing the 14,713-line / 8,464-branch production denominator or adding exclusions. Important concrete services listed below reach at least 80%; core itinerary, post and messaging services reach the 85-90% range. Coverage is evidence of execution, not proof of database correctness or a defect-free system.

### 11.2 Business coverage and justified test responsibilities

| Module | Current behaviors protected | Layer that must remain real |
|---|---|---|
| Authentication/account | Registration/login, password reset, verification, Google identity, email-change normalization/OTP expiry/attempt limits, principal roles/status/token version, sessions/revocation | HTTP auth/security, persistence and transaction boundaries |
| User/profile | Public-only identity fields, blocked/inactive access, normalized handles, followers/following, follow/unfollow idempotency, relationship actions | MySQL visibility/search/relationship queries |
| Itinerary/day/activity | Ownership and access grants, public/private/deleted filtering, cloning, view counters, budget/day/activity changes, visit state and location snapshots | JPA mapping, content-object links, persistence and soft-delete queries |
| Categories | Name/icon validation, duplicates, activation, usage/deletion guard, admin filtering/pagination/counts | Unique constraints and real category query results |
| Place/admin area | Internal catalog, TomTom modes/session/bias, nearby validation/cache invalidation, provider fallback, geographic context, quarantine/auto/manual link, batch outcomes/statistics | Spatial and administrative queries, data consistency and constraint behavior |
| Community | Posts/media attachment, likes, comments/replies/visibility, moderation and reports, audited side effects | Post/media/comment persistence, HTTP security and rollback |
| Friendship/blocking | Request direction/recipient permissions, decline/cancel/unfriend, block cleanup, unblock ownership, batched messaging/privacy contexts | Concurrent relationship uniqueness and real visibility queries |
| Messaging/sharing | Request/inbox badges, unread/read cursor/sequence, pending/declined/accepted flows, grants/revocation, batch sharing/idempotency, current visible previews/media | Ordering/unique keys, concurrent sends, persistence, transactions and E2E lifecycle |
| Notifications | Grouping/read state, announcement/publication flows, device tokens, committed events, FCM payload/retries/batch limits/invalid-token distinction | Notification queries, transaction-after-commit and announcement dispatch |
| Admin/audit | Actor revalidation, private-inspection authorization/audit ordering, dashboard aggregation, user moderation/role/session orchestration, last-admin guard and strict audit/notice ordering | Named-lock concurrency, real JPQL, retry/new transactions and rollback |
| Media | File signatures/size/configuration, remote response/HTTP failures, asset ownership/state, compensating deletion, retry/dead letter/circuit lifecycle | Real persistence/claim concurrency; external HTTP boundary is mocked |
| Email/config/startup/schema | Template/email behavior, settings/defaults, startup gates, seed graph integrity and existing-user preservation, current entity/index/DDL ownership | SMTP remains explicit opt-in; JPA/MySQL mapping/bootstrap/rehearsal remains disposable-only |

**Existing files extended first:** `AuthSecurityTest`, `AdminUserModerationNotificationTest`, `AdminLockServiceTest`, `AdministrativeAreaManagementServiceTest`, `DataSeederStartupGateTest`, `ItineraryCategoryServiceTest`, `FriendshipPrivacyServiceTest`, `MessagingShareTest`, `PublicUserServiceTest`, `CloudinaryImageUploadServiceTest`, `MediaCleanupServiceTest`, `LocationServiceTest`, `GeographicFilterServiceTest`, `PlaceServiceTest`, and `PlaceAdministrativeAreaServiceTest`. These exercise real production services with mocked repository/provider boundaries; the subject under test is not mocked.

**Four new cohesive Unit suites:** `EmailChangeServiceTest`, `AdminDashboardServiceTest`, `AdminItineraryServiceTest`, `AdminUserOrchestrationServiceTest`. Related integration suites and existing unit responsibilities were inspected first; no suitable unit counterpart existed. No Additional/Coverage/Extra/Phase suites were created.

`DataSeederStartupGateTest` now also captures and validates seed definitions: encoded development passwords, preserved existing users, owners/categories, deleted-trip exclusion from day generation, activity ordering/time/cost/location snapshots, comment content-object targets and moderation states, valid unique rating pairs, and absence of self-follows. This is not an in-memory database framework and does not claim to verify JPA constraints or repeat-run persistence. Those remain in `DataSeederIT`.

### 11.3 Conversion, consolidation and removal decisions

| Before | Current result | Why / assertions preserved |
|---|---|---|
| `integration/admin/AdminCommunityControllerIT` + MySQL-tagged `integration/community/CommunityControllerIT`: 20 cases | One **offline** `CommunityControllerIT`: 19 cases | Same mocked PostService/MessagingService boundaries; explicit MVC fixture imports real SecurityConfig, method security, JWT and maintenance filters, controllers/advice. Per-test mock users retain usernames/roles. Asserts no DataSource bean; closes each context. GET/PATCH admin 403 assertions remain. One weaker duplicate moderation-success case merged into the case also checking moderationReason. |
| MySQL-tagged `integration/place/LocationServiceIT`: 11 cases | Same 11 cases run **offline** | Real controller, service, query understanding, ranking, cache, IP resolver, limiter and advice; only provider/repository boundaries mocked. Preserved HTTP validation/coordinate-ignore/rate-limit/error-content assertions. Removed unused persisted-user/JWT setup and teardown. No case asserted persistence or real SQL results. |
| `FirebaseFcmMessageSenderTest.dedicatedFcmPoolsDoNotReplaceDefaultAsyncExecutorUsedByEmail` under Unit | `integration/notification/FirebaseMessagingConfigurationIT`, unchanged assertion/fixture behavior | ApplicationContextRunner verifies bean/executor selection and belongs to offline integration. No matching offline configuration suite existed, justifying this one new integration file. Unit now contains no context-startup test. |
| Duplicate sequential favorite HTTP test in `FavoriteControllerIT` | Removed the duplicate method | Existing `addFavorite_AlreadyFavorited_Returns200Idempotent` already performs the same two requests and checks response flag/count plus one persisted relationship. No unique assertion lost. |
| Duplicate sequential rating HTTP test in `RatingControllerIT` | Merged into existing re-rating case, then removed duplicate method | Retained both responses, score/average/counter checks, persisted counter and the unique row-count assertion. No concurrency claim is inferred from two sequential requests. |
| `RunnerIndexOwnershipContractTest` | Renamed `EntityIndexOwnershipContractTest`, method likewise renamed | Current token/session/email-change index ownership is entity-based. All assertions retained; obsolete runner wording removed. |
| `MessagingShareTest.concurrentShare_idempotentGrantActivation` | Renamed `revokedGrantReactivationReusesExistingRelationship`, display/comment corrected | It invokes grant reactivation once with a mocked repository; it never proved concurrency. Assertion/fixture behavior retained. |

**No new MySQL-to-Unit transfer is claimed in this follow-up.** Service-only cases were added to/reused in Unit; the prior section-10 transfers remain historical. This follow-up moves 31 existing MySQL-tagged HTTP cases out of the database execution group, merging one duplicate into a stronger case, and removes two additional duplicate database methods. It also moves one Spring-context case from Unit to offline integration.

The old admin HTTP file was removed only after merging its useful methods into the retained community suite. No test was deleted merely for failing. No obsolete schema/helper deletion was invented: the current schema ownership, mapping, metadata TSV, Boot configuration discovery and database guard tests still protect actual code. All seven support helpers have active consumers, including `TestDatabaseContextCustomizerFactory` through `META-INF/spring.factories`; all are retained.

### 11.4 Pyramid, discovery and execution comparison

| Group | Files before / after | Declarations before / after | Runtime before / after |
|---|---|---|---|
| Unit | 74 / 78 | 654 / 733 | 741 / 839 passed |
| Offline integration | 2 / 5 | 9 / 40 | 9 / 40 passed |
| MySQL integration, excluding E2E | 53 / 50 | 438 / 405 | Blocked / Blocked |
| E2E | 1 / 1 | 2 / 2 | Blocked / Blocked |
| Manual SMTP | 1 / 1 | 1 / 1 | Not executed / Not executed |
| Support | 7 / 7 | 0 / 0 | Not executable tests |
| Offline union | - | 663 / 773 | 750 / 879 passed |

Total current Java declarations: **1181** (formerly 1104); current Java test/helper files: **142**. Unit declarations are the majority; parameterized runtime executions are reported separately rather than used as a substitute for business coverage. No assertions, fixture lifecycle or cleanup were dropped through the moves; the three duplicate methods above were explicitly consolidated.

Actual JUnit XML case identities were compared across separate final report directories: Unit and offline integration sets are disjoint; default regression equals their exact union (839 + 40 = 879), with no missing or duplicate execution. Existing Surefire/Failsafe includes and tag separation remain unchanged in this follow-up. `*Test`, `*Tests`, `*IT` and E2E suffixes remain discoverable; MySQL/manual/e2e exclusions stay in place. A clean build removed stale renamed/deleted compiled classes; neither retired RunnerIndexOwnershipContractTest nor AdminCommunityControllerIT remains in test output.

Logs and XML/HTML remain in normal ignored `backend/target/` output, not a duplicated artifacts set:

- `quality-backend-unit-final.log`, `surefire-reports/`, `site/jacoco-unit/`.
- `quality-backend-offline-integration-final.log`, `quality-offline-integration-reports/`, `site/jacoco-offline-integration/`.
- `quality-backend-offline-final.log`, `quality-offline-union-reports/`, `site/jacoco-offline/`.
- `quality-backend-docker.log`: actual Docker preflight failure.

### 11.5 Important concrete service Unit Line Coverage

Measured from final **unit-only** JaCoCo, including smaller security/grant/locking responsibilities. Query-building unit assertions do not replace real SQL/JPA integration tests. Dashboard mock-query tests establish aggregation/output behavior, not JPQL validity.

| Class | Covered/total lines | Unit line coverage |
|---|---:|---:|
| AdminAnnouncementServiceImpl | 80/81 | 98.77% |
| AdminAuditLogServiceImpl | 55/55 | 100.00% |
| AdminDashboardServiceImpl | 122/122 | 100.00% |
| AdminItineraryServiceImpl | 202/225 | 89.78% |
| AdminLockService | 43/53 | 81.13% |
| AdminUserOrchestrationServiceImpl | 86/86 | 100.00% |
| AdminUserTransactionalWorker | 107/114 | 93.86% |
| AdministrativeAreaServiceImpl | 97/106 | 91.51% |
| AuditLogServiceImpl | 70/80 | 87.50% |
| AuthServiceImpl | 111/120 | 92.50% |
| CloudinaryImageUploadService | 126/151 | 83.44% |
| CommentServiceImpl | 173/178 | 97.19% |
| DataSeeder | 1130/1230 | 91.87% |
| DeviceTokenServiceImpl | 24/26 | 92.31% |
| EmailChangeServiceImpl | 100/102 | 98.04% |
| EmailServiceImpl | 130/134 | 97.01% |
| EmailVerificationServiceImpl | 136/136 | 100.00% |
| FavoriteServiceImpl | 146/146 | 100.00% |
| FirebaseFcmMessageSender | 54/64 | 84.38% |
| FriendshipServiceImpl | 276/299 | 92.31% |
| GeographicFilterServiceImpl | 69/75 | 92.00% |
| GoogleAuthServiceImpl | 113/128 | 88.28% |
| ItineraryAccessGrantServiceImpl | 36/45 | 80.00% |
| ItineraryCategoryServiceImpl | 72/74 | 97.30% |
| ItineraryPlaceServiceImpl | 114/126 | 90.48% |
| ItineraryServiceImpl | 826/947 | 87.22% |
| LocationRankingServiceImpl | 181/204 | 88.73% |
| LocationServiceImpl | 327/399 | 81.95% |
| MediaCleanupService | 80/88 | 90.91% |
| MessagingServiceImpl | 547/643 | 85.07% |
| NotificationServiceImpl | 200/233 | 85.84% |
| PasswordResetServiceImpl | 163/167 | 97.60% |
| PlaceAdministrativeAreaServiceImpl | 142/167 | 85.03% |
| PlaceNormalizationServiceImpl | 128/142 | 90.14% |
| PlaceServiceImpl | 232/283 | 81.98% |
| PostServiceImpl | 823/945 | 87.09% |
| ProfileServiceImpl | 35/36 | 97.22% |
| PublicUserServiceImpl | 140/152 | 92.11% |
| QueryUnderstandingServiceImpl | 142/175 | 81.14% |
| RatingServiceImpl | 165/168 | 98.21% |
| RouteServiceImpl | 146/153 | 95.42% |
| SavedItineraryServiceImpl | 142/145 | 97.93% |
| SocialNotificationServiceImpl | 147/149 | 98.66% |
| SystemSettingServiceImpl | 103/104 | 99.04% |
| UserHandleServiceImpl | 44/51 | 86.27% |
| UserSessionServiceImpl | 71/71 | 100.00% |

### 11.6 Production risk, blocked execution and limits

- **Email-change OTP attempt persistence risk:** `EmailChangeServiceImpl.verifyEmailChange` saves attempts/EXPIRED/CANCELLED state and then throws a RuntimeException under plain `@Transactional`. Spring's rollback semantics imply these updates can be rolled back. Existing `EmailChangeIT.verifyEmailChange_validOtp_updatesEmailAndPreservesGoogleIdentity` now reloads the request after the incorrect-OTP HTTP transaction and requires attempts=1. This is an unsuppressed persistence regression oracle. It compiles but has **not run against MySQL**; the diagnosis is source-based, not a claimed observed DB failure/pass. Unit tests only prove object state/repository interaction. Production was not modified. Similar expiry/cancellation paths need verification when the disposable environment is available.
- Docker info was rechecked and failed at `npipe:////./pipe/dockerDesktopLinuxEngine` (pipe not found). The 405 MySQL integration and 2 E2E declarations remain **NOT EXECUTED / BLOCKED**, not skipped/passed runtime results. No database, container or system software was installed/reconfigured; development/production data was not touched.
- Full Combined 85-90% cannot be assessed without executed MySQL/E2E datasets. Long-tail provider parsing/resilience and configuration/controller/filter branches remain visible in the whole-Backend denominator. The offline pass does not validate live Firebase, Cloudinary, geocoding or SMTP operation.
- The Backend offline suite is suitable for a separate offline CI job, but database-dependent acceptance and the email-change persistence risk must be resolved before claiming full Backend acceptance. Previous Flutter findings are unchanged and outside this task.

### 11.7 Exact commands and scope preservation

From `Travel_Planner/backend` in PowerShell:

```powershell
# Pure unit + coverage + executable jar
./mvnw.cmd -B package -Punit-tests
# Explicit offline integration + coverage
./mvnw.cmd -B test -Poffline-integration-tests
# All offline tests, discovery union + coverage
./mvnw.cmd -B test
# Only on a working Docker engine: provision/attest/dispose dedicated MySQL
./scripts/run-disposable-tests.ps1 -Runs 1 -TestProfile mysql-tests
./scripts/run-disposable-tests.ps1 -Runs 1 -TestProfile backend-e2e
# Full matching offline+MySQL+E2E data using the default lifecycle in one disposable run
./scripts/run-disposable-tests.ps1 -Runs 1
# Only AFTER that full run actually succeeds on this same production source
./mvnw.cmd -B jacoco:merge@merge-executed jacoco:report@report-combined
```

For Linux CI, use `./mvnw` (make the wrapper executable); the existing launcher can run via `pwsh -NoProfile -File scripts/run-disposable-tests.ps1 -Runs 1 ...` on a runner with PowerShell and Docker. No workflow or Dockerfile was created. Do not use a development JDBC URL or bypass guards to make the blocked jobs run. Named mysql/e2e profiles produce separate datasets; the existing Combined merge targets the default full-run `jacoco-offline.exec` + `jacoco-integration.exec`, not arbitrary partial/stale data. Manual SMTP stays explicitly opt-in.

All existing seven support utilities, disposable target attestation/identity/loopback/ownership checks, development configuration and database guards remain unchanged in this follow-up. No dependency, Maven profile, JaCoCo exclusion, schema, entity, DTO/API or production source was changed. SHA-256 comparison against the task-start snapshot verifies 872 protected files unchanged (Backend production, Flutter production/tests and environment files). A concurrent `.gitignore` change adding `logs` was observed and preserved; this task did not edit it. Earlier user changes/reorganization/artifacts remain intact. No stage, commit, push, merge, branch switch, reset or git clean occurred. Git diff --check passed; existing LF/CRLF notices are not test failures.


## 12. Final targeted Backend service check - 2026-12-10

### 12.1 Scope and final verification

This is a targeted final business-service review, not another test reorganization. Read the existing JaCoCo results before editing tests. Kept services already covered at appropriate levels unchanged. No new test files, test moves, removals, Maven/discovery/exclusion changes or integration-test reductions were made.

Only two test sources changed: `unit/itinerary/ItineraryServiceTest.java` and `unit/notification/NotificationPushListenerTest.java`. Existing report/history and this task's mandatory development-log entry were updated. Current production, database/Entity/API, environment files and development configuration are unchanged; no stage/commit/push occurred.

| Verification | Previous | Final result |
|---|---:|---:|
| Pure Unit executions | 839 | **878 passed, 0 failures/errors/skips** |
| Offline integration executions | 40 | **40 passed, 0 failures/errors/skips** |
| Clean whole-Backend offline regression | 879 | **918 passed, 0 failures/errors/skips** |
| Unit Line Coverage | 10794/14713 (73.36%) | **10863/14713 (73.83%)** |
| Unit Branch Coverage | 4445/8464 (52.52%) | **4509/8464 (53.27%)** |
| Offline union Line Coverage | 11017/14713 (74.88%) | **11086/14713 (75.35%)** |
| Offline union Branch Coverage | 4508/8464 (53.26%) | **4572/8464 (54.02%)** |
| Clean Backend package | - | **BUILD SUCCESS**, executable jar produced |

The final commands actually executed were `clean package` (default offline set, includes regression and packaging), then `test -Punit-tests` and `test -Poffline-integration-tests` with separate XML report directories. The final XML case-identity sets are disjoint and their exact union equals the clean-run set: 878 + 40 = 918, without duplicates or omitted tests. All retained MySQL/E2E test sources compile; that is not a database runtime pass. Denominators remain 14,713 lines and 8,464 branches across 282 analyzed production classes.

### 12.2 Activity and Itinerary Day business-rule review

There is **no standalone ActivityService or ItineraryDayService in current production**. These operations belong to `ItineraryServiceImpl`. Its Unit Line Coverage increased from **826/947 (87.22%)** to **867/947 (91.55%)**. A percentage for the whole class is not substituted for inspecting its individual activity/day operations.

| Production method | Previous Unit lines | Final Unit lines | Final Unit branches |
|---|---:|---:|---:|
| addDay | 23/25 (92.00%) | 24/25 (96.00%) | 5/12 (41.67%) |
| updateDay | 18/19 (94.74%) | 19/19 (100.00%) | 5/8 (62.50%) |
| deleteDay | 13/14 (92.86%) | 14/14 (100.00%) | 5/6 (83.33%) |
| addActivity | 24/31 (77.42%) | 31/31 (100.00%) | 13/16 (81.25%) |
| updateActivity | 20/29 (68.97%) | 24/29 (82.76%) | 14/18 (77.78%) |
| deleteActivity | 11/12 (91.67%) | 12/12 (100.00%) | 4/6 (66.67%) |
| reorderActivities | 31/34 (91.18%) | 33/34 (97.06%) | 24/26 (92.31%) |
| updateActivityVisitStatus | 29/34 (85.29%) | 33/34 (97.06%) | 28/44 (63.64%) |
| applyLocation | 67/88 (76.14%) | 84/88 (95.45%) | 97/124 (78.23%) |
| validateTimes | 3/3 (100.00%) | 3/3 (100.00%) | 4/6 (66.67%) |
| validateActivityImageUrl | 10/13 (76.92%) | 13/13 (100.00%) | 15/16 (93.75%) |
| synchronizeItineraryBudget | 5/5 (100.00%) | 5/5 (100.00%) | 2/2 (100.00%) |

Current assertions protect:

- **Add/update/soft-delete activity:** normalized fields, generated next order, omitted-cost default zero, retaining omitted fields, deletion timestamp, preserved content/comment records and renumbering only remaining active activities. Missing/foreign day/activity and null identifiers must fail before writes or budget changes.
- **Reordering:** valid swaps, complete-day submission, foreign/duplicate activity IDs, invalid/duplicate positions, no partial mutation on rejected input and flush before returning mapped owner progress.
- **Visited:** authenticated/active account, missing parent/child, deleted parent, owner-only modification, hidden/private owner resetting to false, non-owner rejection, no cost/budget writes, zero updated rows treated as not found. Existing public-view tests continue to show false for viewers while preserving owner progress. Real persistence, access grants and concurrency checks remain in integration tests.
- **Cost/budget:** omitted cost is free; paid updates and transition back to zero; mutation flushes before calling the active-cost repository sum and saves the derived budget. DTO Bean Validation rejects blank names/negative costs for create and update and accepts zero. This does not pretend that a direct service invocation automatically runs MVC @Valid validation.
- **Location:** canonical place selection and itinerary-place relationship creation, avoiding duplicate relationship creation on an already linked update, current hidden same-place update preserving historical coordinates, explicit snapshot text changes, custom map pins, clearing all location fields and preserving omitted location data. Invalid coordinate pairing/bounds, catalog-plus-custom conflicts, missing catalog rows, missing custom coordinates, overlong name/address/place ID/provider/image are rejected without saving/recalculating budget.
- **Image:** trusted upload URL, update/clear behavior and provider/path/format/length rejection. **Day:** append and metadata updates, owner and itinerary/day scoping, last-day deletion rejection, soft deletion with child data preservation, active-day renumbering, total-day recalculation and derived budget update.

The retained database tests remain necessary for the actual SUM query, soft-delete filters, persistence of visited state, content-object relationships, ordering and transactions. Mocked repository totals are used to verify service orchestration, not to claim SQL/JPA correctness. Remaining method branches are shown above rather than claiming 100% branch coverage.

### 12.3 Other services and the one newly uncovered dispatch gap

Comment, Notification, Authentication, Friendship, User/Profile, Category, administrative services, media, messaging and other concrete business services were checked against the full previous report and actual suites. Existing high-coverage business rules were left unchanged.

The important additional gap was `MessagingPushListener` (0/27 Unit lines previously), distinct from the already tested MessagingPushPolicy and NotificationPushListener. Three cases were added to the existing notification listener suite: work stays on the executor, full queue/policy exceptions cannot escape to the committed-message caller, absent policy output sends nothing, invalid registrations disable only the exact registration snapshot, transient failures do not disable devices, old tokens without snapshot identity are not unconditionally disabled, and one failed device does not stop subsequent recipients. They use mocks and an in-memory task queue, with no Spring context/network/database.

### 12.4 Coverage of concrete service classes

The table enumerates concrete top-level classes with executable lines under `service/` and `service/impl/`, plus the authentication UserDetails service. Includes provider adapters/listeners and shows below-target values openly. Interface default bridges and committed-event records are not labeled business services; their lines still remain in the whole-Backend denominator. Percentages below are from separately executed Unit/offline reports, not a fabricated MySQL Combined report.

| Class | Unit lines | Offline union lines |
|---|---:|---:|
| AdminAnnouncementServiceImpl | 80/81 (98.77%) | 80/81 (98.77%) |
| AdminAuditLogServiceImpl | 55/55 (100.00%) | 55/55 (100.00%) |
| AdminDashboardServiceImpl | 122/122 (100.00%) | 122/122 (100.00%) |
| AdminItineraryServiceImpl | 202/225 (89.78%) | 202/225 (89.78%) |
| AdminLockService | 43/53 (81.13%) | 43/53 (81.13%) |
| AdminUserOrchestrationServiceImpl | 86/86 (100.00%) | 86/86 (100.00%) |
| AdminUserTransactionalWorker | 107/114 (93.86%) | 107/114 (93.86%) |
| AdministrativeAreaServiceImpl | 97/106 (91.51%) | 97/106 (91.51%) |
| AuditLogServiceImpl | 70/80 (87.50%) | 70/80 (87.50%) |
| AuthServiceImpl | 111/120 (92.50%) | 111/120 (92.50%) |
| ChatEventListener | 24/30 (80.00%) | 24/30 (80.00%) |
| ChatRateLimiter | 8/8 (100.00%) | 8/8 (100.00%) |
| CloudinaryImageUploadService | 126/151 (83.44%) | 126/151 (83.44%) |
| CommentServiceImpl | 173/178 (97.19%) | 173/178 (97.19%) |
| DeviceTokenServiceImpl | 24/26 (92.31%) | 24/26 (92.31%) |
| EmailChangeServiceImpl | 100/102 (98.04%) | 100/102 (98.04%) |
| EmailServiceImpl | 130/134 (97.01%) | 130/134 (97.01%) |
| EmailVerificationServiceImpl | 136/136 (100.00%) | 136/136 (100.00%) |
| FavoriteServiceImpl | 146/146 (100.00%) | 146/146 (100.00%) |
| FirebaseFcmMessageSender | 54/64 (84.38%) | 54/64 (84.38%) |
| FriendshipServiceImpl | 276/299 (92.31%) | 276/299 (92.31%) |
| GeographicFilterServiceImpl | 69/75 (92.00%) | 69/75 (92.00%) |
| GoogleAuthServiceImpl | 113/128 (88.28%) | 113/128 (88.28%) |
| HereGeocodingProvider | 110/194 (56.70%) | 110/194 (56.70%) |
| ItineraryAccessGrantServiceImpl | 36/45 (80.00%) | 36/45 (80.00%) |
| ItineraryCategoryServiceImpl | 72/74 (97.30%) | 72/74 (97.30%) |
| ItineraryPlaceServiceImpl | 114/126 (90.48%) | 114/126 (90.48%) |
| ItineraryServiceImpl | 867/947 (91.55%) | 867/947 (91.55%) |
| LocationIqGeocodingProvider | 211/400 (52.75%) | 211/400 (52.75%) |
| LocationRankingServiceImpl | 181/204 (88.73%) | 181/204 (88.73%) |
| LocationRateLimiter | 21/21 (100.00%) | 21/21 (100.00%) |
| LocationServiceImpl | 327/399 (81.95%) | 331/399 (82.96%) |
| MediaCleanupService | 80/88 (90.91%) | 80/88 (90.91%) |
| MessagingPushListener | 27/27 (100.00%) | 27/27 (100.00%) |
| MessagingPushPolicy | 39/40 (97.50%) | 39/40 (97.50%) |
| MessagingServiceImpl | 547/643 (85.07%) | 547/643 (85.07%) |
| MessagingSettingsServiceImpl | 13/16 (81.25%) | 13/16 (81.25%) |
| NotificationPushListener | 81/101 (80.20%) | 81/101 (80.20%) |
| NotificationServiceImpl | 200/233 (85.84%) | 200/233 (85.84%) |
| OpenRouteServiceRoutingProvider | 82/104 (78.85%) | 82/104 (78.85%) |
| PasswordResetServiceImpl | 163/167 (97.60%) | 163/167 (97.60%) |
| PlaceAdministrativeAreaServiceImpl | 142/167 (85.03%) | 142/167 (85.03%) |
| PlaceNormalizationServiceImpl | 128/142 (90.14%) | 128/142 (90.14%) |
| PlaceServiceImpl | 232/283 (81.98%) | 232/283 (81.98%) |
| PostServiceImpl | 823/945 (87.09%) | 823/945 (87.09%) |
| ProfileServiceImpl | 35/36 (97.22%) | 35/36 (97.22%) |
| PublicUserServiceImpl | 140/152 (92.11%) | 140/152 (92.11%) |
| QueryUnderstandingServiceImpl | 142/175 (81.14%) | 142/175 (81.14%) |
| RatingServiceImpl | 165/168 (98.21%) | 165/168 (98.21%) |
| RouteServiceImpl | 146/153 (95.42%) | 146/153 (95.42%) |
| SavedItineraryServiceImpl | 142/145 (97.93%) | 142/145 (97.93%) |
| SocialNotificationServiceImpl | 147/149 (98.66%) | 147/149 (98.66%) |
| SystemSettingServiceImpl | 103/104 (99.04%) | 103/104 (99.04%) |
| TomTomPlacesProvider | 98/127 (77.17%) | 98/127 (77.17%) |
| UserDetailsServiceImpl | 19/19 (100.00%) | 19/19 (100.00%) |
| UserHandleServiceImpl | 44/51 (86.27%) | 44/51 (86.27%) |
| UserSessionServiceImpl | 71/71 (100.00%) | 71/71 (100.00%) |

Core business services satisfy the requested approximate 80-90% review range or better. Provider adapters still below 80% (notably LocationIQ/HERE and some routing/search adapters) retain visible parser/fallback gaps; their existing tests cover provider success/failure/resilience behavior, and no adapter rewrites or broad new coverage campaign was introduced in this final business check. Line coverage alone is not a complete contract for live-provider behavior.

### 12.5 Reproducible Terminal commands

Run from the Backend directory in PowerShell:

```powershell
Set-Location D:\TLCN\Travel_Planner\Travel_Planner\backend

# Unit only; creates target/site/jacoco-unit
.\mvnw.cmd -B test -Punit-tests
Invoke-Item .\target\site\jacoco-unit\index.html

# Offline integration only; creates target/site/jacoco-offline-integration
.\mvnw.cmd -B test -Poffline-integration-tests
Invoke-Item .\target\site\jacoco-offline-integration\index.html

# CLEAN all offline tests + package; creates target/site/jacoco-offline
# clean removes reports from earlier runs; rerun individual profiles afterward if needed
.\mvnw.cmd -B clean package
Invoke-Item .\target\site\jacoco-offline\index.html

# Future database verification: Docker must be running; launcher creates/attests/disposes its own MySQL
.\scripts\run-disposable-tests.ps1 -Runs 1 -TestProfile mysql-tests
.\scripts\run-disposable-tests.ps1 -Runs 1 -TestProfile backend-e2e
```

For Linux CI, replace the wrapper invocation with `./mvnw` and run the disposable launcher through `pwsh` on a runner with Docker. The optional full disposable lifecycle and matching-data Combined merge commands remain documented in section 11.7. Never replace the disposable target with a development connection or disable safety guards.

Final raw evidence stays in normal Backend target output: `clean-offline-package.log` + `surefire-reports/`, `final-service-unit.log` + `final-service-unit-reports/`, `final-service-integration.log` + `final-service-integration-reports/`, and the three JaCoCo HTML/XML directories above. No additional artifacts/report set was created.

### 12.6 Remaining limits and scope verification

MySQL Integration/E2E were not run in this offline-only final step. Docker preflight again failed at the missing dockerDesktopLinuxEngine named pipe. The existing email-change failed-OTP rollback risk and unsuppressed MySQL regression assertion from section 11.6 remain unresolved; offline pass does not prove persistence of that update. Full MySQL/E2E acceptance and 85-90% full Combined Coverage are not claimed. These are follow-up gates for a database CI job; they do not prevent running the verified independent offline CI job.

All 477 task-start protected-file hashes (Backend production/resources, environment files, .gitignore and Flutter pubspec files) match. Existing unrelated/uncommitted changes were preserved. No production/configuration/Entity/API/database/env modification, test removal/reclassification, stage, commit or push. Git diff --check passed. The existing English development log was appended as required by AGENTS.md.


## 13. Mobile pre-CI failure fixes (2026-12-10)

### 13.1 Reproduction and causes

Used the existing Mobile suites and production screens on `refactor/test-structure` (HEAD `996e6cc1debf753f2053324dad41ae09903286fd`). Did not repeat the earlier repository audit or change Backend/Web. Independently ran each failing suite before editing: PersonalInfoScreen 0 passed / 7 failed; PostDetailScreen 8 passed / 1 failed. These reproduce all eight reported failures. The user's full baseline was 693 passed / 8 failed (701 tests); this task did not rerun the full failing baseline.

All eight are production presentation defects; the existing business expectations and HTTP fixtures were valid:

| Existing failing test | Actual cause |
| --- | --- |
| profile is read only until explicit edit; account values are formatted | Security ListTiles below a colored Container/DecoratedBox trigger Flutter's ink/background visibility assertion; account Row also exceeds available width. |
| saving trims and normalizes handle, updates session and returns to read only | Same production render defects, encountered while loading/editing/saving the valid profile. |
| invalid full name never updates database | Same production render defects; empty-name validation expectation remains valid. |
| invalid handle ab never updates database | Same production render defects; minimum-length validation expectation remains valid. |
| invalid handle invalid handle never updates database | Same production render defects; handle-character validation expectation remains valid. |
| server failure retains editing state and never changes session | Same production render defects; the 409 save-error expectation remains valid. |
| load error retries the profile endpoint without saving | Retry successfully loads the profile, then encounters the same production render defects. |
| transient load failure can retry the same post | `_post == null` enters the unavailable-content branch before the temporary-error branch, hiding Retry for an initial 503 failure. |

The account Row had two unconstrained Text children and overflowed by 57 pixels with the original normal email fixture, not just an extreme fixture.

### 13.2 Focused changes

- `frontend/mobile/lib/features/profile/presentation/screens/personal_info_screen.dart`: replace only the security section's decorated Container with Material using the same surface color, rounded shape and border; clip ink to that shape. Constrain the read-only label/value using Flexible/Expanded, a small gap and right-aligned wrapping values. Preserve full email text, field editing, validation, save/retry logic and navigation. No new animation or redesign.
- `frontend/mobile/lib/features/social/presentation/screens/post_detail_screen.dart`: make null-post fallback conditional on no error message. Explicit 403/404 still use unavailable-content UI; 503 and network errors reach the existing Retry UI. Likes/comments/access rules unchanged.
- `frontend/mobile/test/widget/user/personal_info_screen_test.dart`: reuse existing HTTP fixture/open helper with optional normal phone size and account overrides. Add three regressions at widths 320/360/440 and height 800 for long email/role values, wrapping and security-section rendering. Keep the original seven cases, assertions and viewport unchanged.
- `frontend/mobile/test/widget/community/post_detail_screen_test.dart`: retain all original cases; assert no Retry on 403/404 and no comment fetch/input during 503. Add one HTTP ClientException recovery regression, verifying same-post retry and subsequent root-comment load. No assertion suppression, test deletion, skip or global error override.

### 13.3 Verification

Flutter 3.47.7 / Dart 3.13.5. Executed from `frontend/mobile`:

| Command | Result |
| --- | --- |
| `flutter test test/widget/user/personal_info_screen_test.dart test/widget/community/post_detail_screen_test.dart` | 20 passed, 0 failed (10 per suite; four new regressions). |
| `flutter analyze` | Exit 0; No issues found. |
| `flutter test --coverage` | Exit 0; 705 passed, 0 failed. Full output contains no RenderFlex overflow, ListTile visibility diagnostic or caught Flutter exception. |

LCOV line coverage before: 14,594 / 20,473 = 71.2841%. After: 14,606 / 20,474 = 71.3393% (71.34%), up 0.0552 percentage points. No coverage filter/exclusion change; denominator changes only with the production layout edits. PersonalInfoScreen: 183/234 lines; PostDetailScreen: 283/432 lines. No broader coverage campaign.

`flutter build apk --release` succeeded and produced `frontend/mobile/build/app/outputs/flutter-apk/app-release.apk` (63,368,239 bytes, displayed as 60.4 MB). Explicitly captured Flutter's native exit code: 0. Existing plugin Built-in Kotlin migration warnings remain non-fatal; no dependency/signing/Android configuration changes were needed. A physical-device interaction test was not performed in this task.

Raw logs are kept only in the normal ignored Mobile output directory `frontend/mobile/build/verification/mobile-test-fixes/`: `personal-info-before.log`, `post-detail-before.log`, `focused-mobile.log`, `mobile-analyze.log`, `mobile-coverage.log`, `mobile-apk-release.log`. Coverage remains in the normal `frontend/mobile/coverage/lcov.info`; no baseline report copies or per-case artifacts were created.

From `frontend/mobile`, repeat the focused command above, then `flutter analyze`, `flutter test --coverage`, and `flutter build apk --release`. The original 701 tests remain and four regression cases bring the total to 705. Backend/Web/database/Entity/API/environment/dependencies were not edited. No CI workflow, stage, commit or push. The mandatory existing English development log was appended.
