package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.dto.request.UpdateUserStatusRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserRoleRequest;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.mockito.ArgumentCaptor;
import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.AdminLockService;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.UserSessionService;
import Travel_Planner.Travel_Planner.service.impl.AdminUserTransactionalWorker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserModerationNotificationTest {
    @Mock private AdminLockService adminLockService;
    @Mock private UserRepository users;
    @Mock private UserSessionService sessions;
    @Mock private AuditLogService audit;
    @Mock private SocialNotificationService notifications;

    @Test
    void banCreatesUserFacingNoticeInsideSuccessfulStatusTransaction() {
        User admin = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2, "traveler", Role.USER, UserStatus.ACTIVE);
        doNothing().when(adminLockService).acquireLock("admin");
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(users.findById(2)).thenReturn(Optional.of(target));
        when(users.saveAndFlush(target)).thenReturn(target);
        when(sessions.revokeAllSessions("traveler")).thenReturn(1);

        AdminUserTransactionalWorker worker = new AdminUserTransactionalWorker(
                adminLockService, users, sessions, audit, notifications);
        worker.executeStatusUpdateInNewTransaction(2,
                new UpdateUserStatusRequest(UserStatus.BANNED, "policy violation"), "admin");

        verify(audit).logStrictAction(any());
        verify(notifications).accountModerationTransition(eq(target), any(User.class),
                eq(UserStatus.ACTIVE), eq(UserStatus.BANNED), anyString());
        assertEquals(UserStatus.BANNED, target.getStatus());
    }

    private AdminUserTransactionalWorker worker() {
        return new AdminUserTransactionalWorker(adminLockService, users, sessions, audit, notifications);
    }

    @Test
    void everyMutationReloadsActorPrivilegesAndRejectsMissingTargets() {
        var worker = worker();
        assertThrows(AccessDeniedException.class, () -> worker.executeRevokeSessionsInNewTransaction(2, null, null));
        assertThrows(AccessDeniedException.class, () -> worker.executeRevokeSessionsInNewTransaction(2, null, "missing"));
        User actor = user(1, "admin", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        assertThrows(AccessDeniedException.class, () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"));
        actor.setRole(Role.ADMIN);
        actor.setStatus(UserStatus.BANNED);
        assertThrows(AccessDeniedException.class, () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"));
        actor.setStatus(UserStatus.ACTIVE);
        assertThrows(ResourceNotFoundException.class, () -> worker.executeRevokeSessionsInNewTransaction(2, null, "admin"));
        verifyNoInteractions(sessions, audit, notifications);
    }

    @Test
    void cannotRevokeOwnSessionsAndNoopRoleCannotEmitAuditOrNotice() {
        User actor = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        when(users.findById(1)).thenReturn(Optional.of(actor));
        assertThrows(BadRequestException.class, () -> worker().executeRevokeSessionsInNewTransaction(1, null, "admin"));
        assertThrows(BadRequestException.class, () -> worker().executeRoleUpdateInNewTransaction(1,
                new UpdateUserRoleRequest(Role.ADMIN, "same role"), "admin"));
        verifyNoInteractions(sessions, audit, notifications);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void lastActiveAdministratorCannotBeDemoted() {
        User actor = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2, "target", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        when(users.findById(2)).thenReturn(Optional.of(target));
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);
        assertThrows(BadRequestException.class, () -> worker().executeRoleUpdateInNewTransaction(2,
                new UpdateUserRoleRequest(Role.USER, "demote"), "admin"));
        assertEquals(Role.ADMIN, target.getRole());
        verifyNoInteractions(sessions, audit, notifications);
    }

    @Test
    void roleChangeRevokesSessionsAuditsBeforePublishingAndKeepsActorIdentity() {
        User actor = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2, "target", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        when(users.findById(2)).thenReturn(Optional.of(target));
        when(users.saveAndFlush(target)).thenReturn(target);
        worker().executeRoleUpdateInNewTransaction(2, new UpdateUserRoleRequest(Role.ADMIN, " promote "), "admin");
        assertEquals(Role.ADMIN, target.getRole());
        var order = inOrder(adminLockService, users, sessions, audit, notifications);
        order.verify(adminLockService).acquireLock("admin");
        order.verify(users).findByUsername("admin");
        order.verify(users).findById(2);
        order.verify(users).saveAndFlush(target);
        order.verify(sessions).revokeAllSessions("target");
        var capture = ArgumentCaptor.forClass(AuditCommand.class);
        order.verify(audit).logStrictAction(capture.capture());
        order.verify(notifications).accountRoleChanged(target, actor);
        assertEquals("promote", capture.getValue().getReason());
        assertEquals("admin", capture.getValue().getExpectedActorUsername());
    }

    @Test
    void sessionRevocationAuditsZeroChangesButNotifiesOnlyWhenSomethingWasRevoked() {
        User actor = user(1, "admin", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2, "target", Role.USER, UserStatus.ACTIVE);
        when(users.findByUsername("admin")).thenReturn(Optional.of(actor));
        when(users.findById(2)).thenReturn(Optional.of(target));
        when(sessions.revokeAllSessions("target")).thenReturn(0, 3);
        assertEquals(0, worker().executeRevokeSessionsInNewTransaction(2, null, "admin"));
        verifyNoInteractions(notifications);
        assertEquals(3, worker().executeRevokeSessionsInNewTransaction(2, " security ", "admin"));
        verify(notifications).accountSessionsRevoked(target, actor);
        var capture = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit, times(2)).logStrictAction(capture.capture());
        assertFalse(capture.getAllValues().getFirst().getReason().isBlank());
        assertEquals("security", capture.getAllValues().getLast().getReason());
    }

    private static User user(Integer id, String username, Role role, UserStatus status) {
        return User.builder().userId(id).username(username).handle(username).fullName(username)
                .role(role).status(status).build();
    }
}
