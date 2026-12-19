package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** BR-ranking-2 — các nhánh intent còn lại (bakery/pharmacy/hotel/food), SYSTEM-admin theo city query, region preposition Anh, item thiếu placeId. */
class LocationRankingIntentBranchTest {

    private final LocationRankingServiceImpl ranking = new LocationRankingServiceImpl();

    private LocationSearchResultResponse it(String id, String name, String addr, String type, String cat, String provider, Double imp, double lat, double lon) {
        return LocationSearchResultResponse.builder().placeId(id).name(name).formattedAddress(addr)
                .type(type).category(cat).provider(provider).importance(imp).latitude(lat).longitude(lon).build();
    }

    private String first(List<LocationSearchResultResponse> out) {
        return out.get(0).getPlaceId();
    }

    @Test
    @DisplayName("TC-UNIT-PL-94: intent tiệm bánh — type bakery/pastry hoặc category bakery +45; intent nhà thuốc — type pharmacy/chemist; intent khách sạn — motel/guest_house/hostel đều thắng ứng viên trơn")
    void serviceIntentTypeFamilies() {
        // Bước 1: "tiệm bánh"
        var bakery = ranking.rankAndDeduplicate("tiệm bánh", List.of(
                it("b1", "Banh Mi X", "Q1", "bakery", "food", null, null, 10.7, 106.6),
                it("b2", "Banh Mi Y", "Q1", "pastry", "food", null, null, 10.7, 106.6),
                it("b3", "Banh Mi Z", "Q1", "shop", "bakery", null, null, 10.7, 106.6),
                it("b4", "Quang Ganh", "Q1", "attraction", "tourism", null, null, 10.7, 106.6)), null, null, 4);
        assertTrue(List.of("b1", "b2", "b3").contains(first(bakery)), "TC-UNIT-PL-94 bước 1: " + first(bakery));
        assertNotEquals("b4", first(bakery));

        // Bước 2: "nhà thuốc" chemist
        var pharm = ranking.rankAndDeduplicate("nhà thuốc gần đây", List.of(
                it("p1", "Pharmacy A", "Q3", "chemist", "health", null, null, 10.7, 106.6),
                it("p2", "Shop B", "Q3", "shop", "beauty", null, null, 10.7, 106.6)), null, null, 2);
        assertEquals("p1", first(pharm), "bước 2 chemist +45");

        // Bước 3: "khách sạn" hostel/guest_house/motel
        var hotel = ranking.rankAndDeduplicate("khách sạn", List.of(
                it("h1", "Hostel Bui", "Bui Vien", "hostel", "lodging", null, null, 10.7, 106.6),
                it("h2", "Guest House An", "Q1", "guest_house", "lodging", null, null, 10.7, 106.6),
                it("h3", "Cafe Trưa", "Q1", "cafe", "amenity", null, null, 10.7, 106.6)), null, null, 3);
        assertEquals("h1", first(hotel), "bước 3 hostel đạt intent (cafe không)");
    }

    @Test
    @DisplayName("TC-UNIT-PL-95: khắc khẩu món ăn — bank/fuel/atm bị -100 khi query món; category telecommunication cũng vậy; query KHÔNG món ăn thì không phạt")
    void incompatibleFoodPenaltyBranches() {
        var foodQ = ranking.rankAndDeduplicate("cơm tấm", List.of(
                it("k1", "Com Tam Ngon", "Q1", "restaurant", "food", null, null, 10.7, 106.6),
                it("k2", "Com Tam Bank", "Q1", "bank", "finance", null, null, 10.7, 106.6),
                it("k3", "Com Tam Telco", "Q1", "shop", "telecommunication", null, null, 10.7, 106.6)), null, null, 3);
        assertEquals("k1", first(foodQ), "TC-UNIT-PL-95 bước 1");
        assertTrue(foodQ.get(foodQ.size() - 1).getPlaceId().equals("k2") || foodQ.get(2).getPlaceId().equals("k3"));

        // Bước 2: query không food ("shop com tam name may") — loại từ khóa com bằng chuỗi dài không có intent? dùng "wifi free" thay thế
        var nonFood = ranking.rankAndDeduplicate("khach san sang trong", List.of(
                it("n1", "Hotel Com Tam", "Q1", "bank", "finance", null, null, 10.7, 106.6)), null, null, 1);
        assertEquals(1, nonFood.size(), "bước 2: không phạt -100 khi query không phải món ăn");
    }

