import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/messaging/data/messaging_realtime_client.dart';
import 'package:mobile/features/messaging/data/models/chat_event.dart';

void main() {
  test(
    'TC-FE-UNIT-MSG-16: Gợi ý FCM khi app ở foreground — conversationId hợp lệ phát sự kiện refresh, id null hoặc 0 bị bỏ qua',
    () async {
      // Bước 1: Id hop le phat ChatEvent PUSH_HINT cho dung hop thoai.
      final realtime = MessagingRealtimeClient();
      final received = expectLater(
        realtime.events,
        emits(
          predicate<ChatEvent>(
            (event) =>
                event.type == 'PUSH_HINT' && event.conversationId == 71,
          ),
        ),
      );

      realtime.signalPushRefresh(71);
      await received;

      await realtime.dispose();

      // Bước 2: Id null hoặc 0 không tạo ra bất kỳ sự kiện nào.
      final guarded = MessagingRealtimeClient();
      final events = <Object>[];
      final subscription = guarded.events.listen(events.add);

      guarded.signalPushRefresh(null);
      guarded.signalPushRefresh(0);
      await Future<void>.delayed(Duration.zero);

      expect(events, isEmpty);
      await subscription.cancel();
      await guarded.dispose();
    },
  );
}
