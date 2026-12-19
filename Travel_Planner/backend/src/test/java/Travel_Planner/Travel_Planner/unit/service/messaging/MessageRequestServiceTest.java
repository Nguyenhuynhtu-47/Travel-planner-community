package Travel_Planner.Travel_Planner.unit.service.messaging;

import Travel_Planner.Travel_Planner.dto.request.SendMessageRequest;
import Travel_Planner.Travel_Planner.dto.response.ConversationSummaryResponse;
import Travel_Planner.Travel_Planner.dto.response.MessageResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Conversation;
import Travel_Planner.Travel_Planner.model.ConversationReadState;
import Travel_Planner.Travel_Planner.model.Message;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ConversationStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ConversationReadStateRepository;
import Travel_Planner.Travel_Planner.repository.ConversationRepository;
import Travel_Planner.Travel_Planner.repository.MessageRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.ChatRateLimiter;
import Travel_Planner.Travel_Planner.service.CommittedChatEvent;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.impl.MessagingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Hội thoại tin nhắn: mở/nhận/từ chối yêu cầu, gửi tin theo trạng thái hộp thư và con trỏ đã đọc. */
@ExtendWith(MockitoExtension.class)
class MessageRequestServiceTest {
    @Mock UserRepository users;
    @Mock ConversationRepository conversations;
    @Mock MessageRepository messages;
    @Mock ConversationReadStateRepository readStates;
    @Mock FriendshipService friendships;
    @Mock ChatRateLimiter rateLimiter;
    @Mock ApplicationEventPublisher events;

    private MessagingServiceImpl service;
    private User sender;
    private User recipient;

    @BeforeEach
    void setUp() {
        service = new MessagingServiceImpl(users, conversations, messages, readStates,
                friendships, rateLimiter, events, 4000);
        sender = User.builder().userId(1).username("sender").handle("sender").status(UserStatus.ACTIVE).build();
        recipient = User.builder().userId(2).username("recipient").handle("recipient").status(UserStatus.ACTIVE).build();
    }

    private void lockBothParticipants() {
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
    }

    private Conversation conversation(Long id, ConversationStatus status, Long lastSequence) {
        Conversation thread = new Conversation();
        thread.setConversationId(id);
        thread.setUserLow(sender);
        thread.setUserHigh(recipient);
        thread.setStatus(status);
        thread.setLastMessageSequence(lastSequence);
        return thread;
    }

    private Conversation declinedThread(Long id, LocalDateTime declinedAt) {
        Conversation thread = conversation(id, ConversationStatus.DECLINED, 5L);
        thread.setRequester(sender);
        thread.setRequestDeclinedAt(declinedAt);
        return thread;
    }

    private void threadFound(Conversation thread) {
        doReturn(Optional.of(thread)).when(conversations).findById(thread.getConversationId());
        doReturn(Optional.of(thread)).when(conversations).findByIdForUpdate(thread.getConversationId());
    }

    private SendMessageRequest request(String content) {
        SendMessageRequest request = new SendMessageRequest();
        request.setClientMessageId(UUID.randomUUID().toString());
        request.setContent(content);
        return request;
    }

    private SendMessageRequest requestWithId(String clientMessageId, String content) {
        SendMessageRequest request = request(content);
        request.setClientMessageId(clientMessageId);
        return request;
    }

    @Test
    @DisplayName("TC-UNIT-MSG-03: openDirect — Hành vi: mở hội thoại với người lạ → tạo PENDING chỉ phía gửi gửi được; hội thoại legacy → giữ ACCEPTED không hỏi quyền; bạn reopened từ hai phía → chấp nhận tức thì")
    void openDirectCreatesPendingThreadOrNormalisesExistingAndFriendReopen() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        lockBothParticipants();
        when(friendships.canContinueConversation(1, 2)).thenReturn(true);
        when(friendships.areAcceptedFriends(1, 2)).thenReturn(false);

