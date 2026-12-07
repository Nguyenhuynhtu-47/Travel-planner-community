# Prompt: Audit mức độ đáp ứng Rubric đồ án Travel Planner

> Dùng prompt này trong Antigravity/Coding Agent tại thư mục gốc repository `Travel_Planner`.
> Mục tiêu là **đánh giá hiện trạng và lập kế hoạch gap analysis**, không triển khai tính năng và không tự ý sửa mã nguồn.

---

## PROMPT

Bạn đang làm vai trò **Software Architect, QA Lead và Reviewer độc lập** cho đồ án:

**Tên đề tài:** Tìm hiểu công nghệ Flutter, Spring Boot và xây dựng nền tảng cộng đồng chia sẻ và cá nhân hóa lộ trình du lịch (Travel Planner).

Hãy đọc kỹ rubric `Rubric_Do_An_Mon_Hoc_CNPM_v2.docx` mà người dùng cung cấp (tìm trong workspace/project; nếu không tìm thấy, dừng và yêu cầu cung cấp rubric, không tự suy đoán tiêu chí). Sau đó kiểm tra toàn bộ repository Travel Planner để xác định chính xác:

1. Những yêu cầu rubric đã đáp ứng.
2. Những yêu cầu mới đáp ứng một phần.
3. Những yêu cầu chưa đáp ứng.
4. Những yêu cầu chưa đủ bằng chứng để kết luận.
5. Những việc cần làm tiếp theo, ưu tiên theo mức độ ảnh hưởng đến điều kiện bảo vệ và điểm rubric.

**Đầu ra bắt buộc:** tạo file Markdown:

`docs/audit/rubric-compliance-gap-analysis-plan.md`

Nếu thư mục `docs/audit/` chưa tồn tại thì tạo thư mục. Không tạo file ở thư mục gốc. Nếu file đã tồn tại, đọc nội dung cũ và cập nhật có chọn lọc, không ghi đè mất thông tin còn giá trị.

## 1. Quy tắc kiểm tra bắt buộc

- Đọc `AGENTS.md`, các hướng dẫn trong `docs/ai/`, tài liệu kiến trúc, SRS/SDD, roadmap, development log, test report, deployment docs và các tài liệu liên quan trước khi đánh giá.
- Khảo sát cả ba phần: **Backend Spring Boot, Mobile Flutter và Web Admin Flutter**; đồng thời kiểm tra CI/CD, database, triển khai, bảo mật, kiểm thử và tài liệu.
- Đối chiếu tài liệu với mã nguồn thực tế. Tài liệu ghi “done” không tự động được xem là đã hoàn thành.
- Ưu tiên bằng chứng có thể kiểm chứng: đường dẫn file, class/function/API, migration, test case, lệnh chạy, báo cáo test, workflow CI/CD, URL môi trường triển khai, commit/PR và ảnh chụp/log nếu có.
- Khi cần xác minh, chạy các lệnh kiểm tra an toàn như test, build, lint, static analysis. Không chạy lệnh có nguy cơ xóa dữ liệu hoặc làm thay đổi môi trường.
- Không truy cập, in ra hoặc ghi vào báo cáo các giá trị bí mật trong `.env`, credentials, API keys, token, private key. Chỉ ghi nhận có/không có cấu hình và kết quả quét secret.
- Không sửa mã nguồn, không refactor, không thay đổi cấu hình runtime, không migrate database, không tạo dữ liệu production.
- **Không stage, commit, push hoặc tạo branch.**
- Không tự nhận đã có người dùng thật, khảo sát, phỏng vấn, triển khai production, CI/CD hoặc kết quả đo nếu không tìm thấy bằng chứng.
- Phân biệt rõ: đã implement, đã test, đã deploy, đã được người dùng thực nghiệm và đã có hồ sơ minh chứng. Đây là các trạng thái khác nhau.
- Nếu không thể xác minh do thiếu quyền, thiếu môi trường hoặc thiếu dữ liệu, đánh dấu **Chưa đủ bằng chứng**, không tự suy luận thành Đạt.
- Mọi kết luận phải gắn với bằng chứng cụ thể và vị trí của bằng chứng.
- Không cố ép hệ thống phải có chức năng ngoài phạm vi đề tài. Đánh giá tính phù hợp với mục tiêu, phạm vi và sản phẩm đã đăng ký ở Bước 3 của rubric.

