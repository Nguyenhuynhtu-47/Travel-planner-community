package Travel_Planner.Travel_Planner.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class SaveItineraryCategoryRequest {
    @NotBlank(message = "Tên danh mục không được để trống")
    @Size(max = 100, message = "Tên danh mục tối đa 100 ký tự")
    private String name;

    @Size(max = 500, message = "Mô tả danh mục tối đa 500 ký tự")
    private String description;

    @Size(max = 100, message = "Mã icon tối đa 100 ký tự")
    private String iconCode;
}
