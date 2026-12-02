import '../../../core/constants/api_constants.dart';
import '../../../core/network/api_client.dart';
import '../../../core/network/api_exception.dart';
import '../../explore/data/models/itinerary_summary.dart';
import '../../explore/data/models/page_result.dart';
import 'models/activity_detail.dart';
import 'models/create_activity_request.dart';
import 'models/create_day_request.dart';
import 'models/create_itinerary_request.dart';
import 'models/destination_summary.dart';
import 'models/itinerary_place.dart';
import 'models/place_summary.dart';
import 'models/itinerary_day_detail.dart';
import 'models/itinerary_detail.dart';
import 'models/itinerary_category.dart';
import 'models/reorder_activity_item.dart';
import 'models/update_activity_request.dart';
import 'models/update_day_request.dart';
import 'models/update_itinerary_request.dart';

class ItineraryCrudRepository {
  final ApiClient _apiClient;

  ApiClient get apiClient => _apiClient;

  ItineraryCrudRepository({ApiClient? apiClient})
    : _apiClient = apiClient ?? ApiClient();

  Future<List<ItineraryCategory>> getActiveCategories({String? token}) async {
    final response = await _apiClient.get(
      '/api/itinerary-categories',
      token: token,
    );
    if (response is! List) return const [];
    return response
        .whereType<Map>()
        .map((item) => ItineraryCategory.fromJson(Map<String, dynamic>.from(item)))
        .toList(growable: false);
  }

  Future<void> updateActivityVisitStatus({
    required int itineraryId,
    required int dayId,
    required int activityId,
    required bool visited,
    String? token,
  }) async {
    await _apiClient.put(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId/activities/$activityId/visit-status',
      body: {'visited': visited},
      token: token,
    );
  }

