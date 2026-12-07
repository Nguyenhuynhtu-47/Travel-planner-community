# Audit tải dữ liệu và tìm kiếm khu vực hành chính trên Web Admin

**Phạm vi:** audit tĩnh mã nguồn, test hiện có và trạng thái workspace; không sửa code/API/database.
**Kết luận ngắn:** danh sách con được tải lazy theo từng tỉnh; số lượng con chỉ hiện sau khi tải danh sách con. Ô tìm kiếm trên màn hình này không gọi API `/search`, mà chỉ lọc 34 tỉnh đã tải, vì vậy không thể tìm thấy xã/phường chưa mở rộng. Backend đã có endpoint tìm kiếm toàn cục theo tên chuẩn hóa hoặc mã chính xác, có thể dùng để giải quyết mà không tải hết danh mục về frontend.

## 1. Giới hạn và độ tin cậy của bằng chứng

- Đã rà soát mã nguồn hiện có, frontend widget tests và backend controller/repository tests. Không chạy test suite vì setup của backend test gọi `migrationRunner.migrateAndImport()` (xem `AdministrativeAreaControllerTest.java:30-38`), nên có thể ghi dữ liệu vào database; phạm vi audit này không cho phép tạo/sửa dữ liệu.
- Không có phiên Web Admin đang mở để quan sát Network. Do đó phần request là suy luận từ call path và test mock, không phải capture Network thực tế.
- Không truy vấn MySQL trong phiên audit này. Số 3.355 bản ghi được nêu trong yêu cầu chưa được xác nhận độc lập bằng SQL; kết luận về phạm vi tìm kiếm dựa trên query trong repository.
- Workspace có nhiều thay đổi chưa commit, bao gồm `AdministrativeAreaMigrationRunner.java` và `AdministrativeAreaResolverImpl.java`; không chỉnh sửa hay hoàn nguyên bất kỳ thay đổi nào. Frontend feature được rà soát ở working tree hiện tại.

## 2. Luồng tải dữ liệu

### Khi mở trang

`AdminAdministrativeAreasScreen.initState()` gọi `_loadInitialData()` nếu user là Admin. Hàm này chạy đồng thời:

1. `_fetchStats()` → `GET /api/admin/places/administrative-area/stats`.
2. `_fetchProvinces()` → `GET /api/administrative-areas/provinces`.

