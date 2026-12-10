# Báo cáo tổ chức test — giai đoạn 2.2

## Phạm vi

Đã chuẩn hóa toàn bộ nguồn test hiện có theo loại trước/module sau; giữ base package Travel_Planner.Travel_Planner. Không đổi production code, dependencies production, entity, database guard logic, .env, schema/dev configuration hay nội dung kiểm thử. Hai lỗi baseline và các ca NEEDS_REVIEW vẫn được giữ để xử lý ở 2.3.

## Cây thư mục thực tế

### Backend

```text
backend/src/test/java/Travel_Planner/Travel_Planner/
  api/
    activity/ (1 files)
    admin/ (8 files)
    application/ (1 files)
    auth/ (4 files)
    community/ (1 files)
    email/ (1 files)
    itinerary/ (7 files)
    place/ (4 files)
  integration/
    admin/ (8 files)
    application/ (2 files)
    auth/ (2 files)
    database/ (3 files)
    email/ (3 files)
    itinerary/ (2 files)
    media/ (1 files)
    messaging/ (2 files)
    notification/ (2 files)
    place/ (2 files)
    user/ (1 files)
  support/
    database/ (6 files)
    fixtures/ (1 files)
  unit/
    activity/ (1 files)
    admin/ (8 files)
    application/ (3 files)
    auth/ (4 files)
    community/ (2 files)
    database/ (11 files)
    email/ (1 files)
    itinerary/ (1 files)
    media/ (2 files)
    messaging/ (6 files)
    notification/ (6 files)
    place/ (12 files)
    social/ (2 files)
    user/ (2 files)
```

### Web

```text
frontend/web/test/
  unit/
    admin/ (1 files)
    auth/ (1 files)
  widget/
    admin/ (18 files)
    application/ (1 files)
    auth/ (2 files)
    itinerary/ (1 files)
    map/ (1 files)
    user/ (1 files)
```

### Mobile

```text
frontend/mobile/test/
  integration/
    application/ (1 files)
  unit/
    application/ (1 files)
    auth/ (1 files)
    community/ (1 files)
    itinerary/ (2 files)
    media/ (1 files)
    messaging/ (4 files)
    notification/ (2 files)
    place/ (5 files)
    user/ (1 files)
  widget/
    application/ (5 files)
    auth/ (6 files)
    community/ (6 files)
    itinerary/ (20 files)
    map/ (3 files)
    messaging/ (3 files)
    notification/ (2 files)
    place/ (3 files)
    social/ (1 files)
    user/ (2 files)
```

## Kết quả regression

| Nhóm/lệnh | Exit | Số execution | Thời gian (s) |
|---|---:|---:|---:|
| [unit-compile](logs/unit-compile.log) | 0 | — | 22.61 |
| [unit-tests](logs/unit-tests.log) | 1 | 430 | 30.81 |
| [integration-compile](logs/integration-compile.log) | 0 | — | 24.27 |
| [integration-offline-tests](logs/integration-offline-tests.log) | 0 | 9 | 16.51 |
| [docker](logs/docker.log) | 1 | — | 0.88 |
| [api-compile](logs/api-compile.log) | 0 | — | 22.44 |
| [support-compile](logs/support-compile.log) | 0 | — | 39.01 |
| [discovery-mysql](logs/discovery-mysql.log) | 0 | — | 6.49 |
| [discovery-manual](logs/discovery-manual.log) | 0 | — | 6.71 |
| [backend-offline](logs/backend-offline.log) | 1 | 439 | 37.06 |
| [discovery-offline](logs/discovery-offline.log) | 0 | — | 6.04 |
| [web-analyze](logs/web-analyze.log) | 0 | — | 5.62 |
| [web-tests](logs/web-tests.log) | 0 | 166 | 48.03 |
| [mobile-analyze](logs/mobile-analyze.log) | 0 | — | 7.74 |
| [mobile-tests](logs/mobile-tests.log) | 0 | 652 | 93.13 |

Đối chiếu token toàn bộ nguồn: 219/219 file giữ nguyên sau khi chỉ chuẩn hóa package/import/tên/visibility test-helper và tag SMTP được phép. String literals fixture được giữ nguyên; không chỉ so số assertion. Số declarations sau: `{'backend': 902, 'mobile': 652, 'web': 154}`.

Lỗi thiếu import khi rời package cũ ở bước unit đã được sửa bằng import đúng các production type, không sửa production visibility. Không tiếp tục chuyển nhóm khi compile chưa đạt. Các kiểm tra cuối không có regression mới; hai lỗi JPA/schema baseline vẫn fail đúng như trước.

## Các file tên Phase hoặc tên chung chung đã chuẩn hóa

