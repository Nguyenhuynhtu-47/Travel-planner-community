package Travel_Planner.Travel_Planner.api.auth;

import Travel_Planner.Travel_Planner.dto.request.ChangePasswordRequest;
import Travel_Planner.Travel_Planner.dto.request.ForgotPasswordRequest;
import Travel_Planner.Travel_Planner.dto.request.GoogleAuthRequest;
import Travel_Planner.Travel_Planner.dto.request.GoogleLinkRequest;
import Travel_Planner.Travel_Planner.dto.request.LoginRequest;
import Travel_Planner.Travel_Planner.dto.request.ResetPasswordRequest;
import Travel_Planner.Travel_Planner.dto.request.VerifyEmailRequest;
import Travel_Planner.Travel_Planner.dto.request.VerifyResetOtpRequest;
import Travel_Planner.Travel_Planner.dto.response.AuthResponse;
import Travel_Planner.Travel_Planner.model.EmailVerificationToken;
import Travel_Planner.Travel_Planner.model.PasswordResetToken;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserIdentity;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserSessionStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.PasswordResetTokenRepository;
import Travel_Planner.Travel_Planner.repository.UserIdentityRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.UserSessionRepository;
import Travel_Planner.Travel_Planner.security.AuthRateLimiter;
import Travel_Planner.Travel_Planner.security.GoogleTokenVerifier;
import Travel_Planner.Travel_Planner.security.GoogleUserInfo;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.PasswordResetServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class GoogleAuthControllerApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserIdentityRepository userIdentityRepository;

    @Autowired
    private UserSessionRepository userSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GoogleTokenVerifier googleTokenVerifier;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @AfterEach
    void tearDown() {
        // Clean up test sessions, identities and users
        userSessionRepository.deleteAll();
        userIdentityRepository.deleteAll();
        userRepository.findByEmail("google_it_new@example.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("google_it_local@example.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("google_it_linked@example.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("google_it_other@example.com").ifPresent(userRepository::delete);
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

@Test
    @DisplayName("TC-API-AUTH-16: [checkpoint matrix] gom API-AUTH-16,API-AUTH-17 (setUp re-seed giữa cac buoc)")
    void merged_API_AUTH_16() throws Exception {
        step("TC-API-AUTH-16 buoc 1", () -> {
            setUp();
        // Bước 1 (TC cũ 41): thiếu idToken -> 400 validation
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleAuthRequest(""))))
                .andExpect(status().isBadRequest());

        // Bước 2 (TC cũ 42): Google user mới -> tự đăng ký, trả JWT Bearer + emailVerified true
        when(googleTokenVerifier.verify("token-it-new")).thenReturn(GoogleUserInfo.builder()
                .sub("sub-it-new-12345")
                .email("google_it_new@example.com")
                .emailVerified(true)
                .name("New Google User")
                .picture("https://example.com/avatar.png")
                .build());
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleAuthRequest("token-it-new"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.user.email", is("google_it_new@example.com")))
                .andExpect(jsonPath("$.user.emailVerified", is(true)));

        // Bước 3 (TC cũ 43): sub lạ nhưng email đã tồn tại ở local -> 409 anti-hijacking, yêu cầu link chủ động
        User localUser = User.builder()
                .username("it_localuser")
                .handle("it_localuser")
                .email("google_it_local@example.com")
                .password(passwordEncoder.encode("LocalSecret123!"))
                .fullName("Local User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        userRepository.save(localUser);
        when(googleTokenVerifier.verify("token-it-conflict")).thenReturn(GoogleUserInfo.builder()
                .sub("sub-it-conflict-999")
                .email("google_it_local@example.com")
                .emailVerified(true)
                .name("Local Impersonator")
                .build());
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleAuthRequest("token-it-conflict"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.message", containsString("liên kết")));

        // Bước 4 (TC cũ 44): sub đã gắn identity -> đăng nhập thường, JWT trả đúng username cũ
        User linkedUser = User.builder()
                .username("it_linkeduser")
                .handle("it_linkeduser")
                .email("google_it_linked@example.com")
                .password(passwordEncoder.encode("UnusablePassword123!"))
                .fullName("Linked User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        linkedUser = userRepository.save(linkedUser);
        userIdentityRepository.save(UserIdentity.builder()
                .user(linkedUser)
                .provider("GOOGLE")
                .providerSubject("sub-it-linked-777")
                .email("google_it_linked@example.com")
                .build());
        when(googleTokenVerifier.verify("token-it-linked")).thenReturn(GoogleUserInfo.builder()
                .sub("sub-it-linked-777")
                .email("google_it_linked@example.com")
                .emailVerified(true)
                .name("Linked User")
                .build());
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleAuthRequest("token-it-linked"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.user.username", is("it_linkeduser")));
        });
        step("TC-API-AUTH-17 buoc 2", () -> {
            tearDown();
            setUp();
        // Bước 1 (TC cũ 45): anonymous -> 401 từ filter chain
        mockMvc.perform(post("/api/auth/google/link")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleLinkRequest("some-token"))))
                .andExpect(status().isUnauthorized());

        // Bước 2 (TC cũ 46): JWT của user đã verify -> link identity, response mô tả đúng provider/email
        User user = User.builder()
                .username("it_linktarget")
                .handle("it_linktarget")
                .email("google_it_local@example.com")
                .password(passwordEncoder.encode("LocalSecret123!"))
                .fullName("Link Target User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        user = userRepository.save(user);
        String jwt = jwtTokenProvider.generateToken(user);
        when(googleTokenVerifier.verify("token-link-target")).thenReturn(GoogleUserInfo.builder()
                .sub("sub-it-target-link")
                .email("google_it_local@example.com")
                .emailVerified(true)
                .name("Link Target User")
                .build());
        mockMvc.perform(post("/api/auth/google/link")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new GoogleLinkRequest("token-link-target"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider", is("GOOGLE")))
                .andExpect(jsonPath("$.linkedEmail", is("google_it_local@example.com")))
                .andExpect(jsonPath("$.message", containsString("thành công")));
        });
    }

}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class PasswordResetAndChangePasswordApiTest {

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
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordResetServiceImpl passwordResetService;

    @Autowired
    private EmailVerificationServiceImpl emailVerificationService;

    @Autowired
    private Travel_Planner.Travel_Planner.repository.EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Value("${auth.password-reset.pepper:test-travel-planner-pwd-reset-hmac-secret-pepper-2026}")
    private String pepper;

    @Value("${auth.otp.pepper:travel-planner-otp-hmac-secret-pepper-2026}")
    private String emailPepper;

    @Value("${jwt.secret:404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970}")
    private String jwtSecret;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    private static final String TEST_EMAIL_PREFIX = "pwdtest_";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        objectMapper = new ObjectMapper();
        authRateLimiter.clear();
        passwordResetService.setClock(Clock.systemDefaultZone());
        emailVerificationService.setClock(Clock.systemDefaultZone());
        cleanupTestData();
    }

    @AfterEach
    void tearDown() {
        passwordResetService.setClock(Clock.systemDefaultZone());
        emailVerificationService.setClock(Clock.systemDefaultZone());
        cleanupTestData();
        authRateLimiter.clear();
    }

    private void cleanupTestData() {
        try {
            jdbcTemplate.execute("DELETE FROM email_verification_tokens WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM password_reset_tokens WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM user_sessions WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%'");
        } catch (Exception e) {
            // ignore
        }
    }

    private User createTestUser(String email, String username, boolean verified, UserStatus status) {
        User user = User.builder()
                .username(username)
                .email(email)
                .handle(username)
                .password(passwordEncoder.encode("CurrentPassword@123"))
                .fullName("Test User " + username)
                .role(Role.USER)
                .status(status)
                .emailVerified(verified)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        return userRepository.save(user);
    }

    

    

    @Test
    @DisplayName("TC-API-AUTH-18: [checkpoint matrix] gom API-AUTH-18,API-AUTH-19,API-AUTH-20 (setUp re-seed giữa cac buoc)")
    void merged_API_AUTH_18() throws Exception {
        step("TC-API-AUTH-18 buoc 1", () -> {
            setUp();
        // Bước 1 (TC cũ 47.1): user ACTIVE/verified -> 200 generic + token được tạo
        authRateLimiter.clear();
        String email1 = TEST_EMAIL_PREFIX + "existing@example.com";
        createTestUser(email1, "user_existing", true, UserStatus.ACTIVE);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu địa chỉ email tồn tại")))
                .andExpect(jsonPath("$.cooldownSeconds", is(60)));
        User user1 = userRepository.findByEmail(email1).orElseThrow();
        Optional<PasswordResetToken> tokenOpt = tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user1.getUserId());
        assertTrue(tokenOpt.isPresent(), "Token must be created for valid active verified user");

        // Bước 2 (TC cũ 47.2): email không tồn tại -> 200 cùng thông điệp generic
        authRateLimiter.clear();
        String email2 = TEST_EMAIL_PREFIX + "nonexisting@example.com";
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu địa chỉ email tồn tại")));

        // Bước 3 (TC cũ 47.3): email chưa verify -> 200 generic nhưng KHÔNG có token
        authRateLimiter.clear();
        String email3 = TEST_EMAIL_PREFIX + "unverified@example.com";
        createTestUser(email3, "user_unverified", false, UserStatus.ACTIVE);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu địa chỉ email tồn tại")));
        User user3 = userRepository.findByEmail(email3).orElseThrow();
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user3.getUserId()).isEmpty());

        // Bước 4 (TC cũ 47.4): BANNED -> 200 generic, không token
        authRateLimiter.clear();
        String email4 = TEST_EMAIL_PREFIX + "banned@example.com";
        createTestUser(email4, "user_banned", true, UserStatus.BANNED);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email4))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu địa chỉ email tồn tại")));
        User user4 = userRepository.findByEmail(email4).orElseThrow();
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user4.getUserId()).isEmpty());

        // Bước 5 (TC cũ 48): hai request liên tiếp cho cùng user ACTIVE -> request 2 nhận 429 + Retry-After
        authRateLimiter.clear();
        String email = TEST_EMAIL_PREFIX + "cooldown@example.com";
        createTestUser(email, "user_cooldown", true, UserStatus.ACTIVE);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message", containsString("Vui lòng đợi")));
        });
        step("TC-API-AUTH-19 buoc 2", () -> {
            setUp();
        // Bước 1 (TC cũ 49): OTP hợp lệ -> 200, hash mới, tokenVersion 1->2, token bị xóa
        authRateLimiter.clear();
        String email = TEST_EMAIL_PREFIX + "reset_ok@example.com";
        User user = createTestUser(email, "user_reset_ok", true, UserStatus.ACTIVE);
        String rawOtp = "654321";
        tokenRepository.save(PasswordResetToken.builder()
                .user(user).tokenHash(PasswordResetServiceImpl.hashOtp(rawOtp, pepper))
                .attempts(0).expiresAt(LocalDateTime.now().plusMinutes(15)).build());
        String newPassword = "BrandNewPassword@2026";
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(email, rawOtp, newPassword, newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("thành công")));
        User updated = userRepository.findByEmail(email).orElseThrow();
        assertTrue(passwordEncoder.matches(newPassword, updated.getPassword()));
        assertEquals(2, updated.getTokenVersion());
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user.getUserId()).isEmpty());

        // Bước 2 (TC cũ 50): 4 lần sai vẫn còn, lần 5 burn token, thông điệp "quá số lần cho phép"
        authRateLimiter.clear();
        String wrongEmail = TEST_EMAIL_PREFIX + "wrong_otp@example.com";
        User wrongUser = createTestUser(wrongEmail, "user_wrong_otp", true, UserStatus.ACTIVE);
        String validOtp = "123456";
        tokenRepository.save(PasswordResetToken.builder()
                .user(wrongUser).tokenHash(PasswordResetServiceImpl.hashOtp(validOtp, pepper))
                .attempts(0).expiresAt(LocalDateTime.now().plusMinutes(15)).build());
        ResetPasswordRequest wrongReq = new ResetPasswordRequest(wrongEmail, "999999", "NewPassword@123", "NewPassword@123");
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Bạn còn 4 lần thử")));
        for (int i = 2; i <= 4; i++) {
            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongReq)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("quá số lần cho phép")));
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(wrongUser.getUserId()).isEmpty(),
                "Token must be burned (deleted)");

        // Bước 3 (TC cũ 51): policy — ngắn dưới 6 ký tự, trùng mật khẩu hiện tại, confirm lệch -> đều 400 đặc trưng
        authRateLimiter.clear();
        String policyEmail = TEST_EMAIL_PREFIX + "policy@example.com";
        User policyUser = createTestUser(policyEmail, "user_policy", true, UserStatus.ACTIVE);
        String policyOtp = "777888";
        tokenRepository.save(PasswordResetToken.builder()
                .user(policyUser).tokenHash(PasswordResetServiceImpl.hashOtp(policyOtp, pepper))
                .attempts(0).expiresAt(LocalDateTime.now().plusMinutes(15)).build());
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(policyEmail, policyOtp, "short", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("từ 6 đến 100 ký tự")));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(policyEmail, policyOtp, "CurrentPassword@123", "CurrentPassword@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("không được trùng")));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(policyEmail, policyOtp, "ValidNewPassword@123", "DifferentPassword@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("xác nhận không khớp")));

        // Bước 4 (TC cũ 55): đồng hồ bơm được — now = expiresAt-1ms hợp lệ; == expiresAt và +1ms đều hết hạn + burn + không dùng lại được
        authRateLimiter.clear();
        Instant expiresInstant = Instant.parse("2026-11-17T12:00:00.000Z");
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime expiresAt = LocalDateTime.ofInstant(expiresInstant, zone);

        String email1 = TEST_EMAIL_PREFIX + "boundary_valid@example.com";
        User user1 = createTestUser(email1, "user_boundary_valid", true, UserStatus.ACTIVE);
        String rawOtp1 = "111222";
        tokenRepository.save(PasswordResetToken.builder()
                .user(user1).tokenHash(PasswordResetServiceImpl.hashOtp(rawOtp1, pepper))
                .attempts(0).expiresAt(expiresAt).build());
        passwordResetService.setClock(Clock.fixed(expiresInstant.minusMillis(1), zone));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(email1, rawOtp1, "ValidNewSecret@123", "ValidNewSecret@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("thành công")));

        String email2 = TEST_EMAIL_PREFIX + "boundary_exact@example.com";
        User user2 = createTestUser(email2, "user_boundary_exact", true, UserStatus.ACTIVE);
        String rawOtp2 = "333444";
        tokenRepository.save(PasswordResetToken.builder()
                .user(user2).tokenHash(PasswordResetServiceImpl.hashOtp(rawOtp2, pepper))
                .attempts(0).expiresAt(expiresAt).build());
        passwordResetService.setClock(Clock.fixed(expiresInstant, zone));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(email2, rawOtp2, "ValidNewSecret@123", "ValidNewSecret@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("hết hạn")));
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user2.getUserId()).isEmpty(),
                "Expired token at exact boundary must be consumed and deleted from database");
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(email2, rawOtp2, "ValidNewSecret@123", "ValidNewSecret@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("không tồn tại")));

        String email3 = TEST_EMAIL_PREFIX + "boundary_after@example.com";
        User user3 = createTestUser(email3, "user_boundary_after", true, UserStatus.ACTIVE);
        String rawOtp3 = "555666";
        tokenRepository.save(PasswordResetToken.builder()
                .user(user3).tokenHash(PasswordResetServiceImpl.hashOtp(rawOtp3, pepper))
                .attempts(0).expiresAt(expiresAt).build());
        passwordResetService.setClock(Clock.fixed(expiresInstant.plusMillis(1), zone));
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(email3, rawOtp3, "ValidNewSecret@123", "ValidNewSecret@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("hết hạn")));
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(user3.getUserId()).isEmpty(),
                "Expired token after boundary must be consumed and deleted from database");
        });
        step("TC-API-AUTH-20 buoc 3", () -> {
            setUp();
        // == Luồng A (TC cũ 52): changePassword revocation ==
        authRateLimiter.clear();
        String emailA = TEST_EMAIL_PREFIX + "change_pwd@example.com";
        User userA = createTestUser(emailA, "user_change_pwd", true, UserStatus.ACTIVE);

        // Bước A1: JWT_1 (tokenVersion=1) dùng được trên /api/auth/me
        String jwt1 = jwtTokenProvider.generateToken(userA);
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + jwt1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("user_change_pwd")));

        // Bước A2: đổi với currentPassword sai -> 401 "Mật khẩu hiện tại không chính xác", version giữ 1
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + jwt1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("WrongPassword@123", "ValidNewPwd@456", "ValidNewPwd@456"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("Mật khẩu hiện tại không chính xác")));
        assertEquals(1, userRepository.findByEmail(emailA).orElseThrow().getTokenVersion());

        // Bước A3: đổi hợp lệ -> 200, DB version=2, hash mới khớp
        String newPasswordA = "NewValidSecretPassword@2026";
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + jwt1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("CurrentPassword@123", newPasswordA, newPasswordA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("thành công")));
        User updatedA = userRepository.findByEmail(emailA).orElseThrow();
        assertEquals(2, updatedA.getTokenVersion());
        assertTrue(passwordEncoder.matches(newPasswordA, updatedA.getPassword()));

        // Bước A4: JWT_1 cũ bị từ chối (version kém hơn DB) -> 401
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + jwt1))
                .andExpect(status().isUnauthorized());

        // Bước A5: login password mới -> JWT_2 (version=2) dùng được
        String loginResponseJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("user_change_pwd", newPasswordA))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String jwt2 = objectMapper.readTree(loginResponseJson).get("token").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + jwt2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("user_change_pwd")));

        // == Luồng B (TC cũ 58): 3 bước forgot -> verify-reset-otp -> reset (policy lỏng) ==
        authRateLimiter.clear();
        String emailB = TEST_EMAIL_PREFIX + "three_step@example.com";
        User userB = createTestUser(emailB, "user_three_step", true, UserStatus.ACTIVE);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(emailB))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("hộp thư của bạn")));
        PasswordResetToken issuedToken = tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(userB.getUserId()).orElseThrow();
        assertNotNull(issuedToken);
        String rawOtpB = "123456";
        issuedToken.setTokenHash(PasswordResetServiceImpl.hashOtp(rawOtpB, pepper));
        tokenRepository.save(issuedToken);

        // Bước B1: verify-reset-tp OTP sai -> 400 "không chính xác"
        mockMvc.perform(post("/api/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyResetOtpRequest(emailB, "999999"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("không chính xác")));

        // Bước B2: OTP đúng -> 200 + resetToken
        String verifyRes = mockMvc.perform(post("/api/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyResetOtpRequest(emailB, rawOtpB))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken", notNullValue()))
                .andReturn().getResponse().getContentAsString();
        String resetToken = objectMapper.readTree(verifyRes).get("resetToken").asText();
        assertNotNull(resetToken);

        // Bước B3: reset với mật khẩu <6 ký tự -> 400; confirm lệch -> 400; lowercase thuần >=6 -> ACCEPTED (policy reset lỏng)
        ResetPasswordRequest shortReq = ResetPasswordRequest.builder()
                .email(emailB).resetToken(resetToken).newPassword("12345").confirmPassword("12345").build();
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("từ 6 đến 100 ký tự")));
        ResetPasswordRequest mismatchReq = ResetPasswordRequest.builder()
                .email(emailB).resetToken(resetToken).newPassword("onlylowercase").confirmPassword("mismatchpass").build();
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatchReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("xác nhận không khớp")));
        ResetPasswordRequest validResetReq = ResetPasswordRequest.builder()
                .email(emailB).resetToken(resetToken).newPassword("onlylowercase").confirmPassword("onlylowercase").build();
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validResetReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("thành công")));
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(userB.getUserId()).isEmpty());

        // Bước B4: replay cùng resetToken -> 400 (one-time enforcement)
        authRateLimiter.clear();
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validResetReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("không tồn tại hoặc đã hết hạn")));

        // Bước B5: change-password VẪN siết chính sách đặc biệt — "NoSpecial123" bị 400
        User updatedUserB = userRepository.findByEmail(emailB).orElseThrow();
        String validJwtB = jwtTokenProvider.generateToken(updatedUserB);
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + validJwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("onlylowercase", "NoSpecial123", "NoSpecial123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("ký tự đặc biệt")));
        });
    }


    

    @Test
    @DisplayName("TC-API-AUTH-21: [checkpoint matrix] gom API-AUTH-21,API-AUTH-22 (setUp re-seed giữa cac buoc)")
    void merged_API_AUTH_21() throws Exception {
        step("TC-API-AUTH-21 buoc 1", () -> {
            setUp();
        // == Phần A (TC cũ 53): legacy token mang sẵn claim userId/email/role nhưng thiếu tokenVersion ==
        String emailA = TEST_EMAIL_PREFIX + "legacy@example.com";
        User userA = createTestUser(emailA, "user_legacy", true, UserStatus.ACTIVE);
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String legacyToken = Jwts.builder()
                .subject(userA.getUsername())
                .claim("userId", userA.getUserId())
                .claim("email", userA.getEmail())
                .claim("role", userA.getRole().name())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 86400000))
                .signWith(key)
                .compact();

        // Bước A1: DB version=1 -> legacy được chấp nhận (tương thích ngược)
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("user_legacy")));

        // Bước A2: DB version bump lên 2 -> legacy không còn được tin
        userA.setTokenVersion(2);
        userRepository.save(userA);
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isUnauthorized());

        // == Phần B (TC cũ 54): ma trận strict equality trên user riêng, DB=2 ==
        String emailB = TEST_EMAIL_PREFIX + "strict_jwt@example.com";
        User userB = createTestUser(emailB, "user_strict_jwt", true, UserStatus.ACTIVE);
        userB.setTokenVersion(2);
        userRepository.save(userB);

        // Bước B1: JWT=2 khớp DB=2 -> 200
        String matchingToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", 2)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + matchingToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("user_strict_jwt")));

        // Bước B2: JWT=1 cũ hơn -> 401
        String staleToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", 1)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + staleToken))
                .andExpect(status().isUnauthorized());

        // Bước B3: JWT=3 tương lai -> 401
        String futureToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", 3)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + futureToken))
                .andExpect(status().isUnauthorized());

        // Bước B4/B5: thiếu claim — DB=1 thì dung nạp, DB>1 thì từ chối
        userB.setTokenVersion(1);
        userRepository.save(userB);
        String missingClaimToken = Jwts.builder().subject(userB.getUsername())
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + missingClaimToken))
                .andExpect(status().isOk());
        userB.setTokenVersion(2);
        userRepository.save(userB);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + missingClaimToken))
                .andExpect(status().isUnauthorized());

        // Bước B6: claim chuỗi "not_a_number" -> 401
        String malformedToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", "not_a_number")
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + malformedToken))
                .andExpect(status().isUnauthorized());

        // Bước B7: claim -1 và 0 -> 401
        String negativeToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", -1)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + negativeToken))
                .andExpect(status().isUnauthorized());
        String zeroToken = Jwts.builder().subject(userB.getUsername()).claim("tokenVersion", 0)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 86400000)).signWith(key).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + zeroToken))
                .andExpect(status().isUnauthorized());
        });
        step("TC-API-AUTH-22 buoc 2", () -> {
            setUp();
        Instant expiresInstant = Instant.parse("2026-11-17T12:00:00.000Z");
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime expiresAt = LocalDateTime.ofInstant(expiresInstant, zone);

        // Bước 1: now = expiresAt - 1ms -> 200, tài khoản được kích hoạt
        String email1 = TEST_EMAIL_PREFIX + "evt_boundary_valid@example.com";
        User user1 = createTestUser(email1, "user_evt_valid", false, UserStatus.ACTIVE);
        String rawOtp1 = "123123";
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .user(user1).tokenHash(EmailVerificationServiceImpl.hashOtp(rawOtp1, emailPepper))
                .tokenType("EMAIL_VERIFICATION").attempts(0).expiresAt(expiresAt).build());
        emailVerificationService.setClock(Clock.fixed(expiresInstant.minusMillis(1), zone));
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyEmailRequest(email1, rawOtp1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.emailVerified", is(true)));

        // Bước 2: now == expiresAt -> 400 hết hạn, token bị đốt, account vẫn chưa verify
        String email2 = TEST_EMAIL_PREFIX + "evt_boundary_exact@example.com";
        User user2 = createTestUser(email2, "user_evt_exact", false, UserStatus.ACTIVE);
        String rawOtp2 = "456456";
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .user(user2).tokenHash(EmailVerificationServiceImpl.hashOtp(rawOtp2, emailPepper))
                .tokenType("EMAIL_VERIFICATION").attempts(0).expiresAt(expiresAt).build());
        emailVerificationService.setClock(Clock.fixed(expiresInstant, zone));
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyEmailRequest(email2, rawOtp2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("hết hạn")));
        assertTrue(emailVerificationTokenRepository
                        .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user2.getUserId(), "EMAIL_VERIFICATION").isEmpty(),
                "Expired email verification token must be deleted upon expiration evaluation");
        User unchanged2 = userRepository.findByEmail(email2).orElseThrow();
        assertFalse(unchanged2.getEmailVerified());

        // Bước 3: now = expiresAt + 1ms -> 400 hết hạn, token bị đốt
        String email3 = TEST_EMAIL_PREFIX + "evt_boundary_after@example.com";
        User user3 = createTestUser(email3, "user_evt_after", false, UserStatus.ACTIVE);
        String rawOtp3 = "789789";
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .user(user3).tokenHash(EmailVerificationServiceImpl.hashOtp(rawOtp3, emailPepper))
                .tokenType("EMAIL_VERIFICATION").attempts(0).expiresAt(expiresAt).build());
        emailVerificationService.setClock(Clock.fixed(expiresInstant.plusMillis(1), zone));
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyEmailRequest(email3, rawOtp3))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("hết hạn")));
        assertTrue(emailVerificationTokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user3.getUserId(), "EMAIL_VERIFICATION").isEmpty());
        });
    }


    @Test
    @DisplayName("TC-API-AUTH-23: Migration an toàn — thêm cột email_verified/token_version trên bảng tạm không phá dữ liệu cũ; chạy lại idempotent; user legacy sau migration đăng nhập và truy cập endpoint được")
    void testLegacyUserMigrationAndAuthentication() throws Exception {
        // Bước 1: bảng tạm mô phỏng schema cũ (thiếu 2 cột) + chèn dữ liệu legacy
        jdbcTemplate.execute("DROP TEMPORARY TABLE IF EXISTS temp_legacy_users");
        jdbcTemplate.execute("""
            CREATE TEMPORARY TABLE temp_legacy_users (
                user_id INT AUTO_INCREMENT PRIMARY KEY,
                username VARCHAR(50) NOT NULL,
                email VARCHAR(100) NOT NULL,
                password VARCHAR(255) NOT NULL,
                status VARCHAR(20) NOT NULL
            )
        """);
        jdbcTemplate.execute("INSERT INTO temp_legacy_users (username, email, password, status) VALUES ('legacy_alice', 'alice@example.com', 'pwd_hash', 'ACTIVE')");
        jdbcTemplate.execute("INSERT INTO temp_legacy_users (username, email, password, status) VALUES ('legacy_bob', 'bob@example.com', 'pwd_hash', 'ACTIVE')");

        // Bước 2: migration A — email_verified TRUE cho dòng cũ, default FALSE cho dòng mới; token_version=1
        jdbcTemplate.execute("ALTER TABLE temp_legacy_users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE");
        jdbcTemplate.execute("ALTER TABLE temp_legacy_users ALTER COLUMN email_verified SET DEFAULT FALSE");
        jdbcTemplate.execute("ALTER TABLE temp_legacy_users ADD COLUMN token_version INT NOT NULL DEFAULT 1");
        Integer aliceVerified = jdbcTemplate.queryForObject("SELECT email_verified FROM temp_legacy_users WHERE username = 'legacy_alice'", Integer.class);
        Integer bobVerified = jdbcTemplate.queryForObject("SELECT email_verified FROM temp_legacy_users WHERE username = 'legacy_bob'", Integer.class);
        Integer aliceTokenVer = jdbcTemplate.queryForObject("SELECT token_version FROM temp_legacy_users WHERE username = 'legacy_alice'", Integer.class);
        assertEquals(1, aliceVerified, "Legacy user Alice must be email_verified = TRUE");
        assertEquals(1, bobVerified, "Legacy user Bob must be email_verified = TRUE");
        assertEquals(1, aliceTokenVer, "Legacy user Alice must have token_version = 1");
        jdbcTemplate.execute("INSERT INTO temp_legacy_users (username, email, password, status) VALUES ('new_user', 'new@example.com', 'pwd_hash', 'ACTIVE')");
        Integer newVerified = jdbcTemplate.queryForObject("SELECT email_verified FROM temp_legacy_users WHERE username = 'new_user'", Integer.class);
        assertEquals(0, newVerified, "New user registered after migration MUST default to email_verified = FALSE");

        // Bước 3: procedure B (idempotency) — khôi phục TRUE cho legacy không có token pending, giữ FALSE cho user mới có token
        jdbcTemplate.execute("DROP TEMPORARY TABLE IF EXISTS temp_sim_tokens");
        jdbcTemplate.execute("""
            CREATE TEMPORARY TABLE temp_sim_tokens (
                token_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                user_id INT NOT NULL
            )
        """);
        jdbcTemplate.execute("INSERT INTO temp_sim_tokens (user_id) VALUES (3)");
        jdbcTemplate.execute("UPDATE temp_legacy_users SET email_verified = 0 WHERE username = 'legacy_bob'");
        jdbcTemplate.execute("""
            UPDATE temp_legacy_users u
            LEFT JOIN temp_sim_tokens evt ON u.user_id = evt.user_id
            SET u.email_verified = TRUE
            WHERE evt.token_id IS NULL AND u.email_verified = FALSE
        """);
        Integer bobRestored = jdbcTemplate.queryForObject("SELECT email_verified FROM temp_legacy_users WHERE username = 'legacy_bob'", Integer.class);
        Integer newStillUnverified = jdbcTemplate.queryForObject("SELECT email_verified FROM temp_legacy_users WHERE username = 'new_user'", Integer.class);
        assertEquals(1, bobRestored, "Legacy Bob without token MUST be safely restored to email_verified = TRUE");
        assertEquals(0, newStillUnverified, "New unverified user with pending token MUST REMAIN email_verified = FALSE");
        jdbcTemplate.execute("DROP TEMPORARY TABLE IF EXISTS temp_sim_tokens");
        jdbcTemplate.execute("DROP TEMPORARY TABLE IF EXISTS temp_legacy_users");

        // Bước 4: user legacy đã migrate trong DB thật — login + truy cập endpoint bằng JWT mới
        String legacyEmail = TEST_EMAIL_PREFIX + "auth_migrated_legacy@example.com";
        createTestUser(legacyEmail, "user_migrated_legacy", true, UserStatus.ACTIVE);
        String loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("user_migrated_legacy", "CurrentPassword@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String jwt = objectMapper.readTree(loginRes).get("token").asText();
        assertNotNull(jwt, "Migrated legacy user must successfully receive a valid JWT token upon login");
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("user_migrated_legacy")))
                .andExpect(jsonPath("$.emailVerified", is(true)));
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class SessionManagementApiTest {

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }


    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository userSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    @Autowired(required = false)
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @org.springframework.beans.factory.annotation.Value("${auth.password-reset.pepper:test-travel-planner-pwd-reset-hmac-secret-pepper-2026}")
    private String pepper;

    private User testUser1;
    private User testUser2;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        tearDown();

        testUser1 = userRepository.save(User.builder()
                .username("sessionuser1")
                .handle("sessionuser1")
                .email("sessionuser1@example.com")
                .password(passwordEncoder.encode("Password123!"))
                .fullName("Session User One")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .build());

        testUser2 = userRepository.save(User.builder()
                .username("sessionuser2")
                .handle("sessionuser2")
                .email("sessionuser2@example.com")
                .password(passwordEncoder.encode("Password123!"))
                .fullName("Session User Two")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .build());

        authRateLimiter.clear();
    }

    @AfterEach
    void tearDown() {
        if (authRateLimiter != null) {
            authRateLimiter.clear();
        }
        if (passwordResetTokenRepository != null) {
            passwordResetTokenRepository.deleteAll();
        }
        userSessionRepository.deleteAll();
        userRepository.findByUsername("sessionuser1").ifPresent(userRepository::delete);
        userRepository.findByUsername("sessionuser2").ifPresent(userRepository::delete);
    }

    private String loginAs(String username, String password, String deviceInfo) throws Exception {
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setUsernameOrEmail(username);
        loginRequest.setPassword(password);
        var perform = post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest));
        if (deviceInfo != null) {
            perform = perform.header("X-Device-Info", deviceInfo);
        }
        MvcResult result = mockMvc.perform(perform)
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getToken();
    }

    

    

    

    @Test
    @DisplayName("TC-API-AUTH-24: [checkpoint matrix] gom API-AUTH-24,API-AUTH-25,API-AUTH-26,API-AUTH-27 (setUp re-seed giữa cac buoc)")
    void merged_API_AUTH_24() throws Exception {
        step("TC-API-AUTH-24 buoc 1", () -> {
            setUp();
        // Bước 1 (TC cũ 61): hai thiết bị của user1 — danh sách 2 phiên, flag current theo đúng token phiên gọi
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setUsernameOrEmail("sessionuser1");
        loginRequest.setPassword("Password123!");

        MvcResult login1 = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Info", "Laptop (Chrome)")
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn();
        String token1 = objectMapper.readValue(login1.getResponse().getContentAsString(), AuthResponse.class).getToken();
        String session1Id = jwtTokenProvider.getSessionIdFromToken(token1);

        MvcResult login2 = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Info", "Phone (iOS)")
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn();
        String token2 = objectMapper.readValue(login2.getResponse().getContentAsString(), AuthResponse.class).getToken();
        String session2Id = jwtTokenProvider.getSessionIdFromToken(token2);

        mockMvc.perform(get("/api/auth/sessions")
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.sessionId == '" + session2Id + "')].isCurrentSession").value(true))
                .andExpect(jsonPath("$[?(@.sessionId == '" + session1Id + "')].isCurrentSession").value(false));

        // Bước 2 (TC cũ 59): login thiết bị thứ ba — JWT mang sessionId, row ACTIVE + device info + user gán đúng, /api/auth/me 200
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Info", "Pixel 8 Pro (Android 14)")
                        .header("User-Agent", "TravelPlanner-Mobile/1.0")
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        AuthResponse authResponse = objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
        String token = authResponse.getToken();

        String sessionId = jwtTokenProvider.getSessionIdFromToken(token);
        assertThat(sessionId).isNotNull().isNotBlank();

        Optional<UserSession> sessionOpt = userSessionRepository.findBySessionId(sessionId);
        assertThat(sessionOpt).isPresent();
        UserSession session = sessionOpt.get();
        assertThat(session.getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        assertThat(session.getDeviceInfo()).isEqualTo("Pixel 8 Pro (Android 14)");
        assertThat(session.getUser().getUserId()).isEqualTo(testUser1.getUserId());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("sessionuser1")));
        });
        step("TC-API-AUTH-25 buoc 2", () -> {
            setUp();
        // Bước 1 (TC cũ 60): login -> me 200 -> logout 200 "Đăng xuất thành công" -> DB REVOKED -> me 401
        String token = loginAs("sessionuser1", "Password123!", null);
        String sessionId = jwtTokenProvider.getSessionIdFromToken(token);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Đăng xuất thành công")));

        UserSession session = userSessionRepository.findBySessionId(sessionId).orElseThrow();
        assertThat(session.getStatus()).isEqualTo(UserSessionStatus.REVOKED);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        // Bước 2 (TC cũ 65): hai phiên mới, revoke-all từ phiên 2 -> cả hai 401
        String token1 = loginAs("sessionuser1", "Password123!", null);
        String token2 = loginAs("sessionuser1", "Password123!", null);

        mockMvc.perform(post("/api/auth/sessions/revoke-all")
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isUnauthorized());
        });
        step("TC-API-AUTH-26 buoc 3", () -> {
            setUp();
        // Bước 1 (TC cũ 64): ba thiết bị — revoke-others trả revokedCount=2, hai phiên cũ 401, phiên gọi 200
        String token1 = loginAs("sessionuser1", "Password123!", null);
        String token2 = loginAs("sessionuser1", "Password123!", null);
        String token3 = loginAs("sessionuser1", "Password123!", null);

        mockMvc.perform(post("/api/auth/sessions/revoke-others")
                        .header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedCount", is(2)));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk());

        // Bước 2 (TC cũ 62): thiết bị 1+2 mới — từ thiết bị 2 revoke đúng session 1 (revokedCount=1), thiết bị 2 còn sống
        authRateLimiter.clear(); // các bước là kịch bản session độc lập, không kiểm tra rate-limit
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setUsernameOrEmail("sessionuser1");
        loginRequest.setPassword("Password123!");

        MvcResult res1 = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Info", "Device 1")
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk()).andReturn();
        String tokenNew1 = objectMapper.readValue(res1.getResponse().getContentAsString(), AuthResponse.class).getToken();
        String session1Id = jwtTokenProvider.getSessionIdFromToken(tokenNew1);

        MvcResult res2 = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Info", "Device 2")
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk()).andReturn();
        String tokenNew2 = objectMapper.readValue(res2.getResponse().getContentAsString(), AuthResponse.class).getToken();

        mockMvc.perform(post("/api/auth/sessions/" + session1Id + "/revoke")
                        .header("Authorization", "Bearer " + tokenNew2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedCount", is(1)));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + tokenNew1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + tokenNew2))
                .andExpect(status().isOk());

        // Bước 3 (TC cũ 63): user2 không thể revoke phiên của user1 — 403 và row giữ ACTIVE
        authRateLimiter.clear();
        String user1Token = loginAs("sessionuser1", "Password123!", null);
        String user1SessionId = jwtTokenProvider.getSessionIdFromToken(user1Token);
        String user2Token = loginAs("sessionuser2", "Password123!", null);

        mockMvc.perform(post("/api/auth/sessions/" + user1SessionId + "/revoke")
                        .header("Authorization", "Bearer " + user2Token))
                .andExpect(status().isForbidden());

        UserSession victim = userSessionRepository.findBySessionId(user1SessionId).orElseThrow();
        assertThat(victim.getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        });
        step("TC-API-AUTH-27 buoc 4", () -> {
            setUp();
        // Phần A (TC cũ 66): change-password thu hồi 2 phiên, list sau đó có 3 row (2 REVOKED + 1 ACTIVE mới)
        String token1 = loginAs("sessionuser1", "Password123!", null);
        String sessionId1 = jwtTokenProvider.getSessionIdFromToken(token1);
        String token2 = loginAs("sessionuser1", "Password123!", null);
        String sessionId2 = jwtTokenProvider.getSessionIdFromToken(token2);

        assertThat(userSessionRepository.findBySessionId(sessionId1).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        assertThat(userSessionRepository.findBySessionId(sessionId2).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);

        String newPassword = "NewValidPassword123!";
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("Password123!", newPassword, newPassword))))
                .andExpect(status().isOk());

        assertThat(userSessionRepository.findBySessionId(sessionId1).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.REVOKED);
        assertThat(userSessionRepository.findBySessionId(sessionId2).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.REVOKED);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isUnauthorized());

        String token3 = loginAs("sessionuser1", newPassword, null);
        String sessionId3 = jwtTokenProvider.getSessionIdFromToken(token3);
        assertThat(userSessionRepository.findBySessionId(sessionId3).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("sessionuser1")));
        mockMvc.perform(get("/api/auth/sessions").header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        // Phần B (TC cũ 67 - chạy trên testUser2 để không đụng state mật khẩu của user1): reset-password cũng thu hồi sạch
        authRateLimiter.clear(); // Phần A/B là hai kịch bản độc lập
        String resetToken1 = loginAs("sessionuser2", "Password123!", null);
        String resetSessionId1 = jwtTokenProvider.getSessionIdFromToken(resetToken1);
        String resetToken2 = loginAs("sessionuser2", "Password123!", null);
        String resetSessionId2 = jwtTokenProvider.getSessionIdFromToken(resetToken2);

        assertThat(userSessionRepository.findBySessionId(resetSessionId1).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        assertThat(userSessionRepository.findBySessionId(resetSessionId2).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);

        String rawOtp = "987654";
        String tokenHash = PasswordResetServiceImpl.hashOtp(rawOtp, pepper);
        PasswordResetToken resetTokenFixture = PasswordResetToken.builder()
                .user(testUser2)
                .tokenHash(tokenHash)
                .attempts(0)
                .expiresAt(java.time.LocalDateTime.now().plusMinutes(15))
                .createdAt(java.time.LocalDateTime.now())
                .build();
        if (passwordResetTokenRepository != null) {
            passwordResetTokenRepository.save(resetTokenFixture);
        }

        String resetNewPassword = "BrandNewResetPass123!";
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest("sessionuser2@example.com", rawOtp, resetNewPassword, resetNewPassword))))
                .andExpect(status().isOk());

        assertThat(userSessionRepository.findBySessionId(resetSessionId1).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.REVOKED);
        assertThat(userSessionRepository.findBySessionId(resetSessionId2).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.REVOKED);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + resetToken1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + resetToken2))
                .andExpect(status().isUnauthorized());

        String freshToken = loginAs("sessionuser2", resetNewPassword, null);
        String freshSessionId = jwtTokenProvider.getSessionIdFromToken(freshToken);
        assertThat(userSessionRepository.findBySessionId(freshSessionId).orElseThrow().getStatus()).isEqualTo(UserSessionStatus.ACTIVE);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("sessionuser2")));
        });
    }

}
