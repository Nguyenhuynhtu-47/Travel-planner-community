# 07D — Bình luận và reply

CommentsRepository tải trang root, reply riêng, tạo/sửa/xóa; CommentsNotifier giữ pagination độc lập và gửi parentCommentId khi trả lời. Widget section/thread/composer điều khiển mở/thu gọn, trạng thái đang trả lời và cập nhật UI.

Backend lưu post/itinerary/activity comments trong cùng `comments`; mỗi dòng tham chiếu `content_objects.object_id`. ContentObject có loại POST, ITINERARY hoặc ACTIVITY và được tạo cùng nội dung gốc. API và DTO bình luận post vẫn dùng contract tên PostComment để Flutter tương thích. Reply lưu `parent_comment_id` trực tiếp và `root_comment_id` để gom thread. Service kiểm tra loại/visibility target, parent cùng content object và trạng thái user. Xóa mềm giữ placeholder khi cần để không đứt thread. Không tải cây comment đầy đủ rồi phân trang tại client; phân trang root và replies phải độc lập.

Khi xóa activity/day/itinerary, giữ nguyên comment trên content object gốc, không chuyển sang lịch trình cha. Target bị xóa và mọi target con kế thừa trạng thái ẩn; không đọc/ghi comment qua API trong thời gian đó. Khi đổi cấu trúc phải giữ đúng scope post/activity/itinerary, thứ tự, dedupe khi tải thêm, quyền đọc itinerary và thread còn đọc được khi root bị xóa. Test: comment_thread_widget_test, comments_notifier_test, CommentThreadServiceTest, ActivityCommentPreservationTest.
