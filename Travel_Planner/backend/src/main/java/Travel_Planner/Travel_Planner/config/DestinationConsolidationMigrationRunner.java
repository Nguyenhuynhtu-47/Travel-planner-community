package Travel_Planner.Travel_Planner.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Opt-in, data-only compatibility backfill from legacy destinations into the Entity-owned
 * activities.canonical_place_id column. It never creates or contracts schema objects.
 * A MySQL named lock serializes all instances on the same server and remains held on the
 * exact JDBC session through the complete backfill transaction.
 */
@Component
@Order(4)
public class DestinationConsolidationMigrationRunner implements ApplicationRunner {
    public static final String MIGRATION_LOCK = "destination_consolidation_lock";
    private static final int LOCK_TIMEOUT_SECONDS = 30;
    private final DataSource dataSource;

    @Value("${app.destination-canonical-place.backfill.enabled:false}")
    private boolean backfillEnabled;

    @Autowired
    public DestinationConsolidationMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.dataSource = jdbcTemplate.getDataSource();
    }

    public DestinationConsolidationMigrationRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void setBackfillEnabled(boolean enabled) {
        this.backfillEnabled = enabled;
    }

    /** Retained for compatibility with callers; legacy contraction is permanently disabled. */
    @Deprecated
    public void setContractEnabled(boolean ignored) {
        // Legacy columns and destinations are never removed by application startup.
    }

    @Override
    public void run(ApplicationArguments args) {
        migrateDestinationConsolidation();
    }

    public void migrateDestinationConsolidation() {
        if (!backfillEnabled) return;
        if (dataSource == null) throw new IllegalStateException("DataSource is required for canonical-place backfill");
        try (Connection connection = dataSource.getConnection()) {
            boolean lockAcquired = false;
            try {
                beforeLockAttempt(connection);
                if (!isMySql(connection.getMetaData())) {
                    throw new IllegalStateException("Canonical-place backfill requires MySQL named-lock support");
                }
                lockAcquired = acquireLock(connection);
                if (!lockAcquired) {
                    throw new IllegalStateException("Could not acquire MySQL advisory lock for canonical-place backfill");
                }
                afterLockAcquired();
                executeTransactionalBackfill(connection);
            } finally {
                if (lockAcquired) releaseLockOrAbort(connection);
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Canonical-place data backfill failed", ex);
        }
    }

    private void executeTransactionalBackfill(Connection connection) throws Exception {
        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            DatabaseMetaData metadata = connection.getMetaData();
            String catalog = connection.getCatalog();
            if (!tableExists(metadata, catalog, "activities")
                    || !tableExists(metadata, catalog, "places")
                    || !columnExists(metadata, catalog, "activities", "canonical_place_id")) {
                throw new IllegalStateException("Entity-managed activities/places schema is unavailable or incomplete");
            }
            if (tableExists(metadata, catalog, "destinations")
                    && columnExists(metadata, catalog, "activities", "destination_id")
                    && columnExists(metadata, catalog, "destinations", "place_id")) {
                executeExpandPhase(connection, metadata, catalog);
            }
            beforeBackfillCommit();
            connection.commit();
        } catch (Exception ex) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                ex.addSuppressed(rollbackFailure);
            }
            throw ex;
        } finally {
            connection.setAutoCommit(originalAutoCommit);
        }
    }

    private boolean acquireLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, ?)")) {
            statement.setString(1, MIGRATION_LOCK);
            statement.setInt(2, LOCK_TIMEOUT_SECONDS);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return false;
                int acquired = result.getInt(1);
                return !result.wasNull() && acquired == 1;
            }
        }
    }

    private void releaseLockOrAbort(Connection connection) throws SQLException {
        SQLException releaseFailure = null;
        try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            statement.setString(1, MIGRATION_LOCK);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    releaseFailure = new SQLException("MySQL advisory-lock ownership was lost before release");
                } else {
                    int released = result.getInt(1);
                    if (result.wasNull() || released != 1) {
                        releaseFailure = new SQLException("MySQL advisory-lock ownership was lost before release");
                    }
                }
            }
        } catch (SQLException ex) {
            releaseFailure = ex;
        }
        if (releaseFailure != null) {
            abortSession(connection, releaseFailure);
            throw releaseFailure;
        }
    }

    /** A failed RELEASE_LOCK must not return a possibly lock-owning pooled session to circulation. */
    private static void abortSession(Connection connection, SQLException releaseFailure) {
        try {
            connection.abort(Runnable::run);
        } catch (SQLException abortFailure) {
            releaseFailure.addSuppressed(abortFailure);
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                releaseFailure.addSuppressed(closeFailure);
            }
        }
    }

    private boolean isMySql(DatabaseMetaData metadata) throws SQLException {
        String product = metadata.getDatabaseProductName();
        return product != null && product.toLowerCase(java.util.Locale.ROOT).contains("mysql");
    }

    /** Test seam for process-level lifecycle verification; production behavior is intentionally a no-op. */
    protected void beforeLockAttempt(Connection connection) throws Exception { }

    /** Test seam runs while the acquired session lock is held, before the transaction starts. */
    protected void afterLockAcquired() throws Exception { }

    /** Test seam runs after the UPDATE but before COMMIT; production behavior is intentionally a no-op. */
    protected void beforeBackfillCommit() throws Exception { }

    /** Data-only operation: fills NULL canonical links and preserves all legacy columns/rows. */
    public void executeExpandPhase(Connection connection, DatabaseMetaData metadata, String catalog) throws Exception {
        if (!tableExists(metadata, catalog, "destinations")
                || !columnExists(metadata, catalog, "activities", "destination_id")
                || !columnExists(metadata, catalog, "activities", "canonical_place_id")
                || !columnExists(metadata, catalog, "destinations", "place_id")) return;
        String updateSql = "UPDATE activities a JOIN destinations d ON a.destination_id = d.destination_id "
                + "SET a.canonical_place_id = d.place_id "
                + "WHERE a.canonical_place_id IS NULL AND a.destination_id IS NOT NULL AND d.place_id IS NOT NULL";
        try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
            statement.executeUpdate();
        }
    }

    /** Legacy contraction is not an application operation; DBA retirement requires separate approval. */
    @Deprecated
    public void executeContractPhase(Connection connection, DatabaseMetaData metadata, String catalog) {
        throw new UnsupportedOperationException("Legacy destination contraction must be a separately approved DBA operation");
    }

    public boolean tableExists(DatabaseMetaData metadata, String catalog, String table) throws Exception {
        try (ResultSet result = metadata.getTables(catalog, null, table, new String[]{"TABLE"})) {
            if (result.next()) return true;
        }
        try (ResultSet result = metadata.getTables(catalog, null, table.toUpperCase(java.util.Locale.ROOT), new String[]{"TABLE"})) {
            return result.next();
        }
    }

    public boolean columnExists(DatabaseMetaData metadata, String catalog, String table, String column) throws Exception {
        try (ResultSet result = metadata.getColumns(catalog, null, table, column)) {
            if (result.next()) return true;
        }
        try (ResultSet result = metadata.getColumns(catalog, null, table.toUpperCase(java.util.Locale.ROOT), column.toUpperCase(java.util.Locale.ROOT))) {
            return result.next();
        }
    }
}
