package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.UserDeviceToken;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserDeviceTokenRepository extends JpaRepository<UserDeviceToken, Long> {
    Optional<UserDeviceToken> findByFcmTokenHash(String fcmTokenHash);

    @EntityGraph(attributePaths = "user")
    List<UserDeviceToken> findAllByUser_UserIdAndDisabledAtIsNull(Integer userId);

    @EntityGraph(attributePaths = "user")
    List<UserDeviceToken> findTop200ByDisabledAtIsNullAndUser_StatusAndDeviceTokenIdGreaterThanOrderByDeviceTokenIdAsc(
            UserStatus status, Long deviceTokenId);

    @Modifying
    @Transactional
    @Query("update UserDeviceToken t set t.disabledAt = current_timestamp where t.deviceTokenId = :id "
            + "and t.user.userId = :userId and t.lastSeenAt = :lastSeenAt and t.disabledAt is null")
    int disable(@Param("id") Long id, @Param("userId") Integer userId,
            @Param("lastSeenAt") LocalDateTime lastSeenAt);

    @Modifying
    @Query("delete from UserDeviceToken t where t.fcmTokenHash = :tokenHash and t.user.userId = :userId")
    int deleteOwnedToken(@Param("tokenHash") String tokenHash, @Param("userId") Integer userId);
}
