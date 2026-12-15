package Travel_Planner.Travel_Planner.controller;

import Travel_Planner.Travel_Planner.dto.request.SaveItineraryCategoryRequest;
import Travel_Planner.Travel_Planner.dto.response.ItineraryCategoryResponse;
import Travel_Planner.Travel_Planner.service.ItineraryCategoryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/itinerary-categories")
public class ItineraryCategoryController {
    private final ItineraryCategoryService service;
    public ItineraryCategoryController(ItineraryCategoryService service) { this.service = service; }

    @GetMapping
    public List<ItineraryCategoryResponse> active() { return service.listActive(); }

    @GetMapping("/admin") @PreAuthorize("hasRole('ADMIN')")
    public Page<ItineraryCategoryResponse> adminList(@RequestParam(required = false) String query,
            @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) { return service.listAdmin(query, status, page, size); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public ItineraryCategoryResponse create(@Valid @RequestBody SaveItineraryCategoryRequest request) { return service.create(request); }

    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN')")
    public ItineraryCategoryResponse update(@PathVariable Long id, @Valid @RequestBody SaveItineraryCategoryRequest request) { return service.update(id, request); }

    @PostMapping("/{id}/deactivate") @PreAuthorize("hasRole('ADMIN')")
    public ItineraryCategoryResponse deactivate(@PathVariable Long id, @RequestParam(required = false) Long replacementCategoryId) {
        return service.deactivate(id, replacementCategoryId);
    }

    @PostMapping("/{id}/activate") @PreAuthorize("hasRole('ADMIN')")
    public ItineraryCategoryResponse activate(@PathVariable Long id) { return service.activate(id); }
}