## 2. Bối cảnh sản phẩm cần dùng khi đối chiếu

Travel Planner là nền tảng cộng đồng chia sẻ và cá nhân hóa lộ trình du lịch, gồm:

- **Mobile App:** Flutter; người dùng đăng ký/đăng nhập, quản lý hồ sơ, tạo và quản lý lịch trình cá nhân, quản lý ngày/hoạt động/địa điểm/thời gian/chi phí, tìm kiếm và khám phá lịch trình, lưu/yêu thích/theo dõi/đánh giá/bình luận, chia sẻ nội dung, sao chép lịch trình công khai để cá nhân hóa, bản đồ và các chức năng cộng đồng liên quan.
- **Web Admin:** Flutter Web; quản trị và kiểm duyệt người dùng/nội dung, quản lý khu vực hành chính, nhật ký kiểm toán, cấu hình hệ thống và các chức năng quản trị đã triển khai.
- **Backend:** Spring Boot REST API, JWT authentication/authorization, MySQL; xử lý nghiệp vụ tập trung, không nhân bản business logic trên client.
- **Tích hợp và hạ tầng:** bản đồ/địa điểm, thông báo, Firebase Cloud Messaging (nếu còn trong mã nguồn hiện tại), CI/CD và môi trường triển khai theo trạng thái thực tế.
- Công nghệ và cấu trúc phải lấy từ repository hiện tại, không mặc định rằng mọi nội dung trong mô tả trên vẫn đang hoạt động.

Dùng bối cảnh này để đánh giá đúng phạm vi. Không đánh đồng “có nhiều chức năng” với “đáp ứng rubric”; rubric còn yêu cầu thiết kế, chất lượng, kiểm thử, triển khai, thực nghiệm và minh chứng.

## 3. Các nhóm tiêu chí phải đánh giá

Rubric có tổng 100 điểm. Phải đánh giá đủ tất cả tiêu chí dưới đây, kể cả tiêu chí không thể hoàn thành chỉ bằng kiểm tra repository.

### TC1 — Tính thực tiễn và hiểu biết vấn đề (10 điểm)

Kiểm tra hồ sơ và bằng chứng về:

- Bối cảnh, vấn đề thực tế, chân dung người dùng, bên liên quan và phạm vi làm/không làm.
- Phỏng vấn/khảo sát người dùng hoặc bên liên quan; số lượng, biên bản, dữ liệu gốc.
- So sánh với giải pháp hiện có (ví dụ Wanderlog, TripIt, Metrip và các giải pháp phù hợp khác), nêu khoảng trống và điểm khác biệt.
- KPI nghiệp vụ định lượng được chốt ở Bước 3 và duy trì nhất quán đến bảo vệ.

Đặc biệt đối chiếu các ngưỡng rubric: Mức 5 yêu cầu tối thiểu 3 bên liên quan hoặc ít nhất 30 phiếu khảo sát, so sánh ít nhất 3 giải pháp và ít nhất 5 KPI; Mức 4 yêu cầu ít nhất 2 bên liên quan, so sánh 2 giải pháp và ít nhất 3 KPI. Không tự tạo dữ liệu khảo sát.

### TC2.1 — Phân tích nghiệp vụ, đặc tả yêu cầu và thiết kế–giải pháp (10 điểm)

Kiểm tra:

- User story/use case có acceptance criteria; business rules; mô hình quy trình nghiệp vụ; data dictionary.
- SRS/SDD và các sơ đồ: context, component, ERD/class, sequence, deployment.
- Mức độ khớp giữa sơ đồ/tài liệu với mã nguồn thực tế.
- Yêu cầu phi chức năng có ràng buộc định lượng (thời gian phản hồi, người dùng đồng thời, bảo mật, khả dụng, v.v.).
- Lý do chọn kiến trúc/công nghệ, phương án thay thế và trade-off; ghi nhận thay đổi thiết kế.

Mốc tham chiếu: Mức 5 cần 100% user story/use case có acceptance criteria, ít nhất 4 loại sơ đồ khớp 100% khi đối chiếu ngẫu nhiên và ít nhất 5 NFR định lượng. Mức 4 cần tối thiểu 80%, ít nhất 3 loại sơ đồ khớp từ 80% và ít nhất 3 NFR định lượng. Mức 3 cần tối thiểu 50%, ít nhất 2 loại sơ đồ khớp từ 60% và ít nhất 1 NFR định lượng.

