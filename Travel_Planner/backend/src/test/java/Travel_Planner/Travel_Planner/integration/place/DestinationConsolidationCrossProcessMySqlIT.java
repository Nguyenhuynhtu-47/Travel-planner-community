package Travel_Planner.Travel_Planner.integration.place;

import Travel_Planner.Travel_Planner.support.database.DestinationConsolidationRunnerJvmProcess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Real independent JVMs and real MySQL sessions; all writes are confined to the disposable rehearsal schema. */
@Tag("mysql-integration")
@EnabledIfEnvironmentVariable(named = "JPA_DISPOSABLE_REHEARSAL", matches = "true")
class DestinationConsolidationCrossProcessMySqlIT {
    private String database;
    private String url;
    private String username;
    private String password;
    private String containerId;
    private Path coordination;
    private final java.util.List<Process> childProcesses = new java.util.concurrent.CopyOnWriteArrayList<>();

    @BeforeEach
    void prepareDisposableFixture() throws Exception {
        String runId = require("TP_TEST_RUN_ID");
        assertTrue(runId.matches("[a-z0-9]{12}"));
        database = require("DESTINATION_BACKFILL_TEST_DATABASE");
        assertEquals("tp_it_" + runId + "_backfill", database);
        url = require("DESTINATION_BACKFILL_TEST_URL");
        username = require("DESTINATION_BACKFILL_TEST_USERNAME");
        password = require("DESTINATION_BACKFILL_TEST_PASSWORD");
        containerId = require("JPA_DISPOSABLE_CONTAINER_ID");
        assertEquals("tp_" + runId, username);
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/" + database + "\\?.*"));
        assertTrue(containerId.matches("[0-9a-f]{64}"));

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            verifyIdentity(connection);
            int tableCount;
            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
                assertTrue(rs.next());
                tableCount = rs.getInt(1);
            }
            if (tableCount == 0) {
                statement.execute("CREATE TABLE places (place_id BIGINT PRIMARY KEY) ENGINE=InnoDB");
                statement.execute("CREATE TABLE destinations (destination_id BIGINT PRIMARY KEY, place_id BIGINT NULL) ENGINE=InnoDB");
                statement.execute("CREATE TABLE activities (activity_id BIGINT PRIMARY KEY, destination_id BIGINT NULL, canonical_place_id BIGINT NULL) ENGINE=InnoDB");
            } else {
                assertEquals(3, tableCount, "Only this test's three disposable fixture tables are allowed");
            }
            statement.executeUpdate("DELETE FROM activities");
            statement.executeUpdate("DELETE FROM destinations");
            statement.executeUpdate("DELETE FROM places");
            statement.executeUpdate("INSERT INTO places(place_id) VALUES (501), (502)");
            statement.executeUpdate("INSERT INTO destinations(destination_id, place_id) VALUES (101, 501), (102, 502), (103, NULL)");
            statement.executeUpdate("INSERT INTO activities(activity_id, destination_id, canonical_place_id) VALUES (1, 101, NULL), (2, 102, NULL), (3, 103, NULL)");
        }
        coordination = Files.createTempDirectory("destination-backfill-jvm-");
    }

    @Test
    @DisplayName("TC-INT-PL-01: independent processes serialize then rerun idempotently")
    void independentProcessesSerializeThenRerunIdempotently() throws Exception {
        Process first = null;
        Process second = null;
        try {
            first = startChild("WAIT");
            awaitOutput(first, "LOCK_ACQUIRED", Duration.ofSeconds(15));
            long owner = currentLockOwner();
            assertTrue(owner > 0, "Process A's MySQL session must own the runner's named lock");

            second = startChild("NORMAL");
            awaitOutput(second, "LOCK_ATTEMPT", Duration.ofSeconds(10));
            long secondConnectionId = lockAttemptConnectionId(second);
            awaitMySqlLockWait(secondConnectionId, Duration.ofSeconds(10));
            assertEquals(owner, currentLockOwner(), "Process A must remain the sole named-lock owner while B waits");
            assertTrue(second.isAlive(), "Process B must remain blocked in MySQL GET_LOCK while A owns the lock");
            assertFalse(output(second).contains("BACKFILL_DONE"), "Process B must not complete backfill concurrently");
            assertEquals(3, countUnlinked(), "A is paused before transaction/data work and B must still be excluded by the lock");

            Files.createFile(coordination.resolve("release.lock-holder"));
            assertTrue(first.waitFor(20, TimeUnit.SECONDS), "Process A did not finish after release signal");
            assertEquals(0, first.exitValue(), output(first));
            assertTrue(second.waitFor(35, TimeUnit.SECONDS), "Process B did not acquire the released lock and complete");
            assertEquals(0, second.exitValue(), output(second));
            assertEquals(1, countUnlinked(), "The unmatched legacy row with a NULL place must remain unchanged");
            assertEquals(2, countLinksToPlaces());

            Process third = startChild("NORMAL");
            assertTrue(third.waitFor(15, TimeUnit.SECONDS), "Idempotent rerun did not finish");
            assertEquals(0, third.exitValue(), output(third));
            assertEquals(1, countUnlinked(), "Repeated backfill must leave only the same unmatched legacy row");
            assertEquals(2, countLinksToPlaces(), "Repeated backfill must not alter already-correct canonical links");
        } finally {
            releaseWaiter();
            stopIfAlive(second);
            stopIfAlive(first);
        }
    }

    @Test
    @DisplayName("TC-INT-PL-02: abrupt jvm termination releases lock and failed transaction rolls back for retry")
    void abruptJvmTerminationReleasesLockAndFailedTransactionRollsBackForRetry() throws Exception {
        Process holder = null;
        try {
            holder = startChild("WAIT");
            awaitOutput(holder, "LOCK_ACQUIRED", Duration.ofSeconds(15));
            assertTrue(currentLockOwner() > 0);
            holder.destroyForcibly();
            assertTrue(holder.waitFor(10, TimeUnit.SECONDS), "Killed child JVM must terminate");
            awaitLockRelease(Duration.ofSeconds(15));
            assertEquals(3, countUnlinked(), "Killed process paused before data changes");

            Process failing = startChild("FAIL_AFTER_UPDATE");
            assertTrue(failing.waitFor(15, TimeUnit.SECONDS), "Injected-failure child did not exit");
            assertNotEquals(0, failing.exitValue(), output(failing));
            assertEquals(3, countUnlinked(), "Failure after UPDATE must roll back both candidate links");
            awaitLockRelease(Duration.ofSeconds(5));

            Process retry = startChild("NORMAL");
            assertTrue(retry.waitFor(15, TimeUnit.SECONDS), "Retry after failure did not finish");
            assertEquals(0, retry.exitValue(), output(retry));
            assertEquals(1, countUnlinked(), "Retry must preserve the unmatched legacy row");
            assertEquals(2, countLinksToPlaces());
        } finally {
            releaseWaiter();
            stopIfAlive(holder);
        }
    }

    private Process startChild(String mode) throws IOException {
        Path log = coordination.resolve(UUID.randomUUID() + ".log");
        String java = Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        ProcessBuilder builder = new ProcessBuilder(java, "-cp", classpath,
                DestinationConsolidationRunnerJvmProcess.class.getName(), mode, coordination.toString());
        builder.redirectOutput(log.toFile());
        builder.redirectError(ProcessBuilder.Redirect.appendTo(log.toFile()));
        Process process = builder.start();
        logFiles.put(process.pid(), log);
        childProcesses.add(process);
        return process;
    }

    private final java.util.Map<Long, Path> logFiles = new java.util.concurrent.ConcurrentHashMap<>();

    private long lockAttemptConnectionId(Process process) {
        var matcher = java.util.regex.Pattern.compile("(?m)^LOCK_ATTEMPT ([0-9]+)$").matcher(output(process));
        assertTrue(matcher.find(), "Child must report the MySQL connection used by the runner lock attempt");
        return Long.parseLong(matcher.group(1));
    }

    private void awaitMySqlLockWait(long connectionId, Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            try (Connection connection = DriverManager.getConnection(url, username, password)) {
                verifyIdentity(connection);
                try (var statement = connection.prepareStatement(
                        "SELECT INFO FROM information_schema.PROCESSLIST WHERE ID = ?")) {
                    statement.setLong(1, connectionId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (result.next()) {
                            String sql = result.getString(1);
                            if (sql != null && sql.toLowerCase(java.util.Locale.ROOT).contains("get_lock")) return;
                        }
                    }
                }
            }
            Thread.sleep(50);
        }
        fail("MySQL processlist did not show process B waiting in the runner's GET_LOCK statement");
    }

    private void awaitOutput(Process process, String marker, Duration timeout) throws Exception {
        Path log = logFiles.get(process.pid());
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (Files.exists(log) && Files.readString(log).contains(marker)) return;
            if (!process.isAlive()) fail("Child exited before marker " + marker + ": " + output(process));
            Thread.sleep(25);
        }
        fail("Timed out waiting for " + marker + ": " + output(process));
    }

    private String output(Process process) {
        try {
            Path log = logFiles.get(process.pid());
            return log == null || !Files.exists(log) ? "<no child output>" : Files.readString(log);
        } catch (IOException ex) {
            return "<unable to read child output>";
        }
    }

    private void verifyIdentity(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version")) {
            assertTrue(rs.next());
            assertEquals(database, rs.getString(1));
            assertTrue(rs.getString(2).startsWith(username + "@"));
            assertEquals(containerId.substring(0, 12), rs.getString(3));
            assertTrue(rs.getString(4).matches("^8\\.0\\.36(?:$|[-+].*)"));
        }
    }

    private long currentLockOwner() throws Exception {
        try (Connection connection = DriverManager.getConnection(url, username, password);
             var statement = connection.prepareStatement("SELECT IS_USED_LOCK(?)")) {
            verifyIdentity(connection);
            statement.setString(1, "destination_consolidation_lock");
            try (ResultSet rs = statement.executeQuery()) {
                assertTrue(rs.next());
                return rs.getLong(1);
            }
        }
    }

    private void awaitLockRelease(Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (currentLockOwner() == 0) return;
            Thread.sleep(50);
        }
        fail("MySQL did not release the destination backfill lock after connection termination/completion");
    }

    private int countUnlinked() throws Exception {
        return queryCount("SELECT COUNT(*) FROM activities WHERE canonical_place_id IS NULL");
    }

    private int countLinksToPlaces() throws Exception {
        return queryCount("SELECT COUNT(*) FROM activities a JOIN destinations d ON a.destination_id = d.destination_id WHERE a.canonical_place_id = d.place_id");
    }

    private int queryCount(String sql) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            verifyIdentity(connection);
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private void releaseWaiter() {
        if (coordination == null) return;
        try { Files.createFile(coordination.resolve("release.lock-holder")); } catch (IOException ignored) { }
    }

    @org.junit.jupiter.api.AfterEach
    void stopAnyRemainingChildren() throws IOException {
        childProcesses.forEach(this::stopIfAlive);
        if (coordination != null && Files.exists(coordination)) {
            try (var paths = Files.walk(coordination)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private void stopIfAlive(Process process) {
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            try { process.waitFor(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }

    private static String require(String name) {
        String value = System.getenv(name);
        assertNotNull(value, name + " must be injected by the disposable test harness");
        assertFalse(value.isBlank(), name + " cannot be blank");
        return value;
    }
}
