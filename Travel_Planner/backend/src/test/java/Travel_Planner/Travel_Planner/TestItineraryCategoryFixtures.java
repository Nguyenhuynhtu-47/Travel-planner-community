package Travel_Planner.Travel_Planner;

import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;

import java.util.List;

final class TestItineraryCategoryFixtures {
    private static final List<String> DEFAULT_NAMES = List.of(
            "Nghỉ dưỡng", "Khám phá thiên nhiên", "Ẩm thực", "Văn hóa – lịch sử", "Mua sắm",
            "Phiêu lưu – mạo hiểm", "Tâm linh", "Giải trí", "Khác");

    private TestItineraryCategoryFixtures() { }

    static void ensureDefaultCategories(ItineraryCategoryRepository repository) {
        for (String name : DEFAULT_NAMES) {
            if (!repository.existsByNameIgnoreCase(name)) {
                repository.save(ItineraryCategory.builder().name(name).active(true).build());
            }
        }
    }
}
