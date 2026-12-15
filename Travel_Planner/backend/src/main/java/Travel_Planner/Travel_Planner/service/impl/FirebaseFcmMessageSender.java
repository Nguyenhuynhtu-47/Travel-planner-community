package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.service.FcmMessageSender;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import com.google.firebase.messaging.MulticastMessage;

@Component
@ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
public class FirebaseFcmMessageSender implements FcmMessageSender {
    private static final Logger logger = LoggerFactory.getLogger(FirebaseFcmMessageSender.class);
    private final FirebaseMessaging firebaseMessaging;

    public FirebaseFcmMessageSender(FirebaseApp app) {
        firebaseMessaging = FirebaseMessaging.getInstance(app);
        logger.info("FCM sender initialized for Firebase app {}", app.getName());
    }

    @Override
    public void send(String token, String title, String body, String conversationId, String collapseKey) {
        sendNotification(token, title, body, Map.of(
                "type", "MESSAGE_PUSH",
                "conversationId", conversationId), collapseKey);
    }

    @Override
    public void sendNotification(String token, String title, String body, Map<String, String> data,
            String collapseKey) {
        Message.Builder builder = Message.builder()
                .setToken(token)
                .setNotification(com.google.firebase.messaging.Notification.builder().setTitle(title).setBody(body).build())
                .putAllData(data);
        // User-visible notifications and chat alerts must not wait for a Doze maintenance window.
        AndroidConfig.Builder android = AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH)
                .setTtl(Duration.ofHours(24).toMillis());
        if (collapseKey != null && !collapseKey.isBlank()) android.setCollapseKey(collapseKey);
        Message message = builder.setAndroidConfig(android.build()).build();
        for (int attempt = 0; ; attempt++) {
            try {
                String messageId = firebaseMessaging.send(message);
                logger.info("FCM accepted push: type={}, messageId={}", data.get("type"), messageId);
                return;
            }
            catch (FirebaseMessagingException exception) {
                if (!retry(exception, attempt)) throw sendFailure(exception);
            }
        }
    }

    @Override
    public List<RuntimeException> sendBatch(List<String> tokens, String title, String body,
            Map<String, String> data, String collapseKey) {
        if (tokens.isEmpty()) return List.of();
        if (tokens.size() > 500) throw new IllegalArgumentException("FCM batch exceeds 500 tokens");
        var android = AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH)
                .setTtl(Duration.ofHours(24).toMillis());
        if (collapseKey != null && !collapseKey.isBlank()) android.setCollapseKey(collapseKey);
        var message = MulticastMessage.builder().addAllTokens(tokens).putAllData(data)
                .setNotification(com.google.firebase.messaging.Notification.builder().setTitle(title).setBody(body).build())
                .setAndroidConfig(android.build()).build();
        for (int attempt = 0; ; attempt++) {
            try {
                var response = firebaseMessaging.sendEachForMulticast(message);
                List<RuntimeException> results = new ArrayList<>();
                for (int i = 0; i < response.getResponses().size(); i++) {
                    var item = response.getResponses().get(i);
                    RuntimeException failure = null;
                    if (!item.isSuccessful()) {
                        var exception = item.getException();
                        if (retry(exception, 0)) {
                            // Retry only failed tokens; successful recipients are never resent this batch.
                            try { sendNotification(tokens.get(i), title, body, data, collapseKey); }
                            catch (RuntimeException retried) { failure = retried; }
                        } else failure = sendFailure(exception);
                    }
                    results.add(failure);
                }
                logger.info("FCM batch completed: type={}, devices={}, failed={}", data.get("type"),
                        tokens.size(), results.stream().filter(java.util.Objects::nonNull).count());
                return results;
            } catch (FirebaseMessagingException exception) {
                if (!retry(exception, attempt)) {
                    return new ArrayList<>(java.util.Collections.nCopies(tokens.size(), sendFailure(exception)));
                }
            }
        }
    }

    private static FcmSendException sendFailure(FirebaseMessagingException exception) {
        var response = exception.getHttpResponse();
        // Do not log exception messages: provider responses can contain registration tokens.
        logger.warn("FCM rejected push: providerCode={}, errorCode={}, httpStatus={}",
                exception.getMessagingErrorCode(), exception.getErrorCode(),
                response == null ? null : response.getStatusCode());
        return new FcmSendException(exception);
    }

    private static boolean retry(FirebaseMessagingException exception, int attempt) {
        var code = exception.getMessagingErrorCode();
        if (attempt >= 2 || !(code == MessagingErrorCode.UNAVAILABLE || code == MessagingErrorCode.INTERNAL
                || code == MessagingErrorCode.QUOTA_EXCEEDED)) return false;
        long delay = (500L << attempt) + java.util.concurrent.ThreadLocalRandom.current().nextLong(250);
        if (code == MessagingErrorCode.QUOTA_EXCEEDED) return false; // defer to a later event; no aggressive quota retry
        var response = exception.getHttpResponse();
        if (response != null) {
            for (var header : response.getHeaders().entrySet()) {
                if (!header.getKey().equalsIgnoreCase("Retry-After")) continue;
                Object raw = header.getValue();
                String value = String.valueOf(raw instanceof List<?> values ? values.getFirst() : raw);
                try { delay = Math.max(delay, Long.parseLong(value) * 1000); }
                catch (NumberFormatException ignored) {
                    try {
                        delay = Math.max(delay, java.time.Duration.between(java.time.Instant.now(),
                                java.time.ZonedDateTime.parse(value, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toMillis());
                    } catch (java.time.DateTimeException invalid) { return false; }
                }
            }
        }
        // Do not retry earlier than Retry-After when the bounded worker wait budget is exceeded.
        if (delay > 5000) return false;
        try { Thread.sleep(delay); return true; }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return false; }
    }

    @Override
    public boolean isInvalidRegistration(RuntimeException exception) {
        return exception instanceof FcmSendException sendException
                && sendException.getCause() instanceof FirebaseMessagingException firebaseException
                && firebaseException.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED;
    }

    static final class FcmSendException extends RuntimeException {
        FcmSendException(FirebaseMessagingException cause) { super(cause); }
    }
}
