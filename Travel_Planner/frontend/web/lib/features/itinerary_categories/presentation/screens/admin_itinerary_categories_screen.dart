import 'dart:async';

import 'package:flutter/material.dart';
import 'package:travel_planner_web/core/network/api_exception.dart';
import 'package:travel_planner_web/core/theme/app_colors.dart';
import 'package:travel_planner_web/features/itinerary_categories/data/category_icon_catalog.dart';
import 'package:travel_planner_web/features/itinerary_categories/presentation/widgets/itinerary_category_form_dialog.dart';
import 'package:travel_planner_web/shared/widgets/admin_data_table.dart';
import 'package:travel_planner_web/shared/widgets/admin_page_header.dart';
import 'package:travel_planner_web/shared/widgets/admin_status_badge.dart';
import 'package:travel_planner_web/shared/widgets/admin_toolbar.dart';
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
    final value = await showDialog<ItineraryCategoryFormValue>(
      context: context,
      builder: (_) => ItineraryCategoryFormDialog(
        initialName: item?['name']?.toString(),
        initialDescription: item?['description']?.toString(),
        initialIconCode: item?['iconCode']?.toString(),
      ),
    );
    if (value == null || !mounted) return;
    final token = widget.authNotifier.token;
    if (token == null || token.isEmpty) return;

    setState(() => _saving = true);
    try {
      await widget.repository.save(
        token,
        id: (item?['categoryId'] as num?)?.toInt(),
        name: value.name,
        description: value.description,
        iconCode: value.iconCode,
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
            content: Text(
              'Không thể lưu. Tên danh mục hoặc icon không hợp lệ.',
            ),
          ),
        );
      }
    } finally {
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
  Widget build(BuildContext context) {
    final hasFilters = _search.text.trim().isNotEmpty || _status != 'ALL';
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        AdminPageHeader(
          title: 'Quản lý danh mục lịch trình',
          subtitle: 'Quản lý danh mục, biểu tượng và trạng thái sử dụng.',
          actions: [
            Text(
              '$_total danh mục',
              style: const TextStyle(
                color: AppColors.textSecondary,
                fontSize: 12,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(width: 12),
            OutlinedButton.icon(
              onPressed: _loading ? null : _load,
              icon: const Icon(Icons.refresh, size: 16),
              label: const Text('Làm mới'),
            ),
            const SizedBox(width: 8),
            FilledButton.icon(
              onPressed: _saving ? null : () => _edit(),
              icon: const Icon(Icons.add, size: 17),
              label: const Text('Thêm danh mục'),
            ),
          ],
        ),
        AdminToolbar(
          searchField: TextField(
            controller: _search,
            onChanged: _searchChanged,
            onSubmitted: (value) {
              _debounce?.cancel();
              _page = 0;
              _load();
            },
            style: const TextStyle(fontSize: 13),
            decoration: InputDecoration(
              isDense: true,
              hintText: 'Tìm tên hoặc mô tả danh mục',
              prefixIcon: const Icon(Icons.search, size: 17),
              suffixIcon: _search.text.isEmpty
                  ? null
                  : IconButton(
                      tooltip: 'Xóa tìm kiếm',
                      onPressed: () {
                        _search.clear();
                        _page = 0;
                        _load();
                      },
                      icon: const Icon(Icons.close, size: 16),
                    ),
              filled: true,
              fillColor: AppColors.surface,
            ),
          ),
          filters: [
            SizedBox(
              width: 190,
              child: DropdownButtonFormField<String>(
                initialValue: _status,
                isExpanded: true,
                decoration: const InputDecoration(
                  isDense: true,
                  labelText: 'Trạng thái',
                ),
                items: const [
                  DropdownMenuItem(
                    value: 'ALL',
                    child: Text('Tất cả trạng thái'),
                  ),
                  DropdownMenuItem(
                    value: 'ACTIVE',
                    child: Text('Đang hoạt động'),
                  ),
                  DropdownMenuItem(
                    value: 'INACTIVE',
                    child: Text('Ngừng hoạt động'),
                  ),
                ],
                onChanged: (value) {
                  if (value == null) return;
                  setState(() {
                    _status = value;
                    _page = 0;
                  });
                  _load();
                },
              ),
            ),
            if (hasFilters)
              TextButton.icon(
                onPressed: () {
                  _search.clear();
                  setState(() {
                    _status = 'ALL';
                    _page = 0;
                  });
                  _load();
                },
                icon: const Icon(Icons.filter_alt_off_outlined, size: 16),
                label: const Text('Xóa bộ lọc'),
              ),
          ],
        ),
        if (_error != null)
          Container(
            margin: const EdgeInsets.fromLTRB(24, 12, 24, 0),
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 9),
            decoration: BoxDecoration(
              color: AppColors.errorLight,
              border: Border.all(color: AppColors.errorBorder),
              borderRadius: BorderRadius.circular(AppRadius.sm),
            ),
            child: Row(
              children: [
                const Icon(
                  Icons.error_outline,
                  color: AppColors.error,
                  size: 18,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    _error!,
                    style: const TextStyle(
                      color: AppColors.error,
                      fontSize: 13,
                    ),
                  ),
                ),
                TextButton(onPressed: _load, child: const Text('Thử lại')),
              ],
            ),
          ),
        Expanded(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: LayoutBuilder(
              builder: (context, constraints) {
                const minTableWidth = 1050.0;
                const columnSpacing = 18.0;
                const horizontalMargin = 14.0;
                final tableWidth = constraints.maxWidth > minTableWidth
                    ? constraints.maxWidth
                    : minTableWidth;
                final columnContentWidth =
                    tableWidth - horizontalMargin * 2 - columnSpacing * 6;
                final sttWidth = columnContentWidth * 0.05;
                final nameWidth = columnContentWidth * 0.19;
                final iconWidth = columnContentWidth * 0.10;
                final descriptionWidth = columnContentWidth * 0.27;
                final countWidth = columnContentWidth * 0.12;
                final statusWidth = columnContentWidth * 0.14;
                final actionsWidth = columnContentWidth * 0.13;

                return AdminDataTable(
                  isLoading: _loading,
                  emptyMessage: _error == null
                      ? 'Không tìm thấy danh mục phù hợp.'
                      : 'Không thể tải danh mục. Hãy thử lại.',
                  minWidth: tableWidth,
                  columnSpacing: columnSpacing,
                  horizontalMargin: horizontalMargin,
                  currentPage: _page,
                  totalPages: _pages,
                  totalElements: _total,
                  pageSize: 20,
                  onPageChanged: (page) {
                    if (page == _page || page < 0) return;
                    setState(() => _page = page);
                    _load();
                  },
                  columns: [
                    AdminDataColumn(
                      label: SizedBox(
                        width: sttWidth,
                        child: const Center(child: Text('STT')),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: nameWidth,
                        child: const Text('TÊN DANH MỤC'),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: iconWidth,
                        child: const Text('ICON'),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: descriptionWidth,
                        child: const Text('MÔ TẢ'),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: countWidth,
                        child: const Center(child: Text('SỐ LỊCH TRÌNH')),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: statusWidth,
                        child: const Center(child: Text('TRẠNG THÁI')),
                      ),
                    ),
                    AdminDataColumn(
                      label: SizedBox(
                        width: actionsWidth,
                        child: const Center(child: Text('THAO TÁC')),
                      ),
                    ),
                  ],
                  rows: List.generate(_items.length, (index) {
                    final item = _items[index];
                    final active = item['active'] == true;
                    final iconOption = CategoryIconCatalog.resolve(
                      item['iconCode']?.toString(),
                    );
                    return AdminDataRow(
                      cells: [
                        SizedBox(
                          width: sttWidth,
                          child: Center(
                            child: Text('${_page * 20 + index + 1}'),
                          ),
                        ),
                        SizedBox(
                          width: nameWidth,
                          child: Text(
                            item['name']?.toString() ?? '',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                        SizedBox(
                          width: iconWidth,
                          child: Tooltip(
                            message: '${iconOption.label} · ${iconOption.code}',
                            child: Row(
                              children: [
                                Icon(
                                  iconOption.icon,
                                  color: AppColors.primary,
                                  size: 20,
                                ),
                                const SizedBox(width: 7),
                                Flexible(
                                  child: Text(
                                    iconOption.code,
                                    overflow: TextOverflow.ellipsis,
                                    style: const TextStyle(fontSize: 11),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                        SizedBox(
                          width: descriptionWidth,
                          child: Text(
                            item['description']?.toString() ?? '-',
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                        SizedBox(
                          width: countWidth,
                          child: Center(
                            child: Text('${item['itineraryCount'] ?? 0}'),
                          ),
                        ),
                        SizedBox(
                          width: statusWidth,
                          child: Center(
                            child: AdminStatusBadge(
                              status: active ? 'ACTIVE' : 'INACTIVE',
                              customLabel: active
                                  ? 'Hoạt động'
                                  : 'Ngừng hoạt động',
                            ),
                          ),
                        ),
                        SizedBox(
                          width: actionsWidth,
                          child: Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              IconButton(
                                tooltip: 'Chỉnh sửa',
                                onPressed: _saving
                                    ? null
                                    : () => _edit(item: item),
                                icon: const Icon(Icons.edit_outlined, size: 18),
                              ),
                              Switch.adaptive(
                                value: active,
                                activeTrackColor: AppColors.success,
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
                );
              },
            ),
          ),
        ),
      ],
    );
  }
}
