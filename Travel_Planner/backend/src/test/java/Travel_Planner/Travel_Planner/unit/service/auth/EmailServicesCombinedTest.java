package Travel_Planner.Travel_Planner.unit.service.auth;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.request.EmailChangeRequestDto;
import Travel_Planner.Travel_Planner.dto.request.EmailChangeVerifyDto;
import Travel_Planner.Travel_Planner.event.UserVerificationEvent;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.EmailChangeRequest;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.EmailChangeStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.EmailChangeRequestRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.*;
import Travel_Planner.Travel_Planner.service.EmailChangeService;
import Travel_Planner.Travel_Planner.service.EmailService;
import Travel_Planner.Travel_Planner.service.impl.EmailChangeServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.EmailServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.EmailVerificationServiceImpl;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import java.time.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    private TemplateEngine templateEngine;
    @BeforeEach void templates() {
        var resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");resolver.setCharacterEncoding("UTF-8");
        templateEngine=new org.thymeleaf.spring6.SpringTemplateEngine();templateEngine.setTemplateResolver(resolver);
    }
    private void invoke(EmailServiceImpl service,String action,String name) {
        switch(action) {
            case "verify" -> service.sendVerificationEmail("recipient@example.test",name,"123456",15);
            case "reset" -> service.sendPasswordResetEmail("recipient@example.test",name,"123456",15);
            case "change" -> service.sendEmailChangeOtp("recipient@example.test",name,"123456",15);
            case "notice" -> service.sendEmailChangeNotice("recipient@example.test",name,"sensitive@example.test");
            case "success" -> service.sendEmailChangeSuccessNotice("old@example.test","recipient@example.test",name);
            default -> throw new AssertionError(action);
        }
    }
    private String html(Part part) throws Exception {
        Object content=part.getContent();
        if(content instanceof Multipart multipart) {
            StringBuilder result=new StringBuilder();for(int i=0;i<multipart.getCount();i++)result.append(html(multipart.getBodyPart(i)));return result.toString();
        }
        return content.toString();
    }

    @ParameterizedTest
    @DisplayName("TC-UNIT-AUTH-05: Mỗi loại thư — bật mail: dựng MIME thật đúng from/subject/body (che email nhạy cảm); tắt mail hoặc thiếu sender: không gửi, không ném lỗi")
    @ValueSource(strings={"verify","reset","change","notice","success"})
    void eachDeliveryBuildsActualMimeAndDisabledPathsStaySilent(String action) throws Exception {
        // Bước 1 (TC cũ 60 + gộp TC 57): bật SMTP — header/body thật, không gọi mạng
        var sender=mock(JavaMailSender.class);when(sender.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));
        var service=new EmailServiceImpl(sender,templateEngine);ReflectionTestUtils.setField(service,"mailEnabled",true);
        ReflectionTestUtils.setField(service,"fromEmail","noreply@example.test");
        invoke(service,action,"  Alice  ");
        var capture=org.mockito.ArgumentCaptor.forClass(MimeMessage.class);verify(sender,times(action.equals("success")?2:1)).send(capture.capture());
        for(var message:capture.getAllValues()) {
            assertEquals("noreply@example.test",((jakarta.mail.internet.InternetAddress)message.getFrom()[0]).getAddress());
            assertNotNull(message.getSubject());assertFalse(message.getSubject().isBlank());
            assertTrue(html(message).contains("Alice"));
            if(!action.equals("notice")&&!action.equals("success"))assertTrue(html(message).contains("123456"));
        }
        var first=capture.getAllValues().getFirst();
        assertEquals(action.equals("success")?"old@example.test":"recipient@example.test",first.getAllRecipients()[0].toString());
        if(action.equals("notice")) {assertFalse(html(first).contains("sensitive@example.test"));assertTrue(html(first).contains("se***@example.test"));}
        if(action.equals("success"))assertEquals("recipient@example.test",capture.getAllValues().getLast().getAllRecipients()[0].toString());

        // Bước 2 (TC cũ 61 + gộp TC 59): mail tắt — không tương tác sender, không dựng message
        var sender2=mock(JavaMailSender.class);var service2=new EmailServiceImpl(sender2,templateEngine);
        ReflectionTestUtils.setField(service2,"mailEnabled",false);
        invoke(service2,action,"Alice");
        verifyNoInteractions(sender2);

        // Bước 3 (TC cũ 61): thiếu sender — gửi vẫn im lặng, không ném
        var unavailable=new EmailServiceImpl(null,null);ReflectionTestUtils.setField(unavailable,"mailEnabled",true);
        assertDoesNotThrow(()->invoke(unavailable,action,null));
    }

    @ParameterizedTest
    @DisplayName("TC-UNIT-AUTH-06: Mọi loại thư — lỗi adapter SMTP (xác thực thất bại...) được chặn lại, đã thử gửi một lần và không lan exception")
    @ValueSource(strings={"verify","reset","change","notice","success"})
    void adapterFailuresAreContainedForEveryDeliveryType(String action) {
        // Gộp TC cũ 58 (sendVerificationEmail với MailAuthenticationException) vào tham số hóa đủ 5 loại thư
        var sender=mock(JavaMailSender.class);when(sender.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailAuthenticationException("synthetic adapter failure")).when(sender).send(any(MimeMessage.class));
        var service=new EmailServiceImpl(sender,null);ReflectionTestUtils.setField(service,"mailEnabled",true);
        assertDoesNotThrow(()->invoke(service,action," "));verify(sender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-07: From cục bộ (*.local) — fallback về mailbox SMTP đã cấu hình; template null — vẫn gửi HTML thường chứa OTP")
    void localFromAddressFallsBackToConfiguredMailboxAndPlainHtmlWhenTemplateUnavailable() throws Exception {
        var sender=mock(JavaMailSender.class);when(sender.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));
        var service=new EmailServiceImpl(sender,null);ReflectionTestUtils.setField(service,"mailEnabled",true);
        ReflectionTestUtils.setField(service,"fromEmail","no-reply@travelplanner.local");ReflectionTestUtils.setField(service,"mailUsername","smtp@example.test");
        service.sendVerificationEmail("recipient@example.test",null,"123456",15);
        var capture=org.mockito.ArgumentCaptor.forClass(MimeMessage.class);verify(sender).send(capture.capture());
        assertEquals("smtp@example.test",((jakarta.mail.internet.InternetAddress)capture.getValue().getFrom()[0]).getAddress(),"TC-UNIT-AUTH-07");
        assertTrue(html(capture.getValue()).contains("123456"));
    }
}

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

    @Test
    @DisplayName("TC-UNIT-AUTH-01: requestEmailChange — tài khoản lạ/bị khóa, mật khẩu trống/sai, email trùng hoặc đã chiếm — chặn 400/401/403 trước khi tạo yêu cầu và gửi thư")
    void requestEmailChange_rejectsInvalidOwnershipAndEmail() {
        var request = new EmailChangeRequestDto("new@example.test", "password");

        // Bước 1 (TC cũ 47): username không tồn tại -> 401
        assertThrows(UnauthorizedException.class, () -> service.requestEmailChange("missing", request),
                "TC-UNIT-AUTH-01 bước 1");

        // Bước 2 (TC cũ 47): tài khoản BANNED -> 403, không chạm kho dữ liệu/hộp thư
        account.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.requestEmailChange("alice", request),
                "TC-UNIT-AUTH-01 bước 2");
        account.setStatus(UserStatus.ACTIVE);

        // Bước 3 (TC cũ 48): có mật khẩu lưu nhưng gửi mật khẩu trống -> 400
        assertThrows(BadRequestException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto("new@example.test", " ")), "TC-UNIT-AUTH-01 bước 3");

        // Bước 4 (TC cũ 48): mật khẩu hiện tại sai -> BadCredentials
        assertThrows(BadCredentialsException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto("new@example.test", "wrong")), "TC-UNIT-AUTH-01 bước 4");

        // Bước 5 (TC cũ 49): email mới trùng email hiện tại (so sánh chuẩn hóa không phân biệt hoa/thường) -> 400
        when(passwords.matches("password", "stored-hash")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto(" OLD@EXAMPLE.TEST ", "password")), "TC-UNIT-AUTH-01 bước 5");

        // Bước 6 (TC cũ 49): email mới đã thuộc tài khoản khác -> 409
        when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.requestEmailChange("alice",
                new EmailChangeRequestDto(" NEW@EXAMPLE.TEST ", "password")), "TC-UNIT-AUTH-01 bước 6");

        verifyNoInteractions(requests, mail);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-02: requestEmailChange — tài khoản OAuth không mật khẩu vẫn đổi được; phiên bản mới hủy PENDING cũ, lưu hash khớp OTP gửi đi, hạn 15 phút, báo cả hai hộp thư")
    void requestEmailChange_successPaths() {
        // Bước 1 (TC cũ 51): tài khoản liên kết Google (password=null) — không cần mật khẩu, không đụng PasswordEncoder
        account.setPassword(null);
        service.requestEmailChange("alice", new EmailChangeRequestDto("oauth-new@example.test", null));
        verifyNoInteractions(passwords);
        verify(requests, times(1)).save(any());

        // Bước 2 (TC cũ 50): có mật khẩu — yêu cầu mới thường hóa email, hủy PENDING cũ rồi lưu + gửi OTP + gửi thông báo
        account.setPassword("stored-hash");
        when(passwords.matches("password", "stored-hash")).thenReturn(true);
        var result = service.requestEmailChange("alice", new EmailChangeRequestDto(" NEW@example.test ", "password"));
        var saved = org.mockito.ArgumentCaptor.forClass(EmailChangeRequest.class);
        var otp = org.mockito.ArgumentCaptor.forClass(String.class);
        var order = inOrder(requests, mail);
        order.verify(requests, times(2)).cancelAllPendingRequestsForUser(1, EmailChangeStatus.PENDING, EmailChangeStatus.CANCELLED);
        order.verify(requests).save(saved.capture());
        order.verify(mail).sendEmailChangeOtp(eq("new@example.test"), eq("Alice"), otp.capture(), eq(15));
        order.verify(mail).sendEmailChangeNotice("old@example.test", "Alice", "new@example.test");
        assertEquals("new@example.test", result.getNewEmail(), "TC-UNIT-AUTH-02 bước 2");
        assertTrue(otp.getValue().matches("[0-9]{6}"));
        assertEquals(EmailVerificationServiceImpl.hashOtp(otp.getValue(), pepper), saved.getValue().getOtpHash());
        assertEquals(15, java.time.Duration.between(saved.getValue().getCreatedAt(), saved.getValue().getExpiresAt()).toMinutes());
        assertEquals("old@example.test", account.getEmail(), "Email chỉ đổi sau khi xác thực OTP");
        verify(users, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-03: verifyEmailChange — thiếu yêu cầu/hết hạn/quá 5 lần/OTP sai/email bị chiếm đều chặn và giữ nguyên danh tính; OTP đúng đổi email, hoàn tất yêu cầu, báo cả hai địa chỉ")
    void verifyEmailChange_fullFlow() {
        var verification = new EmailChangeVerifyDto("new@example.test", "123456");
        var wrongOtp = new EmailChangeVerifyDto("new@example.test", "000000");

        // Bước 1 (TC cũ 47): user lạ -> 401, BANNED -> 403; mọi nhánh chặn sớm không chạm kho/hộp thư
        assertThrows(UnauthorizedException.class, () -> service.verifyEmailChange("missing", verification),
                "TC-UNIT-AUTH-03 bước 1a");
        account.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-03 bước 1b");
        account.setStatus(UserStatus.ACTIVE);
        verifyNoInteractions(requests, mail);

        // Bước 2 (TC cũ 52): không có yêu cầu PENDING nào -> 400
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-03 bước 2");

        // Bước 3 (TC cũ 52): yêu cầu hết hạn -> 400 và chuyển EXPIRED
        var pending = pending();
        pending.setExpiresAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-03 bước 3");
        assertEquals(EmailChangeStatus.EXPIRED, pending.getStatus());

        // Bước 4 (TC cũ 52): attempts=5 -> 400, không đổi danh tính, chưa gửi thư nào
        pending.setExpiresAt(LocalDateTime.MAX);
        pending.setAttempts(5);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-03 bước 4");
        verify(users, never()).save(any());
        verifyNoInteractions(mail);

        // Bước 5 (TC cũ 53): OTP sai đếm attempts; tới ngưỡng 5 chuyển EXPIRED; lưu đúng 2 lần cho request này
        pending = pending();
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", wrongOtp),
                "TC-UNIT-AUTH-03 bước 5a");
        assertEquals(1, pending.getAttempts());
        assertEquals(EmailChangeStatus.PENDING, pending.getStatus());
        pending.setAttempts(4);
        assertThrows(BadRequestException.class, () -> service.verifyEmailChange("alice", wrongOtp),
                "TC-UNIT-AUTH-03 bước 5b");
        assertEquals(5, pending.getAttempts());
        assertEquals(EmailChangeStatus.EXPIRED, pending.getStatus());
        verify(requests, times(2)).save(pending);
        verify(users, never()).save(any());

        // Bước 6 (TC cũ 54): email bị chiếm trong lúc chờ -> 409, yêu cầu CANCELLED, tài khoản giữ email cũ
        pending = pending();
        when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-03 bước 6");
        assertEquals(EmailChangeStatus.CANCELLED, pending.getStatus());
        assertEquals("old@example.test", account.getEmail());

        // Bước 7 (TC cũ 56): OTP đúng (thường hóa input) -> đổi danh tính, COMPLETED, thông báo cả hai hộp thư
        clearInvocations(users, requests, mail);
        pending = pending();
        when(users.existsByEmail("new@example.test")).thenReturn(false);
        var result = service.verifyEmailChange("alice", new EmailChangeVerifyDto(" NEW@example.test ", " 123456 "));
        assertEquals("new@example.test", result.getNewEmail(), "TC-UNIT-AUTH-03 bước 7");
        assertTrue(account.getEmailVerified());
        assertNotNull(account.getUpdatedAt());
        assertEquals(EmailChangeStatus.COMPLETED, pending.getStatus());
        var order = inOrder(users, requests, mail);
        order.verify(users).findByUsername("alice");
        order.verify(requests).findTopByUser_UserIdAndNewEmailAndStatusOrderByCreatedAtDesc(1, "new@example.test", EmailChangeStatus.PENDING);
        order.verify(users).existsByEmail("new@example.test");
        order.verify(users).save(account);
        order.verify(requests).save(pending);
        order.verify(mail).sendEmailChangeSuccessNotice("old@example.test", "new@example.test", "Alice");
        // Ghi chú: cam kết trạng thái thất bại cần integration test giao dịch thật (xem PasswordResetConcurrencyIT).
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-04: verifyEmailChange — lỗi chặn dự kiến vẫn commit trạng thái; lỗi lưu ngoài dự kiến rollback và không đổi tài khoản")
    void expectedOtpRejectionsCommitButUnexpectedStorageFailuresRollBack() {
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

        // Bước 1: 4 ca chặn dự kiến (OTP sai, hết hạn, quá_attempts, email bị chiếm) đều commit
        pending();
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-04 bước 1a");
        pending().setExpiresAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-04 bước 1b");
        pending().setAttempts(5);
        assertThrows(BadRequestException.class, () -> transactionalService.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-04 bước 1c");
        pending();
        when(users.existsByEmail("new@example.test")).thenReturn(true);
        assertThrows(ConflictException.class, () -> transactionalService.verifyEmailChange("alice",
                new EmailChangeVerifyDto("new@example.test", "123456")), "TC-UNIT-AUTH-04 bước 1d");
        verify(transactions, times(4)).commit(any());
        verify(transactions, never()).rollback(any());

        // Bước 2: lỗi lưu ngoài dự kiến -> rollback, không ghi tài khoản
        pending();
        when(users.existsByEmail("new@example.test")).thenReturn(false);
        when(requests.save(any())).thenThrow(new IllegalStateException("Storage unavailable"));
        assertThrows(IllegalStateException.class, () -> transactionalService.verifyEmailChange("alice", verification),
                "TC-UNIT-AUTH-04 bước 2");
        verify(transactions, times(4)).commit(any());
        verify(transactions).rollback(any());
        verify(users, never()).save(any());
    }
}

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

    @Test
    @DisplayName("TC-UNIT-AUTH-08: createVerificationTokenAndDispatch — thay token cũ, chỉ lưu hash (không bao giờ lưu OTP), phát event; listener chuyển đúng OTP về mail adapter")
    void issuanceReplacesOnlyVerificationTokenStoresHashAndPublishesMatchingEvent() {
        // Bước 1 (TC cũ 64): xóa token loại EMAIL_VERIFICATION, lưu hash khớp OTP trong event, hạn 15 phút, attempts=0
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

        // Bước 2 (TC cũ 65): listener ủy quyền thuần túy cho mail adapter, không thử SMTP thật
        var sendEvent=new UserVerificationEvent(this,1,user.getEmail(),user.getFullName(),"123456",now.plusMinutes(15),15);
        service.handleUserVerificationEvent(sendEvent);
        verify(mail).sendVerificationEmail("alice@example.test","Alice","123456",15);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-09: verifyEmail — OTP đúng burn token, kích hoạt tài khoản, cấp JWT theo phiên; constructor cũ không session vẫn ký JWT với session null")
    void successfulVerificationBurnsTokenAndIssuesJwt() {
        // Bước 1 (TC cũ 66): luồng 6 tham số — tạo phiên "session-1", JWT gắn sessionId, đúng thứ tự khóa-dòng rồi burn rồi lưu
        pending(); when(sessions.createSession(eq(user),eq("Android"),eq("192.0.2.1"),anyLong()))
                .thenReturn(UserSession.builder().sessionId("session-1").build());
        when(jwt.generateToken(user,"session-1")).thenReturn("signed-jwt");
        var result=service.verifyEmail(verification(" 123456 "),"Android","192.0.2.1");
        assertEquals("signed-jwt",result.getToken(), "TC-UNIT-AUTH-09 bước 1");assertEquals("Bearer",result.getTokenType());
        assertTrue(result.getUser().getEmailVerified());assertEquals("alice",result.getUser().getUsername());
        var order=inOrder(tokens,users,sessions,jwt);order.verify(users).findByEmailForUpdate("alice@example.test");
        order.verify(tokens).findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(1,"EMAIL_VERIFICATION");
        order.verify(tokens).delete(token);order.verify(users).save(user);
        verifyNoInteractions(mail,events);

        // Bước 2 (TC cũ 67): constructor legacy 5 tham số — không có UserSessionService vẫn phát JWT, không tạo session
        clearInvocations(sessions);
        service=new EmailVerificationServiceImpl(tokens,users,jwt,events,mail);
        ReflectionTestUtils.setField(service,"pepper",pepper);ReflectionTestUtils.setField(service,"maxAttempts",3);
        service.setClock(Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        user.setEmailVerified(false);
        pending(); when(jwt.generateToken(user,null)).thenReturn("legacy-jwt");
        assertEquals("legacy-jwt",service.verifyEmail(verification("123456")).getToken(), "TC-UNIT-AUTH-09 bước 2");
        verifyNoInteractions(sessions);

        // Bước 3 (TC cũ 68): createSession trả null — service không tự bịa định danh phiên, JWT ký với session null
        service=new EmailVerificationServiceImpl(tokens,users,jwt,events,mail,sessions);
        ReflectionTestUtils.setField(service,"pepper",pepper);ReflectionTestUtils.setField(service,"expirationMinutes",15);
        ReflectionTestUtils.setField(service,"maxAttempts",3);ReflectionTestUtils.setField(service,"resendCooldownSeconds",60);
        service.setClock(Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        user.setEmailVerified(false);
        clearInvocations(sessions,jwt);
        pending();when(jwt.generateToken(user,null)).thenReturn("jwt");
        assertEquals("jwt",service.verifyEmail(verification("123456")).getToken(), "TC-UNIT-AUTH-09 bước 3");
        verify(jwt).generateToken(user,null);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-10: verifyEmail — user thiếu/đã kích hoạt/không token/hết hạn đúng instant/quá attempts/OTP sai đều 400 và không kích hoạt tài khoản")
    void verifyEmail_rejections() {
        // Bước 1 (TC cũ 69): user chưa có trong DB -> 400; chạm trước mọi repository
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")),
                "TC-UNIT-AUTH-10 bước 1a");
        // Bước 2 (TC cũ 69): tài khoản đã verify -> 400, không burn nhầm token
        user.setEmailVerified(true);when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")),
                "TC-UNIT-AUTH-10 bước 2");
        verifyNoInteractions(tokens,sessions,jwt);

        // Bước 3 (TC cũ 70): thiếu token -> 400, không kích hoạt, không lưu user
        user.setEmailVerified(false);when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")),
                "TC-UNIT-AUTH-10 bước 3");
        assertFalse(user.getEmailVerified());verify(users,never()).save(any());verifyNoInteractions(jwt,sessions);

        // Bước 4 (TC cũ 71): expiresAt == now (ranh giới tuyệt đối) -> burn, không kích hoạt
        pending();token.setExpiresAt(now);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")),
                "TC-UNIT-AUTH-10 bước 4");
        verify(tokens).delete(token);verify(users,never()).save(any());assertFalse(user.getEmailVerified());

        // Bước 5 (TC cũ 72): attempts=max nhưng OTP đúng vẫn burn trước khi chấp nhận
        token.setExpiresAt(now.plusMinutes(14));token.setAttempts(3);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("123456")),
                "TC-UNIT-AUTH-10 bước 5");
        verify(tokens,times(2)).delete(token);verifyNoInteractions(jwt,sessions);

        // Bước 6 (TC cũ 73): OTP sai persist attempts; lần sai cuối burn token, không đổi mật khẩu/kích hoạt
        token.setAttempts(0);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("000000")),
                "TC-UNIT-AUTH-10 bước 6a");
        assertEquals(1,token.getAttempts());verify(tokens,times(2)).delete(token);
        token.setAttempts(2);
        assertThrows(BadRequestException.class,()->service.verifyEmail(verification("000000")),
                "TC-UNIT-AUTH-10 bước 6b");
        assertEquals(3,token.getAttempts());verify(tokens,times(3)).delete(token);verify(tokens,times(2)).save(token);
        verify(users,never()).save(any());verifyNoInteractions(jwt,sessions);
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-11: resendVerification — user thiếu/đã verify trả thông điệp generic như nhau; cooldown chặn ở 59s cho phép ở đúng 60s; chưa có token vẫn tạo mới")
    void resendBehavior() {
        // Bước 1 (TC cũ 74): bất khả phân biệt — email lạ và email đã verify cùng message, không đụng token/event/mail
        var request=new ResendVerificationRequest(" ALICE@example.test ");
        var missing=service.resendVerification(request);
        user.setEmailVerified(true);when(users.findByEmailForUpdate("alice@example.test")).thenReturn(Optional.of(user));
        var verified=service.resendVerification(request);
        assertEquals(missing.getMessage(),verified.getMessage(),"TC-UNIT-AUTH-11 bước 1");assertEquals(60,verified.getCooldownSeconds());
        verifyNoInteractions(tokens,events,mail);
        user.setEmailVerified(false);

        // Bước 2 (TC cũ 75): token tạo 59s trước -> 429 cooldown; đúng mốc 60s -> gửi lại thành công
        pending();token.setCreatedAt(now.minusSeconds(59));
        var emailRequest=new ResendVerificationRequest("alice@example.test");
        assertThrows(RateLimitExceededException.class,()->service.resendVerification(emailRequest),
                "TC-UNIT-AUTH-11 bước 2a");
        verify(tokens,never()).save(any());verifyNoInteractions(events);
        token.setCreatedAt(now.minusSeconds(60));
        assertEquals(60,service.resendVerification(emailRequest).getCooldownSeconds(), "TC-UNIT-AUTH-11 bước 2b");
        verify(tokens).save(any());verify(events).publishEvent(any(UserVerificationEvent.class));

        // Bước 3 (TC cũ 76): chưa từng có token vẫn phát hành yêu cầu mới (xóa loại cũ + save)
        when(tokens.findTopByUser_UserIdAndTokenTypeOrderByCreatedAtDesc(1,"EMAIL_VERIFICATION")).thenReturn(Optional.empty());
        clearInvocations(tokens);
        service.resendVerification(new ResendVerificationRequest(user.getEmail()));
        verify(tokens).deleteByUserIdAndTokenType(1,"EMAIL_VERIFICATION");verify(tokens).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-12: Pepper OTP — profile prod fail-closed với thiếu/mặc định; HMAC ràng khóa: đổi pepper đổi hash")
    void productionPepperGuardFailsClosedAndHmacIsBoundToSecret() {
        // Bước 1 (TC cũ 77): pepper cấu hình khác mặc định -> pass; trùng mặc định hoặc null -> fail-fast
        var env=new MockEnvironment();env.setActiveProfiles("prod");ReflectionTestUtils.setField(service,"environment",env);
        assertDoesNotThrow(service::validatePepperForProduction,"TC-UNIT-AUTH-12 bước 1");
        ReflectionTestUtils.setField(service,"pepper","travel-planner-otp-hmac-secret-pepper-2026");
        assertThrows(IllegalStateException.class,service::validatePepperForProduction);
        ReflectionTestUtils.setField(service,"pepper",null);assertThrows(IllegalStateException.class,service::validatePepperForProduction);
        // Bước 2: cùng OTP khác pepper -> hash khác; pepper null -> từ chối tính hash
        assertNotEquals(EmailVerificationServiceImpl.hashOtp("123456",pepper),EmailVerificationServiceImpl.hashOtp("123456","different"));
        assertThrows(IllegalStateException.class,()->EmailVerificationServiceImpl.hashOtp("123456",null));
    }
}
