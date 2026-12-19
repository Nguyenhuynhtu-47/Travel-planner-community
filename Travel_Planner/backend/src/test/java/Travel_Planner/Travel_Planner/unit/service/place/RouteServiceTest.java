package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.RoutingProvider;
import Travel_Planner.Travel_Planner.service.impl.RouteServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** BR-tính tuyến đường ngày — RouteServiceImpl: chặn đầu vào trước provider, tính/cache/fallback và tính tất định của cache key. */
class RouteServiceTest {
    private ItineraryRepository trips;
    private ItineraryDayRepository days;
    private ActivityRepository activities;
    private RoutingProvider provider;
    private MapProperties properties;
    private Itinerary trip;
    private Activity first;
    private Activity second;

    @BeforeEach
    void setUp() {
        trips = mock(ItineraryRepository.class);
        days = mock(ItineraryDayRepository.class);
        activities = mock(ActivityRepository.class);
        provider = mock(RoutingProvider.class);
        properties = new MapProperties();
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

    /** Service mới cho từng kịch bản để cache Caffeine không rò rỉ giữa các bước. */
    private RouteServiceImpl newService() {
        return new RouteServiceImpl(trips, days, activities, provider, properties);
    }

    private void twoStops() {
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first, second));
    }

    private CachedRouteResult road() {
        return new CachedRouteResult("ACTUAL_ROAD", "OPEN_ROUTE_SERVICE", 500.0, 300.0, 100.0,
                List.of(List.of(105.852, 21.028), List.of(105.85, 21.03)));
    }

    @Test
    @DisplayName("TC-UNIT-PL-60: Chặn trước provider — principal thiếu, id null, mode lạ, day lạc lịch trình, vượt maxWaypoints: trả 401/400 và không đụng repository hoạt động hay provider")
    void invalidPrincipalInputDayOrWaypointLimitNeverReachesProvider() {
        RouteServiceImpl service = newService();

        // Bước 1: thiếu principal -> 401, không đọc lịch trình, không gọi provider
        for (String username : new String[]{null, "", " "}) {
            assertThrows(UnauthorizedException.class, () -> service.calculateDayRoute(10, 20, "driving", username),
                    "TC-UNIT-PL-60 bước 1: principal '" + username + "' phải bị 401");
            verifyNoInteractions(provider);
            verify(trips, never()).findByIdWithUser(any());
        }

        // Bước 2: id null và mode không hỗ trợ -> 400 trước khi chạm provider
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(null, 20, "driving", "owner"),
                "TC-UNIT-PL-60 bước 2: itineraryId null phải 400");
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, null, "driving", "owner"),
                "TC-UNIT-PL-60 bước 2: dayId null phải 400");
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "bicycling", "owner"),
                "TC-UNIT-PL-60 bước 2: mode bicycling phải 400");
        verifyNoInteractions(provider);

        // Bước 3: vượt maxWaypoints -> 400, provider không được gọi
        twoStops();
        properties.getRouting().setMaxWaypoints(1);
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"),
                "TC-UNIT-PL-60 bước 3: hai điểm dừng vượt maxWaypoints=1 phải 400");
        verifyNoInteractions(provider);
        properties.getRouting().setMaxWaypoints(50);

        // Bước 4: day không thuộc lịch trình -> 400 trước cả truy vấn activity lẫn cache
        clearInvocations(activities);
        when(days.findByDayIdAndItinerary_ItineraryId(20, 10)).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"),
                "TC-UNIT-PL-60 bước 4: day lạc lịch trình phải 400");
        verifyNoInteractions(activities, provider);
    }

    @Test
    @DisplayName("TC-UNIT-PL-61: Tính tuyến hợp lệ — mode driving/walking/motorcycle: truyền mode đã chuẩn hóa và tọa độ snapshot; tọa độ lỗi bị loại; provider lỗi → FALLBACK không cache; maxWaypoints=0 dùng mặc định")
    void validCalculationModeNormalisationWaypointFilteringAndFallback() {
        // Bước 1: mỗi mode đi được chuẩn hóa chữ thường và truyền đúng cặp waypoint snapshot
        for (String mode : new String[]{"driving", "WALKING", "motorcycle"}) {
            RouteServiceImpl service = newService();
            twoStops();
            when(provider.calculateRoute(eq(mode.toLowerCase()), anyList())).thenReturn(road());
            clearInvocations(provider);

            var response = service.calculateDayRoute(10, 20, mode, "owner");
            assertEquals("SUCCESS", response.getStatus(), "TC-UNIT-PL-61 bước 1: mode " + mode);
            assertEquals(mode.toLowerCase(), response.getMode());
            assertEquals(500.0, response.getTotalDistanceMeters());
            assertEquals(road().geometryCoordinates(), response.getGeometryCoordinates());
            verify(provider).calculateRoute(mode.toLowerCase(), List.of(
                    new WaypointCoordinate(21.028, 105.852), new WaypointCoordinate(21.03, 105.85)));
        }

        // Bước 2: chỉ một điểm dừng hợp lệ -> INSUFFICIENT_WAYPOINTS, không bịa khoảng cách, không gọi provider
        clearInvocations(provider);
        second.setLatitude(new BigDecimal("91"));
        var missingLongitude = Activity.builder().activityId(3).latitude(BigDecimal.ZERO).build();
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20))
                .thenReturn(List.of(first, second, missingLongitude));
        RouteServiceImpl filteringService = newService();

        var filtered = filteringService.calculateDayRoute(10, 20, "walking", "owner");
        assertEquals("INSUFFICIENT_WAYPOINTS", filtered.getStatus(),
                "TC-UNIT-PL-61 bước 2: tọa độ lỗi phải bị loại khỏi waypoint");
        assertEquals(1, filtered.getWaypoints().size());
        assertNull(filtered.getTotalDistanceMeters());
        assertNull(filtered.getDirectDistanceMeters());
        assertNull(filtered.getTotalDurationSeconds());
        assertTrue(filtered.getGeometryCoordinates().isEmpty());
        verifyNoInteractions(provider);
        second.setLatitude(new BigDecimal("21.03"));

        // Bước 3: provider ném lỗi -> FALLBACK chỉ có khoảng cách chỉ dẫn, không ghi cache; lần kế tiếp thành công thì cache có
        twoStops();
        when(provider.calculateRoute(anyString(), anyList())).thenThrow(new IllegalStateException("unavailable"));
        clearInvocations(provider);
        RouteServiceImpl fallbackService = newService();

        var fallback = fallbackService.calculateDayRoute(10, 20, "driving", "owner");
        assertEquals("FALLBACK", fallback.getStatus(), "TC-UNIT-PL-61 bước 3: provider lỗi phải rơi về Haversine");
        assertEquals("ESTIMATED_INDICATIVE", fallback.getRouteType());
        assertNull(fallback.getTotalDistanceMeters());
        assertNull(fallback.getTotalDurationSeconds());
        assertTrue(fallback.getDirectDistanceMeters() > 0);
        assertTrue(fallback.getGeometryCoordinates().isEmpty());
        assertEquals(0, fallbackService.getRouteCache().estimatedSize(), "Kết quả fallback không được cache");

        doReturn(road()).when(provider).calculateRoute(anyString(), anyList());
        assertEquals("SUCCESS", fallbackService.calculateDayRoute(10, 20, "driving", "owner").getStatus(),
                "TC-UNIT-PL-61 bước 3: lần tính lại khi provider hồi phục phải thành công");
        verify(provider, times(2)).calculateRoute(anyString(), anyList());

        // Bước 4: maxWaypoints=0 (cấu hình lệch) dùng giá trị mặc định; provider không trả kết quả -> FALLBACK, cache vẫn rỗng
        when(provider.calculateRoute(anyString(), anyList())).thenReturn(null);
        clearInvocations(provider);
        properties.getRouting().setMaxWaypoints(0);
        RouteServiceImpl invalidLimitService = newService();

        assertEquals("FALLBACK", invalidLimitService.calculateDayRoute(10, 20, "driving", "owner").getStatus(),
                "TC-UNIT-PL-61 bước 4: provider không trả kết quả phải FALLBACK");
        assertEquals(0, invalidLimitService.getRouteCache().estimatedSize(),
                "TC-UNIT-PL-61 bước 4: FALLBACK không bao giờ được cache");
        properties.getRouting().setMaxWaypoints(50);
    }

    @Test
    @DisplayName("TC-UNIT-PL-62: Cache geometry động — tên activity đổi: waypoint lấy tên mới trên nền geometry cache; lịch trình PRIVATE/DELETED vẫn bị chặn trước cache")
    void cachedGeometryKeepsCurrentNamesAndStillRechecksAuthorization() {
        RouteServiceImpl service = newService();
        twoStops();
        when(provider.calculateRoute(eq("driving"), anyList())).thenReturn(road());

        // Bước 1: mode null mặc định driving, tên hiển thị tại thời điểm tính
        assertEquals("First", service.calculateDayRoute(10, 20, null, "owner").getWaypoints().get(0).getName(),
                "TC-UNIT-PL-62 bước 1");

        // Bước 2: đổi tên activity -> lần sau đọc tên mới dù geometry đến từ cache
        first.setName("Renamed");
        var cached = service.calculateDayRoute(10, 20, "driving", "owner");
        assertEquals("Renamed", cached.getWaypoints().get(0).getName(),
                "TC-UNIT-PL-62 bước 2: tên waypoint phải luôn là bản mới nhất");
        assertEquals(500.0, cached.getTotalDistanceMeters());

        // Bước 3: chuyển lịch trình sang PRIVATE -> người ngoài 404, kể cả khi kết quả đã cache
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.calculateDayRoute(10, 20, "driving", "visitor"),
                "TC-UNIT-PL-62 bước 3: khách không được đọc lịch trình riêng tư");

        // Bước 4: lịch trình DELETED -> chủ sở hữu cũng 404; provider đúng một lần nhờ cache
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class, () -> service.calculateDayRoute(10, 20, "driving", "owner"),
                "TC-UNIT-PL-62 bước 4: lịch trình đã xóa phải 404");
        verify(provider, times(1)).calculateRoute(anyString(), anyList());
    }

    @Test
    @DisplayName("TC-UNIT-PL-63: buildRouteCacheKey — cùng cặp điểm: đảo thứ tự hoặc đổi mode → key khác; prefix theo profile ORS chuẩn hóa")
    void buildRouteCacheKeyIsDeterministicPerOrderAndMode() {
        WaypointCoordinate p1 = new WaypointCoordinate(11.94041, 108.43856);
        WaypointCoordinate p2 = new WaypointCoordinate(11.94212, 108.43542);

        // Bước 1: thứ tự điểm dừng ảnh hưởng key
        String keyForward = RouteServiceImpl.buildRouteCacheKey("driving", List.of(p1, p2));
        String keyReverse = RouteServiceImpl.buildRouteCacheKey("driving", List.of(p2, p1));
        assertNotEquals(keyForward, keyReverse, "TC-UNIT-PL-63 bước 1: đảo thứ tự waypoint phải đổi cache key");

        // Bước 2: mode ảnh hưởng key và prefix phản ánh profile ORS
        String keyWalking = RouteServiceImpl.buildRouteCacheKey("walking", List.of(p1, p2));
        assertNotEquals(keyForward, keyWalking, "TC-UNIT-PL-63 bước 2: đổi mode phải đổi cache key");
        assertTrue(keyForward.startsWith("route:v1:ors:driving-car:"));
        assertTrue(keyWalking.startsWith("route:v1:ors:foot-walking:"));
    }
}
