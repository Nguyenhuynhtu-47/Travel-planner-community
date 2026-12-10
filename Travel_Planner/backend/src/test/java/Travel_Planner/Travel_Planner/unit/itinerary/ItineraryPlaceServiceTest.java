package Travel_Planner.Travel_Planner.unit.itinerary;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.dto.request.SavePlaceToItineraryRequest;
import Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService;
import Travel_Planner.Travel_Planner.service.impl.ItineraryPlaceServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItineraryPlaceServiceTest {
    ItineraryRepository itineraries; PlaceRepository places; ItineraryPlaceRepository links; ActivityRepository activities;
    ItineraryPlaceServiceImpl service; Itinerary trip; Place place; ItineraryPlace link;
    @BeforeEach void setUp() {
        itineraries=mock(ItineraryRepository.class);places=mock(PlaceRepository.class);
        links=mock(ItineraryPlaceRepository.class);activities=mock(ActivityRepository.class);
        service=new ItineraryPlaceServiceImpl(itineraries,places,links,activities);
        trip=Itinerary.builder().itineraryId(10).status(ItineraryStatus.ACTIVE).visibility(Visibility.PUBLIC)
                .user(User.builder().userId(1).username("owner").email("owner@example.test").build()).build();
        place=Place.builder().placeId(7L).name("Museum").address("Old town").status(PlaceStatus.ACTIVE).build();
        link=ItineraryPlace.builder().id(3L).itinerary(trip).place(place).savedAt(LocalDateTime.MIN).build();
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
    }
    @Test void invalidPayloadDoesNotQueryDatabase() {
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,null,"owner"));
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,new SavePlaceToItineraryRequest(),"owner"));
        verifyNoInteractions(itineraries,places,links,activities);
    }
    @Test void savingCapturesCanonicalPlaceWithoutChangingActivities() {
        when(places.findById(7L)).thenReturn(Optional.of(place));when(links.save(any())).thenAnswer(i->i.getArgument(0));
        var result=service.savePlaceToItinerary(10,new SavePlaceToItineraryRequest(7L),"OWNER@EXAMPLE.TEST");
        assertEquals(10,result.getItineraryId());assertEquals(7L,result.getPlace().getPlaceId());
        assertEquals("Museum",result.getPlace().getName());assertNotNull(result.getSavedAt());
        var capture=org.mockito.ArgumentCaptor.forClass(ItineraryPlace.class);verify(links).save(capture.capture());
        assertSame(trip,capture.getValue().getItinerary());assertSame(place,capture.getValue().getPlace());
        verifyNoInteractions(activities);verify(places,never()).save(any());
    }
    @Test void nonexistentInactiveOrDuplicatePlaceNeverWrites() {
        var request=new SavePlaceToItineraryRequest(7L);
        assertThrows(ResourceNotFoundException.class,()->service.savePlaceToItinerary(10,request,"owner"));
        when(places.findById(7L)).thenReturn(Optional.of(place));place.setStatus(PlaceStatus.HIDDEN);
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,request,"owner"));
        place.setStatus(PlaceStatus.ACTIVE);when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(true);
        assertThrows(ConflictException.class,()->service.savePlaceToItinerary(10,request,"owner"));
        verify(links,never()).save(any());
    }
    @Test void anonymousForeignAndDeletedOwnerCannotMutateLinks() {
        var request=new SavePlaceToItineraryRequest(7L);
        assertThrows(ForbiddenException.class,()->service.savePlaceToItinerary(10,request,null));
        assertThrows(ForbiddenException.class,()->service.removePlaceFromItinerary(10,7L,"viewer"));
        trip.setDeletedAt(LocalDateTime.MIN);
        assertThrows(ForbiddenException.class,()->service.removePlaceFromItinerary(10,7L,"owner"));
        verifyNoInteractions(places,links,activities);
    }
    @Test void removalOnlyDeletesAssociationAndMissingAssociationReturnsNotFound() {
        assertThrows(ResourceNotFoundException.class,()->service.removePlaceFromItinerary(10,7L,"owner"));
        when(links.findByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(Optional.of(link));
        service.removePlaceFromItinerary(10,7L,"OWNER");verify(links).delete(link);verifyNoInteractions(places,activities);
    }
    @Test void publicReadMapsExistingLinksWithoutBackfillAndDeletedTripIsUnavailable() {
        when(links.findAllByItineraryIdWithPlace(10)).thenReturn(List.of(link));
        assertEquals(7L,service.getAllSavedPlaces(10,null).getFirst().getPlace().getPlaceId());verifyNoInteractions(activities);
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class,()->service.getAllSavedPlaces(10,"owner"));
    }
    @Test void privateReadRequiresOwnershipOrExplicitActiveGrant() {
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,null));
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,"viewer"));
        when(links.findAllByItineraryIdWithPlace(10)).thenReturn(List.of(link));
        assertEquals(1,service.getAllSavedPlaces(10,"OWNER").size());
        var users=mock(UserRepository.class);var grants=mock(ItineraryAccessGrantService.class);
        ReflectionTestUtils.setField(service,"userRepository",users);ReflectionTestUtils.setField(service,"accessGrantService",grants);
        when(users.findByUsername("viewer")).thenReturn(Optional.of(User.builder().userId(2).build()));
        when(grants.hasActiveGrant(10,2)).thenReturn(true);
        assertEquals(1,service.getAllSavedPlaces(10,"viewer").size());
        when(grants.hasActiveGrant(10,2)).thenReturn(false);
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,"viewer"));
    }
    @Test void backfillDeduplicatesActivityPlacesAndSkipsExistingAssociationsAndNoLocation() {
        var alreadySaved=Place.builder().placeId(8L).build();
        when(links.findAllByItineraryIdWithPlace(10)).thenReturn(List.of());
        when(activities.findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(10)).thenReturn(List.of(
                Activity.builder().place(place).build(),Activity.builder().place(place).build(),
                Activity.builder().place(alreadySaved).build(),Activity.builder().build()));
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,8L)).thenReturn(true);
        when(links.save(any())).thenAnswer(i->i.getArgument(0));
        var result=service.getAllSavedPlaces(10,null);
        assertEquals(1,result.size());assertEquals(7L,result.getFirst().getPlace().getPlaceId());verify(links,times(1)).save(any());
        verifyNoInteractions(places);
    }
    @Test void firstPageBackfillsThenRequeriesButLaterEmptyPagesNeverBackfill() {
        var first=PageRequest.of(0,10);
        when(links.findByItineraryIdWithPlace(10,first)).thenReturn(Page.empty(first),new PageImpl<>(List.of(link),first,1));
        when(activities.findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(10))
                .thenReturn(List.of(Activity.builder().place(place).build()));
        when(links.save(any())).thenReturn(link);
        assertEquals(1,service.getSavedPlaces(10,first,null).getTotalElements());
        clearInvocations(activities,links);
        var later=PageRequest.of(2,10);when(links.findByItineraryIdWithPlace(10,later)).thenReturn(Page.empty(later));
        assertTrue(service.getSavedPlaces(10,later,null).isEmpty());verifyNoInteractions(activities);verify(links,never()).save(any());
    }
    @Test void membershipCheckRejectsNullKeysWithoutQueryAndUsesBothIds() {
        assertFalse(service.isPlaceSavedInItinerary(null,7L));assertFalse(service.isPlaceSavedInItinerary(10,null));
        verifyNoInteractions(links);
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(true);
        assertTrue(service.isPlaceSavedInItinerary(10,7L));assertFalse(service.isPlaceSavedInItinerary(11,7L));
    }
}
