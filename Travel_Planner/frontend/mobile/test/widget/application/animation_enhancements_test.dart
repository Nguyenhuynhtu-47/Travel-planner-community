import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/explore/data/models/itinerary_summary.dart';
import 'package:mobile/features/explore/presentation/widgets/itinerary_card.dart';
import 'package:mobile/features/explore/presentation/widgets/search_bar_pill.dart';
import 'package:mobile/shared/widgets/app_empty_state.dart';
import 'package:mobile/shared/widgets/app_primary_button.dart';
import 'package:mobile/shared/widgets/app_text_field.dart';

void main() {
  group('Animation Enhancements - Shared Widgets', () {
    testWidgets(
      'TC-UI-APP-01: Nút chính ở trạng thái tải — bấm nút hoặc tắt animation → chữ và vòng quay crossfade đúng thứ tự, vẫn hiển thị khi disableAnimations',
      (tester) async {
        bool isLoading = false;

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: StatefulBuilder(
                builder: (context, setState) {
                  return AppPrimaryButton(
                    text: 'Đăng nhập',
                    isLoading: isLoading,
                    onPressed: () => setState(() => isLoading = true),
                  );
                },
              ),
            ),
          ),
        );

        // Bước 1: chưa tải thì chỉ render nhãn chữ, không có vòng quay
        expect(find.text('Đăng nhập'), findsOneWidget);
        expect(find.byType(CircularProgressIndicator), findsNothing);

        // Bước 2: bấm nút để chuyển sang trạng thái tải
        await tester.tap(find.text('Đăng nhập'));
        await tester.pump(); // Start animation frame

        // Pump giữa quá trình chuyển tiếp
        await tester.pump(const Duration(milliseconds: 75));

        // Bước 3: sau khi crossfade ổn định thì vòng quay xuất hiện
        await tester.pump(const Duration(milliseconds: 150));
        expect(find.byType(CircularProgressIndicator), findsOneWidget);

        // Bước 4: gỡ cây cũ rồi bơm lại với disableAnimations = true
        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
        await tester.pumpWidget(
          const MaterialApp(
            home: MediaQuery(
              data: MediaQueryData(disableAnimations: true),
              child: Scaffold(
                body: AppPrimaryButton(
                  text: 'Lưu',
                  isLoading: true,
                  onPressed: null,
                ),
              ),
            ),
          ),
        );

        await tester.pump();
        expect(find.byType(CircularProgressIndicator), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-APP-02: Trường mật khẩu đổi trạng thái hiển thị — bấm nút mắt → icon và tooltip đảo chiều sau animation',
      (tester) async {
        final controller = TextEditingController(text: 'secret123');

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: AppTextField(
                label: 'Mật khẩu',
                controller: controller,
                isPassword: true,
              ),
            ),
          ),
        );

        expect(find.byIcon(Icons.visibility_off_outlined), findsOneWidget);

        // Bấm nút đổi trạng thái hiển thị
        await tester.tap(find.byTooltip('Hiện mật khẩu'));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 150));

        expect(find.byIcon(Icons.visibility_outlined), findsOneWidget);
        expect(find.byTooltip('Ẩn mật khẩu'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-APP-03: Trạng thái trống render icon scale-in — sau 200ms → tiêu đề, message và Transform animation tồn tại',
      (tester) async {
        await tester.pumpWidget(
          const MaterialApp(
            home: Scaffold(
              body: AppEmptyState(
                title: 'Không có dữ liệu',
                message: 'Danh sách đang trống',
                icon: Icons.inbox_outlined,
              ),
            ),
          ),
        );

        expect(find.text('Không có dữ liệu'), findsOneWidget);
        expect(find.byIcon(Icons.inbox_outlined), findsOneWidget);

        await tester.pump(const Duration(milliseconds: 200));
        expect(find.byType(Transform), findsWidgets);
      },
    );

    testWidgets(
      'TC-UI-APP-04: Thanh tìm kiếm đổi trạng thái — gõ văn bản rồi bấm bộ lọc → nút xóa và badge đếm filter xuất hiện theo animation',
      (tester) async {
        final controller = TextEditingController();
        int filterCount = 0;

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: StatefulBuilder(
                builder: (context, setState) {
                  return SearchBarPill(
                    controller: controller,
                    activeFilterCount: filterCount,
                    onFilterTap: () => setState(() => filterCount = 2),
                  );
                },
              ),
            ),
          ),
        );

        // Bước 1: khởi đầu chưa có nút xóa và chưa có badge
        expect(find.byIcon(Icons.close_rounded), findsNothing);
        expect(find.text('2'), findsNothing);

        // Bước 2: gõ văn bản -> nút xóa xuất hiện kèm animation
        controller.text = 'Đà Lạt';
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 150));
        expect(find.byIcon(Icons.close_rounded), findsOneWidget);

        // Bước 3: bấm bộ lọc -> badge xuất hiện qua scale transition
        await tester.tap(find.byTooltip('Bộ lọc'));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 180));
        expect(find.text('2'), findsOneWidget);
      },
    );

    testWidgets(
      'TC-UI-APP-05: Thẻ lịch trình hỗ trợ thích — chạm icon tim → callback onFavoriteTap chạy sau micro-scale interaction',
      (tester) async {
        bool favoriteTapped = false;

        final summary = ItinerarySummary(
          itineraryId: 101,
          title: 'Chuyến đi Đà Lạt mộng mơ',
          description: '3 ngày 2 đêm',
          coverImage: '',
          location: 'Đà Lạt',
          totalDays: 3,
          budget: 2500000,
          averageRating: 4.8,
          ratingCount: 12,
          favoriteCount: 5,
          viewCount: 150,
        );

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: SingleChildScrollView(
                child: ItineraryCard(
                  itinerary: summary,
                  onFavoriteTap: () => favoriteTapped = true,
                ),
              ),
            ),
          ),
        );

        expect(find.byIcon(Icons.favorite_border_rounded), findsOneWidget);

        // Chạm nút yêu thích hình tim
        await tester.tap(find.byIcon(Icons.favorite_border_rounded));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 150));

        expect(favoriteTapped, isTrue);
      },
    );
  });
}
