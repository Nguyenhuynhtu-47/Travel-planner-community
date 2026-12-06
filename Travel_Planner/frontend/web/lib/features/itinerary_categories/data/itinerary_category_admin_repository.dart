import 'package:travel_planner_web/core/network/api_client.dart';

class ItineraryCategoryAdminRepository {
  final ApiClient _api;
  ItineraryCategoryAdminRepository({ApiClient? apiClient})
    : _api = apiClient ?? ApiClient();

  Future<Map<String, dynamic>> list(
    String token, {
    String query = '',
    String status = 'ALL',
    int page = 0,
    int size = 20,
  }) async {
    final uri = Uri(
      path: '/api/itinerary-categories/admin',
      queryParameters: {
        'query': query,
        'status': status,
        'page': '$page',
        'size': '$size',
      },
    );
    final response = await _api.get(uri.toString(), token: token);
    if (response is! Map) {
      throw const FormatException('Phản hồi danh mục không hợp lệ');
    }
    return Map<String, dynamic>.from(response);
  }

  Future<void> save(
    String token, {
    int? id,
    required String name,
    String? description,
    required String iconCode,
  }) async {
    final body = {
      'name': name.trim(),
      'description': description?.trim(),
      'iconCode': iconCode,
    };
    if (id == null) {
      await _api.post('/api/itinerary-categories', body: body, token: token);
    } else {
      await _api.put('/api/itinerary-categories/$id', body: body, token: token);
    }
  }

  Future<void> deactivate(String token, int id, {int? replacementId}) async {
    final path = Uri(
      path: '/api/itinerary-categories/$id/deactivate',
      queryParameters: {
        if (replacementId != null) 'replacementCategoryId': '$replacementId',
      },
    ).toString();
    await _api.post(path, body: const {}, token: token);
  }

  Future<void> activate(String token, int id) async {
    await _api.post(
      '/api/itinerary-categories/$id/activate',
      body: const {},
      token: token,
    );
  }
}
