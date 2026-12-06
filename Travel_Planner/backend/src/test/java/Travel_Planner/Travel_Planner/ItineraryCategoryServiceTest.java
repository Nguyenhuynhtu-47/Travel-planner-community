package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.dto.request.SaveItineraryCategoryRequest;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.service.impl.ItineraryCategoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ItineraryCategoryServiceTest {
    @Mock private ItineraryCategoryRepository categories;
    @Mock private ItineraryRepository itineraries;

    private ItineraryCategoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ItineraryCategoryServiceImpl(categories, itineraries);
    }

    @Test
    void deactivateMovesItinerariesBeforeDisablingCategory() {
        ItineraryCategory source = category(1L, true);
        ItineraryCategory replacement = category(2L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        when(categories.findByIdForUpdate(2L)).thenReturn(Optional.of(replacement));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(3L);
        when(itineraries.moveCategoryItineraries(1L, replacement)).thenReturn(3);
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(source, replacement));
        when(categories.save(source)).thenReturn(source);

        var result = service.deactivate(1L, 2L);

        assertFalse(source.getActive());
        assertEquals(1L, result.getCategoryId());
        verify(itineraries).moveCategoryItineraries(1L, replacement);
        verify(categories).save(source);
    }

    @Test
    void deactivateRejectsAssignedItinerariesWithoutReplacement() {
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(category(1L, true)));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(2L);

        assertThrows(BadRequestException.class, () -> service.deactivate(1L, null));

        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());
        verify(categories, never()).save(any());
    }

    @Test
    void deactivateRejectsInactiveReplacement() {
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(category(1L, true)));
        when(categories.findByIdForUpdate(2L)).thenReturn(Optional.of(category(2L, false)));

        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 2L));

        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());
    }

    @Test
    void deactivateRejectsLastActiveCategory() {
        ItineraryCategory source = category(1L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(0L);
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of());

        assertThrows(BadRequestException.class, () -> service.deactivate(1L, null));

        verify(categories, never()).save(source);
    }

    @Test
    void deactivateRejectsPartialReassignment() {
        ItineraryCategory source = category(1L, true);
        ItineraryCategory replacement = category(2L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        when(categories.findByIdForUpdate(2L)).thenReturn(Optional.of(replacement));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(3L);
        when(itineraries.moveCategoryItineraries(1L, replacement)).thenReturn(2);

        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 2L));

        verify(categories, never()).save(source);
    }

    @Test
    void createPersistsSupportedIconCode() {
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName("Food");
        request.setIconCode("restaurant");
        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(request);

        assertEquals("restaurant", response.getIconCode());
        verify(categories).saveAndFlush(argThat(category -> "restaurant".equals(category.getIconCode())));
    }

    @Test
    void createDefaultsMissingIconCodeForLegacyClients() {
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName("New category");
        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(request);

        assertEquals("category", response.getIconCode());
    }

    @Test
    void createRejectsUnsupportedIconCode() {
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName("Unsupported icon");
        request.setIconCode("not-a-real-icon");

        assertThrows(BadRequestException.class, () -> service.create(request));

        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void updatePersistsNewIconCodeAndReturnsIt() {
        ItineraryCategory category = category(12L, true);
        category.setIconCode("category");
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName(category.getName());
        request.setIconCode("mountain");
        when(categories.findByIdForUpdate(12L)).thenReturn(Optional.of(category));
        when(itineraries.countByCategory_CategoryId(12L)).thenReturn(4L);
        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.update(12L, request);

        assertEquals("mountain", category.getIconCode());
        assertEquals("mountain", response.getIconCode());
        assertEquals(4L, response.getItineraryCount());
    }

    @Test
    void updatePreservesExistingIconWhenLegacyClientOmitsField() {
        ItineraryCategory category = category(13L, true);
        category.setIconCode("restaurant");
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName(category.getName());
        when(categories.findByIdForUpdate(13L)).thenReturn(Optional.of(category));
        when(itineraries.countByCategory_CategoryId(13L)).thenReturn(0L);
        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.update(13L, request);

        assertEquals("restaurant", response.getIconCode());
    }

    @Test
    void activeResponseIncludesIconCodeAndSafeFallbackForLegacyRow() {
        ItineraryCategory legacy = category(14L, true);
        legacy.setIconCode(null);
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(legacy));

        var response = service.listActive().get(0);

        assertEquals("category", response.getIconCode());
    }

    @Test
    void createRejectsDuplicateNameIgnoringCase() {
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName("  Beach  ");
        when(categories.existsByNameIgnoreCase("Beach")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.create(request));

        verify(categories, never()).saveAndFlush(any());
    }

    private ItineraryCategory category(Long id, boolean active) {
        return ItineraryCategory.builder().categoryId(id).name("Category " + id)
                .active(active).build();
    }
}
