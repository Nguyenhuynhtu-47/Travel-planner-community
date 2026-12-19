package Travel_Planner.Travel_Planner.unit.service.notification;

import Travel_Planner.Travel_Planner.model.UserDeviceToken;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.UserDeviceTokenRepository;
import Travel_Planner.Travel_Planner.service.FcmMessageSender;
import Travel_Planner.Travel_Planner.service.NotificationPushListener;
import Travel_Planner.Travel_Planner.service.NotificationPushListener.AnnouncementEvent;
import Travel_Planner.Travel_Planner.service.NotificationPushListener.NotificationEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationPushListenerTest {
    @Test
    @DisplayName("TC-UNIT-NOT-09: chat push runs on executor and disables only invalid token registration snapshot")
    void chatPushRunsOnExecutorAndDisablesOnlyInvalidTokenRegistrationSnapshot() {
        var policy = mock(Travel_Planner.Travel_Planner.service.MessagingPushPolicy.class);
        var queued = new java.util.ArrayList<Runnable>();
        var chatListener = new Travel_Planner.Travel_Planner.service.MessagingPushListener(policy, sender, tokens, queued::add);
        var event = new Travel_Planner.Travel_Planner.service.CommittedChatEvent("sender", 1, "recipient", 2, null);
        var seen = java.time.LocalDateTime.of(2026, 12, 10, 10, 0);
        var push = new Travel_Planner.Travel_Planner.service.CommittedMessagePush("Title", "Body", "42", "conversation-42", List.of(
                new Travel_Planner.Travel_Planner.service.CommittedMessagePush.DevicePushToken(1L, "invalid", 2, seen),
                new Travel_Planner.Travel_Planner.service.CommittedMessagePush.DevicePushToken(2L, "transient", 2, seen),
                new Travel_Planner.Travel_Planner.service.CommittedMessagePush.DevicePushToken(3L, "valid", 2, seen)));
        when(policy.resolve(event)).thenReturn(push);
        var invalid = new IllegalStateException("unregistered");
        var transientFailure = new IllegalStateException("network");
        doThrow(invalid).when(sender).send("invalid", "Title", "Body", "42", "conversation-42");
        doThrow(transientFailure).when(sender).send("transient", "Title", "Body", "42", "conversation-42");
        when(sender.isInvalidRegistration(invalid)).thenReturn(true);
        when(sender.isInvalidRegistration(transientFailure)).thenReturn(false);
        chatListener.sendAfterCommit(event);
        verifyNoInteractions(policy, sender, tokens);
        org.junit.jupiter.api.Assertions.assertEquals(1, queued.size());
        queued.getFirst().run();
        verify(tokens).disable(1L, 2, seen);
        verify(tokens, times(1)).disable(anyLong(), anyInt(), any());
        verify(sender).send("valid", "Title", "Body", "42", "conversation-42");
    }

    @Test
    @DisplayName("TC-UNIT-NOT-10: rejected chat queue or policy failure cannot escape to committed message caller")
    void rejectedChatQueueOrPolicyFailureCannotEscapeToCommittedMessageCaller() {
        var policy = mock(Travel_Planner.Travel_Planner.service.MessagingPushPolicy.class);
        var event = new Travel_Planner.Travel_Planner.service.CommittedChatEvent("sender", 1, "recipient", 2, null);
        var rejected = new Travel_Planner.Travel_Planner.service.MessagingPushListener(policy, sender, tokens,
                task -> { throw new java.util.concurrent.RejectedExecutionException("full"); });
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> rejected.sendAfterCommit(event));
        verifyNoInteractions(policy);
        when(policy.resolve(event)).thenThrow(new IllegalStateException("policy unavailable"));
        var direct = new Travel_Planner.Travel_Planner.service.MessagingPushListener(policy, sender, tokens, Runnable::run);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> direct.sendAfterCommit(event));
        verifyNoInteractions(sender, tokens);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-11: absent chat push sends nothing and legacy token without snapshot is never disabled")
    void absentChatPushSendsNothingAndLegacyTokenWithoutSnapshotIsNeverDisabled() {
        var policy = mock(Travel_Planner.Travel_Planner.service.MessagingPushPolicy.class);
        var event = new Travel_Planner.Travel_Planner.service.CommittedChatEvent("sender", 1, "recipient", 2, null);
        var direct = new Travel_Planner.Travel_Planner.service.MessagingPushListener(policy, sender, tokens, Runnable::run);
        direct.sendAfterCommit(event);
        verifyNoInteractions(sender, tokens);
        var push = new Travel_Planner.Travel_Planner.service.CommittedMessagePush("Title", "Body", "42", null,
                List.of(new Travel_Planner.Travel_Planner.service.CommittedMessagePush.DevicePushToken(1L, "legacy")));
        when(policy.resolve(event)).thenReturn(push);
        var failure = new IllegalStateException("unregistered");
        doThrow(failure).when(sender).send("legacy", "Title", "Body", "42", null);
        when(sender.isInvalidRegistration(failure)).thenReturn(true);
        direct.sendAfterCommit(event);
        verifyNoInteractions(tokens);
    }

    @Mock private FcmMessageSender sender;
    @Mock private UserDeviceTokenRepository tokens;
    @Mock private TaskScheduler scheduler;

    private NotificationPushListener listener;

    @Test
    @DisplayName("TC-UNIT-NOT-12: full executor rejects push without running database or network on caller")
    void fullExecutorRejectsPushWithoutRunningDatabaseOrNetworkOnCaller() {
        listener = new NotificationPushListener(sender, tokens, scheduler, task -> {
            throw new java.util.concurrent.RejectedExecutionException();
        });
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> listener.sendNotification(
                new NotificationEvent(12, 1L, "SYSTEM", "Title", "Body", null, null)));
        verifyNoInteractions(tokens, sender);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-13: coalescing memory and scheduled tasks are bounded")
    void coalescingMemoryAndScheduledTasksAreBounded() {
        for (long id = 1; id <= 1025; id++) {
            listener.sendNotification(new NotificationEvent(12, id, "POST_LIKE", "Title", null, "POST", "" + id));
        }
        verify(scheduler, times(1024)).schedule(any(Runnable.class), any(Instant.class));
        verifyNoInteractions(tokens, sender);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-14: stale invalid token response uses registration snapshot instead of unconditional disable")
    void staleInvalidTokenResponseUsesRegistrationSnapshotInsteadOfUnconditionalDisable() {
        var seen = java.time.LocalDateTime.of(2026, 12, 9, 10, 0);
        var token = token(5L, "token");
        token.setUser(Travel_Planner.Travel_Planner.model.User.builder().userId(12).build());
        token.setLastSeenAt(seen);
        when(tokens.findAllByUser_UserIdAndDisabledAtIsNull(12)).thenReturn(List.of(token));
        var failure = new IllegalStateException("unregistered");
        doThrow(failure).when(sender).sendNotification(anyString(), anyString(), any(), anyMap(), any());
        when(sender.isInvalidRegistration(failure)).thenReturn(true);
        listener.sendNotification(new NotificationEvent(12, 1L, "SYSTEM", "Title", null, null, null));
        verify(tokens).disable(5L, 12, seen);
    }

    @BeforeEach
    void setUp() {
        listener = new NotificationPushListener(sender, tokens, scheduler, Runnable::run);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-15: sends ordinary notification immediately")
    void sendsOrdinaryNotificationImmediately() {
        UserDeviceToken token = token(4L, "device-token");
        when(tokens.findAllByUser_UserIdAndDisabledAtIsNull(12)).thenReturn(List.of(token));

        listener.sendNotification(new NotificationEvent(12, 41L, "NEW_FOLLOWER",
                "Người theo dõi mới", "An đã theo dõi bạn", "USER", "8"));

        verify(sender).sendNotification(eq("device-token"), eq("Người theo dõi mới"),
                eq("An đã theo dõi bạn"), argThat(data -> "NOTIFICATION_PUSH".equals(data.get("type"))
                        && "41".equals(data.get("notificationId")) && "8".equals(data.get("targetId"))),
                isNull());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-16: coalesces burst likes for the same recipient and post")
    void coalescesBurstLikesForTheSameRecipientAndPost() {
        UserDeviceToken token = token(5L, "like-token");
        when(tokens.findAllByUser_UserIdAndDisabledAtIsNull(12)).thenReturn(List.of(token));
        ArgumentCaptor<Runnable> scheduled = ArgumentCaptor.forClass(Runnable.class);

        listener.sendNotification(new NotificationEvent(12, 51L, "POST_LIKE",
                "Một lượt thích mới", null, "POST", "99"));
        listener.sendNotification(new NotificationEvent(12, 51L, "POST_LIKE",
                "Ba lượt thích mới", "Có nhiều người vừa thích", "POST", "99"));

        verify(scheduler, times(1)).schedule(scheduled.capture(), any(Instant.class));
        scheduled.getValue().run();

        verify(sender, times(1)).sendNotification(eq("like-token"), eq("Ba lượt thích mới"),
                eq("Có nhiều người vừa thích"), anyMap(),
                eq("notification-12-POST_LIKE-99"));
    }

    @Test
    @DisplayName("TC-UNIT-NOT-17: broadcasts published announcement to active device tokens")
    void broadcastsPublishedAnnouncementToActiveDeviceTokens() {
        UserDeviceToken token = token(6L, "announcement-token");
        when(tokens.findTop200ByDisabledAtIsNullAndUser_StatusAndDeviceTokenIdGreaterThanOrderByDeviceTokenIdAsc(
                UserStatus.ACTIVE, 0L)).thenReturn(List.of(token));
        when(tokens.findTop200ByDisabledAtIsNullAndUser_StatusAndDeviceTokenIdGreaterThanOrderByDeviceTokenIdAsc(
                UserStatus.ACTIVE, 6L)).thenReturn(List.of());

        when(sender.sendBatch(anyList(), anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(java.util.Collections.singletonList(null));
        listener.sendAnnouncement(new AnnouncementEvent(7L, "Thông báo hệ thống", "Nội dung"));

        verify(sender).sendBatch(eq(List.of("announcement-token")), eq("Thông báo hệ thống"), eq("Nội dung"),
                argThat(data -> "ANNOUNCEMENT_PUSH".equals(data.get("type"))
                        && "7".equals(data.get("targetId"))), isNull());
    }

    private static UserDeviceToken token(Long id, String value) {
        UserDeviceToken token = new UserDeviceToken();
        token.setDeviceTokenId(id);
        token.setFcmToken(value);
        return token;
    }
}
