package Travel_Planner.Travel_Planner.unit.messaging;

import Travel_Planner.Travel_Planner.dto.response.ChatEventResponse;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.service.ChatEventListener;
import Travel_Planner.Travel_Planner.service.CommittedChatEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatEventListenerTest {
    @Mock SimpMessagingTemplate messaging;
    @Mock UserBlockRepository blocks;
    @Mock Travel_Planner.Travel_Planner.service.MessagingService service;
    @InjectMocks ChatEventListener listener;

    @Test
    void suppressesRealtimeDeliveryWhenEitherUserBlockedTheOther() {
        ChatEventResponse payload = ChatEventResponse.builder()
                .eventId("event-1").type("MESSAGE_CREATED").build();
        CommittedChatEvent event = new CommittedChatEvent(
                "sender", 1, "recipient", 2, payload);
        when(blocks.existsBetween(1, 2)).thenReturn(true);

        listener.publish(event);

        verify(blocks).existsBetween(1, 2);
        verifyNoInteractions(messaging);
    }

    @Test
    void broadcastsToBothParticipantsWhenNoBlockExists() {
        ChatEventResponse payload = ChatEventResponse.builder()
                .eventId("event-2").type("MESSAGE_CREATED").build();
        CommittedChatEvent event = new CommittedChatEvent(
                "sender", 1, "recipient", 2, payload);
        when(blocks.existsBetween(1, 2)).thenReturn(false);

        listener.publish(event);

        verify(messaging).convertAndSendToUser("sender", "/queue/chat-events", payload);
        verify(messaging).convertAndSendToUser("recipient", "/queue/chat-events", payload);
    }

    @Test
    void sharePreviewIsRebuiltForEachParticipantAfterCommit() {
        var original = Travel_Planner.Travel_Planner.dto.response.MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareMetadata("private sender preview").build();
        var senderPreview = Travel_Planner.Travel_Planner.dto.response.MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareTargetId(25L).build();
        var recipientPreview = Travel_Planner.Travel_Planner.dto.response.MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareMetadata("UNAVAILABLE").build();
        ChatEventResponse payload = ChatEventResponse.builder().eventId("shared")
                .type("MESSAGE_CREATED").message(original).build();
        when(service.messageForViewer(10L, "sender")).thenReturn(senderPreview);
        when(service.messageForViewer(10L, "recipient")).thenReturn(recipientPreview);

        listener.publish(new CommittedChatEvent("sender", 1, "recipient", 2, payload));

        var sent = org.mockito.ArgumentCaptor.forClass(ChatEventResponse.class);
        verify(messaging).convertAndSendToUser(eq("recipient"), eq("/queue/chat-events"), sent.capture());
        org.junit.jupiter.api.Assertions.assertSame(recipientPreview, sent.getValue().getMessage());
        org.junit.jupiter.api.Assertions.assertSame(original, payload.getMessage());
    }
}
