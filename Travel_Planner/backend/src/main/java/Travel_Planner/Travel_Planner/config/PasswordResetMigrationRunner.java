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
import java.util.Set;

/** Read-only verification of the Entity-owned password reset token schema. */
@Component
@Order(3)
public class PasswordResetMigrationRunner implements ApplicationRunner {
    private static final Set<String> INDEXES = Set.of("idx_prt_token_hash", "idx_prt_user");
    private final DataSource dataSource;

    public PasswordResetMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.dataSource = jdbcTemplate.getDataSource();
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSchemaAndMigration();
    }

    public void ensureSchemaAndMigration() {
        try (Connection connection = dataSource.getConnection()) {
            if (!isSchemaComplete(connection)) {
                throw new IllegalStateException("Entity-owned password_reset_tokens schema/index contract is incomplete");
            }
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException illegalStateException) throw illegalStateException;
            throw new IllegalStateException("Failed to verify Entity-owned password reset schema", ex);
        }
    }

    public boolean isSchemaComplete(Connection connection) {
        try {
            DatabaseMetaData metadata = connection.getMetaData();
            String catalog = connection.getCatalog();
            if (!tableExists(metadata, catalog, "password_reset_tokens")) return false;
            for (String index : INDEXES) if (!indexExists(metadata, catalog, "password_reset_tokens", index)) return false;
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
