# Nhật ký Defect (Defect Log) — Travel Planner

> Vòng đời: **Mở → Điều tra → Đã sửa (commit) → Regression test (mã TC) → Đóng** · Mức: Critical / Major / Minor.
> Nguồn nhập: lịch sử commit `fix(...)` + GitHub Issues của repo đề tài. Trước bảo vệ yêu cầu 0 Critical/Major đang Mở.

| ID | Ngày phát hiện | Mức | Triệu chứng | Nguyên nhân | Bản sửa | Regression test | Trạng thái |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DEF-01 | 2026-12-15 | Major | Ảnh runtime container chứa gói OS có lỗi bảo mật HIGH (11 CVE Ubuntu) | Base image đóng băng theo digest, chưa vá | `c21f1fa` — apt upgrade trong runtime stage + job scan-only Trivy | Quét Trivy HIGH/CRITICAL chặn publish (CD) | Đóng |
| DEF-02 | 2026-12-15 | Minor | CI fail ngẫu nhiên do tải Maven dependency lỗi thời (transient) | Không có retry HTTP ở resolver | `3ca3990` — MAVEN_ARGS retry 429/5xx | Run CI xanh lặp lại | Đóng |
| DEF-03 | 2026-12-15 | Minor | Gitleaks báo dương tính secret trong template production | Chuỗi mẫu bị nhận nhầm key | `28a64b5` — resolve false positive | Security job xanh, baseline lịch sử ở `2e3678c` | Đóng |
| DEF-04 | 2026-12-11 | Minor | Cờ feature không dùng vẫn tồn tại trong feed cộng đồng mobile | leftover flag sau refactor | `a18daeb` | `flutter analyze` + UI suite mobile pass | Đóng |
| DEF-05 | 2026-12-10 | Major | Màn hình hồ sơ vỡ layout; retry đăng bài sai | Bố cục chưa responsive; retry thiếu backoff | `8ef0462` | `TC-UI-USER-*`, `TC-UI-COMM-*` (widget suite) | Đóng |
| DEF-06 | 2026-12-10 | Minor | Fixture giữa các suite chạm nhau; dependency CVE | Fixture chia sẻ trạng thái | `dc37bd7` — isolate fixtures | surefire + flutter suites pass độc lập | Đóng |
| DEF-07 | 2026-12-07 | Major | Vài test mobile/web admin fail sau merge | API client và widget bất đồng bộ hợp đồng mới | `19c4ac3` | Toàn bộ FE suite pass (xem execution-evidence) | Đóng |
| DEF-08 | 2026-12-18 | Minor | Nhánh `discoverAction` của TomTomPlacesProvider không bao giờ khớp (dead branch) | Giá trị sau `toLowerCase()` được so khớp phân biệt hoa-thường với chuỗi literal `discoverAction` nên mọi input đều rớt nhánh | Chưa sửa — hành vi hiện tại được ghi nhận trong test | Khi sửa: mở lại assert trong `TC-UNIT-PL-86` và cập nhật tài liệu provider | Mở |
| DEF-09 | 2026-12-18 | Minor | `normalizeAddress` không chuẩn hóa "tp. cần thơ" khi cụm từ kết thúc chuỗi (quy tắc Cần Thơ chết) | `\b` mặc định của Java không coi ký tự Unicode (`ơ`) là word char → `\b` cuối pattern không bao giờ thỏa mãn | `PlaceNormalizationServiceImpl.java:59` đổi cờ thành `(?iU)` (UNICODE_CHARACTER_CLASS) | `TC-UNIT-PL-101 bước 2d` | Đóng |

## Quy trình ghi nhận từ nay

1. Defect phát hiện khi chạy test/CI/UAT → tạo GitHub Issue nhãn `bug/{critical|major|minor}` + ID `DEF-nn` ở đây.
2. Khi sửa: link commit vào cột "Bản sửa"; **bắt buộc** thêm/cập nhật một TC regression (mã `TC-*`) phủ đúng nhánh lỗi — nếu TC thuộc test đã gộp, ghi rõ `TC-... bước n`.
3. Đóng issue sau khi CI xanh với regression test.

> Ghi chú: các defect CI/CD (DEF-01..04, 06) thuộc hạ tầng, regression là chính check của pipeline; các defect nghiệp vụ (DEF-05, 07) map thẳng vào bộ test UI/FE.
