package Travel_Planner.Travel_Planner.integration.notification;

import com.google.firebase.FirebaseApp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Spring bean/executor selection is integration behavior, not a pure unit test. */
class FirebaseMessagingConfigurationIT {
    @Test
    @DisplayName("TC-INT-NOT-01: dedicated fcm pools do not replace default async executor used by email")
    void dedicatedFcmPoolsDoNotReplaceDefaultAsyncExecutorUsedByEmail() {
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
                        org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration.class))
                .withUserConfiguration(Travel_Planner.Travel_Planner.config.FirebaseMessagingConfiguration.class)
                .withPropertyValues("app.firebase.messaging.enabled=true", "app.firebase.messaging.project-id=test")
                .withInitializer(context -> context.addBeanFactoryPostProcessor(factory ->
                        factory.registerSingleton("notificationFirebaseApp", mock(FirebaseApp.class))))
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertNotNull(context.getBean("firebaseSdkExecutor"));
                    assertNotNull(context.getBean("notificationPushExecutor"));
                    assertSame(context.getBean("applicationTaskExecutor"),
                            context.getBean(org.springframework.core.task.TaskExecutor.class));
                });
    }
}