Tham chiếu: [màn hình Admin khu vực hành chính](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L98-L119), [repository frontend](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/data/administrative_area_repository.dart#L20-L37), [API constants](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/core/constants/api_constants.dart).

Backend `/provinces` lấy các bản ghi `PROVINCE`/`CENTRAL_CITY` có trạng thái `ACTIVE`, rồi ánh xạ sang `AdministrativeAreaResponse`. DTO có mã, tên, normalized name, loại, trạng thái và parent; **không có trường số lượng children**. Tham chiếu: [controller](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/controller/AdministrativeAreaController.java#L25-L43), [service](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/AdministrativeAreaServiceImpl.java#L52-L64), [response DTO](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/dto/response/AdministrativeAreaResponse.java#L17-L43).

Vì vậy số lượng đơn vị trực thuộc **không được backend trả về trong API tỉnh, cũng không được tính sẵn ở frontend**. Dòng số lượng hiển thị `—` khi children chưa có trong cache; sau khi tải, UI dùng `children.length`. Tham chiếu: [render số lượng và nút mở rộng](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L1518-L1523) và [hiển thị child count](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L1600-L1615).

### Khi mở rộng một tỉnh

`_toggleProvinceExpansion()` gọi `GET /api/administrative-areas/{code}/children` khi chưa có dữ liệu trong `_childrenCache`; response được cache trong state map theo mã tỉnh. Đóng/mở lại không gọi request mới nếu cache đã có; retry sau lỗi có thể force reload. Đây là lazy loading ở frontend. Backend cũng có Caffeine cache cho danh sách con theo `parentCode` trong 24 giờ (tối đa 100 key), nên request tiếp theo có thể được phục vụ từ cache ứng dụng thay vì query DB. Tham chiếu: [expand và cache frontend](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L170-L208), [repository gọi API con](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/data/administrative_area_repository.dart#L39-L55), [cache/API children backend](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/AdministrativeAreaServiceImpl.java#L33-L41) và [query children](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/AdministrativeAreaServiceImpl.java#L66-L87).

## 3. Nguyên nhân tìm kiếm bỏ sót xã/phường

Ô tìm kiếm ở màn hình chỉ cập nhật `_searchQuery`; `_filteredAndSortedProvinces` lọc `_provinces` theo `name`, `code` và `normalizedName`. Nó không gọi `AdministrativeAreaRepository.searchAreas()`, không truy vấn `_childrenCache`, và không tự tải children. Việc nhập query cũng xóa trạng thái expanded, không xóa cache con. Tham chiếu: [TextField và handler](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L1265-L1289), [logic lọc tỉnh](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart#L372-L392).

Do đó:

- Tìm xã/phường Hà Nội khi chưa mở Hà Nội: **không tìm thấy trong màn hình này**.
- Tìm phường/xã TP. Hồ Chí Minh khi chưa mở TP. Hồ Chí Minh: **không tìm thấy trong màn hình này**.
- Tìm đơn vị cấp dưới ở tỉnh khác chưa mở: **không tìm thấy**.
- Tìm mã tỉnh trong danh sách tỉnh: có thể tìm thấy; tìm mã xã/phường chưa tải: không.
- Tìm tên có dấu/không dấu hiện chỉ tác động trên tập tỉnh. Có dấu có thể khớp `name`; không dấu có thể khớp `normalizedName` nếu API trả về trường đó. Điều này không mở rộng tập dữ liệu sang children.

Đây là **lọc tại frontend trên tập dữ liệu cấp tỉnh**, không phải tìm kiếm toàn hệ thống. Thông báo “Kết quả” cũng đếm các tỉnh lọc được, không phải tổng kết quả trên toàn danh mục.

## 4. Khả năng tìm kiếm hiện có ở Backend

Endpoint `GET /api/administrative-areas/search?q=...&limit=...` đã được khai báo ở controller và frontend repository. Repository frontend encode `q` và mặc định truyền `limit=15`; màn hình Admin đang được audit **không gọi hàm đó**. Một dialog khác có sử dụng `searchAreas`, nên hàm tìm kiếm không phải mã chết toàn dự án. Tham chiếu: [controller search](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/controller/AdministrativeAreaController.java#L45-L59), [frontend search repository](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/data/administrative_area_repository.dart#L59-L75), [model kết quả tìm kiếm](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/lib/features/administrative_areas/data/models/administrative_area_model.dart#L58-L96).

Luồng Backend chuẩn hóa query bằng `normalizeText`, rồi gọi `searchNonQuarantined` không có điều kiện giới hạn theo loại cấp hoặc tỉnh cha. Điều kiện tìm là `normalizedName LIKE %keyword% OR code = exactCode`; chỉ lấy `ACTIVE`, loại `UNVERIFIED_AND_QUARANTINED`, sắp xếp exact code/tên trước và giới hạn kết quả bằng `PageRequest`. Limit được clamp trong khoảng 1–50; API controller mặc định 10 nếu client không truyền. Response có `parentCode` và `parentName` để phân biệt tên trùng. Tham chiếu: [service search](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/AdministrativeAreaServiceImpl.java#L90-L119), [query repository](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/AdministrativeAreaRepository.java#L75-L95), [search response DTO](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/dto/response/AdministrativeAreaSearchResultResponse.java#L13-L39).

`normalizeText` chuyển chữ thường, chuyển `đ` thành `d`, bỏ dấu Unicode và chuẩn hóa khoảng trắng; do đó về mặt code, truy vấn có dấu và không dấu được quy về dạng chuẩn tương ứng. Tham chiếu: [normalizeText](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/LocationRankingServiceImpl.java#L309-L318).

**Kết luận về tập tìm kiếm:** query không khóa vào cấp tỉnh, nên về mặt triển khai có thể match mọi bản ghi `ACTIVE` không bị quarantine trong `administrative_areas`, bao gồm xã/phường chưa tải về frontend, với giới hạn kết quả tối đa 50. Không thể khẳng định trả về tất cả 3.355 bản ghi trong một lần gọi: API là search giới hạn kết quả, không phải danh sách đầy đủ; trạng thái/quarantine có chủ đích loại một số bản ghi. Không chạy query thật trên database nên số lượng hiện tại và độ đầy đủ dữ liệu chưa được xác minh thực nghiệm.

### Index và hiệu năng

Entity khai báo index B-tree đơn trên `normalized_name`, `parent_id`, `(area_type, status)` và `trust_classification`. Query tìm tên dùng `LIKE '%keyword%'` (wildcard đứng đầu), thường không tận dụng được B-tree index trên normalized name để tìm substring. Tuy vậy, query trả tối đa 50 kết quả và danh mục dự kiến chỉ vài nghìn hàng; nên đo `EXPLAIN`/latency trên DB thực trước khi thêm index hoặc đổi cơ chế tìm kiếm. Mã định danh chính có unique index trên `code`, hỗ trợ nhánh exact code. Tham chiếu: [entity/index khai báo](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/AdministrativeArea.java#L15-L25), [search query](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/AdministrativeAreaRepository.java#L79-L95).

## 5. Đối chiếu test và tình huống yêu cầu

### Có bằng chứng test tự động trong mã nguồn

- Flutter test mock luồng tải tỉnh, mở rộng tỉnh và lấy children; mock `/provinces` trả các trường cấp tỉnh, không có child count; count chỉ xuất hiện sau response `/children`: [test hierarchy](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_admin_areas_phase4_test.dart#L57-L181).
- Flutter test kiểm tra tìm mã `79` và lọc danh sách tỉnh; mock handler không định tuyến `/search` trong test màn hình: [test search tỉnh](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/frontend/web/test/admin_admin_areas_phase4_test.dart#L504-L619).
- Backend controller test xác nhận 34 tỉnh, children của mã `79`, tìm `Hà Nội` có dấu/`ha noi` không dấu, và trả parent context cho tên trùng: [controller tests](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/AdministrativeAreaControllerTest.java#L40-L103).
- Không thấy bằng chứng trong các test đã rà soát rằng màn hình Admin tìm được child chưa mở rộng, hoặc có test riêng trực tiếp chứng minh truy vấn endpoint bằng mã xã/phường, ví dụ ward ở Hà Nội/HCMC. Backend query hỗ trợ exact code theo code path, nhưng tình huống mã cấp dưới cụ thể chưa được kiểm chứng runtime.

### Kết quả các tình huống người dùng nêu

Các kết quả dưới đây là suy luận từ call path, không phải request thực tế:

| Tình huống | Search hiện tại trên trang Admin | Backend `/search` theo code |
|---|---|---|
| Xã Hà Nội, chưa mở Hà Nội | Không thấy; chỉ lọc 34 tỉnh | Có thể trả về nếu ACTIVE, không quarantine, và khớp query |
| Phường TP.HCM, chưa mở TP.HCM | Không thấy | Có thể trả về theo cùng điều kiện |
| Child của tỉnh khác chưa mở | Không thấy | Có thể trả về theo cùng điều kiện |
| Mã đơn vị | Chỉ mã tỉnh trong `_provinces` được xét | Exact `code` được hỗ trợ |
| Tên có dấu/không dấu | Chỉ lọc tên tỉnh có trong state | Backend chuẩn hóa query và tìm theo normalized name; test có dấu/không dấu cho Hà Nội |

## 6. Đề xuất tối ưu (chưa triển khai)

1. **Tìm kiếm toàn cục:** debounce ô tìm kiếm (khoảng 250–350 ms), chỉ gọi `/search` khi query đủ dài (ngoại lệ cho mã code), hủy/bỏ qua response cũ khi người dùng tiếp tục nhập. Giữ giới hạn backend hiện tại; không tải hàng nghìn bản ghi xuống frontend.
2. **Hiển thị kết quả đúng phân cấp:** khi query có kết quả child, hiển thị kết quả search độc lập trong panel/list có tên tỉnh cha và mã; hoặc cho phép chọn kết quả rồi điều hướng/mở rộng tỉnh tương ứng. Không nên ép kết quả child thành một kết quả province giả.
3. **Đếm children không cần tải hết:** thêm `childrenCount` vào DTO tỉnh, tính bằng `COUNT`/grouped aggregate cho children ACTIVE và không quarantine theo cùng quy tắc với endpoint children. Không tính bằng việc tải toàn bộ children; xác định quy tắc status/quarantine thống nhất để số đếm khớp danh sách nhìn thấy.
4. **Giữ lazy load và cache children:** cơ chế hiện tại hợp lý để mở rộng cây theo nhu cầu; UI có thể hiển thị count backend ngay, còn danh sách con tiếp tục chỉ fetch khi user mở tỉnh.
5. **Bổ sung test:** widget test xác nhận nhập tên xã/mã xã gọi search và hiển thị parent context; test race giữa query; controller/integration test cho tên có dấu/không dấu, exact code child, inactive/quarantined exclusion, limit clamp. Chỉ chạy integration tests sau khi xác nhận profile và datasource test an toàn.
6. **Đánh giá hiệu năng DB bằng dữ liệu thật:** chạy `EXPLAIN`/đo latency cho truy vấn substring và exact code trong môi trường được phép; không thay index trước khi có số đo.

## 7. File có khả năng cần chạm nếu được duyệt triển khai

- UI/state và search result presentation: `frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart`.
- Endpoint wrapper hiện có: `frontend/web/lib/features/administrative_areas/data/administrative_area_repository.dart`.
- Province DTO/backend aggregate count nếu làm số lượng ngay khi mở trang: `backend/.../dto/response/AdministrativeAreaResponse.java`, `AdministrativeAreaServiceImpl.java`, `AdministrativeAreaRepository.java`.
- Tests: `frontend/web/test/admin_admin_areas_phase4_test.dart`, `backend/src/test/java/.../AdministrativeAreaControllerTest.java` và repository tests tương ứng.

Đây chỉ là phạm vi dự kiến, chưa có file code nào được thay đổi trong audit.
