package Travel_Planner.Travel_Planner.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.ThreadManager;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class FirebaseMessagingConfiguration {
    @Bean
    @ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
    FirebaseApp notificationFirebaseApp(
            @Value("${app.firebase.messaging.project-id}") String projectId,
            @Value("${GOOGLE_APPLICATION_CREDENTIALS:}") String credentialsPath,
            @Qualifier("firebaseSdkExecutor")
            ExecutorService sdkExecutor)
            throws IOException {
        return FirebaseApp.getApps().stream().filter(app -> app.getName().equals("travelPlannerMessaging"))
                .findFirst().orElseGet(() -> {
                    try {
                        GoogleCredentials credentials = credentialsPath.isBlank()
                                ? GoogleCredentials.getApplicationDefault()
                                : GoogleCredentials.fromStream(Files.newInputStream(Path.of(credentialsPath)));
                        FirebaseOptions options = FirebaseOptions.builder()
                                .setCredentials(credentials)
                                .setThreadManager(new ThreadManager() {
                                    @Override protected ExecutorService getExecutor(FirebaseApp app) {
                                        return sdkExecutor;
                                    }
                                    @Override protected void releaseExecutor(FirebaseApp app, ExecutorService executor) { }
                                    @Override protected ThreadFactory getThreadFactory() {
                                        return runnable -> {
                                            Thread thread = new Thread(runnable, "firebase-sdk-background");
                                            thread.setDaemon(true);
                                            return thread;
                                        };
                                    }
                                })
                                .setConnectTimeout(5000)
                                .setReadTimeout(10000)
                                .setWriteTimeout(10000)
                                .setProjectId(projectId)
                                .build();
                        return FirebaseApp.initializeApp(options, "travelPlannerMessaging");
                    } catch (IOException exception) {
                        throw new FirebaseInitializationException(exception);
                    }
                });
    }

    @Bean(name = "firebaseSdkExecutor", destroyMethod = "shutdown", defaultCandidate = false)
    @ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
    ExecutorService firebaseSdkExecutor() {
        var sequence = new AtomicInteger();
        return new ThreadPoolExecutor(8, 8, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(512), runnable -> {
                    Thread thread = new Thread(runnable, "firebase-sdk-" + sequence.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(name = "notificationPushExecutor", defaultCandidate = false)
    @ConditionalOnProperty(name = "app.firebase.messaging.enabled", havingValue = "true")
    ThreadPoolTaskExecutor notificationPushExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(128);
        executor.setThreadNamePrefix("notification-push-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            LoggerFactory.getLogger(FirebaseMessagingConfiguration.class).error(
                    "FCM queue full: queued={}, active={}; push rejected, durable notification remains available",
                    pool.getQueue().size(), pool.getActiveCount());
            throw new RejectedExecutionException("FCM queue full");
        });
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        return executor;
    }

    static final class FirebaseInitializationException extends RuntimeException {
        FirebaseInitializationException(IOException cause) { super(cause); }
    }
}
