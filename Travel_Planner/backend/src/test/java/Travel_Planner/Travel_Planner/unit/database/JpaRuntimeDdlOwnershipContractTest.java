package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.config.AuditLogMigrationRunner;
import Travel_Planner.Travel_Planner.config.SystemSettingDataInitializer;
import Travel_Planner.Travel_Planner.config.UserHandleBackfillRunner;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.UserHandleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;

class JpaRuntimeDdlOwnershipContractTest {

    @Test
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
    void noSchemaOrderingPostProcessorRemains() {
        Path source = backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/AuditSchemaDependsOnPostProcessor.java");
        assertFalse(Files.exists(source), "Schema ordering post-processor must be retired");
    }

    @Test
    void formerPreEntityManagerFactoryCallbacksAreRemoved() {
        assertFalse(InitializingBean.class.isAssignableFrom(AuditLogMigrationRunner.class));
        assertFalse(InitializingBean.class.isAssignableFrom(SystemSettingDataInitializer.class));
    }

    @Test
    void emailVerificationDoesNotInferVerifiedStateFromMissingToken() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/EmailVerificationDataJob.java"));
        assertFalse(source.contains("SET u.email_verified = TRUE"));
        assertFalse(source.contains("UPDATE users SET email_verified = TRUE WHERE email_verified IS NULL"));
    }

    @Test
    void areaCatalogSyncDoesNotDeleteRecordsMissingFromTheSourceFeed() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/seeder/AdministrativeAreaSeeder.java"));
        assertFalse(source.contains("DELETE FROM administrative_areas"));
    }

    @Test
    void systemSettingDefaultsUseDataOnlyInsertIfAbsent() throws Exception {
        String source = Files.readString(backendPath().resolve(
                "src/main/java/Travel_Planner/Travel_Planner/config/SystemSettingDataInitializer.java"));
        assertFalse(source.contains("CREATE TABLE"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("INSERT IGNORE INTO system_settings"));
    }

    @Test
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
