import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:travel_planner_web/core/constants/map_constants.dart';
import 'package:travel_planner_web/shared/widgets/web_map_view.dart';

void main() {
  group('Flutter Web - CARTO Basemaps API Key Unit Tests', () {
    test('TC-UI-PL-108: Ghép API key CARTO — key trống, URL chưa có query, đã có query, có placeholder hoặc đã mang sẵn key → trả template đúng và không nhân đôi key', () {
      // bước 1: key rỗng hoặc null thì giữ nguyên template
      const template =
          'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png';
      expect(MapConstants.appendApiKey(template, apiKey: null), equals(template));
      expect(MapConstants.appendApiKey(template, apiKey: ''), equals(template));
      expect(MapConstants.appendApiKey(template, apiKey: '  '), equals(template));

      // bước 2: URL chưa có query thì nối bằng ?key=
      final withQuery = MapConstants.appendApiKey(
        template,
        apiKey: 'web-carto-key',
      );
      expect(
        withQuery,
        equals(
          'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png?key=web-carto-key',
        ),
      );

      // bước 3: URL đã có query thì nối bằng &key=
      const parametrized =
          'https://example.com/tiles/{z}/{x}/{y}.png?layer=standard';
      final appended = MapConstants.appendApiKey(parametrized, apiKey: 'key_123');
      expect(
        appended,
        equals('https://example.com/tiles/{z}/{x}/{y}.png?layer=standard&key=key_123'),
      );

      // bước 4: placeholder {key} và {apiKey} được thay trực tiếp
      const template1 = 'https://example.com/tiles/{z}/{x}/{y}.png?token={key}';
      expect(
        MapConstants.appendApiKey(template1, apiKey: 'tok1'),
        equals('https://example.com/tiles/{z}/{x}/{y}.png?token=tok1'),
      );

      const template2 = 'https://example.com/tiles/{z}/{x}/{y}.png?token={apiKey}';
      expect(
        MapConstants.appendApiKey(template2, apiKey: 'tok2'),
        equals('https://example.com/tiles/{z}/{x}/{y}.png?token=tok2'),
      );

      // bước 5: template đã mang sẵn key thì không bị chèn thêm key thứ hai
      const preconfigured =
          'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png?key=preconfigured';
      expect(
        MapConstants.appendApiKey(preconfigured, apiKey: 'ignored_key'),
        equals(preconfigured),
      );
    });

    test('TC-UI-PL-109: Trạng thái cấu hình CARTO — môi trường test không có key bơm vào → hasCartoApiKey false và isCartoApiKeyMissing true', () {
      expect(MapConstants.hasCartoApiKey, isFalse);
      expect(MapConstants.isCartoApiKeyMissing, isTrue);
    });
  });

  group('Flutter Web - WebMapView API Key Banner Widget Tests', () {
    testWidgets(
        'TC-UI-PL-110: WebMapView thiếu API key — khởi tạo bản đồ chưa cấu hình → banner hướng dẫn xuất hiện rồi ẩn được bằng nút đóng',
        (WidgetTester tester) async {
      await tester.pumpWidget(
        const MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 800,
              height: 600,
              child: WebMapView(),
            ),
          ),
        ),
      );

      // bước 1: Verify canvas rendered
      expect(find.byType(FlutterMap), findsOneWidget);

      // bước 2: Verify missing API key banner rendered
      expect(
        find.text('Chưa cấu hình CARTO Basemaps API Key'),
        findsOneWidget,
      );
      expect(
        find.text(
          'Bản đồ nền yêu cầu API Key. Khởi chạy với: --dart-define=CARTO_API_KEY=<key>',
        ),
        findsOneWidget,
      );
      expect(
        find.text('Lấy key miễn phí tại carto.com/basemaps/apikey'),
        findsOneWidget,
      );

      // bước 3: Tap close button on banner
      await tester.tap(find.byTooltip('Đóng thông báo'));
      await tester.pump();

      expect(
        find.text('Chưa cấu hình CARTO Basemaps API Key'),
        findsNothing,
      );
    });

    testWidgets(
        'TC-UI-PL-111: WebMapView nhận marker và controls — truyền markers/showControls → vẫn render marker, nút zoom và attribution',
        (WidgetTester tester) async {
      final marker = Marker(
        point: const LatLng(10.7769, 106.7009),
        child: const Icon(Icons.place, color: Colors.red),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 800,
              height: 600,
              child: WebMapView(
                markers: [marker],
                showControls: true,
              ),
            ),
          ),
        ),
      );

      // Verify marker is rendered
      expect(find.byIcon(Icons.place), findsOneWidget);

      // Verify zoom controls are rendered
      expect(find.byTooltip('Phóng to'), findsOneWidget);
      expect(find.byTooltip('Thu nhỏ'), findsOneWidget);

      // Verify attribution is rendered
      expect(find.text(MapConstants.tileAttribution), findsOneWidget);
    });
  });
}
