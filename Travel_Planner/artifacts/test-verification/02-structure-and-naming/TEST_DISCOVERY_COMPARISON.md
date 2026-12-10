# Đối chiếu discovery trước/sau — giai đoạn 2.2

| Chỉ số | Baseline 2.1 | Sau tổ chức | Giải thích |
|---|---:|---:|---|
| Java declarations | 902 | 902 | Giữ nguyên từng method, bao gồm annotation parameterized viết đầy đủ |
| Backend offline executions | 440 | 439 | 1 test SMTP chuyển opt-in; không mất test |
| Backend offline pass/fail/error/skip | 438 / 2 / 0 / 0 | 437 / 2 / 0 / 0 | Hai lỗi baseline giữ nguyên |
| MySQL declarations | 476 | 476 | Discovery-only đủ; runtime BLOCKED |
| Manual SMTP | 1 pass do return sớm | 1 opt-in, không chạy | Giữ nguyên body/false-pass limitation, xử lý nội dung ở 2.3 |
| Mobile declarations / execution | 652 / 652 | 652 / 652 | Đối chiếu theo source case và line; không thêm coverage |
| Web declarations / execution | 154 / 166 | 154 / 166 | Bốn khai báo được lặp trên bốn viewport, thêm 12 lượt |

## Maven selection

- Surefire trong lifecycle `test`: nhận `*Test.java`, `*Tests.java`, `*IT.java`; loại tên `*E2ETest.java` và tag `mysql-integration | manual-smtp | e2e`. Do đó IT offline vẫn chạy nhanh trong `mvn test`; không chuyển sang MySQL chỉ vì hậu tố IT.
- Failsafe trong `integration-test`/`verify`: nhận ba pattern trên, chọn tag `mysql-integration`, loại `manual-smtp`. Không trùng với selection mặc định Surefire.
- Profile `manual-smtp`: Surefire chỉ chọn tag `manual-smtp`, vẫn loại MySQL/e2e. Lệnh opt-in là `.\mvnw.cmd test -Pmanual-smtp -Dtest=ManualSmtpSmokeIT`; không chạy lệnh này trong phiên này. Không thay body SMTP hoặc dùng credentials thật.
- Không có E2E thực tế để thực thi. Pattern/tag đảm bảo tên E2E không lọt vào offline; không dựng profile/framework E2E mới.
- `TravelPlannerApplicationTests` → `integration/application/TravelPlannerApplicationIT`: khắc phục mismatch plural Tests/singular Test của Failsafe. Thêm 1 ca vào tập MySQL có thể discovery (475 → 476); chưa chạy Spring context của ca đó.

## Discovery-only bằng JUnit thật

Kết quả probe: `{"offline": {"methods": 425, "tests": 420, "templates": 5}, "mysql": {"methods": 476, "tests": 476, "templates": 0}, "manual": {"methods": 1, "tests": 1, "templates": 0}}`. Probe sử dụng JUnit Launcher 6.0.3 đã có trong Maven cache, chỉ gọi discover(), không gọi execute(), không thêm dependency vào pom và không kết nối DB. So sánh đủ 902 method/template với source: `{"offline": {"missing": [], "unexpected": []}, "mysql": {"missing": [], "unexpected": []}, "manual": {"missing": [], "unexpected": []}}`.

425 khai báo offline gồm 420 test thường + 5 parameterized templates, tạo 439 runtime executions. 476 ca MySQL và 1 ca SMTP được discovery riêng. Không tính helper thành test.

## Đối chiếu từng runtime execution

Chênh lệch giữa tập backend dự kiến (đã bỏ SMTP theo opt-in) và thực chạy: `{"missing": [], "unexpected": []}`. Case comparison lưu cả trạng thái trước/sau, tên cũ/mới và số execution. Hai lỗi giữ nguyên: EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit và SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema.

Docker daemon vẫn báo thiếu dockerDesktopLinuxEngine. Không tắt guard, không chạy Failsafe trên database development, không đổi H2 hoặc schema configuration. Compile/discovery thành công không được báo là MySQL runtime pass.
