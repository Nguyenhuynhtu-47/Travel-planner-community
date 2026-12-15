package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.UserAdminResponse;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.AdminUserOrchestrationServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.AdminUserTransactionalWorker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminUserOrchestrationServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void userFiltersEscapeWildcardsAndCombineIdentitySearchWithRoleAndStatus() {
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
        // SQL collation, query results and indexes still require AdminUserControllerIT.
    }

    private final AdminUserTransactionalWorker worker = mock(AdminUserTransactionalWorker.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserSessionRepository sessions = mock(UserSessionRepository.class);
    private final ItineraryRepository trips = mock(ItineraryRepository.class);
    private final PostRepository posts = mock(PostRepository.class);
    private final AdminUserOrchestrationServiceImpl service = new AdminUserOrchestrationServiceImpl(worker, users, sessions, trips, posts);

    @ParameterizedTest @ValueSource(strings = {"username", "handle", "email", "role", "status", "createdAt", "updatedAt", "userId", "untrustedField"})
    void userListUsesAllowlistedSortAndCapsPageSize(String field) {
        var user = User.builder().userId(7).username("alice").password("sensitive-hash").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(users.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(user), i.getArgument(1), 1));
        var result = service.getUsers(null, null, null, 0, 100, field + ",asc");
        assertEquals(50, result.getPageSize()); assertEquals("alice", result.getContent().getFirst().getUsername());
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(users).findAll(any(Specification.class), page.capture());
        assertTrue(page.getValue().getSort().iterator().next().isAscending());
        assertEquals(field.equals("untrustedField") ? "createdAt" : field, page.getValue().getSort().iterator().next().getProperty());
    }

    @Test void invalidPaginationNeverQueriesAndDefaultSortIsStable() {
        assertThrows(BadRequestException.class, () -> service.getUsers(null, null, null, -1, 10, null));
        assertThrows(BadRequestException.class, () -> service.getUsers(null, null, null, 0, 0, null));
        verifyNoInteractions(users);
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenAnswer(i -> Page.empty(i.getArgument(1)));
        assertTrue(service.getUsers(null, null, null, 0, 10, null).getContent().isEmpty());
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(users).findAll(any(Specification.class), page.capture());
        assertEquals(List.of("createdAt", "userId"), page.getValue().getSort().stream().map(Sort.Order::getProperty).toList());
    }

    @Test void detailCountsOnlyCurrentlyActiveSessionsAndNeverCallsMutationWorker() {
        var user = User.builder().userId(7).username("alice").role(Role.USER).status(UserStatus.ACTIVE).build();
        var active = UserSession.builder().sessionId("active").user(user).status(UserSessionStatus.ACTIVE).expiresAt(LocalDateTime.MAX).build();
        var expired = UserSession.builder().sessionId("expired").user(user).status(UserSessionStatus.ACTIVE).expiresAt(LocalDateTime.MIN).build();
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(sessions.findByUser_UserIdOrderByCreatedAtDesc(7)).thenReturn(List.of(active, expired));
        when(trips.countByUser_UserId(7)).thenReturn(3L); when(posts.countByAuthor_UserId(7)).thenReturn(2L);
        var result = service.getUserDetail(7);
        assertEquals(1, result.getActiveSessionCount()); assertEquals(2, result.getSessions().size());
        assertEquals(3, result.getItineraryCount()); assertEquals(2, result.getPostCount());
        assertTrue(result.getSessions().stream().noneMatch(s -> Boolean.TRUE.equals(s.getIsCurrentSession())));
        verifyNoInteractions(worker);
        assertThrows(ResourceNotFoundException.class, () -> service.getUserDetail(99));
    }

    @Test void mutationDelegationRetainsExactActorRequestAndWorkerFailure() {
        var status = new UpdateUserStatusRequest(); var role = new UpdateUserRoleRequest();
        var result = UserAdminResponse.builder().userId(7).build();
        when(worker.executeStatusUpdateInNewTransaction(7, status, "admin")).thenReturn(result);
        when(worker.executeRoleUpdateInNewTransaction(7, role, "admin")).thenReturn(result);
        when(worker.executeRevokeSessionsInNewTransaction(7, "security", "admin")).thenReturn(2);
        assertSame(result, service.updateUserStatusWithRetry(7, status, "admin"));
        assertSame(result, service.updateUserRoleWithRetry(7, role, "admin"));
        assertEquals(2, service.revokeUserSessionsWithRetry(7, "security", "admin"));
        var failure = new IllegalStateException("worker unavailable");
        doThrow(failure).when(worker).executeRevokeSessionsInNewTransaction(7, "security", "admin");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.revokeUserSessionsWithRetry(7, "security", "admin")));
        // Actual AOP retry/fresh transaction behavior remains in AdminUserConcurrencyIT.
    }
}
