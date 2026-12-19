package Travel_Planner.Travel_Planner.unit.schema.database;

import Travel_Planner.Travel_Planner.config.AuditLogMigrationRunner;
import Travel_Planner.Travel_Planner.config.SystemSettingDataInitializer;
import Travel_Planner.Travel_Planner.config.UserHandleBackfillRunner;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.Activity;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.AnnouncementRead;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.ConversationReadState;
import Travel_Planner.Travel_Planner.model.EmailChangeRequest;
import Travel_Planner.Travel_Planner.model.EmailVerificationToken;
import Travel_Planner.Travel_Planner.model.Favorite;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.ItineraryPlace;
import Travel_Planner.Travel_Planner.model.NotificationActor;
import Travel_Planner.Travel_Planner.model.PasswordResetToken;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.Post;
import Travel_Planner.Travel_Planner.model.SystemSetting;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.UserIdentity;
import Travel_Planner.Travel_Planner.model.UserMessagingSettings;
import Travel_Planner.Travel_Planner.model.UserSession;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.UserHandleService;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class EntityIndexOwnershipContractTest {

    @Test
    @DisplayName("TC-UNIT-DB-07: token session and email change indexes are declared by their entities")
    void tokenSessionAndEmailChangeIndexesAreDeclaredByTheirEntities() {
        assertIndexes(PasswordResetToken.class, Map.of(
                "idx_prt_token_hash", "token_hash",
                "idx_prt_user", "user_id"));
        assertIndexes(EmailVerificationToken.class, Map.of(
                "idx_evt_token_hash", "token_hash",
                "idx_evt_user_type", "user_id, token_type"));
        assertIndexes(UserSession.class, Map.of(
                "idx_us_user_id", "user_id",
                "idx_us_status", "status",
                "idx_us_expires_at", "expires_at"));
        assertIndexes(EmailChangeRequest.class, Map.of(
                "idx_ecr_user_id", "user_id",
                "idx_ecr_new_email", "new_email",
                "idx_ecr_status", "status"));
    }

    private void assertIndexes(Class<?> entityType, Map<String, String> expected) {
        Table table = entityType.getAnnotation(Table.class);
        assertEquals(expected, Arrays.stream(table.indexes())
                .collect(Collectors.toMap(Index::name, Index::columnList)), entityType.getSimpleName());
    }
}

class EntityMappingInventoryContractTest {
    private static final String MODEL_PACKAGE = "Travel_Planner.Travel_Planner.model";

    @Test
    @DisplayName("TC-UNIT-DB-08: all forty one entity tables have explicit unique names and primary keys")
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
    @DisplayName("TC-UNIT-DB-09: string enums and shared composite identifiers remain explicit")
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

class EntityRelationshipAndConstraintContractTest {

