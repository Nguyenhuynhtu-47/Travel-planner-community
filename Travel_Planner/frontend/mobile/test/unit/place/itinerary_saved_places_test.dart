import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_place.dart';

void main() {
  group('Itinerary-Scoped Saved Places Models', () {
    test(
      'TC-FE-UNIT-PL-04: ItineraryPlace — Round-trip fromJson/toJson giữ đủ place đã lưu và vẫn parse khi thiếu trường tùy chọn',
      () {
        // Bước 1: Payload đầy đủ map sang itinerary, place summary rồi serialize ngược lại đúng.
        final json = {
          'id': 10,
          'itineraryId': 42,
          'place': {
            'placeId': 101,
            'name': 'Chợ Bến Thành',
            'address': 'Quận 1, TP. Hồ Chí Minh',
            'category': 'SHOPPING',
            'latitude': 10.7725,
            'longitude': 106.698,
            'status': 'ACTIVE',
          },
          'savedAt': '2026-09-20T10:00:00.000Z',
        };

        final itineraryPlace = ItineraryPlace.fromJson(json);

        expect(itineraryPlace.id, 10);
        expect(itineraryPlace.itineraryId, 42);
        expect(itineraryPlace.place.placeId, 101);
        expect(itineraryPlace.place.name, 'Chợ Bến Thành');
        expect(itineraryPlace.place.address, 'Quận 1, TP. Hồ Chí Minh');
        expect(itineraryPlace.place.category, 'SHOPPING');
        expect(itineraryPlace.place.latitude, 10.7725);
        expect(itineraryPlace.place.longitude, 106.698);
        expect(itineraryPlace.savedAt, isNotNull);

        final serialized = itineraryPlace.toJson();
        expect(serialized['id'], 10);
        expect(serialized['itineraryId'], 42);
        expect(serialized['place']['placeId'], 101);
        expect(serialized['place']['name'], 'Chợ Bến Thành');

        // Bước 2: Payload tối giản (thiếu address, savedAt) vẫn parse mà không ném lỗi.
        final minimalJson = {
          'id': 1,
          'itineraryId': 5,
          'place': {
            'placeId': 20,
            'name': 'Khu bảo tồn thiên nhiên',
          },
        };

        final minimalPlace = ItineraryPlace.fromJson(minimalJson);

        expect(minimalPlace.id, 1);
        expect(minimalPlace.itineraryId, 5);
        expect(minimalPlace.place.placeId, 20);
        expect(minimalPlace.place.name, 'Khu bảo tồn thiên nhiên');
        expect(minimalPlace.place.address, isNull);
        expect(minimalPlace.savedAt, isNull);
      },
    );
  });
}
