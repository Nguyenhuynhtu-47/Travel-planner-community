package Travel_Planner.Travel_Planner.unit.email;

import Travel_Planner.Travel_Planner.config.EmailVerificationDataJob;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.mockito.Mockito.*;

class EmailVerificationMigrationRunnerTest {
    @Test
    void disabledDataJobDoesNotPerformDatabaseWork() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        EmailVerificationDataJob job = new EmailVerificationDataJob(jdbcTemplate, transactionManager);
        job.setEnabled(false);

        job.run(null);

        verifyNoInteractions(jdbcTemplate, transactionManager);
    }

    @Test
    void jobSourceDoesNotInferEmailVerificationOrContainSchemaDdl() throws Exception {
        String source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/Travel_Planner/Travel_Planner/config/EmailVerificationDataJob.java"));
        org.junit.jupiter.api.Assertions.assertFalse(source.contains("email_verified"));
        org.junit.jupiter.api.Assertions.assertFalse(source.contains("CREATE TABLE"));
        org.junit.jupiter.api.Assertions.assertFalse(source.contains("ALTER TABLE"));
    }
}
