package Travel_Planner.Travel_Planner.unit.security.auth;

import Travel_Planner.Travel_Planner.dto.request.LoginRequest;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.AuthRateLimiter;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.UserHandleService;
import Travel_Planner.Travel_Planner.service.impl.AuthServiceImpl;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthSecurityTest {
    private PasswordEncoder passwordEncoder;
    private UserRepository userRepository;
    private JwtTokenProvider jwtTokenProvider;
    private UserHandleService userHandleService;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userRepository = mock(UserRepository.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        userHandleService = mock(UserHandleService.class);
        authService = new AuthServiceImpl(userRepository, passwordEncoder, jwtTokenProvider, userHandleService);
    }

    private User passwordAccount() {
        passwordEncoder = mock(PasswordEncoder.class);
        authService = new AuthServiceImpl(userRepository, passwordEncoder, jwtTokenProvider, userHandleService);
        var user = User.builder().userId(1).username("owner").password("old-encoded")
                .status(UserStatus.ACTIVE).tokenVersion(3).build();
        when(userRepository.findByUsernameForUpdate("owner")).thenReturn(Optional.of(user));
        return user;
    }

    private Travel_Planner.Travel_Planner.dto.request.ChangePasswordRequest passwordRequest(String next, String confirm) {
        return Travel_Planner.Travel_Planner.dto.request.ChangePasswordRequest.builder()
                .currentPassword("Current-password1!").newPassword(next).confirmPassword(confirm).build();
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-41: UserDetails principal — ánh xạ quyền/username/tokenVersion từ DB; chưa verify, INACTIVE, BANNED đều disabled/khóa; version null mặc định 1; user lạ ném UsernameNotFound")
    void securityPrincipalUsesCurrentAccountStatusVerificationRoleAndTokenVersion() {
        var repository = mock(UserRepository.class);
        var detailsService = new Travel_Planner.Travel_Planner.security.UserDetailsServiceImpl(repository);
        var user = User.builder().userId(7).username("login").email("account@example.test")
                .password("stored-hash").role(Role.ADMIN)
                .status(UserStatus.ACTIVE).emailVerified(true).tokenVersion(3).build();
        when(repository.findByUsernameOrEmail("account@example.test", "account@example.test")).thenReturn(Optional.of(user));

        // Bước 1: account ACTIVE/verified -> enabled, ROLE_ADMIN, tokenVersion giữ nguyên
        var principal = (Travel_Planner.Travel_Planner.security.CustomUserDetails) detailsService.loadUserByUsername("account@example.test");
        assertTrue(principal.isEnabled(), "TC-UNIT-AUTH-41 bước 1");
        assertEquals("login", principal.getUsername());
        assertEquals(3, principal.getTokenVersion());
        assertEquals("ROLE_ADMIN", principal.getAuthorities().iterator().next().getAuthority());

        // Bước 2: email chưa verify -> disabled
        user.setEmailVerified(false);
        assertFalse(detailsService.loadUserByUsername("account@example.test").isEnabled(), "TC-UNIT-AUTH-41 bước 2");

        // Bước 3: INACTIVE/BANNED -> disabled và accountNonLocked=false
        user.setEmailVerified(true);
        for (UserStatus status : new UserStatus[]{UserStatus.INACTIVE, UserStatus.BANNED}) {
            user.setStatus(status);
            assertFalse(detailsService.loadUserByUsername("account@example.test").isEnabled(), "TC-UNIT-AUTH-41 bước 3: " + status);
        }
        assertFalse(detailsService.loadUserByUsername("account@example.test").isAccountNonLocked());

        // Bước 4: tokenVersion null hoặc 0 (dòng legacy chưa backfill) -> suy về 1; user không tồn tại -> UsernameNotFoundException
        user.setTokenVersion(null);
        assertEquals(1, ((Travel_Planner.Travel_Planner.security.CustomUserDetails) detailsService.loadUserByUsername("account@example.test")).getTokenVersion(),
                "TC-UNIT-AUTH-41 bước 4");
        user.setTokenVersion(0);
        assertEquals(1, ((Travel_Planner.Travel_Planner.security.CustomUserDetails) detailsService.loadUserByUsername("account@example.test")).getTokenVersion(),
                "TC-UNIT-AUTH-41 bước 4b: version 0 quy về 1");
        assertThrows(org.springframework.security.core.userdetails.UsernameNotFoundException.class,
                () -> detailsService.loadUserByUsername("missing"));
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-42: getCurrentUser — ACTIVE/verified trả danh tính public (id+handle); BANNED/INACTIVE/chưa verify -> 403; user lạ -> 401")
    void currentUserRequiresActiveVerifiedAccountAndReturnsPublicIdentity() {
        var user = User.builder().userId(1).username("owner").handle("owner.handle")
                .email("owner@example.invalid").status(UserStatus.ACTIVE).emailVerified(true).build();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(user));

        // Bước 1: hợp lệ -> DTO public không lộ nhạy cảm
        var response = authService.getCurrentUser("owner");
        assertEquals(1, response.getUserId(), "TC-UNIT-AUTH-42 bước 1");
        assertEquals("owner.handle", response.getHandle());

        // Bước 2: hai trạng thái khóa -> 403
        for (var status : new UserStatus[]{UserStatus.BANNED, UserStatus.INACTIVE}) {
            user.setStatus(status);
            assertThrows(ForbiddenException.class, () -> authService.getCurrentUser("owner"),
                    "TC-UNIT-AUTH-42 bước 2: " + status);
        }

        // Bước 3: ACTIVE nhưng chưa verify -> 403; user không tồn tại -> 401
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(false);
        assertThrows(ForbiddenException.class, () -> authService.getCurrentUser("owner"), "TC-UNIT-AUTH-42 bước 3a");
        assertThrows(UnauthorizedException.class, () -> authService.getCurrentUser("missing"), "TC-UNIT-AUTH-42 bước 3b");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-43: changePassword — thu hồi mọi phiên TRƯỚC khi lưu hash mới và tăng tokenVersion; mật khẩu hiện tại sai -> BadCredentials; confirm lệch/trùng mật khẩu cũ -> 400; account khóa -> 403 trước khi chạm encoder; user lạ -> 401")
    void passwordChangeValidationMatrix() {
        // Bước 1 (TC cũ 03): đủ điều kiện — hash mới lưu, version 3->4, revoke phiên chạy trước userRepository.save
        var user = passwordAccount();
        var sessions = mock(Travel_Planner.Travel_Planner.repository.UserSessionRepository.class);
        authService = new AuthServiceImpl(userRepository, passwordEncoder, jwtTokenProvider,
                userHandleService, null, null, sessions);
        when(passwordEncoder.matches("Current-password1!", "old-encoded")).thenReturn(true);
        when(passwordEncoder.encode("Next-password2!")).thenReturn("new-encoded");
        var response = authService.changePassword("owner", passwordRequest("Next-password2!", "Next-password2!"));
        assertEquals("new-encoded", user.getPassword(), "TC-UNIT-AUTH-43 bước 1");
        assertEquals(4, user.getTokenVersion());
        assertNotNull(user.getUpdatedAt());
        assertFalse(response.getMessage().isBlank());
        var order = inOrder(sessions, userRepository);
        order.verify(sessions).revokeAllSessionsForUser(eq(1), any(), any());
        order.verify(userRepository).save(user);

        // Bước 2 (TC cũ 04): mật khẩu hiện tại sai (encoder mock trả false) -> BadCredentials, credentials giữ nguyên
        user = passwordAccount();
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> authService.changePassword("owner", passwordRequest("Next-password2!", "Next-password2!")),
                "TC-UNIT-AUTH-43 bước 2");
        assertEquals("old-encoded", user.getPassword());
        assertEquals(3, user.getTokenVersion());
        verify(userRepository, never()).save(user);

        // Bước 3 (TC cũ 05): confirm lệch -> 400; mật khẩu mới trùng hash hiện tại -> 400; không ghi thêm
        user = passwordAccount();
        when(passwordEncoder.matches("Current-password1!", "old-encoded")).thenReturn(true);
        assertThrows(Travel_Planner.Travel_Planner.exception.BadRequestException.class,
                () -> authService.changePassword("owner", passwordRequest("Next-password2!", "Mismatch")),
                "TC-UNIT-AUTH-43 bước 3a");
        when(passwordEncoder.matches("Next-password2!", "old-encoded")).thenReturn(true);
        assertThrows(Travel_Planner.Travel_Planner.exception.BadRequestException.class,
                () -> authService.changePassword("owner", passwordRequest("Next-password2!", null)),
                "TC-UNIT-AUTH-43 bước 3b");
        assertEquals("old-encoded", user.getPassword());
        verify(userRepository, never()).save(user);

        // Bước 4 (TC cũ 06): BANNED -> 403 và user lạ -> 401 TRƯỚC khi đụng passwordEncoder
        user = passwordAccount();
        user.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class,
                () -> authService.changePassword("owner", passwordRequest("Next-password2!", null)),
                "TC-UNIT-AUTH-43 bước 4a");
        assertThrows(UnauthorizedException.class,
                () -> authService.changePassword("missing", passwordRequest("Next-password2!", null)),
                "TC-UNIT-AUTH-43 bước 4b");
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-44: login chống dò — dummy hash hợp lệ cost-10; user lạ, OAuth không mật khẩu, sai mật khẩu đều 401 cùng thông điệp generic")
    void loginDummyEvaluationIsIndistinguishable() throws Exception {
        // Bước 1 (TC cũ 07): DUMMY_BCRYPT_HASH là hash BCrypt 60 ký tự, không match mật khẩu ngẫu nhiên, đánh giá không ném lỗi
        Field field = AuthServiceImpl.class.getDeclaredField("DUMMY_BCRYPT_HASH");
        field.setAccessible(true);
        String dummyHash = (String) field.get(null);
        assertNotNull(dummyHash, "TC-UNIT-AUTH-44 bước 1");
        assertTrue(dummyHash.startsWith("$2a$10$") || dummyHash.startsWith("$2b$10$"),
                "DUMMY_BCRYPT_HASH must have standard BCrypt cost 10 prefix");
        assertEquals(60, dummyHash.length(), "Standard BCrypt hash must be 60 characters");
        assertFalse(passwordEncoder.matches("RandomPassword!@#", dummyHash), "Dummy hash must not match random password");

        // Bước 2 (TC cũ 08): user không tồn tại -> 401 generic (dummy evaluation chạy để cân timing)
        when(userRepository.findByUsernameOrEmail(anyString(), anyString())).thenReturn(Optional.empty());
        UnauthorizedException missing = assertThrows(UnauthorizedException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("ghost_user").password("Password123!").build()),
                "TC-UNIT-AUTH-44 bước 2");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", missing.getMessage());

        // Bước 3 (TC cũ 09): tài khoản OAuth password=null -> cũng 401 generic, không lộ lý do
        User oauthUser = User.builder().userId(1).username("oauth_user").email("oauth@example.com")
                .password(null).fullName("OAuth User").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(userRepository.findByUsernameOrEmail(eq("oauth_user"), eq("oauth_user"))).thenReturn(Optional.of(oauthUser));
        UnauthorizedException oauth = assertThrows(UnauthorizedException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("oauth_user").password("Password123!").build()),
                "TC-UNIT-AUTH-44 bước 3");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", oauth.getMessage());

        // Bước 4 (TC cũ 10): sai mật khẩu -> 401 generic
        User user = User.builder().userId(2).username("valid_user").email("valid@example.com")
                .password(passwordEncoder.encode("CorrectPassword123!")).fullName("Valid User")
                .role(Role.USER).status(UserStatus.ACTIVE).build();
        when(userRepository.findByUsernameOrEmail(eq("valid_user"), eq("valid_user"))).thenReturn(Optional.of(user));
        UnauthorizedException wrong = assertThrows(UnauthorizedException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("valid_user").password("WrongPassword123!").build()),
                "TC-UNIT-AUTH-44 bước 4");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", wrong.getMessage());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-45: login theo trạng thái tài khoản — đúng mật khẩu: BANNED/INACTIVE/chưa verify -> 403 riêng thông điệp; SAI mật khẩu: vẫn 401 generic không lộ trạng thái; ACTIVE+verified -> JWT")
    void loginAccountStateMatrix() {
        // Bước 1 (TC cũ 11): BANNED + đúng mật khẩu -> 403 khóa
        User bannedUser = User.builder().userId(3).username("banned_user").email("banned@example.com")
                .password(passwordEncoder.encode("SecretPassword123!")).fullName("Banned User")
                .role(Role.USER).status(UserStatus.BANNED).build();
        when(userRepository.findByUsernameOrEmail(eq("banned_user"), eq("banned_user"))).thenReturn(Optional.of(bannedUser));
        ForbiddenException banned = assertThrows(ForbiddenException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("banned_user").password("SecretPassword123!").build()),
                "TC-UNIT-AUTH-45 bước 1");
        assertEquals("Tài khoản của bạn đã bị khóa do vi phạm chính sách", banned.getMessage());

        // Bước 2 (TC cũ 12): BANNED + SAI mật khẩu -> 401 generic (chống suy trạng thái)
        UnauthorizedException bannedWrong = assertThrows(UnauthorizedException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("banned_user").password("WrongPassword!").build()),
                "TC-UNIT-AUTH-45 bước 2");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", bannedWrong.getMessage());

        // Bước 3 (TC cũ 13): INACTIVE + đúng mật khẩu -> 403 vô hiệu hóa
        User inactiveUser = User.builder().userId(4).username("inactive_user").email("inactive@example.com")
                .password(passwordEncoder.encode("SecretPassword123!")).fullName("Inactive User")
                .role(Role.USER).status(UserStatus.INACTIVE).emailVerified(true).build();
        when(userRepository.findByUsernameOrEmail(eq("inactive_user"), eq("inactive_user"))).thenReturn(Optional.of(inactiveUser));
        ForbiddenException inactive = assertThrows(ForbiddenException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("inactive_user").password("SecretPassword123!").build()),
                "TC-UNIT-AUTH-45 bước 3");
        assertEquals("Tài khoản của bạn đang bị vô hiệu hóa", inactive.getMessage());

        // Bước 4 (TC cũ 14): ACTIVE chưa verify + đúng mật khẩu -> 403 kích hoạt
        User unverifiedUser = User.builder().userId(5).username("unverified_user").email("unverified@example.com")
                .password(passwordEncoder.encode("SecretPassword123!")).fullName("Unverified User")
                .role(Role.USER).status(UserStatus.ACTIVE).emailVerified(false).build();
        when(userRepository.findByUsernameOrEmail(eq("unverified_user"), eq("unverified_user"))).thenReturn(Optional.of(unverifiedUser));
        ForbiddenException unverified = assertThrows(ForbiddenException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("unverified_user").password("SecretPassword123!").build()),
                "TC-UNIT-AUTH-45 bước 4");
        assertEquals("Tài khoản chưa được kích hoạt. Vui lòng kiểm tra email xác thực.", unverified.getMessage());

        // Bước 5 (TC cũ 15): chưa verify + SAI mật khẩu -> 401 generic
        UnauthorizedException unverifiedWrong = assertThrows(UnauthorizedException.class, () -> authService.login(
                LoginRequest.builder().usernameOrEmail("unverified_user").password("WrongPassword123!").build()),
                "TC-UNIT-AUTH-45 bước 5");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", unverifiedWrong.getMessage());

        // Bước 6 (TC cũ 16): ACTIVE + verified + đúng mật khẩu -> JWT kèm trạng thái verified
        User verifiedUser = User.builder().userId(6).username("verified_user").email("verified@example.com")
                .password(passwordEncoder.encode("SecretPassword123!")).fullName("Verified User")
                .role(Role.USER).status(UserStatus.ACTIVE).emailVerified(true).build();
        when(userRepository.findByUsernameOrEmail(eq("verified_user"), eq("verified_user"))).thenReturn(Optional.of(verifiedUser));
        when(jwtTokenProvider.generateToken(eq(verifiedUser), any())).thenReturn("fake-jwt-token");
        Travel_Planner.Travel_Planner.dto.response.AuthResponse response = authService.login(
                LoginRequest.builder().usernameOrEmail("verified_user").password("SecretPassword123!").build());
        assertNotNull(response, "TC-UNIT-AUTH-45 bước 6");
        assertEquals("fake-jwt-token", response.getToken());
        assertTrue(response.getUser().getEmailVerified());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-46: AuthRateLimiter — resetAccount chỉ mở bucket tài khoản, bucket IP vẫn cạn tới hạn (chống lách rate-limit bằng cách đổi account)")
    void authRateLimiter_resetAccountDoesNotResetIpBucket() {
        AuthRateLimiter limiter = new AuthRateLimiter(true, 2, 1, 3, 10, 2, 1);
        String ip = "192.168.1.50";
        String account = "test_account";

        // Bước 1: tiêu hết 2 token IP -> lần 3 bị chặn
        assertTrue(limiter.tryConsumeLogin(ip, account), "TC-UNIT-AUTH-46 bước 1a");
        assertTrue(limiter.tryConsumeLogin(ip, account));
        assertFalse(limiter.tryConsumeLogin(ip, account));

        // Bước 2: reset tài khoản xong, bucket IP phải VẪN cạn
        limiter.resetAccount(account);
        assertFalse(limiter.tryConsumeLogin(ip, account), "Resetting account must not reset the IP rate limiter bucket");
    }
}

