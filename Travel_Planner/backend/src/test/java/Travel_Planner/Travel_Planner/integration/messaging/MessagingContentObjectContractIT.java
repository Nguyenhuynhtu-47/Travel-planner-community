package Travel_Planner.Travel_Planner.integration.messaging;

import Travel_Planner.Travel_Planner.service.impl.MessagingServiceImpl;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MessagingContentObjectContractIT {
    private final PostRepository posts = mock(PostRepository.class);
    private final ItineraryRepository itineraries = mock(ItineraryRepository.class);
    private final PostMediaRepository media = mock(PostMediaRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private MessagingServiceImpl service;
    private final UserRepository users = mock(UserRepository.class);
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final Travel_Planner.Travel_Planner.service.FriendshipService friendships = mock(Travel_Planner.Travel_Planner.service.FriendshipService.class);

    @BeforeEach
    void setUp() {
        service = new MessagingServiceImpl(users, conversations, messages,
                mock(ConversationReadStateRepository.class), friendships,
                mock(Travel_Planner.Travel_Planner.service.ChatRateLimiter.class),
                mock(org.springframework.context.ApplicationEventPublisher.class), 4000,
                itineraries, posts, media,
                mock(Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService.class), json);
    }

    @Test
    @DisplayName("TC-INT-MSG-01: derives recipient in both directions and rejects foreign requester")
    void derivesRecipientInBothDirectionsAndRejectsForeignRequester() {
        User low = User.builder().userId(5).build();
        User high = User.builder().userId(9).build();
        Conversation thread = new Conversation();
        thread.setUserLow(low);
        thread.setUserHigh(high);
        thread.setRequester(high);
        assertSame(low, thread.getRequestRecipient());
        thread.setRequester(low);
        assertSame(high, thread.getRequestRecipient());
        thread.setRequester(null);
        assertNull(thread.getRequestRecipient());
        thread.setRequester(User.builder().userId(10).build());
        assertThrows(IllegalStateException.class, thread::getRequestRecipient);
    }

    @Test
    @DisplayName("TC-INT-MSG-02: repeated shares resolve current preview once per content and keep business id")
    void repeatedSharesResolveCurrentPreviewOncePerContentAndKeepBusinessId() throws Exception {
        ContentObject object = object(501L, ContentObjectType.POST);
        User author = User.builder().userId(1).fullName("Author").status(UserStatus.ACTIVE).build();
        Post post = Post.builder().postId(25L).contentObject(object).author(author)
                .content("Updated content").status(PostStatus.ACTIVE).build();
        when(posts.findSharedPostsVisibleTo(Set.of(501L), 2)).thenReturn(List.of(post));
        Message first = share(object);
        Message second = share(object);

        var resolved = previews(List.of(first, second), 2);

        assertEquals(25L, resolved.getFirst().getShareTargetId());
        assertEquals("Updated content", json.readTree(resolved.getFirst().getShareMetadata()).get("subtitle").asText());
        verify(posts, times(1)).findSharedPostsVisibleTo(Set.of(501L), 2);
        verify(media, times(1)).findByPostIdsWithAsset(List.of(25L));
        verifyNoInteractions(itineraries);
        verify(posts, never()).save(any());
    }

    @Test
    @DisplayName("TC-INT-MSG-03: revoked hidden or private content returns no sensitive preview or navigation id")
    void revokedHiddenOrPrivateContentReturnsNoSensitivePreviewOrNavigationId() throws Exception {
        ContentObject object = object(502L, ContentObjectType.ITINERARY);
        when(itineraries.findSharedItinerariesVisibleTo(Set.of(502L), 2)).thenReturn(List.of());

        var resolved = previews(List.of(share(object)), 2).getFirst();

        assertNull(resolved.getShareTargetId());
        assertEquals("ITINERARY", resolved.getShareTargetType());
        var preview = json.readTree(resolved.getShareMetadata());
        assertEquals("UNAVAILABLE", preview.get("status").asText());
        assertTrue(preview.get("coverImage").isNull());
        assertTrue(preview.get("authorName").isNull());
        verifyNoInteractions(posts, media);
    }

    @Test
    @DisplayName("TC-INT-MSG-04: itinerary preview uses current title and original itinerary id")
    void itineraryPreviewUsesCurrentTitleAndOriginalItineraryId() throws Exception {
        ContentObject object = object(502L, ContentObjectType.ITINERARY);
        Itinerary trip = Itinerary.builder().itineraryId(30).contentObject(object).title("Renamed trip")
                .user(User.builder().userId(1).handle("owner").build()).totalDays(2)
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build();
        when(itineraries.findSharedItinerariesVisibleTo(Set.of(502L), 2)).thenReturn(List.of(trip));

        var resolved = previews(List.of(share(object)), 2).getFirst();

        assertEquals(30L, resolved.getShareTargetId());
        assertEquals("Renamed trip", json.readTree(resolved.getShareMetadata()).get("title").asText());
        assertSame(object, trip.getContentObject());
    }

    @Test
    @DisplayName("TC-INT-MSG-05: text does not load or create any content")
    void textDoesNotLoadOrCreateAnyContent() {
        assertNull(previews(List.of(new Message()), 2).getFirst().getShareMetadata());
        verifyNoInteractions(posts, itineraries, media);
    }

    @Test
    @DisplayName("TC-INT-MSG-06: validates existing share object without cascading persistence or deletion")
    void validatesExistingShareObjectWithoutCascadingPersistenceOrDeletion() throws Exception {
        var validate = Message.class.getDeclaredMethod("validateShare");
        validate.setAccessible(true);
        Message message = share(object(503L, ContentObjectType.ACTIVITY));
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> validate.invoke(message));
        message.setShareObject(object(null, ContentObjectType.POST));
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> validate.invoke(message));
        message.setShareObject(object(501L, ContentObjectType.POST));
        assertDoesNotThrow(() -> validate.invoke(message));
        message.setMessageType(MessageType.TEXT);
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> validate.invoke(message));
        var relationship = Message.class.getDeclaredField("shareObject").getAnnotation(jakarta.persistence.ManyToOne.class);
        assertEquals(0, relationship.cascade().length);
        assertEquals(jakarta.persistence.FetchType.LAZY, relationship.fetch());
    }

    @Test
    @DisplayName("TC-INT-MSG-07: hibernate compiles mappings and messaging queries without opening adatabase")
    void hibernateCompilesMappingsAndMessagingQueriesWithoutOpeningADatabase() throws Exception {
        var registry = new org.hibernate.boot.registry.StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.MySQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try {
            var sources = new org.hibernate.boot.MetadataSources(registry);
            var scanner = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(jakarta.persistence.Entity.class));
            for (var candidate : scanner.findCandidateComponents("Travel_Planner.Travel_Planner.model")) {
                sources.addAnnotatedClass(Class.forName(candidate.getBeanClassName()));
            }
            var metadata = sources.buildMetadata();
            assertEquals(12, metadata.getEntityBinding(Conversation.class.getName()).getTable().getColumns().size());
            assertEquals(11, metadata.getEntityBinding(Message.class.getName()).getTable().getColumns().size());
            assertEquals(3, metadata.getEntityBinding(ContentObject.class.getName()).getTable().getColumns().size());
            try (var factory = (org.hibernate.engine.spi.SessionFactoryImplementor) metadata.buildSessionFactory()) {
                for (Class<?> repository : List.of(ConversationRepository.class, MessageRepository.class,
                        PostRepository.class, ItineraryRepository.class)) {
                    for (var method : repository.getDeclaredMethods()) {
                        var query = method.getAnnotation(org.springframework.data.jpa.repository.Query.class);
                        if (query != null && !query.nativeQuery()) {
                            assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.value(), null),
                                    repository.getSimpleName() + "." + method.getName());
                        }
                    }
                }
            }
        } finally {
            org.hibernate.boot.registry.StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    private List<Travel_Planner.Travel_Planner.dto.response.MessageResponse> previews(List<Message> input, Integer viewerId) {
        User sender = User.builder().userId(1).handle("sender").status(UserStatus.ACTIVE).build();
        User viewer = User.builder().userId(viewerId).username("viewer").status(UserStatus.ACTIVE).build();
        Conversation thread = new Conversation();
        thread.setConversationId(1L);
        thread.setUserLow(sender);
        thread.setUserHigh(viewer);
        thread.setStatus(ConversationStatus.ACCEPTED);
        for (int index = 0; index < input.size(); index++) {
            Message message = input.get(index);
            message.setMessageId((long) index + 1);
            message.setSequenceNumber((long) index + 1);
            message.setConversation(thread);
            message.setSender(sender);
            message.setContent("");
        }
        when(users.findByUsername("viewer")).thenReturn(java.util.Optional.of(viewer));
        when(conversations.findById(1L)).thenReturn(java.util.Optional.of(thread));
        when(friendships.canContinueConversation(viewerId, 1)).thenReturn(true);
        when(messages.findVisibleLatest(eq(1L), eq(viewerId), any())).thenReturn(new java.util.ArrayList<>(input));
        return service.messages(1L, null, null, 30, "viewer").getContent();
    }

    private ContentObject object(Long id, ContentObjectType type) {
        ContentObject result = new ContentObject(type);
        result.setObjectId(id);
        return result;
    }

    private Message share(ContentObject object) {
        Message message = new Message();
        message.setMessageType(MessageType.SHARE);
        message.setShareObject(object);
        return message;
    }
}
