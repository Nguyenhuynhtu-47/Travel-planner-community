import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/features/auth/data/auth_repository.dart';
import 'package:travel_planner_web/features/auth/data/auth_storage.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/features/auth/presentation/screens/login_screen.dart';
import 'package:travel_planner_web/features/layout/presentation/screens/admin_shell.dart';
import 'package:travel_planner_web/main.dart';

String _createMockJwt({required int expSeconds}) {
  final header = base64Url
      .encode(utf8.encode(jsonEncode({'alg': 'HS256', 'typ': 'JWT'})))
      .replaceAll('=', '');
  final payload = base64Url
      .encode(utf8.encode(jsonEncode({'sub': 'admin', 'exp': expSeconds})))
      .replaceAll('=', '');
  return '$header.$payload.signature';
}

class MockInMemoryStorage extends Fake implements AuthStorage {
  String? _token;
  Map<String, dynamic>? _user;

  @override
  Future<String?> getToken() async => _token;

  @override
  Future<void> saveToken(String token) async {
    _token = token;
  }

  @override
  Future<Map<String, dynamic>?> getUser() async => _user;

  @override
  Future<void> saveUser(Map<String, dynamic> user) async {
    _user = user;
  }

  @override
  Future<void> clear() async {
    _token = null;
    _user = null;
  }
}

http.Client createMockHttpClient(String validAdminJwt) {
  return MockClient((request) async {
    final path = request.url.path;

    if (path.contains('/api/auth/login')) {
      final body = json.decode(request.body) as Map<String, dynamic>;
      final username = body['usernameOrEmail'];
      final password = body['password'];

      if (username == 'admin' && password == '123456') {
        final resBody = json.encode({
          'token': validAdminJwt,
          'tokenType': 'Bearer',
          'user': {
            'userId': 578,
            'username': 'admin',
            'fullName': 'Nguyễn Hoàng Nam (Admin)',
            'role': 'ADMIN',
            'email': 'admin@gmail.com',
            'status': 'ACTIVE',
          },
        });
        return http.Response(
          resBody,
          200,
          headers: {'content-type': 'application/json'},
        );
      } else if (username == 'user' && password == '123456') {
        final resBody = json.encode({
          'token': 'mock-user-jwt-token',
          'tokenType': 'Bearer',
          'user': {
            'userId': 577,
            'username': 'user',
            'fullName': 'Normal User',
            'role': 'USER',
            'email': 'user@gmail.com',
            'status': 'ACTIVE',
          },
        });
        return http.Response(
          resBody,
          200,
          headers: {'content-type': 'application/json'},
        );
      } else {
        final resBody = json.encode({
          'status': 401,
          'message': 'Tên đăng nhập hoặc mật khẩu không chính xác',
        });
        return http.Response(
          resBody,
          401,
          headers: {'content-type': 'application/json'},
        );
      }
    }

    if (path.contains('/api/auth/me') || path.contains('/api/users/me')) {
      final token = request.headers['authorization'];
      if (token == 'Bearer $validAdminJwt') {
        final resBody = json.encode({
          'userId': 578,
          'username': 'admin',
          'fullName': 'Nguyễn Hoàng Nam (Admin)',
          'role': 'ADMIN',
          'email': 'admin@gmail.com',
          'status': 'ACTIVE',
        });
        return http.Response(
          resBody,
          200,
          headers: {'content-type': 'application/json'},
        );
      } else {
        return http.Response(
          '{"status": 401}',
          401,
          headers: {'content-type': 'application/json'},
        );
      }
    }

    if (path.contains('/api/health')) {
      return http.Response(
        json.encode({'status': 'UP', 'service': 'travel-planner-backend'}),
        200,
        headers: {'content-type': 'application/json'},
      );
    }

    if (path.contains('/api/admin/places')) {
      return http.Response(
        json.encode({'content': [], 'totalElements': 12}),
        200,
        headers: {'content-type': 'application/json'},
      );
    }

    if (path.contains('/api/admin/community/posts')) {
      return http.Response(
        json.encode({'content': [], 'totalElements': 8}),
        200,
        headers: {'content-type': 'application/json'},
      );
    }

    if (path.contains('/api/admin/community/reports')) {
      return http.Response(
        json.encode({'content': [], 'totalElements': 2}),
        200,
        headers: {'content-type': 'application/json'},
      );
    }

    if (path.contains('/api/admin/media-assets')) {
      return http.Response(
        json.encode({'content': [], 'totalElements': 5}),
        200,
        headers: {'content-type': 'application/json'},
      );
    }

    return http.Response(
      '{"content": [], "totalElements": 0}',
      200,
      headers: {'content-type': 'application/json'},
    );
  });
}

