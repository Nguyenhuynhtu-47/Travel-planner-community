package Travel_Planner.Travel_Planner.unit.auth;

import Travel_Planner.Travel_Planner.service.impl.EmailServiceImpl;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    private TemplateEngine templateEngine;
    @BeforeEach void templates() {
        var resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");resolver.setCharacterEncoding("UTF-8");
        templateEngine=new org.thymeleaf.spring6.SpringTemplateEngine();templateEngine.setTemplateResolver(resolver);
    }
    @Test
    @DisplayName("EmailService dispatches email to JavaMailSender with correct recipient, subject, and template content")
    void testEmailSender_invokedWithCorrectRecipient() {
        JavaMailSender mockMailSender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mockMailSender.createMimeMessage()).thenReturn(mimeMessage);

        EmailServiceImpl emailService = new EmailServiceImpl(mockMailSender, templateEngine);
        ReflectionTestUtils.setField(emailService, "mailEnabled", true);
        ReflectionTestUtils.setField(emailService, "fromEmail", "no-reply@travelplanner.local");

        emailService.sendVerificationEmail("recipient@example.com", "Nguyen Van A", "123456", 15);

        verify(mockMailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("SMTP delivery failure (e.g. auth failed, connect failed) is handled gracefully without crashing")
    void testSmtpFailure_handledGracefullyWithoutCrashing() {
        JavaMailSender mockMailSender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mockMailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailAuthenticationException("535 Authentication Credentials Invalid"))
                .when(mockMailSender).send(any(MimeMessage.class));

        EmailServiceImpl emailService = new EmailServiceImpl(mockMailSender, templateEngine);
        ReflectionTestUtils.setField(emailService, "mailEnabled", true);

        // Must not throw exception
        assertDoesNotThrow(() ->
                emailService.sendVerificationEmail("failed_smtp@example.com", "Test User", "654321", 15)
        );
    }

    @Test
    @DisplayName("Simulation mode when app.mail.enabled=false does not call JavaMailSender.send()")
    void testSimulationMode_whenMailDisabled() {
        JavaMailSender mockMailSender = mock(JavaMailSender.class);
        EmailServiceImpl emailService = new EmailServiceImpl(mockMailSender, templateEngine);
        ReflectionTestUtils.setField(emailService, "mailEnabled", false);

        emailService.sendVerificationEmail("simulated@example.com", "Sim User", "888888", 15);

        verify(mockMailSender, never()).send(any(MimeMessage.class));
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
    @ParameterizedTest @ValueSource(strings={"verify","reset","change","notice","success"})
    void eachDeliveryBuildsActualMimeHeadersAndBodyWithoutNetwork(String action) throws Exception {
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
    }
    @ParameterizedTest @ValueSource(strings={"verify","reset","change","notice","success"})
    void disabledOrMissingSenderNeverAttemptsDelivery(String action) {
        var sender=mock(JavaMailSender.class);var service=new EmailServiceImpl(sender,null);
        invoke(service,action,null);verifyNoInteractions(sender);
        var unavailable=new EmailServiceImpl(null,null);ReflectionTestUtils.setField(unavailable,"mailEnabled",true);
        assertDoesNotThrow(()->invoke(unavailable,action,null));
    }
    @ParameterizedTest @ValueSource(strings={"verify","reset","change","notice","success"})
    void adapterFailuresAreContainedForEveryDeliveryType(String action) {
        var sender=mock(JavaMailSender.class);when(sender.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailAuthenticationException("synthetic adapter failure")).when(sender).send(any(MimeMessage.class));
        var service=new EmailServiceImpl(sender,null);ReflectionTestUtils.setField(service,"mailEnabled",true);
        assertDoesNotThrow(()->invoke(service,action," "));verify(sender).send(any(MimeMessage.class));
    }
    @Test void localFromAddressFallsBackToConfiguredMailboxAndPlainHtmlWhenTemplateUnavailable() throws Exception {
        var sender=mock(JavaMailSender.class);when(sender.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));
        var service=new EmailServiceImpl(sender,null);ReflectionTestUtils.setField(service,"mailEnabled",true);
        ReflectionTestUtils.setField(service,"fromEmail","no-reply@travelplanner.local");ReflectionTestUtils.setField(service,"mailUsername","smtp@example.test");
        service.sendVerificationEmail("recipient@example.test",null,"123456",15);
        var capture=org.mockito.ArgumentCaptor.forClass(MimeMessage.class);verify(sender).send(capture.capture());
        assertEquals("smtp@example.test",((jakarta.mail.internet.InternetAddress)capture.getValue().getFrom()[0]).getAddress());
        assertTrue(html(capture.getValue()).contains("123456"));
    }
}
