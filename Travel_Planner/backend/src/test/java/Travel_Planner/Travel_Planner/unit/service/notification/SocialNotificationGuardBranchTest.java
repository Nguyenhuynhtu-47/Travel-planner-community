package Travel_Planner.Travel_Planner.unit.service.notification;

import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.Post;
import Travel_Planner.Travel_Planner.model.PostReport;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.NotificationActionType;
import Travel_Planner.Travel_Planner.model.enums.NotificationTargetType;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.ReportStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.service.NotificationService;
import Travel_Planner.Travel_Planner.service.impl.SocialNotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** NFR-notify — ma trận guard短路 và switch action cho thông báo kiểm duyệt admin (post/itinerary/account/report). */
class SocialNotificationGuardBranchTest {

    NotificationService notifications = mock(NotificationService.class);
    SocialNotificationServiceImpl service;
    User author, admin;

    @BeforeEach
    void setUp() {
        service = new SocialNotificationServiceImpl(notifications);
        author = User.builder().userId(1).username("author").status(UserStatus.ACTIVE).role(Role.USER).build();
        admin = User.builder().userId(9).username("admin").status(UserStatus.ACTIVE).role(Role.ADMIN).build();
        when(notifications.createAdminAction(anyInt(), anyInt(), any(), anyString(), anyString(), any(), anyString(), anyString()))
                .thenReturn(Optional.empty());
    }

    private Post post(long id, User owner, PostStatus status) {
        Post p = Post.builder().postId(id).author(owner).status(status).build();
        return p;
    }

