import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/core/network/api_exception.dart';
import 'package:travel_planner_web/features/notifications/data/announcement_admin_repository.dart';

void main() {
  AnnouncementAdminRepository repository(
    Future<http.Response> Function(http.Request) handler,
  ) => AnnouncementAdminRepository(
    apiClient: ApiClient(client: MockClient(handler)),
  );

  http.Response json(Object body, [int status = 200]) => http.Response(
    jsonEncode(body),
    status,
    headers: {'content-type': 'application/json; charset=utf-8'},
  );

  test(
    'TC-FE-UNIT-NOT-06: [checkpoint] Danh sách thông báo - gom 4 ca (06,07,08,09)',
    () async {
    // TC-FE-UNIT-NOT-06: Danh sách thông báo
    await (() async {
      // bước 1: mã hóa từ khóa, trang, bộ lọc và header ủy quyền
      final repo = repository((request) async {
        expect(request.method, 'GET');
        expect(request.url.path, '/api/admin/announcements');
        expect(request.headers['Authorization'], 'Bearer test-session');
        expect(request.url.queryParameters, {
          'page': '2',
          'size': '5',
          'status': 'DRAFT',
          'type': 'SYSTEM',
          'query': 'Lịch nghỉ & lễ',
        });
        return json({
          'content': [
            {'id': 9},
          ],
          'totalPages': 3,
        });
      });
      final result = await repo.list(
        'test-session',
        page: 2,
        size: 5,
        status: 'DRAFT',
        type: 'SYSTEM',
        query: '  Lịch nghỉ & lễ  ',
      );
      expect(result['content'], [
        {'id': 9},
      ]);
      expect(result['totalPages'], 3);

      // bước 2: bộ lọc rỗng bị loại, giữ phân trang mặc định
      final defaultRepo = repository((request) async {
        expect(request.url.queryParameters, {'page': '0', 'size': '20'});
        return json({'content': []});
      });
      expect(await defaultRepo.list('session', status: '', type: '', query: '  '), {
        'content': [],
      });

      // bước 3: đáp ứng không phải dạng danh sách bị từ chối
      final malformedRepo = repository((_) async => json([]));
      await expectLater(malformedRepo.list('session'), throwsFormatException);
    })();
    // TC-FE-UNIT-NOT-07: Tóm tắt thông báo
    await (() async {
      // bước 1: giữ khóa đếm, chuẩn hóa 2.0 -> 2 và null -> 0
      final repo = repository(
        (_) async => json({'total': 4, 'draft': 2.0, 'cancelled': null}),
      );
      expect(await repo.summary('session'), {
        'total': 4,
        'draft': 2,
        'cancelled': 0,
      });

      // bước 2: đáp ứng không phải dạng danh sách bị từ chối
      final malformedRepo = repository((_) async => json([]));
      await expectLater(malformedRepo.summary('session'), throwsFormatException);
    })();
    // TC-FE-UNIT-NOT-08: Vòng đời thông báo
    await (() async {
      final requests = <http.Request>[];
      final repo = repository((request) async {
        requests.add(request);
        return json({});
      });
      final payload = {
        'title': 'Bảo trì',
        'body': 'Nội dung',
        'publishedAt': null,
        'expiresAt': null,
      };
      await repo.create('session', payload);
      await repo.update('session', 9, payload);
      await repo.publish('session', 9);
      await repo.cancel('session', 9);
      expect(requests.map((r) => '${r.method} ${r.url.path}'), [
        'POST /api/admin/announcements',
        'PUT /api/admin/announcements/9',
        'POST /api/admin/announcements/9/publish',
        'POST /api/admin/announcements/9/cancel',
      ]);
      expect(requests.map((r) => jsonDecode(r.body)), [
        payload,
        payload,
        {},
        {},
      ]);
      expect(
        requests.every((r) => r.headers['Authorization'] == 'Bearer session'),
        isTrue,
      );
    })();
    // TC-FE-UNIT-NOT-09: Công khai khi backend từ chối quyền
    await (() async {
      final repo = repository(
        (_) async => json({'message': 'Không có quyền'}, 403),
      );
      await expectLater(
        repo.publish('session', 9),
        throwsA(
          isA<ApiException>()
              .having((e) => e.statusCode, 'status', 403)
              .having((e) => e.message, 'message', 'Không có quyền'),
        ),
      );
    })();
    },
  );}