    @Test
    @DisplayName("TC-UNIT-DB-10: composite and shared keys remain mapped through embedded ids and maps id")
    void compositeAndSharedKeysRemainMappedThroughEmbeddedIdsAndMapsId() throws Exception {
        assertNotNull(AnnouncementRead.class.getDeclaredField("id").getAnnotation(EmbeddedId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("id").getAnnotation(EmbeddedId.class));
        assertNotNull(UserMessagingSettings.class.getDeclaredField("userId").getAnnotation(jakarta.persistence.Id.class));
        assertNotNull(UserMessagingSettings.class.getDeclaredField("user").getAnnotation(MapsId.class));
        assertNotNull(AnnouncementRead.class.getDeclaredField("announcement").getAnnotation(MapsId.class));
        assertNotNull(AnnouncementRead.class.getDeclaredField("user").getAnnotation(MapsId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("conversation").getAnnotation(MapsId.class));
        assertNotNull(ConversationReadState.class.getDeclaredField("user").getAnnotation(MapsId.class));
    }

    @Test
    @DisplayName("TC-UNIT-DB-11: orm cascade and database cascade metadata remain distinct and explicit")
    void ormCascadeAndDatabaseCascadeMetadataRemainDistinctAndExplicit() throws Exception {
        OneToOne activityObject = Activity.class.getDeclaredField("contentObject").getAnnotation(OneToOne.class);
        assertArrayEquals(new CascadeType[]{CascadeType.PERSIST}, activityObject.cascade());

        OneToOne postObject = Post.class.getDeclaredField("contentObject").getAnnotation(OneToOne.class);
        assertEquals(Set.of(CascadeType.PERSIST, CascadeType.REMOVE), Arrays.stream(postObject.cascade()).collect(Collectors.toSet()));

        OneToMany areaChildren = AdministrativeArea.class.getDeclaredField("children").getAnnotation(OneToMany.class);
        assertArrayEquals(new CascadeType[]{CascadeType.ALL}, areaChildren.cascade());
        OneToMany providerMappings = Place.class.getDeclaredField("providerMappings").getAnnotation(OneToMany.class);
        assertArrayEquals(new CascadeType[]{CascadeType.ALL}, providerMappings.cascade());
        assertTrue(providerMappings.orphanRemoval());

        OnDelete databaseDelete = NotificationActor.class.getDeclaredField("notification").getAnnotation(OnDelete.class);
        assertNotNull(databaseDelete);
        assertEquals(OnDeleteAction.CASCADE, databaseDelete.action());
    }

    @Test
    @DisplayName("TC-UNIT-DB-12: representative unique keys are not accidentally weakened")
    void representativeUniqueKeysAreNotAccidentallyWeakened() throws Exception {
        assertTrue(User.class.getDeclaredField("username").getAnnotation(Column.class).unique());
        assertTrue(User.class.getDeclaredField("email").getAnnotation(Column.class).unique());
        assertTrue(User.class.getDeclaredField("handle").getAnnotation(Column.class).unique());
        assertTrue(Arrays.stream(UserIdentity.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> constraint.name().equals("uk_user_identities_provider_subject")
                        && Arrays.equals(constraint.columnNames(), new String[]{"provider", "provider_subject"})));
        assertTrue(Arrays.stream(Favorite.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> Arrays.equals(constraint.columnNames(), new String[]{"user_id", "itinerary_id"})));
        assertTrue(Arrays.stream(ItineraryPlace.class.getAnnotation(Table.class).uniqueConstraints())
                .anyMatch(constraint -> Arrays.equals(constraint.columnNames(), new String[]{"itinerary_id", "place_id"})));
    }

    @Test
    @DisplayName("TC-UNIT-DB-13: nullable activity place relationship is not changed by normalization")
    void nullableActivityPlaceRelationshipIsNotChangedByNormalization() throws Exception {
        JoinColumn join = Activity.class.getDeclaredField("place").getAnnotation(JoinColumn.class);
        assertEquals("canonical_place_id", join.name());
        assertTrue(join.nullable());
        assertEquals(0, Activity.class.getDeclaredField("place").getAnnotation(ManyToOne.class).cascade().length);
    }
}

class EntitySchemaContractTest {

    @Test
    @DisplayName("TC-UNIT-DB-14: audit log declares the five runner indexes with descending created at")
    void auditLogDeclaresTheFiveRunnerIndexesWithDescendingCreatedAt() {
        Table table = AuditLog.class.getAnnotation(Table.class);
        assertEquals("audit_logs", table.name());
        Map<String, String> indexes = Arrays.stream(table.indexes())
                .collect(Collectors.toMap(Index::name, Index::columnList));

        assertEquals(Map.of(
                "idx_audit_actor_created", "actor_id, created_at DESC",
                "idx_audit_action_created", "action_type, created_at DESC",
                "idx_audit_target_created", "target_type, target_id, created_at DESC",
                "idx_audit_created_at", "created_at DESC",
                "idx_audit_correlation_id", "correlation_id"
        ), indexes);
    }

    @Test
    @DisplayName("TC-UNIT-DB-15: audit enums use runner varchar storage not native mysql enums")
    void auditEnumsUseRunnerVarcharStorageNotNativeMysqlEnums() throws Exception {
        for (String field : new String[]{"actionType", "targetType", "resultStatus"}) {
            assertEquals(SqlTypes.VARCHAR,
                    AuditLog.class.getDeclaredField(field).getAnnotation(JdbcTypeCode.class).value(), field);
        }
    }

    @Test
    @DisplayName("TC-UNIT-DB-16: audit log retains database defaults and java default behavior")
    void auditLogRetainsDatabaseDefaultsAndJavaDefaultBehavior() throws Exception {
        Field status = AuditLog.class.getDeclaredField("resultStatus");
        assertEquals("'SUCCESS'", status.getAnnotation(ColumnDefault.class).value());

        Field createdAt = AuditLog.class.getDeclaredField("createdAt");
        assertEquals("DATETIME DEFAULT CURRENT_TIMESTAMP",
                createdAt.getAnnotation(Column.class).columnDefinition());

        AuditLog log = AuditLog.builder()
                .actionType(Travel_Planner.Travel_Planner.model.enums.AuditActionType.USER_BAN)
                .resultStatus(null)
                .build();
        var callback = AuditLog.class.getDeclaredMethod("onCreate");
        callback.setAccessible(true);
        callback.invoke(log);
        assertEquals(Travel_Planner.Travel_Planner.model.enums.AuditResultStatus.SUCCESS, log.getResultStatus());
        assertNotNull(log.getCreatedAt());
    }

    @Test
    @DisplayName("TC-UNIT-DB-17: admin filter indexes are declared by their entities")
    void adminFilterIndexesAreDeclaredByTheirEntities() {
        assertEquals("role, status, created_at DESC",
                Arrays.stream(User.class.getAnnotation(Table.class).indexes())
                        .filter(index -> index.name().equals("idx_users_admin_filter"))
                        .findFirst().orElseThrow().columnList());
        assertEquals("status, visibility, created_at DESC",
                Arrays.stream(Itinerary.class.getAnnotation(Table.class).indexes())
                        .filter(index -> index.name().equals("idx_itineraries_admin_query"))
                        .findFirst().orElseThrow().columnList());
    }

    @Test
    @DisplayName("TC-UNIT-DB-18: system setting declares runner sql defaults and repairs null value type")
    void systemSettingDeclaresRunnerSqlDefaultsAndRepairsNullValueType() throws Exception {
        assertEquals("system_settings", SystemSetting.class.getAnnotation(Table.class).name());
        Field valueType = SystemSetting.class.getDeclaredField("valueType");
        assertEquals("'STRING'", valueType.getAnnotation(ColumnDefault.class).value());
        Field updatedAt = SystemSetting.class.getDeclaredField("updatedAt");
        assertEquals("DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP",
                updatedAt.getAnnotation(Column.class).columnDefinition());

        SystemSetting setting = SystemSetting.builder().valueType(null).build();
        var callback = SystemSetting.class.getDeclaredMethod("onSave");
        callback.setAccessible(true);
        callback.invoke(setting);
        assertEquals("STRING", setting.getValueType());
        assertNotNull(setting.getUpdatedAt());
    }
}

class JpaRuntimeDdlOwnershipContractTest {

    @Test
    @DisplayName("TC-UNIT-DB-19: all application runner sources are free of schema ddl")
    void allApplicationRunnerSourcesAreFreeOfSchemaDdl() throws Exception {
        Path config = backendPath().resolve("src/main/java/Travel_Planner/Travel_Planner/config");
        var runnerNames = java.util.List.of(
                "AdminUserMigrationRunner.java", "AdminItineraryMigrationRunner.java",
                "AuditLogMigrationRunner.java", "PasswordResetMigrationRunner.java",
                "SessionAndEmailChangeMigrationRunner.java", "UserIdentityMigrationRunner.java",
                "DestinationConsolidationMigrationRunner.java", "EmailVerificationDataJob.java",
                "PlaceAdministrativeAreaMigrationRunner.java",
                "SampleItineraryPlaceMigrationRunner.java", "UserHandleBackfillRunner.java");
        var comments = java.util.regex.Pattern.compile("(?s)/\\*.*?\\*/|//[^\\r\\n]*");
        var ddl = java.util.regex.Pattern.compile(
                "(?is)\\b(?:CREATE\\s+(?:TABLE|INDEX|UNIQUE\\s+INDEX)|ALTER\\s+TABLE|DROP\\s+(?:TABLE|INDEX)|ADD\\s+(?:COLUMN|CONSTRAINT)|DROP\\s+(?:COLUMN|FOREIGN\\s+KEY))\\b");
        for (String name : runnerNames) {
            String source = Files.readString(config.resolve(name));
            String withoutComments = comments.matcher(source).replaceAll("");
            org.junit.jupiter.api.Assertions.assertFalse(ddl.matcher(withoutComments).find(),
                    () -> name + " must not implement schema DDL");
        }
        String administrativeSeeder = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/seeder/AdministrativeAreaSeeder.java"));
        String withoutComments = comments.matcher(administrativeSeeder).replaceAll("");
        org.junit.jupiter.api.Assertions.assertFalse(ddl.matcher(withoutComments).find(),
                "AdministrativeAreaSeeder must not implement schema DDL");
    }

    @Test
    @DisplayName("TC-UNIT-DB-20: configured runner orders are unique")
    void configuredRunnerOrdersAreUnique() throws Exception {
        Path sourceRoot = backendPath().resolve("src/main/java/Travel_Planner/Travel_Planner");
        var orders = new java.util.HashSet<Integer>();
        var pattern = java.util.regex.Pattern.compile("@Order\\((\\d+)\\)");
        try (var files = Files.walk(sourceRoot)) {
            for (Path source : files.filter(path -> path.getFileName().toString().endsWith(".java")).toList()) {
                var matcher = pattern.matcher(Files.readString(source));
                if (matcher.find()) {
                    org.junit.jupiter.api.Assertions.assertTrue(orders.add(Integer.parseInt(matcher.group(1))),
                            () -> "Duplicate startup order in " + source.getFileName());
                }
            }
        }
    }

    @Test
    @DisplayName("TC-UNIT-DB-21: no schema ordering post processor remains")
    void noSchemaOrderingPostProcessorRemains() {
        Path source = backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/AuditSchemaDependsOnPostProcessor.java");
        assertFalse(Files.exists(source), "Schema ordering post-processor must be retired");
    }

    @Test
    @DisplayName("TC-UNIT-DB-22: former pre entity manager factory callbacks are removed")
    void formerPreEntityManagerFactoryCallbacksAreRemoved() {
        assertFalse(InitializingBean.class.isAssignableFrom(AuditLogMigrationRunner.class));
        assertFalse(InitializingBean.class.isAssignableFrom(SystemSettingDataInitializer.class));
    }

    @Test
    @DisplayName("TC-UNIT-DB-23: email verification does not infer verified state from missing token")
    void emailVerificationDoesNotInferVerifiedStateFromMissingToken() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/EmailVerificationDataJob.java"));
        assertFalse(source.contains("SET u.email_verified = TRUE"));
        assertFalse(source.contains("UPDATE users SET email_verified = TRUE WHERE email_verified IS NULL"));
    }

    @Test
    @DisplayName("TC-UNIT-DB-24: area catalog sync does not delete records missing from the source feed")
    void areaCatalogSyncDoesNotDeleteRecordsMissingFromTheSourceFeed() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/seeder/AdministrativeAreaSeeder.java"));
        assertFalse(source.contains("DELETE FROM administrative_areas"));
    }

