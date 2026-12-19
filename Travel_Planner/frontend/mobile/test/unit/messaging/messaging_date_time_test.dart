import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/messaging/data/messaging_date_time.dart';

void main() {
  test(
    'TC-FE-UNIT-MSG-11: Định dạng thời gian backend — Giờ không múi giữ nguyên, UTC lẫn +07:00 chỉ quy đổi một lần và số lẻ được đệm 0',
    () {
      // Bước 1: LocalDateTime không kèm múi giờ được hiểu là giờ tường thuật Việt Nam.
      final value = MessagingDateTime.parseApi('2026-11-17T14:55:00');

      expect(value, isNotNull);
      expect(MessagingDateTime.format(value!), '14:55 17-11-2026');

      // Bước 2: UTC và +07:00 quy về cùng một thời điểm, không cộng múi giờ hai lần.
      final utc = MessagingDateTime.parseApi('2026-11-17T07:55:00Z');
      final vietnam = MessagingDateTime.parseApi('2026-11-17T14:55:00+07:00');

      expect(MessagingDateTime.format(utc!), '14:55 17-11-2026');
      expect(MessagingDateTime.format(vietnam!), '14:55 17-11-2026');

      // Bước 3: giờ, ngày và tháng lẻ đều được đệm số 0 ở đầu.
      final padded = MessagingDateTime.parseApi('2026-12-01T09:30:00');

      expect(MessagingDateTime.format(padded!), '09:30 01-12-2026');
    },
  );
}
