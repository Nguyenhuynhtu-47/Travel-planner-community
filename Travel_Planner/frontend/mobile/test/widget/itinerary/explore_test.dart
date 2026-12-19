import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/explore/data/explore_repository.dart';
import 'package:mobile/features/explore/data/models/creator_summary.dart';
import 'package:mobile/features/explore/data/models/itinerary_summary.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';
import 'package:mobile/features/explore/presentation/explore_notifier.dart';
import 'package:mobile/features/explore/presentation/screens/explore_screen.dart';
import 'package:mobile/features/explore/presentation/widgets/itinerary_card.dart';
import 'package:mobile/shared/widgets/app_empty_state.dart';
import 'package:mobile/shared/widgets/app_error_state.dart';

void main() {
  group('ApiClient Query Parameters Support Tests', () {
    test('TC-UI-ITN-69: ApiClient.get encodes query parameters correctly', () async {
      String? requestedUrl;
      final mockClient = MockClient((request) async {
        requestedUrl = request.url.toString();
        return http.Response(
          jsonEncode({'status': 'ok'}),
          200,
          headers: {'content-type': 'application/json'},
        );
      });

      final client = ApiClient(client: mockClient);
      await client.get(
        '/api/itineraries',
        queryParameters: {
          'keyword': 'Đà Lạt',
          'minBudget': 1000000,
          'nullParam': null,
        },
      );

      expect(requestedUrl, isNotNull);
      expect(requestedUrl, contains('keyword=%C4%90%C3%A0+L%E1%BA%A1t'));
      expect(requestedUrl, contains('minBudget=1000000'));
      expect(requestedUrl, isNot(contains('nullParam')));
    });
  });

  group('Explore Data Models Tests', () {
    test(
    'TC-UI-ITN-70: [checkpoint] ItinerarySummary deserializes valid and nullable JSON fields - gom 3 ca (70,71,72)',
    () async {
    // TC-UI-ITN-70: ItinerarySummary deserializes valid and nullable JSON fields
    await (() async {
      final json = {
        'itineraryId': 42,
        'title': 'Chuyến đi Phú Quốc',
        'description': '3 ngày 2 đêm thư giãn',
        'location': 'Phú Quốc',
        'coverImage': null,
        'totalDays': 3,
        'budget': 3500000.5,
        'categoryId': 1,
        'categoryName': 'Nghỉ dưỡng',
        'viewCount': 120,
        'favoriteCount': 15,
        'ratingCount': 8,
        'averageRating': 4.75,
        'createdAt': '2026-10-23T10:15:30',
        'creator': {
          'userId': 7,
          'username': 'linh_travel',
          'fullName': 'Nguyễn Linh',
          'avatar': null,
        },
      };

      final itinerary = ItinerarySummary.fromJson(json);

      expect(itinerary.itineraryId, equals(42));
      expect(itinerary.title, equals('Chuyến đi Phú Quốc'));
      expect(itinerary.location, equals('Phú Quốc'));
      expect(itinerary.coverImage, isNull);
      expect(itinerary.totalDays, equals(3));
      expect(itinerary.budget, equals(3500000.5));
      expect(itinerary.categoryName, equals('Nghỉ dưỡng'));
      expect(itinerary.averageRating, equals(4.75));
      expect(itinerary.createdAt, isNotNull);
      expect(itinerary.creator, isNotNull);
      expect(itinerary.creator?.displayName, equals('Nguyễn Linh'));
    })();
    // TC-UI-ITN-71: CreatorSummary displayName prefers fullName, falls back to @
    await (() async {
      final c1 = CreatorSummary.fromJson({
        'userId': 1,
        'username': 'traveller_bob',
        'handle': 'bob_the_traveler',
        'fullName': null,
      });
      expect(c1.displayName, equals('@bob_the_traveler'));

      final c2 = CreatorSummary.fromJson({
        'userId': 2,
        'username': 'alice',
        'handle': null,
        'fullName': '   ',
      });
      expect(c2.displayName, equals('Người dùng'));
    })();
    // TC-UI-ITN-72: PageResult parses pageNumber/pageSize and page/size variants
    await (() async {
      final json1 = {
        'content': [
          {
            'itineraryId': 1,
            'title': 'Trip 1',
            'location': 'HN',
            'totalDays': 2,
            'budget': 100,
            'viewCount': 0,
            'favoriteCount': 0,
            'ratingCount': 0,
            'averageRating': 0.0,
          },
        ],
        'pageNumber': 1,
        'pageSize': 10,
        'totalElements': 25,
        'totalPages': 3,
        'last': false,
      };

      final page1 = PageResult.fromJson(
        json1,
        (item) => ItinerarySummary.fromJson(item as Map<String, dynamic>),
      );

      expect(page1.content.length, equals(1));
      expect(page1.pageNumber, equals(1));
      expect(page1.pageSize, equals(10));
      expect(page1.totalElements, equals(25));
      expect(page1.totalPages, equals(3));
      expect(page1.isLast, isFalse);
      expect(page1.hasMore, isTrue);

      final json2 = {
        'content': [],
        'page': 0,
        'size': 20,
        'totalElements': 0,
        'totalPages': 1,
        'last': true,
      };

      final page2 = PageResult.fromJson(
        json2,
        (item) => ItinerarySummary.fromJson(item as Map<String, dynamic>),
      );

      expect(page2.pageNumber, equals(0));
      expect(page2.pageSize, equals(20));
      expect(page2.hasMore, isFalse);
    })();
    },
  );});

  group('ExploreRepository Tests', () {
    test(
      'TC-UI-ITN-73: getPublicItineraries sends correct query parameters to backend',
      () async {
        Map<String, String>? capturedParams;

        final mockClient = MockClient((request) async {
          capturedParams = request.url.queryParameters;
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
        });

        final repo = ExploreRepository(
          apiClient: ApiClient(client: mockClient),
        );
        await repo.getPublicItineraries(
          keyword: 'Hà Giang',
          location: 'Hà Giang',
          categoryId: 2,
          minBudget: 2000000,
          maxBudget: 5000000,
          minDays: 3,
          maxDays: 5,
          minRating: 4.0,
          page: 0,
          size: 10,
          sort: 'budget,asc',
        );

        expect(capturedParams, isNotNull);
        expect(capturedParams!['keyword'], equals('Hà Giang'));
        expect(capturedParams!['location'], equals('Hà Giang'));
        expect(capturedParams!['categoryId'], equals('2'));
        expect(capturedParams!['minBudget'], equals('2000000.0'));
        expect(capturedParams!['maxBudget'], equals('5000000.0'));
        expect(capturedParams!['minDays'], equals('3'));
        expect(capturedParams!['maxDays'], equals('5'));
        expect(capturedParams!['minRating'], equals('4.0'));
        expect(capturedParams!['sort'], equals('budget,asc'));
      },
    );
  });

  group('ExploreNotifier State and Pagination Tests', () {
    test(
    'TC-UI-ITN-74: [checkpoint] fetchItineraries transitions from loading to success - gom 6 ca (74,75,76,77,78,79)',
    () async {
    // TC-UI-ITN-74: fetchItineraries transitions from loading to success
    await (() async {
      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({
            'content': [
              {
                'itineraryId': 101,
                'title': 'Khám phá Đà Lạt 3N2Đ',
                'location': 'Đà Lạt',
                'coverImage': null,
                'totalDays': 3,
                'budget': 2500000,
                'categoryId': 1,
                'categoryName': 'Nghỉ dưỡng',
                'viewCount': 50,
                'favoriteCount': 10,
                'ratingCount': 5,
                'averageRating': 4.6,
                'creator': {
                  'userId': 1,
                  'username': 'alex',
                  'fullName': 'Alex',
                },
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
      });

      final notifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      expect(notifier.status, equals(ExploreStatus.initial));

      await notifier.fetchItineraries(resetPage: true);

      expect(notifier.status, equals(ExploreStatus.success));
      expect(notifier.itineraries.length, equals(1));
      expect(notifier.itineraries.first.title, equals('Khám phá Đà Lạt 3N2Đ'));
      expect(notifier.isEmptyResults, isFalse);
      expect(notifier.isLastPage, isTrue);
    })();
    // TC-UI-ITN-75: fetchItineraries sets isEmptyResults when content is empty
    await (() async {
        final mockClient = MockClient((request) async {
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
        });

        final notifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await notifier.fetchItineraries(resetPage: true);

        expect(notifier.status, equals(ExploreStatus.success));
        expect(notifier.itineraries.isEmpty, isTrue);
        expect(notifier.isEmptyResults, isTrue);
      })();
    // TC-UI-ITN-76: fetchItineraries handles API error gracefully
    await (() async {
      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Lỗi kết nối máy chủ'}),
          500,
          headers: {'content-type': 'application/json'},
        );
      });

      final notifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      await notifier.fetchItineraries(resetPage: true);

      expect(notifier.status, equals(ExploreStatus.error));
      expect(notifier.errorMessage, isNotNull);
      expect(notifier.isError, isTrue);
    })();
    // TC-UI-ITN-77: search resets pagination and triggers fetch
    await (() async {
      int requestCount = 0;
      String? capturedKeyword;

      final mockClient = MockClient((request) async {
        requestCount++;
        capturedKeyword = request.url.queryParameters['keyword'];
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
      });

      final notifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      notifier.search('Sapa');
      await Future<void>.delayed(const Duration(milliseconds: 50));

      expect(requestCount, equals(1));
      expect(capturedKeyword, equals('Sapa'));
      expect(notifier.searchKeyword, equals('Sapa'));
    })();
    // TC-UI-ITN-78: loadMore appends items to existing list and increments page
    await (() async {
        final mockClient = MockClient((request) async {
          final page = int.parse(request.url.queryParameters['page'] ?? '0');
          return http.Response(
            jsonEncode({
              'content': [
                {
                  'itineraryId': page == 0 ? 1 : 2,
                  'title': 'Trip $page',
                  'location': 'Loc',
                  'totalDays': 2,
                  'budget': 100,
                  'viewCount': 0,
                  'favoriteCount': 0,
                  'ratingCount': 0,
                  'averageRating': 0.0,
                },
              ],
              'pageNumber': page,
              'pageSize': 1,
              'totalElements': 2,
              'totalPages': 2,
              'last': page == 1,
            }),
            200,
            headers: {'content-type': 'application/json'},
          );
        });

        final notifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await notifier.fetchItineraries(resetPage: true);
        expect(notifier.itineraries.length, equals(1));
        expect(notifier.currentPage, equals(0));
        expect(notifier.isLastPage, isFalse);

        await notifier.loadMore();
        expect(notifier.itineraries.length, equals(2));
        expect(notifier.currentPage, equals(1));
        expect(notifier.isLastPage, isTrue);
      })();
    // TC-UI-ITN-79: older request cannot overwrite results from newer search
    await (() async {
      final mockClient = MockClient((request) async {
        final keyword = request.url.queryParameters['keyword'];
        if (keyword == 'slow') {
          // Slow first request
          await Future<void>.delayed(const Duration(milliseconds: 100));
          return http.Response(
            jsonEncode({
              'content': [
                {
                  'itineraryId': 999,
                  'title': 'Stale Slow Result',
                  'location': 'Loc',
                  'totalDays': 1,
                  'budget': 100,
                  'viewCount': 0,
                  'favoriteCount': 0,
                  'ratingCount': 0,
                  'averageRating': 0.0,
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
        } else {
          // Fast second request
          await Future<void>.delayed(const Duration(milliseconds: 10));
          return http.Response(
            jsonEncode({
              'content': [
                {
                  'itineraryId': 888,
                  'title': 'Fresh Fast Result',
                  'location': 'Loc',
                  'totalDays': 1,
                  'budget': 200,
                  'viewCount': 0,
                  'favoriteCount': 0,
                  'ratingCount': 0,
                  'averageRating': 0.0,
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
        }
      });

      final notifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      // Fire slow request first, then fast request
      notifier.search('slow');
      notifier.search('fast');

      // Wait for both to complete
      await Future<void>.delayed(const Duration(milliseconds: 150));

      // Result should be the fresh fast result, NOT the stale slow result
      expect(notifier.itineraries.length, equals(1));
      expect(notifier.itineraries.first.itineraryId, equals(888));
      expect(notifier.itineraries.first.title, equals('Fresh Fast Result'));
    })();
    },
  );});

  group('ExploreScreen Widget Tests', () {
    testWidgets('TC-UI-ITN-80: ExploreScreen renders in guest mode with login button', (
      tester,
    ) async {
      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({
            'content': [
              {
                'itineraryId': 1,
                'title': 'Du lịch Đà Nẵng 4N3Đ',
                'location': 'Đà Nẵng',
                'totalDays': 4,
                'budget': 3000000,
                'categoryId': 2,
                'categoryName': 'Khám phá',
                'viewCount': 20,
                'favoriteCount': 5,
                'ratingCount': 2,
                'averageRating': 4.5,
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
      });

      final authNotifier = AuthNotifier();
      final exploreNotifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: ExploreScreen(
            authNotifier: authNotifier,
            exploreNotifier: exploreNotifier,
          ),
        ),
      );

      // Trigger initial loading frame
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));

      expect(find.text('Travel Planner'), findsOneWidget);
      expect(find.text('Đăng nhập'), findsOneWidget);
      expect(find.text('Du lịch Đà Nẵng 4N3Đ'), findsOneWidget);
      expect(find.byType(ItineraryCard), findsOneWidget);
    });

    testWidgets(
      'TC-UI-ITN-81: ExploreScreen renders AppEmptyState when no itineraries found',
      (tester) async {
        final mockClient = MockClient((request) async {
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
        });

        final authNotifier = AuthNotifier();
        final exploreNotifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ExploreScreen(
              authNotifier: authNotifier,
              exploreNotifier: exploreNotifier,
            ),
          ),
        );

        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        expect(find.byType(AppEmptyState), findsOneWidget);
        expect(find.text('Không tìm thấy lịch trình'), findsOneWidget);
        expect(find.text('Đặt lại bộ lọc'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-82: ExploreScreen renders AppErrorState with retry button on failure',
      (tester) async {
        final mockClient = MockClient((request) async {
          return http.Response(
            jsonEncode({'message': 'Lỗi kết nối máy chủ'}),
            500,
            headers: {'content-type': 'application/json'},
          );
        });

        final authNotifier = AuthNotifier();
        final exploreNotifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ExploreScreen(
              authNotifier: authNotifier,
              exploreNotifier: exploreNotifier,
            ),
          ),
        );

        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        expect(find.byType(AppErrorState), findsOneWidget);
        expect(find.text('Thử lại'), findsOneWidget);
      },
    );
  });

  group('Explore Category Filter UI and Selection Logic Tests', () {
    test('TC-UI-ITN-83: ExploreNotifier setQuickTheme selection and clearing logic', () async {
      final mockClient = MockClient((request) async {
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
      });

      final notifier = ExploreNotifier(
        repository: ExploreRepository(apiClient: ApiClient(client: mockClient)),
      );

      // 1. Initial state: theme is null ("Tất cả")
      expect(notifier.filter.categoryId, isNull);

      // Tapping "Tất cả" when already null does nothing
      notifier.setQuickCategory(null);
      expect(notifier.filter.categoryId, isNull);

      // 2. Select "Nghỉ dưỡng"
      notifier.setQuickCategory(1);
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, equals(1));

      // 3. Set other filters (search keyword and location)
      notifier.search('biển');
      notifier.applyFilter(notifier.filter.copyWith(location: 'Đà Nẵng'));
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, equals(1));
      expect(notifier.searchKeyword, equals('biển'));
      expect(notifier.filter.location, equals('Đà Nẵng'));

      // 4. Tap "Tất cả": clears ONLY theme, preserves search text and location
      notifier.setQuickCategory(null);
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, isNull);
      expect(notifier.searchKeyword, equals('biển'));
      expect(notifier.filter.location, equals('Đà Nẵng'));

      // 5. Select another category and toggle it off
      notifier.setQuickCategory(2);
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, equals(2));

      notifier.setQuickCategory(2);
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, isNull);

      // 6. Reset all filters clears everything
      notifier.setQuickCategory(3);
      expect(notifier.filter.categoryId, equals(3));
      notifier.resetAllFilters();
      await Future<void>.delayed(const Duration(milliseconds: 20));
      expect(notifier.filter.categoryId, isNull);
      expect(notifier.searchKeyword, isEmpty);
      expect(notifier.filter.location, isNull);
    });

    testWidgets(
      'TC-UI-ITN-84: ExploreScreen has theme filter chips removed from homepage while preserving theme filtering in Explore',
      (tester) async {
        final capturedRequests = <Uri>[];
        final mockClient = MockClient((request) async {
          capturedRequests.add(request.url);
          if (request.url.path == '/api/itinerary-categories') {
            return http.Response(
              jsonEncode([
                {'categoryId': 1, 'name': 'Nghỉ dưỡng', 'active': true},
              ]),
              200,
              headers: {'content-type': 'application/json'},
            );
          }
          return http.Response(
            jsonEncode({
              'content': [
                {
                  'itineraryId': 1,
                  'title': 'Chuyến đi nghỉ dưỡng',
                  'location': 'Phú Quốc',
                  'totalDays': 3,
                  'budget': 3000000,
                  'categoryId': 1,
                  'categoryName': 'Nghỉ dưỡng',
                  'viewCount': 10,
                  'favoriteCount': 2,
                  'ratingCount': 1,
                  'averageRating': 4.5,
                  'createdAt': '2026-10-23T10:00:00',
                  'creator': {'userId': 1, 'username': 'user1'},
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
        });

        final authNotifier = AuthNotifier();
        final exploreNotifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ExploreScreen(
              authNotifier: authNotifier,
              exploreNotifier: exploreNotifier,
            ),
          ),
        );

        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        // 1. Confirm horizontal FilterChip row has been removed from ExploreScreen
        expect(find.byType(FilterChip), findsNothing);

        // 2. Activating theme filter updates ExploreNotifier and renders active filter summary chip
        exploreNotifier.setQuickCategory(1);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        expect(exploreNotifier.filter.categoryId, equals(1));
        expect(find.text('Danh mục: Nghỉ dưỡng'), findsOneWidget);

        // 3. Add a search query to verify unrelated filter preservation
        await tester.enterText(find.byType(TextField), 'Đà Lạt');
        await tester.testTextInput.receiveAction(TextInputAction.search);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));
        expect(exploreNotifier.searchKeyword, equals('Đà Lạt'));
        expect(exploreNotifier.filter.categoryId, equals(1));

        // 4. Clearing theme filter clears ONLY theme and preserves search text
        exploreNotifier.setQuickCategory(null);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        expect(exploreNotifier.filter.categoryId, isNull);
        expect(exploreNotifier.searchKeyword, equals('Đà Lạt'));
        expect(find.text('Danh mục: Nghỉ dưỡng'), findsNothing);

        // 5. Tapping "Xóa tất cả" clears all active filters including search text
        expect(find.text('Xóa tất cả'), findsOneWidget);
        await tester.tap(find.text('Xóa tất cả'));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 100));

        expect(exploreNotifier.filter.categoryId, isNull);
        expect(exploreNotifier.searchKeyword, isEmpty);
      },
    );

    testWidgets(
      'TC-UI-ITN-85: UI Polish: ExploreScreen AppBar removes location search map icon, preserves notifications and auth button',
      (tester) async {
        final authNotifier = AuthNotifier();

        final mockClient = MockClient((request) async {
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
        });

        final exploreNotifier = ExploreNotifier(
          repository: ExploreRepository(
            apiClient: ApiClient(client: mockClient),
          ),
        );

        await tester.pumpWidget(
          MaterialApp(
            home: ExploreScreen(
              authNotifier: authNotifier,
              exploreNotifier: exploreNotifier,
            ),
          ),
        );
        await tester.pumpAndSettle();

        // 1. Confirm map icon is removed from Home Screen AppBar
        expect(
          find.byKey(const Key('explore_location_search_button')),
          findsNothing,
        );
        expect(find.byIcon(Icons.map_outlined), findsNothing);
        expect(find.byTooltip('Khám phá địa điểm'), findsNothing);

        // 2. Confirm notification bell and guest login button are preserved
        expect(find.byIcon(Icons.notifications_outlined), findsOneWidget);
        expect(find.byTooltip('Thông báo'), findsOneWidget);
        expect(find.text('Đăng nhập'), findsOneWidget);
      },
    );
  });
}
