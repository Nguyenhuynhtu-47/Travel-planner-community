package Travel_Planner.Travel_Planner.integration.email;

import Travel_Planner.Travel_Planner.dto.request.RegisterRequest;
import Travel_Planner.Travel_Planner.dto.request.ResendVerificationRequest;
import Travel_Planner.Travel_Planner.dto.request.VerifyEmailRequest;
import Travel_Planner.Travel_Planner.dto.response.AuthResponse;
import Travel_Planner.Travel_Planner.dto.response.RegisterResponse;
import Travel_Planner.Travel_Planner.dto.response.ResendVerificationResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.model.EmailVerificationToken;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.EmailVerificationTokenRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.AuthService;
import Travel_Planner.Travel_Planner.service.EmailVerificationService;
import Travel_Planner.Travel_Planner.service.impl.EmailServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.TemplateEngine;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class EmailVerificationConcurrencyIT {

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${auth.otp.pepper:test-travel-planner-otp-hmac-secret-pepper-2026}")
    private String pepper;

    private static final String TEST_EMAIL_PREFIX = "concurrency_";

    @BeforeEach
    void setUp() {
        cleanupTestData();
    }

    @AfterEach
    void tearDown() {
        cleanupTestData();
    }

    private void cleanupTestData() {
        try {
            jdbcTemplate.execute("DELETE FROM email_verification_tokens WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%'");
        } catch (Exception e) {
            // ignore if empty
        }
    }

    private User createTestUser(String email, String username, boolean emailVerified) {
        User user = User.builder()
                .username(username)
                .email(email)
                .handle(username)
                .password(passwordEncoder.encode("Password@123"))
                .fullName("Concurrency Test User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(emailVerified)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .build();
        return userRepository.save(user);
    }

    @Test
    @DisplayName("TC-INT-MAIL-01: Concurrency: 10 threads verify same OTP simultaneously -> Exactly 1 succeeds, 9 fail, token deleted, user verified")
    void testConcurrentVerification_onlyOneSucceeds() throws InterruptedException {
        String email = TEST_EMAIL_PREFIX + "verify@example.com";
        User user = createTestUser(email, "concurrent_user_verify", false);

        String rawOtp = "654321";
        String tokenHash = EmailVerificationServiceImpl.hashOtp(rawOtp, pepper);

        EmailVerificationToken token = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .tokenType("EMAIL_VERIFICATION")
                .attempts(0)
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();
        tokenRepository.save(token);

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        List<String> failureReasons = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    VerifyEmailRequest request = new VerifyEmailRequest(email, rawOtp);
                    AuthResponse response = emailVerificationService.verifyEmail(request);
                    if (response != null && response.getToken() != null) {
                        successCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                    failureReasons.add(e.getClass().getSimpleName() + ": " + e.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // Fire all threads simultaneously
        startLatch.countDown();
        boolean finished = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(finished, "All concurrent verification threads should finish within 10 seconds");
        assertEquals(1, successCount.get(), "Exactly 1 thread must succeed in verifying and activating the account");
        assertEquals(threadCount - 1, failureCount.get(), "All other threads must fail");

        // Verify database state: user is verified
        User updatedUser = userRepository.findByEmail(email).orElseThrow();
        assertTrue(updatedUser.getEmailVerified(), "User email_verified flag must be TRUE in database");

        // Verify database state: token is consumed/deleted
        Optional<EmailVerificationToken> remainingToken = tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(
                updatedUser.getUserId(), "EMAIL_VERIFICATION");
        assertTrue(remainingToken.isEmpty(), "Verification token must be deleted after activation");
    }

    @Test
    @DisplayName("TC-INT-MAIL-02: Concurrency: 5 threads with attempts=4 submit wrong OTP -> Token burned, no attempt limit bypass, account stays unverified")
    void testConcurrentWrongOtp_burnsToken() throws InterruptedException {
        String email = TEST_EMAIL_PREFIX + "burn@example.com";
        User user = createTestUser(email, "concurrent_user_burn", false);

        String validOtp = "111222";
        String tokenHash = EmailVerificationServiceImpl.hashOtp(validOtp, pepper);

        EmailVerificationToken token = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .tokenType("EMAIL_VERIFICATION")
                .attempts(4) // 1 attempt remaining before burn
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();
        tokenRepository.save(token);

        int threadCount = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    VerifyEmailRequest request = new VerifyEmailRequest(email, "999999"); // Wrong OTP
                    emailVerificationService.verifyEmail(request);
                } catch (BadRequestException e) {
                    failureCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean finished = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(finished);
        assertEquals(threadCount, failureCount.get(), "All threads submitting wrong OTP must fail");

        // User must remain unverified
        User updatedUser = userRepository.findByEmail(email).orElseThrow();
        assertFalse(updatedUser.getEmailVerified(), "User must remain unverified");

        // Token must be burned (deleted)
        Optional<EmailVerificationToken> remainingToken = tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(
                updatedUser.getUserId(), "EMAIL_VERIFICATION");
        assertTrue(remainingToken.isEmpty(), "Token must be burned and removed from database");
    }

    @Test
    @DisplayName("TC-INT-MAIL-03: Concurrency: 5 threads call resendVerification -> Exactly 1 succeeds, others throttled by 60s cooldown")
    void testConcurrentResend_enforcesCooldown() throws InterruptedException {
        String email = TEST_EMAIL_PREFIX + "resend@example.com";
        User user = createTestUser(email, "concurrent_user_resend", false);

        // Previous token created 120 seconds ago (cooldown expired)
        EmailVerificationToken token = EmailVerificationToken.builder()
                .user(user)
                .tokenHash("dummyhash")
                .tokenType("EMAIL_VERIFICATION")
                .attempts(0)
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();
        token = tokenRepository.save(token);
        // Manually adjust createdAt to 120 seconds ago
        jdbcTemplate.update("UPDATE email_verification_tokens SET created_at = DATE_SUB(NOW(), INTERVAL 120 SECOND) WHERE token_id = ?", token.getTokenId());

        int threadCount = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger throttledCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    ResendVerificationRequest request = new ResendVerificationRequest(email);
                    ResendVerificationResponse res = emailVerificationService.resendVerification(request);
                    if (res != null) {
                        successCount.incrementAndGet();
                    }
                } catch (RateLimitExceededException e) {
                    throttledCount.incrementAndGet();
                } catch (Exception e) {
                    // unexpected
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean finished = doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(finished);
        assertEquals(1, successCount.get(), "Exactly 1 thread should succeed in resending OTP");
        assertEquals(threadCount - 1, throttledCount.get(), "Remaining threads must be blocked by 60s cooldown");

        // Exactly 1 active token should exist for user
        List<EmailVerificationToken> tokens = tokenRepository.findAll();
        long userTokensCount = tokens.stream().filter(t -> t.getUser().getUserId().equals(user.getUserId())).count();
        assertEquals(1, userTokensCount, "Exactly 1 active token must exist in the database for the user");
    }

    @Test
    @DisplayName("TC-INT-MAIL-04: Expired OTP: Expired token cannot be verified and is deleted")
    void testExpiredOtp_cannotBeVerified() {
        String email = TEST_EMAIL_PREFIX + "expired@example.com";
        User user = createTestUser(email, "concurrent_user_expired", false);

        String rawOtp = "123123";
        String tokenHash = EmailVerificationServiceImpl.hashOtp(rawOtp, pepper);

        EmailVerificationToken token = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .tokenType("EMAIL_VERIFICATION")
                .attempts(0)
                .expiresAt(LocalDateTime.now().minusMinutes(5)) // Expired 5 mins ago
                .build();
        tokenRepository.save(token);

        VerifyEmailRequest request = new VerifyEmailRequest(email, rawOtp);
        BadRequestException ex = assertThrows(BadRequestException.class, () -> emailVerificationService.verifyEmail(request));
        assertTrue(ex.getMessage().contains("hết hạn"), "Exception must mention expiration");

        // User must remain unverified
        User updatedUser = userRepository.findByEmail(email).orElseThrow();
        assertFalse(updatedUser.getEmailVerified());

        // Token must be deleted
        Optional<EmailVerificationToken> remaining = tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(
                updatedUser.getUserId(), "EMAIL_VERIFICATION");
        assertTrue(remaining.isEmpty());
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class EmailVerificationDeliveryIT {

    @Autowired
    private AuthService authService;

    @Autowired
    private EmailVerificationServiceImpl emailVerificationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private TemplateEngine templateEngine;

    private final List<Integer> createdUserIds = new ArrayList<>();
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-11-17T12:00:00Z"), ZoneId.systemDefault());
        emailVerificationService.setClock(fixedClock);
    }

    @AfterEach
    void tearDown() {
        emailVerificationService.setClock(Clock.systemDefaultZone());
        for (Integer userId : createdUserIds) {
            try {
                tokenRepository.deleteByUserIdAndTokenType(userId, "EMAIL_VERIFICATION");
                userRepository.deleteById(userId);
            } catch (Exception ignored) {}
        }
    }

    private RegisterRequest createUniqueRegisterRequest() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return RegisterRequest.builder()
                .username("mail_user_" + suffix)
                .email("mail_user_" + suffix + "@example.com")
                .password("Password@123")
                .fullName("Mail Test User " + suffix)
                .handle("mailuser_" + suffix)
                .build();
    }

    @Test
    @DisplayName("TC-INT-MAIL-05: Registration triggers OTP creation and safe persistence in database")
    void testRegistration_triggersOtpCreationAndPersistence() {
        RegisterRequest request = createUniqueRegisterRequest();

        RegisterResponse response = authService.register(request);

        assertNotNull(response);
        assertTrue(Boolean.TRUE.equals(response.getRequiresVerification()));
        assertEquals(request.getEmail(), response.getEmail());

        User user = userRepository.findByEmail(request.getEmail()).orElseThrow();
        createdUserIds.add(user.getUserId());
        assertFalse(user.getEmailVerified());

        EmailVerificationToken token = tokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION")
                .orElseThrow();

        assertEquals(0, token.getAttempts());
        assertNotNull(token.getTokenHash());
        assertNotNull(token.getExpiresAt());
        assertTrue(token.getExpiresAt().isAfter(token.getCreatedAt()));
    }







    @Test
    @DisplayName("TC-INT-MAIL-06: Resend verification enforces 60s cooldown, then generates new OTP and updates expiration")
    void testResendVerification_enforcesCooldownAndGeneratesNewToken() {
        RegisterRequest request = createUniqueRegisterRequest();
        authService.register(request);

        User user = userRepository.findByEmail(request.getEmail()).orElseThrow();
        createdUserIds.add(user.getUserId());

        EmailVerificationToken initialToken = tokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION")
                .orElseThrow();

        // Immediate resend within 60s -> RateLimitExceededException
        ResendVerificationRequest resendReq = new ResendVerificationRequest(request.getEmail());
        assertThrows(RateLimitExceededException.class, () ->
                emailVerificationService.resendVerification(resendReq)
        );

        // Advance clock by 61 seconds
        Clock advancedClock = Clock.offset(fixedClock, Duration.ofSeconds(61));
        emailVerificationService.setClock(advancedClock);

        ResendVerificationResponse resendResp = emailVerificationService.resendVerification(resendReq);
        assertNotNull(resendResp);
        assertEquals(60, resendResp.getCooldownSeconds());

        EmailVerificationToken newToken = tokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION")
                .orElseThrow();

        assertNotEquals(initialToken.getTokenId(), newToken.getTokenId());
        assertTrue(newToken.getExpiresAt().isAfter(initialToken.getExpiresAt()));
    }

    @Test
    @DisplayName("TC-INT-MAIL-07: Submitting valid OTP verifies account, marks emailVerified=true, deletes token and returns JWT")
    void testVerificationSuccess_activatesAccountAndIssuesJwt() {
        RegisterRequest request = createUniqueRegisterRequest();
        authService.register(request);

        User user = userRepository.findByEmail(request.getEmail()).orElseThrow();
        createdUserIds.add(user.getUserId());

        // In test, set known OTP
        String knownOtp = "123456";
        String pepper = (String) ReflectionTestUtils.getField(emailVerificationService, "pepper");
        String knownHash = EmailVerificationServiceImpl.hashOtp(knownOtp, pepper);

        EmailVerificationToken token = tokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION")
                .orElseThrow();
        token.setTokenHash(knownHash);
        tokenRepository.save(token);

        VerifyEmailRequest verifyReq = new VerifyEmailRequest(request.getEmail(), knownOtp);
        AuthResponse authResp = emailVerificationService.verifyEmail(verifyReq);

        assertNotNull(authResp);
        assertNotNull(authResp.getToken());
        assertEquals("Bearer", authResp.getTokenType());
        assertTrue(authResp.getUser().getEmailVerified());

        User verifiedUser = userRepository.findById(user.getUserId()).orElseThrow();
        assertTrue(verifiedUser.getEmailVerified());

        // Token is consumed
        assertTrue(tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION").isEmpty());
    }

    @Test
    @DisplayName("TC-INT-MAIL-08: Submitting OTP at or past expiresAt is rejected and token is burned")
    void testExpirationBoundary_rejectsExpiredToken() {
        RegisterRequest request = createUniqueRegisterRequest();
        authService.register(request);

        User user = userRepository.findByEmail(request.getEmail()).orElseThrow();
        createdUserIds.add(user.getUserId());

        EmailVerificationToken token = tokenRepository
                .findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION")
                .orElseThrow();

        // Advance clock past expiration
        Clock expiredClock = Clock.offset(fixedClock, Duration.ofMinutes(16));
        emailVerificationService.setClock(expiredClock);

        VerifyEmailRequest verifyReq = new VerifyEmailRequest(request.getEmail(), "123456");
        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                emailVerificationService.verifyEmail(verifyReq)
        );
        assertTrue(ex.getMessage().contains("hết hạn"));

        // Token must be burned
        assertTrue(tokenRepository.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(user.getUserId(), "EMAIL_VERIFICATION").isEmpty());
    }
}

@org.junit.jupiter.api.Tag("manual-smtp")
class ManualSmtpSmokeIT {

    @Test
    @DisplayName("TC-INT-MAIL-09: Manual SMTP Live Dispatch Smoke Test")
    void sendSmokeEmail() {
        String host = System.getenv("SPRING_MAIL_HOST");
        String portStr = System.getenv("SPRING_MAIL_PORT");
        String username = System.getenv("SPRING_MAIL_USERNAME");
        String password = System.getenv("SPRING_MAIL_PASSWORD");
        String recipient = System.getenv("TEST_RECIPIENT_EMAIL");

        assumeTrue(java.util.stream.Stream.of(host, username, password, recipient)
                .allMatch(value -> value != null && !value.isBlank()),
                "Manual SMTP requires explicit sandbox credentials and recipient");

        int port = (portStr != null && !portStr.isBlank()) ? Integer.parseInt(portStr) : 587;

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(host);
        mailSender.setPort(port);
        mailSender.setUsername(username);
        mailSender.setPassword(password);

        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.trust", host);
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "5000");
        props.put("mail.smtp.writetimeout", "5000");

        assertDoesNotThrow(() -> {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(username, "Travel Planner Smoke Test");
            helper.setTo(recipient);
            helper.setSubject("Travel Planner - SMTP Smoke Test Verification");
            helper.setText("<h3>Travel Planner SMTP Smoke Test</h3><p>Your SMTP delivery pipeline is working properly!</p>", true);

            mailSender.send(message);
        });
    }
}
