package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.service.impl.AdminDashboardServiceImpl;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.WeekFields;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminDashboardServiceTest {
    private final EntityManager database = mock(EntityManager.class);
    private final AuditLogRepository audit = mock(AuditLogRepository.class);
    private AdminDashboardServiceImpl service;

    @BeforeEach void setUp() {
        service = new AdminDashboardServiceImpl(audit);
        ReflectionTestUtils.setField(service, "entityManager", database);
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Object[]> rows(String table) {
        var query = (TypedQuery<Object[]>) mock(TypedQuery.class, RETURNS_SELF);
        when(database.createQuery(contains("FROM " + table + " "), eq(Object[].class))).thenReturn(query);
        return query;
    }

    @SuppressWarnings("unchecked")
    private void summaryRows(Object[] places) {
        when(rows("User").getSingleResult()).thenReturn(new Object[]{10L, 8L, 2L});
        when(rows("Place").getSingleResult()).thenReturn(places);
        when(rows("Itinerary").getSingleResult()).thenReturn(new Object[]{7L, 4L, 3L, 5L, 2L});
        when(rows("Post").getSingleResult()).thenReturn(new Object[]{11L, 1L});
        when(rows("MediaAsset").getSingleResult()).thenReturn(new Object[]{6L, 2L});
        TypedQuery<Long> reports = mock(TypedQuery.class, RETURNS_SELF);
        when(database.createQuery(contains("FROM PostReport"), eq(Long.class))).thenReturn(reports);
        when(reports.getSingleResult()).thenReturn(3L);
    }

    @Test void summaryDerivesCoverageAndKeepsIndependentContentCounters() {
        summaryRows(new Object[]{3L, 2L, 1L});
        var summary = service.getSummary();
        assertEquals(33.33, summary.getPlaceAreaCoveragePercentage());
        assertEquals(10, summary.getTotalUsers()); assertEquals(2, summary.getBannedUsers());
        assertEquals(4, summary.getPublicItineraries()); assertEquals(3, summary.getPrivateItineraries());
        assertEquals(2, summary.getHiddenItineraries()); assertEquals(1, summary.getHiddenPosts());
        assertEquals(3, summary.getPendingReportsCount()); assertEquals(2, summary.getDeadLetterMediaAssets());
        assertEquals("UP", summary.getHealthStatus()); assertNotNull(summary.getServerTimestamp());
        // Query execution and exact database counts remain in AdminDashboardControllerIT.
    }

    @Test void emptyPlaceCatalogHasZeroCoverageInsteadOfDivisionByZero() {
        summaryRows(new Object[]{0L, null, null});
        var summary = service.getSummary();
        assertEquals(0.0, summary.getPlaceAreaCoveragePercentage());
        assertEquals(0, summary.getActivePlaces());
    }

    @ParameterizedTest @ValueSource(ints = {-1, 0, 366})
    void analyticsRejectsInvalidWindowsBeforeQuerying(int days) {
        assertThrows(BadRequestException.class, () -> service.getAnalytics(days));
        verifyNoInteractions(database, audit);
    }

    @Test void analyticsFillsMissingDaysAggregatesIsoWeeksAndLimitsTopPlaces() {
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(13);
        var users = rows("User");
        when(users.getResultList()).thenReturn(Arrays.asList(new Object[]{start, 2L}, new Object[]{today, 3}, new Object[]{null, 99L}));
        var posts = rows("Post");
        when(posts.getResultList()).thenReturn(List.of(new Object[]{start, 4L}, new Object[]{today, 5L}));
        var places = rows("ItineraryPlace");
        when(places.getResultList()).thenReturn(Arrays.asList(
                new Object[]{7L, "Museum", PlaceCategory.ATTRACTION, "Hanoi", 6L},
                new Object[]{8L, null, null, null, 2L}));
        when(audit.findByOrderByCreatedAtDescLogIdDesc(any())).thenReturn(Page.empty());

        var result = service.getAnalytics(14);
        assertEquals(start.toString(), result.getFromDate()); assertEquals(today.toString(), result.getToDate());
        assertEquals(14, result.getUserRegistrationsDaily().size());
        assertEquals(5, result.getUserRegistrationsDaily().stream().mapToLong(point -> point.getCount()).sum());
        assertEquals(0, result.getUserRegistrationsDaily().get(1).getCount());
        Map<String, Long> expected = new LinkedHashMap<>();
        for (int i = 0; i < 14; i++) {
            LocalDate day = start.plusDays(i);
            String key = String.format("%d-W%02d", day.get(WeekFields.ISO.weekBasedYear()), day.get(WeekFields.ISO.weekOfWeekBasedYear()));
            expected.putIfAbsent(key, 0L);
        }
        expected.compute(String.format("%d-W%02d", start.get(WeekFields.ISO.weekBasedYear()), start.get(WeekFields.ISO.weekOfWeekBasedYear())), (key, value) -> value + 4);
        expected.compute(String.format("%d-W%02d", today.get(WeekFields.ISO.weekBasedYear()), today.get(WeekFields.ISO.weekOfWeekBasedYear())), (key, value) -> value + 5);
        assertEquals(new ArrayList<>(expected.keySet()), result.getCommunityPostsWeekly().stream().map(point -> point.getLabel()).toList());
        assertEquals(new ArrayList<>(expected.values()), result.getCommunityPostsWeekly().stream().map(point -> point.getCount()).toList());
        assertEquals("Museum", result.getTopPlaces().getFirst().getName());
        assertEquals(6, result.getTopPlaces().getFirst().getItineraryCount());
        assertEquals("", result.getTopPlaces().getLast().getName());
        verify(users).setParameter("start", start.atStartOfDay());
        verify(posts).setParameter("end", today.atTime(LocalTime.MAX));
        verify(places).setMaxResults(5);
        var page = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(audit).findByOrderByCreatedAtDescLogIdDesc(page.capture());
        assertEquals(8, page.getValue().getPageSize());
    }
}
