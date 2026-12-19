package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.service.PlaceNormalizationService;
import Travel_Planner.Travel_Planner.service.impl.PlaceNormalizationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** BR-chuẩn hóa địa điểm — text/địa chỉ Việt Nam, tên ghép được bảo vệ, tách nhánh chuỗi và điểm tương trùng. */
public class PlaceNormalizationServiceTest {

    private PlaceNormalizationService normalizationService;

    @BeforeEach
    void setUp() {
        normalizationService = new PlaceNormalizationServiceImpl();
    }

    @Test
    @DisplayName("TC-UNIT-PL-31: normalizeText — chuỗi đầu vào: bỏ dấu, lowercase, xóa ký tự đặc biệt; rỗng/null → chuỗi rỗng")
    void normalizeTextStripsDiacriticsCaseAndSpecialCharacters() {
        // Bước 1: tên riêng có dấu
        assertEquals("chua mot cot", normalizationService.normalizeText("Chùa Một Cột"), "TC-UNIT-PL-31 bước 1");
        assertEquals("ho hoan kiem pho co ha noi", normalizationService.normalizeText("Hồ Hoàn Kiếm & Phố Cổ Hà Nội"));
        assertEquals("ba na hills da nang", normalizationService.normalizeText("Bà Nà Hills, Đà Nẵng!"));
        assertEquals("dinh fansipan", normalizationService.normalizeText("Đỉnh Fansipan"));

        // Bước 2: input biên
        assertEquals("", normalizationService.normalizeText("   "), "TC-UNIT-PL-31 bước 2");
        assertEquals("", normalizationService.normalizeText(null));
    }

