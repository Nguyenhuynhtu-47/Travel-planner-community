import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:mobile/core/constants/map_constants.dart';
import 'package:mobile/core/constants/map_tile_provider_config.dart';
import 'package:mobile/shared/widgets/app_base_map.dart';

void main() {
  group('Map Constants Verification', () {
    test(
    'TC-UI-PL-19: [checkpoint] MapConstants has neutral national geographic centroid fallba - gom 2 ca (19,20)',
    () async {
    // TC-UI-PL-19: MapConstants has neutral national geographic centroid fallba
    await (() async {
      // Confirms default coordinates point to the neutral national geographic centroid
      // of Vietnam (14.0583, 108.2772) rather than assuming any single fixed city (e.g. Da Nang 16.0544).
      expect(
          MapConstants.fallbackLatitude,
          equals(MapConstants.neutralCountryCentroidLatitude));
      expect(
          MapConstants.fallbackLongitude,
          equals(MapConstants.neutralCountryCentroidLongitude));
      expect(MapConstants.fallbackLatitude, equals(14.0583));
      expect(MapConstants.fallbackLongitude, equals(108.2772));
      expect(MapConstants.fallbackZoom, equals(6.0));
      expect(MapConstants.minZoom, equals(2.0));
      expect(MapConstants.maxZoom, equals(19.0));

      final coords = MapConstants.fallbackCoordinates;
      expect(coords.latitude, equals(14.0583));
      expect(coords.longitude, equals(108.2772));
    })();
    // TC-UI-PL-20: MapConstants has valid tile endpoint and attribution default
    await (() async {
      expect(MapConstants.tileUrlTemplate, contains('{z}'));
      expect(MapConstants.tileUrlTemplate, contains('{x}'));
      expect(MapConstants.tileUrlTemplate, contains('{y}'));
      expect(MapConstants.tileUrlTemplate, contains('cartocdn.com'));
      expect(MapConstants.tileAttribution, contains('OpenStreetMap'));
      expect(MapConstants.tileAttribution, contains('CARTO'));
      expect(MapConstants.defaultSubdomains, equals(['a', 'b', 'c', 'd']));
      expect(
          MapConstants.userAgentPackageName, equals('com.travelplanner.mobile'));
    })();
    },
  );});

  group('Tile Provider Configuration Separation & Attribution Metadata', () {
    test(
    'TC-UI-PL-21: [checkpoint] MapTileProviderConfig.defaultProvider loads from MapConstant - gom 3 ca (21,22,23)',
    () async {
    // TC-UI-PL-21: MapTileProviderConfig.defaultProvider loads from MapConstant
    await (() async {
      final config = MapTileProviderConfig.defaultProvider();
      expect(config.urlTemplate, equals(MapConstants.tileUrlTemplate));
      expect(config.attribution, equals(MapConstants.tileAttribution));
      expect(config.requiresAttribution, isTrue);
      expect(config.subdomains, equals(MapConstants.defaultSubdomains));
      expect(config.userAgentPackageName,
          equals(MapConstants.userAgentPackageName));
    })();
    // TC-UI-PL-22: MapTileProviderConfig allows switching providers without mod
    await (() async {
      final osmConfig = MapTileProviderConfig.openStreetMapDev();
      expect(osmConfig.urlTemplate, contains('tile.openstreetmap.org'));
      expect(osmConfig.attribution, equals('© OpenStreetMap contributors'));
      expect(osmConfig.requiresAttribution, isTrue);
      expect(osmConfig.subdomains, isEmpty);

      final cartoPositron = MapTileProviderConfig.carto(flavor: 'positron');
      expect(cartoPositron.urlTemplate, contains('positron'));
      expect(cartoPositron.requiresAttribution, isTrue);

      const customSelfHosted = MapTileProviderConfig(
        urlTemplate: 'https://tiles.example.com/{z}/{x}/{y}.png',
        attribution: '',
        requiresAttribution: false,
        subdomains: ['x', 'y'],
      );
      expect(customSelfHosted.requiresAttribution, isFalse);
    })();
    // TC-UI-PL-23: MapTileProviderConfig builds valid TileLayer and Attribution
    await (() async {
      final config = MapTileProviderConfig.defaultProvider();
      final tileLayer = config.buildTileLayer();
      expect(tileLayer.urlTemplate, equals(MapConstants.tileUrlTemplate));
      expect(tileLayer.subdomains, equals(MapConstants.defaultSubdomains));

      final attributionWidget = config.buildAttributionWidget();
      expect(attributionWidget, isA<RichAttributionWidget>());

      const emptyConfig = MapTileProviderConfig(
        urlTemplate: 'https://example.com/{z}/{x}/{y}.png',
        attribution: '',
        requiresAttribution: false,
      );
      expect(emptyConfig.buildAttributionWidget(), isA<SizedBox>());
    })();
    },
  );});

  group('Camera Centering Priority Hierarchy', () {
    testWidgets(
        'TC-UI-PL-24: [checkpoint] AppBaseMap thứ tự ưu tiên camera — centroid quốc gia mặc định, tọa độ caller thắng, initialCameraFit thắng tiếp (gom ca 24,25,26)',
        (WidgetTester tester) async {
      // bước 1 (ca 24): không truyền gì -> centroid 14.0583/108.2772 zoom 6
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(width: 400, height: 600, child: AppBaseMap()),
          ),
        ),
      );
      expect(find.byType(FlutterMap), findsOneWidget, reason: 'TC-UI-PL-24 bước 1');
      var m1 = tester.widget<FlutterMap>(find.byType(FlutterMap));
      expect(m1.options.initialCenter.latitude, equals(14.0583), reason: 'TC-UI-PL-24 bước 1 centroid lat');
      expect(m1.options.initialCenter.longitude, equals(108.2772), reason: 'TC-UI-PL-24 bước 1 centroid lon');
      expect(m1.options.initialZoom, equals(6.0), reason: 'TC-UI-PL-24 bước 1 zoom');

      // bước 2 (ca 25): caller-supplied coordinates thắng mặc định
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                initialCenter: const LatLng(10.8231, 106.6297),
                initialZoom: 14.0,
              ),
            ),
          ),
        ),
      );
      var m2 = tester.widget<FlutterMap>(find.byType(FlutterMap));
      expect(m2.options.initialCenter.latitude, equals(10.8231), reason: 'TC-UI-PL-25 bước 2');
      expect(m2.options.initialCenter.longitude, equals(106.6297), reason: 'TC-UI-PL-25 bước 2');
      expect(m2.options.initialZoom, equals(14.0), reason: 'TC-UI-PL-25 bước 2 zoom');

      // bước 3 (ca 26): initialCameraFit được nhận nguyên bản
      final cameraFit = CameraFit.bounds(
        bounds: LatLngBounds(const LatLng(10.0, 105.0), const LatLng(11.0, 106.0)),
      );
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(initialCameraFit: cameraFit),
            ),
          ),
        ),
      );
      var m3 = tester.widget<FlutterMap>(find.byType(FlutterMap));
      expect(m3.options.initialCameraFit, equals(cameraFit), reason: 'TC-UI-PL-26 bước 3');
    });
  });

  group('Mandatory Map Attribution Safety', () {
    testWidgets(
        'TC-UI-PL-27: Safe Design: showAttribution=false does NOT hide attribution when provider mandates it (CARTO/OSM)',
        (WidgetTester tester) async {
      // Verify that calling showAttribution = false during normal screen development
      // cannot accidentally hide legally required attribution on free providers.
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                showAttribution: false, // Attempt to disable attribution
              ),
            ),
          ),
        ),
      );

      // Attribution MUST still be present because default CARTO requires attribution
      expect(find.byType(RichAttributionWidget), findsOneWidget);
    });

    testWidgets(
        'TC-UI-PL-28: Safe Design: showAttribution=false works when provider does NOT mandate attribution',
        (WidgetTester tester) async {
      const privateConfig = MapTileProviderConfig(
        urlTemplate: 'https://private-tiles.example.com/{z}/{x}/{y}.png',
        attribution: '',
        requiresAttribution: false,
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                tileProviderConfig: privateConfig,
                showAttribution: false,
              ),
            ),
          ),
        ),
      );

      expect(find.byType(RichAttributionWidget), findsNothing);
    });

    testWidgets(
        'TC-UI-PL-29: Safe Design: customAttributionWidget replaces default badge when screen renders custom UI',
        (WidgetTester tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                customAttributionWidget: const Align(
                  alignment: Alignment.topLeft,
                  child: Text('Custom Legal Attribution Footer'),
                ),
              ),
            ),
          ),
        ),
      );

      expect(find.text('Custom Legal Attribution Footer'), findsOneWidget);
      expect(find.byType(RichAttributionWidget), findsNothing);
    });

    testWidgets(
        'TC-UI-PL-30: AttributionAlignment allows repositioning attribution badge to bottomLeft',
        (WidgetTester tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                attributionAlignment: AttributionAlignment.bottomLeft,
              ),
            ),
          ),
        ),
      );

      final widget =
          tester.widget<RichAttributionWidget>(find.byType(RichAttributionWidget));
      expect(widget.alignment, equals(AttributionAlignment.bottomLeft));
    });
  });

  group('Non-Blocking Behavior & Extensibility', () {
    testWidgets('TC-UI-PL-31: AppBaseMap renders additional children layers above tiles',
        (WidgetTester tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(
                children: const [
                  Positioned(
                    top: 16,
                    left: 16,
                    child: Text('Overlay Banner Test'),
                  ),
                ],
              ),
            ),
          ),
        ),
      );

      expect(find.text('Overlay Banner Test'), findsOneWidget);
    });

    testWidgets(
        'TC-UI-PL-32: AppBaseMap operates without location permission or GPS prompts',
        (WidgetTester tester) async {
      // Confirms map canvas renders without triggering any permission dialogs or platform channels
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 600,
              child: AppBaseMap(),
            ),
          ),
        ),
      );

      expect(find.byType(FlutterMap), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });
}
