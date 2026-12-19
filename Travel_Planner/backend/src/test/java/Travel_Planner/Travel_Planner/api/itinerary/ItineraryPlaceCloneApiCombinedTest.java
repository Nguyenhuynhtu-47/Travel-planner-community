package Travel_Planner.Travel_Planner.api.itinerary;

import Travel_Planner.Travel_Planner.dto.request.SavePlaceToItineraryRequest;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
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
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class ItineraryCloneApiTest {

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
    private ItineraryPlaceRepository itineraryPlaceRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private SavedItineraryRepository savedItineraryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User sourceOwner;
    private User clonerUser;
    private User bannedUser;
    private String sourceOwnerToken;
    private String clonerToken;
    private String bannedToken;

    private Place canonicalPlace1;
    private Place canonicalPlace2;

    private Itinerary publicItinerary;
    private Itinerary privateItinerary;
    private Itinerary deletedItinerary;

    private ItineraryDay day1;
    private ItineraryDay day2;
    private Activity activity1;
    private Activity activity2;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        cleanupDatabase();

        sourceOwner = userRepository.save(User.builder()
                .username("source_owner_user")
                .password(passwordEncoder.encode("Password123!"))
                .email("source_owner@example.com")
                .fullName("Chủ Lịch Trình Nguồn")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        clonerUser = userRepository.save(User.builder()
                .username("cloner_user")
                .password(passwordEncoder.encode("Password123!"))
                .email("cloner@example.com")
                .fullName("Người Dùng Nhân Bản")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        bannedUser = userRepository.save(User.builder()
                .username("banned_cloner_user")
                .password(passwordEncoder.encode("Password123!"))
                .email("banned@example.com")
                .fullName("Người Dùng Bị Khóa")
                .role(Role.USER)
                .status(UserStatus.BANNED)
                .emailVerified(true)
                .build());

        sourceOwnerToken = "Bearer " + jwtTokenProvider.generateToken(sourceOwner);
        clonerToken = "Bearer " + jwtTokenProvider.generateToken(clonerUser);
        bannedToken = "Bearer " + jwtTokenProvider.generateToken(bannedUser);

        canonicalPlace1 = placeRepository.save(Place.builder()
                .name("Nhà thờ Đức Bà")
                .address("Số 1 Công xã Paris, Bến Nghé, Quận 1, TP. Hồ Chí Minh")
                .description("Nhà thờ chính tòa cổ kính")
                .category(PlaceCategory.ATTRACTION)
                .latitude(new BigDecimal("10.7798000"))
                .longitude(new BigDecimal("106.6990000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        canonicalPlace2 = placeRepository.save(Place.builder()
                .name("Chợ Bến Thành")
                .address("Đường Lê Lợi, Bến Thành, Quận 1, TP. Hồ Chí Minh")
                .description("Chợ truyền thống lâu đời")
                .category(PlaceCategory.SHOPPING)
                .latitude(new BigDecimal("10.7725000"))
                .longitude(new BigDecimal("106.6980000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .title("Khám phá Sài Gòn Nắng Gió")
                .description("Hành trình khám phá các điểm nổi tiếng tại TP.HCM")
                .location("TP. Hồ Chí Minh")
                .coverImage("https://example.com/saigon.jpg")
                .totalDays(2)
                .budget(new BigDecimal("2500000.00"))
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Văn hóa & Ẩm thực").active(true).build())
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(100)
                .favoriteCount(25)
                .ratingCount(10)
                .commentCount(5)
                .reuseCount(0)
                .user(sourceOwner)
                .build());

        privateItinerary = itineraryRepository.save(Itinerary.builder()
                .title("Hành Trình Bí Mật Của Tôi")
                .description("Kế hoạch du lịch riêng tư")
                .location("Đà Lạt")
                .totalDays(1)
                .budget(new BigDecimal("1000000.00"))
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .reuseCount(0)
                .user(sourceOwner)
                .build());

        deletedItinerary = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Lịch Trình Đã Bị Xóa")
                .description("Đã xóa khỏi hệ thống")
                .location("Hà Nội")
                .totalDays(1)
                .budget(BigDecimal.ZERO)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.DELETED)
                .reuseCount(0)
                .user(sourceOwner)
                .build());

        day1 = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(1)
                .title("Ngày 1: Trung tâm Quận 1")
                .date(LocalDate.of(2026, 12, 1))
                .build());

        day2 = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(2)
                .title("Ngày 2: Ẩm thực và Mua sắm")
                .date(LocalDate.of(2026, 12, 2))
                .build());

        activity1 = activityRepository.save(Activity.builder()
                .itineraryDay(day1)
                .place(canonicalPlace1)
                .name("Thăm Nhà thờ Đức Bà")
                .description("Chụp ảnh và tham quan kiến trúc cổ")
                .locationName("Nhà thờ Đức Bà")
                .locationAddress("Số 1 Công xã Paris, Bến Nghé, Quận 1")
                .locationName("Nhà thờ Đức Bà")
                .locationAddress("Số 1 Công xã Paris, Bến Nghé, Quận 1")
                .latitude(new BigDecimal("10.7798000"))
                .longitude(new BigDecimal("106.6990000"))
                .placeId("place-ndb-01")
                .locationProvider("LOCATION_IQ")
                .imageUrl("https://example.com/ndb.jpg")
                .startTime(LocalTime.of(8, 30))
                .endTime(LocalTime.of(10, 0))
                .cost(BigDecimal.ZERO)
                .displayOrder(1)
                .build());

        activity2 = activityRepository.save(Activity.builder()
                .itineraryDay(day2)
                .place(canonicalPlace2)
                .name("Mua sắm tại Chợ Bến Thành")
                .description("Thưởng thức chè và mua quà lưu niệm")
                .locationName("Chợ Bến Thành")
                .locationAddress("Đường Lê Lợi, Bến Thành, Quận 1")
                .locationName("Chợ Bến Thành")
                .locationAddress("Đường Lê Lợi, Bến Thành, Quận 1")
                .latitude(new BigDecimal("10.7725000"))
                .longitude(new BigDecimal("106.6980000"))
                .placeId("place-cbt-02")
                .locationProvider("LOCATION_IQ")
                .imageUrl("https://example.com/cbt.jpg")
                .startTime(LocalTime.of(14, 0))
                .endTime(LocalTime.of(16, 0))
                .cost(new BigDecimal("500000.00"))
                .displayOrder(1)
                .build());

        itineraryPlaceRepository.save(ItineraryPlace.builder()
                .itinerary(publicItinerary)
                .place(canonicalPlace1)
                .build());

        itineraryPlaceRepository.save(ItineraryPlace.builder()
                .itinerary(publicItinerary)
                .place(canonicalPlace2)
                .build());
    }

    @AfterEach
    void tearDown() {
        cleanupDatabase();
    }

    private void cleanupDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    /** Executes clone and returns the response body, asserting the created status. */
    private String cloneAndReadBody(Integer itineraryId, String authorization) throws Exception {
        return mockMvc.perform(post("/api/itineraries/" + itineraryId + "/clone")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private Integer clonedIdOf(String body) throws Exception {
        return objectMapper.readTree(body).get("itineraryId").asInt();
    }

    

    

    

    

    

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

@Test
    @DisplayName("TC-API-ITN-07: [checkpoint matrix] gom API-ITN-07,API-ITN-08,API-ITN-09,API-ITN-10,API-ITN-11,API-ITN-12 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_07() throws Exception {
        step("TC-API-ITN-07 buoc 1", () -> {
            setUp();
        long placeCountBefore = placeRepository.count();

        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/clone")
                        .header("Authorization", clonerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itineraryId").isNumber())
                .andExpect(jsonPath("$.title").value("Khám phá Sài Gòn Nắng Gió (Bản sao)"))
                .andExpect(jsonPath("$.description").value("Hành trình khám phá các điểm nổi tiếng tại TP.HCM"))
                .andExpect(jsonPath("$.location").value("TP. Hồ Chí Minh"))
                .andExpect(jsonPath("$.coverImage").value("https://example.com/saigon.jpg"))
                .andExpect(jsonPath("$.totalDays").value(2))
                .andExpect(jsonPath("$.categoryName").isNotEmpty())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.creator.username").value("cloner_user"))
                .andExpect(jsonPath("$.creator.fullName").value("Người Dùng Nhân Bản"))
                .andExpect(jsonPath("$.viewCount").value(0))
                .andExpect(jsonPath("$.favoriteCount").value(0))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.commentCount").value(0))
                .andExpect(jsonPath("$.reuseCount").value(0))
                .andExpect(jsonPath("$.originalItineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.days", hasSize(2)));

        // Bước 2: lịch trình nguồn ghi nhận thêm một lượt tái sử dụng
        Itinerary updatedOriginal = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, updatedOriginal.getReuseCount());

        // Bước 3: kho địa điểm chuẩn không bị nhân bản
        assertEquals(placeCountBefore, placeRepository.count());
        });
        step("TC-API-ITN-08 buoc 2", () -> {
            setUp();
        // Bước 1: ghi nhận số Place trước khi clone rồi thực hiện một lượt clone
        long placeCountBefore = placeRepository.count();
        Integer clonedItineraryId = clonedIdOf(cloneAndReadBody(publicItinerary.getItineraryId(), clonerToken));

        // Bước 2: id bản sao khác id nguồn
        assertNotEquals(publicItinerary.getItineraryId(), clonedItineraryId);

        // Bước 3: các ngày là bản ghi mới, giữ đúng thứ tự và tiêu đề
        List<ItineraryDay> clonedDays = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(clonedItineraryId);
        assertEquals(2, clonedDays.size());

        ItineraryDay cDay1 = clonedDays.get(0);
        ItineraryDay cDay2 = clonedDays.get(1);
        assertNotEquals(day1.getDayId(), cDay1.getDayId());
        assertNotEquals(day2.getDayId(), cDay2.getDayId());
        assertEquals(1, cDay1.getDayNumber());
        assertEquals(2, cDay2.getDayNumber());
        assertEquals("Ngày 1: Trung tâm Quận 1", cDay1.getTitle());
        assertEquals("Ngày 2: Ẩm thực và Mua sắm", cDay2.getTitle());

        // Bước 4: hoạt động của từng ngày cũng là thực thể mới, vẫn tham chiếu đúng địa điểm chuẩn
        List<Activity> cActivitiesDay1 = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(cDay1.getDayId());
        assertEquals(1, cActivitiesDay1.size());
        Activity cAct1 = cActivitiesDay1.get(0);
        assertNotEquals(activity1.getActivityId(), cAct1.getActivityId());
        assertEquals("Thăm Nhà thờ Đức Bà", cAct1.getName());
        assertEquals(canonicalPlace1.getPlaceId(), cAct1.getPlace().getPlaceId());

        List<Activity> cActivitiesDay2 = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(cDay2.getDayId());
        assertEquals(1, cActivitiesDay2.size());
        Activity cAct2 = cActivitiesDay2.get(0);
        assertNotEquals(activity2.getActivityId(), cAct2.getActivityId());
        assertEquals("Mua sắm tại Chợ Bến Thành", cAct2.getName());
        assertEquals(canonicalPlace2.getPlaceId(), cAct2.getPlace().getPlaceId());

        // Bước 5: bảng places giữ nguyên số lượng, quan hệ itinerary_places của bản sao đủ hai địa điểm
        assertEquals(placeCountBefore, placeRepository.count());

        List<ItineraryPlace> clonedPlaces = itineraryPlaceRepository.findAllByItineraryIdWithPlace(clonedItineraryId);
        assertEquals(2, clonedPlaces.size());
        assertTrue(clonedPlaces.stream().anyMatch(ip -> ip.getPlace().getPlaceId().equals(canonicalPlace1.getPlaceId())));
        assertTrue(clonedPlaces.stream().anyMatch(ip -> ip.getPlace().getPlaceId().equals(canonicalPlace2.getPlaceId())));
        });
        step("TC-API-ITN-09 buoc 3", () -> {
            setUp();
        // Bước 1: khách không token -> 401
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/clone")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        // Bước 2: user BANNED -> 401 vì tài khoản bị khóa
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/clone")
                        .header("Authorization", bannedToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        // Bước 3: người khác clone lịch trình PRIVATE -> 403 và không cộng reuse_count
        mockMvc.perform(post("/api/itineraries/" + privateItinerary.getItineraryId() + "/clone")
                        .header("Authorization", clonerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        Itinerary freshPrivate = itineraryRepository.findById(privateItinerary.getItineraryId()).orElseThrow();
        assertEquals(0, freshPrivate.getReuseCount());

        // Bước 4: clone lịch trình đã xóa -> 404
        mockMvc.perform(post("/api/itineraries/" + deletedItinerary.getItineraryId() + "/clone")
                        .header("Authorization", clonerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        // Bước 5: clone lịch trình không tồn tại -> 404
        mockMvc.perform(post("/api/itineraries/999999/clone")
                        .header("Authorization", clonerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
        });
        step("TC-API-ITN-10 buoc 4", () -> {
            setUp();
        mockMvc.perform(post("/api/itineraries/" + privateItinerary.getItineraryId() + "/clone")
                        .header("Authorization", sourceOwnerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Hành Trình Bí Mật Của Tôi (Bản sao)"))
                .andExpect(jsonPath("$.creator.username").value("source_owner_user"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.originalItineraryId").value(privateItinerary.getItineraryId()));

        // Bước 2: lượt clone hợp lệ của chính chủ vẫn được đếm
        Itinerary freshPrivate = itineraryRepository.findById(privateItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, freshPrivate.getReuseCount());
        });
        step("TC-API-ITN-11 buoc 5", () -> {
            setUp();
        // Bước 1: tạo một bản sao
        Integer clonedItineraryId = clonedIdOf(cloneAndReadBody(publicItinerary.getItineraryId(), clonerToken));

        // Bước 2: xóa bản sao bởi người sở hữu bản sao -> 200
        mockMvc.perform(delete("/api/itineraries/" + clonedItineraryId)
                        .header("Authorization", clonerToken))
                .andExpect(status().isOk());

        // Bước 3: bản gốc vẫn ACTIVE và giữ đủ 2 ngày, 2 địa điểm đã lưu
        Itinerary originalAfter = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(ItineraryStatus.ACTIVE, originalAfter.getStatus());
        assertEquals(2, itineraryDayRepository.countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
        assertEquals(2, itineraryPlaceRepository.countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
        });
        step("TC-API-ITN-12 buoc 6", () -> {
            setUp();
        // Bước 1: lượt clone thứ nhất -> reuse_count = 1
        Integer clone1Id = clonedIdOf(cloneAndReadBody(publicItinerary.getItineraryId(), clonerToken));

        Itinerary orig1 = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, orig1.getReuseCount());

        // Bước 2: lượt clone thứ hai -> reuse_count = 2
        Integer clone2Id = clonedIdOf(cloneAndReadBody(publicItinerary.getItineraryId(), clonerToken));

        Itinerary orig2 = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(2, orig2.getReuseCount());

        // Bước 3: hai bản sao là hai lịch trình phân biệt
        assertNotEquals(clone1Id, clone2Id);
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class ItineraryPlaceApiTest {

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }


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
    private ItineraryPlaceRepository itineraryPlaceRepository;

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

    private Place activePlace1;
    private Place activePlace2;
    private Place hiddenPlace;

    private Itinerary publicItinerary;
    private Itinerary privateItinerary;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        cleanupDatabase();

        ownerUser = userRepository.save(User.builder()
                .username("itinerary_place_owner")
                .password(passwordEncoder.encode("Password123!"))
                .email("itinerary_place_owner@example.com")
                .fullName("Chủ Lịch Trình")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        otherUser = userRepository.save(User.builder()
                .username("itinerary_place_other")
                .password(passwordEncoder.encode("Password123!"))
                .email("itinerary_place_other@example.com")
                .fullName("Người Dùng Khác")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        ownerToken = "Bearer " + jwtTokenProvider.generateToken(ownerUser);
        otherToken = "Bearer " + jwtTokenProvider.generateToken(otherUser);

        activePlace1 = placeRepository.save(Place.builder()
                .name("Chợ Bến Thành")
                .address("Đường Lê Lợi, Phường Bến Thành, Quận 1, TP. Hồ Chí Minh")
                .description("Khu chợ biểu tượng của Sài Gòn")
                .category(PlaceCategory.SHOPPING)
                .latitude(new BigDecimal("10.7725"))
                .longitude(new BigDecimal("106.6980"))
                .status(PlaceStatus.ACTIVE)
                .build());

        activePlace2 = placeRepository.save(Place.builder()
                .name("Nhà thờ Đức Bà")
                .address("Số 1 Công xã Paris, Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh")
                .description("Nhà thờ chính tòa cổ kính")
                .category(PlaceCategory.ATTRACTION)
                .latitude(new BigDecimal("10.7798"))
                .longitude(new BigDecimal("106.6990"))
                .status(PlaceStatus.ACTIVE)
                .build());

        hiddenPlace = placeRepository.save(Place.builder()
                .name("Địa điểm đã đóng cửa")
                .address("Quận 1, TP. Hồ Chí Minh")
                .description("Không còn hoạt động")
                .category(PlaceCategory.OTHER)
                .latitude(new BigDecimal("10.7700"))
                .longitude(new BigDecimal("106.6900"))
                .status(PlaceStatus.HIDDEN)
                .build());

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Khám phá Sài Gòn Công Khai")
                .description("Hành trình dạo quanh Sài Gòn")
                .location("TP. Hồ Chí Minh")
                .user(ownerUser)
                .status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC)
                .totalDays(2)
                .build());

        privateItinerary = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Hành Trình Bí Mật Riêng Tư")
                .description("Chỉ chủ sở hữu được xem")
                .location("TP. Hồ Chí Minh")
                .user(ownerUser)
                .status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PRIVATE)
                .totalDays(1)
                .build());
    }

    @AfterEach
    void tearDown() {
        cleanupDatabase();
    }

    private void cleanupDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private void savePlaceDirectly(Itinerary itinerary, Place place) {
        itineraryPlaceRepository.save(ItineraryPlace.builder()
                .itinerary(itinerary)
                .place(place)
                .build());
    }

    /** Body của POST /api/itineraries/{id}/places — chỉ mang placeId của địa điểm chuẩn. */
    private String placeBody(Long placeId) throws Exception {
        return objectMapper.writeValueAsString(SavePlaceToItineraryRequest.builder()
                .placeId(placeId)
                .build());
    }

    

    

    

    

    

    @Test
    @DisplayName("TC-API-ITN-29: [checkpoint matrix] gom API-ITN-29,API-ITN-30,API-ITN-31,API-ITN-32,API-ITN-33,API-ITN-34 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_29() throws Exception {
        step("TC-API-ITN-29 buoc 1", () -> {
            setUp();
        // Bước 1: lưu địa điểm đầu tiên vào lịch trình công khai -> 201 + body + bản ghi liên kết
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.place.placeId").value(activePlace1.getPlaceId()))
                .andExpect(jsonPath("$.place.name").value("Chợ Bến Thành"))
                .andExpect(jsonPath("$.savedAt").isNotEmpty());

        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()));

        // Bước 2: cùng địa điểm lưu vào lịch trình khác -> 201, hai liên kết độc lập
        Itinerary anotherItinerary = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Lịch trình thứ hai")
                .description("Hành trình khác")
                .location("TP. Hồ Chí Minh")
                .user(ownerUser)
                .status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC)
                .totalDays(1)
                .build());

        mockMvc.perform(post("/api/itineraries/" + anotherItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isCreated());

        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()));
        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                anotherItinerary.getItineraryId(), activePlace1.getPlaceId()));

        // Bước 3: thêm địa điểm khác vào cùng lịch trình -> một lịch trình giữ nhiều địa điểm
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace2.getPlaceId())))
                .andExpect(status().isCreated());

        assertEquals(2, itineraryPlaceRepository.countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
        });
        step("TC-API-ITN-30 buoc 2", () -> {
            setUp();
        // Bước 1: địa điểm đã lưu trước đó
        savePlaceDirectly(publicItinerary, activePlace1);

        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isConflict());

        // Bước 2: lịch trình không tồn tại -> 404
        mockMvc.perform(post("/api/itineraries/999999/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isNotFound());

        // Bước 3: địa điểm không tồn tại -> 404
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(999999L)))
                .andExpect(status().isNotFound());

        // Bước 4: địa điểm không còn hoạt động (HIDDEN) -> 400
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(hiddenPlace.getPlaceId())))
                .andExpect(status().isBadRequest());
        });
        step("TC-API-ITN-31 buoc 3", () -> {
            setUp();
        savePlaceDirectly(publicItinerary, activePlace1);
        savePlaceDirectly(publicItinerary, activePlace2);

        // Bước 1: bản phân trang
        mockMvc.perform(get("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Bước 2: bản đầy đủ không phân trang
        mockMvc.perform(get("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].place.placeId").exists());
        });
        step("TC-API-ITN-32 buoc 4", () -> {
            setUp();
        // Bước 1: gỡ địa điểm đã lưu -> 200, liên kết biến mất
        savePlaceDirectly(publicItinerary, activePlace1);
        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()));

        mockMvc.perform(delete("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/" + activePlace1.getPlaceId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk());

        assertFalse(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()));

        // Bước 2: gỡ địa điểm chưa lưu -> 404
        mockMvc.perform(delete("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/" + activePlace2.getPlaceId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isNotFound());
        });
        step("TC-API-ITN-33 buoc 5", () -> {
            setUp();
        // Bước 1: dựng lịch trình B của người khác, một ngày + hoạt động tham chiếu activePlace1
        Itinerary itineraryB = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Lịch trình B")
                .description("Hành trình của người dùng khác")
                .location("TP. Hồ Chí Minh")
                .user(otherUser)
                .status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC)
                .totalDays(1)
                .build());

        ItineraryDay day = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(1)
                .date(LocalDate.now())
                .build());

        Activity activity = activityRepository.save(Activity.builder()
                .itineraryDay(day)
                .place(activePlace1)
                .name("Tham quan Chợ Bến Thành")
                .description("Mua sắm đặc sản")
                .startTime(LocalTime.of(9, 0))
                .endTime(LocalTime.of(11, 0))
                .cost(new BigDecimal("100000.00"))
                .displayOrder(1)
                .build());

        savePlaceDirectly(publicItinerary, activePlace1);
        savePlaceDirectly(itineraryB, activePlace1);

        // Bước 2: gỡ liên kết ở lịch trình A -> 200
        mockMvc.perform(delete("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/" + activePlace1.getPlaceId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk());

        // Bước 3: bản ghi Place vẫn còn và còn ACTIVE
        Optional<Place> placeAfterDelete = placeRepository.findById(activePlace1.getPlaceId());
        assertTrue(placeAfterDelete.isPresent(), "Bản ghi Place vẫn phải tồn tại sau khi gỡ khỏi lịch trình");
        assertEquals(PlaceStatus.ACTIVE, placeAfterDelete.get().getStatus());

        // Bước 4: Activity giữ nguyên canonical_place_id
        Optional<Activity> activityAfter = activityRepository.findById(activity.getActivityId());
        assertTrue(activityAfter.isPresent(), "Activity vẫn phải tồn tại sau khi gỡ địa điểm lưu");
        assertNotNull(activityAfter.get().getPlace(), "canonical_place_id của Activity không được bị ảnh hưởng");
        assertEquals(activePlace1.getPlaceId(), activityAfter.get().getPlace().getPlaceId());

        // Bước 5: liên kết của lịch trình A mất, lịch trình B còn nguyên
        assertFalse(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()));
        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                itineraryB.getItineraryId(), activePlace1.getPlaceId()));
        });
        step("TC-API-ITN-34 buoc 6", () -> {
            setUp();
        // Bước 1: non-owner lưu địa điểm -> 403
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .header("Authorization", otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isForbidden());

        // Bước 2: non-owner gỡ địa điểm đã lưu -> 403
        savePlaceDirectly(publicItinerary, activePlace1);

        mockMvc.perform(delete("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/" + activePlace1.getPlaceId())
                        .header("Authorization", otherToken))
                .andExpect(status().isForbidden());

        // Bước 3: khách không token lưu địa điểm -> 401
        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/places")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(activePlace1.getPlaceId())))
                .andExpect(status().isUnauthorized());

        // Bước 4: khách không token gỡ địa điểm -> 401
        mockMvc.perform(delete("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/" + activePlace1.getPlaceId()))
                .andExpect(status().isUnauthorized());
        });
    }


    @Test
    @DisplayName("TC-API-ITN-35: Kiểm soát đọc danh sách địa điểm đã lưu của lịch trình PRIVATE — chủ sở hữu xem được, người khác và khách đều bị 403")
    void savedPlacesOfPrivateItineraryAreOwnerOnly() throws Exception {
        savePlaceDirectly(privateItinerary, activePlace1);

        // Bước 1: chủ sở hữu xem được 1 địa điểm
        mockMvc.perform(get("/api/itineraries/" + privateItinerary.getItineraryId() + "/places")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Bước 2: người dùng khác -> 403
        mockMvc.perform(get("/api/itineraries/" + privateItinerary.getItineraryId() + "/places")
                        .header("Authorization", otherToken))
                .andExpect(status().isForbidden());

        // Bước 3: khách không token -> 403
        mockMvc.perform(get("/api/itineraries/" + privateItinerary.getItineraryId() + "/places"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-API-ITN-36: Tự động gắn địa điểm qua hoạt động — GET /places/all bù địa điểm từ activity khi itinerary_places trống và POST activity kèm canonicalPlaceId tự đăng ký thêm liên kết mới")
    void activityDrivenItineraryPlaceBackfillAndAutoLink() throws Exception {
        // Bước 1: itinerary_places trống nhưng lịch trình có hoạt động gắn place2 -> backfill từ activity
        ItineraryDay day = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(publicItinerary)
                .dayNumber(1)
                .date(LocalDate.now())
                .build());

        activityRepository.save(Activity.builder()
                .itineraryDay(day)
                .place(activePlace2)
                .name("Check-in Nhà thờ Đức Bà")
                .startTime(LocalTime.of(14, 0))
                .endTime(LocalTime.of(15, 30))
                .cost(BigDecimal.ZERO)
                .displayOrder(1)
                .build());

        itineraryPlaceRepository.deleteAll();

        mockMvc.perform(get("/api/itineraries/" + publicItinerary.getItineraryId() + "/places/all")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].place.placeId").value(activePlace2.getPlaceId()));

        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace2.getPlaceId()));

        // Bước 2: tạo hoạt động mới qua API với canonicalPlaceId -> place1 cũng được đăng ký vào itinerary_places
        String json = "{\n" +
                "  \"name\": \"Khám phá Chợ Bến Thành\",\n" +
                "  \"startTime\": \"09:00\",\n" +
                "  \"endTime\": \"11:00\",\n" +
                "  \"canonicalPlaceId\": " + activePlace1.getPlaceId() + "\n" +
                "}";

        mockMvc.perform(post("/api/itineraries/" + publicItinerary.getItineraryId() + "/days/" + day.getDayId() + "/activities")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated());

        assertTrue(itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(
                publicItinerary.getItineraryId(), activePlace1.getPlaceId()),
                "Adding activity must automatically register the place in itinerary_places");
    }
}
