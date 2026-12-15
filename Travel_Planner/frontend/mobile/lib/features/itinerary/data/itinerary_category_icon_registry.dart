import 'package:flutter/material.dart';

/// Resolves stable category icon codes from the Backend to Material icons.
/// Keep the supported codes aligned with `ItineraryCategoryIconCode` in Backend.
class ItineraryCategoryIconRegistry {
  ItineraryCategoryIconRegistry._();

  static const String fallbackCode = 'category';

  static const Map<String, IconData> _icons = {
    'category': Icons.category_outlined,
    'restaurant': Icons.restaurant_outlined,
    'coffee': Icons.local_cafe_outlined,
    'compass': Icons.explore_outlined,
    'mountain': Icons.landscape_outlined,
    'beach': Icons.beach_access_outlined,
    'museum': Icons.museum_outlined,
    'landmark': Icons.account_balance_outlined,
    'hotel': Icons.hotel_outlined,
    'spa': Icons.spa_outlined,
    'shopping_bag': Icons.shopping_bag_outlined,
    'festival': Icons.celebration_outlined,
    'hiking': Icons.hiking_outlined,
    'sports': Icons.sports_soccer_outlined,
    'car': Icons.directions_car_outlined,
    'camera': Icons.camera_alt_outlined,
    'map': Icons.map_outlined,
    'flight': Icons.flight_outlined,
    'camping': Icons.forest_outlined,
    'temple': Icons.self_improvement_outlined,
    'ticket': Icons.confirmation_number_outlined,
    'music': Icons.music_note_outlined,
    'boat': Icons.directions_boat_outlined,
    'bicycle': Icons.directions_bike_outlined,
  };

  static Set<String> get supportedCodes => _icons.keys.toSet();

  static IconData resolve(String? iconCode) =>
      _icons[iconCode] ?? _icons[fallbackCode]!;
}
