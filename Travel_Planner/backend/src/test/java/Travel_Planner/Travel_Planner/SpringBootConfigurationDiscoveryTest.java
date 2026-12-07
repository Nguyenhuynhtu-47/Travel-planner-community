package Travel_Planner.Travel_Planner;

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
        assertFalse(JpaDisposableSchemaRehearsalTest.DisposableJpaConfiguration.class
                .isAnnotationPresent(SpringBootConfiguration.class));
    }
}
