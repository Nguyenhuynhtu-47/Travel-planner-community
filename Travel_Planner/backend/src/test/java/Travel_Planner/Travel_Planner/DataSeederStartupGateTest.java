package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.seeder.DataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

class DataSeederStartupGateTest {

    @Test
    void startupRunnerDoesNotOpenTransactionBeforeCheckingItsFeatureGate() throws Exception {
        assertNull(DataSeeder.class.getMethod("run", String[].class).getAnnotation(Transactional.class));
    }

    @Test
    void disabledStartupSeedingDoesNotWriteDefaultCategories() {
        ItineraryCategoryRepository categoryRepository = mock(ItineraryCategoryRepository.class);
        DataSeeder seeder = new DataSeeder(
                mock(org.springframework.security.crypto.password.PasswordEncoder.class),
                mock(UserRepository.class),
                mock(PlaceRepository.class),
                mock(PlaceProviderMappingRepository.class),
                mock(ItineraryRepository.class),
                mock(ItineraryDayRepository.class),
                mock(ActivityRepository.class),
                mock(RatingRepository.class),
                mock(CommentRepository.class),
                mock(FavoriteRepository.class),
                mock(SavedItineraryRepository.class),
                mock(FollowRepository.class),
                mock(ItineraryShareRepository.class),
                mock(OfflineDownloadRepository.class),
                mock(ItineraryPlaceRepository.class),
                categoryRepository);
        ReflectionTestUtils.setField(seeder, "seedEnabled", false);

        seeder.run();

        verifyNoInteractions(categoryRepository);
    }
}
