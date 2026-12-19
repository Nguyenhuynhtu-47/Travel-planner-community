package Travel_Planner.Travel_Planner.unit.service.messaging;

import Travel_Planner.Travel_Planner.dto.response.ChatEventResponse;
import Travel_Planner.Travel_Planner.dto.response.MessageResponse;
import Travel_Planner.Travel_Planner.dto.response.MessagingSettingsResponse;
import Travel_Planner.Travel_Planner.model.Conversation;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserDeviceToken;
import Travel_Planner.Travel_Planner.model.UserMessagingSettings;
import Travel_Planner.Travel_Planner.model.enums.ConversationStatus;
import Travel_Planner.Travel_Planner.model.enums.InboundMessagePolicy;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ConversationRepository;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.repository.UserDeviceTokenRepository;
import Travel_Planner.Travel_Planner.repository.UserMessagingSettingsRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.ChatEventListener;
import Travel_Planner.Travel_Planner.service.ChatRateLimiter;
import Travel_Planner.Travel_Planner.service.CommittedChatEvent;
import Travel_Planner.Travel_Planner.service.CommittedMessagePush;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.MessagingPushPolicy;
import Travel_Planner.Travel_Planner.service.MessagingService;
import Travel_Planner.Travel_Planner.service.impl.MessagingSettingsServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatEventListenerTest {
    @Mock SimpMessagingTemplate messaging;
    @Mock UserBlockRepository blocks;
    @Mock MessagingService service;
    @InjectMocks ChatEventListener listener;

    @Test
    @DisplayName("TC-UNIT-MSG-01: ChatEventListener.publish — Hành vi: một trong hai phía đã chặn → chỉ kiểm tra block, không phát kênh; không chặn → phát cả hai; tin SHARE → dựng lại preview riêng cho từng người xem và giữ payload gốc")
    void publishAppliesBlockGuardAndRebuildsSharePreviewPerViewer() {
        // Bước 1: tồn tại block -> sự kiện bị nén, không có bản tin STOMP nào được gửi
        ChatEventResponse blockedPayload = ChatEventResponse.builder()
                .eventId("event-1").type("MESSAGE_CREATED").build();
        CommittedChatEvent blockedEvent = new CommittedChatEvent("sender", 1, "recipient", 2, blockedPayload);
        when(blocks.existsBetween(1, 2)).thenReturn(true);

        listener.publish(blockedEvent);

        verify(blocks).existsBetween(1, 2);
        verifyNoInteractions(messaging);

        // Bước 2: không block -> cùng payload được phát cho cả hai người tham gia
        clearInvocations(blocks, messaging);
        doReturn(false).when(blocks).existsBetween(1, 2);

        listener.publish(blockedEvent);

        verify(messaging).convertAndSendToUser("sender", "/queue/chat-events", blockedPayload);
        verify(messaging).convertAndSendToUser("recipient", "/queue/chat-events", blockedPayload);

        // Bước 3: tin SHARE -> mỗi người nhận nhận preview dựng lại theo chính mình, payload gốc không bị sửa
        clearInvocations(messaging);
        MessageResponse original = MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareMetadata("private sender preview").build();
        MessageResponse senderPreview = MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareTargetId(25L).build();
        MessageResponse recipientPreview = MessageResponse.builder()
                .messageId(10L).messageType("SHARE").shareMetadata("UNAVAILABLE").build();
        when(service.messageForViewer(10L, "sender")).thenReturn(senderPreview);
        when(service.messageForViewer(10L, "recipient")).thenReturn(recipientPreview);
        ChatEventResponse sharePayload = ChatEventResponse.builder()
                .eventId("shared").type("MESSAGE_CREATED").message(original).build();

        listener.publish(new CommittedChatEvent("sender", 1, "recipient", 2, sharePayload));

        ArgumentCaptor<ChatEventResponse> senderEvent = ArgumentCaptor.forClass(ChatEventResponse.class);
        ArgumentCaptor<ChatEventResponse> recipientEvent = ArgumentCaptor.forClass(ChatEventResponse.class);
        verify(messaging).convertAndSendToUser(eq("sender"), eq("/queue/chat-events"), senderEvent.capture());
        verify(messaging).convertAndSendToUser(eq("recipient"), eq("/queue/chat-events"), recipientEvent.capture());
        assertSame(senderPreview, senderEvent.getValue().getMessage(), "TC-UNIT-MSG-01 bước 3");
        assertSame(recipientPreview, recipientEvent.getValue().getMessage(), "TC-UNIT-MSG-01 bước 3");
        assertSame(original, sharePayload.getMessage(), "TC-UNIT-MSG-01 bước 3: payload gốc phải giữ nguyên");
        assertEquals("MESSAGE_CREATED", recipientEvent.getValue().getType());
    }
}

