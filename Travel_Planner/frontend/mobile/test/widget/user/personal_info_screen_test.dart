import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/profile/data/profile_repository.dart';
import 'package:mobile/features/profile/presentation/screens/personal_info_screen.dart';

class _Session extends AuthNotifier {
  Map<String, dynamic>? updated;
  @override
  String? get token => 'test-session';
  @override
  Future<void> updateCurrentUser(Map<String, dynamic> user) async {
    updated = user;
  }
}

void main() {
  late _Session auth;
  late List<http.Request> requests;
  late int loadStatus;
  late int saveStatus;
  final initial = {
    'userId': 1,
    'username': 'traveller',
    'fullName': 'Người du lịch',
    'handle': 'traveller',
    'email': 'traveller@example.invalid',
    'avatar': '',
    'phone': '0900000000',
    'address': 'Hà Nội',
    'bio': 'Thích đi bộ',
    'role': 'USER',
    'status': 'ACTIVE',
    'createdAt': '2026-01-01T08:00:00',
  };
  setUp(() {
    auth = _Session();
    requests = [];
    loadStatus = 200;
    saveStatus = 200;
  });
  tearDown(() => auth.dispose());

  Future<void> open(
    WidgetTester tester, {
    Size size = const Size(440, 1600),
    Map<String, dynamic> profileOverrides = const {},
  }) async {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = MockClient((request) async {
      requests.add(request);
      expect(request.headers['Authorization'], 'Bearer test-session');
      final status = request.method == 'GET' ? loadStatus : saveStatus;
      final Object body = status != 200
          ? {'message': 'Không thể cập nhật hồ sơ'}
          : request.method == 'GET'
          ? {...initial, ...profileOverrides}
          : {...initial, ...jsonDecode(request.body) as Map};
      return http.Response(
        jsonEncode(body),
        status,
        headers: {'content-type': 'application/json; charset=utf-8'},
      );
    });
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.lightTheme,
        home: PersonalInfoScreen(
          authNotifier: auth,
          repository: ProfileRepository(apiClient: ApiClient(client: client)),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> edit(WidgetTester tester) async {
    await tester.ensureVisible(find.text('Chỉnh sửa'));
    await tester.tap(find.text('Chỉnh sửa'));
    await tester.pumpAndSettle();
  }

  Future<void> save(WidgetTester tester) async {
    await tester.ensureVisible(find.text('Lưu thay đổi'));
    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pumpAndSettle();
  }

  for (final width in [320.0, 360.0, 440.0]) {
    testWidgets('TC-UI-USER-01: long account values wrap at phone width $width', (
      tester,
    ) async {
      const email = 'traveller.with.a.very.long.email.address@example.invalid';
      const role = 'A long account role returned by the server';
      await open(
        tester,
        size: Size(width, 800),
        profileOverrides: {'email': email, 'role': role},
      );
      await tester.ensureVisible(find.text(email));
      await tester.pumpAndSettle();
      final emailRect = tester.getRect(find.text(email));
      expect(emailRect.left, greaterThanOrEqualTo(0));
      expect(emailRect.right, lessThanOrEqualTo(width));
      expect(emailRect.height, greaterThan(20));
      expect(find.text(role), findsOneWidget);
      await tester.ensureVisible(find.text('Thiết bị & phiên đăng nhập'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(requests.where((r) => r.method == 'PUT'), isEmpty);
    });
  }

  testWidgets(
    'TC-UI-USER-02: profile is read only until explicit edit; account values are formatted',
    (tester) async {
      await open(tester);
      expect(
        tester.widget<TextFormField>(find.byType(TextFormField).first).enabled,
        isFalse,
      );
      expect(find.text('Người dùng'), findsOneWidget);
      expect(find.text('Đang hoạt động'), findsOneWidget);
      expect(find.text('01/01/2026'), findsOneWidget);
      await edit(tester);
      expect(
        tester.widget<TextFormField>(find.byType(TextFormField).first).enabled,
        isTrue,
      );
      expect(find.text('Lưu thay đổi'), findsOneWidget);
      expect(requests.where((r) => r.method == 'PUT'), isEmpty);
    },
  );

  testWidgets(
    'TC-UI-USER-03: saving trims and normalizes handle, updates session and returns to read only',
    (tester) async {
      await open(tester);
      await edit(tester);
      await tester.enterText(find.byType(TextFormField).at(0), '  Người mới  ');
      await tester.enterText(find.byType(TextFormField).at(1), ' @New.Handle ');
      await save(tester);
      final sent = requests.singleWhere((r) => r.method == 'PUT');
      expect(jsonDecode(sent.body), {
        'fullName': 'Người mới',
        'handle': 'new.handle',
        'avatar': '',
        'phone': '0900000000',
        'address': 'Hà Nội',
        'bio': 'Thích đi bộ',
      });
      expect(auth.updated?['fullName'], 'Người mới');
      expect(auth.updated?['handle'], 'new.handle');
      expect(
        tester.widget<TextFormField>(find.byType(TextFormField).first).enabled,
        isFalse,
      );
      expect(find.text('Chỉnh sửa'), findsOneWidget);
    },
  );

  for (final invalid in ['', 'ab', 'invalid handle']) {
    testWidgets(
      'TC-UI-USER-04: invalid ${invalid.isEmpty ? 'full name' : 'handle $invalid'} never updates database',
      (tester) async {
        await open(tester);
        await edit(tester);
        await tester.enterText(
          find.byType(TextFormField).at(invalid.isEmpty ? 0 : 1),
          invalid,
        );
        await save(tester);
        expect(
          find.text(
            invalid.isEmpty
                ? 'Họ và tên không được để trống'
                : invalid == 'ab'
                ? 'Handle phải từ 3 đến 30 ký tự'
                : 'Chỉ chấp nhận chữ thường, số, dấu chấm và gạch dưới',
          ),
          findsOneWidget,
        );
        expect(requests.where((r) => r.method == 'PUT'), isEmpty);
        expect(auth.updated, isNull);
      },
    );
  }

  testWidgets(
    'TC-UI-USER-05: server failure retains editing state and never changes session',
    (tester) async {
      saveStatus = 409;
      await open(tester);
      await edit(tester);
      await tester.enterText(find.byType(TextFormField).first, 'Tên mới');
      await save(tester);
      expect(find.text('Lưu thay đổi'), findsOneWidget);
      expect(
        tester
            .widget<TextFormField>(find.byType(TextFormField).first)
            .controller!
            .text,
        'Tên mới',
      );
      expect(auth.updated, isNull);
      expect(requests.where((r) => r.method == 'PUT'), hasLength(1));
    },
  );

  testWidgets('TC-UI-USER-06: load error retries the profile endpoint without saving', (
    tester,
  ) async {
    loadStatus = 503;
    await open(tester);
    expect(find.text('Không thể tải hồ sơ. Vui lòng thử lại.'), findsOneWidget);
    loadStatus = 200;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Chỉnh sửa'), findsOneWidget);
    expect(requests.where((r) => r.method == 'GET'), hasLength(2));
    expect(requests.where((r) => r.method == 'PUT'), isEmpty);
  });
}
