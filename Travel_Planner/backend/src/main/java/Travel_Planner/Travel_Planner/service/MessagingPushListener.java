package Travel_Planner.Travel_Planner.service;

import Travel_Planner.Travel_Planner.repository.UserDeviceTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Component
@ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
public class MessagingPushListener {
    private static final Logger logger = LoggerFactory.getLogger(MessagingPushListener.class);

    private final MessagingPushPolicy policy;
    private final FcmMessageSender sender;
    private final UserDeviceTokenRepository tokens;

    public MessagingPushListener(MessagingPushPolicy policy, FcmMessageSender sender,
            UserDeviceTokenRepository tokens, @Qualifier("notificationPushExecutor") Executor executor) {
        this.policy = policy;
        this.sender = sender;
        this.tokens = tokens;
        this.executor = executor;
    }

    private final Executor executor;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendAfterCommit(CommittedChatEvent event) {
        try { executor.execute(() -> deliver(event)); }
        catch (RejectedExecutionException rejected) {
            logger.error("FCM message push rejected: bounded queue is full; WebSocket delivery is unaffected");
        }
    }

    private void deliver(CommittedChatEvent event) {
        try {
            CommittedMessagePush push = policy.resolve(event);
            if (push == null) return;
            for (CommittedMessagePush.DevicePushToken token : push.tokens()) {
                try {
                    sender.send(token.token(), push.title(), push.body(), push.conversationId(), push.collapseKey());
                } catch (RuntimeException exception) {
                    if (sender.isInvalidRegistration(exception) && token.userId() != null && token.lastSeenAt() != null) {
                        tokens.disable(token.id(), token.userId(), token.lastSeenAt());
                    }
                    logger.warn("FCM message push failed for conversation {}", push.conversationId());
                }
            }
        } catch (RuntimeException exception) {
            logger.warn("FCM message push policy failed after commit for event {}", event.payload() == null
                    ? "unknown" : event.payload().getType());
        }
    }

}
