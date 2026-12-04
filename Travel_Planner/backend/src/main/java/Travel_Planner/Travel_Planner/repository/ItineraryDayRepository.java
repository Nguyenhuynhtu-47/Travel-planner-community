package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.ItineraryDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.util.List;

@Repository
public interface ItineraryDayRepository extends JpaRepository<ItineraryDay, Integer> {
    @Query("select d from ItineraryDay d where d.itinerary.itineraryId = :itineraryId " +
            "and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED " +
            "order by d.dayNumber asc")
    List<ItineraryDay> findByItinerary_ItineraryIdOrderByDayNumberAsc(Integer itineraryId);

    @Query("select d from ItineraryDay d where d.itinerary.itineraryId = :itineraryId " +
            "and d.dayNumber = :dayNumber and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    java.util.Optional<ItineraryDay> findByItinerary_ItineraryIdAndDayNumber(Integer itineraryId, Integer dayNumber);

    @Query("select d from ItineraryDay d where d.dayId = :dayId and d.itinerary.itineraryId = :itineraryId " +
            "and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    java.util.Optional<ItineraryDay> findByDayIdAndItinerary_ItineraryId(Integer dayId, Integer itineraryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from ItineraryDay d where d.dayId = :dayId and d.itinerary.itineraryId = :itineraryId " +
            "and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    java.util.Optional<ItineraryDay> findByDayIdAndItinerary_ItineraryIdForUpdate(
            @Param("dayId") Integer dayId, @Param("itineraryId") Integer itineraryId);

    @Query("select count(d) > 0 from ItineraryDay d where d.itinerary.itineraryId = :itineraryId " +
            "and d.dayNumber = :dayNumber and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    boolean existsByItinerary_ItineraryIdAndDayNumber(Integer itineraryId, Integer dayNumber);

    @Query("select count(d) from ItineraryDay d where d.itinerary.itineraryId = :itineraryId " +
            "and d.deletedAt is null and d.itinerary.deletedAt is null " +
            "and d.itinerary.status <> Travel_Planner.Travel_Planner.model.enums.ItineraryStatus.DELETED")
    long countByItinerary_ItineraryId(Integer itineraryId);
}

