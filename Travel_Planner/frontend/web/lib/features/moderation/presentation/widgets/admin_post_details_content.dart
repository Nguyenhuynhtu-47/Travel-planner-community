import 'package:flutter/material.dart';

import '../../../../core/constants/api_constants.dart';
import '../../../../core/theme/app_colors.dart';
import '../../../../shared/widgets/admin_status_badge.dart';
import '../../data/models/admin_post_model.dart';

class AdminPostDetailsContent extends StatelessWidget {
  final AdminPostModel post;

  const AdminPostDetailsContent({super.key, required this.post});

  String _resolveImageUrl(String rawUrl) {
    final trimmed = rawUrl.trim();
    if (trimmed.isEmpty) return '';
    if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
      return trimmed;
    }
    if (trimmed.startsWith('/')) return '${ApiConstants.baseUrl}$trimmed';
    return '${ApiConstants.baseUrl}/$trimmed';
  }

  String _formatDateTime(DateTime dateTime) {
    final day = dateTime.day.toString().padLeft(2, '0');
    final month = dateTime.month.toString().padLeft(2, '0');
    final hour = dateTime.hour.toString().padLeft(2, '0');
    final minute = dateTime.minute.toString().padLeft(2, '0');
    return '$day/$month/${dateTime.year} $hour:$minute';
  }

  @override
  Widget build(BuildContext context) {
    final avatar = post.author.avatar;
    final username = post.author.username?.trim();
    final handle = post.author.handle.trim();
    final itinerary = post.itinerary;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Row(
          children: [
            CircleAvatar(
              radius: 18,
              backgroundColor: AppColors.primaryLight,
              backgroundImage: avatar != null && avatar.isNotEmpty
                  ? NetworkImage(_resolveImageUrl(avatar))
                  : null,
              child: avatar == null || avatar.isEmpty
                  ? Text(
                      post.author.displayName.isNotEmpty
                          ? post.author.displayName[0].toUpperCase()
                          : 'U',
                      style: const TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.bold,
                        color: AppColors.primary,
                      ),
                    )
                  : null,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    post.author.displayName,
                    style: const TextStyle(
                      fontWeight: FontWeight.w600,
                      fontSize: 13.5,
                    ),
                  ),
                  Text(
                    [
                      if (username != null && username.isNotEmpty) username,
                      if (handle.isNotEmpty) '@$handle',
                    ].join(' · '),
                    style: const TextStyle(
                      color: AppColors.textMuted,
                      fontSize: 11.5,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
        const SizedBox(height: 20),
        const Text(
          'Nội dung:',
          style: TextStyle(
            fontWeight: FontWeight.w600,
            fontSize: 12.5,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: 6),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: AppColors.surfaceSubtle,
            borderRadius: BorderRadius.circular(8),
            border: Border.all(color: AppColors.border),
          ),
          child: SelectableText(
            post.content.isNotEmpty
                ? post.content
                : '(Không có nội dung văn bản)',
            style: const TextStyle(
              fontSize: 13,
              height: 1.45,
              color: AppColors.textPrimary,
            ),
          ),
        ),
        if (post.mediaUrls.isNotEmpty) ...[
          const SizedBox(height: 20),
          Text(
            'Ảnh đính kèm (${post.mediaUrls.length}):',
            style: const TextStyle(
              fontWeight: FontWeight.w600,
              fontSize: 12.5,
              color: AppColors.textPrimary,
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: post.mediaUrls.map((url) {
              final fullUrl = _resolveImageUrl(url);
              return ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: InkWell(
                  onTap: () => showDialog<void>(
                    context: context,
                    builder: (dialogContext) => Dialog(
                      backgroundColor: Colors.transparent,
                      child: Stack(
                        alignment: Alignment.topRight,
                        children: [
                          Image.network(
                            fullUrl,
                            fit: BoxFit.contain,
                            errorBuilder: (_, _, _) => Container(
                              padding: const EdgeInsets.all(32),
                              color: AppColors.surface,
                              child: const Icon(
                                Icons.broken_image,
                                size: 48,
                                color: AppColors.textMuted,
                              ),
                            ),
                          ),
                          IconButton(
                            icon: const Icon(Icons.close, color: Colors.white),
                            onPressed: () => Navigator.of(
                              dialogContext,
                              rootNavigator: true,
                            ).pop(),
                          ),
                        ],
                      ),
                    ),
                  ),
                  child: Container(
                    width: 90,
                    height: 90,
                    decoration: BoxDecoration(
                      border: Border.all(color: AppColors.border),
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Image.network(
                      fullUrl,
                      fit: BoxFit.cover,
                      loadingBuilder: (_, child, progress) => progress == null
                          ? child
                          : const Center(
                              child: CircularProgressIndicator(strokeWidth: 2),
                            ),
                      errorBuilder: (_, _, _) => const Center(
                        child: Icon(
                          Icons.broken_image,
                          color: AppColors.textMuted,
                          size: 24,
                        ),
                      ),
                    ),
                  ),
                ),
              );
            }).toList(),
          ),
        ],
        if (itinerary != null || post.itineraryUnavailable) ...[
          const SizedBox(height: 20),
          const Text(
            'Lịch trình đính kèm:',
            style: TextStyle(
              fontWeight: FontWeight.w600,
              fontSize: 12.5,
              color: AppColors.textPrimary,
            ),
          ),
          const SizedBox(height: 8),
          if (itinerary != null)
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppColors.surfaceSubtle,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: AppColors.border),
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (itinerary.coverImage != null &&
                      itinerary.coverImage!.trim().isNotEmpty)
                    ClipRRect(
                      borderRadius: BorderRadius.circular(6),
                      child: Image.network(
                        _resolveImageUrl(itinerary.coverImage!),
                        width: 76,
                        height: 76,
                        fit: BoxFit.cover,
                        errorBuilder: (_, _, _) => const SizedBox(
                          width: 76,
                          height: 76,
                          child: Icon(Icons.broken_image_outlined),
                        ),
                      ),
                    ),
                  if (itinerary.coverImage != null &&
                      itinerary.coverImage!.trim().isNotEmpty)
                    const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          itinerary.title,
                          style: const TextStyle(fontWeight: FontWeight.w600),
                        ),
                        const SizedBox(height: 4),
                        Text('Lịch trình #${itinerary.itineraryId}'),
                        if (itinerary.location?.isNotEmpty == true)
                          Text('Địa điểm: ${itinerary.location}'),
                        Text('Thời lượng: ${itinerary.totalDays} ngày'),
                        if (itinerary.budget != null)
                          Text('Ngân sách: ${itinerary.budget}'),
                      ],
                    ),
                  ),
                ],
              ),
            )
          else
            const Text('Lịch trình đính kèm hiện không còn khả dụng.'),
        ],
        const SizedBox(height: 16),
        Wrap(
          spacing: 16,
          runSpacing: 6,
          children: [
            Text('Lượt thích: ${post.likeCount}'),
            Text('Bình luận: ${post.commentCount}'),
            Text('Ngày đăng: ${_formatDateTime(post.createdAt)}'),
            Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Text('Trạng thái: '),
                AdminStatusBadge(status: post.status),
              ],
            ),
          ],
        ),
        if (post.moderationReason?.isNotEmpty == true) ...[
          const SizedBox(height: 12),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
            decoration: BoxDecoration(
              color: AppColors.warningLight,
              borderRadius: BorderRadius.circular(8),
              border: Border.all(color: AppColors.warningBorder),
            ),
            child: Text(
              'Lý do kiểm duyệt: ${post.moderationReason}',
              style: const TextStyle(
                color: AppColors.warning,
                fontSize: 12,
                fontWeight: FontWeight.w500,
              ),
            ),
          ),
        ],
      ],
    );
  }
}