class AuthRateLimiterBehaviorTest {

    private AuthRateLimiter limiter(boolean enabled, long login, long register, long account,
                                    long verify, long resend, long forgot, long reset, long change) {
        return new AuthRateLimiter(enabled,
                login, 1, register, 1, account, 1, verify, 1,
                resend, 1, forgot, 1, reset, 1, change, 1);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-56: Rate-limit tắt — mọi luồng xác thực luôn được phép, không phụ thuộc IP hay định danh")
    void disabledLimiterAllowsAllFlows() {
        var rateLimiter = limiter(false, 1, 1, 1, 1, 1, 1, 1, 1);
        assertTrue(rateLimiter.tryConsumeLogin(null, null), "TC-UNIT-AUTH-56 bước 1");
        assertTrue(rateLimiter.tryConsumeGoogleAuth(""), "TC-UNIT-AUTH-56 bước 2");
        assertTrue(rateLimiter.tryConsumeRegister("ip"), "TC-UNIT-AUTH-56 bước 3");
        assertTrue(rateLimiter.tryConsumeVerifyEmail(null, ""), "TC-UNIT-AUTH-56 bước 4");
        assertTrue(rateLimiter.tryConsumeResendVerification("ip", "user@example.test"), "TC-UNIT-AUTH-56 bước 5");
        assertTrue(rateLimiter.tryConsumeForgotPassword("ip", "user@example.test"), "TC-UNIT-AUTH-56 bước 6");
        assertTrue(rateLimiter.tryConsumeResetPassword("ip", "user@example.test"), "TC-UNIT-AUTH-56 bước 7");
        assertTrue(rateLimiter.tryConsumeChangePassword("user@example.test"), "TC-UNIT-AUTH-56 bước 8");
        assertTrue(rateLimiter.tryConsumeEmailChange(null, null), "TC-UNIT-AUTH-56 bước 9");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-57: Login — giới hạn đồng thời theo IP và account đã trim/lowercase; IP cạn chặn trước account")
    void loginConsumesIpAndNormalizedAccountBuckets() {
        var accountLimited = limiter(true, 20, 3, 2, 10, 3, 3, 5, 5);
        assertTrue(accountLimited.tryConsumeLogin("10.0.0.1", "  Person@Example.Test "), "TC-UNIT-AUTH-57 bước 1");
        assertTrue(accountLimited.tryConsumeLogin("10.0.0.2", "person@example.test"), "TC-UNIT-AUTH-57 bước 2");
        assertFalse(accountLimited.tryConsumeLogin("10.0.0.3", "PERSON@example.test"), "TC-UNIT-AUTH-57 bước 3: account bucket cạn sau normalize");

        var ipLimited = limiter(true, 1, 3, 20, 10, 3, 3, 5, 5);
        assertTrue(ipLimited.tryConsumeLogin(" 10.0.1.1 ", "first"), "TC-UNIT-AUTH-57 bước 4");
        assertFalse(ipLimited.tryConsumeLogin("10.0.1.1", "second"), "TC-UNIT-AUTH-57 bước 5: cùng IP bị chặn trước khi xét account");
        assertTrue(ipLimited.tryConsumeLogin(null, ""), "TC-UNIT-AUTH-57 bước 6: null/blank dùng bucket unknown");
        assertFalse(ipLimited.tryConsumeLogin("  ", null), "TC-UNIT-AUTH-57 bước 7: blank IP normalize cùng unknown");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-58: Google login dùng chung bucket IP với password login; registration có bucket IP độc lập và normalize key")
    void googleAndRegistrationBuckets() {
        var rateLimiter = limiter(true, 1, 1, 10, 10, 3, 3, 5, 5);
        assertTrue(rateLimiter.tryConsumeGoogleAuth("192.0.2.1"), "TC-UNIT-AUTH-58 bước 1");
        assertFalse(rateLimiter.tryConsumeLogin("192.0.2.1", null), "TC-UNIT-AUTH-58 bước 2: Google và password chia bucket login IP");
        assertTrue(rateLimiter.tryConsumeRegister(" 192.0.2.2 "), "TC-UNIT-AUTH-58 bước 3");
        assertFalse(rateLimiter.tryConsumeRegister("192.0.2.2"), "TC-UNIT-AUTH-58 bước 4");
        assertTrue(rateLimiter.tryConsumeRegister(null), "TC-UNIT-AUTH-58 bước 5: null IP dùng unknown bucket riêng");
        assertFalse(rateLimiter.tryConsumeRegister(" "), "TC-UNIT-AUTH-58 bước 6: blank normalize thành unknown");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-59: Verify email — IP và email có quota độc lập; email trim/lowercase, email null/blank chỉ tiêu thụ IP")
    void verifyEmailIpAndAccountBuckets() {
        var accountLimited = limiter(true, 5, 3, 5, 2, 3, 3, 5, 5);
        assertTrue(accountLimited.tryConsumeVerifyEmail("ip-1", " User@Example.Test "), "TC-UNIT-AUTH-59 bước 1");
        assertTrue(accountLimited.tryConsumeVerifyEmail("ip-2", "user@example.test"), "TC-UNIT-AUTH-59 bước 2");
        assertFalse(accountLimited.tryConsumeVerifyEmail("ip-3", "USER@example.test"), "TC-UNIT-AUTH-59 bước 3: email bucket cạn");

        var ipLimited = limiter(true, 5, 3, 5, 1, 3, 3, 5, 5);
        assertTrue(ipLimited.tryConsumeVerifyEmail("ip-1", ""), "TC-UNIT-AUTH-59 bước 4: blank email bỏ qua account bucket");
        assertFalse(ipLimited.tryConsumeVerifyEmail("ip-1", null), "TC-UNIT-AUTH-59 bước 5: IP bucket cạn");
        assertTrue(ipLimited.tryConsumeVerifyEmail("ip-2"), "TC-UNIT-AUTH-59 bước 6: overload không email");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-60: Resend, forgot và reset password — từng flow có bucket IP/account độc lập và chặn khi quota cạn")
    void resendForgotAndResetBuckets() {
        var rateLimiter = limiter(true, 5, 3, 5, 10, 1, 1, 1, 5);
        assertTrue(rateLimiter.tryConsumeResendVerification("resend-ip", "a@example.test"), "TC-UNIT-AUTH-60 bước 1");
        assertFalse(rateLimiter.tryConsumeResendVerification("resend-ip", null), "TC-UNIT-AUTH-60 bước 2");
        assertTrue(rateLimiter.tryConsumeResendVerification("other-ip", "b@example.test"), "TC-UNIT-AUTH-60 bước 3: email bucket riêng");

        assertTrue(rateLimiter.tryConsumeForgotPassword("forgot-ip", "a@example.test"), "TC-UNIT-AUTH-60 bước 4");
        assertFalse(rateLimiter.tryConsumeForgotPassword("forgot-ip", "b@example.test"), "TC-UNIT-AUTH-60 bước 5: IP bucket cạn");
        assertTrue(rateLimiter.tryConsumeForgotPassword("other-forgot-ip", "c@example.test"), "TC-UNIT-AUTH-60 bước 6: email chưa dùng nên account bucket còn");

        assertTrue(rateLimiter.tryConsumeResetPassword("reset-ip", "a@example.test"), "TC-UNIT-AUTH-60 bước 7");
        assertFalse(rateLimiter.tryConsumeResetPassword("reset-ip", "b@example.test"), "TC-UNIT-AUTH-60 bước 8: IP bucket cạn");
        assertTrue(rateLimiter.tryConsumeResetPassword("other-reset-ip", "d@example.test"), "TC-UNIT-AUTH-60 bước 9: IP và email chưa tiêu trong flow reset");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-61: Change/email change — change password bỏ qua định danh rỗng và giới hạn định danh chuẩn hóa; email change giới hạn cả IP lẫn user-prefix")
    void passwordAndEmailChangeBuckets() {
        var rateLimiter = limiter(true, 5, 3, 5, 10, 3, 3, 5, 1);
        assertTrue(rateLimiter.tryConsumeChangePassword(null), "TC-UNIT-AUTH-61 bước 1");
        assertTrue(rateLimiter.tryConsumeChangePassword(" "), "TC-UNIT-AUTH-61 bước 2");
        assertTrue(rateLimiter.tryConsumeChangePassword(" Person "), "TC-UNIT-AUTH-61 bước 3");
        assertFalse(rateLimiter.tryConsumeChangePassword("person"), "TC-UNIT-AUTH-61 bước 4: normalize về cùng account bucket");

        for (int i = 0; i < 5; i++) assertTrue(rateLimiter.tryConsumeEmailChange("email-ip", null), "TC-UNIT-AUTH-61 bước 5: IP attempt " + i);
        assertFalse(rateLimiter.tryConsumeEmailChange("email-ip", null), "TC-UNIT-AUTH-61 bước 6: email-change IP bucket cạn");
        for (int i = 0; i < 5; i++) assertTrue(rateLimiter.tryConsumeEmailChange(null, " User "), "TC-UNIT-AUTH-61 bước 7: account attempt " + i);
        assertFalse(rateLimiter.tryConsumeEmailChange(null, "user"), "TC-UNIT-AUTH-61 bước 8: user-prefix bucket normalize");
        assertTrue(rateLimiter.tryConsumeEmailChange(null, ""), "TC-UNIT-AUTH-61 bước 9: không có IP/identifier vẫn pass");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-62: Reset — reset IP mở IP quota nhưng không mở account quota; resetAccount mở account quota; clear xóa mọi bucket")
    void resetsAreScopedAndClearAllBuckets() {
        var rateLimiter = limiter(true, 1, 1, 1, 1, 1, 1, 1, 1);
        assertTrue(rateLimiter.tryConsumeLogin("ip", "account"), "TC-UNIT-AUTH-62 bước 1");
        assertFalse(rateLimiter.tryConsumeLogin("ip", "account"), "TC-UNIT-AUTH-62 bước 2");
        rateLimiter.reset(null);
        rateLimiter.reset("ip");
        assertFalse(rateLimiter.tryConsumeLogin("ip", "account"), "TC-UNIT-AUTH-62 bước 3: reset IP không mở account bucket");
        rateLimiter.resetAccount(" ACCOUNT ");
        assertTrue(rateLimiter.tryConsumeLogin("ip-fresh", "account"), "TC-UNIT-AUTH-62 bước 4: reset account mở quota account (IP mới còn token)");

        assertTrue(rateLimiter.tryConsumeRegister("reg"), "TC-UNIT-AUTH-62 bước 5a: register còn token đầu");
        assertFalse(rateLimiter.tryConsumeRegister("reg"), "TC-UNIT-AUTH-62 bước 5b: cạn ở lần hai");
        rateLimiter.clear();
        assertTrue(rateLimiter.tryConsumeRegister("reg"), "TC-UNIT-AUTH-62 bước 6: clear reset toàn bộ bucket");
    }
}
