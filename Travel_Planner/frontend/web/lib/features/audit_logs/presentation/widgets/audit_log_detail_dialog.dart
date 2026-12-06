import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../../core/theme/app_colors.dart';
import '../../data/audit_log_repository.dart';
import '../../data/models/audit_log_model.dart';
import '../audit_log_presentation.dart';
import 'audit_log_result_badge.dart';

/// Read-only detail view for one administrative activity record.
class AuditLogDetailDialog extends StatefulWidget {
  final int logId;
  final String? token;
  final AuditLogRepository? repository;

  const AuditLogDetailDialog({
    super.key,
    required this.logId,
    this.token,
    this.repository,
  });

  @override
  State<AuditLogDetailDialog> createState() => _AuditLogDetailDialogState();
}

class _AuditLogDetailDialogState extends State<AuditLogDetailDialog> {
  late final AuditLogRepository _repository;
  AuditLogDetailModel? _detail;
  bool _isLoading = true;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _repository = widget.repository ?? AuditLogRepository();
    _loadDetail();
  }

  Future<void> _loadDetail() async {
    setState(() {
      _isLoading = true;
      _errorMessage = null;
    });
    try {
      final detail = await _repository.getAuditLogById(
        widget.logId,
        token: widget.token,
      );
      if (!mounted) return;
      setState(() {
        _detail = detail;
        _isLoading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _errorMessage = error.toString().replaceFirst('Exception: ', '');
        _isLoading = false;
      });
    }
  }

  String _formatDateTime(DateTime? dateTime) {
    if (dateTime == null) return 'Không có thông tin';
    final day = dateTime.day.toString().padLeft(2, '0');
    final month = dateTime.month.toString().padLeft(2, '0');
    final year = dateTime.year.toString().padLeft(4, '0');
    final hour = dateTime.hour.toString().padLeft(2, '0');
    final minute = dateTime.minute.toString().padLeft(2, '0');
    final second = dateTime.second.toString().padLeft(2, '0');
    return '$day/$month/$year $hour:$minute:$second';
  }

  @override
  Widget build(BuildContext context) {
    final screenSize = MediaQuery.sizeOf(context);
    final dialogWidth = (screenSize.width - 32).clamp(0.0, 1080.0).toDouble();
    final contentHeight = (screenSize.height * 0.64)
        .clamp(120.0, 680.0)
        .toDouble();

    return AlertDialog(
      insetPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      constraints: BoxConstraints(maxWidth: dialogWidth),
      title: const Text(
        'Chi tiết hoạt động',
        style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700),
      ),
      content: SizedBox(
        width: dialogWidth,
        height: contentHeight,
        child: _isLoading
            ? const Center(child: CircularProgressIndicator(strokeWidth: 2.5))
            : _errorMessage != null
            ? _buildError()
            : _buildContent(_detail!),
      ),
      actions: [
        OutlinedButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Đóng'),
        ),
      ],
    );
  }

  Widget _buildError() {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            'Không thể tải chi tiết nhật ký: $_errorMessage',
            textAlign: TextAlign.center,
            style: const TextStyle(fontSize: 13, color: AppColors.error),
          ),
          const SizedBox(height: AppSpacing.md),
          OutlinedButton.icon(
            icon: const Icon(Icons.refresh, size: 16),
            label: const Text('Thử lại'),
            onPressed: _loadDetail,
          ),
        ],
      ),
    );
  }

  Widget _buildContent(AuditLogDetailModel detail) {
    final comparison = AuditSnapshotComparison.parse(
      detail.beforeDataJson,
      detail.afterDataJson,
    );
    return SingleChildScrollView(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            AuditLogPresentation.summary(
              actor: detail.actorUsername.isEmpty
                  ? 'Người quản trị'
                  : detail.actorUsername,
              actionType: detail.actionType,
              targetType: detail.targetType,
              targetId: detail.targetId,
            ),
            style: const TextStyle(
              fontSize: 14,
              height: 1.5,
              color: AppColors.textSecondary,
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          _sectionTitle('Thông tin chung'),
          const SizedBox(height: AppSpacing.sm),
          _infoRow('Người thực hiện', detail.actorUsername),
          _infoRow('Vai trò', 'Không được cung cấp trong dữ liệu nhật ký'),
          _infoRow('Thời gian thực hiện', _formatDateTime(detail.createdAt)),
          _infoRow(
            'Hành động',
            AuditLogPresentation.actionLabel(detail.actionType),
          ),
          _infoRow(
            'Đối tượng tác động',
            '${AuditLogPresentation.targetLabel(detail.targetType)} #${detail.targetId}',
          ),
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 5),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                const SizedBox(
                  width: 174,
                  child: Text(
                    'Kết quả',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.textPrimary,
                    ),
                  ),
                ),
                AuditLogResultBadge(status: detail.resultStatus),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          _sectionTitle('Lý do thực hiện'),
          const SizedBox(height: AppSpacing.xs),
          Text(
            detail.reason?.trim().isNotEmpty == true
                ? detail.reason!.trim()
                : 'Không có ghi chú.',
            style: const TextStyle(
              fontSize: 13,
              height: 1.5,
              color: AppColors.textSecondary,
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          _sectionTitle('Nội dung thay đổi'),
          const SizedBox(height: AppSpacing.sm),
          if (!comparison.hasBefore) _snapshotNotice(comparison.beforeMessage),
          if (!comparison.hasAfter) _snapshotNotice(comparison.afterMessage),
          if (comparison.hasBefore && !comparison.isBeforeValid)
            _snapshotNotice(comparison.beforeMessage),
          if (comparison.hasAfter && !comparison.isAfterValid)
            _snapshotNotice(comparison.afterMessage),
          if (comparison.fields.isNotEmpty) _buildComparisonTable(comparison),
          if (comparison.fields.isEmpty && comparison.hasAnyValidSnapshot)
            const Text(
              'Snapshot hợp lệ nhưng không có trường dữ liệu để so sánh.',
              style: TextStyle(fontSize: 12.5, color: AppColors.textSecondary),
            ),
          if (!comparison.hasBefore && !comparison.hasAfter)
            const Text(
              'Không có dữ liệu trước hoặc sau được lưu cho bản ghi này.',
              style: TextStyle(fontSize: 12.5, color: AppColors.textSecondary),
            ),
          if (comparison.hasBefore && !comparison.isBeforeValid)
            _rawSnapshot('Snapshot trước', comparison.rawBefore),
          if (comparison.hasAfter && !comparison.isAfterValid)
            _rawSnapshot('Snapshot sau', comparison.rawAfter),
          const SizedBox(height: AppSpacing.md),
          const Divider(height: 1),
          _buildTechnicalDetails(detail),
        ],
      ),
    );
  }

  Widget _sectionTitle(String title) => Text(
    title,
    style: const TextStyle(
      fontSize: 14,
      fontWeight: FontWeight.w700,
      color: AppColors.textPrimary,
    ),
  );

  Widget _infoRow(String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 5),
      child: LayoutBuilder(
        builder: (context, constraints) {
          final compact = constraints.maxWidth < 520;
          final labelWidth = compact ? 130.0 : 174.0;
          return Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SizedBox(
                width: labelWidth,
                child: Text(
                  label,
                  style: const TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              Expanded(
                child: SelectableText(
                  value.isEmpty ? 'Không có thông tin' : value,
                  style: const TextStyle(
                    fontSize: 12.5,
                    color: AppColors.textSecondary,
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }

  Widget _snapshotNotice(String message) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpacing.xs),
    child: Text(
      message,
      style: const TextStyle(
        fontSize: 12,
        color: AppColors.textMuted,
        fontStyle: FontStyle.italic,
      ),
    ),
  );

  Widget _buildComparisonTable(AuditSnapshotComparison comparison) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final availableWidth = constraints.maxWidth.isFinite
            ? constraints.maxWidth
            : 900.0;
        final tableWidth = availableWidth < 820 ? 820.0 : availableWidth;
        return SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: SizedBox(
            width: tableWidth,
            child: Table(
              columnWidths: {
                0: FixedColumnWidth(tableWidth * 0.28),
                1: FixedColumnWidth(tableWidth * 0.36),
                2: FixedColumnWidth(tableWidth * 0.36),
              },
              border: TableBorder(
                horizontalInside: BorderSide(color: AppColors.border),
                top: BorderSide(color: AppColors.border),
                bottom: BorderSide(color: AppColors.border),
              ),
              children: [
                TableRow(
                  decoration: const BoxDecoration(
                    color: AppColors.surfaceSubtle,
                  ),
                  children: [
                    _tableCell('Trường dữ liệu', isHeader: true),
                    _tableCell('Dữ liệu trước khi thay đổi', isHeader: true),
                    _tableCell('Dữ liệu sau khi thay đổi', isHeader: true),
                  ],
                ),
                ...comparison.fields.map(
                  (field) => TableRow(
                    decoration: BoxDecoration(
                      color: field.changed
                          ? AppColors.primary.withValues(alpha: 0.055)
                          : AppColors.surface,
                    ),
                    children: [
                      _tableCell(field.label, isHeader: false),
                      _tableCell(field.beforeValue, isHeader: false),
                      _tableCell(field.afterValue, isHeader: false),
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _tableCell(String value, {required bool isHeader}) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 9),
    child: SelectableText(
      value,
      style: TextStyle(
        fontSize: isHeader ? 11.5 : 12,
        fontWeight: isHeader ? FontWeight.w700 : FontWeight.w500,
        color: AppColors.textPrimary,
      ),
    ),
  );

  Widget _rawSnapshot(String title, String? raw) {
    if (raw == null) return const SizedBox.shrink();
    return ExpansionTile(
      tilePadding: EdgeInsets.zero,
      title: Text('Xem dữ liệu gốc — $title'),
      childrenPadding: const EdgeInsets.only(bottom: AppSpacing.sm),
      children: [
        Align(
          alignment: Alignment.centerLeft,
          child: SelectableText(
            raw,
            style: const TextStyle(
              fontFamily: 'monospace',
              fontSize: 11,
              color: AppColors.textSecondary,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildTechnicalDetails(AuditLogDetailModel detail) {
    return ExpansionTile(
      tilePadding: EdgeInsets.zero,
      title: const Text(
        'Thông tin kỹ thuật',
        style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
      ),
      childrenPadding: const EdgeInsets.only(bottom: AppSpacing.sm),
      children: [
        _infoRow('Mã người thực hiện', '${detail.actorId}'),
        _infoRow('Địa chỉ IP', detail.ipAddress ?? 'Không có thông tin'),
        _infoRow(
          'Trình duyệt / ứng dụng',
          detail.userAgent ?? 'Không có thông tin',
        ),
        _technicalCorrelationRow(detail.correlationId),
      ],
    );
  }

  Widget _technicalCorrelationRow(String? correlationId) {
    final value = correlationId?.trim().isNotEmpty == true
        ? correlationId!.trim()
        : 'Không có thông tin';
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 5),
      child: Row(
        children: [
          const SizedBox(
            width: 174,
            child: Text(
              'Mã tương quan',
              style: TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w600,
                color: AppColors.textPrimary,
              ),
            ),
          ),
          Expanded(
            child: SelectableText(
              value,
              style: const TextStyle(fontSize: 12.5),
            ),
          ),
          if (value != 'Không có thông tin')
            IconButton(
              tooltip: 'Sao chép mã tương quan',
              visualDensity: VisualDensity.compact,
              icon: const Icon(Icons.copy_outlined, size: 16),
              onPressed: () async {
                await Clipboard.setData(ClipboardData(text: value));
                if (!mounted) return;
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Đã sao chép mã tương quan.')),
                );
              },
            ),
        ],
      ),
    );
  }
}
