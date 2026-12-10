package Travel_Planner.Travel_Planner.unit.social;

import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.RatingRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.impl.RatingServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.EnumSource;
import Travel_Planner.Travel_Planner.dto.request.RateItineraryRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.Rating;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.List;
import java.time.LocalDateTime;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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

    @ParameterizedTest @ValueSource(ints = {-1, 0, 6, Integer.MAX_VALUE})
    void invalidScoreIsRejectedBeforeStartingTransaction(int score) {
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(score), "viewer"));
        verifyNoInteractions(transactions, ratings);
    }

    @Test void missingPrincipalAndMissingScoreNeverReachPersistence() {
        assertThrows(UnauthorizedException.class, () -> service.rateItinerary(10, score(5), null));
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, null, "viewer"));
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(null), "viewer"));
        verifyNoInteractions(transactions, ratings);
    }

    @ParameterizedTest @EnumSource(value = UserStatus.class, names = {"BANNED", "INACTIVE"})
    void inactiveAccountsCannotRate(UserStatus status) {
        viewer.setStatus(status);
        assertThrows(ForbiddenException.class, () -> service.rateItinerary(10, score(5), "viewer"));
        verify(ratings, never()).saveAndFlush(any());
        verify(transactions).rollback(any());
    }

    @Test void authorCannotRateOwnTrip() {
        trip.setUser(viewer);
        assertThrows(BadRequestException.class, () -> service.rateItinerary(10, score(5), "viewer"));
        verify(ratings, never()).saveAndFlush(any());
        verify(itineraries, never()).incrementRatingCount(any());
    }

    @Test void firstRatingPersistsAuthenticatedIdentityAndIncrementsOnlyOnce() {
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

    @Test void reratingPreservesIdentityAndDoesNotIncrementCount() {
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

    @Test void duplicateInsertionRetriesInFreshTransactionWithoutIncrementingCounter() {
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

    @Test void privateAndSoftDeletedTripsCannotExposeRatingData() {
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.getRatingSummary(10));
        trip.setVisibility(Visibility.PUBLIC);
        trip.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        assertThrows(ResourceNotFoundException.class, () -> service.getUserRating(10, "viewer"));
        verifyNoInteractions(ratings);
    }

    @Test void userRatingDistinguishesAbsentFromExistingScore() {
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

    @Test void summaryFillsMissingStarsAndRoundsAverage() {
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

    @Test void deleteRemovesOnlyViewersRatingAndRecomputesSummary() {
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

    @Test void deleteMissingRatingDoesNotChangeCounter() {
        assertThrows(ResourceNotFoundException.class, () -> service.deleteRating(10, "viewer"));
        verify(ratings, never()).delete(any());
        verify(itineraries, never()).decrementRatingCount(any());
    }
    @Test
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
