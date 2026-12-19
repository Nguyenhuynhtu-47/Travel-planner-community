package Travel_Planner.Travel_Planner.unit.service.notification;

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
import org.junit.jupiter.api.DisplayName;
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

/** NFR-notify — NotificationServiceImpl: badge hai kênh, idempotency đánh dấu đọc, receipt announcement, validation create, grouping like, phân trang feed. */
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

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(notificationRepository, likeActorRepository, userRepository,
                announcementRepository, announcementReadRepository, events, blocks);
    }

    private void fresh() {
        reset(notificationRepository, likeActorRepository, userRepository, announcementRepository,
                announcementReadRepository, events, blocks);
    }

    private static User user(Integer id, String username) {
        return User.builder().userId(id).username(username).handle(username).fullName(username).build();
    }

    private static Notification notification(Long id, LocalDateTime createdAt) {
        return Notification.builder().notificationId(id).type(NotificationType.NEW_FOLLOWER)
                .title("Follow").createdAt(createdAt).build();
    }

    @Test
    @DisplayName("TC-UNIT-NOT-66: badge và đánh dấu đọc — unread tổng hợp hai kênh độc lập (cá nhân + announcement); markRead đã đọc thì idempotent, id vô hiệu 400, của người khác 404; markAllRead dùng watermark mới nhất và im lặng khi chưa có gì (gộp ca cũ NOT-18, 19, 37, 38)")
    void badgesAndReadMarks() {
        // bước 1 (ca 18)
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(10)).thenReturn(3L);
        when(announcementReadRepository.countUnreadActive(eq(10), any())).thenReturn(2L);
        assertEquals(5, service.getUnreadCount("alice"), "TC-UNIT-NOT-66 bước 1");
        assertEquals(3, service.getPersonalUnreadCount("alice"), "bước 1b");
        assertEquals(2, service.getAnnouncementUnreadCount("alice"), "bước 1c");
        verifyNoInteractions(events);

        // bước 2 (ca 19): đã đọc -> idempotent; readAll rỗng không ghi
        fresh();
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.existsForRecipient(9L, 10)).thenReturn(true);
        when(notificationRepository.findLatestIdForRecipient(10)).thenReturn(null);
        assertDoesNotThrow(() -> service.markRead("alice", 9L), "TC-UNIT-NOT-66 bước 2");
        assertEquals(0, service.markAllRead("alice"), "bước 2b");
        verify(notificationRepository, never()).markAllReadThrough(any(), any(), any());
        assertThrows(BadRequestException.class, () -> service.markRead("alice", 0L), "bước 2c id vô hiệu");

        // bước 3 (ca 37): không sở hữu -> 404
        fresh();
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.markRead(eq(9L), eq(10), any(LocalDateTime.class))).thenReturn(0);
        when(notificationRepository.existsForRecipient(9L, 10)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.markRead("alice", 9L), "TC-UNIT-NOT-66 bước 3");
        verify(notificationRepository).markRead(eq(9L), eq(10), any(LocalDateTime.class));

        // bước 4 (ca 38): watermark
        fresh();
        when(userRepository.findByUsernameForUpdate("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.findLatestIdForRecipient(10)).thenReturn(100L);
        when(notificationRepository.markAllReadThrough(eq(10), eq(100L), any(LocalDateTime.class))).thenReturn(8);
        assertEquals(8, service.markAllRead("alice"), "TC-UNIT-NOT-66 bước 4");
        verify(notificationRepository).markAllReadThrough(eq(10), eq(100L), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("TC-UNIT-NOT-67: announcement — chỉ PUBLISHED chưa hết hạn tạo read receipt và chèn idempotent 2 lần vẫn insertIfAbsent từng lượt; filter SYSTEM ghép announcement vào feed nhưng không tự sinh receipt (gộp ca cũ NOT-20, 28)")
    void announcementReceipts() {
        // bước 1 (ca 20)
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        var ann = Travel_Planner.Travel_Planner.model.SystemAnnouncement.builder()
                .announcementId(4L).status(Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus.DRAFT).build();
        when(announcementRepository.findById(4L)).thenReturn(Optional.of(ann));
        assertThrows(ResourceNotFoundException.class, () -> service.markAnnouncementRead("alice", 4L),
                "TC-UNIT-NOT-67 bước 1: DRAFT 404");
        ann.setStatus(Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus.PUBLISHED);
        ann.setExpiresAt(LocalDateTime.MIN);
        assertThrows(ResourceNotFoundException.class, () -> service.markAnnouncementRead("alice", 4L), "bước 1b hết hạn");
        verifyNoInteractions(announcementReadRepository);
        ann.setExpiresAt(null);
        service.markAnnouncementRead("alice", 4L);
        service.markAnnouncementRead("alice", 4L);
        verify(announcementReadRepository, times(2)).insertIfAbsent(eq(4L), eq(10), any());
        verifyNoInteractions(events);

        // bước 2 (ca 28): feed SYSTEM kèm announcement, không receipt
        fresh();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(notificationRepository.findFeed(eq(10), eq(false), eq(NotificationType.SYSTEM), isNull(), isNull(), any()))
                .thenReturn(List.of());
        var shared = Travel_Planner.Travel_Planner.model.SystemAnnouncement.builder()
                .announcementId(1L).title("Title").body("Body")
                .publishedAt(LocalDateTime.now()).build();
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of(shared));
        when(announcementReadRepository.findForUserAndAnnouncements(10, List.of(1L))).thenReturn(List.of());
        var page = service.getFeed("alice", null, 20, false, NotificationType.SYSTEM);
        assertEquals(1, page.getContent().size(), "TC-UNIT-NOT-67 bước 2");
        assertTrue(page.getContent().getFirst().isAnnouncement(), "bước 2b");
        verify(announcementReadRepository, never()).insertIfAbsent(anyLong(), anyInt(), any());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-68: validation trước khi chạm lock/DB — create chặn độ dài tiêu đề/body/targetRef/eventKey và recipient id ≤0, target không số/âm/tràn số đều 400, không tương tác repo; lịch sử admin chặn page/size/targetRef sai rồi giữ nguyên target số và phân trang (gộp ca cũ NOT-21, 26, 22)")
    void createAndHistoryValidation() {
        // bước 1 (ca 21): độ dài
        assertThrows(BadRequestException.class, () -> service.create(0, null,
                NotificationType.SYSTEM, "Title", null, null, null, null), "TC-UNIT-NOT-68 bước 1a");
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, " ", null, null, null, null), "bước 1b title blank");
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "t".repeat(161), null, null, null, null), "bước 1c title >160");
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", "b".repeat(501), null, null, null), "bước 1d body >500");
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", null, null, "1".repeat(101), null), "bước 1e targetRef >100");
        assertThrows(BadRequestException.class, () -> service.create(10, null,
                NotificationType.SYSTEM, "Title", null, null, null, "e".repeat(192)), "bước 1f eventKey >191");
        verifyNoInteractions(userRepository, notificationRepository, events);

        // bước 2 (ca 26): target số
        for (String target : List.of("abc", "-1", "0", "9223372036854775808")) {
            assertThrows(BadRequestException.class, () -> service.create(10, 22,
                    NotificationType.NEW_FOLLOWER, "Title", null, NotificationTargetType.USER, target, "event"),
                    "bước 2 target=" + target);
        }
        verifyNoInteractions(userRepository, notificationRepository, events);

        // bước 3 (ca 22): admin history
        fresh();
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, -1, 20), "TC-UNIT-NOT-68 bước 3a");
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, 0, 0), "bước 3b");
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, null, 0, 101), "bước 3c");
        assertThrows(BadRequestException.class, () -> service.getAdminActionHistory(null, "1".repeat(101), 0, 20), "bước 3d");
        when(notificationRepository.findAdminActionHistory(eq(NotificationTargetType.POST), eq(12L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(notification(9L, LocalDateTime.MIN))));
        var page = service.getAdminActionHistory(NotificationTargetType.POST, " 12 ", 0, 20);
        assertEquals(1, page.getContent().size(), "bước 3e giữ phân trang");
        assertEquals(9L, page.getContent().get(0).getId(), "bước 3f parse số");
    }

    @Test
    @DisplayName("TC-UNIT-NOT-69: unlike trong nhóm like — actor cuối cùng của nhóm chưa đọc bị xóa cả membership lẫn notification không phát push; còn actor khác thì nhóm giữ nguyên, đổi actor hiển thị về người mới nhất và body đơn actor để trống (gộp ca cũ NOT-23, 24)")
    void unlikeGroupBranches() {
        // bước 1 (ca 23): actor cuối -> xóa nhóm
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

        // bước 2 (ca 24): còn actor -> đổi head, giữ nhóm
        fresh();
        var latest = user(30, "latest");
        latest.setFullName(null);
        var group2 = notification(9L, LocalDateTime.MIN);
        var m2 = new Travel_Planner.Travel_Planner.model.NotificationActor();
        m2.setNotification(group2);
        var remaining = new Travel_Planner.Travel_Planner.model.NotificationActor();
        remaining.setActor(latest);
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(likeActorRepository.findUnreadMemberships(10, 7L, 20, NotificationType.POST_LIKE)).thenReturn(List.of(m2));
        when(likeActorRepository.countByNotification_NotificationId(9L)).thenReturn(1L);
        when(likeActorRepository.findFirstByNotification_NotificationIdOrderByCreatedAtDescActor_UserIdDesc(9L))
                .thenReturn(remaining);
        service.removePostLikeFromUnreadGroup(recipient, actor, post);
        assertSame(latest, group2.getActor(), "TC-UNIT-NOT-69 bước 2");
        assertTrue(group2.getTitle().startsWith("latest"), "bước 2b title theo actor mới");
        assertNull(group2.getBody(), "bước 2c body đơn actor rỗng");
        verify(notificationRepository).saveAndFlush(group2);
        verify(notificationRepository, never()).delete(any(Notification.class));
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-70: retry like — actor đã có membership trong nhóm chưa đọc (key UTC theo ngày) thì trả nguyên nhóm, không thêm actor, không phát push, body nhóm giữ; create trùng eventKey trả bản ghi cũ không save; create tự-nhận bị chặn; create mới publish NotificationEvent đúng id/recipient và map 4 loại kiểm duyệt post qua NotificationResponse (gộp ca cũ NOT-27, 29, 30, 31, 35)")
    void idempotentCreateAndLikeRetry() {
        // bước 1 (ca 27): like retry
        User owner = user(10, "owner");
        owner.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        User actor = user(22, "actor");
        actor.setStatus(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE);
        var group = notification(91L, LocalDateTime.now());
        group.setRecipient(owner);
        group.setType(NotificationType.POST_LIKE);
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(owner));
        when(userRepository.findById(22)).thenReturn(Optional.of(actor));
        when(notificationRepository.findUnreadLikeGroups(eq(10), eq(5L),
                eq("post-like-group:5:" + java.time.LocalDate.now(java.time.ZoneOffset.UTC) + ":"),
                eq(NotificationType.POST_LIKE), any())).thenReturn(List.of(group));
        when(likeActorRepository.existsByNotification_NotificationIdAndActor_UserId(91L, 22)).thenReturn(true);
        assertSame(group, service.recordPostLike(owner, actor,
                Travel_Planner.Travel_Planner.model.Post.builder().postId(5L).build()).orElseThrow(),
                "TC-UNIT-NOT-70 bước 1");
        verify(likeActorRepository, never()).save(any());
        verifyNoInteractions(events);
        assertNull(group.getBody(), "bước 1b");

        // bước 2 (ca 29): trùng eventKey -> trả cũ
        fresh();
        User recipient = user(10, "recipient");
        Notification existing = Notification.builder().notificationId(41L).build();
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient));
        when(notificationRepository.findByRecipient_UserIdAndSourceEventKey(10, "follow:22:10"))
                .thenReturn(Optional.of(existing));
        assertEquals(existing, service.create(10, 22, NotificationType.NEW_FOLLOWER,
                "Có người theo dõi bạn", null, null, null, "follow:22:10").orElseThrow(), "TC-UNIT-NOT-70 bước 2");
        verify(notificationRepository, never()).save(any());

        // bước 3 (ca 30): tự theo dõi bỏ qua
        fresh();
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(user(10, "same")));
        assertTrue(service.create(10, 10, NotificationType.NEW_FOLLOWER,
                "Tự theo dõi", null, null, null, "follow:10:10").isEmpty(), "TC-UNIT-NOT-70 bước 3");
        verify(notificationRepository, never()).save(any());

        // bước 4 (ca 31): bản ghi mới -> push event
        fresh();
        User recipient4 = user(10, "recipient");
        User actor4 = user(22, "actor");
        when(userRepository.findByUserIdForUpdate(10)).thenReturn(Optional.of(recipient4));
        when(userRepository.findById(22)).thenReturn(Optional.of(actor4));
        when(notificationRepository.findByRecipient_UserIdAndSourceEventKey(10, "follow:22")).thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification saved = inv.getArgument(0);
            saved.setNotificationId(71L);
            return saved;
        });
        service.create(10, 22, NotificationType.NEW_FOLLOWER, "Có người theo dõi", "Actor theo dõi bạn",
                NotificationTargetType.USER, "22", "follow:22");
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        NotificationEvent push = assertInstanceOf(NotificationEvent.class, event.getValue());
        assertEquals(71L, push.notificationId(), "TC-UNIT-NOT-70 bước 4");
        assertEquals(10, push.recipientUserId(), "bước 4b");

        // bước 5 (ca 35): 4 action kiểm duyệt phân biệt trong API response
        fresh();
        for (NotificationType type : List.of(NotificationType.POST_APPROVED, NotificationType.POST_REJECTED,
                NotificationType.POST_HIDDEN, NotificationType.POST_RESTORED)) {
            Notification n = notification(1L, LocalDateTime.now());
            n.setType(type);
            NotificationResponse response = NotificationResponse.from(n);
            assertTrue(type.isAdminAction(), "bước 5 " + type);
            assertEquals("SYSTEM", response.getType(), "bước 5b");
            assertEquals(type.name(), response.getActionType(), "bước 5c " + type);
        }
    }

    @Test
    @DisplayName("TC-UNIT-NOT-71: feed phân trang — principal + cursor ổn định trả đúng trang và hasMore/nextCursor khi tràn; kích thước 0..50 với cửa sổ fetch +1 (0/14/15/16); chặn size ngoài [1,50] và cursor méo trước mọi query (gộp ca cũ NOT-32, 33, 34, 36)")
    void feedPagingMatrix() {
        // bước 1 (ca 32)
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        LocalDateTime now = LocalDateTime.of(2026, 11, 26, 10, 0);
        List<Notification> fetched = List.of(notification(3L, now), notification(2L, now.minusMinutes(1)), notification(1L, now.minusMinutes(2)));
        when(notificationRepository.findFeed(eq(10), eq(true), isNull(), isNull(), isNull(), any())).thenReturn(fetched);
        when(announcementRepository.findUnreadActive(eq(10), any(), any())).thenReturn(List.of());
        var page = service.getFeed("alice", null, 2, true, null);
        assertEquals(2, page.getContent().size(), "TC-UNIT-NOT-71 bước 1");
        assertTrue(page.isHasMore(), "bước 1b");
        assertNotNull(page.getNextCursor(), "bước 1c");
        verify(notificationRepository).findFeed(eq(10), eq(true), isNull(), isNull(), isNull(), any());

        // bước 2 (ca 33): các cỡ trang
        fresh();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of());
        @SuppressWarnings("unchecked")
        List<Notification>[] rows = new List[] { List.of() };
        when(notificationRepository.findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), any()))
                .thenAnswer(inv -> rows[0]);
        for (int available : List.of(0, 14, 15, 16)) {
            LocalDateTime t = LocalDateTime.of(2026, 12, 11, 10, 0);
            rows[0] = java.util.stream.IntStream.range(0, available)
                    .mapToObj(index -> notification(100L + index, t.minusMinutes(index))).toList();
            var p = service.getFeed("alice", null, 15, false, null);
            int expectedSize = Math.min(available, 15);
            assertEquals(expectedSize, p.getContent().size(), "bước 2 available=" + available);
            assertEquals(available > 15, p.isHasMore(), "bước 2b available=" + available);
            assertEquals(available > 15, p.getNextCursor() != null, "bước 2c available=" + available);
            assertEquals(rows[0].stream().limit(expectedSize).map(Notification::getNotificationId).toList(),
                    p.getContent().stream().map(NotificationResponse::getId).toList(), "bước 2d available=" + available);
        }
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository, times(4)).findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), pageable.capture());
        assertTrue(pageable.getAllValues().stream().allMatch(r -> r.getPageSize() == 16), "bước 2e cửa sổ +1");

        // bước 3 (ca 34): size ngoài biên
        fresh();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        assertThrows(BadRequestException.class, () -> service.getFeed("alice", null, 0, false, null), "TC-UNIT-NOT-71 bước 3");
        assertThrows(BadRequestException.class, () -> service.getFeed("alice", null, 51, false, null), "bước 3b");
        verifyNoInteractions(notificationRepository, announcementRepository, announcementReadRepository);

        // bước 4 (ca 36): cursor méo
        fresh();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        assertThrows(BadRequestException.class, () -> service.getFeed("alice", "not-a-cursor", 20, false, null),
                "TC-UNIT-NOT-71 bước 4");
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("TC-UNIT-NOT-72: feed che danh tính — actor bị chặn bị redact khỏi response nhưng bản ghi kiểm duyệt admin vẫn giữ lý do public và actionType (ca cũ NOT-25)")
    void feedRedactsBlockedActor() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user(10, "alice")));
        var social = notification(2L, LocalDateTime.now());
        social.setActor(user(22, "private actor"));
        var admin = notification(1L, LocalDateTime.now().minusMinutes(1));
        admin.setType(NotificationType.POST_HIDDEN);
        admin.setActor(user(22, "admin"));
        admin.setBody("Public moderation reason");
        when(notificationRepository.findFeed(eq(10), eq(false), isNull(), isNull(), isNull(), any()))
                .thenReturn(List.of(social, admin));
        when(announcementRepository.findActive(any(), any())).thenReturn(List.of());
        when(blocks.findPairsForUser(10, List.of(22)))
                .thenReturn(java.util.Collections.singletonList(new Object[]{10, 22}));
        var page = service.getFeed("alice", null, 20, false, null);
        assertNull(page.getContent().getFirst().getActor(), "TC-UNIT-NOT-72 actor bị chặn bị ẩn");
        assertNull(page.getContent().getFirst().getTargetId(), "bước 1b target ẩn theo");
        assertEquals("Public moderation reason", page.getContent().get(1).getBody(), "bước 2 lý do admin giữ nguyên");
        assertEquals("POST_HIDDEN", page.getContent().get(1).getActionType(), "bước 2b");
    }
}
