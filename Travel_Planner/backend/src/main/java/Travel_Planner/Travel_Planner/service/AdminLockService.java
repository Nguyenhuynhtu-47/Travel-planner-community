package Travel_Planner.Travel_Planner.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Serializes admin mutations on one MySQL server. All instances must use the same
 * writable server (not a read replica or a multiplexing connection proxy).
 * Named locks survive COMMIT/ROLLBACK and pool return: explicitly release AFTER
 * transaction completion on the exact session that acquired the lock.
 */
@Service
public class AdminLockService {
    private static final Logger log = LoggerFactory.getLogger(AdminLockService.class);
    private static final String LOCK_NAME = "admin_role_mutation_lock";
    private static final int TIMEOUT_SECONDS = 50;
    private final JdbcTemplate jdbcTemplate;

    public AdminLockService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void acquireLock(String actorUsername) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Admin lock requires an active synchronized transaction");
        }
        DataSource ds = Objects.requireNonNull(jdbcTemplate.getDataSource(), "Admin datasource");
        Connection connection = DataSourceUtils.getConnection(ds);
        try {
            if (!DataSourceUtils.isConnectionTransactional(connection, ds)) {
                throw new IllegalStateException("Admin lock must share the JPA transaction connection");
            }
            // GET_LOCK is reentrant with a reference count. Acquire only once per transaction.
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                if (sync instanceof LockRelease release && release.connection == connection) {
                    return;
                }
            }
            Integer result = query(connection, "SELECT GET_LOCK(?, ?)", true);
            if (result == null || result != 1) {
                throw new CannotAcquireLockException("Could not acquire admin mutation lock");
            }
            try {
                TransactionSynchronizationManager.registerSynchronization(new LockRelease(connection));
            } catch (RuntimeException ex) {
                releaseOrAbort(connection);
                throw ex;
            }
        } catch (SQLException ex) {
            // Includes ER_USER_LOCK_DEADLOCK: retry must start a NEW transaction.
            throw new CannotAcquireLockException("MySQL admin mutation lock failed", ex);
        } finally {
            // Does NOT close/return the connection while bound to the transaction.
            DataSourceUtils.releaseConnection(connection, ds);
        }
    }

    private static Integer query(Connection connection, String sql, boolean acquire) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, LOCK_NAME);
            if (acquire) {
                ps.setInt(2, TIMEOUT_SECONDS);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                int result = rs.getInt(1);
                return rs.wasNull() ? null : result;
            }
        }
    }

    private static void releaseOrAbort(Connection connection) {
        try {
            Integer result = query(connection, "SELECT RELEASE_LOCK(?)", false);
            if (result == null || result != 1) {
                throw new SQLException("Admin lock ownership lost during release");
            }
        } catch (SQLException ex) {
            // Never return a possibly lock-owning session to the pool. afterCompletion
            // cannot undo a committed transaction, so log the failure and terminate it.
            log.error("Admin lock release failed; aborting database session", ex);
            try {
                connection.abort(Runnable::run);
            } catch (SQLException abortFailure) {
                log.error("Unable to abort admin lock session; operator intervention required", abortFailure);
                try {
                    connection.close();
                } catch (SQLException closeFailure) {
                    log.error("Unable to close failed admin lock connection", closeFailure);
                }
            }
        }
    }

    private static final class LockRelease implements TransactionSynchronization {
        private final Connection connection;

        private LockRelease(Connection connection) {
            this.connection = connection;
        }

        @Override
        public void afterCompletion(int status) {
            releaseOrAbort(connection);
        }
    }
}
