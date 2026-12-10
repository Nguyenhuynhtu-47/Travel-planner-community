package Travel_Planner.Travel_Planner.unit.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.RoutingProvider;
import Travel_Planner.Travel_Planner.service.impl.RouteServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RouteServiceTest {
    private ItineraryRepository trips;
    private ItineraryDayRepository days;
    private ActivityRepository activities;
    private RoutingProvider provider;
    private MapProperties properties;
    private RouteServiceImpl service;
    private Itinerary trip;
    private Activity first;
    private Activity second;

    @BeforeEach void setUp() {
        trips = mock(ItineraryRepository.class);
        days = mock(ItineraryDayRepository.class);
        activities = mock(ActivityRepository.class);
        provider = mock(RoutingProvider.class);
        properties = new MapProperties();
        service = new RouteServiceImpl(trips, days, activities, provider, properties);
        trip = Itinerary.builder().itineraryId(10).status(ItineraryStatus.ACTIVE).visibility(Visibility.PUBLIC)
                .user(User.builder().userId(1).username("owner").status(UserStatus.ACTIVE).build()).build();
        when(trips.findByIdWithUser(10)).thenReturn(Optional.of(trip));
        when(days.findByDayIdAndItinerary_ItineraryId(20, 10)).thenReturn(Optional.of(
                ItineraryDay.builder().dayId(20).itinerary(trip).build()));
        first = Activity.builder().activityId(1).name("First").displayOrder(1)
                .latitude(new BigDecimal("21.028")).longitude(new BigDecimal("105.852")).build();
        second = Activity.builder().activityId(2).name("Second").displayOrder(2)
                .latitude(new BigDecimal("21.03")).longitude(new BigDecimal("105.85")).build();
    }

    private void twoStops() {
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first, second));
    }

    private CachedRouteResult road() {
        return new CachedRouteResult("ACTUAL_ROAD", "OPEN_ROUTE_SERVICE", 500.0, 300.0, 100.0,
                List.of(List.of(105.852, 21.028), List.of(105.85, 21.03)));
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" "})
    void missingPrincipalNeverReadsItineraryOrCallsProvider(String username) {
        assertThrows(UnauthorizedException.class, () -> service.calculateDayRoute(10, 20, "driving", username));
        verifyNoInteractions(provider);
        verify(trips, never()).findByIdWithUser(any());
    }

    @Test void nullIdsAndUnsupportedModesAreRejectedBeforeProviderAccess() {
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(null, 20, "driving", "owner"));
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, null, "driving", "owner"));
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "bicycling", "owner"));
        verifyNoInteractions(provider);
    }

    @ParameterizedTest @ValueSource(strings = {"driving", "WALKING", "motorcycle"})
    void providerReceivesNormalizedTravelModeAndSnapshotCoordinates(String mode) {
        twoStops();
        when(provider.calculateRoute(eq(mode.toLowerCase()), anyList())).thenReturn(road());
        var response = service.calculateDayRoute(10, 20, mode, "owner");
        assertEquals("SUCCESS", response.getStatus());
        assertEquals(mode.toLowerCase(), response.getMode());
        assertEquals(500.0, response.getTotalDistanceMeters());
        assertEquals(road().geometryCoordinates(), response.getGeometryCoordinates());
        verify(provider).calculateRoute(mode.toLowerCase(), List.of(
                new WaypointCoordinate(21.028, 105.852), new WaypointCoordinate(21.03, 105.85)));
    }

    @Test void cachedGeometryKeepsCurrentNamesAndStillRechecksAuthorization() {
        twoStops();
        when(provider.calculateRoute(eq("driving"), anyList())).thenReturn(road());
        assertEquals("First", service.calculateDayRoute(10, 20, null, "owner").getWaypoints().get(0).getName());
        first.setName("Renamed");
        var cached = service.calculateDayRoute(10, 20, "driving", "owner");
        assertEquals("Renamed", cached.getWaypoints().get(0).getName());
        assertEquals(500.0, cached.getTotalDistanceMeters());
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.calculateDayRoute(10, 20, "driving", "visitor"));
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"));
        verify(provider, times(1)).calculateRoute(anyString(), anyList());
    }

    @Test void foreignDayIsRejectedBeforeLookingUpActivitiesOrCache() {
        when(days.findByDayIdAndItinerary_ItineraryId(20, 10)).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"));
        verifyNoInteractions(activities, provider);
    }

    @Test void invalidCoordinatesAreExcludedAndOneStopDoesNotInventDistance() {
        second.setLatitude(new BigDecimal("91"));
        var missingLongitude = Activity.builder().activityId(3).latitude(BigDecimal.ZERO).build();
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20))
                .thenReturn(List.of(first, second, missingLongitude));
        var result = service.calculateDayRoute(10, 20, "walking", "owner");
        assertEquals("INSUFFICIENT_WAYPOINTS", result.getStatus());
        assertEquals(1, result.getWaypoints().size());
        assertNull(result.getTotalDistanceMeters());
        assertNull(result.getDirectDistanceMeters());
        assertNull(result.getTotalDurationSeconds());
        assertTrue(result.getGeometryCoordinates().isEmpty());
        verifyNoInteractions(provider);
    }

    @Test void waypointLimitRejectsExcessStops() {
        twoStops();
        properties.getRouting().setMaxWaypoints(1);
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"));
        verifyNoInteractions(provider);
    }

    @Test void providerFailureReturnsOnlyIndicativeDistanceAndIsNeverCached() {
        twoStops();
        when(provider.calculateRoute(anyString(), anyList())).thenThrow(new IllegalStateException("unavailable"));
        var fallback = service.calculateDayRoute(10, 20, "driving", "owner");
        assertEquals("FALLBACK", fallback.getStatus());
        assertEquals("ESTIMATED_INDICATIVE", fallback.getRouteType());
        assertNull(fallback.getTotalDistanceMeters());
        assertNull(fallback.getTotalDurationSeconds());
        assertTrue(fallback.getDirectDistanceMeters() > 0);
        assertTrue(fallback.getGeometryCoordinates().isEmpty());
        assertEquals(0, service.getRouteCache().estimatedSize());
        doReturn(road()).when(provider).calculateRoute(anyString(), anyList());
        assertEquals("SUCCESS", service.calculateDayRoute(10, 20, "driving", "owner").getStatus());
        verify(provider, times(2)).calculateRoute(anyString(), anyList());
    }

    @Test void absentProviderResultFallsBackAndInvalidWaypointLimitUsesDefault() {
        twoStops();
        properties.getRouting().setMaxWaypoints(0);
        assertEquals("FALLBACK", service.calculateDayRoute(10, 20, "driving", "owner").getStatus());
        assertEquals(0, service.getRouteCache().estimatedSize());
    }

    @Test
    void testCacheKeyDeterminism() {
            WaypointCoordinate p1 = new WaypointCoordinate(11.94041, 108.43856);
            WaypointCoordinate p2 = new WaypointCoordinate(11.94212, 108.43542);

            String keyForward = RouteServiceImpl.buildRouteCacheKey("driving", List.of(p1, p2));
            String keyReverse = RouteServiceImpl.buildRouteCacheKey("driving", List.of(p2, p1));
            String keyWalking = RouteServiceImpl.buildRouteCacheKey("walking", List.of(p1, p2));

            assertNotEquals(keyForward, keyReverse, "Reversing waypoint order must change cache key");
            assertNotEquals(keyForward, keyWalking, "Changing mode must change cache key");
            assertTrue(keyForward.startsWith("route:v1:ors:driving-car:"));
            assertTrue(keyWalking.startsWith("route:v1:ors:foot-walking:"));
            }
}
