package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.ItineraryServiceImpl;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ActivityCommentPreservationTest {
    @Test
    void deletingDaySoftDeletesParentAndKeepsChildActivityCommentAttached() {
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        ItineraryDayRepository days = mock(ItineraryDayRepository.class);
        ActivityRepository activities = mock(ActivityRepository.class);
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryServiceImpl service = new ItineraryServiceImpl(itineraries, mock(RatingRepository.class), days,
                activities, mock(UserRepository.class), mock(PlaceRepository.class), mock(FavoriteRepository.class),
                mock(SavedItineraryRepository.class), comments);

        User owner = User.builder().userId(1).username("owner").build();
        Itinerary itinerary = Itinerary.builder().itineraryId(10).user(owner).totalDays(2)
                .status(ItineraryStatus.ACTIVE).budget(new BigDecimal("25.00")).build();
        ItineraryDay day = new ItineraryDay();
        day.setDayId(20);
        day.setDayNumber(1);
        day.setItinerary(itinerary);
        ItineraryDay activeDay = new ItineraryDay();
        activeDay.setDayId(21);
        activeDay.setDayNumber(2);
        activeDay.setItinerary(itinerary);
        Activity child = Activity.builder().activityId(7).itineraryDay(day).displayOrder(1).build();
        ContentObject object = new ContentObject(ContentObjectType.ACTIVITY);
        object.setObjectId(70L);
        object.setActivity(child);
        child.setContentObject(object);
        Comment comment = new Comment();
        comment.setContentObject(object);
        comment.setContent("Giữ nguyên bình luận của hoạt động");

        when(itineraries.findByIdForUpdate(10)).thenReturn(Optional.of(itinerary));
        when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(activeDay));
        when(days.countByItinerary_ItineraryId(10)).thenReturn(1L);
        when(activities.sumCostByItineraryId(10)).thenReturn(BigDecimal.ZERO);

        service.deleteDay(10, 20, "owner");

        assertNotNull(day.getDeletedAt());
        assertEquals("Giữ nguyên bình luận của hoạt động", comment.getContent());
        assertSame(object, comment.getContentObject());
        assertEquals(1, itinerary.getTotalDays());
        assertEquals(1, day.getDayNumber(), "The soft-deleted day keeps its former order");
        assertEquals(1, activeDay.getDayNumber(), "Active days are renumbered independently");
        verify(days).saveAndFlush(day);
        verify(comments, never()).deleteByContentObject_ObjectId(any());
        verify(activities, never()).delete(any());
    }

    @Test
    void deletingActivitySoftDeletesItAndLeavesItsCommentThreadInPlace() {
        ItineraryRepository itineraries = mock(ItineraryRepository.class);
        ItineraryDayRepository days = mock(ItineraryDayRepository.class);
        ActivityRepository activities = mock(ActivityRepository.class);
        CommentRepository comments = mock(CommentRepository.class);
        ItineraryServiceImpl service = new ItineraryServiceImpl(itineraries, mock(RatingRepository.class), days,
                activities, mock(UserRepository.class), mock(PlaceRepository.class), mock(FavoriteRepository.class),
                mock(SavedItineraryRepository.class), comments);

        User owner = User.builder().userId(1).username("owner").build();
        Itinerary itinerary = Itinerary.builder().itineraryId(10).user(owner).status(ItineraryStatus.ACTIVE)
                .budget(new BigDecimal("25.00")).build();
        ItineraryDay day = new ItineraryDay();
        day.setDayId(20);
        day.setItinerary(itinerary);
        Activity activity = Activity.builder().activityId(7).itineraryDay(day).displayOrder(1).build();
        Activity activeActivity = Activity.builder().activityId(8).itineraryDay(day).displayOrder(2).build();
        ContentObject object = new ContentObject(ContentObjectType.ACTIVITY);
        object.setObjectId(70L);
        object.setActivity(activity);
        activity.setContentObject(object);
        Comment comment = new Comment();
        comment.setCommentId(99);
        comment.setContentObject(object);
        comment.setContent("Giữ nguyên chuỗi thảo luận");
        comment.setStatus(CommentStatus.ACTIVE);

        when(itineraries.findByIdForUpdate(10)).thenReturn(Optional.of(itinerary));
        when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        when(activities.findByActivityIdAndItineraryDay_DayId(7, 20)).thenReturn(Optional.of(activity));
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activeActivity));
        when(activities.sumCostByItineraryId(10)).thenReturn(BigDecimal.ZERO);

        service.deleteActivity(10, 20, 7, "owner");

        assertNotNull(activity.getDeletedAt());
        assertEquals(1, activity.getDisplayOrder(), "The soft-deleted activity keeps its former order");
        assertEquals(1, activeActivity.getDisplayOrder(), "Active activities are renumbered independently");
        assertEquals(70L, comment.getContentObject().getObjectId());
        assertEquals("Giữ nguyên chuỗi thảo luận", comment.getContent());
        assertEquals(CommentStatus.ACTIVE, comment.getStatus());
        verify(activities).saveAndFlush(activity);
        verify(comments, never()).save(any());
        verify(comments, never()).delete(any());
        verify(comments, never()).deleteByContentObject_ObjectId(any());
        assertEquals(BigDecimal.ZERO, itinerary.getBudget());
    }
}
