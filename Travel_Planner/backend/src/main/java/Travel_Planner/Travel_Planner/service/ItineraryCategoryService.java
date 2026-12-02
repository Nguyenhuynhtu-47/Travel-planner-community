package Travel_Planner.Travel_Planner.service;

import Travel_Planner.Travel_Planner.dto.request.SaveItineraryCategoryRequest;
import Travel_Planner.Travel_Planner.dto.response.ItineraryCategoryResponse;
import org.springframework.data.domain.Page;

public interface ItineraryCategoryService {
    Page<ItineraryCategoryResponse> listAdmin(String query, String status, int page, int size);
    java.util.List<ItineraryCategoryResponse> listActive();
    ItineraryCategoryResponse create(SaveItineraryCategoryRequest request);
    ItineraryCategoryResponse update(Long id, SaveItineraryCategoryRequest request);
    ItineraryCategoryResponse deactivate(Long id, Long replacementId);
    ItineraryCategoryResponse activate(Long id);
}
