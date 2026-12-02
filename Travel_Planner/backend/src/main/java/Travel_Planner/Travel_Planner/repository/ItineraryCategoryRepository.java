package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ItineraryCategoryRepository extends JpaRepository<ItineraryCategory, Long> {
    List<ItineraryCategory> findByActiveTrueOrderByNameAsc();
    Optional<ItineraryCategory> findByNameIgnoreCase(String name);
    List<ItineraryCategory> findAllByOrderByNameAsc();
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndCategoryIdNot(String name, Long categoryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ItineraryCategory c where c.categoryId = :id")
    Optional<ItineraryCategory> findByIdForUpdate(@Param("id") Long id);
}