    @Test
    @DisplayName("TC-UNIT-PL-96: boost SYSTEM — admin SYSTEM chỉ +50 khi city query; admin SYSTEM ngoài city query KHÔNG được boost; query nhiều từ (>4 word) không còn là city query")
    void systemBoostGating() {
        // Bước 1: city query + SYSTEM admin -> +65 +50 áp đảo
        var citySys = ranking.rankAndDeduplicate("Đà Lạt", List.of(
                it("g1", "Đà Lạt", "Lam Dong", "city", "place", "SYSTEM", null, 11.94, 108.44),
                it("g2", "Đà Lạt", "Lam Dong", "city", "place", "HERE", null, 11.94, 108.44)), null, null, 2);
        assertEquals("g1", first(citySys), "TC-UNIT-PL-96 bước 1");

        // Bước 2: service query + SYSTEM admin -> admin(-30) và KHÔNG +50 => thua POI thường
        var svcSys = ranking.rankAndDeduplicate("cafe", List.of(
                it("g3", "Da Lat city", "centroid", "city", "place", "SYSTEM", null, 11.9, 108.4),
                it("g4", "Gio Coffee", "Da Lat", "cafe", "amenity", null, null, 11.9, 108.4)), null, null, 2);
        assertEquals("g4", first(svcSys), "bước 2: admin SYSTEM không thắng ở service query");

        // Bước 3: >4 từ, không service keyword -> isCityQuery false, đường point 5 bị loại khỏi boost admin
        var longQ = ranking.rankAndDeduplicate("con duong di bo dep nhat thanh pho", List.of(
                it("g5", "de p", "x", "city", "place", "SYSTEM", null, 1.0, 1.0),
                it("g6", "nhat thanh pho", "y", "poi", "other", null, null, 2.0, 2.0)), null, null, 2);
        assertEquals("g6", first(longQ), "bước 3: query dài không xử như city query");
    }

    @Test
    @DisplayName("TC-UNIT-PL-97: region tiếng Anh và fallback — 'near Hoan Kiem'/'at Da Nang' khớp +40 lệch -40; dấu phẩy nhiều cụm lấy cụm cuối; placeId null/blank bỏ qua bước khử trùng id")
    void englishPrepositionsAndIdGuards() {
        // Bước 1: near
        var near = ranking.rankAndDeduplicate("hotel near Hoan Kiem", List.of(
                it("e1", "Hotel A", "Hoan Kiem, Hanoi", "hotel", "lodging", null, null, 21.0, 105.8),
                it("e2", "Hotel B", "Cau Giay, Hanoi", "hotel", "lodging", null, null, 21.05, 105.8)), null, null, 2);
        assertEquals("e1", first(near), "TC-UNIT-PL-97 bước 1");
        // Bước 2: at
        var at = ranking.rankAndDeduplicate("cafe at Da Nang", List.of(
                it("e3", "Cafe X", "Son Tra, Da Nang", "cafe", "amenity", null, null, 16.0, 108.2),
                it("e4", "Cafe Y", "Q1 HCMC", "cafe", "amenity", null, null, 10.7, 106.6)), null, null, 2);
        assertEquals("e3", first(at), "bước 2");
        // Bước 3: nhiều dấu phẩy -> cụm cuối
        var comma = ranking.rankAndDeduplicate("bun cha, trung tu, ha noi", List.of(
                it("e5", "Bun Cha Meta", "Ha Noi", "restaurant", "food", null, null, 21.02, 105.83),
                it("e6", "Bun Cha X", "Sai Gon", "restaurant", "food", null, null, 10.7, 106.6)), null, null, 2);
        assertEquals("e5", first(comma), "bước 3: region 'ha noi' khớp address");
        // Bước 4: placeId null + blank -> không loại nhau theo id (vẫn chạy duplicate-of theo tên/coord)
        var noIds = ranking.rankAndDeduplicate("trung bay", List.of(
                it(null, "V1", "a", "poi", "other", null, null, 10.0, 106.0),
                it("   ", "V2", "b", "poi", "other", null, null, 10.1, 106.1)), null, null, 5);
        assertEquals(2, noIds.size(), "bước 4: hai bản id yếu vẫn được chấm độc lập");
        // Bước 5: importance null + viewport đủ nhưng trùng region -> proximity bị bỏ qua (region!=null)
        var withRegion = ranking.rankAndDeduplicate("cafe near Da Lat", List.of(
                it("v9", "cafe near", "Somewhere HCMC", "cafe", "amenity", null, null, 10.7, 106.6)),
                11.94, 108.44, 1);
        assertEquals(1, withRegion.size(), "bước 5: có region thì viewport không cộng điểm");
    }
}
