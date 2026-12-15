# Nhật ký sử dụng AI — Travel Planner

> **Trạng thái:** Bản tổng hợp có đối chiếu repository/Git và thông tin quá trình do người yêu cầu cung cấp. Chưa phải bản khai đã được từng sinh viên xác nhận. Thông tin phân công/đóng góp theo người được đánh dấu `Pending member confirmation`; các attribution khác còn thiếu bằng chứng được đánh dấu `Pending verification`. Không dùng commit author để kết luận ai viết code.

## A. Thông tin dự án và phạm vi khai báo

| Trường | Thông tin |
|---|---|
| Dự án | Travel Planner Community Platform |
| Công nghệ | Flutter Mobile, Flutter Web Admin, Spring Boot Backend; MySQL |
| Repository | `Travel-planner-community/Travel_Planner/` |
| Ngày lập/cập nhật | 08/12/2026 (UTC+07) |
| Khoảng phát triển được rà soát | 05/10/2026–08/12/2026 theo Git history. Thời điểm và phạm vi của từng phiên AI lịch sử không được lưu đầy đủ. |
| Căn cứ khai báo mức dùng AI | Người yêu cầu xác nhận AI là công cụ hỗ trợ chính trong phần lớn quá trình phát triển; đồng thời cho biết sinh viên định hướng yêu cầu, ra quyết định, đánh giá, yêu cầu điều chỉnh, kiểm tra và tích hợp kết quả. Đây là xác nhận ở cấp dự án trong phiên hiện tại, chưa được phân bổ/xác nhận theo từng thành viên hoặc từng commit. |
| Quy mô nhóm | 02 thành viên (theo thông tin người yêu cầu); tên và mã số từng thành viên: `Pending member confirmation` |
| Sinh viên/nhóm, vai trò cụ thể | Phần việc cá nhân, phần việc chung và vai trò từng người: `Pending member confirmation`; không chia đều nếu thực tế không đều. |
| Người rà soát / ngày ký | `[SINH VIÊN TỰ ĐIỀN]` / `[NGÀY]` |

**Cách đọc nhật ký:** Các báo cáo, commit và test xác nhận sản phẩm/tài liệu đã thay đổi hoặc một kiểm tra đã được ghi nhận; chúng không tự chứng minh AI đã tạo một đoạn code cụ thể. Tuyên bố AI được dùng làm công cụ chính là thông tin do người yêu cầu cung cấp, còn mapping AI-output → file/dòng/commit và vai trò từng thành viên vẫn cần xác nhận.

## B. Công cụ AI

