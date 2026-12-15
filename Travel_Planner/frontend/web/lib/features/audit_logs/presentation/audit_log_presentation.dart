import 'dart:convert';

class AuditLogPresentation {
  static const Map<String, String> actionLabels = {
    'USER_BAN': 'Khóa tài khoản người dùng',
    'USER_UNBAN': 'Mở khóa tài khoản người dùng',
    'USER_ROLE_CHANGE': 'Thay đổi vai trò tài khoản',
    'USER_SESSIONS_REVOKE': 'Thu hồi các phiên đăng nhập',
    'ITINERARY_MODERATE': 'Kiểm duyệt lịch trình',
    'ITINERARY_PRIVATE_INSPECT': 'Kiểm tra lịch trình riêng tư',
    'PLACE_ADMIN_AREA_LINK': 'Gắn địa điểm vào khu vực hành chính',
    'PLACE_ADMIN_AREA_BATCH_RESOLVE': 'Đối chiếu khu vực hành chính hàng loạt',
    'SETTING_UPDATE': 'Cập nhật cài đặt hệ thống',
    'MAINTENANCE_TOGGLE': 'Thay đổi chế độ bảo trì',
    'ANNOUNCEMENT_CREATE': 'Tạo thông báo hệ thống',
    'ANNOUNCEMENT_UPDATE': 'Cập nhật thông báo hệ thống',
    'ANNOUNCEMENT_PUBLISH': 'Đăng thông báo hệ thống',
    'ANNOUNCEMENT_CANCEL': 'Hủy thông báo hệ thống',
  };

  /// Keep the filter aligned with actions that currently have Backend emitters.
  static const Set<String> instrumentedActionTypes = {
    'USER_BAN',
    'USER_UNBAN',
    'USER_ROLE_CHANGE',
    'USER_SESSIONS_REVOKE',
    'ITINERARY_MODERATE',
    'ITINERARY_PRIVATE_INSPECT',
    'PLACE_ADMIN_AREA_LINK',
    'PLACE_ADMIN_AREA_BATCH_RESOLVE',
    'SETTING_UPDATE',
    'MAINTENANCE_TOGGLE',
    'ANNOUNCEMENT_CREATE',
    'ANNOUNCEMENT_UPDATE',
    'ANNOUNCEMENT_PUBLISH',
    'ANNOUNCEMENT_CANCEL',
  };

  static const Map<String, String> targetLabels = {
    'USER': 'Người dùng',
    'ITINERARY': 'Lịch trình',
    'POST': 'Bài viết',
    'POST_REPORT': 'Báo cáo bài viết',
    'PLACE': 'Địa điểm',
    'MEDIA_ASSET': 'Tài nguyên hình ảnh',
    'SYSTEM_SETTING': 'Cài đặt hệ thống',
    'SYSTEM_ANNOUNCEMENT': 'Thông báo hệ thống',
    'AUDIT_LOG': 'Nhật ký hoạt động',
    'SYSTEM': 'Hệ thống',
  };

  static const Map<String, String> resultLabels = {
    'SUCCESS': 'Thành công',
    'FAILED': 'Thất bại',
    'DELIVERY_FAILED': 'Gửi dữ liệu thất bại',
  };

  static String actionLabel(String actionType) =>
      actionLabels[actionType] ?? _humanizeCode(actionType);

  static String targetLabel(String targetType) =>
      targetLabels[targetType] ?? _humanizeCode(targetType);

  static String resultLabel(String resultStatus) =>
      resultLabels[resultStatus] ??
      'Không xác định (${_humanizeCode(resultStatus)})';

  static String summary({
    required String actor,
    required String actionType,
    required String targetType,
    required String targetId,
  }) {
    final action = actionLabel(actionType);
    return '$actor đã thực hiện: $action — ${targetLabel(targetType)} #$targetId.';
  }

