package Travel_Planner.Travel_Planner.unit.application;

import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.seeder.DataSeeder;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DataSeederStartupGateTest {

    @Test
    void startupRunnerDoesNotOpenTransactionBeforeCheckingItsFeatureGate() throws Exception {
        assertNull(DataSeeder.class.getMethod("run", String[].class).getAnnotation(Transactional.class));
    }

    @Test
    void disabledStartupSeedingDoesNotWriteDefaultCategories() {
        ItineraryCategoryRepository categoryRepository = mock(ItineraryCategoryRepository.class);
        DataSeeder seeder = new DataSeeder(
                mock(org.springframework.security.crypto.password.PasswordEncoder.class),
                mock(UserRepository.class),
                mock(PlaceRepository.class),
                mock(PlaceProviderMappingRepository.class),
                mock(ItineraryRepository.class),
                mock(ItineraryDayRepository.class),
                mock(ActivityRepository.class),
                mock(RatingRepository.class),
                mock(CommentRepository.class),
                mock(FavoriteRepository.class),
                mock(SavedItineraryRepository.class),
                mock(FollowRepository.class),
                mock(ItineraryShareRepository.class),
                mock(OfflineDownloadRepository.class),
                mock(ItineraryPlaceRepository.class),
                categoryRepository);
        ReflectionTestUtils.setField(seeder, "seedEnabled", false);

        seeder.run();

        verifyNoInteractions(categoryRepository);
    }

    /** Checks seed definitions and decisions, not JPA persistence or database uniqueness. */
    @Nested
    class SeedContent {
        final PasswordEncoder encoder = mock(PasswordEncoder.class);
        final UserRepository users = mock(UserRepository.class);
        final PlaceRepository places = mock(PlaceRepository.class);
        final PlaceProviderMappingRepository mappings = mock(PlaceProviderMappingRepository.class);
        final ItineraryRepository trips = mock(ItineraryRepository.class);
        final ItineraryDayRepository days = mock(ItineraryDayRepository.class);
        final ActivityRepository activities = mock(ActivityRepository.class);
        final RatingRepository ratings = mock(RatingRepository.class);
        final CommentRepository comments = mock(CommentRepository.class);
        final FavoriteRepository favorites = mock(FavoriteRepository.class);
        final SavedItineraryRepository bookmarks = mock(SavedItineraryRepository.class);
        final FollowRepository follows = mock(FollowRepository.class);
        final ItineraryShareRepository shares = mock(ItineraryShareRepository.class);
        final OfflineDownloadRepository downloads = mock(OfflineDownloadRepository.class);
        final ItineraryPlaceRepository tripPlaces = mock(ItineraryPlaceRepository.class);
        final ItineraryCategoryRepository categories = mock(ItineraryCategoryRepository.class);
        final List<User> createdUsers = new ArrayList<>();
        final List<Place> createdPlaces = new ArrayList<>();
        final List<Itinerary> createdTrips = new ArrayList<>();
        final List<ItineraryDay> createdDays = new ArrayList<>();
        final List<Activity> createdActivities = new ArrayList<>();
        final List<ItineraryCategory> createdCategories = new ArrayList<>();
        final DataSeeder subject = new DataSeeder(encoder, users, places, mappings, trips, days,
                activities, ratings, comments, favorites, bookmarks, follows, shares, downloads,
                tripPlaces, categories);

        @BeforeEach
        void captureOnlyRepositoryBoundaries() {
            when(encoder.encode("123456")).thenReturn("encoded-development-password");
            when(users.save(any())).thenAnswer(call -> {
                User value = call.getArgument(0);
                value.setUserId(createdUsers.size() + 1);
                createdUsers.add(value);
                return value;
            });
            when(places.save(any())).thenAnswer(call -> {
                Place value = call.getArgument(0);
                value.setPlaceId((long) createdPlaces.size() + 1);
                createdPlaces.add(value);
                return value;
            });
            when(categories.save(any())).thenAnswer(call -> {
                ItineraryCategory value = call.getArgument(0);
                value.setCategoryId((long) createdCategories.size() + 1);
                createdCategories.add(value);
                return value;
            });
            when(categories.findByNameIgnoreCase(anyString())).thenAnswer(call -> createdCategories.stream()
                    .filter(value -> value.getName().equalsIgnoreCase(call.getArgument(0))).findFirst());
            when(trips.save(any())).thenAnswer(call -> {
                Itinerary value = call.getArgument(0);
                if (value.getItineraryId() == null) {
                    value.setItineraryId(createdTrips.size() + 1);
                    value.getContentObject().setObjectId((long) value.getItineraryId());
                    createdTrips.add(value);
                }
                return value;
            });
            when(days.save(any())).thenAnswer(call -> {
                ItineraryDay value = call.getArgument(0);
                value.setDayId(createdDays.size() + 1);
                createdDays.add(value);
                return value;
            });
            when(activities.save(any())).thenAnswer(call -> {
                Activity value = call.getArgument(0);
                value.setActivityId(createdActivities.size() + 1);
                createdActivities.add(value);
                return value;
            });
            when(trips.findAll()).thenReturn(createdTrips);
            when(users.count()).thenAnswer(call -> (long) createdUsers.size());
            when(places.count()).thenAnswer(call -> (long) createdPlaces.size());
            when(trips.count()).thenAnswer(call -> (long) createdTrips.size());
            when(days.count()).thenAnswer(call -> (long) createdDays.size());
            when(activities.count()).thenAnswer(call -> (long) createdActivities.size());
        }

        @Test
        void sampleGraphHasValidOwnershipDaysLocationsAndCommentTargets() {
            var result = subject.seedData();
            assertTrue(createdUsers.size() >= 8);
            assertTrue(createdPlaces.size() >= 20);
            assertTrue(createdTrips.size() >= 15);
            assertTrue(createdActivities.size() >= 50);
            assertEquals(createdUsers.size(), result.getUsersCount());
            assertEquals(createdPlaces.size(), result.getPlacesCount());
            assertEquals(createdTrips.size(), result.getItinerariesCount());
            assertEquals(createdDays.size(), result.getDaysCount());
            assertEquals(createdActivities.size(), result.getActivitiesCount());
            assertTrue(createdUsers.stream().allMatch(user -> "encoded-development-password".equals(user.getPassword())));
            verify(encoder).encode("123456");
            assertTrue(createdUsers.stream().anyMatch(user -> user.getRole() == Role.ADMIN));
            assertTrue(createdUsers.stream().anyMatch(user -> user.getStatus() == UserStatus.BANNED));
            assertTrue(createdTrips.stream().anyMatch(trip -> trip.getVisibility() == Visibility.PRIVATE));
            assertTrue(createdTrips.stream().anyMatch(trip -> trip.getStatus() == ItineraryStatus.HIDDEN));
            assertTrue(createdTrips.stream().anyMatch(trip -> trip.getStatus() == ItineraryStatus.DELETED));
            for (Itinerary trip : createdTrips) {
                assertTrue(createdUsers.contains(trip.getUser()));
                assertTrue(createdCategories.contains(trip.getCategory()));
                long dayCount = createdDays.stream().filter(day -> day.getItinerary() == trip).count();
                assertEquals(trip.getStatus() == ItineraryStatus.DELETED ? 0L : trip.getTotalDays().longValue(), dayCount);
                if (trip.getOriginalItinerary() != null) {
                    assertTrue(createdTrips.contains(trip.getOriginalItinerary()));
                    assertNotSame(trip, trip.getOriginalItinerary());
                }
            }
            var dayOrders = new HashSet<String>();
            for (Activity activity : createdActivities) {
                assertTrue(createdDays.contains(activity.getItineraryDay()));
                assertTrue(dayOrders.add(activity.getItineraryDay().getDayId() + ":" + activity.getDisplayOrder()));
                assertTrue(activity.getCost().signum() >= 0);
                assertTrue(activity.getStartTime().isBefore(activity.getEndTime()));
                Place place = activity.getPlace();
                if (place != null) {
                    assertTrue(createdPlaces.contains(place));
                    assertEquals(place.getName(), activity.getLocationName());
                    assertEquals(place.getAddress(), activity.getLocationAddress());
                    assertEquals(place.getLatitude(), activity.getLatitude());
                    assertEquals(place.getLongitude(), activity.getLongitude());
                    assertEquals("dest_" + place.getPlaceId(), activity.getPlaceId());
                    assertEquals("DESTINATION_CATALOG", activity.getLocationProvider());
                }
            }
            var commentCapture = ArgumentCaptor.forClass(Comment.class);
            verify(comments, atLeast(10)).save(commentCapture.capture());
            for (Comment comment : commentCapture.getAllValues()) {
                assertTrue(createdUsers.contains(comment.getUser()));
                assertTrue(createdTrips.stream().anyMatch(trip -> trip.getContentObject() == comment.getContentObject()));
                assertEquals(ContentObjectType.ITINERARY, comment.getContentObject().getObjectType());
                assertFalse(comment.getContent().isBlank());
            }
            assertEquals(java.util.Set.of(CommentStatus.ACTIVE, CommentStatus.HIDDEN, CommentStatus.DELETED),
                    commentCapture.getAllValues().stream().map(Comment::getStatus).collect(java.util.stream.Collectors.toSet()));
            var ratingCapture = ArgumentCaptor.forClass(Rating.class);
            verify(ratings, atLeast(15)).save(ratingCapture.capture());
            var ratingPairs = new HashSet<String>();
            ratingCapture.getAllValues().forEach(rating -> {
                assertTrue(rating.getScore() >= 1 && rating.getScore() <= 5);
                assertTrue(ratingPairs.add(rating.getUser().getUserId() + ":" + rating.getItinerary().getItineraryId()));
            });
            var followCapture = ArgumentCaptor.forClass(Follow.class);
            verify(follows, atLeast(5)).save(followCapture.capture());
            followCapture.getAllValues().forEach(follow -> assertNotSame(follow.getFollower(), follow.getFollowing()));
        }

        @Test
        void existingSeedUserKeepsIdentityPasswordRoleAndProfile() {
            User existing = User.builder().userId(900).username("traveler_viet").handle("custom.handle")
                    .email("changed@example.test").password("existing-hash").fullName("Existing profile")
                    .role(Role.USER).status(UserStatus.INACTIVE).build();
            when(users.findByUsername("traveler_viet")).thenReturn(Optional.of(existing));
            subject.seedData();
            verify(users, never()).save(existing);
            assertEquals("existing-hash", existing.getPassword());
            assertEquals("changed@example.test", existing.getEmail());
            assertEquals("custom.handle", existing.getHandle());
            assertEquals("Existing profile", existing.getFullName());
            assertEquals(UserStatus.INACTIVE, existing.getStatus());
            assertTrue(createdTrips.stream().anyMatch(trip -> trip.getUser() == existing));
        }
    }
}
