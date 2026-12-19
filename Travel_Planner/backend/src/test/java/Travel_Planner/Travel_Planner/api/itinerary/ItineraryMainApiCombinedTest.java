package Travel_Planner.Travel_Planner.api.itinerary;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.Rating;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.FavoriteRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.RatingRepository;
import Travel_Planner.Travel_Planner.repository.SavedItineraryRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import Travel_Planner.Travel_Planner.support.fixtures.ItineraryCategoryFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class ItineraryControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Autowired
    private ItineraryCategoryRepository itineraryCategoryRepository;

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

    private User activeUser;
    private User bannedUser;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        TestDatabaseCleaner.clean(jdbcTemplate);
        ItineraryCategoryFixtures.ensureDefaultCategories(itineraryCategoryRepository);

        activeUser = userRepository.save(User.builder()
                .username("traveler1")
                .password(passwordEncoder.encode("Password123!"))
                .email("traveler1@example.com")
                .fullName("Nguyen Van A")
                .avatar("https://example.com/avatar1.jpg")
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
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private Itinerary createItinerary(String title, String location, String categoryName, String description,
                                      BigDecimal budget, Integer totalDays, Visibility visibility,
                                      ItineraryStatus status, User owner) {
        return itineraryRepository.save(Itinerary.builder()
                .title(title)
                .location(location)
                .category(itineraryCategoryRepository.findByNameIgnoreCase(canonicalCategoryName(categoryName)).orElseThrow())
                .description(description)
                .coverImage("https://example.com/cover.jpg")
                .budget(budget)
                .totalDays(totalDays)
                .visibility(visibility)
                .status(status)
                .viewCount(100)
                .favoriteCount(20)
                .ratingCount(2)
                .user(owner)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());
    }

    private String canonicalCategoryName(String oldFixtureLabel) {
        return switch (oldFixtureLabel.toLowerCase()) {
            case "kham pha", "phuot", "khám phá thiên nhiên" -> "Khám phá thiên nhiên";
            case "nghi duong", "nghỉ dưỡng" -> "Nghỉ dưỡng";
            case "am thuc", "ẩm thực" -> "Ẩm thực";
            case "van hoa", "văn hóa – lịch sử" -> "Văn hóa – lịch sử";
            default -> "Khác";
        };
    }

    private String categoryId(String name) {
        return itineraryCategoryRepository.findByNameIgnoreCase(name).orElseThrow()
                .getCategoryId().toString();
    }

    private User createOtherUser(String username) {
        return userRepository.save(User.builder()
                .username(username)
                .password(passwordEncoder.encode("Password123!"))
                .email(username + "@example.com")
                .fullName(username)
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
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
    @DisplayName("TC-API-ITN-13: [checkpoint matrix] gom API-ITN-13,API-ITN-14,API-ITN-15,API-ITN-16,API-ITN-17,API-ITN-18,API-ITN-19 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_13() throws Exception {
        step("TC-API-ITN-13 buoc 1", () -> {
            setUp();
        createItinerary("Chuyen di Da Lat", "Da Lat", "Nghi duong", "Mo ta",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        // Bước 1: khách không token vẫn đọc được feed công khai kèm metadata phân trang
        mockMvc.perform(get("/api/itineraries")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Chuyen di Da Lat"))
                .andExpect(jsonPath("$.content[0].location").value("Da Lat"))
                .andExpect(jsonPath("$.content[0].creator.username").value("traveler1"))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.pageSize").value(10))
                .andExpect(jsonPath("$.totalElements").value(1));

        // Bước 2: người dùng có token hợp lệ cũng nhận 200 và thấy lịch trình mới trong feed
        createItinerary("Chuyen di Ha Noi", "Ha Noi", "Am thuc", "Pho va bun cha",
                new BigDecimal("3000000.00"), 4, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries")
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(activeUser))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].title", hasItem("Chuyen di Ha Noi")));

        // Bước 3: size vượt trần bị giới hạn còn 50
        mockMvc.perform(get("/api/itineraries").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageSize").value(50));

        // Bước 4: page âm được chuẩn hóa về 0
        mockMvc.perform(get("/api/itineraries").param("page", "-5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageNumber").value(0));
        });
        step("TC-API-ITN-14 buoc 2", () -> {
            setUp();
        // Bước 1: loại lịch trình PRIVATE
        createItinerary("Public Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Private Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PRIVATE, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Public Trip"));

        // Bước 2: loại lịch trình HIDDEN
        createItinerary("Hidden Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.HIDDEN, activeUser);

        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Public Trip"));

        // Bước 3: loại lịch trình DELETED
        createItinerary("Deleted Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.DELETED, activeUser);

        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Public Trip"));

        // Bước 4: loại lịch trình của tác giả đang bị khóa
        createItinerary("Spam Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, bannedUser);

        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Public Trip"));
        });
        step("TC-API-ITN-15 buoc 3", () -> {
            setUp();
        // Bước 1: từ khóa khớp từng trường riêng lẻ
        createItinerary("Sapa Mua Lua Chin", "Lao Cai", "Kham pha", "Ruong bac thang dep",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Vung Tau Cuoi Tuan", "Ba Ria", "Nghi duong", "Tam bien an hai san",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("keyword", "Sapa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Sapa Mua Lua Chin"));

        mockMvc.perform(get("/api/itineraries").param("keyword", "Lao Cai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/itineraries").param("keyword", "thiên nhiên"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/itineraries").param("keyword", "hai san"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Vung Tau Cuoi Tuan"));

        // Bước 2: từ khóa chỉ chứa khoảng trắng được coi là bỏ lọc -> trả toàn bộ lịch trình khả dụng
        createItinerary("Trip 1", "Loc 1", "Theme 1", "Desc 1",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Trip 2", "Loc 2", "Theme 2", "Desc 2",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("keyword", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        // Bước 3: ký tự % chỉ khớp dấu % theo nghĩa đen, không khớp toàn bộ
        createItinerary("Giam 50% Chi Phi", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Normal Trip Without Percent", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("keyword", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Giam 50% Chi Phi"));

        // Bước 4: ký tự _ chỉ khớp dấu gạch dưới theo nghĩa đen
        createItinerary("Trip_With_Underscore", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("keyword", "_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip_With_Underscore"));

        // Bước 5: tìm tiếng Việt có dấu không phân biệt hoa thường trên title, description và location
        createItinerary("Đà Lạt Thành Phố Sương Mù", "Đà Lạt", "Nghỉ dưỡng", "Thưởng thức bánh tráng nướng",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("keyword", "đà lạt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Đà Lạt Thành Phố Sương Mù"));

        mockMvc.perform(get("/api/itineraries").param("keyword", "Đà Lạt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/itineraries").param("keyword", "bánh tráng"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/itineraries").param("location", "Đà Lạt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        });
        step("TC-API-ITN-16 buoc 4", () -> {
            setUp();
        // Bước 1: dataset hai lịch trình khác nhau về location, category, budget và số ngày
        createItinerary("Trip A", "Hue", "Van hoa", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Trip B", "Hoi An", "Am thuc", "Desc",
                new BigDecimal("3500000.00"), 4, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("location", "Hue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip A"));

        mockMvc.perform(get("/api/itineraries").param("categoryId", categoryId("Ẩm thực")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip B"));

        mockMvc.perform(get("/api/itineraries")
                        .param("minBudget", "1000000")
                        .param("maxBudget", "2000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip A"));

        mockMvc.perform(get("/api/itineraries")
                        .param("minDays", "3")
                        .param("maxDays", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip B"));

        // Bước 2: phối hợp location + category + minBudget + minDays -> chỉ một lịch trình thỏa mọi điều kiện
        createItinerary("Target Trip", "Da Lat", "Nghi duong", "Desc",
                new BigDecimal("2500000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Other Trip", "Da Lat", "Phuot", "Desc",
                new BigDecimal("1500000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries")
                        .param("location", "Da Lat")
                        .param("categoryId", categoryId("Nghỉ dưỡng"))
                        .param("minBudget", "2000000")
                        .param("minDays", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Target Trip"));
        });
        step("TC-API-ITN-17 buoc 5", () -> {
            setUp();
        // Bước 1..4: các khoảng tham số không hợp lệ đều 400
        mockMvc.perform(get("/api/itineraries").param("minBudget", "-100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Ngân sách tối thiểu không được nhỏ hơn 0"));

        mockMvc.perform(get("/api/itineraries")
                        .param("minBudget", "5000000")
                        .param("maxBudget", "1000000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Ngân sách tối đa phải lớn hơn hoặc bằng ngân sách tối thiểu"));

        mockMvc.perform(get("/api/itineraries").param("minDays", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Số ngày tối thiểu phải lớn hơn hoặc bằng 1"));

        mockMvc.perform(get("/api/itineraries")
                        .param("minDays", "5")
                        .param("maxDays", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Số ngày tối đa phải lớn hơn hoặc bằng số ngày tối thiểu"));

        // Bước 5: dataset có điểm cao, điểm thấp và chưa đánh giá
        Itinerary highRated = createItinerary("High Rated", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        Itinerary lowRated = createItinerary("Low Rated", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Unrated", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        ratingRepository.save(Rating.builder().user(activeUser).itinerary(highRated).score(5).build());
        ratingRepository.save(Rating.builder().user(activeUser).itinerary(lowRated).score(2).build());

        // Bước 6: minRating=4.0 chỉ giữ lịch trình điểm 5
        mockMvc.perform(get("/api/itineraries").param("minRating", "4.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("High Rated"));

        // Bước 7: minRating=2.0 giữ cả hai lịch trình đã được đánh giá
        mockMvc.perform(get("/api/itineraries").param("minRating", "2.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Bước 8..9: minRating ngoài khoảng 1.0..5.0 -> 400
        mockMvc.perform(get("/api/itineraries").param("minRating", "0.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Điểm đánh giá tối thiểu phải từ 1.0 đến 5.0"));

        mockMvc.perform(get("/api/itineraries").param("minRating", "5.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Điểm đánh giá tối thiểu phải từ 1.0 đến 5.0"));
        });
        step("TC-API-ITN-18 buoc 6", () -> {
            setUp();
        // Bước 1..4: sắp xếp hai lịch trình chênh nhau về budget và số ngày
        createItinerary("Cheap Trip", "Loc A", "Theme", "Desc",
                new BigDecimal("1000000.00"), 5, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Expensive Trip", "Loc B", "Theme", "Desc",
                new BigDecimal("5000000.00"), 1, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries").param("sort", "budget,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Cheap Trip"))
                .andExpect(jsonPath("$.content[1].title").value("Expensive Trip"));

        mockMvc.perform(get("/api/itineraries").param("sort", "budget,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Expensive Trip"))
                .andExpect(jsonPath("$.content[1].title").value("Cheap Trip"));

        mockMvc.perform(get("/api/itineraries").param("sort", "totalDays,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Expensive Trip"))
                .andExpect(jsonPath("$.content[1].title").value("Cheap Trip"));

        mockMvc.perform(get("/api/itineraries").param("sort", "unsupportedProperty,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Bước 5: ba lịch trình trùng budget -> phân trang không trùng/lạc phần tử giữa các trang
        createItinerary("Trip Identical Budget 1", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Trip Identical Budget 2", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);
        createItinerary("Trip Identical Budget 3", "Loc", "Theme", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries")
                        .param("keyword", "Identical")
                        .param("sort", "budget,asc")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/itineraries")
                        .param("keyword", "Identical")
                        .param("sort", "budget,asc")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.last").value(true));

        // Bước 6: size > 50 giới hạn còn 50, page âm quy về 0
        mockMvc.perform(get("/api/itineraries").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageSize").value(50));
        });
        step("TC-API-ITN-19 buoc 7", () -> {
            setUp();
        // Bước 1: creator summary không rò rỉ trường nhạy cảm
        createItinerary("Sample Trip", "Da Nang", "Bien", "Desc",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].creator.userId").value(activeUser.getUserId()))
                .andExpect(jsonPath("$.content[0].creator.username").value("traveler1"))
                .andExpect(jsonPath("$.content[0].creator.fullName").value("Nguyen Van A"))
                .andExpect(jsonPath("$.content[0].creator.avatar").value("https://example.com/avatar1.jpg"))
                .andExpect(jsonPath("$.content[0].creator.password").doesNotExist())
                .andExpect(jsonPath("$.content[0].creator.email").doesNotExist())
                .andExpect(jsonPath("$.content[0].creator.phone").doesNotExist());

        // Bước 2: hai đánh giá 4 và 5 cho averageRating = 4.5 dù Itinerary.ratingCount fixture đã là 2
        Itinerary itinerary = createItinerary("Rated Trip", "Hue", "Van hoa", "Desc",
                new BigDecimal("1500000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        User reviewer = createOtherUser("reviewer1");

        ratingRepository.save(Rating.builder()
                .user(activeUser)
                .itinerary(itinerary)
                .score(4)
                .build());

        ratingRepository.save(Rating.builder()
                .user(reviewer)
                .itinerary(itinerary)
                .score(5)
                .build());

        mockMvc.perform(get("/api/itineraries").param("keyword", "Rated"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].averageRating").value(4.5));
        });
    }


    

    

    @Test
    @DisplayName("TC-API-ITN-20: [checkpoint matrix] gom API-ITN-20,API-ITN-21,API-ITN-22 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_20() throws Exception {
        step("TC-API-ITN-20 buoc 1", () -> {
            setUp();
        // Bước 1: health check công khai -> 200
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());

        // Bước 2: POST /api/itineraries không token -> 401
        mockMvc.perform(post("/api/itineraries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Bước 3: hồ sơ cá nhân không token -> 401
        mockMvc.perform(get("/api/user/profile"))
                .andExpect(status().isUnauthorized());

        // Bước 4: subpath của lịch trình cũng nằm trong khu vực cần xác thực
        mockMvc.perform(get("/api/itineraries/my-drafts"))
                .andExpect(status().isUnauthorized());

        // Bước 5: token sai/malformed -> khám phá công khai vẫn 200
        String invalidToken = "Bearer invalid.malformed.token";

        mockMvc.perform(get("/api/itineraries")
                        .header("Authorization", invalidToken))
                .andExpect(status().isOk());

        // Bước 6: nhưng route bảo vệ vẫn 401
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", invalidToken))
                .andExpect(status().isUnauthorized());
        });
        step("TC-API-ITN-21 buoc 2", () -> {
            setUp();
        User traveler2 = createOtherUser("traveler2");

        // Bước 1: khách nhận toàn bộ lịch trình gợi ý công khai
        createItinerary("Trip 1", "Loc A", "Nghỉ dưỡng", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, traveler2);
        createItinerary("Trip 2", "Loc B", "Ẩm thực", "Desc",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, traveler2);

        mockMvc.perform(get("/api/itineraries/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2));

        // Bước 2: user đăng nhập không thấy trip của mình và ưu tiên nhóm ngành đã dùng (Nghỉ dưỡng)
        Itinerary myTrip = createItinerary("My Own Trip", "Loc A", "Nghỉ dưỡng", "Desc",
                new BigDecimal("1000000.00"), 2, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        Itinerary recTrip = createItinerary("Other Nghỉ dưỡng Trip", "Loc B", "Nghỉ dưỡng", "Desc",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, traveler2);
        createItinerary("Other Ẩm thực Trip", "Loc C", "Ẩm thực", "Desc",
                new BigDecimal("3000000.00"), 4, Visibility.PUBLIC, ItineraryStatus.ACTIVE, traveler2);

        mockMvc.perform(get("/api/itineraries/recommendations")
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(activeUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].itineraryId").value(recTrip.getItineraryId()))
                .andExpect(jsonPath("$.content[0].title").value("Other Nghỉ dưỡng Trip"))
                .andExpect(jsonPath("$.content[*].itineraryId", not(hasItem(myTrip.getItineraryId()))));
        });
        step("TC-API-ITN-22 buoc 3", () -> {
            setUp();
        // Bước 1: user đã thích/lưu/chấm điểm thì nhận đủ cờ ngữ cảnh
        User detailAuthor = createOtherUser("author_detail");

        Itinerary contextualTrip = createItinerary("Detailed Public Trip", "Da Nang", "Nghỉ dưỡng", "Desc",
                new BigDecimal("2000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, detailAuthor);

        favoriteRepository.save(Travel_Planner.Travel_Planner.model.Favorite.builder()
                .user(activeUser)
                .itinerary(contextualTrip)
                .createdAt(LocalDateTime.now())
                .build());

        savedItineraryRepository.save(Travel_Planner.Travel_Planner.model.SavedItinerary.builder()
                .user(activeUser)
                .itinerary(contextualTrip)
                .createdAt(LocalDateTime.now())
                .build());

        ratingRepository.save(Rating.builder()
                .user(activeUser)
                .itinerary(contextualTrip)
                .score(5)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        mockMvc.perform(get("/api/itineraries/" + contextualTrip.getItineraryId())
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(activeUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itineraryId").value(contextualTrip.getItineraryId()))
                .andExpect(jsonPath("$.isFavorited").value(true))
                .andExpect(jsonPath("$.isSaved").value(true))
                .andExpect(jsonPath("$.userRating").value(5));

        // Bước 2: khách xem hai lượt -> viewCount tăng 101 rồi 102, các cờ ngữ cảnh mặc định
        Itinerary guestTrip = createItinerary("Anonymous Detail Trip", "Nha Trang", "Nghỉ dưỡng", "Desc",
                new BigDecimal("3000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries/" + guestTrip.getItineraryId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itineraryId").value(guestTrip.getItineraryId()))
                .andExpect(jsonPath("$.viewCount").value(101))
                .andExpect(jsonPath("$.isFavorited").value(false))
                .andExpect(jsonPath("$.isSaved").value(false))
                .andExpect(jsonPath("$.userRating").value(nullValue()));

        mockMvc.perform(get("/api/itineraries/" + guestTrip.getItineraryId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(102));

        assertEquals(102, itineraryRepository.findById(guestTrip.getItineraryId()).orElseThrow().getViewCount());

        // Bước 3: chủ sở hữu xem lịch trình của mình -> không cộng viewCount
        Itinerary ownerTrip = createItinerary("Owner Detail Trip", "Nha Trang", "Nghỉ dưỡng", "Desc",
                new BigDecimal("3000000.00"), 3, Visibility.PUBLIC, ItineraryStatus.ACTIVE, activeUser);

        mockMvc.perform(get("/api/itineraries/" + ownerTrip.getItineraryId())
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(activeUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(100));

        assertEquals(100, itineraryRepository.findById(ownerTrip.getItineraryId()).orElseThrow().getViewCount());
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class ItineraryCrudApiTest {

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
    private ItineraryCategoryRepository itineraryCategoryRepository;

    @Autowired
    private ItineraryDayRepository itineraryDayRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private RatingRepository ratingRepository;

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

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        objectMapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        cleanupDatabase();
        ItineraryCategoryFixtures.ensureDefaultCategories(itineraryCategoryRepository);

        ownerUser = userRepository.save(User.builder()
                .username("itinerary_owner")
                .password(passwordEncoder.encode("Password123!"))
                .email("owner@example.com")
                .fullName("Chủ Lịch Trình")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        otherUser = userRepository.save(User.builder()
                .username("itinerary_other")
                .password(passwordEncoder.encode("Password123!"))
                .email("other@example.com")
                .fullName("Người Dùng Khác")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        ownerToken = "Bearer " + jwtTokenProvider.generateToken(ownerUser);
        otherToken = "Bearer " + jwtTokenProvider.generateToken(otherUser);

        activePlace = placeRepository.save(Place.builder()
                .name("Hồ Xuân Hương")
                .address("Trung tâm TP. Đà Lạt")
                .description("Hồ nước đẹp giữa lòng Đà Lạt")
                .category(PlaceCategory.ATTRACTION)
                .latitude(new BigDecimal("11.9404192"))
                .longitude(new BigDecimal("108.4583132"))
                .status(PlaceStatus.ACTIVE)
                .build());
    }

    @AfterEach
    void tearDown() {
        cleanupDatabase();
    }

    private void cleanupDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private Itinerary newItinerary(String title, String location, Visibility visibility, Integer totalDays) {
        return itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title(title)
                .location(location)
                .totalDays(totalDays)
                .budget(new BigDecimal("2000000"))
                .visibility(visibility)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());
    }

    private ItineraryDay newDay(Itinerary itinerary, int dayNumber, String title) {
        return itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(itinerary).dayNumber(dayNumber).title(title).build());
    }

    

    @Test
    @DisplayName("TC-API-ITN-23: [checkpoint matrix] gom API-ITN-23,API-ITN-24 (setUp re-seed giữa cac buoc)")
    void merged_API_ITN_23() throws Exception {
        step("TC-API-ITN-23 buoc 1", () -> {
            setUp();
        // Bước 1: danh sách lịch trình của tôi -> 401
        mockMvc.perform(get("/api/user/itineraries"))
                .andExpect(status().isUnauthorized());

        // Bước 2: tạo lịch trình -> 401
        mockMvc.perform(post("/api/itineraries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Bước 3: cập nhật lịch trình -> 401
        mockMvc.perform(put("/api/itineraries/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Bước 4: xóa lịch trình -> 401
        mockMvc.perform(delete("/api/itineraries/1"))
                .andExpect(status().isUnauthorized());
        });
        step("TC-API-ITN-24 buoc 2", () -> {
            setUp();
        // Bước 1: tạo lịch trình hợp lệ -> 201 + 3 ngày tự sinh
        CreateItineraryRequest request = CreateItineraryRequest.builder()
                .title("Du lịch Đà Lạt 3N2Đ")
                .description("Lịch trình thư giãn nghỉ dưỡng")
                .location("Đà Lạt")
                .coverImage("https://example.com/dalat.jpg")
                .totalDays(3)
                .categoryId(1L)
                .visibility(Visibility.PRIVATE)
                .build();

        mockMvc.perform(post("/api/itineraries")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itineraryId").isNumber())
                .andExpect(jsonPath("$.title").value("Du lịch Đà Lạt 3N2Đ"))
                .andExpect(jsonPath("$.location").value("Đà Lạt"))
                .andExpect(jsonPath("$.totalDays").value(3))
                .andExpect(jsonPath("$.budget").value(0))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.creator.username").value("itinerary_owner"))
                .andExpect(jsonPath("$.days", hasSize(3)))
                .andExpect(jsonPath("$.days[0].dayNumber").value(1))
                .andExpect(jsonPath("$.days[1].dayNumber").value(2))
                .andExpect(jsonPath("$.days[2].dayNumber").value(3));

        // Bước 2: kiểm tra dữ liệu bền vững dưới database
        List<Itinerary> list = itineraryRepository.findAll();
        assertEquals(1, list.size());
        User owner = userRepository.findById(list.get(0).getUser().getUserId()).orElseThrow();
        assertEquals("itinerary_owner", owner.getUsername());
        assertEquals(0, BigDecimal.ZERO.compareTo(list.get(0).getBudget()));

        List<ItineraryDay> days = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(list.get(0).getItineraryId());
        assertEquals(3, days.size());

        // Bước 3: payload vi phạm validation -> 400 kèm lỗi theo từng trường
        CreateItineraryRequest invalidRequest = CreateItineraryRequest.builder()
                .title("")
                .location("Đà Lạt")
                .totalDays(0) // < 1
                .budget(new BigDecimal("-1000"))
                .build();

        mockMvc.perform(post("/api/itineraries")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").exists())
                .andExpect(jsonPath("$.validationErrors.totalDays").exists())
                .andExpect(jsonPath("$.validationErrors.budget").exists());
        });
    }


    @Test
    @DisplayName("TC-API-ITN-25: Danh sách lịch trình của người dùng — GET /api/user/itineraries chỉ trả trip của chính chủ (kể cả PRIVATE) và lọc được theo visibility")
    void getMyItinerariesIsOwnerScopedAndFilterable() throws Exception {
        // Bước 1: hai trip của chủ (một PUBLIC, một PRIVATE) và một trip của người khác
        newItinerary("Trip Public Owner", "Hà Nội", Visibility.PUBLIC, 2);

        itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Private Owner")
                .location("Sài Gòn")
                .totalDays(3)
                .budget(new BigDecimal("3000000"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());

        itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Other User")
                .location("Đà Nẵng")
                .totalDays(4)
                .budget(new BigDecimal("4000000"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .user(otherUser)
                .build());

        // Bước 2: chủ gọi API -> chỉ thấy 2 trip của mình
        mockMvc.perform(get("/api/user/itineraries")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder("Trip Public Owner", "Trip Private Owner")));

        // Bước 3: lọc theo visibility=PRIVATE -> còn đúng bản nháp riêng tư
        mockMvc.perform(get("/api/user/itineraries")
                        .header("Authorization", ownerToken)
                        .param("visibility", "PRIVATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Trip Private Owner"));
    }

    @Test
    @DisplayName("TC-API-ITN-26: Quyền sở hữu khi sửa và xóa — PUT/DELETE của người khác → 403; của chủ → 200, xóa là mềm nên lịch trình biến mất khỏi Explore và Detail trả 404")
    void updateAndSoftDeleteEnforceOwnership() throws Exception {
        // Bước 1: lịch trình PRIVATE của chủ dùng cho luồng cập nhật
        Itinerary trip = newItinerary("Trip Gốc", "Hội An", Visibility.PRIVATE, 2);

        UpdateItineraryRequest updateRequest = UpdateItineraryRequest.builder()
                .title("Trip Đã Cập Nhật")
                .location("Hội An & Đà Nẵng")
                .budget(new BigDecimal("2500000"))
                .categoryId(itineraryCategoryRepository.findByNameIgnoreCase("Nghỉ dưỡng").orElseThrow().getCategoryId())
                .visibility(Visibility.PUBLIC)
                .build();

        // Bước 2: người khác sửa -> 403
        mockMvc.perform(put("/api/itineraries/" + trip.getItineraryId())
                        .header("Authorization", otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isForbidden());

        // Bước 3: chủ sửa -> 200 và phản ánh thay đổi
        mockMvc.perform(put("/api/itineraries/" + trip.getItineraryId())
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Trip Đã Cập Nhật"))
                .andExpect(jsonPath("$.location").value("Hội An & Đà Nẵng"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));

        // Bước 4: lịch trình PUBLIC khác cho luồng xóa mềm; người khác xóa -> 403
        Itinerary tripToDelete = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Cần Xóa")
                .location("Huế")
                .totalDays(2)
                .budget(new BigDecimal("1500000"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());

        mockMvc.perform(delete("/api/itineraries/" + tripToDelete.getItineraryId())
                        .header("Authorization", otherToken))
                .andExpect(status().isForbidden());

        // Bước 5: chủ xóa -> 200 kèm thông báo
        mockMvc.perform(delete("/api/itineraries/" + tripToDelete.getItineraryId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã xóa lịch trình thành công"));

        // Bước 6: xóa mềm chỉ đổi trạng thái DELETED trong database
        Itinerary deletedTrip = itineraryRepository.findById(tripToDelete.getItineraryId()).orElseThrow();
        assertEquals(ItineraryStatus.DELETED, deletedTrip.getStatus());

        // Bước 7: Explore loại trừ và Detail trả 404
        mockMvc.perform(get("/api/itineraries").param("keyword", "Huế"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/itineraries/" + tripToDelete.getItineraryId()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-API-ITN-27: Quản lý ngày trong lịch trình — thêm/sửa/xóa ngày đồng bộ totalDays và đánh số lại; xóa ngày cuối cùng khi còn 1 ngày → 400")
    void dayManagementSynchronizesTotalDaysAndProtectsLastDay() throws Exception {
        // Bước 1: lịch trình 2 ngày của chủ
        Itinerary trip = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Quản Lý Ngày")
                .location("Sa Pa")
                .totalDays(2)
                .budget(new BigDecimal("3000000"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());

        newDay(trip, 1, "Ngày 1");
        ItineraryDay day2 = newDay(trip, 2, "Ngày 2");

        // Bước 2: thêm Ngày 3 -> 201, dayNumber tự tăng, totalDays đồng bộ thành 3
        CreateDayRequest addDayReq = CreateDayRequest.builder()
                .title("Ngày 3 - Khám phá Fansipan")
                .date(LocalDate.of(2026, 12, 1))
                .build();

        mockMvc.perform(post("/api/itineraries/" + trip.getItineraryId() + "/days")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addDayReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dayNumber").value(3))
                .andExpect(jsonPath("$.title").value("Ngày 3 - Khám phá Fansipan"));

        Itinerary reloadedTrip = itineraryRepository.findById(trip.getItineraryId()).orElseThrow();
        assertEquals(3, reloadedTrip.getTotalDays());

        // Bước 3: sửa Ngày 2 -> 200 kèm tiêu đề mới
        UpdateDayRequest updateDayReq = UpdateDayRequest.builder()
                .title("Ngày 2 - Bản Cát Cát")
                .date(LocalDate.of(2026, 11, 30))
                .build();

        mockMvc.perform(put("/api/itineraries/" + trip.getItineraryId() + "/days/" + day2.getDayId())
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDayReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Ngày 2 - Bản Cát Cát"));

        // Bước 4: xóa Ngày 2 -> 200, ngày còn lại được đánh số lại và totalDays giảm
        mockMvc.perform(delete("/api/itineraries/" + trip.getItineraryId() + "/days/" + day2.getDayId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk());

        reloadedTrip = itineraryRepository.findById(trip.getItineraryId()).orElseThrow();
        assertEquals(2, reloadedTrip.getTotalDays());

        List<ItineraryDay> remainingDays = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(trip.getItineraryId());
        assertEquals(2, remainingDays.size());
        assertEquals(1, remainingDays.get(0).getDayNumber());
        assertEquals(2, remainingDays.get(1).getDayNumber());
        assertEquals("Ngày 3 - Khám phá Fansipan", remainingDays.get(1).getTitle());

        // Bước 5: lịch trình một ngày không cho phép xóa ngày duy nhất -> 400
        Itinerary singleDayTrip = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip 1 Ngày")
                .location("Vũng Tàu")
                .totalDays(1)
                .budget(new BigDecimal("1000000"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());

        ItineraryDay onlyDay = newDay(singleDayTrip, 1, "Ngày 1");

        mockMvc.perform(delete("/api/itineraries/" + singleDayTrip.getItineraryId() + "/days/" + onlyDay.getDayId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("ít nhất 1 ngày")));
    }

    @Test
    @DisplayName("TC-API-ITN-28: Vòng đời hoạt động — thêm/sửa/xóa activity tính lại budget, hoạt động vượt phạm vi lịch trình khác bị 404 và reorder hai lượt giữ nguyên tính duy nhất (day_id, display_order)")
    void activityLifecycleCrossResourceGuardAndReordering() throws Exception {
        // Bước 1: activity có và không có địa điểm chuẩn -> 201, displayOrder tăng dần, budget cộng dồn
        Itinerary trip = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Hoạt Động")
                .location("Đà Lạt")
                .totalDays(1)
                .budget(new BigDecimal("2000000"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .user(ownerUser)
                .build());

        ItineraryDay day1 = newDay(trip, 1, "Ngày 1");

        CreateActivityRequest act1Req = CreateActivityRequest.builder()
                .name("Dạo bờ hồ Xuân Hương")
                .description("Ngắm cảnh và đạp vịt")
                .canonicalPlaceId(activePlace.getPlaceId())
                .startTime(LocalTime.of(8, 0))
                .endTime(LocalTime.of(10, 0))
                .cost(new BigDecimal("50000"))
                .build();

        mockMvc.perform(post("/api/itineraries/" + trip.getItineraryId() + "/days/" + day1.getDayId() + "/activities")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(act1Req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Dạo bờ hồ Xuân Hương"))
                .andExpect(jsonPath("$.displayOrder").value(1))
                .andExpect(jsonPath("$.place.name").value("Hồ Xuân Hương"));

        CreateActivityRequest act2Req = CreateActivityRequest.builder()
                .name("Nghỉ trưa tự do tại khách sạn")
                .description("Không cần vị trí bản đồ")
                .canonicalPlaceId(null)
                .startTime(LocalTime.of(12, 0))
                .endTime(LocalTime.of(13, 30))
                .cost(BigDecimal.ZERO)
                .build();

        mockMvc.perform(post("/api/itineraries/" + trip.getItineraryId() + "/days/" + day1.getDayId() + "/activities")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(act2Req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Nghỉ trưa tự do tại khách sạn"))
                .andExpect(jsonPath("$.displayOrder").value(2))
                .andExpect(jsonPath("$.place").doesNotExist());

        List<Activity> activities = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(day1.getDayId());
        assertEquals(2, activities.size());
        assertNotNull(activities.get(0).getPlace());
        assertNull(activities.get(1).getPlace());
        Itinerary budgetAfterAdd = itineraryRepository.findById(trip.getItineraryId()).orElseThrow();
        assertEquals(0, new BigDecimal("50000").compareTo(budgetAfterAdd.getBudget()));

        // Bước 2: sửa cost -> budget lịch trình cập nhật theo
        UpdateActivityRequest updateRequest = UpdateActivityRequest.builder()
                .name("Dạo bờ hồ Xuân Hương")
                .description("Ngắm cảnh và đạp vịt")
                .canonicalPlaceId(activePlace.getPlaceId())
                .startTime(LocalTime.of(8, 0))
                .endTime(LocalTime.of(10, 0))
                .cost(new BigDecimal("75000"))
                .build();

        mockMvc.perform(put("/api/itineraries/" + trip.getItineraryId() + "/days/" + day1.getDayId()
                        + "/activities/" + activities.get(0).getActivityId())
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cost").value(75000));

        Itinerary budgetAfterUpdate = itineraryRepository.findById(trip.getItineraryId()).orElseThrow();
        assertEquals(0, new BigDecimal("75000").compareTo(budgetAfterUpdate.getBudget()));

        // Bước 3: xóa activity -> budget quy về 0
        mockMvc.perform(delete("/api/itineraries/" + trip.getItineraryId() + "/days/" + day1.getDayId()
                        + "/activities/" + activities.get(0).getActivityId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk());

        Itinerary budgetAfterDelete = itineraryRepository.findById(trip.getItineraryId()).orElseThrow();
        assertEquals(0, BigDecimal.ZERO.compareTo(budgetAfterDelete.getBudget()));

        // Bước 4: gọi activity của ngày thuộc lịch trình khác qua đường dẫn trip1/day1 -> 404
        Itinerary foreignTrip = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip 2").location("Loc").totalDays(1).budget(BigDecimal.ZERO)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).user(ownerUser).build());
        ItineraryDay foreignDay = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(foreignTrip).dayNumber(1).title("Day 2").build());

        Activity actInOtherDay = activityRepository.save(Activity.builder()
                .itineraryDay(foreignDay).name("Act In Day 2").cost(BigDecimal.ZERO).displayOrder(1).build());

        UpdateActivityRequest tamperingRequest = UpdateActivityRequest.builder().name("Hack Name").build();
        mockMvc.perform(put("/api/itineraries/" + trip.getItineraryId() + "/days/" + day1.getDayId()
                        + "/activities/" + actInOtherDay.getActivityId())
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tamperingRequest)))
                .andExpect(status().isNotFound());

        // Bước 5: đảo ngược thứ tự ba activity bằng một lượt reorder (1->3, 2->2, 3->1) không va chạm unique key
        Itinerary reorderTrip = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .title("Trip Sắp Xếp").location("Loc").totalDays(1).budget(BigDecimal.ZERO)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).user(ownerUser).build());
        ItineraryDay reorderDay = itineraryDayRepository.save(ItineraryDay.builder()
                .itinerary(reorderTrip).dayNumber(1).title("Day 1").build());

        Activity act1 = activityRepository.save(Activity.builder()
                .itineraryDay(reorderDay).name("Act 1").cost(BigDecimal.ZERO).displayOrder(1).build());
        Activity act2 = activityRepository.save(Activity.builder()
                .itineraryDay(reorderDay).name("Act 2").cost(BigDecimal.ZERO).displayOrder(2).build());
        Activity act3 = activityRepository.save(Activity.builder()
                .itineraryDay(reorderDay).name("Act 3").cost(BigDecimal.ZERO).displayOrder(3).build());

        List<ReorderActivityItem> items = List.of(
                new ReorderActivityItem(act1.getActivityId(), 3),
                new ReorderActivityItem(act2.getActivityId(), 2),
                new ReorderActivityItem(act3.getActivityId(), 1)
        );

        mockMvc.perform(put("/api/itineraries/" + reorderTrip.getItineraryId() + "/days/" + reorderDay.getDayId()
                        + "/activities/reorder")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(items)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].name").value("Act 3"))
                .andExpect(jsonPath("$[0].displayOrder").value(1))
                .andExpect(jsonPath("$[1].name").value("Act 2"))
                .andExpect(jsonPath("$[1].displayOrder").value(2))
                .andExpect(jsonPath("$[2].name").value("Act 1"))
                .andExpect(jsonPath("$[2].displayOrder").value(3));
    }
}
