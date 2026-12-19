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
  late Map<String, dynamic> baseDraft;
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
    baseDraft = Map<String, dynamic>.of(items.first);
  });

  Future<void> open(
    WidgetTester tester, {
    String? token = 'test-session',
    String step = 'main',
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
            key: ValueKey(step),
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

  testWidgets('TC-UI-NOT-04: Tải danh sách thông báo — phiên hết hạn so với phiên hợp lệ → không gọi backend, còn phiên tốt thì dựng summary, draft action và detail read-only mà không mutation', (tester) async {
    // bước 1: không có session thì chặn mọi request và báo hết hạn
    await open(tester, token: null, step: 'expired');
    expect(find.text('Phiên đăng nhập đã hết hạn.'), findsOneWidget);
    expect(requests, isEmpty);

    // bước 2: phiên hợp lệ tải danh sách và mở detail mà không sửa dữ liệu
    requests.clear();
    await open(tester, step: 'load');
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
  });

  testWidgets('TC-UI-NOT-05: Tải danh sách thất bại và tìm kiếm — backend 503 rồi thử lại, gõ từ khóa có khoảng trắng → phục hồi dữ liệu, gửi query đã trim sau debounce và xóa lọc đưa về trang đầu', (tester) async {
    // bước 1: backend lỗi thì hiển thị thông báo và retry thành công
    statusCode = 503;
    await open(tester, step: 'retry');
    expect(find.text('Máy chủ tạm ngừng'), findsOneWidget);
    statusCode = 200;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Lịch bảo trì'), findsOneWidget);
    expect(find.text('Máy chủ tạm ngừng'), findsNothing);

    // bước 2: debounce chỉ gửi truy vấn cuối cùng và đã trim
    requests.clear();
    await open(tester, step: 'search');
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

    // bước 3: xóa bộ lọc trả về phân trang gốc và làm rỗng ô tìm kiếm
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
  });

  testWidgets('TC-UI-NOT-06: Tạo thông báo — biểu mẫu trống, hợp lệ hoặc đóng giữa chừng → chặn lưu kèm lỗi validate, POST payload đã trim rồi reload summary, đóng thì không gửi gì', (tester,
  ) async {
    // bước 1: biểu mẫu trống không được lưu
    await open(tester, step: 'create');
    await tester.tap(find.text('Tạo thông báo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Lưu thông báo'));
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập tiêu đề.'), findsOneWidget);
    expect(find.text('Vui lòng nhập nội dung.'), findsOneWidget);
    expect(mutations(), isEmpty);

    // bước 2: nhập hợp lệ thì POST đúng payload đã trim và làm mới danh sách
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

    // bước 3: đóng form giữa chừng thì vứt bỏ chỉnh sửa, không gọi mutation
    requests.clear();
    await open(tester, step: 'close-create');
    await tester.tap(find.text('Tạo thông báo'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, 'Không lưu');
    await tester.tap(find.byTooltip('Đóng'));
    await tester.pumpAndSettle();
    expect(mutations(), isEmpty);
    expect(find.byType(Dialog), findsNothing);
  });

  testWidgets('TC-UI-NOT-07: Sửa thông báo — bản ghi lưu nháp, hẹn lịch tương lai, lịch sử hoặc hạn trước công khai → giữ nội dung, giữ mốc tương lai hoặc chặn lưu kèm lỗi validate', (tester,
  ) async {
    // bước 1: mở form sửa giữ nguyên nội dung draft và PUT đúng id
    await open(tester, step: 'edit-draft');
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

    // bước 2: draft hẹn lịch tương lai được giữ nguyên mốc khi lưu lại
    requests.clear();
    items = [
      {
        ...baseDraft,
        'publishedAt': '$futureYear-06-20T09:30:00',
        'expiresAt': '$futureYear-06-21T10:45:00',
      },
    ];
    await open(tester, step: 'edit-scheduled');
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

    // bước 3: mốc công khai đã qua bị chặn, xóa mốc thì lưu được draft thủ công
    requests.clear();
    items = [
      {...baseDraft, 'publishedAt': '2020-01-01T09:00:00'},
    ];
    await open(tester, step: 'edit-expired-schedule');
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

    // bước 4: hạn dùng trước thời điểm công khai không được chấp nhận
    requests.clear();
    items = [
      {
        ...baseDraft,
        'publishedAt': '$futureYear-06-21T10:45:00',
        'expiresAt': '$futureYear-06-20T09:30:00',
      },
    ];
    await open(tester, step: 'edit-expiry-order');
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
      'TC-UI-NOT-08: ${publish ? 'Công khai' : 'Hủy'} thông báo — thao tác cần xác nhận rồi reload → chỉ gửi mutation sau khi xác nhận và làm mới summary',
      (tester) async {
        await open(tester, step: publish ? 'publish' : 'cancel');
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

  testWidgets('TC-UI-NOT-09: Kiểm soát trạng thái thông báo — backend từ chối quyền khi công khai và bản ghi đã công khai/hết hạn → hiển thị lỗi server, không báo thành công và ẩn các action bị khóa', (tester,
  ) async {
    // bước 1: publish thất bại thì hiển thị message backend, không reload summary lần hai
    mutationFails = true;
    await open(tester, step: 'publish-fails');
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

    // bước 2: bản ghi PUBLISHED hoặc đã hết hạn không còn nút sửa/công khai
    requests.clear();
    mutationFails = false;
    items = [
      {...items.first, 'status': 'PUBLISHED'},
      {
        ...items.first,
        'id': 10,
        'title': 'Hết hạn',
        'expiresAt': '2020-01-01T00:00:00',
      },
    ];
    await open(tester, step: 'locked-records');
    expect(find.byTooltip('Chỉnh sửa'), findsNothing);
    expect(find.byTooltip('Gửi thông báo ngay'), findsNothing);
    expect(find.byTooltip('Hủy thông báo'), findsOneWidget);
    expect(find.byTooltip('Xem chi tiết'), findsNWidgets(2));
  });
}
