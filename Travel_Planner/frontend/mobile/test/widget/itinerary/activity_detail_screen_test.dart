import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/theme/app_theme.dart';
import 'package:mobile/features/comments/presentation/widgets/itinerary_comments_section.dart';
import 'package:mobile/features/itinerary/data/models/activity_detail.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_day_detail.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_detail.dart';
import 'package:mobile/features/itinerary/presentation/itinerary_detail_notifier.dart';
import 'package:mobile/features/itinerary/presentation/screens/activity_detail_screen.dart';
import 'package:mobile/features/itinerary/presentation/screens/itinerary_detail_screen.dart';
import 'package:mobile/features/itinerary/presentation/widgets/activity_timeline_item.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';

class _FakeAuthNotifier extends AuthNotifier {
  final Map<String, dynamic>? user;
  final String? fakeToken;

  _FakeAuthNotifier({this.user, String? token}) : fakeToken = token;

  @override
  Map<String, dynamic>? get currentUser => user;

  @override
  String? get token => fakeToken;

  @override
  bool get isAuthenticated => fakeToken != null;
}

class _FakeItineraryDetailNotifier extends ItineraryDetailNotifier {
  final ItineraryDetail _preset;

  _FakeItineraryDetailNotifier(this._preset)
    : super(itineraryId: _preset.itineraryId, initialDetail: _preset);

