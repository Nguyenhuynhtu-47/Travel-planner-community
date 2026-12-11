package Travel_Planner.Travel_Planner.dto.request;

import Travel_Planner.Travel_Planner.model.enums.ReportStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResolveReportRequest {
    private ReportStatus resolution;
    private ReportStatus status;

    @Size(max = 255, message = "Lý do kiểm duyệt tối đa 255 ký tự")
    private String moderationReason;
}
