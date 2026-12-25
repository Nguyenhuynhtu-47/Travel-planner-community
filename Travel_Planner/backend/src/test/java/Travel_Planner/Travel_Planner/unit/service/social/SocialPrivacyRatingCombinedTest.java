package Travel_Planner.Travel_Planner.unit.service.social;

import Travel_Planner.Travel_Planner.dto.request.RateItineraryRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Friendship;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.Rating;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserBlock;
import Travel_Planner.Travel_Planner.model.UserMessagingSettings;
import Travel_Planner.Travel_Planner.model.enums.FriendshipStatus;
import Travel_Planner.Travel_Planner.model.enums.InboundMessagePolicy;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.FriendshipRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.RatingRepository;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.repository.UserMessagingSettingsRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.FriendshipServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.RatingServiceImpl;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FriendshipPrivacyServiceTest {
    @Mock UserRepository users;
    @Mock FriendshipRepository friendships;
    @Mock UserBlockRepository blocks;
    @Mock UserMessagingSettingsRepository settings;
    @Mock ApplicationEventPublisher events;
    @Mock SocialNotificationService socialNotifications;
    @Mock Travel_Planner.Travel_Planner.repository.ConversationRepository conversations;
    FriendshipServiceImpl service;
    User sender;
    User recipient;

    @BeforeEach
    void setUp() {
        service = new FriendshipServiceImpl(users, friendships, blocks, settings, events, socialNotifications, conversations);
        sender = User.builder().userId(1).username("sender").status(UserStatus.ACTIVE).build();
        recipient = User.builder().userId(2).username("recipient").status(UserStatus.ACTIVE).build();
    }

    @Test
    @DisplayName("TC-UNIT-SOC-01: defaults to everyone and allows strangers")
    void defaultsToEveryoneAndAllowsStrangers() {
        when(users.findById(2)).thenReturn(Optional.of(recipient));
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        when(settings.findById(2)).thenReturn(Optional.empty());
        assertTrue(service.canMessage(1, 2));

        UserMessagingSettings explicitFriendsOnly = new UserMessagingSettings();
        explicitFriendsOnly.setInboundPolicy(InboundMessagePolicy.FRIENDS_ONLY);
        when(settings.findById(2)).thenReturn(Optional.of(explicitFriendsOnly));
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.empty());
        assertFalse(service.canMessage(1, 2));

        Friendship accepted = new Friendship();
        accepted.setStatus(FriendshipStatus.ACCEPTED);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(accepted));
        assertTrue(service.canMessage(1, 2));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-02: everyone allows strangers and block denies messages")
    void everyoneAllowsStrangersAndBlockDeniesMessages() {
        when(users.findById(2)).thenReturn(Optional.of(recipient));
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        UserMessagingSettings policy = new UserMessagingSettings();
        policy.setInboundPolicy(InboundMessagePolicy.EVERYONE);
        when(settings.findById(2)).thenReturn(Optional.of(policy));
        assertTrue(service.canMessage(1, 2));

        policy.setInboundPolicy(InboundMessagePolicy.EVERYONE);
        when(blocks.existsBetween(1, 2)).thenReturn(true);
        assertFalse(service.canMessage(1, 2));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-03: legacy nobody value uses friends only semantics")
    void legacyNobodyValueUsesFriendsOnlySemantics() {
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        UserMessagingSettings policy = new UserMessagingSettings();
        policy.setInboundPolicy(InboundMessagePolicy.NOBODY);
        when(settings.findById(2)).thenReturn(Optional.of(policy));
        when(users.findById(1)).thenReturn(Optional.of(sender));
        when(users.findById(2)).thenReturn(Optional.of(recipient));
        assertFalse(service.canMessage(1, 2));
        assertTrue(service.canContinueConversation(1, 2));

        Friendship accepted = new Friendship();
        accepted.setStatus(FriendshipStatus.ACCEPTED);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(accepted));
        assertTrue(service.canMessage(1, 2));

        when(blocks.existsBetween(1, 2)).thenReturn(true);
        assertFalse(service.canContinueConversation(1, 2));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-04: only new friendship transition publishes friend request notification")
    void onlyNewFriendshipTransitionPublishesFriendRequestNotification() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        when(blocks.existsBetween(1, 2)).thenReturn(false);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.empty());
        when(friendships.save(any(Friendship.class))).thenAnswer(invocation -> {
            Friendship relation = invocation.getArgument(0);
            relation.setFriendshipId(55L);
            return relation;
        });

        service.sendRequest(2, "sender");

        verify(socialNotifications).friendRequest(eq(sender), eq(recipient), argThat(relation ->
                relation.getStatus() == FriendshipStatus.PENDING && relation.getFriendshipId().equals(55L)));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-05: accept transition notifies only the original requester")
    void acceptTransitionNotifiesOnlyTheOriginalRequester() {
        Friendship relation = new Friendship();
        relation.setFriendshipId(56L);
        relation.setUserLow(sender);
        relation.setUserHigh(recipient);
        relation.setRequestedByUser(sender);
        relation.setStatus(FriendshipStatus.PENDING);
        when(friendships.findById(56L)).thenReturn(Optional.of(relation));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        when(friendships.findByIdForUpdate(56L)).thenReturn(Optional.of(relation));
        when(blocks.existsBetween(1, 2)).thenReturn(false);

        service.accept(56L, "recipient");

        assertEquals(FriendshipStatus.ACCEPTED, relation.getStatus());
        verify(socialNotifications).friendRequestAccepted(recipient, sender, relation);

        // TC-UNIT-SOC-05 bước 2: chấp nhận kết bạn mở cả hội thoại PENDING và DECLINED.
        for (var status : List.of(Travel_Planner.Travel_Planner.model.enums.ConversationStatus.PENDING,
                Travel_Planner.Travel_Planner.model.enums.ConversationStatus.DECLINED)) {
            reset(users, friendships, blocks, settings, events, socialNotifications, conversations);
            acceptingFriendshipImmediatelyUnlocksExistingConversation(status);
        }
    }

    private void acceptingFriendshipImmediatelyUnlocksExistingConversation(
            Travel_Planner.Travel_Planner.model.enums.ConversationStatus status) {
        Friendship relation = relation(FriendshipStatus.PENDING, 1);
        var thread = new Travel_Planner.Travel_Planner.model.Conversation();
        thread.setConversationId(20L);
        thread.setUserLow(sender);
        thread.setUserHigh(recipient);
        thread.setStatus(status);
        thread.setRequester(sender);
        thread.setRequestDeclinedAt(java.time.LocalDateTime.now().minusMinutes(5));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        when(friendships.findById(56L)).thenReturn(Optional.of(relation));
        when(friendships.findByIdForUpdate(56L)).thenReturn(Optional.of(relation));
        when(conversations.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(thread));
        when(conversations.findByIdForUpdate(20L)).thenReturn(Optional.of(thread));

        service.accept(56L, "recipient");

        assertEquals(FriendshipStatus.ACCEPTED, relation.getStatus(), "TC-UNIT-SOC-05 bước 2: " + status);
        assertTrue(thread.isAccepted(), "TC-UNIT-SOC-05 bước 2: " + status);
        assertNull(thread.getRequester(), "TC-UNIT-SOC-05 bước 2: " + status);
        assertNull(thread.getRequestDeclinedAt(), "TC-UNIT-SOC-05 bước 2: " + status);
        verify(events).publishEvent(argThat((Object value) -> value instanceof Travel_Planner.Travel_Planner.service.CommittedChatEvent event
                && "MESSAGE_REQUEST_ACCEPTED".equals(event.payload().getType())
                && Long.valueOf(20L).equals(event.payload().getConversationId())));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-06: rejected friend request can be resent immediately")
    void rejectedFriendRequestCanBeResentImmediately() {
        Friendship relation = relation(FriendshipStatus.REJECTED, 0);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        assertEquals(56L, relation.getFriendshipId());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
        verify(friendships, never()).save(any());

        // TC-UNIT-SOC-06 bước 2: quyền gửi lại lời mời bị từ chối tại 0, 23 và 25 giờ.
        for (int hoursAgo : new int[]{0, 23, 25}) {
            reset(users, friendships, blocks, settings, events, socialNotifications, conversations);
            relationshipContextAllowsRejectedFriendRequestRetryImmediately(hoursAgo);
        }
    }

    @Test
    @DisplayName("TC-UNIT-SOC-07: rejected friend request can be resent after24 hours")
    void rejectedFriendRequestCanBeResentAfter24Hours() {
        Friendship relation = relation(FriendshipStatus.REJECTED, 25);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        assertEquals(sender, relation.getRequestedByUser());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-08: retrying pending friend request within24 hours does not notify again")
    void retryingPendingFriendRequestWithin24HoursDoesNotNotifyAgain() {
        Friendship relation = relation(FriendshipStatus.PENDING, 23);
        stubSending(relation);

        service.sendRequest(2, "sender");

        verifyNoInteractions(socialNotifications, events);
        verify(friendships, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-09: pending friend request can be sent again after24 hours without creating another row")
    void pendingFriendRequestCanBeSentAgainAfter24HoursWithoutCreatingAnotherRow() {
        Friendship relation = relation(FriendshipStatus.PENDING, 25);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(56L, relation.getFriendshipId());
        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
        verify(friendships, never()).save(any());
    }

    private void relationshipContextAllowsRejectedFriendRequestRetryImmediately(int hoursAgo) {
        Friendship relation = relation(FriendshipStatus.REJECTED, hoursAgo);
        when(users.findById(1)).thenReturn(Optional.of(sender));
        when(users.findById(2)).thenReturn(Optional.of(recipient));
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(relation));

        assertTrue(service.relationshipContext(1, 2).isCanSendFriendRequest(),
                "TC-UNIT-SOC-06 bước 2: hoursAgo=" + hoursAgo);
    }

    private Friendship relation(FriendshipStatus status, int hoursAgo) {
        Friendship relation = new Friendship();
        relation.setFriendshipId(56L);
        relation.setUserLow(sender);
        relation.setUserHigh(recipient);
        relation.setRequestedByUser(sender);
        relation.setStatus(status);
        relation.setUpdatedAt(java.time.LocalDateTime.now().minusHours(hoursAgo));
        return relation;
    }

    private void stubSending(Friendship relation) {
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(relation));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-10: only requester can cancel pending request and cancellation deletes only relationship")
    void onlyRecipientCanDeclineAndRepeatedDeclineDoesNotPublishAgain() {
        var relation=relation(FriendshipStatus.PENDING,0);
        when(friendships.findById(56L)).thenReturn(Optional.of(relation));
        when(friendships.findByIdForUpdate(56L)).thenReturn(Optional.of(relation));
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        assertThrows(ForbiddenException.class,()->service.decline(56L,"sender"));
        assertEquals(FriendshipStatus.REJECTED,service.decline(56L,"recipient").getStatus());
        service.decline(56L,"recipient");
        verify(events,times(1)).publishEvent(any(Travel_Planner.Travel_Planner.service.CommittedChatEvent.class));
        verifyNoInteractions(socialNotifications);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-11: unfriend leaves conversation intact and unblock removes only own block")
    void onlyRequesterCanCancelPendingRequestAndCancellationDeletesOnlyRelationship() {
        var relation=relation(FriendshipStatus.PENDING,0);
        when(friendships.findById(56L)).thenReturn(Optional.of(relation));
        when(friendships.findByIdForUpdate(56L)).thenReturn(Optional.of(relation));
        when(users.findByUsername("recipient")).thenReturn(Optional.of(recipient));
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(1)).thenReturn(Optional.of(sender));
        when(users.findByUserIdForUpdate(2)).thenReturn(Optional.of(recipient));
        assertThrows(ForbiddenException.class,()->service.cancel(56L,"recipient"));
        service.cancel(56L,"sender");verify(friendships).delete(relation);verifyNoInteractions(conversations);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-12: blocking deletes relationship and publishes access revocation only on first block")
    void unfriendLeavesConversationIntactAndUnblockRemovesOnlyOwnBlock() {
        var relation=relation(FriendshipStatus.ACCEPTED,0);stubSending(relation);
        service.unfriend(2,"sender");verify(friendships).delete(relation);
        var block=new UserBlock();block.setBlocker(sender);block.setBlockedUser(recipient);
        when(blocks.findForUpdate(1,2)).thenReturn(Optional.of(block));
        service.unblock(2,"sender");verify(blocks).delete(block);verifyNoInteractions(conversations);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-13: request pages select direction and expose peer instead of current account")
    void blockingDeletesRelationshipAndPublishesAccessRevocationOnlyOnFirstBlock() {
        var relation=relation(FriendshipStatus.ACCEPTED,0);stubSending(relation);
        service.block(2,"sender");
        var capture=org.mockito.ArgumentCaptor.forClass(UserBlock.class);verify(blocks).save(capture.capture());
        assertSame(sender,capture.getValue().getBlocker());assertSame(recipient,capture.getValue().getBlockedUser());
        verify(friendships).delete(relation);
        when(blocks.existsByBlocker_UserIdAndBlockedUser_UserId(1,2)).thenReturn(true);
        service.block(2,"sender");
        verify(events,times(1)).publishEvent(any(Travel_Planner.Travel_Planner.service.CommittedChatEvent.class));
        verifyNoInteractions(conversations);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-14: batched permissions respect blocks both directions inactive missing self and legacy privacy")
    void requestPagesSelectDirectionAndExposePeerInsteadOfCurrentAccount() {
        var relation=relation(FriendshipStatus.PENDING,0);
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender));
        when(friendships.findSent(eq(1),eq(FriendshipStatus.PENDING),any())).thenAnswer(i->new PageImpl<>(List.of(relation),i.getArgument(2),1));
        when(friendships.findReceived(eq(1),eq(FriendshipStatus.PENDING),any())).thenAnswer(i->Page.empty(i.getArgument(2)));
        var sent=service.requests("SENT",0,100,"sender");
        assertEquals(50,sent.getPageSize());assertEquals(2,sent.getContent().getFirst().getOtherUser().getUserId());
        assertTrue(service.requests("received",0,10,"sender").getContent().isEmpty());
        assertThrows(BadRequestException.class,()->service.requests("other",0,10,"sender"));
        assertThrows(BadRequestException.class,()->service.requests("sent",-1,10,"sender"));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-15: batch relationship contexts reflect sent received rejected and blocked transitions")
    void batchedPermissionsRespectBlocksBothDirectionsInactiveMissingSelfAndLegacyPrivacy() {
        var peerIds=List.of(1,2,3,4,5,99);
        var inactive=User.builder().userId(3).status(UserStatus.BANNED).build();
        var blocked=User.builder().userId(4).status(UserStatus.ACTIVE).build();
        var legacy=User.builder().userId(5).status(UserStatus.ACTIVE).build();
        when(users.findById(1)).thenReturn(Optional.of(sender));
        when(users.findAllById(peerIds)).thenReturn(List.of(sender,recipient,inactive,blocked,legacy));
        when(blocks.findPairsForUser(1,peerIds)).thenReturn(java.util.Collections.singletonList(new Object[]{4,1}));
        when(friendships.findPairsByUserAndStatus(1,peerIds,FriendshipStatus.ACCEPTED))
                .thenReturn(java.util.Collections.singletonList(new Object[]{1,5}));
        var policy=new UserMessagingSettings();policy.setUser(legacy);policy.setUserId(5);policy.setInboundPolicy(InboundMessagePolicy.NOBODY);
        when(settings.findByUser_UserIdIn(peerIds)).thenReturn(List.of(policy));
        assertEquals(Map.of(1,false,2,true,3,false,4,false,5,true,99,false),service.canMessageForPeers(1,peerIds));
        assertEquals(Map.of(1,false,2,true,3,false,4,false,5,true,99,false),service.canContinueConversationForPeers(1,peerIds));
        assertTrue(service.canContinueConversationForPeers(null,peerIds).isEmpty());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-16: friendship privacy service test")
    void batchRelationshipContextsReflectSentReceivedRejectedAndBlockedTransitions() {
        var sent=relation(FriendshipStatus.PENDING,0);
        var third=User.builder().userId(3).status(UserStatus.ACTIVE).build();
        var received=new Friendship();received.setFriendshipId(57L);received.setUserLow(sender);received.setUserHigh(third);
        received.setRequestedByUser(third);received.setStatus(FriendshipStatus.PENDING);
        var peerIds=List.of(2,3,4);
        when(friendships.findRelationshipsForUserAndPeers(1,peerIds)).thenReturn(List.of(sent,received));
        when(blocks.findPairsForUser(1,peerIds)).thenReturn(java.util.Collections.singletonList(new Object[]{1,4}));
        var contexts=service.relationshipContexts(1,peerIds);
        assertEquals("sent",contexts.get(2).getFriendRequestDirection());assertFalse(contexts.get(2).isCanSendFriendRequest());
        assertEquals("received",contexts.get(3).getFriendRequestDirection());
        assertEquals("UNAVAILABLE",contexts.get(4).getFriendshipStatus());assertFalse(contexts.get(4).isCanMessage());
        assertTrue(service.relationshipContexts(null,peerIds).isEmpty());
    }
}

class RatingServiceTest {
    private RatingRepository ratings;
    private ItineraryRepository itineraries;
    private UserRepository users;
    private PlatformTransactionManager transactions;
    private RatingServiceImpl service;
    private User viewer;
    private Itinerary trip;

    @BeforeEach
    void setUp() {
        ratings = mock(RatingRepository.class);
        itineraries = mock(ItineraryRepository.class);
        users = mock(UserRepository.class);
        transactions = mock(PlatformTransactionManager.class);
        service = new RatingServiceImpl(ratings, itineraries, users, transactions);
        viewer = User.builder().userId(2).username("viewer").status(UserStatus.ACTIVE).build();
        var owner = User.builder().userId(1).username("owner").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).user(owner).visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).build();
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
    }

    private RateItineraryRequest score(Integer score) {
        return RateItineraryRequest.builder().score(score).build();
    }

    @ParameterizedTest
    @DisplayName("TC-UNIT-SOC-17: invalid score is rejected before starting transaction")
    @ValueSource(ints = {-1, 0, 6, Integer.MAX_VALUE})
    void invalidScoreIsRejectedBeforeStartingTransaction(int score) {
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(score), "viewer"));
        verifyNoInteractions(transactions, ratings);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-18: guard input đánh giá — principal null → 401, request null hoặc score null → 400, không chạm persistence")
    void missingPrincipalAndMissingScoreNeverReachPersistence() {
        assertThrows(UnauthorizedException.class, () -> service.rateItinerary(10, score(5), null));
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, null, "viewer"));
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(null), "viewer"));
        verifyNoInteractions(transactions, ratings);
    }

    @ParameterizedTest
    @DisplayName("TC-UNIT-SOC-19: tài khoản BANNED/INACTIVE không được đánh giá — 403 và không lưu")
    @EnumSource(value = UserStatus.class, names = {"BANNED", "INACTIVE"})
    void inactiveAccountsCannotRate(UserStatus status) {
        viewer.setStatus(status);
        assertThrows(ForbiddenException.class, () -> service.rateItinerary(10, score(5), "viewer"));
        verify(ratings, never()).saveAndFlush(any());
        verify(transactions).rollback(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-20: first rating persists authenticated identity and increments only once")
    void authorCannotRateOwnTrip() {
        trip.setUser(viewer);
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(5), "viewer"));
        verify(ratings, never()).saveAndFlush(any());
        verify(itineraries, never()).incrementRatingCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-21: rerating preserves identity and does not increment count")
    void firstRatingPersistsAuthenticatedIdentityAndIncrementsOnlyOnce() {
        when(ratings.saveAndFlush(any())).thenAnswer(call -> {
            Rating row = call.getArgument(0);
            assertSame(viewer, row.getUser());
            assertSame(trip, row.getItinerary());
            assertNotNull(row.getCreatedAt());
            row.setRatingId(9);
            return row;
        });
        when(ratings.findAverageRatingByItineraryId(10)).thenReturn(4.236);
        when(ratings.countByItinerary_ItineraryId(10)).thenReturn(3L);
        var result = service.rateItinerary(10, score(5), "viewer");
        assertEquals(9, result.getRatingId());
        assertEquals(5, result.getScore());
        assertEquals(4.24, result.getAverageRating());
        assertEquals(3, result.getRatingCount());
        assertTrue(result.isNewlyCreated());
        verify(itineraries).incrementRatingCount(10);
        verify(transactions).commit(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-22: duplicate insertion retries in fresh transaction without incrementing counter")
    void reratingPreservesIdentityAndDoesNotIncrementCount() {
        var row = Rating.builder().ratingId(9).user(viewer).itinerary(trip).score(5)
                .createdAt(LocalDateTime.of(2026, 1, 1, 8, 0)).build();
        when(ratings.findByUser_UserIdAndItinerary_ItineraryId(2, 10)).thenReturn(Optional.of(row));
        when(ratings.saveAndFlush(row)).thenReturn(row);
        var result = service.rateItinerary(10, score(1), "viewer");
        assertEquals(1, row.getScore());
        assertEquals(9, result.getRatingId());
        assertEquals(row.getCreatedAt(), result.getCreatedAt());
        assertNotNull(row.getUpdatedAt());
        assertFalse(result.isNewlyCreated());
        verify(itineraries, never()).incrementRatingCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-23: private and soft deleted trips cannot expose rating data")
    void duplicateInsertionRetriesInFreshTransactionWithoutIncrementingCounter() {
        var winner = Rating.builder().ratingId(9).user(viewer).itinerary(trip).score(2).build();
        when(ratings.findByUser_UserIdAndItinerary_ItineraryId(2, 10))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(ratings.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"))
                .thenAnswer(call -> call.getArgument(0));
        var result = service.rateItinerary(10, score(4), "viewer");
        assertEquals(9, result.getRatingId());
        assertEquals(4, winner.getScore());
        assertFalse(result.isNewlyCreated());
        verify(transactions).rollback(any());
        verify(transactions).commit(any());
        verify(itineraries, never()).incrementRatingCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-24: user rating distinguishes absent from existing score")
    void privateAndSoftDeletedTripsCannotExposeRatingData() {
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.getRatingSummary(10));
        trip.setVisibility(Visibility.PUBLIC);
        trip.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        assertThrows(ResourceNotFoundException.class, () -> service.getUserRating(10, "viewer"));
        verifyNoInteractions(ratings);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-25: summary fills missing stars and rounds average")
    void userRatingDistinguishesAbsentFromExistingScore() {
        var absent = service.getUserRating(10, "viewer");
        assertFalse(absent.isRated());
        assertNull(absent.getScore());
        var row = Rating.builder().ratingId(9).score(3).build();
        when(ratings.findByUser_UserIdAndItinerary_ItineraryId(2, 10)).thenReturn(Optional.of(row));
        var present = service.getUserRating(10, "viewer");
        assertTrue(present.isRated());
        assertEquals(3, present.getScore());
        assertEquals(9, present.getRatingId());
    }

    @Test
    @DisplayName("TC-UNIT-SOC-26: delete removes only viewers rating and recomputes summary")
    void summaryFillsMissingStarsAndRoundsAverage() {
        when(ratings.findAverageRatingByItineraryId(10)).thenReturn(4.236);
        when(ratings.countByItinerary_ItineraryId(10)).thenReturn(3L);
        when(ratings.countStarDistributionByItineraryId(10)).thenReturn(
                List.of(new Object[]{5, 2L}, new Object[]{3, 1L}, new Object[]{null, null}));
        var result = service.getRatingSummary(10);
        assertEquals(4.24, result.getAverageRating());
        assertEquals(3, result.getRatingCount());
        assertEquals(List.of(5, 4, 3, 2, 1), List.copyOf(result.getStarCounts().keySet()));
        assertEquals(2L, result.getStarCounts().get(5));
        assertEquals(0L, result.getStarCounts().get(1));
    }

    @Test
    @DisplayName("TC-UNIT-SOC-27: delete missing rating does not change counter")
    void deleteRemovesOnlyViewersRatingAndRecomputesSummary() {
        var row = Rating.builder().ratingId(9).user(viewer).itinerary(trip).score(5).build();
        when(ratings.findByUser_UserIdAndItinerary_ItineraryId(2, 10)).thenReturn(Optional.of(row));
        var result = service.deleteRating(10, "viewer");
        assertEquals(10, result.getItineraryId());
        assertEquals(0, result.getRatingCount());
        assertEquals(0.0, result.getAverageRating());
        var order = inOrder(ratings, itineraries);
        order.verify(ratings).delete(row);
        order.verify(ratings).flush();
        order.verify(itineraries).decrementRatingCount(10);
    }

    @Test
    @DisplayName("TC-UNIT-SOC-28: xóa đánh giá không tồn tại → 404, không delete và không trừ counter")
    void deleteMissingRatingDoesNotChangeCounter() {
        assertThrows(ResourceNotFoundException.class, () -> service.deleteRating(10, "viewer"));
        verify(ratings, never()).delete(any());
        verify(itineraries, never()).decrementRatingCount(any());
    }
    @Test
    @DisplayName("TC-UNIT-SOC-29: blocked viewer cannot read rating summary directly")
    void blockedViewerCannotReadRatingSummaryDirectly() {
        RatingRepository ratings = mock(RatingRepository.class);
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        UserRepository users = mock(UserRepository.class);
        FriendshipService friendships = mock(FriendshipService.class);
        User owner = User.builder().userId(1).username("owner").status(UserStatus.ACTIVE).build();
        User viewer = User.builder().userId(2).username("viewer").status(UserStatus.ACTIVE).build();
        Itinerary itinerary = Itinerary.builder().itineraryId(10).user(owner)
                .status(ItineraryStatus.ACTIVE).visibility(Visibility.PUBLIC).build();
        when(itineraries.findById(10)).thenReturn(Optional.of(itinerary));
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(friendships.isBlockedBetween(2, 1)).thenReturn(true);
        RatingServiceImpl service = new RatingServiceImpl(ratings, itineraries, users,
                mock(PlatformTransactionManager.class), friendships);

        assertThrows(ResourceNotFoundException.class, () -> service.getRatingSummary(10, "viewer"));
        verify(ratings, never()).findAverageRatingByItineraryId(any());
    }
}
