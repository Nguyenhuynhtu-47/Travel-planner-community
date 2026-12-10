package Travel_Planner.Travel_Planner.unit.auth;

import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.model.enums.UserSessionStatus;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.UserSessionRepository;
import Travel_Planner.Travel_Planner.service.impl.UserSessionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserSessionServiceTest {
    private UserSessionRepository sessions;
    private UserRepository users;
    private UserSessionServiceImpl service;
    private User owner;

    @BeforeEach void setUp() {
        sessions = mock(UserSessionRepository.class);
        users = mock(UserRepository.class);
        service = new UserSessionServiceImpl(sessions, users);
        owner = User.builder().userId(1).username("owner").tokenVersion(3).build();
    }

    private UserSession session(String id, UserSessionStatus status, LocalDateTime expiry) {
        return UserSession.builder().sessionId(id).user(owner).status(status).expiresAt(expiry).build();
    }

    @Test void creationGeneratesIndependentIdsAndExactExpiryWithSafeDeviceDefaults() {
        when(sessions.save(any())).thenAnswer(call -> call.getArgument(0));
        var first = service.createSession(owner, " ", null, 60000);
        var second = service.createSession(owner, "Android", "127.0.0.1", 60000);
        assertNotEquals(first.getSessionId(), second.getSessionId());
        assertDoesNotThrow(() -> UUID.fromString(first.getSessionId()));
        assertSame(owner, first.getUser());
        assertFalse(first.getDeviceInfo().isBlank());
        assertEquals("0.0.0.0", first.getIpAddress());
        assertEquals(Duration.ofMinutes(1), Duration.between(first.getCreatedAt(), first.getExpiresAt()));
        assertEquals(first.getCreatedAt(), first.getLastActiveAt());
        assertEquals(UserSessionStatus.ACTIVE, first.getStatus());
        assertEquals("Android", second.getDeviceInfo());
        assertEquals("127.0.0.1", second.getIpAddress());
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" "})
    void absentSessionIdCannotAccessOrMutateRepository(String id) {
        assertFalse(service.isSessionActive(id));
        service.touchSession(id);
        service.revokeCurrentSession(id);
        verifyNoInteractions(sessions);
    }

    @Test void activeCheckRejectsMissingExpiredAndRevokedSessions() {
        assertFalse(service.isSessionActive("missing"));
        var active = session("active", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("active")).thenReturn(Optional.of(active));
        assertTrue(service.isSessionActive("active"));
        active.setExpiresAt(LocalDateTime.MIN);
        assertFalse(service.isSessionActive("active"));
        active.setExpiresAt(LocalDateTime.MAX);
        active.setStatus(UserSessionStatus.REVOKED);
        assertFalse(service.isSessionActive("active"));
    }

    @Test void touchThrottlesFreshSessionsAndNeverTouchesRevokedSessions() {
        var row = session("session", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("session")).thenReturn(Optional.of(row));
        row.setLastActiveAt(LocalDateTime.MAX);
        service.touchSession("session");
        verify(sessions, never()).updateLastActiveAt(any(), any());
        row.setLastActiveAt(LocalDateTime.MIN);
        service.touchSession("session");
        verify(sessions).updateLastActiveAt(eq("session"), any());
        clearInvocations(sessions);
        row.setStatus(UserSessionStatus.REVOKED);
        service.touchSession("session");
        verify(sessions, never()).updateLastActiveAt(any(), any());
    }

    @Test void touchAlsoUpdatesWhenLastActivityIsMissing() {
        when(sessions.findBySessionId("session"))
                .thenReturn(Optional.of(session("session", UserSessionStatus.ACTIVE, LocalDateTime.MAX)));
        service.touchSession("session");
        verify(sessions).updateLastActiveAt(eq("session"), any());
    }

    @Test void revokeEnforcesOwnershipAndAllowsCaseInsensitiveOwner() {
        var row = session("session", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("session")).thenReturn(Optional.of(row));
        assertThrows(ForbiddenException.class, () -> service.revokeSession("session", "intruder"));
        assertEquals(UserSessionStatus.ACTIVE, row.getStatus());
        verify(sessions, never()).save(any());
        service.revokeSession("session", "OWNER");
        assertEquals(UserSessionStatus.REVOKED, row.getStatus());
        verify(sessions).save(row);
        assertThrows(ResourceNotFoundException.class, () -> service.revokeSession("missing", "owner"));
    }

    @Test void revokeOtherSessionsPreservesCurrentSessionIdentity() {
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(sessions.revokeOtherSessionsForUser(1, "current", UserSessionStatus.ACTIVE, UserSessionStatus.REVOKED))
                .thenReturn(2);
        assertEquals(2, service.revokeOtherSessions("owner", "current"));
        verify(users, never()).save(any());
    }

    @Test void revokeAllInvalidatesTokenVersionIncludingLegacyNullVersion() {
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(sessions.revokeAllSessionsForUser(1, UserSessionStatus.ACTIVE, UserSessionStatus.REVOKED)).thenReturn(3);
        assertEquals(3, service.revokeAllSessions("owner"));
        assertEquals(4, owner.getTokenVersion());
        owner.setTokenVersion(null);
        service.revokeAllSessions("owner");
        assertEquals(2, owner.getTokenVersion());
    }

    @Test void missingUserCannotListOrRevokeAccountSessions() {
        assertThrows(UnauthorizedException.class, () -> service.revokeOtherSessions("missing", "s"));
        assertThrows(UnauthorizedException.class, () -> service.revokeAllSessions("missing"));
        assertThrows(UnauthorizedException.class, () -> service.getUserSessions("missing", "s"));
        verifyNoInteractions(sessions);
    }

    @Test void listingDerivesExpiredStatusAndCurrentFlagWithoutWritingExpiredRows() {
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        var expired = session("expired", UserSessionStatus.ACTIVE, LocalDateTime.MIN);
        var current = session("current", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        var revoked = session("revoked", UserSessionStatus.REVOKED, LocalDateTime.MIN);
        when(sessions.findByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(List.of(expired, current, revoked));
        var result = service.getUserSessions("owner", "current");
        assertEquals(UserSessionStatus.EXPIRED, result.get(0).getStatus());
        assertEquals(UserSessionStatus.ACTIVE, result.get(1).getStatus());
        assertTrue(result.get(1).getIsCurrentSession());
        assertFalse(result.get(0).getIsCurrentSession());
        assertEquals(UserSessionStatus.REVOKED, result.get(2).getStatus());
        assertEquals(UserSessionStatus.ACTIVE, expired.getStatus());
        verify(sessions, never()).save(any());
    }

    @Test void revokeCurrentIsIdempotentForUnknownSessionAndRevokesExistingSession() {
        service.revokeCurrentSession("missing");
        verify(sessions, never()).save(any());
        var row = session("current", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("current")).thenReturn(Optional.of(row));
        service.revokeCurrentSession("current");
        assertEquals(UserSessionStatus.REVOKED, row.getStatus());
        verify(sessions).save(row);
    }
}
