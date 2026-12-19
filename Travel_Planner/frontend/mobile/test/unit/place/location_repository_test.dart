import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/core/network/api_exception.dart';
import 'package:mobile/features/location/data/location_repository.dart';
import 'package:mobile/features/location/data/models/location_search_result.dart';

void main() {
  group('LocationSearchResult Model Tests', () {
    test(
      'TC-FE-UNIT-PL-07: Mô hình LocationSearchResult — fromJson đọc cả khóa chuẩn lẫn khóa thay thế, toJson/copyWith/equality giữ đúng giá trị',
      () {
        // Bước 1: JSON chuẩn của backend được parse đầy đủ và có tọa độ.
        final standardJson = {
          'placeId': 'osm_way_12345',
          'name': 'Hồ Xuân Hương',
          'formattedAddress': 'Phường 1, TP. Đà Lạt, Lâm Đồng, Việt Nam',
          'latitude': 11.9404,
          'longitude': 108.4378,
          'category': 'tourism',
          'provider': 'LOCATION_IQ',
        };

        final standardResult = LocationSearchResult.fromJson(standardJson);

        expect(standardResult.placeId, 'osm_way_12345');
        expect(standardResult.name, 'Hồ Xuân Hương');
        expect(
          standardResult.formattedAddress,
          'Phường 1, TP. Đà Lạt, Lâm Đồng, Việt Nam',
        );
        expect(standardResult.latitude, 11.9404);
        expect(standardResult.longitude, 108.4378);
        expect(standardResult.category, 'tourism');
        expect(standardResult.provider, 'LOCATION_IQ');
        expect(standardResult.hasCoordinates, isTrue);

        // Bước 2: Nguồn dữ liệu thay thế (place_id, display_name, lat, lon) được fallback và ép kiểu số.
        final fallbackResult = LocationSearchResult.fromJson({
          'place_id': 'loc_9988',
          'name': 'Chợ Đà Lạt',
          'display_name': 'Nguyễn Thị Minh Khai, Phường 1, Đà Lạt',
          'lat': '11.9421',
          'lon': '108.4362',
        });

        expect(fallbackResult.placeId, 'loc_9988');
        expect(fallbackResult.name, 'Chợ Đà Lạt');
        expect(
          fallbackResult.formattedAddress,
          'Nguyễn Thị Minh Khai, Phường 1, Đà Lạt',
        );
        expect(fallbackResult.latitude, 11.9421);
        expect(fallbackResult.longitude, 108.4362);
        expect(fallbackResult.hasCoordinates, isTrue);

        // Bước 3: Thiếu lat hoặc lon thì hasCoordinates trả về false.
        const resultNoLat = LocationSearchResult(
          placeId: 'id_1',
          name: 'Địa điểm không lat',
          formattedAddress: 'Địa chỉ',
          latitude: null,
          longitude: 108.4,
        );
        expect(resultNoLat.hasCoordinates, isFalse);

        const resultNoLon = LocationSearchResult(
          placeId: 'id_2',
          name: 'Địa điểm không lon',
          formattedAddress: 'Địa chỉ',
          latitude: 11.9,
          longitude: null,
        );
        expect(resultNoLon.hasCoordinates, isFalse);

        // Bước 4: toJson serialize đúng các trường thiết yếu.
        const result = LocationSearchResult(
          placeId: 'p_10',
          name: 'Quảng trường Lâm Viên',
          formattedAddress: 'Trần Quốc Toản, Phường 10, Đà Lạt',
          latitude: 11.9366,
          longitude: 108.4452,
          category: 'tourism',
          provider: 'LOCATION_IQ',
        );

        final json = result.toJson();

        expect(json['placeId'], 'p_10');
        expect(json['name'], 'Quảng trường Lâm Viên');
        expect(json['latitude'], 11.9366);
        expect(json['longitude'], 108.4452);
        expect(json['category'], 'tourism');
        expect(json['provider'], 'LOCATION_IQ');

        // Bước 5: copyWith chỉ đổi trường được chọn; equality, hashCode, toString dựa trên giá trị.
        const original = LocationSearchResult(
          placeId: 'p_1',
          name: 'Tiệm Cà Phê Tùng',
          formattedAddress: '06 Khu Hòa Bình',
          latitude: 11.9404,
          longitude: 108.4385,
        );

        final copy = original.copyWith(name: 'Cà phê Tùng Mới');
        expect(copy.name, 'Cà phê Tùng Mới');
        expect(copy.placeId, original.placeId);
        expect(copy.formattedAddress, original.formattedAddress);

        const identicalItem = LocationSearchResult(
          placeId: 'p_1',
          name: 'Tiệm Cà Phê Tùng',
          formattedAddress: '06 Khu Hòa Bình',
          latitude: 11.9404,
          longitude: 108.4385,
        );

        expect(original, equals(identicalItem));
        expect(original.hashCode, equals(identicalItem.hashCode));
        expect(original.toString(), contains('Tiệm Cà Phê Tùng'));
      },
    );
  });

  group('LocationRepository Tests', () {
    test(
    'TC-FE-UNIT-PL-08: [checkpoint] searchLocations - gom 3 ca (08,09,10)',
    () async {
    // TC-FE-UNIT-PL-08: searchLocations
    await (() async {
        // Bước 1: Query ngắn/rỗng/chỉ có khoảng trắng trả kết quả rỗng mà không gọi backend.
        var clientCalled = false;
        final guardClient = MockClient((request) async {
          clientCalled = true;
          return http.Response('[]', 200);
        });
        final guardRepository = LocationRepository(
          apiClient: ApiClient(client: guardClient),
        );

        final resultEmpty = await guardRepository.searchLocations('');
        final resultShort = await guardRepository.searchLocations('a');
        final resultWhitespace = await guardRepository.searchLocations('   ');

        expect(resultEmpty, isEmpty);
        expect(resultShort, isEmpty);
        expect(resultWhitespace, isEmpty);
        expect(
          clientCalled,
          isFalse,
          reason: 'Must not call API for queries shorter than 2 characters',
        );

        // Bước 2: Query SUGGEST được trim, gửi limit/mode/sessionId và không gửi tọa độ hay provider.
        Uri? capturedUri;
        Map<String, String>? capturedHeaders;

        final suggestClient = MockClient((request) async {
          capturedUri = request.url;
          capturedHeaders = request.headers;

          final mockResponse = [
            {
              'placeId': 'osm_1',
              'name': 'Dinh 1 Đà Lạt',
              'formattedAddress': 'Trần Quang Diệu, Phường 10, Đà Lạt',
              'latitude': 11.9288,
              'longitude': 108.4688,
              'category': 'tourism',
              'provider': 'LOCATION_IQ',
            },
            {
              'placeId': 'osm_2',
              'name': 'Dinh 3 Đà Lạt',
              'formattedAddress': 'Triệu Việt Vương, Phường 4, Đà Lạt',
              'latitude': 11.9299,
              'longitude': 108.4300,
              'category': 'tourism',
              'provider': 'LOCATION_IQ',
            },
          ];

          return http.Response(
            jsonEncode(mockResponse),
            200,
            headers: {'content-type': 'application/json'},
          );
        });

        final suggestRepository = LocationRepository(
          apiClient: ApiClient(client: suggestClient),
        );

        final results = await suggestRepository.searchLocations(
          '  Dinh Bảo Đại  ',
          limit: 5,
          token: 'test_token_123',
          mode: 'SUGGEST',
          sessionId: '123e4567-e89b-42d3-a456-426614174000',
        );

        expect(results.length, 2);
        expect(results[0].name, 'Dinh 1 Đà Lạt');
        expect(results[1].name, 'Dinh 3 Đà Lạt');

        expect(capturedUri?.path, '/api/locations/search');
        expect(capturedUri?.queryParameters['query'], 'Dinh Bảo Đại');
        expect(capturedUri?.queryParameters['limit'], '5');
        expect(capturedUri?.queryParameters['mode'], 'SUGGEST');
        expect(capturedUri?.queryParameters.containsKey('latitude'), isFalse);
        expect(capturedUri?.queryParameters.containsKey('longitude'), isFalse);
        expect(capturedUri?.queryParameters.containsKey('provider'), isFalse);
        expect(
          capturedUri?.queryParameters['sessionId'],
          '123e4567-e89b-42d3-a456-426614174000',
        );
        expect(capturedHeaders?['authorization'], 'Bearer test_token_123');

        // Bước 3: mode SEARCH cũng dùng unified endpoint và trả danh sách đã parse.
        Uri? fullSearchUri;
        final fullSearchClient = MockClient((request) async {
          fullSearchUri = request.url;
          return http.Response(
            jsonEncode([
              {
                'placeId': 'pois:poi-1',
                'name': 'KICA',
                'formattedAddress': 'Đà Lạt',
                'latitude': 11.94,
                'longitude': 108.44,
                'provider': 'TOMTOM',
              },
            ]),
            200,
            headers: {'content-type': 'application/json'},
          );
        });
        final fullSearchRepository = LocationRepository(
          apiClient: ApiClient(client: fullSearchClient),
        );

        final fullResults = await fullSearchRepository.searchLocations(
          'Hồ Hoàn Kiếm',
          mode: 'SEARCH',
          sessionId: '123e4567-e89b-42d3-a456-426614174000',
        );

        expect(fullSearchUri?.path, '/api/locations/search');
        expect(fullSearchUri?.queryParameters['query'], 'Hồ Hoàn Kiếm');
        expect(fullSearchUri?.queryParameters['mode'], 'SEARCH');
        expect(fullSearchUri?.queryParameters.containsKey('latitude'), isFalse);
        expect(
          fullSearchUri?.queryParameters.containsKey('longitude'),
          isFalse,
        );
        expect(
          fullSearchUri?.queryParameters['sessionId'],
          '123e4567-e89b-42d3-a456-426614174000',
        );
        expect(fullResults.single.name, 'KICA');

        // Bước 4: HTTP 429 được ném thành ApiException kèm statusCode.
        final rateLimitedRepository = LocationRepository(
          apiClient: ApiClient(
            client: MockClient(
              (_) async => http.Response(
                jsonEncode({'message': 'Bạn đã gửi quá nhiều yêu cầu'}),
                429,
                headers: {'content-type': 'application/json'},
              ),
            ),
          ),
        );

        expect(
          () => rateLimitedRepository.searchLocations('Hà Nội'),
          throwsA(
            isA<ApiException>().having(
              (e) => e.statusCode,
              'statusCode',
              429,
            ),
          ),
        );
      })();
    // TC-FE-UNIT-PL-09: resolveTomTomPlace
    await (() async {
        Uri? capturedUri;
        final mockClient = MockClient((request) async {
          capturedUri = request.url;
          return http.Response(
            jsonEncode({
              'placeId': 'pois:poi-1',
              'name': 'Bàu Trắng',
              'formattedAddress': 'Bình Thuận, Việt Nam',
              'latitude': 11.05,
              'longitude': 108.43,
              'provider': 'TOMTOM',
            }),
            200,
            headers: {'content-type': 'application/json'},
          );
        });
        final repo = LocationRepository(apiClient: ApiClient(client: mockClient));

        final result = await repo.resolveTomTomPlace(
          type: 'pois',
          id: 'poi-1',
          sessionId: '123e4567-e89b-42d3-a456-426614174000',
        );

        expect(capturedUri?.path, '/api/locations/providers/tomtom/details');
        expect(capturedUri?.queryParameters['type'], 'pois');
        expect(capturedUri?.queryParameters['id'], 'poi-1');
        expect(result?.latitude, 11.05);
        expect(result?.longitude, 108.43);
      })();
    // TC-FE-UNIT-PL-10: reverseGeocode
    await (() async {
        // Bước 1: Thành công trả về địa điểm kèm đường dẫn và tọa độ đã gửi lên.
        Uri? capturedUri;

        final successRepository = LocationRepository(
          apiClient: ApiClient(
            client: MockClient((request) async {
              capturedUri = request.url;

              final mockResponse = {
                'placeId': 'rev_99',
                'name': 'Vườn Hoa Thành Phố',
                'formattedAddress': 'Bà Huyện Thanh Quan, Phường 8, Đà Lạt',
                'latitude': 11.9511,
                'longitude': 108.4522,
                'category': 'leisure',
                'provider': 'LOCATION_IQ',
              };

              return http.Response(
                jsonEncode(mockResponse),
                200,
                headers: {'content-type': 'application/json'},
              );
            }),
          ),
        );

        final result = await successRepository.reverseGeocode(11.9511, 108.4522);

        expect(result, isNotNull);
        expect(result?.name, 'Vườn Hoa Thành Phố');
        expect(capturedUri?.path, '/api/locations/reverse-geocode');
        expect(capturedUri?.queryParameters['latitude'], '11.9511');
        expect(capturedUri?.queryParameters['longitude'], '108.4522');

        // Bước 2: 404 (không tìm thấy địa chỉ) trả về null thay vì ném lỗi.
        final notFoundRepository = LocationRepository(
          apiClient: ApiClient(
            client: MockClient(
              (_) async => http.Response(
                jsonEncode({
                  'message':
                      'Không tìm thấy thông tin địa điểm tại tọa độ đã chọn',
                }),
                404,
                headers: {'content-type': 'application/json'},
              ),
            ),
          ),
        );

        final nullResult = await notFoundRepository.reverseGeocode(0.0, 0.0);
        expect(nullResult, isNull, reason: 'Must return null gracefully on 404');

        // Bước 3: Lỗi khác 404 (rate limit 429) được ném lại nguyên vẹn.
        final rateLimitedRepository = LocationRepository(
          apiClient: ApiClient(
            client: MockClient(
              (_) async => http.Response(
                jsonEncode({'message': 'Rate limit exceeded'}),
                429,
                headers: {'content-type': 'application/json'},
              ),
            ),
          ),
        );

        expect(
          () => rateLimitedRepository.reverseGeocode(11.9, 108.4),
          throwsA(
            isA<ApiException>().having(
              (e) => e.statusCode,
              'statusCode',
              429,
            ),
          ),
        );
      })();
    },
  );});
}
