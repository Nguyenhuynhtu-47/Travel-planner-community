package Travel_Planner.Travel_Planner.api.itinerary;

import Travel_Planner.Travel_Planner.model.Favorite;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.Rating;
import Travel_Planner.Travel_Planner.model.SavedItinerary;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.FavoriteRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.RatingRepository;
import Travel_Planner.Travel_Planner.repository.SavedItineraryRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class FavoriteControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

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
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User authorUser;
    private User regularUser;
    private String userToken;
    private String authorToken;
    private Itinerary publicItinerary;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        TestDatabaseCleaner.clean(jdbcTemplate);

        authorUser = userRepository.save(User.builder()
                .username("author_fav")
                .password(passwordEncoder.encode("Password123!"))
                .email("author_fav@example.com")
                .fullName("Author Fav")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        regularUser = userRepository.save(User.builder()
                .username("regular_fav")
                .password(passwordEncoder.encode("Password123!"))
                .email("regular_fav@example.com")
                .fullName("Regular User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        userToken = jwtTokenProvider.generateToken(regularUser);
        authorToken = jwtTokenProvider.generateToken(authorUser);

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .title("Hành trình Sapa 2N1Đ")
                .location("Sapa")
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Khám phá").active(true).build())
                .description("Ngắm mây Fansipan")
                .coverImage("https://example.com/sapa.jpg")
                .budget(new BigDecimal("1800000"))
                .totalDays(2)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .user(authorUser)
                .viewCount(5)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private Itinerary saveItinerary(String title, Visibility visibility, ItineraryStatus status) {
        return itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title(title)
                .location(title)
                .budget(BigDecimal.ZERO)
                .totalDays(1)
                .visibility(visibility)
                .status(status)
                .user(authorUser)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    

    

    

    

    @Test
    @DisplayName("TC-API-ITN-05: Danh sách yêu thích của người dùng — GET /api/user/favorites ẩn lặng lịch trình DELETED nhưng vẫn giữ bản ghi favorite, sau đó trả đúng bản ghi PUBLIC đang khả dụng")
    void getUserFavoritesHidesUnavailableItinerariesButPaginatesAvailableOnes() throws Exception {
        // Bước 1: yêu thích một lịch trình đã xóa -> bản ghi vẫn nằm trong DB
        Itinerary deletedItin = saveItinerary("Deleted favorited trip", Visibility.PUBLIC, ItineraryStatus.DELETED);
        favoriteRepository.save(Favorite.builder()
                .user(regularUser)
                .itinerary(deletedItin)
                .createdAt(LocalDateTime.now())
                .build());

        assertEquals(1, favoriteRepository.findByUser_UserIdOrderByCreatedAtDesc(regularUser.getUserId()).size());

        // Bước 2: danh sách công khai lọc bỏ lịch trình DELETED
        mockMvc.perform(get("/api/user/favorites")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        // Bước 3: thêm yêu thích lịch trình PUBLIC -> phân trang trả đúng một phần tử đang hiển thị
        favoriteRepository.save(Favorite.builder()
                .user(regularUser)
                .itinerary(publicItinerary)
                .createdAt(LocalDateTime.now())
                .build());

        mockMvc.perform(get("/api/user/favorites?page=0&size=10")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].itineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

    @Test
    @DisplayName("TC-API-ITN-01: [checkpoint matrix] gom TC-API-ITN-01,02,03,04,06 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_01() throws Exception {
        step("TC-API-ITN-01 buoc 1", () -> {
            setUp();
        mockMvc.perform(post("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.favorited").value(true))
                .andExpect(jsonPath("$.favoriteCount").value(1));

        Itinerary updated = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, updated.getFavoriteCount());
        });
        step("TC-API-ITN-02 buoc 2", () -> {
            setUp();
        // Bước 1: lần thích đầu tiên -> 201 Created
        mockMvc.perform(post("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isCreated());

        // Bước 2: thích lặp lại -> 200 OK, counters giữ nguyên
        mockMvc.perform(post("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorited").value(true))
                .andExpect(jsonPath("$.favoriteCount").value(1));

        // Bước 3: ràng buộc một người chỉ có một bản ghi yêu thích cho mỗi lịch trình
        assertEquals(1, favoriteRepository.countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
        });
        step("TC-API-ITN-03 buoc 3", () -> {
            setUp();
        // Bước 1: tác giả tự thêm lịch trình của mình vào danh sách yêu thích -> 400
        mockMvc.perform(post("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bạn không thể tự thêm lịch trình của mình vào danh sách yêu thích"));

        // Bước 2: lịch trình PRIVATE của người khác không tồn tại với user -> 404
        Itinerary privateItin = saveItinerary("Private trip", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        mockMvc.perform(post("/api/itineraries/{id}/favorites", privateItin.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound());

        // Bước 3: lịch trình DELETED -> 404
        Itinerary deletedItin = saveItinerary("Deleted trip", Visibility.PUBLIC, ItineraryStatus.DELETED);
        mockMvc.perform(post("/api/itineraries/{id}/favorites", deletedItin.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound());
        });
        step("TC-API-ITN-04 buoc 4", () -> {
            setUp();
        // Bước 1: dựng trạng thái đã thích (1 bản ghi favorite, counter = 1)
        favoriteRepository.save(Favorite.builder()
                .user(regularUser)
                .itinerary(publicItinerary)
                .createdAt(LocalDateTime.now())
                .build());
        publicItinerary.setFavoriteCount(1);
        itineraryRepository.save(publicItinerary);

        // Bước 2: bỏ thích -> 200, favorited=false, counter giảm về 0 cả trên API lẫn database
        mockMvc.perform(delete("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorited").value(false))
                .andExpect(jsonPath("$.favoriteCount").value(0));

        Itinerary updated = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(0, updated.getFavoriteCount());

        // Bước 3: bỏ thích lần nữa khi không còn bản ghi -> 200 idempotent, counter vẫn 0
        mockMvc.perform(delete("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorited").value(false))
                .andExpect(jsonPath("$.favoriteCount").value(0));
        });
        step("TC-API-ITN-06 buoc 5", () -> {
            setUp();
        // Bước 1: thêm yêu thích không token -> 401
        mockMvc.perform(post("/api/itineraries/{id}/favorites", publicItinerary.getItineraryId()))
                .andExpect(status().isUnauthorized());

        // Bước 2: đọc danh sách yêu thích không token -> 401
        mockMvc.perform(get("/api/user/favorites"))
                .andExpect(status().isUnauthorized());
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class RatingControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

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
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User authorUser;
    private User raterUser;
    private User bannedUser;
    private String raterToken;
    private String authorToken;
    private String bannedToken;
    private Itinerary publicItinerary;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        TestDatabaseCleaner.clean(jdbcTemplate);

        authorUser = userRepository.save(User.builder()
                .username("author1")
                .password(passwordEncoder.encode("Password123!"))
                .email("author1@example.com")
                .fullName("Author One")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        raterUser = userRepository.save(User.builder()
                .username("rater1")
                .password(passwordEncoder.encode("Password123!"))
                .email("rater1@example.com")
                .fullName("Rater One")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        bannedUser = userRepository.save(User.builder()
                .username("banneduser")
                .password(passwordEncoder.encode("Password123!"))
                .email("banned@example.com")
                .fullName("Banned User")
                .role(Role.USER)
                .status(UserStatus.BANNED)
                .emailVerified(true)
                .build());

        raterToken = jwtTokenProvider.generateToken(raterUser);
        authorToken = jwtTokenProvider.generateToken(authorUser);
        bannedToken = jwtTokenProvider.generateToken(bannedUser);

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .title("Chuyến đi Đà Lạt 3N2Đ")
                .location("Đà Lạt")
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Khám phá").active(true).build())
                .description("Lịch trình khám phá Đà Lạt mộng mơ")
                .coverImage("https://example.com/dalat.jpg")
                .budget(new BigDecimal("2500000"))
                .totalDays(3)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .user(authorUser)
                .viewCount(10)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private Itinerary saveItinerary(String title, Visibility visibility, ItineraryStatus status) {
        return itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title(title)
                .location(title)
                .budget(BigDecimal.ZERO)
                .totalDays(1)
                .visibility(visibility)
                .status(status)
                .user(authorUser)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    

    

    

    

    

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

    @Test
    @DisplayName("TC-API-ITN-37: [checkpoint matrix] gom API-ITN-37,API-ITN-38,API-ITN-39,API-ITN-40,API-ITN-41,API-ITN-42 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_37() throws Exception {
        step("TC-API-ITN-37 buoc 1", () -> {
            setUp();
        // Bước 1: chấm điểm lần đầu -> 201 Created, counter tăng
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(5))
                .andExpect(jsonPath("$.averageRating").value(5.0))
                .andExpect(jsonPath("$.ratingCount").value(1));

        Itinerary afterFirst = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, afterFirst.getRatingCount());

        // Bước 2: chấm lại điểm 4 -> 200 OK, điểm và trung bình đổi, counter giữ nguyên
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(4))
                .andExpect(jsonPath("$.averageRating").value(4.0))
                .andExpect(jsonPath("$.ratingCount").value(1));

        Itinerary afterReRate = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(1, afterReRate.getRatingCount());
        assertEquals(1, ratingRepository.countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
        });
        step("TC-API-ITN-38 buoc 2", () -> {
            setUp();
        // Bước 1: tác giả tự đánh giá lịch trình của mình -> 400
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bạn không thể tự đánh giá lịch trình của chính mình"));

        // Bước 2: score = 0 (dưới cận dưới) -> 400
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 0}"))
                .andExpect(status().isBadRequest());

        // Bước 3: score = 6 (trên cận trên) -> 400
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 6}"))
                .andExpect(status().isBadRequest());
        });
        step("TC-API-ITN-39 buoc 3", () -> {
            setUp();
        // Bước 1: lịch trình PRIVATE của người khác -> 404
        Itinerary privateItinerary = saveItinerary("Private trip", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        mockMvc.perform(post("/api/itineraries/{id}/ratings", privateItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isNotFound());

        // Bước 2: lịch trình DELETED -> 404
        Itinerary deletedItinerary = saveItinerary("Deleted trip", Visibility.PUBLIC, ItineraryStatus.DELETED);
        mockMvc.perform(post("/api/itineraries/{id}/ratings", deletedItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isNotFound());
        });
        step("TC-API-ITN-40 buoc 4", () -> {
            setUp();
        // Bước 1: không có Authorization -> 401
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isUnauthorized());

        // Bước 2: token của user BANNED -> bộ lọc an toàn từ chối 401
        mockMvc.perform(post("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + bannedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5}"))
                .andExpect(status().isUnauthorized());
        });
        step("TC-API-ITN-41 buoc 5", () -> {
            setUp();
        // Bước 1: user đã chấm lịch trình công khai
        ratingRepository.save(Rating.builder()
                .user(raterUser)
                .itinerary(publicItinerary)
                .score(5)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        mockMvc.perform(get("/api/itineraries/{id}/ratings/me", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rated").value(true))
                .andExpect(jsonPath("$.score").value(5))
                .andExpect(jsonPath("$.itineraryId").value(publicItinerary.getItineraryId()));

        // Bước 2: summary công khai cho khách không token — trung bình, số lượt và phân bố sao
        mockMvc.perform(get("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.averageRating").value(5.0))
                .andExpect(jsonPath("$.ratingCount").value(1))
                .andExpect(jsonPath("$.starCounts.5").value(1))
                .andExpect(jsonPath("$.starCounts.4").value(0));

        // Bước 3: lịch trình khác chưa được user này chấm -> rated false, score null
        Itinerary unratedItinerary = saveItinerary("Unrated trip", Visibility.PUBLIC, ItineraryStatus.ACTIVE);
        mockMvc.perform(get("/api/itineraries/{id}/ratings/me", unratedItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rated").value(false))
                .andExpect(jsonPath("$.score").value(nullValue()));
        });
        step("TC-API-ITN-42 buoc 6", () -> {
            setUp();
        // Bước 1: dựng trạng thái đã chấm và counter đã ghi nhận
        ratingRepository.save(Rating.builder()
                .user(raterUser)
                .itinerary(publicItinerary)
                .score(5)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
        publicItinerary.setRatingCount(1);
        itineraryRepository.save(publicItinerary);

        // Bước 2: xóa đánh giá -> 200, ratingCount = 0 cả response lẫn database
        mockMvc.perform(delete("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã xóa đánh giá thành công"))
                .andExpect(jsonPath("$.ratingCount").value(0));

        Itinerary updated = itineraryRepository.findById(publicItinerary.getItineraryId()).orElseThrow();
        assertEquals(0, updated.getRatingCount());

        // Bước 3: xóa lại khi bản ghi không còn -> 404
        mockMvc.perform(delete("/api/itineraries/{id}/ratings", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + raterToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Bạn chưa đánh giá lịch trình này"));
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class SavedItineraryControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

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
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private User authorUser;
    private User regularUser;
    private String userToken;
    private String authorToken;
    private Itinerary publicItinerary;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        TestDatabaseCleaner.clean(jdbcTemplate);

        authorUser = userRepository.save(User.builder()
                .username("author_save")
                .password(passwordEncoder.encode("Password123!"))
                .email("author_save@example.com")
                .fullName("Author Save")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        regularUser = userRepository.save(User.builder()
                .username("regular_save")
                .password(passwordEncoder.encode("Password123!"))
                .email("regular_save@example.com")
                .fullName("Regular User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        userToken = jwtTokenProvider.generateToken(regularUser);
        authorToken = jwtTokenProvider.generateToken(authorUser);

        publicItinerary = itineraryRepository.save(Itinerary.builder()
                .title("Khám phá Huế 3N2Đ")
                .location("Huế")
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L)
                        .name("Văn hóa").active(true).build())
                .description("Di tích cố đô Huế")
                .coverImage("https://example.com/hue.jpg")
                .budget(new BigDecimal("2000000"))
                .totalDays(3)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .user(authorUser)
                .viewCount(12)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private Itinerary saveItinerary(String title, Visibility visibility, ItineraryStatus status) {
        return itineraryRepository.save(Itinerary.builder()
                .title(title)
                .location(title)
                .category(publicItinerary.getCategory())
                .budget(BigDecimal.ZERO)
                .totalDays(1)
                .visibility(visibility)
                .status(status)
                .user(authorUser)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    private void saveDirectly(User user, Itinerary itinerary) {
        savedItineraryRepository.save(SavedItinerary.builder()
                .user(user)
                .itinerary(itinerary)
                .createdAt(LocalDateTime.now())
                .build());
    }

    @Test
    @DisplayName("TC-API-ITN-43: Lưu lịch trình vào bộ sưu tập — POST /api/itineraries/{id}/save lần đầu → 201 kèm saveId; lưu lặp lại → 200 idempotent và chỉ một bản ghi")
    void saveItineraryFirstTimeAndDuplicateAreIdempotent() throws Exception {
        // Bước 1: lưu lần đầu -> 201 Created + bản ghi tồn tại trong DB
        mockMvc.perform(post("/api/itineraries/{id}/save", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.itineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.saveId").isNumber());

        assertTrue(savedItineraryRepository.existsByUser_UserIdAndItinerary_ItineraryId(
                regularUser.getUserId(), publicItinerary.getItineraryId()));

        // Bước 2: lưu trùng -> 200 OK, saved vẫn true, số bản ghi không tăng
        mockMvc.perform(post("/api/itineraries/{id}/save", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true));

        assertEquals(1, savedItineraryRepository
                .countByItinerary_ItineraryId(publicItinerary.getItineraryId()));
    }

    @Test
    @DisplayName("TC-API-ITN-44: Tác giả tự lưu lịch trình của mình — POST /save trên bản PUBLIC → 201; trên bản PRIVATE chưa công khai → 400 kèm hướng dẫn công khai")
    void authorSavingOwnItineraryDependsOnVisibility() throws Exception {
        // Bước 1: tác giả lưu lịch trình công khai của chính mình -> 201
        mockMvc.perform(post("/api/itineraries/{id}/save", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saved").value(true));

        // Bước 2: tác giả lưu bản nháp PRIVATE -> 400 vì chỉ lịch trình PUBLIC mới lưu được
        Itinerary privateItin = saveItinerary("Bản thảo riêng tư", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        mockMvc.perform(post("/api/itineraries/{id}/save", privateItin.getItineraryId())
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Chỉ có thể lưu các lịch trình đang ở trạng thái công khai (PUBLIC). Vui lòng công khai lịch trình trước khi lưu vào Bộ sưu tập."));
    }

    @Test
    @DisplayName("TC-API-ITN-45: Lưu lịch trình không khả dụng — người khác POST /save vào lịch trình PRIVATE hoặc DELETED của tác giả → 404 Not Found")
    void savingUnavailableItineraryReturnsNotFound() throws Exception {
        // Bước 1: lịch trình PRIVATE của người khác -> 404
        Itinerary privateItin = saveItinerary("Lịch trình riêng tư", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        mockMvc.perform(post("/api/itineraries/{id}/save", privateItin.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound());

        // Bước 2: lịch trình đã xóa mềm -> 404
        Itinerary deletedItin = saveItinerary("Lịch trình đã xóa", Visibility.PUBLIC, ItineraryStatus.DELETED);
        mockMvc.perform(post("/api/itineraries/{id}/save", deletedItin.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-API-ITN-46: Bỏ lưu khỏi bộ sưu tập — DELETE /api/itineraries/{id}/save khi đã lưu → 200 saved=false và xóa bản ghi; khi chưa lưu → 200 idempotent")
    void unsaveItineraryRemovesRecordAndStaysIdempotent() throws Exception {
        // Bước 1: dựng trạng thái đã lưu
        saveDirectly(regularUser, publicItinerary);

        // Bước 2: bỏ lưu -> 200, saved=false, bản ghi biến mất
        mockMvc.perform(delete("/api/itineraries/{id}/save", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false));

        assertEquals(0, savedItineraryRepository
                .countByItinerary_ItineraryId(publicItinerary.getItineraryId()));

        // Bước 3: bỏ lưu lần nữa khi không còn bản ghi -> 200 idempotent
        mockMvc.perform(delete("/api/itineraries/{id}/save", publicItinerary.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false));
    }

    @Test
    @DisplayName("TC-API-ITN-47: Danh sách đã lưu — GET /api/user/saved-itineraries phân trang đúng bản ghi khả dụng, ẩn lặng lịch trình DELETED nhưng tự hiển thị lại khi lịch trình được khôi phục")
    void savedListFiltersUnavailableItinerariesAndReflectsRestore() throws Exception {
        // Bước 1: một bản ghi đã lưu cho lịch trình PUBLIC -> phân trang trả đúng một phần tử
        saveDirectly(regularUser, publicItinerary);

        mockMvc.perform(get("/api/user/saved-itineraries?page=0&size=10")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].itineraryId").value(publicItinerary.getItineraryId()))
                .andExpect(jsonPath("$.totalElements").value(1));

        // Bước 2: lưu thêm lịch trình đã xóa -> bị lọc lặng khỏi danh sách
        Itinerary deletedItin = saveItinerary("Lịch trình đã xóa sau khi lưu", Visibility.PUBLIC,
                ItineraryStatus.DELETED);
        saveDirectly(regularUser, deletedItin);

        mockMvc.perform(get("/api/user/saved-itineraries")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[*].itineraryId", not(hasItem(deletedItin.getItineraryId()))));

        // Bước 3: lịch trình DELETED khác đã lưu vẫn ẩn, nhưng khôi phục ACTIVE thì hiện lại mà không cần lưu lại
        Itinerary restoredItin = saveItinerary("Lịch trình tạm ẩn", Visibility.PUBLIC, ItineraryStatus.DELETED);
        saveDirectly(regularUser, restoredItin);

        mockMvc.perform(get("/api/user/saved-itineraries")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[*].itineraryId", not(hasItem(restoredItin.getItineraryId()))));

        restoredItin.setStatus(ItineraryStatus.ACTIVE);
        itineraryRepository.save(restoredItin);

        mockMvc.perform(get("/api/user/saved-itineraries")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].itineraryId", hasItems(
                        publicItinerary.getItineraryId(), restoredItin.getItineraryId())));
    }

    @Test
    @DisplayName("TC-API-ITN-48: Yêu cầu xác thực endpoint bộ sưu tập — khách không token gọi POST /api/itineraries/{id}/save hoặc GET /api/user/saved-itineraries → 401 Unauthorized")
    void savedItineraryEndpointsRejectUnauthenticatedAccess() throws Exception {
        // Bước 1: lưu không token -> 401
        mockMvc.perform(post("/api/itineraries/{id}/save", publicItinerary.getItineraryId()))
                .andExpect(status().isUnauthorized());

        // Bước 2: đọc danh sách không token -> 401
        mockMvc.perform(get("/api/user/saved-itineraries"))
                .andExpect(status().isUnauthorized());
    }
}
