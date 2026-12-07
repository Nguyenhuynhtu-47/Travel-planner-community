package Travel_Planner.Travel_Planner.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Read-only verification of Entity-owned session and email-change schemas. */
@Component
@Order(9)
public class SessionAndEmailChangeMigrationRunner implements ApplicationRunner {
    private static final Map<String, Set<String>> CONTRACT = Map.of(
            "user_sessions", Set.of("idx_us_user_id", "idx_us_status", "idx_us_expires_at"),
            "email_change_requests", Set.of("idx_ecr_user_id", "idx_ecr_new_email", "idx_ecr_status"));
    private final DataSource dataSource;

    public SessionAndEmailChangeMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.dataSource = jdbcTemplate.getDataSource();
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSchemaAndMigration();
    }

    public void ensureSchemaAndMigration() {
        try (Connection connection = dataSource.getConnection()) {
            if (!isSchemaComplete(connection)) {
                throw new IllegalStateException("Entity-owned session/email-change schema/index contract is incomplete");
            }
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException illegalStateException) throw illegalStateException;
            throw new IllegalStateException("Failed to verify Entity-owned session/email-change schemas", ex);
        }
    }

    public boolean isSchemaComplete(Connection connection) {
        try {
            DatabaseMetaData metadata = connection.getMetaData();
            String catalog = connection.getCatalog();
            for (Map.Entry<String, Set<String>> tableContract : CONTRACT.entrySet()) {
                String table = tableContract.getKey();
                if (!tableExists(metadata, catalog, table)) return false;
                for (String index : tableContract.getValue()) {
                    if (!indexExists(metadata, catalog, table, index)) return false;
                }
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean tableExists(DatabaseMetaData metadata, String catalog, String table) throws Exception {
        for (String name : variants(table)) {
            try (ResultSet result = metadata.getTables(catalog, null, name, new String[]{"TABLE"})) {
                if (result.next()) return true;
            }
        }
        return false;
    }

    private boolean indexExists(DatabaseMetaData metadata, String catalog, String table, String index) throws Exception {
        for (String name : variants(table)) {
            try (ResultSet result = metadata.getIndexInfo(catalog, null, name, false, false)) {
                while (result.next()) if (index.equalsIgnoreCase(result.getString("INDEX_NAME"))) return true;
            }
        }
        return false;
    }

    private String[] variants(String value) {
        return new String[]{value, value.toUpperCase(Locale.ROOT), value.toLowerCase(Locale.ROOT)};
    }
}
