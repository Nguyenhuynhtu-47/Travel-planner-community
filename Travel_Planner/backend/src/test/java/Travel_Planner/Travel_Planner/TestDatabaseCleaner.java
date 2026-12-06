package Travel_Planner.Travel_Planner;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Set;

/**
 * Reusable, deterministic test database cleaner for integration tests.
 * Performs topological leaf-to-root deletion respecting all foreign key
 * constraints.
 * Foreign key checks remain 100% strictly enabled at all times.
 */
public final class TestDatabaseCleaner {

    private static final Set<String> OPTIONAL_LEGACY_TABLES = Set.of(
            "activity_visits",
            "post_comments",
            "place_administrative_mappings");

    private static final List<String> SELF_REFERENCING_RESETS = List.of(
            "UPDATE conversations SET last_message_id = NULL",
            "UPDATE itineraries SET original_itinerary_id = NULL",
            "UPDATE comments SET parent_comment_id = NULL, root_comment_id = NULL",
            "UPDATE post_comments SET parent_comment_id = NULL, root_comment_id = NULL");

    private static final List<String> DELETE_ORDER = List.of(
            "notification_like_actors",
            "notifications",
            "announcement_reads",
            "system_announcements",
            "user_device_tokens",
            "audit_logs",
            "post_media",
            "post_likes",
            "post_reports",
            "post_comments",
            "posts",
            "comments",
            "ratings",
            "itinerary_access_grants",
            "favorites",
            "saved_itineraries",
            "itinerary_shares",
            "offline_downloads",
            "activity_visits",
            "activities",
            "itinerary_places",
            "itinerary_days",
            "itineraries",
            "content_objects",
            "place_provider_mappings",
            "place_administrative_mappings",
            "places",
            "media_assets",
            "conversation_read_states",
            "messages",
            "conversations",
            "follows",
            "friendships",
            "user_blocks",
            "email_verification_tokens",
            "password_reset_tokens",
            "user_identities",
            "user_sessions",
            "email_change_requests",
            "user_messaging_settings",
            "users");

    private TestDatabaseCleaner() {
    }

    public static void clean(JdbcTemplate jdbcTemplate) {
        if (jdbcTemplate == null)
            return;

        for (String sql : SELF_REFERENCING_RESETS) {
            String table = extractTableName(sql);
            if (OPTIONAL_LEGACY_TABLES.contains(table) && !tableExists(jdbcTemplate, table)) {
                continue;
            }
            executeOrThrow(jdbcTemplate, table, sql);
        }

        for (String table : DELETE_ORDER) {
            if (OPTIONAL_LEGACY_TABLES.contains(table) && !tableExists(jdbcTemplate, table)) {
                continue;
            }
            executeOrThrow(jdbcTemplate, table, "DELETE FROM " + table);
        }
    }

    private static boolean tableExists(JdbcTemplate jdbcTemplate, String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class,
                tableName);
        return count != null && count > 0;
    }

    private static String extractTableName(String updateSql) {
        String[] parts = updateSql.trim().split("\\s+");
        return parts.length >= 2 ? parts[1] : "";
    }

    private static void executeOrThrow(JdbcTemplate jdbcTemplate, String table, String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "TestDatabaseCleaner failed on table '" + table + "' executing [" + sql + "]: " + ex.getMessage(),
                    ex);
        }
    }
}
