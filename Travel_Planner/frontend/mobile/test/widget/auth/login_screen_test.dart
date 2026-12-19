import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/auth/presentation/screens/login_screen.dart';

void main() {
  testWidgets(
    'TC-UI-AUTH-17: LoginScreen dựng lần đầu — chưa tương tác → logo, hai label nhập liệu in đậm, nút đăng nhập và link đăng ký hiển thị đủ',
    (WidgetTester tester) async {
      final notifier = AuthNotifier();

      await tester.pumpWidget(
        MaterialApp(home: LoginScreen(authNotifier: notifier)),
      );

      await tester.pump();

      expect(find.text('Travel Planner'), findsOneWidget);
      expect(find.text('Tên đăng nhập hoặc Email'), findsOneWidget);
      expect(find.text('Mật khẩu'), findsOneWidget);
      expect(
        tester
            .widget<Text>(find.text('Tên đăng nhập hoặc Email'))
            .style
            ?.fontWeight,
        FontWeight.w600,
      );
      expect(
        tester.widget<Text>(find.text('Mật khẩu')).style?.fontWeight,
        FontWeight.w600,
      );
      expect(find.text('Đăng nhập'), findsOneWidget);
      expect(find.text('Đăng ký ngay'), findsOneWidget);
    },
  );
}
