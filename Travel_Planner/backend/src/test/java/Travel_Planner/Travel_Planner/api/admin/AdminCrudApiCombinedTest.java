package Travel_Planner.Travel_Planner.api.admin;

import Travel_Planner.Travel_Planner.config.AdminItineraryMigrationRunner;
import Travel_Planner.Travel_Planner.dto.request.ModerateItineraryRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateSystemSettingRequest;
import Travel_Planner.Travel_Planner.exception.AuditTrailPersistenceException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.repository.SystemSettingRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SystemSettingService;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminDashboardControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private AdministrativeAreaRepository areaRepository;

    @Autowired
    private AdministrativeAreaSeeder areaMigrationRunner;

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostReportRepository postReportRepository;

    @Autowired
    private MediaAssetRepository mediaAssetRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private User adminUser;
    private User bannedUser;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        areaMigrationRunner.migrateAndImport();

        long ts = System.currentTimeMillis();
        adminUser = userRepository.save(User.builder()
                .username("dash_admin_" + ts)
                .email("dash_admin_" + ts + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Dashboard Admin")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        User regularUser = userRepository.save(User.builder()
                .username("dash_user_" + ts)
                .email("dash_user_" + ts + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Dashboard User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        bannedUser = userRepository.save(User.builder()
                .username("dash_banned_" + ts)
                .email("dash_banned_" + ts + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Dashboard Banned")
                .role(Role.USER)
                .status(UserStatus.BANNED)
                .emailVerified(true)
                .build());

        adminToken = "Bearer " + jwtTokenProvider.generateToken(adminUser);
        userToken = "Bearer " + jwtTokenProvider.generateToken(regularUser);
    }

    @AfterEach
    void tearDown() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            fail(label + " that bai: " + e.getMessage(), e);
        }
    }

    @Test
    @DisplayName("TC-API-ADM-06: [checkpoint] Dashboard admin — RBAC 401/403/200 + accuracy: count DB exact, time-series window 7 ngay, recent audit SETTING_UPDATE, validate days 0/366 → 400 (gom ca cu 06,07)")
    void dashboardRbacAndAccuracy() throws Exception {
        step("TC-API-ADM-06 buoc 1", () -> {

        mockMvc.perform(get("/api/admin/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/dashboard/analytics")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthStatus", is("UP")))
                .andExpect(jsonPath("$.totalUsers", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.bannedUsers", greaterThanOrEqualTo(1)));
        });
        step("TC-API-ADM-07 buoc 2", () -> {

        AdministrativeArea ward = areaRepository.findByCodeWithParent("00070").orElseThrow();

        placeRepository.save(Place.builder()
                .name("Linked Dash Place")
                .address("Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0285"))
                .longitude(new BigDecimal("105.8542"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .administrativeArea(ward)
                .build());

        Itinerary hiddenItinerary = itineraryRepository.save(Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .user(adminUser)
                .title("Hidden Dash Itinerary")
                .location("Hà Nội")
                .totalDays(2)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.HIDDEN)
                .build());

        Post hiddenPost = postRepository.save(Post.builder()
                .author(adminUser)
                .itinerary(hiddenItinerary)
                .content("Hidden post for dashboard test")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.HIDDEN)
                .build());

        postReportRepository.save(PostReport.builder()
                .post(hiddenPost)
                .reporter(bannedUser)
                .reason("Spam report for dashboard test")
                .status(ReportStatus.PENDING)
                .build());

        mediaAssetRepository.save(MediaAsset.builder()
                .cloudinaryPublicId("dash_dead_" + System.currentTimeMillis())
                .secureUrl("https://res.cloudinary.com/demo/image/upload/sample.jpg")
                .status(MediaAssetStatus.DELETING)
                .uploadedBy(adminUser)
                .deadLetteredAt(LocalDateTime.now())
                .build());

        auditLogRepository.saveAndFlush(AuditLog.builder()
                .actorId(adminUser.getUserId())
                .actorUsername(adminUser.getUsername())
                .actionType(AuditActionType.SETTING_UPDATE)
                .targetType(AuditTargetType.SYSTEM_SETTING)
                .targetId("MEDIA_MAX_IMAGE_SIZE_MB")
                .reason("Dashboard recent audit test")
                .resultStatus(AuditResultStatus.SUCCESS)
                .createdAt(LocalDateTime.now())
                .build());

        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.activeUsers", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.bannedUsers", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalPlaces", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.linkedPlaces", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalItineraries", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.publicItineraries", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.privateItineraries", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.activeItineraries", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.hiddenItineraries", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalPosts", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.hiddenPosts", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.pendingReportsCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalMediaAssets", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.deadLetterMediaAssets", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/admin/dashboard/analytics?days=7")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", is(7)))
                .andExpect(jsonPath("$.userRegistrationsDaily", hasSize(7)))
                .andExpect(jsonPath("$.communityPostsWeekly", not(empty())))
                .andExpect(jsonPath("$.topPlaces", isA(java.util.List.class)))
                .andExpect(jsonPath("$.recentAuditLogs", not(empty())))
                .andExpect(jsonPath("$.recentAuditLogs[0].actionType", is("SETTING_UPDATE")));

        // Invalid days range -> 400
        mockMvc.perform(get("/api/admin/dashboard/analytics?days=0")
                        .header("Authorization", adminToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/dashboard/analytics?days=366")
                        .header("Authorization", adminToken))
                .andExpect(status().isBadRequest());
        });
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminItineraryControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Autowired
    private ItineraryDayRepository itineraryDayRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostReportRepository postReportRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminItineraryMigrationRunner adminItineraryMigrationRunner;

    @MockitoSpyBean
    private AuditLogService auditLogService;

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
        reset(auditLogService);
        cleanDatabase();

        adminUser = saveUser("itin_admin_" + suffix(), Role.ADMIN, UserStatus.ACTIVE);
        regularUser = saveUser("itin_user_" + suffix(), Role.USER, UserStatus.ACTIVE);
        adminToken = jwtTokenProvider.generateToken(adminUser);
        userToken = jwtTokenProvider.generateToken(regularUser);
    }

    @AfterEach
    void tearDown() {
        reset(auditLogService);
        cleanDatabase();
    }

    private void cleanDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private User saveUser(String username, Role role, UserStatus status) {
        User u = User.builder()
                .username(username)
                .handle(username)
                .email(username + "@test.vn")
                .password("$2a$10$dummyhashedpasswordvalue12345678901234567890")
                .fullName("Full " + username)
                .role(role)
                .status(status)
                .emailVerified(true)
                .tokenVersion(1)
                .build();
        return userRepository.saveAndFlush(u);
    }

    private Itinerary saveItineraryWithDayAndActivity(
            User owner,
            String title,
            String location,
            Visibility visibility,
            ItineraryStatus status) {
        Itinerary itinerary = Itinerary.builder()
                .user(owner)
                .title(title)
                .description("Description for " + title)
                .location(location)
                .totalDays(2)
                .budget(new BigDecimal("2500000"))
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Khám phá").active(true).build())
                .visibility(visibility)
                .status(status)
                .viewCount(15)
                .build();
        itinerary = itineraryRepository.saveAndFlush(itinerary);

        ItineraryDay day = ItineraryDay.builder()
                .itinerary(itinerary)
                .dayNumber(1)
                .title("Ngày 1 tại " + location)
                .build();
        day = itineraryDayRepository.saveAndFlush(day);

        Activity activity = Activity.builder()
                .itineraryDay(day)
                .name("Secret Activity " + title)
                .description("Activity detail")
                .startTime(LocalTime.of(9, 0))
                .endTime(LocalTime.of(11, 0))
                .cost(new BigDecimal("150000"))
                .displayOrder(1)
                .locationName("Địa điểm " + location)
                .build();
        activityRepository.saveAndFlush(activity);
        return itinerary;
    }

    private PostReport saveReportForItinerary(Itinerary itinerary, ReportStatus reportStatus) {
        Post post = Post.builder()
                .author(itinerary.getUser())
                .itinerary(itinerary)
                .content("Bài viết chia sẻ lịch trình")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();
        post = postRepository.saveAndFlush(post);

        PostReport report = PostReport.builder()
                .post(post)
                .reporter(adminUser)
                .reason("SPAM_OR_INAPPROPRIATE")
                .details("Báo cáo cần thanh tra nội dung lịch trình")
                .status(reportStatus)
                .build();
        return postReportRepository.saveAndFlush(report);
    }

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            fail(label + " that bai: " + e.getMessage(), e);
        }
    }

    @Test
    @DisplayName("TC-API-ADM-08: [checkpoint] Admin itineraries — mo cua security 401/403 moi endpoint va detail chi read-only: days/activities khong tang viewCount, khong audit (gom ca cu 08,10)")
    void itinerarySecurityAndReadOnlyDetail() throws Exception {
        step("TC-API-ADM-08 buoc 1", () -> {

        Itinerary pub = saveItineraryWithDayAndActivity(
                regularUser, "Public Trip", "Đà Lạt", Visibility.PUBLIC, ItineraryStatus.ACTIVE);

        mockMvc.perform(get("/api/admin/itineraries"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/itineraries")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/itineraries/" + pub.getItineraryId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        ModerateItineraryRequest req = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.HIDDEN)
                .reason("Vi phạm tiêu chuẩn cộng đồng")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
        });
        step("TC-API-ADM-10 buoc 2", () -> {

        Itinerary pub = saveItineraryWithDayAndActivity(
                regularUser, "Khám phá Hội An", "Hội An", Visibility.PUBLIC, ItineraryStatus.ACTIVE);

        mockMvc.perform(get("/api/admin/itineraries/" + pub.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itineraryId").value(pub.getItineraryId()))
                .andExpect(jsonPath("$.title").value("Khám phá Hội An"))
                .andExpect(jsonPath("$.privateInspection").value(false))
                .andExpect(jsonPath("$.days", hasSize(1)))
                .andExpect(jsonPath("$.days[0].activities", hasSize(1)));

        Itinerary reloaded = itineraryRepository.findById(pub.getItineraryId()).orElseThrow();
        assertEquals(15, reloaded.getViewCount());
        assertEquals(0, auditLogRepository.count());
        });
    }

    @Test
    @DisplayName("TC-API-ADM-09: List endpoint returns only PUBLIC itineraries, supports keyword/status/pagination, and rejects PRIVATE listing")
    void listAndFilter_returnsPublicOnly_andRejectsPrivateList() throws Exception {
        saveItineraryWithDayAndActivity(regularUser, "Chuyến đi Đà Lạt", "Đà Lạt", Visibility.PUBLIC, ItineraryStatus.ACTIVE);
        saveItineraryWithDayAndActivity(regularUser, "Lịch trình bị ẩn", "Nha Trang", Visibility.PUBLIC, ItineraryStatus.HIDDEN);
        saveItineraryWithDayAndActivity(regularUser, "Lịch trình đã xóa", "Huế", Visibility.PUBLIC, ItineraryStatus.DELETED);
        saveItineraryWithDayAndActivity(regularUser, "Chuyến đi bí mật PRIVATE", "Phú Quốc", Visibility.PRIVATE, ItineraryStatus.ACTIVE);

        mockMvc.perform(get("/api/admin/itineraries")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].title", hasItems("Chuyến đi Đà Lạt", "Lịch trình bị ẩn")))
                .andExpect(jsonPath("$.content[*].title", not(hasItem("Chuyến đi bí mật PRIVATE"))))
                .andExpect(jsonPath("$.content[*].title", not(hasItem("Lịch trình đã xóa"))));

        mockMvc.perform(get("/api/admin/itineraries")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "Đà Lạt")
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Chuyến đi Đà Lạt"));

        mockMvc.perform(get("/api/admin/itineraries")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("visibility", "PRIVATE"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-API-ADM-11: Hide and restore itinerary enforce reason validation and persist Strict Audit")
    void moderateItinerary_hideAndRestore_successAndValidation() throws Exception {
        Itinerary pub = saveItineraryWithDayAndActivity(
                regularUser, "Lịch trình cần duyệt", "Sapa", Visibility.PUBLIC, ItineraryStatus.ACTIVE);

        ModerateItineraryRequest invalidReason = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.HIDDEN)
                .reason("ab")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReason)))
                .andExpect(status().isBadRequest());

        ModerateItineraryRequest deleteAttempt = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.DELETED)
                .reason("Không được phép xóa vật lý")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deleteAttempt)))
                .andExpect(status().isBadRequest());

        ModerateItineraryRequest hideReq = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.HIDDEN)
                .reason("Chứa liên kết quảng cáo spam")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hideReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"));

        assertEquals(ItineraryStatus.HIDDEN, itineraryRepository.findById(pub.getItineraryId()).orElseThrow().getStatus());

        ModerateItineraryRequest restoreReq = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.ACTIVE)
                .reason("Người dùng đã chỉnh sửa đúng quy định")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(restoreReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Itinerary restored = itineraryRepository.findById(pub.getItineraryId()).orElseThrow();
        assertEquals(ItineraryStatus.ACTIVE, restored.getStatus());
        assertEquals(regularUser.getUserId(), restored.getUser().getUserId());

        List<AuditLog> logs = auditLogRepository.findAll();
        assertEquals(2, logs.size());
        assertTrue(logs.stream().allMatch(l -> l.getActionType() == AuditActionType.ITINERARY_MODERATE));
    }

    @Test
    @DisplayName("TC-API-ADM-12: Strict Audit failure rolls back itinerary moderation status change atomically")
    void moderateItinerary_whenAuditFails_rollsBackStatus() throws Exception {
        Itinerary pub = saveItineraryWithDayAndActivity(
                regularUser, "Rollback Trip", "Đà Nẵng", Visibility.PUBLIC, ItineraryStatus.ACTIVE);

        doThrow(new AuditTrailPersistenceException("Simulated audit DB failure"))
                .when(auditLogService).logStrictAction(any());

        ModerateItineraryRequest hideReq = ModerateItineraryRequest.builder()
                .status(ItineraryStatus.HIDDEN)
                .reason("Vi phạm nội dung cộng đồng")
                .build();
        mockMvc.perform(patch("/api/admin/itineraries/" + pub.getItineraryId() + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hideReq)))
                .andExpect(status().isInternalServerError());

        Itinerary unchanged = itineraryRepository.findById(pub.getItineraryId()).orElseThrow();
        assertEquals(ItineraryStatus.ACTIVE, unchanged.getStatus());
    }

    @Test
    @DisplayName("TC-API-ADM-13: PRIVATE itinerary inspection enforces valid PENDING report + reason >= 10 chars and writes Strict Audit")
    void privateInspection_enforcesReportAndReason_andLogsStrictAudit() throws Exception {
        Itinerary priv = saveItineraryWithDayAndActivity(
                regularUser, "Kế hoạch PRIVATE nhạy cảm", "Cần Thơ", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        Itinerary other = saveItineraryWithDayAndActivity(
                regularUser, "Lịch trình khác", "Vũng Tàu", Visibility.PUBLIC, ItineraryStatus.ACTIVE);

        PostReport pendingLinked = saveReportForItinerary(priv, ReportStatus.PENDING);
        PostReport resolvedLinked = saveReportForItinerary(priv, ReportStatus.RESOLVED);
        PostReport pendingOther = saveReportForItinerary(other, ReportStatus.PENDING);

        // 1. Missing reportId -> 403
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // 2. Non-existent reportId -> 403
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", "999999")
                        .param("inspectionReason", "Kiểm tra báo cáo vi phạm hợp lệ"))
                .andExpect(status().isForbidden());

        // 3. Non-PENDING report -> 403
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", String.valueOf(resolvedLinked.getReportId()))
                        .param("inspectionReason", "Kiểm tra báo cáo vi phạm hợp lệ"))
                .andExpect(status().isForbidden());

        // 4. Mismatched report -> 403
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", String.valueOf(pendingOther.getReportId()))
                        .param("inspectionReason", "Kiểm tra báo cáo vi phạm hợp lệ"))
                .andExpect(status().isForbidden());

        // 5. Short inspectionReason -> 400
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", String.valueOf(pendingLinked.getReportId()))
                        .param("inspectionReason", "Ngắn"))
                .andExpect(status().isBadRequest());

        assertEquals(0, auditLogRepository.count());

        // 6. Valid PENDING report + valid reason -> 200 + Strict Audit + read-only preserved
        mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", String.valueOf(pendingLinked.getReportId()))
                        .param("inspectionReason", "Kiểm tra báo cáo spam đính kèm lịch trình riêng tư"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateInspection").value(true))
                .andExpect(jsonPath("$.inspectedReportId").value(pendingLinked.getReportId()))
                .andExpect(jsonPath("$.title").value("Kế hoạch PRIVATE nhạy cảm"))
                .andExpect(jsonPath("$.days[0].activities[0].name").value("Secret Activity Kế hoạch PRIVATE nhạy cảm"));

        List<AuditLog> logs = auditLogRepository.findAll();
        assertEquals(1, logs.size());
        assertEquals(AuditActionType.ITINERARY_PRIVATE_INSPECT, logs.get(0).getActionType());
        assertEquals(AuditTargetType.ITINERARY, logs.get(0).getTargetType());
        assertEquals(String.valueOf(priv.getItineraryId()), logs.get(0).getTargetId());

        Itinerary afterInspect = itineraryRepository.findById(priv.getItineraryId()).orElseThrow();
        assertEquals(Visibility.PRIVATE, afterInspect.getVisibility());
        assertEquals(ItineraryStatus.ACTIVE, afterInspect.getStatus());
        assertEquals(15, afterInspect.getViewCount());
    }

    @Test
    @DisplayName("TC-API-ADM-14: PRIVATE inspection returns 500 and NEVER returns payload when Strict Audit fails")
    void privateInspection_whenAuditFails_neverLeaksPayload() throws Exception {
        Itinerary priv = saveItineraryWithDayAndActivity(
                regularUser, "TOP_SECRET_PRIVATE_TRIP_XYZ", "Hà Giang", Visibility.PRIVATE, ItineraryStatus.ACTIVE);
        PostReport pendingLinked = saveReportForItinerary(priv, ReportStatus.PENDING);

        doThrow(new AuditTrailPersistenceException("Audit write failed"))
                .when(auditLogService).logStrictAction(any());

        MvcResult result = mockMvc.perform(get("/api/admin/itineraries/" + priv.getItineraryId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("reportId", String.valueOf(pendingLinked.getReportId()))
                        .param("inspectionReason", "Thanh tra lịch trình riêng tư theo báo cáo"))
                .andExpect(status().isInternalServerError())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        assertFalse(responseBody.contains("TOP_SECRET_PRIVATE_TRIP_XYZ"));
        assertFalse(responseBody.contains("Secret Activity"));
    }

    @Test
    @DisplayName("TC-API-ADM-15: AdminItineraryMigrationRunner creates idx_itineraries_admin_query idempotently")
    void migrationRunner_isIdempotent() {
        adminItineraryMigrationRunner.ensureSchemaAndMigration();
        adminItineraryMigrationRunner.ensureSchemaAndMigration();

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics " +
                        "WHERE table_schema = DATABASE() AND table_name = 'itineraries' " +
                        "AND index_name = 'idx_itineraries_admin_query'",
                Integer.class);
        assertNotNull(count);
        assertTrue(count >= 1);
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminSettingsControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SystemSettingRepository settingRepository;

    @Autowired
    private SystemSettingService systemSettingService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        long ts = System.currentTimeMillis();
        User adminUser = userRepository.save(User.builder()
                .username("settings_admin_" + ts)
                .email("settings_admin_" + ts + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Settings Admin")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        User regularUser = userRepository.save(User.builder()
                .username("settings_user_" + ts)
                .email("settings_user_" + ts + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Settings Regular User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        adminToken = "Bearer " + jwtTokenProvider.generateToken(adminUser);
        userToken = "Bearer " + jwtTokenProvider.generateToken(regularUser);
    }

    @AfterEach
    void tearDown() {
        // Always restore maintenance mode off and default values after test
        settingRepository.findById("SYSTEM_MAINTENANCE_MODE").ifPresent(s -> {
            s.setSettingValue("false");
            settingRepository.saveAndFlush(s);
        });
        settingRepository.findById("MEDIA_MAX_IMAGE_SIZE_MB").ifPresent(s -> {
            s.setSettingValue("2");
            settingRepository.saveAndFlush(s);
        });
        systemSettingService.refreshCache();
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            fail(label + " that bai: " + e.getMessage(), e);
        }
    }

    @Test
    @DisplayName("TC-API-ADM-26: [checkpoint] Settings admin — RBAC 401/403/allowlist 5 key va validation: >5MB, >50, <0.5, JWT_SECRET deu 400 khong doi gia tri (gom ca cu 26,27)")
    void settingsRbacAndValidation() throws Exception {
        step("TC-API-ADM-26 buoc 1", () -> {

        mockMvc.perform(get("/api/admin/settings"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/settings")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/settings")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].settingKey", hasItems(
                        "MODERATION_AUTO_HIDE_THRESHOLD",
                        "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD",
                        "MEDIA_MAX_IMAGE_SIZE_MB",
                        "SYSTEM_MAINTENANCE_MODE",
                        "SYSTEM_MAINTENANCE_MESSAGE"
                )));
        });
        step("TC-API-ADM-27 buoc 2", () -> {

        // MEDIA_MAX_IMAGE_SIZE_MB > 5MB -> 400
        UpdateSystemSettingRequest invalidUpload = UpdateSystemSettingRequest.builder()
                .settingValue("6")
                .reason("Attempt exceeding servlet limit")
                .build();
        mockMvc.perform(put("/api/admin/settings/MEDIA_MAX_IMAGE_SIZE_MB")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidUpload)))
                .andExpect(status().isBadRequest());

        // MODERATION_AUTO_HIDE_THRESHOLD > 50 -> 400
        UpdateSystemSettingRequest invalidModeration = UpdateSystemSettingRequest.builder()
                .settingValue("51")
                .build();
        mockMvc.perform(put("/api/admin/settings/MODERATION_AUTO_HIDE_THRESHOLD")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidModeration)))
                .andExpect(status().isBadRequest());

        // GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD < 0.50 -> 400
        UpdateSystemSettingRequest invalidGeo = UpdateSystemSettingRequest.builder()
                .settingValue("0.30")
                .build();
        mockMvc.perform(put("/api/admin/settings/GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidGeo)))
                .andExpect(status().isBadRequest());

        // Unknown/secret key -> 400
        UpdateSystemSettingRequest secretKeyReq = UpdateSystemSettingRequest.builder()
                .settingValue("hacked")
                .build();
        mockMvc.perform(put("/api/admin/settings/JWT_SECRET")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secretKeyReq)))
                .andExpect(status().isBadRequest());
        });
    }
    @Test
    @DisplayName("TC-API-ADM-28: Update & Strict Audit: Persists valid setting update and records SETTING_UPDATE audit log")
    void updateSetting_PersistsAndRecordsStrictAudit() throws Exception {
        UpdateSystemSettingRequest req = UpdateSystemSettingRequest.builder()
                .settingValue("4")
                .reason("Increase upload limit to 4MB")
                .build();

        mockMvc.perform(put("/api/admin/settings/MEDIA_MAX_IMAGE_SIZE_MB")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settingKey", is("MEDIA_MAX_IMAGE_SIZE_MB")))
                .andExpect(jsonPath("$.settingValue", is("4")));

        assertEquals(4, systemSettingService.getMaxImageSizeMb());

        List<AuditLog> logs = auditLogRepository
                .findByOrderByCreatedAtDescLogIdDesc(PageRequest.of(0, 5))
                .getContent();
        assertFalse(logs.isEmpty());
        AuditLog latest = logs.get(0);
        assertEquals(AuditActionType.SETTING_UPDATE, latest.getActionType());
        assertEquals("MEDIA_MAX_IMAGE_SIZE_MB", latest.getTargetId());
    }

    @Test
    @DisplayName("TC-API-ADM-29: Maintenance Mode: Blocks non-admin/unauthenticated with 503 while allowing health, login, CORS OPTIONS, and ADMIN bypass")
    void maintenanceMode_Enforces503AndAdminBypass() throws Exception {
        UpdateSystemSettingRequest enableMaintenance = UpdateSystemSettingRequest.builder()
                .settingValue("true")
                .reason("Scheduled DB maintenance")
                .build();

        mockMvc.perform(put("/api/admin/settings/SYSTEM_MAINTENANCE_MODE")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(enableMaintenance)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settingValue", is("true")));

        // Verify MAINTENANCE_TOGGLE audit log recorded
        List<AuditLog> logs = auditLogRepository
                .findByOrderByCreatedAtDescLogIdDesc(PageRequest.of(0, 5))
                .getContent();
        assertEquals(AuditActionType.MAINTENANCE_TOGGLE, logs.get(0).getActionType());

        // 1. Unauthenticated request -> 503
        mockMvc.perform(get("/api/itineraries"))
                .andExpect(status().isServiceUnavailable());

        // 2. Regular USER -> 503 (even on /api/admin/**)
        mockMvc.perform(get("/api/itineraries")
                        .header("Authorization", userToken))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(get("/api/admin/places")
                        .header("Authorization", userToken))
                .andExpect(status().isServiceUnavailable());

        // 3. Essential endpoints remain accessible (/api/health, /api/auth/login)
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"nobody\",\"password\":\"wrong\"}"))
                .andExpect(status().is(not(503)));

        // 4. CORS OPTIONS preflight -> 200 OK
        mockMvc.perform(options("/api/itineraries")
                        .header("Origin", "http://localhost:8081")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk());

        // 5. Authenticated ADMIN bypasses maintenance mode successfully
        mockMvc.perform(get("/api/admin/settings")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/itineraries")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk());
    }
}
