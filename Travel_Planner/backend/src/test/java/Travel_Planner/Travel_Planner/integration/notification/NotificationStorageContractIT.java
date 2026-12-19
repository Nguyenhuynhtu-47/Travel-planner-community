package Travel_Planner.Travel_Planner.integration.notification;

import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.dto.response.NotificationResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class NotificationStorageContractIT {
    @Test
    @DisplayName("TC-INT-NOT-02: preserves public admin contract with only one persisted type")
    void preservesPublicAdminContractWithOnlyOnePersistedType() {
        for (var action : NotificationActionType.values()) {
            Notification stored = Notification.builder().notificationId(1L)
                    .type(NotificationType.valueOf(action.name())).targetId(2147483648L).build();
            var dto = NotificationResponse.from(stored);
            assertEquals("SYSTEM", dto.getType());
            assertEquals(action.name(), dto.getActionType());
            assertEquals("2147483648", dto.getTargetId());
        }
        assertEquals("SYSTEM", NotificationType.MODERATION_UPDATE.apiType());
    }

    @Test
    @DisplayName("TC-INT-NOT-03: compiles forty nine columns composite key and all notification queries without database")
    void compilesFortyNineColumnsCompositeKeyAndAllNotificationQueriesWithoutDatabase() throws Exception {
        var registry = new org.hibernate.boot.registry.StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.MySQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none").build();
        try {
            var sources = new org.hibernate.boot.MetadataSources(registry);
            var scanner = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(jakarta.persistence.Entity.class));
            for (var candidate : scanner.findCandidateComponents("Travel_Planner.Travel_Planner.model")) {
                sources.addAnnotatedClass(Class.forName(candidate.getBeanClassName()));
            }
            var metadata = sources.buildMetadata();
            var expected = java.util.Map.of(Notification.class, 11, NotificationActor.class, 3,
                    SystemAnnouncement.class, 9, AnnouncementRead.class, 3, UserDeviceToken.class, 9, AuditLog.class, 14);
            int total = 0;
            for (var entry : expected.entrySet()) {
                var table = metadata.getEntityBinding(entry.getKey().getName()).getTable();
                assertEquals(entry.getValue(), table.getColumns().size(), table.getName());
                total += table.getColumns().size();
                if (entry.getKey() == NotificationActor.class) assertEquals(2, table.getPrimaryKey().getColumns().size());
            }
            assertEquals(49, total);
            assertEquals("java.lang.Long", metadata.getEntityBinding(Notification.class.getName()).getProperty("targetId").getType().getReturnedClass().getName());
            try (var factory = (org.hibernate.engine.spi.SessionFactoryImplementor) metadata.buildSessionFactory()) {
                for (Class<?> repository : List.of(NotificationRepository.class, NotificationActorRepository.class,
                        SystemAnnouncementRepository.class, AnnouncementReadRepository.class, UserDeviceTokenRepository.class)) {
                    for (var method : repository.getDeclaredMethods()) {
                        var query = method.getAnnotation(org.springframework.data.jpa.repository.Query.class);
                        if (query != null && !query.nativeQuery()) {
                            assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.value(), null),
                                    repository.getSimpleName() + "." + method.getName());
                            if (!query.countQuery().isBlank()) {
                                assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.countQuery(), null));
                            }
                        } else if (query == null && !method.isDefault()) {
                            // Validate Spring Data derived property paths without a repository or JDBC connection.
                            new org.springframework.data.repository.query.parser.PartTree(method.getName(),
                                    repository == NotificationActorRepository.class ? NotificationActor.class
                                    : repository == NotificationRepository.class ? Notification.class
                                    : repository == SystemAnnouncementRepository.class ? SystemAnnouncement.class
                                    : repository == UserDeviceTokenRepository.class ? UserDeviceToken.class : AnnouncementRead.class);
                        }
                    }
                }
            }
        } finally { org.hibernate.boot.registry.StandardServiceRegistryBuilder.destroy(registry); }
    }
}
