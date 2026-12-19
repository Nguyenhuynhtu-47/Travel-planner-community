import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/itinerary/data/itinerary_category_icon_registry.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_category.dart';

void main() {
  group('ItineraryCategoryIconRegistry', () {
    test(
      'TC-FE-UNIT-ITN-05: Phân giải icon danh mục — Mã ổn định cho icon khác nhau, null hoặc mã lạ dùng icon fallback',
      () {
        // Bước 1: Mỗi mã ổn định ánh xạ tới một Material icon riêng biệt.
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

        // Bước 2: Mã null hoặc chưa đăng ký dùng icon danh mục mặc định.
        expect(
          ItineraryCategoryIconRegistry.resolve(null),
          Icons.category_outlined,
        );
        expect(
          ItineraryCategoryIconRegistry.resolve('unregistered'),
          Icons.category_outlined,
        );
      },
    );
  });

  group('ItineraryCategory JSON iconCode', () {
    test(
      'TC-FE-UNIT-ITN-06: Đọc iconCode từ payload Backend — Có iconCode thì giữ nguyên, response cũ thiếu trường thì dùng mã mặc định',
      () {
        // Bước 1: Response có iconCode được parse đúng giá trị.
        final category = ItineraryCategory.fromJson({
          'categoryId': 1,
          'name': 'Food',
          'iconCode': 'restaurant',
        });

        expect(category.iconCode, 'restaurant');

        // Bước 2: Response legacy thiếu iconCode rơi về mã 'category'.
        final legacyCategory = ItineraryCategory.fromJson({
          'categoryId': 2,
          'name': 'Legacy category',
        });

        expect(legacyCategory.iconCode, 'category');
      },
    );
  });
}
