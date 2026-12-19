import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/messaging/data/messaging_repository.dart';
import 'package:mobile/features/messaging/presentation/screens/user_search_screen.dart';

class _Session extends AuthNotifier {
  @override
  String? get token => 'test-session';
}

void main() {
  late List<http.Request> requests;
  late int suggestionsStatus;
  late int searchStatus;
  late Completer<http.Response>? delayed;
  const suggestion = {
    'userId': 2,
    'handle': 'hiker',
    'fullName': 'Bạn gợi ý',
    'canSendFriendRequest': false,
    'canMessage': false,
  };
  http.Response response(Object body, [int code = 200]) => http.Response(
    jsonEncode(body),
    code,
    headers: {'content-type': 'application/json; charset=utf-8'},
  );
  setUp(() {
    requests = [];
    suggestionsStatus = 200;
    searchStatus = 200;
    delayed = null;
  });

  Future<void> open(WidgetTester tester) async {
    tester.view.physicalSize = const Size(500, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final auth = _Session();
    addTearDown(auth.dispose);
    final client = MockClient((request) async {
      requests.add(request);
      expect(request.headers['Authorization'], 'Bearer test-session');
      if (request.url.path.endsWith('/suggestions')) {
        return response({
          'content': [suggestion],
          'last': true,
        }, suggestionsStatus);
      }
      if (request.url.queryParameters['q'] == 'old' && delayed != null) {
        return delayed!.future;
      }
      return response({
        'content': [
          {...suggestion, 'userId': 3, 'fullName': 'Kết quả mới'},
        ],
        'last': true,
        'pageNumber': 0,
        'totalPages': 1,
      }, searchStatus);
    });
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: UserSearchScreen(
          authNotifier: auth,
          repository: MessagingRepository(apiClient: ApiClient(client: client)),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets(
    'TC-UI-MSG-21: suggestions load independently and a one character query is not sent',
    (tester) async {
      await open(tester);
      expect(find.text('Bạn gợi ý'), findsOneWidget);
      await tester.enterText(find.byType(TextField), 'a');
      await tester.pump(const Duration(seconds: 1));
      expect(requests, hasLength(1));
      expect(requests.single.url.path, '/api/users/suggestions');
      expect(find.text('Bạn gợi ý'), findsOneWidget);
    },
  );

  testWidgets(
    'TC-UI-MSG-22: debounce sends one final query and clear returns to suggestions',
    (tester) async {
      await open(tester);
      await tester.enterText(find.byType(TextField), 'Ha');
      await tester.pump(const Duration(milliseconds: 150));
      await tester.enterText(find.byType(TextField), '  Hanoi  ');
      await tester.pump(const Duration(milliseconds: 351));
      await tester.pumpAndSettle();
      final searches = requests
          .where((r) => r.url.path.endsWith('/search'))
          .toList();
      expect(searches, hasLength(1));
      expect(searches.single.url.queryParameters, {
        'q': 'Hanoi',
        'page': '0',
        'size': '20',
      });
      expect(find.text('Kết quả mới'), findsOneWidget);
      await tester.tap(find.byTooltip('Xóa tìm kiếm'));
      await tester.pumpAndSettle();
      expect(find.text('Bạn gợi ý'), findsOneWidget);
      expect(find.text('Kết quả mới'), findsNothing);
    },
  );

  testWidgets('TC-UI-MSG-23: an old response cannot replace newer search results', (
    tester,
  ) async {
    delayed = Completer<http.Response>();
    await open(tester);
    await tester.enterText(find.byType(TextField), 'old');
    await tester.pump(const Duration(milliseconds: 351));
    await tester.enterText(find.byType(TextField), 'new');
    await tester.pump(const Duration(milliseconds: 351));
    await tester.pumpAndSettle();
    expect(find.text('Kết quả mới'), findsOneWidget);
    delayed!.complete(
      response({
        'content': [
          {...suggestion, 'fullName': 'Kết quả cũ'},
        ],
        'last': true,
      }),
    );
    await tester.pumpAndSettle();
    expect(find.text('Kết quả cũ'), findsNothing);
    expect(find.text('Kết quả mới'), findsOneWidget);
  });

  testWidgets('TC-UI-MSG-24: search failure is visible and can retry without losing query', (
    tester,
  ) async {
    await open(tester);
    searchStatus = 503;
    await tester.enterText(find.byType(TextField), 'Hanoi');
    await tester.pump(const Duration(milliseconds: 351));
    await tester.pumpAndSettle();
    final retry = find.textContaining('Không tìm kiếm');
    expect(retry, findsOneWidget);
    searchStatus = 200;
    await tester.tap(retry);
    await tester.pumpAndSettle();
    expect(find.text('Kết quả mới'), findsOneWidget);
    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      'Hanoi',
    );
  });

  testWidgets('TC-UI-MSG-25: suggestion failure does not prevent a subsequent search', (
    tester,
  ) async {
    suggestionsStatus = 503;
    await open(tester);
    expect(
      find.text('Không thể tải danh sách gợi ý. Hãy thử lại.'),
      findsOneWidget,
    );
    await tester.enterText(find.byType(TextField), 'Hanoi');
    await tester.pump(const Duration(milliseconds: 351));
    await tester.pumpAndSettle();
    expect(find.text('Kết quả mới'), findsOneWidget);
    expect(find.text('Bạn gợi ý'), findsNothing);
  });
}
