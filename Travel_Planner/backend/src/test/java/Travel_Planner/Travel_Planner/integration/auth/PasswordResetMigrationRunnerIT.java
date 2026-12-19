package Travel_Planner.Travel_Planner.integration.auth;

import Travel_Planner.Travel_Planner.config.PasswordResetMigrationRunner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

/** PasswordResetMigrationRunner (MySQL thật) — schema đủ, runner idempotent, advisory lock loại trừ kết nối song song. */
@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
public class PasswordResetMigrationRunnerIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PasswordResetMigrationRunner runner;

    @Test
    @DisplayName("TC-INT-AUTH-02: Migration runner — schema password_reset_tokens hoàn chỉnh; chạy nhiều lần idempotent; GET_LOCK giữ cô lập giữa hai kết nối (giữ/thả/lấy lại)")
    void schemaIdempotencyAndAdvisoryLockIsolation() throws Exception {
        // Bước 1 (TC cũ 03): isSchemaComplete = true khi bảng đã tồn tại
        try (Connection conn = dataSource.getConnection()) {
            assertTrue(runner.isSchemaComplete(conn),
                    "TC-INT-AUTH-02 bước 1: Schema must be verified complete (password_reset_tokens table exists)");
        }

        // Bước 2 (TC cũ 04): gọi run() hai lần liên tiếp không ném lỗi (idempotent)
        assertDoesNotThrow(() -> {
            runner.run(new DefaultApplicationArguments(new String[0]));
            runner.run(new DefaultApplicationArguments(new String[0]));
        }, "Running migration runner multiple times must be completely idempotent");

        // Bước 3 (TC cũ 05): advisory lock — conn1 giữ thì conn2 timeout 0 phải trượt; sau khi thả, conn2 lấy được
        try (Connection conn1 = dataSource.getConnection();
             Connection conn2 = dataSource.getConnection()) {

            try (PreparedStatement ps1 = conn1.prepareStatement("SELECT GET_LOCK('test_pwd_reset_lock', 2)")) {
                try (ResultSet rs1 = ps1.executeQuery()) {
                    assertTrue(rs1.next());
                    assertEquals(1, rs1.getInt(1), "conn1 must acquire lock");
                }
            }

            try (PreparedStatement ps2 = conn2.prepareStatement("SELECT GET_LOCK('test_pwd_reset_lock', 0)")) {
                try (ResultSet rs2 = ps2.executeQuery()) {
                    assertTrue(rs2.next());
                    assertEquals(0, rs2.getInt(1), "conn2 must be excluded while conn1 holds the lock");
                }
            }

            try (PreparedStatement psRel = conn1.prepareStatement("SELECT RELEASE_LOCK('test_pwd_reset_lock')")) {
                try (ResultSet rsRel = psRel.executeQuery()) {
                    assertTrue(rsRel.next());
                    assertEquals(1, rsRel.getInt(1), "conn1 must successfully release lock");
                }
            }

            try (PreparedStatement ps2 = conn2.prepareStatement("SELECT GET_LOCK('test_pwd_reset_lock', 2)")) {
                try (ResultSet rs2 = ps2.executeQuery()) {
                    assertTrue(rs2.next());
                    assertEquals(1, rs2.getInt(1), "conn2 should now acquire lock after conn1 released it");
                }
            }

            try (PreparedStatement psRel2 = conn2.prepareStatement("SELECT RELEASE_LOCK('test_pwd_reset_lock')")) {
                psRel2.execute();
            }
        }
    }
}
