import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:mobile/features/notifications/data/models/notification_item.dart';
import 'package:mobile/features/notifications/data/notification_repository.dart';
import 'package:mobile/core/network/api_client.dart';

void main() {
  group('NotificationItem', () {
    test(
      'TC-FE-UNIT-NOT-01: Mô hình notification — Parse đủ trường lõi, giữ type lạ, phân biệt announcement và từ chối item thiếu id/timestamp',
      () {
        // Bước 1: Payload đầy đủ giữ id, type, actionType, actor và trạng thái chưa đọc.
        final item = NotificationItem.fromJson({
          'id': 42,
          'type': 'SYSTEM',
          'actionType': 'POST_HIDDEN',
          'title': 'Có bình luận mới',
          'body': 'Lan đã bình luận bài viết của bạn',
          'targetType': 'POST',
          'targetId': '9',
          'actor': {
            'userId': 7,
            'displayName': 'Lan',
            'handle': '@lan',
            'avatar': 'https://example.test/avatar.png',
          },
          'createdAt': '2026-11-26T10:30:00',
          'readAt': null,
        });

        expect(item.id, 42);
        expect(item.type, 'SYSTEM');
        expect(item.actionType, 'POST_HIDDEN');
        expect(item.actor.userId, 7);
        expect(item.actor.displayName, 'Lan');
        expect(item.isRead, isFalse);

        // Bước 2: Type tương lai không khiến item vô hiệu hóa; title/actor ở trạng thái an toàn.
        final unknownType = NotificationItem.fromJson({
          'id': 1,
          'type': 'FUTURE_TYPE',
          'createdAt': '2026-11-26T10:30:00',
        });

        expect(unknownType.type, 'FUTURE_TYPE');
        expect(unknownType.title, isEmpty);
        expect(unknownType.actor.userId, isNull);

        // Bước 3: Announcement được nhận diện độc lập với id và có stableKey riêng.
        final announcement = NotificationItem.fromJson({
          'id': 1,
          'type': 'SYSTEM',
          'targetType': 'ANNOUNCEMENT',
          'targetId': '1',
          'announcement': true,
          'createdAt': '2026-11-26T10:30:00',
        });
        expect(announcement.isAnnouncement, isTrue);
        expect(announcement.stableKey, 'announcement:1');
        expect(announcement.isRead, isFalse);

        // Bước 4: Item thiếu id hoặc timestamp bị từ chối ngay khi parse.
        expect(
          () => NotificationItem.fromJson({'type': 'POST_LIKE'}),
          throwsFormatException,
        );
      },
    );
  });

  group('NotificationRepository', () {
    test(
    'TC-FE-UNIT-NOT-02: [checkpoint] Hợp đồng đọc feed - gom 2 ca (02,03)',
    () async {
    // TC-FE-UNIT-NOT-02: Hợp đồng đọc feed
    await (() async {
        // Bước 1: Cursor và size được gửi đầy đủ, kết quả map đúng item và nextCursor.
        late http.Request request;
        final client = MockClient((incoming) async {
          request = incoming;
          return http.Response(
            jsonEncode({
              'content': [
                {
                  'id': 5,
                  'type': 'NEW_FOLLOWER',
                  'createdAt': '2026-11-26T10:00:00',
                },
              ],
              'nextCursor': 'cursor-1',
              'hasMore': true,
            }),
            200,
          );
        });
        final repository = NotificationRepository(
          apiClient: ApiClient(client: client),
        );

        final page = await repository.getPage(
          'jwt-token',
          cursor: 'cursor-0',
          size: 25,
        );

        expect(request.method, 'GET');
        expect(request.url.path, '/api/notifications');
        expect(request.url.queryParameters['cursor'], 'cursor-0');
        expect(request.url.queryParameters['size'], '25');
        expect(request.headers['authorization'], 'Bearer jwt-token');
        expect(page.items.single.id, 5);
        expect(page.nextCursor, 'cursor-1');
        expect(page.hasMore, isTrue);

        // Bước 2: Không chỉ định size thì repository yêu cầu 15 bản ghi.
        late http.Request defaultRequest;
        final defaultClient = MockClient((incoming) async {
          defaultRequest = incoming;
          return http.Response(
            '{"content":[],"nextCursor":null,"hasMore":false}',
            200,
          );
        });
        final defaultRepository = NotificationRepository(
          apiClient: ApiClient(client: defaultClient),
        );

        await defaultRepository.getPage('jwt-token');

        expect(defaultRequest.url.queryParameters['size'], '15');
      })();
    // TC-FE-UNIT-NOT-03: Đếm chưa đọc và tác vụ đánh dấu đã đọc
    await (() async {
        final requests = <http.Request>[];
        final client = MockClient((request) async {
          requests.add(request);
          if (request.url.path.endsWith('/unread-count')) {
            return http.Response('{"count":3}', 200);
          }
          return http.Response('', 204);
        });
        final repository = NotificationRepository(
          apiClient: ApiClient(client: client),
        );

        // Bước 1: Unread count được đọc trực tiếp từ server.
        expect(await repository.getUnreadCount('jwt-token'), 3);

        // Bước 2: Mark read cho notification, cho announcement và mark all chạy đúng hợp đồng.
        await repository.markRead(12, 'jwt-token');
        await repository.markAnnouncementRead(12, 'jwt-token');
        await repository.markAllRead('jwt-token');

        expect(requests.map((request) => request.url.path), [
          '/api/notifications/unread-count',
          '/api/notifications/12/read',
          '/api/announcements/12/read',
          '/api/notifications/read-all',
        ]);
        expect(requests.last.method, 'POST');
        expect(requests.last.headers['authorization'], 'Bearer jwt-token');
      })();
    },
  );});
}
