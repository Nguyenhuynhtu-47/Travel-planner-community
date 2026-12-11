package Travel_Planner.Travel_Planner.unit.notification;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SocialNotificationServiceImplTest {
    @Mock private NotificationService notifications;
    private SocialNotificationServiceImpl service;
    @BeforeEach void setUp() { service = new SocialNotificationServiceImpl(notifications); }

    @Test void friendRequestTargetsRequestedUserAndUsesTransitionKey() {
        User actor = user(1, "Alice"); User recipient = user(2, "Bob");
        Friendship relation = new Friendship(); relation.setFriendshipId(12L);
        service.friendRequest(actor, recipient, relation);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(notifications).create(eq(2), eq(1), eq(NotificationType.FRIEND_REQUEST), anyString(), anyString(),
                eq(NotificationTargetType.USER), eq("1"), key.capture());
        assertTrue(key.getValue().startsWith("friend-request:12:"));
    }

    @Test void acceptanceNotifiesOnlyOriginalRequester() {
        User accepter = user(1, "Accepter"); User requester = user(2, "Requester");
        Friendship relation = new Friendship(); relation.setFriendshipId(13L); relation.setUpdatedAt(LocalDateTime.of(2026,12,9,10,0));
        service.friendRequestAccepted(accepter, requester, relation);
        verify(notifications).create(eq(2), eq(1), eq(NotificationType.FRIEND_REQUEST_ACCEPTED), anyString(),
                anyString(), eq(NotificationTargetType.USER), eq("1"), eq("friend-accepted:13:2026-12-09T10:00"));
    }

    @Test void rootPostCommentNotifiesPostOwnerWithoutCopyingCommentText() {
        User actor = user(3, "Commenter"); User owner = user(4, "Owner");
        Post post = new Post(); post.setPostId(89L); post.setAuthor(owner);
        Comment comment = Comment.builder().contentObject(contentObject(ContentObjectType.POST, 89L, post, null))
                .user(actor).commentId(104)
                .content("comment content should not be copied").build();
        service.postComment(comment);
        verify(notifications).create(eq(4), eq(3), eq(NotificationType.POST_COMMENT), anyString(),
                argThat(body -> !body.contains("comment content should not be copied")),
                eq(NotificationTargetType.POST), eq("89"), eq("post-comment:104"));
    }

    @Test void postReplyTargetsOnlyExactParentWriterAndParentPost() {
        User actor = user(3, "Reply writer"); User rootWriter = user(4, "Root writer");
        User parentWriter = user(5, "Parent writer"); User postOwner = user(6, "Post owner");
        Post post = new Post(); post.setPostId(88L); post.setAuthor(postOwner);
        ContentObject object = contentObject(ContentObjectType.POST, 88L, post, null);
        Comment root = Comment.builder().contentObject(object).user(rootWriter).commentId(101).build();
        Comment parent = Comment.builder().contentObject(object).user(parentWriter).commentId(102).rootComment(root).build();
        Comment reply = Comment.builder().contentObject(object).user(actor).commentId(103).parentComment(parent).rootComment(root).content("private comment text").build();

        service.postComment(reply);

        verify(notifications).create(eq(5), eq(3), eq(NotificationType.POST_COMMENT_REPLY), anyString(),
                argThat(body -> !body.contains("private comment text")), eq(NotificationTargetType.POST),
                eq("88"), eq("post-comment-reply:103"));
        verify(notifications, never()).create(eq(4), any(), any(), any(), any(), any(), any(), any());
        verify(notifications, never()).create(eq(6), any(), any(), any(), any(), any(), any(), any());
    }

    @Test void activityReplyUsesParentAuthorAndItineraryRoute() {
        User actor = user(7, "Activity writer"); User parentWriter = user(8, "Parent writer");
        User owner = user(9, "Itinerary owner");
        Itinerary itinerary = new Itinerary(); itinerary.setItineraryId(24); itinerary.setUser(owner);
        Activity activity = new Activity();
        ItineraryDay day = new ItineraryDay(); day.setItinerary(itinerary); activity.setItineraryDay(day);
        ContentObject object = contentObject(ContentObjectType.ACTIVITY, 310L, null, activity);
        Comment parent = Comment.builder().commentId(31).user(parentWriter).contentObject(object).build();
        Comment reply = Comment.builder().commentId(32).user(actor).contentObject(object).parentComment(parent).build();

        service.itineraryComment(reply);

        verify(notifications).create(eq(8), eq(7), eq(NotificationType.COMMENT_REPLY), anyString(), anyString(),
                eq(NotificationTargetType.ITINERARY), eq("24"), eq("activity-comment-reply:32"));
        verify(notifications, never()).create(eq(9), any(), any(), any(), any(), any(), any(), any());
    }

    @Test void activityRootCommentNotifiesItineraryOwnerAndUsesItineraryRoute() {
        User actor = user(12, "Activity commenter"); User owner = user(13, "Itinerary owner");
        Itinerary itinerary = new Itinerary(); itinerary.setItineraryId(25); itinerary.setUser(owner);
        Activity activity = new Activity();
        ItineraryDay day = new ItineraryDay(); day.setItinerary(itinerary); activity.setItineraryDay(day);
        Comment comment = Comment.builder().commentId(33).user(actor)
                .contentObject(contentObject(ContentObjectType.ACTIVITY, 330L, null, activity)).build();
        service.itineraryComment(comment);
        verify(notifications).create(eq(13), eq(12), eq(NotificationType.ACTIVITY_COMMENT), anyString(),
                anyString(), eq(NotificationTargetType.ITINERARY), eq("25"), eq("activity-comment:33"));
    }

    @Test void itineraryModerationNotifiesOwnerWhenAdminHidesOrRestoresIt() {
        User owner = user(14, "Itinerary owner");
        User admin = user(15, "Admin");
        Itinerary itinerary = new Itinerary(); itinerary.setItineraryId(26); itinerary.setUser(owner);

        service.itineraryModerationTransition(
                itinerary, admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, "Vi phạm nội dung");

        verify(notifications).createAdminAction(eq(14), eq(15), eq(NotificationActionType.ITINERARY_HIDDEN),
                anyString(), contains("Vi phạm nội dung"), eq(NotificationTargetType.ITINERARY), eq("26"), anyString());
        reset(notifications);
        service.itineraryModerationTransition(
                itinerary, admin, ItineraryStatus.HIDDEN, ItineraryStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(14), eq(15), eq(NotificationActionType.ITINERARY_RESTORED),
                anyString(), contains("khôi phục"), eq(NotificationTargetType.ITINERARY), eq("26"), anyString());
    }

    @Test void followEventUsesPersistedFollowIdAndSuppressesInactiveRecipient() {
        User actor = user(10, "Follower"); User recipient = user(11, "Target");
        Follow follow = Follow.builder().followId(44).follower(actor).following(recipient)
                .createdAt(LocalDateTime.of(2026, 11, 26, 10, 0)).build();
        service.followed(follow);
        verify(notifications).create(eq(11), eq(10), eq(NotificationType.NEW_FOLLOWER), anyString(), anyString(),
                eq(NotificationTargetType.USER), eq("10"), eq("follow:44:2026-11-26T10:00"));

        reset(notifications);
        recipient.setStatus(UserStatus.INACTIVE);
        service.followed(follow);
        verifyNoInteractions(notifications);
    }

    @Test void postModerationUsesDistinctActionsAndMessagesForEachTransition() {
        User author = user(21, "Post author");
        User admin = user(22, "Admin");
        Post post = new Post();
        post.setPostId(221L);
        post.setAuthor(author);

        service.postModerationTransition(post, admin, PostStatus.ACTIVE, PostStatus.HIDDEN, "Vi phạm cộng đồng");

        verify(notifications).createAdminAction(eq(21), eq(22), eq(NotificationActionType.POST_HIDDEN), anyString(),
                argThat(body -> body.startsWith("Bài viết của bạn đã bị ẩn.") && body.contains("Vi phạm cộng đồng")),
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
    }

    @Test void accountModerationNotifiesBanAndRestoreWithAdminIdentityAndPublicReason() {
        User target = user(31, "Target account");
        User admin = user(32, "Admin");
        service.accountModerationTransition(target, admin, UserStatus.ACTIVE, UserStatus.BANNED, "Vi phạm quy định");

        verify(notifications).createAdminAction(eq(31), eq(32), eq(NotificationActionType.ACCOUNT_SUSPENDED),
                anyString(), contains("Vi phạm quy định"), eq(NotificationTargetType.USER), eq("31"), anyString());
        reset(notifications);
        target.setStatus(UserStatus.BANNED);
        service.accountModerationTransition(target, admin, UserStatus.BANNED, UserStatus.ACTIVE, null);
        verify(notifications).createAdminAction(eq(31), eq(32), eq(NotificationActionType.ACCOUNT_RESTORED),
                anyString(), contains("khôi phục"), eq(NotificationTargetType.USER), eq("31"), anyString());
    }

    @Test void reportResolutionNotifiesReporterWithNeutralCopyAndNoReportEvidence() {
        User reporter = user(40, "Reporter");
        User admin = user(41, "Admin");
        PostReport report = PostReport.builder().reportId(42L).reporter(reporter)
                .status(ReportStatus.DISMISSED).details("private evidence").build();

        service.reportResolved(report, admin);

        verify(notifications).createAdminAction(eq(40), eq(41), eq(NotificationActionType.REPORT_DISMISSED),
                anyString(), argThat(body -> !body.contains("private evidence")),
                eq(NotificationTargetType.REPORT), eq("42"), eq("admin-report:42:REPORT_DISMISSED"));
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

    @Test void roleChangeAndSessionRevocationCarryDistinctActionTypesAndTargetAccount() {
        User recipient=user(1,"Target"),admin=user(2,"Admin");
        service.accountRoleChanged(recipient,admin);
        verify(notifications).createAdminAction(eq(1),eq(2),eq(NotificationActionType.ACCOUNT_ROLE_CHANGED),anyString(),anyString(),eq(NotificationTargetType.USER),eq("1"),startsWith("admin-role:1:"));
        service.accountSessionsRevoked(recipient,admin);
        verify(notifications).createAdminAction(eq(1),eq(2),eq(NotificationActionType.ACCOUNT_SESSIONS_REVOKED),anyString(),anyString(),eq(NotificationTargetType.USER),eq("1"),startsWith("admin-sessions:1:"));
    }
    @Test void purgeTargetsOriginalAuthorAndReportResolutionUsesStableEventIdentity() {
        User owner=user(1,"Owner"),admin=user(2,"Admin");Post post=Post.builder().postId(7L).author(owner).build();
        service.postPurged(post,admin);
        verify(notifications).createAdminAction(eq(1),eq(2),eq(NotificationActionType.POST_PURGED),anyString(),anyString(),eq(NotificationTargetType.POST),eq("7"),startsWith("admin-post-purged:7:"));
        var report=PostReport.builder().reportId(9L).reporter(owner).status(ReportStatus.RESOLVED).details("private").build();
        service.reportResolved(report,admin);
        verify(notifications).createAdminAction(eq(1),eq(2),eq(NotificationActionType.REPORT_RESOLVED),anyString(),argThat(body->!body.contains("private")),eq(NotificationTargetType.REPORT),eq("9"),eq("admin-report:9:REPORT_RESOLVED"));
    }
    @Test void unchangedAndPendingModerationDoesNotCreateNotifications() {
        User owner=user(1,"Owner"),admin=user(2,"Admin");Post post=Post.builder().postId(7L).author(owner).build();
        service.postModerationTransition(post,admin,PostStatus.ACTIVE,PostStatus.ACTIVE,null);
        service.postModerationTransition(post,admin,PostStatus.ACTIVE,PostStatus.PENDING,null);
        service.itineraryModerationTransition(Itinerary.builder().itineraryId(10).user(owner).build(),admin,ItineraryStatus.ACTIVE,ItineraryStatus.DELETED,null);
        service.accountModerationTransition(owner,admin,UserStatus.ACTIVE,UserStatus.INACTIVE,null);
        service.accountRoleChanged(null,admin);service.accountSessionsRevoked(owner,null);service.reportResolved(null,admin);service.postPurged(null,admin);
        verifyNoInteractions(notifications);
    }
    @Test void likesUseGroupingServiceAndSelfInteractionsNeverReachIt() {
        User owner=user(1,"Owner"),actor=user(2,"Actor");Post post=Post.builder().postId(7L).author(owner).build();
        service.postLiked(post,actor);service.postUnliked(post,actor);
        verify(notifications).recordPostLike(owner,actor,post);verify(notifications).removePostLikeFromUnreadGroup(owner,actor,post);
        reset(notifications);service.postLiked(post,owner);service.postUnliked(post,owner);
        service.postLiked(null,actor);service.postUnliked(post,null);verifyNoInteractions(notifications);
    }
    @Test void itineraryReplyNotifiesExactParentWithPublicIdentityOnly() {
        User owner=user(1,"Owner"),actor=user(2,"Actor"),parentWriter=user(3,"Parent");actor.setFullName(null);
        Itinerary trip=Itinerary.builder().itineraryId(10).user(owner).build();
        var object=new ContentObject(ContentObjectType.ITINERARY);object.setItinerary(trip);
        var parent=Comment.builder().commentId(100).user(parentWriter).contentObject(object).build();
        var reply=Comment.builder().commentId(101).user(actor).contentObject(object).parentComment(parent).content("private text").build();
        service.itineraryComment(reply);
        verify(notifications).create(eq(3),eq(2),eq(NotificationType.COMMENT_REPLY),anyString(),argThat(body->body.contains(actor.getHandle())&&!body.contains("private text")),eq(NotificationTargetType.ITINERARY),eq("10"),eq("itinerary-comment-reply:101"));
        reset(notifications);reply.setParentComment(null);service.itineraryComment(reply);
        verify(notifications).create(eq(1),eq(2),eq(NotificationType.ITINERARY_COMMENT),anyString(),anyString(),eq(NotificationTargetType.ITINERARY),eq("10"),eq("itinerary-comment:101"));
    }
    @Test void invalidOrInactiveCommentTargetDoesNotLeakPushContent() {
        var comment=Comment.builder().user(user(2,"Actor")).build();service.itineraryComment(comment);service.postComment(comment);
        var object=new ContentObject(ContentObjectType.ACTIVITY);comment.setContentObject(object);service.itineraryComment(comment);
        object.setActivity(new Activity());service.itineraryComment(comment);
        var post=Post.builder().postId(7L).author(user(1,"Owner")).build();comment.setContentObject(contentObject(ContentObjectType.POST,7L,post,null));
        comment.getUser().setStatus(UserStatus.BANNED);service.postComment(comment);verifyNoInteractions(notifications);
    }
}
