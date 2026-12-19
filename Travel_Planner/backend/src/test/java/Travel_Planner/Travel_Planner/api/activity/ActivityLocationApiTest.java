package Travel_Planner.Travel_Planner.api.activity;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;

import Travel_Planner.Travel_Planner.dto.request.CreateActivityRequest;
import Travel_Planner.Travel_Planner.dto.request.SavePlaceToItineraryRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateActivityRequest;
import Travel_Planner.Travel_Planner.model.Activity;
import Travel_Planner.Travel_Planner.model.Comment;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.model.ItineraryDay;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.CommentStatus;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.ActivityRepository;
import Travel_Planner.Travel_Planner.repository.CommentRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryDayRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class ActivityLocationApiTest {

        @Autowired
        private WebApplicationContext context;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private ItineraryRepository itineraryRepository;

        @Autowired
        private ItineraryCategoryRepository itineraryCategoryRepository;

        @Autowired
        private ItineraryDayRepository itineraryDayRepository;

        @Autowired
        private ActivityRepository activityRepository;

        @Autowired
        private CommentRepository commentRepository;

        @Autowired
        private PlaceRepository placeRepository;

        @Autowired
        private ItineraryAccessGrantService accessGrantService;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private JwtTokenProvider jwtTokenProvider;

        @Autowired
        private ObjectMapper objectMapper;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private MockMvc mockMvc;

        private User ownerUser;
        private User otherUser;
        private String ownerToken;
        private String otherToken;
        private Place activePlace;
        private ItineraryCategory testCategory;
        private Itinerary testItinerary;
        private ItineraryDay testDay;

        @BeforeEach
        void setUp() {
                this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(springSecurity())
                                .build();

                objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
                objectMapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

                TestDatabaseCleaner.clean(jdbcTemplate);

                testCategory = itineraryCategoryRepository.findByNameIgnoreCase("Nghỉ dưỡng")
                                .orElseGet(() -> itineraryCategoryRepository.findAll().stream().findFirst()
                                                .orElseGet(() -> itineraryCategoryRepository
                                                                .save(ItineraryCategory.builder()
                                                                                .name("Nghỉ dưỡng")
                                                                                .active(true)
                                                                                .build())));

                ownerUser = userRepository.save(User.builder()
                                .username("location_owner")
                                .password(passwordEncoder.encode("Password123!"))
                                .email("location_owner@example.com")
                                .fullName("Chủ Lịch Trình Map")
                                .role(Role.USER)
                                .status(UserStatus.ACTIVE)
                                .emailVerified(true)
                                .build());

                otherUser = userRepository.save(User.builder()
                                .username("location_other")
                                .password(passwordEncoder.encode("Password123!"))
                                .email("location_other@example.com")
                                .fullName("Người Dùng Khác Map")
                                .role(Role.USER)
                                .status(UserStatus.ACTIVE)
                                .emailVerified(true)
                                .build());

                ownerToken = "Bearer " + jwtTokenProvider.generateToken(ownerUser);
                otherToken = "Bearer " + jwtTokenProvider.generateToken(otherUser);

                activePlace = placeRepository.save(Place.builder()
                                .name("Chùa Cầu Hội An")
                                .address("Đường Nguyễn Thị Minh Khai, Phường Minh An, Hội An")
                                .description("Di tích lịch sử nổi tiếng")
                                .category(PlaceCategory.ATTRACTION)
                                .latitude(new BigDecimal("15.8771120"))
                                .longitude(new BigDecimal("108.3259830"))
                                .status(PlaceStatus.ACTIVE)
                                .build());

                testItinerary = itineraryRepository.save(Itinerary.builder()
                                .user(ownerUser)
                                .category(testCategory)
                                .title("Hành Trình Khám Phá Địa Điểm")
                                .location("Quảng Nam")
                                .totalDays(3)
                                .visibility(Visibility.PUBLIC)
                                .status(ItineraryStatus.ACTIVE)
                                .build());

                testDay = itineraryDayRepository.save(ItineraryDay.builder()
                                .itinerary(testItinerary)
                                .dayNumber(1)
                                .title("Ngày 1: Phố Cổ")
                                .date(LocalDate.now().plusDays(5))
                                .build());
        }

        @AfterEach
        void tearDown() {
                TestDatabaseCleaner.clean(jdbcTemplate);

                testCategory = itineraryCategoryRepository.findByNameIgnoreCase("Nghỉ dưỡng")
                                .orElseGet(() -> itineraryCategoryRepository.findAll().stream().findFirst()
                                                .orElseGet(() -> itineraryCategoryRepository
                                                                .save(ItineraryCategory.builder()
                                                                                .name("Nghỉ dưỡng")
                                                                                .active(true)
                                                                                .build())));
        }

        // ==========================================
        // 1. THREE VALID LOCATION STATES
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-01: State 1: Canonical Place - canonicalPlaceId set, snapshots location from place")
        void createActivity_canonicalPlace_success() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Tham quan Chùa Cầu")
                                .description("Check-in di tích lịch sử")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .startTime(LocalTime.of(9, 0))
                                .endTime(LocalTime.of(10, 30))
                                .cost(new BigDecimal("50000.00"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name").value("Tham quan Chùa Cầu"))
                                .andExpect(jsonPath("$.place.placeId").value(activePlace.getPlaceId()))
                                .andExpect(jsonPath("$.place.name").value("Chùa Cầu Hội An"))
                                .andExpect(jsonPath("$.locationName").value("Chùa Cầu Hội An"))
                                .andExpect(jsonPath("$.latitude").value(activePlace.getLatitude().doubleValue()))
                                .andExpect(jsonPath("$.longitude").value(activePlace.getLongitude().doubleValue()));

                Activity saved = activityRepository.findAll().get(0);
                assertNotNull(saved.getPlace());
                assertEquals(activePlace.getPlaceId(), saved.getPlace().getPlaceId());
                assertEquals(activePlace.getName(), saved.getLocationName());
                assertEquals(activePlace.getAddress(), saved.getLocationAddress());
                assertEquals(activePlace.getLatitude(), saved.getLatitude());
                assertEquals(activePlace.getLongitude(), saved.getLongitude());
        }

        @Test
        @DisplayName("TC-API-ACT-02: State 2: Custom Location - canonicalPlaceId null, latitude/longitude and custom fields populated")
        void createActivity_customLocation_success() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Ghé quán Cà phê Faifo")
                                .description("Ngắm hoàng hôn trên tầng thượng")
                                .canonicalPlaceId(null)
                                .locationName("Faifo Coffee")
                                .locationAddress("130 Trần Phú, Phường Minh An, Hội An")
                                .latitude(new BigDecimal("15.8778450"))
                                .longitude(new BigDecimal("108.3289120"))
                                .placeId("osm_node_998877")
                                .locationProvider("LOCATION_IQ")
                                .cost(new BigDecimal("75000.00"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name").value("Ghé quán Cà phê Faifo"))
                                .andExpect(jsonPath("$.place").doesNotExist())
                                .andExpect(jsonPath("$.locationName").value("Faifo Coffee"))
                                .andExpect(jsonPath("$.locationAddress").value("130 Trần Phú, Phường Minh An, Hội An"))
                                .andExpect(jsonPath("$.latitude").value(15.8778450))
                                .andExpect(jsonPath("$.longitude").value(108.3289120))
                                .andExpect(jsonPath("$.placeId").value("osm_node_998877"))
                                .andExpect(jsonPath("$.locationProvider").value("LOCATION_IQ"));

                Activity saved = activityRepository.findAll().get(0);
                assertNull(saved.getPlace());
                assertEquals("Faifo Coffee", saved.getLocationName());
                assertEquals("130 Trần Phú, Phường Minh An, Hội An", saved.getLocationAddress());
                assertEquals(new BigDecimal("15.8778450"), saved.getLatitude());
                assertEquals(new BigDecimal("108.3289120"), saved.getLongitude());
                assertEquals("osm_node_998877", saved.getPlaceId());
                assertEquals("LOCATION_IQ", saved.getLocationProvider());
        }

        @Test
        @DisplayName("TC-API-ACT-03: State 2: Custom Location (Coordinates-Only Pin Drop) - optional custom venue name omitted")
        void createActivity_customLocation_coordinatesOnly_success() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Đi dạo ven sông Hoài")
                                .canonicalPlaceId(null)
                                .latitude(new BigDecimal("15.8765000"))
                                .longitude(new BigDecimal("108.3275000"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.place").doesNotExist())
                                .andExpect(jsonPath("$.customLocationName").doesNotExist())
                                .andExpect(jsonPath("$.latitude").value(15.8765000))
                                .andExpect(jsonPath("$.longitude").value(108.3275000));

                Activity saved = activityRepository.findAll().get(0);
                assertNull(saved.getPlace());
                assertNull(saved.getLocationName());
                assertEquals(new BigDecimal("15.8765000"), saved.getLatitude());
                assertEquals(new BigDecimal("108.3275000"), saved.getLongitude());
        }

        @Test
        @DisplayName("TC-API-ACT-04: State 3: No Location - all location fields null")
        void createActivity_noLocation_success() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Nghỉ ngơi tự do tại khách sạn")
                                .description("Thư giãn, đọc sách")
                                .canonicalPlaceId(null)
                                .locationName(null)
                                .locationAddress(null)
                                .latitude(null)
                                .longitude(null)
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.place").doesNotExist())
                                .andExpect(jsonPath("$.customLocationName").doesNotExist())
                                .andExpect(jsonPath("$.latitude").doesNotExist())
                                .andExpect(jsonPath("$.longitude").doesNotExist());

                Activity saved = activityRepository.findAll().get(0);
                assertNull(saved.getPlace());
                assertNull(saved.getLocationName());
                assertNull(saved.getLatitude());
                assertNull(saved.getLongitude());
        }

        @Test
        @DisplayName("TC-API-ACT-05: Activity cover image is returned and preserved by legacy update payloads")
        void activityImage_createAndLegacyUpdate_preservesImage() throws Exception {
                String coverUrl = "https://res.cloudinary.com/test/image/upload/v1/activity-cover.jpg";
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Ghé quán cà phê")
                                .imageUrl(coverUrl)
                                .build();

                String response = mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.imageUrl").value(coverUrl))
                                .andExpect(jsonPath("$.visited").value(false))
                                .andReturn().getResponse().getContentAsString();
                int activityId = objectMapper.readTree(response).get("activityId").asInt();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status",
                                testItinerary.getItineraryId(), testDay.getDayId(), activityId)
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isOk());

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activityId)
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Cập nhật tên\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.imageUrl").value(coverUrl))
                                .andExpect(jsonPath("$.visited").value(true));
        }

        // ==========================================
        // 2. INVALID COMBINATIONS & BOUNDS
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-06: Invalid: Both canonicalPlaceId and custom coordinates supplied - rejected with HTTP 400")
        void createActivity_conflictDestinationAndCustomCoords_throwsBadRequest() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Hoạt động xung đột vị trí")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(new BigDecimal("108.3260000"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").value(containsString(
                                                "Không thể đồng thời chỉ định địa điểm từ danh mục và tọa độ tùy chỉnh")));
        }

        @Test
        @DisplayName("TC-API-ACT-07: Invalid: Unpaired coordinates (latitude provided, longitude missing) - rejected with HTTP 400")
        void createActivity_unpairedLatitude_throwsBadRequest() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Tọa độ thiếu longitude")
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(null)
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").value(containsString(
                                                "Tọa độ latitude và longitude phải được cung cấp đồng thời")));
        }

        @Test
        @DisplayName("TC-API-ACT-08: Invalid: Unpaired coordinates (longitude provided, latitude missing) - rejected with HTTP 400")
        void createActivity_unpairedLongitude_throwsBadRequest() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Tọa độ thiếu latitude")
                                .latitude(null)
                                .longitude(new BigDecimal("108.3260000"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").value(containsString(
                                                "Tọa độ latitude và longitude phải được cung cấp đồng thời")));
        }

        @Test
        @DisplayName("TC-API-ACT-09: Invalid: Custom venue name supplied without coordinates - rejected with HTTP 400")
        void createActivity_customNameWithoutCoordinates_throwsBadRequest() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Địa điểm không có tọa độ")
                                .locationName("Quán Cà Phê Ảo")
                                .latitude(null)
                                .longitude(null)
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").value(containsString(
                                                "Tọa độ latitude và longitude là bắt buộc khi sử dụng địa điểm tùy chỉnh")));
        }

        @Test
        @DisplayName("TC-API-ACT-10: Invalid: Latitude out of bounds (> 90.0 or < -90.0) - rejected with HTTP 400")
        void createActivity_latitudeOutOfBounds_throwsBadRequest() throws Exception {
                CreateActivityRequest requestTooHigh = CreateActivityRequest.builder()
                                .name("Latitude quá lớn")
                                .latitude(new BigDecimal("90.0001"))
                                .longitude(new BigDecimal("108.0"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(requestTooHigh)))
                                .andExpect(status().isBadRequest());

                CreateActivityRequest requestTooLow = CreateActivityRequest.builder()
                                .name("Latitude quá nhỏ")
                                .latitude(new BigDecimal("-90.0001"))
                                .longitude(new BigDecimal("108.0"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(requestTooLow)))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("TC-API-ACT-11: Invalid: Longitude out of bounds (> 180.0 or < -180.0) - rejected with HTTP 400")
        void createActivity_longitudeOutOfBounds_throwsBadRequest() throws Exception {
                CreateActivityRequest requestTooHigh = CreateActivityRequest.builder()
                                .name("Longitude quá lớn")
                                .latitude(new BigDecimal("15.0"))
                                .longitude(new BigDecimal("180.0001"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(requestTooHigh)))
                                .andExpect(status().isBadRequest());

                CreateActivityRequest requestTooLow = CreateActivityRequest.builder()
                                .name("Longitude quá nhỏ")
                                .latitude(new BigDecimal("15.0"))
                                .longitude(new BigDecimal("-180.0001"))
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(requestTooLow)))
                                .andExpect(status().isBadRequest());
        }

        // ==========================================
        // 3. STATE TRANSITIONS & STALE FIELD CLEANUP
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-12: Transition: Custom Location -> Canonical Place snapshots catalog place location into activity")
        void updateActivity_transitionCustomToCatalogDestination_clearsStaleCustomFields() throws Exception {
                // Step 1: Create an activity with custom location
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Ăn sáng bánh mì")
                                .locationName("Bánh Mì Phượng")
                                .locationAddress("Phan Chu Trinh, Hội An")
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(new BigDecimal("108.3300000"))
                                .placeId("place_123")
                                .locationProvider("LOCATION_IQ")
                                .displayOrder(1)
                                .build());
                // Step 2: Update activity to switch to canonical place
                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Chuyển sang Chùa Cầu")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("Chuyển sang Chùa Cầu"))
                                .andExpect(jsonPath("$.place.placeId").value(activePlace.getPlaceId()))
                                .andExpect(jsonPath("$.locationName").value(activePlace.getName()))
                                .andExpect(jsonPath("$.locationAddress").value(activePlace.getAddress()))
                                .andExpect(jsonPath("$.latitude").value(activePlace.getLatitude().doubleValue()))
                                .andExpect(jsonPath("$.longitude").value(activePlace.getLongitude().doubleValue()))
                                .andExpect(jsonPath("$.locationProvider").value("PLACE_CATALOG"));

                // Verify database entity holds snapshot of place location
                Activity updated = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertNotNull(updated.getPlace());
                assertEquals(activePlace.getPlaceId(), updated.getPlace().getPlaceId());
                assertEquals(activePlace.getName(), updated.getLocationName());
                assertEquals(activePlace.getAddress(), updated.getLocationAddress());
                assertEquals(activePlace.getLatitude(), updated.getLatitude());
                assertEquals(activePlace.getLongitude(), updated.getLongitude());
                assertEquals("PLACE_CATALOG", updated.getLocationProvider());
        }

        @Test
        @DisplayName("TC-API-ACT-13: Transition: Canonical Place -> Custom Location cleanly clears stale place reference")
        void updateActivity_transitionCatalogToCustomLocation_clearsStaleDestination() throws Exception {
                // Step 1: Create an activity with canonical place
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Điểm ban đầu là Chùa Cầu")
                                .place(activePlace)
                                .displayOrder(1)
                                .build());

                // Step 2: Update activity to switch to custom location
                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Đổi sang quán nước mót")
                                .canonicalPlaceId(null)
                                .locationName("Trà Thảo Mộc Mót Hội An")
                                .locationAddress("150 Trần Phú, Hội An")
                                .latitude(new BigDecimal("15.8774000"))
                                .longitude(new BigDecimal("108.3292000"))
                                .placeId("osm_node_554433")
                                .locationProvider("LOCATION_IQ")
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("Đổi sang quán nước mót"))
                                .andExpect(jsonPath("$.place").doesNotExist())
                                .andExpect(jsonPath("$.locationName").value("Trà Thảo Mộc Mót Hội An"))
                                .andExpect(jsonPath("$.locationAddress").value("150 Trần Phú, Hội An"))
                                .andExpect(jsonPath("$.latitude").value(15.8774000))
                                .andExpect(jsonPath("$.longitude").value(108.3292000));

                Activity updated = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertNull(updated.getPlace());
                assertEquals("Trà Thảo Mộc Mót Hội An", updated.getLocationName());
                assertEquals("150 Trần Phú, Hội An", updated.getLocationAddress());
                assertEquals(new BigDecimal("15.8774000"), updated.getLatitude());
                assertEquals(new BigDecimal("108.3292000"), updated.getLongitude());
        }

        @Test
        @DisplayName("TC-API-ACT-14: Transition: Custom Location -> No Location cleanly clears all location data when clearLocation=true")
        void updateActivity_transitionCustomToNoLocation_clearsAllLocationFields() throws Exception {
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Hoạt động có vị trí")
                                .locationName("Địa điểm X")
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(new BigDecimal("108.3300000"))
                                .displayOrder(1)
                                .build());

                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Chuyển thành không có vị trí")
                                .clearLocation(true)
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.place").doesNotExist())
                                .andExpect(jsonPath("$.customLocationName").doesNotExist())
                                .andExpect(jsonPath("$.latitude").doesNotExist())
                                .andExpect(jsonPath("$.longitude").doesNotExist());

                Activity updated = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertNull(updated.getPlace());
                assertNull(updated.getLocationName());
                assertNull(updated.getLocationName());
                assertNull(updated.getLatitude());
                assertNull(updated.getLongitude());
        }

        @Test
        @DisplayName("TC-API-ACT-15: Scenario 4: Partial update without location fields preserves existing snapshot")
        void updateActivity_partialUpdateWithoutLocation_preservesExistingSnapshot() throws Exception {
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Tên ban đầu")
                                .locationName("Địa điểm gốc")
                                .locationAddress("Địa chỉ gốc")
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(new BigDecimal("108.3300000"))
                                .placeId("place_orig")
                                .locationProvider("TOMTOM")
                                .displayOrder(1)
                                .build());

                // Update ONLY name and cost - no location fields and clearLocation=false
                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Tên mới sau cập nhật")
                                .cost(new BigDecimal("120000.00"))
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("Tên mới sau cập nhật"))
                                .andExpect(jsonPath("$.cost").value(120000.00))
                                .andExpect(jsonPath("$.locationName").value("Địa điểm gốc"))
                                .andExpect(jsonPath("$.locationAddress").value("Địa chỉ gốc"))
                                .andExpect(jsonPath("$.latitude").value(15.8770000))
                                .andExpect(jsonPath("$.longitude").value(108.3300000))
                                .andExpect(jsonPath("$.placeId").value("place_orig"))
                                .andExpect(jsonPath("$.locationProvider").value("TOMTOM"));

                Activity reloaded = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertEquals("Tên mới sau cập nhật", reloaded.getName());
                assertEquals("Địa điểm gốc", reloaded.getLocationName());
                assertEquals("Địa chỉ gốc", reloaded.getLocationAddress());
                assertEquals(new BigDecimal("15.8770000"), reloaded.getLatitude());
                assertEquals(new BigDecimal("108.3300000"), reloaded.getLongitude());
                assertEquals("place_orig", reloaded.getPlaceId());
                assertEquals("TOMTOM", reloaded.getLocationProvider());
        }

        @Test
        @DisplayName("TC-API-ACT-16: Scenario 5: Active change of location updates snapshot")
        void updateActivity_changeLocation_updatesSnapshot() throws Exception {
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Hoạt động đổi vị trí")
                                .locationName("Vị trí cũ")
                                .locationAddress("Địa chỉ cũ")
                                .latitude(new BigDecimal("15.8770000"))
                                .longitude(new BigDecimal("108.3300000"))
                                .displayOrder(1)
                                .build());

                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Hoạt động đổi vị trí")
                                .locationName("Vị trí mới")
                                .locationAddress("Địa chỉ mới")
                                .latitude(new BigDecimal("16.0500000"))
                                .longitude(new BigDecimal("108.2000000"))
                                .placeId("tomtom_new_456")
                                .locationProvider("TOMTOM")
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.locationName").value("Vị trí mới"))
                                .andExpect(jsonPath("$.locationAddress").value("Địa chỉ mới"))
                                .andExpect(jsonPath("$.latitude").value(16.0500000))
                                .andExpect(jsonPath("$.longitude").value(108.2000000))
                                .andExpect(jsonPath("$.placeId").value("tomtom_new_456"))
                                .andExpect(jsonPath("$.locationProvider").value("TOMTOM"));
        }

        @Test
        @DisplayName("TC-API-ACT-17: Scenario 12: Place HIDDEN - Activity remains viewable and editable")
        void activityWithHiddenDestination_viewableAndEditable() throws Exception {
                // Step 1: Create activity linking active place with snapshot
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Xem chùa cầu")
                                .place(activePlace)
                                .locationName(activePlace.getName())
                                .locationAddress(activePlace.getAddress())
                                .latitude(activePlace.getLatitude())
                                .longitude(activePlace.getLongitude())
                                .placeId("place_" + activePlace.getPlaceId())
                                .locationProvider("PLACE_CATALOG")
                                .displayOrder(1)
                                .build());
                commentRepository.save(Comment.builder()
                                .user(ownerUser)
                                .contentObject(activity.getContentObject())
                                .content("Bình luận đang hoạt động")
                                .status(CommentStatus.ACTIVE)
                                .build());
                commentRepository.save(Comment.builder()
                                .user(otherUser)
                                .contentObject(activity.getContentObject())
                                .content("Bình luận đã xóa")
                                .status(CommentStatus.DELETED)
                                .build());

                // Step 2: Admin hides the place
                activePlace.setStatus(PlaceStatus.HIDDEN);
                placeRepository.save(activePlace);

                // Step 3: Activity is still viewable
                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", ownerToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].locationName").value("Chùa Cầu Hội An"))
                                .andExpect(jsonPath("$.days[0].activities[0].latitude")
                                                .value(activePlace.getLatitude().doubleValue()))
                                .andExpect(jsonPath("$.days[0].activities[0].longitude")
                                                .value(activePlace.getLongitude().doubleValue()))
                                .andExpect(jsonPath("$.days[0].activities[0].commentCount").value(1));

                // Step 4: Activity is still editable without error (independent snapshot)
                UpdateActivityRequest editRequest = UpdateActivityRequest.builder()
                                .name("Xem chùa cầu (đã đổi tên)")
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(editRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("Xem chùa cầu (đã đổi tên)"))
                                .andExpect(jsonPath("$.locationName").value("Chùa Cầu Hội An"));
        }

        @Test
        @DisplayName("TC-API-ACT-18: Scenario 13 & 14: Place modified or soft-deleted - Activity snapshot is unchanged")
        void destinationModifiedOrDeleted_activitySnapshotRemainsUnchanged() throws Exception {
                // Activity snapshot saved
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Chụp ảnh di tích")
                                .place(activePlace)
                                .locationName(activePlace.getName())
                                .locationAddress(activePlace.getAddress())
                                .latitude(activePlace.getLatitude())
                                .longitude(activePlace.getLongitude())
                                .placeId("place_" + activePlace.getPlaceId())
                                .locationProvider("PLACE_CATALOG")
                                .displayOrder(1)
                                .build());

                // Admin modifies place drastically
                activePlace.setName("Tên Hoàn Toàn Khác");
                activePlace.setAddress("Địa chỉ mới khác hẳn");
                activePlace.setLatitude(new BigDecimal("10.0000000"));
                activePlace.setLongitude(new BigDecimal("105.0000000"));
                placeRepository.save(activePlace);

                // Activity snapshot remains strictly unchanged
                Activity reloaded = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertEquals("Chùa Cầu Hội An", reloaded.getLocationName());
                assertEquals("Đường Nguyễn Thị Minh Khai, Phường Minh An, Hội An", reloaded.getLocationAddress());
                assertEquals(new BigDecimal("15.8771120"), reloaded.getLatitude());
                assertEquals(new BigDecimal("108.3259830"), reloaded.getLongitude());
        }

        // ==========================================
        // 4. BACKWARD COMPATIBILITY WITH EXISTING RECORDS
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-19: Backward Compatibility: Existing activity with null custom-location fields retrieves cleanly")
        void existingActivityWithNullCustomFields_retrievedSuccessfully() throws Exception {
                // Simulate pre-Phase-1 record in database (no custom location fields)
                Activity prePhase1Activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .place(activePlace)
                                .name("Hoạt động thời kỳ cũ")
                                .description("Không có trường tọa độ tùy chỉnh")
                                .displayOrder(1)
                                .build());

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", ownerToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].activityId")
                                                .value(prePhase1Activity.getActivityId()))
                                .andExpect(jsonPath("$.days[0].activities[0].name").value("Hoạt động thời kỳ cũ"))
                                .andExpect(jsonPath("$.days[0].activities[0].place.placeId")
                                                .value(activePlace.getPlaceId()))
                                .andExpect(jsonPath("$.days[0].activities[0].customLocationName").doesNotExist())
                                .andExpect(jsonPath("$.days[0].activities[0].latitude").doesNotExist())
                                .andExpect(jsonPath("$.days[0].activities[0].longitude").doesNotExist());
        }

        // ==========================================
        // 5. AUTHORIZATION & ITINERARY/DAY CONSISTENCY
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-20: Authorization: Non-owner cannot add activity to another user's itinerary (HTTP 403)")
        void createActivity_nonOwner_forbidden() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Can thiệp trái phép")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("TC-API-ACT-21: Authorization: Non-owner cannot update or delete another user's activity")
        void updateAndDeleteActivity_nonOwner_forbidden() throws Exception {
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Hoạt động thuộc chủ lịch trình")
                                .displayOrder(1)
                                .build());
                UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                                .name("Nội dung bị sửa trái phép")
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                                .andExpect(status().isForbidden());

                mockMvc.perform(delete("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), activity.getActivityId())
                                .header("Authorization", otherToken))
                                .andExpect(status().isForbidden());

                Activity unchanged = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertEquals("Hoạt động thuộc chủ lịch trình", unchanged.getName());
        }

        @Test
        @DisplayName("TC-API-ACT-22: Consistency: Day not belonging to itinerary is rejected with HTTP 404")
        void createActivity_dayMismatch_notFound() throws Exception {
                Itinerary anotherItinerary = itineraryRepository.save(Itinerary.builder()
                                .user(ownerUser)
                                .category(testCategory)
                                .title("Lịch trình khác của cùng tác giả")
                                .location("Đà Nẵng")
                                .totalDays(3)
                                .status(ItineraryStatus.ACTIVE)
                                .build());

                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Hoạt động cấy ghép sai ngày")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();

                // Pass anotherItinerary.getId with testDay.getId (which belongs to
                // testItinerary)
                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                anotherItinerary.getItineraryId(), testDay.getDayId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("TC-API-ACT-23: Security: Unauthenticated request to add activity is rejected with HTTP 401")
        void createActivity_unauthenticated_unauthorized() throws Exception {
                CreateActivityRequest request = CreateActivityRequest.builder()
                                .name("Hoạt động ẩn danh")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();

                mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                testItinerary.getItineraryId(), testDay.getDayId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isUnauthorized());
        }

        // ==========================================
        // 6. PHASE 1.1 HARDENING: DESTINATION ISOLATION & PRESERVATION
        // ==========================================

        @Test
        @DisplayName("TC-API-ACT-24: Hardening: Updating activity with same canonicalPlaceId preserves snapshot coordinates even if catalog place changes")
        void updateActivity_withSameDestinationId_preservesSnapshotCoordinates() throws Exception {
                // Given an activity with its own snapshot coordinates
                Activity existing = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .place(activePlace)
                                .name("Khám phá Chùa Cầu")
                                .locationName("Chùa Cầu Snapshot Name")
                                .locationAddress("Chùa Cầu Snapshot Address")
                                .latitude(new BigDecimal("15.8771120"))
                                .longitude(new BigDecimal("108.3259830"))
                                .placeId("place_" + activePlace.getPlaceId())
                                .locationProvider("PLACE_CATALOG")
                                .displayOrder(1)
                                .build());

                // Catalog place coordinates are altered by admin
                activePlace.setLatitude(new BigDecimal("16.0000000"));
                activePlace.setLongitude(new BigDecimal("109.0000000"));
                placeRepository.save(activePlace);

                // When user updates general info but passes the same canonicalPlaceId
                UpdateActivityRequest updateReq = UpdateActivityRequest.builder()
                                .name("Khám phá Chùa Cầu (Đã đổi tên)")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}",
                                testItinerary.getItineraryId(), testDay.getDayId(), existing.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("Khám phá Chùa Cầu (Đã đổi tên)"))
                                // Assert snapshot coordinates are preserved, NOT overwritten by catalog place's
                                // new coords!
                                .andExpect(jsonPath("$.latitude").value(15.877112))
                                .andExpect(jsonPath("$.longitude").value(108.325983))
                                .andExpect(jsonPath("$.locationName").value("Chùa Cầu Snapshot Name"));
        }

        @Test
        @DisplayName("TC-API-ACT-25: Activity location snapshot uses only location name and address")
        void activityEntity_usesCanonicalLocationFields() {
                Activity act = new Activity();
                act.setLocationName("Authoritative Name");
                act.setLocationAddress("Authoritative Address");
                org.junit.jupiter.api.Assertions.assertEquals("Authoritative Name", act.getLocationName());
                org.junit.jupiter.api.Assertions.assertEquals("Authoritative Address", act.getLocationAddress());
        }

        @Test
        @DisplayName("TC-API-ACT-26: Only itinerary owner can change visit status; shared viewers never see visit markers")
        void activityVisitStatus_isOwnerOnlyAndHiddenFromOtherViewers() throws Exception {
                Activity activity = activityRepository.saveAndFlush(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Điểm cần ghé")
                                .displayOrder(1)
                                .latitude(new BigDecimal("10.7769"))
                                .longitude(new BigDecimal("106.7009"))
                                .build());
                assertFalse(activity.getVisited());
                // Compare persisted DATETIME(6) precision, not the pre-flush nanosecond value.
                LocalDateTime activityUpdatedAt = activityRepository.findById(activity.getActivityId())
                                .orElseThrow().getUpdatedAt();
                String visitStatusUrl = "/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status";

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.activityId").value(activity.getActivityId()))
                                .andExpect(jsonPath("$.visited").value(true))
                                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
                Activity persistedActivity = activityRepository.findById(activity.getActivityId()).orElseThrow();
                assertTrue(persistedActivity.getVisited());
                assertEquals(activityUpdatedAt, persistedActivity.getUpdatedAt());

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isForbidden());

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", otherToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(false));

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", ownerToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(true));

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(false));

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isUnauthorized());

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":false}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.visited").value(false));
                assertFalse(activityRepository.findById(activity.getActivityId()).orElseThrow().getVisited());
        }

        @Test
        @DisplayName("TC-API-ACT-27: A copied itinerary has independent activities and visit progress")
        void copiedItinerary_visitProgressIsIndependent() throws Exception {
                Activity sourceActivity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Hoạt động nguồn")
                                .displayOrder(1)
                                .build());
                String visitStatusUrl = "/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status";

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                sourceActivity.getActivityId())
                                .header("Authorization", ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isOk());

                String cloneJson = mockMvc.perform(post("/api/itineraries/{id}/clone", testItinerary.getItineraryId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.creator.username").value(otherUser.getUsername()))
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(false))
                                .andReturn().getResponse().getContentAsString();

                int clonedItineraryId = objectMapper.readTree(cloneJson).get("itineraryId").asInt();
                int clonedDayId = objectMapper.readTree(cloneJson).get("days").get(0).get("dayId").asInt();
                int clonedActivityId = objectMapper.readTree(cloneJson).get("days").get(0)
                                .get("activities").get(0).get("activityId").asInt();
                assertNotEquals(sourceActivity.getActivityId(), clonedActivityId);

                mockMvc.perform(put(visitStatusUrl, clonedItineraryId, clonedDayId, clonedActivityId)
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.visited").value(true));

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", ownerToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(true));
                mockMvc.perform(get("/api/itineraries/{id}", clonedItineraryId)
                                .header("Authorization", otherToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(true));
        }

        @Test
        @DisplayName("TC-API-ACT-28: An activity created from a saved place has visit progress independent from its source itinerary")
        void activityFromSavedPlace_visitProgressIsIndependent() throws Exception {
                Activity sourceActivity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .place(activePlace)
                                .name("Hoạt động nguồn")
                                .displayOrder(1)
                                .build());
                Itinerary targetItinerary = itineraryRepository.save(Itinerary.builder()
                                .user(otherUser).category(testCategory).title("Lịch trình của người chọn địa điểm")
                                .location("Hội An")
                                .totalDays(1).visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build());
                ItineraryDay targetDay = itineraryDayRepository.save(ItineraryDay.builder()
                                .itinerary(targetItinerary).dayNumber(1).date(LocalDate.now().plusDays(2)).build());

                mockMvc.perform(post("/api/itineraries/{itineraryId}/places", targetItinerary.getItineraryId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(SavePlaceToItineraryRequest.builder()
                                                .placeId(activePlace.getPlaceId()).build())))
                                .andExpect(status().isCreated());

                CreateActivityRequest createRequest = CreateActivityRequest.builder()
                                .name("Hoạt động mới từ địa điểm đã lưu")
                                .canonicalPlaceId(activePlace.getPlaceId())
                                .build();
                String activityJson = mockMvc.perform(post("/api/itineraries/{itineraryId}/days/{dayId}/activities",
                                targetItinerary.getItineraryId(), targetDay.getDayId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(createRequest)))
                                .andExpect(status().isCreated())
                                .andReturn().getResponse().getContentAsString();
                int newActivityId = objectMapper.readTree(activityJson).get("activityId").asInt();
                assertNotEquals(sourceActivity.getActivityId(), newActivityId);

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status",
                                targetItinerary.getItineraryId(), targetDay.getDayId(), newActivityId)
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isOk());

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", ownerToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(false));
                mockMvc.perform(get("/api/itineraries/{id}", targetItinerary.getItineraryId())
                                .header("Authorization", otherToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(true));
        }

        @Test
        @DisplayName("TC-API-ACT-29: Visit tracking rejects an activity path whose day does not match")
        void activityVisitStatus_mismatchedDay_notFound() throws Exception {
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Điểm cần ghé")
                                .displayOrder(1)
                                .build());
                Itinerary anotherItinerary = itineraryRepository.save(Itinerary.builder()
                                .user(ownerUser).category(testCategory).title("Lịch trình khác").location("Đà Nẵng")
                                .totalDays(1)
                                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build());
                ItineraryDay anotherDay = itineraryDayRepository.save(ItineraryDay.builder()
                                .itinerary(anotherItinerary).dayNumber(1).date(LocalDate.now().plusDays(6)).build());

                mockMvc.perform(put("/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status",
                                anotherItinerary.getItineraryId(), anotherDay.getDayId(), activity.getActivityId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("TC-API-ACT-30: A private itinerary grant allows viewing but not changing owner visit progress")
        void activityVisitStatus_privateGrantCannotChangeOwnerProgress() throws Exception {
                testItinerary.setVisibility(Visibility.PRIVATE);
                itineraryRepository.save(testItinerary);
                Activity activity = activityRepository.save(Activity.builder()
                                .itineraryDay(testDay)
                                .name("Điểm chia sẻ riêng")
                                .displayOrder(1)
                                .build());
                accessGrantService.grantAccess(testItinerary, otherUser, ownerUser);
                String visitStatusUrl = "/api/itineraries/{itineraryId}/days/{dayId}/activities/{activityId}/visit-status";

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":true}"))
                                .andExpect(status().isForbidden());

                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", otherToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.days[0].activities[0].visited").value(false));

                accessGrantService.revokeAccess(
                                testItinerary.getItineraryId(), otherUser.getUserId(), ownerUser.getUsername());

                mockMvc.perform(put(visitStatusUrl, testItinerary.getItineraryId(), testDay.getDayId(),
                                activity.getActivityId())
                                .header("Authorization", otherToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visited\":false}"))
                                .andExpect(status().isNotFound());
                mockMvc.perform(get("/api/itineraries/{id}", testItinerary.getItineraryId())
                                .header("Authorization", otherToken))
                                .andExpect(status().isNotFound());
        }
}
