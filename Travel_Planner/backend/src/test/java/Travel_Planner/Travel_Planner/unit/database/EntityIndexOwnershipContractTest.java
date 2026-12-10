package Travel_Planner.Travel_Planner.unit.database;

import Travel_Planner.Travel_Planner.model.EmailChangeRequest;
import Travel_Planner.Travel_Planner.model.EmailVerificationToken;
import Travel_Planner.Travel_Planner.model.PasswordResetToken;
import Travel_Planner.Travel_Planner.model.UserSession;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EntityIndexOwnershipContractTest {

    @Test
    void tokenSessionAndEmailChangeIndexesAreDeclaredByTheirEntities() {
        assertIndexes(PasswordResetToken.class, Map.of(
                "idx_prt_token_hash", "token_hash",
                "idx_prt_user", "user_id"));
        assertIndexes(EmailVerificationToken.class, Map.of(
                "idx_evt_token_hash", "token_hash",
                "idx_evt_user_type", "user_id, token_type"));
        assertIndexes(UserSession.class, Map.of(
                "idx_us_user_id", "user_id",
                "idx_us_status", "status",
                "idx_us_expires_at", "expires_at"));
        assertIndexes(EmailChangeRequest.class, Map.of(
                "idx_ecr_user_id", "user_id",
                "idx_ecr_new_email", "new_email",
                "idx_ecr_status", "status"));
    }

    private void assertIndexes(Class<?> entityType, Map<String, String> expected) {
        Table table = entityType.getAnnotation(Table.class);
        assertEquals(expected, Arrays.stream(table.indexes())
                .collect(Collectors.toMap(Index::name, Index::columnList)), entityType.getSimpleName());
    }
}
