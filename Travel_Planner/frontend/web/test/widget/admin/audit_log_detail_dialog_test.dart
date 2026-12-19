import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:travel_planner_web/features/audit_logs/data/audit_log_repository.dart';
import 'package:travel_planner_web/features/audit_logs/data/models/audit_log_model.dart';
import 'package:travel_planner_web/features/audit_logs/presentation/widgets/audit_log_detail_dialog.dart';

class _SingleDetailRepository extends AuditLogRepository {
  final AuditLogDetailModel detail;

  _SingleDetailRepository(this.detail);

  @override
  Future<AuditLogDetailModel> getAuditLogById(
    int logId, {
    String? token,
  }) async => detail;
}

AuditLogDetailModel _detail({String? before, String? after}) =>
    AuditLogDetailModel(
      logId: 13,
      actorId: 4,
      actorUsername: 'admin',
      actionType: 'PLACE_ADMIN_AREA_LINK',
      targetType: 'PLACE',
      targetId: '12',
      resultStatus: 'SUCCESS',
      createdAt: DateTime(2026, 12, 5, 23, 40, 40),
      beforeDataJson: before,
      afterDataJson: after,
    );

Future<void> _openDialog(
  WidgetTester tester,
  AuditLogDetailModel detail, {
  Size size = const Size(1440, 960),
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  await tester.pumpWidget(
    MaterialApp(
      home: Builder(
        builder: (context) => Scaffold(
          body: TextButton(
            onPressed: () => showDialog<void>(
              context: context,
              builder: (_) => AuditLogDetailDialog(
                logId: detail.logId,
                repository: _SingleDetailRepository(detail),
              ),
            ),
            child: const Text('Mở'),
          ),
        ),
      ),
    ),
  );
  await tester.tap(find.text('Mở'));
  await tester.pumpAndSettle();
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('AuditLogDetailDialog snapshot states', () {
    testWidgets('TC-UI-ADM-75: shows only the after snapshot without assuming creation', (
      tester,
    ) async {
      await _openDialog(
        tester,
        _detail(after: jsonEncode({'name': 'Phường Sơn Trà'})),
      );
      addTearDown(tester.view.resetPhysicalSize);

      expect(
        find.text('Snapshot trước không được lưu cùng bản ghi này.'),
        findsOneWidget,
      );
      expect(find.text('Tên'), findsOneWidget);
      expect(find.text('Phường Sơn Trà'), findsOneWidget);
      expect(find.textContaining('tạo mới'), findsNothing);
    });

    testWidgets('TC-UI-ADM-76: shows only the before snapshot', (tester) async {
      await _openDialog(
        tester,
        _detail(before: jsonEncode({'status': 'ACTIVE'})),
      );
      addTearDown(tester.view.resetPhysicalSize);

      expect(
        find.text('Snapshot sau không được lưu cùng bản ghi này.'),
        findsOneWidget,
      );
      expect(find.text('Hoạt động'), findsOneWidget);
      expect(find.text('Không có snapshot'), findsOneWidget);
    });

    testWidgets('TC-UI-ADM-77: explains when neither snapshot was saved', (tester) async {
      await _openDialog(tester, _detail());
      addTearDown(tester.view.resetPhysicalSize);

      expect(
        find.text('Snapshot trước không được lưu cùng bản ghi này.'),
        findsOneWidget,
      );
      expect(
        find.text('Snapshot sau không được lưu cùng bản ghi này.'),
        findsOneWidget,
      );
      expect(
        find.textContaining('Không có dữ liệu trước hoặc sau'),
        findsOneWidget,
      );
    });

    testWidgets('TC-UI-ADM-78: offers invalid JSON in collapsed raw-data details', (
      tester,
    ) async {
      const raw = '{bad json';
      await _openDialog(
        tester,
        _detail(before: raw, after: '{"status":"ACTIVE"}'),
      );
      addTearDown(tester.view.resetPhysicalSize);

      expect(find.textContaining('không phải JSON hợp lệ'), findsOneWidget);
      expect(find.text(raw), findsNothing);
      await tester.ensureVisible(find.text('Xem dữ liệu gốc — Snapshot trước'));
      await tester.tap(find.text('Xem dữ liệu gốc — Snapshot trước'));
      await tester.pumpAndSettle();
      expect(find.text(raw), findsOneWidget);
    });

    testWidgets('TC-UI-ADM-79: keeps snapshot comparison columns readable on desktop', (
      tester,
    ) async {
      await _openDialog(
        tester,
        _detail(
          before: jsonEncode({'status': 'ACTIVE', 'name': 'Old value'}),
          after: jsonEncode({'status': 'HIDDEN', 'name': 'New value'}),
        ),
      );
      addTearDown(tester.view.resetPhysicalSize);

      expect(tester.getSize(find.byType(Table).first).width, greaterThan(800));
      expect(
        tester.getSize(find.text('Dữ liệu trước khi thay đổi')).width,
        greaterThan(160),
      );
      expect(tester.takeException(), isNull);
    });

    testWidgets('TC-UI-ADM-80: fits a compact viewport without overflowing', (tester) async {
      await _openDialog(
        tester,
        _detail(
          before: jsonEncode({'status': 'ACTIVE'}),
          after: jsonEncode({'status': 'HIDDEN'}),
        ),
        size: const Size(390, 844),
      );
      addTearDown(tester.view.resetPhysicalSize);

      final dialogRect = tester.getRect(find.byType(AlertDialog));
      expect(dialogRect.width, lessThanOrEqualTo(390));
      expect(tester.takeException(), isNull);
    });
  });
}
