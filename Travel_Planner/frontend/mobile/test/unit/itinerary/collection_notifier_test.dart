import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/features/collection/data/collection_repository.dart';
import 'package:mobile/features/collection/presentation/collection_notifier.dart';
import 'package:mobile/features/explore/data/models/itinerary_summary.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';
import 'package:mobile/features/social/data/models/social_state_update.dart';

class FakeCollectionRepository extends CollectionRepository {
  List<ItinerarySummary> savedResponse = [];
  List<ItinerarySummary> favoriteResponse = [];
  bool hasMoreSaved = false;
  bool hasMoreFavorite = false;
  bool shouldThrow = false;
  int removeSavedCallCount = 0;
  int removeFavoriteCallCount = 0;
  int favoritePageCalls = 0;
  Completer<PageResult<ItinerarySummary>>? pendingSaved;
  Completer<PageResult<ItinerarySummary>>? pendingFavorite;

  @override
  Future<PageResult<ItinerarySummary>> getSavedItineraries({
    int page = 0,
    int size = 10,
    String? token,
  }) async {
    final pending = pendingSaved;
    if (pending != null) {
      pendingSaved = null;
      return pending.future;
    }
    if (shouldThrow) {
      throw ApiException(message: 'Network failure', statusCode: 500);
    }
    return PageResult<ItinerarySummary>(
      content: savedResponse,
      pageNumber: page,
      pageSize: size,
      totalElements: savedResponse.length,
      totalPages: hasMoreSaved ? page + 2 : page + 1,
      isLast: !hasMoreSaved,
    );
  }

  @override
  Future<PageResult<ItinerarySummary>> getFavoriteItineraries({
    int page = 0,
    int size = 10,
    String? token,
  }) async {
    favoritePageCalls++;
    final pending = pendingFavorite;
    if (pending != null) {
      pendingFavorite = null;
      return pending.future;
    }
    if (shouldThrow) {
      throw ApiException(message: 'Network failure', statusCode: 500);
    }
    return PageResult<ItinerarySummary>(
      content: favoriteResponse,
      pageNumber: page,
      pageSize: size,
      totalElements: favoriteResponse.length,
      totalPages: hasMoreFavorite ? page + 2 : page + 1,
      isLast: !hasMoreFavorite,
    );
  }

  @override
  Future<void> removeSavedItinerary(int itineraryId, {String? token}) async {
    if (shouldThrow) {
      throw ApiException(message: 'Failed to remove saved', statusCode: 400);
    }
    removeSavedCallCount++;
  }

  @override
  Future<void> removeFavorite(int itineraryId, {String? token}) async {
    if (shouldThrow) {
      throw ApiException(message: 'Failed to remove favorite', statusCode: 400);
    }
    removeFavoriteCallCount++;
  }
}

ItinerarySummary createSummary({
  required int id,
  required String title,
  int favoriteCount = 0,
  int ratingCount = 0,
  double averageRating = 0.0,
}) {
  return ItinerarySummary(
    itineraryId: id,
    title: title,
    location: 'Việt Nam',
    totalDays: 3,
    budget: 1000000,
    viewCount: 10,
    favoriteCount: favoriteCount,
    ratingCount: ratingCount,
    averageRating: averageRating,
  );
}