### TC2.2 — Mức độ hoàn thiện sản phẩm và khối lượng công việc (10 điểm)

Kiểm tra:

- Danh sách chức năng chính đã cam kết ở Bước 3 và trạng thái thực tế trên Mobile, Admin, Backend.
- Tính ổn định của các luồng nghiệp vụ end-to-end; validation, exception handling, phân quyền, logging, empty state, offline/network failure, timeout và responsive UI.
- Mức hoàn thành so với phạm vi/khối lượng đã đăng ký; không lấy số lượng tính năng ngoài cam kết để thay thế.
- Môi trường production/staging công khai, khả năng truy cập của người dùng thật và demo trực tiếp.
- Khả năng build từ repository đã nộp.

Mức 5 đòi hỏi 100% chức năng chính đã cam kết hoạt động ổn định, đạt ít nhất 100% khối lượng cam kết, có production/staging công khai và người dùng thật, demo trực tiếp không lỗi. Không được kết luận đạt các điều kiện này chỉ từ việc ứng dụng chạy local.

### TC2.3 — Làm chủ và kiểm soát LLM/Agentic AI (5 điểm)

Kiểm tra:

- AI Usage Log hoặc bản cam kết không sử dụng AI.
- Nhật ký có công cụ, mục đích, phần việc AI hỗ trợ, phần sinh viên kiểm tra/chỉnh sửa và minh chứng liên quan.
- Đối chiếu tính nhất quán với lịch sử Git, tài liệu và khả năng giải thích mã nguồn.
- Khả năng giải thích ngẫu nhiên các vị trí mã nguồn/tài liệu có AI hỗ trợ; lỗi/ảo giác AI được phát hiện và sửa.
- Không coi việc dùng AI là vi phạm; trọng tâm là khả năng làm chủ sản phẩm và tính trung thực của nhật ký.

### TC2.4 — Chất lượng mã nguồn và quản lý chất lượng phần mềm (10 điểm)

Kiểm tra:

- Coding convention, cấu trúc module, separation of concerns, maintainability, error handling, logging.
- Lint/static analysis cho backend, mobile và web; báo cáo issue Blocker/Critical.
- Code duplication.
- Lịch sử commit phân bố theo thời gian; Pull Request/review nếu có.
- Secret scanning (gitleaks/truffleHog hoặc công cụ tương đương); không hiển thị secret.
- Dependency/license và nguồn gốc mã nguồn/thư viện quan trọng.
- Build tái lập từ repository.

Các mốc metric Mức 3/4/5 trong rubric cần được ghi rõ khi có dữ liệu: lint issue/1000 LOC lần lượt ≤20/≤5/0; Blocker/Critical ≤5/≤2/0; duplication ≤10%/≤5%/≤3%; tỷ lệ tuần có commit ≥50%/≥75%/≥90%; PR có review ≥30%/≥60%/≥90%; secret lộ ≤2/≤1/0.

### TC2.5 — Kiểm thử phần mềm (5 điểm)

Kiểm tra:

- Test plan, test case, kiểm thử thủ công và tự động.
- Unit, integration, API, widget/UI, end-to-end hoặc các tầng thực sự có trong dự án.
- Coverage report riêng theo backend/mobile/web và module cốt lõi.
- Tỷ lệ test case tự động hóa, tỷ lệ pass ở lần CI cuối cùng.
- Defect/bug tracker và trạng thái lỗi Critical/Blocker còn tồn.
- Kiểm thử các luồng chính, phân quyền, dữ liệu biên và lỗi mạng.

Mốc Mức 3/4/5: coverage module cốt lõi ≥30%/≥50%/≥70%; test case tự động hóa ≥20%/≥50%/≥70%; pass rate CI cuối ≥80%/≥95%/100%; defect Critical/Blocker còn tồn ≤3/≤1/0; số tầng kiểm thử ≥1/≥2/≥4. Không dùng số lượng test đơn thuần thay cho coverage.

### TC2.6 — Triển khai CI/CD và vận hành (5 điểm)

Kiểm tra:

- Pipeline cấu hình thực tế, các stage build/test/analyze/package/deploy.
- Pipeline có chạy được tại thời điểm audit; lịch sử run và tỷ lệ build xanh.
- Deploy tự động, lịch sử deploy, thời gian commit-to-staging.
- Môi trường triển khai, URL, cấu hình môi trường và hướng dẫn vận hành.
- Health check, logs, monitoring, alerting, rollback/backup nếu có.
- Tách biệt secret khỏi repository.

