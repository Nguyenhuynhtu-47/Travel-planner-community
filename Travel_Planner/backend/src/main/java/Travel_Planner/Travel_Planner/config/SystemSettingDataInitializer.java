package Travel_Planner.Travel_Planner.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Seeds missing system-setting defaults after Hibernate has validated the Entity-owned schema.
 * Existing/operator-edited setting rows are never overwritten. This component owns no DDL.
 */
@Component
@Order(20)
public class SystemSettingDataInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public SystemSettingDataInitializer(JdbcTemplate jdbcTemplate,
                                        org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        transactionTemplate.executeWithoutResult(status -> {
            seedIfAbsent("MODERATION_AUTO_HIDE_THRESHOLD", "5", "MODERATION",
                    "Threshold of abuse reports required to automatically hide content (1 - 50)", "INT");
            seedIfAbsent("GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "0.85", "GEO",
                    "Minimum confidence for automatically linking an administrative area (0.50 - 1.00)", "DOUBLE");
            seedIfAbsent("MEDIA_MAX_IMAGE_SIZE_MB", "2", "MEDIA",
                    "Maximum image size allowed by the business layer (1 - 5 MB)", "INT");
            seedIfAbsent("SYSTEM_MAINTENANCE_MODE", "false", "MAINTENANCE",
                    "Enables or disables system maintenance mode", "BOOLEAN");
            seedIfAbsent("SYSTEM_MAINTENANCE_MESSAGE", "Hệ thống đang bảo trì định kỳ. Vui lòng quay lại sau.", "MAINTENANCE",
                    "Message shown to users while the system is under maintenance", "STRING");
        });
    }

    private void seedIfAbsent(String key, String value, String group, String description, String valueType) {
        jdbcTemplate.update("""
                INSERT IGNORE INTO system_settings
                (setting_key, setting_value, setting_group, description, value_type, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, NOW(), 'SYSTEM')
                """, key, value, group, description, valueType);
    }
}
