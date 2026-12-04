package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.Activity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface ActivityRepository extends JpaRepository<Activity, Integer> {

    java.util.Optional<Activity> findByContentObject_ObjectId(Long objectId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Activity activity set activity.visited = :visited where activity.activityId = :activityId " +
            "and activity.deletedAt is null and activity.itineraryDay.deletedAt is null " +
            "and activity.itineraryDay.itinerary.deletedAt is null " +
            "and activity.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    int updateVisitedStatus(@Param("activityId") Integer activityId,
                            @Param("visited") boolean visited);
    @EntityGraph(attributePaths = {"place"})
    @Query("select a from Activity a left join fetch a.place where a.itineraryDay.dayId in :dayIds " +
            "and a.deletedAt is null and a.itineraryDay.deletedAt is null " +
            "and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED " +
            "order by a.displayOrder asc")
    List<Activity> findByItineraryDay_DayIdInOrderByDisplayOrderAsc(@Param("dayIds") List<Integer> dayIds);

    @Query("select count(a) > 0 from Activity a where a.itineraryDay.dayId = :dayId " +
            "and a.displayOrder = :displayOrder and a.deletedAt is null " +
            "and a.itineraryDay.deletedAt is null and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    boolean existsByItineraryDay_DayIdAndDisplayOrder(Integer dayId, Integer displayOrder);

    @EntityGraph(attributePaths = {"place"})
    @Query("select a from Activity a left join fetch a.place where a.itineraryDay.dayId = :dayId " +
            "and a.deletedAt is null and a.itineraryDay.deletedAt is null " +
            "and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED " +
            "order by a.displayOrder asc")
    List<Activity> findByItineraryDay_DayIdOrderByDisplayOrderAsc(@Param("dayId") Integer dayId);

    @EntityGraph(attributePaths = {"place"})
    @Query("select a from Activity a left join fetch a.place where a.itineraryDay.itinerary.itineraryId = :itineraryId " +
            "and a.deletedAt is null and a.itineraryDay.deletedAt is null " +
            "and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED " +
            "order by a.displayOrder asc")
    List<Activity> findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(@Param("itineraryId") Integer itineraryId);

    @EntityGraph(attributePaths = {"place"})
    @Query("select a from Activity a left join fetch a.place where a.activityId = :activityId " +
            "and a.itineraryDay.dayId = :dayId and a.deletedAt is null " +
            "and a.itineraryDay.deletedAt is null and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    java.util.Optional<Activity> findByActivityIdAndItineraryDay_DayId(@Param("activityId") Integer activityId,
                                                                       @Param("dayId") Integer dayId);

    long countByPlace_PlaceId(Long placeId);

    @Query("select count(a) from Activity a where a.itineraryDay.dayId = :dayId and a.deletedAt is null " +
            "and a.itineraryDay.deletedAt is null and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    long countByItineraryDay_DayId(Integer dayId);

    @Query("select sum(a.cost) from Activity a " +
            "where a.itineraryDay.itinerary.itineraryId = :itineraryId and a.deletedAt is null " +
            "and a.itineraryDay.deletedAt is null and a.itineraryDay.itinerary.deletedAt is null " +
            "and a.itineraryDay.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    BigDecimal sumCostByItineraryId(@Param("itineraryId") Integer itineraryId);
}

