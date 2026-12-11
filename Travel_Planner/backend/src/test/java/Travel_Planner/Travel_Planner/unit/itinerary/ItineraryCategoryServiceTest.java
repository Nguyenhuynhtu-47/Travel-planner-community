package Travel_Planner.Travel_Planner.unit.itinerary;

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
    @Test
    void adminListFiltersNormalizedNameStatusAndPaginatesWithUsageCounts() {
        ItineraryCategory active = category(1L, true);
        active.setName("Nature");
        ItineraryCategory inactive = category(2L, false);
        inactive.setName("Culture");
        when(categories.findAllByOrderByNameAsc()).thenReturn(List.of(inactive, active));
        when(itineraries.countItinerariesByCategory()).thenReturn(java.util.Collections.singletonList(new Object[]{1L, 4L}));
        var matched = service.listAdmin(" NATURE ", "ACTIVE", -1, 500);
        assertEquals(1, matched.getTotalElements());
        assertEquals(100, matched.getSize());
        assertEquals(4L, matched.getContent().getFirst().getItineraryCount());
        assertEquals(2L, service.listAdmin(null, "INACTIVE", 0, 10).getContent().getFirst().getCategoryId());
        assertTrue(service.listAdmin(null, "ALL", 20, 1).isEmpty());
    }

    @Test
    void adminListKeepsOtherCategoryAfterAllPages() {
        ItineraryCategory other = category(3L, true);
        other.setName("Khác");
        ItineraryCategory culture = category(2L, true);
        culture.setName("Văn hóa");
        ItineraryCategory food = category(1L, true);
        food.setName("Ẩm thực");
        when(categories.findAllByOrderByNameAsc()).thenReturn(List.of(other, culture, food));
        when(itineraries.countItinerariesByCategory()).thenReturn(List.of());

        var firstPage = service.listAdmin(null, "ALL", 0, 2);
        var lastPage = service.listAdmin(null, "ALL", 1, 2);

        assertEquals(2, firstPage.getContent().size());
        assertFalse(firstPage.getContent().stream().anyMatch(item -> "Khác".equals(item.getName())));
        assertEquals("Khác", lastPage.getContent().getFirst().getName());
    }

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
        when(itineraries.moveCategoryItineraries(1L, replacement)).thenAnswer(call -> {
            assertTrue(source.getActive(), "Transfer must happen before the category is disabled");
            return 3;
        });
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(source, replacement));
        when(categories.save(source)).thenReturn(source);

        var result = service.deactivate(1L, 2L);

        assertFalse(source.getActive());
        assertEquals(1L, result.getCategoryId());
        var order = inOrder(itineraries, categories);
        order.verify(itineraries).moveCategoryItineraries(1L, replacement);
        order.verify(categories).save(source);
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
        assertTrue(source.getActive(), "A partial transfer must not disable the source category");
    }

    @Test void missingSourceCannotTriggerAnyTransfer() {
        assertThrows(Travel_Planner.Travel_Planner.exception.ResourceNotFoundException.class,
                () -> service.deactivate(99L, 2L));
        verifyNoInteractions(itineraries);
        verify(categories, never()).save(any());
    }

    @Test void missingReplacementKeepsSourceActive() {
        var source = category(1L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        assertThrows(Travel_Planner.Travel_Planner.exception.ResourceNotFoundException.class,
                () -> service.deactivate(1L, 99L));
        assertTrue(source.getActive());
        verifyNoInteractions(itineraries);
    }

    @Test void sourceCannotReplaceItself() {
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(category(1L, true)));
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 1L));
        verifyNoInteractions(itineraries);
    }

    @Test void activatingCategoryKeepsItsAssignmentCount() {
        var source = category(1L, false);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        when(categories.save(source)).thenReturn(source);
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(4L);
        var response = service.activate(1L);
        assertTrue(source.getActive());
        assertEquals(4L, response.getItineraryCount());
        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());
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
    void activeCategoryListPlacesOtherLastForMobileCreationAndFilters() {
        ItineraryCategory other = category(3L, true);
        other.setName("Khác");
        ItineraryCategory food = category(1L, true);
        food.setName("Ẩm thực");
        ItineraryCategory culture = category(2L, true);
        culture.setName("Văn hóa");
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(other, food, culture));

        var response = service.listActive();

        assertEquals(List.of("Ẩm thực", "Văn hóa", "Khác"),
                response.stream().map(item -> item.getName()).toList());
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