void main() {
  final validAdminJwt = _createMockJwt(
    expSeconds: DateTime.now().millisecondsSinceEpoch ~/ 1000 + 86400,
  );

  testWidgets('TC-UI-AUTH-35: Biểu mẫu đăng nhập cổng quản trị — gửi trống rồi gửi sai thông mật khẩu → hiện lỗi validate, sau đó báo lỗi đăng nhập và vẫn ở LoginScreen', (tester) async {
    tester.view.physicalSize = const Size(1920, 1080);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() => tester.view.resetPhysicalSize());

    final storage = MockInMemoryStorage();
    final mockClient = createMockHttpClient(validAdminJwt);
    final apiClient = ApiClient(client: mockClient);
    final notifier = AuthNotifier(
      repository: AuthRepository(apiClient: apiClient),
      storage: storage,
    );

    await tester.pumpWidget(
      MyApp(
        key: const ValueKey('validation-flow'),
        authNotifier: notifier,
        apiClient: apiClient,
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    expect(find.text('Travel Planner Portal'), findsOneWidget);

    // bước 2: Tap "Đăng nhập" button without filling inputs
    await tester.tap(find.text('Đăng nhập'));
    await tester.pump();

    expect(find.text('Vui lòng nhập tên đăng nhập hoặc email'), findsOneWidget);
    expect(find.text('Vui lòng nhập mật khẩu'), findsOneWidget);

    // bước 3: Fill wrong credentials
    await tester.enterText(find.byType(TextFormField).first, 'admin');
    await tester.enterText(find.byType(TextFormField).last, 'wrongpwd');
    await tester.pump();

    // bước 4: Tap "Đăng nhập"
    await tester.tap(find.text('Đăng nhập'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(
      find.text('Tên đăng nhập hoặc mật khẩu không chính xác'),
      findsOneWidget,
    );
    expect(notifier.isAuthenticated, isFalse);
    expect(find.byType(LoginScreen), findsOneWidget);
  });

  testWidgets('TC-UI-AUTH-36: Cổng RBAC lúc đăng nhập — phiên ADMIN so với phiên USER → ADMIN vào AdminShell, USER bị chặn và giữ nguyên trạng thái chưa đăng nhập', (tester) async {
    tester.view.physicalSize = const Size(1920, 1080);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() => tester.view.resetPhysicalSize());

    // bước 1: tài khoản ADMIN đăng nhập thành công, chuyển sang AdminShell
    final adminStorage = MockInMemoryStorage();
    final adminClient = createMockHttpClient(validAdminJwt);
    final adminApiClient = ApiClient(client: adminClient);
    final adminNotifier = AuthNotifier(
      repository: AuthRepository(apiClient: adminApiClient),
      storage: adminStorage,
    );

    await tester.pumpWidget(
      MyApp(
        key: const ValueKey('admin-login'),
        authNotifier: adminNotifier,
        apiClient: adminApiClient,
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    // Fill valid admin credentials
    await tester.enterText(find.byType(TextFormField).first, 'admin');
    await tester.enterText(find.byType(TextFormField).last, '123456');
    await tester.pump();

    // Tap "Đăng nhập"
    await tester.tap(find.text('Đăng nhập'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 500));

    expect(adminNotifier.isAuthenticated, isTrue);
    expect(adminNotifier.currentUser?['role'], 'ADMIN');
    expect(find.byType(AdminShell), findsOneWidget);
    expect(find.text('Cổng quản trị'), findsOneWidget);
    expect(find.text('Tổng quan'), findsWidgets);
    expect(find.text('Travel Planner'), findsOneWidget);

    // bước 2: tài khoản USER bị từ chối quyền truy cập trang quản trị
    final userStorage = MockInMemoryStorage();
    final userClient = createMockHttpClient(validAdminJwt);
    final userApiClient = ApiClient(client: userClient);
    final userNotifier = AuthNotifier(
      repository: AuthRepository(apiClient: userApiClient),
      storage: userStorage,
    );

    await tester.pumpWidget(
      MyApp(
        key: const ValueKey('user-login'),
        authNotifier: userNotifier,
        apiClient: userApiClient,
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    // Fill USER credentials
    await tester.enterText(find.byType(TextFormField).first, 'user');
    await tester.enterText(find.byType(TextFormField).last, '123456');
    await tester.pump();

    // Tap "Đăng nhập"
    await tester.tap(find.text('Đăng nhập'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 500));

    // RBAC: login rejects non-ADMIN with error
    expect(userNotifier.isAuthenticated, isFalse);
    expect(find.byType(LoginScreen), findsOneWidget);
    expect(
      find.text('Tài khoản không có quyền truy cập trang quản trị'),
      findsOneWidget,
    );
  });

  testWidgets(
    'TC-UI-AUTH-37: Khôi phục phiên khi mở cổng — storage đã lưu token ADMIN còn hạn → app vào thẳng AdminShell với sidebar tổng quan mà không cần đăng nhập lại',
    (tester) async {
      tester.view.physicalSize = const Size(1920, 1080);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final storage = MockInMemoryStorage();
      await storage.saveToken(validAdminJwt);
      await storage.saveUser({
        'userId': 578,
        'username': 'admin',
        'role': 'ADMIN',
      });

      final mockClient = createMockHttpClient(validAdminJwt);
      final apiClient = ApiClient(client: mockClient);
      final notifier = AuthNotifier(
        repository: AuthRepository(apiClient: apiClient),
        storage: storage,
      );

      await tester.pumpWidget(
        MyApp(
          key: const ValueKey('session-restore'),
          authNotifier: notifier,
          apiClient: apiClient,
        ),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));

      expect(notifier.isAuthenticated, isTrue);
      expect(find.byType(AdminShell), findsOneWidget);
      expect(find.text('Cổng quản trị'), findsOneWidget);
      expect(find.text('Tổng quan'), findsWidgets);
      expect(find.text('Travel Planner'), findsOneWidget);
    },
  );
}