  static String _humanizeCode(String value) {
    final words = value
        .replaceAll(RegExp(r'([a-z])([A-Z])'), r'$1 $2')
        .replaceAll('_', ' ')
        .toLowerCase()
        .trim();
    if (words.isEmpty) return 'Không xác định';
    return words[0].toUpperCase() + words.substring(1);
  }
}

class AuditSnapshotField {
  final String key;
  final String label;
  final String beforeValue;
  final String afterValue;

  const AuditSnapshotField({
    required this.key,
    required this.label,
    required this.beforeValue,
    required this.afterValue,
  });

  bool get changed => beforeValue != afterValue;
}

class AuditSnapshotComparison {
  final bool hasBefore;
  final bool hasAfter;
  final bool isBeforeValid;
  final bool isAfterValid;
  final String? rawBefore;
  final String? rawAfter;
  final List<AuditSnapshotField> fields;

  const AuditSnapshotComparison._({
    required this.hasBefore,
    required this.hasAfter,
    required this.isBeforeValid,
    required this.isAfterValid,
    required this.rawBefore,
    required this.rawAfter,
    required this.fields,
  });

  factory AuditSnapshotComparison.parse(String? beforeJson, String? afterJson) {
    final before = _decode(beforeJson);
    final after = _decode(afterJson);
    final keys = <String>{...before.values.keys, ...after.values.keys}.toList()
      ..sort();
    final fields = keys.map((key) {
      final beforeValue = !before.hasSnapshot
          ? 'Không có snapshot'
          : before.values.containsKey(key)
          ? _formatValue(before.values[key], key: key)
          : 'Không có trường này';
      final afterValue = !after.hasSnapshot
          ? 'Không có snapshot'
          : after.values.containsKey(key)
          ? _formatValue(after.values[key], key: key)
          : 'Không có trường này';
      return AuditSnapshotField(
        key: key,
        label: _fieldLabel(key),
        beforeValue: beforeValue,
        afterValue: afterValue,
      );
    }).toList();

    return AuditSnapshotComparison._(
      hasBefore: beforeJson?.trim().isNotEmpty ?? false,
      hasAfter: afterJson?.trim().isNotEmpty ?? false,
      isBeforeValid: before.isValid,
      isAfterValid: after.isValid,
      rawBefore: before.raw,
      rawAfter: after.raw,
      fields: fields,
    );
  }

  String get beforeMessage => hasBefore
      ? 'Không thể so sánh dữ liệu trước vì snapshot không phải JSON hợp lệ.'
      : 'Snapshot trước không được lưu cùng bản ghi này.';

  String get afterMessage => hasAfter
      ? 'Không thể so sánh dữ liệu sau vì snapshot không phải JSON hợp lệ.'
      : 'Snapshot sau không được lưu cùng bản ghi này.';

  bool get hasAnyValidSnapshot =>
      (hasBefore && isBeforeValid) || (hasAfter && isAfterValid);

  static _DecodedSnapshot _decode(String? raw) {
    if (raw == null || raw.trim().isEmpty) {
      return const _DecodedSnapshot(values: {}, isValid: true, raw: null);
    }
    try {
      final decoded = jsonDecode(raw);
      final values = <String, Object?>{};
      if (decoded is Map) {
        _flatten(decoded, '', values);
      } else {
        values['value'] = decoded;
      }
      return _DecodedSnapshot(values: values, isValid: true, raw: raw);
    } on FormatException {
      return _DecodedSnapshot(values: {}, isValid: false, raw: raw);
    }
  }

  static void _flatten(
    Map<dynamic, dynamic> source,
    String prefix,
    Map<String, Object?> target,
  ) {
    final entries = source.entries.toList()
      ..sort((a, b) => a.key.toString().compareTo(b.key.toString()));
    for (final entry in entries) {
      final key = entry.key.toString();
      final path = prefix.isEmpty ? key : '$prefix.$key';
      if (entry.value is Map) {
        _flatten(entry.value as Map, path, target);
      } else {
        target[path] = entry.value;
      }
    }
  }

