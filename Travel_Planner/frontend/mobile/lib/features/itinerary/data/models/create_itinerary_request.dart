class CreateItineraryRequest {
  final String title;
  final String? description;
  final String location;
  final String? coverImage;
  final int totalDays;
  final double budget;
  final int categoryId;
  final String visibility; // 'PUBLIC' or 'PRIVATE'

  const CreateItineraryRequest({
    required this.title,
    this.description,
    required this.location,
    this.coverImage,
    required this.totalDays,
    this.budget = 0,
    required this.categoryId,
    this.visibility = 'PRIVATE',
  });

  Map<String, dynamic> toJson() {
    return {
      'title': title.trim(),
      if (description != null && description!.trim().isNotEmpty)
        'description': description!.trim(),
      'location': location.trim(),
      if (coverImage != null && coverImage!.trim().isNotEmpty)
        'coverImage': coverImage!.trim(),
      'totalDays': totalDays,
      'budget': budget,
      'categoryId': categoryId,
      'visibility': visibility,
    };
  }
}