| Tool / Model | Sử dụng được xác nhận | Mục đích | Bằng chứng và mức chắc chắn |
|---|---|---|---|
| Antigravity Engine / Antigravity Pre-Implementation Architectural Auditor (nền tảng/agent; model nền không rõ) | Hai tài liệu audit ghi rõ công cụ tạo/khởi tạo nội dung. Người yêu cầu cũng xác nhận AI là công cụ hỗ trợ chính trong phần lớn quá trình dự án. | Audit, lập kế hoạch và hỗ trợ phát triển; phạm vi theo từng module chưa được lưu thành log đầy đủ. | [Audit bản đồ](../plans/01-map-integration-audit-and-plan.md#L1701), [audit Phase 6](../verification/phase-6/PHASE-6-PRE-IMPLEMENTATION-AUDIT.md#L551). Cao về attribution của hai tài liệu; project-wide usage dựa trên xác nhận người yêu cầu. |
| Antigravity (agent platform) | Được dùng trong phiên lập/cập nhật nhật ký hiện tại. | Đối chiếu tài liệu/Git và soạn nội dung. | Phiên hiện tại; thay đổi đang ở working tree. |
| GPT-6-Luna | Model được chọn trong phiên hiện tại; không có căn cứ cho rằng đây là model của các phiên cũ. | Hỗ trợ audit và soạn tài liệu hiện tại. | Cấu hình phiên hiện tại; model lịch sử: **Pending verification**. |
| Công cụ/model lịch sử khác | Chưa xác định. Không suy ra từ IDE, cấu hình môi trường hoặc tài liệu hướng dẫn. | Chưa xác định. | Cần sinh viên/nhóm đối chiếu lịch sử chat/agent của mình. |

## C. Hồ sơ sử dụng theo nhóm công việc

### C-01 — Audit và kế hoạch tích hợp bản đồ

- **Giai đoạn:** Báo cáo ghi ngày hoàn tất 05/11/2026; dòng attribution được thêm trong commit `1808c14` ngày 06/11/2026.
- **Công cụ:** Antigravity Engine; model không ghi nhận.
- **AI hỗ trợ:** Tạo báo cáo audit hiện trạng map/location, rủi ro và phương án/lộ trình kỹ thuật.
- **Sinh viên:** Người ra yêu cầu, review, lựa chọn hay triển khai từng khuyến nghị chưa xác định từ báo cáo; `Pending verification`.
- **Kiểm tra:** Báo cáo có nội dung phân tích/đề xuất nhưng không thay thế kiểm tra code, quyết định phê duyệt hay kiểm thử tính năng.
- **Bằng chứng:** [Báo cáo](../plans/01-map-integration-audit-and-plan.md#L1701); `1808c14` xác nhận dấu attribution tài liệu, không phải code do AI tạo.
- **Trạng thái:** AI hỗ trợ tài liệu được ghi rõ; mapping tới các thay đổi implementation chưa xác minh.

### C-02 — Audit sẵn sàng và kiến trúc Phase 6

- **Giai đoạn:** Ngày tạo không ghi; tài liệu và attribution được ghi trong commit `f997f34` (12/11/2026).
- **Công cụ:** Antigravity Pre-Implementation Architectural Auditor; model không ghi nhận.
- **AI hỗ trợ:** Khởi tạo báo cáo hiện trạng, rủi ro, đề xuất API/kiểm thử và roadmap cho Explore-to-Itinerary/Community Feed.
- **Sinh viên:** Yêu cầu cụ thể, quyết định chấp nhận/bác bỏ và xác minh các đề xuất chưa có record cá nhân; `Pending verification`.
- **Kiểm tra:** Dùng như audit/đề xuất; không coi roadmap là bằng chứng đã triển khai hoặc kiểm thử.
- **Bằng chứng:** [Báo cáo Phase 6](../verification/phase-6/PHASE-6-PRE-IMPLEMENTATION-AUDIT.md#L551); `f997f34` thêm báo cáo/attribution, không chứng minh code/tests cùng commit do AI tạo.
- **Trạng thái:** AI hỗ trợ tài liệu được ghi rõ; review của sinh viên chưa truy nguyên được.

### C-03 — Hỗ trợ AI trong quá trình phát triển sản phẩm

**Tuyên bố ở cấp dự án:** Theo xác nhận của người yêu cầu, AI là công cụ hỗ trợ chính trong phần lớn quá trình phát triển. Vai trò AI bao gồm hỗ trợ phân tích/đề xuất, code, debug/refactor, test và tài liệu; vai trò sinh viên là định hướng mục tiêu/phạm vi, quyết định phương án, đánh giá đầu ra, yêu cầu điều chỉnh và chịu trách nhiệm tích hợp/chất lượng sản phẩm. Đây là tổng kết quá trình do người yêu cầu xác nhận, không phải kết quả suy ra từ commit. Chưa có đủ lịch sử prompt/output để quy chính xác từng tác vụ, file hoặc dòng code cho AI hay một cá nhân.

| Nhóm công việc | Bằng chứng thực hiện trong repository | Cách ghi nhận đóng góp AI / sinh viên | Trạng thái |
|---|---|---|---|
| Backend: authentication, JWT, Google Sign-In, API và security | [Development log](09-development-log.md#L128), commits tiêu biểu `d91daba`, `b8508ab`; log ghi các thay đổi bảo mật và test authentication. | Nằm trong phạm vi xác nhận project-wide về hỗ trợ AI. Không có prompt/output lưu để gắn từng endpoint, lớp security hay test với AI. Sinh viên được xác nhận ở cấp dự án là người định hướng/quyết định/đánh giá; phân bổ theo thành viên và hạng mục: `Pending verification`. | AI hỗ trợ ở cấp dự án: xác nhận người yêu cầu; attribution code-level: `Pending verification`. |
| Mobile: UI, state management và tích hợp API | Git history và [báo cáo sửa lỗi Mobile](../audit/mobile-test-failure-resolution.md) ghi các thay đổi source/test; commit tiêu biểu `0435c6a`, `19c4ac3`. | Thuộc quá trình phát triển có AI hỗ trợ theo xác nhận project-wide. Báo cáo chứng minh file/test thay đổi, không chứng minh AI viết từng widget/state/repository. Vai trò cá nhân trong từng thay đổi: `Pending verification`. | Project-level confirmed; file-level `Pending verification`. |
| Admin Web: dashboard, quản lý và moderation | [Development log](09-development-log.md), [weekly report](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md), commits tiêu biểu `691e2b2`, `13d72cc`, `bfe5be5`, `19c4ac3`. | AI hỗ trợ trong phần lớn phát triển theo xác nhận project-wide; không quy toàn bộ UI hay module admin cho AI. Sinh viên được xác nhận là người định hướng/đánh giá ở cấp dự án; quyết định cụ thể theo feature: `Pending verification`. | Project-level confirmed; chi tiết theo feature `Pending verification`. |
| Places: địa điểm, bản đồ, tìm kiếm và chuẩn hóa dữ liệu | C-01 có AI audit ghi rõ; [weekly report](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md); commits tiêu biểu `e5e402d`, `dc0b76e`, `18aa2cb`. | AI hỗ trợ audit bản đồ được chứng minh. AI hỗ trợ code/location feature phù hợp với xác nhận project-wide nhưng không có mapping prompt-output/commit. Quyết định và review riêng của sinh viên: `Pending verification`. | AI-audit tài liệu verified; code-level `Pending verification`. |
| Database: JPA-only, entity mapping và Hibernate lifecycle | [Schema ownership audit](../audit/backend-schema-ownership-audit.md), [implementation report](../audit/backend-schema-migration-implementation-report.md), [weekly report](../reports/weekly/weekly-report-2026-12-01-to-2026-12-06.md); commit `a03052a`. | Được tính trong phạm vi hỗ trợ AI project-wide theo xác nhận người yêu cầu, nhưng chưa có bằng chứng gắn đề xuất AI cụ thể với mapping, lifecycle hoặc code của commit. Kết quả/giới hạn được ghi trong audit và report; người đưa ra từng quyết định: `Pending verification`. | Project-level confirmed; code-level `Pending verification`. |
| Testing, debugging, refactoring và tái tổ chức tài liệu | [Flutter failure analysis](../audit/flutter-test-failure-analysis.md), [quality resolution](../audit/flutter-quality-resolution-summary.md), [reorganization report](../reports/organization/reorganization-completion-report.md); commits `19c4ac3`, `98f75cf`. | Người yêu cầu xác nhận AI hỗ trợ phần lớn quá trình; report/development log ghi các lệnh và kết quả thực tế. Không quy người chạy từng test hoặc người sửa từng lỗi từ Git nếu report không nêu rõ; không có lỗi nào được xác nhận là hallucination AI. Reorganization commit chỉ là chứng cứ tài liệu đã thay đổi. | Tests/docs verified theo report; AI-to-output và trách nhiệm cá nhân `Pending verification`. |

**Giới hạn của C-03:** Các commit ở bảng trên chứng minh hoạt động phát triển và thay đổi file, không chứng minh tác giả code. “AI là công cụ hỗ trợ chính” phản ánh xác nhận của người yêu cầu về quy trình tổng thể; chưa có cơ sở để nói AI tham gia từng hạng mục hoặc sinh toàn bộ code.

### C-04 — Lập/cập nhật nhật ký hiện tại

- **Giai đoạn/công cụ:** 08/12/2026; Antigravity và GPT-6-Luna của phiên hiện tại.
- **Mục đích/đầu ra:** Tổ chức bằng chứng theo nhóm công việc, phân biệt xác nhận project-wide với attribution cụ thể, cập nhật tài liệu này.
- **Sinh viên:** Người yêu cầu đặt phạm vi, tiêu chí chính xác và giới hạn; việc người học đã review/phê duyệt bản cuối vẫn cần xác nhận.
- **Kiểm tra:** Xác minh một số path/commit, Markdown và trạng thái Git; không chạy test ứng dụng vì không sửa ứng dụng.
- **Trạng thái:** Bản working-tree; chưa commit.

## D. Phân biệt code AI, code chỉnh sửa và tài liệu

1. **AI-generated code / code proposal:** Theo xác nhận project-wide, AI hỗ trợ code trong phần lớn quá trình; tuy nhiên chưa có prompt/output lịch sử để xác định chính xác đoạn code đã sinh. Không khẳng định toàn bộ repository do AI tạo. Code proposal trong C-01/C-02 là đề xuất, không chứng minh đã được triển khai.
2. **AI-assisted code được sinh viên sửa:** Chưa xác định file/function cụ thể. Cần sinh viên đối chiếu chat/agent history, diff và ghi rõ phần AI đề xuất, phần chỉnh sửa và người review — `Pending verification`.
3. **Code sinh viên viết, AI chỉ giải thích/review:** Chưa đủ căn cứ để phân loại đoạn code nào theo nhóm này.
4. **AI hỗ trợ tài liệu/audit:** C-01 và C-02 có attribution trực tiếp; C-04 là nhật ký do AI hỗ trợ trong phiên hiện tại.

Development log có mô tả một giao diện từng mang “AI-generated/template aesthetic”; cụm này nói về phong cách, không xác định công cụ, tác giả hay commit sinh code, nên không dùng làm bằng chứng attribution.

## E. Lỗi AI hoặc hallucination

**Số lỗi AI được xác minh là phát hiện và sửa: 0.** Hồ sơ lỗi/test failure và remediation có thật, nhưng không tìm thấy bằng chứng vừa truy nguyên lỗi đến đầu ra AI vừa xác nhận sinh viên phát hiện/sửa lỗi đó. Không tự biến lỗi kỹ thuật thông thường thành lỗi AI.

| ID | AI error | Lý do sai / cách phát hiện / sửa / xác minh | Commit |
|---|---|---|---|
| Chưa có case đủ bằng chứng | Không xác định | Cần lưu prompt/output, biểu hiện sai, cách phát hiện, sửa đổi và kết quả kiểm tra sau sửa. | Không áp dụng |

## F. Kiểm soát và xác minh đầu ra AI

### Thực hành được ghi nhận

- [Quy trình agent](08-agent-workflow.md) yêu cầu đọc kiến trúc/đặc tả, lập kế hoạch, thực hiện, chạy kiểm tra phù hợp, review diff và ghi giới hạn. Đây là quy định workflow, không chứng minh mọi bước đã áp dụng trong mọi phiên AI.
- Development log và các báo cáo ghi thay đổi cùng kết quả test/analyzer. Kết quả chỉ có phạm vi như report nêu; không suy rộng thành bảo đảm đúng toàn hệ thống. Người thực hiện từng hoạt động chỉ được nêu khi tài liệu xác định.
- Người yêu cầu xác nhận sinh viên tham gia định hướng, ra quyết định, đánh giá và yêu cầu chỉnh sửa; từng người/từng feature chưa được xác nhận.

### Kiểm soát cần duy trì hoặc bổ sung

- Đối chiếu đề xuất với kiến trúc, yêu cầu nghiệp vụ và code hiện tại; review code thay đổi từng phần.
- Xác minh API/dependency bằng tài liệu chính thức khi phù hợp; kiểm tra bảo mật, authorization, validation, privacy và license.
- Chạy test/analyzer/formatter liên quan, lưu command/result và kiểm tra Git diff.
- Không cung cấp `.env`, credentials, tokens, private keys hoặc dữ liệu nhạy cảm vào prompt.
- Không để AI tự ý thực hiện thay đổi database quan trọng, deployment, commit/push hoặc thao tác phá hủy khi chưa có phê duyệt.
- Lưu prompt/output có ý nghĩa; nếu chỉ nhớ nội dung, ghi **Prompt summary**, không dựng lời nhắc nguyên văn.

Các mục ở phần này là kiểm soát đã ghi nhận trong tài liệu quy trình hoặc biện pháp cần tiếp tục duy trì; không mặc định rằng mọi yêu cầu trên đã được tuân thủ lịch sử cho tất cả thành viên.

## G. Truy vết Git và kiểm kê identity

### G.1 Phạm vi và giới hạn truy vấn

- Đã kiểm tra **254 commit duy nhất** reachable từ các ref local và remote-tracking bằng `git log --all --format=fuller` và phân tích file list. Author date chạy từ 05/10/2026 đến 08/12/2026; trong snapshot này không có commit nào có AuthorDate khác CommitDate.
- Hiện có 13 local branch và 19 `origin/*` remote-tracking refs, cùng symbolic `origin/HEAD`. Đây là refs trong local clone; không có nghĩa commit thuộc riêng một branch gốc. `develop` và `origin/develop` hiện trỏ cùng SHA; `main` và `origin/main` cũng vậy. Không suy diễn branch nguồn chỉ từ `git branch --contains`.
- Trong 254 commit có 23 merge commits; không thấy subject revert hoặc dấu hiệu cherry-pick trong subject. Các merge commit được tách khỏi thống kê thay đổi file để không tính nội dung merge lặp như commit code trực tiếp. Trên diff entries của non-merge commits với rename detection 50%: 1.595 additions, 1.850 modifications, 50 deletions và 151 renames. Đây là số lần file xuất hiện trong diff, không phải số file duy nhất hay khối lượng công việc.
- Remote local ghi nhận repository slug `Nguyenhuynhtu-47/Travel-planner-community`. `gh` CLI không khả dụng, không có plugin account đăng nhập; tìm kiếm công khai không xác nhận được repository. Không truy cập GitHub live, Events/Push Events hay Audit Log. **GitHub pusher, GitHub contributor metadata live và audit actor: Unavailable.** `GitHub <noreply@github.com>` trong committer field của 23 merge commits không xác định tài khoản push.

### G.2 Git identity chính xác theo metadata

**Author identities** — mỗi cặp tên/email giữ riêng, không tự gộp alias:

| Author name | Author email | Số commit Author | Committer count cùng cặp | Thành viên theo xác nhận người yêu cầu | Ghi chú |
|---|---|---:|---:|---|---|
| `minhdanh289` | `minhdanh2824@gmail.com` | 120 | 105 | Chau Võ Minh Danh | 105 non-merge và 15 merge commits. |
| `mzanh289` | `minhdanh2824@gmail.com` | 67 | 67 | Chau Võ Minh Danh | Giữ riêng cặp metadata dù email trùng với `minhdanh289`; không gộp số liệu gốc. |
| `mzanh289` | `174633542+mzanh289@users.noreply.github.com` | 1 | 0 | Chau Võ Minh Danh | Một merge commit; giữ riêng identity/email này. |
| `Nguyen Huynh Tu` | `nguyenhuynhtu292@gmail.com` | 59 | 59 | Nguyễn Huỳnh Tự | Email lấy đúng theo Git. Người yêu cầu ghi `nguyenhuhtu292@gmail.com`, chuỗi này không xuất hiện trong history đã kiểm tra; cần xác nhận đó là lỗi gõ. |
| `REI` | `nguyenhuynhtu292@gmail.com` | 7 | 0 | Nguyễn Huỳnh Tự | Bảy merge commits; mapping tên/alias theo xác nhận người yêu cầu. |

**Committer identities** (tổng 254): `minhdanh289 <minhdanh2824@gmail.com>` — 105 (Chau Võ Minh Danh theo xác nhận); `mzanh289 <minhdanh2824@gmail.com>` — 67 (Chau Võ Minh Danh); `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>` — 59 (Nguyễn Huỳnh Tự); `GitHub <noreply@github.com>` — 23 (không gán cho thành viên; merge metadata). Các số là giá trị Author/Committer, không phải số người hoặc số lần push.

### G.3 File/module footprints theo Author identity

Bảng dưới đây đếm **non-merge commits có ít nhất một đường dẫn khớp nhóm file**. Nhóm có thể chồng lấn (ví dụ backend + database/JPA + testing); đây không phải LOC, effort hay thước đo đóng góp cá nhân.

| Author identity (đúng cặp tên/email) | Non-merge commits | Backend | Mobile | Admin Web | Places/Maps | Database/JPA | Testing | Docs | DevOps/Config |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `minhdanh289 <minhdanh2824@gmail.com>` | 105 | 42 | 57 | 30 | 42 | 48 | 73 | 47 | 10 |
| `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>` | 59 | 29 | 27 | 4 | 21 | 38 | 31 | 18 | 11 |
| `mzanh289 <minhdanh2824@gmail.com>` | 67 | 20 | 38 | 11 | 22 | 25 | 35 | 37 | 9 |
| `REI <nguyenhuynhtu292@gmail.com>` | 0 non-merge | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `mzanh289 <174633542+mzanh289@users.noreply.github.com>` | 0 non-merge | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Ví dụ về file/nhóm chức năng theo Author identity (không phải người đã xác minh):

- `minhdanh289 <minhdanh2824@gmail.com>`: `b8508ab` (Google authentication), `0435c6a` (Mobile itinerary/map), `691e2b2` (Admin dashboard), `13d72cc` (moderation), `18aa2cb` (administrative areas), `a03052a` (JPA-only), `19c4ac3` (Mobile/Web test remediation).
- `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>`: `dc0b76e` (route/location), `65c7a94` (visit/view tracking), `b5f750e` (activity location snapshot).
- `mzanh289 <minhdanh2824@gmail.com>`: `d91daba` (initial authentication), `e5e402d` (location search), `fd26c19` (map route visualization), `45bc3fe` (itinerary location display).
- `REI <nguyenhuynhtu292@gmail.com>`: bảy Author merge commits; không dùng để gán phần code nằm trong nhánh được merge.
- `mzanh289 <174633542+mzanh289@users.noreply.github.com>`: một Author merge commit; không dùng để gán phần code nằm trong nhánh được merge.

Đây chỉ là liên kết giữa **Git metadata và file diff**; không khẳng định người ghi Author tự viết toàn bộ nội dung hoặc thuộc Member 1/2.

### G.4 AI attribution, branch và GitHub pusher

| Evidence | Kết luận được phép |
|---|---|
| `1808c14`, Author/Committer `minhdanh289 <minhdanh2824@gmail.com>`; tài liệu [map audit](../plans/01-map-integration-audit-and-plan.md#L1701) có dòng ghi Antigravity. | Có bằng chứng AI tạo nội dung audit tài liệu. Commit cũng đổi code location, nhưng không có mapping chứng minh code trong cùng commit do AI tạo. |
| `f997f34`, Author/Committer `minhdanh289 <minhdanh2824@gmail.com>`; [Phase 6 audit](../verification/phase-6/PHASE-6-PRE-IMPLEMENTATION-AUDIT.md#L551) ghi auditor khởi tạo báo cáo. | Có bằng chứng AI hỗ trợ tài liệu audit. Không gán code hoặc tests cùng commit cho AI. |
| Các commit code khác và tuyên bố ở C-03 | Người yêu cầu xác nhận AI là công cụ chính trong phần lớn quá trình; chưa có prompt/output để liên kết từng commit. | AI-assisted ở mức từng commit: **Pending member confirmation / Pending verification**. |
| Local merge commit committer `GitHub <noreply@github.com>` (23 trường hợp) | Là metadata committer của merge commit. | Không chứng minh tài khoản push; GitHub pusher: **Unavailable**. |

Các branch được xác định là refs chứa/reachable commit, không chứng minh ai tạo nhánh hay ai push. Không có dữ liệu GitHub live để đối chiếu SHA ngoài snapshot local.

### G.5 Bảng traceability của hồ sơ AI

| Usage Record / nhóm | Tệp hoặc commit liên quan | Ý nghĩa của bằng chứng |
|---|---|---|
| C-01 — audit map | [Báo cáo map](../plans/01-map-integration-audit-and-plan.md); `1808c14` | Attribution Antigravity vào tài liệu; không chứng minh code map do AI sinh. |
| C-02 — audit Phase 6 | [Báo cáo Phase 6](../verification/phase-6/PHASE-6-PRE-IMPLEMENTATION-AUDIT.md); `f997f34` | Attribution auditor vào tài liệu; không chứng minh code/tests cùng commit do AI sinh. |
| C-03 — feature groups | `d91daba`, `b8508ab`, `0435c6a`, `691e2b2`, `13d72cc`, `e5e402d`, `dc0b76e`, `a03052a`, `19c4ac3` | Ví dụ file thay đổi theo feature; không phải AI attribution hoặc thành viên attribution. |
| C-03 — testing/docs | `19c4ac3`, `98f75cf`; các report liên kết trong mục C | Có bằng chứng report/test/documentation; không tự xác định AI, pusher hoặc người chạy từng test. |
| C-04 — nhật ký hiện tại | `docs/ai/ai-usage-log.md` | Working tree, chưa commit; không stage/commit/push. |

## H. Phân công và đóng góp cá nhân trong quá trình sử dụng AI

### H.1 Bằng chứng hiện có

- Người yêu cầu xác nhận nhóm có **02 thành viên**, AI là công cụ hỗ trợ chính trong phần lớn quá trình, và sinh viên định hướng, lựa chọn giải pháp, đánh giá/yêu cầu điều chỉnh, kiểm tra, tích hợp và theo dõi sản phẩm.
- Người yêu cầu trực tiếp xác nhận mapping tên Git: `REI` và `Nguyen Huynh Tu` thuộc Nguyễn Huỳnh Tự; `mzanh289` và `minhdanh289` thuộc Chau Võ Minh Danh. Git history xác nhận các cặp email ở G.2; riêng email được cung cấp cho thành viên Nguyễn (`nguyenhuhtu292@gmail.com`) khác email Git (`nguyenhuynhtu292@gmail.com`) và cần kiểm tra lỗi gõ trước khi ký.
- Git history, weekly report, development log và implementation reports xác nhận module/file có commit liên quan. Mapping identity → thành viên theo lời xác nhận không tự chứng minh ai trực tiếp viết code, ai dùng prompt, ai review hoặc việc nào làm chung.

### H.2 Mapping thành viên ↔ Git identity

| Thành viên | Git Author identities đã map | Committer identities đã map | Phần việc được quy cho người | Trạng thái |
|---|---|---|---|---|
| Nguyễn Huỳnh Tự | `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>`; `REI <nguyenhuynhtu292@gmail.com>` | `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>` | Chưa gán module/commit thành trách nhiệm cá nhân; xem Git footprint tham khảo ở H.3. | Tên identity mapping được người yêu cầu xác nhận; email Git chính xác đã đối chiếu. Email gõ trong yêu cầu (`nguyenhuhtu292@gmail.com`) cần xác nhận là lỗi gõ. |
| Chau Võ Minh Danh | `minhdanh289 <minhdanh2824@gmail.com>`; `mzanh289 <minhdanh2824@gmail.com>`; `mzanh289 <174633542+mzanh289@users.noreply.github.com>` | `minhdanh289 <minhdanh2824@gmail.com>`; `mzanh289 <minhdanh2824@gmail.com>` | Chưa gán module/commit thành trách nhiệm cá nhân; xem Git footprint tham khảo ở H.3. | Tên identity mapping được người yêu cầu xác nhận; giữ riêng từng cặp Author/Committer gốc. |
| GitHub automation metadata | — | `GitHub <noreply@github.com>` (23 merge commits) | Không gán cho thành viên; không phải bằng chứng pusher. | `GitHub pusher: Unavailable`. |

### H.3 Git footprint và phân công thực tế

Các thống kê dưới đây tổng hợp đúng các hàng Author trong G.3 theo mapping thành viên đã được người yêu cầu xác nhận. Đây là **Git footprint**, tức commit có file path thuộc module; không đồng nghĩa phần việc được giao, người trực tiếp viết toàn bộ code, hoặc ai chạy test. Số nhóm file chồng lấn như đã nêu ở G.3.

| Thành viên | Git identity | Git footprint non-merge theo G.3 | Phân công thực tế |
|---|---|---|---|
| Nguyễn Huỳnh Tự | `Nguyen Huynh Tu`; `REI` (email Git chung: `nguyenhuynhtu292@gmail.com`) | 66 Author commits gồm 59 non-merge và 7 merge; footprint non-merge: Backend 29, Mobile 27, Admin Web 4, Places/Maps 21, Database/JPA 38, Testing 31, Docs 18, DevOps/Config 11. | `Pending member confirmation`; module footprint không xác định feature phụ trách hoặc vai trò cá nhân. |
| Chau Võ Minh Danh | `minhdanh289`; `mzanh289` (Gmail và GitHub noreply giữ riêng theo G.2) | 188 Author commits gồm 172 non-merge và 16 merge; footprint non-merge gộp: Backend 62, Mobile 95, Admin Web 41, Places/Maps 64, Database/JPA 73, Testing 108, Docs 84, DevOps/Config 19. | `Pending member confirmation`; module footprint không xác định feature phụ trách hoặc vai trò cá nhân. |
| Hai thành viên cùng làm | Chưa có mapping task cụ thể | Chưa có bằng chứng nào trong Git xác định phần code được cùng làm/review. | Feature chung, định hướng, review, kiểm thử, tích hợp: `Pending member confirmation`. |

Không cân bằng hai footprint để suy ra effort; các commit có thể rất khác nhau về quy mô, nội dung, merge, review và phần công việc ngoài Git. Không dùng bảng này làm phân công chính thức hoặc kết luận quyền tác giả.

### H.4 Công việc chung và vai trò AI

| Hạng mục | Trạng thái hiện tại |
|---|---|
| Dùng AI làm công cụ hỗ trợ chính trong phần lớn quá trình | Được người yêu cầu xác nhận ở cấp dự án; member nào dùng trong từng phiên và từng module: `Pending member confirmation`. |
| AI hỗ trợ phân tích, đề xuất, tạo/chỉnh code, debug/refactor/test/tài liệu | Được khai báo ở cấp quá trình; chỉ các audit tài liệu C-01/C-02 có attribution AI trực tiếp. Mapping phần code/test theo module: `Pending member confirmation`. |
| Sinh viên định hướng mục tiêu, chọn phương án, đánh giá, yêu cầu điều chỉnh, kiểm tra/tích hợp | Được người yêu cầu xác nhận ở cấp dự án; người thực hiện từng quyết định/hành động: `Pending member confirmation`. |
| Hai thành viên cùng thực hiện một feature hoặc cùng review output AI | Chưa có hồ sơ phân công/review để xác nhận; `Pending member confirmation`. |

### H.5 Xác nhận riêng của từng thành viên

Mỗi thành viên tự điền phần của mình. Có thể ghi phạm vi không cân bằng; không cần tạo phân chia 50/50. Nếu không nhớ hoặc không có bằng chứng, giữ `Pending member confirmation` thay vì đoán.

**Thành viên 1 — Nguyễn Huỳnh Tự**
- Họ tên/MSSV chính thức: `[MSSV cần tự điền; xác nhận cách ghi họ tên]`
- Git identity đã map theo xác nhận người yêu cầu: `Nguyen Huynh Tu <nguyenhuynhtu292@gmail.com>`; `REI <nguyenhuynhtu292@gmail.com>`. Email ghi trong yêu cầu (`nguyenhuhtu292@gmail.com`) khác metadata Git và cần thành viên kiểm tra.
- Hạng mục tôi trực tiếp phụ trách/dẫn dắt: `[tự điền; nếu chưa rõ, Pending member confirmation]`
- Hạng mục tôi cùng làm và người cộng tác: `[tự điền; hoặc Pending member confirmation]`
- AI tôi trực tiếp dùng (tool/model, khoảng thời gian, mục đích): `[tự điền; prompt nguyên văn chỉ khi còn bản gốc]`
- Đóng góp của tôi: yêu cầu/định hướng `[ ]`; quyết định phương án `[ ]`; review/yêu cầu sửa `[ ]`; test/đánh giá `[ ]`; tích hợp/theo dõi `[ ]` — dẫn file/report/commit hoặc ghi `Pending member confirmation`.
- Tôi xác nhận phần trên đúng theo hiểu biết cá nhân: `[chữ ký/ngày — tự điền]`

**Thành viên 2 — Chau Võ Minh Danh**
- Họ tên/MSSV chính thức: `[MSSV cần tự điền; xác nhận cách ghi họ tên]`
- Git identity đã map theo xác nhận người yêu cầu: `minhdanh289 <minhdanh2824@gmail.com>`; `mzanh289 <minhdanh2824@gmail.com>`; `mzanh289 <174633542+mzanh289@users.noreply.github.com>`.
- Hạng mục tôi trực tiếp phụ trách/dẫn dắt: `[tự điền; nếu chưa rõ, Pending member confirmation]`
- Hạng mục tôi cùng làm và người cộng tác: `[tự điền; hoặc Pending member confirmation]`
- AI tôi trực tiếp dùng (tool/model, khoảng thời gian, mục đích): `[tự điền; prompt nguyên văn chỉ khi còn bản gốc]`
- Đóng góp của tôi: yêu cầu/định hướng `[ ]`; quyết định phương án `[ ]`; review/yêu cầu sửa `[ ]`; test/đánh giá `[ ]`; tích hợp/theo dõi `[ ]` — dẫn file/report/commit hoặc ghi `Pending member confirmation`.
- Tôi xác nhận phần trên đúng theo hiểu biết cá nhân: `[chữ ký/ngày — tự điền]`

## I. Chuẩn bị bảo vệ

Mỗi thành viên nên chọn các vị trí code mà **chính mình xác nhận** có AI hỗ trợ và chuẩn bị giải thích phần việc của mình. Không yêu cầu hai người có cùng số vị trí. Ghi file/dòng/commit và prompt/output nếu còn; nếu chưa xác định đủ năm vị trí trong toàn nhóm thì ghi đây là khoảng trống evidence. Với từng vị trí, chuẩn bị giải thích mục đích, input/output, phụ thuộc, business/security rules, phương án thay thế, test bao phủ và ảnh hưởng nếu bỏ/sửa.

## J. Tuyên bố cần từng sinh viên tự xác nhận

> Tôi, `[HỌ TÊN]`, MSSV `[MSSV]`, thành viên nhóm hai người thực hiện Travel Planner, đã đối chiếu nội dung cá nhân của mình với phần việc và lịch sử sử dụng AI trong giai đoạn `[TỪ NGÀY — ĐẾN NGÀY]`. Tôi đã phân biệt việc mình phụ trách với việc làm chung, nêu rõ phần AI hỗ trợ và phần tôi định hướng/quyết định/review/kiểm tra/tích hợp. Thông tin chưa thể xác minh được giữ là `Pending member confirmation`; tôi không suy quyền tác giả từ commit author và không nhận thay đóng góp của thành viên khác. Tôi chịu trách nhiệm về phần việc cá nhân đã khai và sẵn sàng giải thích phần đó khi bảo vệ.
>
> - `[ ]` Tôi đã điền và rà soát phần xác nhận cá nhân của mình.
> - `[ ]` Tôi đã đối chiếu AI tool/model và các file/code tôi khai với lịch sử có thể truy cập.
> - `[ ]` Tôi không khai prompt nguyên văn nếu không còn bản gốc.
>
> **Họ tên:** `[sinh viên tự điền]` · **MSSV:** `[tự điền]` · **Chữ ký:** `[sinh viên tự ký]` · **Ngày:** `[tự điền]`

### Kết luận về TC2.3

Nhật ký hiện thể hiện xác nhận AI là công cụ hỗ trợ chính trong phần lớn quá trình phát triển và mô tả vai trò sinh viên ở cấp dự án, đồng thời giữ riêng phần attribution code-level còn thiếu. Đây chưa phải bản xác nhận đầy đủ của nhóm: cần từng sinh viên bổ sung phạm vi/công cụ/model, ví dụ code đã kiểm chứng, trách nhiệm review và chữ ký. Báo cáo [phân tích khoảng cách rubric](../audit/rubric-compliance-gap-analysis-plan.md) trước đó đánh giá TC2.3 chưa đủ bằng chứng; không kết luận tiêu chí đạt mức cao nhất từ việc tạo nhật ký này.
