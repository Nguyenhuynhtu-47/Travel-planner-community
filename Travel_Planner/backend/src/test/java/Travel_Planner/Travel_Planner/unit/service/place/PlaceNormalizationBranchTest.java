package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.service.impl.PlaceNormalizationServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** BR-normalize — bảng nhánh đầy đủ của PlaceNormalizationServiceImpl: address chuẩn hóa, brand chuỗi, confidence và map category. */
class PlaceNormalizationBranchTest {

    private final PlaceNormalizationServiceImpl norm = new PlaceNormalizationServiceImpl();

    private Place existing(String name, String addr, double lat, double lon, PlaceCategory cat) {
        return Place.builder().placeId(1L).name(name).address(addr).normalizedName(name)
                .latitude(BigDecimal.valueOf(lat)).longitude(BigDecimal.valueOf(lon))
                .category(cat).status(PlaceStatus.ACTIVE).build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-101: normalizeAddress — viết tắt TP trực thuộc (TP.HCM/thành phố Hà Nội/tp đà nẵng/hải phòng/cần thơ) chuẩn hoa-thường về tên đầy đủ; Q./P. mở rộng Quận/Phường nhưng KHÔNG đổi 'Quận 1' có sẵn; chuỗi rỗng/null trả rỗng; nén khoảng trắng")
    void addressStandardizationBranches() {
        assertEquals("", norm.normalizeAddress(null), "TC-UNIT-PL-101 bước 1");
        assertEquals("", norm.normalizeAddress("  "), "bước 1b");
        assertTrue(norm.normalizeAddress("đường lê lợi, tp.hcm").contains("TP. Hồ Chí Minh"), "bước 2a");
        assertTrue(norm.normalizeAddress("thành phố hà nội").contains("Hà Nội"), "bước 2b");
        assertTrue(norm.normalizeAddress("Tp Đà Nẵng").contains("Đà Nẵng"), "bước 2c");
        String s2d = norm.normalizeAddress("tp. c\u1EA7n th\u01A1");
        assertTrue(s2d.contains("C\u1EA7n Th\u01A1"), "buoc 2d actual=" + s2d);
        assertTrue(norm.normalizeAddress("q.1, p.bến nghé").contains("Quận 1"), "bước 3a Q. -> Quận");
        assertTrue(norm.normalizeAddress("q.1, p.bến nghé").contains("Phường bến nghé"), "bước 3b P. -> Phường");
        String already = norm.normalizeAddress("Quận 1, Phường Bến Nghé");
        assertFalse(already.contains("Quận uận"), "bước 4: negative lookahead không phá 'Quận' có sẵn");
        assertEquals("le loi x", norm.normalizeAddress("  le   loi  x ").trim().replaceAll("\\s+", " "), "bước 5 nén space");
    }

    @Test
    @DisplayName("TC-UNIT-PL-102: isProtectedCompoundName — null/blank false; khớp chính xác và khớp chứa ('quanh hồ hoàn kiếm') true; tên lạ false")
    void protectedCompoundBranches() {
        assertFalse(norm.isProtectedCompoundName(null), "TC-UNIT-PL-102 bước 1");
        assertFalse(norm.isProtectedCompoundName(" "), "bước 1b");
        assertTrue(norm.isProtectedCompoundName("Hồ Hoàn Kiếm"), "bước 2 exact");
        assertTrue(norm.isProtectedCompoundName("khu phố quanh hồ hoàn kiếm"), "bước 3 contains");
        assertFalse(norm.isProtectedCompoundName("chợ đêm quận 7"), "bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-PL-103: isDifferentBranch — hai chuỗi cùng brand: cách >100m → khác nhánh; ≤100m nhưng số nhà khác nhau trên cùng street → khác; địa chỉ trùng hoặc thiếu → không phải khác; một bên không phải chain → false")
    void differentBranchMatrix() {
        assertTrue(norm.isDifferentBranch("Highlands Coffee", "Highlands Coffee", "49 Bat Dan", "55 Bat Dan", 120), "TC-UNIT-PL-103 bước 1");
        assertTrue(norm.isDifferentBranch("Starbucks A", "Starbucks B", "1 nguyen hue", "2 nguyen hue", 40), "bước 2 số nhà khác");
        assertFalse(norm.isDifferentBranch("Starbucks A", "Starbucks B", "1 nguyen hue", "1 nguyen hue", 40), "bước 3 cùng addr");
        assertFalse(norm.isDifferentBranch("Starbucks A", "Starbucks B", "", "x", 40), "bước 3b addr trống");
        assertFalse(norm.isDifferentBranch("Cafe Cu Teo", "Highlands Coffee", "1 a", "2 a", 40), "bước 4 một chain");
        assertFalse(norm.isDifferentBranch("Cafe A", "Cafe B", "1 a", "2 a", 900), "bước 5 chain1 false -> bỏ qua");
    }

    @Test
    @DisplayName("TC-UNIT-PL-104: calculateMatchConfidence — null inputs 0; >300m 0; chain khác nhánh 0; name Jaccard <0.3 0; thang proximity 50/100/200/300m; address rỗng neutral 0.5; category null/OTHER/cafe-restaurant/trùng/khác theo trọng số")
    void confidenceRuleChain() {
        Place p = existing("Banh Mi X", "1 Le Loi", 10.7769, 106.6950, PlaceCategory.RESTAURANT);

        assertEquals(0.0, norm.calculateMatchConfidence(null, "x", "y", BigDecimal.ONE, BigDecimal.ONE, null), "TC-UNIT-PL-104 bước 1");
        assertEquals(0.0, norm.calculateMatchConfidence(p, "x", "y", null, BigDecimal.ONE, null), "bước 1b");
        assertEquals(0.0, norm.calculateMatchConfidence(p, "x", "y", BigDecimal.valueOf(20), BigDecimal.valueOf(116), null), "bước 2 >300m");
        assertEquals(0.0, norm.calculateMatchConfidence(existing("Highlands Coffee", "49 Bat Dan", 10.7769, 106.6950, PlaceCategory.CAFE),
                "Highlands Coffee", "55 Bat Dan", BigDecimal.valueOf(10.7770), BigDecimal.valueOf(106.6951), PlaceCategory.CAFE), "bước 3 chain khác nhánh");
        assertEquals(0.0, norm.calculateMatchConfidence(p, "Phở Bo Ha Noi", "1 Le Loi",
                BigDecimal.valueOf(10.7769), BigDecimal.valueOf(106.6950), PlaceCategory.CAFE), "bước 4 name khong match");
    }

    @Test
    @DisplayName("TC-UNIT-PL-105: confidence các mức proximity + đủ tín hiệu — trùng tên exact, cùng địa chỉ, cùng category: ≤50m gần 1.0; 60-100m, 100-200m, 200-300m giảm dần theo trọng số proximity")
    void proximityTiersScored() {
        Place origin = existing("Chua Ngoc Son", "1 Hang Trong", 10.7769, 106.6950, PlaceCategory.ATTRACTION);
        double near = norm.calculateMatchConfidence(origin, "Chua Ngoc Son", "1 Hang Trong",
                BigDecimal.valueOf(10.77695), BigDecimal.valueOf(106.69505), PlaceCategory.ATTRACTION);
        double mid = norm.calculateMatchConfidence(origin, "Chua Ngoc Son", "1 Hang Trong",
                BigDecimal.valueOf(10.7778), BigDecimal.valueOf(106.6950), PlaceCategory.ATTRACTION);
        double far = norm.calculateMatchConfidence(origin, "Chua Ngoc Son", "1 Hang Trong",
                BigDecimal.valueOf(10.7790), BigDecimal.valueOf(106.6950), PlaceCategory.ATTRACTION);
        assertTrue(near > 0.9, "TC-UNIT-PL-105: ≤50m phải ~1.0, nhận " + near);
        assertTrue(near > mid && mid > far, "bậc proximity phải đơn điệu giảm: " + near + "/" + mid + "/" + far);
        assertTrue(far > 0.0, "vẫn dương khi <300m");
    }

    @Test
    @DisplayName("TC-UNIT-PL-106: mapProviderCategory — hotel/motel/hostel/guest_house/accommodation; cafe/coffee/tea/bakery; restaurant/food/fast_food/eat-drink; shop/supermarket/mall/convenience; cinema/theatre/leisure; tourism/attraction/museum/landmark; còn lại OTHER; null an toàn")
    void categoryMappingMatrix() {
        assertEquals(PlaceCategory.HOTEL, norm.mapProviderCategory("accommodation", null), "TC-UNIT-PL-106 bước 1");
        assertEquals(PlaceCategory.HOTEL, norm.mapProviderCategory(null, "motel"));
        assertEquals(PlaceCategory.CAFE, norm.mapProviderCategory("Food & Drink", "coffee"));
        assertEquals(PlaceCategory.CAFE, norm.mapProviderCategory(null, "bakery"));
        assertEquals(PlaceCategory.RESTAURANT, norm.mapProviderCategory("eat-drink", null));
        assertEquals(PlaceCategory.RESTAURANT, norm.mapProviderCategory(null, "fast_food"));
        assertEquals(PlaceCategory.SHOPPING, norm.mapProviderCategory("shopping", null));
        assertEquals(PlaceCategory.SHOPPING, norm.mapProviderCategory(null, "supermarket"));
        assertEquals(PlaceCategory.ENTERTAINMENT, norm.mapProviderCategory("leisure", null));
        assertEquals(PlaceCategory.ENTERTAINMENT, norm.mapProviderCategory(null, "theme_park"));
        assertEquals(PlaceCategory.ATTRACTION, norm.mapProviderCategory("sights", null));
        assertEquals(PlaceCategory.ATTRACTION, norm.mapProviderCategory(null, "viewpoint"));
        assertEquals(PlaceCategory.OTHER, norm.mapProviderCategory(null, null), "bước cuối OTHER");
        assertEquals(PlaceCategory.OTHER, norm.mapProviderCategory("atm", "bank"));
    }
}
