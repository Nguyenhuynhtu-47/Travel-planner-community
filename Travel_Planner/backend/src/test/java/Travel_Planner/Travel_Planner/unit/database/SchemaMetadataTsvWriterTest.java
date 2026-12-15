package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.support.database.SchemaMetadataTsvWriter;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SchemaMetadataTsvWriterTest {
    @Test
    void writesRealTabDelimitersAndSanitizesFieldControlCharacters() {
        assertEquals("tables\tname\tutf8mb4_0900_ai_ci", SchemaMetadataTsvWriter.encodeRow(
                Arrays.asList("tables", "name", "utf8mb4_0900_ai_ci")));
        assertEquals("column\ttext with tab\tline one line two", SchemaMetadataTsvWriter.encodeRow(
                Arrays.asList("column", "text\twith\ttab", "line one\r\nline two")));
        assertEquals("column\t<NULL>", SchemaMetadataTsvWriter.encodeRow(Arrays.asList("column", null)));
    }
}
