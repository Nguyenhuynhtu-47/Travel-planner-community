import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/sync/app_sync_bus.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/auth/presentation/screens/login_screen.dart';
import 'package:mobile/features/auth/presentation/screens/register_screen.dart';
import 'package:mobile/features/explore/data/explore_repository.dart';
import 'package:mobile/features/explore/presentation/explore_notifier.dart';
import 'package:mobile/features/explore/presentation/screens/explore_screen.dart';
import 'package:mobile/features/itinerary/data/itinerary_crud_repository.dart';
import 'package:mobile/features/itinerary/presentation/screens/my_itineraries_screen.dart';
import 'package:mobile/features/itinerary/presentation/screens/create_itinerary_screen.dart';
import 'package:mobile/features/notifications/presentation/screens/notifications_screen.dart';
import 'package:mobile/features/profile/data/profile_repository.dart';
import 'package:mobile/features/profile/presentation/screens/profile_screen.dart';
import 'package:mobile/features/collection/presentation/screens/collection_screen.dart';
import 'package:mobile/features/social/presentation/screens/community_screen.dart';
import 'package:mobile/shared/navigation/main_navigation_shell.dart';

class MockAuthNotifier extends AuthNotifier {
  @override
  final Map<String, dynamic>? currentUser;

  @override
  final String? token;

  MockAuthNotifier({this.currentUser, this.token});

  @override
  bool get isAuthenticated => token != null;
}

