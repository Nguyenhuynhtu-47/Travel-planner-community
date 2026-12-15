package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

@Repository
public interface ItineraryRepository extends JpaRepository<Itinerary, Integer>, JpaSpecificationExecutor<Itinerary> {
    @Query("select i from Itinerary i join fetch i.user join fetch i.contentObject "
            + "where i.contentObject.objectId in :objectIds and i.deletedAt is null "
            + "and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE "
            + "and i.user.status = Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE "
            + "and (i.user.userId = :viewerId or i.visibility = Travel_Planner.Travel_Planner.model.enums.Visibility.PUBLIC "
            + "or exists (select g from ItineraryAccessGrant g where g.itinerary = i and g.grantee.userId = :viewerId "
            + "and g.status = Travel_Planner.Travel_Planner.model.enums.GrantStatus.ACTIVE)) "
            + "and not exists (select b from UserBlock b where "
            + "(b.blocker = i.user and b.blockedUser.userId = :viewerId) "
            + "or (b.blockedUser = i.user and b.blocker.userId = :viewerId))")
    List<Itinerary> findSharedItinerariesVisibleTo(@Param("objectIds") java.util.Collection<Long> objectIds,
                                                @Param("viewerId") Integer viewerId);


    @Override
    @NonNull
    @EntityGraph(attributePaths = {"user"})
    Page<Itinerary> findAll(Specification<Itinerary> spec, @NonNull Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    @Query("select i from Itinerary i where i.itineraryId = :id")
    Optional<Itinerary> findByIdWithUser(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Itinerary i where i.itineraryId = :id")
    Optional<Itinerary> findByIdForUpdate(@Param("id") Integer id);

    Optional<Itinerary> findByTitleAndUser_UserId(String title, Integer userId);

    Optional<Itinerary> findByContentObject_ObjectId(Long objectId);

    boolean existsByTitleAndUser_UserId(String title, Integer userId);

    List<Itinerary> findByUser_UserId(Integer userId);

    long countByUser_UserId(Integer userId);

    long countByCategory_CategoryId(Long categoryId);

    @Query("select i.category.categoryId, count(i) from Itinerary i group by i.category.categoryId")
    List<Object[]> countItinerariesByCategory();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Itinerary i set i.category = :target, i.updatedAt = CURRENT_TIMESTAMP where i.category.categoryId = :sourceId")
    int moveCategoryItineraries(@Param("sourceId") Long sourceId,
                                @Param("target") Travel_Planner.Travel_Planner.model.ItineraryCategory target);

    @EntityGraph(attributePaths = {"user"})
    @Query("select i from Itinerary i where i.user.userId = :userId and i.visibility = :visibility " +
            "and i.status = :status and i.user.status = :userStatus and i.deletedAt is null " +
            "order by i.createdAt desc")
    Page<Itinerary> findByUser_UserIdAndVisibilityAndStatusAndUser_StatusOrderByCreatedAtDesc(
            @Param("userId") Integer userId, @Param("visibility") Visibility visibility,
            @Param("status") ItineraryStatus status, @Param("userStatus") UserStatus userStatus, Pageable pageable);

    @Modifying
    @Query("update Itinerary i set i.commentCount = i.commentCount + 1 where i.itineraryId = :itineraryId " +
            "and i.deletedAt is null and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int incrementCommentCount(@Param("itineraryId") Integer itineraryId);

    @Modifying
    @Query("update Itinerary i set i.commentCount = case when i.commentCount > 0 then i.commentCount - 1 else 0 end " +
            "where i.itineraryId = :itineraryId and i.deletedAt is null " +
            "and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int decrementCommentCount(@Param("itineraryId") Integer itineraryId);

    @Modifying
    @Query("update Itinerary i set i.ratingCount = i.ratingCount + 1 where i.itineraryId = :itineraryId " +
            "and i.deletedAt is null and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int incrementRatingCount(@Param("itineraryId") Integer itineraryId);

    @Modifying
    @Query("update Itinerary i set i.ratingCount = i.ratingCount - 1 where i.itineraryId = :itineraryId " +
            "and i.ratingCount > 0 and i.deletedAt is null " +
            "and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int decrementRatingCount(@Param("itineraryId") Integer itineraryId);

    @Modifying
    @Query("update Itinerary i set i.favoriteCount = i.favoriteCount + 1 where i.itineraryId = :itineraryId " +
            "and i.deletedAt is null and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int incrementFavoriteCount(@Param("itineraryId") Integer itineraryId);

    @Modifying
    @Query("update Itinerary i set i.favoriteCount = i.favoriteCount - 1 where i.itineraryId = :itineraryId " +
            "and i.favoriteCount > 0 and i.deletedAt is null " +
            "and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int decrementFavoriteCount(@Param("itineraryId") Integer itineraryId);

    @Modifying(flushAutomatically = true)
    @Query("update Itinerary i set i.viewCount = coalesce(i.viewCount, 0) + 1 where i.itineraryId = :itineraryId " +
            "and i.deletedAt is null and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int incrementViewCount(@Param("itineraryId") Integer itineraryId);

    @Query("select coalesce(i.viewCount, 0) from Itinerary i where i.itineraryId = :itineraryId")
    Integer findViewCountByItineraryId(@Param("itineraryId") Integer itineraryId);

    @Modifying(flushAutomatically = true)
    @Query("update Itinerary i set i.reuseCount = coalesce(i.reuseCount, 0) + 1 where i.itineraryId = :itineraryId " +
            "and i.deletedAt is null and i.status = Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.ACTIVE")
    int incrementReuseCount(@Param("itineraryId") Integer itineraryId);
}
