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
    'TC-FE-UNIT-COMM-01: [checkpoint] Tải danh sách bình luận gốc - gom 5 ca (01,02,03,04,05)',
    () async {
    // TC-FE-UNIT-COMM-01: Tải danh sách bình luận gốc
    await (() async {
      // Bước 1: loadMore trước khi load trả về danh sách rỗng; phân trang dừng đúng trang cuối.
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

      // Bước 2: lỗi API được giữ nguyên status; retry sau khi hết lỗi xóa error cũ.
      final failingRepository = _CommentsRepository()
        ..failure = ApiException(statusCode: 403, message: 'Private itinerary');
      final retryNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: failingRepository,
      );
      addTearDown(retryNotifier.dispose);
      await retryNotifier.load();
      expect(retryNotifier.errorStatusCode, 403);
      expect(retryNotifier.errorMessage, 'Private itinerary');
      expect(retryNotifier.isLoading, isFalse);
      failingRepository.failure = null;
      await retryNotifier.load(refresh: true);
      expect(retryNotifier.errorMessage, isNull);
      expect(retryNotifier.errorStatusCode, isNull);
    })();
    // TC-FE-UNIT-COMM-02: Gửi bình luận
    await (() async {
      // Bước 1: Nội dung trống, thiếu token hoặc token rỗng => không có thao tác ghi nào.
      final guardRepository = _CommentsRepository();
      final guardNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: guardRepository,
      );
      addTearDown(guardNotifier.dispose);
      expect(await guardNotifier.submit('  ', 'token'), isFalse);
      expect(await guardNotifier.submit('text', null), isFalse);
      expect(await guardNotifier.updateComment(1, 'text', ''), isFalse);
      expect(await guardNotifier.updateComment(1, ' ', 'token'), isFalse);
      expect(await guardNotifier.deleteComment(1, null), isFalse);
      expect(guardRepository.writes, 0);

      // Bước 2: Lỗi bất ngờ vẫn cho phép load/submit lại sau khi hết lỗi.
      final failureRepository = _CommentsRepository()
        ..failure = StateError('offline');
      final failureNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: failureRepository,
      );
      addTearDown(failureNotifier.dispose);
      await failureNotifier.load();
      expect(failureNotifier.errorMessage, contains('Không thể tải bình luận'));
      expect(await failureNotifier.submit('new', 'token'), isFalse);
      expect(failureNotifier.submitError, contains('Không thể gửi bình luận'));
      expect(failureNotifier.isSubmitting, isFalse);
      failureRepository.failure = null;
      expect(await failureNotifier.submit(' new ', 'token'), isTrue);
      expect(failureNotifier.comments.single.content, 'new');

      // Bước 3: Submit đang chờ không cho phép ghi trùng và dispose an toàn.
      final pendingRepository = _CommentsRepository()
        ..pendingWrite = Completer<ItineraryComment>();
      final pendingNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: pendingRepository,
      );
      final pending = pendingNotifier.submit('first', 'token');
      expect(pendingNotifier.isSubmitting, isTrue);
      expect(await pendingNotifier.submit('second', 'token'), isFalse);
      pendingNotifier.dispose();
      pendingRepository.pendingWrite!.complete(
        ItineraryComment(commentId: 1, content: 'first'),
      );
      expect(await pending, isTrue);
      expect(pendingRepository.writes, 1);
    })();
    // TC-FE-UNIT-COMM-03: Trả lời trong thread
    await (() async {
      // Bước 1: Reply trực tiếp cập nhật replyCount, giữ preview khi thread đóng và nạp lại danh sách trả lời.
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

      // Bước 2: Reply của reply gửi đến đúng cha trực tiếp và không tạo root mới.
      final nestedRepository = _CommentsRepository();
      final nestedNotifier = CommentsNotifier(
        itineraryId: 1,
        repository: nestedRepository,
      );
      nestedNotifier.comments.add(
        ItineraryComment(commentId: 5, content: 'root', replyCount: 1),
      );
      await nestedNotifier.loadReplies(5);
      expect(
        await nestedNotifier.submit(
          'deeper reply',
          'token',
          parentCommentId: 8,
        ),
        isTrue,
      );
      expect(nestedRepository.repliedTo, 8);
      expect(nestedNotifier.comments.map((comment) => comment.commentId), [5]);
      expect(nestedNotifier.replies[5]!.last.parentCommentId, 8);
      nestedNotifier.dispose();

      // Bước 3: Trang reply kế tiếp khử phần trùng lặp và giữ thứ tự của server.
      final pagingRepository = _CommentsRepository();
      final pagingNotifier = CommentsNotifier(
        itineraryId: 1,
        repository: pagingRepository,
      );
      await pagingNotifier.loadReplies(5);
      await pagingNotifier.loadReplies(5);
      expect(pagingRepository.lastReplyPage, 1);
      expect(
        pagingNotifier.replies[5]!.map((comment) => comment.commentId),
        [8, 9],
      );
      pagingNotifier.dispose();
    })();
    // TC-FE-UNIT-COMM-04: Sửa và xóa bình luận
    await (() async {
      // Bước 1: Sửa reply đã tải hiển thị nội dung đã trim; xóa để lại tombstone và trừ replyCount của root.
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

      // Bước 2: Xóa root giữ lại thread; lỗi sửa/xóa báo phản hồi và không khóa cờ submit.
      final rootRepository = _CommentsRepository();
      final rootNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: rootRepository,
      );
      addTearDown(rootNotifier.dispose);
      rootNotifier.comments.add(
        ItineraryComment(commentId: 5, content: 'root', replyCount: 2),
      );
      await rootNotifier.loadReplies(5);
      expect(await rootNotifier.deleteComment(5, 'token'), isTrue);
      expect(rootNotifier.comments.single.deleted, isTrue);
      expect(rootNotifier.comments.single.replyCount, 2);
      expect(rootNotifier.replies[5], hasLength(1));
      rootRepository.failure = StateError('offline');
      expect(await rootNotifier.updateComment(5, 'edited', 'token'), isFalse);
      expect(rootNotifier.submitError, contains('Không thể sửa'));
      expect(await rootNotifier.deleteComment(5, 'token'), isFalse);
      expect(rootNotifier.submitError, contains('Không thể xóa'));
      expect(rootNotifier.isSubmitting, isFalse);

      // Bước 3: Lỗi API có statusCode phô thông báo của server cho load replies và submit.
      final apiErrorRepository = _CommentsRepository()
        ..failure = ApiException(statusCode: 429, message: 'Please wait');
      final apiErrorNotifier = CommentsNotifier(
        itineraryId: 7,
        repository: apiErrorRepository,
      );
      addTearDown(apiErrorNotifier.dispose);
      await apiErrorNotifier.loadReplies(5);
      expect(apiErrorNotifier.errorMessage, 'Please wait');
      expect(apiErrorNotifier.loadingReplies, isEmpty);
      expect(await apiErrorNotifier.submit('text', 'token'), isFalse);
      expect(apiErrorNotifier.submitError, 'Please wait');
      expect(apiErrorNotifier.comments, isEmpty);
      apiErrorRepository.failure = StateError('offline');
      await apiErrorNotifier.loadReplies(5);
      expect(
        apiErrorNotifier.errorMessage,
        contains('Không thể tải câu trả lời'),
      );
    })();
    // TC-FE-UNIT-COMM-05: Bình luận theo hoạt động
    await (() async {
      // Bước 1: Activity submit chèn root lên đầu và tăng totalElements đã tải.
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

      // Bước 2: Hai activity dùng chung repository nhưng danh sách độc lập theo activityId.
      final scopedRepository = _CommentsRepository()
        ..activityRoots[1] = [ItineraryComment(commentId: 1, content: 'A')]
        ..activityRoots[2] = [ItineraryComment(commentId: 2, content: 'B')];
      final a = CommentsNotifier.forActivity(
        activityId: 1,
        repository: scopedRepository,
      );
      final b = CommentsNotifier.forActivity(
        activityId: 2,
        repository: scopedRepository,
      );
      await a.load();
      await b.load();
      expect(a.comments.single.commentId, 1);
      expect(b.comments.single.commentId, 2);
      a.dispose();
      b.dispose();
    })();
    },
  );}