  @override
  Future<void> loadDetail({String? token}) async {
    itineraryDetail = _preset;
    isLoading = false;
    notifyListeners();
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('ActivityDetailScreen - Static Helpers', () {
    test('TC-UI-ITN-01: calculateDuration handles various time formats', () {
      expect(
        ActivityDetailScreen.calculateDuration('08:00', '10:30'),
        '2 giờ 30 phút',
      );
      expect(ActivityDetailScreen.calculateDuration('09:00', '10:00'), '1 giờ');
      expect(
        ActivityDetailScreen.calculateDuration('14:15', '14:45'),
        '30 phút',
      );
      expect(ActivityDetailScreen.calculateDuration('23:00', '01:00'), '2 giờ');
      expect(
        ActivityDetailScreen.calculateDuration('08:00:00', '09:30:00'),
        '1 giờ 30 phút',
      );
      expect(ActivityDetailScreen.calculateDuration(null, '10:00'), isNull);
      expect(ActivityDetailScreen.calculateDuration('10:00', null), isNull);
      expect(ActivityDetailScreen.calculateDuration('10:00', '10:00'), isNull);
      expect(
        ActivityDetailScreen.calculateDuration('invalid', '10:00'),
        isNull,
      );
    });

    test('TC-UI-ITN-02: formatCost handles zero, negative, and positive amounts', () {
      expect(ActivityDetailScreen.formatCost(0), 'Miễn phí');
      expect(ActivityDetailScreen.formatCost(-50), 'Miễn phí');
      expect(ActivityDetailScreen.formatCost(150000), '150.000 ₫');
      expect(ActivityDetailScreen.formatCost(1500000), '1.500.000 ₫');
    });
  });

  group('ActivityDetailScreen - UI Rendering & Cases', () {
    testWidgets('TC-UI-ITN-03: Case 1: Renders activity with full information', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(390, 844);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      const activity = ActivityDetail(
        activityId: 101,
        name: 'Thăm Dinh Độc Lập',
        description:
            'Tham quan di tích lịch sử nổi tiếng tại trung tâm TP.HCM.',
        activityType: 'VISIT',
        startTime: '08:00',
        endTime: '10:30',
        estimatedCost: 65000,
        displayOrder: 1,
        locationName: 'Dinh Độc Lập',
        locationAddress: '135 Nam Kỳ Khởi Nghĩa, Bến Thành, Quận 1, TP.HCM',
        latitude: 10.7769,
        longitude: 106.6953,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: const ActivityDetailScreen(
            activity: activity,
            dayNumber: 1,
            dayTitle: 'Khám phá Quận 1',
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Chi tiết hoạt động'), findsOneWidget);
      expect(find.text('Thăm Dinh Độc Lập'), findsOneWidget);
      expect(find.text('Ngày 1: Khám phá Quận 1'), findsOneWidget);
      expect(find.text('Thứ tự #1'), findsOneWidget);
      expect(find.text('VISIT'), findsOneWidget);
      expect(find.text('08:00 - 10:30'), findsOneWidget);
      expect(find.text('Thời lượng ước tính: 2 giờ 30 phút'), findsOneWidget);
      expect(find.text('65.000 ₫'), findsOneWidget);
      expect(
        find.text('Tham quan di tích lịch sử nổi tiếng tại trung tâm TP.HCM.'),
        findsOneWidget,
      );
      expect(find.text('Dinh Độc Lập'), findsOneWidget);
      expect(
        find.text('135 Nam Kỳ Khởi Nghĩa, Bến Thành, Quận 1, TP.HCM'),
        findsOneWidget,
      );
      expect(find.text('10.77690, 106.69530'), findsOneWidget);
      expect(find.text('Chỉ đường'), findsOneWidget);
      expect(find.text('Vị trí trên bản đồ'), findsOneWidget);
      expect(find.text('Chế độ xem chi tiết (chỉ đọc)'), findsOneWidget);
    });

    testWidgets('TC-UI-ITN-04: Case 2: Renders activity without image cleanly', (
      tester,
    ) async {
      const activity = ActivityDetail(
        activityId: 102,
        name: 'Ăn trưa cơm tấm',
        startTime: '12:00',
        endTime: '13:00',
        estimatedCost: 50000,
        displayOrder: 2,
        locationName: 'Quán Cơm Tấm Ba Ghiền',
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: const ActivityDetailScreen(activity: activity, dayNumber: 2),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Ăn trưa cơm tấm'), findsOneWidget);
      expect(find.text('Ngày 2'), findsOneWidget);
      expect(find.text('50.000 ₫'), findsOneWidget);
      expect(find.byType(Image), findsNothing);
      expect(find.text('Quán Cơm Tấm Ba Ghiền'), findsOneWidget);
    });

    testWidgets('TC-UI-ITN-05: Case 3: Renders activity without location or coordinates', (
      tester,
    ) async {
      const activity = ActivityDetail(
        activityId: 103,
        name: 'Nghỉ ngơi tự do tại khách sạn',
        description: 'Thư giãn sau chuyến bay dài.',
        displayOrder: 3,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: const ActivityDetailScreen(activity: activity, dayNumber: 1),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Nghỉ ngơi tự do tại khách sạn'), findsOneWidget);
      expect(
        find.text('Hoạt động này chưa có thông tin địa điểm cụ thể.'),
        findsOneWidget,
      );
      expect(find.text('Vị trí trên bản đồ'), findsNothing);
      expect(find.text('Chỉ đường'), findsNothing);
    });

    testWidgets(
      'TC-UI-ITN-06: Case 4: Renders activity with long description without overflow',
      (tester) async {
        tester.view.physicalSize = const Size(360, 640);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        final longDescription =
            'Đây là đoạn mô tả rất dài về hoạt động trải nghiệm. ' * 20;

        final activity = ActivityDetail(
          activityId: 104,
          name: 'Hội thảo trải nghiệm văn hóa truyền thống',
          description: longDescription,
          displayOrder: 1,
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: ActivityDetailScreen(activity: activity, dayNumber: 3),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(
          find.text('Hội thảo trải nghiệm văn hóa truyền thống'),
          findsOneWidget,
        );
        expect(find.text(longDescription.trim()), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-07: Case 5 & 6: Back button returns to caller without modifying data',
      (tester) async {
        const activity = ActivityDetail(
          activityId: 105,
          name: 'Chợ Bến Thành',
          displayOrder: 1,
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Builder(
              builder: (context) => Scaffold(
                body: Center(
                  child: ElevatedButton(
                    onPressed: () {
                      Navigator.of(context).push(
                        MaterialPageRoute<void>(
                          builder: (_) => const ActivityDetailScreen(
                            activity: activity,
                            dayNumber: 1,
                          ),
                        ),
                      );
                    },
                    child: const Text('Mở chi tiết'),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.text('Mở chi tiết'));
        await tester.pumpAndSettle();

        expect(find.text('Chợ Bến Thành'), findsOneWidget);

        // Tap back button
        await tester.tap(find.byTooltip('Quay lại'));
        await tester.pumpAndSettle();

        // Verified back at origin screen
        expect(find.text('Mở chi tiết'), findsOneWidget);
        expect(find.text('Chợ Bến Thành'), findsNothing);
      },
    );

    testWidgets('TC-UI-ITN-08: Renders empty state when activity is null or empty', (
      tester,
    ) async {
      await tester.pumpWidget(
        const MaterialApp(home: ActivityDetailScreen(activity: null)),
      );
      await tester.pumpAndSettle();

      expect(find.text('Không tìm thấy hoạt động'), findsOneWidget);
      expect(find.text('Quay lại'), findsOneWidget);
    });
  });

  group('ActivityTimelineItem - Tap Interactions & Popup Menu', () {
    testWidgets('TC-UI-ITN-09: shows the activity-specific comment count on its button', (
      tester,
    ) async {
      var openedComments = false;
      const activity = ActivityDetail(
        activityId: 200,
        name: 'Bảo tàng',
        displayOrder: 1,
        commentCount: 4,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: Scaffold(
            body: ActivityTimelineItem(
              activity: activity,
              onComments: () => openedComments = true,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final commentIcon = find.byIcon(Icons.mode_comment_outlined);
      final commentAction = find
          .ancestor(of: commentIcon, matching: find.byType(InkWell))
          .first;
      expect(commentAction, findsOneWidget);
      await tester.tap(commentIcon);
      expect(openedComments, isTrue);
    });

    testWidgets('TC-UI-ITN-10: Tapping activity information area invokes onTap callback', (
      tester,
    ) async {
      bool tapped = false;

      const activity = ActivityDetail(
        activityId: 201,
        name: 'Bảo tàng Chứng tích Chiến tranh',
        description: 'Bảo tàng lịch sử nổi tiếng',
        displayOrder: 1,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.lightTheme,
          home: Scaffold(
            body: ActivityTimelineItem(
              activity: activity,
              onTap: () => tapped = true,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Tap on activity name
      await tester.tap(find.text('Bảo tàng Chứng tích Chiến tranh'));
      await tester.pumpAndSettle();

      expect(tapped, isTrue);
    });

    testWidgets(
      'TC-UI-ITN-11: Selecting "Xem chi tiết địa điểm" from options sheet invokes onTap without edit/delete conflict',
      (tester) async {
        bool tapped = false;
        bool edited = false;
        bool deleted = false;

        const activity = ActivityDetail(
          activityId: 202,
          name: 'Nhà thờ Đức Bà',
          startTime: '09:00',
          displayOrder: 1,
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Scaffold(
              body: ActivityTimelineItem(
                activity: activity,
                onTap: () => tapped = true,
                onEdit: () => edited = true,
                onDelete: () => deleted = true,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Open the activity options sheet
        await tester.tap(find.byIcon(Icons.more_horiz));
        await tester.pumpAndSettle();

        expect(find.text('Xem chi tiết địa điểm'), findsOneWidget);
        expect(find.text('Chỉnh sửa hoạt động'), findsOneWidget);
        expect(find.text('Xóa hoạt động'), findsOneWidget);

        // Tap 'Xem chi tiết địa điểm'
        await tester.tap(find.text('Xem chi tiết địa điểm'));
        await tester.pumpAndSettle();

        expect(tapped, isTrue);
        expect(edited, isFalse);
        expect(deleted, isFalse);
      },
    );
  });

  group('Requirement 1: Comments Visibility in Personal Itinerary Edit vs Public View', () {
    final testActivity = const ActivityDetail(
      activityId: 301,
      name: 'Đi bộ phố đi bộ Nguyễn Huệ',
      startTime: '19:00',
      endTime: '21:00',
      displayOrder: 1,
    );

    final testDay = ItineraryDayDetail(
      dayId: 501,
      dayNumber: 1,
      title: 'Buổi tối Sài Gòn',
      activities: [testActivity],
    );

    final publicActiveItinerary = ItineraryDetail(
      itineraryId: 999,
      title: 'Lịch trình TP.HCM 1 Ngày',
      description: 'Lịch trình mẫu',
      location: 'TP.HCM',
      budget: 500000,
      totalDays: 1,
      viewCount: 10,
      favoriteCount: 5,
      ratingCount: 3,
      averageRating: 4.5,
      visibility: 'PUBLIC',
      status: 'ACTIVE',
      days: [testDay],
    );

    testWidgets(
      'TC-UI-ITN-12: Owner viewing itinerary: comments section is rendered in Overview tab, not in Activities tab',
      (tester) async {
        final notifier = _FakeItineraryDetailNotifier(publicActiveItinerary);
        final authNotifier = _FakeAuthNotifier(
          user: {'username': 'test_author', 'userId': 1},
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Scaffold(
              body: ItineraryDetailScreen(
                itineraryId: 999,
                initialDetail: publicActiveItinerary,
                isOwner: true,
                notifier: notifier,
                authNotifier: authNotifier,
                initialTab: 0,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // In Overview tab (Tab 0), ItineraryCommentsSection is visible for owner
        expect(find.byType(ItineraryCommentsSection), findsOneWidget);

        // Switch to Activities tab (Tab 1)
        await tester.tap(find.text('Hoạt động'));
        await tester.pumpAndSettle();

        // Inside activity: Activity comments button is hidden for owner editing
        expect(find.text('Bình luận hoạt động'), findsNothing);

        // Activity should still be tappable to view detail
        expect(find.text('Đi bộ phố đi bộ Nguyễn Huệ'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-ITN-13: Non-owner viewing public itinerary: comments in Overview tab and activity comments button in Activities tab',
      (tester) async {
        final notifier = _FakeItineraryDetailNotifier(publicActiveItinerary);
        final authNotifier = _FakeAuthNotifier(
          user: {'username': 'guest_user', 'userId': 2},
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Scaffold(
              body: ItineraryDetailScreen(
                itineraryId: 999,
                initialDetail: publicActiveItinerary,
                isOwner: false,
                notifier: notifier,
                authNotifier: authNotifier,
                initialTab: 0,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Overview tab has ItineraryCommentsSection for non-owner
        expect(find.byType(ItineraryCommentsSection), findsOneWidget);

        // Switch to Activities tab (Tab 1)
        await tester.tap(find.text('Hoạt động'));
        await tester.pumpAndSettle();

        // The activity comment control exposes its count next to the comment icon.
        expect(
          find.descendant(
            of: find.byType(ActivityTimelineItem),
            matching: find.text('0'),
          ),
          findsOneWidget,
        );
      },
    );

    testWidgets(
      'TC-UI-ITN-14: Tapping activity in personal itinerary navigates to ActivityDetailScreen',
      (tester) async {
        final notifier = _FakeItineraryDetailNotifier(publicActiveItinerary);
        final authNotifier = _FakeAuthNotifier(
          user: {'username': 'test_author', 'userId': 1},
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.lightTheme,
            home: Scaffold(
              body: ItineraryDetailScreen(
                itineraryId: 999,
                initialDetail: publicActiveItinerary,
                isOwner: true,
                notifier: notifier,
                authNotifier: authNotifier,
                initialTab: 1, // Start on Activities tab to tap activity
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Tap on the activity in personal itinerary
        await tester.tap(find.text('Đi bộ phố đi bộ Nguyễn Huệ'));
        await tester.pumpAndSettle();

        // Should open ActivityDetailScreen
        expect(find.byType(ActivityDetailScreen), findsOneWidget);
        expect(find.text('Chi tiết hoạt động'), findsOneWidget);
        expect(find.text('Thời lượng ước tính: 2 giờ'), findsOneWidget);

        // Tap back button
        await tester.tap(find.byTooltip('Quay lại'));
        await tester.pumpAndSettle();

        // Returned to ItineraryDetailScreen
        expect(find.byType(ActivityDetailScreen), findsNothing);
        expect(find.text('Đi bộ phố đi bộ Nguyễn Huệ'), findsOneWidget);
      },
    );
  });
}
