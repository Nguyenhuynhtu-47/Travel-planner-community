package Travel_Planner.Travel_Planner.integration.admin;

import Travel_Planner.Travel_Planner.dto.request.UpdateUserRoleRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateUserStatusRequest;
import Travel_Planner.Travel_Planner.dto.response.UserAdminResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.CustomUserDetails;
import Travel_Planner.Travel_Planner.seeder.DataSeeder;
import Travel_Planner.Travel_Planner.seeder.SeedResult;
import Travel_Planner.Travel_Planner.service.AdminLockService;
import Travel_Planner.Travel_Planner.service.AdminUserOrchestrationService;
import Travel_Planner.Travel_Planner.service.impl.AdminUserTransactionalWorker;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminNamedLockMySqlIT {
    @Autowired AdminLockService locks;
    @Autowired PlatformTransactionManager transactions;
    @Autowired DataSource ds;
    @Autowired Travel_Planner.Travel_Planner.repository.UserRepository users;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private int acquire(Connection connection) throws Exception {
        try (Statement ps = connection.createStatement();
             ResultSet rs = ps.executeQuery("SELECT GET_LOCK('admin_role_mutation_lock', 0)")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private void release(Connection connection) throws Exception {
        try (Statement ps = connection.createStatement()) {
            ps.executeQuery("SELECT RELEASE_LOCK('admin_role_mutation_lock')").close();
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-01: other session cannot enter until commit and pool reuse does not leak")
    void otherSessionCannotEnterUntilCommitAndPoolReuseDoesNotLeak() throws Exception {
        try (Connection competitor = ds.getConnection()) {
            assertEquals("MySQL", competitor.getMetaData().getDatabaseProductName());
            for (int attempt = 0; attempt < 4; attempt++) {
                new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                    locks.acquireLock("lifecycle-test");
                    locks.acquireLock("lifecycle-test");
                    try {
                        assertEquals(0, acquire(competitor), "Lock must remain held before commit");
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                assertEquals(1, acquire(competitor), "Lock must be free after commit, including pool reuse");
                release(competitor);
            }
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-02: unrelated profile write cannot restore stale admin role")
    void unrelatedProfileWriteCannotRestoreStaleAdminRole() {
        String name = "stale_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        var user = users.saveAndFlush(Travel_Planner.Travel_Planner.model.User.builder()
                .username(name).handle(name).email(name + "@example.com").password("test-only")
                .role(Travel_Planner.Travel_Planner.model.enums.Role.ADMIN)
                .status(Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE).build());
        try {
            new TransactionTemplate(transactions).executeWithoutResult(outer -> {
                var stale = users.findById(user.getUserId()).orElseThrow();
                TransactionTemplate inner = new TransactionTemplate(transactions);
                inner.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                inner.executeWithoutResult(tx -> {
                    locks.acquireLock("stale-regression");
                    jdbc.update("UPDATE users SET role = 'USER' WHERE user_id = ?", user.getUserId());
                });
                stale.setBio("Changed profile after concurrent demotion");
                users.saveAndFlush(stale);
            });
            assertEquals("USER", jdbc.queryForObject(
                    "SELECT role FROM users WHERE user_id = ?", String.class, user.getUserId()));
        } finally {
            users.deleteById(user.getUserId());
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-03: exception rolls back before other session can acquire")
    void exceptionRollsBackBeforeOtherSessionCanAcquire() throws Exception {
        try (Connection competitor = ds.getConnection()) {
            assertThrows(IllegalArgumentException.class, () ->
                    new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                        locks.acquireLock("rollback-test");
                        throw new IllegalArgumentException("force rollback");
                    }));
            assertEquals(1, acquire(competitor));
            release(competitor);
        }
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
@ActiveProfiles("test")
class AdminSeedIdempotencyIT {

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

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("TC-INT-ADM-04: Scenario 1: Fresh database without admin seeds admin_master successfully")
    void testSeedAdminWhenDatabaseEmpty() {
        assertEquals(0, userRepository.count());

        SeedResult result = dataSeeder.seedData();
        assertNotNull(result);

        User admin = userRepository.findByUsername("admin_master").orElse(null);
        assertNotNull(admin, "admin_master should be created on clean database");
        assertEquals("nam.admin", admin.getHandle());
        assertEquals("admin@travelplanner.local", admin.getEmail());
        assertEquals(Role.ADMIN, admin.getRole());
        assertEquals(UserStatus.ACTIVE, admin.getStatus());
        assertTrue(passwordEncoder.matches("123456", admin.getPassword()));
    }

    @Test
    @DisplayName("TC-INT-ADM-05: Scenario 2: Database already has nam.admin - backend seeds safely without duplicate handle exception and preserves existing admin credentials")
    void testSeedAdminWhenNamAdminAlreadyExists() {
        // Pre-create the realistic production admin account as found in MySQL (user_id 578)
        User existingAdmin = userRepository.save(User.builder()
                .username("admin")
                .handle("nam.admin")
                .email("admin@gmail.com")
                .password(passwordEncoder.encode("123456"))
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .fullName("Nguyễn Hoàng Nam (Admin)")
                .phone("0901234567")
                .address("Quận 1, TP. Hồ Chí Minh")
                .avatar("https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400&q=80")
                .bio("Quản trị viên hệ thống Travel Planner.")
                .build());

        assertNotNull(existingAdmin.getUserId());
        assertEquals(1, userRepository.count());

        // Run seedData - must NOT throw DataIntegrityViolationException: Duplicate entry 'nam.admin'
        assertDoesNotThrow(() -> {
            SeedResult result = dataSeeder.seedData();
            assertNotNull(result);
        });

        // Verify existing admin is 100% preserved
        User preservedAdmin = userRepository.findById(existingAdmin.getUserId()).orElse(null);
        assertNotNull(preservedAdmin);
        assertEquals("admin", preservedAdmin.getUsername(), "Username must remain 'admin'");
        assertEquals("nam.admin", preservedAdmin.getHandle(), "Handle must remain 'nam.admin'");
        assertEquals("admin@gmail.com", preservedAdmin.getEmail(), "Email must remain 'admin@gmail.com'");
        assertEquals(Role.ADMIN, preservedAdmin.getRole(), "Role must remain ADMIN");
        assertEquals(UserStatus.ACTIVE, preservedAdmin.getStatus(), "Status must remain ACTIVE");
        assertTrue(passwordEncoder.matches("123456", preservedAdmin.getPassword()), "Original password '123456' must NOT be overwritten");

        // Verify no duplicate admin was inserted
        assertFalse(userRepository.existsByUsername("admin_master"), "Should NOT insert duplicate 'admin_master' when 'nam.admin' is already claimed");
    }

    @Test
    @DisplayName("TC-INT-ADM-06: Scenario 3: Multiple consecutive startup runs never produce duplicates")
    void testMultipleStartupRunsIdempotency() {
        // Run 1
        SeedResult r1 = dataSeeder.seedData();
        assertNotNull(r1);
        long users1 = userRepository.count();
        long places1 = placeRepository.count();
        long itins1 = itineraryRepository.count();

        // Run 2
        SeedResult r2 = dataSeeder.seedData();
        assertNotNull(r2);
        assertEquals(users1, userRepository.count());
        assertEquals(places1, placeRepository.count());
        assertEquals(itins1, itineraryRepository.count());

        // Run 3
        SeedResult r3 = dataSeeder.seedData();
        assertNotNull(r3);
        assertEquals(users1, userRepository.count());
        assertEquals(places1, placeRepository.count());
        assertEquals(itins1, itineraryRepository.count());
    }

    @Test
    @DisplayName("TC-INT-ADM-07: Scenario 4: Inconsistent existing data (different users for handle and username) is handled safely without crashing")
    void testInconsistentDataHandledSafely() {
        // User A owns handle "nam.admin"
        User userA = userRepository.save(User.builder()
                .username("user_a")
                .handle("nam.admin")
                .email("usera@example.com")
                .password(passwordEncoder.encode("PasswordA1!"))
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .fullName("User A")
                .build());

        // User B owns username "admin_master" with different handle
        User userB = userRepository.save(User.builder()
                .username("admin_master")
                .handle("user.b.handle")
                .email("userb@example.com")
                .password(passwordEncoder.encode("PasswordB1!"))
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .fullName("User B")
                .build());

        assertEquals(2, userRepository.count());

        // Run seedData - must NOT throw DataIntegrityViolationException
        assertDoesNotThrow(() -> {
            dataSeeder.seedData();
        });

        // User A and User B must be preserved
        User checkA = userRepository.findById(userA.getUserId()).orElse(null);
        assertNotNull(checkA);
        assertEquals("nam.admin", checkA.getHandle());
        assertTrue(passwordEncoder.matches("PasswordA1!", checkA.getPassword()));

        User checkB = userRepository.findById(userB.getUserId()).orElse(null);
        assertNotNull(checkB);
        assertEquals("admin_master", checkB.getUsername());
        assertTrue(passwordEncoder.matches("PasswordB1!", checkB.getPassword()));
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdminUserConcurrencyIT {

    @Autowired
    private AdminUserOrchestrationService orchestrationService;

    @MockitoSpyBean
    private AdminUserTransactionalWorker workerSpy;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminLockService adminLockService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Integer> createdUserIds = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        reset(workerSpy);
        TestDatabaseCleaner.assertDisposable(jdbcTemplate);
    }

    @AfterEach
    void tearDown() {
        reset(workerSpy);
        SecurityContextHolder.clearContext();
        for (Integer uid : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notification_actors WHERE notification_id IN "
                    + "(SELECT notification_id FROM notifications WHERE actor_user_id = ? OR recipient_user_id = ?)", uid, uid);
            jdbcTemplate.update("DELETE FROM notifications WHERE actor_user_id = ? OR recipient_user_id = ?", uid, uid);
            jdbcTemplate.update("DELETE FROM audit_logs WHERE actor_id = ?", uid);
            jdbcTemplate.update("DELETE FROM user_sessions WHERE user_id = ?", uid);
            userRepository.deleteById(uid);
        }
        createdUserIds.clear();
    }

    private User createUser(String prefix, Role role, UserStatus status) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
                .username(prefix + "_" + suffix)
                .handle((prefix + "_" + suffix).toLowerCase())
                .password("TestPwd#123")
                .email(prefix + "_" + suffix + "@example.com")
                .fullName(prefix + " Full")
                .role(role)
                .status(status)
                .emailVerified(true)
                .tokenVersion(1)
                .build());
        createdUserIds.add(user.getUserId());
        return user;
    }

    private void setSecurityContext(User actor) {
        CustomUserDetails principal = new CustomUserDetails(
                actor.getUserId(), actor.getUsername(), actor.getPassword(),
                actor.getEmail(), actor.getTokenVersion(), true, true,
                List.of(new SimpleGrantedAuthority("ROLE_" + actor.getRole().name())));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private long countActiveAdminsInScopedUsers() {
        return userRepository.findAllById(createdUserIds).stream()
                .filter(u -> u.getRole() == Role.ADMIN && u.getStatus() == UserStatus.ACTIVE)
                .count();
    }

    @Test
    @DisplayName("TC-INT-ADM-08: Self-demotion succeeds while another ACTIVE ADMIN remains")
    void selfDemotionWithAnotherActiveAdmin_succeeds() {
        User admin1 = createUser("self_dem", Role.ADMIN, UserStatus.ACTIVE);
        User admin2 = createUser("other_adm", Role.ADMIN, UserStatus.ACTIVE);
        setSecurityContext(admin1);

        orchestrationService.updateUserRoleWithRetry(
                admin1.getUserId(),
                new UpdateUserRoleRequest(Role.USER, "Self demotion attempt"),
                admin1.getUsername());

        assertEquals(Role.USER, userRepository.findById(admin1.getUserId()).orElseThrow().getRole());
        assertEquals(Role.ADMIN, userRepository.findById(admin2.getUserId()).orElseThrow().getRole());
    }

    @Test
    @DisplayName("TC-INT-ADM-09: Test 2: Anti Self-Ban rejects Admin banning self")
    void antiSelfBan_rejected() {
        User admin1 = createUser("self_ban", Role.ADMIN, UserStatus.ACTIVE);
        User admin2 = createUser("other_adm2", Role.ADMIN, UserStatus.ACTIVE);
        setSecurityContext(admin1);

        assertThrows(BadRequestException.class, () ->
                orchestrationService.updateUserStatusWithRetry(
                        admin1.getUserId(),
                        new UpdateUserStatusRequest(UserStatus.BANNED, "Self ban attempt"),
                        admin1.getUsername()));

        assertEquals(UserStatus.ACTIVE, userRepository.findById(admin1.getUserId()).orElseThrow().getStatus());
        assertEquals(UserStatus.ACTIVE, userRepository.findById(admin2.getUserId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("TC-INT-ADM-10: Test 3: Last-Admin Demotion rejected when only 1 ACTIVE ADMIN exists in DB")
    void lastAdminDemotion_rejected() {
        // Ensure clean baseline of active admins in test DB
        long preExistingActiveAdmins = userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE);
        assertEquals(0L, preExistingActiveAdmins, "Test DB should have 0 pre-existing active admins");

        User onlyAdmin = createUser("only_adm", Role.ADMIN, UserStatus.ACTIVE);
        User adminA = createUser("adm_a", Role.ADMIN, UserStatus.ACTIVE);

        setSecurityContext(adminA);
        orchestrationService.updateUserRoleWithRetry(
                onlyAdmin.getUserId(),
                new UpdateUserRoleRequest(Role.USER, "Demote first of two"),
                adminA.getUsername());
        assertEquals(1L, userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE));

        // Now only adminA is ACTIVE ADMIN; the last-active-admin invariant blocks self-demotion.
        assertThrows(BadRequestException.class, () ->
                orchestrationService.updateUserRoleWithRetry(
                        adminA.getUserId(),
                        new UpdateUserRoleRequest(Role.USER, "Cannot demote last admin"),
                        adminA.getUsername()));
        assertEquals(1L, userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE));
    }

    @Test
    @DisplayName("TC-INT-ADM-11: Test 4: Last-Admin Ban rejected so system never drops to 0 ACTIVE ADMIN")
    void lastAdminBan_rejected() {
        long preExistingActiveAdmins = userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE);
        assertEquals(0L, preExistingActiveAdmins);

        User adminA = createUser("last_ban_a", Role.ADMIN, UserStatus.ACTIVE);
        User adminB = createUser("last_ban_b", Role.ADMIN, UserStatus.ACTIVE);

        setSecurityContext(adminA);
        orchestrationService.updateUserStatusWithRetry(
                adminB.getUserId(),
                new UpdateUserStatusRequest(UserStatus.BANNED, "Ban second admin"),
                adminA.getUsername());

        assertEquals(1L, userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE));

        // Now adminA is sole ACTIVE ADMIN; cannot be banned
        assertThrows(BadRequestException.class, () ->
                orchestrationService.updateUserStatusWithRetry(
                        adminA.getUserId(),
                        new UpdateUserStatusRequest(UserStatus.BANNED, "Attempt ban last admin"),
                        adminA.getUsername()));
        assertEquals(1L, userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE));
    }

    @Test
    @DisplayName("TC-INT-ADM-12: Test 5: Two active admins concurrently demote each other -> one succeeds, second fails actor re-validation, 1 active admin remains")
    void concurrentDemotion_actorPrivilegeMaintained_invariantMaintained() throws Exception {
        User adminA = createUser("conc_a", Role.ADMIN, UserStatus.ACTIVE);
        User adminB = createUser("conc_b", Role.ADMIN, UserStatus.ACTIVE);

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Throwable> task1 = () -> {
            startGate.await();
            setSecurityContext(adminA);
            try {
                orchestrationService.updateUserRoleWithRetry(
                        adminB.getUserId(),
                        new UpdateUserRoleRequest(Role.USER, "A demotes B"),
                        adminA.getUsername());
                return null;
            } catch (Throwable t) {
                return t;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Callable<Throwable> task2 = () -> {
            startGate.await();
            setSecurityContext(adminB);
            try {
                orchestrationService.updateUserRoleWithRetry(
                        adminA.getUserId(),
                        new UpdateUserRoleRequest(Role.USER, "B demotes A"),
                        adminB.getUsername());
                return null;
            } catch (Throwable t) {
                return t;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<Throwable> f1 = pool.submit(task1);
        Future<Throwable> f2 = pool.submit(task2);
        startGate.countDown();

        Throwable r1 = f1.get(15, TimeUnit.SECONDS);
        Throwable r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        // Exactly ONE succeeded (null) and ONE was rejected with AccessDeniedException or BadRequestException
        boolean oneSucceededOneRejected = (r1 == null && r2 != null) || (r1 != null && r2 == null);
        assertTrue(oneSucceededOneRejected,
                "Expected exactly 1 success and 1 rejection, got r1=" + r1 + ", r2=" + r2);
        Throwable rejection = r1 != null ? r1 : r2;
        assertInstanceOf(AccessDeniedException.class, rejection,
                "Second thread must fail actor privilege re-validation with AccessDeniedException");

        assertEquals(1L, countActiveAdminsInScopedUsers(),
                "Database MUST retain exactly 1 ACTIVE ADMIN after concurrent mutual demotion");
    }

    @Test
    @DisplayName("TC-INT-ADM-13: Test 6: Concurrent Promote USER and Demote other ADMIN execute cleanly under mutex leaving 2 ACTIVE ADMIN")
    void concurrentPromoteAndDemote_success() throws Exception {
        User adminA = createUser("prom_a", Role.ADMIN, UserStatus.ACTIVE);
        User adminB = createUser("prom_b", Role.ADMIN, UserStatus.ACTIVE);
        User userC = createUser("prom_c", Role.USER, UserStatus.ACTIVE);

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<UserAdminResponse> promoteFuture = pool.submit(() -> {
            startGate.await();
            setSecurityContext(adminA);
            try {
                return orchestrationService.updateUserRoleWithRetry(
                        userC.getUserId(),
                        new UpdateUserRoleRequest(Role.ADMIN, "Promote user C"),
                        adminA.getUsername());
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        Future<UserAdminResponse> demoteFuture = pool.submit(() -> {
            startGate.await();
            setSecurityContext(adminA);
            try {
                return orchestrationService.updateUserRoleWithRetry(
                        adminB.getUserId(),
                        new UpdateUserRoleRequest(Role.USER, "Demote admin B"),
                        adminA.getUsername());
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        startGate.countDown();
        assertEquals(Role.ADMIN, promoteFuture.get(15, TimeUnit.SECONDS).getRole());
        assertEquals(Role.USER, demoteFuture.get(15, TimeUnit.SECONDS).getRole());
        pool.shutdownNow();

        assertEquals(2L, countActiveAdminsInScopedUsers(), "admin_A and user_C must both be ACTIVE ADMIN");
        assertEquals(Role.ADMIN, userRepository.findById(adminA.getUserId()).orElseThrow().getRole());
        assertEquals(Role.USER, userRepository.findById(adminB.getUserId()).orElseThrow().getRole());
        assertEquals(Role.ADMIN, userRepository.findById(userC.getUserId()).orElseThrow().getRole());
    }

    @Test
    @DisplayName("TC-INT-ADM-14: Test 7: Concurrent Ban and Demote with 3 ACTIVE ADMINs (distinct actors admin_A & admin_B targeting admin_C) leaves 2 ACTIVE ADMINs")
    void concurrentBanAndDemote_lastAdminProtected() throws Exception {
        // Explicit 3 ACTIVE ADMIN setup per approved roadmap specification
        User adminA = createUser("bd_a", Role.ADMIN, UserStatus.ACTIVE);
        User adminB = createUser("bd_b", Role.ADMIN, UserStatus.ACTIVE);
        User adminC = createUser("bd_c", Role.ADMIN, UserStatus.ACTIVE);

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        // Thread 1: actor = adminA, target = adminC, action = DEMOTE
        Future<UserAdminResponse> demoteFuture = pool.submit(() -> {
            startGate.await();
            setSecurityContext(adminA);
            try {
                return orchestrationService.updateUserRoleWithRetry(
                        adminC.getUserId(),
                        new UpdateUserRoleRequest(Role.USER, "Demote admin C"),
                        adminA.getUsername());
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        // Thread 2: actor = adminB, target = adminC, action = BAN
        Future<UserAdminResponse> banFuture = pool.submit(() -> {
            startGate.await();
            setSecurityContext(adminB);
            try {
                return orchestrationService.updateUserStatusWithRetry(
                        adminC.getUserId(),
                        new UpdateUserStatusRequest(UserStatus.BANNED, "Ban admin C"),
                        adminB.getUsername());
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        startGate.countDown();
        assertNotNull(demoteFuture.get(15, TimeUnit.SECONDS));
        assertNotNull(banFuture.get(15, TimeUnit.SECONDS));
        pool.shutdownNow();

        User reloadedC = userRepository.findById(adminC.getUserId()).orElseThrow();
        assertEquals(Role.USER, reloadedC.getRole());
        assertEquals(UserStatus.BANNED, reloadedC.getStatus());
        assertEquals(2L, countActiveAdminsInScopedUsers(),
                "Exactly 2 ACTIVE ADMINs (admin_A and admin_B) must remain; invariant never drops below 1");
    }

    @Test
    @DisplayName("TC-INT-ADM-15: Test 8: Actor demoted while waiting on MySQL Named Lock is rejected immediately with AccessDeniedException")
    void actorLosesPrivilegeWhileWaitingForMutex_rejected() throws Exception {
        User adminA = createUser("wait_a", Role.ADMIN, UserStatus.ACTIVE);
        User adminB = createUser("wait_b", Role.ADMIN, UserStatus.ACTIVE);
        User adminC = createUser("wait_c", Role.ADMIN, UserStatus.ACTIVE);

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        CountDownLatch mutexHeldLatch = new CountDownLatch(1);
        CountDownLatch thread2AboutToBlockLatch = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);

        // Thread 1 holds MySQL Named Lock, waits until Thread 2 enters lock queue, demotes adminB, then commits
        Future<Void> holderFuture = pool.submit(() -> {
            txTemplate.executeWithoutResult(status -> {
                adminLockService.acquireLock("thread1_holder");
                mutexHeldLatch.countDown();
                try {
                    assertTrue(thread2AboutToBlockLatch.await(5, TimeUnit.SECONDS));
                    Thread.sleep(200); // Ensure Thread 2 is waiting on MySQL lock
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                User targetB = userRepository.findById(adminB.getUserId()).orElseThrow();
                targetB.setRole(Role.USER);
                userRepository.saveAndFlush(targetB);
            });
            return null;
        });

        // Thread 2 acts as adminB attempting to BAN adminC while waiting for MySQL Named Lock
        Future<Throwable> blockedActorFuture = pool.submit(() -> {
            assertTrue(mutexHeldLatch.await(5, TimeUnit.SECONDS));
            setSecurityContext(adminB);
            thread2AboutToBlockLatch.countDown();
            try {
                orchestrationService.updateUserStatusWithRetry(
                        adminC.getUserId(),
                        new UpdateUserStatusRequest(UserStatus.BANNED, "Delayed stale admin action"),
                        adminB.getUsername());
                return null;
            } catch (Throwable t) {
                return t;
            } finally {
                SecurityContextHolder.clearContext();
            }
        });

        holderFuture.get(15, TimeUnit.SECONDS);
        Throwable blockedResult = blockedActorFuture.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertNotNull(blockedResult, "Thread 2 must be rejected once it acquires lock and reloads demoted actor");
        assertInstanceOf(AccessDeniedException.class, blockedResult);
        assertEquals(UserStatus.ACTIVE, userRepository.findById(adminC.getUserId()).orElseThrow().getStatus(),
                "adminC MUST remain ACTIVE because adminB lost ADMIN privilege before executing");
    }

    @Test
    @DisplayName("TC-INT-ADM-16: Spring @Retryable retries CannotAcquireLockException across bean boundary into a clean REQUIRES_NEW transaction")
    void retryableOrchestration_retriesLockContentionAcrossAopProxy() {
        User adminA = createUser("rty_a", Role.ADMIN, UserStatus.ACTIVE);
        User userTarget = createUser("rty_u", Role.USER, UserStatus.ACTIVE);
        setSecurityContext(adminA);

        AtomicInteger attempts = new AtomicInteger(0);
        doAnswer(invocation -> {
            if (attempts.incrementAndGet() == 1) {
                throw new CannotAcquireLockException("Simulated transient InnoDB lock wait timeout");
            }
            return invocation.callRealMethod();
        }).when(workerSpy).executeStatusUpdateInNewTransaction(
                eq(userTarget.getUserId()), any(UpdateUserStatusRequest.class), eq(adminA.getUsername()));

        UserAdminResponse response = orchestrationService.updateUserStatusWithRetry(
                userTarget.getUserId(),
                new UpdateUserStatusRequest(UserStatus.BANNED, "Retry test"),
                adminA.getUsername());

        assertEquals(2, attempts.get(), "Must have retried once after CannotAcquireLockException");
        assertEquals(UserStatus.BANNED, response.getStatus());
        assertEquals(UserStatus.BANNED, userRepository.findById(userTarget.getUserId()).orElseThrow().getStatus());
    }
}
