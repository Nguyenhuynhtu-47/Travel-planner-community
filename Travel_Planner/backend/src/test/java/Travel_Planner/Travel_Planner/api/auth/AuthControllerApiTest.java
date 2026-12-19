package Travel_Planner.Travel_Planner.api.auth;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;

import Travel_Planner.Travel_Planner.dto.request.LoginRequest;
import Travel_Planner.Travel_Planner.dto.request.RegisterRequest;
import Travel_Planner.Travel_Planner.dto.request.ResendVerificationRequest;
import Travel_Planner.Travel_Planner.dto.request.VerifyEmailRequest;
import Travel_Planner.Travel_Planner.model.EmailVerificationToken;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.EmailVerificationTokenRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.RatingRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.AuthRateLimiter;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Đăng ký/đăng nhập/xác minh email qua HTTP — validation, conflict, chống dò account, RBAC filter chain, CORS, rate-limit, FK guard. */
@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AuthControllerApiTest {

        @Autowired
        private WebApplicationContext context;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private EmailVerificationTokenRepository tokenRepository;

        @Value("${auth.otp.pepper:travel-planner-otp-hmac-secret-pepper-2026}")
        private String pepper;

        @Autowired
        private ItineraryRepository itineraryRepository;

        @Autowired
        private RatingRepository ratingRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private JwtTokenProvider jwtTokenProvider;

        @Autowired
        private AuthRateLimiter authRateLimiter;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private ObjectMapper objectMapper;

        private MockMvc mockMvc;

        @BeforeEach
        void setUp() {
                this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(springSecurity())
                                .build();
                authRateLimiter.clear();
                cleanDatabaseTables();
        }

        @AfterEach
        void tearDown() {
                authRateLimiter.clear();
                cleanDatabaseTables();
        }

        private void cleanDatabaseTables() {
                TestDatabaseCleaner.clean(jdbcTemplate);
        }

        private User activeUser(String username, String email, String rawPassword, boolean verified, UserStatus status) {
                User user = User.builder().username(username).email(email)
                                .password(passwordEncoder.encode(rawPassword)).fullName(username)
                                .role(Role.USER).status(status).emailVerified(verified).build();
                return userRepository.save(user);
        }

        

        

            private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

        @Test
        @DisplayName("TC-API-AUTH-01: [checkpoint matrix] gom API-AUTH-01,API-AUTH-02,API-AUTH-03 (setUp re-seed giữa cac buoc)")
        void merged_API_AUTH_01() throws Exception {
        step("TC-API-AUTH-01 buoc 1", () -> {
            setUp();
                RegisterRequest request = RegisterRequest.builder()
                                .username("testuser")
                                .email("test@example.com")
                                .password("Password123")
                                .fullName("Test User")
                                .build();

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.requiresVerification").value(true))
                                .andExpect(jsonPath("$.email").value("test@example.com"))
                                .andExpect(jsonPath("$.message").isNotEmpty())
                                .andExpect(jsonPath("$.token").doesNotExist())
                                .andExpect(jsonPath("$.user.password").doesNotExist())
                                .andExpect(jsonPath("$.user.emailVerified").value(false));

                // Verify token created in database
                User createdUser = userRepository.findByUsername("testuser").orElseThrow();
                assertFalse(createdUser.getEmailVerified());
                assertTrue(tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(createdUser.getUserId(),
                                "EMAIL_VERIFICATION").isPresent(), "TC-API-AUTH-01: OTP lưu dưới dạng hash cho user mới");
        });
        step("TC-API-AUTH-02 buoc 2", () -> {
            setUp();
                // Bước 1 (TC cũ 02): tất cả field trống -> 400 + lỗi validation cho cả 4 mục
                RegisterRequest blank = RegisterRequest.builder()
                                .username("").email("").password("").fullName("").build();
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(blank)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.validationErrors.username").isNotEmpty())
                                .andExpect(jsonPath("$.validationErrors.email").isNotEmpty())
                                .andExpect(jsonPath("$.validationErrors.password").isNotEmpty())
                                .andExpect(jsonPath("$.validationErrors.fullName").isNotEmpty());

                // Bước 2 (TC cũ 03): email sai định dạng + mật khẩu dưới 6 ký tự -> thông điệp tiếng Việt đặc trưng
                RegisterRequest malformed = RegisterRequest.builder()
                                .username("validuser").email("not-an-email").password("123").fullName("User Name").build();
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(malformed)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.validationErrors.email").value("Email không đúng định dạng"))
                                .andExpect(jsonPath("$.validationErrors.password")
                                                .value("Mật khẩu phải có tối thiểu 6 ký tự"));

                // Bước 3 (TC cũ 22): username chứa khoảng trắng -> 400
                RegisterRequest withSpace = RegisterRequest.builder()
                                .username("user name with space").email("userspace@example.com")
                                .password("Password123").fullName("User Space").build();
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(withSpace)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.validationErrors.username").exists());

                // Bước 4 (TC cũ 23): username chứa ký tự đặc biệt -> 400
                RegisterRequest withSpecial = RegisterRequest.builder()
                                .username("user@invalid#name!").email("userinvalid@example.com")
                                .password("Password123").fullName("User Invalid").build();
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(withSpecial)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.validationErrors.username").exists());
        });
        step("TC-API-AUTH-03 buoc 3", () -> {
            setUp();
                // Bước 1 (TC cũ 04): trùng username, email khác -> 409 "Tên đăng nhập đã tồn tại"
                User existing = User.builder()
                                .username("existinguser").email("existing@example.com")
                                .password(passwordEncoder.encode("Password123")).fullName("Existing User")
                                .role(Role.USER).status(UserStatus.ACTIVE).build();
                userRepository.save(existing);

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(RegisterRequest.builder()
                                                .username("existinguser").email("other@example.com")
                                                .password("Password123").fullName("Other User").build())))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.status").value(409))
                                .andExpect(jsonPath("$.message").value("Tên đăng nhập đã tồn tại"));

                // Bước 2 (TC cũ 05): trùng email, username khác -> 409 "Email đã được sử dụng"
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(RegisterRequest.builder()
                                                .username("usertwo").email("existing@example.com")
                                                .password("Password123").fullName("User Two").build())))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.status").value(409))
                                .andExpect(jsonPath("$.message").value("Email đã được sử dụng"));
        });
        }


        

        

                @Test
        @DisplayName("TC-API-AUTH-04: [checkpoint matrix] gom API-AUTH-04,API-AUTH-05,API-AUTH-06 (setUp re-seed giữa cac buoc)")
        void merged_API_AUTH_04() throws Exception {
        step("TC-API-AUTH-04 buoc 1", () -> {
            setUp();
                // Bước 1 (TC cũ 06): username
                activeUser("loginuser", "login@example.com", "MyPassword123", true, UserStatus.ACTIVE);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("loginuser").password("MyPassword123").build())))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.token").isNotEmpty())
                                .andExpect(jsonPath("$.user.username").value("loginuser"))
                                .andExpect(jsonPath("$.user.password").doesNotExist());

                // Bước 2 (TC cũ 07): email cũng resolve đúng tài khoản
                activeUser("emailuser", "usermail@example.com", "MyPassword123", true, UserStatus.ACTIVE);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("usermail@example.com").password("MyPassword123").build())))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.token").isNotEmpty())
                                .andExpect(jsonPath("$.user.username").value("emailuser"));
        });
        step("TC-API-AUTH-05 buoc 2", () -> {
            setUp();
                // Bước 1 (TC cũ 08): sai mật khẩu -> 401 generic
                activeUser("wrongpassuser", "wrongpass@example.com", "CorrectPassword", true, UserStatus.ACTIVE);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("wrongpassuser").password("IncorrectPassword").build())))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message").value("Tên đăng nhập hoặc mật khẩu không chính xác"));

                // Bước 2 (TC cũ 09 + 28 gộp): user ma cũng trả đúng chuỗi 401 ở bước 1 — hợp đồng chống enumerate (drop TC cũ 28: trùng lặp 100% với TC cũ 09)
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("nosuchuser").password("AnyPassword").build())))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message").value("Tên đăng nhập hoặc mật khẩu không chính xác"));
        });
        step("TC-API-AUTH-06 buoc 3", () -> {
            setUp();
                // Bước 1 (TC cũ 10): BANNED -> 403 "đã bị khóa do vi phạm chính sách"
                activeUser("banneduser", "banned@example.com", "Password123", true, UserStatus.BANNED);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("banneduser").password("Password123").build())))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.status").value(403))
                                .andExpect(jsonPath("$.message")
                                                .value("Tài khoản của bạn đã bị khóa do vi phạm chính sách"));

                // Bước 2 (TC cũ 11): INACTIVE -> 403 "đang bị vô hiệu hóa"
                activeUser("inactiveuser", "inactive@example.com", "Password123", true, UserStatus.INACTIVE);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("inactiveuser").password("Password123").build())))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.status").value(403))
                                .andExpect(jsonPath("$.message").value("Tài khoản của bạn đang bị vô hiệu hóa"));

                // Bước 3 (TC cũ 29): ACTIVE nhưng emailVerified=false -> 403 "chưa được kích hoạt"
                activeUser("unverifieduser", "unverified@example.com", "Password123", false, UserStatus.ACTIVE);
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(LoginRequest.builder()
                                                .usernameOrEmail("unverifieduser").password("Password123").build())))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.status").value(403))
                                .andExpect(jsonPath("$.message").value(
                                                "Tài khoản chưa được kích hoạt. Vui lòng kiểm tra email xác thực."));
        });
        }


        

        

        @Test
        @DisplayName("TC-API-AUTH-09: GET /api/auth/me — token hợp lệ trả profile không password; thiếu/expired/tampered token và user bị BAN sau khi cấp token đều 401")
        void getCurrentUser_tokenStateMatrix() throws Exception {
                // Bước 1 (TC cũ 17): token hợp lệ -> 200 + các trường public, không lộ password
                User user = activeUser("meuser", "me@example.com", "Password123", true, UserStatus.ACTIVE);
                user.setFullName("Current User");
                userRepository.save(user);
                String token = jwtTokenProvider.generateToken(user);
                mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.username").value("meuser"))
                                .andExpect(jsonPath("$.email").value("me@example.com"))
                                .andExpect(jsonPath("$.fullName").value("Current User"))
                                .andExpect(jsonPath("$.role").value("USER"))
                                .andExpect(jsonPath("$.status").value("ACTIVE"))
                                .andExpect(jsonPath("$.password").doesNotExist());

                // Bước 2 (TC cũ 18): không token -> 401
                mockMvc.perform(get("/api/auth/me"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));

                // Bước 3 (TC cũ 19): token ký đúng khóa nhưng đã hết hạn -> 401
                SecretKey key = Keys.hmacShaKeyFor("404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970"
                                .getBytes(StandardCharsets.UTF_8));
                String expiredToken = Jwts.builder()
                                .subject("expireduser")
                                .issuedAt(new Date(System.currentTimeMillis() - 200000))
                                .expiration(new Date(System.currentTimeMillis() - 100000))
                                .signWith(key)
                                .compact();
                mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expiredToken))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));

                // Bước 4 (TC cũ 20): token bị sửa signature -> 401
                String validToken = jwtTokenProvider.generateToken(user);
                mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + validToken + "invalid-signature"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));

                // Bước 5 (TC cũ 21): tài khoản bị BAN SAU khi token đã cấp -> token hết hiệu lực, 401
                User bannedLater = activeUser("bannedlater", "bannedlater@example.com", "Password123", true, UserStatus.ACTIVE);
                String preBanToken = jwtTokenProvider.generateToken(bannedLater);
                bannedLater.setStatus(UserStatus.BANNED);
                userRepository.save(bannedLater);
                mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + preBanToken))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));
        }

                @Test
        @DisplayName("TC-API-AUTH-07: [checkpoint matrix] gom API-AUTH-07,API-AUTH-08,API-AUTH-10 (setUp re-seed giữa cac buoc)")
        void merged_API_AUTH_07() throws Exception {
        step("TC-API-AUTH-07 buoc 1", () -> {
            setUp();
                // Bước 1 (TC cũ 12): health công khai
                mockMvc.perform(get("/api/health"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("UP"));

                // Bước 2 (TC cũ 13): /api/user/profile không token -> 401
                mockMvc.perform(get("/api/user/profile"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));

                // Bước 3 (TC cũ 14): /api/admin/users không token -> 401
                mockMvc.perform(get("/api/admin/users"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.message")
                                                .value("Yêu cầu xác thực: Token không hợp lệ hoặc đã hết hạn"));
        });
        step("TC-API-AUTH-08 buoc 2", () -> {
            setUp();
                // Bước 1 (TC cũ 15): USER token -> 403 "không có quyền"
                User normalUser = activeUser("reguser", "reguser@example.com", "Password123", true, UserStatus.ACTIVE);
                String userToken = jwtTokenProvider.generateToken(normalUser);
                mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + userToken))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.status").value(403))
                                .andExpect(jsonPath("$.message").value("Bạn không có quyền truy cập tài nguyên này"));

                // Bước 2 (TC cũ 16): ADMIN token -> qua security (200, không 401/403)
                User adminUser = User.builder().username("sysadmin").email("admin@example.com")
                                .password(passwordEncoder.encode("AdminPass123")).fullName("System Admin")
                                .role(Role.ADMIN).status(UserStatus.ACTIVE).emailVerified(true).build();
                userRepository.save(adminUser);
                String adminToken = jwtTokenProvider.generateToken(adminUser);
                mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                                .andExpect(status().isOk());
        });
        step("TC-API-AUTH-10 buoc 3", () -> {
            setUp();
                // Bước 1 (TC cũ 24): localhost:8081 thuộc allowlist
                mockMvc.perform(options("/api/health")
                                .header("Origin", "http://localhost:8081")
                                .header("Access-Control-Request-Method", "GET"))
                                .andExpect(status().isOk())
                                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:8081"))
                                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));

                // Bước 2 (TC cũ 25): origin độc hại -> 403, không lộ header
                mockMvc.perform(options("/api/health")
                                .header("Origin", "http://malicious-untrusted-site.com")
                                .header("Access-Control-Request-Method", "GET"))
                                .andExpect(status().isForbidden())
                                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        });
        }


        

                @Test
        @DisplayName("TC-API-AUTH-11: [checkpoint matrix] gom API-AUTH-11,API-AUTH-12 (setUp re-seed giữa cac buoc)")
        void merged_API_AUTH_11() throws Exception {
        step("TC-API-AUTH-11 buoc 1", () -> {
            setUp();
                // Bước 1 (TC cũ 30): OTP hợp lệ -> 200 Bearer, user verified, token bị đốt
                User user = activeUser("verifyuser", "verify@example.com", "Password123", false, UserStatus.ACTIVE);
                String otp = "123456";
                tokenRepository.save(EmailVerificationToken.builder().user(user)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp(otp, pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(0)
                                .expiresAt(LocalDateTime.now().plusMinutes(15)).build());
                mockMvc.perform(post("/api/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new VerifyEmailRequest("verify@example.com", otp))))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.token").isNotEmpty())
                                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                                .andExpect(jsonPath("$.user.email").value("verify@example.com"))
                                .andExpect(jsonPath("$.user.emailVerified").value(true));
                assertTrue(tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(),
                                "EMAIL_VERIFICATION").isEmpty(), "TC-API-AUTH-11 bước 1: token phải bị đốt sau verify");
                assertTrue(userRepository.findById(user.getUserId()).orElseThrow().getEmailVerified());

                // Bước 2 (TC cũ 31): OTP sai -> 400 còn 4 lần thử, attempts tăng 1
                User wrongOtpUser = activeUser("wrongotpuser", "wrongotp@example.com", "Password123", false, UserStatus.ACTIVE);
                tokenRepository.save(EmailVerificationToken.builder().user(wrongOtpUser)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp(otp, pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(0)
                                .expiresAt(LocalDateTime.now().plusMinutes(15)).build());
                mockMvc.perform(post("/api/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new VerifyEmailRequest("wrongotp@example.com", "999999"))))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.message").value(
                                                containsString("Mã xác thực không chính xác. Bạn còn 4 lần thử.")));
                assertEquals(1, tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(
                                wrongOtpUser.getUserId(), "EMAIL_VERIFICATION").orElseThrow().getAttempts());

                // Bước 3 (TC cũ 32): attempts=4 + OTP sai -> 400 quá số lần, token bị đốt
                User burnUser = activeUser("burnotpuser", "burnotp@example.com", "Password123", false, UserStatus.ACTIVE);
                tokenRepository.save(EmailVerificationToken.builder().user(burnUser)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp(otp, pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(4)
                                .expiresAt(LocalDateTime.now().plusMinutes(15)).build());
                mockMvc.perform(post("/api/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new VerifyEmailRequest("burnotp@example.com", "999999"))))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.message")
                                                .value(containsString("Bạn đã nhập sai quá số lần cho phép.")));
                assertTrue(tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(
                                burnUser.getUserId(), "EMAIL_VERIFICATION").isEmpty());

                // Bước 4 (TC cũ 33): token hết hạn + OTP đúng -> 400 "đã hết hạn"
                User expiredUser = activeUser("expiredotpuser", "expiredotp@example.com", "Password123", false, UserStatus.ACTIVE);
                tokenRepository.save(EmailVerificationToken.builder().user(expiredUser)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp(otp, pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(0)
                                .expiresAt(LocalDateTime.now().minusMinutes(5)).build());
                mockMvc.perform(post("/api/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new VerifyEmailRequest("expiredotp@example.com", otp))))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.message").value(containsString("Mã xác thực đã hết hạn.")));

                // Bước 5 (TC cũ 34): user đã verify trước đó -> 400 "đã được kích hoạt trước đó"
                activeUser("alreadyverified", "already@example.com", "Password123", true, UserStatus.ACTIVE);
                mockMvc.perform(post("/api/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new VerifyEmailRequest("already@example.com", otp))))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").value("Tài khoản đã được kích hoạt trước đó."));
        });
        step("TC-API-AUTH-12 buoc 2", () -> {
            setUp();
                // Bước 1 (TC cũ 35): token tạo 120s trước (> cooldown 60) -> 200 + cooldownSeconds=60
                User user = activeUser("resenduser", "resend@example.com", "Password123", false, UserStatus.ACTIVE);
                tokenRepository.save(EmailVerificationToken.builder().user(user)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp("111111", pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(0)
                                .expiresAt(LocalDateTime.now().plusMinutes(13))
                                .createdAt(LocalDateTime.now().minusSeconds(120)).build());
                mockMvc.perform(post("/api/auth/resend-verification")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                                ResendVerificationRequest.builder().email("resend@example.com").build())))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                                .andExpect(jsonPath("$.message").value(containsString("Mã xác thực mới đã được gửi")));

                // Bước 2 (TC cũ 36): token mới tạo 10s trước -> 429 "Vui lòng đợi"
                User cooldownUser = activeUser("cooldownuser", "cooldown@example.com", "Password123", false, UserStatus.ACTIVE);
                tokenRepository.save(EmailVerificationToken.builder().user(cooldownUser)
                                .tokenHash(EmailVerificationServiceImpl.hashOtp("111111", pepper))
                                .tokenType("EMAIL_VERIFICATION").attempts(0)
                                .expiresAt(LocalDateTime.now().plusMinutes(15))
                                .createdAt(LocalDateTime.now().minusSeconds(10)).build());
                mockMvc.perform(post("/api/auth/resend-verification")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                                ResendVerificationRequest.builder().email("cooldown@example.com").build())))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(jsonPath("$.status").value(429))
                                .andExpect(jsonPath("$.message").value(containsString("Vui lòng đợi")));

                // Bước 3 (TC cũ 37): email không tồn tại -> 200 generic "Nếu email tồn tại"
                mockMvc.perform(post("/api/auth/resend-verification")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                                ResendVerificationRequest.builder().email("ghostemail@example.com").build())))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                                .andExpect(jsonPath("$.message").value(containsString("Nếu email tồn tại")));
        });
        }


        

                @Test
        @DisplayName("TC-API-AUTH-13: [checkpoint matrix] gom API-AUTH-13,API-AUTH-14 (setUp re-seed giữa cac buoc)")
        void merged_API_AUTH_13() throws Exception {
        step("TC-API-AUTH-13 buoc 1", () -> {
            setUp();
                // Bước 1 (TC cũ 26): 5 lần login sai từ 192.168.1.100 -> lần 6 nhận 429
                activeUser("ratelimituser", "ratelimit@example.com", "Password123", true, UserStatus.ACTIVE);
                LoginRequest request = LoginRequest.builder()
                                .usernameOrEmail("ratelimituser").password("WrongPassword").build();
                for (int i = 0; i < 5; i++) {
                        mockMvc.perform(post("/api/auth/login")
                                        .with(req -> {
                                                req.setRemoteAddr("192.168.1.100");
                                                return req;
                                        })
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                                        .andExpect(status().isUnauthorized());
                }
                mockMvc.perform(post("/api/auth/login")
                                .with(req -> {
                                        req.setRemoteAddr("192.168.1.100");
                                        return req;
                                })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(header().string("Retry-After", "60"))
                                .andExpect(jsonPath("$.status").value(429))
                                .andExpect(jsonPath("$.message").value(containsString("quá nhiều yêu cầu")));

                // Bước 2 (TC cũ 27): register đủ 3 lượt từ 192.168.1.101 -> lượt thứ 4 429 Retry-After 600
                for (int i = 0; i < 3; i++) {
                        mockMvc.perform(post("/api/auth/register")
                                        .with(req -> {
                                                req.setRemoteAddr("192.168.1.101");
                                                return req;
                                        })
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(RegisterRequest.builder()
                                                        .username("rateuser" + i).email("rateuser" + i + "@example.com")
                                                        .password("Password123").fullName("Rate User " + i).build())))
                                        .andExpect(status().isCreated());
                }
                mockMvc.perform(post("/api/auth/register")
                                .with(req -> {
                                        req.setRemoteAddr("192.168.1.101");
                                        return req;
                                })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(RegisterRequest.builder()
                                                .username("rateuser4").email("rateuser4@example.com")
                                                .password("Password123").fullName("Rate User 4").build())))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(header().string("Retry-After", "600"))
                                .andExpect(jsonPath("$.status").value(429))
                                .andExpect(jsonPath("$.message").value(containsString("quá nhiều yêu cầu đăng ký")));
        });
        step("TC-API-AUTH-14 buoc 2", () -> {
            setUp();
                // Bước 1 (TC cũ 38): 10 request verify từ 192.168.1.150 -> thứ 11 429 Retry-After 60
                VerifyEmailRequest request = VerifyEmailRequest.builder()
                                .email("verifyrate@example.com").code("123456").build();
                for (int i = 0; i < 10; i++) {
                        mockMvc.perform(post("/api/auth/verify-email")
                                        .with(req -> {
                                                req.setRemoteAddr("192.168.1.150");
                                                return req;
                                        })
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                                        .andExpect(status().isBadRequest());
                }
                mockMvc.perform(post("/api/auth/verify-email")
                                .with(req -> {
                                        req.setRemoteAddr("192.168.1.150");
                                        return req;
                                })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(header().string("Retry-After", "60"))
                                .andExpect(jsonPath("$.status").value(429));

                // Bước 2 (TC cũ 39): 3 request resend từ 192.168.1.151 -> thứ 4 429 Retry-After 3600
                ResendVerificationRequest resend = ResendVerificationRequest.builder()
                                .email("ghostrate@example.com").build();
                for (int i = 0; i < 3; i++) {
                        mockMvc.perform(post("/api/auth/resend-verification")
                                        .with(req -> {
                                                req.setRemoteAddr("192.168.1.151");
                                                return req;
                                        })
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(resend)))
                                        .andExpect(status().isOk());
                }
                mockMvc.perform(post("/api/auth/resend-verification")
                                .with(req -> {
                                        req.setRemoteAddr("192.168.1.151");
                                        return req;
                                })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(resend)))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(header().string("Retry-After", "3600"))
                                .andExpect(jsonPath("$.status").value(429));
        });
        }


        @Test
        @DisplayName("TC-API-AUTH-15: Guard DB — foreign key checks phải luôn bật (=1) để ràng buộc toàn vẹn bản nhất quán")
        void database_foreignKeyChecks_shouldRemainStrictlyEnabled() {
                Integer fkChecks = jdbcTemplate.queryForObject("SELECT @@FOREIGN_KEY_CHECKS", Integer.class);
                org.junit.jupiter.api.Assertions.assertEquals(1, fkChecks,
                                "Foreign key checks must remain strictly enabled (1)");
        }
}
