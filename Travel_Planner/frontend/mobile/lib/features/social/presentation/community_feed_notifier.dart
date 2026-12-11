import 'package:flutter/foundation.dart';

import '../../../core/sync/app_sync_bus.dart';
import '../data/community_post_repository.dart';
import '../data/models/post_model.dart';
import '../../messaging/data/messaging_repository.dart';

class CommunityFeedNotifier extends ChangeNotifier {
  final CommunityPostRepository _repository;
  final MessagingRepository _messagingRepository;

  CommunityFeedNotifier({
    CommunityPostRepository? repository,
    MessagingRepository? messagingRepository,
  }) : _repository = repository ?? CommunityPostRepository(),
       _messagingRepository = messagingRepository ?? MessagingRepository();

  List<PostModel> _publicPosts = [];
  List<PostModel> _followingPosts = [];

  bool _loadingPublic = false;
  bool _loadingFollowing = false;
  bool _loadingMore = false;

  int _publicPage = 0;
  int _followingPage = 0;

  bool _hasMorePublic = true;
  bool _hasMoreFollowing = true;

  int _currentTab =
      0; // 0 = Public ("Dành cho bạn"), 1 = Following ("Đang theo dõi")
  String? _error;

  int _unreadMessagesCount = 0;
  int _friendRequestsCount = 0;
  int _messageRequestsCount = 0;
  int _unreadStrangerMessagesCount = 0;
  int _accountGeneration = 0;

  List<PostModel> get publicPosts => List.unmodifiable(_publicPosts);
  List<PostModel> get followingPosts => List.unmodifiable(_followingPosts);
  List<PostModel> get currentPosts =>
      _currentTab == 0 ? _publicPosts : _followingPosts;

  bool get isLoading => _currentTab == 0 ? _loadingPublic : _loadingFollowing;
  bool get isLoadingMore => _loadingMore;
  bool get hasMore => _currentTab == 0 ? _hasMorePublic : _hasMoreFollowing;
  int get currentTab => _currentTab;
  String? get error => _error;
  int get unreadMessagesCount => _unreadMessagesCount;
  int get unreadMessagesTotal =>
      _unreadMessagesCount + _unreadStrangerMessagesCount;
  int get friendRequestsCount => _friendRequestsCount;
  int get messageRequestsCount => _messageRequestsCount;
  int get unreadStrangerMessagesCount => _unreadStrangerMessagesCount;
  bool get hasCommunityActivity =>
      _unreadMessagesCount > 0 ||
      _friendRequestsCount > 0 ||
      _unreadStrangerMessagesCount > 0;

  void setTab(int tab, String? token) {
    if (_currentTab == tab) return;
    _currentTab = tab;
    notifyListeners();
    if (_currentTab == 1 &&
        _followingPosts.isEmpty &&
        token != null &&
        token.isNotEmpty) {
      loadFollowing(token, refresh: true);
    }
  }

  Future<void> loadInitial(String? token) async {
    if (token == null || token.isEmpty) {
      resetForAccount();
      return;
    }
    _error = null;
    await Future.wait([
      loadPublic(token, refresh: true),
      loadFollowing(token, refresh: true),
      fetchBadges(token),
    ]);
  }

  Future<void> refresh(String? token) async {
    if (token == null || token.isEmpty) {
      resetForAccount();
      return;
    }
    _error = null;
    if (_currentTab == 0) {
      await loadPublic(token, refresh: true);
    } else {
      await loadFollowing(token, refresh: true);
    }
    fetchBadges(token);
  }

  Future<void> loadPublic(String? token, {bool refresh = false}) async {
    if (token == null || token.isEmpty) {
      resetForAccount();
      return;
    }
    if (_loadingPublic) return;
    final generation = _accountGeneration;
    if (refresh) {
      _publicPage = 0;
      _hasMorePublic = true;
    }
    _loadingPublic = true;
    notifyListeners();

    try {
      final posts = await _repository.getPublicFeed(
        page: _publicPage,
        size: 10,
        token: token,
      );
      if (generation != _accountGeneration) return;
      final uniquePosts = <PostModel>[];
      final seen = <int>{};
      for (final p in posts) {
        if (seen.add(p.postId)) uniquePosts.add(p);
      }
      if (refresh) {
        _publicPosts = uniquePosts;
      } else {
        // Section 1.2 Offset pagination client deduplication
        final existingIds = _publicPosts.map((p) => p.postId).toSet();
        _publicPosts.addAll(
          uniquePosts.where((p) => !existingIds.contains(p.postId)),
        );
      }
      _hasMorePublic = posts.length >= 10;
      _publicPage++;
      _error = null;
    } catch (e) {
      if (generation != _accountGeneration) return;
      _error = 'Không thể tải bảng tin công đồng';
    } finally {
      if (generation == _accountGeneration) {
        _loadingPublic = false;
        notifyListeners();
      }
    }
  }

