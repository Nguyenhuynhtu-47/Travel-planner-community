import 'dart:convert';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/core/network/api_exception.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/features/auth/data/auth_storage.dart';

import 'package:travel_planner_web/features/auth/data/auth_repository.dart';

String _createMockJwt({required int expSeconds}) {
  final header = base64Url
      .encode(utf8.encode(jsonEncode({'alg': 'HS256', 'typ': 'JWT'})))
      .replaceAll('=', '');
  final payload = base64Url
      .encode(utf8.encode(jsonEncode({'sub': 'webadmin', 'exp': expSeconds})))
      .replaceAll('=', '');
  return '$header.$payload.signature';
}

void main() {
  group('Web ApiClient 401 Handling Tests', () {
    setUp(() {
      ApiClient.globalOnUnauthorized = null;
      ApiClient.resetThrottle();
    });

    tearDown(() {
      ApiClient.globalOnUnauthorized = null;
      ApiClient.resetThrottle();
    });

    test('TC-FE-UNIT-AUTH-07: ApiClient gọi callback hết hạn phiên — đáp ứng 401 đơn lẻ, nhiều lần liên tiếp hoặc không có callback cục bộ → báo một lần, bỏ qua mã khác 401 và vẫn dùng callback toàn cục', () async {
      // bước 1: một đáp ứng 401 kích hoạt onUnauthorized và vẫn ném ApiException
      int unauthorizedCount = 0;
      final mock401Client = MockClient((request) async {
        return http.Response(
          jsonEncode({'status': 401, 'message': 'Token expired'}),
          401,
          headers: {'content-type': 'application/json'},
        );
      });

      final client = ApiClient(
        client: mock401Client,
        onUnauthorized: () {
          unauthorizedCount++;
        },
      );

      try {
        await client.get('/api/test');
        fail('Should throw ApiException');
      } on ApiException catch (e) {
        expect(e.statusCode, equals(401));
      }

      expect(unauthorizedCount, equals(1));

      // bước 2: các mã 200, 400, 403, 500 không được coi là hết hạn phiên
      ApiClient.resetThrottle();
      int non401Count = 0;

      final testCases = [
        {'status': 200, 'body': {'data': 'ok'}},
        {'status': 400, 'body': {'message': 'Bad Request'}},
        {'status': 403, 'body': {'message': 'Forbidden'}},
        {'status': 500, 'body': {'message': 'Server Error'}},
      ];

      for (final tc in testCases) {
        ApiClient.resetThrottle();
        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode(tc['body']),
            tc['status'] as int,
            headers: {'content-type': 'application/json'},
          );
        });

        final throttledClient = ApiClient(
          client: mockClient,
          onUnauthorized: () {
            non401Count++;
          },
        );

        if ((tc['status'] as int) >= 200 && (tc['status'] as int) < 300) {
          await throttledClient.get('/api/test');
        } else {
          try {
            await throttledClient.get('/api/test');
          } catch (_) {}
        }
      }

      expect(non401Count, equals(0));

      // bước 3: ba lần 401 liên tiếp chỉ được thông báo một lần nhờ cơ chế throttle
      ApiClient.resetThrottle();
      int throttledHits = 0;
      final throttleClient = ApiClient(
        client: mock401Client,
        onUnauthorized: () {
          throttledHits++;
        },
      );

      for (int i = 0; i < 3; i++) {
        try {
          await throttleClient.get('/api/test');
        } catch (_) {}
      }

      expect(throttledHits, equals(1));

      // bước 4: không có callback cục bộ thì callback toàn cục đảm nhận việc chuyển màn hình
      ApiClient.resetThrottle();
      int globalCount = 0;
      ApiClient.globalOnUnauthorized = () {
        globalCount++;
      };

      final globalMockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Unauthorized'}),
          401,
          headers: {'content-type': 'application/json'},
        );
      });

      final globalClient = ApiClient(client: globalMockClient);

      try {
        await globalClient.post('/api/test', body: {});
      } catch (_) {}

      expect(globalCount, equals(1));
    });
  });

  group('Web AuthNotifier Session Expiry and Verification Tests', () {
    test('TC-FE-UNIT-AUTH-08: AuthNotifier làm mới trạng thái phiên — hạn cục bộ, /api/auth/me trả 200/401/500 hoặc gọi handleSessionExpired → cập nhật hồ sơ, giữ phiên cache hoặc xóa trắng bộ nhớ', () async {
      // bước 1: handleSessionExpired xóa token, người dùng và đánh dấu chưa đăng nhập
      SharedPreferences.setMockInitialValues({
        'auth_token': 'sample_web_token',
        'auth_user': jsonEncode({'username': 'webadmin', 'role': 'ADMIN'}),
      });

      final expiryStorage = AuthStorage();
      final expiryNotifier = AuthNotifier(storage: expiryStorage);

      expect(await expiryStorage.getToken(), equals('sample_web_token'));

      await expiryNotifier.handleSessionExpired();

      expect(expiryNotifier.token, isNull);
      expect(expiryNotifier.currentUser, isNull);
      expect(expiryNotifier.status, equals(AuthStatus.unauthenticated));
      expect(expiryNotifier.isAuthenticated, isFalse);
      expect(await expiryStorage.getToken(), isNull);

      // bước 2: token còn hạn và /api/auth/me 200 thì nạp hồ sơ mới, vẫn authenticated
      final validToken = _createMockJwt(
        expSeconds: DateTime.now().add(const Duration(hours: 2)).millisecondsSinceEpoch ~/ 1000,
      );

      SharedPreferences.setMockInitialValues({
        'auth_token': validToken,
        'auth_user': jsonEncode({'username': 'oldadmin', 'fullName': 'Old Admin'}),
      });

      final mockClient = MockClient((request) async {
        expect(request.url.path, equals('/api/auth/me'));
        expect(request.headers['Authorization'], equals('Bearer $validToken'));
        return http.Response(
          jsonEncode({
            'id': 1,
            'username': 'webadmin',
            'email': 'admin@example.com',
            'fullName': 'Admin Verified',
            'role': 'ADMIN',
            'status': 'ACTIVE',
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      });

      final storage = AuthStorage();
      final repository = AuthRepository(apiClient: ApiClient(client: mockClient));
      final notifier = AuthNotifier(repository: repository, storage: storage);

      await notifier.checkAuthStatus();

      expect(notifier.status, equals(AuthStatus.authenticated));
      expect(notifier.isAuthenticated, isTrue);
      expect(notifier.token, equals(validToken));
      expect(notifier.currentUser?['fullName'], equals('Admin Verified'));
      expect(notifier.currentUser?['role'], equals('ADMIN'));

      // bước 3: server trả 401 thì phiên bị thu hồi và xóa khỏi bộ nhớ
      SharedPreferences.setMockInitialValues({
        'auth_token': validToken,
        'auth_user': jsonEncode({'username': 'webadmin'}),
      });

      final unauthorizedClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Session expired or revoked'}),
          401,
          headers: {'content-type': 'application/json'},
        );
      });

      final revokedStorage = AuthStorage();
      final revokedNotifier = AuthNotifier(
        repository: AuthRepository(apiClient: ApiClient(client: unauthorizedClient)),
        storage: revokedStorage,
      );

      await revokedNotifier.checkAuthStatus();

      expect(revokedNotifier.status, equals(AuthStatus.unauthenticated));
      expect(revokedNotifier.isAuthenticated, isFalse);
      expect(revokedNotifier.token, isNull);
      expect(revokedNotifier.currentUser, isNull);
      expect(await revokedStorage.getToken(), isNull);

      // bước 4: server 500 thì giữ phiên đã cache để không đá người dùng quản trị ra ngoài
      SharedPreferences.setMockInitialValues({
        'auth_token': validToken,
        'auth_user': jsonEncode({'username': 'webadmin', 'fullName': 'Cached Admin'}),
      });

      final serverErrorClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Internal Server Error'}),
          500,
          headers: {'content-type': 'application/json'},
        );
      });

      final cachedStorage = AuthStorage();
      final cachedNotifier = AuthNotifier(
        repository: AuthRepository(apiClient: ApiClient(client: serverErrorClient)),
        storage: cachedStorage,
      );

      await cachedNotifier.checkAuthStatus();

      expect(cachedNotifier.status, equals(AuthStatus.authenticated));
      expect(cachedNotifier.isAuthenticated, isTrue);
      expect(cachedNotifier.token, equals(validToken));
      expect(cachedNotifier.currentUser?['fullName'], equals('Cached Admin'));
      expect(await cachedStorage.getToken(), equals(validToken));

      // bước 5: token hết hạn ở client thì dọn dẹp mà không gọi backend
      final expiredToken = _createMockJwt(expSeconds: 1000);
      bool backendCalled = false;

      SharedPreferences.setMockInitialValues({
        'auth_token': expiredToken,
        'auth_user': jsonEncode({'username': 'webadmin'}),
      });

      final expiredMockClient = MockClient((request) async {
        backendCalled = true;
        return http.Response('{}', 200);
      });

      final expiredStorage = AuthStorage();
      final expiredNotifier = AuthNotifier(
        repository: AuthRepository(apiClient: ApiClient(client: expiredMockClient)),
        storage: expiredStorage,
      );

      await expiredNotifier.checkAuthStatus();

      expect(backendCalled, isFalse);
      expect(expiredNotifier.status, equals(AuthStatus.unauthenticated));
      expect(expiredNotifier.isAuthenticated, isFalse);
      expect(expiredNotifier.token, isNull);
      expect(await expiredStorage.getToken(), isNull);
    });

    test('TC-FE-UNIT-AUTH-09: Cổng RBAC lúc đăng nhập — tài khoản USER so với ADMIN → USER bị từ chối kèm thông báo quyền, ADMIN được chấp nhận và lưu token', () async {
      // bước 1: tài khoản USER bị chặn, trạng thái lỗi và không lưu phiên
      SharedPreferences.setMockInitialValues({});

      final userMockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({
            'token': 'valid_user_jwt',
            'tokenType': 'Bearer',
            'user': {
              'userId': 99,
              'username': 'normaluser',
              'role': 'USER',
              'status': 'ACTIVE',
            },
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      });

      final userStorage = AuthStorage();
      final userRepository = AuthRepository(apiClient: ApiClient(client: userMockClient));
      final userNotifier = AuthNotifier(repository: userRepository, storage: userStorage);

      final userResult = await userNotifier.login('normaluser', 'Password123');

      expect(userResult, isFalse);
      expect(userNotifier.isAuthenticated, isFalse);
      expect(userNotifier.status, equals(AuthStatus.error));
      expect(userNotifier.errorMessage, equals('Tài khoản không có quyền truy cập trang quản trị'));
      expect(await userStorage.getToken(), isNull);

      // bước 2: tài khoản ADMIN được duyệt và lưu token vào bộ nhớ
      SharedPreferences.setMockInitialValues({});

      final adminMockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({
            'token': 'valid_admin_jwt',
            'tokenType': 'Bearer',
            'user': {
              'userId': 1,
              'username': 'adminuser',
              'role': 'ADMIN',
              'status': 'ACTIVE',
            },
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      });

      final adminStorage = AuthStorage();
      final adminRepository = AuthRepository(apiClient: ApiClient(client: adminMockClient));
      final adminNotifier = AuthNotifier(repository: adminRepository, storage: adminStorage);

      final adminResult = await adminNotifier.login('adminuser', 'AdminPass123');

      expect(adminResult, isTrue);
      expect(adminNotifier.isAuthenticated, isTrue);
      expect(adminNotifier.status, equals(AuthStatus.authenticated));
      expect(adminNotifier.errorMessage, isNull);
      expect(adminNotifier.currentUser?['role'], equals('ADMIN'));
      expect(await adminStorage.getToken(), equals('valid_admin_jwt'));
    });
  });
}
