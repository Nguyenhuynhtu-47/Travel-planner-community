package Travel_Planner.Travel_Planner.support.database;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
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
            "notification_actors",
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

    /**
     * Fail closed unless this connection is the exact loopback-mapped, per-run schema
     * created by the disposable-test launcher. The launcher exports the schema and
     * MySQL container hostname only after verifying the new container and its mounts.
     */
    public static void assertDisposable(JdbcTemplate jdbcTemplate) {
        if (jdbcTemplate == null) throw new IllegalStateException("Disposable test JdbcTemplate is required");
        String expectedDatabase = System.getenv("DB_TEST_DATABASE");
        String expectedHostname = System.getenv("TP_TEST_MYSQL_HOSTNAME");
        String runId = System.getenv("TP_TEST_RUN_ID");
        String expectedUrl = System.getenv("DB_TEST_URL");
        if (expectedDatabase == null || !expectedDatabase.matches("tp_it_[a-z0-9]{8,16}_main")
                || runId == null || !expectedDatabase.equals("tp_it_" + runId + "_main")
                || expectedHostname == null || expectedHostname.isBlank()
                || expectedUrl == null || !expectedUrl.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/"
                        + expectedDatabase + "(?:\\?.*)?")) {
            throw new IllegalStateException("Refusing destructive test cleanup: database is not an approved disposable target");
        }
        try (Connection connection = jdbcTemplate.getDataSource().getConnection()) {
            String configuredUrl = connection.getMetaData().getURL();
            if (!expectedUrl.equals(configuredUrl)) {
                throw new IllegalStateException("Refusing destructive test cleanup: configured JDBC URL mismatch");
            }
            try (Statement statement = connection.createStatement();
                 ResultSet identity = statement.executeQuery("SELECT DATABASE(), @@hostname")) {
                if (!identity.next() || !expectedDatabase.equals(identity.getString(1))
                        || !expectedHostname.equals(identity.getString(2))) {
                    throw new IllegalStateException("Refusing destructive test cleanup: live MySQL identity mismatch");
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Refusing destructive test cleanup: cannot verify database identity", e);
        }
    }

    public static void clean(JdbcTemplate jdbcTemplate) {
        if (jdbcTemplate == null)
            throw new IllegalStateException("Refusing destructive test cleanup without a datasource");
        assertDisposable(jdbcTemplate);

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