  Future<String> uploadImage(
    String token, {
    required List<int> bytes,
    required String filename,
  }) async {
    final response = await _apiClient.uploadFile(
      ApiConstants.imageUploadEndpoint,
      bytes: bytes,
      filename: filename,
      token: token,
    );
    if (response is Map && response['secureUrl'] is String) {
      return response['secureUrl'] as String;
    }
    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi upload ảnh không hợp lệ.',
    );
  }

  /// Fetches the authenticated user's itineraries with pagination and optional filters.
  Future<PageResult<ItinerarySummary>> getMyItineraries({
    String? token,
    int page = 0,
    int size = 10,
    String sort = 'createdAt,desc',
    String? status,
    String? visibility,
  }) async {
    final queryParameters = <String, dynamic>{
      'page': page,
      'size': size,
      'sort': sort,
      if (status != null && status.trim().isNotEmpty) 'status': status.trim(),
      if (visibility != null && visibility.trim().isNotEmpty)
        'visibility': visibility.trim(),
    };

    final response = await _apiClient.get(
      ApiConstants.userItinerariesEndpoint,
      queryParameters: queryParameters,
      token: token,
    );

    if (response is Map) {
      return PageResult.fromJson(
        Map<String, dynamic>.from(response),
        (item) =>
            ItinerarySummary.fromJson(Map<String, dynamic>.from(item as Map)),
      );
    }

    return const PageResult(
      content: [],
      pageNumber: 0,
      pageSize: 10,
      totalElements: 0,
      totalPages: 0,
      isLast: true,
    );
  }

  /// Creates a new itinerary for the authenticated user.
  Future<ItineraryDetail> createItinerary(
    CreateItineraryRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.post(
      ApiConstants.itinerariesEndpoint,
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ItineraryDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Updates an existing itinerary's basic information.
  Future<ItineraryDetail> updateItinerary(
    int itineraryId,
    UpdateItineraryRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.put(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId',
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ItineraryDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Soft-deletes an itinerary owned by the authenticated user.
  Future<void> deleteItinerary(int itineraryId, {String? token}) async {
    await _apiClient.delete(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId',
      token: token,
    );
  }

  /// Clones an existing accessible itinerary for the authenticated user.
  Future<ItineraryDetail> cloneItinerary(
    int itineraryId, {
    String? token,
  }) async {
    final response = await _apiClient.post(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/clone',
      body: const {},
      token: token,
    );

    if (response is Map) {
      return ItineraryDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Adds a new day to an itinerary.
  Future<ItineraryDayDetail> addDay(
    int itineraryId,
    CreateDayRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.post(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days',
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ItineraryDayDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Updates an existing day in an itinerary.
  Future<ItineraryDayDetail> updateDay(
    int itineraryId,
    int dayId,
    UpdateDayRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.put(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId',
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ItineraryDayDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Deletes a day from an itinerary.
  Future<void> deleteDay(int itineraryId, int dayId, {String? token}) async {
    await _apiClient.delete(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId',
      token: token,
    );
  }

  /// Adds a new activity to an itinerary day.
  Future<ActivityDetail> addActivity(
    int itineraryId,
    int dayId,
    CreateActivityRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.post(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId/activities',
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ActivityDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Updates an activity within an itinerary day.
  Future<ActivityDetail> updateActivity(
    int itineraryId,
    int dayId,
    int activityId,
    UpdateActivityRequest request, {
    String? token,
  }) async {
    final response = await _apiClient.put(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId/activities/$activityId',
      body: request.toJson(),
      token: token,
    );

    if (response is Map) {
      return ActivityDetail.fromJson(Map<String, dynamic>.from(response));
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Deletes an activity from an itinerary day.
  Future<void> deleteActivity(
    int itineraryId,
    int dayId,
    int activityId, {
    String? token,
  }) async {
    await _apiClient.delete(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId/activities/$activityId',
      token: token,
    );
  }

  /// Reorders activities within an itinerary day using a two-pass safe update.
  Future<List<ActivityDetail>> reorderActivities(
    int itineraryId,
    int dayId,
    List<ReorderActivityItem> items, {
    String? token,
  }) async {
    final response = await _apiClient.put(
      '${ApiConstants.itinerariesEndpoint}/$itineraryId/days/$dayId/activities/reorder',
      body: items.map((e) => e.toJson()).toList(),
      token: token,
    );

    if (response is List) {
      return response
          .map(
            (e) => ActivityDetail.fromJson(Map<String, dynamic>.from(e as Map)),
          )
          .toList();
    }

    throw ApiException(
      statusCode: 0,
      message: 'Phản hồi từ máy chủ không hợp lệ.',
    );
  }

  /// Fetches available destinations with an optional keyword filter.
  Future<List<DestinationSummary>> getDestinations({
    String? keyword,
    String? token,
  }) async {
    final queryParams = <String, dynamic>{
      if (keyword != null && keyword.trim().isNotEmpty)
        'keyword': keyword.trim(),
    };
    final response = await _apiClient.get(
      ApiConstants.destinationsEndpoint,
      queryParameters: queryParams,
      token: token,
    );

    if (response is List) {
      return response
          .map(
            (e) => DestinationSummary.fromJson(
              Map<String, dynamic>.from(e as Map),
            ),
          )
          .toList();
    }

    return const [];
  }

  /// Fetches available canonical places with optional keyword and category filters.
  Future<List<PlaceSummary>> getPlaces({
    String? keyword,
    String? category,
    String? token,
  }) async {
    final queryParams = <String, dynamic>{
      if (keyword != null && keyword.trim().isNotEmpty)
        'keyword': keyword.trim(),
      if (category != null && category.trim().isNotEmpty)
        'category': category.trim(),
    };
    final response = await _apiClient.get(
      ApiConstants.placesEndpoint,
      queryParameters: queryParams,
      token: token,
    );

    if (response is List) {
      return response
          .map(
            (e) => PlaceSummary.fromJson(Map<String, dynamic>.from(e as Map)),
          )
          .toList();
    }

    return const [];
  }

  /// Fetches saved places for a specific itinerary.
  Future<List<ItineraryPlace>> getSavedPlaces(
    int itineraryId, {
    String? token,
  }) async {
    final response = await _apiClient.get(
      '${ApiConstants.itineraryPlacesEndpoint(itineraryId)}/all',
      token: token,
    );

    if (response is List) {
      return response
          .map(
            (e) => ItineraryPlace.fromJson(Map<String, dynamic>.from(e as Map)),
          )
          .toList();
    }
    return const [];
  }

  /// Saves a canonical place to an itinerary.
  Future<ItineraryPlace> savePlaceToItinerary(
    int itineraryId,
    int placeId, {
    required String token,
  }) async {
    final response = await _apiClient.post(
      ApiConstants.itineraryPlacesEndpoint(itineraryId),
      body: {'placeId': placeId},
      token: token,
    );

    if (response is Map) {
      return ItineraryPlace.fromJson(Map<String, dynamic>.from(response));
    }
    throw ApiException(
      statusCode: 0,
      message: 'Không thể lưu địa điểm vào lịch trình.',
    );
  }

  /// Removes a saved place association from an itinerary.
  Future<void> removePlaceFromItinerary(
    int itineraryId,
    int placeId, {
    required String token,
  }) async {
    await _apiClient.delete(
      ApiConstants.itineraryPlaceDeleteEndpoint(itineraryId, placeId),
      token: token,
    );
  }

  /// Resolves an external or manual location into a canonical catalog Place.
  Future<Map<String, dynamic>> resolvePlace({
    String? provider,
    String? providerPlaceId,
    required String name,
    String? address,
    required double latitude,
    required double longitude,
    String? category,
    String? type,
    String? metadataJson,
    required String token,
  }) async {
    final body = <String, dynamic>{
      'provider': ?provider,
      'providerPlaceId': ?providerPlaceId,
      'name': name,
      'address': ?address,
      'latitude': latitude,
      'longitude': longitude,
      'category': ?category,
      'type': ?type,
      'metadataJson': ?metadataJson,
    };
    final response = await _apiClient.post(
      ApiConstants.placesResolveEndpoint,
      body: body,
      token: token,
    );
    if (response is Map<String, dynamic>) {
      return response;
    }
    throw ApiException(
      statusCode: 0,
      message: 'Không thể giải quyết địa điểm.',
    );
  }
}
