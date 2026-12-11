package Travel_Planner.Travel_Planner.unit.notification;

import Travel_Planner.Travel_Planner.service.impl.FirebaseFcmMessageSender;
import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class FirebaseFcmMessageSenderTest {
    @Test
    void messagePushCarriesNavigationPayloadAndBatchLimitsFailBeforeSdkCall() throws Exception {
        var sdk = mock(FirebaseMessaging.class);
        var app = mock(FirebaseApp.class);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(sdk);
            var sender = new FirebaseFcmMessageSender(app);
            assertTrue(sender.sendBatch(List.of(), "title", "body", Map.of(), null).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> sender.sendBatch(java.util.Collections.nCopies(501, "token"), "title", "body", Map.of(), null));
            verifyNoInteractions(sdk);
            sender.send("token", "title", "body", "42", "conversation-42");
            var message = org.mockito.ArgumentCaptor.forClass(Message.class);
            verify(sdk).send(message.capture());
            // The SDK exposes these payload properties with package-private getters.
            assertEquals(Map.of("type", "MESSAGE_PUSH", "conversationId", "42"),
                    org.springframework.test.util.ReflectionTestUtils.getField(message.getValue(), "data"));
            assertEquals("token", org.springframework.test.util.ReflectionTestUtils.getField(message.getValue(), "token"));
            var android = org.springframework.test.util.ReflectionTestUtils.getField(message.getValue(), "androidConfig");
            assertEquals("high", org.springframework.test.util.ReflectionTestUtils.getField(android, "priority"));
            assertEquals("86400s", org.springframework.test.util.ReflectionTestUtils.getField(android, "ttl"));
            assertEquals("conversation-42", org.springframework.test.util.ReflectionTestUtils.getField(android, "collapseKey"));
            assertFalse(sender.isInvalidRegistration(new IllegalStateException("transport failure")));
        }
    }

    @Test
    void retryAfterBeyondWorkerBudgetDoesNotSendEarlyOrDisableToken() throws Exception {
        var sdk = mock(FirebaseMessaging.class);
        var app = mock(FirebaseApp.class);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(sdk);
            var sender = new FirebaseFcmMessageSender(app);
            var failure = mock(FirebaseMessagingException.class);
            when(failure.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNAVAILABLE);
            var response = mock(com.google.firebase.IncomingHttpResponse.class);
            when(response.getHeaders()).thenReturn(Map.of("Retry-After", List.of("60")));
            when(failure.getHttpResponse()).thenReturn(response);
            when(sdk.send(any(Message.class))).thenThrow(failure);

            var thrown = assertThrows(RuntimeException.class,
                    () -> sender.sendNotification("test", "Title", "Body", Map.of(), null));

            assertFalse(sender.isInvalidRegistration(thrown));
            verify(sdk, times(1)).send(any(Message.class));
        }
    }
    @Test
    void multicastKeepsResponseIndexesAndOnlyUnregisteredInvalidatesToken() throws Exception {
        var sdk = mock(FirebaseMessaging.class);
        var app = mock(FirebaseApp.class);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(sdk);
            var sender = new FirebaseFcmMessageSender(app);
            var success = mock(SendResponse.class);
            when(success.isSuccessful()).thenReturn(true);
            var removed = mock(SendResponse.class);
            when(removed.getException()).thenReturn(error(MessagingErrorCode.UNREGISTERED));
            var invalidPayload = mock(SendResponse.class);
            when(invalidPayload.getException()).thenReturn(error(MessagingErrorCode.INVALID_ARGUMENT));
            var batch = mock(BatchResponse.class);
            when(batch.getResponses()).thenReturn(List.of(success, removed, invalidPayload));
            when(sdk.sendEachForMulticast(any(MulticastMessage.class))).thenReturn(batch);

            var results = sender.sendBatch(List.of("first", "second", "third"), "Title", "Body", Map.of(), null);

            assertEquals(3, results.size());
            assertNull(results.get(0));
            assertTrue(sender.isInvalidRegistration(results.get(1)));
            assertFalse(sender.isInvalidRegistration(results.get(2)));
            var multicast = org.mockito.ArgumentCaptor.forClass(MulticastMessage.class);
            verify(sdk).sendEachForMulticast(multicast.capture());
            var android = org.springframework.test.util.ReflectionTestUtils.getField(multicast.getValue(), "androidConfig");
            assertEquals("high", org.springframework.test.util.ReflectionTestUtils.getField(android, "priority"));
            assertEquals("86400s", org.springframework.test.util.ReflectionTestUtils.getField(android, "ttl"));
            verify(sdk, never()).send(any(Message.class));
            assertThrows(IllegalArgumentException.class, () -> sender.sendBatch(
                    java.util.Collections.nCopies(501, "test"), "Title", "Body", Map.of(), null));
        }
    }

    @Test
    void transientFailureRetriesTwiceThenStopsWithoutDisablingRegistration() throws Exception {
        var sdk = mock(FirebaseMessaging.class);
        var app = mock(FirebaseApp.class);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(sdk);
            var sender = new FirebaseFcmMessageSender(app);
            when(sdk.send(any(Message.class))).thenThrow(error(MessagingErrorCode.UNAVAILABLE));
            var failure = assertThrows(RuntimeException.class,
                    () -> sender.sendNotification("test", "Title", "Body", Map.of(), null));
            assertFalse(sender.isInvalidRegistration(failure));
            verify(sdk, times(3)).send(any(Message.class));
        }
    }

    private static FirebaseMessagingException error(MessagingErrorCode code) throws Exception {
        var constructor = FirebaseMessagingException.class.getDeclaredConstructor(ErrorCode.class, String.class);
        constructor.setAccessible(true);
        var method = FirebaseMessagingException.class.getDeclaredMethod("withMessagingErrorCode",
                com.google.firebase.FirebaseException.class, MessagingErrorCode.class);
        method.setAccessible(true);
        return (FirebaseMessagingException) method.invoke(null, constructor.newInstance(ErrorCode.UNKNOWN, "Test failure"), code);
    }
}
