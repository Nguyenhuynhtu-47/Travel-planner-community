package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.location.GeographicTargetArea;
import Travel_Planner.Travel_Planner.dto.location.ParsedLocationQuery;
import Travel_Planner.Travel_Planner.dto.location.SearchIntent;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.service.GeographicFilterService;
import Travel_Planner.Travel_Planner.service.LocationRateLimiter;
import Travel_Planner.Travel_Planner.service.QueryUnderstandingService;
import Travel_Planner.Travel_Planner.service.impl.GeographicFilterServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.QueryUnderstandingServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class GeographicFilterServiceTest {

    private GeographicFilterService filterService;
    private GeographicTargetArea longXuyenTarget;

    @BeforeEach
    void setUp() {
        filterService = new GeographicFilterServiceImpl();

        // Long Xuyên, An Giang: tâm 10.37196/105.41491, bbox [10.30307, 10.43969, 105.36051, 105.49606]
        longXuyenTarget = GeographicTargetArea.builder()
                .queryName("Long Xuyên")
                .resolvedName("Thành phố Long Xuyên, Long Xuyên, Phường Long Xuyên, Tỉnh An Giang, Việt Nam")
                .centerLat(10.37196)
                .centerLon(105.41491)
                .boundingBox(List.of(10.30307, 10.43969, 105.36051, 105.49606))
                .maxRadiusKm(15.0)
                .targetType("city")
                .stateOrProvince("Tỉnh An Giang")
                .build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-04: Bộ lọc địa lý — ứng viên theo vùng ngắm: trong tâm/province, ngoài 15km, tréo tỉnh, tọa độ ảo, trùng tọa độ → giữ đúng và loại đúng")
    void filter_appliesGeographicKeepAndDiscardRules() {
        // Bước 1: ngoài 15km nhưng cùng province với truy vấn thì vẫn được giữ (không loại nhầm hàng xóm)
        var provinceTarget = GeographicTargetArea.builder().queryName("An Giang").centerLat(10.0).centerLon(105.0)
                .maxRadiusKm(50).build();
        var foreign = LocationSearchResultResponse.builder().name("Other province").latitude(10.2).longitude(105.0)
                .formattedAddress("Ha Noi").build();
        var local = LocationSearchResultResponse.builder().name("Local province").latitude(10.21).longitude(105.0)
                .formattedAddress("An Giang").build();
        var unknown = LocationSearchResultResponse.builder().name("Unknown address").latitude(10.22).longitude(105.0)
                .formattedAddress("").build();
        assertThat(filterService.filter(List.of(foreign, local, unknown), provinceTarget))
                .as("TC-UNIT-PL-04 bước 1: bỏ ứng viên khác province, giữ ứng viên cùng province và ứng viên lạ address")
                .containsExactly(local, unknown);

        // Bước 2: ứng viên trong vùng ngắm -> giữ nguyên
        LocationSearchResultResponse localPlace = LocationSearchResultResponse.builder()
                .placeId("lx_1")
                .name("Cơm Hai Thuế")
                .formattedAddress("245/3, Lương Văn Cù, Long Xuyên, Tỉnh An Giang, Việt Nam")
                .latitude(10.3799)
                .longitude(105.4424)
                .category("restaurant")
                .provider("LOCATION_IQ")
                .build();
        List<LocationSearchResultResponse> withinArea = filterService.filter(List.of(localPlace), longXuyenTarget);
        assertThat(withinArea).as("TC-UNIT-PL-04 bước 2: ứng viên trong vùng ngắm phải được giữ").hasSize(1);
        assertThat(withinArea.get(0).getName()).isEqualTo("Cơm Hai Thuế");

        // Bước 3: tên chứa 'Long Xuyên' nhưng ở TP.HCM (175km) -> loại
        LocationSearchResultResponse saigonPlace = LocationSearchResultResponse.builder()
                .placeId("sg_1")
                .name("Long Xuyên Quán 2 - Cơm Tấm Bánh Tằm Bì")
                .formattedAddress("Đường số 45, Phường Khánh Hội, Thành phố Thủ Đức, Thành phố Hồ Chí Minh, Việt Nam")
                .latitude(10.7592)
                .longitude(106.6994)
                .category("restaurant")
                .provider("LOCATION_IQ")
                .build();
        assertThat(filterService.filter(List.of(saigonPlace), longXuyenTarget))
                .as("TC-UNIT-PL-04 bước 3: false-positive 175km phải bị loại dù tên khớp").isEmpty();

        // Bước 4: tọa độ NaN/null -> loại
        LocationSearchResultResponse invalidCoords = LocationSearchResultResponse.builder()
                .placeId("inv_1")
                .name("Quán ảo")
                .formattedAddress("Long Xuyên, An Giang")
                .latitude(Double.NaN)
                .longitude(105.44)
                .build();
        assertThat(filterService.filter(List.of(invalidCoords), longXuyenTarget))
                .as("TC-UNIT-PL-04 bước 4: tọa độ không hợp lệ phải bị loại").isEmpty();

        // Bước 5: ngoài 15km và địa chỉ ghi tỉnh khác (Cần Thơ) -> loại
        LocationSearchResultResponse canThoPlace = LocationSearchResultResponse.builder()
                .placeId("ct_1")
                .name("Quán Cơm Cần Thơ")
                .formattedAddress("Quốc lộ 91, Quận Ô Môn, Thành phố Cần Thơ, Việt Nam")
                .latitude(10.1200)
                .longitude(105.6200)
                .build();
        assertThat(filterService.filter(List.of(canThoPlace), longXuyenTarget))
                .as("TC-UNIT-PL-04 bước 5: trùng tỉnh mâu thuẫn + ngoài 15km phải bị loại").isEmpty();

        // Bước 6: hai ứng viên trùng tọa độ -> chỉ giữ một
        LocationSearchResultResponse item1 = LocationSearchResultResponse.builder()
                .placeId("p_1")
                .name("Quán A")
                .formattedAddress("Long Xuyên, An Giang")
                .latitude(10.375)
                .longitude(105.435)
                .build();
        LocationSearchResultResponse item2 = LocationSearchResultResponse.builder()
                .placeId("p_2")
                .name("Quán A Branch")
                .formattedAddress("Long Xuyên, An Giang")
                .latitude(10.375)
                .longitude(105.435)
                .build();
        assertThat(filterService.filter(List.of(item1, item2), longXuyenTarget))
                .as("TC-UNIT-PL-04 bước 6: ứng viên trùng tọa độ phải được gộp còn một").hasSize(1);
    }
}

class LocationDeduplicationTest {

    private LocationRankingServiceImpl rankingService;

    @BeforeEach
    void setUp() {
        rankingService = new LocationRankingServiceImpl();
    }

    @Test
    @DisplayName("TC-UNIT-PL-07: Khử trùng lặp — danh sách gộp: bản sao khác provider/cùng placeId/khớp canonical SYSTEM → gộp còn một; doanh nghiệp khác nhau → giữ hết")
    void rankAndDeduplicate_mergesDuplicatesAndKeepsDistinctBusinesses() {
        // Bước 1: cùng "Chợ Bến Thành" từ hai provider, lệch ~11m -> gộp còn một, giữ bản đầu
        LocationSearchResultResponse fromLocationIq = LocationSearchResultResponse.builder()
                .placeId("liq_101")
                .name("Chợ Bến Thành")
                .formattedAddress("Đường Lê Lợi, Phường Bến Thành, Quận 1, TP. Hồ Chí Minh")
                .latitude(10.7725)
                .longitude(106.6980)
                .category("shop")
                .type("marketplace")
                .importance(0.8)
                .provider("LOCATION_IQ")
                .build();
        LocationSearchResultResponse fromHere = LocationSearchResultResponse.builder()
                .placeId("here_202")
                .name("Chợ Bến Thành")
                .formattedAddress("Đường Lê Lợi, Bến Thành, Quận 1, Hồ Chí Minh")
                .latitude(10.7726) // ~11 meters away
                .longitude(106.6981)
                .category("shop")
                .type("marketplace")
                .importance(0.7)
                .provider("HERE")
                .build();

        List<LocationSearchResultResponse> crossProvider = rankingService.rankAndDeduplicate(
                "Chợ Bến Thành", List.of(fromLocationIq, fromHere), null, null, 10);

        assertNotNull(crossProvider);
        assertEquals(1, crossProvider.size(),
                "TC-UNIT-PL-07 bước 1: bản sao khác provider trong bán kính 110m phải gộp còn một");
        assertEquals("liq_101", crossProvider.get(0).getPlaceId());

        // Bước 2: hai doanh nghiệp khác nhau cách nhau < 110m -> giữ cả hai
        LocationSearchResultResponse shopA = LocationSearchResultResponse.builder()
                .placeId("shop_a")
                .name("Highlands Coffee")
                .formattedAddress("12 Lê Lợi, Bến Nghé, Quận 1")
                .latitude(10.77250)
                .longitude(106.69800)
                .category("amenity")
                .type("cafe")
                .importance(0.7)
                .provider("LOCATION_IQ")
                .build();
        LocationSearchResultResponse shopB = LocationSearchResultResponse.builder()
                .placeId("shop_b")
                .name("Phở 24")
                .formattedAddress("14 Lê Lợi, Bến Nghé, Quận 1")
                .latitude(10.77265) // ~20m distance
                .longitude(106.69815)
                .category("amenity")
                .type("restaurant")
                .importance(0.7)
                .provider("LOCATION_IQ")
                .build();

        List<LocationSearchResultResponse> neighbours = rankingService.rankAndDeduplicate(
                "Lê Lợi", List.of(shopA, shopB), null, null, 10);

        assertNotNull(neighbours);
        assertEquals(2, neighbours.size(),
                "TC-UNIT-PL-07 bước 2: doanh nghiệp khác nhau dưới 110m không được gộp");
        assertTrue(neighbours.stream().anyMatch(r -> r.getName().equals("Highlands Coffee")));
        assertTrue(neighbours.stream().anyMatch(r -> r.getName().equals("Phở 24")));

        // Bước 3: cùng tên chuỗi nhưng địa chỉ khác nhau -> không tự gộp
        LocationSearchResultResponse branch1 = LocationSearchResultResponse.builder()
                .placeId("ck_1")
                .name("Circle K")
                .formattedAddress("12 Đường Lê Lợi, Phường Bến Nghé, Quận 1")
                .latitude(10.7725)
                .longitude(106.6980)
                .category("shop")
                .type("convenience")
                .importance(0.6)
                .provider("LOCATION_IQ")
                .build();
        LocationSearchResultResponse branch2 = LocationSearchResultResponse.builder()
                .placeId("ck_2")
                .name("Circle K")
                .formattedAddress("45 Đường Pasteur, Phường Bến Nghé, Quận 1")
                .latitude(10.7728) // ~40m away
                .longitude(106.6983)
                .category("shop")
                .type("convenience")
                .importance(0.6)
                .provider("LOCATION_IQ")
                .build();

        List<LocationSearchResultResponse> branches = rankingService.rankAndDeduplicate(
                "Circle K", List.of(branch1, branch2), null, null, 10);

        assertNotNull(branches);
        assertEquals(2, branches.size(),
                "TC-UNIT-PL-07 bước 3: hai nhánh cùng tên khác số đường không được gộp");

        // Bước 4: trùng placeId của cùng provider -> gộp tức thì
        LocationSearchResultResponse item1 = LocationSearchResultResponse.builder()
                .placeId("osm_123456")
                .name("Nhà Thờ Đức Bà")
                .formattedAddress("1 Công xã Paris, Bến Nghé, Quận 1")
                .latitude(10.7798)
                .longitude(106.6990)
                .category("tourism")
                .type("attraction")
                .provider("LOCATION_IQ")
                .build();
        LocationSearchResultResponse item2 = LocationSearchResultResponse.builder()
                .placeId("osm_123456") // Same placeId
                .name("Nhà Thờ Đức Bà Sài Gòn")
                .formattedAddress("Công xã Paris, Quận 1")
                .latitude(10.7798)
                .longitude(106.6990)
                .category("tourism")
                .type("attraction")
                .provider("LOCATION_IQ")
                .build();

        List<LocationSearchResultResponse> sameIdentity = rankingService.rankAndDeduplicate(
                "Nhà Thờ Đức Bà", List.of(item1, item2), null, null, 10);

        assertNotNull(sameIdentity);
        assertEquals(1, sameIdentity.size(),
                "TC-UNIT-PL-07 bước 4: trùng placeId của cùng provider phải gộp còn một");
        assertEquals("osm_123456", sameIdentity.get(0).getPlaceId());

        // Bước 5: kết quả ngoài khớp canonical Place -> ưu tiên bản SYSTEM
        LocationSearchResultResponse externalResult = LocationSearchResultResponse.builder()
                .placeId("ext_999")
                .name("Dinh Độc Lập")
                .formattedAddress("135 Nam Kỳ Khởi Nghĩa, Bến Thành, Quận 1")
                .latitude(10.7769)
                .longitude(106.6953)
                .category("attraction")
                .type("historic")
                .importance(0.8)
                .provider("LOCATION_IQ")
                .build();
        LocationSearchResultResponse canonicalPlace = LocationSearchResultResponse.builder()
                .placeId("place_1")
                .name("Dinh Độc Lập")
                .formattedAddress("135 Nam Kỳ Khởi Nghĩa, Phường Bến Thành, Quận 1, TP. Hồ Chí Minh")
                .latitude(10.7770)
                .longitude(106.6954)
                .category("HISTORICAL")
                .type("place")
                .importance(1.0)
                .provider("SYSTEM")
                .build();

        // Truyền bản ngoài trước, bản chuẩn sau để chắc chắn bản chuẩn thắng
        List<LocationSearchResultResponse> canonical = rankingService.rankAndDeduplicate(
                "Dinh Độc Lập", List.of(externalResult, canonicalPlace), null, null, 10);

        assertNotNull(canonical);
        assertEquals(1, canonical.size(),
                "TC-UNIT-PL-07 bước 5: trùng giữa canonical Place và provider ngoài phải gộp còn một");
        assertEquals("SYSTEM", canonical.get(0).getProvider(),
                "Place canonical SYSTEM phải được ưu tiên hơn kết quả bên ngoài");
        assertEquals("place_1", canonical.get(0).getPlaceId());
    }
}

class LocationRankingServiceTest {

    private LocationRankingServiceImpl rankingService;

    @BeforeEach
    void setUp() {
        rankingService = new LocationRankingServiceImpl();
    }

    @Test
    @DisplayName("TC-UNIT-PL-08: Xếp hạng kết quả — cùng danh sách thô: thành phố/tỉnh thắng quán ăn, POI khớp tuyệt đối thắng đường, ranh giới hành chính bị phạt trong truy vấn POI, trùng gần tuyệt đối bị gộp")
    void rankAndDeduplicate_ordersResultsByQueryIntent() {
        // Bước 1: truy vấn thành phố — entity hành chính xếp trên quán ăn chứa tên thành phố
        LocationSearchResultResponse city = LocationSearchResultResponse.builder()
                .placeId("city_vungtau")
                .name("Vũng Tàu")
                .formattedAddress("Thành phố Vũng Tàu, Bà Rịa - Vũng Tàu, Việt Nam")
                .latitude(10.3460)
                .longitude(107.0843)
                .type("city")
                .category("place")
                .importance(0.65)
                .build();
        LocationSearchResultResponse eatery = LocationSearchResultResponse.builder()
                .placeId("eatery_vungtau")
                .name("Cơm Tấm Vũng Tàu")
                .formattedAddress("Đường Nguyễn Thị Minh Khai, Quận 1, TP.HCM, Việt Nam")
                .latitude(10.7769)
                .longitude(106.7009)
                .type("restaurant")
                .category("amenity")
                .importance(0.10)
                .build();

        // Danh sách thô đặt quán ăn trước (giả lập sắp xếp theo khoảng cách cũ)
        List<LocationSearchResultResponse> vtRanked = rankingService.rankAndDeduplicate(
                "Vũng Tàu", List.of(eatery, city), 10.7769, 106.7009, 10);

        assertFalse(vtRanked.isEmpty(), "TC-UNIT-PL-08 bước 1");
        assertEquals("Vũng Tàu", vtRanked.get(0).getName(), "Thành phố phải xếp trên quán ăn");
        assertEquals("city", vtRanked.get(0).getType());

        // Bước 2: truy vấn 'Đà Lạt' — thành phố thắng quán cà phê 'Đà Lạt Ơi'
        LocationSearchResultResponse daLat = LocationSearchResultResponse.builder()
                .placeId("city_dalat")
                .name("Đà Lạt")
                .formattedAddress("Thành phố Đà Lạt, Lâm Đồng, Việt Nam")
                .latitude(11.9404)
                .longitude(108.4583)
                .type("city")
                .category("place")
                .importance(0.60)
                .build();
        LocationSearchResultResponse cafe = LocationSearchResultResponse.builder()
                .placeId("cafe_dalatoi")
                .name("Đà Lạt Ơi")
                .formattedAddress("Phan Xích Long, Phú Nhuận, TP.HCM")
                .latitude(10.7981)
                .longitude(106.6912)
                .type("cafe")
                .category("amenity")
                .importance(0.05)
                .build();

        List<LocationSearchResultResponse> dlRanked = rankingService.rankAndDeduplicate(
                "Đà Lạt", List.of(cafe, daLat), 10.7981, 106.6912, 10);

        assertEquals("Đà Lạt", dlRanked.get(0).getName(), "TC-UNIT-PL-08 bước 2");
        assertEquals("city_dalat", dlRanked.get(0).getPlaceId());

        // Bước 3: truy vấn không dấu 'vung tau' vẫn khớp tên có dấu 'Vũng Tàu'
        LocationSearchResultResponse accentedCity = LocationSearchResultResponse.builder()
                .placeId("city_vt")
                .name("Vũng Tàu")
                .formattedAddress("Bà Rịa - Vũng Tàu, Việt Nam")
                .latitude(10.3460)
                .longitude(107.0843)
                .type("city")
                .category("place")
                .importance(0.65)
                .build();

        List<LocationSearchResultResponse> unaccented = rankingService.rankAndDeduplicate(
                "vung tau", List.of(accentedCity), null, null, 10);

        assertEquals(1, unaccented.size(), "TC-UNIT-PL-08 bước 3");
        assertEquals("Vũng Tàu", unaccented.get(0).getName());

        // Bước 4: truy vấn POI — tiệm bánh khớp tuyệt đối xếp trên đường cùng tên
        LocationSearchResultResponse bakery = LocationSearchResultResponse.builder()
                .placeId("bakery_coixaygio")
                .name("Tiệm bánh Cối Xay Gió")
                .formattedAddress("Khu Hòa Bình, Phường 1, Đà Lạt")
                .latitude(11.9421)
                .longitude(108.4372)
                .type("bakery")
                .category("shop")
                .importance(0.35)
                .build();
        LocationSearchResultResponse street = LocationSearchResultResponse.builder()
                .placeId("street_coixaygio")
                .name("Đường Cối Xay Gió")
                .formattedAddress("Hà Nội")
                .latitude(21.0285)
                .longitude(105.8542)
                .type("residential")
                .category("highway")
                .importance(0.20)
                .build();

        List<LocationSearchResultResponse> poiRanked = rankingService.rankAndDeduplicate(
                "Tiệm bánh Cối Xay Gió", List.of(street, bakery), null, null, 10);

        assertEquals("Tiệm bánh Cối Xay Gió", poiRanked.get(0).getName(), "TC-UNIT-PL-08 bước 4");

        // Bước 5: hai entry trùng tên, lệch ~2m -> gộp còn một
        LocationSearchResultResponse entry1 = LocationSearchResultResponse.builder()
                .placeId("id_1")
                .name("Highlands Coffee")
                .formattedAddress("Lê Lợi, Quận 1, TP.HCM")
                .latitude(10.77312)
                .longitude(106.69911)
                .type("cafe")
                .category("amenity")
                .importance(0.3)
                .build();
        LocationSearchResultResponse entry2 = LocationSearchResultResponse.builder()
                .placeId("id_2")
                .name("Highlands Coffee")
                .formattedAddress("Lê Lợi, Bến Nghé, Quận 1")
                .latitude(10.77314) // ~2 meters away
                .longitude(106.69913)
                .type("cafe")
                .category("amenity")
                .importance(0.3)
                .build();

        List<LocationSearchResultResponse> deduped = rankingService.rankAndDeduplicate(
                "Highlands Coffee", List.of(entry1, entry2), null, null, 10);

        assertEquals(1, deduped.size(), "TC-UNIT-PL-08 bước 5: trùng tên + trùng tọa độ phải gộp còn một");

        // Bước 6: truy vấn tỉnh — Tỉnh Lâm Đồng xếp đầu, loại các bản một âm tiết 'Hưng Lâm', 'Phú Lâm'
        LocationSearchResultResponse hungLam = LocationSearchResultResponse.builder()
                .placeId("hung_lam_id")
                .name("Hưng Lâm")
                .formattedAddress("Hưng Lâm, Xã Đông Hưng, Tỉnh An Giang, Việt Nam")
                .latitude(9.6743)
                .longitude(104.8964)
                .type("village")
                .category("village")
                .importance(0.15)
                .build();
        LocationSearchResultResponse phuLam = LocationSearchResultResponse.builder()
                .placeId("phu_lam_id")
                .name("Phú Lâm")
                .formattedAddress("Phú Lâm, Xã Đông Thái, Tỉnh An Giang, Việt Nam")
                .latitude(9.7347)
                .longitude(105.0530)
                .type("village")
                .category("village")
                .importance(0.15)
                .build();
        LocationSearchResultResponse tinhLamDong = LocationSearchResultResponse.builder()
                .placeId("tinh_lam_dong_id")
                .name("Tỉnh Lâm Đồng")
                .formattedAddress("Tỉnh Lâm Đồng, Việt Nam")
                .latitude(11.6615)
                .longitude(108.1335)
                .type("administrative")
                .category("administrative")
                .importance(0.54)
                .build();

        List<LocationSearchResultResponse> provinceRanked = rankingService.rankAndDeduplicate(
                "Lâm Đồng", List.of(hungLam, phuLam, tinhLamDong), null, null, 10);

        assertFalse(provinceRanked.isEmpty(), "TC-UNIT-PL-08 bước 6");
        assertEquals("Tỉnh Lâm Đồng", provinceRanked.get(0).getName(), "Tỉnh phải xếp trên bản khớp một âm tiết");
        assertEquals("tinh_lam_dong_id", provinceRanked.get(0).getPlaceId());

        // Bước 7: truy vấn POI — ranh giới hành chính bị phạt, không chiếm chỗ POI thật
        LocationSearchResultResponse adminBoundary = LocationSearchResultResponse.builder()
                .placeId("admin_89")
                .name("Tỉnh An Giang")
                .formattedAddress("Tỉnh An Giang, Việt Nam")
                .latitude(10.5)
                .longitude(105.1)
                .category("boundary")
                .type("administrative")
                .importance(0.8)
                .provider("SYSTEM")
                .isLocalityFallback(true)
                .build();
        LocationSearchResultResponse poiItem = LocationSearchResultResponse.builder()
                .placeId("osm_12345")
                .name("Quán Cơm Tấm Cây Điệp Long Xuyên")
                .formattedAddress("Đường Lý Tự Trọng, Mỹ Long, Long Xuyên, An Giang")
                .latitude(10.38)
                .longitude(105.43)
                .category("food")
                .type("restaurant")
                .importance(0.6)
                .provider("LOCATION_IQ")
                .isLocalityFallback(false)
                .build();

        List<LocationSearchResultResponse> poiQuery = rankingService.rankAndDeduplicate(
                "cơm tấm Long Xuyên", List.of(adminBoundary, poiItem), null, null, 5);

        assertNotNull(poiQuery);
        assertEquals(2, poiQuery.size(), "TC-UNIT-PL-08 bước 7: ranh giới không bị loại hẳn mà vẫn xếp dưới");
        assertEquals("Quán Cơm Tấm Cây Điệp Long Xuyên", poiQuery.get(0).getName(),
                "POI quán ăn thật phải xếp trên ranh giới hành chính trong truy vấn POI");
        assertEquals("Tỉnh An Giang", poiQuery.get(1).getName());
    }
}

class LocationRateLimiterTest {
    private final LocationRateLimiter locationRateLimiter = new LocationRateLimiter();

    @Test
    @DisplayName("TC-UNIT-PL-09: Ngưỡng tần suất — gửi lần lượt: 30 yêu cầu khách và 60 yêu cầu vip được duyệt → yêu cầu thứ 31 và 61 bị chặn")
    void rateLimiter_guestAndAuthenticatedThresholds() {
        // Bước 1: khách 30 req/phút được hết, req 31 bị 429
        String guestKey = "ip:198.51.100.42";
        locationRateLimiter.reset(guestKey);
        for (int i = 0; i < 30; i++) {
            assertTrue(locationRateLimiter.tryConsume(guestKey, false),
                    "TC-UNIT-PL-09 bước 1: yêu cầu khách #" + (i + 1) + " phải được duyệt");
        }
        assertFalse(locationRateLimiter.tryConsume(guestKey, false),
                "TC-UNIT-PL-09 bước 1: yêu cầu khách #31 phải bị chặn vì vượt ngưỡng");

        // Bước 2: người dùng đã xác thực 60 req/phút được hết, req 61 bị 429
        String userKey = "auth:user:" + 7;
        locationRateLimiter.reset(userKey);
        for (int i = 0; i < 60; i++) {
            assertTrue(locationRateLimiter.tryConsume(userKey, true),
                    "TC-UNIT-PL-09 bước 2: yêu cầu xác thực #" + (i + 1) + " phải được duyệt");
        }
        assertFalse(locationRateLimiter.tryConsume(userKey, true),
                "TC-UNIT-PL-09 bước 2: yêu cầu xác thực #61 phải bị chặn vì vượt ngưỡng");
    }

    @Test
    @DisplayName("TC-UNIT-PL-10: Cô lập khóa — làm cạn bucket khách: gọi tiếp bằng khóa vip → ngân sách 60 token còn nguyên")
    void rateLimiter_keyIsolation() {
        String guestKey = "ip:198.51.100.99";
        String userKey = "auth:user:888";
        locationRateLimiter.reset(guestKey);
        locationRateLimiter.reset(userKey);

        // Bước 1: cạn kiệt bucket khách
        for (int i = 0; i < 30; i++) {
            locationRateLimiter.tryConsume(guestKey, false);
        }
        assertFalse(locationRateLimiter.tryConsume(guestKey, false), "TC-UNIT-PL-10 bước 1");

        // Bước 2: bucket vip vẫn còn đủ 60 token và tiêu được
        assertEquals(60, locationRateLimiter.getAvailableTokens(userKey, true), "TC-UNIT-PL-10 bước 2");
        assertTrue(locationRateLimiter.tryConsume(userKey, true));
    }

    @Test
    @DisplayName("TC-UNIT-PL-11: Reset và clear — khôi phục một khách: reset chỉ mở lại khách đó, clear mở lại mọi khách")
    void resetOnlyRestoresTheSelectedClientAndClearRestoresEveryClient() {
        // Bước 1: làm cạn hai khách cùng lúc
        for (int i = 0; i < 30; i++) {
            assertTrue(locationRateLimiter.tryConsume("ip:a", false), "TC-UNIT-PL-11 bước 1");
            assertTrue(locationRateLimiter.tryConsume("ip:b", false), "TC-UNIT-PL-11 bước 1");
        }

        // Bước 2: reset chỉ tác động khóa được chọn
        locationRateLimiter.reset("ip:a");
        assertEquals(30, locationRateLimiter.getAvailableTokens("ip:a", false), "TC-UNIT-PL-11 bước 2");
        assertFalse(locationRateLimiter.tryConsume("ip:b", false), "Client khác vẫn phải đang cạn");

        // Bước 3: clear khôi phục mọi client
        locationRateLimiter.clear();
        assertEquals(30, locationRateLimiter.getAvailableTokens("ip:b", false), "TC-UNIT-PL-11 bước 3");
    }
}

class QueryUnderstandingServiceTest {

    private QueryUnderstandingService queryUnderstandingService;

    @BeforeEach
    void setUp() {
        queryUnderstandingService = new QueryUnderstandingServiceImpl();
    }

    @ParameterizedTest(name = "bước {index}: {0}")
    @CsvSource(delimiter = '|', value = {
            "Cơm tấm Long Xuyên      | Cơm tấm    | Long Xuyên | FOOD",
            "cơm tấm ở Long Xuyên    | cơm tấm    | Long Xuyên | FOOD",
            "Cafe Đà Lạt             | Cafe       | Đà Lạt     | CAFE",
            "Khách sạn Vũng Tàu      | Khách sạn  | Vũng Tàu   | STAY",
            "Nhà hàng Quận 1         | Nhà hàng   | Quận 1     | FOOD",
            "Tiệm bánh gần Hồ Gươm   | Tiệm bánh  | Hồ Gươm    | BAKERY",
            "bún bò Huế ở Sài Gòn    | bún bò Huế | Sài Gòn    | FOOD",
            "bánh mì Đà Lạt          | bánh mì    | Đà Lạt     | FOOD"
    })
    @DisplayName("TC-UNIT-PL-54: Tách truy vấn POI trong địa danh — '<từ khóa> <địa danh>': nhận POI_IN_LOCATION, tách đúng keyword/location và category")
    void decomposesPoiInLocationQueries(String query, String expectedKeyword, String expectedLocation, String expectedCategory) {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery(query);

        // Bước 1: ý định là tìm POI trong một phạm vi địa lý
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.POI_IN_LOCATION);
        // Bước 2: keyword và locationQuery tách đúng, địa danh được đánh dấu tường minh
        assertThat(parsed.getSearchKeyword()).isEqualTo(expectedKeyword);
        assertThat(parsed.getLocationQuery()).isEqualTo(expectedLocation);
        assertThat(parsed.getPlaceCategory()).isEqualTo(expectedCategory);
        assertThat(parsed.hasExplicitLocation()).isTrue();
    }

    @Test
    @DisplayName("TC-UNIT-PL-55: Tách truy vấn không dấu — 'com tam long xuyen': vẫn nhận POI_IN_LOCATION, keyword/location bỏ dấu và category FOOD")
    void decomposesUnaccentedQuery() {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery("com tam long xuyen");

        // Bước 1: intent + category không phụ thuộc dấu câu
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.POI_IN_LOCATION);
        assertThat(parsed.getPlaceCategory()).isEqualTo("FOOD");
        assertThat(parsed.hasExplicitLocation()).isTrue();

        // Bước 2: keyword/location vẫn tách đúng ở dạng không dấu
        assertThat(parsed.getSearchKeyword().toLowerCase()).isEqualTo("com tam");
        assertThat(parsed.getLocationQuery().toLowerCase()).isEqualTo("long xuyen");
    }

    @ParameterizedTest(name = "bước {index}: {0}")
    @CsvSource(delimiter = '|', value = {
            "bún bò Huế | bún bò Huế | FOOD",
            "Cơm tấm    | Cơm tấm    | FOOD",
            "bánh mì    | bánh mì    | FOOD"
    })
    @DisplayName("TC-UNIT-PL-56: Món ăn độc lập — chỉ từ khóa món: phân loại GENERIC_POI, giữ nguyên keyword, không bịa locationQuery")
    void classifiesStandaloneDishesAsGenericPoi(String query, String expectedKeyword, String expectedCategory) {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery(query);

        // Bước 1: không có địa danh -> GENERIC_POI
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.GENERIC_POI);
        assertThat(parsed.getSearchKeyword()).isEqualTo(expectedKeyword);
        assertThat(parsed.getLocationQuery()).isNull();
        assertThat(parsed.getPlaceCategory()).isEqualTo(expectedCategory);
        assertThat(parsed.hasExplicitLocation()).isFalse();
    }

    @ParameterizedTest(name = "bước {index}: {0}")
    @ValueSource(strings = {"phở Hà Nội", "nem nướng Nha Trang", "bánh khọt Vũng Tàu", "mì Quảng"})
    @DisplayName("TC-UNIT-PL-57: Món địa phương từ điển hóa — '<món> + tên tỉnh': bị cấm tách thành địa danh → GENERIC_POI, locationQuery null")
    void protectsLexicalizedRegionalDishesFromBeingSplit(String dish) {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery(dish);

        // Bước 1: tên món là một khối ngữ nghĩa, không được tách địa danh
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.GENERIC_POI);
        assertThat(parsed.hasExplicitLocation()).isFalse();
        assertThat(parsed.getLocationQuery()).isNull();
    }

    @ParameterizedTest(name = "bước {index}: {0}")
    @ValueSource(strings = {"Vũng Tàu", "Đà Lạt", "Long Xuyên", "Hà Nội", "Thành phố Long Xuyên", "Quận 1", "Lâm Đồng", "Tỉnh Lâm Đồng"})
    @DisplayName("TC-UNIT-PL-58: Địa danh đứng một mình — tên tỉnh/thành/quận: phân loại LOCALITY và có địa danh tường minh")
    void classifiesStandaloneLocalities(String locality) {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery(locality);

        // Bước 1: không có từ khóa POI -> LOCALITY
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.LOCALITY);
        assertThat(parsed.hasExplicitLocation()).isTrue();
    }

    @Test
    @DisplayName("TC-UNIT-PL-59: Nhiều địa danh cách nhau dấu phẩy — 'Lâm Đồng, An Giang': vẫn là LOCALITY chứ không bị suy thành POI trong địa danh")
    void classifiesCommaSeparatedLocalitiesAsLocality() {
        ParsedLocationQuery parsed = queryUnderstandingService.parseQuery("Lâm Đồng, An Giang");

        // Bước 1: intent LOCALITY
        assertThat(parsed.getSearchIntent()).isEqualTo(SearchIntent.LOCALITY);
        // Bước 2: keyword lấy địa danh đầu tiên, không nhầm sang POI_IN_LOCATION
        assertThat(parsed.getSearchKeyword()).isEqualTo("Lâm Đồng");
    }
}