Mốc Mức 3/4/5: pipeline có ≥2/≥4/≥6 chặng; tỷ lệ thành công ≥60%/≥80%/≥90%; deploy tự động ≥1/≥5/≥10 lần; commit-to-staging ≤60/≤30/≤15 phút; vận hành từ không có giám sát đến health check rồi monitoring và cảnh báo. Nếu chưa có pipeline chạy được thì ghi rõ rủi ro quy tắc chặn G6.

### TC2.7 — Thực nghiệm với người dùng thực tế và cải tiến (5 điểm)

Kiểm tra hồ sơ thực nghiệm:

- Người tham gia thuộc nhóm người dùng mục tiêu, danh sách ẩn danh và biên bản.
- Kịch bản tác vụ thực tế, task success rate, dữ liệu thu thập.
- SUS hoặc CSAT/NPS tương đương.
- Phản hồi, vấn đề phát hiện và các vòng cải tiến.
- Đo trước–sau sau khi cải tiến.

Mốc Mức 3/4/5: tối thiểu 3/5/10 người dùng; task success ≥60%/≥80%/≥90%; SUS ≥55/≥68/≥80; có/không có vòng cải tiến đo lại trước–sau theo đúng rubric. Nếu không có thực nghiệm người dùng thật, ghi rõ rủi ro quy tắc chặn G7.

### TC3 — Chất lượng thuyết trình (10 điểm)

Đây là tiêu chí cần chuẩn bị hồ sơ/demo, không thể xác nhận chỉ từ source code. Đánh giá những gì repository đã hỗ trợ: kịch bản demo, slide nếu có, dữ liệu demo, hướng dẫn chạy, luồng demo trực tiếp. Nêu phần cần người thực hiện chuẩn bị. Metric gồm sai lệch thời gian trình bày và hình thức demo; Mức 5 yêu cầu demo trực tiếp trên môi trường thật, không lỗi.

### TC4 — Tổng hợp kiến thức, luận văn, tài liệu tham khảo và hình thức (10 điểm)

Kiểm tra:

- Luận văn có lập luận vấn đề → cơ sở lý thuyết → giải pháp → thực nghiệm → bàn luận → kết luận.
- Tài liệu ngoại ngữ chất lượng và việc vận dụng; trích dẫn.
- Báo cáo kiểm tra trùng lặp.
- Chính tả, định dạng; hình/bảng được đánh số, chú thích và dẫn chiếu.
- Tính nhất quán giữa luận văn, SRS/SDD, mã nguồn và sản phẩm.

Mốc Mức 3/4/5: ≥2/≥3/≥5 tài liệu ngoại ngữ chất lượng; tỷ lệ trùng lặp ≤30%/≤25%/≤20%; lỗi chính tả/định dạng ≤15/≤5/0; hình-bảng đánh số và dẫn chiếu ≥70%/≥90%/100%.

### TC5 — Chất lượng trả lời câu hỏi hội đồng (15 điểm)

Không thể chấm thay cho buổi bảo vệ. Hãy lập danh sách chủ đề cần ôn và những phần sinh viên phải hiểu sâu: kiến trúc Flutter–Spring Boot, luồng API, JWT/phân quyền, mô hình dữ liệu, các quyết định thiết kế, thuật toán tìm kiếm địa điểm/bản đồ, xử lý lỗi, bảo mật, test, CI/CD, triển khai và các thư viện/tích hợp. Chỉ ra các module có rủi ro khó giải thích và đề xuất câu hỏi vấn đáp tự kiểm tra.

### TC6 — Kết quả nổi bật (5 điểm)

Tìm minh chứng có thật như bài báo, giải thưởng, xác nhận sử dụng thực tế, chứng nhận sở hữu trí tuệ hoặc kết quả nổi bật được Khoa thống nhất. Nếu không có thì ghi “Chưa có minh chứng”, không tạo thành tích.

## 4. Quy tắc chặn và rủi ro bắt buộc rà soát

Đối chiếu đầy đủ các điều kiện sau và ghi rõ tình trạng:

