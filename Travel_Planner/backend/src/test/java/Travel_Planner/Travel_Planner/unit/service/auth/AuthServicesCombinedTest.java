package Travel_Planner.Travel_Planner.unit.service.auth;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.request.GoogleAuthRequest;
import Travel_Planner.Travel_Planner.dto.request.GoogleLinkRequest;
import Travel_Planner.Travel_Planner.dto.response.AuthResponse;
import Travel_Planner.Travel_Planner.dto.response.GoogleLinkResponse;
import Travel_Planner.Travel_Planner.event.UserPasswordResetEvent;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.exception.AccountConflictException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserIdentity;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserSessionStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.UserIdentityRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.repository.UserSessionRepository;
import Travel_Planner.Travel_Planner.security.GoogleTokenVerifier;
import Travel_Planner.Travel_Planner.security.GoogleUserInfo;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.EmailService;
import Travel_Planner.Travel_Planner.service.UserHandleService;
import Travel_Planner.Travel_Planner.service.impl.GoogleAuthServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.PasswordResetServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.UserSessionServiceImpl;
import java.time.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    @Mock
    private GoogleTokenVerifier googleTokenVerifier;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserIdentityRepository userIdentityRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserHandleService userHandleService;

    private GoogleAuthServiceImpl googleAuthService;

    @BeforeEach
    void setUp() {
        googleAuthService = new GoogleAuthServiceImpl(
                googleTokenVerifier,
                userRepository,
                userIdentityRepository,
                jwtTokenProvider,
                passwordEncoder,
                userHandleService
        );
    }

    private GoogleUserInfo buildSampleGoogleUserInfo(String sub, String email, String name) {
        return GoogleUserInfo.builder()
                .sub(sub)
                .email(email)
                .emailVerified(true)
                .name(name)
                .picture("https://lh3.googleusercontent.com/sample.png")
                .build();
    }

    private User buildSampleUser(Integer id, String username, String email, UserStatus status) {
        return User.builder()
                .userId(id)
                .username(username)
                .handle(username)
                .email(email)
                .password("$2a$10$encodedpassword")
                .fullName("Sample User")
                .role(Role.USER)
                .status(status)
                .emailVerified(true)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-13: authenticateWithGoogle — sub đã liên kết: ACTIVE cấp JWT Bearer không tạo user mới; BANNED/INACTIVE chặn 403 đúng thông điệp trạng thái")
    void authenticateWithGoogle_linkedAccount_states() {
        String tokenStr = "valid.google.idtoken";

        // Bước 1 (TC cũ 78): identity GOOGLE/sub khớp user ACTIVE -> JWT, thông tin user đúng, không ghi mới
        GoogleUserInfo userInfo = buildSampleGoogleUserInfo("google-sub-123", "test@example.com", "Test User");
        User user = buildSampleUser(1, "testuser", "test@example.com", UserStatus.ACTIVE);
        UserIdentity identity = UserIdentity.builder()
                .identityId(10)
                .user(user)
                .provider("GOOGLE")
                .providerSubject("google-sub-123")
                .email("test@example.com")
                .build();
        lenient().when(googleTokenVerifier.verify(tokenStr)).thenReturn(userInfo);
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-123"))
                .thenReturn(Optional.of(identity));
        when(jwtTokenProvider.generateToken(eq(user), any())).thenReturn("jwt.token.value");

        AuthResponse response = googleAuthService.authenticateWithGoogle(new GoogleAuthRequest(tokenStr));
        assertNotNull(response, "TC-UNIT-AUTH-13 bước 1");
        assertEquals("jwt.token.value", response.getToken());
        assertEquals("Bearer", response.getTokenType());
        assertEquals("testuser", response.getUser().getUsername());
        assertEquals("test@example.com", response.getUser().getEmail());
        verify(userRepository, never()).save(any());

        // Bước 2 (TC cũ 79): user BANNED dù OTP Google hợp lệ -> 403 "khóa"
        reset(userIdentityRepository, jwtTokenProvider);
        User banned = buildSampleUser(1, "banneduser", "banned@example.com", UserStatus.BANNED);
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-123"))
                .thenReturn(Optional.of(UserIdentity.builder().identityId(10).user(banned)
                        .provider("GOOGLE").providerSubject("google-sub-123").email("banned@example.com").build()));
        ForbiddenException bannedEx = assertThrows(ForbiddenException.class,
                () -> googleAuthService.authenticateWithGoogle(new GoogleAuthRequest(tokenStr)),
                "TC-UNIT-AUTH-13 bước 2");
        assertTrue(bannedEx.getMessage().contains("khóa"));

        // Bước 3 (TC cũ 80): user INACTIVE -> 403 "vô hiệu hóa"
        reset(userIdentityRepository);
        User inactive = buildSampleUser(1, "inactiveuser", "inactive@example.com", UserStatus.INACTIVE);
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-123"))
                .thenReturn(Optional.of(UserIdentity.builder().identityId(10).user(inactive)
                        .provider("GOOGLE").providerSubject("google-sub-123").email("inactive@example.com").build()));
        ForbiddenException inactiveEx = assertThrows(ForbiddenException.class,
                () -> googleAuthService.authenticateWithGoogle(new GoogleAuthRequest(tokenStr)),
                "TC-UNIT-AUTH-13 bước 3");
        assertTrue(inactiveEx.getMessage().contains("vô hiệu hóa"));
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-14: authenticateWithGoogle — sub chưa liên kết: email trùng local chặn auto-link (AccountConflict); user mới được provisioning mật khẩu không dùng được + identity + JWT")
    void authenticateWithGoogle_unlinkedSub() {
        String tokenStr = "fresh.google.idtoken";

        // Bước 1 (TC cũ 81): email Google đã tồn tại ở local -> AccountConflict 409 yêu cầu link chủ động, không ghi gì
        GoogleUserInfo taken = buildSampleGoogleUserInfo("google-sub-456", "local@example.com", "Local User");
        User localUser = buildSampleUser(2, "localuser", "local@example.com", UserStatus.ACTIVE);
        lenient().when(googleTokenVerifier.verify(tokenStr)).thenReturn(taken);
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-456"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("local@example.com")).thenReturn(Optional.of(localUser));

        AccountConflictException ex = assertThrows(AccountConflictException.class,
                () -> googleAuthService.authenticateWithGoogle(new GoogleAuthRequest(tokenStr)),
                "TC-UNIT-AUTH-14 bước 1");
        assertTrue(ex.getMessage().contains("đã được sử dụng"));
        assertTrue(ex.getMessage().contains("liên kết"));
        verify(userRepository, never()).save(any());
        verify(userIdentityRepository, never()).save(any());

        // Bước 2 (TC cũ 82): email sạch -> tạo user emailVerified=true, password hash ngẫu nhiên không dùng được, gắn identity, phát JWT
        reset(googleTokenVerifier, userRepository, userIdentityRepository, jwtTokenProvider,
                passwordEncoder, userHandleService);
        GoogleUserInfo fresh = buildSampleGoogleUserInfo("google-sub-new", "newbie@example.com", "New Traveler");
        when(googleTokenVerifier.verify(tokenStr)).thenReturn(fresh);
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-new"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("newbie@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        when(userHandleService.generateUniqueHandle(anyString(), isNull())).thenReturn("newbie_handle");
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$unusableRandomPasswordHash");
        User savedUser = buildSampleUser(5, "newbie", "newbie@example.com", UserStatus.ACTIVE);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(jwtTokenProvider.generateToken(eq(savedUser), any())).thenReturn("jwt.token.newbie");

        AuthResponse response = googleAuthService.authenticateWithGoogle(new GoogleAuthRequest(tokenStr));
        assertNotNull(response, "TC-UNIT-AUTH-14 bước 2");
        assertEquals("jwt.token.newbie", response.getToken());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User capturedUser = userCaptor.getValue();
        assertTrue(capturedUser.getEmailVerified());
        assertEquals("newbie@example.com", capturedUser.getEmail());
        assertEquals("$2a$10$unusableRandomPasswordHash", capturedUser.getPassword());

        ArgumentCaptor<UserIdentity> identityCaptor = ArgumentCaptor.forClass(UserIdentity.class);
        verify(userIdentityRepository).save(identityCaptor.capture());
        UserIdentity capturedIdentity = identityCaptor.getValue();
        assertEquals("GOOGLE", capturedIdentity.getProvider());
        assertEquals("google-sub-new", capturedIdentity.getProviderSubject());
        assertEquals("newbie@example.com", capturedIdentity.getEmail());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-15: linkGoogleAccount — user đăng nhập link sub mới thành công; link lại chính sub của mình không nhân bản; sub của user khác hoặc user đã gắn Google khác -> 409")
    void linkGoogleAccount_matrix() {
        String tokenStr = "valid.google.idtoken";
        GoogleUserInfo userInfo = buildSampleGoogleUserInfo("google-sub-link", "linkme@example.com", "Link Me");
        User user = buildSampleUser(1, "myuser", "myuser@example.com", UserStatus.ACTIVE);
        lenient().when(googleTokenVerifier.verify(tokenStr)).thenReturn(userInfo);
        lenient().when(userRepository.findByUsername("myuser")).thenReturn(Optional.of(user));

        // Bước 1 (TC cũ 83): sub chưa gắn cho ai, user chưa có Google identity -> link + message "thành công"
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-link"))
                .thenReturn(Optional.empty());
        when(userIdentityRepository.findByUser_UserIdAndProvider(1, "GOOGLE")).thenReturn(Optional.empty());
        GoogleLinkResponse response = googleAuthService.linkGoogleAccount("myuser", new GoogleLinkRequest(tokenStr));
        assertNotNull(response, "TC-UNIT-AUTH-15 bước 1");
        assertTrue(response.getMessage().contains("thành công"));
        assertEquals("linkme@example.com", response.getLinkedEmail());
        assertEquals("GOOGLE", response.getProvider());
        verify(userIdentityRepository).save(any(UserIdentity.class));

        // Bước 2 (TC cũ 84): sub đã gắn cho chính user -> thông báo "trước đó", không save lặp
        clearInvocations(userIdentityRepository);
        UserIdentity selfIdentity = UserIdentity.builder().identityId(12).user(user)
                .provider("GOOGLE").providerSubject("google-sub-link").email("linkme@example.com").build();
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-link"))
                .thenReturn(Optional.of(selfIdentity));
        GoogleLinkResponse selfResponse = googleAuthService.linkGoogleAccount("myuser", new GoogleLinkRequest(tokenStr));
        assertNotNull(selfResponse, "TC-UNIT-AUTH-15 bước 2");
        assertTrue(selfResponse.getMessage().contains("trước đó"));
        verify(userIdentityRepository, never()).save(any());

        // Bước 3 (TC cũ 85): sub thuộc user khác -> 409 "khác", không ghi
        clearInvocations(userIdentityRepository);
        User otherUser = buildSampleUser(99, "otheruser", "other@example.com", UserStatus.ACTIVE);
        UserIdentity foreignIdentity = UserIdentity.builder().identityId(15).user(otherUser)
                .provider("GOOGLE").providerSubject("google-sub-link").email("other@example.com").build();
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-link"))
                .thenReturn(Optional.of(foreignIdentity));
        ConflictException foreignEx = assertThrows(ConflictException.class,
                () -> googleAuthService.linkGoogleAccount("myuser", new GoogleLinkRequest(tokenStr)),
                "TC-UNIT-AUTH-15 bước 3");
        assertTrue(foreignEx.getMessage().contains("khác"));
        verify(userIdentityRepository, never()).save(any());

        // Bước 4 (TC cũ 86): sub mới nhưng user đã gắn Google khác -> 409 "đã được liên kết với một tài khoản Google khác"
        GoogleUserInfo newSub = buildSampleGoogleUserInfo("google-sub-new", "linkme2@example.com", "Link Me 2");
        when(googleTokenVerifier.verify("new.google.idtoken")).thenReturn(newSub);
        UserIdentity oldIdentity = UserIdentity.builder().identityId(18).user(user)
                .provider("GOOGLE").providerSubject("google-sub-old").email("old@example.com").build();
        when(userIdentityRepository.findByProviderAndProviderSubject("GOOGLE", "google-sub-new"))
                .thenReturn(Optional.empty());
        when(userIdentityRepository.findByUser_UserIdAndProvider(1, "GOOGLE")).thenReturn(Optional.of(oldIdentity));
        ConflictException busyEx = assertThrows(ConflictException.class,
                () -> googleAuthService.linkGoogleAccount("myuser", new GoogleLinkRequest("new.google.idtoken")),
                "TC-UNIT-AUTH-15 bước 4");
        assertTrue(busyEx.getMessage().contains("đã được liên kết với một tài khoản Google khác"));
        verify(userIdentityRepository, never()).save(any());
    }
}

class PasswordResetServiceTest {
    private PasswordResetTokenRepository tokens;
    private UserRepository users;
    private UserSessionRepository sessions;
    private PasswordEncoder encoder;
    private ApplicationEventPublisher events;
    private EmailService mail;
    private PasswordResetServiceImpl service;
    private User user;
    private final LocalDateTime now = LocalDateTime.of(2026, 1, 1, 8, 0);
    private static final String TEST_PEPPER = "synthetic-reset-unit-fixture";

    @BeforeEach void setUp() {
        tokens = mock(PasswordResetTokenRepository.class);
        users = mock(UserRepository.class);
        sessions = mock(UserSessionRepository.class);
        encoder = mock(PasswordEncoder.class);
        events = mock(ApplicationEventPublisher.class);
        mail = mock(EmailService.class);
        service = new PasswordResetServiceImpl(tokens, users, encoder, events, mail, sessions);
        service.setClock(Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "pepper", TEST_PEPPER);
        ReflectionTestUtils.setField(service, "expirationMinutes", 15);
        ReflectionTestUtils.setField(service, "maxAttempts", 3);
        ReflectionTestUtils.setField(service, "resendCooldownSeconds", 60);
        user = User.builder().userId(1).username("owner").email("owner@example.invalid")
                .fullName("Owner").emailVerified(true).status(UserStatus.ACTIVE)
                .password("old-hash").tokenVersion(3).build();
    }

    private ForgotPasswordRequest forgot() {
        return ForgotPasswordRequest.builder().email(" Owner@Example.Invalid ").build();
    }

    private PasswordResetToken availableToken(String credential) {
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        var token = PasswordResetToken.builder().user(user).attempts(0).createdAt(now.minusMinutes(2))
                .expiresAt(now.plusMinutes(15)).tokenHash(PasswordResetServiceImpl.hashOtp(credential, TEST_PEPPER)).build();
        when(tokens.findTopByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(Optional.of(token));
        return token;
    }

    private VerifyResetOtpRequest verifyRequest(String otp) {
        return VerifyResetOtpRequest.builder().email("owner@example.invalid").otp(otp).build();
    }

    private ResetPasswordRequest resetRequest(String otp) {
        return ResetPasswordRequest.builder().email("owner@example.invalid").otp(otp)
                .newPassword("Next-password2!").confirmPassword("Next-password2!").build();
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-16: forgotPassword — email lạ/chưa verify/khóa trả generic như nhau không ghi token; account ACTIVE tạo hash + event rồi listener gửi mail; chặn resend trong cooldown, mở đúng mốc 60s")
    void forgotPassword_fullFlow() {
        // Bước 1 (TC cũ 87): email không tồn tại và email chưa verify -> cùng thông điệp generic, cooldown 60, không token/event/mail
        var absent = service.forgotPassword(forgot());
        user.setEmailVerified(false);
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        var unverified = service.forgotPassword(forgot());
        assertEquals(absent.getMessage(), unverified.getMessage(), "TC-UNIT-AUTH-16 bước 1");
        assertEquals(60, unverified.getCooldownSeconds());
        verifyNoInteractions(tokens, events, mail);

        // Bước 2 (TC cũ 88 - gộp 2 giá trị BANNED/INACTIVE của parameterized): account khóa nhận generic cooldown nhưng không được cấp OTP, verify/reset đều 400
        user.setEmailVerified(true);
        for (UserStatus status : new UserStatus[]{UserStatus.BANNED, UserStatus.INACTIVE}) {
            user.setStatus(status);
            when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
            assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds(), "TC-UNIT-AUTH-16 bước 2: " + status);
            when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
            assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
            assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        }
        user.setStatus(UserStatus.ACTIVE);
        verifyNoInteractions(tokens, mail, events);

        // Bước 3 (TC cũ 90): email tồn tại ở bước kiểm tra sớm nhưng biến mất trước khi khóa dòng -> generic, không sinh token
        user.setEmailVerified(true);
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.empty());
        assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds(), "TC-UNIT-AUTH-16 bước 3");
        verifyNoInteractions(tokens, events);

        // Bước 4 (TC cũ 89): account đủ điều kiện — xóa token cũ, lưu HASH (không lưu OTP), phát event sau save, listener ủy quyền mail
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        var result = service.forgotPassword(forgot());
        var tokenCap = ArgumentCaptor.forClass(PasswordResetToken.class);
        var eventCap = ArgumentCaptor.forClass(UserPasswordResetEvent.class);
        var order = inOrder(tokens, events);
        order.verify(tokens).deleteByUser_UserId(1);
        order.verify(tokens).save(tokenCap.capture());
        order.verify(events).publishEvent(eventCap.capture());
        assertEquals(60, result.getCooldownSeconds(), "TC-UNIT-AUTH-16 bước 4");
        assertEquals(now, tokenCap.getValue().getCreatedAt());
        assertEquals(now.plusMinutes(15), tokenCap.getValue().getExpiresAt());
        assertEquals(0, tokenCap.getValue().getAttempts());
        assertTrue(eventCap.getValue().getOtp().matches("[0-9]{6}"));
        assertNotEquals(eventCap.getValue().getOtp(), tokenCap.getValue().getTokenHash());
        assertEquals(PasswordResetServiceImpl.hashOtp(eventCap.getValue().getOtp(), TEST_PEPPER), tokenCap.getValue().getTokenHash());
        verifyNoInteractions(mail);
        service.handlePasswordResetEvent(eventCap.getValue());
        verify(mail).sendPasswordResetEmail("owner@example.invalid", "Owner", eventCap.getValue().getOtp(), 15);

        // Bước 5 (TC cũ 91): token mới tạo 59s trước -> 429 và không xóa token cũ; đúng mốc 60s -> cho phép gửi lại
        clearInvocations(tokens, events, mail, users);
        var token = availableToken("123456");
        token.setCreatedAt(now.minusSeconds(59));
        assertThrows(RateLimitExceededException.class, () -> service.forgotPassword(forgot()),
                "TC-UNIT-AUTH-16 bước 5a");
        verify(tokens, never()).deleteByUser_UserId(any());
        verifyNoInteractions(events);
        token.setCreatedAt(now.minusSeconds(60));
        assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds(), "TC-UNIT-AUTH-16 bước 5b");
        verify(tokens).deleteByUser_UserId(1);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-17: verifyResetOtp/resetPassword — user thiếu, token thiếu, token hết hạn đúng instant hoặc quá attempts đều 400 generic và burn token, không đụng encoder/phiên")
    void resetOtp_genericRejectionsAndTerminalStates() {
        // Bước 1 (TC cũ 97): không tồn tại user -> cả hai endpoint 400 cùng thông điệp generic, không ghi gì
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")),
                "TC-UNIT-AUTH-17 bước 1a");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")),
                "TC-UNIT-AUTH-17 bước 1b");

        // Bước 2 (TC cũ 97): user có nhưng chưa từng có token -> 400 giống hệt
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")),
                "TC-UNIT-AUTH-17 bước 2a");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")),
                "TC-UNIT-AUTH-17 bước 2b");
        verifyNoInteractions(encoder, sessions);

        // Bước 3 (TC cũ 92): expiresAt == now -> burn trước khi so OTP; attempts=max -> burn kể cả OTP đúng
        var token = availableToken("123456");
        token.setExpiresAt(now);
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")),
                "TC-UNIT-AUTH-17 bước 3a");
        token.setExpiresAt(now.plusMinutes(1));
        token.setAttempts(3);
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")),
                "TC-UNIT-AUTH-17 bước 3b");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")),
                "TC-UNIT-AUTH-17 bước 3c");
        verify(tokens, times(3)).delete(token);
        verifyNoInteractions(encoder, sessions);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-18: OTP sai — verifyResetOtp lẫn resetPassword trực tiếp đều đếm attempts, giữ token tới ngưỡng, burn ở lần thứ 3 và không đổi mật khẩu")
    void wrongOtpIncrementsAttemptsAndBurnsAtLimit() {
        // Bước 1 (TC cũ 93): luồng verify — 3 lần sai tăng attempts 1..2..3, burn, password giữ nguyên
        var token = availableToken("123456");
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("000000")),
                    "TC-UNIT-AUTH-18 bước 1: lần " + attempt);
            assertEquals(attempt, token.getAttempts());
        }
        verify(tokens).delete(token);
        assertEquals("old-hash", user.getPassword());
        verifyNoInteractions(encoder, sessions);

        // Bước 2 (TC cũ 95): luồng reset trực tiếp bằng OTP — sai lần 1 giữ token (attempts=1, không delete);
        // set attempts=2 rồi sai tiếp -> burn ở ngưỡng 3, encoder/sessions không bị chạm
        var direct = availableToken("123456");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("000000")),
                "TC-UNIT-AUTH-18 bước 2a");
        assertEquals(1, direct.getAttempts());
        verify(tokens, never()).delete(direct);
        direct.setAttempts(2);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("000000")),
                "TC-UNIT-AUTH-18 bước 2b");
        assertEquals(3, direct.getAttempts());
        verify(tokens).delete(direct);
        verifyNoInteractions(encoder, sessions);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-19: verify OTP đúng — đổi thành resetToken one-time 64 hex, hạn 10 phút; resetPassword tiêu thụ token, tăng tokenVersion, thu hồi mọi phiên; dùng lại bị chặn")
    void verifiedOtpBecomesOneTimeChallengeThenResetConsumesTokenAndRevokesSessions() {
        // Bước 1: verify OTP đúng (kèm trim) -> resetToken hash một lần, token chuyển hạn 10 phút, attempts reset
        var token = availableToken("123456");
        var verified = service.verifyResetOtp(verifyRequest(" 123456 "));
        assertTrue(verified.getResetToken().matches("[a-f0-9]{64}"), "TC-UNIT-AUTH-19 bước 1");
        assertNotEquals(verified.getResetToken(), token.getTokenHash());
        assertEquals(now.plusMinutes(10), token.getExpiresAt());
        assertEquals(0, token.getAttempts());

        // Bước 2: reset bằng resetToken — mã hóa mật khẩu mới, tăng tokenVersion, revoke phiên TRƯỚC khi lưu user, burn token
        var reset = resetRequest(null);
        reset.setResetToken(verified.getResetToken());
        when(encoder.encode("Next-password2!")).thenReturn("new-hash");
        service.resetPassword(reset);
        assertEquals("new-hash", user.getPassword(), "TC-UNIT-AUTH-19 bước 2");
        assertEquals(4, user.getTokenVersion());
        assertEquals(now, user.getUpdatedAt());
        var order = inOrder(tokens, sessions, users);
        order.verify(tokens).delete(token);
        order.verify(sessions).revokeAllSessionsForUser(eq(1), any(), any());
        order.verify(users).save(user);

        // Bước 3: token đã bị burn -> reset lại chính resetToken đó bị chặn (one-time)
        when(tokens.findTopByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.resetPassword(reset), "TC-UNIT-AUTH-19 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-20: resetPassword — OTP/trống, mật khẩu yếu, confirm lệch, trùng mật khẩu hiện tại, token hết hạn đúng instant: tất cả 400 và không ghi user/không thu hồi phiên")
    void blankCredentialExpiredTokenWeakPasswordAndConfirmationMismatchCannotReset() {
        var token = availableToken("123456");

        // Bước 1: OTP trống và không có resetToken -> 400 trước mọi so khớp
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest(null)), "TC-UNIT-AUTH-20 bước 1");

        // Bước 2: mật khẩu mới yếu ("123") -> 400, confirm mismatch -> 400
        var weak = resetRequest("123456"); weak.setNewPassword("123");
        assertThrows(BadRequestException.class, () -> service.resetPassword(weak), "TC-UNIT-AUTH-20 bước 2a");
        var mismatched = resetRequest("123456"); mismatched.setConfirmPassword("Mismatch");
        assertThrows(BadRequestException.class, () -> service.resetPassword(mismatched), "TC-UNIT-AUTH-20 bước 2b");

        // Bước 3: trùng mật khẩu hiện tại -> 400
        when(encoder.matches("Next-password2!", "old-hash")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")),
                "TC-UNIT-AUTH-20 bước 3");

        // Bước 4: token chạm mốc hết hạn (expiresAt == now) -> 400; mọi nhánh trên đều không ghi user, không đụng phiên
        token.setExpiresAt(now);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")),
                "TC-UNIT-AUTH-20 bước 4");
        verify(users, never()).save(any());
        verifyNoInteractions(sessions);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-21: Pepper reset — profile prod fail-closed khi blank hoặc trùng default; cho phép pepper cấu hình riêng")
    void productionRejectsMissingOrDefaultPepperAndAllowsExplicitNondefaultConfiguration() {
        var environment = new MockEnvironment(); environment.setActiveProfiles("prod");
        ReflectionTestUtils.setField(service, "environment", environment);
        ReflectionTestUtils.setField(service, "pepper", " ");
        assertThrows(IllegalStateException.class, service::validatePepperForProduction, "TC-UNIT-AUTH-21 bước 1");
        ReflectionTestUtils.setField(service, "pepper", "travel-planner-pwd-reset-hmac-secret-pepper-2026");
        assertThrows(IllegalStateException.class, service::validatePepperForProduction, "TC-UNIT-AUTH-21 bước 2");
        ReflectionTestUtils.setField(service, "pepper", TEST_PEPPER);
        assertDoesNotThrow(service::validatePepperForProduction, "TC-UNIT-AUTH-21 bước 3");
    }
}

