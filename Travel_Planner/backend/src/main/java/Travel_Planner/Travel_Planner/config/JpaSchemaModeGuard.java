package Travel_Planner.Travel_Planner.config;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Keep schema mutation disabled by default. Local bootstrap requires an explicit opt-in and a
 * datasource URL that also creates a missing MySQL database.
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
        if (environment == null) {
            throw new IllegalStateException("Database schema mode cannot be verified");
        }
        String ddlMode = environment.getProperty("spring.jpa.hibernate.ddl-auto", "").trim();
        boolean bootstrapEnabled = environment.getProperty("app.database.bootstrap-enabled", Boolean.class, false);
        if (!"validate".equalsIgnoreCase(ddlMode)
                && !("update".equalsIgnoreCase(ddlMode) && bootstrapEnabled)) {
            throw new IllegalStateException(
                    "Use ddl-auto=validate, or explicitly enable local bootstrap with ddl-auto=update and app.database.bootstrap-enabled=true");
        }
        String datasourceUrl = environment.getProperty("spring.datasource.url", "").trim();
        String hikariJdbcUrl = environment.getProperty("spring.datasource.hikari.jdbc-url", "").trim();
        if (datasourceUrl.isEmpty() && hikariJdbcUrl.isEmpty()) {
            throw new IllegalStateException("Ordinary application startup requires an explicit datasource URL");
        }
        boolean createsDatabase = allowsImplicitDatabaseCreation(datasourceUrl)
                || allowsImplicitDatabaseCreation(hikariJdbcUrl);
        if (createsDatabase && !("update".equalsIgnoreCase(ddlMode) && bootstrapEnabled)) {
            throw new IllegalStateException("Implicit database creation is allowed only in explicitly enabled local bootstrap mode");
        }
        if ("update".equalsIgnoreCase(ddlMode) && bootstrapEnabled && !createsDatabase) {
            throw new IllegalStateException(
                    "Local bootstrap requires createDatabaseIfNotExist=true in the explicit datasource URL");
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
