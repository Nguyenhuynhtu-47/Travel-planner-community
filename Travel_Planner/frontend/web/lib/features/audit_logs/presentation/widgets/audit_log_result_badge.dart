import 'package:flutter/material.dart';

import '../../../../core/theme/app_colors.dart';
import '../audit_log_presentation.dart';

class AuditLogResultBadge extends StatelessWidget {
  final String status;

  const AuditLogResultBadge({super.key, required this.status});

  @override
  Widget build(BuildContext context) {
    final normalized = status.trim().toUpperCase();
    final successful = normalized == 'SUCCESS';
    final failed = normalized == 'FAILED' || normalized == 'DELIVERY_FAILED';
    final background = successful
        ? AppColors.successLight
        : failed
        ? AppColors.errorLight
        : AppColors.surfaceSubtle;
    final border = successful
        ? AppColors.successBorder
        : failed
        ? AppColors.errorBorder
        : AppColors.border;
    final foreground = successful
        ? AppColors.success
        : failed
        ? AppColors.error
        : AppColors.textSecondary;

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(AppRadius.badge),
        border: Border.all(color: border),
      ),
      child: Text(
        AuditLogPresentation.resultLabel(status),
        style: TextStyle(
          fontSize: 11.5,
          fontWeight: FontWeight.w600,
          color: foreground,
        ),
      ),
    );
  }
}
