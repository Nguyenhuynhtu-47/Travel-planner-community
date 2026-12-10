import 'dart:async';

import 'package:mobile/core/network/api_exception.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/comments/data/comments_repository.dart';
import 'package:mobile/features/comments/data/models/itinerary_comment.dart';
import 'package:mobile/features/comments/presentation/comments_notifier.dart';
import 'package:mobile/features/explore/data/models/page_result.dart';

class _CommentsRepository extends CommentsRepository {
  final Map<int, List<ItineraryComment>> activityRoots = {};
  int? repliedTo;
  Object? failure;
  int writes = 0;
  Completer<ItineraryComment>? pendingWrite;
  final Map<int, List<ItineraryComment>> itineraryPages = {};
  void checkFailure() {
    if (failure != null) throw failure!;
  }

  @override
  Future<ItineraryComment> createComment(
    int itineraryId, {
    required String content,
    required String token,
  }) async {
    checkFailure();
    writes++;
    return pendingWrite != null
        ? pendingWrite!.future
        : ItineraryComment(commentId: 30, content: content);
  }

  @override
  Future<ItineraryComment> createActivityComment(
    int activityId, {
    required String content,
    required String token,
  }) => createComment(activityId, content: content, token: token);
  @override
  Future<ItineraryComment> updateComment(
    int commentId, {
    required String content,
    required String token,
  }) async {
    checkFailure();
    writes++;
    return ItineraryComment(commentId: commentId, content: content);
  }

  @override
  Future<void> deleteComment(int commentId, {required String token}) async {
    checkFailure();
    writes++;
  }

  int _replyPage = 0;
  int get lastReplyPage => _replyPage;
  @override
  Future<PageResult<ItineraryComment>> getComments(
    int itineraryId, {
    int page = 0,
    int size = 10,
  }) async {
    checkFailure();
    return _page(
      itineraryPages[page] ?? [],
      page,
      !itineraryPages.containsKey(page + 1),
    );
  }

  @override
  Future<PageResult<ItineraryComment>> getActivityComments(
    int activityId, {
    int page = 0,
    int size = 10,
  }) async => _page(activityRoots[activityId] ?? [], page, true);
  @override
  Future<PageResult<ItineraryComment>> getReplies(
    int commentId, {
    int page = 0,
    int size = 10,
  }) async {
    checkFailure();
    _replyPage = page;
    final values = page == 0
        ? [_comment(8, root: 5, parent: 5)]
        : [_comment(8, root: 5, parent: 5), _comment(9, root: 5, parent: 8)];
    return _page(values, page, page > 0);
  }

  @override
  Future<ItineraryComment> createReply(
    int commentId, {
    required String content,
    required String token,
  }) async {
    checkFailure();
    repliedTo = commentId;
    return _comment(20, root: 5, parent: commentId);
  }

  PageResult<ItineraryComment> _page(
    List<ItineraryComment> values,
    int page,
    bool last,
  ) => PageResult(
    content: values,
    pageNumber: page,
    pageSize: 10,
    totalElements: values.length,
    totalPages: last ? page + 1 : page + 2,
    isLast: last,
  );
  ItineraryComment _comment(int id, {int? root, int? parent}) =>
      ItineraryComment(
        commentId: id,
        content: 'c$id',
        rootCommentId: root,
        parentCommentId: parent,
      );
}

