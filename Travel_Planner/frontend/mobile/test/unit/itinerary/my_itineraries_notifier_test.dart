import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/explore/data/models/itinerary_summary.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';
import 'package:mobile/features/itinerary/data/itinerary_crud_repository.dart';
import 'package:mobile/features/itinerary/presentation/my_itineraries_notifier.dart';

class _MyItineraryRepository extends ItineraryCrudRepository {
  Completer<PageResult<ItinerarySummary>>? pendingResponse;
  List<ItinerarySummary> items = [
    ItinerarySummary(
      itineraryId: 7,
      title: 'Saved trip',
      location: 'Da Nang',
      totalDays: 2,
      budget: 0,
      viewCount: 0,
      favoriteCount: 0,
      ratingCount: 0,
      averageRating: 0,
    ),
  ];

  @override
  Future<PageResult<ItinerarySummary>> getMyItineraries({
    String? token,
    int page = 0,
    int size = 10,
    String sort = 'createdAt,desc',
    String? status,
    String? visibility,
  }) async {
    final pending = pendingResponse;
    if (pending != null) {
      pendingResponse = null;
      return pending.future;
    }
    return PageResult<ItinerarySummary>(
      content: items,
      pageNumber: page,
      pageSize: size,
      totalElements: 1,
      totalPages: 1,
      isLast: true,
    );
  }
}

void main() {
  test(
    'clearForAccount invalidates and removes the previous user itinerary list',
    () async {
      final notifier = MyItinerariesNotifier(
        repository: _MyItineraryRepository(),
      );
      addTearDown(notifier.dispose);
      await notifier.loadInitialItineraries(token: 'account-token');
      expect(notifier.itineraries, hasLength(1));

      notifier.clearForAccount();

      expect(notifier.itineraries, isEmpty);
      expect(notifier.status, MyItinerariesStatus.initial);
      expect(notifier.isLoadingMore, isFalse);
      expect(notifier.errorMessage, isNull);
    },
  );

  test(
    'late prior-account itinerary response is ignored after logout and relogin',
    () async {
      final repository = _MyItineraryRepository();
      final notifier = MyItinerariesNotifier(repository: repository);
      addTearDown(notifier.dispose);
      repository.pendingResponse = Completer<PageResult<ItinerarySummary>>();
      final oldResponse = repository.pendingResponse!;

      final oldLoad = notifier.loadInitialItineraries(token: 'old-account');
      notifier.clearForAccount();
      oldResponse.complete(
        PageResult<ItinerarySummary>(
          content: [
            ItinerarySummary(
              itineraryId: 88,
              title: 'Private old trip',
              location: 'Da Nang',
              totalDays: 1,
              budget: 0,
              viewCount: 0,
              favoriteCount: 0,
              ratingCount: 0,
              averageRating: 0,
            ),
          ],
          pageNumber: 0,
          pageSize: 10,
          totalElements: 1,
          totalPages: 1,
          isLast: true,
        ),
      );
      await oldLoad;

      expect(notifier.itineraries, isEmpty);
      expect(notifier.status, MyItinerariesStatus.initial);

      repository.items = [
        ItinerarySummary(
          itineraryId: 99,
          title: 'New account trip',
          location: 'Da Nang',
          totalDays: 1,
          budget: 0,
          viewCount: 0,
          favoriteCount: 0,
          ratingCount: 0,
          averageRating: 0,
        ),
      ];
      await notifier.loadInitialItineraries(token: 'new-account');
      expect(notifier.itineraries.single.itineraryId, 99);
    },
  );
}
