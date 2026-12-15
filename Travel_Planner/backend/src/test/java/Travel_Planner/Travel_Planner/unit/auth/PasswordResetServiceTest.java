package Travel_Planner.Travel_Planner.unit.auth;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.event.UserPasswordResetEvent;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.EmailService;
import Travel_Planner.Travel_Planner.service.impl.PasswordResetServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.*;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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

    @Test void nonexistentAndUnverifiedAccountsReturnIdenticalGenericResponseWithoutDelivery() {
        var absent = service.forgotPassword(forgot());
        user.setEmailVerified(false);
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        var unverified = service.forgotPassword(forgot());
        assertEquals(absent.getMessage(), unverified.getMessage());
        assertEquals(60, unverified.getCooldownSeconds());
        verifyNoInteractions(tokens, events, mail);
    }

    @ParameterizedTest @EnumSource(value = UserStatus.class, names = {"BANNED", "INACTIVE"})
    void inactiveAccountsCannotReceiveOrVerifyResetCodes(UserStatus status) {
        user.setStatus(status);
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds());
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        verifyNoInteractions(tokens, mail, events);
    }

    @Test void eligibleRequestPersistsOnlyHashAndPublishesDeliveryEventAfterTokenSave() {
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        var result = service.forgotPassword(forgot());
        var token = ArgumentCaptor.forClass(PasswordResetToken.class);
        var event = ArgumentCaptor.forClass(UserPasswordResetEvent.class);
        var order = inOrder(tokens, events);
        order.verify(tokens).deleteByUser_UserId(1);
        order.verify(tokens).save(token.capture());
        order.verify(events).publishEvent(event.capture());
        assertEquals(60, result.getCooldownSeconds());
        assertEquals(now, token.getValue().getCreatedAt());
        assertEquals(now.plusMinutes(15), token.getValue().getExpiresAt());
        assertEquals(0, token.getValue().getAttempts());
        assertTrue(event.getValue().getOtp().matches("[0-9]{6}"));
        assertNotEquals(event.getValue().getOtp(), token.getValue().getTokenHash());
        assertEquals(PasswordResetServiceImpl.hashOtp(event.getValue().getOtp(), TEST_PEPPER), token.getValue().getTokenHash());
        verifyNoInteractions(mail);
        service.handlePasswordResetEvent(event.getValue());
        verify(mail).sendPasswordResetEmail("owner@example.invalid", "Owner", event.getValue().getOtp(), 15);
    }

    @Test void accountDisappearingBeforeLockDoesNotGenerateToken() {
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds());
        verifyNoInteractions(tokens, events);
    }

    @Test void cooldownRejectsEarlyResendAndAllowsExactBoundary() {
        when(users.findByEmail("owner@example.invalid")).thenReturn(Optional.of(user));
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        var token = availableToken("123456");
        token.setCreatedAt(now.minusSeconds(59));
        assertThrows(RateLimitExceededException.class, () -> service.forgotPassword(forgot()));
        verify(tokens, never()).deleteByUser_UserId(any());
        token.setCreatedAt(now.minusSeconds(60));
        assertEquals(60, service.forgotPassword(forgot()).getCooldownSeconds());
        verify(tokens).deleteByUser_UserId(1);
    }

    @Test void expiryAtCurrentInstantAndExhaustedAttemptsDeleteTokenBeforeRejecting() {
        var token = availableToken("123456");
        token.setExpiresAt(now);
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
        token.setExpiresAt(now.plusMinutes(1));
        token.setAttempts(3);
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        verify(tokens, times(3)).delete(token);
        verifyNoInteractions(encoder, sessions);
    }

    @Test void wrongOtpIncrementsAttemptsAndDeletesAtLimitWithoutChangingPassword() {
        var token = availableToken("123456");
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("000000")));
            assertEquals(attempt, token.getAttempts());
        }
        verify(tokens).delete(token);
        assertEquals("old-hash", user.getPassword());
        verifyNoInteractions(encoder, sessions);
    }

    @Test void verifiedOtpBecomesOneTimeChallengeThenResetConsumesTokenAndRevokesSessions() {
        var token = availableToken("123456");
        var verified = service.verifyResetOtp(verifyRequest(" 123456 "));
        assertTrue(verified.getResetToken().matches("[a-f0-9]{64}"));
        assertNotEquals(verified.getResetToken(), token.getTokenHash());
        assertEquals(now.plusMinutes(10), token.getExpiresAt());
        assertEquals(0, token.getAttempts());
        var reset = resetRequest(null);
        reset.setResetToken(verified.getResetToken());
        when(encoder.encode("Next-password2!")).thenReturn("new-hash");
        service.resetPassword(reset);
        assertEquals("new-hash", user.getPassword());
        assertEquals(4, user.getTokenVersion());
        assertEquals(now, user.getUpdatedAt());
        var order = inOrder(tokens, sessions, users);
        order.verify(tokens).delete(token);
        order.verify(sessions).revokeAllSessionsForUser(eq(1), any(), any());
        order.verify(users).save(user);
        when(tokens.findTopByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.resetPassword(reset));
    }

    @Test void directOtpFlowRejectsWrongCredentialsAndPreservesTokenForRemainingAttempts() {
        var token = availableToken("123456");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("000000")));
        assertEquals(1, token.getAttempts());
        verify(tokens, never()).delete(token);
        token.setAttempts(2);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("000000")));
        assertEquals(3, token.getAttempts());
        verify(tokens).delete(token);
        verifyNoInteractions(encoder, sessions);
    }

    @Test void blankCredentialExpiredTokenWeakPasswordAndConfirmationMismatchCannotReset() {
        var token = availableToken("123456");
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest(null)));
        var weak = resetRequest("123456"); weak.setNewPassword("123");
        assertThrows(BadRequestException.class, () -> service.resetPassword(weak));
        var mismatched = resetRequest("123456"); mismatched.setConfirmPassword("Mismatch");
        assertThrows(BadRequestException.class, () -> service.resetPassword(mismatched));
        when(encoder.matches("Next-password2!", "old-hash")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        token.setExpiresAt(now);
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        verify(users, never()).save(any());
        verifyNoInteractions(sessions);
    }

    @Test void unknownAccountsAndMissingTokensHaveGenericVerificationFailure() {
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        when(users.findByEmailForUpdate("owner@example.invalid")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class, () -> service.verifyResetOtp(verifyRequest("123456")));
        assertThrows(BadRequestException.class, () -> service.resetPassword(resetRequest("123456")));
        verifyNoInteractions(encoder, sessions);
    }

    @Test void productionRejectsMissingOrDefaultPepperAndAllowsExplicitNondefaultConfiguration() {
        var environment = new MockEnvironment(); environment.setActiveProfiles("prod");
        ReflectionTestUtils.setField(service, "environment", environment);
        ReflectionTestUtils.setField(service, "pepper", " ");
        assertThrows(IllegalStateException.class, service::validatePepperForProduction);
        ReflectionTestUtils.setField(service, "pepper", "travel-planner-pwd-reset-hmac-secret-pepper-2026");
        assertThrows(IllegalStateException.class, service::validatePepperForProduction);
        ReflectionTestUtils.setField(service, "pepper", TEST_PEPPER);
        assertDoesNotThrow(service::validatePepperForProduction);
    }
}