void main() {
  late MockClient mockClient;
  late ApiClient apiClient;
  late ExploreRepository exploreRepository;
  late ExploreNotifier exploreNotifier;
  late ItineraryCrudRepository itineraryRepository;
  late ProfileRepository profileRepository;
  late MockAuthNotifier authNotifier;

  setUp(() {
    mockClient = MockClient((request) async {
      if (request.url.path.contains('/api/itineraries') &&
          request.method == 'GET') {
        return http.Response(
          jsonEncode({
            'content': [
              {
                'itineraryId': 1,
                'title': 'Khám phá Đà Nẵng 3N2Đ',
                'location': 'Đà Nẵng',
                'totalDays': 3,
                'budget': 2500000.0,
                'categoryId': 1,
                'categoryName': '',
                'viewCount': 10,
                'favoriteCount': 2,
                'ratingCount': 1,
                'averageRating': 5.0,
              },
            ],
            'pageNumber': 0,
            'pageSize': 10,
            'totalElements': 1,
            'totalPages': 1,
            'last': true,
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      } else if (request.url.path.contains('/api/itineraries') &&
          request.method == 'POST') {
        return http.Response(
          jsonEncode({
            'itineraryId': 99,
            'title': 'Hành trình mới',
            'location': 'Hà Giang',
            'totalDays': 3,
            'budget': 3000000.0,
            'categoryId': 1,
            'categoryName': '',
            'visibility': 'PRIVATE',
            'status': 'ACTIVE',
            'createdAt': '2026-10-28T12:00:00Z',
            'creator': {
              'userId': 1,
              'username': 'traveler_viet',
              'fullName': 'Nguyễn Văn Du Lịch',
            },
            'days': [],
          }),
          201,
          headers: {'content-type': 'application/json'},
        );
      } else if (request.url.path.contains('/api/user/saved-itineraries') ||
          request.url.path.contains('/api/user/favorites')) {
        return http.Response(
          jsonEncode({
            'content': [],
            'pageNumber': 0,
            'pageSize': 10,
            'totalElements': 0,
            'totalPages': 0,
            'last': true,
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      } else if (request.url.path.contains('/api/user/profile')) {
        return http.Response(
          jsonEncode({
            'userId': 1,
            'username': 'traveler_viet',
            'fullName': 'Nguyễn Văn Du Lịch',
            'email': 'viet@example.com',
            'bio': 'Yêu thích du lịch tự túc',
            'phone': '0901234567',
            'address': 'Hà Nội',
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      }
      return http.Response(
        '{}',
        200,
        headers: {'content-type': 'application/json'},
      );
    });

    apiClient = ApiClient(client: mockClient);
    exploreRepository = ExploreRepository(apiClient: apiClient);
    exploreNotifier = ExploreNotifier(repository: exploreRepository);
    itineraryRepository = ItineraryCrudRepository(apiClient: apiClient);
    profileRepository = ProfileRepository(apiClient: apiClient);
    authNotifier = MockAuthNotifier(
      currentUser: {
        'userId': 1,
        'username': 'traveler_viet',
        'fullName': 'Nguyễn Văn Du Lịch',
      },
      token: 'valid_test_token',
    );
  });

  Widget buildTestShell({
    AuthNotifier? customAuthNotifier,
    int initialIndex = 0,
  }) {
    return MaterialApp(
      theme: AppTheme.lightTheme,
      home: MainNavigationShell(
        authNotifier: customAuthNotifier ?? authNotifier,
        exploreNotifier: exploreNotifier,
        itineraryRepository: itineraryRepository,
        profileRepository: profileRepository,
        initialIndex: initialIndex,
      ),
    );
  }

  group('Bottom Navigation Bar Structure & Destinations', () {
    testWidgets(
      'TC-UI-APP-07: MainNavigationShell dựng lần đầu — chưa tương tác → Explore là tab mặc định và thanh dưới có đúng năm destination icon-only theo thứ tự',
      (tester) async {
        await tester.pumpWidget(buildTestShell());
        await tester.pumpAndSettle();

        // Bước 1: Explore (index 0) là đích mặc định
        final bottomNavFinder = find.byType(BottomNavigationBar);
        expect(
          tester.widget<BottomNavigationBar>(bottomNavFinder).currentIndex,
          equals(0),
        );
        expect(find.byType(ExploreScreen), findsOneWidget);

        // Bước 2: thanh điều hướng có đúng năm item và ẩn toàn bộ nhãn
        final bottomNav = tester.widget<BottomNavigationBar>(bottomNavFinder);
        expect(bottomNav.items.length, equals(5));
        expect(bottomNav.showSelectedLabels, isFalse);
        expect(bottomNav.showUnselectedLabels, isFalse);

        // Bước 3: nhãn từng destination dùng cho accessibility tooltip / semantics
        expect(bottomNav.items[0].label, equals('Khám phá'));
        expect(bottomNav.items[1].label, equals('Cộng đồng'));
        expect(bottomNav.items[2].label, equals('Tạo lịch trình'));
        expect(bottomNav.items[3].label, equals('Bộ sưu tập'));
        expect(bottomNav.items[4].label, equals('Lịch trình của tôi'));

        // Bước 4: icon tương ứng hiển thị đúng, không có nhãn chữ
        expect(find.byIcon(Icons.explore), findsOneWidget); // selected
        expect(find.byIcon(Icons.dynamic_feed_outlined), findsOneWidget);
        expect(find.byIcon(Icons.add_circle_outline), findsOneWidget);
        expect(
          find.byIcon(Icons.collections_bookmark_outlined),
          findsOneWidget,
        );
        expect(find.byIcon(Icons.luggage_outlined), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-APP-08: Chuyển tab trong shell — chạm từng destination rồi nhập liệu ở tab Tạo → index và màn hình đúng, IndexedStack giữ nội dung form',
      (tester) async {
        final emittedDomains = <SyncDomain>[];
        final sub = AppSyncBus.instance.events.listen((e) {
          if (e.type == SyncEventType.refreshRequested) {
            emittedDomains.add(e.domain);
          }
        });
        addTearDown(() => sub.cancel());

        await tester.pumpWidget(buildTestShell());
        await tester.pumpAndSettle();

        // Bước 1: chạm Cộng đồng (index 1)
        await tester.tap(find.byIcon(Icons.dynamic_feed_outlined));
        await tester.pumpAndSettle();
        expect(emittedDomains, contains(SyncDomain.posts));

        var bottomNav = tester.widget<BottomNavigationBar>(
          find.byType(BottomNavigationBar),
        );
        expect(bottomNav.currentIndex, equals(1));
        expect(find.byType(CommunityScreen), findsOneWidget);
        // Cùng tiêu đề này cũng xuất hiện ở subtree tab cộng đồng được giữ lại.
        expect(find.text('Cộng đồng'), findsWidgets);

        // Bước 2: chạm Tạo lịch trình (index 2) rồi bắt đầu form
        await tester.tap(find.byIcon(Icons.add_circle_outline));
        await tester.pumpAndSettle();

        bottomNav = tester.widget<BottomNavigationBar>(
          find.byType(BottomNavigationBar),
        );
        expect(bottomNav.currentIndex, equals(2));
        expect(find.byType(CreateItineraryScreen), findsOneWidget);
        expect(find.text('Bắt đầu hành trình của bạn'), findsOneWidget);
        await tester.ensureVisible(find.text('Bắt đầu'));
        await tester.tap(find.text('Bắt đầu'));
        await tester.pumpAndSettle();
        expect(find.text('Tiêu đề lịch trình *'), findsOneWidget);

        // Bước 3: chạm Bộ sưu tập (index 3)
        await tester.tap(find.byIcon(Icons.collections_bookmark_outlined));
        await tester.pumpAndSettle();
        expect(emittedDomains, contains(SyncDomain.collections));

        bottomNav = tester.widget<BottomNavigationBar>(
          find.byType(BottomNavigationBar),
        );
        expect(bottomNav.currentIndex, equals(3));
        expect(find.byType(CollectionScreen), findsOneWidget);
        expect(find.text('Bộ sưu tập'), findsWidgets);
        expect(find.text('Đã lưu'), findsOneWidget);
        expect(find.text('Yêu thích'), findsOneWidget);

        // Bước 4: chạm Lịch trình của tôi (index 4)
        await tester.tap(find.byIcon(Icons.luggage_outlined));
        await tester.pumpAndSettle();
        expect(emittedDomains, contains(SyncDomain.itineraries));

        bottomNav = tester.widget<BottomNavigationBar>(
          find.byType(BottomNavigationBar),
        );
        expect(bottomNav.currentIndex, equals(4));
        expect(find.byType(MyItinerariesScreen), findsOneWidget);
        expect(find.text('Lịch trình của tôi'), findsWidgets);

        // Bước 5: chạm Khám phá (index 0)
        await tester.tap(find.byIcon(Icons.explore_outlined));
        await tester.pumpAndSettle();
        expect(emittedDomains, contains(SyncDomain.explore));

        bottomNav = tester.widget<BottomNavigationBar>(
          find.byType(BottomNavigationBar),
        );
        expect(bottomNav.currentIndex, equals(0));
        expect(find.byType(ExploreScreen), findsOneWidget);

        // Bước 6: nhập tiêu đề ở tab Tạo
        await tester.tap(find.byIcon(Icons.add_circle_outline));
        await tester.pumpAndSettle();
        await tester.enterText(
          find.widgetWithText(
            TextFormField,
            'Ví dụ: Khám phá Đà Lạt 3 ngày 2 đêm',
          ),
          'Chuyến đi phượt Tây Bắc',
        );
        await tester.pump();

        // Bước 7: đổi sang Cộng đồng rồi quay lại Tạo → form vẫn còn dữ liệu
        await tester.tap(find.byIcon(Icons.dynamic_feed_outlined));
        await tester.pumpAndSettle();
        // Tiêu đề màn hình và nhãn thanh dưới dùng chung chuỗi này.
        expect(find.text('Cộng đồng'), findsWidgets);

        await tester.tap(find.byIcon(Icons.add_circle_outline));
        await tester.pumpAndSettle();
        expect(find.text('Chuyến đi phượt Tây Bắc'), findsOneWidget);
      },
    );
  });

  group('Notifications Entry Point & UI', () {
    testWidgets(
      'TC-UI-APP-09: Header Explore — một điểm vào thông báo và avatar shortcut không dropdown → bấm bell mở NotificationsScreen, bấm avatar mở ProfileScreen',
      (tester) async {
        await tester.pumpWidget(buildTestShell());
        await tester.pumpAndSettle();

        // Bước 1: shell chỉ có đúng một nút chuông thông báo
        final bellFinder = find.widgetWithIcon(
          IconButton,
          Icons.notifications_outlined,
        );
        expect(bellFinder, findsOneWidget);

        // Bước 2: avatar là shortcut trực tiếp, không phải dropdown
        expect(find.byTooltip('Hồ sơ cá nhân'), findsOneWidget);
        expect(find.byType(PopupMenuButton), findsNothing);
        expect(find.byIcon(Icons.arrow_drop_down), findsNothing);
        expect(find.text('traveler_viet'), findsNothing);
        expect(find.text('Nguyễn Văn Du Lịch'), findsNothing);

        // Bước 3: bấm chuông ở góc phải Explore mở NotificationsScreen
        await tester.tap(bellFinder.first);
        await tester.pumpAndSettle();
        expect(find.byType(NotificationsScreen), findsOneWidget);
        expect(find.text('Thông báo'), findsOneWidget);

        // Bước 4: quay lại Explore rồi bấm avatar mở ProfileScreen
        Navigator.of(tester.element(find.byType(NotificationsScreen))).pop();
        await tester.pumpAndSettle();

        await tester.tap(find.byTooltip('Hồ sơ cá nhân'));
        await tester.pumpAndSettle();
        expect(find.byType(ProfileScreen), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-APP-10: MyItinerariesScreen dựng với initialIndex = 4 — màn hình lịch trình của tôi → avatar mở ProfileScreen',
      (tester) async {
        await tester.pumpWidget(buildTestShell(initialIndex: 4));
        await tester.pumpAndSettle();

        expect(find.byType(MyItinerariesScreen), findsOneWidget);

        await tester.tap(find.byTooltip('Hồ sơ cá nhân'));
        await tester.pumpAndSettle();

        expect(find.byType(ProfileScreen), findsOneWidget);
      },
    );
  });

  group('Authentication & Modal Route Scoping', () {
    testWidgets(
      'TC-UI-APP-11: Điều hướng tới màn hình xác thực — push LoginScreen rồi sang RegisterScreen → không màn hình nào hiển thị thanh điều hướng',
      (tester) async {
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Builder(
              builder: (context) => Scaffold(
                body: ElevatedButton(
                  onPressed: () {
                    Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => LoginScreen(authNotifier: authNotifier),
                      ),
                    );
                  },
                  child: const Text('Mở đăng nhập'),
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Bước 1: LoginScreen là route phủ toàn màn hình
        await tester.tap(find.text('Mở đăng nhập'));
        await tester.pumpAndSettle();

        expect(find.byType(LoginScreen), findsOneWidget);
        expect(find.byType(BottomNavigationBar), findsNothing);

        // Bước 2: sang RegisterScreen cũng không có thanh điều hướng
        await tester.ensureVisible(find.text('Đăng ký ngay'));
        await tester.tap(find.text('Đăng ký ngay'));
        await tester.pumpAndSettle();

        expect(find.byType(RegisterScreen), findsOneWidget);
        expect(find.byType(BottomNavigationBar), findsNothing);
      },
    );

    testWidgets(
      'TC-UI-APP-12: ProfileScreen ở chế độ khách — token = null → màn hình render prompt đăng nhập và không treo',
      (tester) async {
        final guestAuth = MockAuthNotifier(); // token == null
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: ProfileScreen(
              authNotifier: guestAuth,
              repository: profileRepository,
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(find.byType(ProfileScreen), findsOneWidget);
        expect(find.text('Chưa đăng nhập'), findsOneWidget);
        expect(
          find.widgetWithText(OutlinedButton, 'Đăng nhập'),
          findsOneWidget,
        );
      },
    );
  });

  group('Layout & Safe Area Tests', () {
    testWidgets(
      'TC-UI-APP-13: Shell trên màn hình nhỏ 360x640 — đi qua lần lượt năm tab → không phát sinh exception overflow hay ràng buộc',
      (tester) async {
        tester.view.physicalSize = const Size(360 * 2, 640 * 2);
        tester.view.devicePixelRatio = 2.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        await tester.pumpWidget(buildTestShell());
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);

        // Lần lượt chuyển từng tab để kiểm tra lỗi ràng buộc / tràn
        for (final icon in [
          Icons.dynamic_feed_outlined,
          Icons.add_circle_outline,
          Icons.collections_bookmark_outlined,
          Icons.luggage_outlined,
          Icons.explore_outlined,
        ]) {
          await tester.tap(find.byIcon(icon));
          await tester.pumpAndSettle();
          expect(tester.takeException(), isNull);
        }
      },
    );
  });
}
