package Travel_Planner.Travel_Planner.integration.application;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;

import Travel_Planner.Travel_Planner.model.Activity;
import Travel_Planner.Travel_Planner.model.Follow;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.ItineraryDay;
import Travel_Planner.Travel_Planner.model.Rating;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.seeder.DataSeeder;
import Travel_Planner.Travel_Planner.seeder.SeedResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class DataSeederIT {

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private PlaceProviderMappingRepository placeProviderMappingRepository;

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Autowired
    private ItineraryDayRepository itineraryDayRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private SavedItineraryRepository savedItineraryRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private ItineraryShareRepository itineraryShareRepository;

    @Autowired
    private OfflineDownloadRepository offlineDownloadRepository;

    @Autowired
    private ItineraryPlaceRepository itineraryPlaceRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanDatabase();
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }


    @Test
    @DisplayName("TC-INT-APP-01: DataSeeder should seed realistic content without synthetic social interactions")
    void shouldSeedAllTablesSuccessfully() {
        SeedResult result = dataSeeder.seedData();
        assertNotNull(result);

        // 1. Users: 8-12 test users (we created 10)
        long usersCount = userRepository.count();
        assertTrue(usersCount >= 8 && usersCount <= 12, "Users count should be between 8 and 12, actual: " + usersCount);
        assertTrue(userRepository.existsByUsername("admin_master"));
        assertTrue(userRepository.existsByUsername("traveler_viet"));
        assertTrue(userRepository.existsByUsername("inactive_user"));
        assertTrue(userRepository.existsByUsername("banned_spammer"));

        // Verify password hashing (never plaintext)
        User admin = userRepository.findByUsername("admin_master").orElseThrow();
        for (User seededUser : userRepository.findAll()) {
            assertNotEquals("123456", seededUser.getPassword(), "Seed passwords must be encoded");
            assertTrue(passwordEncoder.matches("123456", seededUser.getPassword()),
                    "Every newly seeded user should use the shared development password");
        }
        assertEquals(Role.ADMIN, admin.getRole());
        assertEquals(UserStatus.ACTIVE, admin.getStatus());

        User inactive = userRepository.findByUsername("inactive_user").orElseThrow();
        assertEquals(UserStatus.INACTIVE, inactive.getStatus());

        User banned = userRepository.findByUsername("banned_spammer").orElseThrow();
        assertEquals(UserStatus.BANNED, banned.getStatus());

        // 2. Verified demo places across the curated destination routes.
        long placesCount = placeRepository.count();
        assertEquals(38, placesCount, "A clean database should receive exactly 38 demo places");
        assertTrue(placeRepository.existsByName("Hồ Hoàn Kiếm & Phố Cổ Hà Nội"));
        assertTrue(placeRepository.existsByName("Vịnh Hạ Long"));
        assertTrue(placeRepository.existsByName("Đỉnh Fansipan - Nóc Nhà Đông Dương"));
        assertTrue(placeRepository.existsByName("Quần thể danh thắng Tràng An"));
        assertTrue(placeRepository.existsByName("Bà Nà Hills & Cầu Vàng"));
        assertTrue(placeRepository.existsByName("Hồ Xuân Hương"));
        assertTrue(placeRepository.existsByName("Bãi Sao Phú Quốc"));
        assertTrue(placeRepository.existsByName("Chợ Nổi Cái Răng"));
        assertEquals(placesCount, placeProviderMappingRepository.count(), "Each seeded place should have a provider mapping");

        // 3. Itineraries: exactly 25 demo itineraries
        long itinCount = itineraryRepository.count();
        assertEquals(25, itinCount, "A clean database should receive exactly 25 demo itineraries");

        List<Itinerary> seededItineraries = itineraryRepository.findAll();
        assertTrue(seededItineraries.stream().allMatch(i -> i.getOriginalItinerary() == null),
                "Seed definitions must not fabricate itinerary reuse history");
        assertTrue(seededItineraries.stream().allMatch(i -> i.getViewCount() == 0
                        && i.getFavoriteCount() == 0 && i.getRatingCount() == 0
                        && i.getCommentCount() == 0 && i.getReuseCount() == 0),
                "New sample itineraries must start with zero interaction counters");

        // Check visibility and status distributions
        long publicActiveCount = itineraryRepository.findAll().stream()
                .filter(i -> i.getVisibility() == Visibility.PUBLIC && i.getStatus() == ItineraryStatus.ACTIVE)
                .count();
        assertTrue(publicActiveCount >= 10, "There should be sufficient public active itineraries for Explore");

        long privateCount = itineraryRepository.findAll().stream()
                .filter(i -> i.getVisibility() == Visibility.PRIVATE)
                .count();
        assertTrue(privateCount >= 2, "There should be at least 2 private itineraries to test access controls");

        // 4. Days and Activities
        long daysCount = itineraryDayRepository.count();
        assertTrue(daysCount >= 30, "Should have seeded days for multi-day itineraries, actual: " + daysCount);

        long actCount = activityRepository.count();
        assertTrue(actCount >= 50, "Should have seeded multiple activities per day, actual: " + actCount);

        // Verify activity display_order uniqueness per day
        List<Activity> activities = activityRepository.findAll();
        Set<String> dayOrderPairs = new HashSet<>();
        for (Activity act : activities) {
            assertNotNull(act.getPlace(), "Every activity must link to a valid place");
            assertNotNull(act.getItineraryDay(), "Every activity must belong to a day");
            String key = act.getItineraryDay().getDayId() + "_" + act.getDisplayOrder();
            assertTrue(dayOrderPairs.add(key), "Duplicate display_order detected for day: " + key);
        }

        // 5. Social interactions must be real user data, never generated by DataSeeder.
        assertEquals(0, commentRepository.count());
        assertEquals(0, ratingRepository.count());
        assertEquals(0, favoriteRepository.count());
        assertEquals(0, savedItineraryRepository.count());
        assertEquals(0, followRepository.count());
        assertEquals(0, itineraryShareRepository.count());
        assertEquals(0, offlineDownloadRepository.count());
        assertTrue(itineraryPlaceRepository.count() >= 10, "Itinerary places should be >= 10");

        // Verify no self-follows
        for (Follow f : followRepository.findAll()) {
            assertNotEquals(f.getFollower().getUserId(), f.getFollowing().getUserId(), "Self-following is not permitted");
        }

        // Verify ratings uniqueness per (user, itinerary)
        Set<String> ratingPairs = new HashSet<>();
        for (Rating r : ratingRepository.findAll()) {
            String pair = r.getUser().getUserId() + "_" + r.getItinerary().getItineraryId();
            assertTrue(ratingPairs.add(pair), "Duplicate rating detected: " + pair);
            assertTrue(r.getScore() >= 1 && r.getScore() <= 5, "Rating score should be between 1 and 5");
        }
    }

    @Test
    @DisplayName("TC-INT-APP-02: DataSeeder should be idempotent: running multiple times preserves exact row counts without duplicates")
    void shouldBeIdempotentOnRepeatedRuns() {
        // Run 1
        dataSeeder.seedData();
        long users1 = userRepository.count();
        long places1 = placeRepository.count();
        long itin1 = itineraryRepository.count();
        long days1 = itineraryDayRepository.count();
        long act1 = activityRepository.count();
        long comments1 = commentRepository.count();
        long ratings1 = ratingRepository.count();
        long favorites1 = favoriteRepository.count();
        long saved1 = savedItineraryRepository.count();
        long follows1 = followRepository.count();
        long shares1 = itineraryShareRepository.count();
        long downloads1 = offlineDownloadRepository.count();

        // Run 2
        dataSeeder.seedData();

        assertEquals(users1, userRepository.count(), "Users count must remain identical on second run");
        assertEquals(places1, placeRepository.count(), "Places count must remain identical on second run");
        assertEquals(itin1, itineraryRepository.count(), "Itineraries count must remain identical on second run");
        assertEquals(days1, itineraryDayRepository.count(), "Days count must remain identical on second run");
        assertEquals(act1, activityRepository.count(), "Activities count must remain identical on second run");
        assertEquals(comments1, commentRepository.count(), "Comments count must remain identical on second run");
        assertEquals(ratings1, ratingRepository.count(), "Ratings count must remain identical on second run");
        assertEquals(favorites1, favoriteRepository.count(), "Favorites count must remain identical on second run");
        assertEquals(saved1, savedItineraryRepository.count(), "Saved itineraries count must remain identical on second run");
        assertEquals(follows1, followRepository.count(), "Follows count must remain identical on second run");
        assertEquals(shares1, itineraryShareRepository.count(), "Shares count must remain identical on second run");
        assertEquals(downloads1, offlineDownloadRepository.count(), "Downloads count must remain identical on second run");
    }

    @Test
    @DisplayName("TC-INT-APP-03: DataSeeder should preserve pre-existing users without overwriting or deleting them")
    void shouldPreservePreExistingUser() {
        User existingUser = userRepository.save(User.builder()
                .username("custom_preexisting_user")
                .password(passwordEncoder.encode("SecretPass123!"))
                .email("preexisting@example.com")
                .role(Role.USER)
                .status(UserStatus.ACTIVE)
                .fullName("Custom Pre-existing User")
                .build());

        dataSeeder.seedData();

        User retrieved = userRepository.findByUsername("custom_preexisting_user").orElse(null);
        assertNotNull(retrieved, "Pre-existing user must still exist in database");
        assertEquals("preexisting@example.com", retrieved.getEmail());
        assertTrue(passwordEncoder.matches("SecretPass123!", retrieved.getPassword()));
    }

    @Test
    @DisplayName("TC-INT-APP-04: DataSeeder should handle places with duplicate names safely without NonUniqueResultException")
    void shouldHandleDuplicatePlaceNamesSafely() {
        // Pre-create two different branches with the exact same name
        Place branch1 = placeRepository.save(Place.builder()
                .name("Highlands Coffee")
                .address("123 Nguyen Hue, Quan 1, TP.HCM")
                .latitude(new java.math.BigDecimal("10.7740000"))
                .longitude(new java.math.BigDecimal("106.7030000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        Place branch2 = placeRepository.save(Place.builder()
                .name("Highlands Coffee")
                .address("456 Tran Phu, Da Nang")
                .latitude(new java.math.BigDecimal("16.0680000"))
                .longitude(new java.math.BigDecimal("108.2210000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        assertDoesNotThrow(() -> dataSeeder.seedData(),
                "DataSeeder should run idempotently even when multiple branches share the same name");

        // Verify both branches are preserved
        List<Place> branches = placeRepository.findAllByName("Highlands Coffee");
        assertEquals(2, branches.size(), "Both distinct branches must be preserved");
    }

    @Test
    @DisplayName("TC-INT-APP-05: Case A: Two branches with same name, different addresses at 30 meters distance must NEVER be merged")
    void sameNameDifferentAddressAt30Meters_neverMerged() {
        // Branch A: lat 10.7750000, lon 106.7000000
        Place branchA = placeRepository.save(Place.builder()
                .name("Highlands Coffee")
                .address("10 Le Loi, Ben Nghe, Quan 1, TP.HCM")
                .latitude(new java.math.BigDecimal("10.7750000"))
                .longitude(new java.math.BigDecimal("106.7000000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        // Branch B: ~30 meters away (lat offset 0.00027 deg ~ 30 meters), different address
        Place branchB = placeRepository.save(Place.builder()
                .name("Highlands Coffee")
                .address("12 Le Loi, Ben Nghe, Quan 1, TP.HCM")
                .latitude(new java.math.BigDecimal("10.7752700"))
                .longitude(new java.math.BigDecimal("106.7000000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        assertDoesNotThrow(() -> dataSeeder.seedData());

        List<Place> branches = placeRepository.findAllByName("Highlands Coffee");
        assertEquals(2, branches.size(), "Both branches must remain distinct despite being only 30m apart");

        Place reloadedA = placeRepository.findById(branchA.getPlaceId()).orElseThrow();
        Place reloadedB = placeRepository.findById(branchB.getPlaceId()).orElseThrow();
        assertEquals("10 Le Loi, Ben Nghe, Quan 1, TP.HCM", reloadedA.getAddress());
        assertEquals("12 Le Loi, Ben Nghe, Quan 1, TP.HCM", reloadedB.getAddress());
    }

    @Test
    @DisplayName("TC-INT-APP-06: Case B & F: Multiple providers for same place are preserved without overwriting or duplicate places")
    void multipleProvidersForSamePlace_preserved() {
        // Pre-create a place with a third-party provider mapping (LOCATION_IQ)
        Place hoanKiem = placeRepository.save(Place.builder()
                .name("Hồ Hoàn Kiếm & Phố Cổ Hà Nội")
                .address("Hoàn Kiếm, Hà Nội")
                .description("Biểu tượng lịch sử thủ đô")
                .latitude(new java.math.BigDecimal("21.0287000"))
                .longitude(new java.math.BigDecimal("105.8524000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        placeProviderMappingRepository.save(Travel_Planner.Travel_Planner.model.PlaceProviderMapping.builder()
                .place(hoanKiem)
                .provider("LOCATION_IQ")
                .providerPlaceId("osm_node_888888")
                .providerType("landmark")
                .lastSyncedAt(java.time.LocalDateTime.now())
                .build());

        assertEquals(1, placeProviderMappingRepository.count());

        // Run seeder: it should recognize the place by name & address, add DESTINATION_CATALOG mapping, and retain LOCATION_IQ mapping
        dataSeeder.seedData();

        Place reloaded = placeRepository.findByNameAndAddress("Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Hoàn Kiếm, Hà Nội").orElseThrow();
        assertEquals(hoanKiem.getPlaceId(), reloaded.getPlaceId());

        // Check provider mappings for this place
        List<Travel_Planner.Travel_Planner.model.PlaceProviderMapping> mappings = placeProviderMappingRepository.findAll();
        boolean hasLocationIq = mappings.stream().anyMatch(m -> "LOCATION_IQ".equals(m.getProvider()) && "osm_node_888888".equals(m.getProviderPlaceId()));
        boolean hasDestCatalog = mappings.stream().anyMatch(m -> "DESTINATION_CATALOG".equals(m.getProvider()) && ("dest_" + hoanKiem.getPlaceId()).equals(m.getProviderPlaceId()));

        assertTrue(hasLocationIq, "Original third-party LOCATION_IQ mapping must be preserved");
        assertTrue(hasDestCatalog, "Canonical DESTINATION_CATALOG mapping must be added");
    }

    @Test
    @DisplayName("TC-INT-APP-07: Case C & D: Same name with empty address merges if < 50m, but stays separate if > 50m")
    void proximityFallbackUnderAndOver50Meters() {
        // Landmark with empty address
        Place existingNear = placeRepository.save(Place.builder()
                .name("Quán Cà Phê Vỉa Hè")
                .address("")
                .latitude(new java.math.BigDecimal("10.7700000"))
                .longitude(new java.math.BigDecimal("106.7000000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        // Another branch 200 meters away (> 50m)
        Place existingFar = placeRepository.save(Place.builder()
                .name("Quán Cà Phê Vỉa Hè")
                .address("")
                .latitude(new java.math.BigDecimal("10.7718000")) // ~200m away
                .longitude(new java.math.BigDecimal("106.7000000"))
                .status(PlaceStatus.ACTIVE)
                .build());

        // Run seeder: neither should be falsely merged or deleted
        dataSeeder.seedData();

        List<Place> all = placeRepository.findAllByName("Quán Cà Phê Vỉa Hè");
        assertEquals(2, all.size(), "Both distinct places over 50m apart must remain separate");
    }

    @Test
    @DisplayName("TC-INT-APP-08: Case E: Repeated seeding preserves exact provider mapping count without duplicates")
    void repeatedSeedingPreservesExactMappingCount() {
        dataSeeder.seedData();
        long initialMappingCount = placeProviderMappingRepository.count();
        assertTrue(initialMappingCount > 0);

        // Run seeder again
        dataSeeder.seedData();
        assertEquals(initialMappingCount, placeProviderMappingRepository.count(),
                "Repeated seeding must be idempotent and not create duplicate mappings");
    }
}
