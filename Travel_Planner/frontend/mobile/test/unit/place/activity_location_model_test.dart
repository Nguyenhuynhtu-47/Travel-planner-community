import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/itinerary/data/models/activity_detail.dart';
import 'package:mobile/features/itinerary/data/models/create_activity_request.dart';
import 'package:mobile/features/itinerary/data/models/destination_summary.dart';
import 'package:mobile/features/itinerary/data/models/update_activity_request.dart';

void main() {
  group('Activity Location Data Models', () {
    test(
    'TC-FE-UNIT-PL-01: [checkpoint] Bộ getter vị trí của ActivityDetail - gom 3 ca (01,02,03)',
    () async {
    // TC-FE-UNIT-PL-01: Bộ getter vị trí của ActivityDetail
    await (() async {
        // Bước 1: Catalog Destination có snapshot đầy đủ thì getter trả tọa độ của snapshot.
        final catalogActivity = ActivityDetail(
          activityId: 1,
          name: 'Thăm Chùa Cầu',
          displayOrder: 1,
          locationName: 'Chùa Cầu Hội An',
          locationAddress: 'Nguyễn Thị Minh Khai, Hội An',
          latitude: 15.877112,
          longitude: 108.325983,
          destination: const DestinationSummary(
            destinationId: 101,
            name: 'Chùa Cầu Hội An',
            address: 'Nguyễn Thị Minh Khai, Hội An',
            latitude: 15.877112,
            longitude: 108.325983,
          ),
        );

        expect(catalogActivity.hasCoordinates, isTrue);
        expect(catalogActivity.effectiveLatitude, 15.877112);
        expect(catalogActivity.effectiveLongitude, 108.325983);
        expect(catalogActivity.effectiveLocationName, 'Chùa Cầu Hội An');
        expect(
          catalogActivity.effectiveAddress,
          'Nguyễn Thị Minh Khai, Hội An',
        );
        expect(catalogActivity.locationName, 'Chùa Cầu Hội An');

        // Bước 2: Custom Location (không có destination) vẫn đọc được tọa độ và tên từ snapshot.
        final customActivity = ActivityDetail(
          activityId: 2,
          name: 'Ăn tối quán ven sông',
          displayOrder: 2,
          locationName: 'Quán Cá Nướng Bờ Sông',
          locationAddress: 'Bờ Kè Sông Hàn, Đà Nẵng',
          latitude: 16.061234,
          longitude: 108.223456,
          placeId: 'custom-osm-12345',
          locationProvider: 'nominatim',
        );

        expect(customActivity.hasCoordinates, isTrue);
        expect(customActivity.effectiveLatitude, 16.061234);
        expect(customActivity.effectiveLongitude, 108.223456);
        expect(
          customActivity.effectiveLocationName,
          'Quán Cá Nướng Bờ Sông',
        );
        expect(
          customActivity.effectiveAddress,
          'Bờ Kè Sông Hàn, Đà Nẵng',
        );
        expect(customActivity.destination, isNull);

        // Bước 3: Hoạt động không có vị trí thì mọi getter đều rỗng.
        const noLocationActivity = ActivityDetail(
          activityId: 3,
          name: 'Nghỉ ngơi tự do',
          displayOrder: 3,
        );

        expect(noLocationActivity.hasCoordinates, isFalse);
        expect(noLocationActivity.effectiveLatitude, isNull);
        expect(noLocationActivity.effectiveLongitude, isNull);
        expect(noLocationActivity.effectiveLocationName, isNull);
        expect(noLocationActivity.effectiveAddress, isNull);

        // Bước 4: Thiếu snapshot không mượn tên, địa chỉ, tọa độ từ Destination catalog.
        const detachedActivity = ActivityDetail(
          activityId: 99,
          name: 'Hoạt động có catalog nhưng không có snapshot vị trí',
          displayOrder: 1,
          destination: DestinationSummary(
            destinationId: 200,
            name: 'Chợ Bến Thành',
            address: 'Quận 1, TP.HCM',
            latitude: 10.772,
            longitude: 106.698,
          ),
        );

        // Strictly isolated: Activity location getters return null
        expect(detachedActivity.hasCoordinates, isFalse);
        expect(detachedActivity.effectiveLatitude, isNull);
        expect(detachedActivity.effectiveLongitude, isNull);
        expect(detachedActivity.effectiveLocationName, isNull);
        expect(detachedActivity.effectiveAddress, isNull);
        // Destination object remains accessible as supplementary catalog info
        expect(detachedActivity.destination?.name, 'Chợ Bến Thành');
        expect(detachedActivity.destination?.address, 'Quận 1, TP.HCM');
      })();
    // TC-FE-UNIT-PL-02: ActivityDetail.fromJson
    await (() async {
        final legacyJson = {
          'activityId': 42,
          'name': 'Hoạt động cũ',
          'description': 'Mô tả từ bản dựng trước',
          'cost': 150000.0,
          'displayOrder': 1,
          'destination': {
            'destinationId': 55,
            'name': 'Hồ Gươm',
            'address': 'Hoàn Kiếm, Hà Nội',
            'latitude': 21.028511,
            'longitude': 105.854444,
          },
        };

        // Bước 1: Backward Compatibility — payload thiếu custom field đọc sạch, không kế tọa độ từ destination.
        final legacyActivity = ActivityDetail.fromJson(legacyJson);
        expect(legacyActivity.activityId, 42);
        expect(legacyActivity.name, 'Hoạt động cũ');
        expect(legacyActivity.commentCount, 0);
        expect(legacyActivity.locationName, isNull);
        expect(legacyActivity.locationAddress, isNull);
        expect(legacyActivity.latitude, isNull);
        expect(legacyActivity.longitude, isNull);
        // Hardened architecture: Activity snapshot is sole source of location data (coordinates, name, address).
        // Missing Activity snapshot fields do NOT silently inherit from Destination catalog!
        expect(legacyActivity.hasCoordinates, isFalse);
        expect(legacyActivity.effectiveLatitude, isNull);
        expect(legacyActivity.effectiveLongitude, isNull);
        expect(legacyActivity.effectiveLocationName, isNull);
        expect(legacyActivity.effectiveAddress, isNull);

        // Bước 2: Payload custom location parse đầy đủ cả placeId và provider.
        final json = {
          'activityId': 88,
          'name': 'Cà phê sách',
          'displayOrder': 1,
          'locationName': 'Nhà Sách Cá Chép',
          'locationAddress': '211 Võ Văn Tần, Q.3, TP.HCM',
          'latitude': 10.774512,
          'longitude': 106.689234,
          'placeId': 'custom-place-888',
          'locationProvider': 'nominatim',
        };

        final customActivity = ActivityDetail.fromJson(json);
        expect(customActivity.locationName, 'Nhà Sách Cá Chép');
        expect(customActivity.locationAddress, '211 Võ Văn Tần, Q.3, TP.HCM');
        expect(customActivity.latitude, 10.774512);
        expect(customActivity.longitude, 106.689234);
        expect(customActivity.placeId, 'custom-place-888');
        expect(customActivity.locationProvider, 'nominatim');
        expect(customActivity.hasCoordinates, isTrue);
        expect(customActivity.effectiveLocationName, 'Nhà Sách Cá Chép');

        // Bước 3: commentCount từ activity API được giữ đúng giá trị.
        final commentedActivity = ActivityDetail.fromJson({
          'activityId': 89,
          'name': 'Ăn trưa',
          'displayOrder': 1,
          'commentCount': 6,
        });

        expect(commentedActivity.commentCount, 6);
      })();
    // TC-FE-UNIT-PL-03: Serialize request hoạt động
    await (() async {
        // Bước 1: CreateActivityRequest gửi đầy đủ custom field và không có destinationId.
        const createRequest = CreateActivityRequest(
          name: 'Ăn trưa',
          locationName: 'Bún Chả Hương Liên',
          locationAddress: '24 Lê Văn Hưu, Hà Nội',
          latitude: 21.0187,
          longitude: 105.8524,
          placeId: 'node-999',
          locationProvider: 'nominatim',
        );

        final createJson = createRequest.toJson();
        expect(createJson['name'], 'Ăn trưa');
        expect(createJson['locationName'], 'Bún Chả Hương Liên');
        expect(createJson['locationAddress'], '24 Lê Văn Hưu, Hà Nội');
        expect(createJson['latitude'], 21.0187);
        expect(createJson['longitude'], 105.8524);
        expect(createJson['placeId'], 'node-999');
        expect(createJson['locationProvider'], 'nominatim');
        expect(createJson.containsKey('destinationId'), isFalse);

        // Bước 2: UpdateActivityRequest serialize null cho các trường custom khi chuyển trạng thái.
        const nullTransitionRequest = UpdateActivityRequest(
          name: 'Chuyển sang Catalog Destination',
          destinationId: 99,
          locationName: null,
          locationAddress: null,
          latitude: null,
          longitude: null,
        );

        final nullJson = nullTransitionRequest.toJson();
        expect(nullJson['destinationId'], 99);
        expect(nullJson['locationName'], isNull);
        expect(nullJson['latitude'], isNull);
        expect(nullJson['longitude'], isNull);

        // Bước 3: Sửa thông thường (không chọn catalog) giữ nguyên tọa độ custom.
        final customInitial = const ActivityDetail(
          activityId: 10,
          name: 'Quán Ven Sông Cũ',
          displayOrder: 1,
          locationName: 'Quán Cá Nướng',
          locationAddress: 'Bờ Kè Sông Hàn',
          latitude: 16.0612,
          longitude: 108.2234,
          placeId: 'custom-place-10',
          locationProvider: 'nominatim',
        );

        // Normal edit without picking a catalog destination preserves existing custom location
        final preservedRequest = buildSimulatedFormUpdateRequest(
          initial: customInitial,
          name: 'Quán Ven Sông Mới Đổi Tên',
          selectedDestId: null,
        );

        final preservedJson = preservedRequest.toJson();
        expect(preservedJson['name'], 'Quán Ven Sông Mới Đổi Tên');
        expect(preservedJson['destinationId'], isNull);
        expect(preservedJson['locationName'], 'Quán Cá Nướng');
        expect(preservedJson['locationAddress'], 'Bờ Kè Sông Hàn');
        expect(preservedJson['latitude'], 16.0612);
        expect(preservedJson['longitude'], 108.2234);
        expect(preservedJson['placeId'], 'custom-place-10');
        expect(preservedJson['locationProvider'], 'nominatim');

        // Bước 4: Chọn Catalog Destination thì tọa độ custom bị zero-out.
        final switchInitial = const ActivityDetail(
          activityId: 10,
          name: 'Quán Ven Sông',
          displayOrder: 1,
          locationName: 'Quán Cá Nướng',
          latitude: 16.0612,
          longitude: 108.2234,
        );

        // User selects a catalog destination (id = 45)
        final switchedRequest = buildSimulatedFormUpdateRequest(
          initial: switchInitial,
          name: 'Chuyển sang Chùa Cầu',
          selectedDestId: 45,
        );

        final switchedJson = switchedRequest.toJson();
        expect(switchedJson['destinationId'], 45);
        expect(switchedJson['locationName'], isNull);
        expect(switchedJson['latitude'], isNull);
        expect(switchedJson['longitude'], isNull);
      })();
    },
  );});
}

UpdateActivityRequest buildSimulatedFormUpdateRequest({
      required ActivityDetail initial,
      required String name,
      int? selectedDestId,
    }) {
      return UpdateActivityRequest(
        name: name,
        destinationId: selectedDestId,
        locationName: selectedDestId == null ? initial.locationName : null,
        locationAddress: selectedDestId == null
            ? initial.locationAddress
            : null,
        latitude: selectedDestId == null ? initial.latitude : null,
        longitude: selectedDestId == null ? initial.longitude : null,
        placeId: selectedDestId == null ? initial.placeId : null,
        locationProvider: selectedDestId == null
            ? initial.locationProvider
            : null,
      );
    }
