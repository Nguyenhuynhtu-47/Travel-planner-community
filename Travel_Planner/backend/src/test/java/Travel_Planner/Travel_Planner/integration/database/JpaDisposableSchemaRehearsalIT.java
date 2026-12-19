package Travel_Planner.Travel_Planner.integration.database;

import Travel_Planner.Travel_Planner.TravelPlannerApplication;
import Travel_Planner.Travel_Planner.support.database.SchemaMetadataTsvWriter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Explicitly invoked only. Never use the application's datasource or config imports.
 * The Docker container identity, port and tmpfs must additionally be checked by the operator.
 */
@org.junit.jupiter.api.Tag("mysql-integration")
@EnabledIfEnvironmentVariable(named = "JPA_DISPOSABLE_REHEARSAL", matches = "true")
public class JpaDisposableSchemaRehearsalIT {
    private String database;

    @Test
    @DisplayName("TC-INT-DB-01: create then validate does not change disposable metadata")
    void createThenValidateDoesNotChangeDisposableMetadata() throws Exception {
        String runId = require("TP_TEST_RUN_ID");
        assertTrue(runId.matches("[a-z0-9]{12}"));
        database = "tp_it_" + runId + "_rehearsal";
        String url = require("JPA_DISPOSABLE_JDBC_URL");
        String username = require("JPA_DISPOSABLE_USERNAME");
        String password = require("JPA_DISPOSABLE_PASSWORD");
        String containerId = require("JPA_DISPOSABLE_CONTAINER_ID");
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/" + database + "\\?.*"),
                "Only the generated loopback disposable database is accepted");
        assertEquals("tp_" + runId, username);
        assertTrue(containerId.matches("[0-9a-f]{64}"));

        try (Connection conn = DriverManager.getConnection(url, username, password)) {
            try (var statement = conn.createStatement();
                 ResultSet identity = statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version")) {
                assertTrue(identity.next());
                assertEquals(database, identity.getString(1));
                assertTrue(identity.getString(2).startsWith(username + "@"));
                assertEquals(containerId.substring(0, 12), identity.getString(3));
                assertTrue(identity.getString(4).startsWith("8.0.36"));
            }
            assertEquals(0, tableNames(conn).size(), "Destructive create requires an empty schema");
        }

        boot(url, username, password, "create");
        List<String> afterCreate;
        Path createExport = referenceMetadataPath().resolve("entity-create");
        Path validateExport = referenceMetadataPath().resolve("after-validate");
        try (Connection conn = DriverManager.getConnection(url, username, password)) {
            assertEquals(41, tableNames(conn).size(), "Every mapped Entity should have a table");
            afterCreate = metadata(conn);
            exportReferenceMetadata(conn, createExport);
        }
        boot(url, username, password, "validate");
        try (Connection conn = DriverManager.getConnection(url, username, password)) {
            assertEquals(afterCreate, metadata(conn), "Validation must not alter columns, keys or indexes");
            exportReferenceMetadata(conn, validateExport);
        }
        assertTrue(Travel_Planner.Travel_Planner.schema.SchemaMetadataComparator
                        .compare(createExport, validateExport).isEmpty(),
                "Extended information_schema TSVs must compare identically across create/validate");

