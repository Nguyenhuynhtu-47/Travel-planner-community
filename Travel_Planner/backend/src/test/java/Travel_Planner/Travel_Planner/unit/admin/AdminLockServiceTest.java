package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.service.AdminLockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminLockServiceTest {
    @Test
    void lostReleaseOwnershipClosesConnectionIfAbortAlsoFails() throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        result(connection, "SELECT GET_LOCK(?, ?)", 1);
        locks.acquireLock("admin");
        result(connection, "SELECT RELEASE_LOCK(?)", 0);
        doThrow(new SQLException("abort unavailable")).when(connection).abort(any());
        TransactionSynchronizationManager.getSynchronizations().getFirst()
                .afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        verify(connection).abort(any());
        verify(connection).close();
    }

    private DataSource ds;

    @AfterEach
    void cleanup() {
        if (ds != null && TransactionSynchronizationManager.hasResource(ds)) {
            TransactionSynchronizationManager.unbindResource(ds);
        }
        TransactionSynchronizationManager.clear();
    }

    @Test
    void refusesAcquisitionOutsideTransactionBeforeTouchingDatabase() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AdminLockService locks = new AdminLockService(jdbc);
        assertThrows(IllegalStateException.class, () -> locks.acquireLock("admin"));
        verifyNoInteractions(jdbc);
    }

    private AdminLockService transaction(Connection connection) {
        ds = mock(DataSource.class);
        TransactionSynchronizationManager.bindResource(ds, new ConnectionHolder(connection));
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        return new AdminLockService(new JdbcTemplate(ds));
    }

    private PreparedStatement result(Connection connection, String sql, Integer value) throws SQLException {
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(connection.prepareStatement(sql)).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getInt(1)).thenReturn(value == null ? 0 : value);
        when(rs.wasNull()).thenReturn(value == null);
        return ps;
    }

    @Test
    void holdsUntilCommitThenReleasesOnSameConnectionExactlyOnce() throws Exception {
        completionReleases(TransactionSynchronization.STATUS_COMMITTED);
    }

    @Test
    void rollbackAlsoReleasesBeforeConnectionReturnsToPool() throws Exception {
        completionReleases(TransactionSynchronization.STATUS_ROLLED_BACK);
    }

    private void completionReleases(int status) throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        PreparedStatement acquire = result(connection, "SELECT GET_LOCK(?, ?)", 1);
        locks.acquireLock("admin");
        locks.acquireLock("admin"); // no reference-count leak on reentrant calls
        verify(acquire, times(1)).executeQuery();
        verify(connection, never()).prepareStatement("SELECT RELEASE_LOCK(?)");
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        PreparedStatement release = result(connection, "SELECT RELEASE_LOCK(?)", 1);
        TransactionSynchronizationManager.getSynchronizations().getFirst().afterCompletion(status);
        verify(release).executeQuery();
        verify(connection, never()).close();
    }

    @Test
    void timeoutIsRetriableAndRegistersNoRelease() throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        result(connection, "SELECT GET_LOCK(?, ?)", 0);
        assertThrows(CannotAcquireLockException.class, () -> locks.acquireLock("admin"));
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @Test
    void nullResultFailsClosed() throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        result(connection, "SELECT GET_LOCK(?, ?)", null);
        assertThrows(CannotAcquireLockException.class, () -> locks.acquireLock("admin"));
    }

    @Test
    void mysqlUserLockDeadlockIsRetriable() throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        when(connection.prepareStatement("SELECT GET_LOCK(?, ?)"))
                .thenThrow(new SQLException("user lock deadlock", "HY000", 3058));
        assertThrows(CannotAcquireLockException.class, () -> locks.acquireLock("admin"));
    }

    @Test
    void releaseFailureAbortsSessionInsteadOfLeakingLockToPool() throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        result(connection, "SELECT GET_LOCK(?, ?)", 1);
        locks.acquireLock("admin");
        when(connection.prepareStatement("SELECT RELEASE_LOCK(?)"))
                .thenThrow(new SQLException("network failure"));
        TransactionSynchronizationManager.getSynchronizations().getFirst()
                .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        verify(connection).abort(any());
    }
}
