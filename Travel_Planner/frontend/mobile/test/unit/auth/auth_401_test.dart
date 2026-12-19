import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/auth/data/auth_storage.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'package:mobile/features/auth/data/auth_repository.dart';
import 'package:mobile/features/auth/data/google_sign_in_service.dart';

class _CancelledGoogleSignIn implements GoogleSignInService {
  @override
  Future<String?> signInAndGetIdToken() async => null;

  @override
  Future<void> signOut() async {}
}

String _createMockJwt({required int expSeconds}) {
  final header = base64Url
      .encode(utf8.encode(jsonEncode({'alg': 'HS256', 'typ': 'JWT'})))
      .replaceAll('=', '');
  final payload = base64Url
      .encode(utf8.encode(jsonEncode({'sub': 'testuser', 'exp': expSeconds})))
      .replaceAll('=', '');
  return '$header.$payload.signature';
}

void main() {
  group('ApiClient 401 Handling Tests', () {
    setUp(() {
      ApiClient.globalOnUnauthorized = null;
      ApiClient.resetThrottle();
    });

    tearDown(() {
      ApiClient.globalOnUnauthorized = null;
      ApiClient.resetThrottle();
    });

    test(
      'TC-FE-UNIT-AUTH-01: ApiClient xử lý phản hồi chưa xác thực — Chỉ 401 gọi callback, trùng lặp trong throttle window bị chặn, thiếu callback thì dùng callback toàn cục',
      () async {
        var unauthorizedCount = 0;

        http.Response unauthorized() => http.Response(
          jsonEncode({'status': 401, 'message': 'Token expired'}),
          401,
          headers: {'content-type': 'application/json'},
        );

        // Bước 1: 401 ném ApiException và kích hoạt onUnauthorized đúng một lần.
        final fourOhOneClient = MockClient((request) async => unauthorized());
        final client = ApiClient(
          client: fourOhOneClient,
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

        // Bước 2: 200, 400, 403, 500 không được kích hoạt callback.
        final testCases = [
          {
            'status': 200,
            'body': {'data': 'ok'},
          },
          {
            'status': 400,
            'body': {'message': 'Bad Request'},
          },
          {
            'status': 403,
            'body': {'message': 'Forbidden'},
          },
          {
            'status': 500,
            'body': {'message': 'Server Error'},
          },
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

          final nonUnauthorizedClient = ApiClient(
            client: mockClient,
            onUnauthorized: () {
              unauthorizedCount++;
            },
          );

          if ((tc['status'] as int) >= 200 && (tc['status'] as int) < 300) {
            await nonUnauthorizedClient.get('/api/test');
          } else {
            try {
              await nonUnauthorizedClient.get('/api/test');
            } catch (_) {}
          }
        }

        expect(unauthorizedCount, equals(1));

        // Bước 3: Ba lần 401 liên tiếp trong throttle window chỉ thông báo một lần.
        ApiClient.resetThrottle();
        unauthorizedCount = 0;
        final throttledClient = ApiClient(
          client: MockClient((request) async => unauthorized()),
          onUnauthorized: () {
            unauthorizedCount++;
          },
        );

        for (int i = 0; i < 3; i++) {
          try {
            await throttledClient.get('/api/test');
          } catch (_) {}
        }

        expect(unauthorizedCount, equals(1));

        // Bước 4: Thể hiện không có callback thì fallback sang globalOnUnauthorized.
        ApiClient.resetThrottle();
        var globalCount = 0;
        ApiClient.globalOnUnauthorized = () {
          globalCount++;
        };

        final globalClient = ApiClient(
          client: MockClient(
            (_) async => http.Response(
              jsonEncode({'message': 'Unauthorized'}),
              401,
              headers: {'content-type': 'application/json'},
            ),
          ),
        );

        try {
          await globalClient.post('/api/test', body: {});
        } catch (_) {}

        expect(globalCount, equals(1));
      },
    );
  });

  group('AuthNotifier Session Expiry and Verification Tests', () {
    test(
      'TC-FE-UNIT-AUTH-02: checkAuthStatus với token còn hạn — /api/auth/me trả 200 thì cập nhật profile, trả 500 thì giữ phiên đã cache',
      () async {
        final validToken = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 2))
                  .millisecondsSinceEpoch ~/
              1000,
        );

        // Bước 1: /api/auth/me 200 → authenticated kèm hồ sơ mới từ server.
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': validToken,
          'auth_user': jsonEncode({
            'username': 'olduser',
            'fullName': 'Old Name',
          }),
        });

        final okClient = MockClient((request) async {
          expect(request.url.path, equals('/api/auth/me'));
          expect(request.headers['Authorization'], equals('Bearer $validToken'));
          return http.Response(
            jsonEncode({
              'id': 1,
              'username': 'testuser',
              'email': 'test@example.com',
              'fullName': 'Test Verified',
              'role': 'USER',
              'status': 'ACTIVE',
            }),
            200,
            headers: {'content-type': 'application/json'},
          );
        });

        final okStorage = AuthStorage();
        final okNotifier = AuthNotifier(
          repository: AuthRepository(apiClient: ApiClient(client: okClient)),
          storage: okStorage,
        );

        await okNotifier.checkAuthStatus();

        expect(okNotifier.status, equals(AuthStatus.authenticated));
        expect(okNotifier.isAuthenticated, isTrue);
        expect(okNotifier.token, equals(validToken));
        expect(okNotifier.currentUser?['fullName'], equals('Test Verified'));
        expect(okNotifier.currentUser?['username'], equals('testuser'));
        okNotifier.dispose();

        // Bước 2: /api/auth/me 500 → phiên cache vẫn được giữ nguyên.
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': validToken,
          'auth_user': jsonEncode({
            'username': 'testuser',
            'fullName': 'Cached Name',
          }),
        });

        final errorClient = MockClient(
          (_) async => http.Response(
            jsonEncode({'message': 'Internal Server Error'}),
            500,
            headers: {'content-type': 'application/json'},
          ),
        );

        final cachedStorage = AuthStorage();
        final cachedNotifier = AuthNotifier(
          repository: AuthRepository(apiClient: ApiClient(client: errorClient)),
          storage: cachedStorage,
        );

        await cachedNotifier.checkAuthStatus();

        expect(cachedNotifier.status, equals(AuthStatus.authenticated));
        expect(cachedNotifier.isAuthenticated, isTrue);
        expect(cachedNotifier.token, equals(validToken));
        expect(cachedNotifier.currentUser?['fullName'], equals('Cached Name'));
        expect(await cachedStorage.getToken(), equals(validToken));
        cachedNotifier.dispose();
      },
    );

    test(
      'TC-FE-UNIT-AUTH-03: checkAuthStatus với phiên không hợp lệ — Không có session, 403, 401 hoặc token hết hạn tại client → về Guest và xóa token',
      () async {
        // Bước 1: Không có session đã lưu → Guest.
        FlutterSecureStorage.setMockInitialValues({});
        final emptyStorage = AuthStorage();
        final emptyNotifier = AuthNotifier(storage: emptyStorage);

        await emptyNotifier.checkAuthStatus();

        expect(emptyNotifier.status, AuthStatus.guest);
        expect(emptyNotifier.isGuest, isTrue);
        expect(emptyNotifier.isAuthenticated, isFalse);
        expect(emptyNotifier.token, isNull);
        expect(emptyNotifier.currentUser, isNull);
        expect(await emptyStorage.getToken(), isNull);
        emptyNotifier.dispose();

        // Bước 2: Server trả 403 → phiên bị coi là cấm, clear token và về Guest.
        final forbiddenToken = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 1))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': forbiddenToken,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });
        ApiClient.globalOnUnauthorized = null;
        ApiClient.resetThrottle();
        final forbiddenStorage = AuthStorage();
        final forbiddenNotifier = AuthNotifier(
          repository: AuthRepository(
            apiClient: ApiClient(
              client: MockClient(
                (_) async => http.Response('{"message":"Forbidden"}', 403),
              ),
            ),
          ),
          storage: forbiddenStorage,
        );

        await forbiddenNotifier.checkAuthStatus();

        expect(forbiddenNotifier.status, AuthStatus.guest);
        expect(forbiddenNotifier.token, isNull);
        expect(await forbiddenStorage.getToken(), isNull);
        forbiddenNotifier.dispose();

        // Bước 3: /api/auth/me trả 401 → clear storage và đánh dấu chưa đăng nhập.
        final validToken = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 2))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': validToken,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });
        ApiClient.globalOnUnauthorized = null;
        ApiClient.resetThrottle();
        final rejectedStorage = AuthStorage();
        final rejectedNotifier = AuthNotifier(
          repository: AuthRepository(
            apiClient: ApiClient(
              client: MockClient(
                (_) async => http.Response(
                  jsonEncode({'message': 'Invalid token signature'}),
                  401,
                  headers: {'content-type': 'application/json'},
                ),
              ),
            ),
          ),
          storage: rejectedStorage,
        );

        await rejectedNotifier.checkAuthStatus();

        expect(rejectedNotifier.status, equals(AuthStatus.guest));
        expect(rejectedNotifier.isGuest, isTrue);
        expect(rejectedNotifier.isAuthenticated, isFalse);
        expect(rejectedNotifier.token, isNull);
        expect(rejectedNotifier.currentUser, isNull);
        expect(await rejectedStorage.getToken(), isNull);
        rejectedNotifier.dispose();

        // Bước 4: Token hết hạn theo đồng hồ client → xóa storage mà không gọi backend.
        final expiredToken = _createMockJwt(expSeconds: 1000);
        var backendCalled = false;
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': expiredToken,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });

        final expiredStorage = AuthStorage();
        final expiredNotifier = AuthNotifier(
          repository: AuthRepository(
            apiClient: ApiClient(
              client: MockClient((request) async {
                backendCalled = true;
                return http.Response('{}', 200);
              }),
            ),
          ),
          storage: expiredStorage,
        );

        await expiredNotifier.checkAuthStatus();

        expect(backendCalled, isFalse);
        expect(expiredNotifier.status, equals(AuthStatus.guest));
        expect(expiredNotifier.isGuest, isTrue);
        expect(expiredNotifier.isAuthenticated, isFalse);
        expect(expiredNotifier.token, isNull);
        expect(await expiredStorage.getToken(), isNull);
        expiredNotifier.dispose();
      },
    );

    test(
      'TC-FE-UNIT-AUTH-04: Đăng nhập — Thành công thì lưu phiên bền vững, thất bại hoặc hủy Google thì vẫn là Guest',
      () async {
        // Bước 1: Guest đăng nhập lại và nhận phiên được persist vào storage.
        FlutterSecureStorage.setMockInitialValues({});
        final token = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 2))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        final repository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient((request) async {
              expect(request.url.path, '/api/auth/login');
              return http.Response(
                jsonEncode({
                  'token': token,
                  'user': {'userId': 7, 'username': 'returning-user'},
                }),
                200,
                headers: {'content-type': 'application/json'},
              );
            }),
          ),
        );
        final storage = AuthStorage();
        final notifier = AuthNotifier(repository: repository, storage: storage);
        await notifier.checkAuthStatus();

        expect(notifier.isGuest, isTrue);
        expect(await notifier.login('returning-user', 'password'), isTrue);
        expect(notifier.status, AuthStatus.authenticated);
        expect(notifier.token, token);
        expect(notifier.currentUser?['username'], 'returning-user');
        expect(await storage.getToken(), token);
        notifier.dispose();

        // Bước 2: Đăng nhập thất bại (401) → không persist credentials, không authenticated.
        FlutterSecureStorage.setMockInitialValues({});
        ApiClient.globalOnUnauthorized = null;
        ApiClient.resetThrottle();
        final failingRepository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient(
              (_) async => http.Response(
                '{"message":"Invalid credentials"}',
                401,
                headers: {'content-type': 'application/json'},
              ),
            ),
          ),
        );
        final failedStorage = AuthStorage();
        final failedNotifier = AuthNotifier(
          repository: failingRepository,
          storage: failedStorage,
        );
        await failedNotifier.checkAuthStatus();

        expect(await failedNotifier.login('bad-user', 'bad-password'), isFalse);
        expect(failedNotifier.status, AuthStatus.error);
        expect(failedNotifier.isAuthenticated, isFalse);
        expect(failedNotifier.token, isNull);
        expect(await failedStorage.getToken(), isNull);
        failedNotifier.dispose();

        // Bước 3: Hủy Google sign-in → trả về false và giữ nguyên trạng thái Guest.
        FlutterSecureStorage.setMockInitialValues({});
        final googleNotifier = AuthNotifier(storage: AuthStorage());

        final succeeded = await googleNotifier.loginWithGoogle(
          googleSignInService: _CancelledGoogleSignIn(),
        );

        expect(succeeded, isFalse);
        expect(googleNotifier.status, AuthStatus.guest);
        expect(googleNotifier.isGuest, isTrue);
        expect(googleNotifier.token, isNull);
        googleNotifier.dispose();
      },
    );

    test(
      'TC-FE-UNIT-AUTH-05: handleSessionExpired — Đang là Guest thì không làm gì, đang có phiên thì xóa credentials và về Guest',
      () async {
        // Bước 1: Guest không có phiên nên không cần dọn dẹp.
        FlutterSecureStorage.setMockInitialValues({});
        final guestNotifier = AuthNotifier(storage: AuthStorage());
        var guestCleanupCalls = 0;
        guestNotifier.beforeLogout = (_) async => guestCleanupCalls++;
        await guestNotifier.checkAuthStatus();

        await guestNotifier.handleSessionExpired();

        expect(guestNotifier.status, AuthStatus.guest);
        expect(guestCleanupCalls, 0);
        guestNotifier.dispose();

        // Bước 2: Phiên đã đăng nhập bị hết hạn → xóa token/user khỏi storage.
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': 'sample_token',
          'auth_user': jsonEncode({'username': 'testuser', 'role': 'USER'}),
        });

        final storage = AuthStorage();
        final notifier = AuthNotifier(storage: storage);

        expect(await storage.getToken(), equals('sample_token'));

        await notifier.handleSessionExpired();

        expect(notifier.token, isNull);
        expect(notifier.currentUser, isNull);
        expect(notifier.status, equals(AuthStatus.guest));
        expect(notifier.isGuest, isTrue);
        expect(notifier.isAuthenticated, isFalse);
        expect(await storage.getToken(), isNull);
        notifier.dispose();
      },
    );

    test(
      'TC-FE-UNIT-AUTH-06: logout — unregister push trước khi xóa dữ liệu tài khoản và vẫn về Guest khi cleanup lẫn server lỗi',
      () async {
        // Bước 1: Logout đúng chuẩn gọi beforeLogout với token hiện hành rồi xóa storage.
        final token = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 1))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': token,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });
        final storage = AuthStorage();
        final repository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient((request) async {
              expect(request.url.path, '/api/auth/logout');
              return http.Response('', 204);
            }),
          ),
        );
        final notifier = AuthNotifier(repository: repository, storage: storage);
        await notifier.checkAuthStatus();
        final cleanupTokens = <String>[];
        notifier.beforeLogout = (activeToken) async =>
            cleanupTokens.add(activeToken);

        await notifier.logout();

        expect(cleanupTokens, [token]);
        expect(notifier.status, AuthStatus.guest);
        expect(notifier.token, isNull);
        expect(notifier.currentUser, isNull);
        expect(await storage.getToken(), isNull);
        notifier.dispose();

        // Bước 2: Server logout 503 và cleanup ném lỗi → vẫn hoàn tất về Guest, storage trống.
        final failingToken = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 1))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': failingToken,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });
        final failingRepository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient((_) async => http.Response('{}', 503)),
          ),
        );
        final failingStorage = AuthStorage();
        final failingNotifier = AuthNotifier(
          repository: failingRepository,
          storage: failingStorage,
        );
        await failingNotifier.checkAuthStatus();
        var cleanupCalls = 0;
        failingNotifier.beforeLogout = (_) async {
          cleanupCalls++;
          throw StateError('FCM cleanup unavailable');
        };

        await failingNotifier.logout();

        expect(cleanupCalls, 1);
        expect(failingNotifier.status, AuthStatus.guest);
        expect(failingNotifier.token, isNull);
        expect(failingNotifier.currentUser, isNull);
        expect(await failingStorage.getToken(), isNull);
        expect(await failingStorage.getUser(), isNull);
        failingNotifier.dispose();
      },
    );
  });
}
