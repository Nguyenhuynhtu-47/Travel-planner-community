package Travel_Planner.Travel_Planner.unit.place;

import Travel_Planner.Travel_Planner.config.DestinationConsolidationMigrationRunner;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DestinationConsolidationMigrationRunnerTest {
    @Test
    void disabledBackfillDoesNotTouchDataSource() {
        DataSource dataSource = mock(DataSource.class);
        DestinationConsolidationMigrationRunner runner = new DestinationConsolidationMigrationRunner(dataSource);
        runner.setBackfillEnabled(false);

        runner.run(null);

        verifyNoInteractions(dataSource);
    }

    @Test
    void expandBackfillOnlyFillsMissingCanonicalPlaceAndPreservesLegacyObjects() throws Exception {
        DestinationConsolidationMigrationRunner runner = new DestinationConsolidationMigrationRunner((DataSource) null);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        ResultSet metadataRows = mock(ResultSet.class);
        PreparedStatement update = mock(PreparedStatement.class);
        when(metadata.getTables(any(), any(), anyString(), any())).thenReturn(metadataRows);
        when(metadata.getColumns(any(), any(), anyString(), anyString())).thenReturn(metadataRows);
        when(metadataRows.next()).thenReturn(true);
        when(connection.prepareStatement(anyString())).thenReturn(update);
        when(update.executeUpdate()).thenReturn(3);

        runner.executeExpandPhase(connection, metadata, "disposable");

        var sqlCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sqlCaptor.capture());
        String sql = sqlCaptor.getValue().toLowerCase(java.util.Locale.ROOT);
        assertTrue(sql.startsWith("update activities"));
        assertTrue(sql.contains("a.canonical_place_id is null"));
        assertTrue(sql.contains("d.place_id is not null"));
        assertFalse(sql.contains("delete"));
        verify(update).executeUpdate();
    }

    @Test
    void legacyContractPhaseIsNeverPerformedByTheApplication() {
        DestinationConsolidationMigrationRunner runner = new DestinationConsolidationMigrationRunner((DataSource) null);
        assertThrows(UnsupportedOperationException.class,
                () -> runner.executeContractPhase(null, null, "disposable"));
    }

    @Test
    void runnerContainsNoDdlOrContractSql() throws Exception {
        String source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/Travel_Planner/Travel_Planner/config/DestinationConsolidationMigrationRunner.java"));
        String withoutComments = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\r\\n]*").matcher(source).replaceAll("");
        assertFalse(Pattern.compile("(?is)\\b(?:CREATE|ALTER|DROP)\\s+(?:TABLE|INDEX|COLUMN|FOREIGN)\\b")
                .matcher(withoutComments).find());
    }
}
