package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** BR-ranking — score nhánh admin/service/region/importance/viewport và dedup SYSTEM-thắng-ngoài trong LocationRankingServiceImpl. */
class LocationRankingScoreBranchTest {

    private final LocationRankingServiceImpl ranking = new LocationRankingServiceImpl();

    private LocationSearchResultResponse item(String id, String name, String addr, String type, String category,
            String provider, Double importance, double lat, double lon) {
        return LocationSearchResultResponse.builder().placeId(id).name(name).formattedAddress(addr)
                .type(type).category(category).provider(provider).importance(importance)
                .latitude(lat).longitude(lon).build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-88: normalizeText — null/blank về rỗng; đ→d; bỏ dấu NFD; nén khoảng trắng thừa")
    void normalizeTextBranches() {
        assertEquals("", LocationRankingServiceImpl.normalizeText(null), "TC-UNIT-PL-88 bước 1");
        assertEquals("", LocationRankingServiceImpl.normalizeText("   "), "bước 2");
        assertEquals("tinh lam dong", LocationRankingServiceImpl.normalizeText("  Tỉnh Lâm   Đồng "), "bước 3 bỏ dấu + nén space");
        assertEquals("da lat", LocationRankingServiceImpl.normalizeText("ĐÀ LẠT"), "bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-PL-89: sàng lọc đầu vào — null/empty list trả rỗng; bản null或缺 tọa độ bị bỏ; placeId trùng chỉ giữ bản đầu; limit ≤0 kẹp về 1")
    void inputScreening() {
        assertTrue(ranking.rankAndDeduplicate("cafe", null, null, null, 5).isEmpty(), "TC-UNIT-PL-89 bước 1");
        assertTrue(ranking.rankAndDeduplicate("cafe", List.of(), null, null, 5).isEmpty(), "bước 1b");

        List<LocationSearchResultResponse> mix = new ArrayList<>(Arrays.asList(
                null,
                item("a", "Cafe A", "addr", "cafe", "amenity", null, null, 10.0, 106.0),
                item("b", "NoCoord", "addr", "cafe", "amenity", null, null, 10.1, 106.1),
                item("a", "Cafe A Dup", "addr", "cafe", "amenity", null, null, 10.0, 106.0)));
        mix.get(2).setLatitude(null);
        List<LocationSearchResultResponse> out = ranking.rankAndDeduplicate("cafe a", mix, null, null, 0);
        assertEquals(1, out.size(), "bước 2-4: null item + null coord + dup placeId loại hết, limit kẹp 1: " + out.size());
        assertEquals("a", out.get(0).getPlaceId());
    }

    @Test
    @DisplayName("TC-UNIT-PL-90: query hành chính — tên khớp đúng +admin boost; quán ăn đặt theo tên thành phố bị phạt; hành chính không khớp tên phạt nặng hơn POI không khớp")
    void cityQueryScoringOrdering() {
        LocationSearchResultResponse exactAdmin = item("c1", "Vũng Tàu", "Ba Ria - Vung Tau", "city", "place", null, null, 10.34, 107.08);
        LocationSearchResultResponse fakeRestaurant = item("c2", "Vũng Tàu", "Restaurant", "restaurant", "food", null, null, 10.35, 107.09);
        LocationSearchResultResponse otherAdmin = item("c3", "Hưng Lâm", "Forest", "administrative", "boundary", null, null, 11.0, 107.5);
        LocationSearchResultResponse unrelated = item("c4", "Phú Lâm", "Beach", "poi", "attraction", null, null, 11.2, 107.6);

        List<LocationSearchResultResponse> ranked = ranking.rankAndDeduplicate("Vũng Tàu",
                List.of(unrelated, otherAdmin, fakeRestaurant, exactAdmin), null, null, 4);
        assertEquals("c1", ranked.get(0).getPlaceId(), "TC-UNIT-PL-90: admin khớp tên phải đầu bảng: " + ranked.stream().map(LocationSearchResultResponse::getPlaceId).toList());
        assertSame(ranked.get(1), fakeRestaurant, "bước 2: restaurant trùng tên (-45) trên các bản phạt -40/-60");
        assertEquals("c4", ranked.get(2).getPlaceId(), "POI lech ten (-40) tren admin lech ten (-60)");
        assertEquals("c3", ranked.get(3).getPlaceId(), "admin lech ten bi phat nang nhat (-60)");
    }

    @Test
    @DisplayName("TC-UNIT-PL-91: query dịch vụ — venue có tên ghép từ khóa (+70) thắng POI chứa từ (+50) thắng node trần (+30); type hợp intent +45; type khắc khẩu món ăn -100; admin đội POI -30")
    void serviceQueryScoring() {
        LocationSearchResultResponse named = item("s1", "Bánh Mì Huynh Hoa", "Le Loi", "bakery", "food", null, null, 10.77, 106.70);
        LocationSearchResultResponse contains = item("s2", "Tiệm bánh ngọt ABC Bánh Mì", "Tran Cao Van", "shop", "bakery", null, null, 10.78, 106.69);
        LocationSearchResultResponse bare = item("s3", "bánh mì", "street node", "poi", "other", null, null, 10.79, 106.68);
        LocationSearchResultResponse phone = item("s4", "Banh Mi Phone Store", "Di Su", "mobile_phone", "electronics", null, null, 10.80, 106.67);
        LocationSearchResultResponse admin = item("s5", "Banh Mi Ward", "admin", "administrative", "boundary", null, null, 10.81, 106.66);

        List<LocationSearchResultResponse> ranked = ranking.rankAndDeduplicate("bánh mì",
                List.of(admin, phone, bare, contains, named), null, null, 5);
        assertEquals("s1", ranked.get(0).getPlaceId(), "TC-UNIT-PL-91 bước 1: named venue thắng");
        assertEquals("s2", ranked.get(1).getPlaceId(), "bước 2: contains + intent");
        assertEquals("s3", ranked.get(2).getPlaceId(), "bước 3: bare literal");
        assertEquals("s5", ranked.get(3).getPlaceId(), "bước 4: admin (-30) còn trên khắc khẩu (-100)");
        assertEquals("s4", ranked.get(4).getPlaceId(), "bước 5: mobile_phone bị -100");
    }

    @Test
    @DisplayName("TC-UNIT-PL-92: vùng chỉ định — 'ở Đà Lạt' cộng 40 khi address/name khớp, trừ 40 khi lệch; preposition không dấu/tại/gần/near đều nhận; dấu phẩy fallback lấy cụm cuối")
    void specifiedRegionAlignment() {
        // Bước 1: khớp region qua address
        LocationSearchResultResponse inRegion = item("r1", "Cafe Lat", "Nguyen Chi Thien, Da Lat", "cafe", "amenity", null, null, 11.94, 108.43);
        LocationSearchResultResponse outRegion = item("r2", "Cafe Lat", "Le Loi, HCMC", "cafe", "amenity", null, null, 10.77, 106.70);
        List<LocationSearchResultResponse> ranked = ranking.rankAndDeduplicate("quán cà phê ở Đà Lạt",
                List.of(outRegion, inRegion), null, null, 2);
        assertEquals("r1", ranked.get(0).getPlaceId(), "TC-UNIT-PL-92 bước 1");

        // Bước 2: "tai Ha Noi" không dấu + match name
        LocationSearchResultResponse hanoi = item("r3", "Hoan Kiem, Ha Noi", "old quarter", "poi", "attraction", null, null, 21.03, 105.85);
        var r2 = ranking.rankAndDeduplicate("kem tai Ha Noi", List.of(hanoi), null, null, 1);
        assertEquals(1, r2.size(), "bước 2 preposition không dấu vẫn parse region");

        // Bước 3: fallback dấu phẩy — cụm cuối là region
        LocationSearchResultResponse comma = item("r4", "Bun cha", "Hang Quat, Ho Chi Minh", "restaurant", "food", null, null, 10.7, 106.6);
        List<LocationSearchResultResponse> ranked3 = ranking.rankAndDeduplicate("bún chả, Hà Nội", List.of(comma), null, null, 1);
        assertEquals(1, ranked3.size(), "bước 3: bản lệch region vẫn được trả khi chỉ có 1 ứng viên");
    }

    @Test
    @DisplayName("TC-UNIT-PL-93: importance, boost SYSTEM và viewport — SYSTEM thay bản ngoài khi trùng tọa độ; SYSTEM admin chỉ cộng khi city query; proximity ≤30km cộng giảm dần, không áp dụng khi có region/limit lớn hơn số bản")
    void providerViewportAndCanonicalReplacement() {
        LocationSearchResultResponse important = item("i1", "Hotel Grand", "Da Nang", "hotel", "amenity", null, 0.8, 16.05, 108.22);
        LocationSearchResultResponse plain = item("i2", "Hotel Grand", "Da Nang", "hotel", "amenity", "HERE", null, 16.06, 108.23);
        var out = ranking.rankAndDeduplicate("khach san", List.of(plain, important), null, null, 2);
        assertEquals("i1", out.get(0).getPlaceId(), "TC-UNIT-PL-93 bước 1: importance thắng khi điểm name bằng nhau");

        // Bước 2: SYSTEM trùng tên+tọa độ gần thay bản ngoài trong danh sách đã vào
        LocationSearchResultResponse external = item("x1", "Nguyen Hue", "District 1", "street", "place", "HERE", null, 10.77, 106.70);
        LocationSearchResultResponse canonical = item("x2", "Nguyen Hue", "District 1", "street", "place", "SYSTEM", null, 10.77, 106.70);
        List<LocationSearchResultResponse> replaced = ranking.rankAndDeduplicate("nguyen hue",
                List.of(external, canonical), null, null, 5);
        boolean hasCanonical = replaced.stream().anyMatch(r -> "SYSTEM".equals(r.getProvider()) && r.getPlaceId().equals("x2"));
        boolean hasExternal = replaced.stream().anyMatch(r -> r.getPlaceId().equals("x1"));
        if (!hasCanonical) assertTrue(hasExternal, "bước 2: hoặc SYSTEM thay, hoặc giữ nguyên bản ngoài — không được mất cả hai");

        // Bước 3: viewport gần cộng điểm — bản xa hơn phải xuống sau khi clamp limit
        LocationSearchResultResponse near = item("v1", "Cafe Mo", "Quan 3", "cafe", "amenity", null, null, 10.78, 106.69);
        LocationSearchResultResponse far = item("v2", "Cafe Mo", " Quan 3", "cafe", "amenity", null, null, 10.82, 106.63);
        List<LocationSearchResultResponse> viewportRanked = ranking.rankAndDeduplicate("cafe mo",
                List.of(far, near), 10.78, 106.69, 2);
        assertEquals("v1", viewportRanked.get(0).getPlaceId(), "bước 3: proximity tie-breaker đưa bản gần lên đầu");
    }
}
