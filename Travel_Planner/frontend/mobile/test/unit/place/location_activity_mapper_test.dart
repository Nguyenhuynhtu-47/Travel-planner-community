import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/itinerary/data/helpers/location_activity_mapper.dart';
import 'package:mobile/features/location/data/models/location_search_result.dart';

void main() {
  group('LocationActivityMapper Unit Tests', () {
    test(
      'TC-FE-UNIT-PL-05: Map location sang CreateActivityRequest — Internal Place ép null tọa độ, External POI và Manual Pin giữ nguyên tọa độ cùng provider',
      () {
        // Bước 1: Internal Place — canonicalPlaceId được trích, tọa độ ép null để tránh HTTP 400.
        const internalPlace = LocationSearchResult(
          placeId: 'place_42',
          name: 'Dinh Độc Lập',
          formattedAddress: '135 Nam Kỳ Khởi Nghĩa, Quận 1',
          provider: 'SYSTEM',
          type: 'place',
          latitude: 10.7770,
          longitude: 106.6953,
        );

        final internalRequest = LocationActivityMapper.toCreateRequest(
          location: internalPlace,
          name: 'Tham quan Dinh Độc Lập',
          description: 'Chụp ảnh và tìm hiểu lịch sử',
          startTime: '09:00',
          endTime: '11:30',
          cost: 65000,
        );

        expect(internalRequest.name, 'Tham quan Dinh Độc Lập');
        expect(internalRequest.description, 'Chụp ảnh và tìm hiểu lịch sử');
        expect(internalRequest.canonicalPlaceId, 42);
        expect(internalRequest.destinationId, isNull);
        // Critical invariant check: coordinates MUST be null to prevent HTTP 400
        expect(internalRequest.latitude, isNull);
        expect(internalRequest.longitude, isNull);
        expect(internalRequest.locationName, 'Dinh Độc Lập');
        expect(
          internalRequest.locationAddress,
          '135 Nam Kỳ Khởi Nghĩa, Quận 1',
        );
        expect(internalRequest.placeId, 'place_42');
        expect(internalRequest.locationProvider, 'PLACE_CATALOG');
        expect(internalRequest.startTime, '09:00');
        expect(internalRequest.endTime, '11:30');
        expect(internalRequest.cost, 65000);

        // Verify serialization output
        final internalJson = internalRequest.toJson();
        expect(internalJson['canonicalPlaceId'], 42);
        expect(internalJson.containsKey('latitude'), isFalse);
        expect(internalJson.containsKey('longitude'), isFalse);
        expect(internalJson['startTime'], '09:00:00');
        expect(internalJson['endTime'], '11:30:00');

        // Bước 2: External POI — không có canonicalPlaceId, giữ tọa độ và provider gốc; tên trống lấy tên địa điểm.
        const externalPoi = LocationSearchResult(
          placeId: 'tomtom_poi_888',
          name: 'Highlands Coffee - Hàm Nghi',
          formattedAddress: '68 Hàm Nghi, Bến Nghé, Quận 1',
          provider: 'TOMTOM',
          type: 'poi',
          latitude: 10.7712,
          longitude: 106.7025,
        );

        final externalRequest = LocationActivityMapper.toCreateRequest(
          location: externalPoi,
          name: '', // empty name falls back to location.name
          startTime: '14:00',
          endTime: '15:00',
          cost: 45000,
        );

        expect(externalRequest.name, 'Highlands Coffee - Hàm Nghi');
        expect(externalRequest.canonicalPlaceId, isNull);
        expect(externalRequest.latitude, 10.7712);
        expect(externalRequest.longitude, 106.7025);
        expect(externalRequest.locationName, 'Highlands Coffee - Hàm Nghi');
        expect(
          externalRequest.locationAddress,
          '68 Hàm Nghi, Bến Nghé, Quận 1',
        );
        expect(externalRequest.placeId, 'tomtom_poi_888');
        expect(externalRequest.locationProvider, 'TOMTOM');

        // Verify serialization output
        final externalJson = externalRequest.toJson();
        expect(externalJson.containsKey('canonicalPlaceId'), isFalse);
        expect(externalJson['latitude'], 10.7712);
        expect(externalJson['longitude'], 106.7025);
        expect(externalJson['placeId'], 'tomtom_poi_888');
        expect(externalJson['locationProvider'], 'TOMTOM');

        // Bước 3: Manual Pin — placeId rỗng, tọa độ được giữ, provider MANUAL_PIN.
        const manualPin = LocationSearchResult(
          placeId: '',
          name: 'Vị trí đã ghim',
          formattedAddress: '10.76000, 106.68000',
          provider: 'MANUAL_PIN',
          latitude: 10.7600,
          longitude: 106.6800,
        );

        final manualPinRequest = LocationActivityMapper.toCreateRequest(
          location: manualPin,
          name: 'Gặp bạn bè tại điểm hẹn',
        );

        expect(manualPinRequest.name, 'Gặp bạn bè tại điểm hẹn');
        expect(manualPinRequest.canonicalPlaceId, isNull);
        expect(manualPinRequest.latitude, 10.7600);
        expect(manualPinRequest.longitude, 106.6800);
        expect(manualPinRequest.locationName, 'Vị trí đã ghim');
        expect(manualPinRequest.locationAddress, '10.76000, 106.68000');
        expect(manualPinRequest.placeId, isNull);
        expect(manualPinRequest.locationProvider, 'MANUAL_PIN');
      },
    );

    test(
      'TC-FE-UNIT-PL-06: Chặn định vị khu hành chính — Đưa administrative vào lịch trình thì báo ArgumentError thay vì tạo request',
      () {
        const adminArea = LocationSearchResult(
          placeId: 'admin_79',
          name: 'Thành phố Hồ Chí Minh',
          formattedAddress: 'Việt Nam',
          provider: 'SYSTEM',
          type: 'administrative',
          category: 'boundary',
          isLocalityFallback: true,
          latitude: 10.7769,
          longitude: 106.7009,
        );

        expect(
          () => LocationActivityMapper.toCreateRequest(
            location: adminArea,
            name: 'Đi dạo',
          ),
          throwsA(isA<ArgumentError>()),
        );
      },
    );
  });
}
