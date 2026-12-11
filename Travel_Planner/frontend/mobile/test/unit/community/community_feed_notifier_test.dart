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
    'authenticated initial load retains both feeds and unread badges',
    () async {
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
    },
  );

  test(
    'Guest feed operations clear personal state without requesting posts',
    () async {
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
    },
  );

  test('failed badge sources leave safe zero counts', () async {
    final repository = _GuestFeedRepository()..failUnreadCount = true;
    final messaging = _DelayedMessagingRepository()
      ..failRequests = true
      ..failCounts = true;
    final notifier = CommunityFeedNotifier(
      repository: repository,
      messagingRepository: messaging,
    );
    addTearDown(notifier.dispose);

    await notifier.fetchBadges('signed-in-token');

    expect(notifier.unreadMessagesCount, 0);
    expect(notifier.friendRequestsCount, 0);
    expect(notifier.messageRequestsCount, 0);
    expect(notifier.unreadStrangerMessagesCount, 0);
    expect(notifier.hasCommunityActivity, isFalse);
  });

  test(
    'feed errors for the active account clear loading and expose retry state',
    () async {
      final repository = _GuestFeedRepository()
        ..publicError = StateError('public offline')
        ..followingError = StateError('following offline');
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      await notifier.loadPublic('account-token', refresh: true);
      expect(notifier.error, 'Không thể tải bảng tin công đồng');
      expect(notifier.isLoading, isFalse);

      repository.publicError = null;
      notifier.setTab(1, 'account-token');
      repository.followingError = StateError('following offline');
      await Future<void>.delayed(Duration.zero);
      expect(notifier.error, 'Không thể tải bảng tin đang theo dõi');
      expect(notifier.isLoading, isFalse);
    },
  );

  test(
    'stale feed errors after logout do not set errors on Guest state',
    () async {
      final repository = _GuestFeedRepository();
      final publicResponse = Completer<List<PostModel>>();
      final followingResponse = Completer<List<PostModel>>();
      repository.publicResponse = publicResponse.future;
      repository.followingResponse = followingResponse.future;
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      final publicLoad = notifier.loadPublic('old-account', refresh: true);
      final followingLoad = notifier.loadFollowing(
        'old-account',
        refresh: true,
      );
      notifier.resetForAccount();
      publicResponse.completeError(StateError('late public failure'));
      followingResponse.completeError(StateError('late following failure'));
      await Future.wait([publicLoad, followingLoad]);

      expect(notifier.error, isNull);
      expect(notifier.isLoading, isFalse);
      expect(notifier.publicPosts, isEmpty);
      expect(notifier.followingPosts, isEmpty);
    },
  );

  test(
    'realtime post and engagement updates stay synchronized across feeds',
    () {
      final notifier = CommunityFeedNotifier(
        repository: _GuestFeedRepository(),
      );
      addTearDown(notifier.dispose);
      final post = _post(id: 20, owner: true, likes: 0, comments: 1);

      notifier.addPost(post);
      expect(notifier.publicPosts.single.postId, 20);
      expect(notifier.followingPosts.single.postId, 20);

      notifier.applyLikeUpdate(20, true, 1);
      notifier.updateCommentCount(20, -3);
      expect(notifier.publicPosts.single.isLikedByMe, isTrue);
      expect(notifier.followingPosts.single.likeCount, 1);
      expect(notifier.publicPosts.single.commentCount, 0);
      expect(notifier.followingPosts.single.commentCount, 0);

      notifier.removePost(20);
      expect(notifier.publicPosts, isEmpty);
      expect(notifier.followingPosts, isEmpty);
    },
  );

  test(
    'an older account response cannot repopulate Guest feed state',
    () async {
      final repository = _GuestFeedRepository();
      final response = Completer<List<PostModel>>();
      repository.publicResponse = response.future;
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      final pendingLoad = notifier.loadPublic(
        'old-account-token',
        refresh: true,
      );
      notifier.resetForAccount();
      response.complete([
        PostModel(
          postId: 10,
          content: 'private post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingLoad;

      expect(notifier.publicPosts, isEmpty);
      expect(notifier.isLoading, isFalse);
      expect(notifier.error, isNull);
    },
  );

  test(
    'stale following-page response does not repopulate the next account',
    () async {
      final repository = _GuestFeedRepository();
      final response = Completer<List<PostModel>>();
      repository.followingResponse = response.future;
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      final pendingLoad = notifier.loadFollowing(
        'old-account-token',
        refresh: true,
      );
      notifier.resetForAccount();
      response.complete([
        PostModel(
          postId: 11,
          content: 'private following post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingLoad;

      expect(notifier.followingPosts, isEmpty);
      expect(notifier.isLoading, isFalse);
    },
  );

  test(
    'stale pagination response does not append a prior account post',
    () async {
      final repository = _GuestFeedRepository();
      final response = Completer<List<PostModel>>();
      repository.publicResponse = response.future;
      final notifier = CommunityFeedNotifier(repository: repository);
      addTearDown(notifier.dispose);

      final pendingLoad = notifier.loadMore('old-account-token');
      notifier.resetForAccount();
      response.complete([
        PostModel(
          postId: 12,
          content: 'private older post',
          author: const PostAuthorModel(userId: 2, handle: 'author'),
          mediaUrls: const [],
          mediaAssetIds: const [],
          createdAt: DateTime(2026),
        ),
      ]);
      await pendingLoad;

      expect(notifier.publicPosts, isEmpty);
      expect(notifier.isLoadingMore, isFalse);
    },
  );

  test('stale unread badges cannot return after account reset', () async {
    final unreadResponse = Completer<int>();
    final pendingResponse = Completer<int>();
    final strangerResponse = Completer<int>();
    final repository = _GuestFeedRepository();
    repository.totalUnreadResponse = unreadResponse.future;
    final messaging = _DelayedMessagingRepository()
      ..pendingCount = pendingResponse.future
      ..unreadCount = strangerResponse.future;
    final notifier = CommunityFeedNotifier(
      repository: repository,
      messagingRepository: messaging,
    );
    addTearDown(notifier.dispose);

    repository.publicResponse = Future.value(const []);
    final pendingBadges = notifier.fetchBadges('old-account-token');
    notifier.resetForAccount();
    unreadResponse.complete(9);
    pendingResponse.complete(4);
    strangerResponse.complete(6);
    await pendingBadges;

    expect(notifier.unreadMessagesCount, 0);
    expect(notifier.friendRequestsCount, 0);
    expect(notifier.messageRequestsCount, 0);
    expect(notifier.unreadStrangerMessagesCount, 0);
  });
}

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
