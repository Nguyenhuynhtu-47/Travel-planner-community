import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/features/notifications/data/announcement_admin_repository.dart';
import 'package:travel_planner_web/features/notifications/presentation/screens/admin_announcements_screen.dart';

class _Session extends AuthNotifier {
  _Session(this.session);
  final String? session;
  @override
  String? get token => session;
}

void main() {
  late List<http.Request> requests;
  late List<Map<String, dynamic>> items;
  late int statusCode;
  late bool mutationFails;
  final futureYear = DateTime.now().year + 1;

  setUp(() {
    requests = [];
    statusCode = 200;
    mutationFails = false;
    items = [
      {
        'id': 9,
        'title': 'Lịch bảo trì',
        'body': 'Dịch vụ sẽ tạm ngừng',
        'type': 'SYSTEM',
        'status': 'DRAFT',
        'createdBy': 'admin',
        'createdAt': '2026-12-01T09:00:00',
      },
    ];
  });

  Future<void> open(
    WidgetTester tester, {
    String? token = 'test-session',
  }) async {
    tester.view.physicalSize = const Size(1920, 1080);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final auth = _Session(token);
    addTearDown(auth.dispose);
    final client = MockClient((request) async {
      requests.add(request);
      Object body;
      var code = statusCode;
      if (code != 200) {
        body = {'message': 'Máy chủ tạm ngừng'};
      } else if (request.method != 'GET') {
        code = mutationFails ? 403 : 200;
        body = mutationFails ? {'message': 'Không có quyền sửa'} : {};
      } else if (request.url.path.endsWith('/summary')) {
        body = {'total': 1, 'draft': 1, 'published': 0, 'cancelled': 0};
      } else {
        body = {
          'content': items,
          'totalPages': 1,
          'totalElements': items.length,
        };
      }
      return http.Response(
        jsonEncode(body),
        code,
        headers: {'content-type': 'application/json; charset=utf-8'},
      );
    });
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AdminAnnouncementsScreen(
            authNotifier: auth,
            repository: AnnouncementAdminRepository(
              apiClient: ApiClient(client: client),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  List<http.Request> mutations() =>
      requests.where((r) => r.method != 'GET').toList();

  testWidgets('expired session never fetches announcements', (tester) async {
    await open(tester, token: null);
    expect(find.text('Phiên đăng nhập đã hết hạn.'), findsOneWidget);
    expect(requests, isEmpty);
  });

  testWidgets(
    'loads summary, draft actions and complete detail without mutation',
    (tester) async {
      await open(tester);
      expect(find.text('Lịch bảo trì'), findsOneWidget);
      expect(find.byTooltip('Chỉnh sửa'), findsOneWidget);
      await tester.tap(find.byTooltip('Xem chi tiết'));
      await tester.pumpAndSettle();
      expect(find.byType(SelectableText), findsOneWidget);
      expect(find.text('admin'), findsNWidgets(2));
      expect(find.text('01/12/2026 09:00'), findsNWidgets(2));
      await tester.tap(find.text('Đóng'));
      await tester.pumpAndSettle();
      expect(mutations(), isEmpty);
    },
  );

  testWidgets('backend load error can be retried', (tester) async {
    statusCode = 503;
    await open(tester);
    expect(find.text('Máy chủ tạm ngừng'), findsOneWidget);
    statusCode = 200;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Lịch bảo trì'), findsOneWidget);
    expect(find.text('Máy chủ tạm ngừng'), findsNothing);
  });

  testWidgets(
    'search debounce sends final trimmed query and clear resets filters',
    (tester) async {
      await open(tester);
      final search = find.byType(TextField).first;
      await tester.enterText(search, '  bảo  ');
      await tester.pump(const Duration(milliseconds: 200));
      expect(
        requests.where((r) => r.url.queryParameters.containsKey('query')),
        isEmpty,
      );
      await tester.enterText(search, '  bảo trì  ');
      await tester.pump(const Duration(milliseconds: 401));
      await tester.pumpAndSettle();
      expect(
        requests.where((r) => r.url.queryParameters['query'] == 'bảo trì'),
        hasLength(1),
      );
      await tester.tap(find.text('Xóa bộ lọc'));
      await tester.pumpAndSettle();
      expect(
        requests
            .where((r) => r.url.path == '/api/admin/announcements')
            .last
            .url
            .queryParameters,
        {'page': '0', 'size': '20'},
      );
      expect(tester.widget<TextField>(search).controller!.text, isEmpty);
    },
  );

  testWidgets('blank form cannot save, valid create trims fields and reloads', (
    tester,
  ) async {
    await open(tester);
    await tester.tap(find.text('Tạo thông báo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Lưu thông báo'));
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập tiêu đề.'), findsOneWidget);
    expect(find.text('Vui lòng nhập nội dung.'), findsOneWidget);
    expect(mutations(), isEmpty);
    await tester.enterText(find.byType(TextFormField).at(0), '  Bảo trì mới  ');
    await tester.enterText(
      find.byType(TextFormField).at(1),
      '  Nội dung mới  ',
    );
    await tester.tap(find.text('Lưu thông báo'));
    await tester.pumpAndSettle();
    expect(mutations(), hasLength(1));
    expect(mutations().single.method, 'POST');
    expect(jsonDecode(mutations().single.body), {
      'title': 'Bảo trì mới',
      'body': 'Nội dung mới',
      'publishedAt': null,
      'expiresAt': null,
    });
    expect(find.text('Đã tạo thông báo.'), findsOneWidget);
    expect(find.byType(Dialog), findsNothing);
    expect(
      requests.where((r) => r.url.path.endsWith('/summary')),
      hasLength(2),
    );
  });

  testWidgets(
    'editing preserves draft contents and writes to the selected id',
    (tester) async {
      await open(tester);
      await tester.tap(find.byTooltip('Chỉnh sửa'));
      await tester.pumpAndSettle();
      expect(
        tester
            .widget<TextFormField>(find.byType(TextFormField).first)
            .controller!
            .text,
        'Lịch bảo trì',
      );
      await tester.enterText(find.byType(TextFormField).at(1), 'Thời gian mới');
      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();
      expect(mutations().single.method, 'PUT');
      expect(mutations().single.url.path, '/api/admin/announcements/9');
      expect(jsonDecode(mutations().single.body)['body'], 'Thời gian mới');
      expect(find.text('Đã cập nhật thông báo.'), findsOneWidget);
    },
  );

  testWidgets('closing create discards edits and never sends a request', (
    tester,
  ) async {
    await open(tester);
    await tester.tap(find.text('Tạo thông báo'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, 'Không lưu');
    await tester.tap(find.byTooltip('Đóng'));
    await tester.pumpAndSettle();
    expect(mutations(), isEmpty);
    expect(find.byType(Dialog), findsNothing);
  });

  testWidgets('scheduled draft preserves future timestamps when edited', (
    tester,
  ) async {
    items = [
      {
        ...items.first,
        'publishedAt': '$futureYear-06-20T09:30:00',
        'expiresAt': '$futureYear-06-21T10:45:00',
      },
    ];
    await open(tester);
    await tester.tap(find.byTooltip('Chỉnh sửa'));
    await tester.pumpAndSettle();
    expect(find.text('20/06/$futureYear'), findsOneWidget);
    expect(find.text('09:30'), findsOneWidget);
    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pumpAndSettle();
    expect(
      jsonDecode(mutations().single.body)['publishedAt'],
      '$futureYear-06-20T09:30:00',
    );
    expect(
      jsonDecode(mutations().single.body)['expiresAt'],
      '$futureYear-06-21T10:45:00',
    );
  });

  testWidgets(
    'expired scheduling is rejected and clearing dates permits manual draft',
    (tester) async {
      items = [
        {...items.first, 'publishedAt': '2020-01-01T09:00:00'},
      ];
      await open(tester);
      await tester.tap(find.byTooltip('Chỉnh sửa'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();
      expect(
        find.text('Thời điểm công khai phải ở tương lai.'),
        findsOneWidget,
      );
      expect(mutations(), isEmpty);
      await tester.ensureVisible(find.text('Xóa'));
      await tester.tap(find.text('Xóa'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();
      expect(jsonDecode(mutations().single.body)['publishedAt'], isNull);
    },
  );

  testWidgets('expiry before publication cannot be saved', (tester) async {
    items = [
      {
        ...items.first,
        'publishedAt': '$futureYear-06-21T10:45:00',
        'expiresAt': '$futureYear-06-20T09:30:00',
      },
    ];
    await open(tester);
    await tester.tap(find.byTooltip('Chỉnh sửa'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pumpAndSettle();
    expect(
      find.text('Thời điểm hết hạn phải sau thời điểm công khai dự kiến.'),
      findsOneWidget,
    );
    expect(mutations(), isEmpty);
  });

  for (final publish in [true, false]) {
    testWidgets(
      '${publish ? 'publish' : 'cancel'} requires confirmation and reloads after success',
      (tester) async {
        await open(tester);
        final action = find.byTooltip(
          publish ? 'Gửi thông báo ngay' : 'Hủy thông báo',
        );
        await tester.tap(action);
        await tester.pumpAndSettle();
        await tester.tap(find.text('Quay lại'));
        await tester.pumpAndSettle();
        expect(mutations(), isEmpty);
        await tester.tap(action);
        await tester.pumpAndSettle();
        await tester.tap(find.text(publish ? 'Gửi ngay' : 'Xác nhận hủy'));
        await tester.pumpAndSettle();
        expect(
          mutations().single.url.path,
          '/api/admin/announcements/9/${publish ? 'publish' : 'cancel'}',
        );
        expect(
          find.text(publish ? 'Đã công khai thông báo.' : 'Đã hủy thông báo.'),
          findsOneWidget,
        );
        expect(
          requests.where((r) => r.url.path.endsWith('/summary')),
          hasLength(2),
        );
      },
    );
  }

  testWidgets(
    'failed publish displays backend error and does not report success',
    (tester) async {
      mutationFails = true;
      await open(tester);
      await tester.tap(find.byTooltip('Gửi thông báo ngay'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Gửi ngay'));
      await tester.pumpAndSettle();
      expect(find.text('Không có quyền sửa'), findsOneWidget);
      expect(find.text('Đã công khai thông báo.'), findsNothing);
      expect(
        requests.where((r) => r.url.path.endsWith('/summary')),
        hasLength(1),
      );
    },
  );

  testWidgets('published and expired records cannot be edited or republished', (
    tester,
  ) async {
    items = [
      {...items.first, 'status': 'PUBLISHED'},
      {
        ...items.first,
        'id': 10,
        'title': 'Hết hạn',
        'expiresAt': '2020-01-01T00:00:00',
      },
    ];
    await open(tester);
    expect(find.byTooltip('Chỉnh sửa'), findsNothing);
    expect(find.byTooltip('Gửi thông báo ngay'), findsNothing);
    expect(find.byTooltip('Hủy thông báo'), findsOneWidget);
    expect(find.byTooltip('Xem chi tiết'), findsNWidgets(2));
  });
}
