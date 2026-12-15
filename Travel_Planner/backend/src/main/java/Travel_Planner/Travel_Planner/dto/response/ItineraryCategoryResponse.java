package Travel_Planner.Travel_Planner.dto.response;

import lombok.Builder;
import lombok.Getter;
import java.time.LocalDateTime;

@Getter @Builder
public class ItineraryCategoryResponse {
    private Long categoryId;
    private String name;
    private String description;
    private String iconCode;
    private Boolean active;
    private Long itineraryCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
