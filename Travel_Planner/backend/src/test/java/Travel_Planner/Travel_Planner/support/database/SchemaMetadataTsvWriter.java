package Travel_Planner.Travel_Planner.support.database;

import java.util.List;
import java.util.stream.Collectors;

/** Serializes information_schema values into the literal-tab format consumed by SchemaMetadataComparator. */
public final class SchemaMetadataTsvWriter {
    private SchemaMetadataTsvWriter() { }

    public static String encodeRow(List<String> values) {
        return values.stream()
                .map(value -> value == null ? "<NULL>" : value.replaceAll("[\\t\\r\\n]+", " "))
                .collect(Collectors.joining("\t"));
    }
}
