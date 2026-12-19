import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/explore/data/models/creator_summary.dart';
import 'package:mobile/features/itinerary/data/itinerary_crud_repository.dart';
import 'package:mobile/features/itinerary/data/models/activity_detail.dart';
import 'package:mobile/features/itinerary/data/models/create_activity_request.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_day_detail.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_detail.dart';
import 'package:mobile/features/itinerary/data/models/reorder_activity_item.dart';
import 'package:mobile/features/itinerary/data/models/update_activity_request.dart';
import 'package:mobile/features/itinerary/presentation/itinerary_detail_notifier.dart';
import 'package:mobile/features/itinerary/presentation/screens/itinerary_detail_screen.dart';
import 'package:mobile/features/itinerary/presentation/widgets/activity_form_dialog.dart';
import 'package:mobile/features/itinerary/presentation/widgets/activity_visit_swipe_action.dart';
import 'package:mobile/features/itinerary/presentation/widgets/delete_activity_dialog.dart';
import 'package:mobile/features/itinerary/presentation/widgets/reorder_activities_dialog.dart';
import 'package:mobile/features/itinerary/presentation/widgets/itinerary_day_card.dart';

class MockAuthNotifier extends AuthNotifier {
  final Map<String, dynamic>? _user;
  final String? _token;

  MockAuthNotifier({
    Map<String, dynamic>? user,
    String? token,
    Map<String, dynamic>? mockUser,
    String? mockToken,
  }) : _user = user ?? mockUser,
       _token = token ?? mockToken;

  @override
  Map<String, dynamic>? get currentUser => _user;

  @override
  String? get token => _token;

  @override
  bool get isAuthenticated => _token != null;
}

class FakeItineraryDetailNotifier extends ItineraryDetailNotifier {
  ItineraryDetail? _detail;

  FakeItineraryDetailNotifier({
    required super.itineraryId,
    ItineraryDetail? presetDetail,
    ItineraryDetail? detail,
  }) : _detail = presetDetail ?? detail;

  void updateDetail(ItineraryDetail newDetail) {
    _detail = newDetail;
    itineraryDetail = newDetail;
    notifyListeners();
  }

  @override
  Future<void> loadDetail({String? token}) async {
    itineraryDetail = _detail;
    isLoading = false;
    errorMessage = null;
    notifyListeners();
  }
}

