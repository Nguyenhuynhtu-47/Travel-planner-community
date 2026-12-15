import 'package:flutter/material.dart';

class CategoryIconOption {
  final String code;
  final String label;
  final String group;
  final IconData icon;

  const CategoryIconOption({
    required this.code,
    required this.label,
    required this.group,
    required this.icon,
  });
}

/// Supported codes are validated by Backend's ItineraryCategoryIconCode enum.
class CategoryIconCatalog {
  CategoryIconCatalog._();

  static const String fallbackCode = 'category';

  static const List<CategoryIconOption> options = [
    CategoryIconOption(
      code: 'restaurant',
      label: 'Nhà hàng',
      group: 'Ẩm thực',
      icon: Icons.restaurant_outlined,
    ),
    CategoryIconOption(
      code: 'coffee',
      label: 'Cà phê',
      group: 'Ẩm thực',
      icon: Icons.local_cafe_outlined,
    ),
    CategoryIconOption(
      code: 'compass',
      label: 'La bàn',
      group: 'Du lịch & khám phá',
      icon: Icons.explore_outlined,
    ),
    CategoryIconOption(
      code: 'map',
      label: 'Bản đồ',
      group: 'Du lịch & khám phá',
      icon: Icons.map_outlined,
    ),
    CategoryIconOption(
      code: 'flight',
      label: 'Máy bay',
      group: 'Du lịch & khám phá',
      icon: Icons.flight_outlined,
    ),
    CategoryIconOption(
      code: 'camera',
      label: 'Máy ảnh',
      group: 'Du lịch & khám phá',
      icon: Icons.camera_alt_outlined,
    ),
    CategoryIconOption(
      code: 'mountain',
      label: 'Núi',
      group: 'Thiên nhiên',
      icon: Icons.landscape_outlined,
    ),
    CategoryIconOption(
      code: 'beach',
      label: 'Biển',
      group: 'Thiên nhiên',
      icon: Icons.beach_access_outlined,
    ),
    CategoryIconOption(
      code: 'hiking',
      label: 'Đi bộ đường dài',
      group: 'Thiên nhiên',
      icon: Icons.hiking_outlined,
    ),
    CategoryIconOption(
      code: 'camping',
      label: 'Cắm trại',
      group: 'Thiên nhiên',
      icon: Icons.forest_outlined,
    ),
    CategoryIconOption(
      code: 'museum',
      label: 'Bảo tàng',
      group: 'Văn hóa & lịch sử',
      icon: Icons.museum_outlined,
    ),
    CategoryIconOption(
      code: 'landmark',
      label: 'Di tích',
      group: 'Văn hóa & lịch sử',
      icon: Icons.account_balance_outlined,
    ),
    CategoryIconOption(
      code: 'temple',
      label: 'Tâm linh',
      group: 'Văn hóa & lịch sử',
      icon: Icons.self_improvement_outlined,
    ),
    CategoryIconOption(
      code: 'festival',
      label: 'Lễ hội',
      group: 'Văn hóa & lịch sử',
      icon: Icons.celebration_outlined,
    ),
    CategoryIconOption(
      code: 'hotel',
      label: 'Khách sạn',
      group: 'Nghỉ dưỡng',
      icon: Icons.hotel_outlined,
    ),
    CategoryIconOption(
      code: 'spa',
      label: 'Spa',
      group: 'Nghỉ dưỡng',
      icon: Icons.spa_outlined,
    ),
    CategoryIconOption(
      code: 'shopping_bag',
      label: 'Mua sắm',
      group: 'Giải trí & tiện ích',
      icon: Icons.shopping_bag_outlined,
    ),
    CategoryIconOption(
      code: 'sports',
      label: 'Thể thao',
      group: 'Giải trí & tiện ích',
      icon: Icons.sports_soccer_outlined,
    ),
    CategoryIconOption(
      code: 'ticket',
      label: 'Vé sự kiện',
      group: 'Giải trí & tiện ích',
      icon: Icons.confirmation_number_outlined,
    ),
    CategoryIconOption(
      code: 'music',
      label: 'Âm nhạc',
      group: 'Giải trí & tiện ích',
      icon: Icons.music_note_outlined,
    ),
    CategoryIconOption(
      code: 'car',
      label: 'Ô tô',
      group: 'Di chuyển',
      icon: Icons.directions_car_outlined,
    ),
    CategoryIconOption(
      code: 'boat',
      label: 'Thuyền',
      group: 'Di chuyển',
      icon: Icons.directions_boat_outlined,
    ),
    CategoryIconOption(
      code: 'bicycle',
      label: 'Xe đạp',
      group: 'Di chuyển',
      icon: Icons.directions_bike_outlined,
    ),
    CategoryIconOption(
      code: fallbackCode,
      label: 'Danh mục chung',
      group: 'Khác',
      icon: Icons.category_outlined,
    ),
  ];

  static final Map<String, CategoryIconOption> byCode = {
    for (final option in options) option.code: option,
  };

  static CategoryIconOption resolve(String? code) =>
      byCode[code] ?? byCode[fallbackCode]!;
}
