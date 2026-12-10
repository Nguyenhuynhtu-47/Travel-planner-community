package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.SystemSetting;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.Itinerary;
import jakarta.persistence.Column;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class EntitySchemaContractTest {

    @Test
    void auditLogDeclaresTheFiveRunnerIndexesWithDescendingCreatedAt() {
        Table table = AuditLog.class.getAnnotation(Table.class);
        assertEquals("audit_logs", table.name());
        Map<String, String> indexes = Arrays.stream(table.indexes())
                .collect(Collectors.toMap(Index::name, Index::columnList));

        assertEquals(Map.of(
                "idx_audit_actor_created", "actor_id, created_at DESC",
                "idx_audit_action_created", "action_type, created_at DESC",
                "idx_audit_target_created", "target_type, target_id, created_at DESC",
                "idx_audit_created_at", "created_at DESC",
                "idx_audit_correlation_id", "correlation_id"
        ), indexes);
    }

    @Test
    void auditEnumsUseRunnerVarcharStorageNotNativeMysqlEnums() throws Exception {
        for (String field : new String[]{"actionType", "targetType", "resultStatus"}) {
            assertEquals(SqlTypes.VARCHAR,
                    AuditLog.class.getDeclaredField(field).getAnnotation(JdbcTypeCode.class).value(), field);
        }
    }

    @Test
    void auditLogRetainsDatabaseDefaultsAndJavaDefaultBehavior() throws Exception {
        Field status = AuditLog.class.getDeclaredField("resultStatus");
        assertEquals("'SUCCESS'", status.getAnnotation(ColumnDefault.class).value());

        Field createdAt = AuditLog.class.getDeclaredField("createdAt");
        assertEquals("DATETIME DEFAULT CURRENT_TIMESTAMP",
                createdAt.getAnnotation(Column.class).columnDefinition());

        AuditLog log = AuditLog.builder()
                .actionType(Travel_Planner.Travel_Planner.model.enums.AuditActionType.USER_BAN)
                .resultStatus(null)
                .build();
        var callback = AuditLog.class.getDeclaredMethod("onCreate");
        callback.setAccessible(true);
        callback.invoke(log);
        assertEquals(Travel_Planner.Travel_Planner.model.enums.AuditResultStatus.SUCCESS, log.getResultStatus());
        assertNotNull(log.getCreatedAt());
    }

    @Test
    void adminFilterIndexesAreDeclaredByTheirEntities() {
        assertEquals("role, status, created_at DESC",
                Arrays.stream(User.class.getAnnotation(Table.class).indexes())
                        .filter(index -> index.name().equals("idx_users_admin_filter"))
                        .findFirst().orElseThrow().columnList());
        assertEquals("status, visibility, created_at DESC",
                Arrays.stream(Itinerary.class.getAnnotation(Table.class).indexes())
                        .filter(index -> index.name().equals("idx_itineraries_admin_query"))
                        .findFirst().orElseThrow().columnList());
    }

    @Test
    void systemSettingDeclaresRunnerSqlDefaultsAndRepairsNullValueType() throws Exception {
        assertEquals("system_settings", SystemSetting.class.getAnnotation(Table.class).name());
        Field valueType = SystemSetting.class.getDeclaredField("valueType");
        assertEquals("'STRING'", valueType.getAnnotation(ColumnDefault.class).value());
        Field updatedAt = SystemSetting.class.getDeclaredField("updatedAt");
        assertEquals("DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP",
                updatedAt.getAnnotation(Column.class).columnDefinition());

        SystemSetting setting = SystemSetting.builder().valueType(null).build();
        var callback = SystemSetting.class.getDeclaredMethod("onSave");
        callback.setAccessible(true);
        callback.invoke(setting);
        assertEquals("STRING", setting.getValueType());
        assertNotNull(setting.getUpdatedAt());
    }
}