  Future<void> loadFollowing(String token, {bool refresh = false}) async {
    if (token.isEmpty) {
      resetForAccount();
      return;
    }
    if (_loadingFollowing) return;
    final generation = _accountGeneration;
    if (refresh) {
      _followingPage = 0;
      _hasMoreFollowing = true;
    }
    _loadingFollowing = true;
    notifyListeners();

    try {
      final posts = await _repository.getFollowingFeed(
        page: _followingPage,
        size: 10,
        token: token,
      );
      if (generation != _accountGeneration) return;
      final uniquePosts = <PostModel>[];
      final seen = <int>{};
      for (final p in posts) {
        if (seen.add(p.postId)) uniquePosts.add(p);
      }
      if (refresh) {
        _followingPosts = uniquePosts;
      } else {
        final existingIds = _followingPosts.map((p) => p.postId).toSet();
        _followingPosts.addAll(
          uniquePosts.where((p) => !existingIds.contains(p.postId)),
        );
      }
      _hasMoreFollowing = posts.length >= 10;
      _followingPage++;
      _error = null;
    } catch (e) {
      if (generation != _accountGeneration) return;
      _error = 'Không thể tải bảng tin đang theo dõi';
    } finally {
      if (generation == _accountGeneration) {
        _loadingFollowing = false;
        notifyListeners();
      }
    }
  }

  Future<void> loadMore(String? token) async {
    if (token == null || token.isEmpty) {
      resetForAccount();
      return;
    }
    if (_loadingMore || !hasMore) return;
    final generation = _accountGeneration;
    _loadingMore = true;
    notifyListeners();

    try {
      if (_currentTab == 0) {
        final posts = await _repository.getPublicFeed(
          page: _publicPage,
          size: 10,
          token: token,
        );
        if (generation != _accountGeneration) return;
        final existingIds = _publicPosts.map((p) => p.postId).toSet();
        final newItems = posts
            .where((p) => !existingIds.contains(p.postId))
            .toList();
        _publicPosts.addAll(newItems);
        _hasMorePublic = posts.length >= 10;
        _publicPage++;
      } else {
        final posts = await _repository.getFollowingFeed(
          page: _followingPage,
          size: 10,
          token: token,
        );
        if (generation != _accountGeneration) return;
        final existingIds = _followingPosts.map((p) => p.postId).toSet();
        final newItems = posts
            .where((p) => !existingIds.contains(p.postId))
            .toList();
        _followingPosts.addAll(newItems);
        _hasMoreFollowing = posts.length >= 10;
        _followingPage++;
      }
    } catch (_) {
      // Keep existing items on pagination error
    } finally {
      if (generation == _accountGeneration) {
        _loadingMore = false;
        notifyListeners();
      }
    }
  }

  Future<void> toggleLike(int postId, String token) async {
    int publicIndex = _publicPosts.indexWhere((p) => p.postId == postId);
    int followingIndex = _followingPosts.indexWhere((p) => p.postId == postId);

    PostModel? target = publicIndex != -1
        ? _publicPosts[publicIndex]
        : (followingIndex != -1 ? _followingPosts[followingIndex] : null);

    if (target == null) return;

    final wasLiked = target.isLikedByMe;
    final newLiked = !wasLiked;
    final newCount = wasLiked
        ? (target.likeCount > 0 ? target.likeCount - 1 : 0)
        : target.likeCount + 1;

    // Optimistic UI update
    final updated = target.copyWith(isLikedByMe: newLiked, likeCount: newCount);
    if (publicIndex != -1) _publicPosts[publicIndex] = updated;
    if (followingIndex != -1) _followingPosts[followingIndex] = updated;
    notifyListeners();

    try {
      if (newLiked) {
        await _repository.likePost(postId, token: token);
      } else {
        await _repository.unlikePost(postId, token: token);
      }
      AppSyncBus.emitPostLiked(postId, newLiked, newCount);
    } catch (e) {
      // Rollback on failure
      if (publicIndex != -1) _publicPosts[publicIndex] = target;
      if (followingIndex != -1) _followingPosts[followingIndex] = target;
      notifyListeners();
    }
  }

