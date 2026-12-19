import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/sync/app_sync_bus.dart';
import 'package:mobile/features/social/data/models/post_model.dart';
import 'package:mobile/features/social/presentation/community_feed_notifier.dart';

void main() {
  group('Global Auto Refresh & Data Synchronization Integration Tests', () {
    late AppSyncBus bus;

    setUp(() {
      bus = AppSyncBus.instance;
      bus.reset();
    });

    test(
      'TC-INT-MOB-01: Thả thích bài viết trong CommunityFeedNotifier — Like cục bộ rồi phát sự kiện → bảng tin cập nhật và SyncEventType.liked được broadcast',
      () async {
        final notifier = CommunityFeedNotifier();
        final post = PostModel(
          postId: 456,
          author: const PostAuthorModel(
            userId: 1,
            fullName: 'Test User',
            handle: 'test',
          ),
          content: 'Post content',
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime.now(),
          visibility: 'PUBLIC',
          likeCount: 0,
          isLikedByMe: false,
        );
        notifier.addPost(post);

        SyncEvent? capturedEvent;
        final sub = bus.on(SyncDomain.posts).listen((e) => capturedEvent = e);

        // Bước 1: applyLikeUpdate đồng bộ cả hai bảng tin đang hiển thị.
        notifier.applyLikeUpdate(456, true, 1);

        expect(notifier.publicPosts.first.isLikedByMe, isTrue);
        expect(notifier.publicPosts.first.likeCount, 1);

        // Bước 2: emitPostLiked broadcast sự kiện liked kèm payload isLiked.
        AppSyncBus.emitPostLiked(456, true, 1);
        await Future<void>.delayed(const Duration(milliseconds: 10));

        expect(capturedEvent, isNotNull);
        expect(capturedEvent!.type, SyncEventType.liked);
        expect(capturedEvent!.id, 456);
        expect((capturedEvent!.payload as Map)['isLiked'], isTrue);

        await sub.cancel();
        notifier.dispose();
      },
    );

    test(
      'TC-INT-MOB-02: Vòng đời lịch trình — Tạo, cập nhật và xóa lịch trình → các domain danh sách, explore, collections, profile đều bị vô hiệu hóa',
      () {
        // Bước 1: Tạo lịch trình làm stale itineraries, explore, profile (bỏ collections vì bản nháp chưa nằm trong bộ sưu tập).
        bus.recordRefreshed(SyncDomain.itineraries);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.collections);

        expect(bus.isStale(SyncDomain.itineraries), isFalse);
        expect(bus.isStale(SyncDomain.explore), isFalse);
        expect(bus.isStale(SyncDomain.collections), isFalse);

        AppSyncBus.emitItineraryCreated({
          'itineraryId': 99,
          'title': 'Trip to Da Lat',
        }, 99);

        expect(bus.isStale(SyncDomain.itineraries), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.profile), isTrue);

        // Bước 2: Cập nhật lịch trình làm stale thêm collections.
        bus.recordRefreshed(SyncDomain.itineraries);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.collections);
        bus.recordRefreshed(SyncDomain.profile);

        AppSyncBus.emitItineraryUpdated({
          'itineraryId': 99,
          'title': 'Updated Title',
        }, 99);

        expect(bus.isStale(SyncDomain.itineraries), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.collections), isTrue);
        expect(bus.isStale(SyncDomain.profile), isTrue);

        // Bước 3: Xóa lịch trình vô hiệu hóa toàn bộ domain liên quan.
        bus.recordRefreshed(SyncDomain.itineraries);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.collections);
        bus.recordRefreshed(SyncDomain.profile);

        AppSyncBus.emitItineraryDeleted(99);

        expect(bus.isStale(SyncDomain.itineraries), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.collections), isTrue);
        expect(bus.isStale(SyncDomain.profile), isTrue);
      },
    );

    test(
      'TC-INT-MOB-03: Tương tác của người dùng với lịch trình và hồ sơ — Lưu, yêu thích, gửi đánh giá, cập nhật profile → đúng domain liên quan chuyển sang stale',
      () {
        // Bước 1: Lưu lịch trình làm stale collections, explore, itineraries.
        bus.recordRefreshed(SyncDomain.collections);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.itineraries);

        AppSyncBus.emitItinerarySaved(10, true);

        expect(bus.isStale(SyncDomain.collections), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);

        // Bước 2: Yêu thích lịch trình cũng vô hiệu hóa collections, explore, itineraries.
        bus.recordRefreshed(SyncDomain.collections);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.itineraries);

        AppSyncBus.emitItineraryFavorited(10, true);

        expect(bus.isStale(SyncDomain.collections), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);

        // Bước 3: Gửi đánh giá làm stale ratings, explore, itineraries.
        bus.recordRefreshed(SyncDomain.ratings);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.itineraries);

        AppSyncBus.emitItineraryRatingChanged(10, 4.5, 8);

        expect(bus.isStale(SyncDomain.ratings), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);

        // Bước 4: Cập nhật hồ sơ làm stale profile, explore, posts.
        bus.recordRefreshed(SyncDomain.profile);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.posts);

        AppSyncBus.emitProfileUpdated({'fullName': 'New Name'});

        expect(bus.isStale(SyncDomain.profile), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.posts), isTrue);
      },
    );

    test(
      'TC-INT-MOB-04: Chuyển tab yêu cầu làm mới — requestRefresh cho từng domain → broadcast đúng một SyncEventType.refreshRequested theo thứ tự',
      () async {
        final emitted = <SyncDomain>[];
        final sub = bus.events.listen((e) {
          if (e.type == SyncEventType.refreshRequested) {
            emitted.add(e.domain);
          }
        });

        AppSyncBus.requestRefresh(SyncDomain.explore);
        AppSyncBus.requestRefresh(SyncDomain.posts);
        AppSyncBus.requestRefresh(SyncDomain.collections);
        AppSyncBus.requestRefresh(SyncDomain.itineraries);

        await Future<void>.delayed(const Duration(milliseconds: 10));

        expect(emitted, [
          SyncDomain.explore,
          SyncDomain.posts,
          SyncDomain.collections,
          SyncDomain.itineraries,
        ]);

        await sub.cancel();
      },
    );
  });
}