        // Bước 1: chưa có hội thoại -> tạo PENDING với requester là người mở, chỉ phía này gửi được
        doReturn(Optional.empty()).when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);
        when(conversations.saveAndFlush(any(Conversation.class))).thenAnswer(invocation -> {
            Conversation created = invocation.getArgument(0);
            created.setConversationId(42L);
            return created;
        });

        ConversationSummaryResponse pending = service.openDirect(2, "sender");

        assertEquals(ConversationStatus.PENDING, pending.getStatus(), "TC-UNIT-MSG-03 bước 1");
        assertTrue(pending.isCanSendMessage(), "TC-UNIT-MSG-03 bước 1: phía gửi phải tiếp tục gửi được");
        assertFalse(pending.isCanRespondToMessageRequest(), "TC-UNIT-MSG-03 bước 1: phía gửi không tự trả lời yêu cầu");
        verify(conversations).saveAndFlush(argThat(thread ->
                thread.getRequester().equals(sender) && thread.getRequestRecipient().equals(recipient)));

        // Bước 2: hội thoại legacy (mặc định ACCEPTED) -> giữ ACCEPTED, không truy vấn quyền canMessage
        clearInvocations(conversations, friendships);
        Conversation legacy = new Conversation();
        legacy.setConversationId(7L);
        legacy.setUserLow(sender);
        legacy.setUserHigh(recipient);
        doReturn(Optional.of(legacy)).when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);

        ConversationSummaryResponse legacyResponse = service.openDirect(2, "sender");

        assertEquals(ConversationStatus.ACCEPTED, legacyResponse.getStatus(), "TC-UNIT-MSG-03 bước 2");
        assertTrue(legacyResponse.isCanSendMessage(), "TC-UNIT-MSG-03 bước 2");
        verify(friendships, never()).canMessage(1, 2);

        // Bước 3: phía gửi reopened hội thoại DECLINED khi đã là bạn bè -> chấp nhận ngay và phát sự kiện
        clearInvocations(conversations, friendships, events);
        Conversation friendReopen = declinedThread(31L, LocalDateTime.now().minusMinutes(1));
        doReturn(Optional.of(friendReopen)).when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);
        doReturn(true).when(friendships).areAcceptedFriends(1, 2);

        ConversationSummaryResponse reopened = service.openDirect(2, "sender");

        assertEquals(ConversationStatus.ACCEPTED, reopened.getStatus(), "TC-UNIT-MSG-03 bước 3");
        assertTrue(reopened.isCanSendMessage(), "TC-UNIT-MSG-03 bước 3");
        assertNull(reopened.getRequestAvailableAt(), "TC-UNIT-MSG-03 bước 3: đã chấp nhận nên không còn mốc chờ");
        assertNull(friendReopen.getRequester(), "TC-UNIT-MSG-03 bước 3");
        verify(events).publishEvent(any(Object.class));

        // Bước 4: phía từng bị từ chối reopened theo chiều ngược lại -> cũng chấp nhận tức thì
        clearInvocations(conversations, friendships, events);
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(friendships.canContinueConversation(2, 1)).thenReturn(true);
        when(friendships.areAcceptedFriends(2, 1)).thenReturn(true);
        Conversation otherSide = declinedThread(32L, LocalDateTime.now().minusMinutes(1));
        doReturn(Optional.of(otherSide)).when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);

        ConversationSummaryResponse recipientReopened = service.openDirect(1, "recipient");

        assertEquals(ConversationStatus.ACCEPTED, recipientReopened.getStatus(), "TC-UNIT-MSG-03 bước 4");
        assertTrue(recipientReopened.isCanSendMessage(), "TC-UNIT-MSG-03 bước 4");
        assertNull(recipientReopened.getRequestAvailableAt(), "TC-UNIT-MSG-03 bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-MSG-04: openDirect — Hành vi: người lạ quay lại sau đủ 24h từ lúc bị từ chối → mở lại PENDING gửi được; chưa đủ 24h → vẫn DECLINED và chặn gửi; quan hệ bị chặn → 404 không chạm kho hội thoại")
    void openDirectEnforcesDeclinedRetryWindowAndBlockGuard() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        lockBothParticipants();
        when(friendships.canContinueConversation(1, 2)).thenReturn(true);
        when(friendships.areAcceptedFriends(1, 2)).thenReturn(false);

        // Bước 1: đã qua 24h -> hội thoại trở lại PENDING với requester là người mở lại
        doReturn(Optional.of(declinedThread(20L, LocalDateTime.now().minusDays(1).minusSeconds(1))))
                .when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);

        ConversationSummaryResponse retried = service.openDirect(2, "sender");

        assertEquals(ConversationStatus.PENDING, retried.getStatus(), "TC-UNIT-MSG-04 bước 1");
        assertTrue(retried.isCanSendMessage(), "TC-UNIT-MSG-04 bước 1");
        assertNull(retried.getRequestAvailableAt(), "TC-UNIT-MSG-04 bước 1: đã mở lại nên không còn mốc chờ");

        // Bước 2: chưa đủ 24h -> giữ DECLINED, không cho gửi, không phát sự kiện
        clearInvocations(conversations);
        doReturn(Optional.of(declinedThread(20L, LocalDateTime.now().minusHours(23))))
                .when(conversations).findByUserLow_UserIdAndUserHigh_UserId(1, 2);

        ConversationSummaryResponse blockedByWindow = service.openDirect(2, "sender");

        assertEquals(ConversationStatus.DECLINED, blockedByWindow.getStatus(), "TC-UNIT-MSG-04 bước 2");
        assertFalse(blockedByWindow.isCanSendMessage(), "TC-UNIT-MSG-04 bước 2");
        verifyNoInteractions(events);

        // Bước 3: quan hệ bị chặn (canContinue = false) -> 404 trước mọi truy vấn hội thoại
        clearInvocations(conversations, events);
        doReturn(false).when(friendships).canContinueConversation(1, 2);

        assertThrows(ResourceNotFoundException.class, () -> service.openDirect(2, "sender"),
                "TC-UNIT-MSG-04 bước 3");
        verifyNoInteractions(conversations, events);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-05: send — Hành vi: hội thoại PENDING → phía nhận chưa chấp nhận bị 403; phía gửi vẫn gửi được nhưng tin lưu dạng ẩn và không phát cho người kia")
    void sendHonoursPendingRequestVisibilityRules() {
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        lockBothParticipants();

        // Bước 1: người nhận trả lời yêu cầu đang ẩn vì chế độ chỉ bạn bè -> 403, không ghi, không phát
        Conversation hiddenRequest = conversation(19L, ConversationStatus.PENDING, 0L);
        hiddenRequest.setRequester(sender);
        threadFound(hiddenRequest);
        when(messages.findBySender_UserIdAndClientMessageId(eq(2), any())).thenReturn(Optional.empty());

        assertThrows(ForbiddenException.class,
                () -> service.send(19L, request("Trả lời khi chưa chấp nhận"), "recipient"),
                "TC-UNIT-MSG-05 bước 1");
        verify(messages, never()).saveAndFlush(any());
        verify(events, never()).publishEvent(any(Object.class));

        // Bước 2: phía gửi gửi thêm khi người nhận chỉ nhận tin bạn bè -> tin lưu recipientVisible=false, không phát cho người nhận
        clearInvocations(messages, events);
        when(friendships.canContinueConversation(1, 2)).thenReturn(true);
        when(friendships.canMessage(1, 2)).thenReturn(false);
        when(rateLimiter.allow(1)).thenReturn(true);
        when(messages.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Conversation pendingRequest = conversation(21L, ConversationStatus.PENDING, 1L);
        pendingRequest.setRequester(sender);
        pendingRequest.setRequestCreatedAt(LocalDateTime.now().minusMinutes(1));
        pendingRequest.setLastMessageAt(LocalDateTime.now());
        threadFound(pendingRequest);
        when(messages.findBySender_UserIdAndClientMessageId(eq(1), any())).thenReturn(Optional.empty());

        service.send(21L, request("Tin nhắn thứ hai trước khi được chấp nhận"), "sender");

        verify(messages).saveAndFlush(argThat(message -> Boolean.FALSE.equals(message.getRecipientVisible())));
        verify(events).publishEvent(argThat((Object event) -> event instanceof CommittedChatEvent committed
                && !committed.deliverToSecondUser()));
        assertEquals(2L, pendingRequest.getLastMessageSequence(), "TC-UNIT-MSG-05 bước 2");

        // Bước 3: người nhận không thể "trả lời là tự chấp nhận" -> 403 và hội thoại vẫn PENDING
        clearInvocations(messages, events);
        Conversation awaitingDecision = conversation(22L, ConversationStatus.PENDING, 2L);
        awaitingDecision.setRequester(sender);
        threadFound(awaitingDecision);

        assertThrows(ForbiddenException.class,
                () -> service.send(22L, request("Trả lời và chuyển vào hộp thư chính"), "recipient"),
                "TC-UNIT-MSG-05 bước 3");
        assertEquals(ConversationStatus.PENDING, awaitingDecision.getStatus(), "TC-UNIT-MSG-05 bước 3");
        verify(messages, never()).saveAndFlush(any());
        verify(events, never()).publishEvent(any(CommittedChatEvent.class));
    }

    @Test
    @DisplayName("TC-UNIT-MSG-06: send — Hành vi: hội thoại ACCEPTED sau hủy kết bạn vẫn gửi và hiển thị; clientMessageId lặp lại trả tin cũ không ghi thêm; hai bên thành bạn bè thì người từng từ chối gửi được ngay")
    void sendKeepsAcceptedThreadsIdempotentAndReopensAfterFriendship() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        lockBothParticipants();
        when(friendships.canContinueConversation(1, 2)).thenReturn(true);

        // Bước 1: hội thoại ACCEPTED sau khi hủy kết bạn -> vẫn gửi, tin hiện với người nhận, không ghi lại hội thoại
        when(rateLimiter.allow(1)).thenReturn(true);
        when(messages.findBySender_UserIdAndClientMessageId(eq(1), any())).thenReturn(Optional.empty());
        when(messages.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Conversation accepted = conversation(23L, ConversationStatus.ACCEPTED, 4L);
        threadFound(accepted);

        service.send(23L, request("Tin nhắn sau khi hủy kết bạn"), "sender");

        assertEquals(ConversationStatus.ACCEPTED, accepted.getStatus(), "TC-UNIT-MSG-06 bước 1");
        assertNull(accepted.getRequester(), "TC-UNIT-MSG-06 bước 1");
        assertNull(accepted.getRequestRecipient(), "TC-UNIT-MSG-06 bước 1");
        verify(messages).saveAndFlush(argThat(message -> Boolean.TRUE.equals(message.getRecipientVisible())));
        verify(friendships, never()).canMessage(1, 2);
        verify(conversations, never()).saveAndFlush(any());

        // Bước 2: thử lại cùng clientMessageId -> trả đúng tin đã lưu, không ghi, không khóa dòng, không phát sự kiện
        clearInvocations(messages, conversations, rateLimiter, events, friendships);
        Conversation retryThread = conversation(30L, ConversationStatus.ACCEPTED, 5L);
        Message existing = new Message();
        existing.setMessageId(50L);
        existing.setConversation(retryThread);
        existing.setSender(sender);
        existing.setSequenceNumber(3L);
        existing.setContent("Already stored");
        String duplicatedClientId = UUID.randomUUID().toString();
        existing.setClientMessageId(duplicatedClientId);
        doReturn(Optional.of(existing)).when(messages)
                .findBySender_UserIdAndClientMessageId(1, duplicatedClientId);

        MessageResponse replayed = service.send(30L, requestWithId(duplicatedClientId, "Already stored"), "sender");

        assertEquals(50L, replayed.getMessageId(), "TC-UNIT-MSG-06 bước 2");
        verify(messages, never()).saveAndFlush(any());
        verifyNoInteractions(conversations, rateLimiter, events);

        // Bước 3: người từng từ chối nay đã là bạn bè -> gửi ngay, hội thoại tự ACCEPTED, không ẩn lại tin cũ
        clearInvocations(messages, conversations, rateLimiter, events, friendships);
        Conversation becameFriends = conversation(30L, ConversationStatus.DECLINED, 5L);
        becameFriends.setRequester(sender);
        becameFriends.setRequestDeclinedAt(LocalDateTime.now().minusMinutes(1));
        threadFound(becameFriends);
        when(friendships.areAcceptedFriends(2, 1)).thenReturn(true);
        when(friendships.canContinueConversation(2, 1)).thenReturn(true);
        when(rateLimiter.allow(2)).thenReturn(true);
        doReturn(Optional.empty()).when(messages).findBySender_UserIdAndClientMessageId(eq(2), any());
        when(messages.saveAndFlush(any())).thenAnswer(invocation -> {
            Message saved = invocation.getArgument(0);
            saved.setMessageId(100L);
            return saved;
        });

        MessageResponse afterFriendship = service.send(30L, request("Now we are friends"), "recipient");

        assertEquals("ACCEPTED", afterFriendship.getConversationStatus(), "TC-UNIT-MSG-06 bước 3");
        assertEquals(6L, afterFriendship.getSequenceNumber(), "TC-UNIT-MSG-06 bước 3");
        verify(messages, never()).hideRequestMessagesFromRecipient(anyLong(), anyInt());
    }

    @Test
    @DisplayName("TC-UNIT-MSG-07: markRead — Hành vi: người nhận chưa chấp nhận yêu cầu → 403; cursor trỏ tin vô hình → 400; cursor lùi so với vị trí đã lưu → giữ nguyên, không ghi và không phát")
    void markReadGuardsPendingRequestInvisibleAndBackwardCursors() {
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(friendships.canContinueConversation(2, 1)).thenReturn(true);

        // Bước 1: hội thoại PENDING mà người nhận chưa chấp nhận -> chặn đánh dấu đã đọc, không ghi con trỏ
        Conversation pending = conversation(27L, ConversationStatus.PENDING, 2L);
        pending.setRequester(sender);
        doReturn(Optional.of(pending)).when(conversations).findByIdForUpdate(27L);

        assertThrows(ForbiddenException.class, () -> service.markRead(27L, 2L, "recipient"),
                "TC-UNIT-MSG-07 bước 1");
        verify(readStates, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));

        // Bước 2: cursor trỏ sequence không hiển thị với người xem -> 400, không ghi, không phát
        clearInvocations(messages, readStates, events);
        Conversation accepted = conversation(30L, ConversationStatus.ACCEPTED, 5L);
        doReturn(Optional.of(accepted)).when(conversations).findByIdForUpdate(30L);
        when(messages.existsVisibleSequence(30L, 5L, 2)).thenReturn(false);

        assertThrows(BadRequestException.class, () -> service.markRead(30L, 5L, "recipient"),
                "TC-UNIT-MSG-07 bước 2");
        verify(readStates, never()).save(any());
        verifyNoInteractions(events);

        // Bước 3: cập nhật đọc trễ hơn gửi đến trước -> con trỏ không lùi, không ghi và không phát lại
        clearInvocations(messages, readStates, events);
        ConversationReadState state = new ConversationReadState(accepted, recipient);
        state.setLastReadSequence(4L);
        when(readStates.findForUpdate(30L, 2)).thenReturn(Optional.of(state));

        assertDoesNotThrow(() -> service.markRead(30L, 2L, "recipient"), "TC-UNIT-MSG-07 bước 3");
        assertEquals(4L, state.getLastReadSequence(), "TC-UNIT-MSG-07 bước 3: cursor phải giữ giá trị lớn hơn");
        verify(readStates, never()).save(any());
        verifyNoInteractions(messages, events);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-08: acceptMessageRequest — Hành vi: người nhận chấp nhận yêu cầu → chuyển ACCEPTED và đẩy con trỏ đã đọc tới tin chờ hợp lệ trong cùng giao dịch, phát hai sự kiện")
    void acceptMessageRequestAdvancesReadCursorAtomically() {
        Conversation pending = conversation(28L, ConversationStatus.PENDING, 4L);
        pending.setRequester(sender);
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        lockBothParticipants();
        when(conversations.findById(28L)).thenReturn(Optional.of(pending));
        when(conversations.findByIdForUpdate(28L)).thenReturn(Optional.of(pending));
        when(friendships.canContinueConversation(2, 1)).thenReturn(true);
        when(friendships.canMessage(1, 2)).thenReturn(true);
        when(messages.countVisibleMessages(28L, 2)).thenReturn(4L);
        when(messages.findLastVisibleRequestSequence(28L, 1)).thenReturn(4L);
        when(readStates.findForUpdate(28L, 2)).thenReturn(Optional.empty());
        when(readStates.saveAndFlush(any(ConversationReadState.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConversationSummaryResponse accepted = service.acceptMessageRequest(28L, "recipient");

        assertEquals(ConversationStatus.ACCEPTED, pending.getStatus(), "TC-UNIT-MSG-08 bước 1");
        assertEquals(ConversationStatus.ACCEPTED, accepted.getStatus(), "TC-UNIT-MSG-08 bước 1");
        verify(readStates).saveAndFlush(argThat(state ->
                state.getUser().equals(recipient) && state.getLastReadSequence().equals(4L)));
        verify(events, times(2)).publishEvent(any(CommittedChatEvent.class));
    }

    @Test
    @DisplayName("TC-UNIT-MSG-09: declineMessageRequest — Hành vi: người nhận từ chối yêu cầu → ẩn tin của người gửi khỏi hộp thư người nhận mà không xóa lịch sử, trạng thái DECLINED kèm mốc từ chối")
    void declineMessageRequestHidesHistoryWithoutDeleting() {
        Conversation pending = conversation(29L, ConversationStatus.PENDING, 1L);
        pending.setRequester(sender);
        when(conversations.findById(29L)).thenReturn(Optional.of(pending));
        when(conversations.findByIdForUpdate(29L)).thenReturn(Optional.of(pending));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        lockBothParticipants();
        when(friendships.canMessage(1, 2)).thenReturn(true);
        when(messages.countVisibleMessages(29L, 2)).thenReturn(1L);

        ConversationSummaryResponse declined = service.declineMessageRequest(29L, "recipient");

        assertEquals(ConversationStatus.DECLINED, pending.getStatus(), "TC-UNIT-MSG-09 bước 1");
        assertEquals(ConversationStatus.DECLINED, declined.getStatus(), "TC-UNIT-MSG-09 bước 1");
        assertNotNull(pending.getRequestDeclinedAt(), "TC-UNIT-MSG-09 bước 1: phải ghi mốc từ chối cho cửa sổ 24h");
        verify(messages).hideRequestMessagesFromRecipient(29L, 1);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-10: messages — Hành vi: hội thoại PENDING bị giới hạn quyền riêng tư → giữ lịch sử đã hiển thị và chỉ trả các dòng người xem được thấy")
    void messagesOnRestrictedPendingThreadReturnsOnlyVisibleRows() {
        Conversation pending = conversation(26L, ConversationStatus.PENDING, 5L);
        pending.setRequester(sender);
        Message oldVisible = new Message();
        oldVisible.setMessageId(100L);
        oldVisible.setConversation(pending);
        oldVisible.setSequenceNumber(2L);
        oldVisible.setSender(sender);
        oldVisible.setClientMessageId("old-visible");
        oldVisible.setContent("Lịch sử trước khi hủy kết bạn");
        oldVisible.setCreatedAt(LocalDateTime.now().minusDays(1));
        oldVisible.setRecipientVisible(true);
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(friendships.canContinueConversation(2, 1)).thenReturn(true);
        when(conversations.findById(26L)).thenReturn(Optional.of(pending));
        when(friendships.canMessage(1, 2)).thenReturn(false);
        when(messages.countVisibleMessages(26L, 2)).thenReturn(2L);
        when(readStates.findByConversation_ConversationIdAndUser_UserId(26L, 1)).thenReturn(Optional.empty());
        when(messages.findVisibleLatest(eq(26L), eq(2), any())).thenReturn(List.of(oldVisible));

        var page = service.messages(26L, null, null, 30, "recipient");

        assertEquals(1, page.getContent().size(), "TC-UNIT-MSG-10 bước 1");
        assertEquals("Lịch sử trước khi hủy kết bạn", page.getContent().getFirst().getContent(),
                "TC-UNIT-MSG-10 bước 1");
        assertFalse(page.isHasMore(), "TC-UNIT-MSG-10 bước 1");
    }
}
