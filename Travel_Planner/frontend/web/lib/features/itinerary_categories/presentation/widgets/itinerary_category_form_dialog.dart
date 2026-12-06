import 'package:flutter/material.dart';
import 'package:travel_planner_web/core/theme/app_colors.dart';

import '../../data/category_icon_catalog.dart';
import 'category_icon_picker.dart';

class ItineraryCategoryFormValue {
  final String name;
  final String? description;
  final String iconCode;

  const ItineraryCategoryFormValue({
    required this.name,
    required this.description,
    required this.iconCode,
  });
}

class ItineraryCategoryFormDialog extends StatefulWidget {
  final String? initialName;
  final String? initialDescription;
  final String? initialIconCode;

  const ItineraryCategoryFormDialog({
    super.key,
    this.initialName,
    this.initialDescription,
    this.initialIconCode,
  });

  @override
  State<ItineraryCategoryFormDialog> createState() =>
      _ItineraryCategoryFormDialogState();
}

class _ItineraryCategoryFormDialogState
    extends State<ItineraryCategoryFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _nameController;
  late final TextEditingController _descriptionController;
  late String _selectedIconCode;

  bool get _isEditing => widget.initialName != null;

  @override
  void initState() {
    super.initState();
    _nameController = TextEditingController(text: widget.initialName ?? '');
    _descriptionController = TextEditingController(
      text: widget.initialDescription ?? '',
    );
    _selectedIconCode = CategoryIconCatalog.resolve(widget.initialIconCode)
        .code;
  }

  @override
  void dispose() {
    _nameController.dispose();
    _descriptionController.dispose();
    super.dispose();
  }

  void _submit() {
    if (!_formKey.currentState!.validate()) return;
    Navigator.of(context).pop(
      ItineraryCategoryFormValue(
        name: _nameController.text.trim(),
        description: _descriptionController.text.trim().isEmpty
            ? null
            : _descriptionController.text.trim(),
        iconCode: _selectedIconCode,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final selected = CategoryIconCatalog.resolve(_selectedIconCode);
    return AlertDialog(
      title: Text(_isEditing ? 'Chỉnh sửa danh mục' : 'Thêm danh mục'),
      content: SizedBox(
        width: 540,
        child: ConstrainedBox(
          constraints: BoxConstraints(
            maxHeight: MediaQuery.sizeOf(context).height * 0.72,
          ),
          child: SingleChildScrollView(
            child: Form(
              key: _formKey,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  TextFormField(
                    controller: _nameController,
                    maxLength: 100,
                    decoration: const InputDecoration(
                      labelText: 'Tên danh mục',
                    ),
                    validator: (value) => value == null || value.trim().isEmpty
                        ? 'Nhập tên danh mục'
                        : null,
                  ),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Container(
                        width: 42,
                        height: 42,
                        decoration: BoxDecoration(
                          color: AppColors.primaryTint,
                          borderRadius: BorderRadius.circular(8),
                        ),
                        child: Icon(selected.icon, color: AppColors.primary),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text(
                              'Icon danh mục',
                              style: TextStyle(fontWeight: FontWeight.w600),
                            ),
                            Text(
                              '${selected.label} · ${selected.code}',
                              style: const TextStyle(
                                color: AppColors.textMuted,
                                fontSize: 12,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 4),
                  CategoryIconPicker(
                    selectedCode: _selectedIconCode,
                    onChanged: (code) =>
                        setState(() => _selectedIconCode = code),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _descriptionController,
                    maxLength: 500,
                    maxLines: 3,
                    decoration: const InputDecoration(labelText: 'Mô tả'),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(onPressed: _submit, child: const Text('Lưu')),
      ],
    );
  }
}
