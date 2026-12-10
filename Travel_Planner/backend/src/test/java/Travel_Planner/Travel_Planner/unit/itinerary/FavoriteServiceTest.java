package Travel_Planner.Travel_Planner.unit.itinerary;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.service.impl.FavoriteServiceImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FavoriteServiceTest {
    FavoriteRepository favorites;
    ItineraryRepository itineraries;
    RatingRepository ratings;
    UserRepository users;
    PlatformTransactionManager transactions;
    FavoriteServiceImpl service;
    User viewer;
    Itinerary trip;
    @BeforeEach void setUp() {
        favorites = mock(FavoriteRepository.class); itineraries = mock(ItineraryRepository.class);
        ratings = mock(RatingRepository.class); users = mock(UserRepository.class);
        transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        service = new FavoriteServiceImpl(favorites, itineraries, ratings, users, transactions);
        viewer = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(9).title("Weekend").status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC).favoriteCount(3)
                .category(ItineraryCategory.builder().categoryId(4L).name("Nature").build())
                .user(User.builder().userId(2).username("owner").status(UserStatus.ACTIVE).build()).build();
    }
    void visible() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(itineraries.findById(9)).thenReturn(Optional.of(trip));
    }
    @Test void requiresKnownAuthenticatedAccount() {
        assertThrows(UnauthorizedException.class, () -> service.addFavorite(9, null));
        assertThrows(UnauthorizedException.class, () -> service.removeFavorite(9, null));
        assertThrows(UnauthorizedException.class, () -> service.addFavorite(9, "missing"));
        verifyNoInteractions(favorites, itineraries);
    }
    @ParameterizedTest @EnumSource(value=UserStatus.class,names={"BANNED","INACTIVE"})
    void forbiddenAccountsCannotReadOrChangeFavorites(UserStatus status) {
        viewer.setStatus(status); when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        assertThrows(ForbiddenException.class, () -> service.addFavorite(9, "viewer"));
        assertThrows(ForbiddenException.class, () -> service.getUserFavorites("viewer", 0, 10));
        verifyNoInteractions(favorites, itineraries);
    }
    @Test void invalidOrMissingTargetNeverWrites() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        assertThrows(BadRequestException.class, () -> service.addFavorite(null, "viewer"));
        assertThrows(ResourceNotFoundException.class, () -> service.removeFavorite(99, "viewer"));
        verifyNoInteractions(favorites);
    }
    @ParameterizedTest @EnumSource(value=Visibility.class,names={"PRIVATE"})
    void privateTargetRemainsIndistinguishableFromMissing(Visibility visibility) {
        visible(); trip.setVisibility(visibility);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"));
        verifyNoInteractions(favorites);
    }
    @Test void deletedHiddenOrInactiveOwnerCannotBeFavorited() {
        visible(); trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"));
        trip.setStatus(ItineraryStatus.ACTIVE); trip.setDeletedAt(java.time.LocalDateTime.MIN);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"));
        trip.setDeletedAt(null); trip.getUser().setStatus(UserStatus.BANNED);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"));
        trip.setUser(null);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"));
        verifyNoInteractions(favorites);
    }
    @Test void ownerCannotFavoriteOwnTrip() {
        visible(); trip.setUser(viewer);
        assertThrows(BadRequestException.class, () -> service.addFavorite(9, "viewer"));
        verifyNoInteractions(favorites);
    }
    @Test void firstFavoritePersistsExactRelationshipBeforeIncrement() {
        visible(); trip.setFavoriteCount(null);
        var result = service.addFavorite(9, "viewer");
        assertTrue(result.isFavorited()); assertTrue(result.isNewlyCreated());
        assertEquals(1, result.getFavoriteCount()); assertEquals(9, result.getItineraryId());
        var capture = org.mockito.ArgumentCaptor.forClass(Favorite.class);
        var order = inOrder(favorites, itineraries);
        order.verify(itineraries).findById(9);
        order.verify(favorites).existsByUser_UserIdAndItinerary_ItineraryId(1, 9);
        order.verify(favorites).saveAndFlush(capture.capture());
        order.verify(itineraries).incrementFavoriteCount(9);
        assertSame(viewer, capture.getValue().getUser()); assertSame(trip, capture.getValue().getItinerary());
        assertNotNull(capture.getValue().getCreatedAt());
    }
    @Test void repeatedFavoriteReturnsExistingCountWithoutIncrement() {
        visible(); when(favorites.existsByUser_UserIdAndItinerary_ItineraryId(1, 9)).thenReturn(true);
        var result = service.addFavorite(9, "viewer");
        assertFalse(result.isNewlyCreated()); assertEquals(3, result.getFavoriteCount());
        verify(favorites, never()).saveAndFlush(any()); verify(itineraries, never()).incrementFavoriteCount(any());
    }
    @Test void uniqueConflictRetriesInFreshTransactionWithoutIncrementingTwice() {
        visible(); when(favorites.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        var result = service.addFavorite(9, "viewer");
        assertTrue(result.isFavorited()); assertFalse(result.isNewlyCreated()); assertEquals(3,result.getFavoriteCount());
        verify(transactions, times(2)).getTransaction(any()); verify(transactions).rollback(any());
        verify(transactions).commit(any()); verify(itineraries, never()).incrementFavoriteCount(any());
    }
    @Test void removalDeletesExactRelationshipBeforeDecrementAndCannotUnderflow() {
        visible(); trip.setFavoriteCount(0);
        var favorite = Favorite.builder().user(viewer).itinerary(trip).build();
        when(favorites.findByUser_UserIdAndItinerary_ItineraryId(1,9)).thenReturn(Optional.of(favorite));
        var result = service.removeFavorite(9,"viewer");
        assertFalse(result.isFavorited()); assertEquals(0,result.getFavoriteCount());
        var order=inOrder(favorites,itineraries); order.verify(itineraries).findById(9);
        order.verify(favorites).findByUser_UserIdAndItinerary_ItineraryId(1,9);
        order.verify(favorites).delete(favorite); order.verify(favorites).flush();
        order.verify(itineraries).decrementFavoriteCount(9);
    }
    @Test void removingAbsentFavoriteIsIdempotentIncludingLegacyNullCounter() {
        visible(); trip.setFavoriteCount(null);
        var result=service.removeFavorite(9,"viewer");
        assertFalse(result.isFavorited()); assertEquals(0,result.getFavoriteCount());
        verify(favorites,never()).delete(any(Favorite.class)); verify(itineraries,never()).decrementFavoriteCount(any());
    }
    @Test void favoriteListClampsPaginationAndMapsRoundedRatingAndCreator() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(favorites.findActivePublicFavoritedItineraries(eq(1),any()))
                .thenAnswer(i -> new PageImpl<>(List.of(trip),i.getArgument(1),1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(9))).thenReturn(Collections.singletonList(new Object[]{9,4.666}));
        var result=service.getUserFavorites("viewer",-1,100);
        assertEquals(0,result.getPageNumber());assertEquals(50,result.getPageSize());assertEquals(1,result.getTotalElements());
        var summary=result.getContent().getFirst(); assertEquals(4.67,summary.getAverageRating());
        assertEquals(2,summary.getCreator().getUserId()); assertEquals(4L,summary.getCategoryId());
        assertEquals("Weekend",summary.getTitle());assertEquals(3,summary.getFavoriteCount());
    }
    @Test void emptyFavoritePageDoesNotFetchRatingsAndMinimumSizeIsOne() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(favorites.findActivePublicFavoritedItineraries(eq(1),any()))
                .thenAnswer(i -> Page.empty(i.getArgument(1)));
        var result=service.getUserFavorites("viewer",0,0);
        assertEquals(1,result.getPageSize());assertTrue(result.getContent().isEmpty());verifyNoInteractions(ratings);
    }
}