class ChatRateLimiterTest {
    @Test
    @DisplayName("TC-UNIT-MSG-02: ChatRateLimiter.allow — Hành vi: người dùng gửi vượt hạn mức cấu hình → chặn theo từng khóa người dùng, người dùng khác vẫn gửi được")
    void appliesConfiguredPerUserLimit() {
        ChatRateLimiter limiter = new ChatRateLimiter(2);
        assertTrue(limiter.allow(12));
        assertTrue(limiter.allow(12));
        assertFalse(limiter.allow(12));
        assertTrue(limiter.allow(13));
    }
}

@ExtendWith(MockitoExtension.class)
class MessagingPushPolicyTest {
    @Mock private ConversationRepository conversations;
    @Mock private UserRepository users;
    @Mock private UserBlockRepository blocks;
    @Mock private UserDeviceTokenRepository tokens;
    @Mock private FriendshipService friendships;

    private MessagingPushPolicy policy;
    private User sender;
    private User recipient;
    private Conversation conversation;
    private UserDeviceToken deviceToken;

    @BeforeEach
    void setUp() {
        policy = new MessagingPushPolicy(conversations, users, blocks, tokens, friendships);
        sender = User.builder().userId(10).username("sender").status(UserStatus.ACTIVE).build();
        recipient = User.builder().userId(20).username("recipient").status(UserStatus.ACTIVE).build();
        conversation = new Conversation();
        conversation.setConversationId(71L);
        conversation.setUserLow(sender);
        conversation.setUserHigh(recipient);
        conversation.setStatus(ConversationStatus.ACCEPTED);
        deviceToken = new UserDeviceToken();
        deviceToken.setDeviceTokenId(91L);
        deviceToken.setFcmToken("installation-id");
        when(conversations.findById(71L)).thenReturn(Optional.of(conversation));
        when(users.findById(10)).thenReturn(Optional.of(sender));
        when(users.findById(20)).thenReturn(Optional.of(recipient));
        when(blocks.existsBetween(10, 20)).thenReturn(false);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-11: MessagingPushPolicy.resolve — Hành vi: hội thoại ACCEPTED có thiết bị hoạt động → sinh push chung không lộ nội dung, kèm collapse key theo hội thoại")
    void acceptedConversationProducesGenericPushAndCollapseKey() {
        when(tokens.findAllByUser_UserIdAndDisabledAtIsNull(20)).thenReturn(List.of(deviceToken));

        CommittedMessagePush result = policy.resolve(event(true, false));

        assertNotNull(result, "TC-UNIT-MSG-11 bước 1");
        assertEquals("Tin nhắn mới", result.title());
        assertEquals("Bạn có tin nhắn mới.", result.body());
        assertEquals("71", result.conversationId());
        assertEquals("message-71", result.collapseKey());
        assertEquals("installation-id", result.tokens().getFirst().token());
    }

    @Test
    @DisplayName("TC-UNIT-MSG-12: MessagingPushPolicy.resolve — Hành vi: yêu cầu PENDING mới nhìn thấy → bản tin yêu cầu không lộ nội dung tin, collapse key riêng; bị chặn quyền nhắn hoặc tin ẩn → không sinh push")
    void pendingRequestPushCopyAndSuppressionRules() {
        conversation.setStatus(ConversationStatus.PENDING);
        conversation.setRequester(sender);
        when(tokens.findAllByUser_UserIdAndDisabledAtIsNull(20)).thenReturn(List.of(deviceToken));

        // Bước 1: yêu cầu mới và người nhận còn xem được -> dùng copy của hộp thư yêu cầu, không lộ nội dung
        when(friendships.canMessage(10, 20)).thenReturn(true);

        CommittedMessagePush request = policy.resolve(event(true, true));

        assertNotNull(request, "TC-UNIT-MSG-12 bước 1");
        assertEquals("Yêu cầu tin nhắn mới", request.title());
        assertFalse(request.body().contains("private message content"),
                "TC-UNIT-MSG-12 bước 1: push yêu cầu không được chứa nội dung tin nhắn");
        assertEquals("message-request-71", request.collapseKey());

        // Bước 2: người nhận không còn cho phép nhắn (ẩn yêu cầu) -> null
        clearInvocations(tokens);
        doReturn(false).when(friendships).canMessage(10, 20);

        assertNull(policy.resolve(event(true, true)), "TC-UNIT-MSG-12 bước 2");
        verifyNoInteractions(tokens);

        // Bước 3: tin chưa hiển thị với người nhận -> chặn ngay từ điều kiện đầu vào
        assertNull(policy.resolve(event(false, true)), "TC-UNIT-MSG-12 bước 3");
    }

    private CommittedChatEvent event(boolean recipientVisible, boolean newRequest) {
        MessageResponse message = MessageResponse.builder().conversationId(71L).senderUserId(10)
                .recipientVisible(recipientVisible).content("private message content").build();
        ChatEventResponse payload = ChatEventResponse.builder().type("MESSAGE_CREATED")
                .conversationId(71L).message(message).build();
        return new CommittedChatEvent("sender", 10, "recipient", 20, payload, true, newRequest);
    }
}

@ExtendWith(MockitoExtension.class)
class MessagingSettingsServiceTest {
    @Mock UserRepository users;
    @Mock UserMessagingSettingsRepository settings;
    @InjectMocks MessagingSettingsServiceImpl service;

