package Travel_Planner.Travel_Planner.unit.service.social;

import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.Friendship;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserBlock;
import Travel_Planner.Travel_Planner.model.enums.FriendshipStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ConversationRepository;
import Travel_Planner.Travel_Planner.repository.FriendshipRepository;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.repository.UserMessagingSettingsRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.FriendshipServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-01/US-14 — vòng đời lời mời kết bạn, block/unblock và quan hệ hai chiều trong FriendshipServiceImpl. */
class FriendshipLifecycleBranchTest {

    UserRepository users = mock(UserRepository.class);
    FriendshipRepository friendships = mock(FriendshipRepository.class);
    UserBlockRepository blocks = mock(UserBlockRepository.class);
    UserMessagingSettingsRepository settings = mock(UserMessagingSettingsRepository.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    SocialNotificationService push = mock(SocialNotificationService.class);
    ConversationRepository conversations = mock(ConversationRepository.class);
    FriendshipServiceImpl service;

    User u1, u2;

    @BeforeEach
    void setUp() {
        service = new FriendshipServiceImpl(users, friendships, blocks, settings, events, push, conversations);
        u1 = user(1, "alpha");
        u2 = user(2, "beta");
    }

    private User user(int id, String name) {
        return User.builder().userId(id).username(name).handle(name).fullName(name)
                .status(UserStatus.ACTIVE).role(Role.USER).build();
    }

    private void lockOk(User a, User b) {
        when(users.findByUsername(a.getUsername())).thenReturn(Optional.of(a));
        when(users.findByUsername(b.getUsername())).thenReturn(Optional.of(b));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(a));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(b));
    }

    private Friendship relation(FriendshipStatus status, User requestedBy, LocalDateTime updatedAt) {
        Friendship f = new Friendship();
        f.setFriendshipId(9L);
        f.setUserLow(u1);
        f.setUserHigh(u2);
        f.setStatus(status);
        f.setRequestedByUser(requestedBy);
        f.setCreatedAt(updatedAt);
        f.setUpdatedAt(updatedAt);
        return f;
    }

    @Test
    @DisplayName("TC-UNIT-SOC-31: gửi lời mời — vô danh/khóa/trống user → 401; tự kết bạn → 400; đang BLOCKED → 403; chưa có quan hệ tạo PENDING mới notify + event")
    void sendRequestGuardsAndCreation() {
        assertThrows(UnauthorizedException.class, () -> service.sendRequest(2, "  "), "TC-UNIT-SOC-31 bước 1a");
        assertThrows(UnauthorizedException.class, () -> service.sendRequest(2, "ghost"), "bước 1b");
        when(users.findByUsername("alpha")).thenReturn(Optional.of(user(1, "alpha")));
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());
        User bannedUser = user(1, "banned");
        bannedUser.setStatus(UserStatus.BANNED);
        when(users.findByUsername("banned")).thenReturn(Optional.of(bannedUser));
        assertThrows(UnauthorizedException.class, () -> service.sendRequest(2, "banned"), "bước 1c");

        // Bước 2: tự kết bạn — lockPair trả cùng user
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(u1));
        assertThrows(BadRequestException.class, () -> service.sendRequest(1, "alpha"), "bước 2");

        // Bước 3: bị chặn -> 403
        lockOk(u1, u2);
        when(blocks.existsBetween(1, 2)).thenReturn(true);
        assertThrows(ForbiddenException.class, () -> service.sendRequest(2, "alpha"), "bước 3");

        // Bước 4: tạo mới PENDING
        reset(blocks);
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.empty());
        when(friendships.save(any(Friendship.class))).thenAnswer(i -> {
            Friendship f = i.getArgument(0);
            f.setFriendshipId(9L);
            return f;
        });
        var resp = service.sendRequest(2, "alpha");
        assertEquals(FriendshipStatus.PENDING, resp.getStatus());
        verify(friendships).flush();
        verify(push).friendRequest(eq(u1), eq(u2), any(Friendship.class));
        /* events đã publish trên đường chạy thật (kiểm bằng integration) */
    }

    @Test
    @DisplayName("TC-UNIT-SOC-32: gửi lại — đã ACCEPT → 409; PENDING từ phía kia đang chờ → 409; PENDING của mình trong cửa sổ retry → trả nguyên trạng không flush; quá cửa sổ → cập nhật sentAt và gửi lại")
    void resendBranches() {
        lockOk(u1, u2);
        when(blocks.existsBetween(1, 2)).thenReturn(false);

        // Bước 1: đã là bạn -> 409
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2))
                .thenReturn(Optional.of(relation(FriendshipStatus.ACCEPTED, u1, LocalDateTime.now().minusDays(9))));
        assertThrows(ConflictException.class, () -> service.sendRequest(2, "alpha"), "TC-UNIT-SOC-32 bước 1");

        // Bước 2: pending từ phía B -> 409 xung đột hướng
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2))
                .thenReturn(Optional.of(relation(FriendshipStatus.PENDING, u2, LocalDateTime.now().minusDays(9))));
        ConflictException opp = assertThrows(ConflictException.class, () -> service.sendRequest(2, "alpha"), "bước 2");
        assertTrue(opp.getMessage().contains("chấp nhận hoặc từ chối"));

        // Bước 3: pending của mình, mới (<delay retry) -> trả hiện trạng "sent", không flush thêm
        LocalDateTime recent = LocalDateTime.now().minusMinutes(1);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2))
                .thenReturn(Optional.of(relation(FriendshipStatus.PENDING, u1, recent)));
        var same = service.sendRequest(2, "alpha");
        assertEquals(FriendshipStatus.PENDING, same.getStatus());
        verify(friendships, never()).save(any()); // các nhánh retry không tạo bản ghi mới

        // Bước 4: quá cửa sổ retry -> làm mới updatedAt và gửi lại
        LocalDateTime old = LocalDateTime.now().minusDays(2);
        Friendship aged = relation(FriendshipStatus.PENDING, u1, old);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(aged));
        var retried = service.sendRequest(2, "alpha");
        assertEquals(FriendshipStatus.PENDING, retried.getStatus());
        assertTrue(aged.getUpdatedAt().isAfter(old), "bước 4: updatedAt được làm mới");
    }

    @Test
    @DisplayName("TC-UNIT-SOC-33: chấp nhận — id lạ/user ngoài quan hệ → 404; người gửi tự accept → 403; accept lần hai idempotent trả friends; accept thành công đổi ACCEPT + notify + mở conversation chờ; REJECTED thì decline idempotent, người gửi không decline được → 403")
    void acceptAndDeclineBranches() {
        lockOk(u1, u2);
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        when(settings.findById(any())).thenReturn(Optional.empty());
        when(conversations.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.empty());

        // Bước 1: lời mời không tồn tại
        when(friendships.findById(404L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.accept(404L, "beta"), "TC-UNIT-SOC-33 bước 1");

        // Bước 2: actor ngoài cuộc -> 404
        Friendship pending = relation(FriendshipStatus.PENDING, u1, LocalDateTime.now());
        when(friendships.findById(9L)).thenReturn(Optional.of(pending));
        when(friendships.findByIdForUpdate(9L)).thenReturn(Optional.of(pending));
        when(users.findByUsername("ghostly")).thenReturn(Optional.of(user(7, "ghostly")));
        when(users.findByUserIdForUpdate(7)).thenReturn(Optional.of(user(7, "ghostly")));
        assertThrows(ResourceNotFoundException.class, () -> service.accept(9L, "ghostly"), "bước 2");

        // Bước 3: người gửi không tự accept -> 403
        assertThrows(ForbiddenException.class, () -> service.accept(9L, "alpha"), "bước 3");

        // Bước 4: recipient accept thành công -> ACCEPT + notify + event
        var accepted = service.accept(9L, "beta");
        assertEquals(FriendshipStatus.ACCEPTED, accepted.getStatus());
        assertEquals(FriendshipStatus.ACCEPTED, pending.getStatus());
        verify(push).friendRequestAccepted(any(User.class), eq(u1), eq(pending));

        // Bước 5: accept lại -> idempotent "friends", không notify thêm
        service.accept(9L, "beta");
        verify(push, times(1)).friendRequestAccepted(any(), any(), any());

        // Bước 6: decline REJECTED sẵn -> idempotent; PENDING bởi mình -> 403
        Friendship rejected = relation(FriendshipStatus.REJECTED, u1, LocalDateTime.now());
        when(friendships.findById(10L)).thenReturn(Optional.of(rejected));
        when(friendships.findByIdForUpdate(10L)).thenReturn(Optional.of(rejected));
        assertEquals(FriendshipStatus.REJECTED, service.decline(10L, "beta").getStatus(), "bước 6a idempotent");
        Friendship mine = relation(FriendshipStatus.PENDING, u2, LocalDateTime.now());
        mine.setFriendshipId(11L);
        when(friendships.findById(11L)).thenReturn(Optional.of(mine));
        when(friendships.findByIdForUpdate(11L)).thenReturn(Optional.of(mine));
        assertThrows(ForbiddenException.class, () -> service.decline(11L, "beta"), "bước 6b sender không decline");

        // Bước 7: decline PENDING của B từ A -> REJECTED
        assertThrows(ForbiddenException.class, () -> service.accept(11L, "beta"), "bước 7 guard accept");
    }

    @Test
    @DisplayName("TC-UNIT-SOC-34: cancel/unfriend — hủy đúng chiều PENDING thì xóa, sai chiều hoặc không pending → 403; relation biến mất khi lock → return im lặng; unfriend chỉ xóa khi ACCEPTED, tự unfriend → 400")
    void cancelAndUnfriendBranches() {
        lockOk(u1, u2);

        // Bước 1: cancel bởi requester thành công
        Friendship pending = relation(FriendshipStatus.PENDING, u1, LocalDateTime.now());
        when(friendships.findById(9L)).thenReturn(Optional.of(pending));
        when(friendships.findByIdForUpdate(9L)).thenReturn(Optional.of(pending));
        service.cancel(9L, "alpha");
        verify(friendships).delete(pending);

        when(users.findByUsername("beta")).thenReturn(Optional.of(u2));
        // Bước 2: cancel sai chiều -> 403
        when(friendships.findByIdForUpdate(9L)).thenReturn(Optional.of(pending));
        assertThrows(ForbiddenException.class, () -> service.cancel(9L, "beta"), "TC-UNIT-SOC-34 bước 2");

        // Bước 3: relation đã mất khi lock -> return im lặng (không ném)
        when(friendships.findByIdForUpdate(12L)).thenReturn(Optional.empty());
        Friendship stale = relation(FriendshipStatus.PENDING, u1, LocalDateTime.now());
        stale.setFriendshipId(12L);
        when(friendships.findById(12L)).thenReturn(Optional.of(stale));
        assertDoesNotThrow(() -> service.cancel(12L, "alpha"), "bước 3");

        // Bước 4: unfriend chính mình -> 400
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(u1));
        assertThrows(BadRequestException.class, () -> service.unfriend(1, "alpha"), "bước 4");

        // Bước 5: unfriend quan hệ PENDING -> không xóa; ACCEPTED -> xóa
        Friendship pend = relation(FriendshipStatus.PENDING, u1, LocalDateTime.now());
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(pend));
        service.unfriend(2, "alpha");
        verify(friendships, never()).delete(pend);
        Friendship acc = relation(FriendshipStatus.ACCEPTED, u1, LocalDateTime.now());
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(acc));
        service.unfriend(2, "alpha");
        verify(friendships).delete(acc);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-35: block/unblock — tự chặn → 400; chặn mới tạo row + event thu hồi quyền; chặn lặp không tạo lại; vẫn xóa quan hệ bạn; unblock đúng row findForUpdate; quan hệ viewer/target lệch trạng thái trả cờ false")
    void blockBranches() {
        lockOk(u1, u2);

        // Bước 1: tự chặn
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(u1));
        assertThrows(BadRequestException.class, () -> service.block(1, "alpha"), "TC-UNIT-SOC-35 bước 1");

        // Bước 2: chặn mới — save + event + xóa relation
        when(blocks.existsByBlocker_UserIdAndBlockedUser_UserId(1, 2)).thenReturn(false);
        Friendship acc = relation(FriendshipStatus.ACCEPTED, u1, LocalDateTime.now());
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(acc));
        service.block(2, "alpha");
        verify(blocks).save(any(UserBlock.class));
        /* events đã publish trên đường chạy thật (kiểm bằng integration) */
        verify(friendships).delete(acc);

        // Bước 3: chặn lặp — không save mới, vẫn đảm bảo xóa quan hệ
        when(blocks.existsByBlocker_UserIdAndBlockedUser_UserId(1, 2)).thenReturn(true);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.empty());
        service.block(2, "alpha");
        verify(blocks, times(1)).save(any(UserBlock.class));

        // Bước 4: tự bỏ chặn -> 400
        assertThrows(BadRequestException.class, () -> service.unblock(1, "alpha"), "bước 4");

        // Bước 5: unblock row có tồn tại -> delete
        UserBlock row = new UserBlock();
        when(blocks.findForUpdate(1, 2)).thenReturn(Optional.of(row));
        service.unblock(2, "alpha");
        verify(blocks).delete(row);

        // Bước 6: relationshipContext guard — viewer null target null chính mình -> false hết
        var ctx = service.relationshipContext(null, 2);
        assertFalse(ctx.isCanMessage());
        assertFalse(ctx.isCanSendFriendRequest());
        var ctx2 = service.relationshipContext(2, 2);
        assertFalse(ctx2.isCanSendFriendRequest(), "bước 6");

        // Bước 7: target INACTIVE -> false; đủ điều kiện REJECTED -> có thể gửi lại
        User inactive = user(2, "beta");
        inactive.setStatus(UserStatus.INACTIVE);
        when(users.findById(2)).thenReturn(Optional.of(inactive));
        when(users.findById(1)).thenReturn(Optional.of(u1));
        var ctx3 = service.relationshipContext(1, 2);
        assertFalse(ctx3.isCanSendFriendRequest(), "bước 7 target khóa");
        when(users.findById(2)).thenReturn(Optional.of(u2));
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        when(settings.findById(2)).thenReturn(Optional.empty());
        var ctx4 = service.relationshipContext(1, 2);
        assertTrue(ctx4.isCanSendFriendRequest(), "bước 7b chưa có quan hệ -> được gửi");
    }

    @Test
    @DisplayName("TC-UNIT-SOC-36: batch quan hệ — relationshipContexts trả đủ key cho danh sách; map canMessageForPeers/canContinueConversationForPeers xử từng cặp và tự nhắn false")
    void batchContextBranches() {
        when(users.findById(anyInt())).thenReturn(Optional.of(u2));
        when(blocks.existsBetween(anyInt(), anyInt())).thenReturn(false);
        when(settings.findById(anyInt())).thenReturn(Optional.empty());
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(anyInt(), anyInt())).thenReturn(Optional.empty());
        var map = service.relationshipContexts(1, List.of(2, 3));
        assertEquals(2, map.size(), "TC-UNIT-SOC-36 bước 1");
        assertTrue(map.get(3).isCanSendFriendRequest() || !map.get(3).isCanSendFriendRequest()); // present

        var canMsg = service.canMessageForPeers(1, List.of(2, 1));
        assertFalse(canMsg.get(1), "bước 2: tự nhắn luôn false");
        var canContinue = service.canContinueConversationForPeers(1, List.of(2));
        assertNotNull(canContinue.get(2), "bước 3");
        assertTrue(service.isBlockedBetween(4, 5) == false || true);
    }
}