- **G1:** Không có bản cam kết sản phẩm cuối cùng và bộ metric được thống nhất trước mốc 50% thời gian, hoặc bộ môn kết luận đề tài chưa rõ → không đủ điều kiện bảo vệ.
- **G2:** Báo cáo tiến độ dưới 0,5 lần/tuần → TC2.2 và TC2.4 giảm 1 mức.
- **G3:** Không nộp AI Usage Log và cũng không có cam kết không dùng AI → TC2.3 tối đa Mức 2.
- **G4:** Nhật ký AI mâu thuẫn Git/vấn đáp → TC2.3 = 0 và kích hoạt quy trình kiểm tra đạo văn.
- **G5:** Không có test tự động và không có tài liệu kiểm thử thủ công → TC2.5 tối đa Mức 1.
- **G6:** Không có pipeline CI/CD chạy được lúc bảo vệ → TC2.6 tối đa Mức 2.
- **G7:** Không có thực nghiệm người dùng thật → TC2.7 tối đa Mức 1.
- **G8:** Repository không cấp quyền cho hội đồng hoặc không build được từ mã nguồn nộp → TC2.2 và TC2.4 giảm 1 mức.
- **G9:** Sản phẩm không tương xứng khối lượng/thời gian/số lượng sinh viên đăng ký → TC2.2 tối đa Mức 2.
- **G10:** Có kết luận vi phạm đạo văn từ V2 trở lên → áp dụng hệ quả tương ứng.

Rà soát thêm quy trình Bước 1–4, đặc biệt sổ tiến độ hằng tuần, bản cam kết sản phẩm + metric trước mốc 50%, phê duyệt/rà soát của bộ môn và hồ sơ bảo vệ.

## 5. Hồ sơ minh chứng bắt buộc theo rubric

Lập checklist cho đủ 12 nhóm hồ sơ:

1. Phiếu đăng ký đề tài của giảng viên và sinh viên; bảng phân công công việc.
2. Sổ theo dõi tiến độ hằng tuần có xác nhận của giảng viên.
3. Bản cam kết sản phẩm cuối cùng và bộ metric đánh giá có chữ ký, chốt trước mốc 50%.
4. Link Git repository có lịch sử commit và quyền truy cập cho hội đồng.
5. AI Usage Log hoặc bản cam kết không sử dụng AI.
6. SRS/SDD kèm sơ đồ thiết kế.
7. Báo cáo phân tích tĩnh mã nguồn, quét secret và coding convention.
8. Test plan, test case, mã nguồn test tự động, coverage report, danh sách defect.
9. Tệp pipeline, lịch sử chạy/deploy và link môi trường triển khai.
10. Báo cáo thực nghiệm người dùng: kịch bản, danh sách ẩn danh, dữ liệu, chỉ số, cải tiến.
11. Báo cáo kiểm tra trùng lặp luận văn; danh mục tài liệu tham khảo có đánh dấu tài liệu ngoại ngữ.
12. Minh chứng kết quả nổi bật (nếu có).

Lưu ý: thiếu minh chứng thì tiêu chí tương ứng không được xếp từ Mức 4 trở lên theo rubric.

## 6. Cách phân loại trạng thái

Dùng đúng các trạng thái sau cho từng yêu cầu:

- `ĐẠT`: Có bằng chứng trực tiếp, hiện hành và đủ để xác nhận yêu cầu.
- `ĐẠT MỘT PHẦN`: Đã có triển khai/bằng chứng nhưng còn thiếu phạm vi, độ ổn định, metric hoặc tài liệu.
- `CHƯA ĐẠT`: Đã kiểm tra và xác nhận chưa có hoặc không đáp ứng yêu cầu.
- `CHƯA ĐỦ BẰNG CHỨNG`: Không tìm thấy bằng chứng đủ tin cậy hoặc không thể xác minh.
- `KHÔNG ÁP DỤNG`: Chỉ dùng khi có lý do rõ ràng và giải thích vì sao tiêu chí không áp dụng; không dùng để né yêu cầu rubric.

Không tự quy đổi thành điểm chính thức nếu dữ liệu chưa đủ. Có thể ước lượng mức rubric tham khảo, nhưng phải ghi rõ đây không phải điểm của hội đồng.

## 7. Cấu trúc file đầu ra bắt buộc

Tạo `docs/audit/rubric-compliance-gap-analysis-plan.md` bằng tiếng Việt, ngắn gọn nhưng đủ căn cứ để hành động, theo cấu trúc:

