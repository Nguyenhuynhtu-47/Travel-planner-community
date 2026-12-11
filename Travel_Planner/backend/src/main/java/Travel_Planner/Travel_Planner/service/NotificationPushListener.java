package Travel_Planner.Travel_Planner.service;

import Travel_Planner.Travel_Planner.model.UserDeviceToken;
import Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.NotificationRepository;
import Travel_Planner.Travel_Planner.repository.SystemAnnouncementRepository;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.repository.UserDeviceTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Component
@ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
public class NotificationPushListener {
    private static final Logger logger = LoggerFactory.getLogger(NotificationPushListener.class);
    private static final Duration COALESCE_WINDOW = Duration.ofSeconds(3);
    private static final Set<String> COALESCED_TYPES = Set.of(
            "POST_LIKE", "POST_COMMENT", "POST_COMMENT_REPLY",
            "ITINERARY_COMMENT", "ACTIVITY_COMMENT", "COMMENT_REPLY");

    private final FcmMessageSender sender;
    private final UserDeviceTokenRepository tokens;
    private final TaskScheduler scheduler;
    private NotificationRepository notifications;
    private UserBlockRepository blocks;
    private SystemAnnouncementRepository announcements;

    @Autowired
    public void setNotificationRepositories(NotificationRepository notifications,
            SystemAnnouncementRepository announcements,
            UserBlockRepository blocks) {
        this.notifications = notifications;
        this.announcements = announcements;
        this.blocks = blocks;
    }

    private final Executor executor;
    private static final int MAX_PENDING = 1024;
    private final Map<String, NotificationEvent> pending = new ConcurrentHashMap<>();

    public NotificationPushListener(FcmMessageSender sender, UserDeviceTokenRepository tokens,
            TaskScheduler scheduler, @Qualifier("notificationPushExecutor") Executor executor) {
        this.sender = sender;
        this.tokens = tokens;
        this.scheduler = scheduler;
        this.executor = executor;
    }

