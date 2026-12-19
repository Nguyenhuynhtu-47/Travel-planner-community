package Travel_Planner.Travel_Planner.unit.seeder.application;

import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.seeder.DataSeeder;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.HashSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DataSeederStartupGateTest {

    @Test
    @DisplayName("TC-UNIT-APP-05: startup runner does not open transaction before checking its feature gate")
    void startupRunnerDoesNotOpenTransactionBeforeCheckingItsFeatureGate() throws Exception {
        assertNull(DataSeeder.class.getMethod("run", String[].class).getAnnotation(Transactional.class));
    }

    @Test
    @DisplayName("TC-UNIT-APP-06: disabled startup seeding does not write default categories")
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
            when(activities.sumCostByItineraryId(anyInt())).thenAnswer(call -> createdActivities.stream()
                    .filter(activity -> activity.getItineraryDay().getItinerary().getItineraryId()
                            .equals(call.getArgument(0)))
                    .map(Activity::getCost)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
            when(trips.findAll()).thenReturn(createdTrips);
            when(users.count()).thenAnswer(call -> (long) createdUsers.size());
            when(places.count()).thenAnswer(call -> (long) createdPlaces.size());
            when(trips.count()).thenAnswer(call -> (long) createdTrips.size());
            when(days.count()).thenAnswer(call -> (long) createdDays.size());
            when(activities.count()).thenAnswer(call -> (long) createdActivities.size());
        }

        @Test
        @DisplayName("TC-UNIT-APP-07: sample graph has valid ownership days locations and comment targets")
        void sampleGraphHasValidOwnershipDaysLocationsAndCommentTargets() {
            var result = subject.seedData();
            assertTrue(createdUsers.size() >= 8);
            assertEquals(38, createdPlaces.size());
            assertEquals(25, createdTrips.size());
            assertEquals(64, createdDays.size());
            assertEquals(192, createdActivities.size());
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
            assertTrue(createdTrips.stream().allMatch(trip -> trip.getStatus() == ItineraryStatus.ACTIVE
                    || trip.getStatus() == ItineraryStatus.HIDDEN));
            assertTrue(createdTrips.stream().allMatch(trip -> trip.getOriginalItinerary() == null));
            for (Itinerary trip : createdTrips) {
                assertEquals(0, trip.getViewCount());
                assertEquals(0, trip.getFavoriteCount());
                assertEquals(0, trip.getRatingCount());
                assertEquals(0, trip.getCommentCount());
                assertEquals(0, trip.getReuseCount());
                java.math.BigDecimal activityTotal = createdActivities.stream()
                        .filter(activity -> activity.getItineraryDay().getItinerary() == trip)
                        .map(Activity::getCost)
                        .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
                assertEquals(0, trip.getBudget().compareTo(activityTotal), "New sample budget must equal its activity total");
                assertTrue(createdUsers.contains(trip.getUser()));
                assertTrue(createdCategories.contains(trip.getCategory()));
                long dayCount = createdDays.stream().filter(day -> day.getItinerary() == trip).count();
                assertEquals(trip.getTotalDays().longValue(), dayCount);
                var uniqueDayPrograms = new HashSet<List<String>>();
                createdDays.stream().filter(day -> day.getItinerary() == trip).forEach(day -> {
                    List<String> program = createdActivities.stream()
                            .filter(activity -> activity.getItineraryDay() == day)
                            .map(Activity::getName).toList();
                    assertTrue(uniqueDayPrograms.add(program), "A trip must not repeat an entire day plan");
                });
            }
            var dayOrders = new HashSet<String>();
            for (ItineraryDay day : createdDays) {
                List<Activity> plan = createdActivities.stream()
                        .filter(activity -> activity.getItineraryDay() == day).toList();
                assertEquals(3, plan.size(), "Each curated day has three scheduled activities");
                for (int index = 1; index < plan.size(); index++) {
                    assertFalse(plan.get(index).getStartTime().isBefore(plan.get(index - 1).getEndTime()),
                            "Activity times must not overlap: " + day.getTitle());
                }
            }
            for (Activity activity : createdActivities) {
                assertTrue(createdDays.contains(activity.getItineraryDay()));
                assertTrue(dayOrders.add(activity.getItineraryDay().getDayId() + ":" + activity.getDisplayOrder()));
                assertTrue(activity.getCost().signum() >= 0);
                assertTrue(activity.getStartTime().isBefore(activity.getEndTime()));
                Place place = activity.getPlace();
                assertNotNull(place, "A sample activity must never use an unspecified location");
                assertTrue(createdPlaces.contains(place));
                assertEquals(place.getName(), activity.getLocationName());
                assertEquals(place.getAddress(), activity.getLocationAddress());
                assertEquals(place.getImageUrl(), activity.getImageUrl());
                assertEquals(place.getLatitude(), activity.getLatitude());
                assertEquals(place.getLongitude(), activity.getLongitude());
                assertEquals("dest_" + place.getPlaceId(), activity.getPlaceId());
                assertEquals("DESTINATION_CATALOG", activity.getLocationProvider());
            }
            verify(comments, never()).save(any());
            verify(ratings, never()).save(any());
            verify(favorites, never()).save(any());
            verify(bookmarks, never()).save(any());
            verify(follows, never()).save(any());
            verify(shares, never()).save(any());
            verify(downloads, never()).save(any());
            System.out.printf("Curated seed graph: %d itineraries, %d places, %d days, %d activities%n",
                    createdTrips.size(), createdPlaces.size(), createdDays.size(), createdActivities.size());
        }

        @Test
        @DisplayName("TC-UNIT-APP-08: restart preserves edited itinerary counters budget and activities including legacy titles")
        void restartPreservesEditedItineraryCountersBudgetAndActivitiesIncludingLegacyTitles() {
            subject.seedData();
            Itinerary existing = createdTrips.getFirst();
            existing.setTitle("Trekking Sa Pa - Chinh Phục Đỉnh Fansipan 3N2Đ");
            existing.setBudget(new java.math.BigDecimal("987654.00"));
            existing.setViewCount(4321);
            existing.setFavoriteCount(8);
            existing.setRatingCount(7);
            existing.setCommentCount(6);
            existing.setReuseCount(5);
            existing.setStatus(ItineraryStatus.DELETED);
            createdActivities.getFirst().setName("User-edited activity");
            int originalDays = createdDays.size();
            int originalActivities = createdActivities.size();
            when(users.findByUsername(anyString())).thenAnswer(call -> createdUsers.stream()
                    .filter(user -> user.getUsername().equals(call.getArgument(0))).findFirst());
            when(places.findByNameAndAddress(anyString(), anyString())).thenAnswer(call -> createdPlaces.stream()
                    .filter(place -> place.getName().equals(call.getArgument(0))
                            && place.getAddress().equals(call.getArgument(1))).findFirst());
            when(categories.existsByNameIgnoreCase(anyString())).thenReturn(true);
            when(mappings.existsByProviderAndProviderPlaceId(anyString(), anyString())).thenReturn(true);
            when(trips.findByTitleAndUser_UserId(anyString(), anyInt())).thenAnswer(call -> createdTrips.stream()
                    .filter(trip -> trip.getTitle().equals(call.getArgument(0))
                            && trip.getUser().getUserId().equals(call.getArgument(1))).findFirst());
            clearInvocations(trips, days, activities, comments, ratings, favorites, bookmarks, shares, downloads);

            var result = subject.seedData();

            assertFalse(result.isNewlySeeded());
            assertEquals(25, createdTrips.size());
            assertEquals(originalDays, createdDays.size());
            assertEquals(originalActivities, createdActivities.size());
            assertEquals("User-edited activity", createdActivities.getFirst().getName());
            assertEquals(new java.math.BigDecimal("987654.00"), existing.getBudget());
            assertEquals(4321, existing.getViewCount());
            assertEquals(8, existing.getFavoriteCount());
            assertEquals(7, existing.getRatingCount());
            assertEquals(6, existing.getCommentCount());
            assertEquals(5, existing.getReuseCount());
            assertEquals(ItineraryStatus.DELETED, existing.getStatus());
            verify(trips, never()).save(any());
            verify(days, never()).save(any());
            verify(activities, never()).save(any());
            verify(activities, never()).sumCostByItineraryId(anyInt());
            verify(comments, never()).save(any());
            verify(ratings, never()).save(any());
            verify(favorites, never()).save(any());
            verify(bookmarks, never()).save(any());
            verify(shares, never()).save(any());
            verify(downloads, never()).save(any());
        }

        @Test
        @DisplayName("TC-UNIT-APP-09: existing seed user keeps identity password role and profile")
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