    @Test
    @DisplayName("TC-UNIT-MSG-13: MessagingSettingsServiceImpl.update — Hành vi: người dùng đã xác thực đổi chính sách nhận tin → lưu đúng policy trên dòng @MapsId mới (persist, không merge) và trả về policy vừa lưu")
    void updatePersistsTheSelectedPolicyForTheAuthenticatedUser() {
        User user = User.builder()
                .userId(42)
                .username("traveler")
                .status(UserStatus.ACTIVE)
                .build();
        when(users.findByUsername("traveler")).thenReturn(Optional.of(user));
        when(settings.findById(42)).thenReturn(Optional.empty());
        when(settings.save(any(UserMessagingSettings.class)))
                .thenAnswer(invocation -> {
                    UserMessagingSettings value = invocation.getArgument(0);
                    assertEquals(null, value.getUserId(), "new @MapsId row must be persisted, not merged");
                    value.setUserId(value.getUser().getUserId()); // @MapsId assigns the identifier on persist.
                    return value;
                });

        MessagingSettingsResponse response = service.update(
                InboundMessagePolicy.FRIENDS_ONLY, "traveler");

        ArgumentCaptor<UserMessagingSettings> saved = ArgumentCaptor.forClass(UserMessagingSettings.class);
        verify(settings).save(saved.capture());
        assertEquals(42, saved.getValue().getUserId());
        assertEquals(InboundMessagePolicy.FRIENDS_ONLY, saved.getValue().getInboundPolicy());
        assertEquals(InboundMessagePolicy.FRIENDS_ONLY, response.getInboundPolicy());
    }
}
