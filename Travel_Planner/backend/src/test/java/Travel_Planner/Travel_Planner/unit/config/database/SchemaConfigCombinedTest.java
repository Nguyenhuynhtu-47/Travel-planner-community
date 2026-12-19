package Travel_Planner.Travel_Planner.unit.config.database;

import Travel_Planner.Travel_Planner.config.JpaSchemaModeGuard;
import Travel_Planner.Travel_Planner.integration.database.JpaDisposableSchemaRehearsalIT;
import Travel_Planner.Travel_Planner.support.database.DisposableSchemaProvisioner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class JpaSchemaModeGuardTest {
    @Test
    @DisplayName("TC-UNIT-DB-01: ordinary application defaults to validate and bootstrap requires explicit opt in")
    void ordinaryApplicationDefaultsToValidateAndBootstrapRequiresExplicitOptIn() {
        assertDoesNotThrow(() -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")));
        assertDoesNotThrow(() -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "update")
                .withProperty("app.database.bootstrap-enabled", "true")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner?createDatabaseIfNotExist=true")));
        for (String unsafe : new String[]{"create", "create-drop", "drop", "none"}) {
            assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                    .withProperty("spring.jpa.hibernate.ddl-auto", unsafe)
                    .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")));
        }
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "update")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")));
    }

    @Test
    @DisplayName("TC-UNIT-DB-02: datasource must be explicit and implicit creation requires bootstrap mode")
    void datasourceMustBeExplicitAndImplicitCreationRequiresBootstrapMode() {
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/example?createDatabaseIfNotExist=true")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.hikari.jdbc-url", "jdbc:mysql://127.0.0.1:3306/example?createDatabaseIfNotExist=true")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "update")
                .withProperty("app.database.bootstrap-enabled", "true")
                .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/example")));
    }

    @Test
    @DisplayName("TC-UNIT-DB-03: alternate hibernate ddl override cannot bypass validate")
    void alternateHibernateDdlOverrideCannotBypassValidate() {
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")
                .withProperty("spring.jpa.properties.hibernate.hbm2ddl.auto", "create")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")
                .withProperty("spring.jpa.properties.jakarta.persistence.schema-generation.database.action", "drop-and-create")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")
                .withProperty("spring.jpa.properties.javax.persistence.schema-generation.database.action", "create")));
        assertThrows(IllegalStateException.class, () -> check(new MockEnvironment()
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/travel_planner")
                .withProperty("spring.jpa.generate-ddl", "true")));
    }

    private void check(MockEnvironment environment) {
        JpaSchemaModeGuard guard = new JpaSchemaModeGuard();
        guard.setEnvironment(environment);
        guard.postProcessBeanFactory(new DefaultListableBeanFactory());
    }
}

class SchemaModeConfigurationTest {

    @Test
    @DisplayName("TC-UNIT-DB-04: ordinary profiles validate rather than update or create schema")
    void ordinaryProfilesValidateRatherThanUpdateOrCreateSchema() throws IOException {
        for (String location : new String[]{
                "src/main/resources/application.properties",
                "src/main/resources/application-prod.properties",
                "src/test/resources/application.properties"}) {
            Path file = modulePath(location);
            Properties properties = new Properties();
            try (var reader = Files.newBufferedReader(file)) {
                properties.load(reader);
            }
            if (location.equals("src/main/resources/application.properties")) {
                var environment = new StandardEnvironment();
                environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                environment.getPropertySources().addFirst(new PropertiesPropertySource("application", properties));
                assertEquals("${DB_SCHEMA_MODE:validate}", properties.getProperty("spring.jpa.hibernate.ddl-auto"));
                assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
            } else {
                assertEquals("validate", properties.getProperty("spring.jpa.hibernate.ddl-auto"), location);
            }
            String datasourceUrl = properties.getProperty("spring.datasource.url", "");
            assertFalse(datasourceUrl.contains("createDatabaseIfNotExist=true"), location);
            if (location.equals("src/main/resources/application.properties")) {
                assertEquals("${DB_URL}", datasourceUrl,
                        "Ordinary startup must require an explicit datasource URL instead of localhost fallback");
                assertEquals("${DB_USERNAME}", properties.getProperty("spring.datasource.username"));
                assertEquals("${DB_PASSWORD}", properties.getProperty("spring.datasource.password"));
            }
            if (location.startsWith("src/test/")) {
                assertEquals("${DB_TEST_URL}", datasourceUrl,
                        "Database-backed tests must require an explicitly supplied disposable URL");
                assertFalse(properties.containsKey("spring.config.import"),
                        "Tests must not load .env or inherit project datasource credentials");
            }
        }
    }

    private Path modulePath(String location) {
        Path cwd = Path.of(System.getProperty("user.dir"));
        if (Files.exists(cwd.resolve("Travel_Planner/backend/pom.xml"))) {
            return cwd.resolve("Travel_Planner/backend").resolve(location);
        }
        return cwd.resolve(location);
    }
}

class SpringBootConfigurationDiscoveryTest {
    @Test
    @DisplayName("TC-UNIT-DB-05: disposable cli configuration must not be discovered as application configuration")
    void disposableCliConfigurationMustNotBeDiscoveredAsApplicationConfiguration() {
        assertFalse(DisposableSchemaProvisioner.DisposableJpaConfiguration.class
                .isAnnotationPresent(SpringBootConfiguration.class));
    }

    @Test
    @DisplayName("TC-UNIT-DB-06: rehearsal helper configuration must not be discovered as application configuration")
    void rehearsalHelperConfigurationMustNotBeDiscoveredAsApplicationConfiguration() {
        assertFalse(JpaDisposableSchemaRehearsalIT.DisposableJpaConfiguration.class
                .isAnnotationPresent(SpringBootConfiguration.class));
    }
}
