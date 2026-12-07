# Audit lỗi kiểm thử Flutter — Travel Planner

**Ngày audit:** 07-12-2026  
**Phạm vi:** Flutter Mobile và Flutter Web Admin; chỉ kiểm tra và phân loại, không sửa mã nguồn/test/config, không stage/commit/push.

## 1. Kết quả chạy lại

Chạy lại toàn bộ hai suite từ đúng thư mục ứng dụng bằng `flutter test --reporter expanded`:

| Ứng dụng | Kết quả | Pass | Fail | Tổng | Lệnh / thư mục |
|---|---:|---:|---:|---:|---|
| Mobile | Exit 1 | 583 | 69 | 652 | `frontend/mobile` — `flutter test --reporter expanded` |
| Web Admin | Exit 1 | 148 | 18 | 166 | `frontend/web` — `flutter test --reporter expanded` |
| **Tổng** | — | **731** | **87** | **818** | Hai suite Flutter |

Kết quả khớp số lỗi người dùng cung cấp. Lệnh đầu tiên chạy nhầm ở thư mục gốc và trả `Test directory "test" not found`; sau đó đã chạy lại từng suite từ đúng thư mục con. Hai lần chạy đúng đều hoàn tất, nhưng test runner trả exit code 1 vì có test fail. Không có backend, cấu hình môi trường, dependency hay test nào được thay đổi.

## 2. Phân loại tổng hợp

Các số dưới đây là **số test case fail phân loại theo nguyên nhân chi phối**, không phải số assertion trong log. Khi log không đủ để kết luận, lỗi được giữ ở nhóm *chưa xác định* thay vì suy đoán. Số cộng khớp chính xác 87 test fail.

| Nguyên nhân | Mobile | Web Admin | Tổng | Mức độ / nhận định |
|---|---:|---:|---:|---|
| Logic ứng dụng đã xác nhận | 1 | 0 | 1 | P1 — có RenderFlex overflow thực tế trong FeedPostItem; ảnh hưởng bố cục feed. |
| Test case/assertion lỗi thời hoặc quá chặt | 9 | 16 | 25 | P2 — kiểm tra literal cũ hoặc `findsOneWidget` không còn đúng khi có nội dung trùng; cần xác định contract trước khi sửa. |
| Mock/fixture/API contract | 1 | 0 | 1 | P2 — mock kiểm tra danh sách request cũ, trong khi màn hình gọi thêm endpoint category. |
| API/network/môi trường là nguyên nhân trực tiếp của test fail | 0 | 0 | 0 | Không có stack trace nào gắn trực tiếp 87 test fail với lỗi mạng/dịch vụ ngoài. CARTO có log HTTP 400 nhiễu, không làm các test tương ứng fail. |
| Chưa xác định (cần soi từng test/source) | 58 | 2 | 60 | P1–P2 — nhiều finder không tìm thấy icon/text/widget; chỉ log hiện tại chưa đủ phân biệt regression ứng dụng, thay đổi UI có chủ đích, hay fixture/finder sai. |
| **Tổng** | **69** | **18** | **87** | |

> [!IMPORTANT]
> “Assertion lỗi thời” không đồng nghĩa được sửa assertion cho qua. Cần chốt UI/API contract mong muốn trước; nếu sản phẩm đúng thì cập nhật test có cơ sở, nếu test phản ánh yêu cầu đúng thì sửa ứng dụng.

## 3. Nhóm nguyên nhân và bằng chứng

### 3.1 Mobile

