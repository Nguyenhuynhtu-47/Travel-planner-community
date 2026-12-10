package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.schema.SchemaMetadataComparator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SchemaMetadataComparatorTest {
    @TempDir Path temporary;

    @Test
    void reportsDefaultsIndexDirectionFkActionAndEngineWithoutChangingSnapshots() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("reference"));
        Path candidate = Files.createDirectory(temporary.resolve("candidate"));
        write(reference, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "places\tMyISAM\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(reference, "columns", "places\tupdated_at\tdatetime\tNO\tCURRENT_TIMESTAMP\tDEFAULT_GENERATED\t<NULL>\t<NULL>\t<NULL>\t<NULL>\t<NULL>\t0\t<NULL>");
        write(candidate, "columns", "places\tupdated_at\tdatetime\tNO\t<NULL>\t\t<NULL>\t<NULL>\t<NULL>\t<NULL>\t<NULL>\t0\t<NULL>");
        write(reference, "indexes", "places\tidx_created\t1\tcreated_at\tD\t1\t<NULL>\tBTREE\t<NULL>");
        write(candidate, "indexes", "places\tidx_created\t1\tcreated_at\tA\t1\t<NULL>\tBTREE\t<NULL>");
        write(reference, "fks", "places\tfk_area\t1\tarea_id\tareas\tid\tNO ACTION\tSET NULL");
        write(candidate, "fks", "places\tfk_area\t1\tarea_id\tareas\tid\tNO ACTION\tNO ACTION");

        List<String> drift = SchemaMetadataComparator.compare(reference, candidate);
        assertEquals(4, drift.size());
        assertTrue(drift.stream().anyMatch(s -> s.contains("tables") && s.contains("MyISAM")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("columns") && s.contains("<NULL>")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("indexes") && s.contains("\tD\t")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("fks") && s.contains("SET NULL")));
        assertEquals("places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci", Files.readString(reference.resolve("tables.tsv")));
    }

    @Test
    void detectsCompositeIndexColumnOrderDrift() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("index-order-reference"));
        Path candidate = Files.createDirectory(temporary.resolve("index-order-candidate"));
        write(reference, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(reference, "columns", "");
        write(candidate, "columns", "");
        write(reference, "indexes", "places\tidx_pair\t1\tfirst_id\tA\t1\t<NULL>\tBTREE\t<NULL>\nplaces\tidx_pair\t2\tsecond_id\tA\t1\t<NULL>\tBTREE\t<NULL>");
        write(candidate, "indexes", "places\tidx_pair\t1\tsecond_id\tA\t1\t<NULL>\tBTREE\t<NULL>\nplaces\tidx_pair\t2\tfirst_id\tA\t1\t<NULL>\tBTREE\t<NULL>");
        write(reference, "fks", "");
        write(candidate, "fks", "");

        List<String> drift = SchemaMetadataComparator.compare(reference, candidate);
        assertEquals(2, drift.size());
        assertTrue(drift.stream().allMatch(s -> s.contains("idx_pair")));
    }

    @Test
    void reportsCharsetCollationIndexPrefixAndTypeDrift() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("extended-reference"));
        Path candidate = Files.createDirectory(temporary.resolve("extended-candidate"));
        write(reference, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_unicode_ci");
        write(reference, "columns", "places\tname\tvarchar(100)\tNO\t<NULL>\t\tutf8mb4\tutf8mb4_0900_ai_ci\t100\t<NULL>\t<NULL>\t<NULL>\t<NULL>");
        write(candidate, "columns", "places\tname\tvarchar(100)\tNO\t<NULL>\t\tutf8mb4\tutf8mb4_unicode_ci\t100\t<NULL>\t<NULL>\t<NULL>\t<NULL>");
        write(reference, "indexes", "places\tidx_name\t1\tname\tA\t1\t12\tBTREE\t<NULL>");
        write(candidate, "indexes", "places\tidx_name\t1\tname\tA\t1\t20\tFULLTEXT\t<NULL>");
        write(reference, "fks", "places\tfk_area\t1\tarea_id\tareas\tid\tNO ACTION\tNO ACTION");
        write(candidate, "fks", "places\tfk_area\t1\tarea_id\tareas\tid\tNO ACTION\tNO ACTION");

        List<String> drift = SchemaMetadataComparator.compare(reference, candidate);
        assertEquals(3, drift.size());
        assertTrue(drift.stream().anyMatch(s -> s.contains("utf8mb4_unicode_ci")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("FULLTEXT")));
    }

    @Test
    void detectsMissingExtraAndChangedTablesColumnsIndexesAndForeignKeys() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("structural-reference"));
        Path candidate = Files.createDirectory(temporary.resolve("structural-candidate"));
        write(reference, "tables", "a\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci\nb\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "a\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci\nc\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4\tutf8mb4_0900_ai_ci");
        String idBigint = "places\tid\tbigint\tNO\t<NULL>\t\t<NULL>\t<NULL>\t<NULL>\t19\t0\t<NULL>\t<NULL>";
        String idVarchar = "places\tid\tvarchar(36)\tYES\t<NULL>\t\tutf8mb4\tutf8mb4_0900_ai_ci\t36\t<NULL>\t<NULL>\t<NULL>\t<NULL>";
        String oldColumn = "places\told_col\tint\tYES\t<NULL>\t\t<NULL>\t<NULL>\t<NULL>\t10\t0\t<NULL>\t<NULL>";
        String newColumn = "places\tnew_col\tint\tYES\t<NULL>\t\t<NULL>\t<NULL>\t<NULL>\t10\t0\t<NULL>\t<NULL>";
        write(reference, "columns", String.join("\n", idBigint, oldColumn));
        write(candidate, "columns", String.join("\n", idVarchar, newColumn));
        write(reference, "indexes", "places\tidx_id\t1\tid\tA\t1\t<NULL>\tBTREE\t<NULL>");
        write(candidate, "indexes", "places\tidx_id\t1\tid\tA\t0\t<NULL>\tBTREE\t<NULL>");
        write(reference, "fks", "places\tfk_old\t1\tarea_id\tareas\tid\tNO ACTION\tNO ACTION");
        write(candidate, "fks", "places\tfk_new\t1\tarea_id\tareas\tid\tNO ACTION\tNO ACTION");
        String originalColumns = Files.readString(reference.resolve("columns.tsv"));

        List<String> drift = SchemaMetadataComparator.compare(reference, candidate);

        assertEquals(8, drift.size());
        assertTrue(drift.stream().anyMatch(s -> s.contains("varchar(36)") && s.contains("YES")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("idx_id")));
        assertTrue(drift.stream().anyMatch(s -> s.contains("fk_old")));
        assertEquals(originalColumns, Files.readString(reference.resolve("columns.tsv")));
        try (var files = Files.list(reference)) {
            assertEquals(4, files.count(), "Comparator must not create DDL or other output files");
        }
    }

    @Test
    void rejectsRowsMissingVersionTwoMetadataFields() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("short-reference"));
        Path candidate = Files.createDirectory(temporary.resolve("short-candidate"));
        write(reference, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4");
        write(candidate, "tables", "places\tInnoDB\tutf8mb4_0900_ai_ci\tutf8mb4");
        for (String type : List.of("columns", "indexes", "fks")) {
            write(reference, type, "");
            write(candidate, type, "");
        }
        assertThrows(IllegalArgumentException.class, () -> SchemaMetadataComparator.compare(reference, candidate));
    }

    @Test
    void rejectsLiteralBackslashTInsteadOfTsvDelimiters() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("escaped-reference"));
        Path candidate = Files.createDirectory(temporary.resolve("escaped-candidate"));
        write(reference, "tables", "places\\tInnoDB\\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "places\\tInnoDB\\tutf8mb4_0900_ai_ci");
        for (String type : List.of("columns", "indexes", "fks")) {
            write(reference, type, "");
            write(candidate, type, "");
        }
        assertThrows(IllegalArgumentException.class, () -> SchemaMetadataComparator.compare(reference, candidate));
    }

    @Test
    void ignoresUtf8BomFromWindowsPowerShellExports() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("reference"));
        Path candidate = Files.createDirectory(temporary.resolve("candidate"));
        write(reference, "tables", "\uFEFFplaces\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "places\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci");
        for (String type : List.of("columns", "indexes", "fks")) {
            write(reference, type, "");
            write(candidate, type, "");
        }
        assertTrue(SchemaMetadataComparator.compare(reference, candidate).isEmpty());
    }

    @Test
    void equivalentSnapshotRowsInDifferentOrderHaveNoDrift() throws Exception {
        Path reference = Files.createDirectory(temporary.resolve("reference"));
        Path candidate = Files.createDirectory(temporary.resolve("candidate"));
        write(reference, "tables", "a\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci\nb\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci");
        write(candidate, "tables", "b\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci\na\tInnoDB\tx\tutf8mb4\tutf8mb4_0900_ai_ci");
        for (String type : List.of("columns", "indexes", "fks")) {
            write(reference, type, "");
            write(candidate, type, "");
        }
        assertTrue(SchemaMetadataComparator.compare(reference, candidate).isEmpty());
    }

    private void write(Path directory, String type, String text) throws Exception {
        Files.writeString(directory.resolve(type + ".tsv"), text);
    }
}
