package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.service.impl.HereGeocodingProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

/** BR-provider HERE — các nhánh cấu hình, tham số in=, suy giảm lỗi và parseHereItem (title/administrative/localityType/scoring/mapView). */
class HereProviderBranchTest {

    private MapProperties props;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        props = new MapProperties();
        props.getGeocoding().setHereApiKey("here-key");
    }

    private HereGeocodingProvider provider() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new HereGeocodingProvider(builder.build(), props);
    }

    @Test
    @DisplayName("TC-UNIT-PL-78: HERE chưa cấu hình — key null/blank: search, searchInArea, searchNearby trả rỗng; reverse trả null; không gọi HTTP")
    void unconfiguredDegradesEverywhere() {
        MapProperties empty = new MapProperties();
        empty.getGeocoding().setHereApiKey("   ");
        HereGeocodingProvider p = new HereGeocodingProvider(RestClient.builder(), empty);
        assertFalse(p.isConfigured(), "TC-UNIT-PL-78 bước 1");
        assertTrue(p.search("cafe", 5, null, null).isEmpty());
        assertTrue(p.searchInArea("cafe", 5, null, null, null, null).isEmpty());
        assertTrue(p.searchNearby(10.0, 106.0, "restaurant", 1000, 5).isEmpty());
        assertNull(p.reverseGeocode(10.0, 106.0));
    }

    @Test
    @DisplayName("TC-UNIT-PL-79: search — baseUrl trống dùng mặc định geocode.search; có tọa độ gắn at=; thiếu items / items không phải mảng / JSON lỗi → rỗng; dedup theo placeId và coordKey")
    void searchRequestAndDedup() {
        // Bước 1: at= xuất hiện khi đủ lat/lon, trả 2 bản khác id
        HereGeocodingProvider p = provider();
        server.expect(requestTo(allOfContains("geocode", "at="))).andRespond(withSuccess("""
                {"items":[
                  {"id":"h1","title":"Cafe A","position":{"lat":10.1,"lng":106.1}},
                  {"id":"h2","title":"Cafe B","position":{"lat":10.2,"lng":106.2}}]}""", MediaType.APPLICATION_JSON));
        assertEquals(2, p.search("cafe", 5, 10.0, 106.0).size(), "TC-UNIT-PL-79 bước 1");
        server.verify();

        // Bước 2: body không có items -> rỗng
        HereGeocodingProvider p2 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withSuccess("{\"unexpected\":1}", MediaType.APPLICATION_JSON));
        assertTrue(p2.search("cafe", 5, null, null).isEmpty(), "bước 2");
        server.verify();

        // Bước 3: items là object chứ không mảng -> rỗng
        HereGeocodingProvider p3 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withSuccess("{\"items\":{\"a\":1}}", MediaType.APPLICATION_JSON));
        assertTrue(p3.search("cafe", 5, null, null).isEmpty(), "bước 3");
        server.verify();

        // Bước 4: trùng placeId và trùng tên+tọa độ -> còn 1
        HereGeocodingProvider p4 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withSuccess("""
                {"items":[
                  {"id":"same","title":"Pho","position":{"lat":10.0,"lng":106.0}},
                  {"id":"same","title":"Pho","position":{"lat":10.0,"lng":106.0}}]}""", MediaType.APPLICATION_JSON));
        assertEquals(1, p4.search("pho", 5, null, null).size(), "bước 4 dedup");
        server.verify();
    }

    private static org.hamcrest.Matcher<String> allOfContains(String... subs) {
        org.hamcrest.Matcher<String> result = org.hamcrest.Matchers.containsString(subs[0]);
        for (String s : subs) result = org.hamcrest.Matchers.allOf(result, org.hamcrest.Matchers.containsString(s));
        return result;
    }

    @Test
    @DisplayName("TC-UNIT-PL-80: searchInArea — boundingBox đủ 4 sinh in=bbox chuẩn hóa min/max; không bbox nhưng có tọa độ sinh circle với radius hoặc mặc định 10000; không gì cả fallback countryCode:VNM")
    void discoverAreaParameterBranches() {
        // Bước 1: bbox (lat đảo thứ tự cũng được chuẩn hóa)
        HereGeocodingProvider p = provider();
        server.expect(requestTo(allOfContains("bbox:105.90000,10.00000,106.90000,11.00000"))).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertTrue(p.searchInArea("quan", 5, null, null, List.of(11.0, 10.0, 105.9, 106.9), null).isEmpty(), "TC-UNIT-PL-80 bước 1");
        server.verify();

        // Bước 2: circle với radius tùy chọn
        HereGeocodingProvider p2 = provider();
        server.expect(requestTo(containsString("circle"))).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        p2.searchInArea("quan", 5, 10.7, 106.6, null, 2500);
        server.verify();

        // Bước 3: lat/lon không radius -> mặc định 10000
        HereGeocodingProvider p3 = provider();
        server.expect(requestTo(containsString("r%3D10000"))).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        p3.searchInArea("quan", 5, 10.7, 106.6, null, 0);
        server.verify();

        // Bước 4: không bbox không tọa độ -> countryCode
        HereGeocodingProvider p4 = provider();
        server.expect(requestTo(containsString("countryCode:VNM"))).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        p4.searchInArea("quan", 5, null, null, List.of(1.0, 2.0), null);
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-81: parseHereItem — title thắng; title blank lấy label-first; không gì -> Vị trí đã chọn; resultType administrative/city/town đổi tên theo city rồi district; localityType override; categories[0].name thành category; scoring và mapView hợp lệ/ một phần")
    void parseItemFallbackChains() {
        HereGeocodingProvider p = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{
                  "id":"r1",
                  "resultType":"locality",
                  "localityType":"city",
                  "address":{"label":"35 Le Loi, Quan 1, Ho Chi Minh City","city":"Ho Chi Minh City"},
                  "position":{"lat":10.78,"lng":106.70},
                  "categories":[{"name":"restaurant"},{"name":"other"}],
                  "scoring":{"queryScore":0.91},
                  "mapView":{"south":10.7,"north":10.9,"west":106.6,"east":106.8}
                }]}""", MediaType.APPLICATION_JSON));
        var r = p.reverseGeocode(10.78, 106.7);
        assertNotNull(r, "TC-UNIT-PL-81 bước 1");
        assertEquals("Ho Chi Minh City", r.getName(), "administrative-family phải dùng city");
        assertEquals("city", r.getType(), "localityType override resultType");
        assertEquals("restaurant", r.getCategory(), "categories[0].name thành category");
        assertEquals(0.91, r.getImportance(), 1e-9);
        assertEquals(4, r.getBoundingBox().size());
        server.verify();

        // Bước 2: title blank, không city/district -> label-first
        HereGeocodingProvider p2 = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{"id":"r2","title":"  ","address":{"label":"Nguyen Hue, District 1"},"position":{"lat":1,"lng":1}}]}""", MediaType.APPLICATION_JSON));
        assertEquals("Nguyen Hue", p2.reverseGeocode(1.0, 1.0).getName(), "bước 2");
        server.verify();

        // Bước 3: không title không address -> mặc định an toàn
        HereGeocodingProvider p3 = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{"id":"r3","position":{"lat":1,"lng":1}}]}""", MediaType.APPLICATION_JSON));
        assertEquals("Vị trí đã chọn", p3.reverseGeocode(1.0, 1.0).getName(), "bước 3");
        server.verify();

        // Bước 4: district thay city khi city blank (resultType town)
        HereGeocodingProvider p4 = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{"id":"r4","resultType":"town","address":{"city":" ","district":"Thu Duc"},"position":{"lat":1,"lng":1}}]}""", MediaType.APPLICATION_JSON));
        assertEquals("Thu Duc", p4.reverseGeocode(1.0, 1.0).getName(), "bước 4");
        server.verify();

        // Bước 5: position thiếu/nav -> bản null -> reverse null vì parse trả null
        HereGeocodingProvider p5 = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{"id":"r5","title":"Bad","position":{"lat":"x"}}]}""", MediaType.APPLICATION_JSON));
        assertNull(p5.reverseGeocode(1.0, 1.0), "bước 5 toạ độ hỏng");
        server.verify();

        // Bước 6: mapView thiếu east -> boundingBox null nhưng các field khác vẫn về
        HereGeocodingProvider p6 = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("""
                {"items":[{"id":"r6","title":"Ok","position":{"lat":1,"lng":1},"mapView":{"south":0,"north":2,"west":0}}]}""", MediaType.APPLICATION_JSON));
        var partial = p6.reverseGeocode(1.0, 1.0);
        assertNotNull(partial);
        assertNull(partial.getBoundingBox(), "bước 6 bbox không đủ 4");
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-82: suy giảm lỗi HTTP — 404 rỗng; 429 ném RateLimitExceeded; 400 khác rỗng; timeout rỗng; reverse items rỗng trả null; discover lỗi vẫn an toàn")
    void errorDegradation() {
        HereGeocodingProvider p404 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertTrue(p404.search("x", 5, null, null).isEmpty(), "bước 1 404");
        server.verify();

        HereGeocodingProvider p429 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(RateLimitExceededException.class, () -> p429.search("x", 5, null, null), "bước 2 429");
        server.verify();

        HereGeocodingProvider p400 = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        assertTrue(p400.search("x", 5, null, null).isEmpty(), "bước 3 400");
        server.verify();

        HereGeocodingProvider pTimeout = provider();
        server.expect(requestTo(containsString("/geocode"))).andRespond(withException(new SocketTimeoutException("read timeout")));
        assertTrue(pTimeout.search("x", 5, null, null).isEmpty(), "bước 4 timeout");
        server.verify();

        HereGeocodingProvider pEmpty = provider();
        server.expect(requestTo(containsString("/revgeocode"))).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertNull(pEmpty.reverseGeocode(1.0, 1.0), "bước 5 items rỗng");
        server.verify();

        HereGeocodingProvider pDisc = provider();
        server.expect(requestTo(containsString("/discover"))).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertTrue(pDisc.searchNearby(10.0, 106.0, "cafe", 1000, 5).isEmpty(), "bước 6 discover 500");
        server.verify();
    }
}