  static String _formatValue(Object? value, {required String key}) {
    if (value == null) return 'Chưa có dữ liệu';
    if (value is bool) return value ? 'Có' : 'Không';
    if (value is Map || value is List) return jsonEncode(value);
    const enumValueLabels = {
      'ACTIVE': 'Hoạt động',
      'HIDDEN': 'Đã ẩn',
      'DELETED': 'Đã xóa',
      'BANNED': 'Đã khóa',
      'INACTIVE': 'Đã vô hiệu hóa',
      'PUBLIC': 'Công khai',
      'PRIVATE': 'Riêng tư',
      'ADMIN': 'Quản trị viên',
      'MODERATOR': 'Người kiểm duyệt',
      'USER': 'Người dùng',
      'SUCCESS': 'Thành công',
      'FAILED': 'Thất bại',
      'DELIVERY_FAILED': 'Gửi dữ liệu thất bại',
      'DRAFT': 'Bản nháp',
      'PUBLISHED': 'Đã đăng',
      'CANCELLED': 'Đã hủy',
    };
    const enumKeys = {'status', 'visibility', 'role', 'resultStatus'};
    final text = value.toString();
    return enumKeys.contains(key.split('.').last)
        ? enumValueLabels[text] ?? text
        : text;
  }

  static String _fieldLabel(String path) {
    const exactLabels = {
      'administrativeArea.code': 'Mã khu vực hành chính',
      'administrativeArea.name': 'Tên khu vực hành chính',
      'placeId': 'Mã địa điểm',
      'itineraryId': 'Mã lịch trình',
      'postId': 'Mã bài viết',
      'userId': 'Mã người dùng',
      'authorId': 'Mã tác giả',
      'totalDays': 'Số ngày',
      'moderationReason': 'Lý do kiểm duyệt',
      'maintenanceMode': 'Chế độ bảo trì',
    };
    final exact = exactLabels[path];
    if (exact != null) return exact;

    const keyLabels = {
      'code': 'Mã',
      'name': 'Tên',
      'title': 'Tiêu đề',
      'category': 'Danh mục',
      'address': 'Địa chỉ',
      'status': 'Trạng thái',
      'visibility': 'Chế độ hiển thị',
      'role': 'Vai trò',
      'username': 'Tên tài khoản',
      'handle': 'Tên định danh',
      'email': 'Email',
      'reason': 'Lý do',
      'createdAt': 'Thời điểm tạo',
      'updatedAt': 'Thời điểm cập nhật',
      'publishedAt': 'Thời điểm đăng',
      'totalDays': 'Số ngày',
      'authorId': 'Mã tác giả',
      'userId': 'Mã người dùng',
      'placeId': 'Mã địa điểm',
      'itineraryId': 'Mã lịch trình',
      'postId': 'Mã bài viết',
      'mediaAssetId': 'Mã tài nguyên hình ảnh',
      'administrativeCode': 'Mã khu vực hành chính',
      'moderationReason': 'Lý do kiểm duyệt',
    };
    final segments = path.split('.');
    final last = segments.last;
    final leaf = keyLabels[last] ?? _humanizePathSegment(last);
    if (segments.length == 1) return leaf;
    final parent = _humanizePathSegment(segments[segments.length - 2]);
    return '$parent · $leaf';
  }

  static String _humanizePathSegment(String value) => value
      .replaceAllMapped(
        RegExp(r'([a-z])([A-Z])'),
        (match) => '${match[1]} ${match[2]}',
      )
      .replaceAll('_', ' ')
      .toLowerCase()
      .split(' ')
      .where((word) => word.isNotEmpty)
      .map((word) => '${word[0].toUpperCase()}${word.substring(1)}')
      .join(' ');
}

class _DecodedSnapshot {
  final Map<String, Object?> values;
  final bool isValid;
  final String? raw;

  bool get hasSnapshot => raw?.trim().isNotEmpty ?? false;

  const _DecodedSnapshot({
    required this.values,
    required this.isValid,
    required this.raw,
  });
}
