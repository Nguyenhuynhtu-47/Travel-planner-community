import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/collection/data/collection_repository.dart';
import 'package:mobile/features/explore/data/models/creator_summary.dart';
import 'package:mobile/features/explore/data/models/itinerary_summary.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';
import 'package:mobile/features/explore/presentation/explore_notifier.dart';
import 'package:mobile/features/explore/presentation/widgets/itinerary_card.dart';
import 'package:mobile/features/itinerary/data/itinerary_crud_repository.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_detail.dart';
import 'package:mobile/features/itinerary/presentation/itinerary_detail_notifier.dart';
import 'package:mobile/features/itinerary/presentation/screens/itinerary_detail_screen.dart';
import 'package:mobile/features/social/data/models/social_state_update.dart';
import 'package:mobile/features/social/data/social_repository.dart';

class MockSocialRepository extends SocialRepository {
  bool shouldThrow = false;
  int addFavoriteCalls = 0;
  int removeFavoriteCalls = 0;
  int saveCalls = 0;
  int removeSaveCalls = 0;

  @override
  Future<void> addFavorite(int itineraryId, {String? token}) async {
    if (shouldThrow) throw ApiException(message: 'Error', statusCode: 500);
    addFavoriteCalls++;
  }

  @override
  Future<void> removeFavorite(int itineraryId, {String? token}) async {
    if (shouldThrow) throw ApiException(message: 'Error', statusCode: 500);
    removeFavoriteCalls++;
  }

  @override
  Future<void> saveItinerary(int itineraryId, {String? token}) async {
    if (shouldThrow) throw ApiException(message: 'Error', statusCode: 500);
    saveCalls++;
  }

  @override
  Future<void> removeSavedItinerary(int itineraryId, {String? token}) async {
    if (shouldThrow) throw ApiException(message: 'Error', statusCode: 500);
    removeSaveCalls++;
  }
}

class MockCollectionRepository extends CollectionRepository {
  List<ItinerarySummary> favorites = [];

  @override
  Future<PageResult<ItinerarySummary>> getFavoriteItineraries({
    int page = 0,
    int size = 10,
    String? token,
  }) async {
    return PageResult(
      content: favorites,
      pageNumber: page,
      pageSize: size,
      totalElements: favorites.length,
      totalPages: 1,
      isLast: true,
    );
  }
}

class MockCrudRepository extends ItineraryCrudRepository {
  ItineraryDetail? detailToReturn;

  Future<ItineraryDetail> getItineraryDetail(int id, {String? token}) async {
    if (detailToReturn != null) return detailToReturn!;
    return ItineraryDetail(
      itineraryId: id,
      title: 'Chi tiết $id',
      location: 'Hà Nội',
      totalDays: 3,
      budget: 1000000,
      viewCount: 10,
      favoriteCount: 0,
      ratingCount: 0,
      averageRating: 0.0,
      visibility: 'PUBLIC',
      status: 'PUBLISHED',
      days: [],
      isFavorited: false,
      isSaved: false,
    );
  }
}

class MockAuthNotifier extends AuthNotifier {
  @override
  String? get token => 'valid_token';
  @override
  bool get isAuthenticated => true;
  @override
  Map<String, dynamic>? get currentUser => {'userId': 99, 'username': 'test_user'};
}

ItinerarySummary makeSummary({
  int id = 1,
  String title = 'Test Itinerary',
  int favoriteCount = 5,
  int creatorUserId = 10,
}) {
  return ItinerarySummary(
    itineraryId: id,
    title: title,
    location: 'Đà Nẵng',
    totalDays: 2,
    budget: 500000,
    viewCount: 10,
    favoriteCount: favoriteCount,
    ratingCount: 0,
    averageRating: 0.0,
    creator: CreatorSummary(userId: creatorUserId, username: 'Author Name'),
  );
}

