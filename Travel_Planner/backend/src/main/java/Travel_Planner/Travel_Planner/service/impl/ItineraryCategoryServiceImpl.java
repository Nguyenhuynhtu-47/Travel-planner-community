package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.dto.request.SaveItineraryCategoryRequest;
import Travel_Planner.Travel_Planner.dto.response.ItineraryCategoryResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.model.enums.ItineraryCategoryIconCode;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.ItineraryRepository;
import Travel_Planner.Travel_Planner.service.ItineraryCategoryService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ItineraryCategoryServiceImpl implements ItineraryCategoryService {
    private final ItineraryCategoryRepository categories;
    private final ItineraryRepository itineraries;

    public ItineraryCategoryServiceImpl(ItineraryCategoryRepository categories, ItineraryRepository itineraries) {
        this.categories = categories;
        this.itineraries = itineraries;
    }

    @Override @Transactional(readOnly = true)
    public Page<ItineraryCategoryResponse> listAdmin(String query, String status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Map<Long, Long> counts = itineraries.countItinerariesByCategory().stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ItineraryCategory> found = categories.findAllByOrderByNameAsc().stream()
                .filter(c -> term.isEmpty() || c.getName().toLowerCase(Locale.ROOT).contains(term))
                .filter(c -> status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                        || ("ACTIVE".equalsIgnoreCase(status) == Boolean.TRUE.equals(c.getActive())))
                .sorted(Comparator.comparingInt((ItineraryCategory category) -> otherCategoryOrder(category)))
                .toList();
        int from = Math.min((int) pageable.getOffset(), found.size());
        int to = Math.min(from + pageable.getPageSize(), found.size());
        return new PageImpl<>(found.subList(from, to).stream().map(c -> response(c, counts.getOrDefault(c.getCategoryId(), 0L))).toList(),
                pageable, found.size());
    }

    @Override @Transactional(readOnly = true)
    public List<ItineraryCategoryResponse> listActive() {
        return categories.findByActiveTrueOrderByNameAsc().stream()
                .sorted(Comparator.comparingInt((ItineraryCategory category) -> otherCategoryOrder(category)))
                .map(c -> response(c, null))
                .toList();
    }

    @Override @Transactional
    public ItineraryCategoryResponse create(SaveItineraryCategoryRequest request) {
        String name = normalize(request.getName());
        ensureUnique(name, null);
        String iconCode = normalizeIconCode(request.getIconCode(), "category");
        ItineraryCategory category = ItineraryCategory.builder().name(name)
                .description(normalizeNullable(request.getDescription())).iconCode(iconCode).active(true).build();
        try { return response(categories.saveAndFlush(category), 0L); }
        catch (DataIntegrityViolationException ex) { throw new BadRequestException("Tên danh mục đã tồn tại"); }
    }

    @Override @Transactional
    public ItineraryCategoryResponse update(Long id, SaveItineraryCategoryRequest request) {
        ItineraryCategory category = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục lịch trình"));
        String name = normalize(request.getName());
        ensureUnique(name, id);
        category.setName(name);
        category.setDescription(normalizeNullable(request.getDescription()));
        if (request.getIconCode() != null) {
            category.setIconCode(normalizeIconCode(request.getIconCode(), "category"));
        }
        try { return response(categories.saveAndFlush(category), itineraries.countByCategory_CategoryId(id)); }
        catch (DataIntegrityViolationException ex) { throw new BadRequestException("Tên danh mục đã tồn tại"); }
    }

    @Override @Transactional
    public ItineraryCategoryResponse deactivate(Long id, Long replacementId) {
        ItineraryCategory source = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục lịch trình"));
        if (!Boolean.TRUE.equals(source.getActive())) throw new BadRequestException("Danh mục đã ngừng hoạt động");
        ItineraryCategory replacement = null;
        if (replacementId != null) {
            replacement = categories.findByIdForUpdate(replacementId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục thay thế"));
            if (replacementId.equals(id) || !Boolean.TRUE.equals(replacement.getActive()))
                throw new BadRequestException("Danh mục thay thế phải khác danh mục nguồn và đang hoạt động");
        }
        long count = itineraries.countByCategory_CategoryId(id);
        if (count > 0 && replacement == null)
            throw new BadRequestException("Cần chọn danh mục thay thế cho " + count + " lịch trình");
        if (count > 0) {
            int moved = itineraries.moveCategoryItineraries(id, replacement);
            if (moved != count) throw new BadRequestException("Dữ liệu lịch trình đã thay đổi, vui lòng tải lại và thử lại");
        }
        source.setActive(false);
        long activeCount = categories.findByActiveTrueOrderByNameAsc().stream().filter(c -> !c.getCategoryId().equals(id)).count();
        if (activeCount == 0) throw new BadRequestException("Không thể ngừng hoạt động danh mục cuối cùng");
        return response(categories.save(source), 0L);
    }

    @Override @Transactional
    public ItineraryCategoryResponse activate(Long id) {
        ItineraryCategory category = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục lịch trình"));
        category.setActive(true);
        return response(categories.save(category), itineraries.countByCategory_CategoryId(id));
    }

    private void ensureUnique(String name, Long exceptId) {
        boolean exists = exceptId == null ? categories.existsByNameIgnoreCase(name)
                : categories.existsByNameIgnoreCaseAndCategoryIdNot(name, exceptId);
        if (exists) throw new BadRequestException("Tên danh mục đã tồn tại");
    }
    private String normalize(String value) {
        if (value == null || value.trim().isEmpty()) throw new BadRequestException("Tên danh mục không được để trống");
        return value.trim();
    }
    private String normalizeNullable(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private String normalizeIconCode(String value, String fallback) {
        String code = value == null || value.isBlank() ? fallback : value.trim();
        if (!ItineraryCategoryIconCode.supports(code)) {
            throw new BadRequestException("Mã icon danh mục không được hỗ trợ: " + code);
        }
        return code;
    }

    private String safeIconCode(String value) {
        return ItineraryCategoryIconCode.supports(value) ? value : "category";
    }

    private ItineraryCategoryResponse response(ItineraryCategory c, Long count) {
        return ItineraryCategoryResponse.builder().categoryId(c.getCategoryId()).name(c.getName())
                .description(c.getDescription()).iconCode(safeIconCode(c.getIconCode()))
                .active(c.getActive()).itineraryCount(count)
                .createdAt(c.getCreatedAt()).updatedAt(c.getUpdatedAt()).build();
    }

    private static int otherCategoryOrder(ItineraryCategory category) {
        String name = category.getName();
        return name != null && ("Khác".equalsIgnoreCase(name.trim())
                || "Other".equalsIgnoreCase(name.trim())) ? 1 : 0;
    }
}
