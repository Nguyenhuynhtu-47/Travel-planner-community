package Travel_Planner.Travel_Planner.seeder;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Component
@Order(13)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String DEFAULT_DEV_PASSWORD = "123456";

    // Resolve earlier demo titles before creating improved definitions; never rename existing user data.
    private static final Map<String, String> LEGACY_SEED_TITLES = Map.ofEntries(
            Map.entry("Sa Pa Hùng Vĩ: Bản Cát Cát và Cáp Treo Fansipan 3N2Đ", "Trekking Sa Pa - Chinh Phục Đỉnh Fansipan 3N2Đ"),
            Map.entry("Cố Đô Huế: Đại Nội, Thiên Mụ và Ẩm Thực 2N1Đ", "Hành Trình Di Sản Cố Đô Huế: Lăng Tẩm & Ẩm Thực Cung Đình 2N2Đ"),
            Map.entry("Miền Tây Sông Nước: Ninh Kiều và Chợ Nổi Cái Răng 2N1Đ", "Miền Tây Sông Nước: Chợ Nổi Cái Răng & Vườn Trái Cây Cần Thơ 2N1Đ"),
            Map.entry("Phú Quốc Nam Đảo: Bãi Sao và Cáp Treo Hòn Thơm 3N2Đ", "Phú Quốc Lặn San Hô Quần Đảo An Thới & Sunset Sanato 3N2Đ"),
            Map.entry("Đà Lạt Xanh: Langbiang và Bình Minh Cầu Đất 2N1Đ", "Đà Lạt Mùa Dã Quỳ: Cắm Trại Đỉnh Langbiang & Suối Vàng 2N1Đ"),
            Map.entry("Sa Pa Năm Ngày: Bản Làng, Fansipan và Những Khoảng Nghỉ", "Lịch trình dự thảo khám phá Tây Bắc (Chưa công bố)"),
            Map.entry("Đà Nẵng Hai Ngày: Sơn Trà, Mỹ Khê và Ngũ Hành Sơn", "Lịch trình vi phạm quảng cáo bị quản trị viên ẩn"),
            Map.entry("Hà Nội Một Ngày: Văn Miếu và Nhịp Sống Phố Cổ", "Lịch trình cũ đã bị người dùng xóa"),
            Map.entry("Nha Trang Ba Ngày: Biển Trần Phú và Tháp Bà Ponagar", "Spam quảng cáo tour lừa đảo (Tài khoản bị khóa)"));

    @Value("${app.seed.enabled:false}")
    private boolean seedEnabled;


    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final PlaceRepository placeRepository;
    private final PlaceProviderMappingRepository placeProviderMappingRepository;
    private final ItineraryRepository itineraryRepository;
    private final ItineraryDayRepository itineraryDayRepository;
    private final ActivityRepository activityRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final FavoriteRepository favoriteRepository;
    private final SavedItineraryRepository savedItineraryRepository;
    private final FollowRepository followRepository;
    private final ItineraryShareRepository itineraryShareRepository;
    private final OfflineDownloadRepository offlineDownloadRepository;
    private final ItineraryPlaceRepository itineraryPlaceRepository;
    private final ItineraryCategoryRepository itineraryCategoryRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private Connection lockConnection = null;
    private final Set<Integer> newlySeededItineraryIds = new HashSet<>();

    public DataSeeder(PasswordEncoder passwordEncoder,
                      UserRepository userRepository,
                      PlaceRepository placeRepository,
                      PlaceProviderMappingRepository placeProviderMappingRepository,
                      ItineraryRepository itineraryRepository,
                      ItineraryDayRepository itineraryDayRepository,
                      ActivityRepository activityRepository,
                      RatingRepository ratingRepository,
                      CommentRepository commentRepository,
                      FavoriteRepository favoriteRepository,
                      SavedItineraryRepository savedItineraryRepository,
                      FollowRepository followRepository,
                      ItineraryShareRepository itineraryShareRepository,
                      OfflineDownloadRepository offlineDownloadRepository,
                      ItineraryPlaceRepository itineraryPlaceRepository,
                      ItineraryCategoryRepository itineraryCategoryRepository) {
        this(passwordEncoder, userRepository, placeRepository, placeProviderMappingRepository,
                itineraryRepository, itineraryDayRepository, activityRepository, ratingRepository,
                commentRepository, favoriteRepository, savedItineraryRepository, followRepository,
                itineraryShareRepository, offlineDownloadRepository, itineraryPlaceRepository,
                itineraryCategoryRepository, null, null);
    }

    @Autowired
    public DataSeeder(PasswordEncoder passwordEncoder,
                      UserRepository userRepository,
                      PlaceRepository placeRepository,
                      PlaceProviderMappingRepository placeProviderMappingRepository,
                      ItineraryRepository itineraryRepository,
                      ItineraryDayRepository itineraryDayRepository,
                      ActivityRepository activityRepository,
                      RatingRepository ratingRepository,
                      CommentRepository commentRepository,
                      FavoriteRepository favoriteRepository,
                      SavedItineraryRepository savedItineraryRepository,
                      FollowRepository followRepository,
                      ItineraryShareRepository itineraryShareRepository,
                      OfflineDownloadRepository offlineDownloadRepository,
                      ItineraryPlaceRepository itineraryPlaceRepository,
                      ItineraryCategoryRepository itineraryCategoryRepository,
                      @Autowired(required = false) JdbcTemplate jdbcTemplate,
                      @Autowired(required = false) PlatformTransactionManager transactionManager) {
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
        this.placeRepository = placeRepository;
        this.placeProviderMappingRepository = placeProviderMappingRepository;
        this.itineraryRepository = itineraryRepository;
        this.itineraryDayRepository = itineraryDayRepository;
        this.activityRepository = activityRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.favoriteRepository = favoriteRepository;
        this.savedItineraryRepository = savedItineraryRepository;
        this.followRepository = followRepository;
        this.itineraryShareRepository = itineraryShareRepository;
        this.offlineDownloadRepository = offlineDownloadRepository;
        this.itineraryPlaceRepository = itineraryPlaceRepository;
        this.itineraryCategoryRepository = itineraryCategoryRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionManager == null ? null : new TransactionTemplate(transactionManager);
    }

    private synchronized boolean acquireDistributedLock() {
        if (jdbcTemplate == null || jdbcTemplate.getDataSource() == null) {
            return true;
        }
        try {
            Connection conn = jdbcTemplate.getDataSource().getConnection();
            String sql = "SELECT GET_LOCK(?, 15)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, "travel_planner_data_seed_lock");
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 1) {
                        this.lockConnection = conn;
                        return true;
                    }
                }
            }
            conn.close();
        } catch (Exception e) {
            log.debug("--- [DataSeeder] Distributed lock check note (dialect may not support GET_LOCK): {} ---", e.getMessage());
            return true;
        }
        return false;
    }

    private synchronized void releaseDistributedLock() {
        if (lockConnection != null) {
            try {
                String sql = "SELECT RELEASE_LOCK(?)";
                try (PreparedStatement ps = lockConnection.prepareStatement(sql)) {
                    ps.setString(1, "travel_planner_data_seed_lock");
                    ps.executeQuery();
                }
            } catch (Exception e) {
                log.debug("--- [DataSeeder] Release lock note: {} ---", e.getMessage());
            } finally {
                try {
                    lockConnection.close();
                } catch (Exception closeFailure) {
                    log.warn("[DataSeeder] Failed to close the seed lock connection", closeFailure);
                }
                lockConnection = null;
            }
        }
    }

    @Override
    public void run(String... args) {
        if (!seedEnabled) {
            log.info("--- [DataSeeder] Automatic startup seeding is disabled (app.seed.enabled=false). Skipping. ---");
            return;
        }

        boolean lockAcquired = acquireDistributedLock();
        if (!lockAcquired) {
            log.warn("--- [DataSeeder] Distributed seed lock held by another instance. Skipping concurrent seeding. ---");
            return;
        }

        try {
            if (transactionTemplate == null) {
                throw new IllegalStateException("A transaction manager is required when startup seeding is enabled.");
            }
            transactionTemplate.executeWithoutResult(status -> {
                log.info("--- [DataSeeder] Initializing realistic development seed data ---");
                SeedResult result = seedData();
                log.info("--- [DataSeeder] Completed successfully. Summary: {} ---", result);
            });
        } finally {
            releaseDistributedLock();
        }
    }

    private void seedDefaultCategories() {
        if (itineraryCategoryRepository == null) return;
        List<String> names = List.of("Nghỉ dưỡng", "Khám phá thiên nhiên", "Ẩm thực",
                "Văn hóa – lịch sử", "Mua sắm", "Phiêu lưu – mạo hiểm", "Tâm linh", "Giải trí", "Khác");
        for (String name : names) {
            if (!itineraryCategoryRepository.existsByNameIgnoreCase(name)) {
                itineraryCategoryRepository.save(ItineraryCategory.builder().name(name).active(true).build());
            }
        }
    }

    private ItineraryCategory seedCategory(String name) {
        return itineraryCategoryRepository.findByNameIgnoreCase(name)
                .orElseThrow(() -> new IllegalStateException("Missing itinerary category seed: " + name));
    }


    @Transactional
    public SeedResult seedData() {
        newlySeededItineraryIds.clear();
        seedDefaultCategories();
        Map<String, User> userMap = seedUsers();
        Map<String, Place> placeMap = seedPlaces();
        Map<String, Itinerary> itineraryMap = seedItineraries(userMap);
        seedDaysAndActivities(itineraryMap, placeMap);
        seedItineraryPlaces(itineraryMap);
        synchronizeItineraryCounters(itineraryMap);

        return SeedResult.builder()
                .usersCount(userRepository.count())
                .placesCount(placeRepository.count())
                .destinationsCount(placeRepository.count())
                .itinerariesCount(itineraryRepository.count())
                .daysCount(itineraryDayRepository.count())
                .activitiesCount(activityRepository.count())
                .commentsCount(commentRepository.count())
                .ratingsCount(ratingRepository.count())
                .favoritesCount(favoriteRepository.count())
                .savedItinerariesCount(savedItineraryRepository.count())
                .followsCount(followRepository.count())
                .sharesCount(itineraryShareRepository.count())
                .downloadsCount(offlineDownloadRepository.count())
                .newlySeeded(!newlySeededItineraryIds.isEmpty())
                .build();
    }

    private Map<String, User> seedUsers() {
        String encodedPassword = passwordEncoder.encode(DEFAULT_DEV_PASSWORD);
        Map<String, User> map = new LinkedHashMap<>();

        List<User> userDefinitions = List.of(
                User.builder()
                        .username("admin_master")
                        .handle("nam.admin")
                        .password(encodedPassword)
                        .email("admin@travelplanner.local")
                        .role(Role.ADMIN)
                        .status(UserStatus.ACTIVE)
                        .fullName("Nguyễn Hoàng Nam (Admin)")
                        .phone("0901234567")
                        .address("Quận 1, TP. Hồ Chí Minh")
                        .avatar("https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400&q=80")
                        .bio("Quản trị viên hệ thống Travel Planner. Đảm bảo chất lượng nội dung và an toàn cộng đồng.")
                        .build(),
                User.builder()
                        .username("traveler_viet")
                        .handle("viet.traveler")
                        .password(encodedPassword)
                        .email("viet.nguyen@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Nguyễn Quốc Việt")
                        .phone("0912345678")
                        .address("Cầu Giấy, Hà Nội")
                        .avatar("https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400&q=80")
                        .bio("Travel blogger & trekker. Đam mê săn mây Tây Bắc và ghi lại hành trình văn hóa Việt Nam.")
                        .build(),
                User.builder()
                        .username("wanderer_linh")
                        .handle("linh.wanderer")
                        .password(encodedPassword)
                        .email("linh.dan@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Đặng Thùy Linh")
                        .phone("0923456789")
                        .address("Hải Châu, Đà Nẵng")
                        .avatar("https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=400&q=80")
                        .bio("Nhiếp ảnh gia tự do. Chuyên săn ảnh phố cổ Hội An, lăng tẩm Huế và biển đảo miền Trung.")
                        .build(),
                User.builder()
                        .username("foodie_khoa")
                        .handle("khoa.foodie")
                        .password(encodedPassword)
                        .email("khoa.tran@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Trần Đăng Khoa")
                        .phone("0934567890")
                        .address("Bình Thạnh, TP. Hồ Chí Minh")
                        .avatar("https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=400&q=80")
                        .bio("Food reviewer Sài Gòn. Tin rằng cách tốt nhất để hiểu một vùng đất là thưởng thức ẩm thực bản địa.")
                        .build(),
                User.builder()
                        .username("nature_an")
                        .handle("an.nature")
                        .password(encodedPassword)
                        .email("an.le@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Lê Hoài An")
                        .phone("0945678901")
                        .address("Đà Lạt, Lâm Đồng")
                        .avatar("https://images.unsplash.com/photo-1438761681033-6461ffad8d80?w=400&q=80")
                        .bio("Yêu thiên nhiên, đồi thông Đà Lạt và suối ngàn. Thích cắm trại, chèo SUP và du lịch bền vững.")
                        .build(),
                User.builder()
                        .username("hiker_duy")
                        .handle("duy.hiker")
                        .password(encodedPassword)
                        .email("duy.pham@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Phạm Đức Duy")
                        .phone("0956789012")
                        .address("Đống Đa, Hà Nội")
                        .avatar("https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?w=400&q=80")
                        .bio("Chinh phục các đỉnh núi Việt Nam: Fansipan, Bạch Mộc Lương Tử, Tà Xùa, Lảo Thẩn.")
                        .build(),
                User.builder()
                        .username("island_mai")
                        .handle("mai.island")
                        .password(encodedPassword)
                        .email("mai.huynh@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Huỳnh Ngọc Mai")
                        .phone("0967890123")
                        .address("Dương Đông, Phú Quốc")
                        .avatar("https://images.unsplash.com/photo-1544005313-94ddf0286df2?w=400&q=80")
                        .bio("Thợ lặn PADI. Yêu biển xanh, rạn san hô Nam Đảo Phú Quốc và văn hóa làng chài ven biển.")
                        .build(),
                User.builder()
                        .username("backpacker_tuan")
                        .handle("tuan.backpacker")
                        .password(encodedPassword)
                        .email("tuan.vu@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.ACTIVE)
                        .fullName("Vũ Minh Tuấn")
                        .phone("0978901234")
                        .address("Ninh Kiều, Cần Thơ")
                        .avatar("https://images.unsplash.com/photo-1519085360753-af0119f7cbe7?w=400&q=80")
                        .bio("Phượt thủ xe máy xuyên Việt, thích ngao du các cung đường đèo và chợ nổi miền Tây.")
                        .build(),
                User.builder()
                        .username("inactive_user")
                        .handle("thanh.inactive")
                        .password(encodedPassword)
                        .email("inactive@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.INACTIVE)
                        .fullName("Trần Thị Thanh (Tạm ngưng)")
                        .phone("0989012345")
                        .address("Ba Đình, Hà Nội")
                        .avatar("https://images.unsplash.com/photo-1517841905240-472988babdf9?w=400&q=80")
                        .bio("Tài khoản mẫu đang tạm dừng hoạt động.")
                        .build(),
                User.builder()
                        .username("banned_spammer")
                        .handle("vipham.banned")
                        .password(encodedPassword)
                        .email("spammer@travelplanner.local")
                        .role(Role.USER)
                        .status(UserStatus.BANNED)
                        .fullName("Nguyễn Vi Phạm (Bị khóa)")
                        .phone("0990123456")
                        .address("Việt Nam")
                        .avatar("https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=400&q=80")
                        .bio("Tài khoản đã bị cấm do vi phạm chính sách cộng đồng.")
                        .build()
        );

        // Seed accounts are trusted demo identities, so they can exercise verified-user flows.
        userDefinitions.forEach(user -> user.setEmailVerified(true));

        for (User def : userDefinitions) {
            User resolved = resolveOrCreateSeedUser(def);
            map.put(def.getUsername(), resolved);
            if (resolved.getUsername() != null && !resolved.getUsername().equals(def.getUsername())) {
                map.put(resolved.getUsername(), resolved);
            }
        }

        // Also index existing user if present in local DB (e.g. minhdanh, admin)
        userRepository.findByUsername("minhdanh").ifPresent(u -> map.put("minhdanh", u));
        userRepository.findByUsername("admin").ifPresent(u -> map.put("admin", u));

        return map;
    }

    private User resolveOrCreateSeedUser(User def) {
        // Step 1: Pre-query existing candidates by all 3 unique constraints
        Optional<User> byUsername = userRepository.findByUsername(def.getUsername());
        Optional<User> byEmail = userRepository.findByEmail(def.getEmail());
        Optional<User> byHandle = (def.getHandle() != null && !def.getHandle().isBlank())
                ? userRepository.findByHandle(def.getHandle())
                : Optional.empty();

        // Step 2: Special check for admin seed: if def is ADMIN, check if an existing admin account exists in DB
        final Optional<User> byAdminAlias = (def.getRole() == Role.ADMIN)
                ? ("admin_master".equals(def.getUsername())
                        ? userRepository.findByUsername("admin")
                        : ("admin".equals(def.getUsername())
                                ? userRepository.findByUsername("admin_master")
                                : Optional.empty()))
                : Optional.empty();

        // Collect all distinct matched existing users deduplicated by userId
        Map<Integer, User> matchedUsers = new LinkedHashMap<>();
        byUsername.ifPresent(u -> matchedUsers.put(u.getUserId(), u));
        byEmail.ifPresent(u -> matchedUsers.put(u.getUserId(), u));
        byHandle.ifPresent(u -> matchedUsers.put(u.getUserId(), u));
        byAdminAlias.ifPresent(u -> matchedUsers.put(u.getUserId(), u));

        // Case 1: Fresh database - no existing record found across any unique constraint
        if (matchedUsers.isEmpty()) {
            log.info("--- [DataSeeder] Creating seed user: username='{}', handle='{}', role={} ---",
                    def.getUsername(), def.getHandle(), def.getRole());
            return userRepository.save(def);
        }

        // Case 2: Exactly one existing user matched across unique constraints
        if (matchedUsers.size() == 1) {
            User existing = matchedUsers.values().iterator().next();
            log.info("--- [DataSeeder] Seed user '{}' already exists as user ID {} (username='{}', handle='{}', role={}). Preserving existing record without modification. ---",
                    def.getUsername(), existing.getUserId(), existing.getUsername(), existing.getHandle(), existing.getRole());
            return existing;
        }

        // Case 3: Inconsistent state (multiple distinct users matched username, email, or handle)
        log.warn("--- [DataSeeder] Inconsistency detected for seed user '{}': matched {} distinct existing users (IDs: {}). Skipping creation to avoid constraint violation and preserving existing data. ---",
                def.getUsername(),
                matchedUsers.size(),
                matchedUsers.keySet().stream().map(String::valueOf).collect(Collectors.joining(", ")));

        // Prefer the user matching username, then handle, then email, then admin alias
        return byUsername.orElseGet(() -> byHandle.orElseGet(() -> byEmail.orElseGet(() -> byAdminAlias.orElse(null))));
    }

    private Map<String, Place> seedPlaces() {
        Map<String, Place> map = new LinkedHashMap<>();

        // Images were checked while preparing this catalog, never downloaded during startup.
        // Pexels photo IDs link to https://www.pexels.com/photo/<id>/ (Pexels License).
        // Unsplash CDN photo IDs were checked against the matching location/photo pages (Unsplash License).
        // Wikimedia image credits and license links are included in the visible place descriptions.
        List<Place> list = List.of(
                Place.builder()
                        .name("Hồ Hoàn Kiếm & Phố Cổ Hà Nội")
                        .address("Hoàn Kiếm, Hà Nội")
                        .description("Trái tim của thủ đô nghìn năm văn hiến, nổi tiếng với Tháp Rùa, Cầu Thê Húc, Đền Ngọc Sơn và 36 phố phường nhộn nhịp.")
                        .imageUrl("https://images.unsplash.com/photo-1639484072046-6ac4984061e1?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("21.0285110"))
                        .longitude(new BigDecimal("105.8544441"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Văn Miếu - Quốc Tử Giám")
                        .address("58 Quốc Tử Giám, Đống Đa, Hà Nội")
                        .description("Trường đại học đầu tiên của Việt Nam, biểu tượng của tinh hoa Nho học và truyền thống hiếu học ngàn đời.")
                        .imageUrl("https://images.unsplash.com/photo-1759430752835-5cfd9e31ac77?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("21.0277780"))
                        .longitude(new BigDecimal("105.8355560"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Vịnh Hạ Long")
                        .address("TP. Hạ Long, Quảng Ninh")
                        .description("Di sản thiên nhiên thế giới UNESCO với hàng nghìn hòn đảo đá vôi kỳ vĩ nhô lên giữa làn nước xanh ngọc bích.")
                        .imageUrl("https://images.unsplash.com/photo-1675111066042-9baa4c343157?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("20.9100500"))
                        .longitude(new BigDecimal("107.1839000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Đỉnh Fansipan - Nóc Nhà Đông Dương")
                        .address("Sa Pa, Lào Cai")
                        .description("Đỉnh núi cao nhất bán đảo Đông Dương ở độ cao 3.143m, điểm đến trekking và săn mây huyền thoại.")
                        .imageUrl("https://images.pexels.com/photos/30172036/pexels-photo-30172036.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("22.3033990"))
                        .longitude(new BigDecimal("103.7751050"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bản Cát Cát")
                        .address("San Sả Hồ, Sa Pa, Lào Cai")
                        .description("Bản làng cổ của người H'Mông với cối xay nước, suối Mường Hoa thơ mộng và trang phục thổ cẩm rực rỡ.")
                        .imageUrl("https://images.pexels.com/photos/36223140/pexels-photo-36223140.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("22.3312000"))
                        .longitude(new BigDecimal("103.8329000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Quần thể danh thắng Tràng An")
                        .address("Hoa Lư, Ninh Bình")
                        .description("Di sản hỗn hợp văn hóa và thiên nhiên thế giới, nổi bật với hệ thống hang động xuyên thủy và thung lũng đá vôi ngập nước.")
                        .imageUrl("https://images.pexels.com/photos/34997380/pexels-photo-34997380.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("20.2589000"))
                        .longitude(new BigDecimal("105.9083000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Đại Nội Huế (Hoàng Thành)")
                        .address("Thuận Thành, TP. Huế, Thừa Thiên Huế")
                        .description("Kinh đô cuối cùng của các triều đại phong kiến Việt Nam dưới triều Nguyễn, lưu giữ kiến trúc cung đình tinh xảo.")
                        .imageUrl("https://images.unsplash.com/photo-1765034841805-8330b54bfdb7?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("16.4699500"))
                        .longitude(new BigDecimal("107.5794800"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Chùa Thiên Mụ")
                        .address("Đồi Hà Khê, Kim Long, TP. Huế")
                        .description("Ngôi chùa cổ kính hơn 400 năm tuổi soi bóng bên dòng sông Hương êm đềm, biểu tượng tâm linh xứ Huế.")
                        .imageUrl("https://images.pexels.com/photos/40158733/pexels-photo-40158733.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("16.4528000"))
                        .longitude(new BigDecimal("107.5452000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Phố Cổ Hội An")
                        .address("Minh An, TP. Hội An, Quảng Nam")
                        .description("Đô thị cổ thương cảng quốc tế sầm uất thế kỷ 16-17, lung linh trong ánh đèn lồng rực rỡ và những mái ngói rêu phong.")
                        .imageUrl("https://images.pexels.com/photos/28146542/pexels-photo-28146542.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("15.8833330"))
                        .longitude(new BigDecimal("108.3333330"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Rừng Dừa Bảy Mẫu")
                        .address("Cẩm Thanh, Hội An, Quảng Nam")
                        .description("Vùng sinh thái sông nước độc đáo với trải nghiệm chèo thuyền thúng xoay điệu nghệ giữa bạt ngàn dừa nước.")
                        .imageUrl("https://images.pexels.com/photos/35880868/pexels-photo-35880868.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("15.8672000"))
                        .longitude(new BigDecimal("108.3719000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bà Nà Hills & Cầu Vàng")
                        .address("Hòa Ninh, Hòa Vang, TP. Đà Nẵng")
                        .description("Khu du lịch trên đỉnh núi Chúa nổi tiếng toàn cầu với Cầu Vàng được đôi bàn tay khổng lồ rêu phong nâng đỡ.")
                        .imageUrl("https://images.unsplash.com/photo-1696993545232-2b2717676c40?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("15.9988500"))
                        .longitude(new BigDecimal("107.9961600"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bán Đảo Sơn Trà & Chùa Linh Ứng")
                        .address("Hoàng Sa, Thọ Quang, Sơn Trà, TP. Đà Nẵng")
                        .description("Lá phổi xanh của Đà Nẵng nơi có tượng Phật Bà Quan Âm cao 67m hướng ra biển Đông và loài voọc chà vá chân nâu quý hiếm.")
                        .imageUrl("https://images.unsplash.com/photo-1560964645-f9c3a3857831?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("16.1001000"))
                        .longitude(new BigDecimal("108.2778000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Hồ Xuân Hương")
                        .address("Phường 1, TP. Đà Lạt, Lâm Đồng")
                        .description("Biểu tượng của thành phố ngàn hoa với khối nụ hoa Atiso và đóa hoa dã quỳ khổng lồ bằng kính màu rực rỡ. Ảnh: Kanazawarui; https://commons.wikimedia.org/wiki/File:H%E1%BB%93_Xu%C3%A2n_H%C6%B0%C6%A1ng.jpg; https://creativecommons.org/licenses/by-sa/3.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.")
                        .imageUrl("https://thumb.wikimedia.org/wikipedia/commons/thumb/d/da/H%E1%BB%93_Xu%C3%A2n_H%C6%B0%C6%A1ng.jpg/1280px-H%E1%BB%93_Xu%C3%A2n_H%C6%B0%C6%A1ng.jpg")
                        .latitude(new BigDecimal("11.9398800"))
                        .longitude(new BigDecimal("108.4449800"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Đồi Chè Cầu Đất")
                        .address("Thôn Cầu Đất, Xuân Trường, TP. Đà Lạt")
                        .description("Đồi chè trăm tuổi xanh mướt ngút ngàn, điểm săn mây bình minh tuyệt đẹp cùng các tuabin gió khổng lồ. Ảnh: Thebell1992; https://commons.wikimedia.org/wiki/File:Che-cau-dat-da-lat.jpg; https://creativecommons.org/licenses/by-sa/4.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.")
                        .imageUrl("https://upload.wikimedia.org/wikipedia/commons/6/6f/Che-cau-dat-da-lat.jpg")
                        .latitude(new BigDecimal("11.8817711"))
                        .longitude(new BigDecimal("108.5588480"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Chợ Bến Thành")
                        .address("Quận 1, TP. Hồ Chí Minh")
                        .description("Khu chợ lâu đời tại trung tâm Thành phố Hồ Chí Minh, có các hàng ăn và quầy đặc sản địa phương.")
                        .imageUrl("https://images.unsplash.com/photo-1680783307371-749c26e0f5c3?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("10.7725300"))
                        .longitude(new BigDecimal("106.6980400"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bưu Điện Trung Tâm Sài Gòn")
                        .address("02 Công xã Paris, Bến Nghé, Quận 1, TP. Hồ Chí Minh")
                        .description("Công trình kiến trúc Pháp cổ kính xây dựng cuối thế kỷ 19, điểm check-in lịch sử và gửi bưu thiếp lưu niệm.")
                        .imageUrl("https://images.unsplash.com/photo-1679761769662-bdf97aae3e4d?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("10.7797800"))
                        .longitude(new BigDecimal("106.6999600"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bãi Sao Phú Quốc")
                        .address("Ấp Bãi Sao, An Thới, TP. Phú Quốc, Kiên Giang")
                        .description("Một trong những bãi biển đẹp nhất Phú Quốc với bờ cát trắng mịn như kem và hàng dừa nghiêng soi bóng nước trong vắt. Ảnh: Vnecofriendly; https://commons.wikimedia.org/wiki/File:Star_Beach_(B%C3%A3i_Sao).jpg; https://creativecommons.org/licenses/by-sa/4.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.")
                        .imageUrl("https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ad/Star_Beach_(B%C3%A3i_Sao).jpg/1280px-Star_Beach_(B%C3%A3i_Sao).jpg")
                        .latitude(new BigDecimal("10.0543000"))
                        .longitude(new BigDecimal("104.0322000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Quần đảo An Thới & Cáp treo Hòn Thơm")
                        .address("An Thới, TP. Phú Quốc, Kiên Giang")
                        .description("Cáp treo ba dây vượt biển dài nhất thế giới nối sang đảo Hòn Thơm và cụm đảo hoang sơ lặn ngắm san hô tự nhiên. Ảnh: Vivu Vietnam; https://commons.wikimedia.org/wiki/File:Cap-treo-hon-thom-4.jpg; https://creativecommons.org/licenses/by-sa/4.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.")
                        .imageUrl("https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d3/Cap-treo-hon-thom-4.jpg/1280px-Cap-treo-hon-thom-4.jpg")
                        .latitude(new BigDecimal("9.9558000"))
                        .longitude(new BigDecimal("104.0160920"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Chợ Nổi Cái Răng")
                        .address("Sông Cần Thơ, Cái Răng, TP. Cần Thơ")
                        .description("Chợ nổi đặc trưng của miền Tây Nam Bộ với hàng trăm ghe xuồng buôn bán nông sản, bún riêu trên sông buổi sáng sớm.")
                        .imageUrl("https://images.unsplash.com/photo-1705589244475-7ebbc0d3a842?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("10.0035000"))
                        .longitude(new BigDecimal("105.7483000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bãi biển Mỹ Khê Đà Nẵng")
                        .address("Võ Nguyên Giáp, Phước Mỹ, Sơn Trà, TP. Đà Nẵng")
                        .description("Bãi biển công cộng ở phía đông Đà Nẵng, có bãi cát dài và các khu tắm biển được quản lý.")
                        .imageUrl("https://images.unsplash.com/photo-1723142282970-1fd415eec1ad?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("16.0703100"))
                        .longitude(new BigDecimal("108.2464000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Danh Thắng Ngũ Hành Sơn")
                        .address("Hòa Hải, Ngũ Hành Sơn, TP. Đà Nẵng")
                        .description("Quần thể 5 ngọn núi đá vôi với hệ thống hang động huyền ảo, chùa chiền cổ kính và làng nghề điêu khắc đá Non Nước.")
                        .imageUrl("https://images.pexels.com/photos/29818879/pexels-photo-29818879.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("16.0042000"))
                        .longitude(new BigDecimal("108.2635000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Chợ Hàn Đà Nẵng")
                        .address("119 Trần Phú, Hải Châu 1, Hải Châu, TP. Đà Nẵng")
                        .description("Khu chợ truyền thống nổi tiếng trung tâm Đà Nẵng, thiên đường mua sắm hải sản khô, chả bò và quà lưu niệm.")
                        .imageUrl("https://images.pexels.com/photos/34009126/pexels-photo-34009126.jpeg?auto=compress&cs=tinysrgb&w=1200")
                        .latitude(new BigDecimal("16.0682000"))
                        .longitude(new BigDecimal("108.2246000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                Place.builder()
                        .name("Bãi biển Trần Phú Nha Trang")
                        .address("Đường Trần Phú, phường Nha Trang, tỉnh Khánh Hòa")
                        .description("Bãi biển đô thị trung tâm Nha Trang chạy dọc đại lộ Trần Phú, thuận tiện đi bộ và ngắm bình minh trên vịnh.")
                        .imageUrl("https://images.unsplash.com/photo-1519575640385-ce7bb54a2ce3?auto=format&fit=crop&w=1200&q=80")
                        .latitude(new BigDecimal("12.2502000"))
                        .longitude(new BigDecimal("109.1968000"))
                        .status(PlaceStatus.ACTIVE)
                        .build(),
                seedPlace("Hồ Tây Hà Nội", "Ven Hồ Tây, Hà Nội", "Hồ tự nhiên lớn của Hà Nội, phù hợp đi bộ ven hồ và ngắm cảnh vào buổi chiều. Ảnh: Rungbachduong; https://commons.wikimedia.org/wiki/File:West_Lake_(Hanoi).jpg; https://creativecommons.org/licenses/by-sa/3.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.",
                        "21.0572000", "105.8207000", "https://thumb.wikimedia.org/wikipedia/commons/thumb/9/9a/West_Lake_(Hanoi).jpg/1280px-West_Lake_(Hanoi).jpg"),
                seedPlace("Trung tâm Sa Pa", "Khu trung tâm Sa Pa, Lào Cai", "Khu hồ và các tuyến phố trung tâm Sa Pa, thuận tiện nghỉ chân giữa các chuyến tham quan. Ảnh: Bùi Thụy Đào Nguyên; https://commons.wikimedia.org/wiki/File:Th%E1%BB%8B_tr%E1%BA%A5n_Sa_Pa.jpg; https://creativecommons.org/licenses/by-sa/4.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.",
                        "22.3364000", "103.8439000", "https://thumb.wikimedia.org/wikipedia/commons/thumb/f/f1/Th%E1%BB%8B_tr%E1%BA%A5n_Sa_Pa.jpg/1280px-Th%E1%BB%8B_tr%E1%BA%A5n_Sa_Pa.jpg"),
                seedPlace("Núi Hàm Rồng Sa Pa", "Đường Hàm Rồng, Sa Pa, Lào Cai", "Khu tham quan có vườn hoa, bậc đá và điểm ngắm thị trấn từ trên cao. Ảnh: Casablanca1911; https://commons.wikimedia.org/wiki/File:Sapa3.jpg; https://creativecommons.org/licenses/by/3.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.",
                        "22.3315000", "103.8470000", "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1f/Sapa3.jpg/1280px-Sapa3.jpg"),
                seedPlace("Núi Langbiang", "Lạc Dương, Lâm Đồng", "Khu núi phía bắc Đà Lạt, có các tuyến ngắm cảnh và hoạt động ngoài trời theo tuyến được phép.",
                        "12.0269000", "108.4285000", "https://images.pexels.com/photos/37443359/pexels-photo-37443359.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Chợ Đà Lạt", "Nguyễn Thị Minh Khai, Đà Lạt, Lâm Đồng", "Chợ trung tâm Đà Lạt với nông sản và khu ẩm thực buổi tối quanh chợ.",
                        "11.9415000", "108.4373000", "https://images.pexels.com/photos/28211446/pexels-photo-28211446.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Chợ Dương Đông Phú Quốc", "Trần Phú, Dương Đông, Phú Quốc, An Giang", "Chợ dân sinh cạnh sông Dương Đông, nổi bật với hàng ăn và hải sản buổi sáng.",
                        "10.2171000", "103.9595000", "https://images.pexels.com/photos/8407278/pexels-photo-8407278.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Tam Cốc Ninh Bình", "Văn Lâm, Ninh Hải, Ninh Bình", "Bến thuyền Tam Cốc trên sông Ngô Đồng giữa những dãy núi đá vôi và đồng lúa.",
                        "20.2154000", "105.9379000", "https://images.pexels.com/photos/19757775/pexels-photo-19757775.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Hang Múa Ninh Bình", "Khê Đầu Hạ, Ninh Xuân, Ninh Bình", "Điểm leo bậc đá lên núi ngắm cảnh đồng bằng và sông Ngô Đồng gần Tam Cốc.",
                        "20.2297000", "105.9376000", "https://images.pexels.com/photos/30749503/pexels-photo-30749503.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Chợ Đông Ba Huế", "Trần Hưng Đạo, Huế", "Chợ truyền thống ở trung tâm Huế, thích hợp khám phá món ăn và đặc sản địa phương. Ảnh: Chainwit.; https://commons.wikimedia.org/wiki/File:Dong_Ba_Market_(Hue)_-_Ch%E1%BB%A3_%C4%90%C3%B4ng_Ba_Hu%E1%BA%BF_(July_2024)_-_img_07.jpg; https://creativecommons.org/licenses/by/4.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.",
                        "16.4725860", "107.5882810", "https://thumb.wikimedia.org/wikipedia/commons/thumb/5/51/Dong_Ba_Market_(Hue)_-_Ch%E1%BB%A3_%C4%90%C3%B4ng_Ba_Hu%E1%BA%BF_(July_2024)_-_img_07.jpg/1280px-Dong_Ba_Market_(Hue)_-_Ch%E1%BB%A3_%C4%90%C3%B4ng_Ba_Hu%E1%BA%BF_(July_2024)_-_img_07.jpg"),
                seedPlace("Phố đi bộ Nguyễn Huệ", "Nguyễn Huệ, Thành phố Hồ Chí Minh", "Tuyến phố đi bộ trung tâm thành phố, nối khu trụ sở Ủy ban Nhân dân với bến Bạch Đằng.",
                        "10.7744000", "106.7031000", "https://images.pexels.com/photos/29592502/pexels-photo-29592502.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Bến Ninh Kiều", "Đường Hai Bà Trưng, Cần Thơ", "Công viên và bến sông trung tâm Cần Thơ, là điểm khởi hành phổ biến cho chuyến đi chợ nổi. Ảnh: Bùi Thụy Đào Nguyên; https://commons.wikimedia.org/wiki/File:C%C3%B4ng_vi%C3%AAn_Ninh_Ki%E1%BB%81u.jpg; https://creativecommons.org/licenses/by-sa/3.0/; hiển thị thu nhỏ, không chỉnh sửa nội dung.",
                        "10.0346000", "105.7883000", "https://thumb.wikimedia.org/wikipedia/commons/thumb/8/86/C%C3%B4ng_vi%C3%AAn_Ninh_Ki%E1%BB%81u.jpg/1280px-C%C3%B4ng_vi%C3%AAn_Ninh_Ki%E1%BB%81u.jpg"),
                seedPlace("Tháp Bà Ponagar Nha Trang", "Đường 2 Tháng 4, Nha Trang, Khánh Hòa", "Quần thể tháp Chăm trên đồi bên sông Cái, vẫn là nơi thờ tự và tham quan văn hóa.",
                        "12.2650000", "109.1954000", "https://images.pexels.com/photos/36811953/pexels-photo-36811953.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Cầu Rồng Đà Nẵng", "Đường Nguyễn Văn Linh, Đà Nẵng", "Cầu bắc qua sông Hàn ở trung tâm Đà Nẵng; thời gian biểu diễn cần được kiểm tra theo lịch thực tế.",
                        "16.0611000", "108.2279000", "https://images.pexels.com/photos/2162459/pexels-photo-2162459.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Hồ Tuyền Lâm Đà Lạt", "Khu hồ Tuyền Lâm, Đà Lạt, Lâm Đồng", "Hồ nước phía nam Đà Lạt, có bờ rừng thông và các khu dịch vụ nghỉ ngơi ven hồ.",
                        "11.9020000", "108.4371000", "https://images.pexels.com/photos/32457295/pexels-photo-32457295.jpeg?auto=compress&cs=tinysrgb&w=1200"),
                seedPlace("Lăng Khải Định Huế", "Châu Chữ, Huế", "Lăng vua Khải Định với kiến trúc kết hợp nhiều phong cách và trang trí khảm sành sứ đặc sắc.",
                        "16.3986000", "107.5909000", "https://images.pexels.com/photos/18509405/pexels-photo-18509405.jpeg?auto=compress&cs=tinysrgb&w=1200")
        );

        for (Place d : list) {
            if (d.getName().startsWith("Chợ ")) {
                d.setCategory(PlaceCategory.SHOPPING);
            }
            String legacyName = switch (d.getName()) {
                case "Hồ Xuân Hương" -> "Hồ Xuân Hương & Quảng Trường Lâm Viên";
                case "Chợ Bến Thành" -> "Chợ Bến Thành & Phố Đi Bộ Nguyễn Huệ";
                default -> null;
            };
            Optional<Place> legacyPlace = legacyName == null ? Optional.empty()
                    : placeRepository.findByNameAndAddress(legacyName, d.getAddress());
            Place existing = placeRepository.findByNameAndAddress(d.getName(), d.getAddress()).or(() -> legacyPlace)
                    .orElseGet(() -> {
                        List<Place> matches = placeRepository.findAllByName(d.getName());
                        if (matches.isEmpty()) {
                            return null;
                        }

                        List<Place> compatibleCandidates = new ArrayList<>();
                        for (Place candidate : matches) {
                            // If both have non-empty addresses and they differ, they are distinct physical branches - NEVER merge!
                            if (d.getAddress() != null && !d.getAddress().isBlank()
                                    && candidate.getAddress() != null && !candidate.getAddress().isBlank()) {
                                if (!d.getAddress().trim().equalsIgnoreCase(candidate.getAddress().trim())) {
                                    continue; // Distinct address -> distinct branch, do not merge!
                                }
                            }

                            // Supporting spatial proximity check
                            if (d.getLatitude() != null && d.getLongitude() != null
                                    && candidate.getLatitude() != null && candidate.getLongitude() != null) {
                                double distance = haversineMeters(
                                        d.getLatitude().doubleValue(), d.getLongitude().doubleValue(),
                                        candidate.getLatitude().doubleValue(), candidate.getLongitude().doubleValue()
                                );
                                if (distance <= 50.0) {
                                    compatibleCandidates.add(candidate);
                                }
                            }
                        }

                        // Exactly one compatible candidate matching both address & proximity
                        if (compatibleCandidates.size() == 1) {
                            return compatibleCandidates.get(0);
                        }

                        // If multiple compatible candidates are close: ambiguity exists -> DO NOT merge arbitrarily!
                        if (compatibleCandidates.size() > 1) {
                            log.warn("Multiple candidates found for place '{}' within proximity; avoiding arbitrary merge", d.getName());
                        }

                        // Fallback: If only 1 match exists in total AND both addresses are null
                        if (matches.size() == 1 && (matches.get(0).getAddress() == null && d.getAddress() == null)) {
                            return matches.get(0);
                        }

                        return null;
                    });
            Place placeToUse;
            if (existing != null) {
                placeToUse = existing;
            } else {
                placeToUse = placeRepository.save(d);
            }
            map.put(d.getName(), placeToUse);

            // Ensure canonical provider mapping exists
            String providerPlaceId = "dest_" + placeToUse.getPlaceId();
            if (!placeProviderMappingRepository.existsByProviderAndProviderPlaceId("DESTINATION_CATALOG", providerPlaceId)) {
                PlaceProviderMapping mapping = PlaceProviderMapping.builder()
                        .place(placeToUse)
                        .provider("DESTINATION_CATALOG")
                        .providerPlaceId(providerPlaceId)
                        .providerType("destination")
                        .metadataJson("{\"place_id\":" + placeToUse.getPlaceId() + "}")
                        .lastSyncedAt(LocalDateTime.now())
                        .build();
                placeProviderMappingRepository.save(mapping);
            }
        }

        return map;
    }

    private Place seedPlace(String name, String address, String description,
                            String latitude, String longitude, String imageUrl) {
        return Place.builder().name(name).address(address).description(description)
                .latitude(new BigDecimal(latitude)).longitude(new BigDecimal(longitude))
                .imageUrl(imageUrl).status(PlaceStatus.ACTIVE).build();
    }
    private Map<String, Itinerary> seedItineraries(Map<String, User> userMap) {
        Map<String, Itinerary> map = new LinkedHashMap<>();

        User viet = userMap.get("traveler_viet");
        User linh = userMap.get("wanderer_linh");
        User khoa = userMap.get("foodie_khoa");
        User an = userMap.get("nature_an");
        User duy = userMap.get("hiker_duy");
        User mai = userMap.get("island_mai");
        User tuan = userMap.get("backpacker_tuan");
        User spammer = userMap.get("banned_spammer");

        // Keep the historical title as the lookup key; only new rows use these definitions.
        Itinerary saPaBase = saveOrGetItinerary(Itinerary.builder()
                .user(duy)
                .title("Sa Pa Hùng Vĩ: Bản Cát Cát và Cáp Treo Fansipan 3N2Đ")
                .description("Ba ngày khám phá bản Cát Cát, đi cáp treo lên Fansipan và dạo Hàm Rồng; dành thời gian nghỉ giữa những chặng đi bộ.")
                .location("Sa Pa, Lào Cai")
                .coverImage("https://images.pexels.com/photos/30172036/pexels-photo-30172036.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Phiêu lưu – mạo hiểm"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build());
        map.put("sa_pa_trekking", saPaBase);

        // A separate sample itinerary; it is not a reuse event and has no source relationship.
        Itinerary saPaPersonalized = saveOrGetItinerary(Itinerary.builder()
                .user(khoa)
                .title("Fansipan & Săn Mây Sa Pa Cá Nhân Hóa (Bản nhẹ nhàng)")
                .description("Chuyến đi nhẹ nhàng kết hợp cáp treo Fansipan, bản làng Sa Pa và bữa tối cá tầm địa phương.")
                .location("Sa Pa, Lào Cai")
                .coverImage("https://images.pexels.com/photos/30172036/pexels-photo-30172036.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Ẩm thực"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build());
        map.put("sa_pa_derived", saPaPersonalized);

        // Itinerary 1: Ha Noi Food & Heritage by viet
        map.put("hanoi_food", saveOrGetItinerary(Itinerary.builder()
                .user(viet)
                .title("Khám phá 36 Phố Phường Hà Nội & Ẩm thực Thủ Đô 2N1Đ")
                .description("Hai ngày dạo Hồ Hoàn Kiếm, ghé Hồ Tây và Văn Miếu, thưởng thức món ăn phố cổ cùng cà phê trứng.")
                .location("Hà Nội")
                .coverImage("https://images.unsplash.com/photo-1639484072046-6ac4984061e1?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Ẩm thực"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 2: Da Nang - Hoi An by linh
        map.put("danang_hoian", saveOrGetItinerary(Itinerary.builder()
                .user(linh)
                .title("Hành Trình Di Sản Miền Trung: Đà Nẵng - Hội An 4N3Đ")
                .description("Bốn ngày theo tuyến Sơn Trà – Mỹ Khê, Bà Nà, rừng dừa Cẩm Thanh – Hội An và Ngũ Hành Sơn; có khoảng nghỉ và thời gian di chuyển giữa các điểm.")
                .location("Đà Nẵng")
                .coverImage("https://images.unsplash.com/photo-1723142282970-1fd415eec1ad?auto=format&fit=crop&w=1200&q=80")
                .totalDays(4)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 3: Da Lat Cloud Hunting by an
        map.put("dalat_clouds", saveOrGetItinerary(Itinerary.builder()
                .user(an)
                .title("Đà Lạt Mộng Mơ: Săn Mây, Cà Phê & Đồi Chè 3N2Đ")
                .description("Thức dậy sớm đón bình minh biển mây Cầu Đất, dạo quanh Hồ Xuân Hương thơ mộng và thưởng thức bánh tráng nướng đêm lạnh.")
                .location("Đà Lạt, Lâm Đồng")
                .coverImage("https://images.pexels.com/photos/37443359/pexels-photo-37443359.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 4: Phu Quoc Resort by mai
        map.put("phuquoc_resort", saveOrGetItinerary(Itinerary.builder()
                .user(mai)
                .title("Nghỉ Dưỡng Thiên Đường Biển Đảo Phú Quốc 4N3Đ")
                .description("Bốn ngày nghỉ dưỡng Bãi Sao, đi cáp treo Hòn Thơm, khám phá chợ Dương Đông và dành những buổi chiều nghỉ biển.")
                .location("Phú Quốc, Kiên Giang")
                .coverImage("https://images.unsplash.com/photo-1732243395944-cb3ff9311091?auto=format&fit=crop&w=1200&q=80")
                .totalDays(4)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 5: Ninh Binh Trang An by tuan
        map.put("ninhbinh_trangan", saveOrGetItinerary(Itinerary.builder()
                .user(tuan)
                .title("Hà Nội - Ninh Bình - Tràng An Non Nước Hữu Tình 2N1Đ")
                .description("Ngồi thuyền nan xuôi dòng Sào Khê khám phá các hang động Tràng An, leo đỉnh Hang Múa ngắm toàn cảnh thung lũng Tam Cốc mùa lúa chín.")
                .location("Ninh Bình")
                .coverImage("https://images.pexels.com/photos/34997380/pexels-photo-34997380.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 6: Hue Imperial Heritage by linh
        map.put("hue_heritage", saveOrGetItinerary(Itinerary.builder()
                .user(linh)
                .title("Cố Đô Huế: Đại Nội, Thiên Mụ và Ẩm Thực 2N1Đ")
                .description("Hai ngày tìm hiểu Đại Nội, viếng chùa Thiên Mụ và thưởng thức món ăn tại chợ Đông Ba, kết thúc sớm ngày cuối.")
                .location("Huế, Thừa Thiên Huế")
                .coverImage("https://images.unsplash.com/photo-1765034841805-8330b54bfdb7?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 7: Ha Long Bay Cruise by an
        map.put("halong_cruise", saveOrGetItinerary(Itinerary.builder()
                .user(an)
                .title("Du Thuyền Vịnh Hạ Long & Ngắm Hoàng Hôn 2N1Đ")
                .description("Hai ngày một đêm trên du thuyền ghép: ngắm vịnh, kayak và thăm hang theo tuyến nhà tàu. Chi phí gói tính theo một người, gồm nghỉ đêm và bữa ăn.")
                .location("Hạ Long, Quảng Ninh")
                .coverImage("https://images.unsplash.com/photo-1675111066042-9baa4c343157?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 8: Sai Gon 1 Day by khoa
        map.put("saigon_oneday", saveOrGetItinerary(Itinerary.builder()
                .user(khoa)
                .title("Sài Gòn Sôi Động: Lịch Sử Kiến Trúc & Cà Phê Bệt 1 Ngày")
                .description("Một ngày tham quan Bưu điện Trung tâm, ăn trưa tại chợ Bến Thành và dạo phố đi bộ Nguyễn Huệ lúc chiều mát.")
                .location("TP. Hồ Chí Minh")
                .coverImage("https://images.unsplash.com/photo-1680783307371-749c26e0f5c3?auto=format&fit=crop&w=1200&q=80")
                .totalDays(1)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Ẩm thực"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 9: Can Tho Floating Market by viet
        map.put("cantho_market", saveOrGetItinerary(Itinerary.builder()
                .user(viet)
                .title("Miền Tây Sông Nước: Ninh Kiều và Chợ Nổi Cái Răng 2N1Đ")
                .description("Ngày đầu nghỉ và dạo bến Ninh Kiều; sáng hôm sau đi thuyền ghép đến chợ nổi Cái Răng và dùng bữa sáng trên sông.")
                .location("Cần Thơ")
                .coverImage("https://images.unsplash.com/photo-1705589244475-7ebbc0d3a842?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 10: Phu Quoc Diving by mai
        map.put("phuquoc_diving", saveOrGetItinerary(Itinerary.builder()
                .user(mai)
                .title("Phú Quốc Nam Đảo: Bãi Sao và Cáp Treo Hòn Thơm 3N2Đ")
                .description("Ba ngày khám phá Nam đảo: nghỉ ở Bãi Sao, dành một ngày đi cáp treo và vui chơi Hòn Thơm, kết thúc sớm ngày về.")
                .location("Phú Quốc, Kiên Giang")
                .coverImage("https://images.unsplash.com/photo-1732243395944-cb3ff9311091?auto=format&fit=crop&w=1200&q=80")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 11: Da Lat highlands by duy
        map.put("dalat_camping", saveOrGetItinerary(Itinerary.builder()
                .user(duy)
                .title("Đà Lạt Xanh: Langbiang và Bình Minh Cầu Đất 2N1Đ")
                .description("Hai ngày tham quan Langbiang, khám phá món nóng ở chợ Đà Lạt và đón bình minh tại Cầu Đất; không bao gồm cắm trại qua đêm.")
                .location("Đà Lạt, Lâm Đồng")
                .coverImage("https://images.pexels.com/photos/37443359/pexels-photo-37443359.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Phiêu lưu – mạo hiểm"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 12: Private Itinerary 1 by an
        map.put("private_honeymoon", saveOrGetItinerary(Itinerary.builder()
                .user(an)
                .title("Kế hoạch trăng mật riêng tư Đà Lạt (Chuyến đi bí mật)")
                .description("Ba ngày riêng tư tại Hồ Xuân Hương, hồ Tuyền Lâm và đồi chè Cầu Đất, dành thời gian nghỉ ngơi giữa những buổi dạo hồ.")
                .location("Đà Lạt, Lâm Đồng")
                .coverImage("https://images.pexels.com/photos/37443359/pexels-photo-37443359.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 13: Private Itinerary 2 by tuan
        map.put("private_northwest", saveOrGetItinerary(Itinerary.builder()
                .user(tuan)
                .title("Sa Pa Năm Ngày: Bản Làng, Fansipan và Những Khoảng Nghỉ")
                .description("Kế hoạch riêng tư năm ngày ở Sa Pa, kết hợp Cát Cát, Fansipan, Hàm Rồng và một ngày nghỉ nhẹ để không dồn quá nhiều chặng leo núi.")
                .location("Sa Pa, Lào Cai")
                .coverImage("https://images.pexels.com/photos/30172036/pexels-photo-30172036.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(5)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Phiêu lưu – mạo hiểm"))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 14: Moderated Hidden Itinerary by viet
        map.put("hidden_itinerary", saveOrGetItinerary(Itinerary.builder()
                .user(viet)
                .title("Đà Nẵng Hai Ngày: Sơn Trà, Mỹ Khê và Ngũ Hành Sơn")
                .description("Hai ngày khám phá Sơn Trà, nghỉ biển Mỹ Khê, dạo sông Hàn và tham quan Ngũ Hành Sơn trước khi về.")
                .location("Đà Nẵng")
                .coverImage("https://images.unsplash.com/photo-1723142282970-1fd415eec1ad?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.HIDDEN)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 15: Hanoi day trip by khoa; retain the old deleted demo row if it already exists.
        map.put("deleted_itinerary", saveOrGetItinerary(Itinerary.builder()
                .user(khoa)
                .title("Hà Nội Một Ngày: Văn Miếu và Nhịp Sống Phố Cổ")
                .description("Chuyến đi trong ngày từ Văn Miếu đến khu phố cổ, dành buổi chiều đi bộ ven Hồ Hoàn Kiếm.")
                .location("Hà Nội")
                .coverImage("https://images.unsplash.com/photo-1639484072046-6ac4984061e1?auto=format&fit=crop&w=1200&q=80")
                .totalDays(1)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        // Itinerary 16: Banned User Itinerary
        map.put("banned_itinerary", saveOrGetItinerary(Itinerary.builder()
                .user(spammer)
                .title("Nha Trang Ba Ngày: Biển Trần Phú và Tháp Bà Ponagar")
                .description("Ba ngày nghỉ biển Trần Phú và tìm hiểu kiến trúc Chăm tại Tháp Bà Ponagar; ngày cuối ngắm bình minh và kết thúc sớm.")
                .location("Nha Trang, Khánh Hòa")
                .coverImage("https://images.unsplash.com/photo-1519575640385-ce7bb54a2ce3?auto=format&fit=crop&w=1200&q=80")
                .totalDays(3)
                .budget(BigDecimal.ZERO)
                .category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build()));

        map.put("hanoi_heritage_walk", saveOrGetItinerary(Itinerary.builder()
                .user(an)
                .title("Hà Nội Cuối Tuần: Hồ Gươm, Văn Miếu và Phố Cổ 2N1Đ")
                .description("Hai ngày đi bộ quanh trung tâm Hà Nội, ghé di tích lịch sử và dành thời gian thưởng thức món ăn phố cổ.")
                .location("Hà Nội")
                .coverImage("https://images.unsplash.com/photo-1639484072046-6ac4984061e1?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2).budget(BigDecimal.ZERO).category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("hoi_an_craft_village", saveOrGetItinerary(Itinerary.builder()
                .user(linh)
                .title("Hội An Chậm Rãi: Phố Cổ và Rừng Dừa 2N1Đ")
                .description("Hai ngày thư thả khám phá kiến trúc phố cổ và trải nghiệm thuyền thúng ở Cẩm Thanh, tránh đi vòng qua Đà Nẵng.")
                .location("Hội An, Quảng Nam")
                .coverImage("https://images.pexels.com/photos/28146542/pexels-photo-28146542.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(2).budget(BigDecimal.ZERO).category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("hue_family_heritage", saveOrGetItinerary(Itinerary.builder()
                .user(tuan)
                .title("Huế Ba Ngày: Đại Nội, Thiên Mụ và Lăng Khải Định")
                .description("Ba ngày chậm rãi ở Đại Nội, lăng Khải Định, chùa Thiên Mụ và chợ Đông Ba; dành thời gian nghỉ dài buổi trưa và khám phá ẩm thực Huế.")
                .location("Huế, Thừa Thiên Huế")
                .coverImage("https://images.unsplash.com/photo-1765034841805-8330b54bfdb7?auto=format&fit=crop&w=1200&q=80")
                .totalDays(3).budget(BigDecimal.ZERO).category(seedCategory("Văn hóa – lịch sử"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("danang_coast", saveOrGetItinerary(Itinerary.builder()
                .user(khoa)
                .title("Đà Nẵng Biển Xanh: Mỹ Khê, Sơn Trà và Ngũ Hành Sơn 2N1Đ")
                .description("Hai ngày ven biển với thời gian nghỉ hợp lý, ghé bán đảo Sơn Trà và dạo khu vực trung tâm thành phố.")
                .location("Đà Nẵng")
                .coverImage("https://images.unsplash.com/photo-1723142282970-1fd415eec1ad?auto=format&fit=crop&w=1200&q=80")
                .totalDays(2).budget(BigDecimal.ZERO).category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("dalat_cafe_gardens", saveOrGetItinerary(Itinerary.builder()
                .user(mai)
                .title("Đà Lạt Thảnh Thơi: Rừng Thông, Hồ Xuân Hương và Cầu Đất 2N1Đ")
                .description("Chuyến nghỉ ngắn giữa khí hậu cao nguyên, kết hợp đi bộ quanh hồ, tham quan đồi chè và nghỉ tại quán cà phê địa phương.")
                .location("Đà Lạt, Lâm Đồng")
                .coverImage("https://images.pexels.com/photos/37443359/pexels-photo-37443359.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(2).budget(BigDecimal.ZERO).category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("phuquoc_family_beach", saveOrGetItinerary(Itinerary.builder()
                .user(duy)
                .title("Phú Quốc Cùng Gia Đình: Bãi Sao và Nam Đảo 3N2Đ")
                .description("Lịch trình nghỉ dưỡng vừa phải với thời gian tắm biển, khám phá Nam Đảo và các buổi tối linh hoạt cho gia đình.")
                .location("Phú Quốc, Kiên Giang")
                .coverImage("https://images.unsplash.com/photo-1732243395944-cb3ff9311091?auto=format&fit=crop&w=1200&q=80")
                .totalDays(3).budget(BigDecimal.ZERO).category(seedCategory("Nghỉ dưỡng"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        map.put("ninhbinh_slow_travel", saveOrGetItinerary(Itinerary.builder()
                .user(viet)
                .title("Ninh Bình Chậm Rãi: Tràng An, Tam Cốc và Hang Múa 3N2Đ")
                .description("Ba ngày khám phá cảnh quan núi đá vôi, đi thuyền ở Tràng An và dành riêng một buổi cho tuyến Tam Cốc – Hang Múa.")
                .location("Ninh Bình")
                .coverImage("https://images.pexels.com/photos/34997380/pexels-photo-34997380.jpeg?auto=compress&cs=tinysrgb&w=1200")
                .totalDays(3).budget(BigDecimal.ZERO).category(seedCategory("Khám phá thiên nhiên"))
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE)
                .viewCount(0).favoriteCount(0).ratingCount(0).commentCount(0).reuseCount(0).build()));

        return map;
    }

    private Itinerary saveOrGetItinerary(Itinerary itin) {
        Optional<Itinerary> existing = itineraryRepository.findByTitleAndUser_UserId(
                itin.getTitle(), itin.getUser().getUserId());
        String legacyTitle = LEGACY_SEED_TITLES.get(itin.getTitle());
        if (existing.isEmpty() && legacyTitle != null) {
            existing = itineraryRepository.findByTitleAndUser_UserId(legacyTitle, itin.getUser().getUserId());
        }
        if (existing.isPresent()) {
            return existing.get();
        }
        Itinerary saved = itineraryRepository.save(itin);
        newlySeededItineraryIds.add(saved.getItineraryId());
        return saved;
    }

    private void seedDaysAndActivities(Map<String, Itinerary> itineraryMap, Map<String, Place> placeMap) {
        Map<String, List<List<Activity>>> plans = seedActivityPlans(placeMap);
        LocalDate firstDate = LocalDate.now().plusDays(1);
        for (Map.Entry<String, Itinerary> entry : itineraryMap.entrySet()) {
            Itinerary itinerary = entry.getValue();
            // Existing demo rows may have been edited, partially deleted or personalized by a user.
            // Do not reconstruct their days, activities or budget on restart.
            if (!newlySeededItineraryIds.contains(itinerary.getItineraryId())) {
                continue;
            }
            List<List<Activity>> itineraryPlan = plans.get(entry.getKey());
            if (itineraryPlan == null || itineraryPlan.size() != itinerary.getTotalDays()) {
                throw new IllegalStateException("Seed day count does not match itinerary: " + entry.getKey());
            }
            for (int dayIndex = 0; dayIndex < itineraryPlan.size(); dayIndex++) {
                List<Activity> dayPlan = itineraryPlan.get(dayIndex);
                ItineraryDay day = itineraryDayRepository.save(ItineraryDay.builder()
                        .itinerary(itinerary).dayNumber(dayIndex + 1)
                        .title("Ngày " + (dayIndex + 1) + ": " + dayPlan.get(0).getName())
                        .date(firstDate.plusDays(dayIndex)).build());
                for (int activityIndex = 0; activityIndex < dayPlan.size(); activityIndex++) {
                    Activity planned = dayPlan.get(activityIndex);
                    saveActivityIfNotExists(day, activityIndex + 1, planned.getName(), planned.getDescription(),
                            planned.getStartTime(), planned.getEndTime(), planned.getCost(), planned.getPlace());
                }
            }
            synchronizeNewItineraryBudget(itinerary);
        }
    }

    private void synchronizeNewItineraryBudget(Itinerary itinerary) {
        // Use the same active-activity aggregate as ItineraryServiceImpl; never reset an existing budget.
        activityRepository.flush();
        BigDecimal totalCost = activityRepository.sumCostByItineraryId(itinerary.getItineraryId());
        itinerary.setBudget(totalCost != null ? totalCost : BigDecimal.ZERO);
        itineraryRepository.save(itinerary);
    }

    /**
     * Curated local plans, prepared offline. Prices are estimated VND per adult, not group prices
     * or guaranteed ticket quotes. Gaps allow meals, rest and travel; consecutive visits to a
     * resort/cruise base are intentional. No HTTP request is performed by any seed method.
     */
    private Map<String, List<List<Activity>>> seedActivityPlans(Map<String, Place> places) {
        var hanoiArrival = List.of(
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Đến Hà Nội, dạo Hồ Gươm", "10:00", "11:30", 0,
                        "Bắt đầu sau giờ đến thành phố; đi bộ quanh hồ và quan sát Tháp Rùa từ bờ."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Ăn trưa và nghỉ tại phố cổ", "12:00", "13:30", 120000,
                        "Dự trù một bữa trưa cá nhân trong phố cổ; nghỉ trước giờ tham quan chiều."),
                seedVisit(places, "Hồ Tây Hà Nội", "Dạo Hồ Tây lúc chiều mát", "16:00", "18:00", 80000,
                        "Dự trù di chuyển nội thành và một đồ uống; đi bộ trên đường ven hồ."));
        var hanoiHeritage = List.of(
                seedVisit(places, "Văn Miếu - Quốc Tử Giám", "Tham quan Văn Miếu - Quốc Tử Giám", "08:30", "10:30", 70000,
                        "Dự trù vé người lớn; xem Khuê Văn Các, khu bia tiến sĩ và sân vườn."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Thưởng thức bún chả phố cổ", "11:30", "12:30", 100000,
                        "Trở lại phố cổ để dùng bữa; dự trù chi phí món ăn và nước uống cho một người."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Cà phê trứng và kết thúc chuyến đi", "13:00", "14:00", 60000,
                        "Nghỉ chân tại khu phố cổ, dành buổi chiều cho hành trình về."));
        var hanoiDayTrip = List.of(
                seedVisit(places, "Văn Miếu - Quốc Tử Giám", "Buổi sáng tìm hiểu Văn Miếu", "09:00", "11:00", 70000,
                        "Tham quan công trình giáo dục cổ, tránh khung giờ nắng mạnh."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Ăn trưa trong khu phố cổ", "12:00", "13:00", 120000,
                        "Dự trù bữa trưa cá nhân, có một giờ để di chuyển từ Văn Miếu."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Đi bộ quanh Hồ Hoàn Kiếm", "15:00", "16:30", 0,
                        "Tản bộ miễn phí quanh bờ hồ trước khi kết thúc chuyến đi trong ngày."));
        var hanoiCulture = List.of(
                seedVisit(places, "Văn Miếu - Quốc Tử Giám", "Đến Hà Nội, tìm hiểu Văn Miếu", "10:00", "12:00", 70000,
                        "Bắt đầu sau giờ đến, tham quan khu di tích và các sân vườn trong giờ mở cửa."),
                seedVisit(places, "Hồ Tây Hà Nội", "Chiều thư thả bên Hồ Tây", "15:00", "17:00", 80000,
                        "Dự trù di chuyển và đồ uống; nghỉ trưa dài trước khi dạo hồ."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Bữa tối trong phố cổ Hà Nội", "18:00", "19:00", 150000,
                        "Dự trù phần ăn cá nhân trong khu phố cổ, thuận tiện quay lại nơi lưu trú."));
        var hanoiFarewell = List.of(
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Buổi sáng ngắm nhịp sống Hồ Gươm", "08:00", "09:30", 0,
                        "Đi bộ miễn phí quanh hồ vào buổi sáng; không mua lại vé di tích hôm trước."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Ăn sáng và cà phê trứng phố cổ", "09:45", "11:00", 120000,
                        "Dự trù bữa sáng muộn và cà phê cho một người."),
                seedVisit(places, "Hồ Hoàn Kiếm & Phố Cổ Hà Nội", "Nghỉ chân trước giờ rời Hà Nội", "12:00", "13:00", 50000,
                        "Dự trù một đồ uống, kết thúc ở trung tâm trước chuyến xe chiều."));
        var sapaArrival = List.of(
                seedVisit(places, "Trung tâm Sa Pa", "Đến Sa Pa và nghỉ cạnh hồ", "10:00", "11:00", 0,
                        "Bắt đầu sau chuyến xe đến thị trấn; dành thời gian thích nghi với khí hậu."),
                seedVisit(places, "Bản Cát Cát", "Khám phá bản Cát Cát", "14:00", "17:00", 200000,
                        "Dự trù vé và xe đi về theo một người; đi bộ theo tuyến bản, xem dệt vải và thác Tiên Sa."),
                seedVisit(places, "Trung tâm Sa Pa", "Bữa tối ấm áp tại trung tâm Sa Pa", "18:30", "20:00", 200000,
                        "Dự trù phần ăn cá nhân gần hồ, nghỉ sớm để chuẩn bị cho ngày lên núi."));
        var fansipan = List.of(
                seedVisit(places, "Đỉnh Fansipan - Nóc Nhà Đông Dương", "Cáp treo và tham quan Fansipan", "08:00", "12:00", 1050000,
                        "Dự trù vé cáp treo khứ hồi và phương tiện nối tuyến cho một người; chỉ đi khi thời tiết phù hợp."),
                seedVisit(places, "Đỉnh Fansipan - Nóc Nhà Đông Dương", "Ăn trưa, nghỉ trước khi xuống núi", "12:15", "13:15", 180000,
                        "Ăn tại khu dịch vụ; không thu tiền cáp treo lần thứ hai. Chừa buổi chiều cho hành trình xuống núi."),
                seedVisit(places, "Trung tâm Sa Pa", "Thư giãn sau chuyến lên Fansipan", "16:00", "17:30", 80000,
                        "Trở lại trung tâm, uống nước và đi bộ nhẹ; không bố trí thêm trekking nặng trong ngày."));
        var sapaDeparture = List.of(
                seedVisit(places, "Núi Hàm Rồng Sa Pa", "Dạo vườn hoa núi Hàm Rồng", "08:00", "10:00", 100000,
                        "Dự trù vé; đi theo bậc đá và dừng ở các điểm ngắm cảnh gần trung tâm."),
                seedVisit(places, "Trung tâm Sa Pa", "Ăn trưa trước chuyến xe về", "11:00", "12:00", 120000,
                        "Dự trù phần ăn cá nhân; quay lại trung tâm để thuận tiện lấy hành lý."),
                seedVisit(places, "Trung tâm Sa Pa", "Đi bộ quanh hồ và kết thúc chuyến đi", "12:15", "13:00", 0,
                        "Thời gian linh hoạt trước chuyến xe chiều, không kéo dài lịch tham quan đến tối."));
        var sapaVillage = List.of(
                seedVisit(places, "Bản Cát Cát", "Tìm hiểu nghề thủ công bản Cát Cát", "09:00", "11:30", 200000,
                        "Ngày đi chậm dành cho người thích văn hóa, dự trù vé và di chuyển cá nhân."),
                seedVisit(places, "Bản Cát Cát", "Nghỉ trưa trong bản", "12:00", "13:00", 120000,
                        "Dự trù bữa trưa, nghỉ sau quãng đường nhiều bậc đá."),
                seedVisit(places, "Trung tâm Sa Pa", "Dạo trung tâm và chọn món ăn địa phương", "16:30", "18:00", 150000,
                        "Kết thúc ở trung tâm, dự trù đồ ăn và nước uống; không quay lại bản trong ngày."));
        var sapaRest = List.of(
                seedVisit(places, "Trung tâm Sa Pa", "Buổi sáng nghỉ chân bên hồ Sa Pa", "09:00", "10:30", 60000,
                        "Ngày đệm nghỉ ngơi giữa các chuyến đi bộ, dự trù một đồ uống."),
                seedVisit(places, "Núi Hàm Rồng Sa Pa", "Ngắm cảnh và chụp ảnh Hàm Rồng", "14:00", "16:00", 100000,
                        "Đi chậm theo tuyến ngắn; lần quay lại để chụp cảnh chiều là lựa chọn riêng của chuyến dài ngày."),
                seedVisit(places, "Trung tâm Sa Pa", "Dùng bữa tối và nghỉ sớm", "18:00", "19:00", 150000,
                        "Dự trù bữa tối cá nhân, giữ buổi tối nhẹ nhàng ở trung tâm."));
        var danangArrival = List.of(
                seedVisit(places, "Bán Đảo Sơn Trà & Chùa Linh Ứng", "Viếng chùa Linh Ứng Sơn Trà", "10:00", "11:30", 100000,
                        "Chùa không thu vé; chi phí dự trù di chuyển từ trung tâm cho một người."),
                seedVisit(places, "Bãi biển Mỹ Khê Đà Nẵng", "Nghỉ và tắm biển Mỹ Khê", "15:30", "17:00", 50000,
                        "Bãi biển công cộng miễn phí; dự trù nước uống và dịch vụ cá nhân, tránh giờ nắng mạnh."),
                seedVisit(places, "Cầu Rồng Đà Nẵng", "Dạo Cầu Rồng và dùng bữa tối", "18:00", "19:30", 200000,
                        "Dự trù bữa tối cá nhân; không mặc định có chương trình phun lửa Cầu Rồng vào mọi ngày."));
        var bana = List.of(
                seedVisit(places, "Bà Nà Hills & Cầu Vàng", "Cáp treo và Cầu Vàng Bà Nà", "08:00", "11:00", 1000000,
                        "Dự trù vé và phần di chuyển cá nhân; kiểm tra lịch vận hành trước chuyến đi."),
                seedVisit(places, "Bà Nà Hills & Cầu Vàng", "Ăn trưa trong khu Bà Nà", "11:30", "12:30", 200000,
                        "Phần ăn cá nhân; vé khu du lịch chỉ tính một lần trong ngày."),
                seedVisit(places, "Bà Nà Hills & Cầu Vàng", "Làng Pháp và Fantasy Park", "13:00", "15:00", 0,
                        "Tham quan các khu đã nằm trong vé dự trù; chừa thời gian xuống cáp và về thành phố."));
        var danangBeachArrival = List.of(
                seedVisit(places, "Bãi biển Mỹ Khê Đà Nẵng", "Đến Đà Nẵng, nghỉ ven biển Mỹ Khê", "10:30", "11:30", 60000,
                        "Dự trù đồ uống; nghỉ ở nơi có bóng mát, không tắm biển giữa trưa."),
                seedVisit(places, "Bán Đảo Sơn Trà & Chùa Linh Ứng", "Chiều tham quan chùa Linh Ứng", "15:00", "16:30", 100000,
                        "Dự trù di chuyển cá nhân; chùa không thu vé tham quan, dành thời gian nghỉ trước khi đi."),
                seedVisit(places, "Cầu Rồng Đà Nẵng", "Dạo sông Hàn và ăn tối gần Cầu Rồng", "18:00", "19:30", 200000,
                        "Dự trù phần ăn cá nhân; đi bộ miễn phí ven sông, kiểm tra riêng lịch biểu diễn nếu muốn xem."));
        var hoian = List.of(
                seedVisit(places, "Rừng Dừa Bảy Mẫu", "Thuyền thúng rừng dừa Cẩm Thanh", "09:00", "10:30", 200000,
                        "Dự trù vé và ghế thuyền cho một người, luôn mặc áo phao."),
                seedVisit(places, "Phố Cổ Hội An", "Phố cổ Hội An và bữa trưa Cao Lầu", "12:00", "14:00", 220000,
                        "Dự trù vé tham quan phố cổ và một phần Cao Lầu; có thời gian chuyển từ Cẩm Thanh."),
                seedVisit(places, "Phố Cổ Hội An", "Ngắm đèn lồng bên sông Hoài", "17:30", "19:00", 100000,
                        "Dạo phố cổ và dùng bữa nhẹ; không mặc định đã mua tour thuyền hoặc thả hoa đăng."));
        var marbleDeparture = List.of(
                seedVisit(places, "Danh Thắng Ngũ Hành Sơn", "Tham quan Ngũ Hành Sơn", "08:00", "10:30", 100000,
                        "Dự trù vé và phần di chuyển cá nhân; mang giày bám tốt, leo bậc đá theo sức khỏe."),
                seedVisit(places, "Chợ Hàn Đà Nẵng", "Bữa trưa và đặc sản tại chợ Hàn", "11:30", "12:30", 150000,
                        "Chỉ dự trù ăn uống; quà mua sắm tự chọn không cộng sẵn vào ngân sách."),
                seedVisit(places, "Bãi biển Mỹ Khê Đà Nẵng", "Nghỉ ven biển trước giờ về", "13:30", "14:30", 50000,
                        "Dự trù nước uống; kết thúc sớm để dành thời gian di chuyển ra ga hoặc sân bay."));
        var hoianArrival = List.of(
                seedVisit(places, "Phố Cổ Hội An", "Đến Hội An, dạo những ngôi nhà cổ", "10:00", "11:30", 120000,
                        "Dự trù vé tham quan người lớn; bắt đầu sau giờ đến Hội An."),
                seedVisit(places, "Phố Cổ Hội An", "Ăn trưa Cao Lầu và nghỉ ngơi", "12:00", "13:00", 100000,
                        "Dự trù phần ăn cá nhân trong khu phố cổ."),
                seedVisit(places, "Phố Cổ Hội An", "Đêm đèn lồng bên sông Hoài", "18:00", "19:30", 120000,
                        "Dạo phố cổ sau giờ nắng, dùng bữa tối nhẹ; nghỉ trưa dài để tránh nóng."));
        var hoianDeparture = List.of(
                seedVisit(places, "Rừng Dừa Bảy Mẫu", "Khám phá rừng dừa Bảy Mẫu", "08:30", "10:00", 200000,
                        "Dự trù phần vé và thuyền cá nhân; tuyến riêng ở Cẩm Thanh, không di chuyển lên Bà Nà."),
                seedVisit(places, "Rừng Dừa Bảy Mẫu", "Ăn trưa tại Cẩm Thanh", "11:00", "12:00", 120000,
                        "Dùng bữa tại khu dịch vụ gần rừng dừa trước khi rời Hội An."),
                seedVisit(places, "Phố Cổ Hội An", "Nghỉ chân trước chuyến về", "13:00", "14:00", 60000,
                        "Quay lại khu lưu trú trung tâm, dự trù đồ uống; kết thúc sớm."));
        var dalatArrival = List.of(
                seedVisit(places, "Hồ Xuân Hương", "Đến Đà Lạt, dạo Hồ Xuân Hương", "10:00", "11:30", 0,
                        "Đi bộ miễn phí ven hồ sau giờ đến thành phố, không đi săn mây ngay sau chuyến xe."),
                seedVisit(places, "Hồ Xuân Hương", "Ăn trưa và nghỉ tại trung tâm", "12:00", "13:00", 120000,
                        "Dự trù một phần ăn tại khu dịch vụ quanh hồ."),
                seedVisit(places, "Chợ Đà Lạt", "Ẩm thực chợ đêm Đà Lạt", "18:00", "19:30", 150000,
                        "Dự trù bánh tráng nướng, món nóng và đồ uống cho một người."));
        var caudat = List.of(
                seedVisit(places, "Đồi Chè Cầu Đất", "Bình minh trên đồi chè Cầu Đất", "06:00", "08:00", 150000,
                        "Xuất phát từ trung tâm trước giờ bắt đầu khoảng 60 phút; dự trù di chuyển và khu ngắm cảnh, tùy thời tiết."),
                seedVisit(places, "Đồi Chè Cầu Đất", "Ăn sáng và cà phê cao nguyên", "08:15", "09:15", 100000,
                        "Nghỉ sau giờ ngắm cảnh, dùng bữa và đồ uống tại khu dịch vụ đồi chè."),
                seedVisit(places, "Hồ Xuân Hương", "Trở lại trung tâm và nghỉ ven hồ", "13:00", "14:00", 80000,
                        "Chừa đủ thời gian về trung tâm, dùng đồ uống trước giờ kết thúc chuyến đi."));
        var langbiang = List.of(
                seedVisit(places, "Núi Langbiang", "Khám phá núi Langbiang", "08:00", "11:00", 200000,
                        "Dự trù vé và phần di chuyển cá nhân; chọn tuyến đi bộ ngắn, không tự leo ngoài tuyến."),
                seedVisit(places, "Núi Langbiang", "Bữa trưa tại chân núi Langbiang", "11:30", "12:30", 120000,
                        "Dùng bữa tại khu dịch vụ chân núi trước khi quay lại trung tâm."),
                seedVisit(places, "Chợ Đà Lạt", "Dạo chợ và thưởng thức món nóng", "17:30", "19:00", 150000,
                        "Dự trù bữa tối cá nhân sau thời gian nghỉ ngơi buổi chiều."));
        var tuyenlam = List.of(
                seedVisit(places, "Hồ Tuyền Lâm Đà Lạt", "Buổi sáng thư giãn bên hồ Tuyền Lâm", "09:00", "11:00", 100000,
                        "Dự trù di chuyển từ trung tâm và nước uống; đi bộ ven hồ, không mặc định mua tour thuyền."),
                seedVisit(places, "Hồ Tuyền Lâm Đà Lạt", "Ăn trưa tại khu dịch vụ ven hồ", "11:30", "12:30", 150000,
                        "Dự trù một phần ăn trong khu dịch vụ; giữ khoảng nghỉ dài buổi trưa."),
                seedVisit(places, "Hồ Tuyền Lâm Đà Lạt", "Cà phê ngắm rừng thông Tuyền Lâm", "15:00", "16:30", 80000,
                        "Nghỉ ngơi và dùng đồ uống, kết thúc sớm để trở về Đà Lạt trước khi trời tối."));
        var phuquocArrival = List.of(
                seedVisit(places, "Bãi Sao Phú Quốc", "Đến Nam đảo, nghỉ tại Bãi Sao", "11:00", "12:00", 80000,
                        "Dự trù dịch vụ cá nhân và nước uống; đến sau chuyến bay, nghỉ trong bóng mát."),
                seedVisit(places, "Bãi Sao Phú Quốc", "Ăn trưa bên biển Bãi Sao", "12:15", "13:15", 180000,
                        "Dự trù phần ăn một người; không tính chi phí cả mâm hải sản."),
                seedVisit(places, "Bãi Sao Phú Quốc", "Tắm biển Bãi Sao lúc chiều mát", "16:00", "17:30", 0,
                        "Tắm trong vùng an toàn khi thời tiết cho phép; bãi biển không thu vé vào cửa."));
        var honthom = List.of(
                seedVisit(places, "Quần đảo An Thới & Cáp treo Hòn Thơm", "Cáp treo An Thới - Hòn Thơm", "09:00", "11:00", 800000,
                        "Dự trù vé cáp treo khứ hồi cá nhân; kiểm tra lịch vận hành và gói vé trước khi đi."),
                seedVisit(places, "Quần đảo An Thới & Cáp treo Hòn Thơm", "Ăn trưa và nghỉ tại Hòn Thơm", "11:30", "12:30", 200000,
                        "Phần ăn cá nhân tại khu dịch vụ, nghỉ giữa giờ tham quan."),
                seedVisit(places, "Quần đảo An Thới & Cáp treo Hòn Thơm", "Vui chơi Hòn Thơm và về ga An Thới", "13:00", "15:00", 0,
                        "Chỉ tham gia các hạng mục nằm trong gói vé dự trù; quay về ga trước giờ ngừng cáp."));
        var phuquocTown = List.of(
                seedVisit(places, "Chợ Dương Đông Phú Quốc", "Khám phá chợ Dương Đông", "08:00", "09:30", 80000,
                        "Dự trù bữa sáng tại chợ; ngắm sinh hoạt mua bán, không mặc định đã mua quà."),
                seedVisit(places, "Chợ Dương Đông Phú Quốc", "Ăn trưa và nghỉ tại Dương Đông", "11:30", "12:30", 150000,
                        "Phần ăn cá nhân trước quãng nghỉ dài buổi trưa."),
                seedVisit(places, "Bãi Sao Phú Quốc", "Buổi chiều thư thả trở lại Bãi Sao", "16:00", "17:30", 100000,
                        "Lần trở lại bãi biển dành riêng cho nghỉ dưỡng; dự trù di chuyển và nước uống."));
        var phuquocDeparture = List.of(
                seedVisit(places, "Bãi Sao Phú Quốc", "Đi bộ buổi sáng trên Bãi Sao", "07:00", "08:00", 0,
                        "Ngày cuối nhẹ nhàng ở nơi nghỉ biển, không bố trí tour đảo xa bờ."),
                seedVisit(places, "Bãi Sao Phú Quốc", "Ăn sáng và nghỉ trước giờ về", "08:15", "09:15", 100000,
                        "Dự trù bữa sáng cá nhân, thu xếp đồ đạc và dành thời gian trả phòng."),
                seedVisit(places, "Chợ Dương Đông Phú Quốc", "Dùng bữa trưa và kết thúc chuyến đi", "11:30", "12:30", 150000,
                        "Dự trù phần ăn cá nhân ở Dương Đông; buổi chiều dành cho chuyến bay hoặc tàu về."));
        var trangan = List.of(
                seedVisit(places, "Quần thể danh thắng Tràng An", "Đến Tràng An và đi thuyền ngắm cảnh", "09:30", "12:30", 300000,
                        "Dự trù vé người lớn; chọn một tuyến thuyền chính thức, mặc áo phao suốt hành trình."),
                seedVisit(places, "Quần thể danh thắng Tràng An", "Ăn trưa và nghỉ tại Tràng An", "13:00", "14:00", 180000,
                        "Dự trù bữa trưa cá nhân sau khoảng ba giờ đi thuyền."),
                seedVisit(places, "Tam Cốc Ninh Bình", "Đến Tam Cốc và dạo khu bến thuyền", "16:00", "17:00", 80000,
                        "Dự trù di chuyển và nước uống; dành chiều đầu nhẹ nhàng, không mua vé thuyền lần hai."));
        var tamcoc = List.of(
                seedVisit(places, "Tam Cốc Ninh Bình", "Đi thuyền trên sông Ngô Đồng", "08:00", "10:30", 250000,
                        "Dự trù phần vé và thuyền cá nhân theo giá ghép; kiểm tra bảng giá tại bến, không dùng giá cả đoàn."),
                seedVisit(places, "Tam Cốc Ninh Bình", "Ăn trưa và nghỉ tại Tam Cốc", "11:00", "12:00", 150000,
                        "Dự trù món địa phương cho một người, nghỉ trong khung giờ nắng mạnh."),
                seedVisit(places, "Tam Cốc Ninh Bình", "Đi bộ ngắm đồng lúa Tam Cốc", "15:00", "17:00", 0,
                        "Đi bộ theo đường làng gần nơi lưu trú, tránh quay lại các điểm đã tham quan trong ngày."));
        var ninhbinhDeparture = List.of(
                seedVisit(places, "Hang Múa Ninh Bình", "Ngắm cảnh buổi sáng tại Hang Múa", "08:00", "10:00", 150000,
                        "Dự trù vé và di chuyển cá nhân; buổi sáng mát phù hợp leo bậc đá."),
                seedVisit(places, "Tam Cốc Ninh Bình", "Bữa trưa với cơm cháy Ninh Bình", "11:30", "12:30", 180000,
                        "Dự trù phần ăn một người trong khu Tam Cốc."),
                seedVisit(places, "Tam Cốc Ninh Bình", "Nghỉ chân trước chuyến về", "13:00", "14:00", 50000,
                        "Dự trù đồ uống; kết thúc ở khu lưu trú để thuận tiện lấy hành lý."));
        var hueArrival = List.of(
                seedVisit(places, "Đại Nội Huế (Hoàng Thành)", "Đến Huế, khám phá Đại Nội", "09:30", "12:00", 250000,
                        "Dự trù vé người lớn, tham quan Ngọ Môn và các điện mở cửa đón khách."),
                seedVisit(places, "Chợ Đông Ba Huế", "Bữa trưa với món Huế tại Đông Ba", "12:30", "13:30", 120000,
                        "Di chuyển ngắn trong khu trung tâm; dự trù phần ăn cá nhân."),
                seedVisit(places, "Chợ Đông Ba Huế", "Tìm hiểu chợ Đông Ba lúc chiều", "16:00", "17:00", 50000,
                        "Dạo chợ, dùng đồ uống và tìm hiểu đặc sản; không cộng sẵn quà mua sắm."));
        var hueTemple = List.of(
                seedVisit(places, "Chùa Thiên Mụ", "Viếng chùa Thiên Mụ bên sông Hương", "08:30", "10:00", 60000,
                        "Chùa miễn phí tham quan; dự trù phần di chuyển cá nhân, mặc trang phục lịch sự."),
                seedVisit(places, "Chợ Đông Ba Huế", "Ăn trưa bánh bèo, nậm, lọc", "11:30", "12:30", 120000,
                        "Dùng phần ăn cá nhân tại chợ trung tâm trước giờ nghỉ."),
                seedVisit(places, "Chợ Đông Ba Huế", "Cà phê và kết thúc chuyến Huế", "13:00", "14:00", 50000,
                        "Dự trù một đồ uống; buổi chiều dành cho hành trình về."));
        var hueSlow = List.of(
                seedVisit(places, "Lăng Khải Định Huế", "Tham quan lăng Khải Định", "08:30", "10:30", 230000,
                        "Dự trù vé và di chuyển cá nhân; tham quan kiến trúc lăng, đi bậc đá theo sức khỏe."),
                seedVisit(places, "Lăng Khải Định Huế", "Ăn trưa tại khu vực Châu Chữ", "11:00", "12:00", 120000,
                        "Dự trù phần ăn cá nhân trước khi trở về trung tâm Huế; không tính lại vé tham quan."),
                seedVisit(places, "Chợ Đông Ba Huế", "Khám phá ẩm thực Đông Ba buổi chiều", "16:00", "17:30", 180000,
                        "Dự trù đồ ăn cá nhân, không bố trí di chuyển xa sau giờ nghỉ."));
        var halongArrival = List.of(
                seedVisit(places, "Vịnh Hạ Long", "Lên du thuyền tại Hạ Long", "11:30", "13:00", 2000000,
                        "Dự trù gói du thuyền 2N1Đ ghép theo một người, gồm chỗ nghỉ và các bữa ăn; kiểm tra dịch vụ trước khi đặt."),
                seedVisit(places, "Vịnh Hạ Long", "Kayak và ngắm núi đá trên vịnh", "14:00", "16:00", 0,
                        "Hoạt động theo tuyến do du thuyền tổ chức và đã tính trong gói; có thể đổi theo thời tiết."),
                seedVisit(places, "Vịnh Hạ Long", "Bữa tối và ngắm vịnh từ boong tàu", "18:00", "20:00", 0,
                        "Ở lại cùng du thuyền; bữa tối nằm trong ngân sách gói, không tính lại chi phí."));
        var halongDeparture = List.of(
                seedVisit(places, "Vịnh Hạ Long", "Bình minh và bữa sáng trên du thuyền", "06:30", "07:30", 0,
                        "Ngày hai tiếp tục trên cùng du thuyền; bữa sáng đã có trong gói."),
                seedVisit(places, "Vịnh Hạ Long", "Tham quan hang động theo tuyến du thuyền", "08:00", "09:30", 0,
                        "Chọn điểm thuộc lịch trình nhà tàu, không cam kết ghé mọi đảo hoặc mọi hang trong một chuyến."),
                seedVisit(places, "Vịnh Hạ Long", "Ăn nhẹ và trả khách về bến", "10:00", "11:30", 0,
                        "Hoàn thành lịch du thuyền, bữa ăn trong gói; dành buổi chiều cho hành trình về."));
        var saigon = List.of(
                seedVisit(places, "Bưu Điện Trung Tâm Sài Gòn", "Thăm Bưu điện Trung tâm Sài Gòn", "09:00", "10:30", 0,
                        "Tham quan công trình đang hoạt động; không thu vé tham quan, bưu thiếp tự chọn tính riêng."),
                seedVisit(places, "Chợ Bến Thành", "Ẩm thực chợ Bến Thành", "11:30", "13:00", 150000,
                        "Dự trù bữa trưa cá nhân và nước uống tại chợ trung tâm."),
                seedVisit(places, "Phố đi bộ Nguyễn Huệ", "Dạo phố đi bộ Nguyễn Huệ", "16:30", "18:00", 50000,
                        "Đi bộ miễn phí, dự trù nước uống và có thời gian nghỉ trưa giữa hai khu vực."));
        var canthoArrival = List.of(
                seedVisit(places, "Bến Ninh Kiều", "Đến Cần Thơ, dạo bến Ninh Kiều", "10:30", "11:30", 0,
                        "Khởi đầu ở trung tâm sau giờ đến, ngắm sông Hậu từ công viên ven bờ."),
                seedVisit(places, "Bến Ninh Kiều", "Ăn trưa và nghỉ tại Ninh Kiều", "12:00", "13:00", 120000,
                        "Dự trù phần ăn một người ở khu dịch vụ gần bến."),
                seedVisit(places, "Bến Ninh Kiều", "Dạo bờ sông và ăn tối", "17:00", "18:30", 150000,
                        "Dự trù bữa tối, nghỉ sớm để ngày sau đi chợ nổi lúc bình minh."));
        var canthoDeparture = List.of(
                seedVisit(places, "Chợ Nổi Cái Răng", "Đi thuyền thăm chợ nổi Cái Răng", "05:30", "07:30", 250000,
                        "Xuất phát từ Ninh Kiều sớm, dự trù ghế tour ghép cá nhân; mặc áo phao, không tính nguyên giá thuê thuyền cho mỗi người."),
                seedVisit(places, "Chợ Nổi Cái Răng", "Ăn sáng trên sông Cần Thơ", "07:45", "08:30", 60000,
                        "Dự trù một tô hủ tiếu và đồ uống, tiếp tục cùng chuyến thuyền."),
                seedVisit(places, "Bến Ninh Kiều", "Về bến và nghỉ trước chuyến xe", "10:00", "11:00", 50000,
                        "Dự trù đồ uống; kết thúc tại trung tâm và dành thời gian trả phòng, đi xe về."));
        var nhatrangArrival = List.of(
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Đến Nha Trang và nghỉ ven biển", "11:00", "12:00", 0,
                        "Bắt đầu sau giờ đến, nghỉ trong khu có bóng mát, không tắm biển giữa trưa."),
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Ăn trưa gần đường Trần Phú", "12:15", "13:15", 150000,
                        "Dự trù bữa trưa cá nhân, nghỉ ngơi trước khi tắm biển."),
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Tắm biển Nha Trang lúc chiều mát", "16:00", "17:30", 50000,
                        "Bãi biển công cộng miễn phí; dự trù dịch vụ tắm tráng và nước uống, tuân thủ cờ báo an toàn."));
        var ponagar = List.of(
                seedVisit(places, "Tháp Bà Ponagar Nha Trang", "Tham quan Tháp Bà Ponagar", "08:00", "10:00", 80000,
                        "Dự trù vé và di chuyển cá nhân; mặc trang phục phù hợp nơi thờ tự."),
                seedVisit(places, "Tháp Bà Ponagar Nha Trang", "Ăn trưa tại khu vực cầu Xóm Bóng", "11:00", "12:00", 120000,
                        "Dự trù phần ăn cá nhân gần khu di tích, nghỉ trưa trước khi về biển."),
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Đi bộ ven biển cuối ngày", "16:30", "18:00", 50000,
                        "Trở lại nơi nghỉ ven biển và dùng đồ uống, tận hưởng không khí chiều mát."));
        var nhatrangDeparture = List.of(
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Ngắm bình minh trên biển Trần Phú", "06:00", "07:00", 0,
                        "Đi bộ ngắn ngày cuối, phù hợp giờ đón bình minh và tránh nắng."),
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Ăn sáng ven biển", "07:30", "08:30", 80000,
                        "Dự trù một phần ăn và nước uống trước khi thu xếp hành lý."),
                seedVisit(places, "Bãi biển Trần Phú Nha Trang", "Nghỉ chân và kết thúc chuyến Nha Trang", "10:00", "11:00", 50000,
                        "Dự trù đồ uống; dành phần còn lại của ngày cho di chuyển về."));
        return Map.ofEntries(
                Map.entry("sa_pa_trekking", List.of(sapaArrival, fansipan, sapaDeparture)),
                Map.entry("sa_pa_derived", List.of(sapaVillage, fansipan, sapaDeparture)),
                Map.entry("hanoi_food", List.of(hanoiArrival, hanoiHeritage)),
                Map.entry("danang_hoian", List.of(danangArrival, bana, hoian, marbleDeparture)),
                Map.entry("dalat_clouds", List.of(dalatArrival, langbiang, caudat)),
                Map.entry("phuquoc_resort", List.of(phuquocArrival, honthom, phuquocTown, phuquocDeparture)),
                Map.entry("ninhbinh_trangan", List.of(trangan, ninhbinhDeparture)),
                Map.entry("hue_heritage", List.of(hueArrival, hueTemple)),
                Map.entry("halong_cruise", List.of(halongArrival, halongDeparture)),
                Map.entry("saigon_oneday", List.of(saigon)),
                Map.entry("cantho_market", List.of(canthoArrival, canthoDeparture)),
                Map.entry("phuquoc_diving", List.of(phuquocArrival, honthom, phuquocDeparture)),
                Map.entry("dalat_camping", List.of(langbiang, caudat)),
                Map.entry("private_honeymoon", List.of(dalatArrival, tuyenlam, caudat)),
                Map.entry("private_northwest", List.of(sapaArrival, fansipan, sapaRest, sapaVillage, sapaDeparture)),
                Map.entry("hidden_itinerary", List.of(danangArrival, marbleDeparture)),
                Map.entry("deleted_itinerary", List.of(hanoiDayTrip)),
                Map.entry("banned_itinerary", List.of(nhatrangArrival, ponagar, nhatrangDeparture)),
                Map.entry("hanoi_heritage_walk", List.of(hanoiCulture, hanoiFarewell)),
                Map.entry("hoi_an_craft_village", List.of(hoianArrival, hoianDeparture)),
                Map.entry("hue_family_heritage", List.of(hueArrival, hueSlow, hueTemple)),
                Map.entry("danang_coast", List.of(danangBeachArrival, marbleDeparture)),
                Map.entry("dalat_cafe_gardens", List.of(dalatArrival, caudat)),
                Map.entry("phuquoc_family_beach", List.of(phuquocArrival, phuquocTown, phuquocDeparture)),
                Map.entry("ninhbinh_slow_travel", List.of(trangan, tamcoc, ninhbinhDeparture)));
    }

    private Activity seedVisit(Map<String, Place> places, String placeName, String name,
                               String start, String end, long costVnd, String description) {
        return Activity.builder().place(requireSeedPlace(places, placeName)).name(name)
                .description(description).startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end))
                .cost(BigDecimal.valueOf(costVnd)).build();
    }
    private Place requireSeedPlace(Map<String, Place> placeMap, String name) {
        Place place = placeMap.get(name);
        if (place == null) {
            throw new IllegalStateException("Missing required seed place: " + name);
        }
        return place;
    }

    private void saveActivityIfNotExists(ItineraryDay day, int order, String name, String desc,
                                         LocalTime start, LocalTime end, BigDecimal cost, Place place) {
        if (!activityRepository.existsByItineraryDay_DayIdAndDisplayOrder(day.getDayId(), order)) {
            Activity.ActivityBuilder builder = Activity.builder()
                    .itineraryDay(day)
                    .place(place)
                    .name(name)
                    .description(desc)
                    .startTime(start)
                    .endTime(end)
                    .cost(cost)
                    .displayOrder(order);

            if (place != null) {
                builder.locationName(place.getName())
                        .locationAddress(place.getAddress())
                        .imageUrl(place.getImageUrl())
                        .latitude(place.getLatitude())
                        .longitude(place.getLongitude())
                        .placeId("dest_" + place.getPlaceId())
                        .locationProvider("DESTINATION_CATALOG");
            }

            activityRepository.save(builder.build());

            if (place != null && itineraryPlaceRepository != null && day.getItinerary() != null) {
                if (!itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(day.getItinerary().getItineraryId(), place.getPlaceId())) {
                    itineraryPlaceRepository.save(ItineraryPlace.builder()
                            .itinerary(day.getItinerary())
                            .place(place)
                            .savedAt(LocalDateTime.now())
                            .build());
                }
            }
        }
    }

    private void seedItineraryPlaces(Map<String, Itinerary> itineraryMap) {
        if (itineraryPlaceRepository == null || itineraryMap == null) {
            return;
        }
        for (Itinerary itin : itineraryMap.values()) {
            if (!newlySeededItineraryIds.contains(itin.getItineraryId())) {
                continue;
            }
            List<Activity> activities = activityRepository.findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(itin.getItineraryId());
            Set<Long> seenPlaceIds = new HashSet<>();
            for (Activity act : activities) {
                Place p = act.getPlace();
                if (p != null && seenPlaceIds.add(p.getPlaceId())) {
                    if (!itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(itin.getItineraryId(), p.getPlaceId())) {
                        itineraryPlaceRepository.save(ItineraryPlace.builder()
                                .itinerary(itin)
                                .place(p)
                                .savedAt(LocalDateTime.now())
                                .build());
                    }
                }
            }
        }
    }

    private void synchronizeItineraryCounters(Map<String, Itinerary> itineraryMap) {
        for (Itinerary itin : itineraryMap.values()) {
            int ratingCount = (int) ratingRepository.findAll().stream()
                    .filter(r -> r.getItinerary().getItineraryId().equals(itin.getItineraryId()))
                    .count();
            int favoriteCount = (int) favoriteRepository.countByItinerary_ItineraryId(itin.getItineraryId());
            int commentCount = (int) commentRepository.countItineraryComments(
                    itin.getContentObject().getObjectId(), CommentStatus.ACTIVE);
            int reuseCount = (int) itineraryRepository.findAll().stream()
                    .filter(i -> i.getOriginalItinerary() != null
                            && i.getOriginalItinerary().getItineraryId().equals(itin.getItineraryId()))
                    .count();

            boolean changed = false;
            if (ratingCount > itin.getRatingCount()) {
                itin.setRatingCount(ratingCount);
                changed = true;
            }
            if (favoriteCount > itin.getFavoriteCount()) {
                itin.setFavoriteCount(favoriteCount);
                changed = true;
            }
            if (commentCount > itin.getCommentCount()) {
                itin.setCommentCount(commentCount);
                changed = true;
            }
            if (reuseCount > itin.getReuseCount()) {
                itin.setReuseCount(reuseCount);
                changed = true;
            }
            if (changed) {
                itineraryRepository.save(itin);
            }
        }
    }

    private static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371000.0; // Earth radius in meters
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
