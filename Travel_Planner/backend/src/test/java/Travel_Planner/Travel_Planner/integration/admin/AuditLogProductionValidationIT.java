package Travel_Planner.Travel_Planner.integration.admin;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Confirms an existing disposable schema passes JPA validation without test-side DDL. */
@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AuditLogProductionValidationIT {
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Environment environment;

    @Test
    void existingAuditLogMappingIsValidatedWithoutSchemaMutation() {
        assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'audit_logs'",
                Integer.class) > 0,
                "audit_logs must already exist from the JPA-owned schema");
        TestDatabaseCleaner.assertDisposable(jdbcTemplate);
    }
}
