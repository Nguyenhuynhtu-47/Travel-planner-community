# Bằng chứng thực thi kiểm thử (Execution Evidence) — Travel Planner

> Minh chứng Phụ lục F: kết quả kiểm thử tự động **local ngày 22/12/2026** và kết quả thủ công ghi trong Excel **ngày 21/12/2026**. Thời gian sử dụng múi giờ **Asia/Ho_Chi_Minh (UTC+7)**; không xem đây là kết quả của một run CI mới.

## 1. Phiên thực thi và phiên bản mã nguồn

- **Nhánh:** `feat/continuous-deployment`.
- **Commit SHA:** `3df954767e9dc20a3e9aa55a7a0b268b3cd4e3b6`.
- **Phiên tự động local:** bắt đầu **08:41:00**, chốt hồ sơ **08:57:00 ngày 22/12/2026**.
- **Môi trường:** Java **22.0.2**; Flutter **3.47.7**; Dart **3.13.5**; Docker Engine **29.2.1**; PowerShell **5.1**; MySQL **8.0.36** disposable. Chi tiết: [environment.txt](evidence/2026-12-22/environment.txt).
- **Hồ sơ:** [test-summary.txt](evidence/2026-12-22/test-summary.txt) tổng hợp kết quả tự động; [Testcase_Manual.xlsx](Testcase_Manual.xlsx) ghi kết quả thủ công. Log thực thi ghi lệnh, thư mục làm việc, SHA, thời gian bắt đầu/kết thúc và exit code.

## 2. Tổng hợp kết quả chạy thực tế

| Hạng mục | Lệnh thực thi | Kết quả | Độ phủ (Coverage) | Tệp minh chứng (Log) |
|---|---|---|---|---|
| **Backend Offline** | `mvnw.cmd -B -ntp test` | **536/536 Pass (100%)** | Gộp JaCoCo | [backend-offline.txt](evidence/2026-12-22/backend-offline.txt) |
| **Backend MySQL Integration** | `run-disposable-tests.ps1 -Runs 1 -TestProfile mysql-tests` | **232/232 Pass (100%)** | Gộp JaCoCo | [backend-mysql-tests.txt](evidence/2026-12-22/backend-mysql-tests.txt) |
| **Backend HTTP E2E** | `run-disposable-tests.ps1 -Runs 1 -TestProfile backend-e2e` | **2/2 Pass (100%)** | Gộp JaCoCo | [backend-e2e.txt](evidence/2026-12-22/backend-e2e.txt) |
| **Backend Combined Coverage** | `jacoco:merge@merge-executed` + `jacoco:report@report-combined` | **BUILD SUCCESS**; không có cảnh báo class data mismatch | **89,73% Lines / 70,73% Branch** | [backend-combined-coverage.txt](evidence/2026-12-22/backend-combined-coverage.txt) |
| **Flutter Mobile** | `flutter test --no-pub --coverage --reporter expanded` | **477/477 Pass (100%)** | **71,61% Lines** | [flutter-mobile-test-coverage.txt](evidence/2026-12-22/flutter-mobile-test-coverage.txt) |
| **Flutter Web Admin** | `flutter test --no-pub --coverage --reporter expanded` | **122/122 Pass (100%)** | **84,87% Lines** | [flutter-web-test-coverage.txt](evidence/2026-12-22/flutter-web-test-coverage.txt) |
| **Flutter Mobile Analyze** | `flutter analyze --no-pub` | **No issues found!** | — | [flutter-mobile-analyze.txt](evidence/2026-12-22/flutter-mobile-analyze.txt) |
| **Flutter Web Analyze** | `flutter analyze --no-pub` | **No issues found!** | — | [flutter-web-analyze.txt](evidence/2026-12-22/flutter-web-analyze.txt) |
| **MC-01 – NFR-06** | Thủ công: kiểm thử vùng chạm cảm ứng | **Pass**; ngày **21/12/2026**, theo sheet `MC-01` | Không áp dụng | [Testcase_Manual.xlsx — sheet MC-01](Testcase_Manual.xlsx) |
| **MC-02 – NFR-07** | Thủ công: kiểm thử độ tương phản màu | **Pass**; ngày **21/12/2026**, theo sheet `MC-02` | Không áp dụng | [Testcase_Manual.xlsx — sheet MC-02](Testcase_Manual.xlsx) |
| **Tổng hợp kiểm thử tự động** | Tổng hợp năm nhóm test từ XML/log và coverage từ CSV/LCOV | **1.369/1.369 Pass (100%)**; **Failures 0, Errors 0, Skipped 0** | Backend **89,73% Lines / 70,73% Branch**; Mobile **71,61% Lines**; Web **84,87% Lines** | [test-summary.txt](evidence/2026-12-22/test-summary.txt) |

Hai ca thủ công **không cộng vào 1.369 lượt tự động**. Hai lệnh analyze và bước gộp coverage cũng không được tính là test case. Năm nhóm tự động đều có exit code **0**, không có failure, error hoặc skipped.

Kết quả thủ công được đối chiếu tại ô `F6` (ngày thực hiện), `J6` (kết quả chung) và các bước `I19:I24` của từng sheet trong Excel; cả hai sheet ghi người kiểm thử là **Tự** và sáu bước **Pass**. Đây là kết quả được ghi trong hồ sơ, không phải thao tác kiểm thử thiết bị được thực hiện lại trong phiên local ngày 22/12/2026.

## 3. Phạm vi và phương pháp kiểm thử

