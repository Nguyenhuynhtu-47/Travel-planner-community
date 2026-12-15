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
    'list encodes Vietnamese search, pagination, filters and authorization',
    () async {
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
    },
  );

  test(
    'empty optional filters are omitted and default page size is preserved',
    () async {
      final repo = repository((request) async {
        expect(request.url.queryParameters, {'page': '0', 'size': '20'});
        return json({'content': []});
      });
      expect(await repo.list('session', status: '', type: '', query: '  '), {
        'content': [],
      });
    },
  );

  test(
    'summary retains count keys and normalizes numeric and null values',
    () async {
      final repo = repository(
        (_) async => json({'total': 4, 'draft': 2.0, 'cancelled': null}),
      );
      expect(await repo.summary('session'), {
        'total': 4,
        'draft': 2,
        'cancelled': 0,
      });
    },
  );

  for (final operation in ['list', 'summary']) {
    test('$operation rejects an invalid list-shaped response', () async {
      final repo = repository((_) async => json([]));
      await expectLater(
        operation == 'list' ? repo.list('session') : repo.summary('session'),
        throwsFormatException,
      );
    });
  }

  test(
    'create update publish and cancel use distinct endpoints and payloads',
    () async {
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
    },
  );

  test(
    'backend authorization failure is propagated without reporting success',
    () async {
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
    },
  );
}
