package Travel_Planner.Travel_Planner.unit.itinerary;

import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.SavedItineraryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavedItineraryServiceTest {
    @Mock SavedItineraryRepository saves;
    @Mock ItineraryRepository trips;
    @Mock RatingRepository ratings;
    @Mock UserRepository users;
    @Mock PlatformTransactionManager transactions;
    SavedItineraryServiceImpl service;
    User viewer;
    User author;
    Itinerary trip;

    @BeforeEach
    void setUp() {
        service = new SavedItineraryServiceImpl(saves, trips, ratings, users, transactions);
        viewer = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        author = User.builder().userId(2).username("author").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).user(author).title("Public trip").totalDays(1)
                .category(ItineraryCategory.builder().categoryId(7L).name("Nature").build())
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build();
    }

    private void authenticated() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
    }

    private void saving() {
        authenticated();
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
    }

    private void availableTrip() {
        saving();
        when(trips.findById(10)).thenReturn(Optional.of(trip));
    }

    private SavedItinerary existing() {
        return SavedItinerary.builder().saveId(8).user(viewer).itinerary(trip)
                .createdAt(LocalDateTime.of(2026, 1, 1, 8, 0)).build();
    }

    @Test
    void unauthenticatedSaveDoesNotStartTransactionOrAccessDatabase() {
        assertThrows(UnauthorizedException.class, () -> service.saveItinerary(10, null));
        verifyNoInteractions(transactions, saves, trips, users);
    }

    @ParameterizedTest
    @EnumSource(value = UserStatus.class, names = {"BANNED", "INACTIVE"})
    void blockedAccountsCannotSaveOrReadCollection(UserStatus status) {
        saving();
        viewer.setStatus(status);
        assertThrows(ForbiddenException.class, () -> service.saveItinerary(10, "viewer"));
        assertThrows(ForbiddenException.class, () -> service.getUserSavedItineraries("viewer", 0, 20));
        verifyNoInteractions(saves, trips, ratings);
        verify(transactions).rollback(any());
    }

    @Test
    void repeatedSaveReturnsOriginalIdentityAndTimestampWithoutWriting() {
        availableTrip();
        var original = existing();
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10)).thenReturn(Optional.of(original));
        var response = service.saveItinerary(10, "viewer");
        assertTrue(response.isSaved());
        assertFalse(response.isNewlyCreated());
        assertEquals(8, response.getSaveId());
        assertEquals(original.getCreatedAt(), response.getSavedAt());
        verify(saves, never()).saveAndFlush(any());
        verify(transactions).commit(any());
    }

    @Test
    void firstSaveAssociatesAuthenticatedUserAndSelectedItinerary() {
        availableTrip();
        when(saves.saveAndFlush(any())).thenAnswer(call -> {
            SavedItinerary row = call.getArgument(0);
            assertSame(viewer, row.getUser());
            assertSame(trip, row.getItinerary());
            assertNotNull(row.getCreatedAt());
            row.setSaveId(8);
            return row;
        });
        var response = service.saveItinerary(10, "viewer");
        assertTrue(response.isSaved());
        assertTrue(response.isNewlyCreated());
        assertEquals(8, response.getSaveId());
        assertEquals(10, response.getItineraryId());
    }

    @Test
    void duplicateInsertRollsBackAndReturnsWinnerFromAnotherTransaction() {
        availableTrip();
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10))
                .thenReturn(Optional.empty(), Optional.of(existing()));
        when(saves.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("Duplicate save"));
        var response = service.saveItinerary(10, "viewer");
        assertEquals(8, response.getSaveId());
        assertFalse(response.isNewlyCreated());
        verify(transactions, times(2)).getTransaction(any());
        verify(transactions).rollback(any());
        verify(transactions).commit(any());
    }

    @Test
    void integrityFailureWithoutExistingWinnerIsNotSwallowed() {
        availableTrip();
        var failure = new DataIntegrityViolationException("Unrelated constraint");
        when(saves.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.saveItinerary(10, "viewer")));
        verify(transactions, times(2)).rollback(any());
    }

    @Test
    void privateItinerariesDoNotLeakThroughSave() {
        availableTrip();
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.saveItinerary(10, "viewer"));
        verifyNoInteractions(saves);
    }

    @Test
    void deletedItineraryCannotBeSavedEvenWhenOriginalRowsStillExist() {
        availableTrip();
        trip.setDeletedAt(LocalDateTime.now());
        assertThrows(ResourceNotFoundException.class, () -> service.saveItinerary(10, "viewer"));
        verifyNoInteractions(saves);
    }

    @Test
    void ownPrivateItineraryHasActionableValidationInsteadOfSaving() {
        availableTrip();
        trip.setUser(viewer);
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(BadRequestException.class, () -> service.saveItinerary(10, "viewer"));
        verifyNoInteractions(saves);
    }

    @Test
    void removalDeletesOnlyAuthenticatedUsersSaveAndIsIdempotent() {
        authenticated();
        var row = existing();
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10))
                .thenReturn(Optional.of(row), Optional.empty());
        for (int attempt = 0; attempt < 2; attempt++) {
            var result = service.removeSavedItinerary(10, "viewer");
            assertFalse(result.isSaved());
            assertNull(result.getSaveId());
            assertNull(result.getSavedAt());
        }
        verify(saves).delete(row);
        verify(saves).flush();
        verifyNoInteractions(trips);
    }

    @Test
    void collectionClampsPaginationAndMapsCategoryCreatorAndRoundedRatings() {
        authenticated();
        var page = PageRequest.of(0, 50);
        when(saves.findActivePublicSavedItineraries(1, page)).thenReturn(new PageImpl<>(List.of(trip), page, 1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(10)))
                .thenReturn(java.util.Collections.singletonList(new Object[]{10, 4.236}));
        var result = service.getUserSavedItineraries("viewer", -10, 1000);
        assertEquals(0, result.getPageNumber());
        assertEquals(50, result.getPageSize());
        assertEquals(1, result.getTotalElements());
        var item = result.getContent().get(0);
        assertEquals(4.24, item.getAverageRating());
        assertEquals(7L, item.getCategoryId());
        assertEquals("Nature", item.getCategoryName());
        assertEquals(2, item.getCreator().getUserId());
    }

    @Test
    void emptyCollectionDoesNotIssueAnEmptyRatingQuery() {
        authenticated();
        var page = PageRequest.of(0, 1);
        when(saves.findActivePublicSavedItineraries(1, page)).thenReturn(new PageImpl<>(List.of(), page, 0));
        var result = service.getUserSavedItineraries("viewer", 0, 0);
        assertTrue(result.getContent().isEmpty());
        assertEquals(1, result.getPageSize());
        verifyNoInteractions(ratings);
    }
}
