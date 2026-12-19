import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/sync/app_sync_bus.dart';
import 'package:mobile/core/sync/auto_refresh_lifecycle_mixin.dart';

class TestAutoRefreshWidget extends StatefulWidget {
  final VoidCallback onRefreshCalled;
  final Duration throttleInterval;
  final Set<SyncDomain> domains;

  const TestAutoRefreshWidget({
    super.key,
    required this.onRefreshCalled,
    this.throttleInterval = const Duration(seconds: 4),
    this.domains = const {SyncDomain.posts},
  });

  @override
  TestAutoRefreshWidgetState createState() => TestAutoRefreshWidgetState();
}

class TestAutoRefreshWidgetState extends State<TestAutoRefreshWidget>
    with AutoRefreshLifecycleMixin<TestAutoRefreshWidget> {
  int refreshCallCount = 0;

  @override
  Set<SyncDomain> get syncDomains => widget.domains;

  @override
  Duration get minRefreshInterval => widget.throttleInterval;

  @override
  Future<void> onRefreshData({bool isBackground = false}) async {
    setState(() {
      refreshCallCount++;
    });
    widget.onRefreshCalled();
  }

  @override
  Widget build(BuildContext context) {
    return Text('Refresh count: $refreshCallCount');
  }
}

void main() {
  group('AutoRefreshLifecycleMixin Widget Tests', () {
    late AppSyncBus bus;

    setUp(() {
      bus = AppSyncBus.instance;
      bus.reset();
    });

    testWidgets(
      'TC-UI-APP-06: Màn hình dùng AutoRefreshLifecycleMixin — domain stale, đổi tab, bus emit và app resumed → chỉ làm mới khi hết throttle, force luôn bỏ qua chặn',
      (tester) async {
        Future<TestAutoRefreshWidgetState> pumpHarness({
          Duration throttleInterval = const Duration(seconds: 4),
        }) async {
          // Mỗi bước dựng lại màn hình nên phải reset trạng thái sync của bus
          bus.reset();
          await tester.pumpWidget(const SizedBox.shrink());
          await tester.pump();
          await tester.pumpWidget(
            MaterialApp(
              home: TestAutoRefreshWidget(
                onRefreshCalled: () {},
                throttleInterval: throttleInterval,
              ),
            ),
          );

          final state = tester.state<TestAutoRefreshWidgetState>(
            find.byType(TestAutoRefreshWidget),
          );
          return state;
        }

        // Bước 1: domain mặc định đang stale thì onRefreshData được gọi một lần
        final staleState = await pumpHarness(
          throttleInterval: const Duration(seconds: 5),
        );
        await staleState.refreshIfStale(isBackground: true);
        await tester.pump();

        expect(staleState.refreshCallCount, 1);
        expect(find.text('Refresh count: 1'), findsOneWidget);

        // Bước 2: invalid lại rồi gọi ngay trong ngưỡng throttle thì bị bỏ qua
        bus.markStale(SyncDomain.posts);
        await staleState.refreshIfStale(isBackground: true);
        expect(staleState.refreshCallCount, 1);

        // Bước 3: force = true luôn vượt qua ngưỡng throttle
        await staleState.refreshIfStale(isBackground: true, force: true);
        expect(staleState.refreshCallCount, 2);

        // Bước 4: sự kiện AppSyncBus cho domain đăng ký cũng kích hoạt làm mới
        final busState = await pumpHarness(throttleInterval: Duration.zero);
        await busState.refreshIfStale(isBackground: true);
        expect(busState.refreshCallCount, 1);

        AppSyncBus.emitPostCreated({'postId': 123});
        await tester.pump(const Duration(milliseconds: 50));
        expect(busState.refreshCallCount, 2);

        // Bước 5: app quay lại foreground với domain stale → background refresh
        final resumeState = await pumpHarness(throttleInterval: Duration.zero);
        await resumeState.refreshIfStale(isBackground: true);
        expect(resumeState.refreshCallCount, 1);

        bus.markStale(SyncDomain.posts);

        // App chuyển sang resumed
        tester.binding.handleAppLifecycleStateChanged(
          AppLifecycleState.resumed,
        );
        await tester.pump(const Duration(milliseconds: 50));
        expect(resumeState.refreshCallCount, 2);
      },
    );
  });
}
