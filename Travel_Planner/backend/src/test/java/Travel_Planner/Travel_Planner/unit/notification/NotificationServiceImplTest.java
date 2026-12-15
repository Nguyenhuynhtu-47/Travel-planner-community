package Travel_Planner.Travel_Planner.unit.notification;

import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Notification;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.dto.response.NotificationResponse;
import Travel_Planner.Travel_Planner.model.enums.NotificationType;
import Travel_Planner.Travel_Planner.model.enums.NotificationTargetType;
import Travel_Planner.Travel_Planner.service.NotificationPushListener.NotificationEvent;
import Travel_Planner.Travel_Planner.repository.NotificationRepository;
import Travel_Planner.Travel_Planner.repository.NotificationActorRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.SystemAnnouncementRepository;
import Travel_Planner.Travel_Planner.repository.AnnouncementReadRepository;
import Travel_Planner.Travel_Planner.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {
    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationActorRepository likeActorRepository;
    @Mock private UserRepository userRepository;
    @Mock private SystemAnnouncementRepository announcementRepository;
    @Mock private AnnouncementReadRepository announcementReadRepository;
    @Mock private ApplicationEventPublisher events;
    @Mock private Travel_Planner.Travel_Planner.repository.UserBlockRepository blocks;

    private NotificationServiceImpl service;

    @Test
    void unreadCountsCombineChannelsWithoutMixingTheirIndependentBadges() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(10)).thenReturn(3L);
        when(announcementReadRepository.countUnreadActive(eq(10), any())).thenReturn(2L);
        assertEquals(5, service.getUnreadCount("alice"));
        assertEquals(3, service.getPersonalUnreadCount("alice"));
        assertEquals(2, service.getAnnouncementUnreadCount("alice"));
        verifyNoInteractions(events);
    }

    @Test
    void alreadyReadOwnedNotificationIsIdempotentAndEmptyReadAllDoesNotWrite() {
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.existsForRecipient(9L, 10)).thenReturn(true);
        when(notificationRepository.findLatestIdForRecipient(10)).thenReturn(null);
        assertDoesNotThrow(() -> service.markRead("alice", 9L));
        assertEquals(0, service.markAllRead("alice"));
        verify(notificationRepository, never()).markAllReadThrough(any(), any(), any());
        assertThrows(BadRequestException.class, () -> service.markRead("alice", 0L));
    }

    @Test
    void onlyPublishedUnexpiredAnnouncementCanCreateReadReceipt() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        var announcement = Travel_Planner.Travel_Planner.model.SystemAnnouncement.builder()
                .announcementId(4L).status(Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus.DRAFT).build();
        when(announcementRepository.findById(4L)).thenReturn(Optional.of(announcement));
        assertThrows(ResourceNotFoundException.class, () -> service.markAnnouncementRead("alice", 4L));
        announcement.setStatus(Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus.PUBLISHED);
        announcement.setExpiresAt(LocalDateTime.MIN);
        assertThrows(ResourceNotFoundException.class, () -> service.markAnnouncementRead("alice", 4L));
        verifyNoInteractions(announcementReadRepository);
        announcement.setExpiresAt(null);
        service.markAnnouncementRead("alice", 4L);
        service.markAnnouncementRead("alice", 4L);
        verify(announcementReadRepository, times(2)).insertIfAbsent(eq(4L), eq(10), any());
        verifyNoInteractions(events);
    }

    @Test
    void createRejectsInvalidLengthsBeforeAcquiringRecipientLock() {
        assertThrows(BadRequestException.class, () -> service.create(0, null,
                NotificationType.SYSTEM, "Title", null, null, null, null));
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, " ", null, null, null, null));
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "t".repeat(161), null, null, null, null));
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", "b".repeat(501), null, null, null));
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", null, null, "1".repeat(101), null));
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", null, null, null, "e".repeat(192)));
        verifyNoInteractions(userRepository, notificationRepository, events);
    }

    @Test
    void adminHistoryValidatesInputAndPreservesNumericTargetAndPagination() {
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, -1, 20));
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, 0, 0));
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, 0, 101));
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, "1".repeat(101), 0, 20));
        when(notificationRepository.findAdminActionHistory(eq(NotificationTargetType.POST), eq(12L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(notification(9L, LocalDateTime.MIN))));
        var page = service.getAdminActionHistory(NotificationTargetType.POST, " 12 ", 0, 20);
        assertEquals(1, page.getContent().size());
        assertEquals(9L, page.getContent().get(0).getId());
    }

    @Test
    void unlikeLastActorDeletesOnlyUnreadGroupWithoutEmittingPush() {
        var recipient = user(10, "owner");
        recipient.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        var actor = user(20, "actor");
        var post = Travel_Planner.Travel_Planner.model.Post.builder().postId(7L).build();
        var group = notification(9L, LocalDateTime.MIN);
        var membership = new Travel_Planner.Travel_Planner.model.NotificationActor();
        membership.setNotification(group);
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(likeActorRepository.findUnreadMemberships(10, 7L, 20, NotificationType.POST_LIKE))
                .thenReturn(List.of(membership));
        service.removePostLikeFromUnreadGroup(recipient, actor, post);
        verify(likeActorRepository).delete(membership);
        verify(likeActorRepository).flush();
        verify(notificationRepository).delete(group);
        verifyNoInteractions(events);
    }

    @Test
    void unlikeRemainingGroupUsesLatestActorAndKeepsSingleActorBodyEmpty() {
        var recipient = user(10, "owner");
        recipient.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        var actor = user(20, "actor");
        var latest = user(30, "latest");
        latest.setFullName(null);
        var post = Travel_Planner.Travel_Planner.model.Post.builder().postId(7L).build();
        var group = notification(9L, LocalDateTime.MIN);
        var membership = new Travel_Planner.Travel_Planner.model.NotificationActor();
        membership.setNotification(group);
        var remaining = new Travel_Planner.Travel_Planner.model.NotificationActor(); remaining.setActor(latest);
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(likeActorRepository.findUnreadMemberships(10, 7L, 20, NotificationType.POST_LIKE))
                .thenReturn(List.of(membership));
        when(likeActorRepository.countByNotification_NotificationId(9L)).thenReturn(1L);
        when(likeActorRepository.findFirstByNotification_NotificationIdOrderByCreatedAtDescActor_UserIdDesc(9L))
                .thenReturn(remaining);
        service.removePostLikeFromUnreadGroup(recipient, actor, post);
        assertSame(latest, group.getActor());
        assertTrue(group.getTitle().startsWith("latest"));
        assertNull(group.getBody());
        verify(notificationRepository).saveAndFlush(group);
        verify(notificationRepository, never()).delete(any(Notification.class));
        verifyNoInteractions(events);
    }

    @Test
    void blockedActorIsRedactedButAdminHistoricalReasonIsPreserved() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        var social = notification(2L, LocalDateTime.now());
        social.setActor(user(22, "private actor"));
        var admin = notification(1L, LocalDateTime.now().minusMinutes(1));
        admin.setType(NotificationType.POST_HIDDEN); admin.setActor(user(22, "admin"));
        admin.setBody("Public moderation reason");
        when(notificationRepository.findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), any()))
                .thenReturn(List.of(social, admin));
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of());
        when(blocks.findPairsForUser(10, List.of(22))).thenReturn(java.util.Collections.singletonList(new Object[]{10,22}));

        var page = service.getFeed("alice", null, 20, false, null);

        assertNull(page.getContent().getFirst().getActor());
        assertNull(page.getContent().getFirst().getTargetId());
        assertEquals("Public moderation reason", page.getContent().get(1).getBody());
        assertEquals("POST_HIDDEN", page.getContent().get(1).getActionType());
    }

    @Test
    void rejectsNonnumericAndOverflowingTargetsBeforeAcquiringDatabaseLock() {
        for (String target : List.of("abc", "-1", "0", "9223372036854775808")) {
            assertThrows(BadRequestException.class, () -> service.create(10, 22,
                    NotificationType.NEW_FOLLOWER, "Title", null, NotificationTargetType.USER, target, "event"));
        }
        verifyNoInteractions(userRepository, notificationRepository, events);
    }

    @Test
    void likeRetryDoesNotAddActorOrEmitAnotherPushAndUsesUtcGroup() {
        User owner = user(10, "owner"); owner.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        User actor = user(22, "actor"); actor.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        var group = notification(91L, LocalDateTime.now());
        group.setRecipient(owner); group.setType(NotificationType.POST_LIKE);
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(owner));
        when(userRepository.findById(22)).thenReturn(Optional.of(actor));
        when(notificationRepository.findUnreadLikeGroups(eq(10), eq(5L),
                eq("post-like-group:5:" + java.time.LocalDate.now(java.time.ZoneOffset.UTC) + ":"),
                eq(NotificationType.POST_LIKE), any())).thenReturn(List.of(group));
        when(likeActorRepository.existsByNotification_NotificationIdAndActor_UserId(91L, 22)).thenReturn(true);

        assertSame(group, service.recordPostLike(owner, actor,
                Travel_Planner.Travel_Planner.model.Post.builder().postId(5L).build()).orElseThrow());

        verify(likeActorRepository, never()).save(any());
        verifyNoInteractions(events);
        assertNull(group.getBody());
    }

    @Test
    void systemFilterIncludesSharedAnnouncementsWithoutGeneratingReadReceipts() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.findFeed(eq(10), eq(false), eq(NotificationType.SYSTEM), isNull(), isNull(), any()))
                .thenReturn(List.of());
        var announcement = Travel_Planner.Travel_Planner.model.SystemAnnouncement.builder()
                .announcementId(1L).title("Title").body("Body").publishedAt(LocalDateTime.now()).build();
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of(announcement));
        when(announcementReadRepository.findForUserAndAnnouncements(10, List.of(1L))).thenReturn(List.of());

        var page = service.getFeed("alice", null, 20, false, NotificationType.SYSTEM);

        assertEquals(1, page.getContent().size());
        assertTrue(page.getContent().getFirst().isAnnouncement());
        verify(announcementReadRepository, never()).insertIfAbsent(anyLong(), anyInt(), any());
    }

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(notificationRepository, likeActorRepository, userRepository,
                announcementRepository, announcementReadRepository, events, blocks);
    }

    @Test
    void createReturnsExistingNotificationForRepeatedEventKey() {
        User recipient = user(10, "recipient");
        Notification existing = Notification.builder().notificationId(41L).build();
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(notificationRepository.findByRecipient_UserIdAndSourceEventKey(10, "follow:22:10"))
                .thenReturn(Optional.of(existing));

        Optional<Notification> result = service.create(10, 22, NotificationType.NEW_FOLLOWER,
                "Có người theo dõi bạn", null, null, null, "follow:22:10");

        assertEquals(existing, result.orElseThrow());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void createSkipsSelfNotifications() {
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(user(10, "same")));

        assertTrue(service.create(10, 10, NotificationType.NEW_FOLLOWER,
                "Tự theo dõi", null, null, null, "follow:10:10").isEmpty());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void createPublishesPushEventOnlyForANewNotification() {
        User recipient = user(10, "recipient");
        User actor = user(22, "actor");
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(userRepository.findById(22)).thenReturn(Optional.of(actor));
        when(notificationRepository.findByRecipient_UserIdAndSourceEventKey(10, "follow:22"))
                .thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification saved = invocation.getArgument(0);
            saved.setNotificationId(71L);
            return saved;
        });

        service.create(10, 22, NotificationType.NEW_FOLLOWER, "Có người theo dõi", "Actor theo dõi bạn",
                NotificationTargetType.USER, "22", "follow:22");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        NotificationEvent push = assertInstanceOf(NotificationEvent.class, event.getValue());
        assertEquals(71L, push.notificationId());
        assertEquals(10, push.recipientUserId());
    }

    @Test
    void feedUsesPrincipalAndStableCursorAndReturnsOnlyRequestedPage() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        LocalDateTime now = LocalDateTime.of(2026, 11, 26, 10, 0);
        List<Notification> fetched = List.of(
                notification(3L, now), notification(2L, now.minusMinutes(1)), notification(1L, now.minusMinutes(2)));
        when(notificationRepository.findFeed(eq(10), eq(true), isNull(), isNull(), isNull(), any())).thenReturn(fetched);
        when(announcementRepository.findUnreadActive(eq(10), any(), any())).thenReturn(List.of());

        var page = service.getFeed("alice", null, 2, true, null);

        assertEquals(2, page.getContent().size());
        assertTrue(page.isHasMore());
        assertNotNull(page.getNextCursor());
        verify(notificationRepository).findFeed(eq(10), eq(true), isNull(), isNull(), isNull(), any());
    }

    @Test
    void feedHandlesEmptyShortExactAndOverflowPagesAtFifteenItems() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of());
        @SuppressWarnings("unchecked")
        List<Notification>[] fetched = new List[] { List.of() };
        when(notificationRepository.findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), any()))
                .thenAnswer(invocation -> fetched[0]);

        for (int available : List.of(0, 14, 15, 16)) {
            LocalDateTime now = LocalDateTime.of(2026, 12, 11, 10, 0);
            fetched[0] = java.util.stream.IntStream.range(0, available)
                    .mapToObj(index -> notification(100L + index, now.minusMinutes(index)))
                    .toList();

            var page = service.getFeed("alice", null, 15, false, null);

            int expectedSize = Math.min(available, 15);
            assertEquals(expectedSize, page.getContent().size(), "available=" + available);
            assertEquals(available > 15, page.isHasMore(), "available=" + available);
            assertEquals(available > 15, page.getNextCursor() != null, "available=" + available);
            assertEquals(fetched[0].stream().limit(expectedSize).map(Notification::getNotificationId).toList(),
                    page.getContent().stream().map(response -> response.getId()).toList());
        }

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository, times(4))
                .findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), pageable.capture());
        assertTrue(pageable.getAllValues().stream().allMatch(request -> request.getPageSize() == 16));
    }

    @Test
    void feedRejectsPageSizesOutsideSupportedBounds() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));

        assertThrows(BadRequestException.class, () -> service.getFeed("alice", null, 0, false, null));
        assertThrows(BadRequestException.class, () -> service.getFeed("alice", null, 51, false, null));

        verifyNoInteractions(notificationRepository, announcementRepository, announcementReadRepository);
    }

    @Test
    void everyPostModerationActionRemainsDistinctInTheApi() {
        for (NotificationType type : List.of(
                NotificationType.POST_APPROVED,
                NotificationType.POST_REJECTED,
                NotificationType.POST_HIDDEN,
                NotificationType.POST_RESTORED)) {
            Notification notification = notification(1L, LocalDateTime.now());
            notification.setType(type);

            NotificationResponse response = NotificationResponse.from(notification);

            assertTrue(type.isAdminAction());
            assertEquals("SYSTEM", response.getType());
            assertEquals(type.name(), response.getActionType());
        }
    }

    @Test
    void feedRejectsMalformedCursor() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        assertThrows(BadRequestException.class, () -> service.getFeed("alice", "not-a-cursor", 20, false, null));
        verifyNoInteractions(notificationRepository);
    }

    @Test
    void markReadDoesNotRevealAnotherUsersNotification() {
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.markRead(eq(9L), eq(10), any(LocalDateTime.class))).thenReturn(0);
        when(notificationRepository.existsForRecipient(9L, 10)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> service.markRead("alice", 9L));
        verify(notificationRepository).markRead(eq(9L), eq(10), any(LocalDateTime.class));
    }

    @Test
    void markAllReadUsesRecipientWatermark() {
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.findLatestIdForRecipient(10)).thenReturn(100L);
        when(notificationRepository.markAllReadThrough(eq(10), eq(100L), any(LocalDateTime.class))).thenReturn(8);

        assertEquals(8, service.markAllRead("alice"));
        verify(notificationRepository).markAllReadThrough(eq(10), eq(100L), any(LocalDateTime.class));
    }

    private static User user(Integer id, String username) {
        return User.builder().userId(id).username(username).handle(username).fullName(username).build();
    }

    private static Notification notification(Long id, LocalDateTime createdAt) {
        return Notification.builder().notificationId(id).type(NotificationType.NEW_FOLLOWER)
                .title("Follow").createdAt(createdAt).build();
    }
}