- **Backend Offline:** Unit và các API/Integration test không cần MySQL; kết quả lấy từ **96 XML mới** trong thư mục riêng. Không gọi toàn bộ 536 lượt là Unit Test.
- **Backend MySQL Integration:** tag `mysql-integration`, gồm API contract và Integration test trên MySQL disposable. **HTTP E2E:** tag `e2e`, chạy trên container/schema disposable riêng.
- **Flutter Mobile/Web Admin:** chạy các test trong `test/` của mỗi package, gồm unit, widget và luồng nghiệp vụ; không đồng nghĩa với kiểm thử trên điện thoại thật.
- **Đơn vị đếm:** 1.369 là số **lượt thực thi**, có thể khác số khai báo/ID trong [test-cases.md](test-cases.md) do JUnit parameterized invocations và các ca Flutter sinh trong vòng lặp. Không cộng lại kết quả từ nhiều lần chạy.
- **Lệnh và cấu hình:** Maven có tham số riêng cho thư mục XML/coverage; lệnh đầy đủ nằm trong log. Giữ nguyên selector, tag, assertion, ngưỡng và mã test. Harness chạy lifecycle `verify`, có biên dịch/đóng gói Backend; không build APK/Web Production hoặc deploy trong phiên này.
- **Ngoài phạm vi phiên tự động:** `manual-smtp` bị loại theo cấu hình hiện hành, không gửi email thật; MC-01/MC-02 dùng kết quả Excel ngày 21/12. Không suy tình trạng defect Critical/Blocker hoặc hiệu năng Production chỉ từ kết quả pass.

## 4. Báo cáo độ phủ mã nguồn

| Phạm vi | Công cụ | Dòng được phủ / tổng dòng | Line coverage | Nhánh được phủ / tổng nhánh | Branch coverage |
|---|---|---:|---:|---|---:|
| Backend gộp offline + MySQL + E2E | JaCoCo | 11.433/12.741 | **89,73%** | 5.550/7.847 | **70,73%** |
| Flutter Mobile | LCOV (`flutter test --coverage`) | 14.830/20.710 | **71,61%** | Không thu thập trong LCOV này | — |
| Flutter Web Admin | LCOV (`flutter test --coverage`) | 8.173/9.630 | **84,87%** | Không thu thập trong LCOV này | — |

Đối chiếu số liệu tổng hợp tại [test-summary.txt](evidence/2026-12-22/test-summary.txt). File này do script tổng hợp từ kết quả chạy và dữ liệu coverage; không phải bảng phần trăm do runner tự in vào log. Tỷ lệ coverage được tính bằng số dòng/nhánh được phủ chia tổng số dòng/nhánh tương ứng, nhân 100.

Backend giữ nguyên loại trừ seeder và migration/data-initializer một lần trong POM. Chỉ gộp ba file JaCoCo mới của offline, MySQL và E2E; không sử dụng dữ liệu `.exec` lịch sử. Frontend lấy dữ liệu LCOV mới từ `flutter test --coverage`. Số dòng jscpd và số khai báo test không phải mẫu số coverage.

Dữ liệu gốc lưu local tại `artifacts/test-execution/20261222/`: `combined-jacoco.csv`, `combined-jacoco.xml`, `flutter-mobile-lcov.info`, `flutter-web-lcov.info` và `summary.json`. Các đường dẫn này bị Git ignore nên không tạo hyperlink minh chứng GitHub; báo cáo theo lớp có trong CSV/XML local.

## 5. Cơ sở dữ liệu và tính toàn vẹn minh chứng

Dùng nguyên trạng harness `backend/scripts/run-disposable-tests.ps1` với `-Runs 1`: MySQL **8.0.36**, container mới cho từng nhóm, port chỉ bind loopback, dữ liệu MySQL trên tmpfs và schema mới rỗng được kiểm chứng trước khi khởi tạo JPA. Không sử dụng database local dùng chung hoặc Production.

| Nhóm | Run ID disposable | Số test | Failures / Errors / Skipped | Cleanup container |
|---|---|---:|---|---|
| Backend MySQL Integration | `250c4e93c603` | 232 | 0 / 0 / 0 | Đã xác nhận |
| Backend HTTP E2E | `9af05df68cd7` | 2 | 0 / 0 / 0 | Đã xác nhận |

- **Kiểm chứng kết quả:** đối chiếu exit code, XML failures/errors/skipped, tổng kết runner và `run-summary.json` của harness; không chỉ dựa vào chuỗi `BUILD SUCCESS`. Một số log có ERROR/WARN do kịch bản âm chủ động phát sinh, không đồng nghĩa test thất bại.
- **Minh chứng trong repository:** 10 file TXT tại `docs/testing/evidence/2026-12-22/` và Excel [Testcase_Manual.xlsx](Testcase_Manual.xlsx). Các hyperlink tương đối trong tài liệu không phụ thuộc tên nhánh và hoạt động trên GitHub khi file đích được commit đầy đủ.
- **Dữ liệu local:** XML Backend offline, public reports đã làm sạch thông tin nhạy cảm, run-summary, CSV/XML JaCoCo, LCOV và SHA-256 log tại `artifacts/test-execution/20261222/`; dữ liệu cũ không được cộng vào kết quả mới. Các tệp artifacts hiện bị Git ignore và không tự đi kèm khi push tài liệu.
- **Phân biệt nguồn:** log tự động là bằng chứng thực thi local ngày 22/12/2026; Excel là hồ sơ thủ công ngày 21/12/2026. Không dùng các tệp này để khẳng định một run CI mới đã pass.
