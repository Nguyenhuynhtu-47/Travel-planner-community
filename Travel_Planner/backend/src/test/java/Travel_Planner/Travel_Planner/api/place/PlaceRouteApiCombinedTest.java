package Travel_Planner.Travel_Planner.api.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.dto.request.CreatePlaceRequest;
import Travel_Planner.Travel_Planner.dto.request.ResolvePlaceRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdatePlaceRequest;
import Travel_Planner.Travel_Planner.dto.response.RouteResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.RoutingProviderException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.PlaceProviderMappingRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.RoutingProvider;
import Travel_Planner.Travel_Planner.service.impl.RouteServiceImpl;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import Travel_Planner.Travel_Planner.support.fixtures.ItineraryCategoryFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class PlaceControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private PlaceProviderMappingRepository mappingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private User adminUser;
    private User regularUser;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        cleanUp();

        adminUser = userRepository.save(User.builder()
                .username("admin_place_" + System.currentTimeMillis())
                .email("admin_place_" + System.currentTimeMillis() + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Admin Place User")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        regularUser = userRepository.save(User.builder()
                .username("user_place_" + System.currentTimeMillis())
                .email("user_place_" + System.currentTimeMillis() + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Regular Place User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        adminToken = "Bearer " + jwtTokenProvider.generateToken(adminUser);
        userToken = "Bearer " + jwtTokenProvider.generateToken(regularUser);
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    private void cleanUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

@Test
    @DisplayName("TC-API-PL-27: [checkpoint matrix] gom API-PL-27,API-PL-28 (setUp re-seed giữa cac buoc)")
    void merged_API_PL_27() throws Exception {
        step("TC-API-PL-27 buoc 1", () -> {
            setUp();
        placeRepository.save(Place.builder()
                .name("Chùa Một Cột")
                .normalizedName("chua mot cot")
                .address("Ba Đình, Hà Nội")
                .latitude(new BigDecimal("21.0358000"))
                .longitude(new BigDecimal("105.8335000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build());

        mockMvc.perform(get("/api/places")
                        .param("keyword", "Chùa")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name", is("Chùa Một Cột")));
        });
        step("TC-API-PL-28 buoc 2", () -> {
            setUp();
        Place active = placeRepository.save(Place.builder()
                .name("Hồ Gươm")
                .normalizedName("ho guom")
                .address("Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0285000"))
                .longitude(new BigDecimal("105.8542000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build());

        Place hidden = placeRepository.save(Place.builder()
                .name("Khu Vực Đang Đóng Cửa")
                .normalizedName("khu vuc dang dong cua")
                .address("Hà Nội")
                .latitude(new BigDecimal("21.0300000"))
                .longitude(new BigDecimal("105.8500000"))
                .category(PlaceCategory.OTHER)
                .status(PlaceStatus.HIDDEN)
                .build());

        mockMvc.perform(get("/api/places/" + active.getPlaceId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Hồ Gươm")));

        mockMvc.perform(get("/api/places/" + hidden.getPlaceId()))
                .andExpect(status().isNotFound());
        });
    }


    

    

    @Test
    @DisplayName("TC-API-PL-29: [checkpoint matrix] gom API-PL-29,API-PL-30,API-PL-31 (setUp re-seed giữa cac buoc)")
    void merged_API_PL_29() throws Exception {
        step("TC-API-PL-29 buoc 1", () -> {
            setUp();
        CreatePlaceRequest request = CreatePlaceRequest.builder()
                .name("Quán Phở Thìn Lò Đúc")
                .address("13 Lò Đúc, Hai Bà Trưng, Hà Nội")
                .latitude(new BigDecimal("21.0186000"))
                .longitude(new BigDecimal("105.8567000"))
                .category(PlaceCategory.RESTAURANT)
                .build();

        // 1. Regular user gets 403 Forbidden
        mockMvc.perform(post("/api/admin/places")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        // 2. Admin gets 201 Created
        mockMvc.perform(post("/api/admin/places")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.placeId", notNullValue()))
                .andExpect(jsonPath("$.name", is("Quán Phở Thìn Lò Đúc")))
                .andExpect(jsonPath("$.category", is("RESTAURANT")));
        });
        step("TC-API-PL-30 buoc 2", () -> {
            setUp();
        Place place = placeRepository.save(Place.builder()
                .name("Tên Cũ")
                .normalizedName("ten cu")
                .address("Địa Chỉ Cũ")
                .latitude(new BigDecimal("21.0000000"))
                .longitude(new BigDecimal("105.0000000"))
                .category(PlaceCategory.OTHER)
                .status(PlaceStatus.ACTIVE)
                .build());

        UpdatePlaceRequest request = UpdatePlaceRequest.builder()
                .name("Tên Mới")
                .address("Địa Chỉ Mới")
                .latitude(new BigDecimal("21.0100000"))
                .longitude(new BigDecimal("105.0100000"))
                .category(PlaceCategory.CAFE)
                .status(PlaceStatus.ACTIVE)
                .build();

        mockMvc.perform(put("/api/admin/places/" + place.getPlaceId())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Tên Mới")))
                .andExpect(jsonPath("$.category", is("CAFE")));
        });
        step("TC-API-PL-31 buoc 3", () -> {
            setUp();
        Place place = placeRepository.save(Place.builder()
                .name("Địa Điểm Chuẩn Bị Ẩn")
                .normalizedName("dia diem chuan bi an")
                .address("Hà Nội")
                .latitude(new BigDecimal("21.0000000"))
                .longitude(new BigDecimal("105.0000000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build());

        mockMvc.perform(delete("/api/admin/places/" + place.getPlaceId())
                        .header("Authorization", adminToken))
                .andExpect(status().isNoContent());

        Place reloaded = placeRepository.findById(place.getPlaceId()).orElseThrow();
        assertEquals(PlaceStatus.HIDDEN, reloaded.getStatus());
        });
    }


    @Test
    @DisplayName("TC-API-PL-32: Admin list GET /api/admin/places can list and filter places by status including HIDDEN")
    void testAdminGetPlacesFilter() throws Exception {
        placeRepository.save(Place.builder()
                .name("Nơi Đã Ẩn")
                .normalizedName("noi da an")
                .address("Hà Nội")
                .latitude(new BigDecimal("21.0000000"))
                .longitude(new BigDecimal("105.0000000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.HIDDEN)
                .build());

        mockMvc.perform(get("/api/admin/places")
                        .header("Authorization", adminToken)
                        .param("status", "HIDDEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].status", is("HIDDEN")));
    }

    

    @Test
    @DisplayName("TC-API-PL-33: [checkpoint matrix] gom API-PL-33,API-PL-34 (setUp re-seed giữa cac buoc)")
    void merged_API_PL_33() throws Exception {
        step("TC-API-PL-33 buoc 1", () -> {
            setUp();
        ResolvePlaceRequest request = ResolvePlaceRequest.builder()
                .provider("LOCATION_IQ")
                .providerPlaceId("iq_123456")
                .name("Quán Cà Phê Mới Lạ")
                .address("123 Đường ABC, Hà Nội")
                .latitude(new BigDecimal("21.0300000"))
                .longitude(new BigDecimal("105.8500000"))
                .category("CAFE")
                .build();

        mockMvc.perform(post("/api/places/resolve")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId", notNullValue()))
                .andExpect(jsonPath("$.name", is("Quán Cà Phê Mới Lạ")))
                .andExpect(jsonPath("$.category", is("CAFE")));
        });
        step("TC-API-PL-34 buoc 2", () -> {
            setUp();
        ResolvePlaceRequest request = ResolvePlaceRequest.builder()
                .provider("LOCATION_IQ")
                .providerPlaceId("iq_unique_999")
                .name("Điểm Du Lịch Nổi Tiếng")
                .address("Hà Nội")
                .latitude(new BigDecimal("21.0500000"))
                .longitude(new BigDecimal("105.8200000"))
                .category("ATTRACTION")
                .build();

        // Call first time
        mockMvc.perform(post("/api/places/resolve")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId", notNullValue()));

        long countAfterFirst = placeRepository.count();

        // Call second time with same provider + providerPlaceId
        mockMvc.perform(post("/api/places/resolve")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId", notNullValue()));

        long countAfterSecond = placeRepository.count();
        assertEquals(countAfterFirst, countAfterSecond, "Place count must not increase on duplicate resolve");
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class RouteServiceApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Autowired
    private ItineraryDayRepository itineraryDayRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private MapProperties mapProperties;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User ownerUser;
    private User otherUser;
    private String ownerToken;
    private String otherToken;

    @Autowired
    private ItineraryCategoryRepository itineraryCategoryRepository;

    private ItineraryCategory itineraryCategory;
    private Itinerary publicItinerary;
    private ItineraryDay day1;
    private ItineraryDay day2;

    private Place catalogPlace;
    private Activity act1;
    private Activity act2;
    private Activity act3NoLoc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        TestDatabaseCleaner.clean(jdbcTemplate);
        ItineraryCategoryFixtures.ensureDefaultCategories(itineraryCategoryRepository);
        itineraryCategory = itineraryCategoryRepository.findByNameIgnoreCase("Nghỉ dưỡng").orElseThrow();

        ownerUser = userRepository.save(User.builder()
                .username("route_owner")
                .password(passwordEncoder.encode("Password123!"))
                .email("route_owner@example.com")
                .fullName("Chủ Lịch Trình")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        otherUser = userRepository.save(User.builder()
                .username("route_other")
                .password(passwordEncoder.encode("Password123!"))
                .email("route_other@example.com")
                .fullName("Người Dùng Khác")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        ownerToken = "Bearer " + jwtTokenProvider.generateToken(ownerUser);
        otherToken = "Bearer " + jwtTokenProvider.generateToken(otherUser);

        catalogPlace = placeRepository.save(Place.builder()
                .name("Hồ Xuân Hương")
                .address("Trung tâm Đà Lạt")
                .category(PlaceCategory.ATTRACTION)
                .latitude(new BigDecimal("11.9404100"))
                .longitude(new BigDecimal("108.4385600"))
                .status(PlaceStatus.ACTIVE)
                .build());

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .category(itineraryCategory)
                .user(ownerUser)
                .title("Khám Phá Đà Lạt")
                .location("Đà Lạt")
                .totalDays(2)
                .budget(new BigDecimal("2000000"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .build());

        day1 = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(1)
                .title("Ngày 1: Check-in")
                .build());

        day2 = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(2)
                .title("Ngày 2: Nghỉ ngơi")
                .build());

        // Stop 1: Catalog Place (with snapshot coordinates)
        act1 = activityRepository.save(Activity.builder()
                .itineraryDay(day1)
                .place(catalogPlace)
                .locationName(catalogPlace.getName())
                .locationAddress(catalogPlace.getAddress())
                .latitude(catalogPlace.getLatitude())
                .longitude(catalogPlace.getLongitude())
                .locationProvider("PLACE_CATALOG")
                .name("Dạo Hồ Xuân Hương")
                .displayOrder(1)
                .startTime(LocalTime.of(8, 0))
                .endTime(LocalTime.of(9, 30))
                .cost(BigDecimal.ZERO)
                .build());

        // Stop 2: Custom Location
        act2 = activityRepository.save(Activity.builder()
                .itineraryDay(day1)
                .name("Ăn trưa Quán Nướng Chu")
                .locationName("Quán Nướng Chu")
                .locationAddress("Phạm Ngũ Lão, Đà Lạt")
                .latitude(new BigDecimal("11.9421230"))
                .longitude(new BigDecimal("108.4354210"))
                .displayOrder(2)
                .startTime(LocalTime.of(11, 30))
                .endTime(LocalTime.of(13, 0))
                .cost(new BigDecimal("350000"))
                .build());

        // Stop 3: No Location (should be excluded from route calculation)
        act3NoLoc = activityRepository.save(Activity.builder()
                .itineraryDay(day1)
                .name("Nghỉ ngơi tại khách sạn")
                .displayOrder(3)
                .startTime(LocalTime.of(13, 30))
                .endTime(LocalTime.of(15, 0))
                .cost(BigDecimal.ZERO)
                .build());
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Nested
    @DisplayName("Waypoint Extraction & Insufficient Waypoints")
    class WaypointExtractionTests {

        @Test
        @DisplayName("TC-API-PL-35: Extracts only activities with valid coordinates in display order")
        void testExtractsValidCoordinatesInDisplayOrder() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenReturn(new CachedRouteResult(
                            "ACTUAL_ROAD",
                            "OPEN_ROUTE_SERVICE",
                            1200.0,
                            1100.0,
                            300.0,
                            List.of(List.of(108.43856, 11.94041), List.of(108.43542, 11.94212))
                    ));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            RouteResponse response = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );

            assertNotNull(response);
            assertEquals("SUCCESS", response.getStatus());
            assertEquals("ACTUAL_ROAD", response.getRouteType());
            assertEquals(2, response.getWaypoints().size());

            // Preserves display order: act1 (order 1), then act2 (order 2)
            assertEquals("Dạo Hồ Xuân Hương", response.getWaypoints().get(0).getName());
            assertEquals(1, response.getWaypoints().get(0).getDisplayOrder());
            assertEquals("Ăn trưa Quán Nướng Chu", response.getWaypoints().get(1).getName());
            assertEquals(2, response.getWaypoints().get(1).getDisplayOrder());

            // Excluded act3NoLoc
            assertFalse(response.getWaypoints().stream().anyMatch(w -> w.getName().contains("Nghỉ ngơi")));
        }

        @Test
        @DisplayName("TC-API-PL-36: Routing succeeds using activity snapshot coordinates even if linked place is HIDDEN or deleted")
        void testRoutingSucceedsWhenPlaceIsHidden() {
            catalogPlace.setStatus(PlaceStatus.HIDDEN);
            placeRepository.save(catalogPlace);

            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenReturn(new CachedRouteResult(
                            "ACTUAL_ROAD",
                            "OPEN_ROUTE_SERVICE",
                            2500.0,
                            2400.0,
                            480.0,
                            List.of(List.of(108.43856, 11.94041), List.of(108.43542, 11.94212))
                    ));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            RouteResponse response = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );

            assertNotNull(response);
            assertEquals("SUCCESS", response.getStatus());
            assertEquals(2, response.getWaypoints().size());
            assertEquals(act1.getLatitude(), response.getWaypoints().get(0).getLatitude());
            assertEquals(act1.getLongitude(), response.getWaypoints().get(0).getLongitude());
        }

        @Test
        @DisplayName("TC-API-PL-37: Returns INSUFFICIENT_WAYPOINTS when day has 0 or 1 located stops")
        void testInsufficientWaypoints() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            // Day 2 has 0 activities
            RouteResponse responseDay2 = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day2.getDayId(), "driving", ownerUser.getUsername()
            );

            assertEquals("INSUFFICIENT_WAYPOINTS", responseDay2.getStatus());
            assertEquals("NONE", responseDay2.getRouteType());
            assertNull(responseDay2.getTotalDistanceMeters());
            assertNull(responseDay2.getTotalDurationSeconds());
            assertNull(responseDay2.getDirectDistanceMeters(), "directDistanceMeters must be null when waypoints are insufficient");
            assertTrue(responseDay2.getWaypoints().isEmpty());
            assertTrue(responseDay2.getGeometryCoordinates().isEmpty());

            verifyNoInteractions(mockProvider);
        }
    }

    @Nested
    @DisplayName("Caffeine Route Caching & SHA-256 Key Determinism")
    class CachingTests {

        @Test
        @DisplayName("TC-API-PL-38: Cache hit returns cached road geometry without calling routing provider second time")
        void testCacheHitAvoidsDuplicateProviderCall() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenReturn(new CachedRouteResult(
                            "ACTUAL_ROAD",
                            "OPEN_ROUTE_SERVICE",
                            2500.0,
                            2200.0,
                            450.0,
                            List.of(List.of(108.43856, 11.94041), List.of(108.43542, 11.94212))
                    ));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            // First call: MISS -> calls mockProvider
            RouteResponse res1 = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );
            assertEquals("SUCCESS", res1.getStatus());
            assertEquals(2500.0, res1.getTotalDistanceMeters());
            verify(mockProvider, times(1)).calculateRoute(eq("driving"), anyList());

            // Second call: HIT -> returns cached result without calling mockProvider again
            RouteResponse res2 = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );
            assertEquals("SUCCESS", res2.getStatus());
            assertEquals(2500.0, res2.getTotalDistanceMeters());
            verify(mockProvider, times(1)).calculateRoute(eq("driving"), anyList());
        }



        @Test
        @DisplayName("TC-API-PL-39: Dynamic assembly: Renaming activity updates name in response while reusing cached road geometry")
        void testDynamicAssemblyStaleNameImmunity() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenReturn(new CachedRouteResult(
                            "ACTUAL_ROAD",
                            "OPEN_ROUTE_SERVICE",
                            2500.0,
                            2200.0,
                            450.0,
                            List.of(List.of(108.43856, 11.94041), List.of(108.43542, 11.94212))
                    ));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            // First call
            RouteResponse res1 = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );
            assertEquals("Dạo Hồ Xuân Hương", res1.getWaypoints().get(0).getName());

            // User updates activity name in database
            act1.setName("Đi dạo quanh Hồ Xuân Hương buổi sáng");
            activityRepository.save(act1);

            // Second call: Cache HIT on coordinates, but dynamic assembly joins the updated activity name!
            RouteResponse res2 = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );
            assertEquals("Đi dạo quanh Hồ Xuân Hương buổi sáng", res2.getWaypoints().get(0).getName());
            assertEquals(2500.0, res2.getTotalDistanceMeters());
            verify(mockProvider, times(1)).calculateRoute(eq("driving"), anyList());
        }

        @Test
        @DisplayName("TC-API-PL-40: Cache hit still enforces authorization, soft-delete, and day integrity before cache access")
        void testCacheHitStillEnforcesAuthorizationAndIntegrity() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenReturn(new CachedRouteResult(
                            "ACTUAL_ROAD",
                            "OPEN_ROUTE_SERVICE",
                            2500.0,
                            2200.0,
                            450.0,
                            List.of(List.of(108.43856, 11.94041), List.of(108.43542, 11.94212))
                    ));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            // 1. Initial warm up: populates the cache
            RouteResponse warmUp = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );
            assertEquals("SUCCESS", warmUp.getStatus());
            assertEquals(1, service.getRouteCache().estimatedSize());

            // 2. Private itinerary created by ownerUser with same coordinates
            Itinerary privateItinerary = itineraryRepository.save(Itinerary.builder()
                    .category(itineraryCategory)
                    .user(ownerUser)
                    .title("Lịch trình riêng tư")
                    .location("Đà Lạt")
                    .totalDays(1)
                    .budget(new BigDecimal("1000000"))
                    .visibility(Visibility.PRIVATE)
                    .status(ItineraryStatus.ACTIVE)
                    .build());

            ItineraryDay privateDay = itineraryDayRepository.save(ItineraryDay.builder()
                    .itinerary(privateItinerary)
                    .dayNumber(1)
                    .title("Ngày 1 riêng tư")
                    .build());

            // Add activities with same coordinates to target the identical cache key
            activityRepository.save(Activity.builder()
                    .itineraryDay(privateDay)
                    .name("Điểm 1")
                    .place(catalogPlace)
                    .locationName(catalogPlace.getName())
                    .latitude(catalogPlace.getLatitude())
                    .longitude(catalogPlace.getLongitude())
                    .displayOrder(1)
                    .build());
            activityRepository.save(Activity.builder()
                    .itineraryDay(privateDay)
                    .name("Điểm 2")
                    .latitude(new BigDecimal("11.94212"))
                    .longitude(new BigDecimal("108.43542"))
                    .locationName("Custom 2")
                    .displayOrder(2)
                    .build());

            // Even though the route calculation is in cache, otherUser MUST receive 404 for private itinerary
            assertThrows(ResourceNotFoundException.class, () ->
                    service.calculateDayRoute(privateItinerary.getItineraryId(), privateDay.getDayId(), "driving", otherUser.getUsername())
            );

            // Mismatched dayId must throw BadRequestException even if route key is in cache
            assertThrows(BadRequestException.class, () ->
                    service.calculateDayRoute(publicItinerary.getItineraryId(), privateDay.getDayId(), "driving", ownerUser.getUsername())
            );

            // Soft-deleted itinerary must throw ResourceNotFoundException even if route key is in cache
            privateItinerary.setStatus(ItineraryStatus.DELETED);
            itineraryRepository.save(privateItinerary);
            assertThrows(ResourceNotFoundException.class, () ->
                    service.calculateDayRoute(privateItinerary.getItineraryId(), privateDay.getDayId(), "driving", ownerUser.getUsername())
            );
        }
    }

    @Nested
    @DisplayName("Haversine Fallback")
    class HaversineFallbackTests {

        @Test
        @DisplayName("TC-API-PL-41: Engages Haversine fallback when provider fails or times out")
        void testHaversineFallbackOnProviderFailure() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            when(mockProvider.getProviderName()).thenReturn("OPEN_ROUTE_SERVICE");
            when(mockProvider.isConfigured()).thenReturn(true);
            when(mockProvider.calculateRoute(eq("driving"), anyList()))
                    .thenThrow(new RoutingProviderException("Timeout connecting to ORS", HttpStatus.GATEWAY_TIMEOUT, true, false));

            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            RouteResponse response = service.calculateDayRoute(
                    publicItinerary.getItineraryId(), day1.getDayId(), "driving", ownerUser.getUsername()
            );

            assertNotNull(response);
            assertEquals("FALLBACK", response.getStatus());
            assertEquals("ESTIMATED_INDICATIVE", response.getRouteType());
            assertNull(response.getTotalDistanceMeters(), "totalDistanceMeters must be null for Haversine straight-line");
            assertNull(response.getTotalDurationSeconds(), "totalDurationSeconds must be null for Haversine fallback");
            assertNotNull(response.getDirectDistanceMeters());
            assertTrue(response.getDirectDistanceMeters() > 0);
            assertTrue(response.getGeometryCoordinates().isEmpty(), "Geometry must be empty for Haversine fallback; fallback never renders a route");

            // Verify fallback is NOT cached
            assertEquals(0, service.getRouteCache().estimatedSize());
        }
    }

    @Nested
    @DisplayName("Mode & Waypoint Validation")
    class ValidationTests {

        @Test
        @DisplayName("TC-API-PL-42: Rejects unsupported mode with HTTP 400 Bad Request")
        void testRejectsUnsupportedMode() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            BadRequestException ex = assertThrows(BadRequestException.class, () ->
                    service.calculateDayRoute(publicItinerary.getItineraryId(), day1.getDayId(), "bicycling", ownerUser.getUsername())
            );
            assertTrue(ex.getMessage().contains("không được hỗ trợ"));
        }

        @Test
        @DisplayName("TC-API-PL-43: Rejects dayId that does not belong to itineraryId with HTTP 400 Bad Request")
        void testRejectsCrossItineraryDay() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            // Create another itinerary with its own day
            Itinerary otherItinerary = itineraryRepository.save(Itinerary.builder()
                    .category(itineraryCategory)
                    .user(ownerUser)
                    .title("Hà Nội 1 Ngày")
                    .location("Hà Nội")
                    .totalDays(1)
                    .budget(new BigDecimal("1000000"))
                    .visibility(Visibility.PUBLIC)
                    .status(ItineraryStatus.ACTIVE)
                    .build());

            ItineraryDay otherDay = itineraryDayRepository.save(ItineraryDay.builder()
                    .itinerary(otherItinerary)
                    .dayNumber(1)
                    .title("Ngày 1")
                    .build());

            // Try to pass otherDay.dayId with publicItinerary.itineraryId
            BadRequestException ex = assertThrows(BadRequestException.class, () ->
                    service.calculateDayRoute(publicItinerary.getItineraryId(), otherDay.getDayId(), "driving", ownerUser.getUsername())
            );
            assertTrue(ex.getMessage().contains("không thuộc lịch trình này"));
        }
    }

    @Nested
    @DisplayName("Security & Access Control")
    class SecurityTests {

        @Test
        @DisplayName("TC-API-PL-44: Unauthenticated request throws UnauthorizedException")
        void testUnauthenticatedAccess() {
            RoutingProvider mockProvider = mock(RoutingProvider.class);
            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            assertThrows(UnauthorizedException.class, () ->
                    service.calculateDayRoute(publicItinerary.getItineraryId(), day1.getDayId(), "driving", null)
            );
        }

        @Test
        @DisplayName("TC-API-PL-45: Non-owner accessing private itinerary receives ResourceNotFoundException (preventing ID enumeration)")
        void testNonOwnerCannotAccessPrivateItinerary() {
            Itinerary privateItinerary = itineraryRepository.save(Itinerary.builder()
                    .category(itineraryCategory)
                    .user(ownerUser)
                    .title("Lịch Trình Riêng Tư")
                    .location("Huế")
                    .totalDays(1)
                    .budget(new BigDecimal("500000"))
                    .visibility(Visibility.PRIVATE)
                    .status(ItineraryStatus.ACTIVE)
                    .build());

            ItineraryDay privateDay = itineraryDayRepository.save(ItineraryDay.builder()
                    .itinerary(privateItinerary)
                    .dayNumber(1)
                    .title("Ngày 1")
                    .build());

            RoutingProvider mockProvider = mock(RoutingProvider.class);
            RouteServiceImpl service = new RouteServiceImpl(
                    itineraryRepository, itineraryDayRepository, activityRepository,
                    mockProvider, mapProperties
            );

            assertThrows(ResourceNotFoundException.class, () ->
                    service.calculateDayRoute(privateItinerary.getItineraryId(), privateDay.getDayId(), "driving", otherUser.getUsername())
            );

            // Owner can access it successfully
            assertDoesNotThrow(() ->
                    service.calculateDayRoute(privateItinerary.getItineraryId(), privateDay.getDayId(), "driving", ownerUser.getUsername())
            );
        }
    }

    @Nested
    @DisplayName("MockMvc Controller Endpoint Integration")
    class ControllerIntegrationTests {

        @Test
        @DisplayName("TC-API-PL-46: GET /api/itineraries/{id}/days/{dayId}/route without auth returns HTTP 401 Unauthorized")
        void testGetRouteEndpointWithoutAuth() throws Exception {
            mockMvc.perform(get("/api/itineraries/{id}/days/{dayId}/route", publicItinerary.getItineraryId(), day1.getDayId()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("TC-API-PL-47: GET /api/itineraries/{id}/days/{dayId}/route with valid auth returns 200 OK")
        void testGetRouteEndpointWithAuth() throws Exception {
            mockMvc.perform(get("/api/itineraries/{id}/days/{dayId}/route", publicItinerary.getItineraryId(), day1.getDayId())
                            .header("Authorization", ownerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.itineraryId", is(publicItinerary.getItineraryId())))
                    .andExpect(jsonPath("$.dayId", is(day1.getDayId())))
                    .andExpect(jsonPath("$.waypoints", hasSize(2)));
        }

        @Test
        @DisplayName("TC-API-PL-48: GET /api/itineraries/{id}/days/{dayId}/route with mismatched dayId returns HTTP 400 Bad Request")
        void testGetRouteEndpointCrossDayMismatch() throws Exception {
            Itinerary anotherItinerary = itineraryRepository.save(Itinerary.builder()
                    .category(itineraryCategory)
                    .user(ownerUser)
                    .title("Lịch trình khác")
                    .location("Hà Nội")
                    .totalDays(1)
                    .budget(new BigDecimal("1000000"))
                    .visibility(Visibility.PUBLIC)
                    .status(ItineraryStatus.ACTIVE)
                    .build());

            ItineraryDay foreignDay = itineraryDayRepository.save(ItineraryDay.builder()
                    .itinerary(anotherItinerary)
                    .dayNumber(1)
                    .title("Ngày 1")
                    .build());

            mockMvc.perform(get("/api/itineraries/{id}/days/{dayId}/route", publicItinerary.getItineraryId(), foreignDay.getDayId())
                            .header("Authorization", ownerToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("không thuộc lịch trình này")));
        }
    }
}
