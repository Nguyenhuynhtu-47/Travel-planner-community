package Travel_Planner.Travel_Planner.unit.database;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.PropertiesPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SchemaModeConfigurationTest {

    @Test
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
