package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.config.JpaSchemaModeGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class JpaSchemaModeGuardTest {
    @Test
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
