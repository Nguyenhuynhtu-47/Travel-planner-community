package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.request.ModerateItineraryRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.AdminItineraryServiceImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminItineraryServiceTest {
    private final ItineraryRepository trips = mock(ItineraryRepository.class);
    private final ItineraryDayRepository days = mock(ItineraryDayRepository.class);
    private final ActivityRepository activities = mock(ActivityRepository.class);
    private final PostReportRepository reports = mock(PostReportRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final SocialNotificationService notifications = mock(SocialNotificationService.class);
    private AdminItineraryServiceImpl service;
    private Itinerary trip;
    private User admin;

    @BeforeEach void setUp() {
        service = new AdminItineraryServiceImpl(trips, days, activities, reports, users, audit, notifications);
        admin = User.builder().userId(1).username("admin").role(Role.ADMIN).status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).title("Trip").visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).viewCount(12).user(User.builder().userId(2).username("owner").build())
                .category(ItineraryCategory.builder().categoryId(7L).name("Nature").build()).build();
    }

    private void existing() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(trips.findByIdWithUser(10)).thenReturn(Optional.of(trip));
    }

    private PostReport report() {
        var report = PostReport.builder().reportId(9L).status(ReportStatus.PENDING)
                .post(Post.builder().postId(3L).itinerary(trip).build()).build();
        when(reports.findById(9L)).thenReturn(Optional.of(report));
        return report;
    }

    @Test void browsingRejectsPrivateListAndInvalidPaginationWithoutFetchingPayload() {
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraries(null, null, Visibility.PRIVATE, 0, 10, null));
        assertThrows(BadRequestException.class, () -> service.getAdminItineraries(null, null, null, -1, 10, null));
        assertThrows(BadRequestException.class, () -> service.getAdminItineraries(null, null, null, 0, 0, null));
        verifyNoInteractions(trips, days, activities);
    }

    @ParameterizedTest @ValueSource(strings = {"totalDays", "viewCount", "favoriteCount", "unknown"})
    void publicListLimitsSizeAndUsesAllowlistedStableSort(String sort) {
        when(trips.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(trip), i.getArgument(1), 1));
        var result = service.getAdminItineraries(null, null, Visibility.PUBLIC, 0, 100, sort + ",asc");
        assertEquals(50, result.getPageSize()); assertEquals(10, result.getContent().getFirst().getItineraryId());
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(trips).findAll(any(Specification.class), page.capture());
        assertTrue(page.getValue().getSort().getOrderFor(sort.equals("unknown") ? "createdAt" : sort).isAscending());
        assertNotNull(page.getValue().getSort().getOrderFor("itineraryId"));
    }

    @Test void inspectingPublicTripNeverIncrementsViewsOrWritesAuditAndHidesOwnerProgress() {
        existing();
        var day = ItineraryDay.builder().dayId(20).itinerary(trip).dayNumber(1).title("Day").build();
        var place = Place.builder().placeId(7L).name("Catalog name").status(PlaceStatus.HIDDEN).build();
        var activity = Activity.builder().activityId(30).itineraryDay(day).name("Visit").place(place)
                .locationName("Snapshot name").latitude(BigDecimal.ONE).longitude(BigDecimal.TEN).visited(true).build();
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(20))).thenReturn(List.of(activity));
        var result = service.getAdminItineraryById(10, null, null, "admin");
        assertEquals(12, result.getViewCount()); assertFalse(result.isPrivateInspection());
        var shown = result.getDays().getFirst().getActivities().getFirst();
        assertFalse(shown.getVisited()); assertTrue(activity.getVisited());
        assertEquals("Snapshot name", shown.getLocationName()); assertEquals(7L, shown.getCanonicalPlaceId());
        assertEquals(PlaceStatus.HIDDEN, shown.getPlace().getStatus());
        verify(trips, never()).incrementViewCount(any()); verifyNoInteractions(audit, notifications);
    }

    @Test void privateInspectionRequiresPendingReportLinkedToTheExactTripAndReason() {
        existing(); trip.setVisibility(Visibility.PRIVATE);
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, null, "valid reason", "admin"));
        assertThrows(BadRequestException.class, () -> service.getAdminItineraryById(10, 9L, "short", "admin"));
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"));
        var report = report(); report.setStatus(ReportStatus.RESOLVED);
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"));
        report.setStatus(ReportStatus.PENDING); report.getPost().setItinerary(Itinerary.builder().itineraryId(99).build());
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"));
        verifyNoInteractions(days, activities, audit);
    }

    @Test void authorizedPrivateInspectionAuditsBeforeFetchingSecretPayload() {
        existing(); trip.setVisibility(Visibility.PRIVATE); report();
        var result = service.getAdminItineraryById(10, 9L, "  valid inspection reason  ", "admin");
        assertTrue(result.isPrivateInspection()); assertEquals(9L, result.getInspectedReportId());
        var command = org.mockito.ArgumentCaptor.forClass(AuditCommand.class);
        var order = inOrder(audit, days);
        order.verify(audit).logStrictAction(command.capture());
        order.verify(days).findByItinerary_ItineraryIdOrderByDayNumberAsc(10);
        assertEquals(AuditActionType.ITINERARY_PRIVATE_INSPECT, command.getValue().getActionType());
        assertEquals("valid inspection reason", command.getValue().getReason());
        assertEquals("admin", command.getValue().getExpectedActorUsername());
    }

    @Test void strictAuditFailurePreventsPrivatePayloadFetchAndNotification() {
        existing(); trip.setVisibility(Visibility.PRIVATE); report();
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class, () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"));
        verifyNoInteractions(days, activities, notifications);
    }

    @Test void everyInspectionReloadsAdminPrivilegesAndMissingTripIsNotDisclosed() {
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, null, null, null));
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, null, null, "missing"));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        admin.setRole(Role.USER);
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, null, null, "admin"));
        admin.setRole(Role.ADMIN); admin.setStatus(UserStatus.BANNED);
        assertThrows(AccessDeniedException.class, () -> service.getAdminItineraryById(10, null, null, "admin"));
        admin.setStatus(UserStatus.ACTIVE);
        assertThrows(ResourceNotFoundException.class, () -> service.getAdminItineraryById(10, null, null, "admin"));
        verifyNoInteractions(days, audit);
    }

    @Test void moderationRequiresReasonAndActualActiveHiddenTransition() {
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(null, null, "admin"));
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10, null, "admin"));
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.DELETED, "valid reason"), "admin"));
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "ab"), "admin"));
        existing(); trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "valid reason"), "admin"));
        trip.setStatus(ItineraryStatus.HIDDEN);
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "valid reason"), "admin"));
        verifyNoInteractions(audit, notifications);
    }

    @Test void moderationPreservesOwnerAndAuditsBeforePublishingSideEffect() {
        existing(); when(trips.saveAndFlush(trip)).thenReturn(trip);
        var result = service.moderateItinerary(10, new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "  public reason  "), "admin");
        assertEquals("HIDDEN", result.getStatus()); assertEquals(2, trip.getUser().getUserId());
        var order = inOrder(trips, audit, notifications);
        order.verify(trips).findByIdWithUser(10); order.verify(trips).saveAndFlush(trip);
        order.verify(audit).logStrictAction(any());
        order.verify(notifications).itineraryModerationTransition(trip, admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, "public reason");
        // Persisted rollback on audit failure remains covered by AdminItineraryControllerIT.
    }
}
