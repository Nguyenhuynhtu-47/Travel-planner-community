package Travel_Planner.Travel_Planner.unit.config.place;

import Travel_Planner.Travel_Planner.config.DestinationConsolidationMigrationRunner;
import org.junit.jupiter.api.DisplayName;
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

/** Nền tảng hợp nhất destination: only EXPAND runs from the app, CONTRACT/DDL stays in migration scripts. */
class DestinationConsolidationMigrationRunnerTest {

    @Test
    @DisplayName("TC-UNIT-PL-01: Bật/tắt backfill — cờ tắt: runner được gọi → không chạm tới DataSource")
    void disabledBackfillDoesNotTouchDataSource() {
        DataSource dataSource = mock(DataSource.class);
        DestinationConsolidationMigrationRunner runner = new DestinationConsolidationMigrationRunner(dataSource);
        runner.setBackfillEnabled(false);

        // Bước 1: backfill tắt -> không có tương tác nào với DataSource
        runner.run(null);
        verifyNoInteractions(dataSource);
    }

    @Test
    @DisplayName("TC-UNIT-PL-02: Giai đoạn expand — dữ liệu thiếu place chuẩn: chạy UPDATE bù → chỉ gắn liên kết, không xóa hay DDL")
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

        // Bước 1: pha expand chỉ sinh một câu UPDATE bù liên kết
        runner.executeExpandPhase(connection, metadata, "disposable");

        var sqlCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sqlCaptor.capture());
        String sql = sqlCaptor.getValue().toLowerCase(java.util.Locale.ROOT);
        assertTrue(sql.startsWith("update activities"), "TC-UNIT-PL-02 bước 1: pha expand phải là UPDATE trên activities");
        assertTrue(sql.contains("a.canonical_place_id is null"), "TC-UNIT-PL-02 bước 1: chỉ bù cho hàng chưa có place chuẩn");
        assertTrue(sql.contains("d.place_id is not null"), "TC-UNIT-PL-02 bước 1: chỉ liên kết khi destination có place");
        assertFalse(sql.contains("delete"), "TC-UNIT-PL-02 bước 1: không được xóa dữ liệu kế thừa");

        // Bước 2: câu UPDATE được thực thi đúng một lần
        verify(update).executeUpdate();
    }

    @Test
    @DisplayName("TC-UNIT-PL-03: Giai đoạn hợp nhất cứng — ứng dụng không tự chạy: gọi contract phase → ném UnsupportedOperationException và mã nguồn không chứa DDL")
    void contractPhaseIsNeverPerformedByApplicationAndSourceHasNoDdl() throws Exception {
        DestinationConsolidationMigrationRunner runner = new DestinationConsolidationMigrationRunner((DataSource) null);

        // Bước 1: contract phase bị chặn cứng ở runtime
        assertThrows(UnsupportedOperationException.class,
                () -> runner.executeContractPhase(null, null, "disposable"),
                "TC-UNIT-PL-03 bước 1: ứng dụng không bao giờ tự chạy pha hợp nhất cứng");

        // Bước 2: mã nguồn runner không chứa DDL CREATE/ALTER/DROP
        String source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/Travel_Planner/Travel_Planner/config/DestinationConsolidationMigrationRunner.java"));
        String withoutComments = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\r\\n]*").matcher(source).replaceAll("");
        assertFalse(Pattern.compile("(?is)\\b(?:CREATE|ALTER|DROP)\\s+(?:TABLE|INDEX|COLUMN|FOREIGN)\\b")
                .matcher(withoutComments).find(), "TC-UNIT-PL-03 bước 2: runner không được nhúng câu DDL");
    }
}