    @Test
    @DisplayName("TC-UNIT-DB-25: system setting defaults use data only insert if absent")
    void systemSettingDefaultsUseDataOnlyInsertIfAbsent() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/SystemSettingDataInitializer.java"));
        assertFalse(source.contains("CREATE TABLE"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("INSERT IGNORE INTO system_settings"));
    }

    @Test
    @DisplayName("TC-UNIT-DB-26: user handle backfill is opt in and contains no schema ddl")
    void userHandleBackfillIsOptInAndContainsNoSchemaDdl() throws Exception {
        UserRepository repository = org.mockito.Mockito.mock(UserRepository.class);
        UserHandleService service = org.mockito.Mockito.mock(UserHandleService.class);
        UserHandleBackfillRunner runner = new UserHandleBackfillRunner(repository, service);
        runner.run(null);
        org.mockito.Mockito.verifyNoInteractions(repository, service);

        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/UserHandleBackfillRunner.java"));
        assertFalse(source.contains("ALTER TABLE"));
    }

    @Test
    @DisplayName("TC-UNIT-DB-27: sample place backfill filters soft deleted rows and handles unique pair races")
    void samplePlaceBackfillFiltersSoftDeletedRowsAndHandlesUniquePairRaces() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/SampleItineraryPlaceMigrationRunner.java"));
        assertFalse(source.contains("INSERT INTO itinerary_places"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("INSERT IGNORE INTO itinerary_places"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("a.deleted_at IS NULL"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("d.deleted_at IS NULL"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("i.deleted_at IS NULL"));
    }

    private Path backendPath() {
        Path cwd = Path.of(System.getProperty("user.dir"));
        if (Files.exists(cwd.resolve("Travel_Planner/backend/pom.xml"))) {
            return cwd.resolve("Travel_Planner/backend");
        }
        return cwd;
    }
}