class UserSessionServiceTest {
    private UserSessionRepository sessions;
    private UserRepository users;
    private UserSessionServiceImpl service;
    private User owner;

    @BeforeEach void setUp() {
        sessions = mock(UserSessionRepository.class);
        users = mock(UserRepository.class);
        service = new UserSessionServiceImpl(sessions, users);
        owner = User.builder().userId(1).username("owner").tokenVersion(3).build();
    }

    private UserSession session(String id, UserSessionStatus status, LocalDateTime expiry) {
        return UserSession.builder().sessionId(id).user(owner).status(status).expiresAt(expiry).build();
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-22: createSession — id trống (null/''/' ') không chạm repository; phiên hợp lệ sinh UUID độc lập, hạn đúng theo ms, device/IP trống được thay default an toàn")
    void creationGuardsAndDefaults() {
        // Bước 1 (TC cũ 100 - gộp 3 giá trị parameterized): id vắng mặt -> isSessionActive false, touch/revokeCurrent im lặng, không đụng kho
        for (String id : new String[]{null, "", " "}) {
            assertFalse(service.isSessionActive(id), "TC-UNIT-AUTH-22 bước 1: id=" + id);
            service.touchSession(id);
            service.revokeCurrentSession(id);
        }
        verifyNoInteractions(sessions);

        // Bước 2 (TC cũ 99): device blank -> default không rỗng; IP null -> 0.0.0.0; expiresAt = createdAt + ttl; hai phiên độc lập
        when(sessions.save(any())).thenAnswer(call -> call.getArgument(0));
        var first = service.createSession(owner, " ", null, 60000);
        var second = service.createSession(owner, "Android", "127.0.0.1", 60000);
        assertNotEquals(first.getSessionId(), second.getSessionId(), "TC-UNIT-AUTH-22 bước 2");
        assertDoesNotThrow(() -> UUID.fromString(first.getSessionId()));
        assertSame(owner, first.getUser());
        assertFalse(first.getDeviceInfo().isBlank());
        assertEquals("0.0.0.0", first.getIpAddress());
        assertEquals(Duration.ofMinutes(1), Duration.between(first.getCreatedAt(), first.getExpiresAt()));
        assertEquals(first.getCreatedAt(), first.getLastActiveAt());
        assertEquals(UserSessionStatus.ACTIVE, first.getStatus());
        assertEquals("Android", second.getDeviceInfo());
        assertEquals("127.0.0.1", second.getIpAddress());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-23: isSessionActive/touchSession — thiếu, hết hạn, REVOKED đều bất hoạt; touch chỉ ghi khi đã qua mốc hoạt động, bỏ qua phiên mới và phiên đã thu hồi, vẫn ghi khi lastActiveAt null")
    void activeCheckAndTouchThrottling() {
        // Bước 1 (TC cũ 101): missing -> false; ACTIVE chưa hạn -> true; hết hạn -> false; REVOKED -> false
        assertFalse(service.isSessionActive("missing"), "TC-UNIT-AUTH-23 bước 1a");
        var active = session("active", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("active")).thenReturn(Optional.of(active));
        assertTrue(service.isSessionActive("active"));
        active.setExpiresAt(LocalDateTime.MIN);
        assertFalse(service.isSessionActive("active"));
        active.setExpiresAt(LocalDateTime.MAX);
        active.setStatus(UserSessionStatus.REVOKED);
        assertFalse(service.isSessionActive("active"));

        // Bước 2 (TC cũ 103): lastActiveAt null (phiên vừa dựng) -> touch phải ghi thời điểm hoạt động
        var fresh = session("session", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("session")).thenReturn(Optional.of(fresh));
        service.touchSession("session");
        verify(sessions).updateLastActiveAt(eq("session"), any());

        // Bước 3 (TC cũ 102): lastActiveAt vừa cập nhật -> throttle không ghi; cũ -> ghi tiếp; REVOKED -> không bao giờ ghi
        fresh.setLastActiveAt(LocalDateTime.MAX);
        service.touchSession("session");
        verify(sessions, times(1)).updateLastActiveAt(any(), any());
        fresh.setLastActiveAt(LocalDateTime.MIN);
        service.touchSession("session");
        verify(sessions, times(2)).updateLastActiveAt(eq("session"), any());
        clearInvocations(sessions);
        fresh.setStatus(UserSessionStatus.REVOKED);
        service.touchSession("session");
        verify(sessions, never()).updateLastActiveAt(any(), any());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-24: revokeSession/revokeCurrentSession — sai chủ sở hữu 403 giữ nguyên ACTIVE; đúng chủ (không phân biệt hoa thường) thu hồi và lưu; phiên lạ/idempotent: missing là no-op im lặng")
    void revokeOwnershipAndIdempotency() {
        // Bước 1 (TC cũ 104): intruder -> 403, không ghi; OWNER viết hoa vẫn hợp lệ -> REVOKED + save; sessionId lạ -> 404
        var row = session("session", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("session")).thenReturn(Optional.of(row));
        assertThrows(ForbiddenException.class, () -> service.revokeSession("session", "intruder"),
                "TC-UNIT-AUTH-24 bước 1a");
        assertEquals(UserSessionStatus.ACTIVE, row.getStatus());
        verify(sessions, never()).save(any());
        service.revokeSession("session", "OWNER");
        assertEquals(UserSessionStatus.REVOKED, row.getStatus());
        verify(sessions).save(row);
        assertThrows(ResourceNotFoundException.class, () -> service.revokeSession("missing", "owner"),
                "TC-UNIT-AUTH-24 bước 1c");

        // Bước 2 (TC cũ 109): revokeCurrentSession với id không tồn tại -> no-op không ghi; tồn tại -> REVOKED + save
        var current = session("current", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        when(sessions.findBySessionId("current")).thenReturn(Optional.of(current));
        service.revokeCurrentSession("unknown");
        verify(sessions, times(1)).save(any());
        service.revokeCurrentSession("current");
        assertEquals(UserSessionStatus.REVOKED, current.getStatus());
        verify(sessions, times(2)).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-25: revokeOtherSessions/revokeAllSessions — revoke khác giữ nguyên phiên hiện tại và không ghi user; revoke-all tăng tokenVersion kế thừa, kể cả version null cũ quy về 2")
    void revokeOthersAndAllTokenInvalidation() {
        // Bước 1 (TC cũ 105): bulk revoke loại trừ currentSessionId, trả số dòng, không đụng userRepository.save
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(sessions.revokeOtherSessionsForUser(1, "current", UserSessionStatus.ACTIVE, UserSessionStatus.REVOKED))
                .thenReturn(2);
        assertEquals(2, service.revokeOtherSessions("owner", "current"), "TC-UNIT-AUTH-25 bước 1");
        verify(users, never()).save(any());

        // Bước 2 (TC cũ 106): revoke-all -> tokenVersion 3->4; version null (dữ liệu cũ) -> quy về 2
        when(sessions.revokeAllSessionsForUser(1, UserSessionStatus.ACTIVE, UserSessionStatus.REVOKED)).thenReturn(3);
        assertEquals(3, service.revokeAllSessions("owner"), "TC-UNIT-AUTH-25 bước 2a");
        assertEquals(4, owner.getTokenVersion());
        owner.setTokenVersion(null);
        service.revokeAllSessions("owner");
        assertEquals(2, owner.getTokenVersion());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-26: getUserSessions — user không tồn tại chặn 401 mọi thao tác list/revoke; danh sách suy diễn EXPIRED/flag current chỉ để đọc, không ghi đè row hết hạn")
    void listingAndMissingUserGuards() {
        // Bước 1 (TC cũ 107): username lạ -> UnauthorizedException cho cả ba API, không chạm bảng phiên
        assertThrows(UnauthorizedException.class, () -> service.revokeOtherSessions("missing", "s"),
                "TC-UNIT-AUTH-26 bước 1a");
        assertThrows(UnauthorizedException.class, () -> service.revokeAllSessions("missing"),
                "TC-UNIT-AUTH-26 bước 1b");
        assertThrows(UnauthorizedException.class, () -> service.getUserSessions("missing", "s"),
                "TC-UNIT-AUTH-26 bước 1c");
        verifyNoInteractions(sessions);

        // Bước 2 (TC cũ 108): row ACTIVE quá hạn hiển thị EXPIRED nhưng DB giữ ACTIVE (không ghi); current flag đúng phiên
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        var expired = session("expired", UserSessionStatus.ACTIVE, LocalDateTime.MIN);
        var current = session("current", UserSessionStatus.ACTIVE, LocalDateTime.MAX);
        var revoked = session("revoked", UserSessionStatus.REVOKED, LocalDateTime.MIN);
        when(sessions.findByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(List.of(expired, current, revoked));
        var result = service.getUserSessions("owner", "current");
        assertEquals(UserSessionStatus.EXPIRED, result.get(0).getStatus(), "TC-UNIT-AUTH-26 bước 2");
        assertEquals(UserSessionStatus.ACTIVE, result.get(1).getStatus());
        assertTrue(result.get(1).getIsCurrentSession());
        assertFalse(result.get(0).getIsCurrentSession());
        assertEquals(UserSessionStatus.REVOKED, result.get(2).getStatus());
        assertEquals(UserSessionStatus.ACTIVE, expired.getStatus());
        verify(sessions, never()).save(any());
    }
}