  void addPost(PostModel post) {
    _publicPosts.insert(0, post);
    if (post.isOwner) {
      _followingPosts.insert(0, post);
    }
    notifyListeners();
  }

  void updatePostInList(PostModel post) {
    final pubIdx = _publicPosts.indexWhere((p) => p.postId == post.postId);
    if (pubIdx != -1) _publicPosts[pubIdx] = post;

    final folIdx = _followingPosts.indexWhere((p) => p.postId == post.postId);
    if (folIdx != -1) _followingPosts[folIdx] = post;

    notifyListeners();
  }

  void applyLikeUpdate(int postId, bool isLiked, int likeCount) {
    int publicIndex = _publicPosts.indexWhere((p) => p.postId == postId);
    int followingIndex = _followingPosts.indexWhere((p) => p.postId == postId);

    if (publicIndex != -1) {
      _publicPosts[publicIndex] = _publicPosts[publicIndex].copyWith(
        isLikedByMe: isLiked,
        likeCount: likeCount,
      );
    }
    if (followingIndex != -1) {
      _followingPosts[followingIndex] = _followingPosts[followingIndex]
          .copyWith(isLikedByMe: isLiked, likeCount: likeCount);
    }
    if (publicIndex != -1 || followingIndex != -1) {
      notifyListeners();
    }
  }

  void removePost(int postId) {
    _publicPosts.removeWhere((p) => p.postId == postId);
    _followingPosts.removeWhere((p) => p.postId == postId);
    notifyListeners();
  }

  void updateCommentCount(int postId, int delta) {
    final pubIdx = _publicPosts.indexWhere((p) => p.postId == postId);
    if (pubIdx != -1) {
      final p = _publicPosts[pubIdx];
      final newCount = (p.commentCount + delta) < 0
          ? 0
          : p.commentCount + delta;
      _publicPosts[pubIdx] = p.copyWith(commentCount: newCount);
    }

    final folIdx = _followingPosts.indexWhere((p) => p.postId == postId);
    if (folIdx != -1) {
      final p = _followingPosts[folIdx];
      final newCount = (p.commentCount + delta) < 0
          ? 0
          : p.commentCount + delta;
      _followingPosts[folIdx] = p.copyWith(commentCount: newCount);
    }

    notifyListeners();
  }

  Future<void> fetchBadges(String token) async {
    if (token.isEmpty) {
      resetForAccount();
      return;
    }
    final generation = _accountGeneration;
    final results = await Future.wait<Object?>([
      _repository
          .getTotalUnread(token: token)
          .then<Object?>((value) => value, onError: (_, _) => null),
      _messagingRepository
          .requests(token, 'received')
          .then<Object?>(
            (value) => value.totalElements,
            onError: (_, _) => null,
          ),
      _messagingRepository
          .pendingMessageRequestCount(token)
          .then<Object?>((value) => value, onError: (_, _) => null),
      _messagingRepository
          .unreadMessageRequestCount(token)
          .then<Object?>((value) => value, onError: (_, _) => null),
    ]);
    if (generation != _accountGeneration) return;
    if (results[0] is int) _unreadMessagesCount = results[0] as int;
    if (results[1] is int) _friendRequestsCount = results[1] as int;
    if (results[2] is int) _messageRequestsCount = results[2] as int;
    if (results[3] is int) _unreadStrangerMessagesCount = results[3] as int;
    notifyListeners();
  }

  void clearBadges() {
    _unreadMessagesCount = 0;
    _friendRequestsCount = 0;
    _messageRequestsCount = 0;
    _unreadStrangerMessagesCount = 0;
    notifyListeners();
  }

  void resetForAccount() {
    _accountGeneration++;
    _publicPosts = [];
    _followingPosts = [];
    _publicPage = 0;
    _followingPage = 0;
    _hasMorePublic = true;
    _hasMoreFollowing = true;
    _loadingPublic = false;
    _loadingFollowing = false;
    _loadingMore = false;
    _error = null;
    _unreadMessagesCount = 0;
    _friendRequestsCount = 0;
    _messageRequestsCount = 0;
    _unreadStrangerMessagesCount = 0;
    notifyListeners();
  }
}
