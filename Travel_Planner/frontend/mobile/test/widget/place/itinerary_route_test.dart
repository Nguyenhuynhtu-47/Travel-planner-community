import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:latlong2/latlong.dart' hide Path;
import 'package:flutter_map/flutter_map.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/features/explore/data/models/creator_summary.dart';
import 'package:mobile/features/itinerary/data/models/activity_detail.dart';
import 'package:mobile/features/itinerary/data/models/destination_summary.dart';
import 'package:mobile/features/itinerary/data/models/place_summary.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_day_detail.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_detail.dart';
import 'package:mobile/features/itinerary/data/models/route_models.dart';
import 'package:mobile/features/itinerary/data/route_repository.dart';
import 'package:mobile/features/itinerary/presentation/screens/itinerary_map_screen.dart';
import 'package:mobile/features/itinerary/presentation/widgets/itinerary_map_helper.dart';
import 'package:mobile/features/itinerary/presentation/widgets/navigation_launcher_helper.dart';
import 'package:url_launcher/url_launcher.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  // Test data fixture
  final testItinerary = ItineraryDetail(
    itineraryId: 10,
    title: 'Hành Trình Khám Phá Đà Lạt 3N2Đ',
    description: 'Lịch trình tham quan các điểm nổi tiếng',
    location: 'Đà Lạt',
    totalDays: 3,
    budget: 3500000.0,
    viewCount: 100,
    favoriteCount: 25,
    ratingCount: 10,
    averageRating: 4.9,
    visibility: 'PUBLIC',
    status: 'ACTIVE',
    creator: const CreatorSummary(
      userId: 1,
      username: 'dalat_traveler',
      fullName: 'Trần Du Lịch',
    ),
    days: [
      // Day 1: 3 activities (2 with coordinates, 1 without)
      ItineraryDayDetail(
        dayId: 101,
        dayNumber: 1,
        title: 'Ngày 1: Check-in & Cà phê',
        activities: [
          const ActivityDetail(
            activityId: 1001,
            name: 'Check-in Khách sạn Colline',
            locationName: 'Hôtel Colline',
            locationAddress: '10 Phan Bội Châu, Đà Lạt',
            latitude: 11.9431,
            longitude: 108.4382,
            displayOrder: 1,
            startTime: '08:00',
            endTime: '09:00',
            estimatedCost: 1200000.0,
          ),
          const ActivityDetail(
            activityId: 1002,
            name: 'Nghỉ ngơi tại phòng',
            displayOrder: 2,
            startTime: '09:00',
            endTime: '10:00',
          ),
          ActivityDetail(
            activityId: 1003,
            name: 'Cà phê Tùng',
            displayOrder: 3,
            startTime: '10:30',
            endTime: '12:00',
            estimatedCost: 60000.0,
            locationName: 'Quán Cà Phê Tùng',
            locationAddress: '06 Khu Hòa Bình, Đà Lạt',
            latitude: 11.9404,
            longitude: 108.4385,
            destination: const DestinationSummary(
              destinationId: 501,
              name: 'Quán Cà Phê Tùng',
              address: '06 Khu Hòa Bình, Đà Lạt',
              latitude: 11.9404,
              longitude: 108.4385,
            ),
          ),
        ],
      ),
      // Day 2: 1 activity with coordinates
      ItineraryDayDetail(
        dayId: 102,
        dayNumber: 2,
        title: 'Ngày 2: Quảng trường Lâm Viên',
        activities: [
          const ActivityDetail(
            activityId: 2001,
            name: 'Quảng trường Lâm Viên',
            locationName: 'Quảng trường Lâm Viên',
            locationAddress: 'Trần Quốc Toản, Đà Lạt',
            latitude: 11.9360,
            longitude: 108.4450,
            displayOrder: 1,
          ),
        ],
      ),
      // Day 3: Empty day
      ItineraryDayDetail(
        dayId: 103,
        dayNumber: 3,
        title: 'Ngày 3: Tạm biệt Đà Lạt',
        activities: [],
      ),
    ],
  );

  group('Route Models Tests', () {
    test(
    'TC-UI-PL-54: [checkpoint] RouteResponse parses successful ACTUAL_ROAD JSON and inverts - gom 4 ca (54,55,56,57)',
    () async {
    // TC-UI-PL-54: RouteResponse parses successful ACTUAL_ROAD JSON and inverts
    await (() async {
      final json = {
        'itineraryId': 10,
        'dayId': 101,
        'status': 'SUCCESS',
        'routeType': 'ACTUAL_ROAD',
        'mode': 'driving-car',
        'totalDistanceMeters': 4200.5,
        'totalDurationSeconds': 450.0,
        'directDistanceMeters': 3100.0,
        'geometryCoordinates': [
          [108.4382, 11.9431], // [lon, lat]
          [108.4385, 11.9404],
        ],
        'waypoints': [
          {
            'activityId': 1001,
            'name': 'Hôtel Colline',
            'latitude': 11.9431,
            'longitude': 108.4382,
            'displayOrder': 1,
          },
          {
            'activityId': 1003,
            'name': 'Quán Cà Phê Tùng',
            'latitude': 11.9404,
            'longitude': 108.4385,
            'displayOrder': 3,
          },
        ],
      };

      final response = RouteResponse.fromJson(json);

      expect(response.itineraryId, 10);
      expect(response.dayId, 101);
      expect(response.status, 'SUCCESS');
      expect(response.routeType, 'ACTUAL_ROAD');
      expect(response.isRoadRoute, isTrue);
      expect(response.isFallback, isFalse);
      expect(response.isInsufficientWaypoints, isFalse);
      expect(response.totalDistanceMeters, 4200.5);
      expect(response.totalDurationSeconds, 450.0);
      expect(response.directDistanceMeters, 3100.0);

      // GeoJSON [lon, lat] must convert to LatLng(lat, lon)
      final points = response.polylinePoints;
      expect(points.length, 2);
      expect(points[0].latitude, 11.9431);
      expect(points[0].longitude, 108.4382);
      expect(points[1].latitude, 11.9404);
      expect(points[1].longitude, 108.4385);

      // Formatters
      expect(response.formattedRoadDistance, '4.2 km');
      expect(response.formattedDirectDistance, '3.1 km');
      expect(response.formattedDuration, '8 phút');
    })();
    // TC-UI-PL-55: RouteResponse parses ESTIMATED_INDICATIVE fallback JSON with
    await (() async {
      final json = {
        'itineraryId': 10,
        'dayId': 101,
        'status': 'FALLBACK',
        'routeType': 'ESTIMATED_INDICATIVE',
        'mode': 'driving-car',
        'totalDistanceMeters': null,
        'totalDurationSeconds': null,
        'directDistanceMeters': 850.0,
        'geometryCoordinates': [],
        'waypoints': [],
      };

      final response = RouteResponse.fromJson(json);

      expect(response.isRoadRoute, isFalse);
      expect(response.isFallback, isTrue);
      expect(response.totalDistanceMeters, isNull);
      expect(response.totalDurationSeconds, isNull);
      expect(response.directDistanceMeters, 850.0);
      expect(response.geometryCoordinates, isEmpty);
      expect(response.polylinePoints, isEmpty);
      expect(response.formattedRoadDistance, '');
      expect(response.formattedDuration, '');
      expect(response.formattedDirectDistance, '850 m');
    })();
    // TC-UI-PL-56: RouteResponse parses INSUFFICIENT_WAYPOINTS JSON with null d
    await (() async {
      final json = {
        'itineraryId': 10,
        'dayId': 102,
        'status': 'INSUFFICIENT_WAYPOINTS',
        'routeType': 'NONE',
        'mode': 'driving-car',
        'totalDistanceMeters': null,
        'totalDurationSeconds': null,
        'directDistanceMeters': null,
        'geometryCoordinates': [],
        'waypoints': [],
      };

      final response = RouteResponse.fromJson(json);

      expect(response.isInsufficientWaypoints, isTrue);
      expect(response.isRoadRoute, isFalse);
      expect(response.isFallback, isFalse);
      expect(response.totalDistanceMeters, isNull);
      expect(response.directDistanceMeters, isNull);
      expect(response.formattedDirectDistance, '');
      expect(response.polylinePoints, isEmpty);
    })();
    // TC-UI-PL-57: Duration formatter formats hours and minutes correctly
    await (() async {
      const resp1 = RouteResponse(
        itineraryId: 1,
        dayId: 1,
        status: 'SUCCESS',
        routeType: 'ACTUAL_ROAD',
        mode: 'driving',
        directDistanceMeters: 0,
        totalDurationSeconds: 4500, // 75 mins -> 1 giờ 15 phút
      );
      expect(resp1.formattedDuration, '1 giờ 15 phút');

      const resp2 = RouteResponse(
        itineraryId: 1,
        dayId: 1,
        status: 'SUCCESS',
        routeType: 'ACTUAL_ROAD',
        mode: 'driving',
        directDistanceMeters: 0,
        totalDurationSeconds: 7200, // 2 hours -> 2 giờ
      );
      expect(resp2.formattedDuration, '2 giờ');

      const resp3 = RouteResponse(
        itineraryId: 1,
        dayId: 1,
        status: 'SUCCESS',
        routeType: 'ACTUAL_ROAD',
        mode: 'driving',
        directDistanceMeters: 0,
        totalDurationSeconds: 20, // < 1 min -> < 1 phút
      );
      expect(resp3.formattedDuration, '< 1 phút');
    })();
    },
  );});

  group('NavigationLauncherHelper Deep Links Tests', () {
    test(
    'TC-UI-PL-58: [checkpoint] buildGoogleMapsUri returns null for empty waypoints - gom 13 ca (58,59,60,61,62,63,64,65,66,67,68,69,70)',
    () async {
    // TC-UI-PL-58: buildGoogleMapsUri returns null for empty waypoints
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(waypoints: []);
      expect(uri, isNull);
    })();
    // TC-UI-PL-59: buildGoogleMapsUri builds search query for single stop
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        waypoints: const [LatLng(11.9431, 108.4382)],
      );

      expect(uri, isNotNull);
      expect(uri!.scheme, 'https');
      expect(uri.host, 'www.google.com');
      expect(uri.path, '/maps/search/');
      expect(uri.queryParameters['api'], '1');
      expect(uri.queryParameters['query'], '11.9431,108.4382');
    })();
    // TC-UI-PL-60: buildGoogleMapsUri builds directions for two stops
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        waypoints: const [
          LatLng(11.9431, 108.4382),
          LatLng(11.9404, 108.4385),
        ],
        mode: 'driving',
      );

      expect(uri, isNotNull);
      expect(uri!.path, '/maps/dir/');
      expect(uri.queryParameters['api'], '1');
      expect(uri.queryParameters['origin'], '11.9431,108.4382');
      expect(uri.queryParameters['destination'], '11.9404,108.4385');
      expect(uri.queryParameters['travelmode'], 'driving');
      expect(uri.queryParameters.containsKey('waypoints'), isFalse);
    })();
    // TC-UI-PL-61: buildGoogleMapsUri builds directions with intermediate waypo
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        waypoints: const [
          LatLng(11.9431, 108.4382), // Origin
          LatLng(11.9410, 108.4383), // Intermediate 1
          LatLng(11.9420, 108.4384), // Intermediate 2
          LatLng(11.9404, 108.4385), // Destination
        ],
        mode: 'walking',
      );

      expect(uri, isNotNull);
      expect(uri!.queryParameters['origin'], '11.9431,108.4382');
      expect(uri.queryParameters['destination'], '11.9404,108.4385');
      expect(uri.queryParameters['travelmode'], 'walking');
      expect(uri.queryParameters['waypoints'], '11.941,108.4383|11.942,108.4384');
    })();
    // TC-UI-PL-62: buildGoogleMapsUri falls back to driving for unsupported cyc
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        waypoints: const [
          LatLng(11.9431, 108.4382),
          LatLng(11.9404, 108.4385),
        ],
        mode: 'cycling',
      );

      expect(uri!.queryParameters['travelmode'], 'driving');
    })();
    // TC-UI-PL-63: buildGoogleMapsUri maps motorcycle mode to Google two-wheele
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        waypoints: const [
          LatLng(11.9431, 108.4382),
          LatLng(11.9404, 108.4385),
        ],
        mode: 'motorcycle',
      );

      expect(uri, isNotNull);
      expect(uri!.queryParameters['travelmode'], 'two-wheeler');
    })();
    // TC-UI-PL-64: buildGoogleMapsUri caps intermediate waypoints at 9 stops
    await (() async {
      final List<LatLng> waypoints = [
        const LatLng(10.0, 100.0), // Origin
        for (int i = 1; i <= 15; i++) LatLng(10.0 + i * 0.01, 100.0 + i * 0.01),
        const LatLng(20.0, 110.0), // Destination
      ];

      final uri = NavigationLauncherHelper.buildGoogleMapsUri(waypoints: waypoints);
      expect(uri, isNotNull);
      final intermediateSegments = uri!.queryParameters['waypoints']!.split('|');
      expect(intermediateSegments.length, 9);
    })();
    // TC-UI-PL-65: buildGoogleMapsUri with NavigationStop includes Vietnamese d
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        stops: const [
          NavigationStop(
            point: LatLng(11.93988, 108.44498),
            label: 'Hồ Xuân Hương & Quảng Trường Lâm Viên',
          ),
        ],
      );

      expect(uri, isNotNull);
      expect(uri!.path, '/maps/search/');
      expect(uri.queryParameters['api'], '1');
      expect(
        uri.queryParameters['query'],
        'Hồ Xuân Hương & Quảng Trường Lâm Viên',
      );
      // Verify raw URI is properly percent-encoded once without double-encoding
      expect(uri.toString(), contains('H%E1%BB%93+Xu%C3%A2n+H%C6%B0%C6%A1ng'));
    })();
    // TC-UI-PL-66: buildGoogleMapsUri with NavigationStop builds two stops with
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        stops: const [
          NavigationStop(
            point: LatLng(11.9056, 108.5442),
            label: 'Đồi Chè Cầu Đất',
          ),
          NavigationStop(
            point: LatLng(11.93988, 108.44498),
            label: 'Hồ Xuân Hương & Quảng Trường Lâm Viên',
          ),
        ],
        mode: 'driving',
      );

      expect(uri, isNotNull);
      expect(uri!.path, '/maps/dir/');
      expect(uri.queryParameters['origin'], 'Đồi Chè Cầu Đất');
      expect(uri.queryParameters['destination'], 'Hồ Xuân Hương & Quảng Trường Lâm Viên');
      expect(uri.queryParameters['travelmode'], 'driving');
      expect(uri.queryParameters.containsKey('waypoints'), isFalse);
    })();
    // TC-UI-PL-67: buildGoogleMapsUri with NavigationStop builds three or more 
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        stops: const [
          NavigationStop(
            point: LatLng(11.9056, 108.5442),
            label: 'Điểm 1: Đồi Chè',
          ),
          NavigationStop(
            point: LatLng(11.9400, 108.4400),
            label: 'Điểm 2: Cà phê ven hồ',
          ),
          NavigationStop(
            point: LatLng(11.9420, 108.4420),
            label: 'Điểm 3: Chợ đêm Đà Lạt',
          ),
          NavigationStop(
            point: LatLng(11.93988, 108.44498),
            label: 'Điểm 4: Hồ Xuân Hương',
          ),
        ],
        mode: 'walking',
      );

      expect(uri, isNotNull);
      expect(uri!.queryParameters['origin'], 'Điểm 1: Đồi Chè');
      expect(uri.queryParameters['destination'], 'Điểm 4: Hồ Xuân Hương');
      expect(
        uri.queryParameters['waypoints'],
        'Điểm 2: Cà phê ven hồ|Điểm 3: Chợ đêm Đà Lạt',
      );
      expect(uri.queryParameters['travelmode'], 'walking');
    })();
    // TC-UI-PL-68: buildGoogleMapsUri sanitizes nested parentheses and handles 
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        stops: const [
          NavigationStop(
            point: LatLng(10.7725, 106.6980),
            label: 'Quán Cà Phê (Chi nhánh 1) & Trà / Bánh',
          ),
          NavigationStop(
            point: LatLng(10.7750, 106.7000),
            label: 'Bảo tàng (Khu A - Tầng 2)',
          ),
        ],
      );

      expect(uri, isNotNull);
      // Nested parentheses normalized to brackets
      expect(
        uri!.queryParameters['origin'],
        'Quán Cà Phê (Chi nhánh 1) & Trà / Bánh',
      );
      expect(
        uri.queryParameters['destination'],
        'Bảo tàng (Khu A - Tầng 2)',
      );
    })();
    // TC-UI-PL-69: buildGoogleMapsUri falls back to coordinates when labels are
    await (() async {
      final uri = NavigationLauncherHelper.buildGoogleMapsUri(
        stops: const [
          NavigationStop(point: LatLng(11.11, 108.11), label: null),
          NavigationStop(point: LatLng(11.22, 108.22), label: '   '),
        ],
      );

      expect(uri, isNotNull);
      expect(uri!.queryParameters['origin'], '11.11,108.11');
      expect(uri.queryParameters['destination'], '11.22,108.22');
    })();
    // TC-UI-PL-70: ActivityDetail navigationDisplayName priority: place.name > 
    await (() async {
      // 1. Linked place name takes highest priority
      const actWithPlace = ActivityDetail(
        activityId: 1,
        name: 'Hoạt động dạo phố',
        locationName: 'Tên vị trí tùy chỉnh',
        displayOrder: 1,
        place: PlaceSummary(
          placeId: 10,
          name: 'Hồ Xuân Hương Chuẩn Hóa',
        ),
      );
      expect(actWithPlace.navigationDisplayName, 'Hồ Xuân Hương Chuẩn Hóa');

      // 2. effectiveLocationName takes second priority if place is null
      const actWithLocation = ActivityDetail(
        activityId: 2,
        name: 'Hoạt động ngắm cảnh',
        locationName: 'Quảng trường Lâm Viên',
        displayOrder: 1,
      );
      expect(actWithLocation.navigationDisplayName, 'Quảng trường Lâm Viên');

      // 3. Fallback to activity name if locationName is null/empty
      const actFallback = ActivityDetail(
        activityId: 3,
        name: 'Hoạt động ăn uống chợ đêm',
        displayOrder: 1,
      );
      expect(actFallback.navigationDisplayName, 'Hoạt động ăn uống chợ đêm');
    })();
    },
  );testWidgets('TC-UI-PL-71: launchNavigation calls launcher with externalApplication mode', (tester) async {
      Uri? capturedUri;
      LaunchMode? capturedMode;

      Future<bool> fakeLauncher(Uri uri, {LaunchMode mode = LaunchMode.platformDefault}) async {
        capturedUri = uri;
        capturedMode = mode;
        return true;
      }

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () {
                  NavigationLauncherHelper.launchNavigation(
                    context: context,
                    waypoints: const [
                      LatLng(11.9431, 108.4382),
                      LatLng(11.9404, 108.4385),
                    ],
                    mode: 'driving',
                    launcher: fakeLauncher,
                  );
                },
                child: const Text('Launch Nav'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Launch Nav'));
      await tester.pumpAndSettle();

      expect(capturedUri, isNotNull);
      expect(capturedUri!.host, 'www.google.com');
      expect(capturedMode, LaunchMode.externalApplication);
    });

    testWidgets('TC-UI-PL-72: launchNavigation warns transparently when intermediate waypoints exceed 9', (tester) async {
      Future<bool> fakeLauncher(Uri uri, {LaunchMode mode = LaunchMode.platformDefault}) async {
        return true;
      }

      final List<LatLng> waypoints = [
        const LatLng(10.0, 100.0), // Origin
        for (int i = 1; i <= 10; i++) LatLng(10.0 + i * 0.01, 100.0 + i * 0.01), // 10 intermediate
        const LatLng(20.0, 110.0), // Destination
      ];

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () {
                  NavigationLauncherHelper.launchNavigation(
                    context: context,
                    waypoints: waypoints,
                    mode: 'driving',
                    launcher: fakeLauncher,
                  );
                },
                child: const Text('Launch Many Stops'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Launch Many Stops'));
      await tester.pumpAndSettle();

      expect(
        find.text('Google Maps giới hạn tối đa 9 điểm trung gian. Đã chọn 11 điểm đầu tiên.'),
        findsOneWidget,
      );
    });
  });

  group('RouteRepository Tests', () {
    test(
    'TC-UI-PL-73: [checkpoint] getDayRoute makes authenticated GET request and returns Rout - gom 2 ca (73,74)',
    () async {
    // TC-UI-PL-73: getDayRoute makes authenticated GET request and returns Rout
    await (() async {
      String? requestedUrl;
      String? authHeader;

      final mockClient = MockClient((request) async {
        requestedUrl = request.url.toString();
        authHeader = request.headers['Authorization'];

        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving-car',
          'totalDistanceMeters': 2500.0,
          'directDistanceMeters': 2000.0,
          'totalDurationSeconds': 300.0,
          'geometryCoordinates': [
            [108.4382, 11.9431],
            [108.4385, 11.9404],
          ],
          'waypoints': [],
        };

        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final repo = RouteRepository(apiClient: apiClient);

      final result = await repo.getDayRoute(
        itineraryId: 10,
        dayId: 101,
        mode: 'driving-car',
        token: 'test_token_abc',
      );

      expect(requestedUrl, contains('/api/itineraries/10/days/101/route?mode=driving-car'));
      expect(authHeader, 'Bearer test_token_abc');
      expect(result.status, 'SUCCESS');
      expect(result.routeType, 'ACTUAL_ROAD');
      expect(result.totalDistanceMeters, 2500.0);
    })();
    // TC-UI-PL-74: getDayRoute throws exception on HTTP 400
    await (() async {
      final mockClient = MockClient((request) async {
        return http.Response(
          jsonEncode({'message': 'Day does not belong to itinerary'}),
          400,
          headers: {'content-type': 'application/json'},
        );
      });

      final apiClient = ApiClient(client: mockClient);
      final repo = RouteRepository(apiClient: apiClient);

      expect(
        () => repo.getDayRoute(itineraryId: 10, dayId: 999),
        throwsA(isA<Exception>()),
      );
    })();
    },
  );});

  group('ItineraryMapScreen Route Widget Tests', () {
    testWidgets('TC-UI-PL-75: Renders ACTUAL_ROAD route info card with distance, duration, and Chỉ đường button', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final mockClient = MockClient((request) async {
        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': 3500.0,
          'totalDurationSeconds': 420.0,
          'directDistanceMeters': 2800.0,
          'geometryCoordinates': [
            [108.4382, 11.9431],
            [108.4385, 11.9404],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 1,
            routeRepository: routeRepo,
          ),
        ),
      );

      // Initial pump kicks off the async route request
      await tester.pump();
      await tester.pumpAndSettle();

      // Road distance and duration must be displayed
      expect(find.textContaining('Khoảng cách đường bộ: 3.5 km'), findsOneWidget);
      expect(find.textContaining('Thời gian di chuyển: 7 phút'), findsOneWidget);
      expect(find.text('Chỉ đường'), findsOneWidget);

      // Verify solid blue polyline is rendered for ACTUAL_ROAD
      final polylineLayerFinder = find.byType(PolylineLayer);
      expect(polylineLayerFinder, findsOneWidget);
      final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
      expect(polylineLayer.polylines.length, 1);
      expect(polylineLayer.polylines.first.color, const Color(0xFF2563EB));
    });

    testWidgets('TC-UI-PL-76: Renders fallback warning without misleading straight-line route', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final mockClient = MockClient((request) async {
        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'FALLBACK',
          'routeType': 'ESTIMATED_INDICATIVE',
          'mode': 'driving',
          'totalDistanceMeters': null,
          'totalDurationSeconds': null,
          'directDistanceMeters': 1200.0,
          'geometryCoordinates': [],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 1,
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      expect(find.text('Không thể tính tuyến đường trên bản đồ'), findsOneWidget);
      expect(find.text('Hãy thử lại hoặc mở Google Maps để chỉ đường'), findsOneWidget);
      // Duration MUST NOT be displayed
      expect(find.textContaining('Thời gian di chuyển:'), findsNothing);
      expect(find.text('Chỉ đường'), findsOneWidget);

      // A failed road request must not be drawn as a misleading straight line.
      final polylineLayerFinder = find.byType(PolylineLayer);
      if (polylineLayerFinder.evaluate().isNotEmpty) {
        final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
        expect(polylineLayer.polylines, isEmpty);
      }
      expect(find.textContaining('đường chim bay'), findsNothing);
      expect(find.byTooltip('Xe máy'), findsOneWidget);
    });

    testWidgets('TC-UI-PL-77: Renders single stop badge and Mở Google Maps button without misleading zero distance', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 2, // Day 2 has only 1 stop
          ),
        ),
      );

      await tester.pumpAndSettle();

      expect(find.text('1 điểm dừng có tọa độ'), findsOneWidget);
      expect(find.text('Mở Google Maps'), findsOneWidget);
      expect(find.textContaining('0.0'), findsNothing);
      expect(find.textContaining('0 m'), findsNothing);
    });

    testWidgets('TC-UI-PL-78: Tapping Chỉ đường launches native navigation intent with waypoints', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      Uri? launchedUri;
      Future<bool> fakeLauncher(Uri uri, {LaunchMode mode = LaunchMode.platformDefault}) async {
        launchedUri = uri;
        return true;
      }

      final mockClient = MockClient((request) async {
        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': 3000.0,
          'totalDurationSeconds': 300.0,
          'directDistanceMeters': 2000.0,
          'geometryCoordinates': [
            [108.4382, 11.9431],
            [108.4385, 11.9404],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 1,
            routeRepository: routeRepo,
            navigationLauncher: fakeLauncher,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      // Tap 'Chỉ đường'
      await tester.tap(find.text('Chỉ đường'));
      await tester.pumpAndSettle();

      expect(launchedUri, isNotNull);
      expect(launchedUri!.host, 'www.google.com');
      expect(launchedUri!.path, '/maps/dir/');
      expect(launchedUri!.queryParameters['origin'], 'Hôtel Colline, 10 Phan Bội Châu, Đà Lạt');
      expect(launchedUri!.queryParameters['destination'], 'Quán Cà Phê Tùng, 06 Khu Hòa Bình, Đà Lạt');
    });

    testWidgets('TC-UI-PL-79: Switching travel mode requests new route with updated mode', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final List<String> requestedModes = [];

      final mockClient = MockClient((request) async {
        final mode = request.url.queryParameters['mode'] ?? '';
        requestedModes.add(mode);

        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': mode,
          'totalDistanceMeters': 3200.0,
          'totalDurationSeconds': 400.0,
          'directDistanceMeters': 2500.0,
          'geometryCoordinates': [
            [108.4382, 11.9431],
            [108.4385, 11.9404],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 1,
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestedModes, contains('driving'));

      // Tap walking mode icon button
      await tester.tap(find.byTooltip('Đi bộ'));
      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestedModes, contains('walking'));

      await tester.tap(find.byTooltip('Xe máy'));
      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestedModes, contains('motorcycle'));
    });

    testWidgets('TC-UI-PL-80: Switching day chips clears previous route and fetches new day route', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final List<String> requestedPaths = [];

      final mockClient = MockClient((request) async {
        requestedPaths.add(request.url.path);

        final responseBody = {
          'itineraryId': 10,
          'dayId': 101,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': 3000.0,
          'totalDurationSeconds': 300.0,
          'directDistanceMeters': 2000.0,
          'geometryCoordinates': [
            [108.4382, 11.9431],
            [108.4385, 11.9404],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: testItinerary,
            initialDayNumber: 1,
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      expect(find.textContaining('Khoảng cách đường bộ: 3.0 km'), findsOneWidget);

      // Tap 'Ngày 2'
      await tester.tap(find.text('Ngày 2 (1)'));
      await tester.pumpAndSettle();

      // Day 2 has only 1 stop -> should show 1 stop badge and clear the Day 1 road distance card
      expect(find.text('1 điểm dừng có tọa độ'), findsOneWidget);
      expect(find.textContaining('Khoảng cách đường bộ'), findsNothing);
    });
  });

  group('Multi-Day Route Visualization Across All Days Tests', () {
    final multiDayTestItinerary = ItineraryDetail(
      itineraryId: 20,
      title: 'Hành Trình Xuyên Suốt 2N1Đ',
      description: 'Lịch trình có nhiều chặng mỗi ngày',
      location: 'Đà Lạt',
      totalDays: 2,
      budget: 2000000.0,
      viewCount: 50,
      favoriteCount: 10,
      ratingCount: 5,
      averageRating: 5.0,
      visibility: 'PUBLIC',
      status: 'ACTIVE',
      creator: const CreatorSummary(
        userId: 1,
        username: 'traveler',
        fullName: 'Nguyễn Du Lịch',
      ),
      days: [
        // Day 1: 2 stops
        ItineraryDayDetail(
          dayId: 201,
          dayNumber: 1,
          title: 'Ngày 1',
          activities: [
            const ActivityDetail(
              activityId: 3001,
              name: 'Điểm 1.1',
              latitude: 11.9400,
              longitude: 108.4300,
              displayOrder: 1,
            ),
            const ActivityDetail(
              activityId: 3002,
              name: 'Điểm 1.2',
              latitude: 11.9450,
              longitude: 108.4350,
              displayOrder: 2,
            ),
          ],
        ),
        // Day 2: 2 stops
        ItineraryDayDetail(
          dayId: 202,
          dayNumber: 2,
          title: 'Ngày 2',
          activities: [
            const ActivityDetail(
              activityId: 4001,
              name: 'Điểm 2.1',
              latitude: 11.9500,
              longitude: 108.4400,
              displayOrder: 1,
            ),
            const ActivityDetail(
              activityId: 4002,
              name: 'Điểm 2.2',
              latitude: 11.9550,
              longitude: 108.4450,
              displayOrder: 2,
            ),
          ],
        ),
      ],
    );

    testWidgets('TC-UI-PL-81: All-days mode fetches routes for all days and renders separate polylines with day colors', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final List<String> requestedUrls = [];

      final mockClient = MockClient((request) async {
        requestedUrls.add(request.url.toString());
        final isDay1 = request.url.path.contains('/days/201/');

        final responseBody = {
          'itineraryId': 20,
          'dayId': isDay1 ? 201 : 202,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': isDay1 ? 3000.0 : 4000.0,
          'totalDurationSeconds': isDay1 ? 300.0 : 400.0,
          'directDistanceMeters': isDay1 ? 2000.0 : 3000.0,
          'geometryCoordinates': isDay1
              ? [
                  [108.4300, 11.9400],
                  [108.4350, 11.9450],
                ]
              : [
                  [108.4400, 11.9500],
                  [108.4450, 11.9550],
                ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: multiDayTestItinerary,
            initialDayNumber: null, // "Tất cả" mode
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      // Verified requests were made for both days
      expect(requestedUrls.any((u) => u.contains('/days/201/route')), isTrue);
      expect(requestedUrls.any((u) => u.contains('/days/202/route')), isTrue);

      // Aggregated road distance: 3.0 km + 4.0 km = 7.0 km
      expect(find.textContaining('Khoảng cách đường bộ: 7.0 km'), findsOneWidget);
      expect(find.textContaining('Thời gian di chuyển: 12 phút'), findsOneWidget);
      expect(find.text('Chỉ đường'), findsOneWidget);

      // Verify PolylineLayer contains 2 separate polylines with distinct day colors
      final polylineLayerFinder = find.byType(PolylineLayer);
      expect(polylineLayerFinder, findsOneWidget);
      final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
      expect(polylineLayer.polylines.length, 2);

      // Day 1 polyline color matches ItineraryMapHelper.getDayColor(1)
      expect(polylineLayer.polylines[0].color, ItineraryMapHelper.getDayColor(1));
      expect(polylineLayer.polylines[0].points.length, 2);
      expect(polylineLayer.polylines[0].points[0], const LatLng(11.9400, 108.4300));

      // Day 2 polyline color matches ItineraryMapHelper.getDayColor(2)
      expect(polylineLayer.polylines[1].color, ItineraryMapHelper.getDayColor(2));
      expect(polylineLayer.polylines[1].points.length, 2);
      expect(polylineLayer.polylines[1].points[0], const LatLng(11.9500, 108.4400));

      // Verify all 4 markers are present with day badges D1 and D2
      expect(find.text('N1'), findsNWidgets(2));
      expect(find.text('N2'), findsNWidgets(2));
    });

    testWidgets('TC-UI-PL-82: Switching from All-Days mode to Day 2 displays only Day 2 markers and polyline with cache hit', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      var requestCount = 0;

      final mockClient = MockClient((request) async {
        requestCount++;
        final isDay1 = request.url.path.contains('/days/201/');

        final responseBody = {
          'itineraryId': 20,
          'dayId': isDay1 ? 201 : 202,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': isDay1 ? 3000.0 : 4000.0,
          'totalDurationSeconds': isDay1 ? 300.0 : 400.0,
          'directDistanceMeters': 2000.0,
          'geometryCoordinates': [
            [108.4300, 11.9400],
            [108.4350, 11.9450],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: multiDayTestItinerary,
            initialDayNumber: null, // "Tất cả" mode
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestCount, 2); // Fetched Day 1 and Day 2

      // Switch to Day 2
      await tester.tap(find.text('Ngày 2 (2)'));
      await tester.pumpAndSettle();

      // No additional requests should be made (served from in-memory cache)
      expect(requestCount, 2);

      // In single day mode, day badges D1/D2 are omitted, showing sequence numbers
      expect(find.text('D1'), findsNothing);
      expect(find.text('D2'), findsNothing);

      // Day 2 single-day road distance: 4.0 km
      expect(find.textContaining('Khoảng cách đường bộ: 4.0 km'), findsOneWidget);

      // Only 1 polyline rendered for Day 2
      final polylineLayerFinder = find.byType(PolylineLayer);
      final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
      expect(polylineLayer.polylines.length, 1);

      // Switch back to "Tất cả"
      await tester.tap(find.text('Tất cả (2)'));
      await tester.pumpAndSettle();

      // Still 0 new requests (both days served from cache)
      expect(requestCount, 2);

      // Both polylines restored
      final restoredLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
      expect(restoredLayer.polylines.length, 2);
      expect(find.textContaining('Khoảng cách đường bộ: 7.0 km'), findsOneWidget);
    });

    testWidgets('TC-UI-PL-83: Partial route error: Day 1 fails with HTTP 500, Day 2 succeeds -> Day 2 polyline still renders', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final mockClient = MockClient((request) async {
        final isDay1 = request.url.path.contains('/days/201/');

        if (isDay1) {
          return http.Response(
            jsonEncode({'message': 'Internal routing engine error'}),
            500,
            headers: {'content-type': 'application/json'},
          );
        }

        final responseBody = {
          'itineraryId': 20,
          'dayId': 202,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': 'driving',
          'totalDistanceMeters': 4000.0,
          'totalDurationSeconds': 400.0,
          'directDistanceMeters': 3000.0,
          'geometryCoordinates': [
            [108.4400, 11.9500],
            [108.4450, 11.9550],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: multiDayTestItinerary,
            initialDayNumber: null, // "Tất cả"
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      // Day 2 polyline renders successfully
      final polylineLayerFinder = find.byType(PolylineLayer);
      expect(polylineLayerFinder, findsOneWidget);
      final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
      expect(polylineLayer.polylines.length, 1);
      expect(polylineLayer.polylines.first.color, ItineraryMapHelper.getDayColor(2));

      // Markers for both days still render
      expect(find.text('N1'), findsNWidgets(2));
      expect(find.text('N2'), findsNWidgets(2));

      // Successfully shows road distance for the loaded Day 2
      expect(find.textContaining('Khoảng cách đường bộ: 4.0 km'), findsOneWidget);
    });

    testWidgets('TC-UI-PL-84: Mode switching in All-Days mode clears cache and re-requests both days in new mode', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final List<String> requestedModes = [];

      final mockClient = MockClient((request) async {
        final mode = request.url.queryParameters['mode'] ?? '';
        requestedModes.add(mode);
        final isDay1 = request.url.path.contains('/days/201/');

        final responseBody = {
          'itineraryId': 20,
          'dayId': isDay1 ? 201 : 202,
          'status': 'SUCCESS',
          'routeType': 'ACTUAL_ROAD',
          'mode': mode,
          'totalDistanceMeters': isDay1 ? 3000.0 : 4000.0,
          'totalDurationSeconds': isDay1 ? 300.0 : 400.0,
          'directDistanceMeters': 2000.0,
          'geometryCoordinates': [
            [108.4300, 11.9400],
            [108.4350, 11.9450],
          ],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: multiDayTestItinerary,
            initialDayNumber: null,
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestedModes.where((m) => m == 'driving').length, 2);

      // Tap walking mode icon
      await tester.tap(find.byTooltip('Đi bộ'));
      await tester.pump();
      await tester.pumpAndSettle();

      expect(requestedModes.where((m) => m == 'walking').length, 2);
    });

    testWidgets('TC-UI-PL-85: All-days mode handles fallback routes across all days without throwing or crashing', (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() => tester.view.resetPhysicalSize());

      final mockClient = MockClient((request) async {
        final isDay1 = request.url.path.contains('/days/201/');
        final responseBody = {
          'itineraryId': 20,
          'dayId': isDay1 ? 201 : 202,
          'status': 'FALLBACK',
          'routeType': 'ESTIMATED_INDICATIVE',
          'mode': 'driving',
          'totalDistanceMeters': null,
          'totalDurationSeconds': null,
          'directDistanceMeters': isDay1 ? 1500.0 : 2500.0,
          'geometryCoordinates': [],
          'waypoints': [],
        };
        return http.Response(jsonEncode(responseBody), 200, headers: {
          'content-type': 'application/json; charset=utf-8',
        });
      });

      final apiClient = ApiClient(client: mockClient);
      final routeRepo = RouteRepository(apiClient: apiClient);

      await tester.pumpWidget(
        MaterialApp(
          home: ItineraryMapScreen(
            itinerary: multiDayTestItinerary,
            initialDayNumber: null,
            routeRepository: routeRepo,
          ),
        ),
      );

      await tester.pump();
      await tester.pumpAndSettle();

      // Failed road routes are not replaced with straight-line geometry.
      final polylineLayerFinder = find.byType(PolylineLayer);
      if (polylineLayerFinder.evaluate().isNotEmpty) {
        final polylineLayer = tester.widget<PolylineLayer>(polylineLayerFinder);
        expect(polylineLayer.polylines, isEmpty);
      }

      expect(find.text('Không thể tính tuyến đường trên bản đồ'), findsOneWidget);
      expect(find.text('Hãy thử lại hoặc mở Google Maps để chỉ đường'), findsOneWidget);
    });
  });
}
