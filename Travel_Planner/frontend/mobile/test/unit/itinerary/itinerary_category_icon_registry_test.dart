import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/itinerary/data/itinerary_category_icon_registry.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_category.dart';

void main() {
  group('ItineraryCategoryIconRegistry', () {
    test('resolves different stable codes to different Material icons', () {
      expect(
        ItineraryCategoryIconRegistry.resolve('restaurant'),
        Icons.restaurant_outlined,
      );
      expect(
        ItineraryCategoryIconRegistry.resolve('mountain'),
        Icons.landscape_outlined,
      );
      expect(
        ItineraryCategoryIconRegistry.resolve('restaurant'),
        isNot(ItineraryCategoryIconRegistry.resolve('mountain')),
      );
    });

    test('uses category fallback for null and unknown codes', () {
      expect(
        ItineraryCategoryIconRegistry.resolve(null),
        Icons.category_outlined,
      );
      expect(
        ItineraryCategoryIconRegistry.resolve('unregistered'),
        Icons.category_outlined,
      );
    });
  });

  group('ItineraryCategory JSON iconCode', () {
    test('parses the Backend iconCode', () {
      final category = ItineraryCategory.fromJson({
        'categoryId': 1,
        'name': 'Food',
        'iconCode': 'restaurant',
      });

      expect(category.iconCode, 'restaurant');
    });

    test('uses the default icon code for legacy responses', () {
      final category = ItineraryCategory.fromJson({
        'categoryId': 2,
        'name': 'Legacy category',
      });

      expect(category.iconCode, 'category');
    });
  });
}