void main() {
  test(
    'root pagination appends pages and stops at the server last page',
    () async {
      final repository = _CommentsRepository()
        ..itineraryPages[0] = [ItineraryComment(commentId: 1, content: 'first')]
        ..itineraryPages[1] = [
          ItineraryComment(commentId: 2, content: 'second'),
        ];
      final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
      addTearDown(notifier.dispose);
      await notifier.loadMore();
      expect(notifier.comments, isEmpty);
      await notifier.load();
      expect(notifier.hasMore, isTrue);
      await notifier.loadMore();
      expect(notifier.comments.map((item) => item.commentId), [1, 2]);
      expect(notifier.hasMore, isFalse);
      await notifier.loadMore();
      expect(notifier.comments, hasLength(2));
    },
  );

  test('load preserves API status and retry clears stale errors', () async {
    final repository = _CommentsRepository()
      ..failure = ApiException(statusCode: 403, message: 'Private itinerary');
    final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
    addTearDown(notifier.dispose);
    await notifier.load();
    expect(notifier.errorStatusCode, 403);
    expect(notifier.errorMessage, 'Private itinerary');
    expect(notifier.isLoading, isFalse);
    repository.failure = null;
    await notifier.load(refresh: true);
    expect(notifier.errorMessage, isNull);
    expect(notifier.errorStatusCode, isNull);
  });

  test('unexpected failures leave load and submit flags reusable', () async {
    final repository = _CommentsRepository()..failure = StateError('offline');
    final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
    addTearDown(notifier.dispose);
    await notifier.load();
    expect(notifier.errorMessage, contains('Không thể tải bình luận'));
    expect(await notifier.submit('new', 'token'), isFalse);
    expect(notifier.submitError, contains('Không thể gửi bình luận'));
    expect(notifier.isSubmitting, isFalse);
    repository.failure = null;
    expect(await notifier.submit(' new ', 'token'), isTrue);
    expect(notifier.comments.single.content, 'new');
  });

  test('blank content or missing authentication never writes', () async {
    final repository = _CommentsRepository();
    final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
    addTearDown(notifier.dispose);
    expect(await notifier.submit('  ', 'token'), isFalse);
    expect(await notifier.submit('text', null), isFalse);
    expect(await notifier.updateComment(1, 'text', ''), isFalse);
    expect(await notifier.updateComment(1, ' ', 'token'), isFalse);
    expect(await notifier.deleteComment(1, null), isFalse);
    expect(repository.writes, 0);
  });

  test(
    'an in-flight submit prevents duplicate writes and disposal is safe',
    () async {
      final repository = _CommentsRepository()
        ..pendingWrite = Completer<ItineraryComment>();
      final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
      final pending = notifier.submit('first', 'token');
      expect(notifier.isSubmitting, isTrue);
      expect(await notifier.submit('second', 'token'), isFalse);
      notifier.dispose();
      repository.pendingWrite!.complete(
        ItineraryComment(commentId: 1, content: 'first'),
      );
      expect(await pending, isTrue);
      expect(repository.writes, 1);
    },
  );

  test('activity submit prepends a root and increases loaded total', () async {
    final repository = _CommentsRepository();
    final notifier = CommentsNotifier.forActivity(
      activityId: 8,
      repository: repository,
    );
    addTearDown(notifier.dispose);
    await notifier.load();
    expect(await notifier.submit('activity comment', 'token'), isTrue);
    expect(notifier.comments.first.content, 'activity comment');
    expect(notifier.totalElements, 1);
  });

  test(
    'direct reply updates root count and survives collapsed thread refresh',
    () async {
      final repository = _CommentsRepository();
      final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
      addTearDown(notifier.dispose);
      notifier.comments.add(ItineraryComment(commentId: 5, content: 'root'));
      expect(
        await notifier.submit('reply', 'token', parentCommentId: 5),
        isTrue,
      );
      expect(notifier.comments.single.replyCount, 1);
      expect(notifier.collapsedReplyPreviews[5]!.commentId, 20);
      await notifier.loadReplies(5, refresh: true);
      expect(notifier.replies[5]!.map((item) => item.commentId), [20, 8]);
      expect(notifier.hasLoadedReplies(5), isTrue);
      expect(notifier.repliesHaveMore(5), isTrue);
    },
  );

  test(
    'editing updates a loaded reply and deleting retains its tombstone',
    () async {
      final repository = _CommentsRepository();
      final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
      addTearDown(notifier.dispose);
      notifier.comments.add(
        ItineraryComment(commentId: 5, content: 'root', replyCount: 1),
      );
      await notifier.loadReplies(5);
      expect(await notifier.updateComment(8, ' edited ', 'token'), isTrue);
      expect(notifier.replies[5]!.single.content, 'edited');
      // Reload restores the original relationship supplied by the server.
      await notifier.loadReplies(5, refresh: true);
      expect(await notifier.deleteComment(8, 'token'), isTrue);
      expect(notifier.replies[5]!.single.deleted, isTrue);
      expect(notifier.comments.single.replyCount, 0);
      expect(await notifier.deleteComment(99, 'token'), isTrue);
      expect(notifier.comments, hasLength(1));
    },
  );

  test(
    'root deletion preserves its thread and edit errors preserve content',
    () async {
      final repository = _CommentsRepository();
      final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
      addTearDown(notifier.dispose);
      notifier.comments.add(
        ItineraryComment(commentId: 5, content: 'root', replyCount: 2),
      );
      await notifier.loadReplies(5);
      expect(await notifier.deleteComment(5, 'token'), isTrue);
      expect(notifier.comments.single.deleted, isTrue);
      expect(notifier.comments.single.replyCount, 2);
      expect(notifier.replies[5], hasLength(1));
      repository.failure = StateError('offline');
      expect(await notifier.updateComment(5, 'edited', 'token'), isFalse);
      expect(notifier.submitError, contains('Không thể sửa'));
      expect(await notifier.deleteComment(5, 'token'), isFalse);
      expect(notifier.submitError, contains('Không thể xóa'));
      expect(notifier.isSubmitting, isFalse);
    },
  );

  test('reply and submit API errors expose server feedback without corrupting lists', () async {
    final repository = _CommentsRepository()
      ..failure = ApiException(statusCode: 429, message: 'Please wait');
    final notifier = CommentsNotifier(itineraryId: 7, repository: repository);
    addTearDown(notifier.dispose);
    await notifier.loadReplies(5);
    expect(notifier.errorMessage, 'Please wait');
    expect(notifier.loadingReplies, isEmpty);
    expect(await notifier.submit('text', 'token'), isFalse);
    expect(notifier.submitError, 'Please wait');
    expect(notifier.comments, isEmpty);
    repository.failure = StateError('offline');
    await notifier.loadReplies(5);
    expect(notifier.errorMessage, contains('Không thể tải câu trả lời'));
  });

  test(
    'reply to a reply keeps its immediate parent and does not create a root',
    () async {
      final repository = _CommentsRepository();
      final notifier = CommentsNotifier(itineraryId: 1, repository: repository);
      notifier.comments.add(
        ItineraryComment(commentId: 5, content: 'root', replyCount: 1),
      );
      await notifier.loadReplies(5);
      expect(
        await notifier.submit('deeper reply', 'token', parentCommentId: 8),
        isTrue,
      );
      expect(repository.repliedTo, 8);
      expect(notifier.comments.map((comment) => comment.commentId), [5]);
      expect(notifier.replies[5]!.last.parentCommentId, 8);
      notifier.dispose();
    },
  );

  test('reply pagination deduplicates overlapping items and preserves server order', () async {
    final repository = _CommentsRepository();
    final notifier = CommentsNotifier(itineraryId: 1, repository: repository);
    await notifier.loadReplies(5);
    await notifier.loadReplies(5);
    expect(repository.lastReplyPage, 1);
    expect(notifier.replies[5]!.map((comment) => comment.commentId), [8, 9]);
    notifier.dispose();
  });

  test('activity notifier is scoped to its activity', () async {
    final repository = _CommentsRepository()
      ..activityRoots[1] = [ItineraryComment(commentId: 1, content: 'A')]
      ..activityRoots[2] = [ItineraryComment(commentId: 2, content: 'B')];
    final a = CommentsNotifier.forActivity(
      activityId: 1,
      repository: repository,
    );
    final b = CommentsNotifier.forActivity(
      activityId: 2,
      repository: repository,
    );
    await a.load();
    await b.load();
    expect(a.comments.single.commentId, 1);
    expect(b.comments.single.commentId, 2);
    a.dispose();
    b.dispose();
  });
}
