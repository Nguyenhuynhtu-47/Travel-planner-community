package Travel_Planner.Travel_Planner.api.admin;

import Travel_Planner.Travel_Planner.config.AdminUserMigrationRunner;
import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.request.BatchResolvePlacesRequest;
import Travel_Planner.Travel_Planner.dto.request.ManualLinkAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserRoleRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserStatusRequest;
import Travel_Planner.Travel_Planner.exception.AuditTrailPersistenceException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaTrustClassification;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserSessionStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.UserSessionRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.UserSessionService;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminPlaceAdministrativeAreaControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private AdministrativeAreaRepository areaRepository;

    @Autowired
    private AdministrativeAreaSeeder migrationRunner;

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
    private Place testPlace;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Ensure administrative catalog is imported
        migrationRunner.migrateAndImport();

        adminUser = userRepository.save(User.builder()
                .username("admin_link_" + System.currentTimeMillis())
                .email("admin_link_" + System.currentTimeMillis() + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Admin Link User")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        regularUser = userRepository.save(User.builder()
                .username("user_link_" + System.currentTimeMillis())
                .email("user_link_" + System.currentTimeMillis() + "@test.com")
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Regular Link User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build());

        adminToken = "Bearer " + jwtTokenProvider.generateToken(adminUser);
        userToken = "Bearer " + jwtTokenProvider.generateToken(regularUser);

        testPlace = placeRepository.save(Place.builder()
                .name("Văn Miếu Thử Nghiệm")
                .address("58 Quốc Tử Giám, Đống Đa, Hà Nội")
                .latitude(new BigDecimal("21.0293500"))
                .longitude(new BigDecimal("105.8360500"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build());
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

    private void unlinkQuietly() throws Exception {
        mockMvc.perform(delete("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area")
                .header("Authorization", adminToken));
        placeRepository.findById(testPlace.getPlaceId()).ifPresent(p -> {
            if (p.getAdministrativeArea() != null) {
                p.setAdministrativeArea(null);
                placeRepository.save(p);
            }
        });
    }

    @Test
    @DisplayName("TC-API-ADM-16: [checkpoint] doc & security preview/admin — preview 200 khop resolution, batch dry-run bao cao 1 place, 401 khong token, 403 khong phai admin (gom ca cu 16,21,22,23)")
    void previewAndSecurityMatrix() throws Exception {
        step("TC-API-ADM-16 buoc 1", () -> mockMvc.perform(
                post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/preview")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeId", is(testPlace.getPlaceId().intValue())))
                .andExpect(jsonPath("$.confidence", notNullValue()))
                .andExpect(jsonPath("$.resolvedArea", notNullValue()))
                .andExpect(jsonPath("$.eligibleForAutoLink", is(true))));

        step("TC-API-ADM-21 buoc 2", () -> {
            BatchResolvePlacesRequest req = BatchResolvePlacesRequest.builder()
                    .dryRun(true)
                    .placeIds(List.of(testPlace.getPlaceId()))
                    .build();
            mockMvc.perform(post("/api/admin/places/administrative-area/batch-resolve")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalPlacesExamined", is(1)))
                    .andExpect(jsonPath("$.dryRun", is(true)))
                    .andExpect(jsonPath("$.results", hasSize(1)));
        });

        step("TC-API-ADM-22 buoc 3", () -> mockMvc.perform(
                post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/preview")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized()));

        step("TC-API-ADM-23 buoc 4", () -> mockMvc.perform(
                post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/preview")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden()));
    }

    @Test
    @DisplayName("TC-API-ADM-17: [checkpoint] vong doi gan ket noi hanh chinh — resolve luu link, resolve+unlink sach, manual link code 00070, code bac Ninh bi cach ly bi tu choi 400 va khong gan (gom ca cu 17,18,19,20)")
    void linkLifecycleMatrix() throws Exception {
        step("TC-API-ADM-17 buoc 1", () -> {
            mockMvc.perform(post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/resolve")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.placeId", is(testPlace.getPlaceId().intValue())))
                    .andExpect(jsonPath("$.currentlyLinked", is(true)))
                    .andExpect(jsonPath("$.resolvedArea.code", notNullValue()));
            Place updated = placeRepository.findById(testPlace.getPlaceId()).orElseThrow();
            assertNotNull(updated.getAdministrativeArea());
        });

        step("TC-API-ADM-20 buoc 2", () -> {
            mockMvc.perform(delete("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area")
                            .header("Authorization", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.administrativeArea", nullValue()));
            Place updated = placeRepository.findById(testPlace.getPlaceId()).orElseThrow();
            assertNull(updated.getAdministrativeArea());
        });

        step("TC-API-ADM-18 buoc 3", () -> {
            ManualLinkAdministrativeAreaRequest req = ManualLinkAdministrativeAreaRequest.builder()
                    .administrativeAreaCode("00070")
                    .reason("Admin manual assignment")
                    .build();
            mockMvc.perform(post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/link")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.placeId", is(testPlace.getPlaceId().intValue())))
                    .andExpect(jsonPath("$.administrativeArea.code", is("00070")));
            Place updated = placeRepository.findById(testPlace.getPlaceId()).orElseThrow();
            assertNotNull(updated.getAdministrativeArea());
            assertEquals("00070", updated.getAdministrativeArea().getCode());
        });

        step("TC-API-ADM-19 buoc 4", () -> {
            unlinkQuietly();
            ManualLinkAdministrativeAreaRequest req = ManualLinkAdministrativeAreaRequest.builder()
                    .administrativeAreaCode("07294")
                    .reason("Manual test link to quarantined unit")
                    .build();
            mockMvc.perform(post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/link")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("cách ly pháp lý")));
            Place updated = placeRepository.findById(testPlace.getPlaceId()).orElseThrow();
            assertNull(updated.getAdministrativeArea());
        });
    }

    @Test
    @DisplayName("TC-API-ADM-24: GET /api/admin/places/administrative-area/stats should return real coverage stats for ADMIN and block non-ADMIN")
    void testGetCoverageStats_AdminAndSecurity() throws Exception {
        mockMvc.perform(get("/api/admin/places/administrative-area/stats"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/places/administrative-area/stats")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden());

        long initialTotal = placeRepository.count();
        long initialLinked = placeRepository.countByAdministrativeAreaIsNotNull();
        long initialUnlinked = Math.max(0L, initialTotal - initialLinked);

        // Verify stats match real database counts
        mockMvc.perform(get("/api/admin/places/administrative-area/stats")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPlaces", is((int) initialTotal)))
                .andExpect(jsonPath("$.linkedPlaces", is((int) initialLinked)))
                .andExpect(jsonPath("$.unlinkedPlaces", is((int) initialUnlinked)));

        // Link testPlace and verify stats reflect real database count
        ManualLinkAdministrativeAreaRequest linkReq = ManualLinkAdministrativeAreaRequest.builder()
                .administrativeAreaCode("00070")
                .reason("Verify stats update")
                .build();
        mockMvc.perform(post("/api/admin/places/" + testPlace.getPlaceId() + "/administrative-area/link")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkReq)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/places/administrative-area/stats")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedPlaces", is((int) (initialLinked + 1))));
    }

    @Test
    @DisplayName("TC-API-ADM-25: POST /api/admin/places/administrative-area/batch-resolve should reject > 50 placeIds and support idempotent retry")
    void testBatchResolve_MaxChunkAndIdempotentRetry() throws Exception {
        List<Long> oversizedIds = java.util.stream.LongStream.rangeClosed(1, 51)
                .boxed()
                .toList();
        BatchResolvePlacesRequest oversizedReq = BatchResolvePlacesRequest.builder()
                .dryRun(true)
                .placeIds(oversizedIds)
                .build();

        mockMvc.perform(post("/api/admin/places/administrative-area/batch-resolve")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(oversizedReq)))
                .andExpect(status().isBadRequest());

        // Create second place with unresolvable address for partial batch testing
        Place unresolvablePlace = placeRepository.save(Place.builder()
                .name("Unknown Place XYZ")
                .address("Nowhere Land 99999")
                .latitude(new BigDecimal("0.0000000"))
                .longitude(new BigDecimal("0.0000000"))
                .category(PlaceCategory.OTHER)
                .status(PlaceStatus.ACTIVE)
                .build());

        // Dry run should NOT persist
        BatchResolvePlacesRequest dryReq = BatchResolvePlacesRequest.builder()
                .dryRun(true)
                .placeIds(List.of(testPlace.getPlaceId(), unresolvablePlace.getPlaceId()))
                .build();
        mockMvc.perform(post("/api/admin/places/administrative-area/batch-resolve")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dryReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPlacesExamined", is(2)))
                .andExpect(jsonPath("$.dryRun", is(true)));

        assertNull(placeRepository.findById(testPlace.getPlaceId()).orElseThrow().getAdministrativeArea());

        // Real run should link testPlace and leave unresolvablePlace unlinked
        BatchResolvePlacesRequest realReq = BatchResolvePlacesRequest.builder()
                .dryRun(false)
                .overwriteExisting(false)
                .placeIds(List.of(testPlace.getPlaceId(), unresolvablePlace.getPlaceId()))
                .build();
        mockMvc.perform(post("/api/admin/places/administrative-area/batch-resolve")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(realReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPlacesExamined", is(2)))
                .andExpect(jsonPath("$.linkedCount", is(1)))
                .andExpect(jsonPath("$.noMatchCount", is(1)));

        String linkedCodeBeforeRetry = placeRepository.findById(testPlace.getPlaceId())
                .orElseThrow().getAdministrativeArea().getCode();

        // Idempotent retry on both places should keep linkedCode unchanged and not fail
        mockMvc.perform(post("/api/admin/places/administrative-area/batch-resolve")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(realReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPlacesExamined", is(2)))
                .andExpect(jsonPath("$.linkedCount", is(1)));

        String linkedCodeAfterRetry = placeRepository.findById(testPlace.getPlaceId())
                .orElseThrow().getAdministrativeArea().getCode();
        assertEquals(linkedCodeBeforeRetry, linkedCodeAfterRetry);
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminUserControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository userSessionRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private UserSessionService userSessionService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private AdminUserMigrationRunner adminUserMigrationRunner;

    @MockitoSpyBean
    private AuditLogService auditLogService;

    private MockMvc mockMvc;
    private User adminUser;
    private User regularUser;
    private User bannedUser;
    private String adminJwt;
    private String regularUserJwt;

    @BeforeEach
    void setUp() {
        reset(auditLogService);
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        jdbcTemplate.execute("DELETE FROM audit_logs");

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        adminUser = userRepository.saveAndFlush(User.builder()
                .username("adm_ctrl_" + suffix)
                .handle("admctrl_" + suffix)
                .password("EncodedPass#1")
                .email("adm_ctrl_" + suffix + "@example.com")
                .fullName("Admin Controller Test")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .build());

        regularUser = userRepository.saveAndFlush(User.builder()
                .username("usr_ctrl_" + suffix)
                .handle("usrctrl_" + suffix)
                .password("EncodedPass#2")
                .email("usr_ctrl_" + suffix + "@example.com")
                .fullName("Nguyen Van Regular " + suffix)
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .build());

        bannedUser = userRepository.saveAndFlush(User.builder()
                .username("ban_ctrl_" + suffix)
                .handle("banctrl_" + suffix)
                .password("EncodedPass#3")
                .email("ban_ctrl_" + suffix + "@example.com")
                .fullName("Banned Sample")
                .role(Role.USER)
                .status(UserStatus.BANNED)
                .emailVerified(true)
                .tokenVersion(1)
                .build());

        UserSession adminSession = userSessionService.createSession(adminUser, "Chrome Web", "127.0.0.1", 86400000L);
        adminJwt = jwtTokenProvider.generateToken(adminUser, adminSession.getSessionId());

        UserSession userSession = userSessionService.createSession(regularUser, "Mobile App", "127.0.0.1", 86400000L);
        regularUserJwt = jwtTokenProvider.generateToken(regularUser, userSession.getSessionId());
    }

    @AfterEach
    void tearDown() {
        reset(auditLogService);
        for (User u : List.of(adminUser, regularUser, bannedUser)) {
            if (u != null && u.getUserId() != null) {
                Integer uid = u.getUserId();
                jdbcTemplate.update("DELETE FROM notification_actors WHERE notification_id IN "
                        + "(SELECT notification_id FROM notifications WHERE actor_user_id = ? OR recipient_user_id = ?)", uid, uid);
                jdbcTemplate.update("DELETE FROM notifications WHERE actor_user_id = ? OR recipient_user_id = ?", uid, uid);
                jdbcTemplate.update("DELETE FROM audit_logs WHERE actor_id = ?", uid);
                jdbcTemplate.update("DELETE FROM user_sessions WHERE user_id = ?", uid);
                userRepository.deleteById(uid);
            }
        }
    }

    @Test
    @DisplayName("TC-API-ADM-30: Entity schema exposes the admin user index without requiring the legacy guard table")
    void entityOwnedAdminIndexIsAvailableWithoutLegacyGuardTable() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            assertTrue(adminUserMigrationRunner.isSchemaComplete(conn));
        }
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'admin_role_guard'",
                Integer.class));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = 'users' AND index_name = 'idx_users_admin_filter'",
                Integer.class) > 0);
    }

    @Test
    @DisplayName("TC-API-ADM-31: Unauthenticated requests return 401 and ROLE_USER requests return 403 on all /api/admin/users endpoints")
    void rbac_blocksUnauthenticatedAndRegularUsers() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/users/" + adminUser.getUserId())
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/users/" + bannedUser.getUserId() + "/status")
                        .header("Authorization", "Bearer " + regularUserJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest(UserStatus.ACTIVE, "Bypass try"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/role")
                        .header("Authorization", "Bearer " + regularUserJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRoleRequest(Role.ADMIN, "Self elevate try"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/users/" + regularUser.getUserId() + "/sessions/revoke-all")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-API-ADM-32: Admin GET /api/admin/users supports keyword, role, status filters, pagination, and never leaks secrets")
    void getUsers_admin_supportsFiltersAndHidesSensitiveFields() throws Exception {
        String body = mockMvc.perform(get("/api/admin/users")
                        .param("keyword", regularUser.getFullName())
                        .param("role", "USER")
                        .param("status", "ACTIVE")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(regularUser.getUserId()))
                .andExpect(jsonPath("$.content[0].username").value(regularUser.getUsername()))
                .andExpect(jsonPath("$.content[0].role").value("USER"))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();

        assertFalse(body.contains("password"));
        assertFalse(body.contains("EncodedPass#2"));
        assertFalse(body.contains("tokenVersion"));
    }

    @Test
    @DisplayName("TC-API-ADM-33: Admin GET /api/admin/users/{id} returns user detail and session list")
    void getUserDetail_admin_returnsDetailAndSessions() throws Exception {
        mockMvc.perform(get("/api/admin/users/" + regularUser.getUserId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(regularUser.getUserId()))
                .andExpect(jsonPath("$.activeSessionCount").value(1))
                .andExpect(jsonPath("$.sessions.length()").value(1))
                .andExpect(jsonPath("$.sessions[0].deviceInfo").value("Mobile App"));
    }

    @Test
    @DisplayName("TC-API-ADM-34: Ban revokes sessions + invalidates existing JWT immediately + writes Strict Audit; Unban restores ACTIVE")
    void banAndUnban_revokesJwtAndRecordsStrictAudit() throws Exception {
        // Verify regularUser JWT currently works on /api/user/profile
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isOk());

        // BAN regularUser
        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserStatusRequest(UserStatus.BANNED, "Phát tán nội dung spam"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BANNED"));

        // Old JWT must now be rejected immediately with 401
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isUnauthorized());

        User reloaded = userRepository.findById(regularUser.getUserId()).orElseThrow();
        assertEquals(UserStatus.BANNED, reloaded.getStatus());
        assertEquals(2, reloaded.getTokenVersion());
        assertTrue(userSessionRepository.findByUser_UserIdOrderByCreatedAtDesc(regularUser.getUserId())
                .stream().allMatch(s -> s.getStatus() == UserSessionStatus.REVOKED));

        // UNBAN regularUser
        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserStatusRequest(UserStatus.ACTIVE, "Đã xác minh khiếu nại hợp lệ"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        List<AuditLog> logs = auditLogRepository.findAll();
        assertEquals(2, logs.size());
        assertEquals(AuditActionType.USER_BAN, logs.get(0).getActionType());
        assertEquals(AuditActionType.USER_UNBAN, logs.get(1).getActionType());
        assertFalse(logs.get(0).getBeforeDataJson().contains("EncodedPass#2"));
        assertTrue(logs.get(0).getAfterDataJson().contains("BANNED"));
    }

    @Test
    @DisplayName("TC-API-ADM-35: Promote & Demote update role, revoke active JWT sessions, and persist Strict Audit")
    void promoteAndDemote_revokesSessionsAndRecordsAudit() throws Exception {
        // Promote USER -> ADMIN
        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/role")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserRoleRequest(Role.ADMIN, "Bổ nhiệm điều phối viên"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // Existing USER JWT invalidated on role change
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isUnauthorized());

        // Demote ADMIN -> USER
        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/role")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserRoleRequest(Role.USER, "Kết thúc nhiệm kỳ quản trị"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));

        List<AuditLog> logs = auditLogRepository.findAll();
        assertEquals(2, logs.size());
        assertEquals(AuditActionType.USER_ROLE_CHANGE, logs.get(0).getActionType());
        assertEquals(AuditActionType.USER_ROLE_CHANGE, logs.get(1).getActionType());
    }

    @Test
    @DisplayName("TC-API-ADM-36: POST /api/admin/users/{id}/sessions/revoke-all invalidates target JWT and writes Strict Audit")
    void revokeSessions_endpoint_invalidatesJwtAndAudits() throws Exception {
        mockMvc.perform(post("/api/admin/users/" + regularUser.getUserId() + "/sessions/revoke-all")
                        .param("reason", "Phát hiện đăng nhập bất thường")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedCount").value(1));

        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + regularUserJwt))
                .andExpect(status().isUnauthorized());

        List<AuditLog> logs = auditLogRepository.findAll();
        assertEquals(1, logs.size());
        assertEquals(AuditActionType.USER_SESSIONS_REVOKE, logs.get(0).getActionType());
    }

    @Test
    @DisplayName("TC-API-ADM-37: When Strict Audit fails, entire BAN transaction (user status, tokenVersion, sessions) rolls back")
    void strictAuditFailure_rollsBackUserStatusAndSessionRevocation() throws Exception {
        doThrow(new AuditTrailPersistenceException("Simulated audit DB failure"))
                .when(auditLogService).logStrictAction(any(AuditCommand.class));

        mockMvc.perform(patch("/api/admin/users/" + regularUser.getUserId() + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserStatusRequest(UserStatus.BANNED, "Must rollback cleanly"))))
                .andExpect(status().isInternalServerError());

        User reloaded = userRepository.findById(regularUser.getUserId()).orElseThrow();
        assertEquals(UserStatus.ACTIVE, reloaded.getStatus(), "User status MUST roll back to ACTIVE");
        assertEquals(1, reloaded.getTokenVersion(), "tokenVersion MUST roll back to 1");
        assertTrue(userSessionRepository.findByUser_UserIdOrderByCreatedAtDesc(regularUser.getUserId())
                .stream().allMatch(s -> s.getStatus() == UserSessionStatus.ACTIVE),
                "UserSession status MUST roll back to ACTIVE");
        assertEquals(0L, auditLogRepository.count());
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdministrativeAreaControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private AdministrativeAreaSeeder migrationRunner;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() throws Exception {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Ensure database has imported data
        migrationRunner.migrateAndImport();
    }

    @Test
    @DisplayName("TC-API-ADM-38: GET /api/administrative-areas/provinces returns 34 official provinces/central cities")
    void testGetAllProvinces_Returns34Provinces() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/provinces")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(34)))
                .andExpect(jsonPath("$[0].code", notNullValue()))
                .andExpect(jsonPath("$[0].name", notNullValue()))
                .andExpect(jsonPath("$[0].areaType", anyOf(is("PROVINCE"), is("CENTRAL_CITY"))))
                .andExpect(jsonPath("$[0].parentCode", nullValue()));
    }

    @Test
    @DisplayName("TC-API-ADM-39: GET /api/administrative-areas/{code}/children returns direct children for valid province code")
    void testGetChildren_ValidParentCode_ReturnsChildren() throws Exception {
        // Query children of TP. Hồ Chí Minh (code: "79")
        mockMvc.perform(get("/api/administrative-areas/79/children")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].parentCode", is("79")))
                .andExpect(jsonPath("$[0].areaType", anyOf(is("COMMUNE"), is("WARD"), is("SPECIAL_ZONE"))));
    }

    @Test
    @DisplayName("TC-API-ADM-40: GET /api/administrative-areas/{code}/children returns 404 for unknown parent code")
    void testGetChildren_InvalidParentCode_Returns404() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/UNKNOWN_CODE_99/children")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-API-ADM-41: GET /api/administrative-areas/search finds areas by exact and unaccented query")
    void testSearch_ExactAndNormalized() throws Exception {
        // Search with diacritics
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "Hà Nội")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].name", containsString("Hà Nội")));

        // Search unaccented lowercase
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "ha noi")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].name", containsString("Hà Nội")));
    }

    @Test
    @DisplayName("TC-API-ADM-42: GET /api/administrative-areas/search provides parent context for duplicate names")
    void testSearch_Disambiguation_IncludesParentContext() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "Châu Thành")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].parentName", notNullValue()))
                .andExpect(jsonPath("$[0].parentCode", notNullValue()));
    }

    @Test
    @DisplayName("TC-API-ADM-43: GET /api/administrative-areas/search with empty query returns empty list")
    void testSearch_EmptyOrBlankQuery_ReturnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("TC-API-ADM-44: GET /api/administrative-areas/{code} returns details for valid official code")
    void testGetByCode_ValidCode_ReturnsDetail() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/01")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is("01")))
                .andExpect(jsonPath("$.name", is("Thành phố Hà Nội")))
                .andExpect(jsonPath("$.areaType", is("CENTRAL_CITY")));
    }

    @Test
    @DisplayName("TC-API-ADM-45: GET /api/administrative-areas/{code} returns 404 for unknown code")
    void testGetByCode_NotFound_Returns404() throws Exception {
        mockMvc.perform(get("/api/administrative-areas/NONEXISTENT_99")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }
}
