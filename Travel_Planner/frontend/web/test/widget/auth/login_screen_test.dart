import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/features/auth/presentation/screens/login_screen.dart';

void main() {
  testWidgets(
    'TC-UI-AUTH-38: Bố cục cổng đăng nhập — đổi từ viewport mặc định sang desktop rộng rồi màn hẹp → tiêu đề, ô nhập, nút đăng nhập hiển thị đúng, không tràn và không lộ luồng tự đăng ký',
    (WidgetTester tester) async {
      final notifier = AuthNotifier();
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      // bước 1: viewport mặc định dựng nhãn, ô nhập và nút không shadow
      await tester.pumpWidget(
        MaterialApp(home: LoginScreen(authNotifier: notifier)),
      );

      await tester.pump();

      expect(find.text('Travel Planner Portal'), findsOneWidget);
      expect(find.text('Đăng nhập hệ thống'), findsOneWidget);
      expect(find.text('ADMIN PORTAL'), findsOneWidget);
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
      expect(find.text('Đăng ký ngay'), findsNothing);
      expect(tester.takeException(), isNull);

      // bước 2: desktop 1440x900 giữ tách đôi sóng 45:55 và không tràn
      tester.view.physicalSize = const Size(1440, 900);
      tester.view.devicePixelRatio = 1.0;
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(
        find.textContaining('Hệ thống quản trị tập trung'),
        findsOneWidget,
      );
      expect(find.text('Travel Planner'), findsOneWidget);
      expect(find.text('Travel Planner Portal'), findsOneWidget);
      expect(find.text('ADMIN PORTAL'), findsOneWidget);
      expect(find.text('Đăng nhập hệ thống'), findsOneWidget);
      expect(find.text('Đăng nhập'), findsOneWidget);
      expect(find.text('Đăng ký ngay'), findsNothing);
      expect(find.byType(CustomPaint), findsWidgets);

      // bước 3: desktop chiều cao ngắn vẫn cuộn được, không overflow dọc
      tester.view.physicalSize = const Size(1280, 620);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      // bước 4: màn hẹp 480x800 chuyển sang header sóng dựng đứng
      tester.view.physicalSize = const Size(480, 800);
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.text('Travel Planner'), findsOneWidget);
      expect(find.text('Travel Planner Portal'), findsOneWidget);
      expect(find.text('Đăng nhập hệ thống'), findsOneWidget);
      expect(find.text('Đăng nhập'), findsOneWidget);
      expect(find.byType(ClipPath), findsOneWidget);
    },
  );
}
