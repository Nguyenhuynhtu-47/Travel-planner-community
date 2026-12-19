package Travel_Planner.Travel_Planner.unit.service.messaging;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-12/US-16 — chia sẻ itinerary/post trong chat: ma trận target-visiblity, idempotency shareCount, vòng đời Access Grant, preview và inbox đánh dấu lại theo ca. */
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

    private User owner, recipient1, recipient2, stranger;
    private Itinerary publicItinerary, privateItinerary;
    private Post publicPost, privatePost;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        fresh();
    }

    /** Dựng lại fixture + service và xóa mọi stub/verfication — mỗi bước trong test gộp bắt đầu từ trạng thái sạch. */
    private void fresh() {
        reset(userRepository, conversationRepository, messageRepository, conversationReadStateRepository,
                friendshipService, chatRateLimiter, eventPublisher, itineraryRepository, postRepository,
                postMediaRepository, itineraryAccessGrantService, itineraryAccessGrantRepository,
                itineraryCategoryRepository, ratingRepository, itineraryDayRepository, activityRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository, itineraryPlaceRepository);

        messagingService = new MessagingServiceImpl(userRepository, conversationRepository, messageRepository,
                conversationReadStateRepository, friendshipService, chatRateLimiter, eventPublisher, 4000,
                itineraryRepository, postRepository, postMediaRepository, itineraryAccessGrantService, new ObjectMapper());
        accessGrantServiceImpl = new ItineraryAccessGrantServiceImpl(itineraryAccessGrantRepository, itineraryRepository);
        itineraryService = new ItineraryServiceImpl(itineraryRepository, ratingRepository, itineraryDayRepository,
                activityRepository, userRepository, placeRepository, favoriteRepository, savedItineraryRepository,
                commentRepository, itineraryPlaceRepository, friendshipService, accessGrantServiceImpl,
                itineraryCategoryRepository);

        owner = User.builder().userId(1).username("owner").handle("owner").fullName("Owner User").status(UserStatus.ACTIVE).build();
        recipient1 = User.builder().userId(2).username("recipient1").handle("recipient1").fullName("Recipient One").status(UserStatus.ACTIVE).build();
        recipient2 = User.builder().userId(3).username("recipient2").handle("recipient2").fullName("Recipient Two").status(UserStatus.ACTIVE).build();
        stranger = User.builder().userId(4).username("stranger").handle("stranger").fullName("Stranger User").status(UserStatus.ACTIVE).build();

        publicItinerary = Itinerary.builder()
                .category(ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(100).user(owner).title("Public Da Lat Trip").location("Da Lat").totalDays(3)
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build();
        privateItinerary = Itinerary.builder()
                .category(ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(200).user(owner).title("Private Secret Trip").location("Sa Pa").totalDays(2)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build();
        publicPost = Post.builder().postId(300L).author(owner).content("Exploring Da Lat coffee shops!")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        privatePost = Post.builder().postId(400L).author(owner).content("My private diary entry")
                .visibility(PostVisibility.PRIVATE).status(PostStatus.ACTIVE).build();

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

    private void stubShareHappyPath() {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(userRepository.findById(2)).thenReturn(Optional.of(recipient1));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
    }

    private Message mk(long sequence) {
        Message message = new Message(); message.setMessageId(sequence); message.setSequenceNumber(sequence);
        message.setConversation(conversation); message.setSender(recipient1);
        message.setClientMessageId("client-" + sequence); message.setContent("message-" + sequence);
        message.setCreatedAt(LocalDateTime.of(2026, 1, 1, 8, 0)); return message;
    }

    private void stubSave() {
        lenient().when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private ShareBatchRequest shareReq(ShareTargetType type, long id, List<Integer> recipients, String batchId) {
        return ShareBatchRequest.builder().targetType(type).targetId(id).recipientUserIds(recipients).shareBatchId(batchId).build();
    }

    @Test
    @DisplayName("TC-UNIT-MSG-26: ma trận chia sẻ theo loại nội dung — PUBLIC itinerary tái dùng content object không cấp grant; PRIVATE do chủ chia tạo grant ACTIVE; Post gắn snapshot; post HIDDEN 404; chia itinerary không đụng shareCount của post (gộp ca cũ 26,27,28,43,49)")
    void shareTargetTypeMatrix() {
        // bước 1 (ca 26): public itinerary
        stubShareHappyPath();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0); m.setMessageId(101L); return m;
        });
        ShareBatchResponse r1 = messagingService.shareContent(
                ShareBatchRequest.builder().targetType(ShareTargetType.ITINERARY).targetId(100L)
                        .recipientUserIds(List.of(2)).note("Check out this Da Lat trip!").build(), "owner");
        assertEquals(1, r1.getSuccessCount(), "TC-UNIT-MSG-26 bước 1");
        assertEquals(0, r1.getFailedCount(), "bước 1b");
        assertEquals(6L, r1.getResults().get(0).getSequenceNumber(), "bước 1c");
        ArgumentCaptor<Message> msgCap = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).saveAndFlush(msgCap.capture());
        assertEquals(MessageType.SHARE, msgCap.getValue().getMessageType(), "bước 1d");
        assertEquals(ContentObjectType.ITINERARY, msgCap.getValue().getShareObject().getObjectType(), "bước 1e");
        assertSame(publicItinerary.getContentObject(), msgCap.getValue().getShareObject(), "bước 1f tái dùng object");
        assertEquals(1100L, msgCap.getValue().getShareObject().getObjectId(), "bước 1g");
        verify(itineraryAccessGrantService, never()).grantAccess(any(), any(), any());

        // bước 2 (ca 27): private bởi owner -> grant
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        ShareBatchResponse r2 = messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 200L, List.of(2), null), "owner");
        assertEquals(1, r2.getSuccessCount(), "TC-UNIT-MSG-26 bước 2");
        verify(itineraryAccessGrantService).grantAccess(eq(privateItinerary), any(User.class), any(User.class));

        // bước 3 (ca 28): post snapshot
        fresh();
        stubShareHappyPath(); stubSave();
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));
        ShareBatchResponse r3 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(2), null), "owner");
        assertEquals(1, r3.getSuccessCount(), "TC-UNIT-MSG-26 bước 3");
        ArgumentCaptor<Message> postCap = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).saveAndFlush(postCap.capture());
        assertEquals(ContentObjectType.POST, postCap.getValue().getShareObject().getObjectType(), "bước 3b");
        assertSame(publicPost.getContentObject(), postCap.getValue().getShareObject(), "bước 3c");
        assertEquals(1300L, postCap.getValue().getShareObject().getObjectId(), "bước 3d");

        // bước 4 (ca 43): post HIDDEN -> 404
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        Post hiddenPost = Post.builder().postId(500L).author(owner).content("Hidden post").status(PostStatus.HIDDEN).build();
        when(postRepository.findById(500L)).thenReturn(Optional.of(hiddenPost));
        assertThrows(ResourceNotFoundException.class,
                () -> messagingService.shareContent(shareReq(ShareTargetType.POST, 500L, List.of(2), null), "owner"),
                "TC-UNIT-MSG-26 bước 4: post ẩn 404");

        // bước 5 (ca 49): itinerary không tăng shareCount post
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        ShareBatchResponse r5 = messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(2), null), "owner");
        assertEquals(1, r5.getSuccessCount(), "TC-UNIT-MSG-26 bước 5");
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());
    }

    @Test
    @DisplayName("TC-UNIT-MSG-27: guard chia sẻ — nội dung không tồn tại 404 trước khi mở phiên; non-owner chia PRIVATE 403; người nhận bị chặn chỉ fail item đó; batch hỗn hợp valid/self/blocked trả partial đúng nhãn lỗi; >10 người nhận 400 trước mọi stub khác (gộp ca cũ 29,30,31,32,33)")
    void shareGuardsAndBatchRules() {
        // bước 1 (ca 29): missing content
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(itineraryRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 999L, List.of(2), null), "owner"),
                "TC-UNIT-MSG-27 bước 1");

        // bước 2 (ca 30): non-owner private
        fresh();
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(chatRateLimiter.allow(2)).thenReturn(true);
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        assertThrows(ForbiddenException.class,
                () -> messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 200L, List.of(3), null), "recipient1"),
                "TC-UNIT-MSG-27 bước 2");

        // bước 3 (ca 31): blocked recipient
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        when(userRepository.findById(4)).thenReturn(Optional.of(stranger));
        when(friendshipService.canContinueConversation(1, 4)).thenReturn(false);
        ShareBatchResponse r3 = messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(4), null), "owner");
        assertEquals(0, r3.getSuccessCount(), "TC-UNIT-MSG-27 bước 3");
        assertEquals(1, r3.getFailedCount(), "bước 3b");
        assertFalse(r3.getResults().get(0).isSuccess(), "bước 3c");
        assertEquals("Không thể gửi tin nhắn cho người dùng này", r3.getResults().get(0).getErrorMessage(), "bước 3d");

        // bước 4 (ca 32): mixed batch
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        when(userRepository.findById(4)).thenReturn(Optional.of(stranger));
        when(friendshipService.canContinueConversation(1, 4)).thenReturn(false);
        ShareBatchResponse r4 = messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(2, 1, 4), null), "owner");
        assertEquals(3, r4.getTotalRequested(), "TC-UNIT-MSG-27 bước 4");
        assertEquals(1, r4.getSuccessCount(), "bước 4b");
        assertEquals(2, r4.getFailedCount(), "bước 4c");
        assertTrue(r4.getResults().get(0).isSuccess(), "bước 4d");
        assertFalse(r4.getResults().get(1).isSuccess(), "bước 4e");
        assertEquals("Không thể chia sẻ cho chính mình", r4.getResults().get(1).getErrorMessage(), "bước 4f");
        assertFalse(r4.getResults().get(2).isSuccess(), "bước 4g");

        // bước 5 (ca 33): >10 recipients
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        assertThrows(BadRequestException.class, () -> messagingService.shareContent(
                shareReq(ShareTargetType.ITINERARY, 100L, List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), null), "owner"),
                "TC-UNIT-MSG-27 bước 5");
    }

    @Test
    @DisplayName("TC-UNIT-MSG-28: đếm shareCount chống trùng — 1 người nhận +1; nhiều người nhận vẫn +1; partial vẫn +1; toàn fail không +1; retry cùng shareBatchId đã gửi không cộng lại và không gửi trùng; retry message sẵn có tái dùng bản ghi cũ (gộp ca cũ 44,45,46,47,48,50)")
    void shareCountIdempotencyMatrix() {
        // bước 1 (ca 44): single +1
        stubShareHappyPath(); stubSave();
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));
        ShareBatchResponse r1 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(2), "batch-single"), "owner");
        assertEquals(1, r1.getSuccessCount(), "TC-UNIT-MSG-28 bước 1");
        verify(postRepository, times(1)).incrementShareCount(300L, 1);

        // bước 2 (ca 45): multi recipients vẫn 1
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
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
        conv2.setConversationId(20L); conv2.setUserLow(owner); conv2.setUserHigh(recipient2);
        conv2.setStatus(ConversationStatus.ACCEPTED); conv2.setLastMessageSequence(0L);
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.of(conv2));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(conversationRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(conv2));
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        ShareBatchResponse r2 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(2, 3), "batch-multi"), "owner");
        assertEquals(2, r2.getSuccessCount(), "TC-UNIT-MSG-28 bước 2");
        verify(postRepository, times(1)).incrementShareCount(300L, 1);

        // bước 3 (ca 46): partial success +1
        fresh();
        stubShareHappyPath(); stubSave();
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));
        ShareBatchResponse r3 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(2, 1), "batch-partial"), "owner");
        assertEquals(1, r3.getSuccessCount(), "TC-UNIT-MSG-28 bước 3");
        assertEquals(1, r3.getFailedCount(), "bước 3b");
        verify(postRepository, times(1)).incrementShareCount(300L, 1);

        // bước 4 (ca 47): all fail -> không cộng
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));
        ShareBatchResponse r4 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(1), "batch-fail"), "owner");
        assertEquals(0, r4.getSuccessCount(), "TC-UNIT-MSG-28 bước 4");
        assertEquals(1, r4.getFailedCount(), "bước 4b");
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());

        // bước 5 (ca 48): retry đã tính -> không cộng lại
        fresh();
        stubShareHappyPath(); stubSave();
        when(postRepository.findById(300L)).thenReturn(Optional.of(publicPost));
        when(messageRepository.existsByShareBatchIdAndShareObject_ObjectId("batch-retry", 1300L)).thenReturn(true);
        ShareBatchResponse r5 = messagingService.shareContent(shareReq(ShareTargetType.POST, 300L, List.of(2), "batch-retry"), "owner");
        assertEquals(1, r5.getSuccessCount(), "TC-UNIT-MSG-28 bước 5");
        verify(postRepository, never()).incrementShareCount(anyLong(), anyInt());

        // bước 6 (ca 50): message sẵn có trong batch -> tái dùng, không gửi/không grant
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        Message existing = new Message();
        existing.setMessageId(88L); existing.setSequenceNumber(5L);
        when(messageRepository.findFirstByConversation_ConversationIdAndSender_UserIdAndShareBatchIdAndShareObject_ObjectId(
                10L, 1, "same-batch", 1100L)).thenReturn(Optional.of(existing));
        ShareBatchResponse r6 = messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(2), "same-batch"), "owner");
        assertEquals(1, r6.getSuccessCount(), "TC-UNIT-MSG-28 bước 6");
        assertEquals(88L, r6.getResults().getFirst().getMessageId(), "bước 6b tái dùng message cũ");
        assertEquals(5L, conversation.getLastMessageSequence(), "bước 6c sequence giữ nguyên");
        verify(messageRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher, itineraryAccessGrantService);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-29: vòng đời Access Grant — owner thu hồi chuyển REVOKED kèm revokedAt; reader bị thu hồi nhận 404; grant ACTIVE cho clone thành công tiêu đề '(Bản sao)'; grant REVOKED clone 403; grantee sửa nội dung 403 read-only; reactivate dùng lại bản ghi cũ; guard tham số và hasActiveGrant fail-closed (gộp ca cũ 34,35,36,37,38,42,51,52)")
    void accessGrantLifecycle() {
        // bước 1 (ca 34): revoke
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        ItineraryAccessGrant grant = ItineraryAccessGrant.builder().grantId(55L).itinerary(privateItinerary)
                .grantee(recipient1).grantedBy(owner).status(GrantStatus.ACTIVE).build();
        when(itineraryAccessGrantRepository.findByItinerary_ItineraryIdAndGrantee_UserId(200, 2)).thenReturn(Optional.of(grant));
        accessGrantServiceImpl.revokeAccess(200, 2, "owner");
        assertEquals(GrantStatus.REVOKED, grant.getStatus(), "TC-UNIT-MSG-29 bước 1");
        assertNotNull(grant.getRevokedAt(), "bước 1b");
        verify(itineraryAccessGrantRepository).save(grant);

        // bước 2 (ca 35): đọc private sau revoke -> 404
        fresh();
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> itineraryService.getItineraryDetail(200, "recipient1"),
                "TC-UNIT-MSG-29 bước 2");

        // bước 3 (ca 36): clone khi ACTIVE
        fresh();
        when(itineraryCategoryRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(
                ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build()));
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE)).thenReturn(true);
        when(itineraryRepository.incrementReuseCount(200)).thenReturn(1);
        when(itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(200)).thenReturn(Collections.emptyList());
        Itinerary cloned = Itinerary.builder()
                .category(ItineraryCategory.builder().categoryId(1L).name("Nghỉ dưỡng").active(true).build())
                .itineraryId(999).user(recipient1).title("Private Secret Trip (Bản sao)").location("Sa Pa").totalDays(2)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build();
        when(itineraryRepository.save(any(Itinerary.class))).thenReturn(cloned);
        when(itineraryRepository.findById(999)).thenReturn(Optional.of(cloned));
        when(itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(999)).thenReturn(Collections.emptyList());
        var result = itineraryService.cloneItinerary(200, "recipient1");
        assertNotNull(result, "TC-UNIT-MSG-29 bước 3");
        assertEquals("Private Secret Trip (Bản sao)", result.getTitle(), "bước 3b");

        // bước 4 (ca 37): clone khi REVOKED -> 403
        fresh();
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(200, 2, GrantStatus.ACTIVE)).thenReturn(false);
        assertThrows(ForbiddenException.class, () -> itineraryService.cloneItinerary(200, "recipient1"),
                "TC-UNIT-MSG-29 bước 4");

        // bước 5 (ca 38): grantee update -> 403
        fresh();
        when(itineraryRepository.findById(200)).thenReturn(Optional.of(privateItinerary));
        assertThrows(ForbiddenException.class, () -> itineraryService.updateItinerary(200,
                UpdateItineraryRequest.builder().title("Hacked Title").build(), "recipient1"),
                "TC-UNIT-MSG-29 bước 5");

        // bước 6 (ca 42): reactivate grant đã revoke
        fresh();
        ItineraryAccessGrant revoked = ItineraryAccessGrant.builder().grantId(77L).itinerary(privateItinerary)
                .grantee(recipient1).grantedBy(owner).status(GrantStatus.REVOKED).revokedAt(LocalDateTime.now().minusDays(1)).build();
        when(itineraryAccessGrantRepository.findByItinerary_ItineraryIdAndGrantee_UserId(200, 2)).thenReturn(Optional.of(revoked));
        when(itineraryAccessGrantRepository.save(revoked)).thenReturn(revoked);
        ItineraryAccessGrant reactivated = accessGrantServiceImpl.grantAccess(privateItinerary, recipient1, owner);
        assertEquals(GrantStatus.ACTIVE, reactivated.getStatus(), "TC-UNIT-MSG-29 bước 6");
        assertNull(reactivated.getRevokedAt(), "bước 6b");
        verify(itineraryAccessGrantRepository, times(1)).save(revoked);

        // bước 7 (ca 51): guard tham số
        fresh();
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(null, recipient1, owner), "TC-UNIT-MSG-29 bước 7a");
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, null, owner), "bước 7b");
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, owner, owner), "bước 7c");
        publicItinerary.setStatus(ItineraryStatus.DELETED);
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.grantAccess(publicItinerary, recipient1, owner), "bước 7d");
        assertThrows(BadRequestException.class, () -> accessGrantServiceImpl.revokeAccess(null, 2, "owner"), "bước 7e");
        verifyNoInteractions(itineraryAccessGrantRepository);

        // bước 8 (ca 52): hasActiveGrant fail-closed
        assertFalse(accessGrantServiceImpl.hasActiveGrant(null, 2), "TC-UNIT-MSG-29 bước 8a");
        assertFalse(accessGrantServiceImpl.hasActiveGrant(100, null), "bước 8b");
        when(itineraryAccessGrantRepository.existsByItinerary_ItineraryIdAndGrantee_UserIdAndStatus(100, 2, GrantStatus.ACTIVE)).thenReturn(true);
        assertTrue(accessGrantServiceImpl.hasActiveGrant(100, 2), "bước 8c");
        assertFalse(accessGrantServiceImpl.hasActiveGrant(100, 3), "bước 8d");
    }

    @Test
    @DisplayName("TC-UNIT-MSG-30: tin nhắn TEXT và định tuyến realtime — gửi TEXT thường map đúng kiểu không lộ trường SHARE; share publish CommittedChatEvent payload MESSAGE_CREATED đúng cặp hội thoại; sequence tăng đơn điệu và lastMessage/lastMessageAt được cập nhật (gộp ca cũ 39,40,41)")
    void textMessageAndRealtimeRouting() {
        // bước 1 (ca 39): TEXT trơn
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(userRepository.findByUserIdForUpdate(1)).thenReturn(Optional.of(owner));
        when(userRepository.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient1));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(chatRateLimiter.allow(1)).thenReturn(true);
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0); m.setMessageId(888L); return m;
        });
        SendMessageRequest sendReq = new SendMessageRequest();
        sendReq.setClientMessageId(UUID.randomUUID().toString());
        sendReq.setContent("Hello friend");
        MessageResponse sent = messagingService.send(10L, sendReq, "owner");
        assertEquals("TEXT", sent.getMessageType(), "TC-UNIT-MSG-30 bước 1");
        assertNull(sent.getShareTargetType(), "bước 1b");
        assertNull(sent.getShareTargetId(), "bước 1c");
        assertNull(sent.getShareMetadata(), "bước 1d");
        assertEquals("Hello friend", sent.getContent(), "bước 1e");

        // bước 2 (ca 40): event STOMP
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(2), null), "owner");
        ArgumentCaptor<CommittedChatEvent> ev = ArgumentCaptor.forClass(CommittedChatEvent.class);
        verify(eventPublisher).publishEvent(ev.capture());
        assertEquals("owner", ev.getValue().firstUsername(), "TC-UNIT-MSG-30 bước 2");
        assertEquals("recipient1", ev.getValue().secondUsername(), "bước 2b");
        assertNotNull(ev.getValue().payload(), "bước 2c");
        assertEquals("MESSAGE_CREATED", ev.getValue().payload().getType(), "bước 2d");
        assertEquals(10L, ev.getValue().payload().getConversationId(), "bước 2e");

        // bước 3 (ca 41): sequence đơn điệu
        fresh();
        stubShareHappyPath(); stubSave();
        when(itineraryRepository.findById(100)).thenReturn(Optional.of(publicItinerary));
        assertEquals(5L, conversation.getLastMessageSequence(), "bước 3 chuẩn");
        messagingService.shareContent(shareReq(ShareTargetType.ITINERARY, 100L, List.of(2), null), "owner");
        assertEquals(6L, conversation.getLastMessageSequence(), "TC-UNIT-MSG-30 bước 3");
        assertNotNull(conversation.getLastMessage(), "bước 3b");
        assertNotNull(conversation.getLastMessageAt(), "bước 3c");
    }

    @Test
    @DisplayName("TC-UNIT-MSG-31: preview nội dung chia sẻ trong danh sách tin nhắn — post visible nạp content+media theo batch, subtitle cắt 100 ký tự, authorName fallback username khi fullname blank; post biến mất khỏi truy vấn hiển thị thành UNAVAILABLE; preview itinerary dùng truy vấn visibility hiện hành và subtitle fallback số ngày (gộp ca cũ 54,55)")
    void sharePreviewInMessages() throws Exception {
        // bước 1 (ca 54): post preview
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        Message m1 = mk(1); m1.setMessageType(MessageType.SHARE); m1.setShareObject(publicPost.getContentObject());
        publicPost.setContent("x".repeat(110));
        owner.setFullName(" ");
        var asset = MediaAsset.builder().secureUrl("https://cdn.example.test/cover.png").build();
        when(messageRepository.findVisibleLatest(eq(10L), eq(1), any())).thenReturn(List.of(m1));
        when(postRepository.findSharedPostsVisibleTo(anyCollection(), eq(1))).thenReturn(List.of(publicPost));
        when(postMediaRepository.findByPostIdsWithAsset(List.of(publicPost.getPostId())))
                .thenReturn(List.of(PostMedia.builder().post(publicPost).mediaAsset(asset).build()));
        var resp = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        var meta = new ObjectMapper().readTree(resp.getShareMetadata());
        assertEquals("POST", resp.getShareTargetType(), "TC-UNIT-MSG-31 bước 1");
        assertEquals(publicPost.getPostId(), resp.getShareTargetId(), "bước 1b");
        assertEquals("owner", meta.path("authorName").asText(), "bước 1c fullname blank -> username");
        assertEquals("x".repeat(100) + "...", meta.path("subtitle").asText(), "bước 1d cắt 100");
        assertEquals(asset.getSecureUrl(), meta.path("coverImage").asText(), "bước 1e");
        when(postRepository.findSharedPostsVisibleTo(anyCollection(), eq(1))).thenReturn(List.of());
        var unavailable = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        assertNull(unavailable.getShareTargetId(), "bước 1f post ẩn");
        assertEquals("UNAVAILABLE", new ObjectMapper().readTree(unavailable.getShareMetadata()).path("status").asText(), "bước 1g");

        // bước 2 (ca 55): itinerary preview + fallback subtitle số ngày
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        Message m2 = mk(1); m2.setMessageType(MessageType.SHARE); m2.setShareObject(publicItinerary.getContentObject());
        publicItinerary.setLocation(null);
        when(messageRepository.findVisibleLatest(eq(10L), eq(1), any())).thenReturn(List.of(m2));
        when(itineraryRepository.findSharedItinerariesVisibleTo(anyCollection(), eq(1))).thenReturn(List.of(publicItinerary));
        var r2 = messagingService.messages(10L, null, null, 10, "owner").getContent().getFirst();
        var meta2 = new ObjectMapper().readTree(r2.getShareMetadata());
        assertEquals("ITINERARY", r2.getShareTargetType(), "TC-UNIT-MSG-31 bước 2");
        assertEquals(100L, r2.getShareTargetId(), "bước 2b");
        assertEquals("Public Da Lat Trip", meta2.path("title").asText(), "bước 2c");
        assertTrue(meta2.path("subtitle").asText().contains("3"), "bước 2d fallback số ngày, actual=" + meta2.path("subtitle").asText());
        verifyNoInteractions(postRepository, postMediaRepository);
    }

    @Test
    @DisplayName("TC-UNIT-MSG-32: inbox và message requests — badge request/unread dùng truy vấn độc lập; trang hội thoại gom lastMessage/unread/permission không lẫn badge request; danh sách request vào không bật quyền gửi và chỉ hiện tin hiển thị; phân trang âm/số 0 bị chặn trước mọi truy vấn; trang rỗng bỏ qua batch query; phân trang tin nhắn hai chiều cắt sentinel giữ thứ tự tăng; markRead chốt cursor hiển thị + publish một lần và chặn id vô hình; messageForViewer chặn tin riêng tư và hội thoại lạ (gộp ca cũ 53,56,57,58,59,60,61,62)")
    void inboxRequestsAndReadState() throws Exception {
        // bước 1 (ca 53): badge độc lập
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.countVisibleMessageRequests(1, ConversationStatus.PENDING, 0L, InboundMessagePolicy.EVERYONE)).thenReturn(4L);
        when(messageRepository.countUnreadMessageRequests(1, ConversationStatus.PENDING, InboundMessagePolicy.EVERYONE)).thenReturn(2L);
        when(messageRepository.countTotalUnread(1, ConversationStatus.ACCEPTED)).thenReturn(7L);
        assertEquals(4, messagingService.pendingMessageRequestCount("owner"), "TC-UNIT-MSG-32 bước 1");
        assertEquals(2, messagingService.unreadMessageRequestCount("owner"), "bước 1b");
        assertEquals(7, messagingService.totalUnread("owner"), "bước 1c");

        // bước 2 (ca 56): inbox gộp
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findInboxForUser(eq(1), eq(ConversationStatus.ACCEPTED), eq(ConversationStatus.PENDING), any()))
                .thenAnswer(i -> new PageImpl<>(List.of(conversation), i.getArgument(3), 1));
        when(messageRepository.findLatestVisibleForUser(List.of(10L), 1)).thenReturn(List.of(mk(5)));
        when(messageRepository.countUnreadByConversation(1, List.of(10L), ConversationStatus.ACCEPTED))
                .thenReturn(Collections.singletonList(new Object[]{10L, 3L}));
        when(friendshipService.canContinueConversationForPeers(1, List.of(2))).thenReturn(Map.of(2, true));
        var inbox = messagingService.conversations(0, 100, "owner");
        var summary = inbox.getContent().getFirst();
        assertEquals(50, inbox.getPageSize(), "TC-UNIT-MSG-32 bước 2");
        assertEquals(3, summary.getUnreadCount(), "bước 2b");
        assertTrue(summary.isCanSendMessage(), "bước 2c");
        assertEquals("message-5", summary.getLastMessage().getContent(), "bước 2d");
        assertEquals(2, summary.getPeer().getUserId(), "bước 2e");
        verify(messageRepository, never()).countUnreadMessageRequests(any(), any(), any());

        // bước 3 (ca 57): requests vào không bật send
        fresh();
        when(userRepository.findByUsername("recipient1")).thenReturn(Optional.of(recipient1));
        conversation.setStatus(ConversationStatus.PENDING);
        conversation.setRequester(owner);
        when(conversationRepository.findVisibleMessageRequests(eq(2), eq(ConversationStatus.PENDING), eq(0L), eq(InboundMessagePolicy.EVERYONE), any()))
                .thenAnswer(i -> new PageImpl<>(List.of(conversation), i.getArgument(4), 1));
        Message latest = mk(5); latest.setSender(owner);
        when(messageRepository.findLatestVisibleForUser(List.of(10L), 2)).thenReturn(List.of(latest));
        when(friendshipService.canMessage(1, 2)).thenReturn(true);
        var reqs = messagingService.messageRequests(0, 100, "recipient1");
        var reqSummary = reqs.getContent().getFirst();
        assertEquals(50, reqs.getPageSize(), "TC-UNIT-MSG-32 bước 3");
        assertFalse(reqSummary.isCanSendMessage(), "bước 3b request vào không bật send");
        assertTrue(reqSummary.isCanRespondToMessageRequest(), "bước 3c");
        assertEquals(0, reqSummary.getUnreadCount(), "bước 3d");
        assertEquals(ConversationStatus.PENDING, reqSummary.getStatus(), "bước 3e");

        // bước 4 (ca 59): trang rỗng bỏ batch query
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findInboxForUser(any(), any(), any(), any())).thenAnswer(i -> Page.empty(i.getArgument(3)));
        when(conversationRepository.findVisibleMessageRequests(any(), any(), any(), any(), any())).thenAnswer(i -> Page.empty(i.getArgument(4)));
        assertTrue(messagingService.conversations(0, 10, "owner").getContent().isEmpty(), "TC-UNIT-MSG-32 bước 4");
        assertTrue(messagingService.messageRequests(0, 10, "owner").getContent().isEmpty(), "bước 4b");
        verifyNoInteractions(messageRepository, friendshipService);

        // bước 5 (ca 60): paging hai chiều
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findById(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        when(messageRepository.findVisibleAfter(eq(10L), eq(1), eq(1L), any())).thenReturn(List.of(mk(2), mk(3), mk(4)));
        var forward = messagingService.messages(10L, null, 1L, 2, "owner");
        assertTrue(forward.isHasMore(), "TC-UNIT-MSG-32 bước 5");
        assertEquals(List.of(2L, 3L), forward.getContent().stream().map(MessageResponse::getSequenceNumber).toList(), "bước 5b");
        assertEquals(2L, forward.getNextBeforeSequence(), "bước 5c");
        assertEquals(3L, forward.getLastSequence(), "bước 5d");
        when(messageRepository.findVisibleBefore(eq(10L), eq(1), eq(5L), any())).thenReturn(new ArrayList<>(List.of(mk(4), mk(3), mk(2))));
        var backward = messagingService.messages(10L, 5L, null, 2, "owner");
        assertEquals(List.of(3L, 4L), backward.getContent().stream().map(MessageResponse::getSequenceNumber).toList(), "bước 5e hướng ngược tăng dần");
        assertTrue(backward.isHasMore(), "bước 5f");

        // bước 6 (ca 61): markRead
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(conversationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(conversation));
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        assertThrows(BadRequestException.class, () -> messagingService.markRead(10L, 6L, "owner"), "TC-UNIT-MSG-32 bước 6a quá trần");
        assertThrows(BadRequestException.class, () -> messagingService.markRead(10L, 3L, "owner"), "bước 6b vô hình");
        verifyNoInteractions(eventPublisher);
        when(messageRepository.existsVisibleSequence(10L, 3L, 1)).thenReturn(true);
        messagingService.markRead(10L, 3L, "owner");
        ArgumentCaptor<ConversationReadState> rsCap = ArgumentCaptor.forClass(ConversationReadState.class);
        verify(conversationReadStateRepository).save(rsCap.capture());
        assertEquals(3L, rsCap.getValue().getLastReadSequence(), "bước 6c");
        assertNotNull(rsCap.getValue().getLastReadAt(), "bước 6d");
        verify(eventPublisher).publishEvent(any(CommittedChatEvent.class));
        when(conversationReadStateRepository.findForUpdate(10L, 1)).thenReturn(Optional.of(rsCap.getValue()));
        messagingService.markRead(10L, 3L, "owner");
        messagingService.markRead(10L, 2L, "owner");
        verify(conversationReadStateRepository, times(1)).save(any());
        verify(eventPublisher, times(1)).publishEvent(any(CommittedChatEvent.class));

        // bước 7 (ca 62): messageForViewer
        fresh();
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        Message priv = mk(5); priv.setRecipientVisible(false);
        when(messageRepository.findById(5L)).thenReturn(Optional.of(priv));
        assertThrows(ResourceNotFoundException.class, () -> messagingService.messageForViewer(5L, "owner"), "TC-UNIT-MSG-32 bước 7a sender-only");
        priv.setRecipientVisible(true);
        when(friendshipService.canContinueConversation(1, 2)).thenReturn(true);
        assertEquals("message-5", messagingService.messageForViewer(5L, "owner").getContent(), "bước 7b");
        when(userRepository.findByUsername("stranger")).thenReturn(Optional.of(stranger));
        assertThrows(ResourceNotFoundException.class, () -> messagingService.messageForViewer(5L, "stranger"), "bước 7c ngoài hội thoại");
    }

    @ParameterizedTest
    @CsvSource({"-1,10", "0,0"})
    @DisplayName("TC-UNIT-MSG-33: phân trang hợp lệ — page/size âm hoặc 0 cho cả conversations và messageRequests bị 400 trước mọi truy vấn DB (ca cũ 58)")
    void invalidInboxAndRequestPaginationNeverQueriesMessages(int page, int size) {
        when(userRepository.findByUsername("owner")).thenReturn(Optional.of(owner));
        assertThrows(BadRequestException.class, () -> messagingService.conversations(page, size, "owner"),
                "TC-UNIT-MSG-33 page=" + page + " size=" + size);
        assertThrows(BadRequestException.class, () -> messagingService.messageRequests(page, size, "owner"), "song đôi");
        verifyNoInteractions(conversationRepository, messageRepository);
    }
}
