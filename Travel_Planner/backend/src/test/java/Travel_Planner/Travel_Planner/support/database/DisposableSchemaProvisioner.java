package Travel_Planner.Travel_Planner.support.database;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** One-shot CLI entry point. Creates JPA schema only after live disposable identity and emptiness checks. */
public final class DisposableSchemaProvisioner {
    private DisposableSchemaProvisioner() { }

    public static void main(String[] args) throws Exception {
        String url = required("DB_TEST_URL");
        String database = required("DB_TEST_DATABASE");
        String username = required("DB_TEST_USERNAME");
        String password = required("DB_TEST_PASSWORD");
        String runId = required("TP_TEST_RUN_ID");
        String expectedHostname = required("TP_TEST_MYSQL_HOSTNAME");
        if (!runId.matches("[a-z0-9]{12}") || !database.equals("tp_it_" + runId + "_main")
                || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/" + database + "(?:\\?.*)?")) {
            throw new IllegalStateException("Refusing schema creation: target is not the generated per-run loopback schema");
        }
        verifyIdentity(url, database, username, password, expectedHostname, true);

        try (var context = new SpringApplicationBuilder(DisposableJpaConfiguration.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.location=optional:classpath:/jpa-only-rehearsal-no-defaults.properties",
                        "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + username,
                        "--spring.datasource.password=" + password,
                        "--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                        "--spring.jpa.hibernate.ddl-auto=create",
                        "--spring.data.jpa.repositories.enabled=false",
                        "--spring.main.banner-mode=off")) {
            if (context.getBean(jakarta.persistence.EntityManagerFactory.class) == null) {
                throw new IllegalStateException("JPA create did not initialize an EntityManagerFactory");
            }
        }
        verifyIdentity(url, database, username, password, expectedHostname, false);
    }

    private static void verifyIdentity(String url, String database, String username, String password,
            String expectedHostname, boolean requireEmpty) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            if (!url.equals(connection.getMetaData().getURL())) {
                throw new IllegalStateException("Refusing schema creation: JDBC metadata URL mismatch");
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version")) {
                if (!rs.next() || !database.equals(rs.getString(1))
                        || !rs.getString(2).startsWith(username + "@")
                        || !expectedHostname.equals(rs.getString(3))
                        || !rs.getString(4).startsWith("8.0.36")) {
                    throw new IllegalStateException("Refusing schema creation: live MySQL identity mismatch");
                }
            }
            if (requireEmpty) {
                try (Statement statement = connection.createStatement();
                     ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
                    if (!rs.next() || rs.getLong(1) != 0) {
                        throw new IllegalStateException("Refusing Hibernate create: generated schema must be empty");
                    }
                }
            } else {
                try (Statement statement = connection.createStatement();
                     ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'")) {
                    if (!rs.next() || rs.getLong(1) != 41) {
                        throw new IllegalStateException("JPA provisioner did not produce the complete 41-table schema");
                    }
                }
            }
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required disposable attestation is absent: " + name);
        return value;
    }

    @TestConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackages = "Travel_Planner.Travel_Planner.model")
    public static class DisposableJpaConfiguration { }
}
