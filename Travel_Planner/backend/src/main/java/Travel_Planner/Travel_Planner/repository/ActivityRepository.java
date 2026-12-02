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

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Activity activity set activity.visited = :visited where activity.activityId = :activityId")
    int updateVisitedStatus(@Param("activityId") Integer activityId,
                            @Param("visited") boolean visited);
    @EntityGraph(attributePaths = {"place"})
    List<Activity> findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List<Integer> dayIds);

    boolean existsByItineraryDay_DayIdAndDisplayOrder(Integer dayId, Integer displayOrder);

    @EntityGraph(attributePaths = {"place"})
    List<Activity> findByItineraryDay_DayIdOrderByDisplayOrderAsc(Integer dayId);

    @EntityGraph(attributePaths = {"place"})
    List<Activity> findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(Integer itineraryId);

    @EntityGraph(attributePaths = {"place"})
    java.util.Optional<Activity> findByActivityIdAndItineraryDay_DayId(Integer activityId, Integer dayId);

    long countByPlace_PlaceId(Long placeId);

    void deleteByItineraryDay_DayId(Integer dayId);

    void deleteByItineraryDay_Itinerary_ItineraryId(Integer itineraryId);

    long countByItineraryDay_DayId(Integer dayId);

    @Query("select sum(a.cost) from Activity a " +
            "where a.itineraryDay.itinerary.itineraryId = :itineraryId")
    BigDecimal sumCostByItineraryId(@Param("itineraryId") Integer itineraryId);
}

