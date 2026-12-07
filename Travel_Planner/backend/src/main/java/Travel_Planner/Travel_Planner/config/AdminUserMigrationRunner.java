package Travel_Planner.Travel_Planner.config;

import org.springframework.beans.factory.annotation.Autowired;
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

/** Read-only post-EntityManagerFactory contract check for the Entity-owned admin index. */
@Component("adminUserMigrationRunner")
@Order(11)
public class AdminUserMigrationRunner implements ApplicationRunner {
    public static final String MIGRATION_LOCK = "admin_user_migration_lock";
    private static final String INDEX_NAME = "idx_users_admin_filter";
    private final DataSource dataSource;

    @Autowired
    public AdminUserMigrationRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public AdminUserMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.dataSource = jdbcTemplate == null ? null : jdbcTemplate.getDataSource();
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSchemaAndMigration();
    }

    /** Verifies Entity-provisioned metadata only; it never repairs or mutates schema. */
    public void ensureSchemaAndMigration() {
        if (dataSource == null) {
            throw new IllegalStateException("DataSource is required to verify the admin user index");
        }
        try (Connection connection = dataSource.getConnection()) {
            if (!tableExists(connection.getMetaData(), connection.getCatalog(), "users")) {
                throw new IllegalStateException("Entity-managed users table is missing");
            }
            if (!indexExists(connection.getMetaData(), connection.getCatalog(), "users", INDEX_NAME)) {
                throw new IllegalStateException("Entity-managed index " + INDEX_NAME + " is missing");
            }
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException illegalStateException) throw illegalStateException;
            throw new IllegalStateException("Failed to verify Entity-managed admin user index", ex);
        }
    }

    public boolean isSchemaComplete(Connection connection) {
        try {
            return tableExists(connection.getMetaData(), connection.getCatalog(), "users")
                    && indexExists(connection.getMetaData(), connection.getCatalog(), "users", INDEX_NAME);
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean tableExists(DatabaseMetaData metadata, String catalog, String table) throws Exception {
        for (String candidate : new String[]{table, table.toUpperCase(Locale.ROOT), table.toLowerCase(Locale.ROOT)}) {
            try (ResultSet result = metadata.getTables(catalog, null, candidate, new String[]{"TABLE"})) {
                if (result.next()) return true;
            }
        }
        return false;
    }

    private boolean indexExists(DatabaseMetaData metadata, String catalog, String table, String index) throws Exception {
        for (String candidate : new String[]{table, table.toUpperCase(Locale.ROOT), table.toLowerCase(Locale.ROOT)}) {
            try (ResultSet result = metadata.getIndexInfo(catalog, null, candidate, false, false)) {
                while (result.next()) {
                    if (index.equalsIgnoreCase(result.getString("INDEX_NAME"))) return true;
                }
            }
        }
        return false;
    }
}
