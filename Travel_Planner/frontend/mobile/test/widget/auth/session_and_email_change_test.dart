import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/auth/data/auth_repository.dart';
import 'package:mobile/features/auth/data/auth_storage.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/auth/presentation/screens/change_email_screen.dart';
import 'package:mobile/features/auth/presentation/screens/device_sessions_screen.dart';

String _createMockJwt() {
  final exp = DateTime.now().millisecondsSinceEpoch ~/ 1000 + 3600;
  final header = base64Url
      .encode(utf8.encode(jsonEncode({'alg': 'HS256', 'typ': 'JWT'})))
      .replaceAll('=', '');
  final payload = base64Url
      .encode(utf8.encode(jsonEncode({'sub': 'testuser', 'exp': exp})))
      .replaceAll('=', '');
  return '$header.$payload.signature';
}

class MockAuthRepository extends AuthRepository {
  bool logoutCalled = false;
  bool revokeSessionCalled = false;
  String? revokedSessionId;
  bool revokeOtherSessionsCalled = false;
  bool requestEmailChangeCalled = false;
  bool verifyEmailChangeCalled = false;
  String? requestedNewEmail;
  String? verifiedOtp;

  @override
  Future<Map<String, dynamic>> getCurrentUser(String token) async {
    return {
      'userId': 1,
      'username': 'testuser',
      'email': 'old@example.com',
      'role': 'USER',
      'emailVerified': true,
    };
  }

  List<Map<String, dynamic>> mockSessions = [
    {
      'sessionId': 'session-1',
      'deviceInfo': 'Pixel 8 Pro (Android)',
      'ipAddress': '192.168.1.10',
      'status': 'ACTIVE',
      'createdAt': '2026-11-18T00:00:00Z',
      'lastActiveAt': '2026-11-18T01:00:00Z',
      'isCurrentSession': true,
    },
    {
      'sessionId': 'session-2',
      'deviceInfo': 'Chrome on Windows',
      'ipAddress': '192.168.1.20',
      'status': 'ACTIVE',
      'createdAt': '2026-11-17T12:00:00Z',
      'lastActiveAt': '2026-11-17T15:00:00Z',
      'isCurrentSession': false,
    },
  ];

  @override
  Future<void> logout(String token) async {
    logoutCalled = true;
  }

  @override
  Future<List<Map<String, dynamic>>> getSessions(String token) async {
    return mockSessions;
  }

  @override
  Future<void> revokeSession({
    required String token,
    required String sessionId,
  }) async {
    revokeSessionCalled = true;
    revokedSessionId = sessionId;
  }

  @override
  Future<int> revokeOtherSessions(String token) async {
    revokeOtherSessionsCalled = true;
    return 1;
  }

  @override
  Future<Map<String, dynamic>> requestEmailChange({
    required String token,
    required String newEmail,
    String? password,
  }) async {
    requestEmailChangeCalled = true;
    requestedNewEmail = newEmail;
    return {
      'message': 'Mã xác thực đã được gửi đến địa chỉ email mới.',
      'newEmail': newEmail,
    };
  }

  @override
  Future<Map<String, dynamic>> verifyEmailChange({
    required String token,
    required String newEmail,
    required String otp,
  }) async {
    verifyEmailChangeCalled = true;
    verifiedOtp = otp;
    return {'message': 'Đổi địa chỉ email thành công.', 'newEmail': newEmail};
  }
}

class MockAuthStorage extends AuthStorage {
  String? token;
  Map<String, dynamic>? user;

  @override
  Future<String?> getToken() async => token;

  @override
  Future<void> saveToken(String t) async {
    token = t;
  }

  @override
  Future<Map<String, dynamic>?> getUser() async => user;

  @override
  Future<void> saveUser(Map<String, dynamic> u) async {
    user = u;
  }

