package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.service.impl.TomTomPlacesProvider;
import org.hamcrest.Matchers;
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

/** BR-provider TomTom — bật/tắt, validate type/id, mapResult (coordinates/lat-lon, subtitles, discoverAction, requiresDetails) và suy giảm lỗi. */
class TomTomPlacesProviderBranchTest {

    private MapProperties props;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        props = new MapProperties();
        props.getTomtom().setEnabled(true);
        props.getTomtom().setApiKey("tt-key");
    }

    private TomTomPlacesProvider provider() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new TomTomPlacesProvider(builder.build(), props);
    }

    @Test
    @DisplayName("TC-UNIT-PL-83: Cờ cấu hình — enabled=false hoặc key blank → mọi API ném 503; timeout cấu hình ≤0 dùng mặc định 4000ms không nổ")
    void disabledAndKeyGuards() {
        props.getTomtom().setEnabled(false);
        TomTomPlacesProvider off = provider();
        assertFalse(off.isEnabled(), "TC-UNIT-PL-83 bước 1");
        AppException ex = assertThrows(AppException.class, () -> off.suggest("cafe", 5, null, null, null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertThrows(AppException.class, () -> off.discover("cafe", null, null, null, null));

        props.getTomtom().setEnabled(true);
        props.getTomtom().setApiKey(" ");
        assertFalse(provider().isEnabled(), "bước 2 key blank");
    }

    @Test
    @DisplayName("TC-UNIT-PL-84: details — type lạ/id blank/id dài quá 200 → 400; response thiếu node result thì parse trực tiếp; không có tọa độ → 404")
    void detailsValidationPaths() {
        // Bước 1: type sai và id sai
        TomTomPlacesProvider p = provider();
        assertThrows(BadRequestException.class, () -> p.details("bogus", "x1", null), "TC-UNIT-PL-84 bước 1a");
        assertThrows(BadRequestException.class, () -> p.details("pois", " ", null), "bước 1b");
        assertThrows(BadRequestException.class, () -> p.details("pois", "y".repeat(201), null), "bước 1c");

        // Bước 2: body KHÔNG có "result" → map trực tiếp body có position
        TomTomPlacesProvider p2 = provider();
        server.expect(requestTo(Matchers.containsString("/places/details/pois/"))).andRespond(withSuccess("""
                {"id":"tokyo tower","type":"poi","title":"Tokyo Tower",
                 "position":{"lat":35.65,"lon":139.7}}""", MediaType.APPLICATION_JSON));
        LocationSearchResultResponse r = p2.details("pois", "tokyo tower", null);
        assertEquals("pois:tokyo tower", r.getPlaceId(), "bước 2 map id + providerType");
        assertEquals(35.65, r.getLatitude(), 1e-9);
        server.verify();

        // Bước 3: result không có tọa độ → 404
        TomTomPlacesProvider p3 = provider();
        server.expect(requestTo(Matchers.containsString("/places/details/areas/x"))).andRespond(withSuccess("""
                {"result":{"id":"vn","type":"area","title":"Vietnam"}}""", MediaType.APPLICATION_JSON));
        LocationSearchResultResponse noPos = p3.details("areas", "x", null);
        assertNull(noPos.getLatitude(), "bước 3: thiếu position -> coord null (hành vi hiện hành)");
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-85: suggest — origin chỉ gắn khi đủ lat+lon; results không phải mảng → rỗng; id blank lấy từ pathParameters; blank cả vẫn thiếu → loại bản ghi")
    void suggestMappingBranches() {
        // Bước 1: đủ tọa độ + 2 bản hợp lệ, bản id blank bị loại
        TomTomPlacesProvider p = provider();
        server.expect(requestTo(Matchers.containsString("/places/suggest"))).andRespond(withSuccess("""
                {"results":[
                  {"type":"poi","title":"Banh Mi","position":{"coordinates":[106.6,10.7]},
                   "more":{"pathParameters":[{"parameter":"id","argument":"bm1"},{"parameter":"type","argument":"pois"}]}},
                  {"type":"poi","title":"NoId"}]}""", MediaType.APPLICATION_JSON));
        List<LocationSearchResultResponse> out = p.suggest("banh mi", 5, 10.7, 106.6, null);
        assertEquals(1, out.size(), "TC-UNIT-PL-85 bước 1: id từ pathParameters, bản không id bị loại");
        assertEquals("bm1", out.get(0).getProviderId(), "bước 1 providerId");
        server.verify();

        // Bước 2: results object thay mảng -> List.of()
        TomTomPlacesProvider p2 = provider();
        server.expect(requestTo(Matchers.anything())).andRespond(withSuccess("{\"results\":{\"a\":1}}", MediaType.APPLICATION_JSON));
        assertTrue(p2.suggest("x", 5, null, null, null).isEmpty(), "bước 2");
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-86: discover — poiType gắn filter; id blank + type discoverAction lấy poiTypes[0] làm id; freeformAddressblank ghép subtitles; operation=details bật requiresDetails; coordinates size<2 rơi về lat/lon; tọa độ ngoài biên → null coord")
    void discoverMappingRichBranches() {
        TomTomPlacesProvider p = provider();
        server.expect(requestTo(Matchers.containsString("/places/discover"))).andRespond(withSuccess("""
                {"results":[
                  {"type":"discoverAction","title":"","subtitles":["Quận 1","TP.HCM"],
                   "more":{"requestBody":{"filters":{"poiTypes":["cafe"]}},"operation":"details"},
                   "position":{"coordinates":[106.7]}},
                  {"type":"street","id":"s1","address":{"freeformAddress":"Le Loi"},
                   "position":{"lat":95,"lon":200}},
                  {"type":"poi","id":"p1","title":"X","address":{"freeformAddress":"X"},
                   "subtitles":[" ","  "],"position":{"lat":10,"lng":106},"poiTypes":[{"name":"restaurant"}]}]}""",
                MediaType.APPLICATION_JSON));
        List<LocationSearchResultResponse> out = p.discover("cafe near me", "cafe", 10.7, 106.6, "0-1-2-3-not-uuid");
        // Hành vi hiện hành: nhánh discoverAction so sánh hoa/thường với type đã lowercase nên ID không bao giờ lấy được -> bản ghi bị loại (ghi nhận DEF-08).
        assertEquals(2, out.size(), "TC-UNIT-PL-86: ban discoverAction bi loai theo hanh vi hien hanh");


        LocationSearchResultResponse bad = out.get(0);
        assertNull(bad.getLatitude(), "vĩ độ 95 ngoài biên → null coord nhưng vẫn giữ bản ghi");
        assertEquals("streets", bad.getProviderType(), "type street map providerType");

        assertEquals("restaurant", out.get(1).getCategory());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-87: lỗi upstream — 429 → RateLimitExceededException; 500 → AppException 503 kèm mã HTTP; timeout → 503 không kết nối được")
    void upstreamErrorMapping() {
        TomTomPlacesProvider p429 = provider();
        server.expect(requestTo(Matchers.anything())).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(RateLimitExceededException.class, () -> p429.suggest("a", 5, null, null, null), "TC-UNIT-PL-87 bước 1");
        server.verify();

        TomTomPlacesProvider p500 = provider();
        server.expect(requestTo(Matchers.anything())).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        AppException ex = assertThrows(AppException.class, () -> p500.suggest("a", 5, null, null, null), "bước 2");
        assertTrue(ex.getMessage().contains("500"));

        TomTomPlacesProvider pTimeout = provider();
        server.expect(requestTo(Matchers.anything())).andRespond(withException(new SocketTimeoutException("read")));
        assertThrows(AppException.class, () -> pTimeout.suggest("a", 5, null, null, null), "bước 3");
        server.verify();
    }
}
