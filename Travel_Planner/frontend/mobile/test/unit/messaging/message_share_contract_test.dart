import 'dart:convert';

import 'package:mobile/features/messaging/data/models/messaging_settings.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/features/messaging/data/messaging_repository.dart';
import 'package:mobile/features/messaging/data/models/chat_event.dart';
import 'package:mobile/features/messaging/data/models/chat_message.dart';
import 'package:mobile/features/messaging/data/models/conversation_summary.dart';
import 'package:mobile/features/messaging/data/models/share_batch_models.dart';
import 'package:http/http.dart' as http;

class MockHttpClient extends http.BaseClient {
  final Future<http.Response> Function(http.BaseRequest request) handler;
  MockHttpClient(this.handler);

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) async {
    final response = await handler(request);
    return http.StreamedResponse(
      Stream.value(response.bodyBytes),
      response.statusCode,
      headers: response.headers,
      request: request,
    );
  }
}

void main() {
  group('Messaging repository authenticated API contract', () {
    setUp(() {
      ApiClient.resetThrottle();
      ApiClient.globalOnUnauthorized = null;
    });
    tearDown(() {
      ApiClient.resetThrottle();
      ApiClient.globalOnUnauthorized = null;
    });

    test(
    'TC-FE-UNIT-MSG-01: [checkpoint] Hợp đồng hành động bạn bè và đánh dấu đã đọc - gom 4 ca (01,02,03,04)',
    () async {
    { // TC-FE-UNIT-MSG-01: Hợp đồng hành động bạn bè và đánh dấu đã đọc

        final expectations =
            <String, (String, String, Map<String, dynamic>?)>{
              'sendRequest': ('POST', '/api/users/7/friend-requests', {}),
              'acceptFriend': ('POST', '/api/friend-requests/7/accept', {}),
              'declineFriend': ('POST', '/api/friend-requests/7/decline', {}),
              'cancelFriend': ('DELETE', '/api/friend-requests/7', null),
              'unfriend': ('DELETE', '/api/users/me/friends/7', null),
              'block': ('POST', '/api/users/7/block', {}),
              'unblock': ('DELETE', '/api/users/7/block', null),
              'read': (
                'POST',
                '/api/conversations/7/read',
                {'lastReadSequence': 19},
              ),
            };

        for (final entry in expectations.entries) {
          final expected = entry.value;
          var calls = 0;
          final client = MockHttpClient((request) async {
            calls++;
            expect(request.method, expected.$1);
            expect(request.url.path, expected.$2);
            expect(request.headers['Authorization'], 'Bearer token');
            if (expected.$3 != null) {
              expect(jsonDecode((request as http.Request).body), expected.$3);
            }
            return http.Response(
              '{}',
              200,
              headers: {'content-type': 'application/json'},
            );
          });
          final repository = MessagingRepository(
            apiClient: ApiClient(client: client),
          );

          // Vòng lặp hiện tại kiểm tra một hành động của hợp đồng API.
          switch (entry.key) {
            case 'sendRequest':
              await repository.sendFriendRequest(7, 'token');
            case 'acceptFriend':
              await repository.acceptFriendRequest(7, 'token');
            case 'declineFriend':
              await repository.declineFriendRequest(7, 'token');
            case 'cancelFriend':
              await repository.cancelFriendRequest(7, 'token');
            case 'unfriend':
              await repository.unfriend(7, 'token');
            case 'block':
              await repository.block(7, 'token');
            case 'unblock':
              await repository.unblock(7, 'token');
            case 'read':
              await repository.markRead(7, 19, 'token');
          }
          expect(calls, 1, reason: entry.key);
        }
      
    }
    { // TC-FE-UNIT-MSG-02: Hợp đồng đọc danh sách phân trang

        final paths = <String, String>{
          'conversations': '/api/conversations',
          'messageRequests': '/api/conversations/message-requests',
          'friends': '/api/users/me/friends',
          'requests': '/api/users/me/friend-requests',
          'blocked': '/api/users/me/blocks',
          'suggestions': '/api/users/suggestions',
        };

        for (final action in paths.keys) {
          final repository = MessagingRepository(
            apiClient: ApiClient(
              client: MockHttpClient((request) async {
                expect(request.method, 'GET');
                expect(request.url.path, paths[action]);
                expect(request.headers['Authorization'], 'Bearer token');
                if (action == 'requests') {
                  expect(request.url.queryParameters['direction'], 'incoming');
                }
                expect(
                  request.url.queryParameters['size'],
                  action == 'suggestions' ? '8' : '30',
                );
                if (action != 'suggestions') {
                  expect(request.url.queryParameters['page'], '2');
                }
                return http.Response(
                  jsonEncode({
                    'content': [],
                    'pageNumber': 2,
                    'pageSize': 30,
                    'totalElements': 61,
                    'totalPages': 3,
                    'last': true,
                  }),
                  200,
                  headers: {'content-type': 'application/json'},
                );
              }),
            ),
          );

          // Kết quả của endpoint được map theo pagination server trả về.
          final page = switch (action) {
            'conversations' => await repository.conversations('token', page: 2),
            'messageRequests' => await repository.messageRequests(
              'token',
              page: 2,
            ),
            'friends' => await repository.friends('token', page: 2),
            'requests' => await repository.requests(
              'token',
              'incoming',
              page: 2,
            ),
            'blocked' => await repository.blockedUsers('token', page: 2),
            _ => await repository.suggestedUsers('token', size: 8),
          };
          expect(page.totalElements, 61, reason: action);
          expect(page.hasMore, isFalse, reason: action);
        }
      
    }
    { // TC-FE-UNIT-MSG-03: Hội thoại trực tiếp và badge lời nhắn

        // Bước 1: openDirect, accept, decline đúng thứ tự path và parse permission của server.
        final paths = <String>[];
        final conversationRepository = MessagingRepository(
          apiClient: ApiClient(
            client: MockHttpClient((request) async {
              paths.add(request.url.path);
              expect(request.method, 'POST');
              expect(request.headers['Authorization'], 'Bearer token');
              final body = jsonDecode((request as http.Request).body);
              expect(
                body,
                request.url.path.endsWith('/direct')
                    ? {'recipientUserId': 2}
                    : {},
              );
              return http.Response(
                jsonEncode({
                  'conversationId': 7,
                  'status': 'DECLINED',
                  'canSendMessage': false,
                }),
                200,
                headers: {'content-type': 'application/json'},
              );
            }),
          ),
        );
        final opened = await conversationRepository.openDirect(2, 'token');
        expect(opened.conversationId, 7);
        expect(opened.canSendMessage, isFalse);
        expect(
          (await conversationRepository.acceptMessageRequest(7, 'token')).status,
          'DECLINED',
        );
        expect(
          (await conversationRepository.declineMessageRequest(7, 'token')).status,
          'DECLINED',
        );
        expect(paths, [
          '/api/conversations/direct',
          '/api/conversations/7/accept',
          '/api/conversations/7/decline',
        ]);

        // Bước 2: pending và unread badge được đọc độc lập, count 0 được giữ nguyên.
        final badgeRepository = MessagingRepository(
          apiClient: ApiClient(
            client: MockHttpClient(
              (request) async => http.Response(
                jsonEncode(
                  request.url.path.endsWith('/unread-count')
                      ? {'count': 3}
                      : {},
                ),
                200,
                headers: {'content-type': 'application/json'},
              ),
            ),
          ),
        );
        expect(await badgeRepository.pendingMessageRequestCount('token'), 0);
        expect(await badgeRepository.unreadMessageRequestCount('token'), 3);
      
    }
    { // TC-FE-UNIT-MSG-04: Cài đặt inbox và gửi tin nhắn

        // Bước 1: settings đọc giá trị legacy restriction, PUT chỉ gửi inboundPolicy được chọn.
        final settingsRepository = MessagingRepository(
          apiClient: ApiClient(
            client: MockHttpClient((request) async {
              expect(request.url.path, '/api/users/me/messaging-settings');
              expect(request.headers['Authorization'], 'Bearer token');
              if (request.method == 'PUT') {
                expect(jsonDecode((request as http.Request).body), {
                  'inboundPolicy': 'FRIENDS_ONLY',
                });
              }
              return http.Response(
                '{"inboundPolicy":"NOBODY"}',
                200,
                headers: {'content-type': 'application/json'},
              );
            }),
          ),
        );
        expect(
          (await settingsRepository.settings('token')).inboundPolicy,
          InboundMessagePolicy.friendsOnly,
        );
        expect(
          (await settingsRepository.updateSettings(
            const MessagingSettings(InboundMessagePolicy.friendsOnly),
            'token',
          )).inboundPolicy,
          InboundMessagePolicy.friendsOnly,
        );

        // Bước 2: send giữ clientMessageId, cursor đọc gửi cả beforeSequence lẫn afterSequence.
        final messageRepository = MessagingRepository(
          apiClient: ApiClient(
            client: MockHttpClient((request) async {
              expect(request.url.path, '/api/conversations/7/messages');
              expect(request.headers['Authorization'], 'Bearer token');
              if (request.method == 'POST') {
                expect(jsonDecode((request as http.Request).body), {
                  'clientMessageId': 'once-1',
                  'content': 'hello',
                });
                return http.Response(
                  '{"messageId":4,"clientMessageId":"once-1","sequenceNumber":19,"content":"hello"}',
                  200,
                  headers: {'content-type': 'application/json'},
                );
              }
              expect(request.url.queryParameters, {
                'beforeSequence': '30',
                'afterSequence': '10',
                'size': '5',
              });
              return http.Response(
                '{"content":[],"hasMore":true,"nextBeforeSequence":18,"lastSequence":30,"peerReadSequence":17}',
                200,
                headers: {'content-type': 'application/json'},
              );
            }),
          ),
        );
        expect(
          (await messageRepository.send(
            7,
            'once-1',
            'hello',
            'token',
          )).clientMessageId,
          'once-1',
        );
        final page = await messageRepository.messages(
          7,
          'token',
          beforeSequence: 30,
          afterSequence: 10,
          size: 5,
        );
        expect(page.hasMore, isTrue);
        expect(page.nextBeforeSequence, 18);
        expect(page.lastSequence, 30);
        expect(page.peerReadSequence, 17);
      
    }
    },
  );});

  group('In-App Content Sharing via Messaging Model & Integration Tests', () {
    test(
    'TC-FE-UNIT-MSG-05: [checkpoint] Parse tin nhắn TEXT - gom 6 ca (05,06,07,08,09,10)',
    () async {
    { // TC-FE-UNIT-MSG-05: Parse tin nhắn TEXT

        // Bước 1: Payload legacy không có trường share vẫn parse được thành TEXT.
        final json = {
          'messageId': 100,
          'conversationId': 10,
          'sequenceNumber': 1,
          'senderUserId': 2,
          'senderName': 'Alice',
          'clientMessageId': 'client-1',
          'content': 'Chào bạn!',
          'createdAt': '2026-11-21T10:00:00',
        };

        final message = ChatMessage.fromJson(json);

        expect(message.messageId, 100);
        expect(message.messageType, 'TEXT');
        expect(message.isText, isTrue);
        expect(message.isShare, isFalse);
        expect(message.shareTargetType, isNull);
        expect(message.shareTargetId, isNull);
        expect(message.shareMetadata, isNull);
        expect(message.displayContent, 'Chào bạn!');

        // Bước 2: Message thiếu messageType được mặc định là TEXT.
        final messageWithoutType = ChatMessage.fromJson({
          'messageId': 105,
          'conversationId': 10,
          'sequenceNumber': 6,
          'senderUserId': 1,
          'senderName': 'Bob',
          'clientMessageId': 'client-6',
          'content': 'Default text',
          'createdAt': '2026-11-21T10:25:00',
        });
        expect(messageWithoutType.messageType, 'TEXT');
        expect(messageWithoutType.isText, isTrue);
        expect(messageWithoutType.isShare, isFalse);
      
    }
    { // TC-FE-UNIT-MSG-06: Parse tin nhắn SHARE

        // Bước 1: SHARE lịch trình đọc metadata dưới dạng chuỗi JSON đầy đủ.
        final itineraryMetadataJson = jsonEncode({
          'title': 'Chuyến đi Đà Lạt 3N2Đ',
          'coverImage': 'https://example.com/dalat.jpg',
          'subtitle': 'Đà Lạt - 3 ngày',
          'authorName': 'Bob',
          'authorAvatar': 'https://example.com/bob.jpg',
          'visibility': 'PUBLIC',
          'status': 'ACTIVE',
        });

        final itineraryJson = {
          'messageId': 101,
          'conversationId': 10,
          'sequenceNumber': 2,
          'senderUserId': 1,
          'senderName': 'Bob',
          'clientMessageId': 'client-2',
          'content': 'Gợi ý lịch trình này nhé!',
          'createdAt': '2026-11-21T10:05:00',
          'messageType': 'SHARE',
          'shareTargetType': 'ITINERARY',
          'shareTargetId': 200,
          'shareMetadata': itineraryMetadataJson,
        };

        final itineraryMessage = ChatMessage.fromJson(itineraryJson);

        expect(itineraryMessage.messageId, 101);
        expect(itineraryMessage.messageType, 'SHARE');
        expect(itineraryMessage.isShare, isTrue);
        expect(itineraryMessage.isText, isFalse);
        expect(itineraryMessage.isItineraryShare, isTrue);
        expect(itineraryMessage.isPostShare, isFalse);
        expect(itineraryMessage.shareTargetType, 'ITINERARY');
        expect(itineraryMessage.shareTargetId, 200);
        expect(itineraryMessage.shareMetadata, isNotNull);
        expect(
          itineraryMessage.shareMetadata!.title,
          'Chuyến đi Đà Lạt 3N2Đ',
        );
        expect(
          itineraryMessage.shareMetadata!.coverImage,
          'https://example.com/dalat.jpg',
        );
        expect(itineraryMessage.shareMetadata!.subtitle, 'Đà Lạt - 3 ngày');
        expect(itineraryMessage.shareMetadata!.authorName, 'Bob');
        expect(itineraryMessage.shareMetadata!.visibility, 'PUBLIC');
        expect(itineraryMessage.displayContent, 'Gợi ý lịch trình này nhé!');

        // Bước 2: SHARE bài viết không có note thì displayContent lấy tiêu đề bài viết.
        final postMetadataJson = jsonEncode({
          'title': 'Bài viết của Charlie',
          'coverImage': 'https://example.com/post.jpg',
          'subtitle': 'Hôm nay trời rất đẹp tại Sa Pa...',
          'authorName': 'Charlie',
          'authorAvatar': 'https://example.com/charlie.jpg',
          'visibility': 'PUBLIC',
          'status': 'ACTIVE',
        });

        final postJson = {
          'messageId': 102,
          'conversationId': 10,
          'sequenceNumber': 3,
          'senderUserId': 3,
          'senderName': 'Charlie',
          'clientMessageId': 'client-3',
          'content': '', // No optional note provided
          'createdAt': '2026-11-21T10:10:00',
          'messageType': 'SHARE',
          'shareTargetType': 'POST',
          'shareTargetId': 500,
          'shareMetadata': postMetadataJson,
        };

        final postMessage = ChatMessage.fromJson(postJson);

        expect(postMessage.isShare, isTrue);
        expect(postMessage.isPostShare, isTrue);
        expect(postMessage.isItineraryShare, isFalse);
        expect(postMessage.shareTargetType, 'POST');
        expect(postMessage.shareTargetId, 500);
        expect(postMessage.shareMetadata!.title, 'Bài viết của Charlie');
        expect(postMessage.displayContent, '[Chia sẻ] Bài viết của Charlie');
      
    }
    { // TC-FE-UNIT-MSG-07: Parse metadata lỗi

        // Bước 1: shareMetadata null vẫn là SHARE nhưng không có metadata.
        final jsonNullMeta = {
          'messageId': 103,
          'conversationId': 10,
          'sequenceNumber': 4,
          'senderUserId': 1,
          'senderName': 'Bob',
          'clientMessageId': 'client-4',
          'content': 'Test',
          'createdAt': '2026-11-21T10:15:00',
          'messageType': 'SHARE',
          'shareTargetType': 'ITINERARY',
          'shareTargetId': 300,
          'shareMetadata': null,
        };

        final nullMetadataMessage = ChatMessage.fromJson(jsonNullMeta);
        expect(nullMetadataMessage.isShare, isTrue);
        expect(nullMetadataMessage.shareMetadata, isNull);

        // Bước 2: JSON hỏng và content rỗng thì displayContent rơi về nhãn chia sẻ.
        final jsonMalformedMeta = {
          'messageId': 104,
          'conversationId': 10,
          'sequenceNumber': 5,
          'senderUserId': 1,
          'senderName': 'Bob',
          'clientMessageId': 'client-5',
          'content': '',
          'createdAt': '2026-11-21T10:20:00',
          'messageType': 'SHARE',
          'shareTargetType': 'ITINERARY',
          'shareTargetId': 300,
          'shareMetadata': '{not valid json',
        };

        final malformedMessage = ChatMessage.fromJson(jsonMalformedMeta);
        expect(malformedMessage.isShare, isTrue);
        expect(malformedMessage.shareMetadata, isNull);
        expect(malformedMessage.displayContent, '[Chia sẻ lịch trình]');
      
    }
    { // TC-FE-UNIT-MSG-08: Mô hình chia sẻ hàng loạt

        // Bước 1: Batch thành công hoàn toàn cho nhiều người nhận.
        final responseJson = {
          'targetType': 'ITINERARY',
          'targetId': 100,
          'totalRequested': 2,
          'successCount': 2,
          'failedCount': 0,
          'results': [
            {
              'recipientUserId': 2,
              'recipientUsername': 'user2',
              'recipientFullName': 'User Two',
              'success': true,
              'errorMessage': null,
              'conversationId': 10,
              'messageId': 101,
              'sequenceNumber': 6,
            },
            {
              'recipientUserId': 3,
              'recipientUsername': 'user3',
              'recipientFullName': 'User Three',
              'success': true,
              'errorMessage': null,
              'conversationId': 12,
              'messageId': 102,
              'sequenceNumber': 1,
            },
          ],
        };

        final batch = ShareBatchResponse.fromJson(responseJson);

        expect(batch.targetType, 'ITINERARY');
        expect(batch.targetId, 100);
        expect(batch.totalRequested, 2);
        expect(batch.successCount, 2);
        expect(batch.failedCount, 0);
        expect(batch.isAllSuccess, isTrue);
        expect(batch.isPartialSuccess, isFalse);
        expect(batch.isAllFailed, isFalse);
        expect(batch.results.length, 2);
        expect(batch.results[0].recipientUserId, 2);
        expect(batch.results[0].success, isTrue);
        expect(batch.results[1].recipientUserId, 3);
        expect(batch.results[1].conversationId, 12);

        // Bước 2: Batch một thành công một thất bại giữ errorMessage của người nhận lỗi.
        final partialResponseJson = {
          'targetType': 'POST',
          'targetId': 400,
          'totalRequested': 2,
          'successCount': 1,
          'failedCount': 1,
          'results': [
            {
              'recipientUserId': 2,
              'recipientUsername': 'user2',
              'recipientFullName': 'User Two',
              'success': true,
              'errorMessage': null,
              'conversationId': 10,
              'messageId': 103,
              'sequenceNumber': 7,
            },
            {
              'recipientUserId': 4,
              'recipientUsername': 'user4',
              'recipientFullName': 'User Four',
              'success': false,
              'errorMessage': 'Không thể gửi tin nhắn cho người dùng này',
              'conversationId': null,
              'messageId': null,
              'sequenceNumber': null,
            },
          ],
        };

        final partialBatch = ShareBatchResponse.fromJson(partialResponseJson);

        expect(partialBatch.isAllSuccess, isFalse);
        expect(partialBatch.isPartialSuccess, isTrue);
        expect(partialBatch.isAllFailed, isFalse);
        expect(partialBatch.successCount, 1);
        expect(partialBatch.failedCount, 1);
        expect(partialBatch.results[1].success, isFalse);
        expect(
          partialBatch.results[1].errorMessage,
          'Không thể gửi tin nhắn cho người dùng này',
        );
        expect(partialBatch.results[1].messageId, isNull);

        // Bước 3: Request hoa đơn targetType và chỉ ghi note khi người dùng nhập.
        final requestWithNote = ShareBatchRequest(
          targetType: 'itinerary',
          targetId: 100,
          recipientUserIds: [2, 3],
          note: 'Hãy xem lịch trình này!',
        );

        final json1 = requestWithNote.toJson();
        expect(json1['targetType'], 'ITINERARY');
        expect(json1['targetId'], 100);
        expect(json1['recipientUserIds'], [2, 3]);
        expect(json1['note'], 'Hãy xem lịch trình này!');

        final requestWithoutNote = ShareBatchRequest(
          targetType: 'POST',
          targetId: 50,
          recipientUserIds: [5],
        );

        final json2 = requestWithoutNote.toJson();
        expect(json2['targetType'], 'POST');
        expect(json2['targetId'], 50);
        expect(json2['recipientUserIds'], [5]);
        expect(json2.containsKey('note'), isFalse);
      
    }
    { // TC-FE-UNIT-MSG-09: Đọc lịch sử qua REST

        // Bước 1: REST messages trả về hỗn hợp TEXT và SHARE đều được parse.
        final mockClient = MockHttpClient((request) async {
          if (request.url.path.contains('/api/conversations/10/messages')) {
            return http.Response(
              jsonEncode({
                'content': [
                  {
                    'messageId': 1,
                    'conversationId': 10,
                    'sequenceNumber': 1,
                    'senderUserId': 1,
                    'senderName': 'Bob',
                    'clientMessageId': 'c1',
                    'content': 'Xin chào',
                    'createdAt': '2026-11-21T10:00:00',
                    'messageType': 'TEXT',
                  },
                  {
                    'messageId': 2,
                    'conversationId': 10,
                    'sequenceNumber': 2,
                    'senderUserId': 2,
                    'senderName': 'Alice',
                    'clientMessageId': 'c2',
                    'content': 'Xem nè',
                    'createdAt': '2026-11-21T10:01:00',
                    'messageType': 'SHARE',
                    'shareTargetType': 'ITINERARY',
                    'shareTargetId': 99,
                    'shareMetadata': jsonEncode({'title': 'Tour Huế'}),
                  },
                ],
                'hasMore': false,
                'nextBeforeSequence': null,
                'lastSequence': 2,
                'peerReadSequence': 2,
              }),
              200,
              headers: {'content-type': 'application/json'},
            );
          }
          return http.Response('Not Found', 404);
        });

        final repo = MessagingRepository(apiClient: ApiClient(client: mockClient));
        final page = await repo.messages(10, 'mock-token');

        expect(page.content.length, 2);
        expect(page.content[0].isText, isTrue);
        expect(page.content[1].isShare, isTrue);
        expect(page.content[1].shareTargetId, 99);
        expect(page.content[1].shareMetadata!.title, 'Tour Huế');

        // Bước 2: shareContent vượt giới hạn người nhận → ApiException mang message của server.
        final errorClient = MockHttpClient((request) async {
          if (request.url.path == '/api/conversations/shares') {
            return http.Response(
              jsonEncode({
                'status': 400,
                'message': 'Chỉ được chia sẻ tối đa 10 người nhận mỗi lần',
              }),
              400,
              headers: {'content-type': 'application/json'},
            );
          }
          return http.Response('Not Found', 404);
        });
        final errorRepository = MessagingRepository(
          apiClient: ApiClient(client: errorClient),
        );
        final req = ShareBatchRequest(
          targetType: 'ITINERARY',
          targetId: 1,
          recipientUserIds: List.generate(11, (i) => i + 1),
        );

        expect(
          () async => await errorRepository.shareContent(req, 'mock-token'),
          throwsA(
            isA<ApiException>().having(
              (e) => e.message,
              'message',
              'Chỉ được chia sẻ tối đa 10 người nhận mỗi lần',
            ),
          ),
        );
      
    }
    { // TC-FE-UNIT-MSG-10: Sự kiện realtime và tóm tắt hội thoại

        // Bước 1: ChatEvent MESSAGE_CREATED chứa SHARE được parse đúng target và metadata.
        final shareEventJson = {
          'eventId': 'event-uuid-1',
          'type': 'MESSAGE_CREATED',
          'conversationId': 10,
          'sequenceNumber': 8,
          'message': {
            'messageId': 205,
            'conversationId': 10,
            'sequenceNumber': 8,
            'senderUserId': 2,
            'senderName': 'Alice',
            'clientMessageId': 'c-realtime-1',
            'content': 'Lịch trình hay lắm',
            'createdAt': '2026-11-21T10:30:00',
            'messageType': 'SHARE',
            'shareTargetType': 'ITINERARY',
            'shareTargetId': 77,
            'shareMetadata': jsonEncode({
              'title': 'Khám phá Phú Quốc',
              'subtitle': 'Phú Quốc 4 ngày',
            }),
          },
        };

        final shareEvent = ChatEvent.fromJson(shareEventJson);

        expect(shareEvent.type, 'MESSAGE_CREATED');
        expect(shareEvent.conversationId, 10);
        expect(shareEvent.sequenceNumber, 8);
        expect(shareEvent.message, isNotNull);
        expect(shareEvent.message!.isShare, isTrue);
        expect(shareEvent.message!.shareTargetType, 'ITINERARY');
        expect(shareEvent.message!.shareTargetId, 77);
        expect(shareEvent.message!.shareMetadata!.title, 'Khám phá Phú Quốc');

        // Bước 2: ChatEvent vẫn hoạt động bình thường với tin nhắn TEXT.
        final textEventJson = {
          'eventId': 'event-text-1',
          'type': 'MESSAGE_CREATED',
          'conversationId': 20,
          'sequenceNumber': 3,
          'message': {
            'messageId': 55,
            'conversationId': 20,
            'sequenceNumber': 3,
            'senderUserId': 4,
            'senderName': 'David',
            'clientMessageId': 'c-text-1',
            'content': 'Hello there',
            'createdAt': '2026-11-21T10:40:00',
            'messageType': 'TEXT',
          },
        };

        final textEvent = ChatEvent.fromJson(textEventJson);
        expect(textEvent.message!.isText, isTrue);
        expect(textEvent.message!.isShare, isFalse);
        expect(textEvent.message!.content, 'Hello there');

        // Bước 3: ConversationSummary parse lastMessage SHARE không làm sai trạng thái hội thoại.
        final conversationJson = {
          'conversationId': 88,
          'peer': {
            'userId': 5,
            'handle': 'travel_buddy',
            'fullName': 'Travel Buddy',
          },
          'lastMessage': {
            'messageId': 999,
            'conversationId': 88,
            'sequenceNumber': 15,
            'senderUserId': 5,
            'senderName': 'Travel Buddy',
            'clientMessageId': 'c-last',
            'content': '',
            'createdAt': '2026-11-21T11:00:00',
            'messageType': 'SHARE',
            'shareTargetType': 'ITINERARY',
            'shareTargetId': 42,
            'shareMetadata': jsonEncode({'title': 'Du lịch Nha Trang'}),
          },
          'lastMessageSequence': 15,
          'unreadCount': 1,
          'canSendMessage': true,
          'status': 'ACCEPTED',
        };

        final summary = ConversationSummary.fromJson(conversationJson);

        expect(summary.conversationId, 88);
        expect(summary.lastMessage, isNotNull);
        expect(summary.lastMessage!.isShare, isTrue);
        expect(
          summary.lastMessage!.displayContent,
          '[Chia sẻ] Du lịch Nha Trang',
        );
        expect(summary.unreadCount, 1);
      
    }
    },
  );});
}
