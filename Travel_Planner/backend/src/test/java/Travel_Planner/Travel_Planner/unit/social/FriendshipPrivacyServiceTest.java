package Travel_Planner.Travel_Planner.unit.social;

import Travel_Planner.Travel_Planner.model.Friendship;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserMessagingSettings;
import Travel_Planner.Travel_Planner.model.enums.FriendshipStatus;
import Travel_Planner.Travel_Planner.model.enums.InboundMessagePolicy;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.FriendshipRepository;
import Travel_Planner.Travel_Planner.repository.UserBlockRepository;
import Travel_Planner.Travel_Planner.repository.UserMessagingSettingsRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.impl.FriendshipServiceImpl;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.util.Arrays;
import Travel_Planner.Travel_Planner.model.UserBlock;
import Travel_Planner.Travel_Planner.exception.*;
import org.springframework.data.domain.*;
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
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = Travel_Planner.Travel_Planner.model.enums.ConversationStatus.class,
            names = {"PENDING", "DECLINED"})
    void acceptingFriendshipImmediatelyUnlocksExistingConversation(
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

        assertEquals(FriendshipStatus.ACCEPTED, relation.getStatus());
        assertTrue(thread.isAccepted());
        assertNull(thread.getRequester());
        assertNull(thread.getRequestDeclinedAt());
        verify(events).publishEvent(argThat((Object value) -> value instanceof Travel_Planner.Travel_Planner.service.CommittedChatEvent event
                && "MESSAGE_REQUEST_ACCEPTED".equals(event.payload().getType())
                && Long.valueOf(20L).equals(event.payload().getConversationId())));
    }

    @Test
    void rejectedFriendRequestCanBeResentImmediately() {
        Friendship relation = relation(FriendshipStatus.REJECTED, 0);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        assertEquals(56L, relation.getFriendshipId());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
        verify(friendships, never()).save(any());
    }

    @Test
    void rejectedFriendRequestCanBeResentAfter24Hours() {
        Friendship relation = relation(FriendshipStatus.REJECTED, 25);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        assertEquals(sender, relation.getRequestedByUser());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
    }

    @Test
    void retryingPendingFriendRequestWithin24HoursDoesNotNotifyAgain() {
        Friendship relation = relation(FriendshipStatus.PENDING, 23);
        stubSending(relation);

        service.sendRequest(2, "sender");

        verifyNoInteractions(socialNotifications, events);
        verify(friendships, never()).save(any());
    }

    @Test
    void pendingFriendRequestCanBeSentAgainAfter24HoursWithoutCreatingAnotherRow() {
        Friendship relation = relation(FriendshipStatus.PENDING, 25);
        stubSending(relation);

        service.sendRequest(2, "sender");

        assertEquals(56L, relation.getFriendshipId());
        assertEquals(FriendshipStatus.PENDING, relation.getStatus());
        verify(socialNotifications).friendRequest(sender, recipient, relation);
        verify(friendships, never()).save(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 23, 25})
    void relationshipContextAllowsRejectedFriendRequestRetryImmediately(int hoursAgo) {
        Friendship relation = relation(FriendshipStatus.REJECTED, hoursAgo);
        when(users.findById(1)).thenReturn(Optional.of(sender));
        when(users.findById(2)).thenReturn(Optional.of(recipient));
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(1, 2)).thenReturn(Optional.of(relation));

        assertTrue(service.relationshipContext(1, 2).isCanSendFriendRequest());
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

    @Test void onlyRecipientCanDeclineAndRepeatedDeclineDoesNotPublishAgain() {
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

    @Test void onlyRequesterCanCancelPendingRequestAndCancellationDeletesOnlyRelationship() {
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

    @Test void unfriendLeavesConversationIntactAndUnblockRemovesOnlyOwnBlock() {
        var relation=relation(FriendshipStatus.ACCEPTED,0);stubSending(relation);
        service.unfriend(2,"sender");verify(friendships).delete(relation);
        var block=new UserBlock();block.setBlocker(sender);block.setBlockedUser(recipient);
        when(blocks.findForUpdate(1,2)).thenReturn(Optional.of(block));
        service.unblock(2,"sender");verify(blocks).delete(block);verifyNoInteractions(conversations);
    }

    @Test void blockingDeletesRelationshipAndPublishesAccessRevocationOnlyOnFirstBlock() {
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

    @Test void requestPagesSelectDirectionAndExposePeerInsteadOfCurrentAccount() {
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

    @Test void batchedPermissionsRespectBlocksBothDirectionsInactiveMissingSelfAndLegacyPrivacy() {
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

    @Test void batchRelationshipContextsReflectSentReceivedRejectedAndBlockedTransitions() {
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
