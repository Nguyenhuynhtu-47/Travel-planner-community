package Travel_Planner.Travel_Planner.unit.community;

import Travel_Planner.Travel_Planner.dto.request.CreateCommentRequest;
import Travel_Planner.Travel_Planner.dto.response.CommentResponse;
import Travel_Planner.Travel_Planner.exception.*;
import org.junit.jupiter.api.BeforeEach;
import java.util.List;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.CommentServiceImpl;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CommentThreadServiceTest {
    @Test
    void blockedViewerCannotReadCommentsForBlockedOwnersItinerary() {
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        UserRepository users = mock(UserRepository.class);
        FriendshipService friendships = mock(FriendshipService.class);
        User owner = user(1, "owner");
        Itinerary itinerary = itinerary(owner);
        when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(itinerary));
        when(users.findByUsername("viewer")).thenReturn(Optional.of(user(2, "viewer")));
        when(friendships.isBlockedBetween(2, 1)).thenReturn(true);
        CommentServiceImpl service = new CommentServiceImpl(comments, itineraries,
                mock(ActivityRepository.class), users, friendships);

        assertThrows(ResourceNotFoundException.class, () -> service.getComments(10, 0, 10, "viewer"));
        verify(comments, never()).pageVisibleRoots(any(), any(), any(), any(Pageable.class));
    }

    @Test
    void replyInheritsContentObjectAndUsesNullRootForRootComment() {
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        UserRepository users = mock(UserRepository.class);
        SocialNotificationService notifications = mock(SocialNotificationService.class);
        User owner = user(1, "owner");
        User author = user(2, "author");
        Itinerary itinerary = itinerary(owner);
        ContentObject object = itinerary.getContentObject();
        when(itineraries.incrementCommentCount(10)).thenReturn(1);
        Comment root = comment(100, owner, object, null, null);
        Comment parentReply = comment(101, author, object, root, root);
        when(comments.findById(101)).thenReturn(Optional.of(parentReply));
        when(itineraries.findById(10)).thenReturn(Optional.of(itinerary));
        when(users.findByUsername("author")).thenReturn(Optional.of(author));
        when(comments.save(any(Comment.class))).thenAnswer(invocation -> {
            Comment saved = invocation.getArgument(0);
            saved.setCommentId(102);
            return saved;
        });
        CommentServiceImpl service = new CommentServiceImpl(comments, itineraries,
                mock(ActivityRepository.class), users, null, notifications);
        CreateCommentRequest request = new CreateCommentRequest();
        request.setContent("Trả lời sâu hơn");

        CommentResponse response = service.createReply(101, request, "author");

        verify(comments).save(argThat(saved -> saved.getParentComment() == parentReply
                && saved.getRootComment() == root && saved.getContentObject() == object
                && "Trả lời sâu hơn".equals(saved.getContent())));
        assertEquals(100, response.getRootCommentId());
        assertEquals(101, response.getParentCommentId());
        verify(itineraries).incrementCommentCount(10);
        verify(notifications).itineraryComment(argThat(saved -> saved.getContentObject() == object));
    }

    @Test
    void privateItineraryCommentsAreNotReadableByActivityId() {
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        ActivityRepository activities = mock(ActivityRepository.class);
        UserRepository users = mock(UserRepository.class);
        Itinerary itinerary = itinerary(user(1, "owner"));
        itinerary.setVisibility(Visibility.PRIVATE);
        Activity activity = activity(77, itinerary, 20);
        when(activities.findById(77)).thenReturn(Optional.of(activity));
        when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(itinerary));
        CommentServiceImpl service = new CommentServiceImpl(comments, itineraries, activities, users);

        assertThrows(ResourceNotFoundException.class, () -> service.getActivityComments(77, 0, 10));
        verify(comments, never()).pageVisibleRoots(any(), any(), any(), any(Pageable.class));
    }

    @Test
    void activityCommentsAreScopedToActivityContentObject() {
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        ActivityRepository activities = mock(ActivityRepository.class);
        Itinerary itinerary = itinerary(user(1, "owner"));
        Activity activity = activity(77, itinerary, 20);
        when(activities.findById(77)).thenReturn(Optional.of(activity));
        when(itineraries.findByIdWithUser(10)).thenReturn(Optional.of(itinerary));
        when(comments.pageVisibleRoots(eq(activity.getContentObject().getObjectId()),
                eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class))).thenReturn(Page.empty());
        CommentServiceImpl service = new CommentServiceImpl(comments, itineraries, activities, mock(UserRepository.class));

        service.getActivityComments(77, 0, 10);

        verify(comments).pageVisibleRoots(eq(activity.getContentObject().getObjectId()),
                eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class));
    }

    @Test
    void rootCommentResponseKeepsLegacyRootIdWithoutPersistingSelfReference() {
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryRepository itineraries;
        Itinerary itinerary = itinerary(user(1, "owner"));
        Comment root = comment(100, itinerary.getUser(), itinerary.getContentObject(), null, null);
        itineraries = mockItineraryRepository(itinerary);
        when(comments.pageVisibleRoots(eq(itinerary.getContentObject().getObjectId()), any(), any(), any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(root)));
        when(comments.countActiveRepliesByRootIds(java.util.List.of(100), CommentStatus.ACTIVE)).thenReturn(java.util.List.of());
        CommentServiceImpl service = new CommentServiceImpl(comments, itineraries,
                mock(ActivityRepository.class), mock(UserRepository.class));

        CommentResponse response = service.getComments(10, 0, 10).getContent().getFirst();

        assertEquals(100, response.getCommentId());
        assertEquals(100, response.getRootCommentId());
        assertNull(root.getRootComment());
    }

    private static ItineraryRepository mockItineraryRepository(Itinerary itinerary) {
        ItineraryRepository repository = mock(ItineraryRepository.class);
        when(repository.findByIdWithUser(10)).thenReturn(Optional.of(itinerary));
        return repository;
    }

    private static User user(int id, String username) {
        return User.builder().userId(id).username(username).fullName(username).role(Role.USER)
                .status(UserStatus.ACTIVE).build();
    }

    private static Itinerary itinerary(User owner) {
        Itinerary itinerary = Itinerary.builder().itineraryId(10).user(owner).visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).commentCount(0).build();
        ContentObject object = new ContentObject(ContentObjectType.ITINERARY);
        object.setObjectId(1000L);
        itinerary.setContentObject(object);
        object.setItinerary(itinerary);
        return itinerary;
    }

    private static Activity activity(int id, Itinerary itinerary, int dayId) {
        ItineraryDay day = new ItineraryDay();
        day.setDayId(dayId);
        day.setItinerary(itinerary);
        Activity activity = new Activity();
        activity.setActivityId(id);
        activity.setItineraryDay(day);
        ContentObject object = new ContentObject(ContentObjectType.ACTIVITY);
        object.setObjectId((long) id + 1000);
        object.setActivity(activity);
        activity.setContentObject(object);
        return activity;
    }

    private static Comment comment(int id, User author, ContentObject object, Comment parent, Comment root) {
        Comment comment = new Comment();
        comment.setCommentId(id);
        comment.setUser(author);
        comment.setContentObject(object);
        comment.setParentComment(parent);
        comment.setRootComment(root);
        comment.setStatus(CommentStatus.ACTIVE);
        comment.setContent("text");
        return comment;
    }

    private CommentRepository commentStore;
    private ItineraryRepository tripStore;
    private ActivityRepository activityStore;
    private UserRepository accountStore;
    private SocialNotificationService push;
    private CommentServiceImpl commentService;
    private Itinerary trip;
    private User author;
    private Comment root;
    @BeforeEach void prepareBusinessFixture() {
        commentStore=mock(CommentRepository.class);tripStore=mock(ItineraryRepository.class);
        activityStore=mock(ActivityRepository.class);accountStore=mock(UserRepository.class);push=mock(SocialNotificationService.class);
        commentService=new CommentServiceImpl(commentStore,tripStore,activityStore,accountStore,null,push);
        author=user(2,"author");trip=itinerary(user(1,"owner"));root=comment(100,author,trip.getContentObject(),null,null);
    }
    private void target() {
        when(tripStore.findByIdWithUser(10)).thenReturn(Optional.of(trip));
        when(tripStore.findById(10)).thenReturn(Optional.of(trip));
        when(accountStore.findByUsername("author")).thenReturn(Optional.of(author));
        when(commentStore.findById(100)).thenReturn(Optional.of(root));
        when(commentStore.save(any())).thenAnswer(i->i.getArgument(0));
    }
    private CreateCommentRequest text(String content) {var request=new CreateCommentRequest();request.setContent(content);return request;}
    @Test void itineraryRootCreationTrimsContentAndCountsOnlyAfterSave() {
        target();when(tripStore.incrementCommentCount(10)).thenReturn(1);
        var response=commentService.createComment(10,text("  New root  "),"author");
        assertEquals("New root",response.getContent());assertEquals("ITINERARY",response.getTargetType());
        var captured=org.mockito.ArgumentCaptor.forClass(Comment.class);var order=inOrder(commentStore,tripStore,push);
        order.verify(tripStore).findByIdWithUser(10);order.verify(commentStore).save(captured.capture());
        order.verify(tripStore).incrementCommentCount(10);order.verify(push).itineraryComment(captured.getValue());
        assertNull(captured.getValue().getParentComment());assertNull(captured.getValue().getRootComment());
        assertSame(trip.getContentObject(),captured.getValue().getContentObject());
    }
    @Test void invalidContentAndInactivePrincipalCannotWrite() {
        target();
        assertThrows(BadRequestException.class,()->commentService.createComment(10,null,"author"));
        assertThrows(BadRequestException.class,()->commentService.createComment(10,text(null),"author"));
        assertThrows(BadRequestException.class,()->commentService.createComment(10,text(" "),"author"));
        assertThrows(BadRequestException.class,()->commentService.createComment(10,text("x".repeat(2001)),"author"));
        assertThrows(UnauthorizedException.class,()->commentService.createComment(10,text("text"),null));
        author.setStatus(UserStatus.BANNED);
        assertThrows(UnauthorizedException.class,()->commentService.createComment(10,text("text"),"author"));
        verify(commentStore,never()).save(any());verifyNoInteractions(push);
    }
    @Test void lostPublicTargetDuringCounterUpdateNeverSendsNotification() {
        target();assertThrows(ResourceNotFoundException.class,()->commentService.createComment(10,text("new"),"author"));
        verifyNoInteractions(push);
    }
    @Test void activityRootCreationDoesNotChangeItineraryCommentCounter() {
        target();var activity=activity(77,trip,20);when(activityStore.findById(77)).thenReturn(Optional.of(activity));
        var response=commentService.createActivityComment(77,text(" activity "),"author");
        assertEquals("ACTIVITY",response.getTargetType());assertEquals(77,response.getTargetId());
        verify(tripStore,never()).incrementCommentCount(any());verify(push).itineraryComment(any());
    }
    @Test void authorCanEditButForeignUserCannotEditOrDelete() {
        target();var response=commentService.updateComment(100,text(" edited "),"author");
        assertEquals("edited",response.getContent());assertEquals(CommentStatus.ACTIVE,root.getStatus());
        when(accountStore.findByUsername("other")).thenReturn(Optional.of(user(3,"other")));
        assertThrows(UnauthorizedException.class,()->commentService.updateComment(100,text("attack"),"other"));
        assertThrows(UnauthorizedException.class,()->commentService.deleteComment(100,"other"));
        assertEquals("edited",root.getContent());verifyNoInteractions(push);
    }
    @Test void softDeletionRetainsRelationshipAndIsIdempotent() {
        target();commentService.deleteComment(100,"author");
        assertEquals(CommentStatus.DELETED,root.getStatus());assertEquals("",root.getContent());
        assertSame(trip.getContentObject(),root.getContentObject());
        commentService.deleteComment(100,"author");verify(commentStore,times(1)).save(root);
        verify(tripStore,times(1)).decrementCommentCount(10);verify(commentStore,never()).delete(any(Comment.class));
        assertThrows(ResourceNotFoundException.class,()->commentService.updateComment(100,text("restore"),"author"));
    }
    @Test void adminCanDeleteActivityReplyWithoutChangingItineraryCount() {
        target();var activity=activity(77,trip,20);root.setContentObject(activity.getContentObject());
        var admin=user(9,"admin");admin.setRole(Role.ADMIN);when(accountStore.findByUsername("admin")).thenReturn(Optional.of(admin));
        commentService.deleteComment(100,"admin");assertEquals(CommentStatus.DELETED,root.getStatus());
        verify(tripStore,never()).decrementCommentCount(any());
    }
    @Test void replyRejectsDeletedParentAndCrossObjectOrCyclicAncestry() {
        target();root.setStatus(CommentStatus.DELETED);
        assertThrows(ResourceNotFoundException.class,()->commentService.createReply(100,text("new"),"author"));
        root.setStatus(CommentStatus.ACTIVE);root.setParentComment(root);
        assertThrows(BadRequestException.class,()->commentService.createReply(100,text("new"),"author"));
        var foreign=comment(200,author,new ContentObject(ContentObjectType.ITINERARY),null,null);
        foreign.getContentObject().setObjectId(2000L);root.setParentComment(foreign);
        assertThrows(BadRequestException.class,()->commentService.createReply(100,text("new"),"author"));
        verify(commentStore,never()).save(any());
    }
    @Test void rootsUseStableDescendingPaginationAndBatchReplyCountsIncludingTombstones() {
        target();root.setStatus(CommentStatus.DELETED);
        when(commentStore.pageVisibleRoots(any(),any(),any(),any())).thenAnswer(i->new org.springframework.data.domain.PageImpl<>(List.of(root),i.getArgument(3),1));
        when(commentStore.countActiveRepliesByRootIds(List.of(100),CommentStatus.ACTIVE))
                .thenReturn(java.util.Collections.singletonList(new Object[]{100,2L}));
        var result=commentService.getComments(10,-1,100);
        assertEquals(0,result.getPageNumber());assertEquals(50,result.getPageSize());assertEquals(2,result.getContent().getFirst().getReplyCount());
        assertTrue(result.getContent().getFirst().isDeleted());assertNotEquals("text",result.getContent().getFirst().getContent());
        var page=org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(commentStore).pageVisibleRoots(any(),any(),any(),page.capture());
        assertTrue(page.getValue().getSort().getOrderFor("commentId").isDescending());
    }
    @Test void replyReadKeepsAscendingThreadOrderAndDefaultPageSize() {
        target();when(commentStore.pageThreadReplies(any(),any(),any(),any(),any())).thenAnswer(i->Page.empty(i.getArgument(4)));
        var result=commentService.getReplies(100,0,0);assertEquals(10,result.getPageSize());
        var page=org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(commentStore).pageThreadReplies(eq(1000L),eq(100),eq(CommentStatus.ACTIVE),eq(CommentStatus.DELETED),page.capture());
        assertTrue(page.getValue().getSort().getOrderFor("commentId").isAscending());
    }
}
