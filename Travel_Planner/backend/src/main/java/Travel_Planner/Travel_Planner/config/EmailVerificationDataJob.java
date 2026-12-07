package Travel_Planner.Travel_Planner.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Opt-in, data-only normalization of missing token versions after Entity schema validation.
 * Verification state is never inferred from token presence or changed by this job.
 */
@Component
@Order(2)
public class EmailVerificationDataJob implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.email-verification.token-version-backfill.enabled:false}")
    private boolean enabled;

    public EmailVerificationDataJob(JdbcTemplate jdbcTemplate,
                                    org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) return;
        transactionTemplate.executeWithoutResult(status -> backfillNullTokenVersions());
    }

    int backfillNullTokenVersions() {
        return jdbcTemplate.update("UPDATE users SET token_version = 1 WHERE token_version IS NULL");
    }
}