| Nhóm | Số lỗi | Test / bằng chứng | Phân loại và hướng điều tra |
|---|---:|---|---|
| Feed post tràn dọc | 1 | [profile_post_layout_and_scroll_test.dart: test `Single photo has 4/3 AspectRatio`](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/profile_post_layout_and_scroll_test.dart). Flutter báo `RenderFlex overflowed by 181 pixels on the bottom`; widget lỗi là `Column` tại [feed_post_item.dart:151](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/lib/features/social/presentation/widgets/feed_post_item.dart#L151). | **Logic/layout đã xác nhận, P1.** Xem kích thước ảnh/nội dung và constraint của feed tại viewport test; không gỡ assertion overflow. |
| Assertion singleton trùng nội dung | 8 | [my_itineraries_overview_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/features/itinerary/my_itineraries_overview_test.dart): 2 test đổi tab tìm `Khám phá Hà Nội` nhưng thấy 2 widget. [itinerary_detail_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/itinerary_detail_test.dart): retry và 2 test itinerary mới tìm title đơn nhưng title có ở AppBar + body. [profile_post_layout_and_scroll_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/profile_post_layout_and_scroll_test.dart): tab profile thấy 2 `Lịch trình`, hai test trạng thái follow thấy 2 `Đang theo dõi` (stat + action). | **Assertion quá chặt, P2.** Chọn finder theo semantics/ancestor/context dựa trên UI contract; không đổi expectation để làm pass nếu chưa xác định widget cần kiểm tra. |
| Copy fallback khác literal test | 1 | [community_feed_test.dart:574](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/features/social/community_feed_test.dart#L574) chờ `Lịch trình không khả dụng`; [feed_post_item.dart:350](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/lib/features/social/presentation/widgets/feed_post_item.dart#L350) hiện render `Lịch trình không còn khả dụng`. | **Assertion/copy contract lệch, P2.** Xác nhận câu chữ theo UX/spec rồi đồng bộ đúng một phía. |
| Mock kiểm tra request cũ | 1 | [itinerary_detail_test.dart:106](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/test/itinerary_detail_test.dart#L106) chỉ kỳ vọng `/api/itineraries/42`; request thực tế có `/api/itinerary-categories` trước đó rồi mới tới itinerary. Các request đều qua mock. | **Fixture/mock contract, P2.** Đối chiếu việc tải category có chủ đích không; cập nhật mock/expectation theo contract, không tắt assertion. |
| Chưa xác định: itinerary, điều hướng, messaging, profile và widget | 58 | Các suite có lỗi chưa được quy nguyên nhân: `activity_detail_screen_test.dart` (3), `bottom_navigation_test.dart` (4), `features/collection/collection_screen_test.dart` (1), `features/itinerary/my_itineraries_overview_test.dart` (9 còn lại), `features/messaging/chat_screen_test.dart` (9), `features/messaging/messaging_inbox_screen_test.dart` (2), `features/social/community_feed_test.dart` (2 còn lại), `features/profile/user_handle_test.dart` (1), `features/social/post_share_count_test.dart` (2), `features/social/social_ui_sync_test.dart` (2), `itinerary_clone_test.dart` (2), `itinerary_detail_test.dart` (6 còn lại), `itinerary_day_management_test.dart` (4), `itinerary_edit_delete_test.dart` (3), `location_picker_test.dart` (2), `mobile_ui_updates_test.dart` (1), `my_itineraries_test.dart` (2), `profile_post_layout_and_scroll_test.dart` (1 còn lại), `splash_screen_test.dart` (2). | **Chưa xác định, P1 cho nhóm itinerary/navigation và chat; P2 cho phần còn lại.** Có nhiều icon code/finder không tìm thấy, text/empty-state/section/action vắng mặt, và giả định hierarchy; cần đối chiếu từng test với widget tree và fixture. Log có lặp `RenderFlex` 14px tại [chat_screen.dart:778](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/mobile/lib/features/messaging/presentation/screens/chat_screen.dart#L778); chưa quy toàn bộ 9 test chat vào lỗi này nếu chưa chứng minh test fail nào nhận exception đó. |

**Phạm vi ảnh hưởng Mobile:** lỗi phân tán qua itinerary/saved places, messaging, social feed, profile, điều hướng, locations và collection. Nhóm itinerary/detail và messaging có nhiều test fail nhất; trước khi quyết định sửa test cần xác định trạng thái tab, nội dung lặp, icon contract và fixture/mocks.

### 3.2 Web Admin

| Nhóm | Số lỗi | Test / bằng chứng | Phân loại và hướng điều tra |
|---|---:|---|---|
| Tên trang Places không khớp literal | 9 | [admin_places_phase5_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_places_phase5_test.dart) (2), [admin_place_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_place_test.dart) (1), [admin_portal_layout_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_portal_layout_test.dart) (1), [admin_refinement_visual_verification_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_refinement_visual_verification_test.dart) (5). Test đòi `Quản lý Địa điểm Chuẩn hóa (Places)`, trong khi screen header render `Quản lý Địa điểm`, còn `AdminTab.shortTitle` là `Quản lý địa điểm`; xem `admin_places_screen.dart`, `admin_tab.dart` và `admin_header.dart`. | **Assertion/UI contract không đồng bộ, P1 để chốt canonical title; sau đó sửa đúng bên, P2 để cập nhật các test liên quan.** Bốn test trong suite refinement mang tên “ZERO RenderFlex overflow” nhưng fail ở finder title trước; đây không phải bằng chứng overflow. |
| Tooltip/menu label không khớp | 2 | [admin_dashboard_phase2_test.dart:301](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_dashboard_phase2_test.dart#L301) và [admin_portal_layout_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_portal_layout_test.dart) chờ `Thu gọn menu`. Source hiện có `Đóng/Mở menu` tại `admin_header.dart:46` và `Mở rộng menu` tại sidebar. | **Assertion literal cũ, P2.** Chốt label/a11y semantics được thiết kế, rồi cập nhật test hoặc UI theo spec. |
| Health status label không còn trong UI | 1 | [admin_portal_layout_test.dart:328](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_portal_layout_test.dart#L328) chờ `Hệ thống: Trực tuyến`; header hiện status qua indicator, không render literal đó. | **Assertion/UI contract lệch, P2.** Kiểm tra yêu cầu về hiển thị trạng thái; không suy ra backend down. |
| Itinerary title khác hoa/thường | 1 | [admin_itineraries_phase3_test.dart:196](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_itineraries_phase3_test.dart#L196) chờ `Quản lý lịch trình`; screen header dùng `Quản lý Lịch trình` tại `admin_itineraries_screen.dart:235`. | **Assertion literal lệch, P2.** Chuẩn hoá title theo thiết kế/ngôn ngữ. |
| Login wording khác UI hiện tại | 3 | [login_flow_integration_test.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/login_flow_integration_test.dart) (2) chờ `Trung tâm Quản trị Travel Planner`; [widget_test.dart:51](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/widget_test.dart#L51) chờ `Chào mừng đến với`. [login_screen.dart](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/auth/presentation/screens/login_screen.dart) hiện dùng `WELCOME BACK`, `Travel Planner`/`Travel Planner Portal`. | **Có khả năng assertion cũ, P2.** Với hai integration case, xác minh trước rằng auth thực sự điều hướng đến AdminShell; copy khác biệt có thể che khuất lỗi flow nếu test không tới màn hình dự kiến. |
| Dashboard health text, chưa tách assertion vs fixture | 1 | [admin_dashboard_phase2_test.dart:179](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_dashboard_phase2_test.dart#L179) chờ `Dịch vụ: travel-planner-backend (UP)`; hiện header không render literal này. | **Chưa xác định, P2.** Đối chiếu health fixture/model và UI contract; không quy thành lỗi backend/network nếu chưa có bằng chứng. |
| Moderation restore action vắng mặt tại assertion | 1 | [admin_moderation_phase3_test.dart:270](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_moderation_phase3_test.dart#L270) không tìm thấy `Khôi phục bài viết`. Literal này tồn tại trong nhánh status `HIDDEN` tại `admin_posts_screen.dart:518`. | **Chưa xác định, P1.** Kiểm tra fixture/model status và bước chọn bài hidden/menu/dialog; có thể là data/state path hoặc logic, không phải lỗi literal đã biết. |

**Network/môi trường Web:** suite phát nhiều `ClientException` HTTP 400 tới CARTO basemap. Tuy nhiên Flutter test binding sử dụng HttpClient test stub trả 400; các lỗi được báo trong output không trùng các test fail ở summary, và các test map/API-key không nằm trong danh sách 18 test fail. Xếp chúng là **log nhiễu / test isolation cần cải thiện**, không tính vào nguyên nhân trực tiếp của 18 lỗi. Có thể mock/disable tile provider trong test để giảm flakiness, nhưng không cần đổi cấu hình runtime.

## 4. Danh sách 18 test fail Web Admin

1. `admin_dashboard_phase2_test.dart` — `Renders real pending reports and recent posts with operational actions`; `Auto-collapses sidebar on narrow screens (< 960px) and maintains expanded on desktop`.
2. `admin_itineraries_phase3_test.dart` — `Loads server-side paged itineraries, filters, opens read-only detail, and hides/restores`.
3. `admin_moderation_phase3_test.dart` — `Filters posts by status and restores a HIDDEN post`.
4. `admin_portal_layout_test.dart` — `Renders all navigation groups and triggers selection`; `Renders breadcrumbs, title, online status and profile button`; `Admin user mounts AdminShell and switches between tabs`.
5. `admin_places_phase5_test.dart` — `Renders server-side pagination, status badge, total count, and changes page`; `Integrates inside AdminShell when selecting places tab`.
6. `admin_place_test.dart` — `Admin user (role: ADMIN) renders place list and details`.
7. `admin_refinement_visual_verification_test.dart` — `3. Places Management has ZERO RenderFlex overflow` tại 1440×900, 1366×768, 1024×768, 768×1024; `7. AdminShell mounts smoothly across viewports without duplicate headers`.
8. `login_flow_integration_test.dart` — `3. ADMIN login transitions to AdminShell with active sidebar`; `5. Session restore on app launch preserves authenticated ADMIN state`.
9. `widget_test.dart` — `Web LoginScreen renders 45:55 wave split desktop layout without overflow`.

## 5. Thứ tự khắc phục đề xuất

| Ưu tiên | Việc cần làm | Vì sao / phụ thuộc | Độ độc lập |
|---|---|---|---|
| **P1** | Tái hiện riêng lỗi tràn `FeedPostItem` ở viewport test; kiểm tra `chat_screen.dart:778` với các test nhắn tin liên quan. | Đây là bằng chứng layout thật, không phụ thuộc API ngoài. Chat có overflow diagnostic lặp nhưng cần xác định test nào thực sự fail vì nó. | Feed và chat có thể điều tra độc lập; không đổi test trước khi biết constraint thực tế. |
| **P1** | Điều tra moderation `HIDDEN` từ fixture → filter → action menu → confirmation. | Literal có trong source nhưng test không thấy sau thao tác; cần xác minh state/role/data. | Độc lập với lỗi title/layout admin. |
| **P1** | Xác định contract chung cho itinerary detail: tabs/section ngày/saved places, owner-vs-viewer, loading/error/empty. | Nhiều test mobile khác nhau báo thiếu section/nút/text hoặc mismatch hierarchy; sửa một root cause có thể giải quyết nhiều ca. | Nên xử lý theo cụm trước khi sửa test đơn lẻ. |
| **P2** | Chốt canonical Admin title/menu/status/login copy và itinerary title; đối chiếu spec/design. | Giải quyết 16 assertion có bằng chứng literal mismatch, gồm nhiều test cùng title. | Các copy/login có thể độc lập, nhưng Places title nên chốt một lần cho shell + standalone screens. |
| **P2** | Cập nhật mock cho endpoint `/api/itinerary-categories` sau khi xác nhận request hợp lệ; kiểm tra location/profile fixtures và finder hierarchy. | Một lỗi request contract đã rõ; các lỗi mock/fixture khác vẫn cần phân loại trước khi thay. | Route mock độc lập; các fixture cùng domain có thể gom nhóm. |
| **P3** | Sửa selector cho text trùng/icon/widget và assertions copy chỉ sau khi contract UI được xác nhận. | Tránh `findsOneWidget` mơ hồ và test icon-code dễ vỡ; bảo toàn ý nghĩa test. | Chủ yếu sửa độc lập theo widget/test, sau khi hoàn tất các cụm P1/P2. |
| **P3** | Cô lập tile provider CARTO trong widget tests để loại bỏ HTTP 400 noise. | Không phải nguyên nhân đã xác nhận của test fail, nhưng làm log khó đọc và tăng tính ổn định. | Độc lập với fix UI/runtime. |

## 6. Giới hạn và trạng thái workspace

- Audit dựa trên một lần chạy đầy đủ cho mỗi suite; không chạy lặp từng test fail sau khi phân loại.
- Không sửa/xóa/vô hiệu hóa test; không thay assertion, mã ứng dụng, dependency, cấu hình môi trường hay dữ liệu fixture.
- Không commit, push hoặc stage. Các thay đổi đã tồn tại trước audit được giữ nguyên; chỉ tạo báo cáo này (và ghi nhận tóm tắt audit trong development log theo quy trình dự án).
- Nhóm *chưa xác định* cố ý giữ lớn: log chỉ cho biết finder không tìm thấy hoặc exception, chưa đủ để tuyên bố đó là regression hay test lỗi thời.
