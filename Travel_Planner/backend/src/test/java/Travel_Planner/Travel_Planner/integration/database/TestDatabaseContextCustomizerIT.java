package Travel_Planner.Travel_Planner.integration.database;

import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseIdentityGuard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class TestDatabaseContextCustomizerIT {
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("TC-INT-DB-02: wraps spring datasource and verifies live disposable identity")
    void wrapsSpringDatasourceAndVerifiesLiveDisposableIdentity() {
        assertInstanceOf(TestDatabaseIdentityGuard.class, dataSource);
        assertEquals(System.getenv("DB_TEST_DATABASE"),
                jdbcTemplate.queryForObject("SELECT DATABASE()", String.class));
        TestDatabaseCleaner.assertDisposable(jdbcTemplate);
    }
}
