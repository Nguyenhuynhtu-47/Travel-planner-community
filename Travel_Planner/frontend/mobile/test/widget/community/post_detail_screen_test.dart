import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/social/data/community_post_repository.dart';
import 'package:mobile/features/social/presentation/screens/post_detail_screen.dart';

class _Session extends AuthNotifier {
  @override
  String? get token => 'test-session';
  @override
  Map<String, dynamic>? get currentUser => {'userId': 1};
}

void main() {
  late List<http.Request> requests;
  late int loadStatus;
  late int commentStatus;
  late bool networkFailure;
  late List<Map<String, dynamic>> roots;
  const author = {'userId': 2, 'handle': 'hiker', 'fullName': 'Người đi bộ'};
  final post = {
    'postId': 9,
    'content': 'Chuyến đi cuối tuần',
    'author': author,
    'mediaUrls': <String>[],
    'visibility': 'PUBLIC',
    'status': 'ACTIVE',
    'likeCount': 2,
    'commentCount': 0,
    'shareCount': 0,
    'isLikedByMe': false,
    'createdAt': '2026-01-01T09:00:00',
  };
  setUp(() {
    requests = [];
    loadStatus = 200;
    commentStatus = 200;
    networkFailure = false;
    roots = [];
  });

  Future<void> open(WidgetTester tester, {bool signedIn = true}) async {
    tester.view.physicalSize = const Size(500, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final auth = _Session();
    addTearDown(auth.dispose);
    final client = MockClient((request) async {
      requests.add(request);
      var status = 200;
      Object body = {};
      if (request.method == 'GET' && request.url.path.endsWith('/9')) {
        if (networkFailure) throw http.ClientException('Connection lost');
        status = loadStatus;
        body = status == 200 ? post : {'message': 'Nội dung không khả dụng'};
      } else if (request.method == 'GET') {
        body = {'content': roots, 'totalPages': 1, 'last': true};
      } else if (request.method == 'POST' &&
          request.url.path.endsWith('/comments')) {
        status = commentStatus;
        body = status == 200
            ? {
                'commentId': 50,
                'postId': 9,
                ...jsonDecode(request.body) as Map,
                'author': {'userId': 1, 'handle': 'me'},
                'createdAt': '2026-01-01T10:00:00',
              }
            : {'message': 'Không thể gửi bình luận'};
      }
      return http.Response(
        jsonEncode(body),
        status,
        headers: {'content-type': 'application/json; charset=utf-8'},
      );
    });
    addTearDown(client.close);
    await tester.pumpWidget(
      MaterialApp(
        home: PostDetailScreen(
          postId: 9,
          authNotifier: signedIn ? auth : null,
          repository: CommunityPostRepository(
            apiClient: ApiClient(client: client),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets(
    'TC-UI-COMM-34: public detail renders content and independently fetches root comments',
    (tester) async {
      await open(tester);
      expect(find.text('Chuyến đi cuối tuần'), findsOneWidget);
      expect(find.text('Người đi bộ'), findsOneWidget);
      expect(find.text('0 bình luận • 0 lượt chia sẻ'), findsOneWidget);
      expect(requests, hasLength(2));
      expect(requests.last.url.path, endsWith('/comments/roots'));
    },
  );

  for (final status in [403, 404]) {
    testWidgets('TC-UI-COMM-35: unavailable post $status never fetches or exposes comments', (
      tester,
    ) async {
      loadStatus = status;
      await open(tester);
      expect(find.text('Nội dung không khả dụng'), findsOneWidget);
      expect(find.text('Chuyến đi cuối tuần'), findsNothing);
      expect(requests, hasLength(1));
      expect(find.byType(TextField), findsNothing);
      expect(find.text('Thử lại'), findsNothing);
    });
  }

  testWidgets('TC-UI-COMM-36: [checkpoint] Loi tai co the retry — HTTP 503 roi loi mang: chi "Thử lại" va an o comment; khac phuc loi thi tai lai dung post (gom COMM-36, 37)', (tester) async {
    // Buoc 1 (ca cu COMM-36): 503 transient
    loadStatus = 503;
    await open(tester);
    expect(find.text('Nội dung không khả dụng'), findsOneWidget, reason: 'TC-UI-COMM-36 buoc 1');
    expect(requests, hasLength(1), reason: 'TC-UI-COMM-36 buoc 1');
    expect(find.byType(TextField), findsNothing, reason: 'TC-UI-COMM-36 buoc 1');
    loadStatus = 200;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Chuyến đi cuối tuần'), findsOneWidget, reason: 'TC-UI-COMM-36 buoc 1');
    expect(requests.where((r) => r.url.path.endsWith('/9')), hasLength(2), reason: 'TC-UI-COMM-36 buoc 1');

    // Buoc 2 (ca cu COMM-37): loi mang
    requests.clear();
    networkFailure = true;
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pump();
    await open(tester);
    expect(find.text('Thử lại'), findsOneWidget, reason: 'TC-UI-COMM-37 buoc 2');
    expect(requests, hasLength(1), reason: 'TC-UI-COMM-37 buoc 2');
    expect(find.byType(TextField), findsNothing, reason: 'TC-UI-COMM-37 buoc 2');
    networkFailure = false;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Chuyến đi cuối tuần'), findsOneWidget, reason: 'TC-UI-COMM-37 buoc 2');
    expect(requests.where((r) => r.url.path.endsWith('/9')), hasLength(2), reason: 'TC-UI-COMM-37 buoc 2');
    expect(requests.last.url.path, endsWith('/comments/roots'), reason: 'TC-UI-COMM-37 buoc 2');
  });

  testWidgets('TC-UI-COMM-38: like and unlike call matching endpoints and update the count', (
    tester,
  ) async {
    await open(tester);
    await tester.tap(find.text('Thích').first);
    await tester.pumpAndSettle();
    expect(find.text('3'), findsOneWidget);
    expect(requests.last.method, 'POST');
    expect(requests.last.url.path, '/api/community/posts/9/likes');
    await tester.tap(find.text('Thích').first);
    await tester.pumpAndSettle();
    expect(find.text('2'), findsOneWidget);
    expect(requests.last.method, 'DELETE');
    expect(requests.last.url.path, '/api/community/posts/9/likes');
  });

  testWidgets('TC-UI-COMM-39: guest cannot send a like request', (tester) async {
    await open(tester, signedIn: false);
    await tester.tap(find.text('Thích').first);
    await tester.pumpAndSettle();
    expect(requests.every((r) => r.method == 'GET'), isTrue);
    expect(find.text('2'), findsOneWidget);
  });

  testWidgets('TC-UI-COMM-40: comment submission trims text, updates count and clears input', (
    tester,
  ) async {
    await open(tester);
    await tester.enterText(find.byType(TextField), '  Bình luận mới  ');
    await tester.tap(find.byIcon(Icons.send_rounded));
    await tester.pumpAndSettle();
    final sent = requests.singleWhere((r) => r.method == 'POST');
    expect(jsonDecode(sent.body), {'content': 'Bình luận mới'});
    expect(find.text('Bình luận mới'), findsOneWidget);
    expect(find.text('1 bình luận • 0 lượt chia sẻ'), findsOneWidget);
    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      isEmpty,
    );
  });

  testWidgets(
    'TC-UI-COMM-41: failed comment retains input and does not increment displayed count',
    (tester) async {
      commentStatus = 403;
      await open(tester);
      await tester.enterText(find.byType(TextField), 'Nội dung giữ lại');
      await tester.tap(find.byIcon(Icons.send_rounded));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(find.byType(TextField)).controller!.text,
        'Nội dung giữ lại',
      );
      expect(find.text('0 bình luận • 0 lượt chia sẻ'), findsOneWidget);
      expect(requests.where((r) => r.method == 'POST'), hasLength(1));
    },
  );

  testWidgets('TC-UI-COMM-42: reply targets the selected parent and preserves root thread', (
    tester,
  ) async {
    roots = [
      {
        'commentId': 20,
        'postId': 9,
        'content': 'Bình luận gốc',
        'author': author,
        'createdAt': '2026-01-01T09:00:00',
      },
    ];
    await open(tester);
    await tester.ensureVisible(find.text('Trả lời'));
    await tester.tap(find.text('Trả lời'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'Phản hồi mới');
    await tester.tap(find.byIcon(Icons.send_rounded));
    await tester.pumpAndSettle();
    expect(jsonDecode(requests.singleWhere((r) => r.method == 'POST').body), {
      'content': 'Phản hồi mới',
      'parentCommentId': 20,
    });
    expect(find.text('Bình luận gốc'), findsOneWidget);
    expect(find.text('Phản hồi mới'), findsOneWidget);
  });
}
