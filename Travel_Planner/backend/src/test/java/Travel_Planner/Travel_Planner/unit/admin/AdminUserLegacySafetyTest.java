package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.config.AdminUserMigrationRunner;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserLegacySafetyTest {
    private void stubEntityOwnedUsersTableAndIndex(DatabaseMetaData metadata, String catalog) throws Exception {
        when(metadata.getTables(eq(catalog), isNull(), anyString(), any(String[].class)))
                .thenAnswer(invocation -> {
                    ResultSet result = mock(ResultSet.class);
                    when(result.next()).thenReturn("users".equalsIgnoreCase(invocation.getArgument(2)));
                    return result;
                });
        when(metadata.getIndexInfo(eq(catalog), isNull(), anyString(), eq(false), eq(false)))
                .thenAnswer(invocation -> {
                    ResultSet result = mock(ResultSet.class);
                    when(result.next()).thenReturn("users".equalsIgnoreCase(invocation.getArgument(2)));
                    when(result.getString("INDEX_NAME")).thenReturn("idx_users_admin_filter");
                    return result;
                });
    }
    @Test
    void retainedLegacyGuardDoesNotCountAsMissingSchema() throws Exception {
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        when(conn.getMetaData()).thenReturn(meta);
        when(conn.getCatalog()).thenReturn("jpa_test");
        stubEntityOwnedUsersTableAndIndex(meta, "jpa_test");
        org.junit.jupiter.api.Assertions.assertTrue(
                new AdminUserMigrationRunner((DataSource) null).isSchemaComplete(conn));
    }

    @Test
    void legacyGuardTableIsNeverDroppedAtStartup() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement lock = mock(PreparedStatement.class);
        ResultSet lockResult = mock(ResultSet.class);
        Statement ddl = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString())).thenReturn(lock);
        when(lock.executeQuery()).thenReturn(lockResult);
        when(lockResult.next()).thenReturn(true);
        when(lockResult.getInt(1)).thenReturn(1);
        when(conn.getMetaData()).thenReturn(meta);
        when(conn.getCatalog()).thenReturn("jpa_test");
        when(conn.createStatement()).thenReturn(ddl);
        stubEntityOwnedUsersTableAndIndex(meta, "jpa_test");

        assertDoesNotThrow(() -> new AdminUserMigrationRunner(dataSource).ensureSchemaAndMigration());
        verify(ddl, never()).execute(anyString());
    }
}
