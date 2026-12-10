package Travel_Planner.Travel_Planner.unit.database;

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
import java.util.Map;
import java.util.Arrays;
import java.util.stream.Collectors;
import Travel_Planner.Travel_Planner.model.*;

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

        var enumFields = entityTypes.stream().flatMap(type -> Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.getType().isEnum()).toList();
        assertFalse(enumFields.isEmpty());
        for (var field : enumFields) {
            assertNotNull(field.getAnnotation(Enumerated.class), field.toString());
            assertEquals(EnumType.STRING, field.getAnnotation(Enumerated.class).value(), field.toString());
        }

        // These memberships identify current business keys, rather than pinning historical totals.
        Map<String, String> sharedKeys = Map.of(
                "ConversationReadState.conversation", "conversationId",
                "ConversationReadState.user", "userId",
                "AnnouncementRead.announcement", "announcementId",
                "AnnouncementRead.user", "userId",
                "NotificationActor.notification", "notificationId",
                "NotificationActor.actor", "actorUserId",
                "UserMessagingSettings.user", "");
        var actualSharedKeys = entityTypes.stream().flatMap(type -> Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(MapsId.class))
                .collect(Collectors.toMap(field -> field.getDeclaringClass().getSimpleName() + "." + field.getName(),
                        field -> field.getAnnotation(MapsId.class).value()));
        assertEquals(sharedKeys, actualSharedKeys);
        Map<Class<?>, Class<?>> compositeKeys = Map.of(
                ConversationReadState.class, ConversationReadStateId.class,
                AnnouncementRead.class, AnnouncementRead.Id.class,
                NotificationActor.class, NotificationActor.Id.class);
        var actualCompositeKeys = entityTypes.stream().flatMap(type -> Arrays.stream(type.getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(EmbeddedId.class))
                .collect(Collectors.toMap(java.lang.reflect.Field::getDeclaringClass, java.lang.reflect.Field::getType));
        assertEquals(compositeKeys, actualCompositeKeys);
        for (var key : sharedKeys.entrySet()) {
            String[] path = key.getKey().split("\\.");
            Class<?> owner = load(MODEL_PACKAGE + "." + path[0]);
            var association = owner.getDeclaredField(path[1]);
            assertTrue(association.getType().isAnnotationPresent(Entity.class));
            if (!key.getValue().isEmpty()) {
                var idType = compositeKeys.get(owner);
                assertNotNull(idType, owner.getName());
                assertNotNull(idType.getDeclaredField(key.getValue()));
            }
        }
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new AssertionError("Scanned Entity class could not be loaded: " + className, exception);
        }
    }
}