    @Test
    @DisplayName("TC-UNIT-NOT-56: postModerationTransition — mọi guard null/đồng trạng thái/PENDING-next đều im lặng không ghi thông báo")
    void moderationGuardsShortCircuit() {
        service.postModerationTransition(null, admin, PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, null, PostStatus.ACTIVE), admin, PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, author, PostStatus.ACTIVE), admin, PostStatus.ACTIVE, PostStatus.HIDDEN, null) ;// hợp lệ — xem test sau
        service.postModerationTransition(post(1L, User.builder().username("noid").build(), PostStatus.ACTIVE), admin, PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, author, PostStatus.ACTIVE), null, PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, author, PostStatus.ACTIVE), User.builder().userId(null).build(), PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, author, PostStatus.ACTIVE), admin, PostStatus.HIDDEN, PostStatus.HIDDEN, null);
        service.postModerationTransition(post(1L, author, PostStatus.ACTIVE), admin, PostStatus.ACTIVE, null, null);
        service.postModerationTransition(post(1L, author, PostStatus.PENDING), admin, PostStatus.PENDING, PostStatus.PENDING, null);
        // Post null postId qua builder — postId=0 khác null; guard postId null kiểm bằng object mới
        Post noId = new Post();
        noId.setAuthor(author);
        service.postModerationTransition(noId, admin, PostStatus.ACTIVE, PostStatus.HIDDEN, null);
        verify(notifications, times(1)).createAdminAction(anyInt(), anyInt(), any(), anyString(), anyString(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-57: postModerationTransition — đủ action REJECTED/HIDDEN/DELETED/ACTIVE từ HIDDEN=restored, từ PENDING=approved, từ DELETED=null-im lặng; lý do public được nối vào body")
    void moderationActionSwitch() {
        service.postModerationTransition(post(10L, author, PostStatus.PENDING), admin, PostStatus.PENDING, PostStatus.REJECTED, "Spam");
        service.postModerationTransition(post(10L, author, PostStatus.ACTIVE), admin, PostStatus.ACTIVE, PostStatus.HIDDEN, " ");
        service.postModerationTransition(post(10L, author, PostStatus.HIDDEN), admin, PostStatus.HIDDEN, PostStatus.DELETED, null);
        service.postModerationTransition(post(10L, author, PostStatus.HIDDEN), admin, PostStatus.HIDDEN, PostStatus.ACTIVE, "Đã khắc phục");
        service.postModerationTransition(post(10L, author, PostStatus.PENDING), admin, PostStatus.PENDING, PostStatus.ACTIVE, null);
        service.postModerationTransition(post(10L, author, PostStatus.DELETED), admin, PostStatus.DELETED, PostStatus.ACTIVE, null); // -> null action
        verify(notifications, times(5)).createAdminAction(eq(1), eq(9), any(NotificationActionType.class),
                anyString(), anyString(), eq(NotificationTargetType.POST), eq("10"), anyString());
        verify(notifications).createAdminAction(eq(1), eq(9), eq(NotificationActionType.POST_REJECTED),
                anyString(), argThat(s -> s.contains("Spam")), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-58: postPurged — guard null đầy đủ; hợp lệ tạo POST_PURGED")
    void purgedGuardsAndHappy() {
        service.postPurged(null, admin);
        service.postPurged(post(2L, null, PostStatus.DELETED), admin);
        service.postPurged(post(2L, author, PostStatus.DELETED), null);
        service.postPurged(post(2L, author, PostStatus.DELETED), admin);
        verify(notifications, times(1)).createAdminAction(eq(1), eq(9), eq(NotificationActionType.POST_PURGED),
                anyString(), anyString(), eq(NotificationTargetType.POST), eq("2"), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-59: itineraryModerationTransition — guard; next DELETED bị bỏ; HIDDEN/ACTIVE map action đúng; body mang lý do")
    void itineraryModerationBranches() {
        Itinerary trip = Itinerary.builder().itineraryId(5).user(author).status(ItineraryStatus.ACTIVE).build();
        service.itineraryModerationTransition(null, admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, null);
        service.itineraryModerationTransition(Itinerary.builder().itineraryId(5).build(), admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, null);
        service.itineraryModerationTransition(trip, admin, ItineraryStatus.ACTIVE, ItineraryStatus.ACTIVE, null);
        service.itineraryModerationTransition(trip, admin, ItineraryStatus.ACTIVE, ItineraryStatus.DELETED, null);
        service.itineraryModerationTransition(trip, admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, "Nội dung vi phạm");
        service.itineraryModerationTransition(trip, admin, ItineraryStatus.HIDDEN, ItineraryStatus.ACTIVE, null);
        verify(notifications, times(2)).createAdminAction(eq(1), eq(9), any(NotificationActionType.class),
                anyString(), anyString(), eq(NotificationTargetType.ITINERARY), eq("5"), anyString());
        verify(notifications).createAdminAction(eq(1), eq(9), eq(NotificationActionType.ITINERARY_HIDDEN),
                anyString(), argThat(s -> s.contains("Nội dung vi phạm")), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-60: account* — transition guard + BANNED/ACTIVE đúng action, trạng thái khác im lặng; roleChanged và sessionsRevoked đủ guard rồi tạo thông báo")
    void accountBranches() {
        service.accountModerationTransition(null, admin, UserStatus.ACTIVE, UserStatus.BANNED, null);
        service.accountModerationTransition(author, null, UserStatus.ACTIVE, UserStatus.BANNED, null);
        service.accountModerationTransition(author, admin, UserStatus.ACTIVE, UserStatus.INACTIVE, null);
        service.accountModerationTransition(author, admin, UserStatus.BANNED, UserStatus.BANNED, null);
        service.accountModerationTransition(User.builder().username("nonid").build(), admin, UserStatus.ACTIVE, UserStatus.BANNED, null);
        service.accountModerationTransition(author, admin, UserStatus.ACTIVE, UserStatus.BANNED, "Vi phạm NĐ");
        service.accountModerationTransition(author, admin, UserStatus.BANNED, UserStatus.ACTIVE, null);
        verify(notifications, times(2)).createAdminAction(eq(1), eq(9), any(NotificationActionType.class),
                anyString(), anyString(), eq(NotificationTargetType.USER), eq("1"), anyString());

        service.accountRoleChanged(null, admin);
        service.accountRoleChanged(author, null);
        service.accountRoleChanged(author, admin);
        verify(notifications).createAdminAction(eq(1), eq(9), eq(NotificationActionType.ACCOUNT_ROLE_CHANGED),
                anyString(), anyString(), any(), anyString(), anyString());

        service.accountSessionsRevoked(null, admin);
        service.accountSessionsRevoked(author, admin);
        verify(notifications).createAdminAction(eq(1), eq(9), eq(NotificationActionType.ACCOUNT_SESSIONS_REVOKED),
                anyString(), anyString(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-61: reportResolved — guard; RESOLVED vs DISMISSED map hai action khác nhau")
    void reportResolvedBranches() {
        User reporter = User.builder().userId(3).username("rep").build();
        service.reportResolved(null, admin);
        service.reportResolved(PostReport.builder().reportId(1L).build(), admin);
        service.reportResolved(PostReport.builder().reportId(1L).reporter(User.builder().build()).build(), admin);
        service.reportResolved(PostReport.builder().reportId(1L).reporter(reporter).build(), null);
        service.reportResolved(PostReport.builder().reportId(1L).reporter(reporter)
                .status(ReportStatus.RESOLVED).build(), admin);
        service.reportResolved(PostReport.builder().reportId(2L).reporter(reporter)
                .status(ReportStatus.DISMISSED).build(), admin);
        verify(notifications).createAdminAction(eq(3), eq(9), eq(NotificationActionType.REPORT_RESOLVED),
                anyString(), anyString(), any(), eq("1"), anyString());
        verify(notifications).createAdminAction(eq(3), eq(9), eq(NotificationActionType.REPORT_DISMISSED),
                anyString(), anyString(), any(), eq("2"), anyString());
    }
}
