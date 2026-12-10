package Travel_Planner.Travel_Planner.integration.itinerary;

import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.ItineraryCategoryService;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/** The transaction must roll back the real bulk UPDATE if saving the source fails. */
@Tag("mysql-integration")
@SpringBootTest
class ItineraryCategoryRollbackIT {
    @Autowired ItineraryCategoryService service;
    @MockitoSpyBean ItineraryCategoryRepository categories;
    @Autowired ItineraryRepository itineraries;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void cleanBefore() { TestDatabaseCleaner.clean(jdbc); }

    @AfterEach
    void cleanAfter() {
        reset(categories);
        TestDatabaseCleaner.clean(jdbc);
    }

    @Test
    void failedCategorySaveRollsBackAlreadyMovedItineraries() {
        var source = categories.saveAndFlush(ItineraryCategory.builder().name("Source").active(true).build());
        var replacement = categories.saveAndFlush(ItineraryCategory.builder().name("Replacement").active(true).build());
        var owner = users.saveAndFlush(User.builder().username("rollback_owner").password("test-only-hash")
                .email("rollback@example.invalid").fullName("Owner").role(Role.USER)
                .status(UserStatus.ACTIVE).emailVerified(true).build());
        var trip = itineraries.saveAndFlush(Itinerary.builder().user(owner).category(source)
                .title("Retain original category").location("Hanoi").totalDays(1).build());
        doAnswer(invocation -> {
            assertEquals(replacement.getCategoryId(), jdbc.queryForObject(
                    "select category_id from itineraries where itinerary_id=?", Long.class, trip.getItineraryId()));
            throw new DataIntegrityViolationException("Simulated final write failure");
        }).when(categories).save(argThat(category -> category != null
                        && source.getCategoryId().equals(category.getCategoryId())));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.deactivate(source.getCategoryId(), replacement.getCategoryId()));

        assertEquals(source.getCategoryId(), jdbc.queryForObject(
                "select category_id from itineraries where itinerary_id=?", Long.class, trip.getItineraryId()));
        assertTrue(Boolean.TRUE.equals(jdbc.queryForObject(
                "select is_active from itinerary_categories where category_id=?", Boolean.class, source.getCategoryId())));
    }
}