    private void enqueue(Runnable task) {
        try { executor.execute(() -> {
            try { task.run(); }
            catch (RuntimeException failure) { logger.error("FCM worker failed ({}); no durable push retry is available", failure.getClass().getSimpleName()); }
        }); }
        catch (RejectedExecutionException rejected) {
            logger.error("FCM push rejected: bounded executor is full; notification center is unaffected");
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendNotification(NotificationEvent event) {
        if (event.recipientUserId() == null || event.notificationId() == null) return;
        if (COALESCED_TYPES.contains(event.notificationType())) {
            String key = coalesceKey(event);
            synchronized (pending) {
                if (!pending.containsKey(key) && pending.size() >= MAX_PENDING) {
                    logger.error("FCM coalescing capacity reached: pending={}, push rejected", pending.size());
                    return;
                }
                NotificationEvent previous = pending.put(key, event);
                if (previous == null) {
                    try { scheduler.schedule(() -> sendPending(key), Instant.now().plus(COALESCE_WINDOW)); }
                    catch (RuntimeException rejected) {
                        pending.remove(key);
                        logger.error("FCM coalescing scheduler rejected push");
                    }
                }
            }
            return;
        }
        enqueue(() -> deliver(event, null));
    }

    private void sendPending(String key) {
        NotificationEvent event = pending.remove(key);
        if (event != null) enqueue(() -> deliver(event, key));
    }

    private void deliver(NotificationEvent event, String collapseKey) {
        if (notifications != null) {
            var current = notifications.findByNotificationIdAndRecipient_UserId(event.notificationId(), event.recipientUserId())
                    .orElse(null);
            if (current == null) return; // unread like group may have disappeared after unlike
            if (!current.getType().isAdminAction() && current.getActor() != null
                    && blocks.existsBetween(event.recipientUserId(), current.getActor().getUserId())) return;
            event = new NotificationEvent(event.recipientUserId(), current.getNotificationId(), current.getType().apiType(),
                    current.getTitle(), current.getBody(), current.getTargetType() == null ? null : current.getTargetType().name(),
                    current.getTargetId() == null ? null : current.getTargetId().toString());
        }
        Map<String, String> data = new HashMap<>();
        data.put("type", "NOTIFICATION_PUSH");
        data.put("notificationId", event.notificationId().toString());
        putIfPresent(data, "notificationType", event.notificationType());
        putIfPresent(data, "targetType", event.targetType());
        putIfPresent(data, "targetId", event.targetId());
        List<UserDeviceToken> devices = tokens.findAllByUser_UserIdAndDisabledAtIsNull(event.recipientUserId());
        logger.info("FCM notification dispatch: notificationId={}, devices={}", event.notificationId(), devices.size());
        for (UserDeviceToken token : devices) {
            send(token, event.title(), event.body(), data, collapseKey);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendAnnouncement(AnnouncementEvent event) {
        if (event.announcementId() == null) return;
        enqueue(() -> broadcast(event));
    }

    private void broadcast(AnnouncementEvent event) {
        Map<String, String> data = Map.of(
                "type", "ANNOUNCEMENT_PUSH",
                "targetType", "ANNOUNCEMENT",
                "targetId", event.announcementId().toString());
        long lastTokenId = 0L;
        int processed = 0;
        int failed = 0;
        List<UserDeviceToken> batch;
        do {
            if (announcements != null) {
                var current = announcements.findById(event.announcementId()).orElse(null);
                if (current == null || current.getStatus() != AnnouncementStatus.PUBLISHED
                        || (current.getExpiresAt() != null && !current.getExpiresAt().isAfter(LocalDateTime.now()))) return;
            }
            batch = tokens
                    .findTop200ByDisabledAtIsNullAndUser_StatusAndDeviceTokenIdGreaterThanOrderByDeviceTokenIdAsc(
                            UserStatus.ACTIVE, lastTokenId);
            if (!batch.isEmpty()) {
                processed += batch.size();
                lastTokenId = batch.getLast().getDeviceTokenId();
                var failures = sender.sendBatch(batch.stream().map(UserDeviceToken::getFcmToken).toList(),
                        event.title(), event.body(), data, null);
                if (failures.size() != batch.size()) throw new IllegalStateException("FCM batch response size mismatch");
                for (int i = 0; i < batch.size(); i++) {
                    if (failures.get(i) != null) {
                        failed++;
                        handleFailure(batch.get(i), failures.get(i));
                    }
                }
            }
        } while (!batch.isEmpty());
        logger.info("FCM announcement dispatch finished: announcementId={}, devices={}, failed={}",
                event.announcementId(), processed, failed);
    }

    private void send(UserDeviceToken token, String title, String body, Map<String, String> data,
            String collapseKey) {
        try {
            sender.sendNotification(token.getFcmToken(), title, body, data, collapseKey);
        } catch (RuntimeException exception) {
            handleFailure(token, exception);
        }
    }

    private void handleFailure(UserDeviceToken token, RuntimeException exception) {
        if (sender.isInvalidRegistration(exception) && token.getUser() != null && token.getLastSeenAt() != null) {
            tokens.disable(token.getDeviceTokenId(), token.getUser().getUserId(), token.getLastSeenAt());
        }
        logger.warn("FCM notification push failed for device token id {}", token.getDeviceTokenId());
    }

    private static void putIfPresent(Map<String, String> data, String key, String value) {
        if (value != null && !value.isBlank()) data.put(key, value);
    }

    private static String coalesceKey(NotificationEvent event) {
        String family = switch (event.notificationType()) {
            case "POST_COMMENT", "POST_COMMENT_REPLY" -> "POST_COMMENT";
            case "ITINERARY_COMMENT", "ACTIVITY_COMMENT", "COMMENT_REPLY" -> "ITINERARY_COMMENT";
            default -> event.notificationType();
        };
        return "notification-" + event.recipientUserId() + "-" + family + "-"
                + (event.targetId() == null ? event.notificationId() : event.targetId());
    }

    public record NotificationEvent(Integer recipientUserId, Long notificationId,
            String notificationType, String title, String body, String targetType, String targetId) {
    }

    public record AnnouncementEvent(Long announcementId, String title, String body) {
    }
}
