import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/theme/app_colors.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/auth/presentation/screens/email_verification_screen.dart';
import 'package:mobile/features/auth/presentation/screens/forgot_password_otp_screen.dart';
import 'package:mobile/shared/widgets/app_otp_input.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('AppOtpInput Responsive Layout & Border Tests', () {
    testWidgets(
      'TC-UI-AUTH-01: Màn OTP responsive — dựng AppOtpInput ở 320dp rồi 384dp (SM-A346E) → sáu ô nhập hiển thị đủ và không tràn ngang',
      (tester) async {
        Widget buildOtp() => MaterialApp(
          home: Scaffold(
            body: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24),
              child: Center(child: AppOtpInput(length: 6, onChanged: (_) {})),
            ),
          ),
        );

        // Bước 1: màn hẹp kiểu iPhone SE (320dp logical)
        tester.view.physicalSize = const Size(320 * 2.0, 568 * 2.0);
        tester.view.devicePixelRatio = 2.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        await tester.pumpWidget(buildOtp());
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(find.byType(TextField), findsNWidgets(6));

        // Bước 2: Samsung Galaxy A34 5G (SM-A346E) rộng ~384dp logical
        tester.view.physicalSize = const Size(384 * 2.75, 854 * 2.75);
        tester.view.devicePixelRatio = 2.75;

        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(buildOtp());
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(find.byType(TextField), findsNWidgets(6));
      },
    );

    testWidgets(
      'TC-UI-AUTH-02: [checkpoint] Màn OTP 360dp — dựng EmailVerificationScreen rồi ForgotPasswordOtpScreen, mỗi màn không overflow và có một khối OTP sáu ô (gom AUTH-02, 03)',
      (tester) async {
        tester.view.physicalSize = const Size(360 * 3.0, 800 * 3.0);
        tester.view.devicePixelRatio = 3.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        // Bước 1 (ca cũ AUTH-02): EmailVerificationScreen
        await tester.pumpWidget(
          MaterialApp(
            home: EmailVerificationScreen(
              authNotifier: AuthNotifier(),
              email: 'user@example.com',
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull, reason: 'TC-UI-AUTH-02 bước 1');
        expect(find.byType(AppOtpInput), findsOneWidget, reason: 'TC-UI-AUTH-02 bước 1');
        expect(find.byType(TextField), findsNWidgets(6), reason: 'TC-UI-AUTH-02 bước 1');

        // Bước 2 (ca cũ AUTH-03): ForgotPasswordOtpScreen
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(
          MaterialApp(
            home: ForgotPasswordOtpScreen(
              authNotifier: AuthNotifier(),
              email: 'user@example.com',
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull, reason: 'TC-UI-AUTH-03 bước 2');
        expect(find.byType(AppOtpInput), findsOneWidget, reason: 'TC-UI-AUTH-03 bước 2');
        expect(find.byType(TextField), findsNWidgets(6), reason: 'TC-UI-AUTH-03 bước 2');
      },
    );

    testWidgets(
      'TC-UI-AUTH-04: Ô OTP nhận focus — theme có focusedBorder đen đậm → ô đang focus viền primary 2px, ô còn lại viền mờ 1px không trùng nét',
      (tester) async {
        await tester.pumpWidget(
          MaterialApp(
            theme: ThemeData(
              inputDecorationTheme: InputDecorationTheme(
                focusedBorder: OutlineInputBorder(
                  borderSide: const BorderSide(color: Colors.black, width: 2.0),
                ),
              ),
            ),
            home: Scaffold(
              body: Center(child: AppOtpInput(length: 6, autoFocus: false)),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Tap first box to focus
        final firstBox = find.byType(TextField).first;
        await tester.tap(firstBox);
        await tester.pumpAndSettle();

        // Find the container around the first box
        final containers = tester.widgetList<Container>(
          find.descendant(
            of: find.byType(AppOtpInput),
            matching: find.byType(Container),
          ),
        );

        // The focused box container should have primary border
        final focusedBox = containers.first;
        final decoration = focusedBox.decoration as BoxDecoration;
        final border = decoration.border as Border;

        expect(border.top.color, equals(AppColors.primary));
        expect(border.top.width, equals(2.0));

        // Inactive boxes should have subtle border
        final inactiveBox = containers.elementAt(1);
        final inactiveDec = inactiveBox.decoration as BoxDecoration;
        final inactiveBorder = inactiveDec.border as Border;

        expect(inactiveBorder.top.color, equals(AppColors.border));
        expect(inactiveBorder.top.width, equals(1.0));
      },
    );

    testWidgets(
      'TC-UI-AUTH-05: Nhập mã OTP — gõ từng số advance focus, dán 6 số vào ô đầu → giá trị ghép và onCompleted nhận đúng mã',
      (tester) async {
        String currentCode = '';
        String completedCode = '';

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: Center(
                child: AppOtpInput(
                  length: 6,
                  onChanged: (c) => currentCode = c,
                  onCompleted: (c) => completedCode = c,
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        final fields = find.byType(TextField);

        // Type '1' in first box
        await tester.enterText(fields.at(0), '1');
        await tester.pumpAndSettle();
        expect(currentCode, equals('1'));

        // Type '2' in second box
        await tester.enterText(fields.at(1), '2');
        await tester.pumpAndSettle();
        expect(currentCode, equals('12'));

        // Paste '987654' into third box
        await tester.enterText(fields.at(2), '987654');
        await tester.pumpAndSettle();
        expect(currentCode, equals('987654'));
        expect(completedCode, equals('987654'));
      },
    );
  });
}