void main() {
  group('ItineraryCard - Saved & Favorite UI State', () {
    testWidgets(
      'TC-UI-SOC-01: [checkpoint] ItineraryCard heart UI — chua tim vien trang, da tim do tuong, cham tim gay onFavoriteTap (gom SOC-01, 02, 03)',
      (tester) async {
        Widget card({required bool fav, void Function()? onTap}) => MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: ItineraryCard(
                itinerary: makeSummary(id: 10),
                isFavorited: fav,
                onFavoriteTap: onTap ?? () {},
              ),
            ),
          ),
        );

        // Buoc 1 (ca cu SOC-01): chua tim -> vien trang
        await tester.pumpWidget(card(fav: false));
        await tester.pump();
        final borderIcon = find.byIcon(Icons.favorite_border_rounded);
        expect(borderIcon, findsOneWidget, reason: 'TC-UI-SOC-01 buoc 1');
        expect(tester.widget<Icon>(borderIcon).color, Colors.white, reason: 'TC-UI-SOC-01 buoc 1');

        // Buoc 2 (ca cu SOC-02): da tim -> do tuong
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(card(fav: true));
        await tester.pump();
        final filledIcon = find.byIcon(Icons.favorite_rounded);
        expect(filledIcon, findsOneWidget, reason: 'TC-UI-SOC-02 buoc 2');
        expect(tester.widget<Icon>(filledIcon).color, Colors.redAccent, reason: 'TC-UI-SOC-02 buoc 2');

        // Buoc 3 (ca cu SOC-03): cham tim -> callback
        var tapped = false;
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(card(fav: false, onTap: () => tapped = true));
        await tester.pump();
        await tester.tap(find.byIcon(Icons.favorite_border_rounded));
        expect(tapped, isTrue, reason: 'TC-UI-SOC-03 buoc 3');
      },
    );
  });

  group('ItineraryDetailScreen - Initial State & Active Action Tint', () {
    testWidgets(
      'TC-UI-SOC-04: [checkpoint] ItineraryDetailScreen tint dang hoat dong — bookmark khi saved va heart khi favorited cung mau 0xFFFA3E62 dung tooltip (gom SOC-04, 05)',
      (tester) async {
        // Buoc 1 (ca cu SOC-04): initialIsSaved = true
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: ItineraryDetailScreen(
              itineraryId: 42,
              initialSummary: makeSummary(id: 42),
              initialIsSaved: true,
              initialIsFavorited: false,
              crudRepository: MockCrudRepository(),
              socialRepository: MockSocialRepository(),
              authNotifier: MockAuthNotifier(),
            ),
          ),
        );
        await tester.drag(find.byType(NestedScrollView).first, const Offset(0, -500));
        await tester.pumpAndSettle();
        final bookmarkFinder = find.byIcon(Icons.bookmark);
        expect(bookmarkFinder, findsOneWidget, reason: 'TC-UI-SOC-04 buoc 1');
        expect(tester.widget<Icon>(bookmarkFinder).color, const Color(0xFFFA3E62), reason: 'TC-UI-SOC-04 buoc 1');
        expect(find.byTooltip('Bỏ lưu'), findsOneWidget, reason: 'TC-UI-SOC-04 buoc 1');

        // Buoc 2 (ca cu SOC-05): initialIsFavorited = true
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: ItineraryDetailScreen(
              itineraryId: 42,
              initialSummary: makeSummary(id: 42),
              initialIsSaved: false,
              initialIsFavorited: true,
              crudRepository: MockCrudRepository(),
              socialRepository: MockSocialRepository(),
              authNotifier: MockAuthNotifier(),
            ),
          ),
        );
        await tester.drag(find.byType(NestedScrollView).first, const Offset(0, -500));
        await tester.pumpAndSettle();
        final heartFinder = find.byIcon(Icons.favorite);
        expect(heartFinder, findsOneWidget, reason: 'TC-UI-SOC-05 buoc 2');
        expect(tester.widget<Icon>(heartFinder).color, const Color(0xFFFA3E62), reason: 'TC-UI-SOC-05 buoc 2');
        expect(find.byTooltip('Bỏ yêu thích'), findsOneWidget, reason: 'TC-UI-SOC-05 buoc 2');
      },
    );

    test('TC-UI-SOC-06: ItineraryDetailNotifier preserves initialIsFavorited and initialIsSaved', () {
      final summary = makeSummary(id: 55);
      final notifier = ItineraryDetailNotifier(
        itineraryId: 55,
        initialSummary: summary,
        initialIsFavorited: true,
        initialIsSaved: true,
      );

      expect(notifier.itineraryDetail, isNotNull);
      expect(notifier.itineraryDetail!.isFavorited, isTrue);
      expect(notifier.itineraryDetail!.isSaved, isTrue);
    });
  });

  group('ExploreNotifier - Favorite State & Optimistic Toggle', () {
    test(
    'TC-UI-SOC-07: [checkpoint] Optimistically flips favorite and updates favoriteCount - gom 3 ca (07,08,09)',
    () async {
    // TC-UI-SOC-07: Optimistically flips favorite and updates favoriteCount
    await (() async {
      final mockSocial = MockSocialRepository();
      final notifier = ExploreNotifier();

      // Seed items
      notifier.applySocialUpdate(
        SocialStateUpdate(
          itineraryId: 100,
          isFavorited: false,
          favoriteCount: 5,
        ),
      );

      expect(notifier.isFavorited(100), isFalse);

      // Toggle favorite ON
      final future = notifier.toggleFavorite(
        itineraryId: 100,
        token: 'token',
        socialRepository: mockSocial,
      );

      // Immediately optimistic
      expect(notifier.isFavorited(100), isTrue);

      final nextFav = await future;
      expect(nextFav, isTrue);
      expect(notifier.isFavorited(100), isTrue);
      expect(mockSocial.addFavoriteCalls, 1);

      // Toggle favorite OFF
      final futureOff = notifier.toggleFavorite(
        itineraryId: 100,
        token: 'token',
        socialRepository: mockSocial,
      );

      expect(notifier.isFavorited(100), isFalse);
      final nextFavOff = await futureOff;
      expect(nextFavOff, isFalse);
      expect(notifier.isFavorited(100), isFalse);
      expect(mockSocial.removeFavoriteCalls, 1);
    })();
    // TC-UI-SOC-08: Rolls back favorite state when API call fails
    await (() async {
      final mockSocial = MockSocialRepository()..shouldThrow = true;
      final notifier = ExploreNotifier();

      expect(notifier.isFavorited(200), isFalse);

      await expectLater(
        () => notifier.toggleFavorite(
          itineraryId: 200,
          token: 'token',
          socialRepository: mockSocial,
        ),
        throwsA(isA<ApiException>()),
      );

      // Rolled back to false
      expect(notifier.isFavorited(200), isFalse);
    })();
    // TC-UI-SOC-09: Loads user favorites from CollectionRepository
    await (() async {
      final mockCollection = MockCollectionRepository();
      mockCollection.favorites = [
        makeSummary(id: 301),
        makeSummary(id: 302),
      ];

      final notifier = ExploreNotifier();
      await notifier.loadUserFavorites(
        token: 'test_token',
        collectionRepository: mockCollection,
      );

      expect(notifier.isFavorited(301), isTrue);
      expect(notifier.isFavorited(302), isTrue);
      expect(notifier.isFavorited(303), isFalse);
    })();
    },
  );});
}
