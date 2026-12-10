package Travel_Planner.Travel_Planner.unit.auth;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.event.UserVerificationEvent;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.*;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailVerificationServiceTest {
    EmailVerificationTokenRepository tokens;
    UserRepository users;
    JwtTokenProvider jwt;
    ApplicationEventPublisher events;
    EmailService mail;
    UserSessionService sessions;
    EmailVerificationServiceImpl service;
    User user;
    EmailVerificationToken token;
    final LocalDateTime now = LocalDateTime.of(2026,1,1,8,0);
    final String pepper = "unit-test-only-pepper";
    @BeforeEach void setUp() {
        tokens=mock(EmailVerificationTokenRepository.class);users=mock(UserRepository.class);jwt=mock(JwtTokenProvider.class);
        events=mock(ApplicationEventPublisher.class);mail=mock(EmailService.class);sessions=mock(UserSessionService.class);
        service=new EmailVerificationServiceImpl(tokens,users,jwt,events,mail,sessions);
        service.setClock(Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        ReflectionTestUtils.setField(service,"pepper",pepper);ReflectionTestUtils.setField(service,"expirationMinutes",15);
        ReflectionTestUtils.setField(service,"maxAttempts",3);ReflectionTestUtils.setField(service,"resendCooldownSeconds",60);
        user=User.builder().userId(1).username("alice").email("alice@example.test").fullName("Alice").emailVerified(false).build();
        token=EmailVerificationToken.builder().user(user).tokenType("EMAIL_VERIFICATION").attempts(0)
                .createdAt(now.minusMinutes(1)).expiresAt(now.plusMinutes(14))
                .tokenHash(EmailVerificationServiceImpl.hashOtp("123456",pepper)).build();
    }
    void pending() {
        when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        when(tokens.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(1,"EMAIL_VERIFICATION")).thenReturn(Optional.of(token));
    }
    VerifyEmailRequest verification(String code) {return new VerifyEmailRequest(" ALICE@example.test ",code);}
    @Test void issuanceReplacesOnlyVerificationTokenStoresHashAndPublishesMatchingEvent() {
        service.createVerificationTokenAndDispatch(user);
        var persisted=org.mockito.ArgumentCaptor.forClass(EmailVerificationToken.class);
        var dispatched=org.mockito.ArgumentCaptor.forClass(UserVerificationEvent.class);
        var order=inOrder(tokens,events);order.verify(tokens).deleteByUserIdAndTokenType(1,"EMAIL_VERIFICATION");
        order.verify(tokens).save(persisted.capture());order.verify(events).publishEvent(dispatched.capture());
        var event=assertInstanceOf(UserVerificationEvent.class,dispatched.getValue());
        assertTrue(event.getOtp().matches("[0-9]{6}"));
        assertEquals(EmailVerificationServiceImpl.hashOtp(event.getOtp(),pepper),persisted.getValue().getTokenHash());
        assertNotEquals(event.getOtp(),persisted.getValue().getTokenHash());assertSame(user,persisted.getValue().getUser());
        assertEquals(now.plusMinutes(15),persisted.getValue().getExpiresAt());assertEquals(0,persisted.getValue().getAttempts());
        assertEquals(user.getEmail(),event.getEmail());verifyNoInteractions(mail);
    }
    @Test void listenerDelegatesToMailAdapterWithoutTestingRealSmtpOrClaimingCommitTiming() {
        var event=new UserVerificationEvent(this,1,user.getEmail(),user.getFullName(),"123456",now.plusMinutes(15),15);
        service.handleUserVerificationEvent(event);
        verify(mail).sendVerificationEmail("alice@example.test","Alice","123456",15);
    }
    @Test void successfulVerificationBurnsTokenMarksVerifiedAndIssuesSessionBoundJwt() {
        pending(); when(sessions.createSession(eq(user),eq("Android"),eq("192.0.2.1"),anyLong()))
                .thenReturn(UserSession.builder().sessionId("session-1").build());
        when(jwt.generateToken(user,"session-1")).thenReturn("signed-jwt");
        var result=service.verifyEmail(verification(" 123456 "),"Android","192.0.2.1");
        assertEquals("signed-jwt",result.getToken());assertEquals("Bearer",result.getTokenType());
        assertTrue(result.getUser().getEmailVerified());assertEquals("alice",result.getUser().getUsername());
        var order=inOrder(tokens,users,sessions,jwt);order.verify(users).findByEmailForUpdate("alice@example.test");
        order.verify(tokens).findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(1,"EMAIL_VERIFICATION");
        order.verify(tokens).delete(token);order.verify(users).save(user);
        verifyNoInteractions(mail,events);
    }
    @Test void legacyNoSessionServiceStillIssuesJwtAfterSuccessfulVerification() {
        pending(); service=new EmailVerificationServiceImpl(tokens,users,jwt,events,mail);
        ReflectionTestUtils.setField(service,"pepper",pepper);ReflectionTestUtils.setField(service,"maxAttempts",3);
        service.setClock(Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        when(jwt.generateToken(user,null)).thenReturn("legacy-jwt");
        assertEquals("legacy-jwt",service.verifyEmail(verification("123456")).getToken());verifyNoInteractions(sessions);
    }
    @Test void nullSessionResultDoesNotInventSessionIdentifier() {
        pending();when(jwt.generateToken(user,null)).thenReturn("jwt");
        assertEquals("jwt",service.verifyEmail(verification("123456")).getToken());
    }
    @Test void missingUserOrAlreadyVerifiedAccountCannotConsumeOtp() {
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")));
        user.setEmailVerified(true);when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")));
        verifyNoInteractions(tokens,sessions,jwt);
    }
    @Test void missingTokenDoesNotActivateAccount() {
        when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")));
        assertFalse(user.getEmailVerified());verify(users,never()).save(any());verifyNoInteractions(jwt,sessions);
    }
    @Test void exactExpiryInstantBurnsTokenWithoutActivatingAccount() {
        pending();token.setExpiresAt(now);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")));
        verify(tokens).delete(token);verify(users,never()).save(any());assertFalse(user.getEmailVerified());
    }
    @Test void exhaustedAttemptsBurnTokenBeforeEvenAcceptingCorrectOtp() {
        pending();token.setAttempts(3);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")));
        verify(tokens).delete(token);verifyNoInteractions(jwt,sessions);
    }
    @Test void wrongOtpPersistsAttemptAndBurnsAtLimit() {
        pending();
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("000000")));
        assertEquals(1,token.getAttempts());verify(tokens,never()).delete(token);
        token.setAttempts(2);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("000000")));
        assertEquals(3,token.getAttempts());verify(tokens).delete(token);verify(tokens,times(2)).save(token);
        verify(users,never()).save(any());verifyNoInteractions(jwt,sessions);
    }
    @Test void resendDoesNotRevealMissingOrAlreadyVerifiedAccount() {
        var request=new ResendVerificationRequest(" ALICE@example.test ");
        var missing=service.resendVerification(request);
        user.setEmailVerified(true);when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        var verified=service.resendVerification(request);
        assertEquals(missing.getMessage(),verified.getMessage());assertEquals(60,verified.getCooldownSeconds());
        verifyNoInteractions(tokens,events,mail);
    }
    @Test void resendCooldownRejectsAt59SecondsAndAllowsAtExact60Seconds() {
        pending();token.setCreatedAt(now.minusSeconds(59));
        var request=new ResendVerificationRequest("alice@example.test");
        assertThrows(RateLimitExceededException.class,()->service.resendVerification(request));
        verify(tokens,never()).save(any());verifyNoInteractions(events);
        token.setCreatedAt(now.minusSeconds(60));
        assertEquals(60,service.resendVerification(request).getCooldownSeconds());
        verify(tokens).save(any());verify(events).publishEvent(any(UserVerificationEvent.class));
    }
    @Test void resendWithoutPriorTokenCreatesNewVerificationRequest() {
        when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        service.resendVerification(new ResendVerificationRequest(user.getEmail()));
        verify(tokens).deleteByUserIdAndTokenType(1,"EMAIL_VERIFICATION");verify(tokens).save(any());
    }
    @Test void productionPepperGuardFailsClosedAndHmacIsBoundToSecret() {
        var env=new MockEnvironment();env.setActiveProfiles("prod");ReflectionTestUtils.setField(service,"environment",env);
        assertDoesNotThrow(service::validatePepperForProduction);
        ReflectionTestUtils.setField(service,"pepper","travel-planner-otp-hmac-secret-pepper-2026");
        assertThrows(IllegalStateException.class,service::validatePepperForProduction);
        ReflectionTestUtils.setField(service,"pepper",null);assertThrows(IllegalStateException.class,service::validatePepperForProduction);
        assertNotEquals(EmailVerificationServiceImpl.hashOtp("123456",pepper),EmailVerificationServiceImpl.hashOtp("123456","different"));
        assertThrows(IllegalStateException.class,()->EmailVerificationServiceImpl.hashOtp("123456",null));
    }
}
