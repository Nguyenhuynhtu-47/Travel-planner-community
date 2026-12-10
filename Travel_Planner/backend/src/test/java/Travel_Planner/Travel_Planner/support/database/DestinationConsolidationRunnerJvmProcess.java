package Travel_Planner.Travel_Planner.support.database;

import Travel_Planner.Travel_Planner.config.DestinationConsolidationMigrationRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;

/** Child-JVM entry point for proving MySQL named-lock behavior across processes. */
public final class DestinationConsolidationRunnerJvmProcess {
    private DestinationConsolidationRunnerJvmProcess() { }

    public static void main(String[] args) {
        int exitCode = 0;
        try {
            if (args.length != 2) throw new IllegalArgumentException("Expected mode and coordination directory");
            String mode = args[0];
            Path coordination = Path.of(args[1]);
            String runId = require("TP_TEST_RUN_ID");
            String database = require("DESTINATION_BACKFILL_TEST_DATABASE");
            String url = require("DESTINATION_BACKFILL_TEST_URL");
            String username = require("DESTINATION_BACKFILL_TEST_USERNAME");
            String password = require("DESTINATION_BACKFILL_TEST_PASSWORD");
            String containerId = require("JPA_DISPOSABLE_CONTAINER_ID");
            if (!runId.matches("[a-z0-9]{12}") || !database.equals("tp_it_" + runId + "_backfill")
                    || !username.equals("tp_" + runId)
                    || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/" + database + "\\?.*")) {
                throw new IllegalStateException("Child JVM target is not the generated disposable rehearsal schema");
            }
            DataSource dataSource = new DriverManagerDataSource(url, username, password);
            verifyIdentity(dataSource, database, username, containerId);
            DestinationConsolidationMigrationRunner runner = new CoordinatedRunner(dataSource, mode, coordination);
            runner.setBackfillEnabled(true);
            runner.migrateDestinationConsolidation();
            System.out.println("BACKFILL_DONE");
        } catch (Throwable failure) {
            System.out.println("BACKFILL_FAILED " + failure.getClass().getSimpleName());
            exitCode = 2;
        }
        System.out.flush();
        if (exitCode != 0) System.exit(exitCode);
    }

    private static void verifyIdentity(DataSource dataSource, String database, String username, String containerId)
            throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version")) {
            if (!result.next() || !database.equals(result.getString(1))
                    || !result.getString(2).startsWith(username + "@")
                    || !containerId.substring(0, 12).equals(result.getString(3))
                    || !result.getString(4).matches("^8\\.0\\.36(?:$|[-+].*)")) {
                throw new IllegalStateException("Child JVM database identity verification failed");
            }
        }
    }

    private static String require(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " is required");
        return value;
    }

    private static final class CoordinatedRunner extends DestinationConsolidationMigrationRunner {
        private final String mode;
        private final Path coordination;

        private CoordinatedRunner(DataSource dataSource, String mode, Path coordination) {
            super(dataSource);
            this.mode = mode;
            this.coordination = coordination;
        }

        @Override
        protected void beforeLockAttempt(Connection connection) throws Exception {
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT CONNECTION_ID()")) {
                if (!result.next()) throw new IllegalStateException("Unable to identify runner MySQL session");
                System.out.println("LOCK_ATTEMPT " + result.getLong(1));
                System.out.flush();
            }
        }

        @Override
        protected void afterLockAcquired() throws Exception {
            if (!mode.equals("WAIT")) return;
            System.out.println("LOCK_ACQUIRED");
            System.out.flush();
            Path release = coordination.resolve("release.lock-holder");
            long deadline = System.nanoTime() + Duration.ofSeconds(25).toNanos();
            while (!Files.exists(release) && System.nanoTime() < deadline) Thread.sleep(20);
            if (!Files.exists(release)) throw new IllegalStateException("Timed out waiting for test coordinator");
        }

        @Override
        protected void beforeBackfillCommit() {
            if (mode.equals("FAIL_AFTER_UPDATE")) throw new IllegalStateException("Injected disposable-only failure");
        }
    }
}
