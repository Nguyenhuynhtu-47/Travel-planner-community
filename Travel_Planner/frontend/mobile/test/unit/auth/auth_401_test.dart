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
      'ApiClient triggers onUnauthorized callback when receiving 401',
      () async {
        int unauthorizedCount = 0;
        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode({'status': 401, 'message': 'Token expired'}),
            401,
            headers: {'content-type': 'application/json'},
          );
        });

        final client = ApiClient(
          client: mockClient,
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
      },
    );

    test(
      'ApiClient does NOT trigger onUnauthorized on 200, 400, 403, 500',
      () async {
        int unauthorizedCount = 0;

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

          final client = ApiClient(
            client: mockClient,
            onUnauthorized: () {
              unauthorizedCount++;
            },
          );

          if ((tc['status'] as int) >= 200 && (tc['status'] as int) < 300) {
            await client.get('/api/test');
          } else {
            try {
              await client.get('/api/test');
            } catch (_) {}
          }
        }

        expect(unauthorizedCount, equals(0));
      },
    );

    test(
      'ApiClient throttles repeated 401 notifications within throttle duration',
      () async {
        int unauthorizedCount = 0;
        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode({'status': 401, 'message': 'Token expired'}),
            401,
            headers: {'content-type': 'application/json'},
          );
        });

        final client = ApiClient(
          client: mockClient,
          onUnauthorized: () {
            unauthorizedCount++;
          },
        );

        // Make 3 requests rapidly
        for (int i = 0; i < 3; i++) {
          try {
            await client.get('/api/test');
          } catch (_) {}
        }

        // Should be called only once due to throttle
        expect(unauthorizedCount, equals(1));
      },
    );

    test(
      'ApiClient triggers globalOnUnauthorized when instance callback is null',
      () async {
        int globalCount = 0;
        ApiClient.globalOnUnauthorized = () {
          globalCount++;
        };

        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode({'message': 'Unauthorized'}),
            401,
            headers: {'content-type': 'application/json'},
          );
        });

        final client = ApiClient(client: mockClient);

        try {
          await client.post('/api/test', body: {});
        } catch (_) {}

        expect(globalCount, equals(1));
      },
    );
  });

  group('AuthNotifier Session Expiry and Verification Tests', () {
    test(
      'Guest can log in again and receives a persisted authenticated session',
      () async {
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
      },
    );

    test(
      'failed login does not persist credentials or authenticate Guest',
      () async {
        FlutterSecureStorage.setMockInitialValues({});
        ApiClient.globalOnUnauthorized = null;
        ApiClient.resetThrottle();
        final repository = AuthRepository(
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
        final storage = AuthStorage();
        final notifier = AuthNotifier(repository: repository, storage: storage);
        await notifier.checkAuthStatus();

        expect(await notifier.login('bad-user', 'bad-password'), isFalse);
        expect(notifier.status, AuthStatus.error);
        expect(notifier.isAuthenticated, isFalse);
        expect(notifier.token, isNull);
        expect(await storage.getToken(), isNull);
        notifier.dispose();
      },
    );

    test(
      'checkAuthStatus treats a forbidden session as Guest and clears it',
      () async {
        final validToken = _createMockJwt(
          expSeconds:
              DateTime.now()
                  .add(const Duration(hours: 1))
                  .millisecondsSinceEpoch ~/
              1000,
        );
        FlutterSecureStorage.setMockInitialValues({
          'auth_token': validToken,
          'auth_user': jsonEncode({'username': 'testuser'}),
        });
        ApiClient.globalOnUnauthorized = null;
        ApiClient.resetThrottle();
        final repository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient(
              (_) async => http.Response('{"message":"Forbidden"}', 403),
            ),
          ),
        );
        final storage = AuthStorage();
        final notifier = AuthNotifier(repository: repository, storage: storage);

        await notifier.checkAuthStatus();

        expect(notifier.status, AuthStatus.guest);
        expect(notifier.token, isNull);
        expect(await storage.getToken(), isNull);
        notifier.dispose();
      },
    );

    test('session expiry is a no-op while already Guest', () async {
      FlutterSecureStorage.setMockInitialValues({});
      final notifier = AuthNotifier(storage: AuthStorage());
      var cleanupCalls = 0;
      notifier.beforeLogout = (_) async => cleanupCalls++;
      await notifier.checkAuthStatus();

      await notifier.handleSessionExpired();

      expect(notifier.status, AuthStatus.guest);
      expect(cleanupCalls, 0);
      notifier.dispose();
    });

    test(
      'logout reaches Guest even when token cleanup and server logout fail',
      () async {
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
        final repository = AuthRepository(
          apiClient: ApiClient(
            client: MockClient((_) async => http.Response('{}', 503)),
          ),
        );
        final storage = AuthStorage();
        final notifier = AuthNotifier(repository: repository, storage: storage);
        await notifier.checkAuthStatus();
        var cleanupCalls = 0;
        notifier.beforeLogout = (_) async {
          cleanupCalls++;
          throw StateError('FCM cleanup unavailable');
        };

        await notifier.logout();

        expect(cleanupCalls, 1);
        expect(notifier.status, AuthStatus.guest);
        expect(notifier.token, isNull);
        expect(notifier.currentUser, isNull);
        expect(await storage.getToken(), isNull);
        expect(await storage.getUser(), isNull);
        notifier.dispose();
      },
    );

    test('checkAuthStatus without a saved session enters Guest', () async {
      FlutterSecureStorage.setMockInitialValues({});
      final storage = AuthStorage();
      final notifier = AuthNotifier(storage: storage);

      await notifier.checkAuthStatus();

      expect(notifier.status, AuthStatus.guest);
      expect(notifier.isGuest, isTrue);
      expect(notifier.isAuthenticated, isFalse);
      expect(notifier.token, isNull);
      expect(notifier.currentUser, isNull);
      expect(await storage.getToken(), isNull);
      notifier.dispose();
    });

    test('cancelling Google sign-in leaves the user in Guest state', () async {
      FlutterSecureStorage.setMockInitialValues({});
      final notifier = AuthNotifier(storage: AuthStorage());

      final succeeded = await notifier.loginWithGoogle(
        googleSignInService: _CancelledGoogleSignIn(),
      );

      expect(succeeded, isFalse);
      expect(notifier.status, AuthStatus.guest);
      expect(notifier.isGuest, isTrue);
      expect(notifier.token, isNull);
      notifier.dispose();
    });

    test('handleSessionExpired clears credentials and enters Guest', () async {
      FlutterSecureStorage.setMockInitialValues({
        'auth_token': 'sample_token',
        'auth_user': jsonEncode({'username': 'testuser', 'role': 'USER'}),
      });

      final storage = AuthStorage();
      final notifier = AuthNotifier(storage: storage);

      // Verify initial storage has token
      expect(await storage.getToken(), equals('sample_token'));

      // Call handleSessionExpired
      await notifier.handleSessionExpired();

      // Verify token and user are cleared
      expect(notifier.token, isNull);
      expect(notifier.currentUser, isNull);
      expect(notifier.status, equals(AuthStatus.guest));
      expect(notifier.isGuest, isTrue);
      expect(notifier.isAuthenticated, isFalse);
      expect(await storage.getToken(), isNull);
    });

    test('checkAuthStatus with valid token and /api/auth/me 200 updates profile and stays authenticated', () async {
      final validToken = _createMockJwt(
        expSeconds:
            DateTime.now()
                .add(const Duration(hours: 2))
                .millisecondsSinceEpoch ~/
            1000,
      );

      FlutterSecureStorage.setMockInitialValues({
        'auth_token': validToken,
        'auth_user': jsonEncode({
          'username': 'olduser',
          'fullName': 'Old Name',
        }),
      });

      final mockClient = MockClient((request) async {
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

      final storage = AuthStorage();
      final repository = AuthRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final notifier = AuthNotifier(repository: repository, storage: storage);

      await notifier.checkAuthStatus();

      expect(notifier.status, equals(AuthStatus.authenticated));
      expect(notifier.isAuthenticated, isTrue);
      expect(notifier.token, equals(validToken));
      expect(notifier.currentUser?['fullName'], equals('Test Verified'));
      expect(notifier.currentUser?['username'], equals('testuser'));
    });

    test('checkAuthStatus with valid token and /api/auth/me 401 clears storage and marks unauthenticated', () async {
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

      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Invalid token signature'}),
          401,
          headers: {'content-type': 'application/json'},
        );
      });

      final storage = AuthStorage();
      final repository = AuthRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final notifier = AuthNotifier(repository: repository, storage: storage);

      await notifier.checkAuthStatus();

      expect(notifier.status, equals(AuthStatus.guest));
      expect(notifier.isGuest, isTrue);
      expect(notifier.isAuthenticated, isFalse);
      expect(notifier.token, isNull);
      expect(notifier.currentUser, isNull);
      expect(await storage.getToken(), isNull);
    });

    test('checkAuthStatus with valid token and server 500 preserves cached session', () async {
      final validToken = _createMockJwt(
        expSeconds:
            DateTime.now()
                .add(const Duration(hours: 2))
                .millisecondsSinceEpoch ~/
            1000,
      );

      FlutterSecureStorage.setMockInitialValues({
        'auth_token': validToken,
        'auth_user': jsonEncode({
          'username': 'testuser',
          'fullName': 'Cached Name',
        }),
      });

      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Internal Server Error'}),
          500,
          headers: {'content-type': 'application/json'},
        );
      });

      final storage = AuthStorage();
      final repository = AuthRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final notifier = AuthNotifier(repository: repository, storage: storage);

      await notifier.checkAuthStatus();

      expect(notifier.status, equals(AuthStatus.authenticated));
      expect(notifier.isAuthenticated, isTrue);
      expect(notifier.token, equals(validToken));
      expect(notifier.currentUser?['fullName'], equals('Cached Name'));
      expect(await storage.getToken(), equals(validToken));
    });

    test('checkAuthStatus with locally expired token purges storage without calling backend', () async {
      final expiredToken = _createMockJwt(expSeconds: 1000);
      bool backendCalled = false;

      FlutterSecureStorage.setMockInitialValues({
        'auth_token': expiredToken,
        'auth_user': jsonEncode({'username': 'testuser'}),
      });

      final mockClient = MockClient((request) async {
        backendCalled = true;
        return http.Response('{}', 200);
      });

      final storage = AuthStorage();
      final repository = AuthRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final notifier = AuthNotifier(repository: repository, storage: storage);

      await notifier.checkAuthStatus();

      expect(backendCalled, isFalse);
      expect(notifier.status, equals(AuthStatus.guest));
      expect(notifier.isGuest, isTrue);
      expect(notifier.isAuthenticated, isFalse);
      expect(notifier.token, isNull);
      expect(await storage.getToken(), isNull);
    });

    test(
      'logout unregisters push before clearing local account state',
      () async {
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
      },
    );
  });
}
