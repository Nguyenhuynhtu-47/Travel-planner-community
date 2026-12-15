package Travel_Planner.Travel_Planner.unit.auth;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.aop.framework.ProxyFactory;
import Travel_Planner.Travel_Planner.service.EmailChangeService;
import Travel_Planner.Travel_Planner.dto.request.EmailChangeRequestDto;
import Travel_Planner.Travel_Planner.dto.request.EmailChangeVerifyDto;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.EmailChangeRequest;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.EmailChangeStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.EmailChangeRequestRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.EmailService;
import Travel_Planner.Travel_Planner.service.impl.EmailChangeServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailChangeServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final EmailChangeRequestRepository requests = mock(EmailChangeRequestRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final EmailService mail = mock(EmailService.class);
    private final String pepper = "email-change-unit-fixture";
    private EmailChangeServiceImpl service;
    private User account;

    @BeforeEach void setUp() {
        service = new EmailChangeServiceImpl(users, requests, passwords, mail, pepper);
        account = User.builder().userId(1).username("alice").email("old@example.test")
                .password("stored-hash").fullName("Alice").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("alice")).thenReturn(Optional.of(account));
    }

    private EmailChangeRequest pending() {
        var pending = EmailChangeRequest.builder().user(account).oldEmail(account.getEmail())
                .newEmail("new@example.test").status(EmailChangeStatus.PENDING).attempts(0)
                .otpHash(EmailVerificationServiceImpl.hashOtp("123456", pepper))
                .expiresAt(LocalDateTime.MAX).build();
        when(requests.findTopByUser_UserIdAndNewEmailAndStatusOrderByCreatedAtDesc(
                1, "new@example.test", EmailChangeStatus.PENDING)).thenReturn(Optional.of(pending));
        return pending;
    }

    @Test void onlyAnActiveKnownAccountCanRequestOrVerify() {
        var request = new EmailChangeRequestDto("new@example.test", "password");
        var verification = new EmailChangeVerifyDto("new@example.test", "123456");
        assertThrows(UnauthorizedException.class, () -> service.requestEmailChange("missing", request));
        assertThrows(UnauthorizedException.class, () -> service.verifyEmailChange("missing", verification));
        account.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.requestEmailChange("alice", request));
        assertThrows(ForbiddenException.class, () -> service.verifyEmailChange("alice", verification));
        verifyNoInteractions(requests, mail);
    }

    @Test void localPasswordOwnershipIsRequiredBeforeChangingEmail() {
        assertThrows(BadRequestException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto("new@example.test", " ")));
        assertThrows(BadCredentialsException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto("new@example.test", "wrong")));
        verifyNoInteractions(requests, mail);
    }

    @Test void sameOrTakenNormalizedEmailNeverCreatesRequest() {
        when(passwords.matches("password", "stored-hash")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto(" OLD@EXAMPLE.TEST ", "password")));
        when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto(" NEW@EXAMPLE.TEST ", "password")));
        verifyNoInteractions(requests, mail);
    }

    @Test void newRequestCancelsPreviousPendingAndStoresHashMatchingDispatchedOtp() {
        when(passwords.matches("password", "stored-hash")).thenReturn(true);
        var result = service.requestEmailChange("alice", new EmailChangeRequestDto(" NEW@example.test ", "password"));
        var saved = org.mockito.ArgumentCaptor.forClass(EmailChangeRequest.class);
        var otp = org.mockito.ArgumentCaptor.forClass(String.class);
        var order = inOrder(requests, mail);
        order.verify(requests).cancelAllPendingRequestsForUser(1, EmailChangeStatus.PENDING, EmailChangeStatus.CANCELLED);
        order.verify(requests).save(saved.capture());
        order.verify(mail).sendEmailChangeOtp(eq("new@example.test"), eq("Alice"), otp.capture(), eq(15));
        order.verify(mail).sendEmailChangeNotice("old@example.test", "Alice", "new@example.test");
        assertEquals("new@example.test", result.getNewEmail());
        assertTrue(otp.getValue().matches("[0-9]{6}"));
        assertEquals(EmailVerificationServiceImpl.hashOtp(otp.getValue(), pepper), saved.getValue().getOtpHash());
        assertEquals(15, java.time.Duration.between(saved.getValue().getCreatedAt(), saved.getValue().getExpiresAt()).toMinutes());
        assertEquals("old@example.test", account.getEmail());
        verify(users, never()).save(any());
    }

    @Test void passwordlessLinkedAccountCanRequestWithoutInventingLocalPassword() {
        account.setPassword(null);
        service.requestEmailChange("alice", new EmailChangeRequestDto("new@example.test", null));
        verifyNoInteractions(passwords);
        verify(requests).save(any());
    }

    @Test void missingExpiredOrExhaustedRequestsCannotChangeIdentity() {
        var dto = new EmailChangeVerifyDto("new@example.test", "123456");
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", dto));
        var pending = pending();
        pending.setExpiresAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", dto));
        assertEquals(EmailChangeStatus.EXPIRED, pending.getStatus());
        pending.setExpiresAt(LocalDateTime.MAX); pending.setAttempts(5);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", dto));
        verify(users, never()).save(any());
        verifyNoInteractions(mail);
    }

    @Test void wrongOtpCountsAttemptsAndExpiresAtLimitWithoutChangingAccount() {
        var pending = pending();
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice",
                new EmailChangeVerifyDto("new@example.test", "000000")));
        assertEquals(1, pending.getAttempts());
        assertEquals(EmailChangeStatus.PENDING, pending.getStatus());
        pending.setAttempts(4);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice",
                new EmailChangeVerifyDto("new@example.test", "000000")));
        assertEquals(5, pending.getAttempts());
        assertEquals(EmailChangeStatus.EXPIRED, pending.getStatus());
        verify(requests, times(2)).save(pending);
        verify(users, never()).save(any());
        // Committing failed-attempt state requires the real transaction integration test.
    }

    @Test void newlyClaimedEmailCancelsRequestBeforeUpdatingAccount() {
        var pending = pending(); when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.verifyEmailChange("alice",
                new EmailChangeVerifyDto("new@example.test", "123456")));
        assertEquals(EmailChangeStatus.CANCELLED, pending.getStatus());
        assertEquals("old@example.test", account.getEmail());
        verify(users, never()).save(any()); verifyNoInteractions(mail);
    }

    @Test void expectedOtpRejectionsCommitButUnexpectedStorageFailuresRollBack() {
        var transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenAnswer(invocation ->
                new SimpleTransactionStatus());
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(transactions);
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var factory = new ProxyFactory(service);
        factory.addAdvice(advice);
        var transactionalService = (EmailChangeService) factory.getProxy();
        var verification = new EmailChangeVerifyDto("new@example.test", "000000");

        pending();
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification));
        pending().setExpiresAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification));
        pending().setAttempts(5);
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification));
        pending();
        when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> transactionalService.verifyEmailChange("alice",
                new EmailChangeVerifyDto("new@example.test", "123456")));
        verify(transactions, times(4)).commit(any());
        verify(transactions, never()).rollback(any());

        pending();
        when(requests.save(any())).thenThrow(new IllegalStateException("Storage unavailable"));
        assertThrows(IllegalStateException.class, () -> transactionalService.verifyEmailChange("alice", verification));
        verify(transactions, times(4)).commit(any());
        verify(transactions).rollback(any());
        verify(users, never()).save(any());
    }

    @Test void verifiedOtpUpdatesIdentityCompletesRequestAndNotifiesBothAddresses() {
        var pending = pending();
        var result = service.verifyEmailChange("alice", new EmailChangeVerifyDto(" NEW@example.test ", " 123456 "));
        assertEquals("new@example.test", result.getNewEmail());
        assertTrue(account.getEmailVerified()); assertNotNull(account.getUpdatedAt());
        assertEquals(EmailChangeStatus.COMPLETED, pending.getStatus());
        var order = inOrder(users, requests, mail);
        order.verify(users).findByUsername("alice");
        order.verify(requests).findTopByUser_UserIdAndNewEmailAndStatusOrderByCreatedAtDesc(1, "new@example.test", EmailChangeStatus.PENDING);
        order.verify(users).existsByEmail("new@example.test");
        order.verify(users).save(account); order.verify(requests).save(pending);
        order.verify(mail).sendEmailChangeSuccessNotice("old@example.test", "new@example.test", "Alice");
    }
}
