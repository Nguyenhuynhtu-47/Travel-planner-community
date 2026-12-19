import 'package:flutter_test/flutter_test.dart';
import 'package:travel_planner_web/features/audit_logs/presentation/audit_log_presentation.dart';

void main() {
  group('AuditLogPresentation', () {
    test(
      'TC-FE-UNIT-ADM-01: Dịch nhãn nhật ký kiểm toán — hành động/đối tượng/kết quả đã biết → trả nhãn tiếng Việt và dựng tóm tắt đủ bối cảnh',
      () {
        expect(
          AuditLogPresentation.actionLabel('PLACE_ADMIN_AREA_LINK'),
          'Gắn địa điểm vào khu vực hành chính',
        );
        expect(AuditLogPresentation.targetLabel('PLACE'), 'Địa điểm');
        expect(AuditLogPresentation.resultLabel('SUCCESS'), 'Thành công');

        final summary = AuditLogPresentation.summary(
          actor: 'admin',
          actionType: 'PLACE_ADMIN_AREA_LINK',
          targetType: 'PLACE',
          targetId: '12',
        );
        expect(summary, contains('admin'));
        expect(summary, contains('Gắn địa điểm vào khu vực hành chính'));
        expect(summary, contains('Địa điểm #12'));
      },
    );

    test(
      'TC-FE-UNIT-ADM-02: So sánh snapshot trước/sau — JSON hợp lệ, thiếu một bên hoặc cả hai bên, và JSON lỗi → gắn nhãn từng trường, giữ thông báo và dữ liệu thô để soi kỹ thuật',
      () {
        // bước 1: snapshot hợp lệ có cả hai phía, so sánh phẳng lẫn lồng nhau
        final comparison = AuditSnapshotComparison.parse(
          '{"status":"ACTIVE","administrativeArea":{"code":null,"name":"Cũ"}}',
          '{"status":"ACTIVE","administrativeArea":{"code":"20263","name":"Phường Sơn Trà"}}',
        );

        expect(comparison.isBeforeValid, isTrue);
        expect(comparison.isAfterValid, isTrue);
        expect(comparison.fields, hasLength(3));
        final code = comparison.fields.singleWhere(
          (field) => field.label == 'Mã khu vực hành chính',
        );
        expect(code.beforeValue, 'Chưa có dữ liệu');
        expect(code.afterValue, '20263');
        expect(code.changed, isTrue);
        final status = comparison.fields.singleWhere(
          (field) => field.label == 'Trạng thái',
        );
        expect(status.changed, isFalse);

        // bước 2: chỉ có snapshot sau
        final onlyAfter = AuditSnapshotComparison.parse(null, '{"name":"New"}');
        expect(onlyAfter.hasBefore, isFalse);
        expect(onlyAfter.hasAfter, isTrue);
        expect(onlyAfter.beforeMessage, contains('không được lưu'));
        expect(onlyAfter.fields.single.beforeValue, 'Không có snapshot');

        // bước 3: chỉ có snapshot trước
        final onlyBefore = AuditSnapshotComparison.parse(
          '{"name":"Old"}',
          null,
        );
        expect(onlyBefore.hasBefore, isTrue);
        expect(onlyBefore.hasAfter, isFalse);
        expect(onlyBefore.afterMessage, contains('không được lưu'));

        // bước 4: không có snapshot ở cả hai phía
        final neither = AuditSnapshotComparison.parse(null, '  ');
        expect(neither.fields, isEmpty);
        expect(neither.beforeMessage, isNotEmpty);
        expect(neither.afterMessage, isNotEmpty);

        // bước 5: snapshot sai cú pháp vẫn giữ nguyên dữ liệu thô
        const malformed = '{not valid json';
        final invalid = AuditSnapshotComparison.parse(
          malformed,
          '{"ok":true}',
        );

        expect(invalid.isBeforeValid, isFalse);
        expect(invalid.rawBefore, malformed);
        expect(invalid.isAfterValid, isTrue);
        expect(invalid.fields, hasLength(1));
      },
    );
  });
}