        bootFullApplication(url, username, password);
        List<String> afterFirstFullStartup;
        try (Connection conn = DriverManager.getConnection(url, username, password)) {
            afterFirstFullStartup = metadata(conn);
        }
        bootFullApplication(url, username, password);
        try (Connection conn = DriverManager.getConnection(url, username, password)) {
            assertEquals(afterFirstFullStartup, metadata(conn),
                    "A second full application startup must not mutate schema metadata");
            try (var statement = conn.createStatement()) {
                statement.execute("ALTER TABLE audit_logs DROP COLUMN reason");
            }
            assertNotEquals(afterFirstFullStartup, metadata(conn), "The synthetic defect must be visible in metadata");
        }
        assertThrows(RuntimeException.class, () -> boot(url, username, password, "validate"),
                "Hibernate validate must reject a missing mapped column on this disposable only");
    }

    private void boot(String url, String username, String password, String mode) {
        try (var context = new SpringApplicationBuilder(DisposableJpaConfiguration.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.location=optional:classpath:/jpa-only-rehearsal-no-defaults.properties",
                        "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + username,
                        "--spring.datasource.password=" + password,
                        "--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                        "--spring.jpa.hibernate.ddl-auto=" + mode,
                        "--spring.data.jpa.repositories.enabled=false",
                        "--spring.main.banner-mode=off")) {
            assertNotNull(context.getBean(jakarta.persistence.EntityManagerFactory.class));
        }
    }

    private void bootFullApplication(String url, String username, String password) {
        try (var context = new SpringApplicationBuilder(TravelPlannerApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.location=optional:classpath:/jpa-only-rehearsal-no-defaults.properties",
                        "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + username,
                        "--spring.datasource.password=" + password,
                        "--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                        "--spring.jpa.hibernate.ddl-auto=validate",
                        "--spring.jpa.show-sql=false",
                        "--app.seed.enabled=false",
                        "--app.user-handle.backfill.enabled=false",
                        "--app.email-verification.token-version-backfill.enabled=false",
                        "--app.destination-canonical-place.backfill.enabled=false",
                        "--app.sample-itinerary-place.backfill.enabled=false",
                        "--app.place-administrative-areas.linking.enabled=false",
                        "--spring.main.banner-mode=off")) {
            assertNotNull(context.getBean(jakarta.persistence.EntityManagerFactory.class));
        }
    }

    private List<String> tableNames(Connection conn) throws Exception {
        var names = new TreeSet<String>();
        try (ResultSet tables = conn.getMetaData().getTables(database, null, "%", new String[]{"TABLE"})) {
            while (tables.next()) names.add(tables.getString("TABLE_NAME"));
        }
        return List.copyOf(names);
    }

    private List<String> metadata(Connection conn) throws Exception {
        DatabaseMetaData md = conn.getMetaData();
        var rows = new ArrayList<String>();
        for (String table : tableNames(conn)) {
            rows.add("TABLE " + table);
            try (ResultSet cols = md.getColumns(database, null, table, "%")) {
                while (cols.next()) rows.add("COLUMN " + table + " " + cols.getString("COLUMN_NAME")
                        + " " + cols.getString("TYPE_NAME") + " " + cols.getInt("COLUMN_SIZE")
                        + " " + cols.getInt("DECIMAL_DIGITS") + " " + cols.getInt("NULLABLE")
                        + " " + cols.getString("COLUMN_DEF") + " " + cols.getString("IS_AUTOINCREMENT"));
            }
            try (ResultSet pk = md.getPrimaryKeys(database, null, table)) {
                while (pk.next()) rows.add("PK " + table + " " + pk.getString("PK_NAME")
                        + " " + pk.getShort("KEY_SEQ") + " " + pk.getString("COLUMN_NAME"));
            }
            try (ResultSet indexes = md.getIndexInfo(database, null, table, false, false)) {
                while (indexes.next()) {
                    if (indexes.getString("INDEX_NAME") != null) rows.add("INDEX " + table + " "
                            + indexes.getString("INDEX_NAME") + " " + indexes.getShort("ORDINAL_POSITION")
                            + " " + indexes.getString("COLUMN_NAME") + " " + indexes.getString("ASC_OR_DESC")
                            + " " + indexes.getBoolean("NON_UNIQUE"));
                }
            }
            try (ResultSet fks = md.getImportedKeys(database, null, table)) {
                while (fks.next()) rows.add("FK " + table + " " + fks.getString("FK_NAME")
                        + " " + fks.getShort("KEY_SEQ") + " " + fks.getString("FKCOLUMN_NAME")
                        + " " + fks.getString("PKTABLE_NAME") + " " + fks.getString("PKCOLUMN_NAME")
                        + " " + fks.getShort("UPDATE_RULE") + " " + fks.getShort("DELETE_RULE"));
            }
        }
        rows.sort(String::compareTo);
        return rows;
    }

    private Path referenceMetadataPath() {
        Path directory = backendPath().resolve("target/disposable-test-runs")
                .resolve(require("TP_TEST_RUN_ID")).resolve("reference-metadata").normalize();
        assertTrue(directory.startsWith(backendPath().resolve("target/disposable-test-runs").normalize()),
                "Disposable metadata exports must remain under the backend target directory");
        return directory;
    }

    private void exportReferenceMetadata(Connection conn, Path directory) throws Exception {
        Files.createDirectories(directory);
        exportQuery(conn, """
                SELECT t.TABLE_NAME, t.ENGINE, t.TABLE_COLLATION,
                       s.DEFAULT_CHARACTER_SET_NAME, s.DEFAULT_COLLATION_NAME
                FROM information_schema.TABLES t
                JOIN information_schema.SCHEMATA s ON s.SCHEMA_NAME = t.TABLE_SCHEMA
                WHERE t.TABLE_SCHEMA = DATABASE() AND t.TABLE_TYPE = 'BASE TABLE'
                ORDER BY t.TABLE_NAME
                """, directory.resolve("tables.tsv"));
        exportQuery(conn, """
                SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE,
                       COALESCE(COLUMN_DEFAULT, '<NULL>'), EXTRA,
                       COALESCE(CHARACTER_SET_NAME, '<NULL>'), COALESCE(COLLATION_NAME, '<NULL>'),
                       COALESCE(CAST(CHARACTER_MAXIMUM_LENGTH AS CHAR), '<NULL>'),
                       COALESCE(CAST(NUMERIC_PRECISION AS CHAR), '<NULL>'),
                       COALESCE(CAST(NUMERIC_SCALE AS CHAR), '<NULL>'),
                       COALESCE(CAST(DATETIME_PRECISION AS CHAR), '<NULL>'),
                       COALESCE(GENERATION_EXPRESSION, '<NULL>')
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                ORDER BY TABLE_NAME, ORDINAL_POSITION
                """, directory.resolve("columns.tsv"));
        exportQuery(conn, """
                SELECT TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX, COALESCE(COLUMN_NAME, '<NULL>'),
                       COALESCE(COLLATION, '<NULL>'), NON_UNIQUE,
                       COALESCE(CAST(SUB_PART AS CHAR), '<NULL>'), INDEX_TYPE,
                       COALESCE(EXPRESSION, '<NULL>')
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE()
                ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX
                """, directory.resolve("indexes.tsv"));
        exportQuery(conn, """
                SELECT k.TABLE_NAME, k.CONSTRAINT_NAME, k.ORDINAL_POSITION, k.COLUMN_NAME,
                       k.REFERENCED_TABLE_NAME, k.REFERENCED_COLUMN_NAME,
                       r.UPDATE_RULE, r.DELETE_RULE
                FROM information_schema.KEY_COLUMN_USAGE k
                JOIN information_schema.REFERENTIAL_CONSTRAINTS r
                  ON r.CONSTRAINT_SCHEMA = k.CONSTRAINT_SCHEMA
                 AND r.TABLE_NAME = k.TABLE_NAME
                 AND r.CONSTRAINT_NAME = k.CONSTRAINT_NAME
                WHERE k.CONSTRAINT_SCHEMA = DATABASE() AND k.REFERENCED_TABLE_NAME IS NOT NULL
                ORDER BY k.TABLE_NAME, k.CONSTRAINT_NAME, k.ORDINAL_POSITION
                """, directory.resolve("fks.tsv"));
    }

    private void exportQuery(Connection conn, String sql, Path target) throws Exception {
        var rows = new ArrayList<String>();
        try (var statement = conn.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            int columns = result.getMetaData().getColumnCount();
            while (result.next()) {
                var values = new ArrayList<String>(columns);
                for (int column = 1; column <= columns; column++) {
                    String value = result.getString(column);
                    values.add(value);
                }
                rows.add(SchemaMetadataTsvWriter.encodeRow(values));
            }
        }
        Files.write(target, rows, StandardCharsets.UTF_8);
    }

    private Path backendPath() {
        Path cwd = Path.of(System.getProperty("user.dir"));
        if (Files.exists(cwd.resolve("Travel_Planner/backend/pom.xml"))) {
            return cwd.resolve("Travel_Planner/backend");
        }
        return cwd;
    }

    private String require(String name) {
        String value = System.getenv(name);
        assertNotNull(value, name + " must be provided explicitly; never fall back to application.properties");
        assertFalse(value.isBlank(), name + " cannot be blank");
        return value;
    }

    @TestConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackages = "Travel_Planner.Travel_Planner.model")
    public static class DisposableJpaConfiguration {
    }
}
