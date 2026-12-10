package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.integration.database.JpaDisposableSchemaRehearsalIT;
import Travel_Planner.Travel_Planner.support.database.DisposableSchemaProvisioner;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SpringBootConfigurationDiscoveryTest {
    @Test
    void disposableCliConfigurationMustNotBeDiscoveredAsApplicationConfiguration() {
        assertFalse(DisposableSchemaProvisioner.DisposableJpaConfiguration.class
                .isAnnotationPresent(SpringBootConfiguration.class));
    }

    @Test
    void rehearsalHelperConfigurationMustNotBeDiscoveredAsApplicationConfiguration() {
        assertFalse(JpaDisposableSchemaRehearsalIT.DisposableJpaConfiguration.class
                .isAnnotationPresent(SpringBootConfiguration.class));
    }
}
