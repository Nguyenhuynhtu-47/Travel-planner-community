package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.dto.request.CreateCommentRequest;
import Travel_Planner.Travel_Planner.dto.response.CommentResponse;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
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
}