| Cũ | Mới |
|---|---|
| backend/src/test/java/Travel_Planner/Travel_Planner/MessagingStorageRefactorTest.java | backend/src/test/java/Travel_Planner/Travel_Planner/integration/messaging/MessagingContentObjectContractIT.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/NotificationStorageRefactorTest.java | backend/src/test/java/Travel_Planner/Travel_Planner/integration/notification/NotificationStorageContractIT.java |
| frontend/mobile/test/features/itinerary/phase_6a_e2e_integration_test.dart | frontend/mobile/test/widget/itinerary/itinerary_place_selection_test.dart |
| frontend/mobile/test/features/messaging/messaging_share_phase2_test.dart | frontend/mobile/test/unit/messaging/message_share_contract_test.dart |
| frontend/mobile/test/mobile_ui_updates_test.dart | frontend/mobile/test/widget/application/profile_navigation_and_itinerary_actions_test.dart |
| frontend/mobile/test/widget_test.dart | frontend/mobile/test/widget/auth/login_screen_test.dart |
| frontend/web/test/admin_admin_areas_phase4_test.dart | frontend/web/test/widget/admin/admin_administrative_areas_screen_test.dart |
| frontend/web/test/admin_audit_logs_phase5_test.dart | frontend/web/test/widget/admin/admin_audit_logs_screen_test.dart |
| frontend/web/test/admin_dashboard_phase2_test.dart | frontend/web/test/widget/admin/admin_dashboard_screen_test.dart |
| frontend/web/test/admin_dashboard_v2_test.dart | frontend/web/test/widget/admin/admin_dashboard_summary_analytics_test.dart |
| frontend/web/test/admin_itineraries_phase3_test.dart | frontend/web/test/widget/admin/admin_itineraries_screen_test.dart |
| frontend/web/test/admin_media_phase4_test.dart | frontend/web/test/widget/admin/admin_media_screen_test.dart |
| frontend/web/test/admin_moderation_phase3_test.dart | frontend/web/test/widget/admin/admin_posts_and_reports_screen_test.dart |
| frontend/web/test/admin_phase6_final_consistency_test.dart | frontend/web/test/widget/admin/admin_shell_and_account_layout_test.dart |
| frontend/web/test/admin_places_phase5_test.dart | frontend/web/test/widget/admin/admin_places_screen_test.dart |
| frontend/web/test/admin_settings_phase6_test.dart | frontend/web/test/widget/admin/admin_settings_screen_test.dart |
| frontend/web/test/admin_users_phase2_test.dart | frontend/web/test/widget/admin/admin_users_screen_test.dart |
| frontend/web/test/login_flow_integration_test.dart | frontend/web/test/widget/auth/admin_login_flow_test.dart |
| frontend/web/test/widget_test.dart | frontend/web/test/widget/auth/login_screen_test.dart |

## Ngoại lệ và giới hạn

- Không chia nhỏ các file nhiều layer/nghiệp vụ. Phạm vi chính và từng ngoại lệ đã ghi trong mapping. Các fake/widget flow không được gọi là full-system E2E.
- MySQL: BLOCKED do Docker; 476 ca compile/discover được nhưng chưa chứng minh transaction, locking hay Spring/MySQL runtime.
- SMTP: chuyển sang opt-in theo yêu cầu discovery. Khi thiếu biến môi trường, body cũ vẫn return bình thường; chưa sửa false-pass ở giai đoạn này.
- Không tạo thư mục rỗng. Không sao chép target/build/source vào artifacts. Không copy lại baseline hay tạo báo cáo mỗi case. Chỉ giữ các log tổng hợp, mapping/hash/case comparison cần thiết.
- Đã xóa đúng hai file .pyc trong __pycache__ của 2.1: đây là cache tái tạo của Python, không phải báo cáo/minh chứng. Báo cáo, inventory và logs baseline được giữ nguyên. Các script 2.2 chạy với -B.
- Không chạy build APK/Web hoặc coverage lại vì chỉ di chuyển test; các bước này đã có baseline 2.1. Regression hiện tại gồm compile, discovery, analyze và test.
- Chưa thực hiện giai đoạn 2.3, không sửa expected value, thêm/xóa test nghiệp vụ hay JaCoCo.

## Git và phạm vi thay đổi

Nhánh giữ nguyên refactor/test-structure, HEAD `996e6cc1debf753f2053324dad41ae09903286fd`. Các tracked path ngoài phạm vi cho phép: `[]`. Không stage/commit/push/switch/merge. Git hiển thị các file cũ deleted + file mới untracked khi chưa stage; mapping ghi lại logical moves, không có business test bị xóa.

Các thay đổi kỹ thuật ngoài test source: pom.xml (selection/profile), launcher disposable (FQN), spring.factories (FQN). Development log chỉ ghi kết quả phiên này, không thay đổi nghiệp vụ.

Dừng sau giai đoạn 2.2.
