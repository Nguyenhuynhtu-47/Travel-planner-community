package Travel_Planner.Travel_Planner.unit.support.database;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseIdentityGuard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TestDatabaseIdentityGuardTest {
    private static final String RUN_ID = "a1b2c3d4e5f6";
    private static final String DATABASE = "tp_it_" + RUN_ID + "_main";
    private static final String URL = "jdbc:mysql://127.0.0.1:49152/" + DATABASE
            + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8";
    private static final String USER = "tp_" + RUN_ID;
    private static final String HOSTNAME = "0123456789ab";

    @Test
    @DisplayName("TC-UNIT-DB-37: rejects unattested or non loopback targets before data source use")
    void rejectsUnattestedOrNonLoopbackTargetsBeforeDataSourceUse() throws Exception {
        DataSource delegate = mock(DataSource.class);
        Map<String, String> unsafe = Map.of(
                "TP_TEST_RUN_ID", RUN_ID,
                "DB_TEST_DATABASE", DATABASE,
                "DB_TEST_URL", URL.replace("127.0.0.1", "localhost"),
                "DB_TEST_USERNAME", USER,
                "TP_TEST_MYSQL_HOSTNAME", HOSTNAME);

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIdentityGuard.targetFromEnvironment(unsafe));
        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIdentityGuard.targetFromEnvironment(Map.of()));
        verifyNoInteractions(delegate);
    }

    @Test
    @DisplayName("TC-UNIT-DB-38: permits only matching live disposable identity")
    void permitsOnlyMatchingLiveDisposableIdentity() throws Exception {
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DataSource delegate = mock(DataSource.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getURL()).thenReturn(URL);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version"))
                .thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getString(1)).thenReturn(DATABASE);
        when(resultSet.getString(2)).thenReturn(USER + "@%");
        when(resultSet.getString(3)).thenReturn(HOSTNAME);
        when(resultSet.getString(4)).thenReturn("8.0.36");

        TestDatabaseIdentityGuard guard = new TestDatabaseIdentityGuard(delegate,
                new TestDatabaseIdentityGuard.Target(URL, DATABASE, USER, HOSTNAME));
        assertNotSame(connection, guard.getConnection());
        verify(connection).createStatement();
    }

    @Test
    @DisplayName("TC-UNIT-DB-39: rejects unexpected mysql version and closes connection")
    void rejectsUnexpectedMysqlVersionAndClosesConnection() throws Exception {
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DataSource delegate = mock(DataSource.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getURL()).thenReturn(URL);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(anyString())).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getString(1)).thenReturn(DATABASE);
        when(resultSet.getString(2)).thenReturn(USER + "@%");
        when(resultSet.getString(3)).thenReturn(HOSTNAME);
        when(resultSet.getString(4)).thenReturn("8.0.37");

        TestDatabaseIdentityGuard guard = new TestDatabaseIdentityGuard(delegate,
                new TestDatabaseIdentityGuard.Target(URL, DATABASE, USER, HOSTNAME));
        assertThrows(SQLException.class, guard::getConnection);
        verify(connection).close();
    }

    @Test
    @DisplayName("TC-UNIT-DB-40: closes connection and rejects mismatched live schema")
    void closesConnectionAndRejectsMismatchedLiveSchema() throws Exception {
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DataSource delegate = mock(DataSource.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getURL()).thenReturn(URL);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(anyString())).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getString(1)).thenReturn("travel_planner");
        when(resultSet.getString(2)).thenReturn(USER + "@%");
        when(resultSet.getString(3)).thenReturn(HOSTNAME);
        when(resultSet.getString(4)).thenReturn("8.0.36");

        TestDatabaseIdentityGuard guard = new TestDatabaseIdentityGuard(delegate,
                new TestDatabaseIdentityGuard.Target(URL, DATABASE, USER, HOSTNAME));
        assertThrows(SQLException.class, guard::getConnection);
        verify(connection).close();
    }
}