void main() {
    test(
    'TC-UI-ITN-89: [checkpoint] Request serialization ma trận - gom 2 ca (89,94)',
    () async {
    // TC-UI-ITN-89: Request serialization ma trận
    await (() async {
    // bước 1 (ca 89): đủ field + format giờ
    final full = CreateActivityRequest(
      name: 'Ăn sáng bánh mì chảo',
      description: 'Quán Cô Năm',
      destinationId: 5,
      startTime: '07:30',
      endTime: '08:30:00',
      cost: 45000.0,
    );
    final json = full.toJson();
    expect(json['name'], equals('Ăn sáng bánh mì chảo'), reason: 'TC-UI-ITN-89 bước 1');
    expect(json['description'], equals('Quán Cô Năm'));
    expect(json['destinationId'], equals(5));
    expect(json['startTime'], equals('07:30:00'));
    expect(json['endTime'], equals('08:30:00'));
    expect(json['cost'], equals(45000.0));

    // bước 2 (ca 90): optional null/blank bị bỏ
    final minimal = CreateActivityRequest(name: 'Dạo quanh bờ hồ').toJson();
    expect(minimal['name'], equals('Dạo quanh bờ hồ'), reason: 'TC-UI-ITN-89 bước 2');
    expect(minimal.containsKey('description'), isFalse);
    expect(minimal.containsKey('destinationId'), isFalse);
    expect(minimal.containsKey('startTime'), isFalse);
    expect(minimal.containsKey('endTime'), isFalse);
    expect(minimal.containsKey('cost'), isFalse);

    // bước 3 (ca 91): imageUrl tùy chọn khi create, luôn có khi update
    const url = 'https://res.cloudinary.com/demo/image/upload/activity.jpg';
    final createJson = CreateActivityRequest(name: 'Tham quan', imageUrl: url).toJson();
    expect(createJson['imageUrl'], url, reason: 'TC-UI-ITN-89 bước 3');
    final keepImageJson = UpdateActivityRequest(name: 'Sửa tên').toJson();
    expect(keepImageJson.containsKey('imageUrl'), isTrue);
    expect(keepImageJson['imageUrl'], isNull);
    final clearImageJson = UpdateActivityRequest(name: 'Sửa tên', imageUrl: '').toJson();
    expect(clearImageJson['imageUrl'], '');

    // bước 4 (ca 92): field bị xóa giữ null, cost 0 giữ nguyên
    final update = UpdateActivityRequest(
      name: 'Tên hoạt động cập nhật',
      description: '',
      destinationId: null,
      startTime: null,
      endTime: null,
      cost: 0.0,
    ).toJson();
    expect(update['name'], equals('Tên hoạt động cập nhật'), reason: 'TC-UI-ITN-89 bước 4');
    expect(update['description'], isNull);
    expect(update['destinationId'], isNull);
    expect(update['startTime'], isNull);
    expect(update['endTime'], isNull);
    expect(update['cost'], equals(0.0));

    // bước 5 (ca 93): reorder item
    const item = ReorderActivityItem(activityId: 12, displayOrder: 2);
    final itemJson = item.toJson();
    expect(itemJson['activityId'], equals(12), reason: 'TC-UI-ITN-89 bước 5');
    expect(itemJson['displayOrder'], equals(2));
  })();
    // TC-UI-ITN-94: ItineraryCrudRepository activity CRUD
    await (() async {
    Future<http.Request> runCapture(String path, String method, Future<void> Function(ItineraryCrudRepository repo) action, http.Response Function(http.Request req) respond) async {
      late http.Request captured;
      final client = MockClient((request) async {
        captured = request;
        if (request.method == method && request.url.path == path) return respond(request);
        return http.Response('Not Found', 404);
      });
      final repository = ItineraryCrudRepository(apiClient: ApiClient(client: client));
      await action(repository);
      return captured;
    }

    // bước 1 (ca 94): add
    late ActivityDetail added;
    final addReq = await runCapture(
      '/api/itineraries/10/days/20/activities',
      'POST',
      (repo) async {
        added = await repo.addActivity(
          10, 20,
          const CreateActivityRequest(name: 'Cà phê sáng', description: 'View thung lũng', startTime: '08:00', endTime: '09:30', cost: 60000.0),
          token: 'test_token',
        );
      },
      (req) => http.Response(
        jsonEncode({'activityId': 101, 'name': 'Cà phê sáng', 'description': 'View thung lũng', 'startTime': '08:00:00', 'endTime': '09:30:00', 'cost': 60000.0, 'displayOrder': 1}),
        201,
        headers: {'content-type': 'application/json; charset=utf-8'},
      ),
    );
    expect(addReq.method, equals('POST'), reason: 'TC-UI-ITN-94 bước 1');
    expect(addReq.url.path, equals('/api/itineraries/10/days/20/activities'));
    expect(addReq.headers['Authorization'], equals('Bearer test_token'));
    expect(added.activityId, equals(101));
    expect(added.name, equals('Cà phê sáng'));
    expect(added.displayOrder, equals(1));

    // bước 2 (ca 95): update
    late ActivityDetail updated;
    final updReq = await runCapture(
      '/api/itineraries/10/days/20/activities/101',
      'PUT',
      (repo) async {
        updated = await repo.updateActivity(
          10, 20, 101,
          const UpdateActivityRequest(name: 'Cà phê ngắm hoàng hôn', description: 'Đổi giờ sang chiều', startTime: '16:30', endTime: '18:00', cost: 80000.0),
          token: 'test_token',
        );
      },
      (req) => http.Response(
        jsonEncode({'activityId': 101, 'name': 'Cà phê ngắm hoàng hôn', 'description': 'Đổi giờ sang chiều', 'startTime': '16:30:00', 'endTime': '18:00:00', 'cost': 80000.0, 'displayOrder': 1}),
        200,
        headers: {'content-type': 'application/json; charset=utf-8'},
      ),
    );
    expect(updReq.method, equals('PUT'), reason: 'TC-UI-ITN-94 bước 2');
    expect(updReq.url.path, equals('/api/itineraries/10/days/20/activities/101'));
    expect(updated.name, equals('Cà phê ngắm hoàng hôn'));
    expect(updated.startTime, equals('16:30'));

    // bước 3 (ca 96): delete
    final delReq = await runCapture(
      '/api/itineraries/10/days/20/activities/101',
      'DELETE',
      (repo) => repo.deleteActivity(10, 20, 101, token: 'test_token'),
      (req) => http.Response(jsonEncode({'message': 'Đã xóa hoạt động thành công'}), 200, headers: {'content-type': 'application/json; charset=utf-8'}),
    );
    expect(delReq.method, equals('DELETE'), reason: 'TC-UI-ITN-94 bước 3');
    expect(delReq.url.path, equals('/api/itineraries/10/days/20/activities/101'));

    // bước 4 (ca 97): reorder
    final body = jsonEncode([
      {'activityId': 102, 'name': 'Hoạt động 2 lên 1', 'displayOrder': 1},
      {'activityId': 101, 'name': 'Hoạt động 1 xuống 2', 'displayOrder': 2},
    ]);
    late List<ActivityDetail> reordered;
    final reoReq = await runCapture(
      '/api/itineraries/10/days/20/activities/reorder',
      'PUT',
      (repo) async {
        reordered = await repo.reorderActivities(10, 20, const [
          ReorderActivityItem(activityId: 102, displayOrder: 1),
          ReorderActivityItem(activityId: 101, displayOrder: 2),
        ], token: 'test_token');
      },
      (req) => http.Response(body, 200, headers: {'content-type': 'application/json; charset=utf-8'}),
    );
    expect(reoReq.method, equals('PUT'), reason: 'TC-UI-ITN-94 bước 4');
    expect(reoReq.url.path, equals('/api/itineraries/10/days/20/activities/reorder'));
    expect(reordered.length, equals(2));
    expect(reordered.first.activityId, equals(102));
    expect(reordered.first.displayOrder, equals(1));

    // bước 5 (ca 98): lỗi 400 lan ApiException
    final failClient = MockClient((request) async => http.Response(
      jsonEncode({'message': 'Số lượng hoạt động sắp xếp không khớp'}), 400,
      headers: {'content-type': 'application/json; charset=utf-8'},
    ));
    final failRepo = ItineraryCrudRepository(apiClient: ApiClient(client: failClient));
    expect(
      () => failRepo.reorderActivities(10, 20, const [
        ReorderActivityItem(activityId: 101, displayOrder: 1),
      ], token: 'test_token'),
      throwsA(isA<ApiException>().having((e) => e.message, 'message', contains('Số lượng hoạt động sắp xếp không khớp'))),
      reason: 'TC-UI-ITN-94 bước 5',
    );
  })();
    },
  );group('ActivityFormDialog Widget Tests', () {
    testWidgets('TC-UI-ITN-99: renders ActivityFormDialog for adding an activity', (
      tester,
    ) async {
      final mockClient = MockClient(
        (request) async => http.Response('{}', 200),
      );
      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'test_user'},
        token: 'token123',
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () => showActivityFormDialog(
                context,
                itineraryId: 10,
                dayId: 20,
                dayNumber: 2,
                dayTitle: 'Khám phá Sa Pa',
                authNotifier: authNotifier,
                repository: repository,
              ),
              child: const Text('Open Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open Dialog'));
      await tester.pumpAndSettle();

      expect(find.text('Thêm hoạt động mới'), findsOneWidget);
      expect(find.text('Ngày 2 • Khám phá Sa Pa'), findsOneWidget);
      expect(find.text('Tên hoạt động *'), findsOneWidget);
      expect(find.text('Thời gian thực hiện'), findsOneWidget);
      expect(find.text('Chi phí ước tính (VNĐ)'), findsOneWidget);
      expect(find.text('Thêm hoạt động'), findsOneWidget);
    });

    testWidgets('TC-UI-ITN-100: validates required name field before submitting', (
      tester,
    ) async {
      final mockClient = MockClient(
        (request) async => http.Response('{}', 200),
      );
      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'test_user'},
        token: 'token123',
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () => showActivityFormDialog(
                context,
                itineraryId: 10,
                dayId: 20,
                dayNumber: 1,
                authNotifier: authNotifier,
                repository: repository,
              ),
              child: const Text('Open Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open Dialog'));
      await tester.pumpAndSettle();

      // Tap submit with empty name
      await tester.tap(find.text('Thêm hoạt động'));
      await tester.pumpAndSettle();

      expect(find.text('Vui lòng nhập tên hoạt động'), findsOneWidget);
    });

    testWidgets('TC-UI-ITN-101: submits add activity successfully and pops true', (
      tester,
    ) async {
      bool apiCalled = false;
      final mockClient = MockClient((request) async {
        if (request.method == 'POST' &&
            request.url.path == '/api/itineraries/10/days/20/activities') {
          apiCalled = true;
          return http.Response(
            jsonEncode({
              'activityId': 105,
              'name': 'Check-in Fansipan',
              'displayOrder': 1,
            }),
            201,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        return http.Response('Not Found', 404);
      });

      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'test_user'},
        token: 'token123',
      );

      bool? dialogResult;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () async {
                dialogResult = await showActivityFormDialog(
                  context,
                  itineraryId: 10,
                  dayId: 20,
                  dayNumber: 1,
                  authNotifier: authNotifier,
                  repository: repository,
                );
              },
              child: const Text('Open Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open Dialog'));
      await tester.pumpAndSettle();

      await tester.enterText(
        find.byType(TextFormField).first,
        'Check-in Fansipan',
      );
      await tester.pump();

      await tester.tap(find.text('Thêm hoạt động'));
      await tester.pumpAndSettle();

      expect(apiCalled, isTrue);
      expect(dialogResult, isTrue);
      expect(find.byType(Dialog), findsNothing);
    });

    testWidgets('TC-UI-ITN-102: renders ActivityFormDialog for editing prefilled values', (
      tester,
    ) async {
      final mockClient = MockClient(
        (request) async => http.Response('{}', 200),
      );
      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'test_user'},
        token: 'token123',
      );

      const existingActivity = ActivityDetail(
        activityId: 101,
        name: 'Trekking Bản Cát Cát',
        description: 'Mang theo nước uống',
        startTime: '08:00',
        endTime: '11:30',
        estimatedCost: 150000.0,
        displayOrder: 1,
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () => showActivityFormDialog(
                context,
                itineraryId: 10,
                dayId: 20,
                dayNumber: 2,
                initialActivity: existingActivity,
                authNotifier: authNotifier,
                repository: repository,
              ),
              child: const Text('Open Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open Dialog'));
      await tester.pumpAndSettle();

      expect(find.text('Chỉnh sửa hoạt động'), findsOneWidget);
      expect(find.text('Trekking Bản Cát Cát'), findsOneWidget);
      expect(find.text('Mang theo nước uống'), findsOneWidget);
      expect(find.text('150000'), findsOneWidget);
      expect(find.text('Lưu thay đổi'), findsOneWidget);
    });

    testWidgets(
      'TC-UI-ITN-103: renders modal bottom sheet without overflowing on a small mobile screen (360x640)',
      (tester) async {
        tester.view.physicalSize = const Size(360, 640);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'test_user'},
          token: 'token123',
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () => showActivityFormDialog(
                  context,
                  itineraryId: 10,
                  dayId: 20,
                  dayNumber: 1,
                  authNotifier: authNotifier,
                  repository: repository,
                ),
                child: const Text('Open Sheet'),
              ),
            ),
          ),
        );

        await tester.tap(find.text('Open Sheet'));
        await tester.pumpAndSettle();

        expect(find.text('Thêm hoạt động mới'), findsOneWidget);
        expect(find.byType(ActivityFormBottomSheet), findsOneWidget);
        expect(find.byIcon(Icons.close), findsOneWidget);
        expect(find.text('Hủy'), findsOneWidget);
        expect(find.text('Thêm hoạt động'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-104: form fields and submit button remain usable when software keyboard opens',
      (tester) async {
        tester.view.physicalSize = const Size(390, 844);
        tester.view.devicePixelRatio = 1.0;
        tester.view.viewInsets = const FakeViewPadding(bottom: 280);
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);
        addTearDown(tester.view.resetViewInsets);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'test_user'},
          token: 'token123',
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () => showActivityFormDialog(
                  context,
                  itineraryId: 10,
                  dayId: 20,
                  dayNumber: 1,
                  authNotifier: authNotifier,
                  repository: repository,
                ),
                child: const Text('Open Sheet'),
              ),
            ),
          ),
        );

        await tester.tap(find.text('Open Sheet'));
        await tester.pumpAndSettle();

        // Title and input remain accessible
        expect(find.text('Thêm hoạt động mới'), findsOneWidget);
        final nameField = find.widgetWithText(TextFormField, 'Tên hoạt động *');
        expect(nameField, findsOneWidget);

        await tester.enterText(nameField, 'Uống cà phê sáng');
        expect(find.text('Uống cà phê sáng'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-105: tapping close icon dismisses modal bottom sheet returning null or false',
      (tester) async {
        bool? sheetResult;
        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'test_user'},
          token: 'token123',
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () async {
                  sheetResult = await showActivityFormDialog(
                    context,
                    itineraryId: 10,
                    dayId: 20,
                    dayNumber: 1,
                    authNotifier: authNotifier,
                    repository: repository,
                  );
                },
                child: const Text('Open Sheet'),
              ),
            ),
          ),
        );

        await tester.tap(find.text('Open Sheet'));
        await tester.pumpAndSettle();

        expect(find.byType(ActivityFormBottomSheet), findsOneWidget);

        await tester.tap(find.byIcon(Icons.close));
        await tester.pumpAndSettle();

        expect(find.byType(ActivityFormBottomSheet), findsNothing);
        expect(sheetResult, isFalse);
      },
    );

    testWidgets(
      'TC-UI-ITN-106: displays error SnackBar and stays on form when API submission fails',
      (tester) async {
        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode({'message': 'Tên hoạt động không hợp lệ'}),
            400,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        });
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'test_user'},
          token: 'token123',
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: Builder(
                builder: (context) => ElevatedButton(
                  onPressed: () => showActivityFormDialog(
                    context,
                    itineraryId: 10,
                    dayId: 20,
                    dayNumber: 1,
                    authNotifier: authNotifier,
                    repository: repository,
                  ),
                  child: const Text('Open Sheet'),
                ),
              ),
            ),
          ),
        );

        await tester.tap(find.text('Open Sheet'));
        await tester.pumpAndSettle();

        await tester.enterText(
          find.widgetWithText(TextFormField, 'Tên hoạt động *'),
          'Hoạt động lỗi',
        );

        await tester.tap(find.widgetWithText(ElevatedButton, 'Thêm hoạt động'));
        await tester.pumpAndSettle();

        // Sheet remains open
        expect(find.byType(ActivityFormBottomSheet), findsOneWidget);
        // Error message shown in SnackBar
        expect(find.text('Tên hoạt động không hợp lệ'), findsOneWidget);
      },
    );
  });

  group('DeleteActivityConfirmationDialog Tests', () {
    testWidgets('TC-UI-ITN-107: shows confirmation dialog and cancels when tapping Hủy', (
      tester,
    ) async {
      bool? result;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () async {
                result = await showDeleteActivityConfirmationDialog(
                  context,
                  activityName: 'Chèo thuyền Kayak',
                );
              },
              child: const Text('Show Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Show Dialog'));
      await tester.pumpAndSettle();

      expect(find.text('Xóa hoạt động'), findsWidgets);
      expect(find.textContaining('Chèo thuyền Kayak'), findsOneWidget);

      await tester.tap(find.text('Hủy'));
      await tester.pumpAndSettle();

      expect(result, isFalse);
    });

    testWidgets('TC-UI-ITN-108: confirms deletion when tapping Xóa hoạt động', (tester) async {
      bool? result;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () async {
                result = await showDeleteActivityConfirmationDialog(
                  context,
                  activityName: 'Chèo thuyền Kayak',
                );
              },
              child: const Text('Show Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Show Dialog'));
      await tester.pumpAndSettle();

      // Find the elevated button that says Xóa hoạt động
      final deleteBtn = find.widgetWithText(ElevatedButton, 'Xóa hoạt động');
      await tester.tap(deleteBtn);
      await tester.pumpAndSettle();

      expect(result, isTrue);
    });
  });

  group('ReorderActivitiesDialog Tests', () {
    testWidgets('TC-UI-ITN-109: renders list of activities and saves reordered list', (
      tester,
    ) async {
      bool reorderApiCalled = false;
      final mockClient = MockClient((request) async {
        if (request.method == 'PUT' &&
            request.url.path ==
                '/api/itineraries/10/days/20/activities/reorder') {
          reorderApiCalled = true;
          return http.Response(
            jsonEncode([
              {'activityId': 102, 'name': 'Hoạt động 2', 'displayOrder': 1},
              {'activityId': 101, 'name': 'Hoạt động 1', 'displayOrder': 2},
            ]),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        return http.Response('Not Found', 404);
      });

      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'test_user'},
        token: 'token123',
      );

      const activities = [
        ActivityDetail(activityId: 101, name: 'Hoạt động 1', displayOrder: 1),
        ActivityDetail(activityId: 102, name: 'Hoạt động 2', displayOrder: 2),
      ];

      bool? dialogResult;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => ElevatedButton(
              onPressed: () async {
                dialogResult = await showReorderActivitiesDialog(
                  context,
                  itineraryId: 10,
                  dayId: 20,
                  dayNumber: 1,
                  activities: activities,
                  authNotifier: authNotifier,
                  repository: repository,
                );
              },
              child: const Text('Open Reorder Dialog'),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open Reorder Dialog'));
      await tester.pumpAndSettle();

      expect(find.text('Sắp xếp hoạt động'), findsOneWidget);
      expect(find.text('Hoạt động 1'), findsOneWidget);
      expect(find.text('Hoạt động 2'), findsOneWidget);

      await tester.tap(find.text('Lưu thứ tự'));
      await tester.pumpAndSettle();

      expect(reorderApiCalled, isTrue);
      expect(dialogResult, isTrue);
    });
  });

  group('ItineraryDetailScreen Activity Management Integration Tests', () {
    final testDetailWithOwner = ItineraryDetail(
      itineraryId: 10,
      title: 'Đà Lạt Mộng Mơ 3N2Đ',
      description: 'Chuyến đi nghỉ dưỡng',
      location: 'Đà Lạt',
      totalDays: 2,
      budget: 3000000.0,
      categoryId: 1,
      categoryName: 'Nghỉ dưỡng',
      visibility: 'PUBLIC',
      status: 'ACTIVE',
      viewCount: 10,
      favoriteCount: 5,
      ratingCount: 3,
      averageRating: 4.8,
      createdAt: DateTime(2026, 10, 20),
      creator: const CreatorSummary(
        userId: 1,
        username: 'traveler_viet',
        fullName: 'Nguyễn Văn Việt',
      ),
      days: [
        ItineraryDayDetail(
          dayId: 21,
          dayNumber: 1,
          title: 'Ngày 1: Check-in & Cà phê',
          date: DateTime(2026, 10, 27),
          activities: [
            const ActivityDetail(
              activityId: 301,
              name: 'Uống cà phê Tùng',
              startTime: '08:00',
              endTime: '09:30',
              estimatedCost: 50000.0,
              displayOrder: 1,
            ),
            const ActivityDetail(
              activityId: 302,
              name: 'Dạo Quảng trường Lâm Viên',
              startTime: '10:00',
              endTime: '11:30',
              estimatedCost: 0.0,
              displayOrder: 2,
            ),
          ],
        ),
        ItineraryDayDetail(
          dayId: 22,
          dayNumber: 2,
          title: 'Ngày 2',
          date: DateTime(2026, 10, 28),
          activities: [],
        ),
      ],
    );

    testWidgets(
      'TC-UI-ITN-110: shows Add Activity, Reorder, and Activity popup menus when viewer is owner',
      (tester) async {
        tester.view.physicalSize = const Size(800, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'traveler_viet'},
          token: 'token_viet',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );

        await tester.pumpAndSettle();

        // Owner should see:
        // In Day 1 (which has 2 activities): "Thêm hoạt động" button and "Sắp xếp" button
        expect(find.text('Thêm hoạt động'), findsWidgets);
        expect(find.text('Sắp xếp'), findsOneWidget);

        // In Day 2 (which has 0 activities): "Thêm hoạt động đầu tiên" button
        expect(find.text('Thêm hoạt động đầu tiên'), findsOneWidget);

        // Activities should render
        expect(find.text('Uống cà phê Tùng'), findsOneWidget);
        expect(find.text('Dạo Quảng trường Lâm Viên'), findsOneWidget);
        expect(find.byType(ActivityVisitSwipeAction), findsNWidgets(2));
      },
    );

    testWidgets(
      'TC-UI-ITN-111: hides Add Activity, Reorder, and Activity popup menus when viewer is NOT owner',
      (tester) async {
        tester.view.physicalSize = const Size(800, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'other_user'},
          token: 'token_other',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );

        await tester.pumpAndSettle();

        // Non-owner should NOT see any Activity CRUD or reorder buttons
        expect(find.text('Thêm hoạt động'), findsNothing);
        expect(find.text('Sắp xếp'), findsNothing);
        expect(find.text('Thêm hoạt động đầu tiên'), findsNothing);
        expect(find.byType(ActivityVisitSwipeAction), findsNothing);

        // But should still view the activities
        expect(find.text('Uống cà phê Tùng'), findsOneWidget);
        expect(find.text('Dạo Quảng trường Lâm Viên'), findsOneWidget);
      },
    );

    testWidgets('TC-UI-ITN-112: deleting an activity calls delete API and reloads detail', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      bool deleteApiCalled = false;
      final mockClient = MockClient((request) async {
        if (request.method == 'DELETE' &&
            request.url.path == '/api/itineraries/10/days/21/activities/301') {
          deleteApiCalled = true;
          return http.Response(
            jsonEncode({'message': 'Đã xóa hoạt động thành công'}),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        return http.Response('Not Found', 404);
      });

      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'traveler_viet'},
        token: 'token_viet',
      );

      final notifier = FakeItineraryDetailNotifier(
        itineraryId: 10,
        presetDetail: testDetailWithOwner,
      );

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryDetailScreen(
            itineraryId: 10,
            initialTab: 1,
            notifier: notifier,
            authNotifier: authNotifier,
            crudRepository: repository,
          ),
        ),
      );

      await tester.pumpAndSettle();

      // Find the popup menu on the activity item
      // Uống cà phê Tùng is the first activity
      final moreButtons = find.byIcon(Icons.more_horiz);
      // Tap on more icon for activity 301
      await tester.tap(moreButtons.at(1));
      await tester.pumpAndSettle();

      expect(find.text('Xóa hoạt động'), findsOneWidget);
      await tester.tap(find.text('Xóa hoạt động'));
      await tester.pumpAndSettle();

      // Confirmation dialog opens
      expect(find.text('Xóa hoạt động'), findsWidgets);
      final confirmDeleteBtn = find.widgetWithText(
        ElevatedButton,
        'Xóa hoạt động',
      );
      await tester.tap(confirmDeleteBtn);
      await tester.pumpAndSettle();

      expect(deleteApiCalled, isTrue);
      expect(
        find.textContaining('Đã xóa hoạt động "Uống cà phê Tùng"'),
        findsOneWidget,
      );
    });
  });

  group('Destination Query and Selection Tests', () {
    test(
      'TC-UI-ITN-113: ItineraryCrudRepository.getDestinations parses active destinations',
      () async {
        final mockClient = MockClient((request) async {
          expect(request.url.path, equals('/api/destinations'));
          return http.Response(
            jsonEncode([
              {
                'destinationId': 42,
                'name': 'Hồ Tuyền Lâm',
                'address': 'Đà Lạt',
                'description': 'Hồ nước ngọt lớn nhất Đà Lạt',
              },
            ]),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        });

        final repo = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final list = await repo.getDestinations();
        expect(list.length, equals(1));
        expect(list.first.destinationId, equals(42));
        expect(list.first.name, equals('Hồ Tuyền Lâm'));
      },
    );

    testWidgets(
      'TC-UI-ITN-114: ActivityFormDialog renders unified location picker and submits activity',
      (tester) async {
        String? submittedName;
        final mockClient = MockClient((request) async {
          if (request.url.path.endsWith('/activities') &&
              request.method == 'POST') {
            final body = jsonDecode(request.body) as Map<String, dynamic>;
            submittedName = body['name'] as String?;
            return http.Response(
              jsonEncode({
                'activityId': 999,
                'name': body['name'],
                'orderIndex': 0,
              }),
              201,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response('{}', 200);
        });

        final repo = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final auth = MockAuthNotifier(
          user: {'username': 'testuser'},
          token: 'test_token',
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: Builder(
                builder: (ctx) => ElevatedButton(
                  onPressed: () => showActivityFormDialog(
                    ctx,
                    itineraryId: 10,
                    dayId: 1,
                    dayNumber: 1,
                    authNotifier: auth,
                    repository: repo,
                  ),
                  child: const Text('Open Dialog'),
                ),
              ),
            ),
          ),
        );

        await tester.tap(find.text('Open Dialog'));
        await tester.pumpAndSettle();

        expect(find.text('Thêm hoạt động mới'), findsOneWidget);
        expect(find.text('Vị trí hoạt động'), findsOneWidget);
        expect(find.text('Chọn vị trí trên bản đồ'), findsOneWidget);

        // Enter activity name
        await tester.enterText(
          find.widgetWithText(TextFormField, 'Tên hoạt động *'),
          'Dạo chơi ngắm cảnh',
        );

        // Submit
        await tester.tap(find.widgetWithText(ElevatedButton, 'Thêm hoạt động'));
        await tester.pumpAndSettle();

        expect(submittedName, equals('Dạo chơi ngắm cảnh'));
      },
    );
  });

  group('Inline Activity Reordering UX Tests', () {
    final testDetailWithOwner = ItineraryDetail(
      itineraryId: 10,
      title: 'Đà Lạt Mộng Mơ 3N2Đ',
      description: 'Chuyến đi nghỉ dưỡng',
      location: 'Đà Lạt',
      totalDays: 2,
      budget: 3000000.0,
      categoryId: 1,
      categoryName: 'Nghỉ dưỡng',
      visibility: 'PUBLIC',
      status: 'ACTIVE',
      viewCount: 10,
      favoriteCount: 5,
      ratingCount: 3,
      averageRating: 4.8,
      createdAt: DateTime(2026, 10, 20),
      creator: const CreatorSummary(
        userId: 1,
        username: 'traveler_viet',
        fullName: 'Nguyễn Văn Việt',
      ),
      days: [
        ItineraryDayDetail(
          dayId: 21,
          dayNumber: 1,
          title: 'Ngày 1: Check-in & Cà phê',
          date: DateTime(2026, 10, 27),
          activities: [
            const ActivityDetail(
              activityId: 301,
              name: 'Uống cà phê Tùng',
              startTime: '08:00',
              endTime: '09:30',
              displayOrder: 1,
              estimatedCost: 50000.0,
            ),
            const ActivityDetail(
              activityId: 302,
              name: 'Dạo Quảng trường Lâm Viên',
              startTime: '10:00',
              endTime: '11:30',
              displayOrder: 2,
              estimatedCost: 0.0,
            ),
          ],
        ),
        ItineraryDayDetail(
          dayId: 22,
          dayNumber: 2,
          title: 'Ngày 2: Khám phá ngoại thành',
          date: DateTime(2026, 10, 28),
          activities: const [],
        ),
      ],
    );

    testWidgets(
      'TC-UI-ITN-115: Tapping Sắp xếp enters inline reordering mode without opening any overlay or dialog',
      (tester) async {
        tester.view.physicalSize = const Size(800, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'traveler_viet'},
          token: 'token_viet',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Initially in normal timeline mode
        expect(find.text('Sắp xếp'), findsOneWidget);
        expect(find.byType(Dialog), findsNothing);
        expect(find.byType(BottomSheet), findsNothing);
        expect(
          find.text('Kéo biểu tượng ≡ để đổi thứ tự hoạt động'),
          findsNothing,
        );

        // Tap "Sắp xếp" button
        await tester.tap(find.text('Sắp xếp'));
        await tester.pumpAndSettle();

        // Confirmed: NO Dialog, NO ModalBottomSheet opened!
        expect(find.byType(Dialog), findsNothing);
        expect(find.byType(BottomSheet), findsNothing);

        // Inline reorder banner and buttons appear right inside the day card
        expect(
          find.text('Kéo biểu tượng ≡ để đổi thứ tự hoạt động'),
          findsOneWidget,
        );
        expect(find.text('Lưu thứ tự'), findsOneWidget);
        expect(find.text('Hủy'), findsOneWidget);

        // Drag handles are rendered
        expect(find.byIcon(Icons.drag_handle_rounded), findsWidgets);
      },
    );

    testWidgets(
      'TC-UI-ITN-116: Canceling reordering restores original order and exits reorder mode',
      (tester) async {
        tester.view.physicalSize = const Size(800, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'traveler_viet'},
          token: 'token_viet',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Tap "Sắp xếp" to enter inline reorder mode
        await tester.tap(find.text('Sắp xếp'));
        await tester.pumpAndSettle();
        expect(find.text('Lưu thứ tự'), findsOneWidget);

        // Tap "Hủy"
        await tester.tap(find.text('Hủy'));
        await tester.pumpAndSettle();

        // Exits reorder mode, returns to normal timeline
        expect(find.text('Sắp xếp'), findsOneWidget);
        expect(find.text('Lưu thứ tự'), findsNothing);
        expect(
          find.text('Kéo biểu tượng ≡ để đổi thứ tự hoạt động'),
          findsNothing,
        );
      },
    );

    testWidgets('TC-UI-ITN-117: Saving reorder calls backend API and updates detail', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      bool reorderApiCalled = false;
      final mockClient = MockClient((request) async {
        if (request.method == 'PUT' &&
            request.url.path ==
                '/api/itineraries/10/days/21/activities/reorder') {
          reorderApiCalled = true;
          return http.Response(
            jsonEncode([
              {'activityId': 301, 'name': 'Uống cà phê Tùng', 'orderIndex': 1},
              {
                'activityId': 302,
                'name': 'Dạo Quảng trường Lâm Viên',
                'orderIndex': 2,
              },
            ]),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        return http.Response('{}', 200);
      });

      final repository = ItineraryCrudRepository(
        apiClient: ApiClient(client: mockClient),
      );
      final authNotifier = MockAuthNotifier(
        user: {'username': 'traveler_viet'},
        token: 'token_viet',
      );

      final notifier = FakeItineraryDetailNotifier(
        itineraryId: 10,
        presetDetail: testDetailWithOwner,
      );

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryDetailScreen(
            itineraryId: 10,
            initialTab: 1,
            notifier: notifier,
            authNotifier: authNotifier,
            crudRepository: repository,
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Tap "Sắp xếp"
      await tester.tap(find.text('Sắp xếp'));
      await tester.pumpAndSettle();

      // Tap "Lưu thứ tự"
      await tester.tap(find.text('Lưu thứ tự'));
      await tester.pumpAndSettle();

      expect(reorderApiCalled, isTrue);
      expect(find.text('Đã cập nhật thứ tự hoạt động.'), findsOneWidget);
    });

    testWidgets(
      'TC-UI-ITN-118: Failed reorder save displays error SnackBar and restores original order',
      (tester) async {
        tester.view.physicalSize = const Size(800, 1600);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient((request) async {
          if (request.method == 'PUT' &&
              request.url.path.contains('/activities/reorder')) {
            return http.Response(
              jsonEncode({'message': 'Lỗi máy chủ khi lưu thứ tự'}),
              500,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response('{}', 200);
        });

        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'traveler_viet'},
          token: 'token_viet',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.text('Sắp xếp'));
        await tester.pumpAndSettle();

        await tester.tap(find.text('Lưu thứ tự'));
        await tester.pumpAndSettle();

        // Error message appears
        expect(find.text('Lỗi máy chủ khi lưu thứ tự'), findsOneWidget);
        // Original activities remain present
        expect(find.text('Uống cà phê Tùng'), findsOneWidget);
        expect(find.text('Dạo Quảng trường Lâm Viên'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-119: Inline reordering renders without overflow on a small screen (360x640)',
      (tester) async {
        tester.view.physicalSize = const Size(360, 640);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);
        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: SingleChildScrollView(
                child: ItineraryDayCard(
                  day: testDetailWithOwner.days.first,
                  onActivityVisited: (_, _) async => true,
                  onSaveActivityOrder: (_) async => true,
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.text('Sắp xếp'));
        await tester.pumpAndSettle();

        // Zero exceptions / zero render overflows
        expect(tester.takeException(), isNull);
        expect(find.text('Lưu thứ tự'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-120: Inline reordering renders with AppTheme.lightTheme without BoxConstraints forces an infinite width error',
      (tester) async {
        tester.view.physicalSize = const Size(1080, 2340);
        tester.view.devicePixelRatio = 2.8125;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final mockClient = MockClient(
          (request) async => http.Response('{}', 200),
        );
        final repository = ItineraryCrudRepository(
          apiClient: ApiClient(client: mockClient),
        );
        final authNotifier = MockAuthNotifier(
          user: {'username': 'traveler_viet'},
          token: 'token_viet',
        );

        final notifier = FakeItineraryDetailNotifier(
          itineraryId: 10,
          presetDetail: testDetailWithOwner,
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: ItineraryDetailScreen(
              itineraryId: 10,
              initialTab: 1,
              notifier: notifier,
              authNotifier: authNotifier,
              crudRepository: repository,
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.scrollUntilVisible(
          find.text('Sắp xếp'),
          200,
          scrollable: find.byType(Scrollable).first,
        );
        await tester.pumpAndSettle();

        await tester.tap(find.text('Sắp xếp'));
        await tester.pumpAndSettle();

        // Must not throw any exception
        expect(tester.takeException(), isNull);

        // Banner and both action buttons must be present and correctly laid out
        expect(
          find.text('Kéo biểu tượng ≡ để đổi thứ tự hoạt động'),
          findsOneWidget,
        );
        expect(find.text('Hủy'), findsOneWidget);
        expect(find.text('Lưu thứ tự'), findsOneWidget);

        final huyBox = tester.getRect(find.text('Hủy'));
        final saveBox = tester.getRect(find.text('Lưu thứ tự'));
        final bannerBox = tester.getRect(
          find.text('Kéo biểu tượng ≡ để đổi thứ tự hoạt động'),
        );

        // Banner must be at top of reordering section
        expect(bannerBox.bottom, lessThan(huyBox.top));
        expect(bannerBox.bottom, lessThan(saveBox.top));

        // Save button must be horizontally to the right of Huy button
        expect(huyBox.right, lessThan(saveBox.left));
      },
    );
  });
}
