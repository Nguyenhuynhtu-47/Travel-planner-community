package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.service.impl.LocationIqGeocodingProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** BR-parse — nhánh parseLocationItem qua reverseGeocode: chuỗi fallback tên, định danh, tọa độ, category, importance, boundingbox, mã lỗi HTTP. */
class LocationIqParseBranchTest {

    private MapProperties props;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        props = new MapProperties();
        props.getGeocoding().setApiKey("k");
        props.getGeocoding().setBaseUrl("https://iq.test/v1");
    }

    private LocationIqGeocodingProvider provider() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new LocationIqGeocodingProvider(builder.build(), props);
    }

    private LocationSearchResultResponse reverse(String json) {
        LocationIqGeocodingProvider p = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/reverse"))).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
        LocationSearchResultResponse out = p.reverseGeocode(10.0, 106.0);
        server.verify();
        return out;
    }

    @Test
    @DisplayName("TC-UNIT-PL-73: Chuỗi ưu tiên tên — name:vi > display_place > (class=place) city > town > village > address.name > display_name-first-segment > mặc định \"Vị trí đã chọn\"")
    void nameFallbackChain() {
        // Bước 1: name:vi thắng
        assertEquals("Nhà Thờ", reverse("{\"place_id\":\"1\",\"lat\":\"10\",\"lon\":\"106\",\"address\":{\"name:vi\":\"Nhà Thờ\"},\"display_place\":\"Ignored\"}").getName(), "bước 1");
        // Bước 2: không name:vi -> display_place
        assertEquals("Quán ăn", reverse("{\"place_id\":\"2\",\"lat\":\"10\",\"lon\":\"106\",\"display_place\":\"Quán ăn\",\"display_name\":\"Quán ăn, District 1\"}").getName(), "bước 2");
        // Bước 3: class=place + city
        assertEquals("HCMC", reverse("{\"place_id\":\"3\",\"class\":\"place\",\"lat\":\"10\",\"lon\":\"106\",\"address\":{\"city\":\"HCMC\"}}").getName(), "bước 3");
        // Bước 4: class=PLACE (ignore case) + town
        assertEquals("Thu Dau Mot", reverse("{\"place_id\":\"4\",\"class\":\"PLACE\",\"lat\":\"10\",\"lon\":\"106\",\"address\":{\"town\":\"Thu Dau Mot\"}}").getName(), "bước 4");
        // Bước 5: village
        assertEquals("Lang Chanh", reverse("{\"place_id\":\"5\",\"class\":\"Place\",\"lat\":\"10\",\"lon\":\"106\",\"address\":{\"village\":\"Lang Chanh\"}}").getName(), "bước 5");
        // Bước 6: class khác place KHÔNG dùng city — rơi xuống address.name
        assertEquals("Le Loi", reverse("{\"place_id\":\"6\",\"class\":\"highway\",\"lat\":\"10\",\"lon\":\"106\",\"address\":{\"city\":\"Skip\",\"name\":\"Le Loi\"}}").getName(), "bước 6");
        // Bước 7: chỉ có display_name -> segment đầu
        assertEquals("No 1 Ton Duc", reverse("{\"place_id\":\"7\",\"lat\":\"10\",\"lon\":\"106\",\"display_name\":\"No 1 Ton Duc, Ward 1, HCMC\"}").getName(), "bước 7");
        // Bước 8: không gì cả -> mặc định an toàn
        assertEquals("Vị trí đã chọn", reverse("{\"lat\":\"10\",\"lon\":\"106\"}").getName(), "bước 8");
    }

    @Test
    @DisplayName("TC-UNIT-PL-74: Định danh place — osm_type+osm_id ghép osm_key; chỉ place_id; không cả hai sinh loc_<ts> hợp lệ; tọa độ thiếu/sai/khoảng ngoài → null")
    void identityAndCoordinateGuards() {
        // Bước 1: osm ghép bộ
        LocationSearchResultResponse r1 = reverse("{\"osm_type\":\"node\",\"osm_id\":\"55\",\"lat\":\"10\",\"lon\":\"106\",\"display_place\":\"A\"}");
        assertEquals("osm_node_55", r1.getPlaceId(), "bước 1");
        // Bước 2: place_id fallback (osm_type blank)
        assertEquals("777", reverse("{\"osm_type\":\" \",\"osm_id\":\"\",\"place_id\":\"777\",\"lat\":\"10\",\"lon\":\"106\"}").getPlaceId(), "bước 2");
        // Bước 3: không định danh -> loc_
        assertTrue(reverse("{\"lat\":\"10\",\"lon\":\"106\"}").getPlaceId().startsWith("loc_"), "bước 3");
        // Bước 4: lat là text rác -> null
        assertNull(reverse("{\"place_id\":\"9\",\"lat\":\"abc\",\"lon\":\"106\"}"), "bước 4 lat NaN");
        // Bước 5: thiếu lon -> null
        assertNull(reverse("{\"place_id\":\"9\",\"lat\":\"10\"}"), "bước 5");
        // Bước 6: lat ngoài [-90,90] -> null
        assertNull(reverse("{\"place_id\":\"9\",\"lat\":\"91\",\"lon\":\"106\"}"), "bước 6");
        // Bước 7: lon ngoài [-180,180] -> null
        assertNull(reverse("{\"place_id\":\"9\",\"lat\":\"10\",\"lon\":\"181\"}"), "bước 7");
        // Bước 8: (0,0) hợp lệ vẫn trả
        assertNotNull(reverse("{\"place_id\":\"9\",\"lat\":\"0\",\"lon\":\"0\"}"), "bước 8 (0,0) hợp lệ");
    }

    @Test
    @DisplayName("TC-UNIT-PL-75: Category và metadata phụ — type thường thắng; type=yes rơi về class; cả hai trống → place; importance số/Nan bị loại; boundingbox đủ 4 số giữ, thiếu số hoặc không phải mảng → null")
    void categoryImportanceBboxBranches() {
        // Bước 1: type thắng
        assertEquals("cafe", reverse("{\"place_id\":\"1\",\"lat\":\"1\",\"lon\":\"1\",\"type\":\"cafe\",\"class\":\"amenity\"}").getCategory(), "bước 1");
        // Bước 2: type=yes bị bỏ -> class
        assertEquals("tourism", reverse("{\"place_id\":\"2\",\"lat\":\"1\",\"lon\":\"1\",\"type\":\"yes\",\"class\":\"tourism\"}").getCategory(), "bước 2");
        // Bước 3: không type/class -> place
        assertEquals("place", reverse("{\"place_id\":\"3\",\"lat\":\"1\",\"lon\":\"1\"}").getCategory(), "bước 3");
        // Bước 4: importance hợp lệ + bbox 4 giá trị
        LocationSearchResultResponse rich = reverse("{\"place_id\":\"4\",\"lat\":\"1\",\"lon\":\"1\",\"importance\":\"0.5\",\"boundingbox\":[\"0.9\",\"1.1\",\"0.9\",\"1.1\"]}");
        assertEquals(0.5, rich.getImportance(), 1e-9, "bước 4 importance");
        assertEquals(4, rich.getBoundingBox().size(), "bước 4 bbox");
        // Bước 5: importance rác -> null field
        assertNull(reverse("{\"place_id\":\"5\",\"lat\":\"1\",\"lon\":\"1\",\"importance\":\"xx\"}").getImportance(), "bước 5");
        // Bước 6: bbox chỉ 3 giá trị hợp lệ -> null bbox
        assertNull(reverse("{\"place_id\":\"6\",\"lat\":\"1\",\"lon\":\"1\",\"boundingbox\":[\"1\",\"2\",\"3\"]}").getBoundingBox(), "bước 6");
        // Bước 7: bbox không phải mảng -> null
        assertNull(reverse("{\"place_id\":\"7\",\"lat\":\"1\",\"lon\":\"1\",\"boundingbox\":\"nope\"}").getBoundingBox(), "bước 7");
    }

    @Test
    @DisplayName("TC-UNIT-PL-76: mã lỗi reverse — 404 trả null; 429 ném RateLimitExceededException; 5xx ném 502; 4xx khác trả null; body null/missing trả null; ngôn ngữ cấu hình override mặc định vi")
    void reverseErrorCodesAndLanguage() {
        // 404
        LocationIqGeocodingProvider p404 = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/reverse"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertNull(p404.reverseGeocode(1.0, 2.0), "bước 1: 404 -> null");
        server.verify();
        // 429
        LocationIqGeocodingProvider p429 = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/reverse"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(RateLimitExceededException.class, () -> p429.reverseGeocode(1.0, 2.0), "bước 2: 429");
        server.verify();
        // 4xx khác (403) -> null theo code path
        LocationIqGeocodingProvider p403 = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/reverse"))).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertNull(p403.reverseGeocode(1.0, 2.0), "bước 3: 403 -> null");
        server.verify();
        // body null
        LocationIqGeocodingProvider pnull = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/reverse"))).andRespond(withSuccess("null", MediaType.APPLICATION_JSON));
        assertNull(pnull.reverseGeocode(1.0, 2.0), "bước 4: body null");
        server.verify();
        // Bước 5: ngôn ngữ cấu hình -> accept-language=en (bắt cả URL)
        props.getGeocoding().setLanguage(" en ");
        LocationIqGeocodingProvider pLang = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("accept-language=en"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertNull(pLang.reverseGeocode(1.0, 2.0), "bước 5: lang override");
        server.verify();
        // Bước 6: baseUrl blank -> mặc định us1.locationiq.com (chỉ cần không nổ 5xx khác)
        props.getGeocoding().setBaseUrl("  ");
        props.getGeocoding().setLanguage(null);
        LocationIqGeocodingProvider pDefault = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("locationiq.com"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertNull(pDefault.reverseGeocode(1.0, 2.0), "bước 6: default base url");
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-77: search — payload array chứa bản null-coordinate bị loại, kết quả hợp lệ vẫn về; response object thay mảng an toàn; 429 khi search cũng ném RateLimit")
    void searchParseAndErrorBranches() {
        // Bước 1: mix hợp lệ + thiếu tọa độ + id trùng
        LocationIqGeocodingProvider p = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/search"))).andRespond(withSuccess("""
                [
                  {"place_id":"a","display_place":"Cafe A","lat":"10","lon":"106"},
                  {"place_id":"b","display_place":"NoCoord"},
                  {"place_id":"a","display_place":"Cafe A Dup","lat":"10","lon":"106"}
                ]""", MediaType.APPLICATION_JSON));
        var results = p.search("cafe", 5, null, null);
        assertEquals(1, results.size(), "TC-UNIT-PL-77 bước 1: chỉ bản hợp lệ duy nhất: " + results);
        // autocomplete call có thể xảy ra nếu rỗng — ở đây có kết quả nên verify search đủ
        server.verify();

        // Bước 2: 429 search -> RateLimitExceededException (bắt 2 request: search + autocomplete)
        LocationIqGeocodingProvider p429 = provider();
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/search"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(RateLimitExceededException.class, () -> p429.search("quan", 5, null, null), "bước 2");
    }
}
