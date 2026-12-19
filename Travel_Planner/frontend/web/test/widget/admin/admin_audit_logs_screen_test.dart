import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:travel_planner_web/core/network/api_client.dart';
import 'package:travel_planner_web/features/audit_logs/data/audit_log_repository.dart';
import 'package:travel_planner_web/features/audit_logs/presentation/screens/admin_audit_logs_screen.dart';
import 'package:travel_planner_web/features/auth/data/auth_repository.dart';
import 'package:travel_planner_web/features/auth/data/auth_storage.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';

String _createMockJwt({required int expSeconds, String role = 'ADMIN'}) {
  final header = base64Url
      .encode(utf8.encode(jsonEncode({'alg': 'HS256', 'typ': 'JWT'})))
      .replaceAll('=', '');
  final payload = base64Url
      .encode(
        utf8.encode(
          jsonEncode({'sub': 'admin_root', 'role': role, 'exp': expSeconds}),
        ),
      )
      .replaceAll('=', '');
  return '$header.$payload.sig';
}

Future<AuthNotifier> _buildNotifier(
  MockClient mockClient, {
  String role = 'ADMIN',
}) async {
  SharedPreferences.setMockInitialValues({'auth_token': 'jwt'});
  final storage = AuthStorage();
  final token = _createMockJwt(
    expSeconds: DateTime.now().millisecondsSinceEpoch ~/ 1000 + 3600,
    role: role,
  );
  await storage.saveToken(token);
  await storage.saveUser({'userId': 1, 'username': 'admin_root', 'role': role});
  final notifier = AuthNotifier(
    storage: storage,
    repository: AuthRepository(apiClient: ApiClient(client: mockClient)),
  );
  await notifier.checkAuthStatus();
  return notifier;
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  final jsonHeaders = {'content-type': 'application/json; charset=utf-8'};

  group('Audit Logs UI Tests', () {
    testWidgets(
      'TC-UI-ADM-08: Nhật ký kiểm toán — lọc hành động/đối tượng/kết quả, giữ từ khóa qua phân trang rồi mở modal chi tiết → query đúng, che dữ liệu kỹ thuật và retry/empty/chặn non-ADMIN',
      (tester) async {
        // bước 1: bảng nhật ký với bộ lọc và modal masked
        tester.view.physicalSize = const Size(1440, 960);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        final List<Map<String, String>> capturedQueries = [];

        final mockClient = MockClient((request) async {
          if (request.url.path == '/api/auth/me') {
            return http.Response(
              jsonEncode({
                'userId': 1,
                'username': 'admin_root',
                'role': 'ADMIN',
              }),
              200,
              headers: jsonHeaders,
            );
          }
          if (request.url.path == '/api/admin/audit-logs/action-types') {
            return http.Response(
              jsonEncode([
                'USER_BAN',
                'USER_UNBAN',
                'USER_ROLE_CHANGE',
                'USER_SESSIONS_REVOKE',
                'ITINERARY_MODERATE',
                'ITINERARY_PRIVATE_INSPECT',
                'PLACE_ADMIN_AREA_LINK',
                'SETTING_UPDATE',
                'ANNOUNCEMENT_CREATE',
                'POST_MODERATE',
                'TELEMETRY_OPERATIONAL',
              ]),
              200,
              headers: jsonHeaders,
            );
          }
          if (request.url.path == '/api/admin/audit-logs') {
            capturedQueries.add(request.url.queryParameters);
            final page =
                int.tryParse(request.url.queryParameters['page'] ?? '0') ?? 0;

            if (page == 1) {
              return http.Response(
                jsonEncode({
                  'content': [
                    {
                      'logId': 90,
                      'actorId': 1,
                      'actorUsername': 'admin_root',
                      'actionType': 'USER_BAN',
                      'targetType': 'USER',
                      'targetId': '205',
                      'reason': 'Spam page 2',
                      'resultStatus': 'SUCCESS',
                      'ipAddress': '10.0.0.5',
                      'correlationId': 'corr-p2',
                      'createdAt': '2026-11-20T09:00:00',
                    },
                  ],
                  'pageNumber': 1,
                  'pageSize': 20,
                  'totalElements': 21,
                  'totalPages': 2,
                  'last': true,
                }),
                200,
                headers: jsonHeaders,
              );
            }

            return http.Response(
              jsonEncode({
                'content': [
                  {
                    'logId': 101,
                    'actorId': 1,
                    'actorUsername': 'admin_root',
                    'actionType': 'ITINERARY_MODERATE',
                    'targetType': 'ITINERARY',
                    'targetId': '305',
                    'reason': 'Vi phạm nội dung',
                    'resultStatus': 'SUCCESS',
                    'ipAddress': '127.0.0.1',
                    'correlationId': 'corr-101',
                    'createdAt': '2026-11-25T10:30:00',
                  },
                ],
                'pageNumber': 0,
                'pageSize': 20,
                'totalElements': 21,
                'totalPages': 2,
                'last': false,
              }),
              200,
              headers: jsonHeaders,
            );
          }
          if (request.url.path == '/api/admin/audit-logs/101') {
            return http.Response(
              jsonEncode({
                'logId': 101,
                'actorId': 1,
                'actorUsername': 'admin_root',
                'actionType': 'ITINERARY_MODERATE',
                'targetType': 'ITINERARY',
                'targetId': '305',
                'reason': 'Vi phạm nội dung',
                'resultStatus': 'SUCCESS',
                'ipAddress': '127.0.0.1',
                'userAgent': 'Chrome-Test-Agent',
                'correlationId': 'corr-101',
                'createdAt': '2026-11-25T10:30:00',
                'beforeDataJson':
                    '{"status":"ACTIVE","password":"***MASKED***"}',
                'afterDataJson': '{"status":"HIDDEN","token":"***MASKED***"}',
              }),
              200,
              headers: jsonHeaders,
            );
          }
          return http.Response('Not Found', 404);
        });

        final apiClient = ApiClient(client: mockClient);
        final authNotifier = await _buildNotifier(mockClient);

        await tester.pumpWidget(
          MaterialApp(
            home: AdminAuditLogsScreen(
              authNotifier: authNotifier,
              repository: AuditLogRepository(apiClient: apiClient),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Verify the row uses localized action and target labels.
        expect(find.text('admin_root'), findsOneWidget);
        expect(find.text('Kiểm duyệt lịch trình'), findsWidgets);
        expect(find.text('ITINERARY_MODERATE'), findsNothing);
        expect(find.text('Lịch trình #305'), findsWidgets);

        // The filter uses backend action types but omits uninstrumented enum values.
        await tester.tap(find.byType(DropdownButtonFormField<String>).first);
        await tester.pumpAndSettle();
        expect(find.text('Kiểm duyệt bài viết'), findsNothing);
        expect(find.text('Hoạt động kỹ thuật'), findsNothing);
        await tester.tap(find.text('Khóa tài khoản người dùng'));
        await tester.pumpAndSettle();
        expect(capturedQueries.last['actionType'], 'USER_BAN');
        await tester.tap(find.text('Xóa lọc'));
        await tester.pumpAndSettle();

        await tester.tap(find.byType(DropdownButtonFormField<String>).at(1));
        await tester.pumpAndSettle();
        expect(find.text('Báo cáo bài viết'), findsOneWidget);
        await tester.tap(find.text('Bài viết'));
        await tester.pumpAndSettle();
        expect(capturedQueries.last['targetType'], 'POST');
        await tester.tap(find.text('Xóa lọc'));
        await tester.pumpAndSettle();

        await tester.tap(find.byType(DropdownButtonFormField<String>).at(2));
        await tester.pumpAndSettle();
        expect(find.text('Gửi dữ liệu thất bại'), findsOneWidget);
        await tester.tap(find.text('Thất bại'));
        await tester.pumpAndSettle();
        expect(capturedQueries.last['resultStatus'], 'FAILED');
        await tester.tap(find.text('Xóa lọc'));
        await tester.pumpAndSettle();

        // Apply keyword filter
        await tester.enterText(find.byType(TextField).first, 'corr-101');
        await tester.tap(find.text('Lọc'));
        await tester.pumpAndSettle();
        expect(capturedQueries.last['keyword'], 'corr-101');

        // Switch to page 2 and verify keyword filter is preserved
        await tester.tap(find.byIcon(Icons.chevron_right));
        await tester.pumpAndSettle();
        expect(capturedQueries.last['page'], '1');
        expect(capturedQueries.last['keyword'], 'corr-101');
        expect(find.text('Người dùng #205'), findsOneWidget);

        // Switch back to page 1 and open detail dialog
        await tester.tap(find.byIcon(Icons.chevron_left));
        await tester.pumpAndSettle();

        await tester.tap(find.text('Chi tiết').first);
        await tester.pumpAndSettle();

        expect(find.text('Chi tiết hoạt động'), findsOneWidget);
        expect(find.textContaining('đã thực hiện'), findsOneWidget);
        expect(find.text('admin_root (ID: 1)'), findsNothing);
        expect(find.text('Mã người thực hiện'), findsNothing);
        expect(
          find.text('Không được cung cấp trong dữ liệu nhật ký'),
          findsOneWidget,
        );
        expect(find.text('Kiểm duyệt lịch trình'), findsWidgets);
        expect(find.text('Lịch trình #305'), findsWidgets);
        expect(find.text('Thành công'), findsWidgets);
        expect(find.text('Dữ liệu trước khi thay đổi'), findsOneWidget);
        expect(find.text('Dữ liệu sau khi thay đổi'), findsOneWidget);
        expect(find.text('Trạng thái'), findsWidgets);
        expect(find.text('Hoạt động'), findsOneWidget);
        expect(find.text('Đã ẩn'), findsOneWidget);
        expect(find.text('Chrome-Test-Agent'), findsNothing);
        expect(
          find.descendant(
            of: find.byType(AlertDialog),
            matching: find.text('corr-101'),
          ),
          findsNothing,
        );

        // Technical metadata remains available but is collapsed by default.
        await tester.ensureVisible(find.text('Thông tin kỹ thuật'));
        await tester.tap(find.text('Thông tin kỹ thuật'));
        await tester.pumpAndSettle();
        expect(find.text('Chrome-Test-Agent'), findsOneWidget);
        expect(
          find.descendant(
            of: find.byType(AlertDialog),
            matching: find.text('corr-101'),
          ),
          findsOneWidget,
        );
        expect(find.text('Mã người thực hiện'), findsOneWidget);

        // Read-only: no edit/delete buttons
        expect(find.text('Xóa'), findsNothing);
        expect(find.text('Sửa'), findsNothing);

        await tester.tap(find.text('Đóng'));
        await tester.pumpAndSettle();

        // bước 2: màn hẹp hơn với lỗi server -> Thử lại rồi empty state
        tester.view.physicalSize = const Size(1280, 800);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        bool failOnce = true;

        final errorClient = MockClient((request) async {
          if (request.url.path == '/api/auth/me') {
            return http.Response(
              jsonEncode({
                'userId': 1,
                'username': 'admin_root',
                'role': 'ADMIN',
              }),
              200,
              headers: jsonHeaders,
            );
          }
          if (request.url.path == '/api/admin/audit-logs/action-types') {
            return http.Response(
              jsonEncode([
                'USER_BAN',
                'USER_UNBAN',
                'USER_ROLE_CHANGE',
                'USER_SESSIONS_REVOKE',
                'ITINERARY_MODERATE',
                'ITINERARY_PRIVATE_INSPECT',
                'PLACE_ADMIN_AREA_LINK',
                'SETTING_UPDATE',
                'ANNOUNCEMENT_CREATE',
                'POST_MODERATE',
                'TELEMETRY_OPERATIONAL',
              ]),
              200,
              headers: jsonHeaders,
            );
          }
          if (request.url.path == '/api/admin/audit-logs') {
            if (failOnce) {
              failOnce = false;
              return http.Response(
                jsonEncode({'message': 'Lỗi kết nối Audit DB'}),
                500,
                headers: jsonHeaders,
              );
            }
            return http.Response(
              jsonEncode({
                'content': [],
                'pageNumber': 0,
                'pageSize': 20,
                'totalElements': 0,
                'totalPages': 0,
                'last': true,
              }),
              200,
              headers: jsonHeaders,
            );
          }
          return http.Response('Not Found', 404);
        });

        final errorApiClient = ApiClient(client: errorClient);
        final errorNotifier = await _buildNotifier(errorClient);

        await tester.pumpWidget(
          MaterialApp(
            home: AdminAuditLogsScreen(
              key: const ValueKey('audit-error'),
              authNotifier: errorNotifier,
              repository: AuditLogRepository(apiClient: errorApiClient),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Error state + Retry -> Empty state
        expect(find.text('Thử lại'), findsOneWidget);
        await tester.tap(find.text('Thử lại'));
        await tester.pumpAndSettle();
        expect(
          find.text('Không tìm thấy bản ghi nhật ký kiểm toán nào.'),
          findsOneWidget,
        );

        // bước 3: tài khoản USER bị chặn truy cập nhật ký
        final userMockClient = MockClient((request) async {
          if (request.url.path == '/api/auth/me') {
            return http.Response(
              jsonEncode({
                'userId': 2,
                'username': 'normal_user',
                'role': 'USER',
              }),
              200,
              headers: jsonHeaders,
            );
          }
          return http.Response('Forbidden', 403);
        });
        final userNotifier = await _buildNotifier(userMockClient, role: 'USER');
        await tester.pumpWidget(
          MaterialApp(
            home: AdminAuditLogsScreen(
              key: const ValueKey('non-admin'),
              authNotifier: userNotifier,
              repository: AuditLogRepository(
                apiClient: ApiClient(client: userMockClient),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(find.text('Truy cập bị từ chối'), findsOneWidget);
      },
    );
  });
}
