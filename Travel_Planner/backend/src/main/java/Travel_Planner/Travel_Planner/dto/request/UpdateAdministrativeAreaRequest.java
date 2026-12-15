package Travel_Planner.Travel_Planner.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateAdministrativeAreaRequest(
        @NotBlank @Size(max = 150) String name) {
}
