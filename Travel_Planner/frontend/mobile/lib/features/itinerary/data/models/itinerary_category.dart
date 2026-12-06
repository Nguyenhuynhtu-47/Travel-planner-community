class ItineraryCategory {
  final int categoryId;
  final String name;
  final String? description;
  final String iconCode;
  final bool active;

  const ItineraryCategory({
    required this.categoryId,
    required this.name,
    this.description,
    this.iconCode = 'category',
    this.active = true,
  });

  factory ItineraryCategory.fromJson(Map<String, dynamic> json) =>
      ItineraryCategory(
        categoryId: (json['categoryId'] as num).toInt(),
        name: json['name']?.toString() ?? '',
        description: json['description']?.toString(),
        iconCode: json['iconCode']?.toString().trim().isNotEmpty == true
            ? json['iconCode'].toString().trim()
            : 'category',
        active: json['active'] != false,
      );
}
