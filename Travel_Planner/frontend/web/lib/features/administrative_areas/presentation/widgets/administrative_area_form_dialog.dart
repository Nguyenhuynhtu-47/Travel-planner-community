import 'package:flutter/material.dart';

import '../../data/models/administrative_area_model.dart';

class AdministrativeAreaFormDialog extends StatefulWidget {
  final bool isProvince;
  final AdministrativeAreaNodeModel? area;
  final String? parentCode;

  const AdministrativeAreaFormDialog({
    super.key,
    required this.isProvince,
    this.area,
    this.parentCode,
  });

  @override
  State<AdministrativeAreaFormDialog> createState() =>
      _AdministrativeAreaFormDialogState();
}

class _AdministrativeAreaFormDialogState
    extends State<AdministrativeAreaFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _codeController;
  late final TextEditingController _nameController;
  late String _areaType;

  bool get _isEditing => widget.area != null;

  @override
  void initState() {
    super.initState();
    _codeController = TextEditingController(text: widget.area?.code ?? '');
    _nameController = TextEditingController(text: widget.area?.name ?? '');
    _areaType =
        widget.area?.areaType ?? (widget.isProvince ? 'PROVINCE' : 'COMMUNE');
  }

  @override
  void dispose() {
    _codeController.dispose();
    _nameController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final typeOptions = widget.isProvince
        ? const ['PROVINCE', 'CENTRAL_CITY']
        : const ['COMMUNE', 'WARD', 'SPECIAL_ZONE'];

    return AlertDialog(
      title: Text(
        _isEditing
            ? 'Sửa đơn vị hành chính'
            : widget.isProvince
            ? 'Thêm đơn vị cấp tỉnh'
            : 'Thêm đơn vị cấp dưới',
      ),
      content: SizedBox(
        width: 420,
        child: Form(
          key: _formKey,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextFormField(
                controller: _codeController,
                readOnly: _isEditing,
                decoration: const InputDecoration(
                  labelText: 'Mã đơn vị *',
                  helperText:
                      'Mã không thể thay đổi sau khi tạo để bảo toàn liên kết.',
                ),
                validator: (value) {
                  final code = value?.trim() ?? '';
                  if (code.isEmpty) return 'Vui lòng nhập mã đơn vị.';
                  if (code.length > 20) {
                    return 'Mã không được vượt quá 20 ký tự.';
                  }
                  return null;
                },
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _nameController,
                maxLength: 150,
                decoration: const InputDecoration(labelText: 'Tên đơn vị *'),
                validator: (value) => (value?.trim().isEmpty ?? true)
                    ? 'Vui lòng nhập tên đơn vị.'
                    : null,
              ),
              const SizedBox(height: 8),
              DropdownButtonFormField<String>(
                isExpanded: true,
                initialValue: _areaType,
                decoration: const InputDecoration(labelText: 'Loại đơn vị *'),
                items: typeOptions
                    .map(
                      (type) => DropdownMenuItem(
                        value: type,
                        child: Text(
                          _typeLabel(type),
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                    )
                    .toList(),
                onChanged: _isEditing
                    ? null
                    : (value) {
                        if (value != null) setState(() => _areaType = value);
                      },
              ),
              if (!widget.isProvince && widget.parentCode != null) ...[
                const SizedBox(height: 12),
                Align(
                  alignment: Alignment.centerLeft,
                  child: Text('Tỉnh/thành phố cha: ${widget.parentCode}'),
                ),
              ],
              if (_isEditing) ...[
                const SizedBox(height: 12),
                const Align(
                  alignment: Alignment.centerLeft,
                  child: Text(
                    'Mã, cấp hành chính và đơn vị cha được khóa để bảo toàn quan hệ dữ liệu.',
                    style: TextStyle(fontSize: 12),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: () {
            if (!_formKey.currentState!.validate()) return;
            Navigator.of(context).pop({
              'code': _codeController.text.trim(),
              'name': _nameController.text.trim(),
              'areaType': _areaType,
              'parentCode': widget.parentCode,
            });
          },
          child: Text(_isEditing ? 'Lưu thay đổi' : 'Tạo đơn vị'),
        ),
      ],
    );
  }

  String _typeLabel(String type) => switch (type) {
    'PROVINCE' => 'Tỉnh',
    'CENTRAL_CITY' => 'Thành phố trực thuộc Trung ương',
    'COMMUNE' => 'Xã',
    'WARD' => 'Phường',
    'SPECIAL_ZONE' => 'Đặc khu',
    _ => type,
  };
}
