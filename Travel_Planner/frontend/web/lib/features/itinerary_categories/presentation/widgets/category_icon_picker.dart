import 'package:flutter/material.dart';
import 'package:travel_planner_web/core/theme/app_colors.dart';

import '../../data/category_icon_catalog.dart';

/// Visual-only picker: the form stores the selected stable code, never IconData.
class CategoryIconPicker extends StatelessWidget {
  final String selectedCode;
  final ValueChanged<String> onChanged;

  const CategoryIconPicker({
    super.key,
    required this.selectedCode,
    required this.onChanged,
  });

  @override
  Widget build(BuildContext context) {
    final groups = <String, List<CategoryIconOption>>{};
    for (final option in CategoryIconCatalog.options) {
      groups.putIfAbsent(option.group, () => []).add(option);
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        for (final entry in groups.entries) ...[
          Padding(
            padding: const EdgeInsets.only(top: 10, bottom: 6),
            child: Text(
              entry.key,
              style: const TextStyle(
                color: AppColors.textSecondary,
                fontSize: 12,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
          Wrap(
            spacing: 7,
            runSpacing: 7,
            children: [
              for (final option in entry.value)
                _IconOption(
                  option: option,
                  selected: selectedCode == option.code,
                  onTap: () => onChanged(option.code),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

class _IconOption extends StatelessWidget {
  final CategoryIconOption option;
  final bool selected;
  final VoidCallback onTap;

  const _IconOption({
    required this.option,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: option.label,
      child: Semantics(
        button: true,
        selected: selected,
        label: option.label,
        child: InkWell(
          key: ValueKey('category-icon-option-${option.code}'),
          onTap: onTap,
          borderRadius: BorderRadius.circular(AppRadius.sm),
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 120),
            width: 76,
            height: 66,
            padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 7),
            decoration: BoxDecoration(
              color: selected ? AppColors.primaryTint : AppColors.surface,
              border: Border.all(
                color: selected ? AppColors.primary : AppColors.border,
                width: selected ? 1.5 : 1,
              ),
              borderRadius: BorderRadius.circular(AppRadius.sm),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Icon(
                  option.icon,
                  size: 21,
                  color: selected ? AppColors.primary : AppColors.textSecondary,
                ),
                const SizedBox(height: 4),
                Text(
                  option.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                    fontSize: 10.5,
                    fontWeight: selected ? FontWeight.w600 : FontWeight.w400,
                    color: selected ? AppColors.primary : AppColors.textMuted,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
