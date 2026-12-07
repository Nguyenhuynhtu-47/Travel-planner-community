package Travel_Planner.Travel_Planner;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.junit.jupiter.api.Test;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EntityMappingInventoryContractTest {
    private static final String MODEL_PACKAGE = "Travel_Planner.Travel_Planner.model";

    @Test
    void allFortyOneEntityTablesHaveExplicitUniqueNamesAndPrimaryKeys() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));

        var entityTypes = scanner.findCandidateComponents(MODEL_PACKAGE).stream()
                .map(candidate -> load(candidate.getBeanClassName()))
                .toList();

        assertEquals(41, entityTypes.size(), "The audited JPA model contains 41 Entities");
        Set<String> tableNames = new HashSet<>();
        for (Class<?> entityType : entityTypes) {
            Table table = entityType.getAnnotation(Table.class);
            assertNotNull(table, entityType.getName());
            assertFalse(table.name().isBlank(), entityType.getName() + " must pin its table name");
            assertTrue(tableNames.add(table.name()), "Duplicate table mapping: " + table.name());
            long identifiers = java.util.Arrays.stream(entityType.getDeclaredFields())
                    .filter(field -> field.isAnnotationPresent(Id.class)
                            || field.isAnnotationPresent(EmbeddedId.class))
                    .count();
            assertEquals(1, identifiers, entityType.getName() + " must declare one identifier mapping");
        }
    }

    @Test
    void stringEnumsAndSharedCompositeIdentifiersRemainExplicit() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        var entityTypes = scanner.findCandidateComponents(MODEL_PACKAGE).stream()
                .map(candidate -> load(candidate.getBeanClassName()))
                .toList();

        long enumFields = entityTypes.stream().flatMap(type -> java.util.Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(Enumerated.class))
                .peek(field -> assertEquals(EnumType.STRING, field.getAnnotation(Enumerated.class).value(),
                        field.toString()))
                .count();
        long mapsIdFields = entityTypes.stream().flatMap(type -> java.util.Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(MapsId.class))
                .count();
        long embeddedIds = entityTypes.stream().flatMap(type -> java.util.Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(EmbeddedId.class))
                .count();

        assertEquals(30, enumFields, "All audited enum mappings remain explicitly STRING");
        assertEquals(5, mapsIdFields, "Shared-key associations must continue to use @MapsId");
        assertEquals(2, embeddedIds, "Both composite key entities must retain @EmbeddedId");
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new AssertionError("Scanned Entity class could not be loaded: " + className, exception);
        }
    }
}
