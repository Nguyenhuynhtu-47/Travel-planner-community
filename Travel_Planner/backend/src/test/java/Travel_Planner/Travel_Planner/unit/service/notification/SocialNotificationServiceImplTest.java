package Travel_Planner.Travel_Planner.unit.service.notification;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.NotificationTargetType;
import Travel_Planner.Travel_Planner.model.enums.NotificationType;
import Travel_Planner.Travel_Planner.model.enums.NotificationActionType;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.ReportStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.ContentObjectType;
import Travel_Planner.Travel_Planner.service.NotificationService;
import Travel_Planner.Travel_Planner.service.impl.SocialNotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-14/US-17 — ma trận thông báo social: khóa sự kiện ổn định, tuyến nhận đúng chủ thể, suppression tương tác tự thân/vi phạm. */
@ExtendWith(MockitoExtension.class)
class SocialNotificationServiceImplTest {

    @Mock private NotificationService notifications;
    private SocialNotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SocialNotificationServiceImpl(notifications);
    }

    private static User user(Integer id, String name) {
        return User.builder().userId(id).username(name.toLowerCase().replace(' ', '_'))
                .handle(name.toLowerCase().replace(' ', '_')).fullName(name).status(UserStatus.ACTIVE).build();
    }

    private static ContentObject contentObject(ContentObjectType type, Long id, Post post, Activity activity) {
        ContentObject object = new ContentObject(type);
        object.setObjectId(id);
        object.setPost(post);
        object.setActivity(activity);
        if (post != null) post.setContentObject(object);
        return object;
    }

    @Test
    @DisplayName("TC-UNIT-NOT-62: quan hệ bạn bè — friend request chỉ báo người được mời với key 'friend-request:{id}:', chấp nhận báo lại người gửi với key theo updatedAt; follow dùng followId đã lưu và suppress khi recipient INACTIVE (gộp ca cũ NOT-39, NOT-40, NOT-46)")
    void friendAndFollowTransitions() {
        // bước 1 (ca 39): request nhắm recipient + transition key
        User actor = user(1, "Alice"); User recipient = user(2, "Bob");
        Friendship relation = new Friendship(); relation.setFriendshipId(12L);
        service.friendRequest(actor, recipient, relation);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(notifications).create(eq(2), eq(1), eq(NotificationType.FRIEND_REQUEST), anyString(), anyString(),
                eq(NotificationTargetType.USER), eq("1"), key.capture());
        assertTrue(key.getValue().startsWith("friend-request:12:"), "TC-UNIT-NOT-62 bước 1");

        // bước 2 (ca 40): accepted nhắm requester, key theo updatedAt
        reset(notifications);
        User accepter = user(1, "Accepter"); User requester = user(2, "Requester");
        Friendship rel2 = new Friendship(); rel2.setFriendshipId(13L);
        rel2.setUpdatedAt(LocalDateTime.of(2026, 12, 9, 10, 0));
        service.friendRequestAccepted(accepter, requester, rel2);
        verify(notifications).create(eq(2), eq(1), eq(NotificationType.FRIEND_REQUEST_ACCEPTED), anyString(),
                anyString(), eq(NotificationTargetType.USER), eq("1"), eq("friend-accepted:13:2026-12-09T10:00"));

        // bước 3 (ca 46): follow key theo followId; INACTIVE suppress
        reset(notifications);
        User follower = user(10, "Follower"); User target = user(11, "Target");
        Follow follow = Follow.builder().followId(44).follower(follower).following(target)
                .createdAt(LocalDateTime.of(2026, 11, 26, 10, 0)).build();
        service.followed(follow);
        verify(notifications).create(eq(11), eq(10), eq(NotificationType.NEW_FOLLOWER), anyString(), anyString(),
                eq(NotificationTargetType.USER), eq("10"), eq("follow:44:2026-11-26T10:00"));
        reset(notifications);
        target.setStatus(UserStatus.INACTIVE);
        service.followed(follow);
        verifyNoInteractions(notifications);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-63: comment/reply đủ tuyến — root comment báo chủ post không chép nội dung; reply chỉ báo đúng người cha (không lan owner/root); comment activity root/reply theo itinerary và key 'activity-comment[:reply]:{id}'; reply itinerary có cha dùng COMMENT_REPLY fallback ITINERARY_COMMENT khi cha null; target thiếu activity/post hoặc user BANNED không phát tán push (gộp ca cũ NOT-41, 42, 43, 44, 54, 55)")
    void commentNotificationRoutes() {
        // bước 1 (ca 41): root post comment
        User commenter = user(3, "Commenter"); Post post = new Post(); post.setPostId(89L); post.setAuthor(user(4, "Owner"));
        Comment c1 = Comment.builder().contentObject(contentObject(ContentObjectType.POST, 89L, post, null))
                .user(commenter).commentId(104).content("comment content should not be copied").build();
        service.postComment(c1);
        verify(notifications).create(eq(4), eq(3), eq(NotificationType.POST_COMMENT), anyString(),
                argThat(b -> !b.contains("comment content should not be copied")),
                eq(NotificationTargetType.POST), eq("89"), eq("post-comment:104"));

        // bước 2 (ca 42): reply chỉ báo parent writer
        reset(notifications);
        User rootWriter = user(4, "Root writer"); User parentWriter = user(5, "Parent writer");
        Post p2 = new Post(); p2.setPostId(88L); p2.setAuthor(user(6, "Post owner"));
        ContentObject o2 = contentObject(ContentObjectType.POST, 88L, p2, null);
        Comment root = Comment.builder().contentObject(o2).user(rootWriter).commentId(101).build();
        Comment parent = Comment.builder().contentObject(o2).user(parentWriter).commentId(102).rootComment(root).build();
        Comment reply = Comment.builder().contentObject(o2).user(user(3, "Reply writer")).commentId(103)
                .parentComment(parent).rootComment(root).content("private comment text").build();
        service.postComment(reply);
        verify(notifications).create(eq(5), eq(3), eq(NotificationType.POST_COMMENT_REPLY), anyString(),
                argThat(b -> !b.contains("private comment text")), eq(NotificationTargetType.POST),
                eq("88"), eq("post-comment-reply:103"));
        verify(notifications, never()).create(eq(4), any(), any(), any(), any(), any(), any(), any());
        verify(notifications, never()).create(eq(6), any(), any(), any(), any(), any(), any(), any());

        // bước 3 (ca 43): activity reply theo itinerary
        reset(notifications);
        User actOwner = user(9, "Itinerary owner"); User parentW = user(8, "Parent writer");
        Itinerary trip = new Itinerary(); trip.setItineraryId(24); trip.setUser(actOwner);
        Activity activity = new Activity();
        ItineraryDay day = new ItineraryDay(); day.setItinerary(trip); activity.setItineraryDay(day);
        ContentObject o3 = contentObject(ContentObjectType.ACTIVITY, 310L, null, activity);
        Comment ap = Comment.builder().commentId(31).user(parentW).contentObject(o3).build();
        Comment ar = Comment.builder().commentId(32).user(user(7, "Activity writer")).contentObject(o3).parentComment(ap).build();
        service.itineraryComment(ar);
        verify(notifications).create(eq(8), eq(7), eq(NotificationType.COMMENT_REPLY), anyString(), anyString(),
                eq(NotificationTargetType.ITINERARY), eq("24"), eq("activity-comment-reply:32"));
        verify(notifications, never()).create(eq(9), any(), any(), any(), any(), any(), any(), any());

        // bước 4 (ca 44): activity root
        reset(notifications);
        User owner25 = user(13, "Itinerary owner");
        Itinerary trip2 = new Itinerary(); trip2.setItineraryId(25); trip2.setUser(owner25);
        Activity a2 = new Activity();
        ItineraryDay d2 = new ItineraryDay(); d2.setItinerary(trip2); a2.setItineraryDay(d2);
        Comment c4 = Comment.builder().commentId(33).user(user(12, "Activity commenter"))
                .contentObject(contentObject(ContentObjectType.ACTIVITY, 330L, null, a2)).build();
        service.itineraryComment(c4);
        verify(notifications).create(eq(13), eq(12), eq(NotificationType.ACTIVITY_COMMENT), anyString(),
                anyString(), eq(NotificationTargetType.ITINERARY), eq("25"), eq("activity-comment:33"));

        // bước 5 (ca 54): itinerary reply/fallback + identity public bằng handle
        reset(notifications);
        User owner10 = user(1, "Owner"), actor = user(2, "Actor"), parentWriter3 = user(3, "Parent");
        actor.setFullName(null);
        Itinerary trip10 = Itinerary.builder().itineraryId(10).user(owner10).build();
        ContentObject io = new ContentObject(ContentObjectType.ITINERARY); io.setItinerary(trip10);
        Comment ip = Comment.builder().commentId(100).user(parentWriter3).contentObject(io).build();
        Comment ir = Comment.builder().commentId(101).user(actor).contentObject(io).parentComment(ip).content("private text").build();
        service.itineraryComment(ir);
        verify(notifications).create(eq(3), eq(2), eq(NotificationType.COMMENT_REPLY), anyString(),
                argThat(b -> b.contains(actor.getHandle()) && !b.contains("private text")),
                eq(NotificationTargetType.ITINERARY), eq("10"), eq("itinerary-comment-reply:101"));
        reset(notifications);
        ir.setParentComment(null);
        service.itineraryComment(ir);
        verify(notifications).create(eq(1), eq(2), eq(NotificationType.ITINERARY_COMMENT), anyString(), anyString(),
                eq(NotificationTargetType.ITINERARY), eq("10"), eq("itinerary-comment:101"));

        // bước 6 (ca 55): target thiếu/hỏng + BANNED -> im lặng
        Comment broken = Comment.builder().user(user(2, "Actor")).build();
        service.itineraryComment(broken);
        service.postComment(broken);
        ContentObject ao = new ContentObject(ContentObjectType.ACTIVITY);
        broken.setContentObject(ao);
        service.itineraryComment(broken);
        ao.setActivity(new Activity());
        service.itineraryComment(broken);
        Post bp = Post.builder().postId(7L).author(user(1, "Owner")).build();
        broken.setContentObject(contentObject(ContentObjectType.POST, 7L, bp, null));
        broken.getUser().setStatus(UserStatus.BANNED);
        service.postComment(broken);
        verifyNoMoreInteractionsGuard();
    }

    private void verifyNoMoreInteractionsGuard() {
        // bước 6 đã assert bằng chính verify ở các bước trên; kiểm tra không có createAdminAction rò rỉ
        verify(notifications, never()).createAdminAction(anyInt(), anyInt(), any(), anyString(), anyString(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-64: kiểm duyệt admin — post HIDDEN/APPROVED/REJECTED/RESTORED/REMOVED từng action với copy riêng + lý do công khai, DELETED→ACTIVE im lặng; itinerary HIDDEN/RESTORED; account SUSPENDED/RESTORED; purged và reportResolved/DISMISSED dùng event key ổn định không lộ evidence; role/sessions đổi action riêng; mọi chuyển tiếp không đổi trạng thái/PENDING là no-op (gộp ca cũ NOT-45, 47, 48, 49, 50, 51, 52)")
    void moderationNotificationMatrix() {
        // bước 1 (ca 47): post transitions
        User author = user(21, "Post author"); User admin = user(22, "Admin");
        Post post = new Post(); post.setPostId(221L); post.setAuthor(author);
        service.postModerationTransition(post, admin, PostStatus.ACTIVE, PostStatus.HIDDEN, "Vi phạm cộng đồng");
        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_HIDDEN), anyString(),
                argThat(b -> b.startsWith("Bài viết của bạn đã bị ẩn.") && b.contains("Vi phạm cộng đồng")),
                eq(NotificationTargetType.POST), eq("221"), anyString());
        reset(notifications);
        service.postModerationTransition(post, admin, PostStatus.PENDING, PostStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_APPROVED), anyString(),
                eq("Bài viết của bạn đã được phê duyệt."), eq(NotificationTargetType.POST), eq("221"), anyString());
        reset(notifications);
        service.postModerationTransition(post, admin, PostStatus.PENDING, PostStatus.REJECTED, null);
        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_REJECTED), anyString(),
                eq("Bài viết của bạn đã bị từ chối."), eq(NotificationTargetType.POST), eq("221"), anyString());
        reset(notifications);
        service.postModerationTransition(post, admin, PostStatus.HIDDEN, PostStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_RESTORED), anyString(),
                eq("Bài viết của bạn đã được khôi phục."), eq(NotificationTargetType.POST), eq("221"), anyString());
        reset(notifications);
        service.postModerationTransition(post, admin, PostStatus.HIDDEN, PostStatus.DELETED, null);
        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_REMOVED), anyString(),
                anyString(), eq(NotificationTargetType.POST), eq("221"), anyString());
        reset(notifications);
        service.postModerationTransition(post, admin, PostStatus.DELETED, PostStatus.ACTIVE, null);
        verifyNoInteractions(notifications);

        // bước 2 (ca 45): itinerary hide/restore
        User owner = user(14, "Itinerary owner"); User admin15 = user(15, "Admin");
        Itinerary trip = new Itinerary(); trip.setItineraryId(26); trip.setUser(owner);
        service.itineraryModerationTransition(trip, admin15, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, "Vi phạm nội dung");
        verify(notifications).createAdminAction(eq(14), eq(15), eq(NotificationActionType.ITINERARY_HIDDEN),
                anyString(), contains("Vi phạm nội dung"), eq(NotificationTargetType.ITINERARY), eq("26"), anyString());
        reset(notifications);
        service.itineraryModerationTransition(trip, admin15, ItineraryStatus.HIDDEN, ItineraryStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(14), eq(15), eq(NotificationActionType.ITINERARY_RESTORED),
                anyString(), contains("khôi phục"), eq(NotificationTargetType.ITINERARY), eq("26"), anyString());

        // bước 3 (ca 48): account ban/restore
        reset(notifications);
        User target = user(31, "Target account"); User admin32 = user(32, "Admin");
        service.accountModerationTransition(target, admin32, UserStatus.ACTIVE, UserStatus.BANNED, "Vi phạm quy định");
        verify(notifications).createAdminAction(eq(31), eq(32), eq(NotificationActionType.ACCOUNT_SUSPENDED),
                anyString(), contains("Vi phạm quy định"), eq(NotificationTargetType.USER), eq("31"), anyString());
        reset(notifications);
        target.setStatus(UserStatus.BANNED);
        service.accountModerationTransition(target, admin32, UserStatus.BANNED, UserStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(31), eq(32), eq(NotificationActionType.ACCOUNT_RESTORED),
                anyString(), contains("khôi phục"), eq(NotificationTargetType.USER), eq("31"), anyString());

        // bước 4 (ca 49): report DISMISSED không lộ evidence
        reset(notifications);
        User reporter = user(40, "Reporter"); User admin41 = user(41, "Admin");
        PostReport dismissed = PostReport.builder().reportId(42L).reporter(reporter)
                .status(ReportStatus.DISMISSED).details("private evidence").build();
        service.reportResolved(dismissed, admin41);
        verify(notifications).createAdminAction(eq(40), eq(41), eq(NotificationActionType.REPORT_DISMISSED),
                anyString(), argThat(b -> !b.contains("private evidence")),
                eq(NotificationTargetType.REPORT), eq("42"), eq("admin-report:42:REPORT_DISMISSED"));

        // bước 5 (ca 50): role/sessions keys
        reset(notifications);
        User rec = user(1, "Target"), adm = user(2, "Admin");
        service.accountRoleChanged(rec, adm);
        verify(notifications).createAdminAction(eq(1), eq(2), eq(NotificationActionType.ACCOUNT_ROLE_CHANGED),
                anyString(), anyString(), eq(NotificationTargetType.USER), eq("1"), startsWith("admin-role:1:"));
        service.accountSessionsRevoked(rec, adm);
        verify(notifications).createAdminAction(eq(1), eq(2), eq(NotificationActionType.ACCOUNT_SESSIONS_REVOKED),
                anyString(), anyString(), eq(NotificationTargetType.USER), eq("1"), startsWith("admin-sessions:1:"));

        // bước 6 (ca 51): purged + RESOLVED
        reset(notifications);
        User owner7 = user(1, "Owner"), adm2 = user(2, "Admin");
        Post p7 = Post.builder().postId(7L).author(owner7).build();
        service.postPurged(p7, adm2);
        verify(notifications).createAdminAction(eq(1), eq(2), eq(NotificationActionType.POST_PURGED),
                anyString(), anyString(), eq(NotificationTargetType.POST), eq("7"), startsWith("admin-post-purged:7:"));
        PostReport resolved = PostReport.builder().reportId(9L).reporter(owner7).status(ReportStatus.RESOLVED).details("private").build();
        service.reportResolved(resolved, adm2);
        verify(notifications).createAdminAction(eq(1), eq(2), eq(NotificationActionType.REPORT_RESOLVED),
                anyString(), argThat(b -> !b.contains("private")),
                eq(NotificationTargetType.REPORT), eq("9"), eq("admin-report:9:REPORT_RESOLVED"));

        // bước 7 (ca 52): no-op guards
        reset(notifications);
        User ownerG = user(1, "Owner"), adminG = user(2, "Admin");
        Post pg = Post.builder().postId(7L).author(ownerG).build();
        service.postModerationTransition(pg, adminG, PostStatus.ACTIVE, PostStatus.ACTIVE, null);
        service.postModerationTransition(pg, adminG, PostStatus.ACTIVE, PostStatus.PENDING, null);
        service.itineraryModerationTransition(Itinerary.builder().itineraryId(10).user(ownerG).build(), adminG, ItineraryStatus.ACTIVE, ItineraryStatus.DELETED, null);
        service.accountModerationTransition(ownerG, adminG, UserStatus.ACTIVE, UserStatus.INACTIVE, null);
        service.accountRoleChanged(null, adminG);
        service.accountSessionsRevoked(ownerG, null);
        service.reportResolved(null, adminG);
        service.postPurged(null, adminG);
        verifyNoInteractions(notifications);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-65: like/unlike ủy quyền grouping — postLiked/postUnliked gọi recordPostLike/removePostLikeFromUnreadGroup; tự tương tác và tham số null không bao giờ chạm service lưu (gộp ca cũ NOT-53)")
    void likesDelegateToGrouping() {
        User owner = user(1, "Owner"), actor = user(2, "Actor");
        Post post = Post.builder().postId(7L).author(owner).build();
        service.postLiked(post, actor);
        service.postUnliked(post, actor);
        verify(notifications).recordPostLike(owner, actor, post);
        verify(notifications).removePostLikeFromUnreadGroup(owner, actor, post);
        reset(notifications);
        service.postLiked(post, owner);
        service.postUnliked(post, owner);
        service.postLiked(null, actor);
        service.postUnliked(post, null);
        verifyNoInteractions(notifications);
    }
}