void main() {
  late FakeCollectionRepository repository;
  late CollectionNotifier notifier;

  setUp(() {
    repository = FakeCollectionRepository();
    notifier = CollectionNotifier(repository: repository);
  });

  group('CollectionNotifier - Saved Itineraries', () {
    test(
      'TC-FE-UNIT-ITN-01: Danh sách lịch trình đã lưu — Trang đầu khử trùng, trang sau chỉ nối mục mới, lỗi API giữ mục cũ và removeSaved gỡ khỏi state',
      () async {
        // Bước 1: loadInitialSaved loại mục trùng ngay trong trang trả về.
        repository.savedResponse = [
          createSummary(id: 1, title: 'Trip 1'),
          createSummary(id: 1, title: 'Trip 1 duplicate'),
          createSummary(id: 2, title: 'Trip 2'),
        ];
        repository.hasMoreSaved = true;

        await notifier.loadInitialSaved();

        expect(notifier.savedState.isLoading, isFalse);
        expect(notifier.savedState.error, isNull);
        expect(notifier.savedState.items.length, equals(2));
        expect(notifier.savedState.hasMore, isTrue);

        // Bước 2: loadMoreSaved bỏ mục đã có, chỉ thêm mục mới và dừng khi hết trang.
        final dedupeNotifier = CollectionNotifier(repository: repository);
        addTearDown(dedupeNotifier.dispose);
        repository.savedResponse = [createSummary(id: 1, title: 'Trip 1')];
        repository.hasMoreSaved = true;
        await dedupeNotifier.loadInitialSaved();

        repository.savedResponse = [
          createSummary(id: 1, title: 'Trip 1 dup'),
          createSummary(id: 2, title: 'Trip 2'),
        ];
        repository.hasMoreSaved = false;
        await dedupeNotifier.loadMoreSaved();

        expect(dedupeNotifier.savedState.items.length, equals(2));
        expect(dedupeNotifier.savedState.items[1].itineraryId, equals(2));
        expect(dedupeNotifier.savedState.hasMore, isFalse);

        // Bước 3: loadMoreSaved thất bại giữ nguyên danh sách và tắt cờ loadingMore.
        final failureNotifier = CollectionNotifier(repository: repository);
        addTearDown(failureNotifier.dispose);
        repository.savedResponse = [createSummary(id: 1, title: 'Trip 1')];
        repository.hasMoreSaved = true;
        await failureNotifier.loadInitialSaved();

        repository.shouldThrow = true;
        await failureNotifier.loadMoreSaved();

        expect(failureNotifier.savedState.items.length, equals(1));
        expect(failureNotifier.savedState.items.first.itineraryId, equals(1));
        expect(failureNotifier.savedState.isLoadingMore, isFalse);
        expect(failureNotifier.savedState.error, isNotNull);
        repository.shouldThrow = false;

        // Bước 4: removeSaved gọi API một lần và xóa mục khỏi danh sách.
        final removeNotifier = CollectionNotifier(repository: repository);
        addTearDown(removeNotifier.dispose);
        repository.savedResponse = [
          createSummary(id: 1, title: 'Trip 1'),
          createSummary(id: 2, title: 'Trip 2'),
        ];
        await removeNotifier.loadInitialSaved();

        await removeNotifier.removeSaved(1);

        expect(repository.removeSavedCallCount, equals(1));
        expect(removeNotifier.savedState.items.length, equals(1));
        expect(removeNotifier.savedState.items.first.itineraryId, equals(2));
      },
    );
  });

  group('CollectionNotifier - Favorite Itineraries', () {
    test(
      'TC-FE-UNIT-ITN-02: Danh sách yêu thích — Trang đầu nạp dữ liệu, trang sau nối mục mới rồi dừng, lỗi API giữ mục cũ và removeFavorite xóa đúng mục',
      () async {
        // Bước 1: loadInitialFavorite nạp dữ liệu và tắt trạng thái loading.
        repository.favoriteResponse = [createSummary(id: 10, title: 'Fav 10')];
        repository.hasMoreFavorite = false;

        await notifier.loadInitialFavorite();

        expect(notifier.favoriteState.isLoading, isFalse);
        expect(notifier.favoriteState.items.length, equals(1));
        expect(notifier.favoriteState.items.first.itineraryId, equals(10));

        // Bước 2: loadMoreFavorite chỉ gọi thêm một trang, khử trùng và dừng ở trang cuối.
        final pagingNotifier = CollectionNotifier(repository: repository);
        addTearDown(pagingNotifier.dispose);
        repository.favoriteResponse = [createSummary(id: 10, title: 'Fav 10')];
        repository.hasMoreFavorite = true;
        await pagingNotifier.loadInitialFavorite(token: 'account-token');
        final initialCalls = repository.favoritePageCalls;

        repository.favoriteResponse = [
          createSummary(id: 10, title: 'Duplicate'),
          createSummary(id: 20, title: 'Fav 20'),
        ];
        repository.hasMoreFavorite = false;
        await pagingNotifier.loadMoreFavorite(token: 'account-token');

        expect(repository.favoritePageCalls, initialCalls + 1);
        expect(pagingNotifier.favoriteState.items.map((item) => item.itineraryId), [
          10,
          20,
        ]);
        expect(pagingNotifier.favoriteState.hasMore, isFalse);
        expect(pagingNotifier.favoriteState.isLoadingMore, isFalse);
        await pagingNotifier.loadMoreFavorite(token: 'account-token');
        expect(repository.favoritePageCalls, initialCalls + 1);

        // Bước 3: loadMoreFavorite gặp lỗi API → giữ mục cũ và phô thông báo lỗi.
        final failureNotifier = CollectionNotifier(repository: repository);
        addTearDown(failureNotifier.dispose);
        repository.favoriteResponse = [createSummary(id: 10, title: 'Fav 10')];
        repository.hasMoreFavorite = true;
        await failureNotifier.loadInitialFavorite(token: 'account-token');
        repository.shouldThrow = true;

        await failureNotifier.loadMoreFavorite(token: 'account-token');

        expect(failureNotifier.favoriteState.items.single.itineraryId, 10);
        expect(failureNotifier.favoriteState.error, 'Network failure');
        expect(failureNotifier.favoriteState.isLoadingMore, isFalse);
        repository.shouldThrow = false;

        // Bước 4: removeFavorite gọi API một lần và gỡ đúng mục khỏi danh sách.
        final removeNotifier = CollectionNotifier(repository: repository);
        addTearDown(removeNotifier.dispose);
        repository.favoriteResponse = [
          createSummary(id: 10, title: 'Fav 10'),
          createSummary(id: 20, title: 'Fav 20'),
        ];
        await removeNotifier.loadInitialFavorite();

        await removeNotifier.removeFavorite(10);

        expect(repository.removeFavoriteCallCount, equals(1));
        expect(removeNotifier.favoriteState.items.length, equals(1));
        expect(removeNotifier.favoriteState.items.first.itineraryId, equals(20));
      },
    );
  });

  group('CollectionNotifier - Social State Sync', () {
    test(
      'TC-FE-UNIT-ITN-03: Đổi tài khoản — clearForAccount xóa cả hai danh sách và trang muộn của tài khoản cũ không khôi phục được dữ liệu',
      () async {
        // Bước 1: clearForAccount xóa danh sách private kèm trạng thái loading/error đang chờ.
        repository.savedResponse = [createSummary(id: 1, title: 'Saved')];
        repository.favoriteResponse = [createSummary(id: 2, title: 'Favorite')];
        await notifier.loadInitialSaved(token: 'account-token');
        await notifier.loadInitialFavorite(token: 'account-token');

        notifier.clearForAccount();

        expect(notifier.savedState.items, isEmpty);
        expect(notifier.favoriteState.items, isEmpty);
        expect(notifier.savedState.isLoading, isFalse);
        expect(notifier.favoriteState.isLoading, isFalse);
        expect(notifier.savedState.error, isNull);
        expect(notifier.favoriteState.error, isNull);

        // Bước 2: Trang saved/favorite tới sau logout bị bỏ qua, tài khoản mới nạp bình thường.
        final switchingRepository = FakeCollectionRepository();
        final switchingNotifier = CollectionNotifier(
          repository: switchingRepository,
        );
        addTearDown(switchingNotifier.dispose);
        switchingRepository.pendingSaved =
            Completer<PageResult<ItinerarySummary>>();
        switchingRepository.pendingFavorite =
            Completer<PageResult<ItinerarySummary>>();
        final savedResponse = switchingRepository.pendingSaved!;
        final favoriteResponse = switchingRepository.pendingFavorite!;
        final savedLoad = switchingNotifier.loadInitialSaved(
          token: 'old-account',
        );
        final favoriteLoad = switchingNotifier.loadInitialFavorite(
          token: 'old-account',
        );

        switchingNotifier.clearForAccount();
        savedResponse.complete(
          PageResult<ItinerarySummary>(
            content: [createSummary(id: 81, title: 'Old saved')],
            pageNumber: 0,
            pageSize: 10,
            totalElements: 1,
            totalPages: 1,
            isLast: true,
          ),
        );
        favoriteResponse.complete(
          PageResult<ItinerarySummary>(
            content: [createSummary(id: 82, title: 'Old favorite')],
            pageNumber: 0,
            pageSize: 10,
            totalElements: 1,
            totalPages: 1,
            isLast: true,
          ),
        );
        await Future.wait([savedLoad, favoriteLoad]);

        expect(switchingNotifier.savedState.items, isEmpty);
        expect(switchingNotifier.favoriteState.items, isEmpty);
        expect(switchingNotifier.savedState.isLoading, isFalse);
        expect(switchingNotifier.favoriteState.isLoading, isFalse);

        switchingRepository.savedResponse = [
          createSummary(id: 91, title: 'New saved'),
        ];
        switchingRepository.favoriteResponse = [
          createSummary(id: 92, title: 'New favorite'),
        ];
        await switchingNotifier.loadInitialSaved(token: 'new-account');
        await switchingNotifier.loadInitialFavorite(token: 'new-account');
        expect(switchingNotifier.savedState.items.single.itineraryId, 91);
        expect(switchingNotifier.favoriteState.items.single.itineraryId, 92);
      },
    );

    test(
      'TC-FE-UNIT-ITN-04: Đồng bộ trạng thái social — applySocialUpdate gỡ khỏi danh sách khi bỏ lưu/yêu thích và cập nhật điểm đánh giá ngay trong bộ nhớ',
      () async {
        // Bước 1: Bỏ lưu và bỏ yêu thích khiến mục biến mất khỏi cả hai danh sách.
        repository.savedResponse = [createSummary(id: 1, title: 'Trip 1')];
        repository.favoriteResponse = [createSummary(id: 1, title: 'Trip 1')];

        await notifier.loadInitialSaved();
        await notifier.loadInitialFavorite();

        expect(notifier.savedState.items.length, equals(1));
        expect(notifier.favoriteState.items.length, equals(1));

        notifier.applySocialUpdate(
          const SocialStateUpdate(
            itineraryId: 1,
            isSaved: false,
            isFavorited: false,
          ),
        );

        expect(notifier.savedState.items.isEmpty, isTrue);
        expect(notifier.favoriteState.items.isEmpty, isTrue);

        // Bước 2: Cập nhật đánh giá thay đổi favoriteCount, averageRating, ratingCount in-memory.
        final ratingNotifier = CollectionNotifier(repository: repository);
        addTearDown(ratingNotifier.dispose);
        repository.savedResponse = [
          createSummary(id: 5, title: 'Trip 5', favoriteCount: 2),
        ];
        await ratingNotifier.loadInitialSaved();

        ratingNotifier.applySocialUpdate(
          const SocialStateUpdate(
            itineraryId: 5,
            favoriteCount: 10,
            averageRating: 4.8,
            ratingCount: 15,
          ),
        );

        final updated = ratingNotifier.savedState.items.first;
        expect(updated.favoriteCount, equals(10));
        expect(updated.averageRating, equals(4.8));
        expect(updated.ratingCount, equals(15));
      },
    );
  });
}
