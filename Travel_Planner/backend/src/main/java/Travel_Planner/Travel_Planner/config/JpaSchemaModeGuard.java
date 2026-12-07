package Travel_Planner.Travel_Planner.config;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fail before the EntityManagerFactory can execute destructive Hibernate DDL in the ordinary app.
 * The guarded disposable rehearsal uses a separate minimal context with no application component scan.
 */
@Component
public class JpaSchemaModeGuard implements BeanFactoryPostProcessor, EnvironmentAware {
    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        if (environment == null || !"validate".equalsIgnoreCase(
                environment.getProperty("spring.jpa.hibernate.ddl-auto", ""))) {
            throw new IllegalStateException("Ordinary application startup requires spring.jpa.hibernate.ddl-auto=validate");
        }
        String datasourceUrl = environment.getProperty("spring.datasource.url", "").trim();
        String hikariJdbcUrl = environment.getProperty("spring.datasource.hikari.jdbc-url", "").trim();
        if (datasourceUrl.isEmpty() && hikariJdbcUrl.isEmpty()) {
            throw new IllegalStateException("Ordinary application startup requires an explicit datasource URL");
        }
        if (allowsImplicitDatabaseCreation(datasourceUrl) || allowsImplicitDatabaseCreation(hikariJdbcUrl)) {
            throw new IllegalStateException("Ordinary application startup must not implicitly create a database");
        }
        if (environment.containsProperty("spring.jpa.properties.hibernate.hbm2ddl.auto")
                || environment.containsProperty("spring.jpa.properties.jakarta.persistence.schema-generation.database.action")
                || environment.containsProperty("spring.jpa.properties.javax.persistence.schema-generation.database.action")
                || environment.getProperty("spring.jpa.generate-ddl", Boolean.class, false)) {
            throw new IllegalStateException("Alternate JPA schema generation overrides are not allowed in ordinary startup");
        }
    }

    private boolean allowsImplicitDatabaseCreation(String jdbcUrl) {
        return !jdbcUrl.isEmpty() && java.util.regex.Pattern.compile(
                "(?i)(?:[?&])\\s*createDatabaseIfNotExist\\s*=\\s*true(?:[&#]|$)")
                .matcher(jdbcUrl).find();
    }
}
