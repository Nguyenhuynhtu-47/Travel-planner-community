import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/features/moderation/data/models/admin_post_model.dart';
import 'package:travel_planner_web/features/moderation/data/moderation_repository.dart';

void main() {
  test(
    'TC-FE-UNIT-ADM-03: Xử lý báo cáo cộng đồng — gửi lý do kiểm duyệt kèm trạng thái → dựng đúng request PATCH và giữ kết quả báo cáo trả về',
    () async {
      late http.Request sentRequest;
      final repository = ModerationRepository(
        apiClient: ApiClient(
          client: MockClient((request) async {
            sentRequest = request;
            return http.Response(
              jsonEncode({
                'reportId': 44,
                'postId': 91,
                'reason': 'Spam',
                'status': 'RESOLVED',
                'createdAt': '2026-12-11T10:00:00',
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }),
        ),
      );

      final result = await repository.resolveReport(
        44,
        status: 'RESOLVED',
        moderationReason: '  Vi phạm tiêu chuẩn cộng đồng  ',
        token: 'admin-session',
      );

      expect(sentRequest.method, 'PATCH');
      expect(sentRequest.url.path, '/api/admin/community/reports/44/resolve');
      expect(sentRequest.url.queryParameters['resolution'], 'RESOLVED');
      expect(sentRequest.headers['Authorization'], 'Bearer admin-session');
      expect(jsonDecode(sentRequest.body), {
        'status': 'RESOLVED',
        'resolution': 'RESOLVED',
        'moderationReason': 'Vi phạm tiêu chuẩn cộng đồng',
      });
      expect(result.reportId, 44);
      expect(result.postId, 91);
      expect(result.status, 'RESOLVED');
    },
  );

  test(
    'TC-FE-UNIT-ADM-04: Đọc DTO bài viết quản trị — payload có tác giả, media và lịch trình đính kèm → mô hình parse đủ liên kết và không báo lịch trình thiếu',
    () {
      final post = AdminPostModel.fromJson({
        'postId': 91,
        'content': 'Nội dung bài viết',
        'author': {
          'userId': 7,
          'username': 'traveler7',
          'handle': 'travel_7',
          'fullName': 'Người đi du lịch',
          'avatar': '/avatars/7.jpg',
        },
        'mediaUrls': ['https://images.example.com/post.jpg'],
        'itinerary': {
          'itineraryId': 12,
          'title': 'Đà Lạt cuối tuần',
          'coverImage': 'https://images.example.com/trip.jpg',
          'totalDays': 3,
          'budget': 2500000,
          'location': 'Đà Lạt',
        },
        'status': 'ACTIVE',
        'createdAt': '2026-12-11T10:00:00',
      });

      expect(post.author.username, 'traveler7');
      expect(post.mediaUrls, ['https://images.example.com/post.jpg']);
      expect(post.itinerary?.itineraryId, 12);
      expect(post.itinerary?.title, 'Đà Lạt cuối tuần');
      expect(post.itinerary?.totalDays, 3);
      expect(post.itinerary?.budget, 2500000);
      expect(post.itinerary?.location, 'Đà Lạt');
      expect(post.itineraryUnavailable, isFalse);
    },
  );
}
