import 'dart:async';

import 'package:flutter/material.dart';
import 'package:travel_planner_web/core/network/api_exception.dart';
import 'package:travel_planner_web/core/theme/app_colors.dart';
import 'package:travel_planner_web/features/auth/presentation/auth_notifier.dart';
import 'package:travel_planner_web/features/itinerary_categories/data/itinerary_category_admin_repository.dart';

class AdminItineraryCategoriesScreen extends StatefulWidget {
  final AuthNotifier authNotifier;
  final ItineraryCategoryAdminRepository repository;
  const AdminItineraryCategoriesScreen({
    super.key,
    required this.authNotifier,
    required this.repository,
  });
  @override
  State<AdminItineraryCategoriesScreen> createState() =>
      _AdminItineraryCategoriesScreenState();
}

class _AdminItineraryCategoriesScreenState
    extends State<AdminItineraryCategoriesScreen> {
  final _search = TextEditingController();
  Timer? _debounce;
  List<Map<String, dynamic>> _items = const [];
  bool _loading = true;
  bool _saving = false;
  String _status = 'ALL';
  String? _error;
  int _page = 0;
  int _pages = 0;
  int _total = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _search.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final token = widget.authNotifier.token;
    if (token == null || token.isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Phiên đăng nhập đã hết hạn.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await widget.repository.list(
        token,
        query: _search.text.trim(),
        status: _status,
        page: _page,
      );
      if (!mounted) return;
      setState(() {
        _items = (result['content'] as List? ?? const [])
            .whereType<Map>()
            .map((v) => Map<String, dynamic>.from(v))
            .toList();
        _pages = (result['totalPages'] as num?)?.toInt() ?? 0;
        _total = (result['totalElements'] as num?)?.toInt() ?? 0;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _loading = false;
          _error = e.message;
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          _loading = false;
          _error = 'Không tải được danh mục lịch trình.';
        });
      }
    }
  }

  void _searchChanged(String _) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 300), () {
      _page = 0;
      _load();
    });
  }

  Future<void> _edit({Map<String, dynamic>? item}) async {
    final name = TextEditingController(text: item?['name']?.toString() ?? '');
    final description = TextEditingController(
      text: item?['description']?.toString() ?? '',
    );
    final formKey = GlobalKey<FormState>();
    final saved = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(item == null ? 'Thêm danh mục' : 'Chỉnh sửa danh mục'),
        content: SizedBox(
          width: 460,
          child: Form(
            key: formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextFormField(
                  controller: name,
                  maxLength: 100,
                  decoration: const InputDecoration(labelText: 'Tên danh mục'),
                  validator: (v) => v == null || v.trim().isEmpty
                      ? 'Nhập tên danh mục'
                      : null,
                ),
                TextFormField(
                  controller: description,
                  maxLength: 500,
                  maxLines: 3,
                  decoration: const InputDecoration(labelText: 'Mô tả'),
                ),
              ],
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            onPressed: () {
              if (formKey.currentState!.validate()) {
                Navigator.pop(context, true);
              }
            },
            child: const Text('Lưu'),
          ),
        ],
      ),
    );
    if (saved != true || !mounted) return;
    final token = widget.authNotifier.token;
    if (token == null) return;
    setState(() => _saving = true);
    try {
      await widget.repository.save(
        token,
        id: (item?['categoryId'] as num?)?.toInt(),
        name: name.text,
        description: description.text,
      );
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(const SnackBar(content: Text('Đã lưu danh mục.')));
        await _load();
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Không thể lưu. Tên danh mục có thể đã tồn tại.'),
          ),
        );
      }
    } finally {
      name.dispose();
      description.dispose();
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _changeStatus(Map<String, dynamic> item) async {
    final isActive = item['active'] == true;
    final id = (item['categoryId'] as num).toInt();
    final token = widget.authNotifier.token;
    if (token == null) return;
    if (isActive) {
      final result = await widget.repository.list(
        token,
        status: 'ACTIVE',
        page: 0,
        size: 100,
      );
      if (!mounted) return;
      final alternatives = (result['content'] as List? ?? const [])
          .whereType<Map>()
          .map((v) => Map<String, dynamic>.from(v))
          .where((v) => (v['categoryId'] as num?)?.toInt() != id)
          .toList();
      final count = (item['itineraryCount'] as num?)?.toInt() ?? 0;
      int? replacementId;
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (context) => StatefulBuilder(
          builder: (context, setDialogState) => AlertDialog(
            title: const Text('Ngừng hoạt động danh mục'),
            content: SizedBox(
              width: 460,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '${item['name']} đang được sử dụng bởi $count lịch trình.',
                  ),
                  if (count > 0 && alternatives.isNotEmpty) ...[
                    const SizedBox(height: 16),
                    DropdownButtonFormField<int>(
                      decoration: const InputDecoration(
                        labelText: 'Danh mục thay thế',
                      ),
                      items: alternatives
                          .map(
                            (c) => DropdownMenuItem<int>(
                              value: (c['categoryId'] as num).toInt(),
                              child: Text(c['name'].toString()),
                            ),
                          )
                          .toList(),
                      onChanged: (value) =>
                          setDialogState(() => replacementId = value),
                    ),
                    const SizedBox(height: 8),
                    const Text(
                      'Các lịch trình sẽ được chuyển trong cùng một thao tác.',
                    ),
                  ],
                  if (count > 0 && alternatives.isEmpty)
                    const Text(
                      'Hãy tạo hoặc kích hoạt một danh mục khác trước.',
                    ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: const Text('Hủy'),
              ),
              FilledButton(
                onPressed:
                    count > 0 && (alternatives.isEmpty || replacementId == null)
                    ? null
                    : () => Navigator.pop(context, true),
                child: const Text('Xác nhận'),
              ),
            ],
          ),
        ),
      );
      if (confirmed != true || !mounted) return;
      setState(() => _saving = true);
      try {
        await widget.repository.deactivate(
          token,
          id,
          replacementId: replacementId,
        );
      } catch (_) {
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(
              content: Text(
                'Không thể ngừng hoạt động; dữ liệu có thể đã thay đổi.',
              ),
            ),
          );
        }
      } finally {
        if (mounted) setState(() => _saving = false);
      }
    } else {
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Kích hoạt danh mục'),
          content: Text('Kích hoạt lại “${item['name']}”?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Hủy'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Kích hoạt'),
            ),
          ],
        ),
      );
      if (confirmed != true || !mounted) return;
      setState(() => _saving = true);
      try {
        await widget.repository.activate(token, id);
      } catch (_) {
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('Không thể kích hoạt danh mục.')),
          );
        }
      } finally {
        if (mounted) setState(() => _saving = false);
      }
    }
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Danh mục lịch trình',
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'Quản lý danh mục được dùng khi tạo và lọc lịch trình.',
                    style: TextStyle(color: AppColors.textSecondary),
                  ),
                ],
              ),
            ),
            FilledButton.icon(
              onPressed: _saving ? null : () => _edit(),
              icon: const Icon(Icons.add),
              label: const Text('Thêm danh mục'),
            ),
          ],
        ),
        const SizedBox(height: 20),
        Wrap(
          spacing: 12,
          runSpacing: 10,
          children: [
            SizedBox(
              width: 320,
              child: TextField(
                controller: _search,
                onChanged: _searchChanged,
                decoration: const InputDecoration(
                  prefixIcon: Icon(Icons.search),
                  hintText: 'Tìm danh mục',
                ),
              ),
            ),
            SizedBox(
              width: 200,
              child: DropdownButtonFormField<String>(
                initialValue: _status,
                decoration: const InputDecoration(labelText: 'Trạng thái'),
                items: const [
                  DropdownMenuItem(value: 'ALL', child: Text('Tất cả')),
                  DropdownMenuItem(
                    value: 'ACTIVE',
                    child: Text('Đang hoạt động'),
                  ),
                  DropdownMenuItem(
                    value: 'INACTIVE',
                    child: Text('Ngừng hoạt động'),
                  ),
                ],
                onChanged: (v) {
                  if (v != null) {
                    setState(() {
                      _status = v;
                      _page = 0;
                    });
                  }
                  _load();
                },
              ),
            ),
            IconButton(onPressed: _load, icon: const Icon(Icons.refresh)),
          ],
        ),
        const SizedBox(height: 16),
        Expanded(
          child: _loading
              ? const Center(child: CircularProgressIndicator())
              : _error != null
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(_error!),
                      TextButton(
                        onPressed: _load,
                        child: const Text('Thử lại'),
                      ),
                    ],
                  ),
                )
              : Card(
                  child: SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: DataTable(
                      columns: const [
                        DataColumn(label: Text('STT')),
                        DataColumn(label: Text('Tên danh mục')),
                        DataColumn(label: Text('Mô tả')),
                        DataColumn(label: Text('Số lịch trình')),
                        DataColumn(label: Text('Trạng thái')),
                        DataColumn(label: Text('Thao tác')),
                      ],
                      rows: List.generate(_items.length, (index) {
                        final item = _items[index];
                        final active = item['active'] == true;
                        return DataRow(
                          cells: [
                            DataCell(Text('${_page * 20 + index + 1}')),
                            DataCell(Text(item['name']?.toString() ?? '')),
                            DataCell(
                              SizedBox(
                                width: 240,
                                child: Text(
                                  item['description']?.toString() ?? '-',
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                ),
                              ),
                            ),
                            DataCell(Text('${item['itineraryCount'] ?? 0}')),
                            DataCell(
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 5,
                                ),
                                decoration: BoxDecoration(
                                  color: active
                                      ? Colors.green.withValues(alpha: 0.06)
                                      : AppColors.textSecondary.withValues(
                                          alpha: 0.06,
                                        ),
                                  border: Border.all(
                                    color: active
                                        ? Colors.green.withValues(alpha: 0.28)
                                        : AppColors.textSecondary.withValues(
                                            alpha: 0.25,
                                          ),
                                  ),
                                  borderRadius: BorderRadius.circular(5),
                                ),
                                child: Text(
                                  active ? 'Hoạt động' : 'Ngừng hoạt động',
                                  style: TextStyle(
                                    color: active
                                        ? Colors.green.shade700
                                        : AppColors.textSecondary,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                            ),
                            DataCell(
                              Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  IconButton(
                                    tooltip: 'Chỉnh sửa',
                                    onPressed: _saving
                                        ? null
                                        : () => _edit(item: item),
                                    icon: const Icon(Icons.edit_outlined),
                                  ),
                                  Switch(
                                    value: active,
                                    activeTrackColor: Colors.green,
                                    inactiveTrackColor: Colors.black12,
                                    onChanged: _saving
                                        ? null
                                        : (_) => _changeStatus(item),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        );
                      }),
                    ),
                  ),
                ),
        ),
        Row(
          mainAxisAlignment: MainAxisAlignment.end,
          children: [
            Text('$_total mục'),
            const SizedBox(width: 12),
            IconButton(
              onPressed: _page > 0
                  ? () {
                      setState(() => _page--);
                      _load();
                    }
                  : null,
              icon: const Icon(Icons.chevron_left),
            ),
            Text('${_pages == 0 ? 0 : _page + 1} / $_pages'),
            IconButton(
              onPressed: _page + 1 < _pages
                  ? () {
                      setState(() => _page++);
                      _load();
                    }
                  : null,
              icon: const Icon(Icons.chevron_right),
            ),
          ],
        ),
      ],
    ),
  );
}
