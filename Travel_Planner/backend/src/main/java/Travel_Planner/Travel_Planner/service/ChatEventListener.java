package Travel_Planner.Travel_Planner.service;

import org.slf4j.Logger;
import Travel_Planner.Travel_Planner.dto.response.ChatEventResponse;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ChatEventListener {
    private static final Logger logger = LoggerFactory.getLogger(ChatEventListener.class);
    private final SimpMessagingTemplate messaging;
    private final UserBlockRepository blocks;
    private final MessagingService service;

    public ChatEventListener(SimpMessagingTemplate messaging, UserBlockRepository blocks, MessagingService service) {
        this.messaging = messaging;
        this.blocks = blocks;
        this.service = service;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(CommittedChatEvent event) {
        try {
            if ("CONVERSATION_ACCESS_REVOKED".equals(event.payload().getType())) {
                deliver(event.firstUsername(), event.payload());
                return;
            }
            if (event.firstUserId() != null && event.secondUserId() != null
                    && blocks.existsBetween(event.firstUserId(), event.secondUserId())) {
                return;
            }
            deliver(event.firstUsername(), event.payload());
            if (event.deliverToSecondUser() && !event.firstUsername().equals(event.secondUsername())) {
                deliver(event.secondUsername(), event.payload());
            }
        } catch (RuntimeException ex) {
            logger.warn("Chat event delivery failed after commit for conversation {}", event.payload().getConversationId());
        }
    }

    private void deliver(String username, ChatEventResponse payload) {
        if (payload.getMessage() == null || !"SHARE".equals(payload.getMessage().getMessageType())) {
            messaging.convertAndSendToUser(username, "/queue/chat-events", payload);
            return;
        }
        try {
            ChatEventResponse authorized = new ChatEventResponse();
            org.springframework.beans.BeanUtils.copyProperties(payload, authorized);
            authorized.setMessage(service.messageForViewer(payload.getMessage().getMessageId(), username));
            messaging.convertAndSendToUser(username, "/queue/chat-events", authorized);
        } catch (ResourceNotFoundException exception) {
            logger.debug("Chat message no longer visible for conversation {}", payload.getConversationId());
        }
    }
}
