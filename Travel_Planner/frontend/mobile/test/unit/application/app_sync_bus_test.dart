import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/sync/app_sync_bus.dart';

void main() {
  group('AppSyncBus Core Tests', () {
    late AppSyncBus bus;

    setUp(() {
      bus = AppSyncBus.instance;
      bus.reset();
    });

    test(
      'TC-FE-UNIT-APP-01: Theo dõi trạng thái miền dữ liệu — Miền chưa refresh, quá TTL hoặc bị markStale → isStale trả về true',
      () {
        // Bước 1: AppSyncBus chỉ có một thể duy nhất (singleton).
        expect(identical(AppSyncBus.instance, AppSyncBus()), isTrue);

        // Bước 2: Miền chưa từng được refresh nên được coi là stale.
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);

        // Bước 3: Vừa ghi nhận refresh thì miền còn trong TTL nên chưa stale.
        bus.recordRefreshed(SyncDomain.explore);
        expect(bus.isStale(SyncDomain.explore), isFalse);

        // Bước 4: Bản ghi refresh cũ hơn TTL tùy chỉnh thì miền stale.
        final past = DateTime.now().subtract(const Duration(minutes: 10));
        bus.recordRefreshed(SyncDomain.itineraries, past);
        expect(
          bus.isStale(
            SyncDomain.itineraries,
            lastRefreshed: past,
            ttl: const Duration(minutes: 3),
          ),
          isTrue,
        );

        // Bước 5: markStale vô hiệu hóa miền dù vừa refresh xong.
        bus.recordRefreshed(SyncDomain.posts);
        expect(bus.isStale(SyncDomain.posts), isFalse);

        bus.markStale(SyncDomain.posts);
        expect(bus.isStale(SyncDomain.posts), isTrue);
      },
    );

    test(
      'TC-FE-UNIT-APP-02: Luồng sự kiện sync — on/onAny chỉ phát đúng domain và payload WebSocket được dịch thành SyncEvent',
      () async {
        // Bước 1: on(domain) lọc sự kiện theo từng domain.
        final receivedEvents = <SyncEvent>[];
        final subscription = bus.on(SyncDomain.posts).listen(receivedEvents.add);

        bus.emit(SyncEvent(
          domain: SyncDomain.posts,
          type: SyncEventType.created,
          id: 101,
        ));

        bus.emit(SyncEvent(
          domain: SyncDomain.itineraries,
          type: SyncEventType.created,
          id: 202,
        ));

        await Future<void>.delayed(const Duration(milliseconds: 10));
        expect(receivedEvents.length, 1);
        expect(receivedEvents.first.domain, SyncDomain.posts);
        expect(receivedEvents.first.id, 101);

        await subscription.cancel();

        // Bước 2: onAny(nhiều domain) nhận đủ sự kiện của cả hai domain đã đăng ký.
        final received = <SyncDomain>[];
        final anySubscription = bus
            .onAny({SyncDomain.explore, SyncDomain.collections})
            .listen((e) => received.add(e.domain));

        bus.emit(SyncEvent(domain: SyncDomain.explore, type: SyncEventType.stale));
        bus.emit(SyncEvent(domain: SyncDomain.posts, type: SyncEventType.stale));
        bus.emit(
          SyncEvent(domain: SyncDomain.collections, type: SyncEventType.stale),
        );

        await Future<void>.delayed(const Duration(milliseconds: 10));
        expect(received, [SyncDomain.explore, SyncDomain.collections]);

        await anySubscription.cancel();

        // Bước 3: Message WebSocket/STOMP từ server được parse thành SyncEvent.
        SyncEvent? eventReceived;
        final eventSubscription = bus.events.listen((e) => eventReceived = e);

        bus.handleRemoteSyncMessage({
          'domain': 'posts',
          'action': 'CREATE',
          'id': 999,
          'payload': {'content': 'Remote post from WebSocket'},
        });

        await Future<void>.delayed(const Duration(milliseconds: 10));
        expect(eventReceived, isNotNull);
        expect(eventReceived!.domain, SyncDomain.posts);
        expect(eventReceived!.type, SyncEventType.created);
        expect(eventReceived!.id, 999);

        await eventSubscription.cancel();
      },
    );

    test(
      'TC-FE-UNIT-APP-03: Tạo bài viết mới và tạo lịch trình mới — Phát event thành công → các domain liên quan bị đánh dấu stale',
      () {
        // Bước 1: emitPostCreated làm stale posts và profile.
        bus.recordRefreshed(SyncDomain.posts);
        bus.recordRefreshed(SyncDomain.profile);
        expect(bus.isStale(SyncDomain.posts), isFalse);
        expect(bus.isStale(SyncDomain.profile), isFalse);

        AppSyncBus.emitPostCreated({'id': 1});
        expect(bus.isStale(SyncDomain.posts), isTrue);
        expect(bus.isStale(SyncDomain.profile), isTrue);

        // Bước 2: emitItineraryCreated làm stale itineraries, explore, profile.
        bus.recordRefreshed(SyncDomain.itineraries);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.profile);

        AppSyncBus.emitItineraryCreated({'id': 1}, 1);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.profile), isTrue);
      },
    );

    test(
      'TC-FE-UNIT-APP-04: Lưu lịch trình và đổi điểm đánh giá — Sự kiện bộ sưu tập/đánh giá → collections, ratings, explore bị vô hiệu hóa',
      () {
        // Bước 1: emitItinerarySaved làm stale collections, explore, itineraries.
        bus.recordRefreshed(SyncDomain.collections);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.itineraries);

        AppSyncBus.emitItinerarySaved(42, true);
        expect(bus.isStale(SyncDomain.collections), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);

        // Bước 2: emitItineraryRatingChanged làm stale ratings, explore, itineraries.
        bus.recordRefreshed(SyncDomain.ratings);
        bus.recordRefreshed(SyncDomain.explore);
        bus.recordRefreshed(SyncDomain.itineraries);

        AppSyncBus.emitItineraryRatingChanged(55, 4.8, 12);
        expect(bus.isStale(SyncDomain.ratings), isTrue);
        expect(bus.isStale(SyncDomain.explore), isTrue);
        expect(bus.isStale(SyncDomain.itineraries), isTrue);
      },
    );
  });
}
