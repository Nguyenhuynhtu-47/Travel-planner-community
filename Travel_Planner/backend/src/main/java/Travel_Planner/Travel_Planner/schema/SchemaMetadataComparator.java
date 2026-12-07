package Travel_Planner.Travel_Planner.schema;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Read-only comparison of two independently captured MySQL information_schema TSV inventories (format v2).
 * Row widths are fixed so incomplete or legacy exports cannot masquerade as current-format inputs.
 * Neither a desired-schema catalog nor an SQL executor: it cannot issue or generate DDL.
 */
public final class SchemaMetadataComparator {
    private static final Map<String, Integer> KEY_PARTS = Map.of(
            "tables", 1,
            "columns", 2,
            "indexes", 3,
            "fks", 3);
    private static final Map<String, Integer> ROW_FIELDS = Map.of(
            "tables", 5,
            "columns", 13,
            "indexes", 9,
            "fks", 8);

    private SchemaMetadataComparator() {
    }

    public static List<String> compare(Path referenceDirectory, Path candidateDirectory) throws IOException {
        var differences = new ArrayList<String>();
        for (String kind : List.of("tables", "columns", "indexes", "fks")) {
            Map<String, String> expected = read(referenceDirectory.resolve(kind + ".tsv"), kind);
            Map<String, String> actual = read(candidateDirectory.resolve(kind + ".tsv"), kind);
            var keys = new TreeSet<>(expected.keySet());
            keys.addAll(actual.keySet());
            for (String key : keys) {
                if (!java.util.Objects.equals(expected.get(key), actual.get(key))) {
                    differences.add(kind + " [" + key + "] expected="
                            + expected.getOrDefault(key, "<ABSENT>") + " actual="
                            + actual.getOrDefault(key, "<ABSENT>"));
                }
            }
        }
        return List.copyOf(differences);
    }

    private static Map<String, String> read(Path file, String kind) throws IOException {
        var rows = new TreeMap<String, String>();
        int lineNumber = 0;
        for (String original : Files.readAllLines(file)) {
            lineNumber++;
            String row = lineNumber == 1 && !original.isEmpty() && original.charAt(0) == '\uFEFF'
                    ? original.substring(1) : original;
            if (row.isBlank()) continue;
            String[] fields = row.split("\t", -1);
            if (fields.length != ROW_FIELDS.get(kind)) {
                throw new IllegalArgumentException(file + ":" + lineNumber + " has an invalid " + kind
                        + " row: expected " + ROW_FIELDS.get(kind) + " fields but found " + fields.length);
            }
            String key = String.join("/", java.util.Arrays.copyOf(fields, KEY_PARTS.get(kind)));
            if (rows.putIfAbsent(key, row) != null) {
                throw new IllegalArgumentException(file + ":" + lineNumber + " repeats metadata key " + key);
            }
        }
        return rows;
    }
}
