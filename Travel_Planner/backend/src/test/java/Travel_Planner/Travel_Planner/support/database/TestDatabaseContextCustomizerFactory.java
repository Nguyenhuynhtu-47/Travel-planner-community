package Travel_Planner.Travel_Planner.support.database;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/** Installs the identity guard before Spring creates any test singleton beans. */
public final class TestDatabaseContextCustomizerFactory implements ContextCustomizerFactory {
    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass,
            List<ContextConfigurationAttributes> configAttributes) {
        return TestDatabaseContextCustomizer.INSTANCE;
    }

    private static final class TestDatabaseContextCustomizer implements ContextCustomizer {
        private static final TestDatabaseContextCustomizer INSTANCE = new TestDatabaseContextCustomizer();
        private TestDatabaseContextCustomizer() { }

        @Override
        public void customizeContext(ConfigurableApplicationContext context,
                MergedContextConfiguration mergedConfig) {
            var target = TestDatabaseIdentityGuard.targetFromEnvironment(System.getenv());
            context.addBeanFactoryPostProcessor(beanFactory -> beanFactory.addBeanPostProcessor(
                    new BeanPostProcessor() {
                        @Override
                        public Object postProcessAfterInitialization(Object bean, String beanName) {
                            if (bean instanceof DataSource dataSource
                                    && !(dataSource instanceof TestDatabaseIdentityGuard)) {
                                return new TestDatabaseIdentityGuard(dataSource, target);
                            }
                            return bean;
                        }
                    }));
        }

        @Override public boolean equals(Object other) { return other instanceof TestDatabaseContextCustomizer; }
        @Override public int hashCode() { return TestDatabaseContextCustomizer.class.hashCode(); }
    }
}
