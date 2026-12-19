import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/social/data/community_post_repository.dart';
import 'package:mobile/features/social/data/models/post_model.dart';
import 'package:mobile/features/social/presentation/community_feed_notifier.dart';
import 'package:mobile/features/messaging/data/messaging_repository.dart';
import 'package:mobile/features/messaging/data/models/friend_request.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';

class _GuestFeedRepository extends CommunityPostRepository {
  int publicCalls = 0;
  int followingCalls = 0;
  Future<List<PostModel>>? publicResponse;
  Future<List<PostModel>>? followingResponse;
  Future<int>? totalUnreadResponse;
  bool failUnreadCount = false;
  Object? publicError;
  Object? followingError;

  @override
  Future<List<PostModel>> getPublicFeed({
    int page = 0,
    int size = 10,
    String? token,
  }) async {
    publicCalls++;
    if (publicError != null) throw publicError!;
    return publicResponse ?? const [];
  }

  @override
  Future<int> getTotalUnread({required String token}) => failUnreadCount
      ? Future.error(StateError('unread count unavailable'))
      : totalUnreadResponse ?? Future.value(0);

  @override
  Future<List<PostModel>> getFollowingFeed({
    int page = 0,
    int size = 10,
    required String token,
  }) async {
    followingCalls++;
    if (followingError != null) throw followingError!;
    return followingResponse ?? const [];
  }
}

class _DelayedMessagingRepository extends MessagingRepository {
  Future<int>? pendingCount;
  Future<int>? unreadCount;
  bool failRequests = false;
  bool failCounts = false;

  @override
  Future<PageResult<FriendRequest>> requests(
    String token,
    String direction, {
    int page = 0,
  }) async {
    if (failRequests) throw StateError('friend requests unavailable');
    return const PageResult<FriendRequest>(
      content: [],
      pageNumber: 0,
      pageSize: 30,
      totalElements: 0,
      totalPages: 1,
      isLast: true,
    );
  }

  @override
  Future<int> pendingMessageRequestCount(String token) => failCounts
      ? Future.error(StateError('message request count unavailable'))
      : pendingCount ?? Future.value(0);

  @override
  Future<int> unreadMessageRequestCount(String token) => failCounts
      ? Future.error(StateError('unread message count unavailable'))
      : unreadCount ?? Future.value(0);
}

