package Travel_Planner.Travel_Planner.integration.messaging;

import Travel_Planner.Travel_Planner.dto.request.ShareBatchRequest;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.MessagingService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Run only through the project's disposable MySQL launcher and identity guard. */
@Tag("mysql-integration")
@SpringBootTest(properties = {"app.seed.enabled=false", "app.firebase.messaging.enabled=false"})
@Transactional
class MessagingStorageIT {
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired MessageRepository messages;
    @Autowired ConversationRepository conversations;
    @Autowired ItineraryRepository itineraries;
    @Autowired ItineraryCategoryRepository categories;
    @Autowired Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService grants;
    @Autowired MessagingService messaging;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    private User sender;
    private User recipient;
    private Post post;

    @BeforeEach
    void setUp() {
        sender = user();
        recipient = user();
        post = posts.saveAndFlush(Post.builder().author(sender).content("Current public post")
                .status(PostStatus.ACTIVE).visibility(PostVisibility.PUBLIC).build());
    }

    @Test
    @DisplayName("TC-INT-MSG-08: fresh schema has only requested columns")
    void freshSchemaHasOnlyRequestedColumns() {
        assertEquals(12, columnCount("conversations"));
        assertEquals(11, columnCount("messages"));
        assertEquals(3, columnCount("content_objects"));
    }

    @Test
    @DisplayName("TC-INT-MSG-09: share keeps object identity distinct batch count and business ids")
    void shareKeepsObjectIdentityDistinctBatchCountAndBusinessIds() {
        long objectCount = jdbc.queryForObject("select count(*) from content_objects", Long.class);
        var result = messaging.shareContent(request("first-batch"), sender.getUsername());
        assertEquals(1, result.getSuccessCount());
        Long threadId = result.getResults().getFirst().getConversationId();
        Message saved = messages.findById(result.getResults().getFirst().getMessageId()).orElseThrow();
        assertEquals(post.getContentObject().getObjectId(), saved.getShareObject().getObjectId());
        assertEquals(post.getPostId(), messaging.messages(threadId, null, null, 30,
                recipient.getUsername()).getContent().getFirst().getShareTargetId());
        assertEquals(1, messages.countSharesByPostId(post.getPostId()));
        assertEquals(post.getPostId(), messages.countSharesByPostIds(List.of(post.getPostId())).getFirst()[0]);
        var retry = messaging.shareContent(request("first-batch"), sender.getUsername());
        assertEquals(saved.getMessageId(), retry.getResults().getFirst().getMessageId());
        assertEquals(1, messages.countSharesByPostId(post.getPostId()));
        messaging.shareContent(request("second-batch"), sender.getUsername());
        assertEquals(2, messages.countSharesByPostId(post.getPostId()));
        assertEquals(objectCount, jdbc.queryForObject("select count(*) from content_objects", Long.class));
        assertEquals(1, messaging.pendingMessageRequestCount(recipient.getUsername()));
        assertEquals(2, messaging.unreadMessageRequestCount(recipient.getUsername()));
        assertEquals(0, messaging.totalUnread(recipient.getUsername()));
    }

    @Test
    @DisplayName("TC-INT-MSG-10: soft deletion redacts history without deleting message or object")
    void softDeletionRedactsHistoryWithoutDeletingMessageOrObject() {
        var result = messaging.shareContent(request("soft-delete"), sender.getUsername());
        Long threadId = result.getResults().getFirst().getConversationId();
        post.setDeletedAt(LocalDateTime.now());
        post.setStatus(PostStatus.DELETED);
        posts.saveAndFlush(post);
        var response = messaging.messages(threadId, null, null, 30, recipient.getUsername()).getContent().getFirst();
        assertNull(response.getShareTargetId());
        assertFalse(response.getShareMetadata().contains("Current public post"));
        assertTrue(response.getShareMetadata().contains("UNAVAILABLE"));
        assertTrue(messages.existsById(response.getMessageId()));
        assertNotNull(messages.findById(response.getMessageId()).orElseThrow().getShareObject());
    }

    @Test
    @DisplayName("TC-INT-MSG-11: revoking private itinerary grant redacts preview but keeps share history")
    void revokingPrivateItineraryGrantRedactsPreviewButKeepsShareHistory() {
        var category = categories.saveAndFlush(ItineraryCategory.builder()
                .name("Messaging " + UUID.randomUUID()).active(true).build());
        var trip = itineraries.saveAndFlush(Itinerary.builder().user(sender).title("Private destination")
                .location("Private address").totalDays(1).category(category)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build());
        var request = ShareBatchRequest.builder().targetType(ShareTargetType.ITINERARY)
                .targetId(trip.getItineraryId().longValue()).recipientUserIds(List.of(recipient.getUserId())).build();
        var result = messaging.shareContent(request, sender.getUsername());
        assertEquals(1, result.getSuccessCount());
        Long threadId = result.getResults().getFirst().getConversationId();
        assertEquals(trip.getItineraryId().longValue(), messaging.messages(threadId, null, null, 30,
                recipient.getUsername()).getContent().getFirst().getShareTargetId());

        grants.revokeAccess(trip.getItineraryId(), recipient.getUserId(), sender.getUsername());
        entityManager.flush();
        var preview = messaging.messages(threadId, null, null, 30, recipient.getUsername()).getContent().getFirst();
        assertNull(preview.getShareTargetId());
        assertFalse(preview.getShareMetadata().contains("Private destination"));
        assertFalse(preview.getShareMetadata().contains("Private address"));
        assertTrue(messages.existsById(preview.getMessageId()));
    }

    @Test
    @DisplayName("TC-INT-MSG-12: existing purge cascade is blocked by new share foreign key instead of deleting history")
    void existingPurgeCascadeIsBlockedByNewShareForeignKeyInsteadOfDeletingHistory() {
        var result = messaging.shareContent(request("purge-conflict"), sender.getUsername());
        Long messageId = result.getResults().getFirst().getMessageId();
        Long objectId = post.getContentObject().getObjectId();
        assertTrue(messages.existsById(messageId));
        // Persist the share, then detach it so Hibernate's managed-reference validation
        // does not prevent this test from reaching the actual database foreign key.
        entityManager.flush();
        entityManager.clear();
        Post purgeTarget = entityManager.find(Post.class, post.getPostId());
        var failure = assertThrows(jakarta.persistence.PersistenceException.class, () -> {
            entityManager.remove(purgeTarget);
            entityManager.flush();
        });
        assertTrue(failure.toString().toLowerCase().contains("fk_messages_share_object"));
        assertEquals(1, jdbc.queryForObject("select count(*) from messages where message_id=?", Integer.class, messageId));
        assertEquals(1, jdbc.queryForObject("select count(*) from content_objects where object_id=?", Integer.class, objectId));
    }

    private int columnCount(String table) {
        return jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_schema = database() and table_name = ?", Integer.class, table);
    }

    private ShareBatchRequest request(String batch) {
        return ShareBatchRequest.builder().targetType(ShareTargetType.POST).targetId(post.getPostId())
                .recipientUserIds(List.of(recipient.getUserId())).shareBatchId(batch).note("A note").build();
    }

    private User user() {
        String name = "msg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return users.saveAndFlush(User.builder().username(name).handle(name).email(name + "@example.test")
                .password("test-only").fullName(name).status(UserStatus.ACTIVE).role(Role.USER).build());
    }
}
