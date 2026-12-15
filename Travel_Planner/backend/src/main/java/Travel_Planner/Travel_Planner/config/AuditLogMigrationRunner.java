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
import java.util.Set;

/** Read-only post-EntityManagerFactory verification of Entity-owned audit schema metadata. */
@Component("auditLogMigrationRunner")
@Order(10)
public class AuditLogMigrationRunner implements ApplicationRunner {
    public static final String MIGRATION_LOCK = "audit_log_migration_lock";
    private static final Set<String> REQUIRED_INDEXES = Set.of(
            "idx_audit_actor_created", "idx_audit_action_created", "idx_audit_target_created",
            "idx_audit_created_at", "idx_audit_correlation_id");
    private final DataSource dataSource;

    @Autowired
    public AuditLogMigrationRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public AuditLogMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.dataSource = jdbcTemplate == null ? null : jdbcTemplate.getDataSource();
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSchemaAndMigration();
    }

    /** Verifies the mapped table, correlation column and indexes; it executes metadata reads only. */
    public void ensureSchemaAndMigration() {
        if (dataSource == null) throw new IllegalStateException("DataSource is required to verify audit schema");
        try (Connection connection = dataSource.getConnection()) {
            if (!isSchemaComplete(connection)) {
                throw new IllegalStateException("Entity-managed audit_logs schema or required indexes are incomplete");
            }
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException illegalStateException) throw illegalStateException;
            throw new IllegalStateException("Failed to verify Entity-managed audit schema", ex);
        }
    }

    public boolean isSchemaComplete(Connection connection) {
        try {
            DatabaseMetaData metadata = connection.getMetaData();
            String catalog = connection.getCatalog();
            if (!tableExists(metadata, catalog, "audit_logs")
                    || !columnExists(metadata, catalog, "audit_logs", "correlation_id")) return false;
            for (String index : REQUIRED_INDEXES) {
                if (!indexExists(metadata, catalog, "audit_logs", index)) return false;
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean tableExists(DatabaseMetaData metadata, String catalog, String table) throws Exception {
        for (String candidate : variants(table)) {
            try (ResultSet result = metadata.getTables(catalog, null, candidate, new String[]{"TABLE"})) {
                if (result.next()) return true;
            }
        }
        return false;
    }

    private boolean columnExists(DatabaseMetaData metadata, String catalog, String table, String column) throws Exception {
        for (String tableCandidate : variants(table)) {
            for (String columnCandidate : variants(column)) {
                try (ResultSet result = metadata.getColumns(catalog, null, tableCandidate, columnCandidate)) {
                    if (result.next()) return true;
                }
            }
        }
        return false;
    }

    private boolean indexExists(DatabaseMetaData metadata, String catalog, String table, String index) throws Exception {
        for (String candidate : variants(table)) {
            try (ResultSet result = metadata.getIndexInfo(catalog, null, candidate, false, false)) {
                while (result.next()) {
                    if (index.equalsIgnoreCase(result.getString("INDEX_NAME"))) return true;
                }
            }
        }
        return false;
    }

    private String[] variants(String name) {
        return new String[]{name, name.toUpperCase(Locale.ROOT), name.toLowerCase(Locale.ROOT)};
    }
}