void main() {
  test(
    'TC-FE-UNIT-COMM-06: [checkpoint] Tải bảng tin lần đầu cho tài khoản - gom 4 ca (06,07,08,09)',
    () async {
    // TC-FE-UNIT-COMM-06: Tải bảng tin lần đầu cho tài khoản
    await (() async {
      // Bước 1: Đăng nhập thành công giữ đủ feed công khai, feed đang theo dõi và các badge.
      final repository = _GuestFeedRepository()
        ..publicResponse = Future.value([
          PostModel(
            postId: 1,
            content: 'public post',
            author: const PostAuthorModel(userId: 2, handle: 'author'),
            mediaUrls: const [],
            mediaAssetIds: const [],
            createdAt: DateTime(2026),
          ),
        ])
        ..followingResponse = Future.value([
          PostModel(
            postId: 2,
            content: 'following post',
            author: const PostAuthorModel(userId: 3, handle: 'followed'),
            mediaUrls: const [],
            mediaAssetIds: const [],
            createdAt: DateTime(2026),
          ),
        ])
        ..totalUnreadResponse = Future.value(5);
      final messaging = _DelayedMessagingRepository()
        ..pendingCount = Future.value(2)
        ..unreadCount = Future.value(3);
      final notifier = CommunityFeedNotifier(
        repository: repository,
        messagingRepository: messaging,
      );
      addTearDown(notifier.dispose);

      await notifier.loadInitial('signed-in-token');

      expect(notifier.publicPosts.single.postId, 1);
      expect(notifier.followingPosts.single.postId, 2);
      expect(notifier.unreadMessagesCount, 5);
      expect(notifier.friendRequestsCount, 0);
      expect(notifier.messageRequestsCount, 2);
      expect(notifier.unreadStrangerMessagesCount, 3);

      // Bước 2: Toàn bộ nguồn badge ném lỗi → count an toàn bằng 0 và không có activity.
      final failingRepository = _GuestFeedRepository()..failUnreadCount = true;
      final failingMessaging = _DelayedMessagingRepository()
        ..failRequests = true
        ..failCounts = true;
      final failingNotifier = CommunityFeedNotifier(
        repository: failingRepository,
        messagingRepository: failingMessaging,
      );
      addTearDown(failingNotifier.dispose);

      await failingNotifier.fetchBadges('signed-in-token');

      expect(failingNotifier.unreadMessagesCount, 0);
      expect(failingNotifier.friendRequestsCount, 0);
      expect(failingNotifier.messageRequestsCount, 0);
      expect(failingNotifier.unreadStrangerMessagesCount, 0);
      expect(failingNotifier.hasCommunityActivity, isFalse);
    })();
    // TC-FE-UNIT-COMM-07: Tải bảng tin theo trạng thái tài khoản
    await (() async {
      // Bước 1: Guest dùng mọi thao tác feed nhưng repository không nhận request nào.
      final repository = _GuestFeedRepository();
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      await notifier.loadInitial(null);
      await notifier.refresh(null);
      await notifier.loadMore(null);
      await notifier.loadPublic(null, refresh: true);
      await notifier.loadFollowing('', refresh: true);
      await notifier.fetchBadges('');
      notifier.setTab(1, null);

      expect(repository.publicCalls, 0);
      expect(repository.followingCalls, 0);
      expect(notifier.publicPosts, isEmpty);
      expect(notifier.followingPosts, isEmpty);
      expect(notifier.unreadMessagesCount, 0);
      expect(notifier.friendRequestsCount, 0);
      expect(notifier.currentTab, 1);

      // Bước 2: Tài khoản đang dùng gặp lỗi feed → isLoading false và error tương ứng từng tab.
      final errorRepository = _GuestFeedRepository()
        ..publicError = StateError('public offline')
        ..followingError = StateError('following offline');
      final errorNotifier = CommunityFeedNotifier(repository: errorRepository);
      addTearDown(errorNotifier.dispose);

      await errorNotifier.loadPublic('account-token', refresh: true);
      expect(errorNotifier.error, 'Không thể tải bảng tin công đồng');
      expect(errorNotifier.isLoading, isFalse);

      errorRepository.publicError = null;
      errorNotifier.setTab(1, 'account-token');
      errorRepository.followingError = StateError('following offline');
      await Future<void>.delayed(Duration.zero);
      expect(errorNotifier.error, 'Không thể tải bảng tin đang theo dõi');
      expect(errorNotifier.isLoading, isFalse);
    })();
    // TC-FE-UNIT-COMM-08: Đồng bộ bài viết realtime
    await (() async {
      final notifier = CommunityFeedNotifier(
        repository: _GuestFeedRepository(),
      );
      addTearDown(notifier.dispose);
      final post = _post(id: 20, owner: true, likes: 0, comments: 1);

      // Bước 1: Bài mới xuất hiện ở cả feed công khai và feed đang theo dõi.
      notifier.addPost(post);
      expect(notifier.publicPosts.single.postId, 20);
      expect(notifier.followingPosts.single.postId, 20);

      // Bước 2: Like và delta comment cập nhật đồng thời cả hai danh sách.
      notifier.applyLikeUpdate(20, true, 1);
      notifier.updateCommentCount(20, -3);
      expect(notifier.publicPosts.single.isLikedByMe, isTrue);
      expect(notifier.followingPosts.single.likeCount, 1);
      expect(notifier.publicPosts.single.commentCount, 0);
      expect(notifier.followingPosts.single.commentCount, 0);

      // Bước 3: Xóa bài gỡ khỏi cả hai danh sách.
      notifier.removePost(20);
      expect(notifier.publicPosts, isEmpty);
      expect(notifier.followingPosts, isEmpty);
    })();
    // TC-FE-UNIT-COMM-09: Cách ly tài khoản sau reset
    await (() async {
      // Bước 1: Lỗi feed tới sau logout không set error trên Guest state.
      final errorRepository = _GuestFeedRepository();
      final publicResponse = Completer<List<PostModel>>();
      final followingResponse = Completer<List<PostModel>>();
      errorRepository.publicResponse = publicResponse.future;
      errorRepository.followingResponse = followingResponse.future;
      final errorNotifier = CommunityFeedNotifier(repository: errorRepository);
      addTearDown(errorNotifier.dispose);

      final publicLoad = errorNotifier.loadPublic('old-account', refresh: true);
      final followingLoad = errorNotifier.loadFollowing(
        'old-account',
        refresh: true,
      );
      errorNotifier.resetForAccount();
      publicResponse.completeError(StateError('late public failure'));
      followingResponse.completeError(StateError('late following failure'));
      await Future.wait([publicLoad, followingLoad]);

      expect(errorNotifier.error, isNull);
      expect(errorNotifier.isLoading, isFalse);
      expect(errorNotifier.publicPosts, isEmpty);
      expect(errorNotifier.followingPosts, isEmpty);

      // Bước 2: Trang công khai của tài khoản cũ không repopulate Guest.
      final publicRepository = _GuestFeedRepository();
      final publicOnlyResponse = Completer<List<PostModel>>();
      publicRepository.publicResponse = publicOnlyResponse.future;
      final publicNotifier = CommunityFeedNotifier(repository: publicRepository);
      addTearDown(publicNotifier.dispose);

      final pendingPublicLoad = publicNotifier.loadPublic(
        'old-account-token',
        refresh: true,
      );
      publicNotifier.resetForAccount();
      publicOnlyResponse.complete([
        PostModel(
          postId: 10,
          content: 'private post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingPublicLoad;

      expect(publicNotifier.publicPosts, isEmpty);
      expect(publicNotifier.isLoading, isFalse);
      expect(publicNotifier.error, isNull);

      // Bước 3: Trang đang theo dõi của tài khoản cũ không repopulate tài khoản kế tiếp.
      final followingRepository = _GuestFeedRepository();
      final followingOnlyResponse = Completer<List<PostModel>>();
      followingRepository.followingResponse = followingOnlyResponse.future;
      final followingNotifier = CommunityFeedNotifier(
        repository: followingRepository,
      );
      addTearDown(followingNotifier.dispose);

      final pendingFollowingLoad = followingNotifier.loadFollowing(
        'old-account-token',
        refresh: true,
      );
      followingNotifier.resetForAccount();
      followingOnlyResponse.complete([
        PostModel(
          postId: 11,
          content: 'private following post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingFollowingLoad;

      expect(followingNotifier.followingPosts, isEmpty);
      expect(followingNotifier.isLoading, isFalse);

      // Bước 4: Trang phân trang chậm bị loại, không append bài của tài khoản trước.
      final pagingRepository = _GuestFeedRepository();
      final pagingResponse = Completer<List<PostModel>>();
      pagingRepository.publicResponse = pagingResponse.future;
      final pagingNotifier = CommunityFeedNotifier(repository: pagingRepository);
      addTearDown(pagingNotifier.dispose);

      final pendingMoreLoad = pagingNotifier.loadMore('old-account-token');
      pagingNotifier.resetForAccount();
      pagingResponse.complete([
        PostModel(
          postId: 12,
          content: 'private older post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingMoreLoad;

      expect(pagingNotifier.publicPosts, isEmpty);
      expect(pagingNotifier.isLoadingMore, isFalse);

      // Bước 5: Badge đọc được muộn sau reset không thể quay lại trạng thái tài khoản cũ.
      final unreadResponse = Completer<int>();
      final pendingResponse = Completer<int>();
      final strangerResponse = Completer<int>();
      final badgeRepository = _GuestFeedRepository();
      badgeRepository.totalUnreadResponse = unreadResponse.future;
      final badgeMessaging = _DelayedMessagingRepository()
        ..pendingCount = pendingResponse.future
        ..unreadCount = strangerResponse.future;
      final badgeNotifier = CommunityFeedNotifier(
        repository: badgeRepository,
        messagingRepository: badgeMessaging,
      );
      addTearDown(badgeNotifier.dispose);

      badgeRepository.publicResponse = Future.value(const []);
      final pendingBadges = badgeNotifier.fetchBadges('old-account-token');
      badgeNotifier.resetForAccount();
      unreadResponse.complete(9);
      pendingResponse.complete(4);
      strangerResponse.complete(6);
      await pendingBadges;

      expect(badgeNotifier.unreadMessagesCount, 0);
      expect(badgeNotifier.friendRequestsCount, 0);
      expect(badgeNotifier.messageRequestsCount, 0);
      expect(badgeNotifier.unreadStrangerMessagesCount, 0);
    })();
    },
  );}

PostModel _post({
  required int id,
  bool owner = false,
  int likes = 0,
  int comments = 0,
}) => PostModel(
  postId: id,
  content: 'post $id',
  author: const PostAuthorModel(userId: 2, handle: 'author'),
  mediaUrls: const [],
  mediaAssetIds: const [],
  isOwner: owner,
  likeCount: likes,
  commentCount: comments,
  createdAt: DateTime(2026),
);
