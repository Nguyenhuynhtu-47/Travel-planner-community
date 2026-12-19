import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/splash/presentation/screens/splash_screen.dart';
import 'package:mobile/features/splash/presentation/widgets/landmark_painters.dart';

class MockAuthNotifier extends AuthNotifier {
  AuthStatus _mockStatus;
  bool _mockIsAuthenticated;

  MockAuthNotifier({
    AuthStatus status = AuthStatus.authenticated,
    bool isAuthenticated = true,
  }) : _mockStatus = status,
       _mockIsAuthenticated = isAuthenticated;

  @override
  AuthStatus get status => _mockStatus;

  @override
  bool get isAuthenticated => _mockIsAuthenticated;

  void setMockStatus(AuthStatus status, bool isAuthenticated) {
    _mockStatus = status;
    _mockIsAuthenticated = isAuthenticated;
    notifyListeners();
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('Minimalist SplashScreen UI & Wanderlog Style Tests', () {
    testWidgets(
      'TC-UI-APP-20: SplashScreen dựng lần đầu — giữ đúng animationDuration mặc định và tua tới 2500ms → logo, lời chào, icon danh thắng render đủ và không chồng lấp chữ ở mọi mốc',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.initial,
          isAuthenticated: false,
        );

        // Bước 1: animationDuration mặc định là 4800ms (+2.0s so với 2800ms cũ)
        final splash = SplashScreen(authNotifier: auth);
        expect(splash.animationDuration, const Duration(milliseconds: 4800));

        // Bước 2: dựng màn hình và tua trước một phần animation
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: SplashScreen(
              authNotifier: auth,
              animationDuration: const Duration(milliseconds: 4800),
            ),
          ),
        );
        await tester.pump(const Duration(milliseconds: 2500));

        // Brand Logo & Icon
        expect(find.byIcon(Icons.travel_explore_rounded), findsOneWidget);

        // Typography chào mừng và thương hiệu theo phong cách tối giản
        expect(find.text('Xin chào!'), findsOneWidget);
        expect(find.text('Cùng khám phá thế giới với'), findsOneWidget);
        expect(find.text('Travel Planner'), findsOneWidget);

        // Các CustomPaint danh thắng (Eiffel, Airplane, Pisa, Liberty, Balloon, Pin)
        expect(find.byType(CustomPaint), findsWidgets);

        // Bước 3: kiểm tra kích thước đã phóng to 25-30% so với trước
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 54 && w.height == 74,
          ),
          findsOneWidget,
        ); // Eiffel
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 66 && w.height == 58,
          ),
          findsOneWidget,
        ); // Airplane
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 48 && w.height == 72,
          ),
          findsOneWidget,
        ); // Pisa
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 52 && w.height == 74,
          ),
          findsOneWidget,
        ); // Liberty
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 52 && w.height == 70,
          ),
          findsOneWidget,
        ); // Balloon
        expect(
          find.byWidgetPredicate(
            (w) => w is SizedBox && w.width == 48 && w.height == 62,
          ),
          findsOneWidget,
        ); // Pin

        // Bước 4-6: ở các mốc 2500ms, 3500ms, 4200ms icon không chồng lấp chữ
        for (final ms in [2500, 3500, 4200]) {
          if (ms != 2500) {
            await tester.pump(const Duration(milliseconds: 1000));
          }

          final greetingRect = tester.getRect(find.text('Xin chào!'));
          final mottoRect = tester.getRect(
            find.text('Cùng khám phá thế giới với'),
          );
          final brandRect = tester.getRect(find.text('Travel Planner'));
          final logoRect = tester.getRect(
            find.byIcon(Icons.travel_explore_rounded),
          );

          final landmarkFinders = [
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is EiffelTowerPainter,
            ),
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is AirplanePainter,
            ),
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is PisaTowerPainter,
            ),
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is StatueOfLibertyPainter,
            ),
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is HotAirBalloonPainter,
            ),
            find.byWidgetPredicate(
              (w) => w is CustomPaint && w.painter is LocationPinPainter,
            ),
          ];

          for (final finder in landmarkFinders) {
            final element = finder.evaluate().first;
            final box = element.renderObject as RenderBox?;
            if (box == null || !box.hasSize) continue;
            final position = box.localToGlobal(Offset.zero);
            final landmarkRect = Rect.fromLTWH(
              position.dx,
              position.dy,
              box.size.width,
              box.size.height,
            );

            // Bảo đảm không giao cắt với chữ và logo
            expect(
              landmarkRect.overlaps(greetingRect),
              isFalse,
              reason: 'Landmark at $position overlaps "Xin chào!"',
            );
            expect(
              landmarkRect.overlaps(mottoRect),
              isFalse,
              reason:
                  'Landmark at $position overlaps "Cùng khám phá thế giới với"',
            );
            expect(
              landmarkRect.overlaps(brandRect),
              isFalse,
              reason: 'Landmark at $position overlaps "Travel Planner"',
            );
            expect(
              landmarkRect.overlaps(logoRect),
              isFalse,
              reason: 'Landmark at $position overlaps Logo',
            );
          }
        }
      },
    );

    testWidgets(
      'TC-UI-APP-21: SplashScreen trên màn hình nhỏ — PopScope chặn quay lại và dựng ở 320x568 → không còn thẻ vé cũ, không nút bấm, không tràn layout',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.initial,
          isAuthenticated: false,
        );

        Future<void> openSplash() async {
          // Gỡ cây cũ để animation khởi động lại từ đầu cho bước kế tiếp
          await tester.pumpWidget(const SizedBox.shrink());
          await tester.pump();
          await tester.pumpWidget(
            MaterialApp(
              theme: AppTheme.lightTheme,
              home: SplashScreen(
                authNotifier: auth,
                animationDuration: const Duration(milliseconds: 100),
              ),
            ),
          );
        }

        // Bước 1: điều hướng ngược bị vô hiệu hóa qua PopScope(canPop: false)
        await openSplash();
        final popScopeFinder = find.byWidgetPredicate(
          (w) => w is PopScope && w.canPop == false,
        );
        expect(popScopeFinder, findsOneWidget);

        // Bước 2: không còn thẻ vé cũ, đoạn văn dài hay các nút tương tác
        await tester.pump(const Duration(milliseconds: 80));
        expect(find.text('Đà Lạt Mộng Mơ'), findsNothing);
        expect(find.text('3 ngày 2 đêm · 8 địa điểm'), findsNothing);
        expect(find.text('Hành trình vạn dặm · Khám phá đam mê'), findsNothing);
        expect(find.textContaining('Lập kế hoạch thông minh'), findsNothing);

        expect(find.text('Tiếp tục'), findsNothing);
        expect(find.text('Đăng nhập'), findsNothing);
        expect(find.text('Đăng ký'), findsNothing);
        expect(find.byType(ElevatedButton), findsNothing);
        expect(find.byType(FilledButton), findsNothing);

        // Bước 3: thu màn hình về 320x568 rồi dựng lại → vẫn responsive, không lỗi
        tester.view.physicalSize = const Size(320, 568);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(() {
          tester.view.resetPhysicalSize();
          tester.view.resetDevicePixelRatio();
        });

        await openSplash();
        await tester.pump(const Duration(milliseconds: 80));

        expect(find.text('Travel Planner'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );
  });

  group('SplashScreen Synchronization & Navigation Logic', () {
    testWidgets(
      'TC-UI-APP-22: Đồng bộ splash và phiên đăng nhập — auth đã sẵn sàng khi animation kết thúc → onNavigate nhận isAuthenticated = true để về Home',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.authenticated,
          isAuthenticated: true,
        );

        bool? navigatedTarget;

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: SplashScreen(
              authNotifier: auth,
              animationDuration: const Duration(milliseconds: 300),
              onNavigate: (isAuth) {
                navigatedTarget = isAuth;
              },
            ),
          ),
        );

        // Mid-animation: should NOT navigate yet
        await tester.pump(const Duration(milliseconds: 150));
        expect(navigatedTarget, isNull);

        // Animation complete: should navigate with true
        await tester.pump(const Duration(milliseconds: 200));
        expect(navigatedTarget, isTrue);
      },
    );

    testWidgets(
      'TC-UI-APP-23: Đồng bộ splash và phiên đăng nhập — chưa xác thực khi animation kết thúc → onNavigate nhận isAuthenticated = false để tới Login',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.unauthenticated,
          isAuthenticated: false,
        );

        bool? navigatedTarget;

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: SplashScreen(
              authNotifier: auth,
              animationDuration: const Duration(milliseconds: 300),
              onNavigate: (isAuth) {
                navigatedTarget = isAuth;
              },
            ),
          ),
        );

        await tester.pump(const Duration(milliseconds: 350));
        expect(navigatedTarget, isFalse);
      },
    );

    testWidgets(
      'TC-UI-APP-24: Đồng bộ splash và phiên đăng nhập — auth vẫn initial khi animation xong → splash chờ auth resolve rồi điều hướng với true',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.initial,
          isAuthenticated: false,
        );

        bool? navigatedTarget;

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: SplashScreen(
              authNotifier: auth,
              animationDuration: const Duration(milliseconds: 200),
              onNavigate: (isAuth) {
                navigatedTarget = isAuth;
              },
            ),
          ),
        );

        // Animation completed at 200ms, but Auth is still initial
        await tester.pump(const Duration(milliseconds: 250));
        expect(navigatedTarget, isNull);

        // Now Auth resolves
        auth.setMockStatus(AuthStatus.authenticated, true);
        await tester.pump();

        expect(navigatedTarget, isTrue);
      },
    );

    testWidgets(
      'TC-UI-APP-25: Đồng bộ splash và phiên đăng nhập — auth xác thực sớm hơn animation → splash chờ tới mốc 500ms mới điều hướng',
      (tester) async {
        final auth = MockAuthNotifier(
          status: AuthStatus.initial,
          isAuthenticated: false,
        );

        bool? navigatedTarget;

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: SplashScreen(
              authNotifier: auth,
              animationDuration: const Duration(milliseconds: 500),
              onNavigate: (isAuth) {
                navigatedTarget = isAuth;
              },
            ),
          ),
        );

        // Auth resolves quickly at 100ms
        auth.setMockStatus(AuthStatus.authenticated, true);
        await tester.pump(const Duration(milliseconds: 100));

        // Animation is only at 200ms of 500ms -> MUST NOT navigate yet
        expect(navigatedTarget, isNull);

        // Animation completes at 500ms
        await tester.pump(const Duration(milliseconds: 450));
        expect(navigatedTarget, isTrue);
      },
    );
  });
}