    @Test
    @DisplayName("TC-UNIT-PL-32: normalizeAddress — địa chỉ viết tắt: P./Q./TP. → Phường/Quận/TP. Hồ Chí Minh, giữ tên thành phố trực thuộc")
    void normalizeAddressStandardizesVietnameseAbbreviations() {
        // Bước 1: viết tắt Phường/Quận/Thành phố
        String addr1 = normalizationService.normalizeAddress("123 Nguyễn Huệ, P. Bến Nghé, Q.1, TP.HCM");
        assertTrue(addr1.contains("Quận 1"), "TC-UNIT-PL-32 bước 1: 'Q.1' phải mở rộng thành 'Quận 1'");
        assertTrue(addr1.contains("Phường Bến Nghé"));
        assertTrue(addr1.contains("TP. Hồ Chí Minh"));

        // Bước 2: 'TP Hà Nội' và 'TP. Đà Nẵng' vẫn nhận diện được thành phố
        String addr2 = normalizationService.normalizeAddress("58 Quốc Tử Giám, Đống Đa, TP Hà Nội");
        assertTrue(addr2.contains("Hà Nội"), "TC-UNIT-PL-32 bước 2");

        String addr3 = normalizationService.normalizeAddress("Bà Nà, TP. Đà Nẵng");
        assertTrue(addr3.contains("Đà Nẵng"), "TC-UNIT-PL-32 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-PL-33: isProtectedCompoundName — tên ghép đã từ điển hóa: danh lam thắng cảnh được bảo vệ, quán/store thường thì không")
    void detectsProtectedCompoundPlaceNames() {
        // Bước 1: tên ghép được bảo vệ khỏi biến đổi
        assertTrue(normalizationService.isProtectedCompoundName("Hồ Hoàn Kiếm"), "TC-UNIT-PL-33 bước 1");
        assertTrue(normalizationService.isProtectedCompoundName("Vịnh Hạ Long"));
        assertTrue(normalizationService.isProtectedCompoundName("Bà Nà Hills"));
        assertTrue(normalizationService.isProtectedCompoundName("Đỉnh Fansipan"));
        assertTrue(normalizationService.isProtectedCompoundName("Chùa Một Cột"));

        // Bước 2: tên thương mại thường không thuộc danh sách bảo vệ
        assertFalse(normalizationService.isProtectedCompoundName("Quán cơm bình dân"), "TC-UNIT-PL-33 bước 2");
        assertFalse(normalizationService.isProtectedCompoundName("Khách sạn Ánh Dương"));
    }

    @Test
    @DisplayName("TC-UNIT-PL-34: isDifferentBranch — cùng thương hiệu chuỗi: khác số nhà hoặc cách 450m → nhánh khác; cùng địa chỉ và gần nhau → cùng nơi")
    void separatesChainBranchesButKeepsSameVenue() {
        // Bước 1: hai nhánh cách 450m -> nhánh khác nhau
        boolean different1 = normalizationService.isDifferentBranch(
                "Highlands Coffee - Nhà Hát Lớn",
                "Highlands Coffee - Hàm Cá Mập",
                "1 Tràng Tiền, Hoàn Kiếm",
                "1 Đinh Tiên Hoàng, Hoàn Kiếm",
                450.0
        );
        assertTrue(different1, "TC-UNIT-PL-34 bước 1: nhánh chuỗi cách 450m phải được coi là khác nhau");

        // Bước 2: cùng thương hiệu, khác số nhà dù gần nhau -> vẫn khác nhánh
        boolean different2 = normalizationService.isDifferentBranch(
                "Circle K",
                "Circle K",
                "12 Bát Đàn, Hoàn Kiếm",
                "45 Hàng Gai, Hoàn Kiếm",
                80.0
        );
        assertTrue(different2, "TC-UNIT-PL-34 bước 2: khác số nhà phải là nhánh khác");

        // Bước 3: cửa hàng địa phương không phải chuỗi, cùng địa chỉ, cách 10m -> cùng một nơi
        boolean samePlace = normalizationService.isDifferentBranch(
                "Nhà sách Tiền Phong",
                "Nhà sách Tiền Phong",
                "175 Nguyễn Thái Học",
                "175 Nguyễn Thái Học",
                10.0
        );
        assertFalse(samePlace, "TC-UNIT-PL-34 bước 3: cùng địa chỉ thì không phải nhánh khác");
    }

    @Test
    @DisplayName("TC-UNIT-PL-35: calculateMatchConfidence — so khớp ứng viên: trùng tên + ~1m → ≥0.85; doanh nghiệp khác hoặc >300m → 0.0")
    void calculateMatchConfidenceSpansHighMatchToZero() {
        // Bước 1: tên khớp gần tuyệt đối + lệch ~1m -> confidence cao
        Place existing = Place.builder()
                .placeId(10L)
                .name("Chùa Một Cột")
                .address("Ba Đình, Hà Nội")
                .latitude(new BigDecimal("21.0358000"))
                .longitude(new BigDecimal("105.8335000"))
                .category(PlaceCategory.ATTRACTION)
                .build();

        double high = normalizationService.calculateMatchConfidence(
                existing,
                "Chùa Một Cột (Hà Nội)",
                "Đội Cấn, Ba Đình, Hà Nội",
                new BigDecimal("21.0358100"), // ~1 meter apart
                new BigDecimal("105.8335200"),
                PlaceCategory.ATTRACTION
        );
        assertTrue(high >= 0.85, "TC-UNIT-PL-35 bước 1: venue khớp gần phải ≥ 0.85, actual: " + high);

        // Bước 2: hai doanh nghiệp hoàn toàn khác nhau dù chỉ cách 15m -> 0.0
        Place other = Place.builder()
                .placeId(20L)
                .name("Tiệm Vàng Mi Hồng")
                .address("306 Bùi Hữu Nghĩa, Bình Thạnh")
                .latitude(new BigDecimal("10.8012000"))
                .longitude(new BigDecimal("106.6975000"))
                .category(PlaceCategory.SHOPPING)
                .build();

        double distinct = normalizationService.calculateMatchConfidence(
                other,
                "Quán Phở Hòa",
                "308 Bùi Hữu Nghĩa, Bình Thạnh",
                new BigDecimal("10.8012100"),
                new BigDecimal("106.6975200"),
                PlaceCategory.RESTAURANT
        );
        assertEquals(0.0, distinct, "TC-UNIT-PL-35 bước 2: doanh nghiệp gần nhau nhưng khác phải 0.0 để chống gộp nhầm");

        // Bước 3: cùng tên nhưng cách nhau ~700m -> 0.0
        Place museum = Place.builder()
                .placeId(30L)
                .name("Bảo tàng Chứng tích Chiến tranh")
                .address("28 Võ Văn Tần, Quận 3")
                .latitude(new BigDecimal("10.7794000"))
                .longitude(new BigDecimal("106.6923000"))
                .category(PlaceCategory.ATTRACTION)
                .build();

        double far = normalizationService.calculateMatchConfidence(
                museum,
                "Bảo tàng Chứng tích Chiến tranh",
                "Quận 3, TP. Hồ Chí Minh",
                new BigDecimal("10.7850000"), // ~700 meters away
                new BigDecimal("106.6990000"),
                PlaceCategory.ATTRACTION
        );
        assertEquals(0.0, far, "TC-UNIT-PL-35 bước 3: khoảng cách > 300m phải cho 0.0");
    }

    @Test
    @DisplayName("TC-UNIT-PL-36: mapProviderCategory — type thô của provider: tourism/amenity/shop/leisure → PlaceCategory chuẩn, lạ → OTHER")
    void mapProviderCategoryToCanonicalPlaceCategory() {
        // Bước 1: ánh xạ các loại phổ biến
        assertEquals(PlaceCategory.ATTRACTION, normalizationService.mapProviderCategory("tourism", "museum"),
                "TC-UNIT-PL-36 bước 1");
        assertEquals(PlaceCategory.ATTRACTION, normalizationService.mapProviderCategory("historic", "monument"));
        assertEquals(PlaceCategory.RESTAURANT, normalizationService.mapProviderCategory("amenity", "restaurant"));
        assertEquals(PlaceCategory.CAFE, normalizationService.mapProviderCategory("amenity", "cafe"));
        assertEquals(PlaceCategory.HOTEL, normalizationService.mapProviderCategory("tourism", "hotel"));
        assertEquals(PlaceCategory.SHOPPING, normalizationService.mapProviderCategory("shop", "supermarket"));
        assertEquals(PlaceCategory.ENTERTAINMENT, normalizationService.mapProviderCategory("leisure", "theme_park"));

        // Bước 2: loại lạfallback OTHER
        assertEquals(PlaceCategory.OTHER, normalizationService.mapProviderCategory("unknown", "misc"),
                "TC-UNIT-PL-36 bước 2");
    }
}
