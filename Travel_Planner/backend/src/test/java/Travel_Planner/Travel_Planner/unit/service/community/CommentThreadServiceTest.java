package Travel_Planner.Travel_Planner.unit.service.community;

import Travel_Planner.Travel_Planner.dto.request.CreateCommentRequest;
import Travel_Planner.Travel_Planner.dto.response.CommentResponse;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.CommentServiceImpl;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-14 — luồng bình luận itinerary/activity: đọc theo quyền, tạo, reply, sửa/xóa mềm, phân trang. */
class CommentThreadServiceTest {

    private static User user(int id, String username) {
        return User.builder().userId(id).username(username).fullName(username).role(Role.USER)
                .status(UserStatus.ACTIVE).build();
    }

    private static Itinerary itinerary(User owner) {
        Itinerary itinerary = Itinerary.builder().itineraryId(10).user(owner).visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).commentCount(0).build();
        ContentObject object = new ContentObject(ContentObjectType.ITINERARY);
        object.setObjectId(1000L);
        itinerary.setContentObject(object);
        object.setItinerary(itinerary);
        return itinerary;
    }

    private static Activity activity(int id, Itinerary itinerary, int dayId) {
        ItineraryDay day = new ItineraryDay();
        day.setDayId(dayId);
        day.setItinerary(itinerary);
        Activity activity = new Activity();
        activity.setActivityId(id);
        activity.setItineraryDay(day);
        ContentObject object = new ContentObject(ContentObjectType.ACTIVITY);
        object.setObjectId((long) id + 1000);
        object.setActivity(activity);
        activity.setContentObject(object);
        return activity;
    }

    private static Comment comment(int id, User author, ContentObject object, Comment parent, Comment root) {
        Comment comment = new Comment();
        comment.setCommentId(id);
        comment.setUser(author);
        comment.setContentObject(object);
        comment.setParentComment(parent);
        comment.setRootComment(root);
        comment.setStatus(CommentStatus.ACTIVE);
        comment.setContent("text");
        return comment;
    }

    private static ItineraryRepository mockItineraryRepository(Itinerary itinerary) {
        ItineraryRepository repository = mock(ItineraryRepository.class);
        when(repository.findByIdWithUser(10)).thenReturn(Optional.of(itinerary));
        return repository;
    }

    private CommentRepository commentStore;
    private ItineraryRepository tripStore;
    private ActivityRepository activityStore;
    private UserRepository accountStore;
    private SocialNotificationService push;
    private CommentServiceImpl commentService;
    private Itinerary trip;
    private User author;
    private Comment root;

    @BeforeEach
    void prepareBusinessFixture() {
        commentStore = mock(CommentRepository.class);
        tripStore = mock(ItineraryRepository.class);
        activityStore = mock(ActivityRepository.class);
        accountStore = mock(UserRepository.class);
        push = mock(SocialNotificationService.class);
        commentService = new CommentServiceImpl(commentStore, tripStore, activityStore, accountStore, null, push);
        author = user(2, "author");
        trip = itinerary(user(1, "owner"));
        root = comment(100, author, trip.getContentObject(), null, null);
    }

    private void target() {
        when(tripStore.findByIdWithUser(10)).thenReturn(Optional.of(trip));
        when(tripStore.findById(10)).thenReturn(Optional.of(trip));
        when(accountStore.findByUsername("author")).thenReturn(Optional.of(author));
        when(commentStore.findById(100)).thenReturn(Optional.of(root));
        when(commentStore.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private CreateCommentRequest text(String content) {
        var request = new CreateCommentRequest();
        request.setContent(content);
        return request;
    }

    @Test
    @DisplayName("TC-UNIT-COMM-01: Đọc bình luận — người bị chủ lịch trình chặn nhận 404 không truy vấn; lịch trình PRIVATE không lộ comment qua activityId; comment activity đúng phạm vi content object; root cũ trả rootId tự tham chiếu mà không lưu quan hệ vòng")
    void commentReadVisibilityAndScope() {
        // Bước 1: viewer bị owner chặn -> 404, không đọc trang
        {
            CommentRepository comments = mock(CommentRepository.class);
            ItineraryRepository itineraries = mock(ItineraryRepository.class);
            UserRepository users = mock(UserRepository.class);
            FriendshipService friendships = mock(FriendshipService.class);
            User owner = user(1, "owner");
            Itinerary its = itinerary(owner);
            when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(its));
            when(users.findByUsername("viewer")).thenReturn(Optional.of(user(2, "viewer")));
            when(friendships.isBlockedBetween(2, 1)).thenReturn(true);
            CommentServiceImpl svc = new CommentServiceImpl(comments, itineraries,
                    mock(ActivityRepository.class), users, friendships);
            assertThrows(ResourceNotFoundException.class, () -> svc.getComments(10, 0, 10, "viewer"),
                    "TC-UNIT-COMM-01 bước 1");
            verify(comments, never()).pageVisibleRoots(any(), any(), any(), any(Pageable.class));
        }
        // Bước 2: lịch trình PRIVATE -> không đọc comment qua activity id
        {
            CommentRepository comments = mock(CommentRepository.class);
            ItineraryRepository itineraries = mock(ItineraryRepository.class);
            ActivityRepository activities = mock(ActivityRepository.class);
            Itinerary its = itinerary(user(1, "owner"));
            its.setVisibility(Visibility.PRIVATE);
            Activity act = activity(77, its, 20);
            when(activities.findById(77)).thenReturn(Optional.of(act));
            when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(its));
            CommentServiceImpl svc = new CommentServiceImpl(comments, itineraries, activities, mock(UserRepository.class));
            assertThrows(ResourceNotFoundException.class, () -> svc.getActivityComments(77, 0, 10),
                    "TC-UNIT-COMM-01 bước 2");
            verify(comments, never()).pageVisibleRoots(any(), any(), any(), any(Pageable.class));
        }
        // Bước 3: activity PUBLIC -> trang comment scoped theo objectId của ACTIVITY
        {
            CommentRepository comments = mock(CommentRepository.class);
            ItineraryRepository itineraries = mock(ItineraryRepository.class);
            ActivityRepository activities = mock(ActivityRepository.class);
            Itinerary its = itinerary(user(1, "owner"));
            Activity act = activity(77, its, 20);
            when(activities.findById(77)).thenReturn(Optional.of(act));
            when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(its));
            when(comments.pageVisibleRoots(eq(act.getContentObject().getObjectId()),
                    eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class))).thenReturn(Page.empty());
            CommentServiceImpl svc = new CommentServiceImpl(comments, itineraries, activities, mock(UserRepository.class));
            svc.getActivityComments(77, 0, 10);
            verify(comments).pageVisibleRoots(eq(act.getContentObject().getObjectId()),
                    eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class));
        }
        // Bước 4: root legacy — response rootCommentId = chính nó, entity không tự tham chiếu
        {
            CommentRepository comments = mock(CommentRepository.class);
            Itinerary its = itinerary(user(1, "owner"));
            Comment legacyRoot = comment(100, its.getUser(), its.getContentObject(), null, null);
            ItineraryRepository itineraries = mockItineraryRepository(its);
            when(comments.pageVisibleRoots(eq(its.getContentObject().getObjectId()), any(), any(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(legacyRoot)));
            when(comments.countActiveRepliesByRootIds(List.of(100), CommentStatus.ACTIVE)).thenReturn(List.of());
            CommentServiceImpl svc = new CommentServiceImpl(comments, itineraries,
                    mock(ActivityRepository.class), mock(UserRepository.class));
            CommentResponse response = svc.getComments(10, 0, 10).getContent().getFirst();
            assertEquals(100, response.getCommentId(), "TC-UNIT-COMM-01 bước 4");
            assertEquals(100, response.getRootCommentId());
            assertNull(legacyRoot.getRootComment());
        }
    }

    @Test
    @DisplayName("TC-UNIT-COMM-02: Tạo bình luận gốc cho lịch trình — nội dung được trim, lưu trước rồi mới tăng bộ đếm, thông báo sau lưu, root không có parent/self-reference")
    void itineraryRootCreationTrimsCountsAndNotifiesInOrder() {
        target();
        when(tripStore.incrementCommentCount(10)).thenReturn(1);
        var response = commentService.createComment(10, text("  New root  "), "author");
        assertEquals("New root", response.getContent(), "TC-UNIT-COMM-02");
        assertEquals("ITINERARY", response.getTargetType());
        var captured = org.mockito.ArgumentCaptor.forClass(Comment.class);
        var order = inOrder(commentStore, tripStore, push);
        order.verify(tripStore).findByIdWithUser(10);
        order.verify(commentStore).save(captured.capture());
        order.verify(tripStore).incrementCommentCount(10);
        order.verify(push).itineraryComment(captured.getValue());
        assertNull(captured.getValue().getParentComment());
        assertNull(captured.getValue().getRootComment());
        assertSame(trip.getContentObject(), captured.getValue().getContentObject());
    }

    @Test
    @DisplayName("TC-UNIT-COMM-03: Tạo bình luận cho activity — targetType ACTIVITY, targetId đúng activity, không tăng bộ đếm comment của lịch trình")
    void activityRootCreationScopesTargetAndSkipsTripCounter() {
        target();
        var act = activity(77, trip, 20);
        when(activityStore.findById(77)).thenReturn(Optional.of(act));
        var response = commentService.createActivityComment(77, text(" activity "), "author");
        assertEquals("ACTIVITY", response.getTargetType(), "TC-UNIT-COMM-03");
        assertEquals(77, response.getTargetId());
        verify(tripStore, never()).incrementCommentCount(any());
        verify(push).itineraryComment(any());
    }

    @Test
    @DisplayName("TC-UNIT-COMM-04: Chặn ghi bình luận — request null/rỗng/chỉ khoảng trắng/dài trên 2000 ký tự trả 400; người dùng vô danh hoặc BANNED trả 401; không ghi và không thông báo")
    void writeRejectionsForInvalidContentAndPrincipal() {
        target();
        assertThrows(BadRequestException.class, () -> commentService.createComment(10, null, "author"),
                "TC-UNIT-COMM-04 bước 1a");
        assertThrows(BadRequestException.class, () -> commentService.createComment(10, text(null), "author"),
                "TC-UNIT-COMM-04 bước 1b");
        assertThrows(BadRequestException.class, () -> commentService.createComment(10, text(" "), "author"),
                "TC-UNIT-COMM-04 bước 1c");
        assertThrows(BadRequestException.class, () -> commentService.createComment(10, text("x".repeat(2001)), "author"),
                "TC-UNIT-COMM-04 bước 1d");
        assertThrows(UnauthorizedException.class, () -> commentService.createComment(10, text("text"), null),
                "TC-UNIT-COMM-04 bước 2a");
        author.setStatus(UserStatus.BANNED);
        assertThrows(UnauthorizedException.class, () -> commentService.createComment(10, text("text"), "author"),
                "TC-UNIT-COMM-04 bước 2b");
        verify(commentStore, never()).save(any());
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-05: Bình luận đích không còn khả dụng — không được nhìn thấy thì trả 404 và tuyệt đối không gửi thông báo")
    void lostVisibleTargetRejectsBeforeNotify() {
        target();
        assertThrows(ResourceNotFoundException.class, () -> commentService.createComment(10, text("new"), "author"),
                "TC-UNIT-COMM-05");
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-06: Reply — kế thừa content object, parent trực tiếp và root; chặn reply vào parent đã xóa (404), parent tự tham chiếu vòng hoặc lạc content object (400); reply hỏng không được ghi")
    void replyInheritsThreadAndRejectsBrokenAncestry() {
        // Bước 1: reply hợp lệ sâu dưới root — giữ đúng parent/root/content object, tăng bộ đếm, notify
        {
            CommentRepository comments = mock(CommentRepository.class);
            ItineraryRepository itineraries = mock(ItineraryRepository.class);
            UserRepository users = mock(UserRepository.class);
            SocialNotificationService notifications = mock(SocialNotificationService.class);
            User owner = user(1, "owner");
            User writeAuthor = user(2, "author");
            Itinerary its = itinerary(owner);
            ContentObject object = its.getContentObject();
            when(itineraries.incrementCommentCount(10)).thenReturn(1);
            Comment rootC = comment(100, owner, object, null, null);
            Comment parentReply = comment(101, writeAuthor, object, rootC, rootC);
            when(comments.findById(101)).thenReturn(Optional.of(parentReply));
            when(itineraries.findById(10)).thenReturn(Optional.of(its));
            when(users.findByUsername("author")).thenReturn(Optional.of(writeAuthor));
            when(comments.save(any(Comment.class))).thenAnswer(inv -> {
                Comment saved = inv.getArgument(0);
                saved.setCommentId(102);
                return saved;
            });
            CommentServiceImpl svc = new CommentServiceImpl(comments, itineraries,
                    mock(ActivityRepository.class), users, null, notifications);
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Trả lời sâu hơn");
            CommentResponse response = svc.createReply(101, request, "author");
            verify(comments).save(argThat(saved -> saved.getParentComment() == parentReply
                    && saved.getRootComment() == rootC && saved.getContentObject() == object
                    && "Trả lời sâu hơn".equals(saved.getContent())));
            assertEquals(100, response.getRootCommentId(), "TC-UNIT-COMM-06 bước 1");
            assertEquals(101, response.getParentCommentId());
            verify(itineraries).incrementCommentCount(10);
            verify(notifications).itineraryComment(argThat(saved -> saved.getContentObject() == object));
        }
        // Bước 2: parent DELETED -> 404; parent tự vòng / lạc object -> 400; không ghi
        {
            target();
            root.setStatus(CommentStatus.DELETED);
            assertThrows(ResourceNotFoundException.class, () -> commentService.createReply(100, text("new"), "author"),
                    "TC-UNIT-COMM-06 bước 2a");
            root.setStatus(CommentStatus.ACTIVE);
            root.setParentComment(root);
            assertThrows(BadRequestException.class, () -> commentService.createReply(100, text("new"), "author"),
                    "TC-UNIT-COMM-06 bước 2b");
            var foreign = comment(200, author, new ContentObject(ContentObjectType.ITINERARY), null, null);
            foreign.getContentObject().setObjectId(2000L);
            root.setParentComment(foreign);
            assertThrows(BadRequestException.class, () -> commentService.createReply(100, text("new"), "author"),
                    "TC-UNIT-COMM-06 bước 2c");
            verify(commentStore, never()).save(any());
        }
    }

    @Test
    @DisplayName("TC-UNIT-COMM-07: Sửa/xóa bình luận (BR-14) — tác giả sửa và trim; người khác sửa/xóa bị 401; xóa mềm idempotent giữ quan hệ, chỉ trừ bộ đếm một lần, không xóa vật lý; admin xóa reply activity không trừ bộ đếm lịch trình; comment đã xóa không khôi phục")
    void editDeleteOwnershipAndSoftDeleteLifecycle() {
        // Bước 1+2: tác giả sửa được; người ngoài sửa/xóa -> 401
        target();
        var response = commentService.updateComment(100, text(" edited "), "author");
        assertEquals("edited", response.getContent(), "TC-UNIT-COMM-07 bước 1");
        assertEquals(CommentStatus.ACTIVE, root.getStatus());
        when(accountStore.findByUsername("other")).thenReturn(Optional.of(user(3, "other")));
        assertThrows(UnauthorizedException.class, () -> commentService.updateComment(100, text("attack"), "other"),
                "TC-UNIT-COMM-07 bước 2a");
        assertThrows(UnauthorizedException.class, () -> commentService.deleteComment(100, "other"),
                "TC-UNIT-COMM-07 bước 2b");
        assertEquals("edited", root.getContent());
        verifyNoInteractions(push);

        // Bước 3: xóa mềm idempotent — content rỗng, giữ content object, save/decrement đúng 1 lần, không hard delete, không khôi phục
        clearInvocations(commentStore); // tach dem save cua thao tac xoa khoi lan sua o buoc 1
        commentService.deleteComment(100, "author");
        assertEquals(CommentStatus.DELETED, root.getStatus(), "TC-UNIT-COMM-07 bước 3");
        assertEquals("", root.getContent());
        assertSame(trip.getContentObject(), root.getContentObject());
        commentService.deleteComment(100, "author");
        verify(commentStore, times(1)).save(root);
        verify(tripStore, times(1)).decrementCommentCount(10);
        verify(commentStore, never()).delete(any(Comment.class));
        assertThrows(ResourceNotFoundException.class, () -> commentService.updateComment(100, text("restore"), "author"),
                "TC-UNIT-COMM-07 bước 3b");
    }

    @Test
    @DisplayName("TC-UNIT-COMM-08: Quyền admin và phân trang — admin xóa reply của activity không trừ bộ đếm lịch trình; trang root kẹp page âm về 0 và pageSize về 50, hiện tombstone kèm reply count gộp, sắp xếp commentId giảm dần; trang reply sắp xếp tăng dần với mặc định 10")
    void adminDeleteAndPaginationContracts() {
        // Bước 1: admin xóa reply activity -> DELETED, không trừ bộ đếm lịch trình
        target();
        var act = activity(77, trip, 20);
        root.setContentObject(act.getContentObject());
        var admin = user(9, "admin");
        admin.setRole(Role.ADMIN);
        when(accountStore.findByUsername("admin")).thenReturn(Optional.of(admin));
        commentService.deleteComment(100, "admin");
        assertEquals(CommentStatus.DELETED, root.getStatus(), "TC-UNIT-COMM-08 bước 1");
        verify(tripStore, never()).decrementCommentCount(any());

        // Bước 2: trang root — clamp phân trang, tombstone visible với cờ deleted, reply count batch, sort giảm dần
        root.setContentObject(trip.getContentObject());
        when(commentStore.pageVisibleRoots(any(), any(), any(), any())).thenAnswer(inv ->
                new PageImpl<>(List.of(root), inv.getArgument(3), 1));
        when(commentStore.countActiveRepliesByRootIds(List.of(100), CommentStatus.ACTIVE))
                .thenReturn(java.util.Collections.singletonList(new Object[]{100, 2L}));
        var result = commentService.getComments(10, -1, 100);
        assertEquals(0, result.getPageNumber(), "TC-UNIT-COMM-08 bước 2a");
        assertEquals(50, result.getPageSize());
        assertEquals(2, result.getContent().getFirst().getReplyCount());
        assertTrue(result.getContent().getFirst().isDeleted());
        assertNotEquals("text", result.getContent().getFirst().getContent());
        var pageCap = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(commentStore).pageVisibleRoots(any(), any(), any(), pageCap.capture());
        assertTrue(pageCap.getValue().getSort().getOrderFor("commentId").isDescending(), "TC-UNIT-COMM-08 bước 2b");

        // Bước 3: trang reply — ascending theo commentId, pageSize mặc định 10
        when(commentStore.pageThreadReplies(any(), any(), any(), any(), any())).thenAnswer(inv -> Page.empty(inv.getArgument(4)));
        var replies = commentService.getReplies(100, 0, 0);
        assertEquals(10, replies.getPageSize(), "TC-UNIT-COMM-08 bước 3a");
        var replyPage = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(commentStore).pageThreadReplies(eq(1000L), eq(100), eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), replyPage.capture());
        assertTrue(replyPage.getValue().getSort().getOrderFor("commentId").isAscending(), "TC-UNIT-COMM-08 bước 3b");
    }
}
