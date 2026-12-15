package Travel_Planner.Travel_Planner.unit.messaging;

import Travel_Planner.Travel_Planner.dto.request.SendMessageRequest;
import Travel_Planner.Travel_Planner.dto.request.ShareBatchRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateItineraryRequest;
import Travel_Planner.Travel_Planner.dto.response.MessageResponse;
import Travel_Planner.Travel_Planner.dto.response.ShareBatchResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.ChatRateLimiter;
import Travel_Planner.Travel_Planner.service.CommittedChatEvent;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService;
import Travel_Planner.Travel_Planner.service.impl.ItineraryAccessGrantServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.ItineraryServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.MessagingServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import org.springframework.data.domain.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MessagingShareTest {

    @Mock private UserRepository userRepository;
    @Mock private ConversationRepository conversationRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private ConversationReadStateRepository conversationReadStateRepository;
    @Mock private FriendshipService friendshipService;
    @Mock private ChatRateLimiter chatRateLimiter;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ItineraryRepository itineraryRepository;
    @Mock private PostRepository postRepository;
    @Mock private PostMediaRepository postMediaRepository;
    @Mock private ItineraryAccessGrantService itineraryAccessGrantService;
    @Mock private ItineraryAccessGrantRepository itineraryAccessGrantRepository;
    @Mock private ItineraryCategoryRepository itineraryCategoryRepository;

    @Mock private RatingRepository ratingRepository;
    @Mock private ItineraryDayRepository itineraryDayRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private PlaceRepository placeRepository;
    @Mock private FavoriteRepository favoriteRepository;
    @Mock private SavedItineraryRepository savedItineraryRepository;
    @Mock private CommentRepository commentRepository;
    @Mock private ItineraryPlaceRepository itineraryPlaceRepository;

    private MessagingServiceImpl messagingService;
    private ItineraryAccessGrantServiceImpl accessGrantServiceImpl;
    private ItineraryServiceImpl itineraryService;

    private User owner;
    private User recipient1;
    private User recipient2;
    private User stranger;
    private Itinerary publicItinerary;
    private Itinerary privateItinerary;
    private Post publicPost;
    private Post privatePost;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();

        messagingService = new MessagingServiceImpl(
                userRepository,
                conversationRepository,
                messageRepository,
                conversationReadStateRepository,
                friendshipService,
                chatRateLimiter,
                eventPublisher,
                4000,
                itineraryRepository,
                postRepository,
                postMediaRepository,
                itineraryAccessGrantService,
                objectMapper
        );

        accessGrantServiceImpl = new ItineraryAccessGrantServiceImpl(
                itineraryAccessGrantRepository,
                itineraryRepository
        );

        itineraryService = new ItineraryServiceImpl(
                itineraryRepository,
                ratingRepository,
                itineraryDayRepository,
                activityRepository,
                userRepository,
                placeRepository,
                favoriteRepository,
                savedItineraryRepository,
                commentRepository,
                itineraryPlaceRepository,
                friendshipService,
                accessGrantServiceImpl,
                itineraryCategoryRepository
        );

        owner = User.builder()
                .userId(1)
                .username("owner")
                .handle("owner")
                .fullName("Owner User")
                .status(UserStatus.ACTIVE)
                .build();

        recipient1 = User.builder()
                .userId(2)
                .username("recipient1")
                .handle("recipient1")
                .fullName("Recipient One")
                .status(UserStatus.ACTIVE)
                .build();

        recipient2 = User.builder()
                .userId(3)
                .username("recipient2")
                .handle("recipient2")
                .fullName("Recipient Two")
                .status(UserStatus.ACTIVE)
                .build();

        stranger = User.builder()
                .userId(4)
                .username("stranger")
                .handle("stranger")
                .fullName("Stranger User")
                .status(UserStatus.ACTIVE)
                .build();

        publicItinerary = Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(100)
                .user(owner)
                .title("Public Da Lat Trip")
                .location("Da Lat")
                .totalDays(3)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .build();

        privateItinerary = Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(200)
                .user(owner)
                .title("Private Secret Trip")
                .location("Sa Pa")
                .totalDays(2)
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .build();

        publicPost = Post.builder()
                .postId(300L)
                .author(owner)
                .content("Exploring Da Lat coffee shops!")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();

        privatePost = Post.builder()
                .postId(400L)
                .author(owner)
                .content("My private diary entry")
                .visibility(PostVisibility.PRIVATE)
                .status(PostStatus.ACTIVE)
                .build();

        publicItinerary.getContentObject().setObjectId(1100L);
        privateItinerary.getContentObject().setObjectId(1200L);
        publicPost.getContentObject().setObjectId(1300L);
        privatePost.getContentObject().setObjectId(1400L);

        conversation = new Conversation();
        conversation.setConversationId(10L);
        conversation.setUserLow(owner);
        conversation.setUserHigh(recipient1);
        conversation.setStatus(ConversationStatus.ACCEPTED);
        conversation.setLastMessageSequence(5L);
    }

    // Public sharing references the source object; preview data is response-only.
    @Test
    @DisplayName("Case 1: Share PUBLIC itinerary -> success, existing content object reused")
    void sharePublicItinerary_success() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> {
            Message m = invocation.getArgument(0);
            m.setMessageId(101L);
            return m;
        });

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(2))
                .note("Check out this Da Lat trip!")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertNotNull(response);
        assertEquals(1, response.getSuccessCount());
        assertEquals(0, response.getFailedCount());
        assertEquals(1, response.getResults().size());
        assertTrue(response.getResults().get(0).isSuccess());
        assertEquals(6L, response.getResults().get(0).getSequenceNumber());

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).saveAndFlush(messageCaptor.capture());
        Message saved = messageCaptor.getValue();
        assertEquals(MessageType.SHARE, saved.getMessageType());
        assertEquals(ContentObjectType.ITINERARY, saved.getShareObject().getObjectType());
        assertSame(publicItinerary.getContentObject(), saved.getShareObject());
        assertEquals(1100L, saved.getShareObject().getObjectId());
        verify(itineraryAccessGrantService, never()).grantAccess(any(), any(), any());
    }

    // 2. Chia sẻ PRIVATE itinerary bởi chính chủ sở hữu -> thành công, Access Grant được tạo với status ACTIVE
    @Test
    @DisplayName("Case 2: Share PRIVATE itinerary by owner -> success and Access Grant created")
    void sharePrivateItinerary_byOwner_success_andGrantCreated() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> {
            Message m = invocation.getArgument(0);
            m.setMessageId(102L);
            return m;
        });

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(200L)
                .recipientUserIds(List.of(2))
                .note("Sharing my private plan with you")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        verify(itineraryAccessGrantService).grantAccess(eq(privateItinerary), any(User.class), any(User.class));
    }

    // 3. Chia sẻ Post hợp lệ -> thành công, tin nhắn chứa Post snapshot
    @Test
    @DisplayName("Case 3: Share valid Post -> success, snapshot in metadata")
    void shareValidPost_success() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> {
            Message m = invocation.getArgument(0);
            m.setMessageId(103L);
            return m;
        });

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(2))
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).saveAndFlush(captor.capture());
        Message saved = captor.getValue();
        assertEquals(ContentObjectType.POST, saved.getShareObject().getObjectType());
        assertSame(publicPost.getContentObject(), saved.getShareObject());
        assertEquals(1300L, saved.getShareObject().getObjectId());
    }

    // 4. Chia sẻ nội dung không tồn tại -> báo lỗi 404
    @Test
    @DisplayName("Case 4: Share non-existent content -> throws ResourceNotFoundException (404)")
    void shareNonExistentContent_throws404() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(999)).thenReturn(Optional.empty());

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(999L)
                .recipientUserIds(List.of(2))
                .build();

        assertThrows(ResourceNotFoundException.class, () -> messagingService.shareContent(request, "owner"));
    }

    // 5. Non-owner cố tình chia sẻ PRIVATE itinerary -> báo lỗi 403
    @Test
    @DisplayName("Case 5: Non-owner trying to share PRIVATE itinerary -> throws ForbiddenException (403)")
    void nonOwnerSharePrivateItinerary_throws403() {
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(chatRateLimiter.allow(recipient1.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(200L)
                .recipientUserIds(List.of(3))
                .build();

        assertThrows(ForbiddenException.class, () -> messagingService.shareContent(request, "recipient1"));
    }

    // 6. Người nhận bị chặn hoặc không nhận tin -> batch item báo lỗi mà không làm fail toàn bộ batch
    @Test
    @DisplayName("Case 6: Recipient blocked -> individual item reports error, batch still returns")
    void recipientBlocked_failsItemWithoutFailingBatch() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        when(userRepository.findById(4)).thenReturn(Optional.of(stranger));
        when(friendshipService.canContinueConversation(1, 4)).thenReturn(false);

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(4))
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(0, response.getSuccessCount());
        assertEquals(1, response.getFailedCount());
        assertFalse(response.getResults().get(0).isSuccess());
        assertEquals("Không thể gửi tin nhắn cho người dùng này", response.getResults().get(0).getErrorMessage());
    }

    // 7. Chia sẻ hàng loạt (batch) với danh sách người nhận hợp lệ và không hợp lệ hỗn hợp
    @Test
    @DisplayName("Case 7: Mixed recipients in batch (valid, blocked, self) -> partial success")
    void batchMixedRecipients_partialSuccess() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        // Recipient 1: Valid
        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        // Recipient 4: Blocked
        when(userRepository.findById(4)).thenReturn(Optional.of(stranger));
        when(friendshipService.canContinueConversation(1, 4)).thenReturn(false);

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(2, 1, 4)) // 2: success, 1: self, 4: blocked
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(3, response.getTotalRequested());
        assertEquals(1, response.getSuccessCount());
        assertEquals(2, response.getFailedCount());

        assertTrue(response.getResults().get(0).isSuccess());
        assertFalse(response.getResults().get(1).isSuccess());
        assertEquals("Không thể chia sẻ cho chính mình", response.getResults().get(1).getErrorMessage());
        assertFalse(response.getResults().get(2).isSuccess());
    }

    // 8. Chia sẻ hàng loạt vượt quá 10 người nhận -> validation lỗi 400
    @Test
    @DisplayName("Case 8: Batch exceeding 10 recipients -> throws BadRequestException (400)")
    void batchExceedingTenRecipients_throws400() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));

        List<Integer> elevenRecipients = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);
        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(elevenRecipients)
                .build();

        assertThrows(BadRequestException.class, () -> messagingService.shareContent(request, "owner"));
    }

    // 9. Thu hồi Access Grant qua DELETE /api/itineraries/{id}/access-grants/{granteeUserId} bởi owner
    @Test
    @DisplayName("Case 9: Revoke Access Grant by owner -> grant status becomes REVOKED")
    void revokeAccessGrant_byOwner_success() {
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));

        ItineraryAccessGrant grant = ItineraryAccessGrant.builder()
                .grantId(55L)
                .itinerary(privateItinerary)
                .grantee(recipient1)
                .grantedBy(owner)
                .status(GrantStatus.ACTIVE)
                .build();

        when(itineraryAccessGrantRepository.findByItinerary_ItineraryIdAndGrantee_UserId(200, 2))
                .thenReturn(Optional.of(grant));

        accessGrantServiceImpl.revokeAccess(200, 2, "owner");

        assertEquals(GrantStatus.REVOKED, grant.getStatus());
        assertNotNull(grant.getRevokedAt());
        verify(itineraryAccessGrantRepository).save(grant);
    }

    // 10. Đọc chi tiết của PRIVATE itinerary sau khi Access Grant bị REVOKED -> bị chặn 404
    @Test
    @DisplayName("Case 10: Read PRIVATE itinerary after grant REVOKED -> throws ResourceNotFoundException (404)")
    void readPrivateItineraryAfterGrantRevoked_throws404() {
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE))
                .thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () ->
                itineraryService.getItineraryDetail(200, "recipient1"));
    }

    // 11. Clone PRIVATE itinerary khi Access Grant còn ACTIVE -> thành công
    @Test
    @DisplayName("Case 11: Clone PRIVATE itinerary when grant ACTIVE -> success")
    void clonePrivateItinerary_whenGrantActive_success() {
        when(itineraryCategoryRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(
                ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build()));
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE))
                .thenReturn(true);
        when(itineraryRepository.incrementReuseCount(200)).thenReturn(1);
        when(itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(200))
                .thenReturn(Collections.emptyList());

        Itinerary cloned = Itinerary.builder()
                .category(Travel_Planner.Travel_Planner.model.ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(999)
                .user(recipient1)
                .title("Private Secret Trip (Bản sao)")
                .location("Sa Pa")
                .totalDays(2)
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .build();

        when(itineraryRepository.save(any(Itinerary.class))).thenReturn(cloned);
        when(itineraryRepository.findById(999)).thenReturn(Optional.of(cloned));
        when(itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(999))
                .thenReturn(Collections.emptyList());

        var result = itineraryService.cloneItinerary(200, "recipient1");
        assertNotNull(result);
        assertEquals("Private Secret Trip (Bản sao)", result.getTitle());
    }

    // 12. Clone PRIVATE itinerary sau khi Access Grant bị REVOKED -> bị chặn 403
    @Test
    @DisplayName("Case 12: Clone PRIVATE itinerary after grant REVOKED -> throws ForbiddenException (403)")
    void clonePrivateItinerary_whenGrantRevoked_throws403() {
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE))
                .thenReturn(false);

        assertThrows(ForbiddenException.class, () ->
                itineraryService.cloneItinerary(200, "recipient1"));
    }

    // 13. Người được cấp grant (non-owner) cố tình sửa hoặc xóa itinerary -> bị chặn 403
    @Test
    @DisplayName("Case 13: Non-owner with grant attempting update -> throws ForbiddenException (403, read-only)")
    void nonOwnerWithGrant_updateOrDeleteItinerary_throws403() {
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));

        UpdateItineraryRequest updateReq = UpdateItineraryRequest.builder()
                .title("Hacked Title")
                .build();

        assertThrows(ForbiddenException.class, () ->
                itineraryService.updateItinerary(200, updateReq, "recipient1"));
    }

    // 14. Tin nhắn TEXT cũ và mới vẫn hoạt động bình thường, không bị ảnh hưởng bởi các trường SHARE
    @Test
    @DisplayName("Case 14: Normal TEXT message sent and response mapped correctly with messageType=TEXT")
    void legacyTextMessage_sentAndReadNormally() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(chatRateLimiter.allow(1)).thenReturn(true);

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setMessageId(888L);
            return m;
        });

        SendMessageRequest sendReq = new SendMessageRequest();
        sendReq.setClientMessageId(UUID.randomUUID().toString());
        sendReq.setContent("Hello friend");

        MessageResponse response = messagingService.send(10L, sendReq, "owner");

        assertNotNull(response);
        assertEquals("TEXT", response.getMessageType());
        assertNull(response.getShareTargetType());
        assertNull(response.getShareTargetId());
        assertNull(response.getShareMetadata());
        assertEquals("Hello friend", response.getContent());
    }

    // 15. Realtime event (STOMP WebSocket / CommittedChatEvent) được publish đúng payload và đúng người nhận
    @Test
    @DisplayName("Case 15: Realtime event published to ApplicationEventPublisher for STOMP relay")
    void realtimeEventPublished_withCorrectPayload() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(2))
                .build();

        messagingService.shareContent(request, "owner");

        ArgumentCaptor<CommittedChatEvent> eventCaptor = ArgumentCaptor.forClass(CommittedChatEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());

        CommittedChatEvent event = eventCaptor.getValue();
        assertEquals("owner", event.firstUsername());
        assertEquals("recipient1", event.secondUsername());
        assertNotNull(event.payload());
        assertEquals("MESSAGE_CREATED", event.payload().getType());
        assertEquals(10L, event.payload().getConversationId());
    }

    // 16. Sequence number tăng đơn điệu, conversation lastMessage được cập nhật
    @Test
    @DisplayName("Case 16: Monotonic sequence numbers and conversation lastMessage updated")
    void monotonicSequenceNumbers_andUnreadTracking() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(5L, conversation.getLastMessageSequence());

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(2))
                .build();

        messagingService.shareContent(request, "owner");

        assertEquals(6L, conversation.getLastMessageSequence());
        assertNotNull(conversation.getLastMessage());
        assertNotNull(conversation.getLastMessageAt());
    }

    // 17. Reactivating a revoked grant: cấp grant không tạo bản ghi trùng lặp (idempotent reactivate)
    @Test
    @DisplayName("Reactivating a revoked grant reuses the existing relationship")
    void revokedGrantReactivationReusesExistingRelationship() {
        ItineraryAccessGrant existingRevokedGrant = ItineraryAccessGrant.builder()
                .grantId(77L)
                .itinerary(privateItinerary)
                .grantee(recipient1)
                .grantedBy(owner)
                .status(GrantStatus.REVOKED)
                .revokedAt(LocalDateTime.now().minusDays(1))
                .build();

        when(itineraryAccessGrantRepository.findByItinerary_ItineraryIdAndGrantee_UserId(200, 2))
                .thenReturn(Optional.of(existingRevokedGrant));
        when(itineraryAccessGrantRepository.save(existingRevokedGrant)).thenReturn(existingRevokedGrant);

        ItineraryAccessGrant result = accessGrantServiceImpl.grantAccess(privateItinerary, recipient1, owner);

        assertEquals(GrantStatus.ACTIVE, result.getStatus());
        assertNull(result.getRevokedAt());
        verify(itineraryAccessGrantRepository, times(1)).save(existingRevokedGrant);
    }

    // 18. Post bị xóa hoặc ẩn -> share post báo lỗi 404
    @Test
    @DisplayName("Case 18: Share deleted or hidden post -> throws ResourceNotFoundException (404)")
    void shareDeletedOrHiddenPost_throwsError() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);

        Post hiddenPost = Post.builder()
                .postId(500L)
                .author(owner)
                .content("Hidden post")
                .status(PostStatus.HIDDEN)
                .build();

        when(postRepository.findById(500L)).thenReturn(Optional.of(hiddenPost));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(500L)
                .recipientUserIds(List.of(2))
                .build();

        assertThrows(ResourceNotFoundException.class, () -> messagingService.shareContent(request, "owner"));
    }

    // 19. Chia sẻ thành công cho 1 người -> tăng shareCount đúng 1
    @Test
    @DisplayName("Case 19: Share post to 1 recipient successfully -> increments shareCount by 1")
    void sharePostToOneRecipient_incrementsShareCountByOne() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(2))
                .shareBatchId("batch-single")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        verify(postRepository, times(1)).incrementShareCount(300L, 1);
    }

    // 20. Chia sẻ cho nhiều người cùng lúc -> chỉ tăng shareCount đúng 1 (không phụ thuộc số người nhận)
    @Test
    @DisplayName("Case 20: Share post to multiple recipients at once -> increments shareCount by only 1")
    void sharePostToMultipleRecipients_incrementsShareCountByOnlyOne() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(userRepository.findById(3)).thenReturn(Optional.of(recipient2));
        when(friendshipService.canContinueConversation(eq(1), anyInt())).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(anyInt())).thenAnswer(i -> {
            int id = i.getArgument(0);
            if (id == 1) return Optional.of(owner);
            if (id == 2) return Optional.of(recipient1);
            if (id == 3) return Optional.of(recipient2);
            return Optional.empty();
        });

        Conversation conv2 = new Conversation();
        conv2.setConversationId(20L);
        conv2.setUserLow(owner);
        conv2.setUserHigh(recipient2);
        conv2.setStatus(ConversationStatus.ACCEPTED);
        conv2.setLastMessageSequence(0L);

        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.of(conv2));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(conv2));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(2, 3))
                .shareBatchId("batch-multi")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(2, response.getSuccessCount());
        // Crucial requirement: only increments by 1 even though 2 recipients received
        verify(postRepository, times(1)).incrementShareCount(300L, 1);
    }

    // 21. Chia sẻ thành công 1 phần -> vẫn tính 1 lượt chia sẻ
    @Test
    @DisplayName("Case 21: Partial success share (1 success, 1 self failure) -> increments shareCount by 1")
    void sharePostPartialSuccess_incrementsShareCountByOne() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Recipient 1 is valid, recipient 1 is self (fails)
        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(2, 1))
                .shareBatchId("batch-partial")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        assertEquals(1, response.getFailedCount());
        verify(postRepository, times(1)).incrementShareCount(300L, 1);
    }

    // 22. Toàn bộ người nhận thất bại -> không tăng shareCount
    @Test
    @DisplayName("Case 22: All recipients fail -> never increments shareCount")
    void sharePostAllRecipientsFail_neverIncrementsShareCount() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        // Self recipient fails
        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(1))
                .shareBatchId("batch-fail")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(0, response.getSuccessCount());
        assertEquals(1, response.getFailedCount());
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());
    }

    // 23. Retry sau partial success -> không tính trùng
    @Test
    @DisplayName("Case 23: Retry after partial success with same shareBatchId -> does NOT double count")
    void retryAfterPartialSuccess_doesNotDoubleCount() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Mock that batch-retry was already delivered and counted in a previous attempt
        when(messageRepository.existsByShareBatchIdAndShareObject_ObjectId(
                "batch-retry", 1300L)).thenReturn(true);

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.POST)
                .targetId(300L)
                .recipientUserIds(List.of(2))
                .shareBatchId("batch-retry")
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        // Verify post shareCount is NOT incremented again on retry!
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());
    }

    // 24. Chia sẻ ITINERARY -> không ảnh hưởng đến shareCount của Post
    @Test
    @DisplayName("Case 24: Share ITINERARY -> never touches post shareCount")
    void shareItinerary_neverTouchesPostShareCount() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(owner.getUserId())).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));

        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));

        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShareBatchRequest request = ShareBatchRequest.builder()
                .targetType(ShareTargetType.ITINERARY)
                .targetId(100L)
                .recipientUserIds(List.of(2))
                .build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());
    }
    @Test
    void retryingSameShareBatchForSameRecipientReusesMessageWithoutSendingAgain() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        Message existing = new Message();
        existing.setMessageId(88L);
        existing.setSequenceNumber(5L);
        when(messageRepository.findFirstByConversation_ConversationIdAndSender_UserIdAndShareBatchIdAndShareObject_ObjectId(
                10L, 1, "same-batch", 1100L)).thenReturn(Optional.of(existing));
        ShareBatchRequest request = ShareBatchRequest.builder().targetType(ShareTargetType.ITINERARY)
                .targetId(100L).recipientUserIds(List.of(2)).shareBatchId("same-batch").build();

        ShareBatchResponse response = messagingService.shareContent(request, "owner");

        assertEquals(1, response.getSuccessCount());
        assertEquals(88L, response.getResults().getFirst().getMessageId());
        assertEquals(5L, conversation.getLastMessageSequence());
        verify(messageRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher, itineraryAccessGrantService);
    }


    private Message textMessage(long sequence) {
        Message message=new Message();message.setMessageId(sequence);message.setSequenceNumber(sequence);message.setConversation(conversation);
        message.setSender(recipient1);message.setClientMessageId("client-"+sequence);message.setContent("message-"+sequence);message.setCreatedAt(LocalDateTime.of(2026,1,1,8,0));return message;
    }

    @Test
    void grantValidationRejectsDeletedSelfAndMissingParticipantsBeforeWriting() {
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(null, recipient1, owner));
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, null, owner));
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, owner, owner));
        publicItinerary.setStatus(ItineraryStatus.DELETED);
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, recipient1, owner));
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.revokeAccess(null, 2, "owner"));
        verifyNoInteractions(itineraryAccessGrantRepository);
    }

    @Test
    void activeGrantLookupFailsClosedOnMissingIdsAndUsesOnlyActiveRelationship() {
        assertFalse(accessGrantServiceImpl.hasActiveGrant(null, 2));
        assertFalse(accessGrantServiceImpl.hasActiveGrant(100, null));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(100, 2, GrantStatus.ACTIVE))
                .thenReturn(true);
        assertTrue(accessGrantServiceImpl.hasActiveGrant(100, 2));
        assertFalse(accessGrantServiceImpl.hasActiveGrant(100, 3));
    }

    @Test
    void requestBadgesAndInboxUnreadUseIndependentVisibilityQueries() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.countVisibleMessageRequests(1, ConversationStatus.PENDING, 0L, InboundMessagePolicy.EVERYONE))
                .thenReturn(4L);
        when(messageRepository.countUnreadMessageRequests(1, ConversationStatus.PENDING, InboundMessagePolicy.EVERYONE)).thenReturn(2L);
        when(messageRepository.countTotalUnread(1, ConversationStatus.ACCEPTED)).thenReturn(7L);
        assertEquals(4, messagingService.pendingMessageRequestCount("owner"));
        assertEquals(2, messagingService.unreadMessageRequestCount("owner"));
        assertEquals(7, messagingService.totalUnread("owner"));
    }

    @Test
    void sharedPostPreviewLoadsVisibleContentAndMediaInBatchWithoutExposingUnavailablePost() throws Exception {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        Message message = textMessage(1);
        message.setMessageType(MessageType.SHARE);
        message.setShareObject(publicPost.getContentObject());
        publicPost.setContent("x".repeat(110));
        owner.setFullName(" ");
        var asset = MediaAsset.builder().secureUrl("https://cdn.example.test/cover.png").build();
        when(messageRepository.findVisibleLatest(eq(10L), eq(1), any())).thenReturn(List.of(message));
        when(postRepository.findSharedPostsVisibleTo(anyCollection(), eq(1))).thenReturn(List.of(publicPost));
        when(postMediaRepository.findByPostIdsWithAsset(List.of(publicPost.getPostId())))
                .thenReturn(List.of(PostMedia.builder().post(publicPost).mediaAsset(asset).build()));
        var response = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        var metadata = new ObjectMapper().readTree(response.getShareMetadata());
        assertEquals("POST", response.getShareTargetType());
        assertEquals(publicPost.getPostId(), response.getShareTargetId());
        assertEquals("owner", metadata.path("authorName").asText());
        assertEquals("x".repeat(100) + "...", metadata.path("subtitle").asText());
        assertEquals(asset.getSecureUrl(), metadata.path("coverImage").asText());
        // The visible-content query is the authority; an existing message cannot bypass deletion/privacy.
        when(postRepository.findSharedPostsVisibleTo(anyCollection(), eq(1))).thenReturn(List.of());
        var unavailable = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        assertNull(unavailable.getShareTargetId());
        assertEquals("UNAVAILABLE", new ObjectMapper().readTree(unavailable.getShareMetadata()).path("status").asText());
    }

    @Test
    void sharedItineraryPreviewUsesCurrentVisibilityQueryAndFallsBackToDayCount() throws Exception {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        Message message = textMessage(1);
        message.setMessageType(MessageType.SHARE);
        message.setShareObject(publicItinerary.getContentObject());
        publicItinerary.setLocation(null);
        when(messageRepository.findVisibleLatest(eq(10L), eq(1), any())).thenReturn(List.of(message));
        when(itineraryRepository.findSharedItinerariesVisibleTo(anyCollection(), eq(1))).thenReturn(List.of(publicItinerary));
        var response = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        var metadata = new ObjectMapper().readTree(response.getShareMetadata());
        assertEquals("ITINERARY", response.getShareTargetType());
        assertEquals(100L, response.getShareTargetId());
        assertEquals("Public Da Lat Trip", metadata.path("title").asText());
        assertTrue(metadata.path("subtitle").asText().contains("3"));
        verifyNoInteractions(postRepository, postMediaRepository);
    }
    @Test void inboxBatchesLatestMessagesUnreadCountsAndPermissionsWithoutMixingRequestBadges() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findInboxForUser(eq(1),eq(ConversationStatus.ACCEPTED),eq(ConversationStatus.PENDING),any()))
                .thenAnswer(i->new PageImpl<>(List.of(conversation),i.getArgument(3),1));
        when(messageRepository.findLatestVisibleForUser(List.of(10L),1)).thenReturn(List.of(textMessage(5)));
        when(messageRepository.countUnreadByConversation(1,List.of(10L),ConversationStatus.ACCEPTED))
                .thenReturn(Collections.singletonList(new Object[]{10L,3L}));
        when(friendshipService.canContinueConversationForPeers(1,List.of(2))).thenReturn(Map.of(2,true));
        var result=messagingService.conversations(0,100,"owner");var summary=result.getContent().getFirst();
        assertEquals(50,result.getPageSize());assertEquals(3,summary.getUnreadCount());assertTrue(summary.isCanSendMessage());
        assertEquals("message-5",summary.getLastMessage().getContent());assertEquals(2,summary.getPeer().getUserId());
        verify(messageRepository,never()).countUnreadMessageRequests(any(),any(),any());
    }
    @Test void incomingMessageRequestsNeverEnableSendAndExposeOnlyVisibleLatestMessage() {
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        conversation.setStatus(ConversationStatus.PENDING);conversation.setRequester(owner);
        when(conversationRepository.findVisibleMessageRequests(eq(2),eq(ConversationStatus.PENDING),eq(0L),eq(InboundMessagePolicy.EVERYONE),any()))
                .thenAnswer(i->new PageImpl<>(List.of(conversation),i.getArgument(4),1));
        var latest=textMessage(5);latest.setSender(owner);
        when(messageRepository.findLatestVisibleForUser(List.of(10L),2)).thenReturn(List.of(latest));
        when(friendshipService.canMessage(1,2)).thenReturn(true);
        var result=messagingService.messageRequests(0,100,"recipient1");var summary=result.getContent().getFirst();
        assertEquals(50,result.getPageSize());assertFalse(summary.isCanSendMessage());assertTrue(summary.isCanRespondToMessageRequest());
        assertEquals(0,summary.getUnreadCount());assertEquals(ConversationStatus.PENDING,summary.getStatus());
    }
    @ParameterizedTest @CsvSource({"-1,10","0,0"})
    void invalidInboxAndRequestPaginationNeverQueriesMessages(int page,int size) {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        assertThrows(BadRequestException.class,()->messagingService.conversations(page,size,"owner"));
        assertThrows(BadRequestException.class,()->messagingService.messageRequests(page,size,"owner"));
        verifyNoInteractions(conversationRepository,messageRepository);
    }
    @Test void emptyInboxAndRequestPagesSkipBatchMessageAndPermissionQueries() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findInboxForUser(any(),any(),any(),any())).thenAnswer(i->Page.empty(i.getArgument(3)));
        when(conversationRepository.findVisibleMessageRequests(any(),any(),any(),any(),any())).thenAnswer(i->Page.empty(i.getArgument(4)));
        assertTrue(messagingService.conversations(0,10,"owner").getContent().isEmpty());
        assertTrue(messagingService.messageRequests(0,10,"owner").getContent().isEmpty());verifyNoInteractions(messageRepository,friendshipService);
    }
    @Test void forwardAndBackwardMessagePagesTrimSentinelAndKeepAscendingResponses() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1,2)).thenReturn(true);
        when(messageRepository.findVisibleAfter(eq(10L),eq(1),eq(1L),any())).thenReturn(List.of(textMessage(2),textMessage(3),textMessage(4)));
        var forward=messagingService.messages(10L,null,1L,2,"owner");
        assertTrue(forward.isHasMore());assertEquals(List.of(2L,3L),forward.getContent().stream().map(MessageResponse::getSequenceNumber).toList());
        assertEquals(2L,forward.getNextBeforeSequence());assertEquals(3L,forward.getLastSequence());
        when(messageRepository.findVisibleBefore(eq(10L),eq(1),eq(5L),any())).thenReturn(new ArrayList<>(List.of(textMessage(4),textMessage(3),textMessage(2))));
        var backward=messagingService.messages(10L,5L,null,2,"owner");
        assertEquals(List.of(3L,4L),backward.getContent().stream().map(MessageResponse::getSequenceNumber).toList());assertTrue(backward.isHasMore());
    }
    @Test void markReadPersistsVisibleCursorAndPublishesOnceButRejectsInvisibleSequence() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1,2)).thenReturn(true);
        assertThrows(BadRequestException.class,()->messagingService.markRead(10L,6L,"owner"));
        assertThrows(BadRequestException.class,()->messagingService.markRead(10L,3L,"owner"));
        verifyNoInteractions(eventPublisher);when(messageRepository.existsVisibleSequence(10L,3L,1)).thenReturn(true);
        messagingService.markRead(10L,3L,"owner");
        var capture=ArgumentCaptor.forClass(ConversationReadState.class);verify(conversationReadStateRepository).save(capture.capture());
        assertEquals(3L,capture.getValue().getLastReadSequence());assertNotNull(capture.getValue().getLastReadAt());
        verify(eventPublisher).publishEvent(any(CommittedChatEvent.class));
        when(conversationReadStateRepository.findForUpdate(10L,1)).thenReturn(Optional.of(capture.getValue()));
        messagingService.markRead(10L,3L,"owner");messagingService.markRead(10L,2L,"owner");
        verify(conversationReadStateRepository,times(1)).save(any());verify(eventPublisher,times(1)).publishEvent(any(CommittedChatEvent.class));
    }
    @Test void eventViewerCannotSeeSenderOnlyMessageOrForeignConversation() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        var message=textMessage(5);message.setRecipientVisible(false);when(messageRepository.findById(5L)).thenReturn(Optional.of(message));
        assertThrows(ResourceNotFoundException.class,()->messagingService.messageForViewer(5L,"owner"));
        message.setRecipientVisible(true);when(friendshipService.canContinueConversation(1,2)).thenReturn(true);
        assertEquals("message-5",messagingService.messageForViewer(5L,"owner").getContent());
        when(userRepository.findByUsername("stranger")).thenReturn(Optional.of(stranger));
        assertThrows(ResourceNotFoundException.class,()->messagingService.messageForViewer(5L,"stranger"));
    }
}
