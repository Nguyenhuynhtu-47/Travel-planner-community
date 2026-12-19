package Travel_Planner.Travel_Planner.unit.service.itinerary;

import Travel_Planner.Travel_Planner.dto.request.SaveItineraryCategoryRequest;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.service.impl.ItineraryCategoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Danh mục lịch trình: danh sách admin, vòng đời activate/deactivate với di dời lịch trình, icon code, thứ tự "Khác". */
@ExtendWith(MockitoExtension.class)
class ItineraryCategoryServiceTest {

    @Mock private ItineraryCategoryRepository categories;
    @Mock private ItineraryRepository itineraries;

    private ItineraryCategoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ItineraryCategoryServiceImpl(categories, itineraries);
    }

    private ItineraryCategory category(Long id, boolean active) {
        return ItineraryCategory.builder().categoryId(id).name("Category " + id)
                .active(active).build();
    }

    @Test
    @DisplayName("TC-UNIT-ITN-21: Danh sách admin — chuẩn hóa từ khóa/tỷ lệ trang và bộ đếm sử dụng, lọc theo trạng thái; danh mục \"Khác\" luôn xếp sau cùng mọi trang")
    void adminListFilteringAndOtherCategoryOrdering() {
        // Bước 1: " NATURE " + ACTIVE -> khớp 1 phần tử size kẹp 100, itineraryCount từ batch count
        ItineraryCategory active = category(1L, true);
        active.setName("Nature");
        ItineraryCategory inactive = category(2L, false);
        inactive.setName("Culture");
        when(categories.findAllByOrderByNameAsc()).thenReturn(List.of(inactive, active));
        when(itineraries.countItinerariesByCategory()).thenReturn(java.util.Collections.singletonList(new Object[]{1L, 4L}));
        var matched = service.listAdmin(" NATURE ", "ACTIVE", -1, 500);
        assertEquals(1, matched.getTotalElements(), "TC-UNIT-ITN-21 bước 1");
        assertEquals(100, matched.getSize());
        assertEquals(4L, matched.getContent().getFirst().getItineraryCount());
        assertEquals(2L, service.listAdmin(null, "INACTIVE", 0, 10).getContent().getFirst().getCategoryId());
        assertTrue(service.listAdmin(null, "ALL", 20, 1).isEmpty());

        // Bước 2: "Khác" bị đẩy xuống trang cuối sau khi xếp hạng theo tên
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
        assertEquals(2, firstPage.getContent().size(), "TC-UNIT-ITN-21 bước 2");
        assertFalse(firstPage.getContent().stream().anyMatch(item -> "Khác".equals(item.getName())));
        assertEquals("Khác", lastPage.getContent().getFirst().getName());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-22: Ngừng hoạt động — có danh mục thay thế: di dời toàn bộ lịch trình TRƯỚC khi tắt danh mục nguồn rồi mới lưu")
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

        assertFalse(source.getActive(), "TC-UNIT-ITN-22 bước 1");
        assertEquals(1L, result.getCategoryId());
        var order = inOrder(itineraries, categories);
        order.verify(itineraries).moveCategoryItineraries(1L, replacement);
        order.verify(categories).save(source);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-23: Ngừng hoạt động — mọi ca lỗi chặn ghi: nguồn/thay thế missing 404, tự thay mình và thiếu thay thế khi còn lịch trình 400, thay thế không active 400, di dời lệch số 400, danh mục cuối cùng 400 — nguồn không bao giờ bị lưu tắt")
    void deactivateRejectsInvalidStatesWithoutWrites() {
        // Bước 1: nguồn không tồn tại -> 404, không truy vấn di dời, không lưu
        assertThrows(ResourceNotFoundException.class, () -> service.deactivate(99L, 2L), "TC-UNIT-ITN-23 bước 1");
        verifyNoInteractions(itineraries);
        verify(categories, never()).save(any());

        // Bước 2: danh mục thay thế không tồn tại -> 404, nguồn vẫn active
        var source = category(1L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        assertThrows(ResourceNotFoundException.class, () -> service.deactivate(1L, 99L), "TC-UNIT-ITN-23 bước 2");
        assertTrue(source.getActive());
        verifyNoInteractions(itineraries);

        // Bước 3: nguồn tự thay chính mình -> 400, không di dời
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 1L), "TC-UNIT-ITN-23 bước 3");
        verifyNoInteractions(itineraries);

        // Bước 4: còn lịch trình mà không chọn danh mục thay thế -> 400
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(category(1L, true)));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(2L);
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, null), "TC-UNIT-ITN-23 bước 4");
        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());

        // Bước 5: danh mục thay thế đã ngừng hoạt động -> 400, không di dời
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(category(1L, true)));
        when(categories.findByIdForUpdate(2L)).thenReturn(Optional.of(category(2L, false)));
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 2L), "TC-UNIT-ITN-23 bước 5");
        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());

        // Bước 6: di dời không đủ số lượng (dữ liệu đổi giữa chừng) -> 400, nguồn vẫn active, không lưu
        ItineraryCategory partialSource = category(1L, true);
        ItineraryCategory partialReplacement = category(2L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(partialSource));
        when(categories.findByIdForUpdate(2L)).thenReturn(Optional.of(partialReplacement));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(3L);
        when(itineraries.moveCategoryItineraries(1L, partialReplacement)).thenReturn(2);
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, 2L), "TC-UNIT-ITN-23 bước 6");
        assertTrue(partialSource.getActive(), "A partial transfer must not disable the source category");
        verify(categories, never()).save(partialSource);

        // Bước 7: là danh mục active cuối cùng -> 400, không lưu
        ItineraryCategory lastSource = category(1L, true);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(lastSource));
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(0L);
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of());
        assertThrows(BadRequestException.class, () -> service.deactivate(1L, null), "TC-UNIT-ITN-23 bước 7");
        verify(categories, never()).save(lastSource);

        verify(categories, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-24: Kích hoạt danh mục — bật lại active và giữ nguyên bộ đếm lịch trình đã gán, không di dời")
    void activatingCategoryKeepsItsAssignmentCount() {
        var source = category(1L, false);
        when(categories.findByIdForUpdate(1L)).thenReturn(Optional.of(source));
        when(categories.save(source)).thenReturn(source);
        when(itineraries.countByCategory_CategoryId(1L)).thenReturn(4L);

        var response = service.activate(1L);

        assertTrue(source.getActive(), "TC-UNIT-ITN-24 bước 1");
        assertEquals(4L, response.getItineraryCount());
        verify(itineraries, never()).moveCategoryItineraries(anyLong(), any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-25: Tạo danh mục — chặn icon không hỗ trợ và tên trùng (bỏ qua hoa thường) trước khi ghi; icon hợp lệ được lưu nguyên vẹn, thiếu icon mặc định \"category\" cho client legacy")
    void createValidatesIconAndUniqueNameThenPersists() {
        // Bước 1: icon không nằm trong danh mục hỗ trợ -> 400, không ghi
        SaveItineraryCategoryRequest badIcon = new SaveItineraryCategoryRequest();
        badIcon.setName("Unsupported icon");
        badIcon.setIconCode("not-a-real-icon");
        assertThrows(BadRequestException.class, () -> service.create(badIcon), "TC-UNIT-ITN-25 bước 1");
        verify(categories, never()).saveAndFlush(any());

        // Bước 2: tên trùng sau chuẩn hóa khoảng trắng (ignore case) -> 400, không ghi
        SaveItineraryCategoryRequest duplicate = new SaveItineraryCategoryRequest();
        duplicate.setName("  Beach  ");
        when(categories.existsByNameIgnoreCase("Beach")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.create(duplicate), "TC-UNIT-ITN-25 bước 2");
        verify(categories, never()).saveAndFlush(any());

        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Bước 3: icon hợp lệ được lưu và trả về đúng mã
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName("Food");
        request.setIconCode("restaurant");
        var response = service.create(request);
        assertEquals("restaurant", response.getIconCode(), "TC-UNIT-ITN-25 bước 3");
        verify(categories).saveAndFlush(argThat(category -> "restaurant".equals(category.getIconCode())));

        // Bước 4: client legacy bỏ trống icon -> mặc định "category"
        SaveItineraryCategoryRequest legacy = new SaveItineraryCategoryRequest();
        legacy.setName("New category");
        var legacyResponse = service.create(legacy);
        assertEquals("category", legacyResponse.getIconCode(), "TC-UNIT-ITN-25 bước 4");
        verify(categories, times(2)).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-26: Cập nhật danh mục — icon mới được lưu và hoàn trả kèm bộ đếm lịch trình; client legacy bỏ trống trường icon thì giữ icon hiện có")
    void updatePersistsIconAndPreservesLegacyValue() {
        when(categories.saveAndFlush(any(ItineraryCategory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Bước 1: đổi icon sang "mountain" — entity và response đều nhận giá trị mới
        ItineraryCategory category = category(12L, true);
        category.setIconCode("category");
        SaveItineraryCategoryRequest request = new SaveItineraryCategoryRequest();
        request.setName(category.getName());
        request.setIconCode("mountain");
        when(categories.findByIdForUpdate(12L)).thenReturn(Optional.of(category));
        when(itineraries.countByCategory_CategoryId(12L)).thenReturn(4L);
        var response = service.update(12L, request);
        assertEquals("mountain", category.getIconCode(), "TC-UNIT-ITN-26 bước 1");
        assertEquals("mountain", response.getIconCode());
        assertEquals(4L, response.getItineraryCount());

        // Bước 2: request legacy không gửi icon -> giữ "restaurant" đang có
        ItineraryCategory legacy = category(13L, true);
        legacy.setIconCode("restaurant");
        SaveItineraryCategoryRequest legacyRequest = new SaveItineraryCategoryRequest();
        legacyRequest.setName(legacy.getName());
        when(categories.findByIdForUpdate(13L)).thenReturn(Optional.of(legacy));
        when(itineraries.countByCategory_CategoryId(13L)).thenReturn(0L);
        var legacyResponse = service.update(13L, legacyRequest);
        assertEquals("restaurant", legacyResponse.getIconCode(), "TC-UNIT-ITN-26 bước 2");
    }

    @Test
    @DisplayName("TC-UNIT-ITN-27: Danh sách active — hoàn trả iconCode kèm fallback an toàn \"category\" cho dòng legacy null; mobile xếp \"Khác\" xuống cuối sau các danh mục khác")
    void activeListIconFallbackAndOtherOrdering() {
        // Bước 1: dòng legacy iconCode null -> response fallback "category"
        ItineraryCategory legacy = category(14L, true);
        legacy.setIconCode(null);
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(legacy));
        var response = service.listActive().get(0);
        assertEquals("category", response.getIconCode(), "TC-UNIT-ITN-27 bước 1");

        // Bước 2: "Khác" được đẩy xuống cuối danh sách cho luồng tạo lịch trình mobile
        ItineraryCategory other = category(3L, true);
        other.setName("Khác");
        ItineraryCategory food = category(1L, true);
        food.setName("Ẩm thực");
        ItineraryCategory culture = category(2L, true);
        culture.setName("Văn hóa");
        when(categories.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(other, food, culture));
        var ordered = service.listActive();
        assertEquals(List.of("Ẩm thực", "Văn hóa", "Khác"),
                ordered.stream().map(item -> item.getName()).toList(), "TC-UNIT-ITN-27 bước 2");
    }
}
