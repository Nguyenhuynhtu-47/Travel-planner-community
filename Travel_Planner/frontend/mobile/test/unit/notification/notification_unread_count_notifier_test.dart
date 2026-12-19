import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/notifications/data/notification_repository.dart';
import 'package:mobile/features/notifications/presentation/notification_unread_count_notifier.dart';

void main() {
  test(
    'TC-FE-UNIT-NOT-04: Nạp số unread — Nhiều chuông cùng hỏi thì gộp thành một request, chỉ refresh forced mới đọc lại khi cache còn hạn',
    () async {
      // Bước 1: Hai lần refresh liên tiếp cùng tài khoản chỉ gọi API một lần.
      final coalescedRepository = _DelayedNotificationRepository();
      final coalescedNotifier = NotificationUnreadCountNotifier(
        repository: coalescedRepository,
      );

      final first = coalescedNotifier.refresh('user-1', 'token-1');
      final second = coalescedNotifier.refresh('user-1', 'token-1');

      expect(coalescedRepository.requestCount, 1);
      coalescedRepository.response.complete(6);
      await Future.wait([first, second]);

      expect(coalescedNotifier.count, 6);
      expect(coalescedNotifier.accountKey, 'user-1');
      coalescedNotifier.dispose();

      // Bước 2: Refresh thông thường tận dụng cache, forced refresh gọi API lại.
      final realtimeRepository = _DelayedNotificationRepository();
      final realtimeNotifier = NotificationUnreadCountNotifier(
        repository: realtimeRepository,
      );
      final cached = realtimeNotifier.refresh('user-1', 'token-1');
      realtimeRepository.response.complete(4);
      await cached;

      final realtimeResponse = Completer<int>();
      realtimeRepository.nextResponse = realtimeResponse;
      final refresh = realtimeNotifier.refresh(
        'user-1',
        'token-1',
        force: true,
      );
      expect(realtimeRepository.requestCount, 2);
      realtimeResponse.complete(7);
      await refresh;

      expect(realtimeNotifier.count, 7);
      realtimeNotifier.dispose();
    },
  );

  test(
    'TC-FE-UNIT-NOT-05: Đổi tài khoản — Số unread của tài khoản cũ bị xóa khi chuyển và kết quả muộn không ghi đè tài khoản mới',
    () async {
      // Bước 1: Đổi tài khoản reset count về 0 và chỉ giữ kết quả của tài khoản mới.
      final switchRepository = _DelayedNotificationRepository();
      final switchNotifier = NotificationUnreadCountNotifier(
        repository: switchRepository,
      );

      final previousAccount = switchNotifier.refresh('user-1', 'token-1');
      switchRepository.response.complete(8);
      await previousAccount;
      final nextResponse = Completer<int>();
      switchRepository.nextResponse = nextResponse;

      final nextAccount = switchNotifier.refresh('user-2', 'token-2');
      expect(switchNotifier.accountKey, 'user-2');
      expect(switchNotifier.count, 0);
      nextResponse.complete(2);
      await nextAccount;
      expect(switchNotifier.count, 2);
      switchNotifier.dispose();

      // Bước 2: Kết quả của tài khoản đã logout về muộn bị bỏ qua, chỉ nhận kết quả mới.
      final lateRepository = _DelayedNotificationRepository();
      final lateNotifier = NotificationUnreadCountNotifier(
        repository: lateRepository,
      );
      final oldAccountRefresh = lateNotifier.refresh('user-1', 'token-1');
      final newAccountResponse = Completer<int>();
      lateRepository.nextResponse = newAccountResponse;

      final newAccountRefresh = lateNotifier.refresh('user-2', 'token-2');
      lateRepository.response.complete(99);
      await oldAccountRefresh;
      expect(lateNotifier.accountKey, 'user-2');
      expect(lateNotifier.count, 0);

      newAccountResponse.complete(3);
      await newAccountRefresh;
      expect(lateNotifier.count, 3);
      lateNotifier.dispose();
    },
  );
}

class _DelayedNotificationRepository extends NotificationRepository {
  int requestCount = 0;
  Completer<int> response = Completer<int>();
  Completer<int>? nextResponse;

  @override
  Future<int> getUnreadCount(String token) {
    requestCount++;
    final pending = nextResponse;
    if (pending != null) {
      nextResponse = null;
      return pending.future;
    }
    return response.future;
  }
}
