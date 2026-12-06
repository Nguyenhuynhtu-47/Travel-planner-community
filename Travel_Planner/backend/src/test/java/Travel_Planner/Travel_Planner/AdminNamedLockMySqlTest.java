package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.service.AdminLockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/** Real MySQL sessions: tests the lock lifetime, not a mocked JDBC result. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/travel_planner_admin_named_lock_test?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8"
})
class AdminNamedLockMySqlTest {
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
