import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/features/itinerary_categories/data/itinerary_category_admin_repository.dart';
import 'package:travel_planner_web/features/itinerary_categories/presentation/widgets/category_icon_picker.dart';
import 'package:travel_planner_web/features/itinerary_categories/presentation/screens/admin_itinerary_categories_screen.dart';
import 'package:travel_planner_web/features/auth/data/auth_repository.dart';
import 'package:travel_planner_web/features/auth/data/auth_storage.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/shared/widgets/admin_data_table.dart';

Future<AuthNotifier> _adminNotifier(MockClient client) async {
  SharedPreferences.setMockInitialValues({});
  final storage = AuthStorage();
  final expiry = DateTime.now().millisecondsSinceEpoch ~/ 1000 + 3600;
  String encode(Map<String, dynamic> value) =>
      base64Url.encode(utf8.encode(jsonEncode(value))).replaceAll('=', '');
  final token =
      '${encode({'alg': 'HS256', 'typ': 'JWT'})}.'
      '${encode({'sub': 'admin', 'role': 'ADMIN', 'exp': expiry})}.sig';
  await storage.saveToken(token);
  await storage.saveUser({'userId': 1, 'username': 'admin', 'role': 'ADMIN'});
  final notifier = AuthNotifier(
    storage: storage,
    repository: AuthRepository(apiClient: ApiClient(client: client)),
  );
  await notifier.checkAuthStatus();
  return notifier;
}

void main() {
  group('CategoryIconPicker', () {
    testWidgets('groups options and notifies selection changes', (
      tester,
    ) async {
      String? selected;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: CategoryIconPicker(
                selectedCode: 'category',
                onChanged: (code) => selected = code,
              ),
            ),
          ),
        ),
      );

      expect(find.text('Ẩm thực'), findsWidgets);
      expect(find.text('Thiên nhiên'), findsOneWidget);
      await tester.tap(
        find.byKey(const ValueKey('category-icon-option-mountain')),
      );
      expect(selected, 'mountain');
    });
  });

  testWidgets('Admin creates and updates a category with selected icon codes', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1440, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final requests = <http.Request>[];
    Map<String, dynamic>? savedCategory;
    final client = MockClient((request) async {
      requests.add(request);
      if (request.url.path == '/api/auth/me') {
        return http.Response(
          jsonEncode({'userId': 1, 'username': 'admin', 'role': 'ADMIN'}),
          200,
        );
      }
      if (request.url.path == '/api/itinerary-categories/admin') {
        return http.Response(
          jsonEncode({
            'content': savedCategory == null ? [] : [savedCategory],
            'totalPages': 1,
            'totalElements': savedCategory == null ? 0 : 1,
          }),
          200,
        );
      }
      if (request.url.path == '/api/itinerary-categories' &&
          request.method == 'POST') {
        savedCategory = Map<String, dynamic>.from(
          jsonDecode(request.body) as Map,
        )..addAll({'categoryId': 1, 'active': true, 'itineraryCount': 0});
        return http.Response(jsonEncode(savedCategory), 201);
      }
      if (request.url.path == '/api/itinerary-categories/1' &&
          request.method == 'PUT') {
        savedCategory = Map<String, dynamic>.from(
          jsonDecode(request.body) as Map,
        )..addAll({'categoryId': 1, 'active': true, 'itineraryCount': 0});
        return http.Response(jsonEncode(savedCategory), 200);
      }
      return http.Response('Not found', 404);
    });
    final authNotifier = await _adminNotifier(client);
    final repository = ItineraryCategoryAdminRepository(
      apiClient: ApiClient(client: client),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AdminItineraryCategoriesScreen(
            authNotifier: authNotifier,
            repository: repository,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('Thêm danh mục'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, 'Food');
    await tester.tap(
      find.byKey(const ValueKey('category-icon-option-mountain')),
    );
    await tester.tap(find.text('Lưu'));
    await tester.pumpAndSettle();
    expect(
      jsonDecode(
        requests
            .firstWhere(
              (r) =>
                  r.method == 'POST' &&
                  r.url.path == '/api/itinerary-categories',
            )
            .body,
      )['iconCode'],
      'mountain',
    );
    expect(
      tester.getSize(find.byType(AdminDataTable)).width,
      closeTo(1392, 1),
      reason:
          'The table card should fill the width inside its 24px page gutters.',
    );

    await tester.tap(find.byTooltip('Chỉnh sửa'));
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('category-icon-option-restaurant')),
    );
    await tester.tap(find.text('Lưu'));
    await tester.pumpAndSettle();
    expect(
      jsonDecode(
        requests.firstWhere((r) => r.method == 'PUT').body,
      )['iconCode'],
      'restaurant',
    );
    expect(find.text('restaurant'), findsOneWidget);

    tester.view.physicalSize = const Size(850, 1000);
    await tester.pumpAndSettle();
    expect(tester.getSize(find.byType(AdminDataTable)).width, closeTo(802, 1));
    expect(
      find.byWidgetPredicate(
        (widget) =>
            widget is SingleChildScrollView &&
            widget.scrollDirection == Axis.horizontal,
      ),
      findsWidgets,
      reason: 'Narrow layouts should retain horizontal table scrolling.',
    );
    expect(tester.takeException(), isNull);
  });

  group('ItineraryCategoryAdminRepository icon payload', () {
    test('includes iconCode in create and update requests', () async {
      final requests = <http.Request>[];
      final client = MockClient((request) async {
        requests.add(request);
        return http.Response('{}', 200);
      });
      final repository = ItineraryCategoryAdminRepository(
        apiClient: ApiClient(client: client),
      );

      await repository.save('test-token', name: 'Food', iconCode: 'restaurant');
      await repository.save(
        'test-token',
        id: 8,
        name: 'Outdoors',
        iconCode: 'mountain',
      );

      expect(jsonDecode(requests[0].body)['iconCode'], 'restaurant');
      expect(jsonDecode(requests[1].body)['iconCode'], 'mountain');
      expect(requests[0].method, 'POST');
      expect(requests[1].method, 'PUT');
    });
  });
}
