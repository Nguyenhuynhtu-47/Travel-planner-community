import '../../../explore/data/models/creator_summary.dart';
import 'itinerary_day_detail.dart';

class ItineraryDetail {
  final int itineraryId;
  final String title;
  final String? description;
  final String location;
  final String? coverImage;
  final int totalDays;
  final double budget;
  final int categoryId;
  final String categoryName;
  final String categoryIconCode;
  final int viewCount;
  final int favoriteCount;
  final int ratingCount;
  final int reuseCount;
  final int? originalItineraryId;
  final double averageRating;
  final String visibility;
  final String status;
  final DateTime? createdAt;
  final DateTime? updatedAt;
  final CreatorSummary? creator;
  final List<ItineraryDayDetail> days;
  final bool isFavorited;
  final bool isSaved;
  final int? userRating;

  const ItineraryDetail({
    required this.itineraryId,
    required this.title,
    this.description,
    required this.location,
    this.coverImage,
    required this.totalDays,
    required this.budget,
    this.categoryId = 0,
    this.categoryName = '',
    this.categoryIconCode = 'category',
    required this.viewCount,
    required this.favoriteCount,
    required this.ratingCount,
    this.reuseCount = 0,
    this.originalItineraryId,
    required this.averageRating,
    required this.visibility,
    required this.status,
    this.createdAt,
    this.updatedAt,
    this.creator,
    required this.days,
    this.isFavorited = false,
    this.isSaved = false,
    this.userRating,
  });

  factory ItineraryDetail.fromJson(Map<String, dynamic> json) {
    DateTime? parsedCreatedAt;
    if (json['createdAt'] != null) {
      parsedCreatedAt = DateTime.tryParse(json['createdAt'].toString());
    }

    DateTime? parsedUpdatedAt;
    if (json['updatedAt'] != null) {
      parsedUpdatedAt = DateTime.tryParse(json['updatedAt'].toString());
    }

    final rawBudget = json['budget'];
    final rawAverageRating = json['averageRating'];

    final rawDays = json['days'];
    final daysList = <ItineraryDayDetail>[];
    if (rawDays is List) {
      for (final item in rawDays) {
        if (item is Map) {
          daysList.add(
            ItineraryDayDetail.fromJson(Map<String, dynamic>.from(item)),
          );
        }
      }
    }

    final rawCreator = json['creator'];
    CreatorSummary? parsedCreator;
    if (rawCreator is Map) {
      parsedCreator = CreatorSummary.fromJson(
        Map<String, dynamic>.from(rawCreator),
      );
    }

    return ItineraryDetail(
      itineraryId: json['itineraryId'] is num
          ? (json['itineraryId'] as num).toInt()
          : (int.tryParse(json['itineraryId']?.toString() ?? '') ?? 0),
      title: json['title']?.toString() ?? '',
      description: json['description']?.toString(),
      location: json['location']?.toString() ?? '',
      coverImage: json['coverImage']?.toString(),
      totalDays: json['totalDays'] is num
          ? (json['totalDays'] as num).toInt()
          : (int.tryParse(json['totalDays']?.toString() ?? '') ?? 1),
      budget: rawBudget is num
          ? rawBudget.toDouble()
          : (num.tryParse(rawBudget?.toString() ?? '')?.toDouble() ?? 0.0),
      categoryId: (json['categoryId'] as num?)?.toInt() ?? 0,
      categoryName: json['categoryName']?.toString() ?? '',
      categoryIconCode:
          json['categoryIconCode']?.toString().trim().isNotEmpty == true
          ? json['categoryIconCode'].toString().trim()
          : 'category',
      viewCount: json['viewCount'] is num
          ? (json['viewCount'] as num).toInt()
          : (int.tryParse(json['viewCount']?.toString() ?? '') ?? 0),
      favoriteCount: json['favoriteCount'] is num
          ? (json['favoriteCount'] as num).toInt()
          : (int.tryParse(json['favoriteCount']?.toString() ?? '') ?? 0),
      ratingCount: json['ratingCount'] is num
          ? (json['ratingCount'] as num).toInt()
          : (int.tryParse(json['ratingCount']?.toString() ?? '') ?? 0),
      reuseCount: json['reuseCount'] is num
          ? (json['reuseCount'] as num).toInt()
          : (int.tryParse(json['reuseCount']?.toString() ?? '') ?? 0),
      originalItineraryId: json['originalItineraryId'] is num
          ? (json['originalItineraryId'] as num).toInt()
          : (int.tryParse(json['originalItineraryId']?.toString() ?? '')),
      averageRating: rawAverageRating is num
          ? rawAverageRating.toDouble()
          : (num.tryParse(rawAverageRating?.toString() ?? '')?.toDouble() ??
                0.0),
      visibility: json['visibility']?.toString() ?? 'PUBLIC',
      status: json['status']?.toString() ?? 'ACTIVE',
      createdAt: parsedCreatedAt,
      updatedAt: parsedUpdatedAt,
      creator: parsedCreator,
      days: daysList,
      isFavorited: json['isFavorited'] == true,
      isSaved: json['isSaved'] == true,
      userRating: json['userRating'] is num
          ? (json['userRating'] as num).toInt()
          : (int.tryParse(json['userRating']?.toString() ?? '')),
    );
  }

  ItineraryDetail copyWith({
    int? itineraryId,
    String? title,
    String? description,
    String? location,
    String? coverImage,
    int? totalDays,
    double? budget,
    int? categoryId,
    String? categoryName,
    String? categoryIconCode,
    int? viewCount,
    int? favoriteCount,
    int? ratingCount,
    int? reuseCount,
    int? originalItineraryId,
    double? averageRating,
    String? visibility,
    String? status,
    DateTime? createdAt,
    DateTime? updatedAt,
    CreatorSummary? creator,
    List<ItineraryDayDetail>? days,
    bool? isFavorited,
    bool? isSaved,
    int? userRating,
    bool clearUserRating = false,
  }) {
    return ItineraryDetail(
      itineraryId: itineraryId ?? this.itineraryId,
      title: title ?? this.title,
      description: description ?? this.description,
      location: location ?? this.location,
      coverImage: coverImage ?? this.coverImage,
      totalDays: totalDays ?? this.totalDays,
      budget: budget ?? this.budget,
      categoryId: categoryId ?? this.categoryId,
      categoryName: categoryName ?? this.categoryName,
      categoryIconCode: categoryIconCode ?? this.categoryIconCode,
      viewCount: viewCount ?? this.viewCount,
      favoriteCount: favoriteCount ?? this.favoriteCount,
      ratingCount: ratingCount ?? this.ratingCount,
      reuseCount: reuseCount ?? this.reuseCount,
      originalItineraryId: originalItineraryId ?? this.originalItineraryId,
      averageRating: averageRating ?? this.averageRating,
      visibility: visibility ?? this.visibility,
      status: status ?? this.status,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
      creator: creator ?? this.creator,
      days: days ?? this.days,
      isFavorited: isFavorited ?? this.isFavorited,
      isSaved: isSaved ?? this.isSaved,
      userRating: clearUserRating ? null : (userRating ?? this.userRating),
    );
  }
}
