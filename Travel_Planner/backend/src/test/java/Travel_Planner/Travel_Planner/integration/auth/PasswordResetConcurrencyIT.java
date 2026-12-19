package Travel_Planner.Travel_Planner.integration.auth;

import Travel_Planner.Travel_Planner.dto.request.ResetPasswordRequest;
import Travel_Planner.Travel_Planner.dto.response.ResetPasswordResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.model.PasswordResetToken;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.PasswordResetTokenRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.PasswordResetService;
import Travel_Planner.Travel_Planner.service.impl.PasswordResetServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Race condition trên reset-password (MySQL thật) — token chỉ tiêu thụ một lần dưới 10 thread; burn khi quá attempts không đổi mật khẩu. */
@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
public class PasswordResetConcurrencyIT {

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${auth.password-reset.pepper:test-travel-planner-pwd-reset-hmac-secret-pepper-2026}")
    private String pepper;

    private static final String TEST_EMAIL_PREFIX = "pwd_concurrency_";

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
            jdbcTemplate.execute("DELETE FROM password_reset_tokens WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM user_sessions WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%')");
            jdbcTemplate.execute("DELETE FROM users WHERE email LIKE '" + TEST_EMAIL_PREFIX + "%'");
        } catch (Exception e) {
            // ignore if empty
        }
    }

    private User createTestUser(String email, String username) {
        User user = User.builder()
                .username(username)
                .email(email)
                .handle(username)
                .password(passwordEncoder.encode("InitialPassword@123"))
                .fullName("Password Reset Concurrency User")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .tokenVersion(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        return userRepository.save(user);
    }

    @Test
    @DisplayName("TC-INT-AUTH-01: Đồng thời OTP — 10 thread cùng OTP đúng: đúng 1 winner, token bị xóa, tokenVersion tăng; 5 thread OTP sai khi attempts=4: burn ngay, mật khẩu và version bất biến")
    void concurrentReset_singleWinnerAndWrongOtpBurn() throws InterruptedException {
        // Bước 1 (TC cũ 01): 10 thread tranh cùng reset OTP hợp lệ -> duy nhất 1 thành công
        String email = TEST_EMAIL_PREFIX + "reset@example.com";
        User user = createTestUser(email, "concurrent_reset_user");

        String rawOtp = "889900";
        String tokenHash = PasswordResetServiceImpl.hashOtp(rawOtp, pepper);

        PasswordResetToken token = PasswordResetToken.builder()
                .user(user)
                .tokenHash(tokenHash)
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

        String newPassword = "BrandNewPassword@2026";

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    ResetPasswordRequest request = new ResetPasswordRequest(email, rawOtp, newPassword, newPassword);
                    ResetPasswordResponse response = passwordResetService.resetPassword(request);
                    if (response != null && response.getMessage() != null) {
                        successCount.incrementAndGet();
                    }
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

        assertTrue(finished, "TC-INT-AUTH-01 bước 1: All threads must finish within 10 seconds");
        assertEquals(1, successCount.get(), "Exactly 1 thread must succeed in resetting the password");
        assertEquals(threadCount - 1, failureCount.get(), "All other threads must fail");

        User updatedUser = userRepository.findByEmail(email).orElseThrow();
        assertTrue(passwordEncoder.matches(newPassword, updatedUser.getPassword()), "User password must match new password");
        assertEquals(2, updatedUser.getTokenVersion(), "User token_version must be incremented from 1 to 2");
        Optional<PasswordResetToken> remainingToken = tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(updatedUser.getUserId());
        assertTrue(remainingToken.isEmpty(), "Reset token must be deleted after consumption");

        // Bước 2 (TC cũ 02): attempts=4 (còn 1 lượt) + 5 thread OTP sai -> burn tức thì, không thread nào đổi được mật khẩu
        String burnEmail = TEST_EMAIL_PREFIX + "burn@example.com";
        User burnUser = createTestUser(burnEmail, "concurrent_burn_user");

        String validOtp = "123456";
        PasswordResetToken burnToken = PasswordResetToken.builder()
                .user(burnUser)
                .tokenHash(PasswordResetServiceImpl.hashOtp(validOtp, pepper))
                .attempts(4) // 1 attempt remaining before burn
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();
        tokenRepository.save(burnToken);

        int burnThreads = 5;
        ExecutorService burnExecutor = Executors.newFixedThreadPool(burnThreads);
        CountDownLatch burnStart = new CountDownLatch(1);
        CountDownLatch burnDone = new CountDownLatch(burnThreads);
        AtomicInteger burnFailures = new AtomicInteger(0);

        for (int i = 0; i < burnThreads; i++) {
            burnExecutor.submit(() -> {
                try {
                    burnStart.await();
                    ResetPasswordRequest request = new ResetPasswordRequest(burnEmail, "000000", "NewValidPassword@123", "NewValidPassword@123");
                    passwordResetService.resetPassword(request);
                } catch (BadRequestException e) {
                    burnFailures.incrementAndGet();
                } catch (Exception e) {
                    burnFailures.incrementAndGet();
                } finally {
                    burnDone.countDown();
                }
            });
        }

        burnStart.countDown();
        boolean burnFinished = burnDone.await(10, TimeUnit.SECONDS);
        burnExecutor.shutdown();

        assertTrue(burnFinished, "TC-INT-AUTH-01 bước 2: All threads must finish within 10 seconds");
        assertEquals(burnThreads, burnFailures.get(), "All threads submitting wrong OTP must fail");

        User afterBurn = userRepository.findByEmail(burnEmail).orElseThrow();
        assertTrue(passwordEncoder.matches("InitialPassword@123", afterBurn.getPassword()));
        assertEquals(1, afterBurn.getTokenVersion());
        assertTrue(tokenRepository.findTopByUser_UserIdOrderByCreatedAtDesc(afterBurn.getUserId()).isEmpty(),
                "Token must be burned and removed from database");
    }
}
