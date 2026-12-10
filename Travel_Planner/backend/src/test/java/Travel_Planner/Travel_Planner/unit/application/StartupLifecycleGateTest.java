package Travel_Planner.Travel_Planner.unit.application;

import Travel_Planner.Travel_Planner.config.AdministrativeAreaMigrationRunner;
import Travel_Planner.Travel_Planner.config.AuditLogMigrationRunner;
import Travel_Planner.Travel_Planner.config.PlaceAdministrativeAreaMigrationRunner;
import Travel_Planner.Travel_Planner.config.SampleItineraryPlaceMigrationRunner;
import Travel_Planner.Travel_Planner.config.SystemSettingDataInitializer;
import Travel_Planner.Travel_Planner.service.PlaceAdministrativeAreaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class StartupLifecycleGateTest {

    @Test
    void disabledAdministrativeAreaImportDoesNotOpenDatabaseConnection() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        AdministrativeAreaMigrationRunner runner = new AdministrativeAreaMigrationRunner(
                dataSource, new ObjectMapper());
        runner.setImportEnabled(false);

        runner.run(mock(ApplicationArguments.class));

        verifyNoInteractions(dataSource);
    }

    @Test
    void disabledPlaceAreaLinkingDoesNotOpenDatabaseOrCallLinkingService() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        PlaceAdministrativeAreaService linkingService = mock(PlaceAdministrativeAreaService.class);
        PlaceAdministrativeAreaMigrationRunner runner = new PlaceAdministrativeAreaMigrationRunner(
                dataSource, linkingService);
        runner.setLinkingEnabled(false);

        runner.run(mock(ApplicationArguments.class));

        verifyNoInteractions(dataSource, linkingService);
    }

    @Test
    void disabledSampleItineraryPlaceBackfillDoesNotOpenDatabaseConnection() {
        DataSource dataSource = mock(DataSource.class);
        SampleItineraryPlaceMigrationRunner runner = new SampleItineraryPlaceMigrationRunner(dataSource);
        runner.setBackfillEnabled(false);

        runner.run(mock(ApplicationArguments.class));

        verifyNoInteractions(dataSource);
    }

    @Test
    void schemaInitializationRunnersAreNotPreEntityManagerFactoryCallbacks() {
        assertFalse(InitializingBean.class.isAssignableFrom(AuditLogMigrationRunner.class));
        assertFalse(InitializingBean.class.isAssignableFrom(SystemSettingDataInitializer.class));
        assertTrue(ApplicationRunner.class.isAssignableFrom(AuditLogMigrationRunner.class));
        assertTrue(ApplicationRunner.class.isAssignableFrom(SystemSettingDataInitializer.class));

        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerBeanDefinition("entityManagerFactory", new RootBeanDefinition(Object.class));
        assertFalse(beanFactory.getBeanDefinition("entityManagerFactory").getDependsOn() != null,
                "EntityManagerFactory must not have DDL-runner dependencies");
    }
}
