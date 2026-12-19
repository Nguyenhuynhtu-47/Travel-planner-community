package Travel_Planner.Travel_Planner.unit.service.notification;

import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserDeviceToken;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.UserDeviceTokenRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.impl.DeviceTokenServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.FirebaseFcmMessageSender;
import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceImplTest {
    @Mock private UserRepository users;
    @Mock private UserDeviceTokenRepository tokens;

    @Test
    @DisplayName("TC-UNIT-NOT-03: upsert binds fid to authenticated account and stores only its hash for uniqueness")
    void upsertBindsFidToAuthenticatedAccountAndStoresOnlyItsHashForUniqueness() {
        User user = User.builder().userId(7).username("traveler").status(UserStatus.ACTIVE).build();
        UserDeviceToken previous = new UserDeviceToken();
        previous.setDeviceTokenId(12L);
        when(users.findByUsernameForUpdate("traveler")).thenReturn(Optional.of(user));
        when(tokens.findByFcmTokenHash(anyString())).thenReturn(Optional.of(previous));

        DeviceTokenServiceImpl service = new DeviceTokenServiceImpl(users, tokens);
        service.upsert("traveler", "example-firebase-installation-id", "ANDROID");

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(tokens).findByFcmTokenHash(hash.capture());
        assertEquals(64, hash.getValue().length());
        assertNotEquals("example-firebase-installation-id", hash.getValue());
        verify(tokens).save(previous);
        assertSame(user, previous.getUser());
        assertEquals("example-firebase-installation-id", previous.getFcmToken());
        assertEquals(hash.getValue(), previous.getFcmTokenHash());
        assertNull(previous.getDisabledAt());
        assertNotNull(previous.getLastSeenAt());
    }

    @Test
    @DisplayName("TC-UNIT-NOT-04: unregister deletes only the current accounts matching installation")
    void unregisterDeletesOnlyTheCurrentAccountsMatchingInstallation() {
        User user = User.builder().userId(7).username("traveler").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("traveler")).thenReturn(Optional.of(user));
        DeviceTokenServiceImpl service = new DeviceTokenServiceImpl(users, tokens);

        service.unregister("traveler", "example-firebase-installation-id");

        verify(tokens).deleteOwnedToken(argThat(value -> value.length() == 64), eq(7));
    }
}

class FirebaseFcmMessageSenderTest {
    @Test
    @DisplayName("TC-UNIT-NOT-05: message push carries navigation payload and batch limits fail before sdk call")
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
    @DisplayName("TC-UNIT-NOT-06: retry after beyond worker budget does not send early or disable token")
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
    @DisplayName("TC-UNIT-NOT-07: multicast keeps response indexes and only unregistered invalidates token")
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
    @DisplayName("TC-UNIT-NOT-08: transient failure retries twice then stops without disabling registration")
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
