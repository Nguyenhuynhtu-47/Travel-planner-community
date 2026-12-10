package Travel_Planner.Travel_Planner.unit.itinerary;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.ItineraryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ItineraryServiceTest {
    @Mock PlaceRepository places;
    @Mock RatingRepository ratings;
    @Mock FavoriteRepository favorites;
    @Mock SavedItineraryRepository saved;
    @Mock ItineraryRepository itineraries;
    @Mock ItineraryDayRepository days;
    @Mock ActivityRepository activities;
    @Mock UserRepository users;
    @Mock ItineraryCategoryRepository categories;
    @Mock CommentRepository comments;
    ItineraryServiceImpl service;
    User owner;
    Itinerary trip;
    ItineraryDay day;

    @BeforeEach void setUp() {
        service = new ItineraryServiceImpl(itineraries, ratings, days, activities,
                users, places, favorites,
                saved, comments, null, null, null, categories);
        owner = User.builder().userId(1).username("owner").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).user(owner).totalDays(2).status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC).budget(new BigDecimal("100.00")).build();
        day = ItineraryDay.builder().dayId(20).dayNumber(1).itinerary(trip).build();
    }

    private void owned() { when(itineraries.findByIdForUpdate(10)).thenReturn(Optional.of(trip)); }
    private void scopedDay() { owned(); when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day)); }
    private Activity activity(int id, int order) {
        var a = Activity.builder().activityId(id).itineraryDay(day).displayOrder(order).visited(true).build();
        var object = new ContentObject(ContentObjectType.ACTIVITY); object.setObjectId((long) id); a.setContentObject(object);
        return a;
    }

    @ParameterizedTest
    @ValueSource(strings = {"addDay", "updateDay", "deleteDay", "addActivity", "updateActivity", "deleteActivity", "reorder"})
    void dayAndActivityMutationsRejectForeignOwnerBeforeLoadingChildren(String operation) {
        owned();
        assertThrows(ForbiddenException.class, () -> invokeChildMutation(operation, "visitor"));
        verifyNoInteractions(days, activities, places, comments);
    }

    private void invokeChildMutation(String operation, String username) {
        switch (operation) {
            case "addDay" -> service.addDay(10, null, username);
            case "updateDay" -> service.updateDay(10, 20, null, username);
            case "deleteDay" -> service.deleteDay(10, 20, username);
            case "addActivity" -> service.addActivity(10, 20, CreateActivityRequest.builder().name("Visit").build(), username);
            case "updateActivity" -> service.updateActivity(10, 20, 1, UpdateActivityRequest.builder().name("Visit").build(), username);
            case "deleteActivity" -> service.deleteActivity(10, 20, 1, username);
            case "reorder" -> service.reorderActivities(10, 20, List.of(new ReorderActivityItem(1, 1)), username);
            default -> throw new IllegalArgumentException(operation);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"updateDay", "deleteDay", "addActivity", "updateActivity", "deleteActivity", "reorder"})
    void missingOrForeignDayFailsBeforeLoadingOrMutatingActivities(String operation) {
        owned();
        assertThrows(ResourceNotFoundException.class, () -> invokeChildMutation(operation, "owner"));
        verify(days).findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10);
        verifyNoInteractions(activities, places, comments);
        verify(itineraries, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"updateActivity", "deleteActivity"})
    void missingOrForeignActivityCannotChangeDayOrBudget(String operation) {
        scopedDay();
        assertThrows(ResourceNotFoundException.class, () -> invokeChildMutation(operation, "owner"));
        verify(activities).findByActivityIdAndItineraryDay_DayId(1, 20);
        verify(activities, never()).save(any());
        verify(activities, never()).saveAndFlush(any());
        verify(itineraries, never()).save(any());
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
    }

    @Test
    void nullIdentifiersAndEmptyReorderFailBeforeRepositoryAccess() {
        assertThrows(BadRequestException.class, () -> service.addDay(null, null, "owner"));
        assertThrows(BadRequestException.class, () -> service.updateDay(10, null, null, "owner"));
        assertThrows(BadRequestException.class, () -> service.deleteDay(null, 20, "owner"));
        assertThrows(BadRequestException.class, () -> service.addActivity(10, null, null, "owner"));
        assertThrows(BadRequestException.class, () -> service.updateActivity(10, 20, null, null, "owner"));
        assertThrows(BadRequestException.class, () -> service.deleteActivity(10, null, 1, "owner"));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20, null, "owner"));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20, List.of(), "owner"));
        verifyNoInteractions(itineraries, days, activities);
    }

    @Test
    void reorderRequiresCompleteDayWithoutMutatingSubmittedSubset() {
        scopedDay();
        Activity first = activity(1, 1);
        Activity second = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first, second));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 2)), "owner"));
        assertEquals(1, first.getDisplayOrder());
        assertEquals(2, second.getDisplayOrder());
        verify(activities, never()).save(any());
        verify(activities, never()).flush();
    }

    @Test
    void ownerCanResetVisitedOnPrivateHiddenItineraryWithoutChangingCostOrBudget() {
        scopedDay();
        trip.setVisibility(Visibility.PRIVATE);
        trip.setStatus(ItineraryStatus.HIDDEN);
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        Activity existing = activity(1, 1);
        existing.setCost(new BigDecimal("50000"));
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing));
        when(activities.updateVisitedStatus(1, false)).thenReturn(1);
        assertFalse(service.updateActivityVisitStatus(10, 20, 1, false, "owner").getVisited());
        assertEquals(new BigDecimal("50000"), existing.getCost());
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
        verify(activities, never()).save(any());
        verify(itineraries, never()).save(any());
    }

    @Test
    void visitRequiresActiveAuthenticatedAccountAndExistingParent() {
        assertThrows(UnauthorizedException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, null));
        assertThrows(BadRequestException.class, () -> service.updateActivityVisitStatus(10, null, 1, true, "owner"));
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"));
        owned();
        assertThrows(UnauthorizedException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "missing"));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        owner.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"));
        owner.setStatus(UserStatus.ACTIVE);
        trip.setDeletedAt(LocalDateTime.now());
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"));
        verifyNoInteractions(days, activities);
    }

    @Test
    void paidActivityUpdateCanBecomeFreePreservingThenClearingItsImage() {
        scopedDay();
        Activity existing = activity(1, 1);
        existing.setCost(new BigDecimal("25000"));
        existing.setImageUrl("https://res.cloudinary.com/demo/image/upload/original.jpg");
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing));
        when(activities.save(existing)).thenReturn(existing);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("30000"), BigDecimal.ZERO);
        String image = "https://res.cloudinary.com/demo/image/upload/new.jpg";
        var paid = UpdateActivityRequest.builder().name(" Museum ").description(" Entry ")
                .cost(new BigDecimal("30000")).imageUrl(image).build();
        assertEquals(image, service.updateActivity(10, 20, 1, paid, "owner").getImageUrl());
        assertEquals(new BigDecimal("30000"), trip.getBudget());
        var free = UpdateActivityRequest.builder().name("Museum").cost(BigDecimal.ZERO).imageUrl(" ").build();
        var response = service.updateActivity(10, 20, 1, free, "owner");
        assertEquals(BigDecimal.ZERO, response.getCost());
        assertNull(response.getImageUrl());
        assertEquals(BigDecimal.ZERO, trip.getBudget());
        verify(activities, times(2)).flush();
        verify(itineraries, times(2)).save(trip);
    }

    @Test
    void catalogActivityLinkIsSavedOnceAndRetainedSnapshotSurvivesCatalogChanges() {
        var links = mock(ItineraryPlaceRepository.class);
        service = new ItineraryServiceImpl(itineraries, ratings, days, activities, users, places,
                favorites, saved, comments, links, null, null, categories);
        scopedDay();
        Place place = Place.builder().placeId(7L).name("Museum").address("Town")
                .latitude(BigDecimal.ONE).longitude(BigDecimal.TEN).status(PlaceStatus.ACTIVE).build();
        when(places.findById(7L)).thenReturn(Optional.of(place));
        when(activities.save(any())).thenAnswer(call -> {
            Activity value = call.getArgument(0);
            value.setActivityId(1);
            value.getContentObject().setObjectId(1L);
            return value;
        });
        service.addActivity(10, 20, CreateActivityRequest.builder().name("Visit").canonicalPlaceId(7L).build(), "owner");
        var capture = org.mockito.ArgumentCaptor.forClass(ItineraryPlace.class);
        verify(links).save(capture.capture());
        assertSame(trip, capture.getValue().getItinerary());
        assertSame(place, capture.getValue().getPlace());
        Activity existing = activity(1, 1);
        existing.setPlace(place);
        existing.setLatitude(BigDecimal.ONE);
        existing.setLongitude(BigDecimal.TEN);
        existing.setLocationName("Original name");
        existing.setLocationAddress("Original address");
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing));
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10, 7L)).thenReturn(true);
        place.setStatus(PlaceStatus.HIDDEN);
        place.setLatitude(new BigDecimal("2"));
        var response = service.updateActivity(10, 20, 1, UpdateActivityRequest.builder().name("Visit")
                .canonicalPlaceId(7L).locationName(" Display name ").locationAddress(" Display address ").build(), "owner");
        assertEquals(BigDecimal.ONE, response.getLatitude());
        assertEquals(BigDecimal.TEN, response.getLongitude());
        assertEquals("Display name", response.getLocationName());
        assertEquals("Display address", response.getLocationAddress());
        verify(links, times(1)).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"catalogCoordinates", "latitudeOnly", "longitudeOnly", "latitudeBounds",
            "longitudeBounds", "nameLength", "addressLength", "placeIdLength", "providerLength",
            "customWithoutCoordinates", "missingCatalog", "imageLength"})
    void invalidActivityLocationCannotPersistOrRecalculateBudget(String invalid) {
        scopedDay();
        var request = CreateActivityRequest.builder().name("Visit")
                .latitude(BigDecimal.ZERO).longitude(BigDecimal.ZERO).build();
        switch (invalid) {
            case "catalogCoordinates" -> request.setCanonicalPlaceId(7L);
            case "latitudeOnly" -> request.setLongitude(null);
            case "longitudeOnly" -> request.setLatitude(null);
            case "latitudeBounds" -> request.setLatitude(new BigDecimal("91"));
            case "longitudeBounds" -> request.setLongitude(new BigDecimal("181"));
            case "nameLength" -> request.setLocationName("n".repeat(151));
            case "addressLength" -> request.setLocationAddress("a".repeat(256));
            case "placeIdLength" -> request.setPlaceId("p".repeat(101));
            case "providerLength" -> request.setLocationProvider("p".repeat(31));
            case "customWithoutCoordinates" -> {
                request.setLatitude(null);
                request.setLongitude(null);
                request.setLocationName("Museum");
            }
            case "missingCatalog" -> {
                request.setLatitude(null);
                request.setLongitude(null);
                request.setCanonicalPlaceId(7L);
            }
            case "imageLength" -> request.setImageUrl("a".repeat(501));
            default -> throw new IllegalArgumentException(invalid);
        }
        if (invalid.equals("missingCatalog")) {
            assertThrows(ResourceNotFoundException.class, () -> service.addActivity(10, 20, request, "owner"));
        } else {
            assertThrows(BadRequestException.class, () -> service.addActivity(10, 20, request, "owner"));
        }
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
        verify(activities, never()).save(any());
        verify(activities, never()).sumCostByItineraryId(anyInt());
        verify(itineraries, never()).save(any());
    }

    @Test
    void activityRequestConstraintsRejectBlankNamesAndNegativeCostButAllowZeroCost() {
        // @Valid on the controller enforces these request constraints; a direct service call
        // deliberately does not simulate MVC validation or claim an HTTP integration result.
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var create = CreateActivityRequest.builder().name(" ").cost(new BigDecimal("-1")).build();
            var update = UpdateActivityRequest.builder().name(" ").cost(new BigDecimal("-1")).build();
            for (Object request : List.of(create, update)) {
                var invalidFields = validator.validate(request).stream()
                        .map(error -> error.getPropertyPath().toString()).collect(java.util.stream.Collectors.toSet());
                assertEquals(Set.of("name", "cost"), invalidFields);
            }
            create.setName("Visit");
            create.setCost(BigDecimal.ZERO);
            update.setName("Visit");
            update.setCost(BigDecimal.ZERO);
            assertTrue(validator.validate(create).isEmpty());
            assertTrue(validator.validate(update).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void visitedUpdateCannotUseMissingOrForeignChild(boolean dayExists) {
        owned();
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        if (dayExists) {
            when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        }
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"));
        verify(activities, never()).updateVisitedStatus(anyInt(), anyBoolean());
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" "})
    void createRejectsMissingPrincipalBeforeAnyPersistence(String username) {
        assertThrows(UnauthorizedException.class, () -> service.createItinerary(new CreateItineraryRequest(), username));
        verifyNoInteractions(itineraries, days, activities, users, categories);
    }

    @Test void createRejectsBannedAccountBeforeLookingUpCategory() {
        owner.setStatus(UserStatus.BANNED); when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        assertThrows(ForbiddenException.class, () -> service.createItinerary(new CreateItineraryRequest(), "owner"));
        verifyNoInteractions(categories, itineraries, days);
    }

    @Test void createUsesZeroBudgetAndPrivateDefaultAndCreatesIndependentOrderedDays() {
        var category = ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.save(any())).thenAnswer(i -> { Itinerary t = i.getArgument(0); t.setItineraryId(10); return t; });
        when(days.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = CreateItineraryRequest.builder().title("  Weekend  ").location("  Hanoi  ")
                .categoryId(7L).totalDays(2).budget(new BigDecimal("999")).build();
        var response = service.createItinerary(request, "owner");
        assertEquals(BigDecimal.ZERO, response.getBudget());
        assertEquals("PRIVATE", response.getVisibility());
        assertEquals("Weekend", response.getTitle());
        assertEquals("Hanoi", response.getLocation());
        assertEquals(List.of(1, 2), response.getDays().stream().map(d -> d.getDayNumber()).toList());
        var captor = org.mockito.ArgumentCaptor.forClass(ItineraryDay.class);
        verify(days, times(2)).save(captor.capture());
        assertNotSame(captor.getAllValues().get(0), captor.getAllValues().get(1));
        assertSame(captor.getAllValues().get(0).getItinerary(), captor.getAllValues().get(1).getItinerary());
        assertEquals(0, response.getViewCount()); assertEquals(0, response.getReuseCount());
    }

    @Test void createRejectsInactiveCategoryWithoutSavingAnything() {
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(ItineraryCategory.builder().active(false).build()));
        var request = CreateItineraryRequest.builder().title("Trip").location("Hanoi").totalDays(1).categoryId(7L).build();
        assertThrows(BadRequestException.class, () -> service.createItinerary(request, "owner"));
        verifyNoInteractions(itineraries, days);
    }

    @Test void ownerDeletionSoftDeletesOnlyItinerary() {
        owned();
        service.deleteItinerary(10, "owner");
        assertEquals(ItineraryStatus.DELETED, trip.getStatus()); assertNotNull(trip.getDeletedAt());
        verify(itineraries).save(trip); verifyNoInteractions(days, activities, comments);
        verify(itineraries, never()).delete(any(Itinerary.class));
    }

    @Test void foreignOwnerCannotChangeDayOrBudget() {
        owned();
        assertThrows(ForbiddenException.class, () -> service.deleteDay(10, 20, "intruder"));
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
        verifyNoInteractions(days, activities, comments);
    }

    @Test void deletedItineraryCannotBeMutatedEvenByOwner() {
        owned(); trip.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        assertThrows(ResourceNotFoundException.class, () -> service.addDay(10, null, "owner"));
        verifyNoInteractions(days, activities);
    }

    @Test void addDayAppendsAfterActiveDayAndUsesFallbackTitle() {
        owned(); trip.setTotalDays(1);
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(days.save(any())).thenAnswer(i -> i.getArgument(0));
        var result = service.addDay(10, null, "owner");
        assertEquals(2, result.getDayNumber()); assertEquals("Ngày 2", result.getTitle());
        assertEquals(2, trip.getTotalDays()); verify(itineraries).save(trip);
    }

    @Test void deletingLastDayIsRejectedWithoutAnyWrite() {
        scopedDay(); trip.setTotalDays(1);
        assertThrows(BadRequestException.class, () -> service.deleteDay(10, 20, "owner"));
        assertNull(day.getDeletedAt()); verify(days, never()).saveAndFlush(any()); verifyNoInteractions(activities);
    }

    @Test void reorderingSwapsOrdersAndReturnsOwnerVisitedState() {
        scopedDay(); var first=activity(1,1); var second=activity(2,2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first,second));
        var result=service.reorderActivities(10,20,List.of(new ReorderActivityItem(1,2),new ReorderActivityItem(2,1)),"owner");
        assertEquals(2,first.getDisplayOrder()); assertEquals(1,second.getDisplayOrder());
        assertTrue(result.stream().allMatch(a -> a.getVisited()));
        verify(activities).save(first);verify(activities).save(second);verify(activities).flush();
    }

    @ParameterizedTest @ValueSource(ints={0,3})
    void reorderingRejectsOutOfRangeOrdersBeforeWriting(int order) {
        scopedDay();when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activity(1,1),activity(2,2)));
        assertThrows(BadRequestException.class,()->service.reorderActivities(10,20,List.of(new ReorderActivityItem(1,order),new ReorderActivityItem(2,2)),"owner"));
        verify(activities,never()).save(any());
    }

    @Test void reorderingRejectsDuplicateActivityIdsBeforeWriting() {
        scopedDay();when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activity(1,1),activity(2,2)));
        assertThrows(BadRequestException.class,()->service.reorderActivities(10,20,List.of(new ReorderActivityItem(1,1),new ReorderActivityItem(1,2)),"owner"));
        verify(activities,never()).save(any());
    }

    @Test void reorderingRejectsForeignActivityIdBeforeWriting() {
        scopedDay();when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activity(1,1)));
        assertThrows(BadRequestException.class,()->service.reorderActivities(10,20,List.of(new ReorderActivityItem(999,1)),"owner"));
        verify(activities,never()).save(any());
    }

    @Test void visitUpdateRejectsNonOwnerWithoutWritingVisitStatus() {
        scopedDay();when(users.findByUsername("visitor")).thenReturn(Optional.of(User.builder().userId(2).status(UserStatus.ACTIVE).build()));
        when(activities.findByActivityIdAndItineraryDay_DayId(1,20)).thenReturn(Optional.of(activity(1,1)));
        assertThrows(ForbiddenException.class,()->service.updateActivityVisitStatus(10,20,1,true,"visitor"));
        verify(activities,never()).updateVisitedStatus(anyInt(),anyBoolean());
    }

    @Test void ownerCanToggleVisitedAndMissingUpdateIsNotReportedAsSuccess() {
        scopedDay();when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(activities.findByActivityIdAndItineraryDay_DayId(1,20)).thenReturn(Optional.of(activity(1,1)));
        when(activities.updateVisitedStatus(1,true)).thenReturn(1);
        assertTrue(service.updateActivityVisitStatus(10,20,1,true,"owner").getVisited());
        assertThrows(ResourceNotFoundException.class,()->service.updateActivityVisitStatus(10,20,1,false,"owner"));
        verify(activities).updateVisitedStatus(1,false);
    }

    @Test void addingFreeActivityDefaultsCostToZeroAndUsesNextActiveOrder() {
        scopedDay();
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20))
                .thenReturn(List.of(activity(1, 1)));
        when(activities.save(any())).thenAnswer(invocation -> {
            Activity saved = invocation.getArgument(0);
            saved.setActivityId(2);
            saved.getContentObject().setObjectId(2L);
            return saved;
        });
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("25000"));
        var request = CreateActivityRequest.builder().name("  Walk  ").description("  Free tour  ").build();

        var response = service.addActivity(10, 20, request, "owner");

        assertEquals("Walk", response.getName());
        assertEquals("Free tour", response.getDescription());
        assertEquals(BigDecimal.ZERO, response.getCost());
        assertEquals(2, response.getDisplayOrder());
        assertEquals(new BigDecimal("25000"), trip.getBudget());
        var order = inOrder(activities, itineraries);
        order.verify(activities).save(any(Activity.class));
        order.verify(activities).flush();
        order.verify(activities).sumCostByItineraryId(10);
        order.verify(itineraries).save(trip);
    }

    @Test void updatingActivityRecalculatesBudgetAndPreservesCostWhenNotProvided() {
        scopedDay();
        var existing = activity(1, 1);
        existing.setCost(new BigDecimal("35000"));
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing));
        when(activities.save(existing)).thenReturn(existing);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("70000"));
        var request = UpdateActivityRequest.builder().name("  Museum  ").build();

        var response = service.updateActivity(10, 20, 1, request, "owner");

        assertEquals("Museum", response.getName());
        assertEquals(new BigDecimal("35000"), response.getCost());
        assertEquals(new BigDecimal("70000"), trip.getBudget());
        verify(itineraries).save(trip);
    }

    @Test void deletingActivityKeepsContentAndCommentsAndRenumbersOnlyActiveRows() {
        scopedDay();
        var removed = activity(1, 1);
        var remaining = activity(2, 2);
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(removed));
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(remaining));
        var content = removed.getContentObject();

        service.deleteActivity(10, 20, 1, "owner");

        assertNotNull(removed.getDeletedAt());
        assertSame(content, removed.getContentObject());
        assertEquals(1, remaining.getDisplayOrder());
        assertEquals(BigDecimal.ZERO, trip.getBudget());
        verify(activities).saveAndFlush(removed);
        verifyNoInteractions(comments);
        verify(activities, never()).delete(any(Activity.class));
    }

    @Test void deletingDayKeepsChildActivitiesAndRenumbersRemainingDays() {
        scopedDay();
        var remaining = ItineraryDay.builder().dayId(21).itinerary(trip).dayNumber(2).build();
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(remaining));
        when(days.countByItinerary_ItineraryId(10)).thenReturn(1L);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("50000"));

        service.deleteDay(10, 20, "owner");

        assertNotNull(day.getDeletedAt());
        assertEquals(1, remaining.getDayNumber());
        assertEquals(1, trip.getTotalDays());
        assertEquals(new BigDecimal("50000"), trip.getBudget());
        verify(days).saveAndFlush(day);
        verifyNoInteractions(comments);
        verify(activities, never()).delete(any(Activity.class));
        verify(activities, never()).save(any(Activity.class));
    }

    @Test void reversedActivityTimeIsRejectedBeforeAnyActivityWrite() {
        scopedDay();
        var request = CreateActivityRequest.builder().name("Walk")
                .startTime(LocalTime.of(10, 0)).endTime(LocalTime.of(9, 0)).build();

        assertThrows(BadRequestException.class, () -> service.addActivity(10, 20, request, "owner"));

        verifyNoInteractions(activities);
        verify(itineraries, never()).save(any(Itinerary.class));
    }

    @Test void duplicateReorderPositionsAreRejectedWithoutPartialMutation() {
        scopedDay();
        var first = activity(1, 1);
        var second = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first, second));

        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 1), new ReorderActivityItem(2, 1)), "owner"));

        assertEquals(1, first.getDisplayOrder());
        assertEquals(2, second.getDisplayOrder());
        verify(activities, never()).save(any(Activity.class));
    }

    @Test void cloneCreatesIndependentDaysActivitiesAndResetsProgressAndCommunityCounters() {
        var copier = User.builder().userId(2).username("copier").status(UserStatus.ACTIVE).build();
        var category = ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        trip.setCategory(category);
        trip.setTitle("Original trip");
        trip.setViewCount(50);
        trip.setFavoriteCount(12);
        trip.setCommentCount(3);
        var sourceActivity = activity(1, 1);
        sourceActivity.setName("Walk");
        sourceActivity.setLocationName("Lake");
        sourceActivity.setLocationAddress("Hanoi");
        sourceActivity.setLatitude(new BigDecimal("21.028"));
        sourceActivity.setLongitude(new BigDecimal("105.852"));
        sourceActivity.setCost(new BigDecimal("25000"));
        var clonedTrip = new java.util.concurrent.atomic.AtomicReference<Itinerary>();
        var clonedDay = new java.util.concurrent.atomic.AtomicReference<ItineraryDay>();
        var clonedActivity = new java.util.concurrent.atomic.AtomicReference<Activity>();
        when(users.findByUsername("copier")).thenReturn(Optional.of(copier));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(itineraries.incrementReuseCount(10)).thenReturn(1);
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.save(any())).thenAnswer(call -> {
            Itinerary saved = call.getArgument(0);
            saved.setItineraryId(200);
            clonedTrip.set(saved);
            return saved;
        });
        when(itineraries.findById(200)).thenAnswer(call -> Optional.of(clonedTrip.get()));
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(days.save(any())).thenAnswer(call -> {
            ItineraryDay saved = call.getArgument(0);
            saved.setDayId(201);
            clonedDay.set(saved);
            return saved;
        });
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(200))
                .thenAnswer(call -> List.of(clonedDay.get()));
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(sourceActivity));
        when(activities.save(any())).thenAnswer(call -> {
            Activity saved = call.getArgument(0);
            saved.setActivityId(202);
            saved.getContentObject().setObjectId(202L);
            clonedActivity.set(saved);
            return saved;
        });
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(201)))
                .thenAnswer(call -> List.of(clonedActivity.get()));
        when(activities.sumCostByItineraryId(200)).thenReturn(new BigDecimal("25000"));

        var result = service.cloneItinerary(10, "copier");

        assertEquals(200, result.getItineraryId());
        assertEquals(10, result.getOriginalItineraryId());
        assertEquals("PRIVATE", result.getVisibility());
        assertEquals("Original trip (Bản sao)", result.getTitle());
        assertEquals(0, result.getViewCount());
        assertEquals(0, result.getFavoriteCount());
        assertEquals(0, result.getCommentCount());
        assertEquals(0, result.getReuseCount());
        assertEquals(new BigDecimal("25000"), result.getBudget());
        assertSame(copier, clonedTrip.get().getUser());
        assertNotSame(day, clonedDay.get());
        assertSame(clonedTrip.get(), clonedDay.get().getItinerary());
        assertNotSame(sourceActivity, clonedActivity.get());
        assertSame(clonedDay.get(), clonedActivity.get().getItineraryDay());
        assertNotSame(sourceActivity.getContentObject(), clonedActivity.get().getContentObject());
        assertFalse(result.getDays().get(0).getActivities().get(0).getVisited());
        assertEquals("Lake", result.getDays().get(0).getActivities().get(0).getLocationName());
        assertEquals(new BigDecimal("21.028"), clonedActivity.get().getLatitude());
        assertTrue(sourceActivity.getVisited());
        assertEquals(50, trip.getViewCount());
        verify(itineraries).incrementReuseCount(10);
        verify(comments, never()).save(any(Comment.class));
        verify(comments, never()).deleteByContentObject_ObjectId(any());
    }

    @Test void privateSourceCannotBeClonedByAnotherAccount() {
        trip.setVisibility(Visibility.PRIVATE);
        when(users.findByUsername("copier")).thenReturn(Optional.of(
                User.builder().userId(2).username("copier").status(UserStatus.ACTIVE).build()));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        assertThrows(ForbiddenException.class, () -> service.cloneItinerary(10, "copier"));
        verify(itineraries, never()).incrementReuseCount(anyInt());
        verifyNoInteractions(days, activities, categories);
    }

    @Test void publicViewerSeesUnvisitedActivitiesAndExactlyOneAtomicViewIncrement() {
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(itineraries.incrementViewCount(10)).thenReturn(1);
        when(itineraries.findViewCountByItineraryId(10)).thenReturn(51);
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(20)))
                .thenReturn(List.of(activity(1, 1)));
        var response = service.getItineraryDetail(10, null);
        assertEquals(51, response.getViewCount());
        assertFalse(response.getDays().get(0).getActivities().get(0).getVisited());
        verify(itineraries).incrementViewCount(10);
    }

    @Test void ownerSeesOwnVisitedProgressWithoutIncreasingViews() {
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(20)))
                .thenReturn(List.of(activity(1, 1)));
        var response = service.getItineraryDetail(10, "owner");
        assertTrue(response.getDays().get(0).getActivities().get(0).getVisited());
        verify(itineraries, never()).incrementViewCount(anyInt());
    }

    @ParameterizedTest @CsvSource({"-1,,, ,,,",",-1,,,,,","10,1,,,,,",",,0,,,,",",,,0,,,",",,3,2,,,",",,,,0.9,,",",,,,5.1,,"})
    void discoveryRejectsInvalidFilterRangesBeforeQuery(String min, String max, Integer minDays, Integer maxDays,
                                                       Double minRating, String ignored1, String ignored2) {
        assertThrows(BadRequestException.class,()->service.getPublicItineraries(null,null,null,
                min==null?null:new BigDecimal(min),max==null?null:new BigDecimal(max),minDays,maxDays,minRating,0,10,null));
        verifyNoInteractions(itineraries, ratings);
    }
    @ParameterizedTest @CsvSource({"budget,ASC","totalDays,DESC","viewCount,ASC","favoriteCount,DESC","ratingCount,ASC","rating,DESC","unknown,DESC"})
    void discoveryUsesAllowlistedSortAndStableTieBreaker(String property, String direction) {
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->new PageImpl<>(List.of(trip),i.getArgument(1),1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(10))).thenReturn(Arrays.asList(null,new Object[]{10},new Object[]{10,null},new Object[]{10,4.66}));
        var result=service.getPublicItineraries(null,null,null,null,null,null,null,null,-1,100,property+","+direction);
        assertEquals(0,result.getPageNumber());assertEquals(50,result.getPageSize());
        assertEquals(4.7,result.getContent().getFirst().getAverageRating());
        assertEquals("owner",result.getContent().getFirst().getCreator().getUsername());
        var page=org.mockito.ArgumentCaptor.forClass(Pageable.class);verify(itineraries).findAll(any(Specification.class),page.capture());
        String expected=property.equals("rating")?"ratingCount":property.equals("unknown")?"createdAt":property;
        assertEquals(expected,page.getValue().getSort().iterator().next().getProperty());
        assertNotNull(page.getValue().getSort().getOrderFor("itineraryId"));
    }
    @Test void discoveryEmptyPageSkipsRatingsAndDefaultsInvalidPageSize() {
        when(itineraries.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->Page.empty(i.getArgument(1)));
        var result=service.getPublicItineraries(" ",null,null,null,null,null,null,null,0,0," ");
        assertEquals(10,result.getPageSize());assertTrue(result.getContent().isEmpty());verifyNoInteractions(ratings,users,favorites,saved);
    }
    @Test void guestRecommendationsUsePopularityFallbackWithoutLookingUpPersonalHistory() {
        when(itineraries.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->Page.empty(i.getArgument(1)));
        var result=service.getRecommendations(null,-1,0);
        assertEquals(0,result.getPageNumber());assertEquals(6,result.getPageSize());verifyNoInteractions(users,favorites,saved,ratings);
        var page=org.mockito.ArgumentCaptor.forClass(Pageable.class);verify(itineraries).findAll(any(Specification.class),page.capture());
        assertEquals(List.of("favoriteCount","ratingCount","createdAt","itineraryId"),
                page.getValue().getSort().stream().map(Sort.Order::getProperty).toList());
    }
    @Test void personalRecommendationsLoadAllPreferenceSourcesAndFallBackWhenNoCategoryMatch() {
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(itineraries.findByUser_UserId(1)).thenReturn(List.of(trip));
        when(favorites.findByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(List.of(Favorite.builder().itinerary(trip).build(),Favorite.builder().build()));
        when(saved.findByUser_UserIdOrderByCreatedAtDesc(1)).thenReturn(List.of(SavedItinerary.builder().itinerary(trip).build(),SavedItinerary.builder().build()));
        when(itineraries.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->Page.empty(i.getArgument(1)));
        assertTrue(service.getRecommendations("owner",0,100).getContent().isEmpty());
        verify(itineraries,times(2)).findAll(any(Specification.class),any(Pageable.class));
        verify(favorites).findByUser_UserIdOrderByCreatedAtDesc(1);verify(saved).findByUser_UserIdOrderByCreatedAtDesc(1);
        // SQL exclusion/filter semantics remain covered by MySQL discovery tests.
    }

    @Test void ownItineraryListRequiresAuthenticationAndMapsPageWithinBounds() {
        assertThrows(UnauthorizedException.class,()->service.getMyItineraries(null,null,null,0,10,null));
        assertThrows(UnauthorizedException.class,()->service.getMyItineraries("missing",null,null,0,10,null));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->new PageImpl<>(List.of(trip),i.getArgument(1),1));
        var result=service.getMyItineraries("owner",null,null,-1,0,null);
        assertEquals(0,result.getPageNumber());assertEquals(10,result.getPageSize());
        assertEquals(10,result.getContent().getFirst().getItineraryId());assertEquals(0.0,result.getContent().getFirst().getAverageRating());
    }
    @Test void dayUpdateChangesOnlySelectedDayAndReturnsCurrentActivities() {
        scopedDay();when(days.save(day)).thenReturn(day);
        var date=java.time.LocalDate.of(2026,1,1);var request=UpdateDayRequest.builder().title("  Museum day  ").date(date).build();
        var result=service.updateDay(10,20,request,"owner");
        assertEquals("Museum day",result.getTitle());assertEquals(date,result.getDate());assertTrue(result.getActivities().isEmpty());
        verify(activities,never()).save(any());verify(itineraries,never()).save(any());
    }
    @Test void itineraryUpdateTrimsFieldsAndDerivesBudgetInsteadOfAcceptingManualAmount() {
        var category=ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        trip.setCategory(category);when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("25000"));
        var request=UpdateItineraryRequest.builder().title("  Weekend  ").description("  Details  ").location("  Hanoi  ")
                .categoryId(7L).coverImage("  ").visibility(Visibility.PRIVATE).build();
        var response=service.updateItinerary(10,request,"owner");
        assertEquals("Weekend",response.getTitle());assertEquals("Details",response.getDescription());assertEquals("Hanoi",response.getLocation());
        assertEquals(new BigDecimal("25000"),response.getBudget());assertNull(response.getCoverImage());assertEquals("PRIVATE",response.getVisibility());
        verify(itineraries,never()).incrementViewCount(any());verify(activities).flush();
    }
    @Test void catalogSelectionSnapshotsCanonicalLocationAndRejectsHiddenNewSelection() {
        scopedDay();var place=Place.builder().placeId(7L).name("Museum").address("Old town").status(PlaceStatus.HIDDEN)
                .latitude(new BigDecimal("21")).longitude(new BigDecimal("105")).build();
        when(places.findById(7L)).thenReturn(Optional.of(place));
        var request=CreateActivityRequest.builder().name(" Visit ").canonicalPlaceId(7L).build();
        assertThrows(BadRequestException.class,()->service.addActivity(10,20,request,"owner"));
        verify(activities,never()).save(any());place.setStatus(PlaceStatus.ACTIVE);
        when(activities.save(any())).thenAnswer(i->{Activity a=i.getArgument(0);if(a.getActivityId()==null)a.setActivityId(30);a.getContentObject().setObjectId((long)a.getActivityId());return a;});
        var response=service.addActivity(10,20,request,"owner");
        assertEquals("Museum",response.getLocationName());assertEquals("Old town",response.getLocationAddress());
        assertEquals(new BigDecimal("21"),response.getLatitude());assertEquals("place_7",response.getPlaceId());
        assertEquals("PLACE_CATALOG",response.getLocationProvider());
    }
    @Test void customMapPinIsTrimmedAndExplicitLocationClearRemovesAllSnapshots() {
        scopedDay();when(activities.save(any())).thenAnswer(i->{Activity a=i.getArgument(0);if(a.getActivityId()==null)a.setActivityId(30);a.getContentObject().setObjectId((long)a.getActivityId());return a;});
        var request=CreateActivityRequest.builder().name("Visit").locationName(" Lake ").locationAddress(" Town ")
                .latitude(BigDecimal.ZERO).longitude(BigDecimal.ZERO).placeId(" external-1 ").locationProvider(" TOMTOM ").build();
        var response=service.addActivity(10,20,request,"owner");
        assertEquals("Lake",response.getLocationName());assertEquals("Town",response.getLocationAddress());
        assertEquals("external-1",response.getPlaceId());assertEquals("TOMTOM",response.getLocationProvider());assertEquals(BigDecimal.ZERO,response.getLatitude());
        var existing=activity(1,1);existing.setLatitude(BigDecimal.ONE);existing.setLongitude(BigDecimal.ONE);existing.setLocationName("Lake");
        when(activities.findByActivityIdAndItineraryDay_DayId(1,20)).thenReturn(Optional.of(existing));
        var cleared=service.updateActivity(10,20,1,UpdateActivityRequest.builder().name("Visit").clearLocation(true).build(),"owner");
        assertNull(cleared.getLatitude());assertNull(cleared.getLongitude());assertNull(cleared.getLocationName());assertNull(existing.getPlace());
    }
    @ParameterizedTest @ValueSource(strings={"http://res.cloudinary.com/demo/image/upload/a.jpg","https://evil.test/image/upload/a.jpg","https://res.cloudinary.com/demo/image/upload/a.jpg?q=1","https://user@res.cloudinary.com/demo/image/upload/a.jpg","https://res.cloudinary.com/demo/image/upload/a.jpg#fragment","not a valid uri"})
    void rejectsActivityImageOutsideTrustedUploadContract(String imageUrl) {
        scopedDay();assertThrows(BadRequestException.class,()->service.addActivity(10,20,CreateActivityRequest.builder().name("Visit").imageUrl(imageUrl).build(),"owner"));
        verify(activities,never()).save(any());
    }
}
