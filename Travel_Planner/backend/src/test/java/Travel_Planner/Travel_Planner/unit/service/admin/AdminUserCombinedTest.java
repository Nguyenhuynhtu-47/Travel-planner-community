package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserRoleRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserStatusRequest;
import Travel_Planner.Travel_Planner.dto.response.UserAdminResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserSessionStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.PostRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.UserSessionRepository;
import Travel_Planner.Travel_Planner.service.AdminLockService;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.UserSessionService;
import Travel_Planner.Travel_Planner.service.impl.AdminUserOrchestrationServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.AdminUserTransactionalWorker;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserModerationNotificationTest {
    @Mock private AdminLockService adminLockService;
    @Mock private UserRepository users;
    @Mock private UserSessionService sessions;
    @Mock private AuditLogService audit;
    @Mock private SocialNotificationService notifications;

    private AdminUserTransactionalWorker worker() {
        return new AdminUserTransactionalWorker(adminLockService, users, sessions, audit, notifications);
    }

    private void fresh() {
        reset(adminLockService, users, sessions, audit, notifications);
    }

    private static User user(Integer id, String username, Role role, UserStatus status) {
        return User.builder().userId(id).username(username).handle(username).fullName(username)
                .role(role).status(status).build();
    }

    @Test
    @DisplayName("TC-UNIT-ADM-43: luồng mutate thành công trong transaction — ban lưu BANNED + revoke phiên + audit nghiêm ngặt + notification chuyển trạng thái; thăng hạng đúng thứ tự lock→load actor→load target→save→revoke→audit→notify với reason đã trim và actor là người đăng nhập; revoke sessions audit cả lần 0 phiên nhưng chỉ notify khi có thu hồi (gộp ca cũ ADM-43, 46, 47)")
    void successfulMutationFlows() {
        // bước 1 (ca 43): ban
        User admin = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2, "traveler", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(users.findById(2)).thenReturn(Optional.of(target));
        when(users.saveAndFlush(target)).thenReturn(target);
        when(sessions.revokeAllSessions("traveler")).thenReturn(1);
        worker().executeStatusUpdateInNewTransaction(2,
                new UpdateUserStatusRequest(UserStatus.BANNED, "policy violation"), "admin");
        assertEquals(UserStatus.BANNED, target.getStatus(), "TC-UNIT-ADM-43 bước 1");
        verify(audit).logStrictAction(any());
        verify(notifications).accountModerationTransition(eq(target), any(User.class),
                eq(UserStatus.ACTIVE), eq(UserStatus.BANNED), anyString());

        // bước 2 (ca 46): thăng hạng + thứ tự nghiêm ngặt
        fresh();
        User actor2 = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target2 = user(2, "target", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor2));
        when(users.findById(2)).thenReturn(Optional.of(target2));
        when(users.saveAndFlush(target2)).thenReturn(target2);
        worker().executeRoleUpdateInNewTransaction(2, new UpdateUserRoleRequest(Role.ADMIN, " promote "), "admin");
        assertEquals(Role.ADMIN, target2.getRole(), "TC-UNIT-ADM-43 bước 2");
        var order = inOrder(adminLockService, users, sessions, audit, notifications);
        order.verify(adminLockService).acquireLock("admin");
        order.verify(users).findByUsername("admin");
        order.verify(users).findById(2);
        order.verify(users).saveAndFlush(target2);
        order.verify(sessions).revokeAllSessions("target");
        ArgumentCaptor<AuditCommand> roleCap = ArgumentCaptor.forClass(AuditCommand.class);
        order.verify(audit).logStrictAction(roleCap.capture());
        order.verify(notifications).accountRoleChanged(target2, actor2);
        assertEquals("promote", roleCap.getValue().getReason(), "bước 2b reason trim");
        assertEquals("admin", roleCap.getValue().getExpectedActorUsername(), "bước 2c actor");

        // bước 3 (ca 47): revoke 0 vs có phiên
        fresh();
        User actor3 = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target3 = user(2, "target", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor3));
        when(users.findById(2)).thenReturn(Optional.of(target3));
        when(sessions.revokeAllSessions("target")).thenReturn(0, 3);
        var worker3 = worker();
        assertEquals(0, worker3.executeRevokeSessionsInNewTransaction(2, null, "admin"), "TC-UNIT-ADM-43 bước 3a");
        verifyNoInteractions(notifications);
        assertEquals(3, worker3.executeRevokeSessionsInNewTransaction(2, " security ", "admin"), "bước 3b");
        verify(notifications).accountSessionsRevoked(target3, actor3);
        ArgumentCaptor<AuditCommand> revCap = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit, times(2)).logStrictAction(revCap.capture());
        assertFalse(revCap.getAllValues().getFirst().getReason().isBlank(), "bước 3c mặc định lý do");
        assertEquals("security", revCap.getAllValues().getLast().getReason(), "bước 3d");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-44: mọi luồng mutate bị chặn — actor null/không tồn tại/role USER/BANNED → AccessDenied; target thiếu → 404; tự thu hồi phiên mình, role không đổi, hạ admin ACTIVE cuối cùng → BadRequest giữ nguyên role và không ghi DB; tất cả đều không audit/notify (gộp ca cũ ADM-44, 45)")
    void rejectedMutationsNeverWriteOrNotify() {
        var worker = worker();

        // bước 1+2 (ca 44): thiếu actor / actor ma
        assertThrows(AccessDeniedException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(2, null, null), "TC-UNIT-ADM-44 bước 1");
        assertThrows(AccessDeniedException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(2, null, "missing"), "bước 2");

        // bước 3: role USER
        User actor = user(1, "admin", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        assertThrows(AccessDeniedException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"), "bước 3");

        // bước 4: ADMIN nhưng BANNED
        actor.setRole(Role.ADMIN);
        actor.setStatus(UserStatus.BANNED);
        assertThrows(AccessDeniedException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"), "bước 4");

        // bước 5: target thiếu -> 404
        actor.setStatus(UserStatus.ACTIVE);
        assertThrows(ResourceNotFoundException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"), "bước 5");
        verifyNoInteractions(sessions, audit, notifications);

        // bước 6 (ca 45): tự mutate / noop role / admin cuối
        fresh();
        User self = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(self));
        when(users.findById(1)).thenReturn(Optional.of(self));
        assertThrows(BadRequestException.class,
                () -> worker.executeRevokeSessionsInNewTransaction(1, null, "admin"), "TC-UNIT-ADM-44 bước 6a");
        assertThrows(BadRequestException.class,
                () -> worker.executeRoleUpdateInNewTransaction(1,
                        new UpdateUserRoleRequest(Role.ADMIN, "same role"), "admin"), "bước 6b");
        User lastAdmin = user(2, "target", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findById(2)).thenReturn(Optional.of(lastAdmin));
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);
        assertThrows(BadRequestException.class,
                () -> worker.executeRoleUpdateInNewTransaction(2,
                        new UpdateUserRoleRequest(Role.USER, "demote"), "admin"), "bước 6c");
        assertEquals(Role.ADMIN, lastAdmin.getRole(), "bước 6d role giữ nguyên");
        verifyNoInteractions(sessions, audit, notifications);
        verify(users, never()).saveAndFlush(any());
    }
}

class AdminUserOrchestrationServiceTest {
    private final AdminUserTransactionalWorker worker = mock(AdminUserTransactionalWorker.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserSessionRepository sessions = mock(UserSessionRepository.class);
    private final ItineraryRepository trips = mock(ItineraryRepository.class);
    private final PostRepository posts = mock(PostRepository.class);
    private final AdminUserOrchestrationServiceImpl service =
            new AdminUserOrchestrationServiceImpl(worker, users, sessions, trips, posts);

    @Test
    @DisplayName("TC-UNIT-ADM-48: getUsers — chặn page âm/size 0 trước query; sort mặc định createdAt+userId; escape wildcard LIKE (A!_% -> a!!!_!%%) và AND role/status; allowlist sort đủ field, size kẹp 50, field lạ fallback createdAt, hướng ascending giữ nguyên (gộp ca cũ ADM-48, 49)")
    @SuppressWarnings("unchecked")
    void paginationDefaultsAndFiltersAreSpecifiedSafely() {
        // bước 1+2 (ca 48): page guard
        assertThrows(BadRequestException.class, () -> service.getUsers(null, null, null, -1, 10, null),
                "TC-UNIT-ADM-48 bước 1");
        assertThrows(BadRequestException.class, () -> service.getUsers(null, null, null, 0, 0, null), "bước 2");
        verifyNoInteractions(users);

        // bước 3: sort mặc định
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenAnswer(i -> Page.empty(i.getArgument(1)));
        assertTrue(service.getUsers(null, null, null, 0, 10, null).getContent().isEmpty(), "bước 3");
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(users).findAll(any(Specification.class), page.capture());
        assertEquals(List.of("createdAt", "userId"),
                page.getValue().getSort().stream().map(Sort.Order::getProperty).toList(), "bước 3b");

        // bước 4: escape wildcard + AND filters
        reset(users);
        var root = mock(jakarta.persistence.criteria.Root.class);
        var query = mock(jakarta.persistence.criteria.CriteriaQuery.class);
        var criteria = mock(jakarta.persistence.criteria.CriteriaBuilder.class);
        var path = mock(jakarta.persistence.criteria.Path.class);
        var expression = mock(jakarta.persistence.criteria.Expression.class);
        when(root.get(anyString())).thenReturn(path);
        when(criteria.lower(any())).thenReturn(expression);
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenAnswer(call -> {
            Specification<User> specification = call.getArgument(0);
            specification.toPredicate(root, query, criteria);
            return Page.empty(call.getArgument(1));
        });
        service.getUsers(" A!_% ", Role.USER, UserStatus.ACTIVE, 0, 10, null);
        verify(criteria).equal(path, Role.USER);
        verify(criteria).equal(path, UserStatus.ACTIVE);
        verify(criteria, times(4)).like(expression, "%a!!!_!%%", '!');
        verify(criteria).and(any(jakarta.persistence.criteria.Predicate[].class));

        // bước 5 (ca 49): allowlist sort + cap size
        String[] fields = {"username", "handle", "email", "role", "status", "createdAt", "updatedAt", "userId", "untrustedField"};
        var alice = User.builder().userId(7).username("alice").password("sensitive-hash").role(Role.USER).status(UserStatus.ACTIVE).build();
        ArgumentCaptor<Pageable> sortCap = ArgumentCaptor.forClass(Pageable.class);
        for (int i = 0; i < fields.length; i++) {
            String field = fields[i];
            reset(users);
            when(users.findAll(any(Specification.class), any(Pageable.class)))
                    .thenAnswer(iv -> new PageImpl<>(List.of(alice), iv.getArgument(1), 1));
            var result = service.getUsers(null, null, null, 0, 100, field + ",asc");
            assertEquals(50, result.getPageSize(), "TC-UNIT-ADM-48 bước 5." + (i + 1) + ": sort=" + field);
            assertEquals("alice", result.getContent().getFirst().getUsername());
            verify(users).findAll(any(Specification.class), sortCap.capture());
            assertTrue(sortCap.getValue().getSort().iterator().next().isAscending());
            assertEquals(field.equals("untrustedField") ? "createdAt" : field,
                    sortCap.getValue().getSort().iterator().next().getProperty());
        }
        // SQL collation and index behavior remain covered by AdminUser*IT.
    }

    @Test
    @DisplayName("TC-UNIT-ADM-50: getUserDetail — chỉ đếm phiên ACTIVE còn hiệu lực, trả đủ danh sách sessions, gộp đếm itinerary/post, không gọi worker mutate; user thiếu 404 (ca cũ ADM-50)")
    void detailCountsOnlyCurrentlyActiveSessionsAndNeverCallsMutationWorker() {
        var user = User.builder().userId(7).username("alice").role(Role.USER).status(UserStatus.ACTIVE).build();
        var active = UserSession.builder().sessionId("active").user(user).status(UserSessionStatus.ACTIVE).expiresAt(LocalDateTime.MAX).build();
        var expired = UserSession.builder().sessionId("expired").user(user).status(UserSessionStatus.ACTIVE).expiresAt(LocalDateTime.MIN).build();
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(sessions.findByUser_UserIdOrderByCreatedAtDesc(7)).thenReturn(List.of(active, expired));
        when(trips.countByUser_UserId(7)).thenReturn(3L);
        when(posts.countByAuthor_UserId(7)).thenReturn(2L);

        var result = service.getUserDetail(7);
        assertEquals(1, result.getActiveSessionCount(), "TC-UNIT-ADM-50 bước 1");
        assertEquals(2, result.getSessions().size());
        assertEquals(3, result.getItineraryCount());
        assertEquals(2, result.getPostCount());
        assertTrue(result.getSessions().stream().noneMatch(s -> Boolean.TRUE.equals(s.getIsCurrentSession())));
        verifyNoInteractions(worker);
        assertThrows(ResourceNotFoundException.class, () -> service.getUserDetail(99), "TC-UNIT-ADM-50 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-51: ủy quyền mutation — ba thao tác chuyển tiếp đúng actor/request và trả nguyên thể từ worker; lỗi worker lan thẳng lên caller (ca cũ ADM-51)")
    void mutationDelegationRetainsExactActorRequestAndWorkerFailure() {
        var status = new UpdateUserStatusRequest();
        var role = new UpdateUserRoleRequest();
        var result = UserAdminResponse.builder().userId(7).build();
        when(worker.executeStatusUpdateInNewTransaction(7, status, "admin")).thenReturn(result);
        when(worker.executeRoleUpdateInNewTransaction(7, role, "admin")).thenReturn(result);
        when(worker.executeRevokeSessionsInNewTransaction(7, "security", "admin")).thenReturn(2);

        assertSame(result, service.updateUserStatusWithRetry(7, status, "admin"), "TC-UNIT-ADM-51 bước 1");
        assertSame(result, service.updateUserRoleWithRetry(7, role, "admin"), "bước 2");
        assertEquals(2, service.revokeUserSessionsWithRetry(7, "security", "admin"), "bước 3");
        var failure = new IllegalStateException("worker unavailable");
        doThrow(failure).when(worker).executeRevokeSessionsInNewTransaction(7, "security", "admin");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.revokeUserSessionsWithRetry(7, "security", "admin")), "TC-UNIT-ADM-51 bước 4");
    }
}