  @override
  Future<void> clear() async {
    token = null;
    user = null;
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('Session & Device Management Mobile Tests', () {
    late MockAuthRepository mockRepository;
    late MockAuthStorage mockStorage;
    late AuthNotifier authNotifier;
    late String testJwt;

    setUp(() {
      testJwt = _createMockJwt();
      mockRepository = MockAuthRepository();
      mockStorage = MockAuthStorage();
      mockStorage.token = testJwt;
      mockStorage.user = {
        'userId': 1,
        'username': 'testuser',
        'email': 'old@example.com',
        'role': 'USER',
        'emailVerified': true,
      };
      authNotifier = AuthNotifier(
        repository: mockRepository,
        storage: mockStorage,
      );
    });

    testWidgets(
      'TC-UI-AUTH-32: Màn hình phiên thiết bị — render danh sách rồi thu hồi từng thiết bị và thu hồi tất cả → dialog xác nhận hiển thị và API được gọi đúng tham số',
      (tester) async {
        await tester.pumpWidget(
          MaterialApp(home: DeviceSessionsScreen(authNotifier: authNotifier)),
        );

        // Bước 1: đang tải thì bơm tới khi danh sách phiên hiển thị
        await tester.pumpAndSettle();

        expect(find.text('Pixel 8 Pro (Android)'), findsOneWidget);
        expect(find.text('Chrome on Windows'), findsOneWidget);
        expect(find.text('Thiết bị này'), findsOneWidget);
        expect(find.text('Đăng xuất thiết bị này'), findsOneWidget);
        expect(find.text('Đăng xuất tất cả thiết bị khác'), findsOneWidget);

        // Bước 2: thu hồi một thiết bị → hỏi xác nhận rồi gọi revokeSession
        await tester.tap(find.text('Đăng xuất thiết bị này'));
        await tester.pumpAndSettle();

        expect(find.text('Đăng xuất thiết bị'), findsOneWidget);
        expect(
          find.text(
            'Bạn có chắc chắn muốn đăng xuất khỏi thiết bị "Chrome on Windows"?',
          ),
          findsOneWidget,
        );

        await tester.tap(find.widgetWithText(FilledButton, 'Đăng xuất'));
        await tester.pumpAndSettle();

        expect(mockRepository.revokeSessionCalled, isTrue);
        expect(mockRepository.revokedSessionId, equals('session-2'));

        // Bước 3: thu hồi mọi thiết bị khác → hỏi xác nhận rồi gọi revokeOtherSessions
        await tester.tap(find.text('Đăng xuất tất cả thiết bị khác'));
        await tester.pumpAndSettle();

        expect(find.text('Đăng xuất tất cả thiết bị khác'), findsWidgets);

        await tester.tap(find.widgetWithText(FilledButton, 'Đăng xuất tất cả'));
        await tester.pumpAndSettle();

        expect(mockRepository.revokeOtherSessionsCalled, isTrue);
      },
    );

    test('TC-UI-AUTH-33: AuthNotifier logout gọi endpoint phía server trước khi xóa storage cục bộ', () async {
      await authNotifier.checkAuthStatus();
      expect(authNotifier.token, equals(testJwt));

      await authNotifier.logout();

      expect(mockRepository.logoutCalled, isTrue);
      expect(authNotifier.token, isNull);
      expect(authNotifier.isAuthenticated, isFalse);
    });
  });

  group('Email Change Mobile Tests', () {
    late MockAuthRepository mockRepository;
    late MockAuthStorage mockStorage;
    late AuthNotifier authNotifier;
    late String testJwt;

    setUp(() {
      testJwt = _createMockJwt();
      mockRepository = MockAuthRepository();
      mockStorage = MockAuthStorage();
      mockStorage.token = testJwt;
      mockStorage.user = {
        'userId': 1,
        'username': 'testuser',
        'email': 'old@example.com',
        'role': 'USER',
        'emailVerified': true,
      };
      authNotifier = AuthNotifier(
        repository: mockRepository,
        storage: mockStorage,
      );
    });

    testWidgets(
      'TC-UI-AUTH-34: Đổi email hai bước — bỏ trống rồi nhập hợp lệ ở Bước 1, dán OTP ở Bước 2 → validate chặn dữ liệu trống, đổi email thành công và cập nhật currentUser',
      (tester) async {
        await tester.pumpWidget(
          MaterialApp(home: ChangeEmailScreen(authNotifier: authNotifier)),
        );
        await tester.pumpAndSettle();

        // Bước 1: Bước 1 render đủ hai trường mật khẩu hiện tại và email mới
        expect(find.text('Mật khẩu hiện tại *'), findsOneWidget);
        expect(find.text('Địa chỉ email mới *'), findsOneWidget);

        // Bước 2: gửi khi còn trống → hiện message validate, vẫn ở Bước 1
        await tester.tap(find.text('Tiếp tục'));
        await tester.pumpAndSettle();

        expect(find.text('Vui lòng nhập mật khẩu hiện tại'), findsOneWidget);
        expect(find.text('Email mới không được để trống'), findsOneWidget);

        // Bước 3: nhập dữ liệu hợp lệ → gọi requestEmailChange và sang Bước 2
        await tester.enterText(
          find.byType(TextFormField).first,
          'Password123!',
        );
        await tester.enterText(
          find.byType(TextFormField).last,
          'newemail@example.com',
        );
        await tester.tap(find.text('Tiếp tục'));
        await tester.pumpAndSettle();

        expect(mockRepository.requestEmailChangeCalled, isTrue);
        expect(
          mockRepository.requestedNewEmail,
          equals('newemail@example.com'),
        );

        expect(find.text('newemail@example.com'), findsOneWidget);
        expect(find.text('Xác nhận đổi email'), findsOneWidget);

        // Bước 4: nhập đủ 6 số OTP → tự submit, verifyEmailChange và cập nhật email
        final otpFields = find.byType(TextField);
        expect(otpFields, findsNWidgets(6));
        for (int i = 0; i < 6; i++) {
          await tester.enterText(otpFields.at(i), '${i + 1}');
        }
        await tester.pumpAndSettle();

        expect(mockRepository.verifyEmailChangeCalled, isTrue);
        expect(mockRepository.verifiedOtp, equals('123456'));
        expect(
          authNotifier.currentUser?['email'],
          equals('newemail@example.com'),
        );
      },
    );
  });
}
