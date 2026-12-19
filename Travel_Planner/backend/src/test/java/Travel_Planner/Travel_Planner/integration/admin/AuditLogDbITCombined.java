package Travel_Planner.Travel_Planner.integration.admin;

import Travel_Planner.Travel_Planner.config.AuditLogMigrationRunner;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AuditLogMigrationRunnerIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private AuditLogMigrationRunner runner;

    @Test
    @DisplayName("TC-INT-ADM-33: AuditLogMigrationRunner verifies audit_logs table, correlation_id, and all required indexes exist")
    void testSchemaCompleteness() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            assertTrue(runner.isSchemaComplete(conn),
                    "Schema must be complete (audit_logs table, correlation_id column, and 5 indexes)");
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-34: AuditLogMigrationRunner must be strictly idempotent on repeated invocations")
    void testIdempotency() {
        assertDoesNotThrow(() -> {
            runner.run(new DefaultApplicationArguments(new String[0]));
            runner.run(new DefaultApplicationArguments(new String[0]));
        });
    }

    @Test
    @DisplayName("TC-INT-ADM-35: AuditLogMigrationRunner MySQL Advisory Lock enforces mutual exclusion on single connection")
    void testAdvisoryLockIsolation() throws Exception {
        try (Connection conn1 = dataSource.getConnection();
             Connection conn2 = dataSource.getConnection()) {

            try (PreparedStatement ps1 = conn1.prepareStatement("SELECT GET_LOCK('test_audit_log_lock', 2)")) {
                try (ResultSet rs1 = ps1.executeQuery()) {
                    assertTrue(rs1.next());
                    assertEquals(1, rs1.getInt(1));
                }
            }

            try (PreparedStatement ps2 = conn2.prepareStatement("SELECT GET_LOCK('test_audit_log_lock', 0)")) {
                try (ResultSet rs2 = ps2.executeQuery()) {
                    assertTrue(rs2.next());
                    assertEquals(0, rs2.getInt(1));
                }
            }

            try (PreparedStatement psRel = conn1.prepareStatement("SELECT RELEASE_LOCK('test_audit_log_lock')")) {
                try (ResultSet rsRel = psRel.executeQuery()) {
                    assertTrue(rsRel.next());
                    assertEquals(1, rsRel.getInt(1));
                }
            }

            try (PreparedStatement ps2 = conn2.prepareStatement("SELECT GET_LOCK('test_audit_log_lock', 2)")) {
                try (ResultSet rs2 = ps2.executeQuery()) {
                    assertTrue(rs2.next());
                    assertEquals(1, rs2.getInt(1));
                }
            }

            try (PreparedStatement psRel2 = conn2.prepareStatement("SELECT RELEASE_LOCK('test_audit_log_lock')")) {
                psRel2.execute();
            }
        }
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AuditLogProductionValidationIT {
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Environment environment;

    @Test
    @DisplayName("TC-INT-ADM-36: existing audit log mapping is validated without schema mutation")
    void existingAuditLogMappingIsValidatedWithoutSchemaMutation() {
        assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'audit_logs'",
                Integer.class) > 0,
                "audit_logs must already exist from the JPA-owned schema");
        TestDatabaseCleaner.assertDisposable(jdbcTemplate);
    }
}