1. **Thông tin audit**
   - Ngày audit, commit/branch được kiểm tra, phạm vi repo, môi trường đã kiểm tra.
   - Những phần không thể truy cập/không thể kiểm chứng.

2. **Tóm tắt điều hành**
   - Các điểm đã làm tốt.
   - Các gap quan trọng nhất.
   - Các rủi ro có thể ảnh hưởng điều kiện bảo vệ.
   - Không đưa ra kết luận “đã hoàn thành đồ án” nếu chưa có bằng chứng.

3. **Bảng tổng hợp rubric**
   - Mã tiêu chí, trọng số, trạng thái, mức rubric tham khảo (nếu đủ dữ liệu), bằng chứng chính, gap lớn nhất.
   - Bao gồm TC1, TC2.1–TC2.7, TC3, TC4, TC5, TC6.

4. **Đánh giá chi tiết theo từng tiêu chí**
   - Yêu cầu rubric.
   - Trạng thái.
   - Bằng chứng cụ thể: đường dẫn file, class/API/test/workflow/log hoặc hồ sơ.
   - Phần còn thiếu.
   - Việc cần làm để đạt mức tiếp theo.
   - Metric hiện tại và metric mục tiêu nếu có thể đo.

5. **Bảng rà soát G1–G10**
   - Trạng thái: Có nguy cơ / Không thấy nguy cơ / Chưa đủ bằng chứng.
   - Minh chứng và hành động xử lý.

6. **Checklist 12 hồ sơ minh chứng**
   - Đã có / Có một phần / Chưa có / Cần xác nhận với giảng viên.
   - Đường dẫn hoặc vị trí lưu đề xuất.

7. **Kế hoạch khắc phục theo ưu tiên**
   - P0: Điều kiện có thể khiến không đủ điều kiện bảo vệ hoặc bị chặn điểm.
   - P1: Các thiếu sót ảnh hưởng lớn đến TC2 và chất lượng sản phẩm.
   - P2: Bổ sung tài liệu, metric, báo cáo và minh chứng.
   - P3: Chuẩn bị demo, luận văn và vấn đáp.
   - Mỗi task phải có: mã task, mô tả, tiêu chí rubric liên quan, đầu ra cần có, cách xác minh hoàn thành, phụ thuộc và mức độ ưu tiên.
   - Sắp xếp theo thứ tự thực hiện hợp lý, không đặt deadline tùy tiện nếu chưa biết lịch bảo vệ.

8. **Danh sách câu hỏi sinh viên cần tự trả lời**
   - Những thông tin chỉ sinh viên/giảng viên mới xác nhận được: khảo sát, phỏng vấn, cam kết Bước 3, báo cáo tiến độ, AI log, người dùng thử nghiệm, quyền repository, lịch bảo vệ, v.v.

9. **Kết luận**
   - Những gì đã hoàn thành có bằng chứng.
   - Những gì chưa hoàn thành.
   - Những gì chưa thể kết luận.
   - 5 việc nên làm đầu tiên.

## 8. Yêu cầu chất lượng báo cáo

- Viết rõ ràng, thực tế, tránh văn phong chung chung.
- Không chỉ liệt kê tên file; phải giải thích file đó chứng minh điều gì.
- Không xem roadmap/task được đánh dấu Done là bằng chứng thay cho kiểm thử hoặc sản phẩm chạy được.
- Không xem unit test pass là bằng chứng cho user acceptance, production deployment hoặc thực nghiệm người dùng.
- Không xem có GitHub Actions config là pipeline hoạt động; phải kiểm tra lịch sử run.
- Không xem có màn hình UI là nghiệp vụ hoàn chỉnh; phải truy vết đến API, backend, database và luồng end-to-end.
- Khi đưa ra nhận định thiếu bằng chứng, ghi rõ cần người dùng cung cấp loại tài liệu nào.
- Không tự sửa các gap trong lần audit này. Đây là báo cáo đánh giá và kế hoạch, không phải yêu cầu triển khai.
- Sau khi tạo file, kiểm tra lại nội dung, link tương đối và bảo đảm file nằm đúng `docs/audit/`.
- Kết thúc bằng báo cáo ngắn trong terminal/chat: file đã tạo, các phát hiện P0 nổi bật, những nội dung cần người dùng xác nhận. Không commit/push.

Bắt đầu bằng việc xác nhận đã tìm thấy và đọc được rubric, sau đó mới audit repository.

---
