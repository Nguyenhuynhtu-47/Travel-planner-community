package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.exception.RoutingProviderException;
import Travel_Planner.Travel_Planner.model.CachedRouteResult;
import Travel_Planner.Travel_Planner.model.WaypointCoordinate;
import Travel_Planner.Travel_Planner.service.impl.HereGeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.LocationIqGeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.OpenRouteServiceRoutingProvider;
import Travel_Planner.Travel_Planner.service.impl.TomTomPlacesProvider;
import java.net.SocketTimeoutException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HereGeocodingProviderTest {

    @Test
    @DisplayName("TC-UNIT-PL-05: HERE chưa cấu hình key — tìm kiếm/đảo mã/hàng xóm: gọi bất kỳ API nào → rỗng/null, isConfigured false")
    void unconfigured_returnsEmpty() {
        MapProperties props = new MapProperties();
        props.getGeocoding().setHereApiKey("");

        HereGeocodingProvider provider = new HereGeocodingProvider(RestClient.builder(), props);

        // Bước 1: danh tính nhà cung cấp và cờ cấu hình
        assertFalse(provider.isConfigured(), "TC-UNIT-PL-05 bước 1: thiếu key thì isConfigured phải false");
        assertEquals("HERE", provider.getProviderName());

        // Bước 2: mọi cửa API trả rỗng/null thay vì ném lỗi
        assertTrue(provider.search("Vũng Tàu", 10, null, null).isEmpty(), "TC-UNIT-PL-05 bước 2");
        assertTrue(provider.searchNearby(10.0, 106.0, "ALL", 1000, 10).isEmpty(), "TC-UNIT-PL-05 bước 2");
        assertNull(provider.reverseGeocode(10.0, 106.0), "TC-UNIT-PL-05 bước 2");
    }

    @Test
    @DisplayName("TC-UNIT-PL-06: HERE đã cấu hình — gọi /v1/geocode: JSON hợp lệ → map items; lỗi upstream 502 → trả rỗng không phá tìm kiếm")
    void configured_parsesGeocodeResponseAndFailsGracefully() {
        MapProperties props = new MapProperties();
        props.getGeocoding().setHereApiKey("here_test_key_123");

        // Bước 1: parses một items từ /v1/geocode, bao gồm position, type, bbox, provider
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HereGeocodingProvider provider = new HereGeocodingProvider(builder.build(), props);
        assertTrue(provider.isConfigured(), "TC-UNIT-PL-06 bước 1: có key thì isConfigured phải true");

        server.expect(requestTo(containsString("/v1/geocode")))
                .andRespond(withSuccess("""
                        {
                          "items": [
                            {
                              "title": "Thành phố Vũng Tàu, Bà Rịa - Vũng Tàu, Việt Nam",
                              "id": "here:cm:namedplace:20658428",
                              "resultType": "administrativeArea",
                              "localityType": "city",
                              "address": {
                                "label": "Thành phố Vũng Tàu, Bà Rịa - Vũng Tàu, Việt Nam",
                                "city": "Vũng Tàu",
                                "county": "Bà Rịa - Vũng Tàu",
                                "countryName": "Việt Nam"
                              },
                              "position": {
                                "lat": 10.3460,
                                "lng": 107.0843
                              },
                              "mapView": {
                                "west": 107.05,
                                "south": 10.30,
                                "east": 107.15,
                                "north": 10.45
                              },
                              "scoring": {
                                "queryScore": 0.98
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> results = provider.search("Vũng Tàu", 5, null, null);
        server.verify();

        assertEquals(1, results.size(), "TC-UNIT-PL-06 bước 1");
        LocationSearchResultResponse res = results.get(0);
        assertEquals("Vũng Tàu", res.getName());
        assertEquals(10.3460, res.getLatitude());
        assertEquals(107.0843, res.getLongitude());
        assertEquals("city", res.getType());
        assertEquals("HERE", res.getProvider());
        assertNotNull(res.getBoundingBox());

        // Bước 2: upstream 502 -> danh sách rỗng, không ném exception
        RestClient.Builder failingBuilder = RestClient.builder();
        MockRestServiceServer failingServer = MockRestServiceServer.bindTo(failingBuilder).build();
        HereGeocodingProvider failingProvider = new HereGeocodingProvider(failingBuilder.build(), props);
        failingServer.expect(requestTo(containsString("/v1/geocode")))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        List<LocationSearchResultResponse> failed = failingProvider.search("ErrorQuery", 5, null, null);
        assertNotNull(failed, "TC-UNIT-PL-06 bước 2");
        assertTrue(failed.isEmpty(), "Lỗi upstream phải suy giảm thành danh sách rỗng");
        failingServer.verify();
    }
}

class TomTomPlacesProviderTest {

    @Test
    @DisplayName("TC-UNIT-PL-64: suggest — gõ tên: gửi Unified view + lọc VN + Session-Id → placeId kiểu 'pois:id' mang cờ needsDetails, chưa có tọa độ")
    void suggestReturnsDetailsActionAndVietNamRestrictedQuery() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        MapProperties props = configured();
        TomTomPlacesProvider provider = new TomTomPlacesProvider(builder.build(), props);

        server.expect(requestTo(containsString("/maps/orbis/places/suggest")))
                .andExpect(header("TomTom-Api-Version", "3"))
                .andExpect(header("Session-Id", "123e4567-e89b-42d3-a456-426614174000"))
                .andExpect(content().string(containsString("\"geopoliticalView\":\"Unified\"")))
                .andExpect(content().string(containsString("\"countryCodesIso2\":[\"VN\"]")))
                .andRespond(withSuccess("""
                        {"results":[{"id":"poi-1","type":"poi","title":"Hồ Gươm",
                          "more":{"operation":"details","pathParameters":[
                            {"parameter":"type","argument":"pois"},
                            {"parameter":"id","argument":"poi-1"}]}}]}
                        """, MediaType.APPLICATION_JSON));

        // Bước 1: request đúng hợp đồng header/body
        List<LocationSearchResultResponse> results = provider.suggest("Hồ Gươm", 5, 21.0, 105.8,
                "123e4567-e89b-42d3-a456-426614174000");
        server.verify();

        // Bước 2: mapping suggestion -> placeId ghép kiểu 'type:id' và cờ cần gọi details
        assertEquals(1, results.size(), "TC-UNIT-PL-64 bước 2");
        assertEquals("pois:poi-1", results.get(0).getPlaceId());
        assertEquals("pois", results.get(0).getProviderType());
        assertTrue(results.get(0).getRequiresDetails(), "Suggest chưa có vị trí nên phải cần details");
        assertNull(results.get(0).getLatitude());
    }

    @Test
    @DisplayName("TC-UNIT-PL-65: details — chọn một suggestion: gọi /places/details/pois/{id} với Unified view → bù đủ tọa độ, tắt cờ needsDetails")
    void detailsResolvesCoordinatesForSelectedSuggestion() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TomTomPlacesProvider provider = new TomTomPlacesProvider(builder.build(), configured());
        server.expect(requestTo(containsString("/places/details/pois/poi-1?geopoliticalView=Unified")))
                .andRespond(withSuccess("""
                        {"result":{"id":"poi-1","type":"poi","title":"Hồ Gươm",
                          "position":{"coordinates":[105.8522,21.0285]},
                          "address":{"freeformAddress":"Hoàn Kiếm, Hà Nội, Việt Nam"}}}
                        """, MediaType.APPLICATION_JSON));

        // Bước 1: chi tiết bù tọa độ [lon,lat] và xác nhận đã resolve xong
        LocationSearchResultResponse result = provider.details("pois", "poi-1", null);
        server.verify();
        assertEquals(21.0285, result.getLatitude(), "TC-UNIT-PL-65 bước 1");
        assertEquals(105.8522, result.getLongitude());
        assertEquals("pois:poi-1", result.getPlaceId());
        assertEquals("TOMTOM", result.getProvider());
        assertFalse(result.getRequiresDetails(), "Bản details đã đủ vị trí thì không còn needsDetails");
    }

    @Test
    @DisplayName("TC-UNIT-PL-66: discover — khám phá theo từ khóa: giữ Unified view và bộ lọc VN → trả POI kèm tọa độ")
    void discoverUsesSupportedViewAndKeepsVietNamFilter() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TomTomPlacesProvider provider = new TomTomPlacesProvider(builder.build(), configured());

        server.expect(requestTo(containsString("/maps/orbis/places/discover")))
                .andExpect(content().string(containsString("\"geopoliticalView\":\"Unified\"")))
                .andExpect(content().string(containsString("\"countryCodesIso2\":[\"VN\"]")))
                .andRespond(withSuccess("""
                        {"results":[{"id":"poi-1","type":"poi","title":"Hồ Gươm",
                          "position":{"coordinates":[105.8522,21.0285]}}]}
                        """, MediaType.APPLICATION_JSON));

        // Bước 1: discover giữ nguyên bộ lọc chính trị và map tọa độ trực tiếp
        List<LocationSearchResultResponse> results = provider.discover("Hồ Gươm", null, null, null, null);

        server.verify();
        assertEquals(1, results.size(), "TC-UNIT-PL-66 bước 1");
        assertEquals(21.0285, results.get(0).getLatitude());
        assertEquals(105.8522, results.get(0).getLongitude());
    }

    private MapProperties configured() {
        MapProperties properties = new MapProperties();
        properties.getTomtom().setEnabled(true);
        properties.getTomtom().setApiKey("test-key");
        return properties;
    }
}

class OpenRouteServiceRoutingProviderTest {

    private MapProperties mapProperties;
    private MockRestServiceServer mockServer;
    private OpenRouteServiceRoutingProvider provider;

    private static final String SAMPLE_ORS_GEOJSON = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [105.85444, 21.02851],
                      [105.84500, 21.02900],
                      [105.83605, 21.02935]
                    ]
                  },
                  "properties": {
                    "summary": {
                      "distance": 4250.5,
                      "duration": 720.0
                    }
                  }
                }
              ]
            }
            """;

    @BeforeEach
    void setUp() {
        mapProperties = new MapProperties();
        mapProperties.getRouting().setApiKey("test-ors-api-key");
        mapProperties.getRouting().setBaseUrl("https://api.heigit.org/openrouteservice");
        mapProperties.getRouting().setTimeoutMs(4000);
        mapProperties.getRouting().setMaxWaypoints(50);

        RestClient.Builder restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        provider = new OpenRouteServiceRoutingProvider(restClientBuilder.build(), mapProperties);
    }

    private static List<WaypointCoordinate> twoWaypoints() {
        return List.of(
                new WaypointCoordinate(21.02851, 105.85444),
                new WaypointCoordinate(21.02935, 105.83605)
        );
    }

    private static List<WaypointCoordinate> twoShortWaypoints() {
        return List.of(
                new WaypointCoordinate(21.01, 105.01),
                new WaypointCoordinate(21.02, 105.02)
        );
    }

    @Test
    @DisplayName("TC-UNIT-PL-20: isConfigured — khóa routing: key có giá trị → true; key rỗng hoặc chỉ khoảng trắng → false")
    void isConfiguredReflectsApiKeyPresence() {
        // Bước 1: key hợp lệ
        assertTrue(provider.isConfigured(), "TC-UNIT-PL-20 bước 1");

        // Bước 2: key rỗng
        mapProperties.getRouting().setApiKey("");
        assertFalse(provider.isConfigured(), "TC-UNIT-PL-20 bước 2");

        // Bước 3: key chỉ chứa khoảng trắng vẫn coi như chưa cấu hình
        mapProperties.getRouting().setApiKey("   ");
        assertFalse(provider.isConfigured(), "TC-UNIT-PL-20 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-PL-21: calculateRoute thành công — driving và walking: gọi đúng profile, trả GeoJSON ACTUAL_ROAD, tọa độ [lon,lat]; motorcycle dùng lại driving-car")
    void calculateRouteParsesGeojsonAndMapsTravelModes() {
        // Bước 1: driving -> /v2/directions/driving-car/geojson, parse summary + geometry
        mockServer.expect(requestTo("https://api.heigit.org/openrouteservice/v2/directions/driving-car/geojson"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "test-ors-api-key"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess(SAMPLE_ORS_GEOJSON, MediaType.parseMediaType("application/geo+json")));
        // Khai báo cả hai expectation trước khi phát request: MockRestServiceServer không nhận thêm sau request đầu tiên
        mockServer.expect(requestTo("https://api.heigit.org/openrouteservice/v2/directions/foot-walking/geojson"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(SAMPLE_ORS_GEOJSON, MediaType.parseMediaType("application/geo+json")));

        CachedRouteResult driving = provider.calculateRoute("driving", twoWaypoints());

        assertNotNull(driving, "TC-UNIT-PL-21 bước 1");
        assertEquals("ACTUAL_ROAD", driving.routeType());
        assertEquals("OPEN_ROUTE_SERVICE", driving.provider());
        assertEquals(4250.5, driving.totalDistanceMeters());
        assertEquals(720.0, driving.totalDurationSeconds());
        assertNotNull(driving.directDistanceMeters());
        assertTrue(driving.directDistanceMeters() > 0);
        assertEquals(3, driving.geometryCoordinates().size());

        // Kiểm tra thứ tự tọa độ GeoJSON: [lon, lat]
        assertEquals(105.85444, driving.geometryCoordinates().get(0).get(0));
        assertEquals(21.02851, driving.geometryCoordinates().get(0).get(1));

        // Bước 2: walking -> profile foot-walking, vẫn là đường thật
        CachedRouteResult walking = provider.calculateRoute("walking", twoWaypoints());

        assertNotNull(walking, "TC-UNIT-PL-21 bước 2");
        assertEquals("ACTUAL_ROAD", walking.routeType());
        mockServer.verify();

        // Bước 3: motorcycle dùng lại network driving-car
        assertEquals("driving-car", OpenRouteServiceRoutingProvider.mapModeToProfile("motorcycle"),
                "TC-UNIT-PL-21 bước 3: xe máy phải dùng profile đường bộ ô tô");
    }

    @Test
    @DisplayName("TC-UNIT-PL-22: calculateRoute chặn đầu vào — mode lạ, dưới 2 điểm, vượt maxWaypoints → 400; thiếu key → 503, không phát request HTTP")
    void calculateRouteRejectsInvalidInputAndUnconfiguredProvider() {
        // Bước 1: mode không được hỗ trợ -> 400
        BadRequestException badMode = assertThrows(BadRequestException.class,
                () -> provider.calculateRoute("flying", twoWaypoints()), "TC-UNIT-PL-22 bước 1");
        assertTrue(badMode.getMessage().contains("không được hỗ trợ"));

        // Bước 2: fewer than 2 waypoints (1, rỗng, null) -> 400
        assertThrows(BadRequestException.class, () -> provider.calculateRoute("driving",
                List.of(new WaypointCoordinate(21.02851, 105.85444))), "TC-UNIT-PL-22 bước 2");
        assertThrows(BadRequestException.class, () -> provider.calculateRoute("driving", List.of()));
        assertThrows(BadRequestException.class, () -> provider.calculateRoute("driving", null));

        // Bước 3: vượt maxWaypoints -> 400 kèm thông báo giới hạn
        mapProperties.getRouting().setMaxWaypoints(3);
        List<WaypointCoordinate> tooMany = List.of(
                new WaypointCoordinate(21.01, 105.01),
                new WaypointCoordinate(21.02, 105.02),
                new WaypointCoordinate(21.03, 105.03),
                new WaypointCoordinate(21.04, 105.04)
        );
        BadRequestException overflow = assertThrows(BadRequestException.class,
                () -> provider.calculateRoute("driving", tooMany), "TC-UNIT-PL-22 bước 3");
        assertTrue(overflow.getMessage().contains("vượt quá giới hạn"));
        mapProperties.getRouting().setMaxWaypoints(50);

        // Bước 4: thiếu key -> 503 trước khi gọi HTTP
        mapProperties.getRouting().setApiKey("");
        RoutingProviderException unconfigured = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-22 bước 4");
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unconfigured.getStatus());
    }

    @Test
    @DisplayName("TC-UNIT-PL-23: calculateRoute chịu lỗi upstream — 429/404/500/timeout/JSON rỗng: ánh xạ đúng HTTP status, cờ rate-limit và timeout")
    void calculateRouteMapsUpstreamFailuresToStructuredExceptions() {
        String url = "https://api.heigit.org/openrouteservice/v2/directions/driving-car/geojson";

        // Năm kịch bản upstream trên cùng một endpoint, xử lý theo thứ tự
        mockServer.expect(requestTo(url)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        mockServer.expect(requestTo(url)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        mockServer.expect(requestTo(url)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        mockServer.expect(requestTo(url)).andRespond(withException(new SocketTimeoutException("Connection timed out")));
        mockServer.expect(requestTo(url)).andRespond(withSuccess(
                "{\"type\":\"FeatureCollection\",\"features\":[]}", MediaType.APPLICATION_JSON));

        // Bước 1: 429 -> rate limit
        RoutingProviderException limited = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-23 bước 1");
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, limited.getStatus());
        assertTrue(limited.isRateLimit());

        // Bước 2: 404 -> không tìm được tuyến
        RoutingProviderException noRoute = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-23 bước 2");
        assertEquals(HttpStatus.NOT_FOUND, noRoute.getStatus());

        // Bước 3: 500 -> lỗi server upstream
        RoutingProviderException serverError = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-23 bước 3");
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, serverError.getStatus());

        // Bước 4: timeout -> 504 kèm cờ timeout
        RoutingProviderException timeout = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-23 bước 4");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, timeout.getStatus());
        assertTrue(timeout.isTimeout());

        // Bước 5: payload không có feature -> 404 có cấu trúc, không NPE
        RoutingProviderException malformed = assertThrows(RoutingProviderException.class,
                () -> provider.calculateRoute("driving", twoShortWaypoints()), "TC-UNIT-PL-23 bước 5");
        assertEquals(HttpStatus.NOT_FOUND, malformed.getStatus());

        mockServer.verify();
    }
}

class ProviderFailureAndResilienceTest {

    private MapProperties props;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");
        props.getGeocoding().setBaseUrl("https://us1.locationiq.com/v1");
    }

    /** Gắn một MockRestServiceServer mới cho từng kịch bản HTTP để các expectation không chồng nhau. */
    private LocationIqGeocodingProvider offlineProvider() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new LocationIqGeocodingProvider(builder.build(), props);
    }

    @Test
    @DisplayName("TC-UNIT-PL-44: Thiếu API key — provider chưa cấu hình: search và reverse → danh sách rỗng/null, isConfigured false, không ném exception")
    void unconfiguredKeyDegradesToEmptyResults() {
        MapProperties unconfigured = new MapProperties();
        unconfigured.getGeocoding().setApiKey("");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(RestClient.builder(), unconfigured);

        // Bước 1: cờ cấu hình tắt
        assertFalse(provider.isConfigured(), "TC-UNIT-PL-44 bước 1");

        // Bước 2: search trả rỗng thay vì ném lỗi
        List<LocationSearchResultResponse> results = provider.search("Hà Nội", 5, null, null);
        assertNotNull(results, "TC-UNIT-PL-44 bước 2");
        assertTrue(results.isEmpty());

        // Bước 3: thêm query khác và reverse cũng an toàn
        assertTrue(provider.search("Đà Lạt", 10, null, null).isEmpty(), "TC-UNIT-PL-44 bước 3");
        assertNull(provider.reverseGeocode(11.94, 108.43), "Reverse khi thiếu key phải trả null");
    }

    @Test
    @DisplayName("TC-UNIT-PL-45: LocationIQ HTTP 404 — không có kết quả: search và autocomplete đều 404 → trả rỗng, không exception, cả hai request đã phát")
    void upstreamNotFoundReturnsEmptyList() {
        // Bước 1: query có dấu
        LocationIqGeocodingProvider provider = offlineProvider();
        server.expect(requestTo(containsString("/search"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(containsString("/autocomplete"))).andRespond(withStatus(HttpStatus.NOT_FOUND));

        List<LocationSearchResultResponse> results = provider.search("unknown place", 5, null, null);
        server.verify();
        assertNotNull(results, "TC-UNIT-PL-45 bước 1");
        assertTrue(results.isEmpty(), "HTTP 404 phải cho danh sách rỗng, không phải exception");

        // Bước 2: query không dấu, không tồn tại
        LocationIqGeocodingProvider second = offlineProvider();
        server.expect(requestTo(containsString("/search"))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(containsString("/autocomplete"))).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertTrue(second.search("DiaDiemKhongCoThat123", 10, null, null).isEmpty(), "TC-UNIT-PL-45 bước 2");
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-46: LocationIQ HTTP 5xx — lỗi server upstream: search và reverse đều → AppException 502 Bad Gateway")
    void upstreamServerErrorThrowsStructuredBadGateway() {
        // Bước 1: /search 500 -> 502
        LocationIqGeocodingProvider provider = offlineProvider();
        server.expect(requestTo(containsString("/search"))).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        AppException searchFailure = assertThrows(AppException.class,
                () -> provider.search("Đà Nẵng", 5, null, null), "TC-UNIT-PL-46 bước 1");
        assertEquals(HttpStatus.BAD_GATEWAY, searchFailure.getStatus());

        // Bước 2: /v1/reverse 502 -> 502
        LocationIqGeocodingProvider reverseProvider = offlineProvider();
        server.expect(requestTo(containsString("/v1/reverse"))).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        AppException reverseFailure = assertThrows(AppException.class,
                () -> reverseProvider.reverseGeocode(21.0, 105.0), "TC-UNIT-PL-46 bước 2");
        assertEquals(HttpStatus.BAD_GATEWAY, reverseFailure.getStatus());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-47: LocationIQ timeout — read timed out (mock client và socket thật): → AppException 504 Gateway Timeout")
    void upstreamTimeoutThrowsGatewayTimeout() {
        // Bước 1: RestClient mock ném ResourceAccessException ở tầng retrieve
        RestClient mockClient = mock(RestClient.class);
        RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        when(mockClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(any(java.net.URI.class))).thenReturn(uriSpec);
        when(uriSpec.retrieve()).thenThrow(new ResourceAccessException("Read timed out", new SocketTimeoutException()));

        LocationIqGeocodingProvider mockedProvider = new LocationIqGeocodingProvider(mockClient, props);

        AppException viaMock = assertThrows(AppException.class,
                () -> mockedProvider.search("Sa Pa", 5, null, null), "TC-UNIT-PL-47 bước 1");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, viaMock.getStatus());

        // Bước 2: MockRestServiceServer mô phỏng SocketTimeoutException trên /search
        LocationIqGeocodingProvider serverProvider = offlineProvider();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        AppException viaServer = assertThrows(AppException.class,
                () -> serverProvider.search("Huế", 10, null, null), "TC-UNIT-PL-47 bước 2");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, viaServer.getStatus());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-48: LocationIQ upstream 429 — vượt quota: search → RateLimitExceededException mang status 429")
    void upstreamRateLimitThrowsRateLimitExceeded() {
        LocationIqGeocodingProvider provider = offlineProvider();
        server.expect(requestTo(containsString("/search"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        // Bước 1: 429 được dịch thành lỗi giới hạn tần suất của hệ thống
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> provider.search("Đà Nẵng", 10, null, null), "TC-UNIT-PL-48 bước 1");
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-49: Payload bất ngờ — JSON mảng rỗng hoặc object sai kiểu: parse an toàn → danh sách rỗng, không crash")
    void emptyAndMalformedPayloadsAreHandledSafely() {
        // Bước 1: mảng rỗng []
        LocationIqGeocodingProvider emptyProvider = offlineProvider();
        server.expect(requestTo(containsString("/search"))).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/autocomplete"))).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> empty = emptyProvider.search("query", 5, null, null);
        server.verify();
        assertNotNull(empty, "TC-UNIT-PL-49 bước 1");
        assertTrue(empty.isEmpty());

        // Bước 2: object thay vì array -> vẫn an toàn
        LocationIqGeocodingProvider malformedProvider = offlineProvider();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("{\"unexpected\":\"object_not_array\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/autocomplete")))
                .andRespond(withSuccess("{\"unexpected\":\"object_not_array\"}", MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> malformed = malformedProvider.search("query", 5, null, null);
        server.verify();
        assertNotNull(malformed, "TC-UNIT-PL-49 bước 2");
        assertTrue(malformed.isEmpty(), "JSON sai cấu trúc phải suy giảm thành rỗng");
    }

    @Test
    @DisplayName("TC-UNIT-PL-50: Nearby chưa bật — tính năng hàng xóm tắt: searchNearby → AppException 503 Service Unavailable")
    void nearbyDisabledReturnsServiceUnavailable() {
        MapProperties disabled = new MapProperties();
        disabled.getGeocoding().setApiKey("test_pk_123");
        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(RestClient.builder(), disabled);

        // Bước 1: nearbyEnabled mặc định tắt -> 503
        AppException ex = assertThrows(AppException.class,
                () -> provider.searchNearby(21.0, 105.0, "ALL", 5000, 10), "TC-UNIT-PL-50 bước 1");
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
    }

    @Test
    @DisplayName("TC-UNIT-PL-51: Tham số request LocationIQ — query Việt Nam/không dấu/có tọa độ: gửi accept-language, countrycodes, viewbox; loại tọa độ thiếu, giữ 0,0")
    void searchRequestParametersAndCoordinateSanitising() {
        // Bước 1: hàng thiếu tọa độ bị loại, hàng (0,0) hợp lệ được giữ
        LocationIqGeocodingProvider zeroProvider = offlineProvider();
        server.expect(requestTo(allOf(
                containsString("/search"),
                containsString("countrycodes=vn"),
                containsString("accept-language=vi"))))
                .andRespond(withSuccess("""
                        [
                          {"place_id":"bad","display_name":"No coordinates"},
                          {"osm_type":"node","osm_id":1,"display_name":"Zero Point","lat":"0","lon":"0"}
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> zeroCoords = zeroProvider.search("point", 10, null, null);
        assertEquals(1, zeroCoords.size(), "TC-UNIT-PL-51 bước 1: bản ghi không tọa độ phải bị loại");
        assertEquals(0.0, zeroCoords.get(0).getLatitude());
        assertEquals(0.0, zeroCoords.get(0).getLongitude(), "Tọa độ (0,0) là hợp lệ, không được coi là thiếu");
        server.verify();

        // Bước 2: query có dấu được URL-encode và gửi kèm accept-language=vi
        LocationIqGeocodingProvider viProvider = offlineProvider();
        server.expect(requestTo(allOf(
                containsString("/search"),
                containsString("accept-language=vi"),
                containsString("q=qu%C3%A1n%20c%C3%A0%20ph%C3%AA"))))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "101",
                            "osm_type": "node",
                            "osm_id": 555,
                            "display_name": "Cà Phê Trứng, 39 Nguyễn Hữu Huân, Hà Nội",
                            "display_place": "Cà Phê Trứng",
                            "lat": "21.0345",
                            "lon": "105.8541",
                            "class": "amenity",
                            "type": "cafe"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> viResults = viProvider.search("quán cà phê", 5, null, null);
        assertEquals(1, viResults.size(), "TC-UNIT-PL-51 bước 2");
        assertEquals("Cà Phê Trứng", viResults.get(0).getName());
        assertEquals("cafe", viResults.get(0).getCategory());
        server.verify();

        // Bước 3: có tọa độ người dùng -> sinh viewbox proximity, không nhét lat/lon trần vào query string
        LocationIqGeocodingProvider viewboxProvider = offlineProvider();
        server.expect(requestTo(allOf(
                containsString("/search"),
                containsString("viewbox="),
                containsString("bounded=0"),
                not(containsString("importancesort=0")),
                not(containsString("lat=")),
                not(containsString("lon=")))))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "202",
                            "osm_type": "node",
                            "osm_id": 888,
                            "display_name": "Tiệm Bánh Tiramisu, Quận 1, Hồ Chí Minh",
                            "display_place": "Tiệm Bánh Tiramisu",
                            "lat": "10.7769",
                            "lon": "106.7009",
                            "class": "shop",
                            "type": "bakery"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> biased = viewboxProvider.search("tiệm bánh", 5, 10.7769, 106.7009);
        assertEquals(1, biased.size(), "TC-UNIT-PL-51 bước 3");
        assertEquals("Tiệm Bánh Tiramisu", biased.get(0).getName());
        assertEquals("bakery", biased.get(0).getCategory());
        server.verify();

        // Bước 4: query không dấu vẫn được gửi nguyên vẹn và parse đúng
        LocationIqGeocodingProvider unaccentedProvider = offlineProvider();
        server.expect(requestTo(allOf(
                containsString("/search"),
                containsString("q=tiem%20banh"))))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "707",
                            "osm_type": "node",
                            "osm_id": 111,
                            "display_name": "Tiệm Bánh ABC, Nguyễn Trãi, Quận 5",
                            "display_place": "Tiệm Bánh ABC",
                            "lat": "10.7550",
                            "lon": "106.6700",
                            "class": "shop",
                            "type": "bakery"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> unaccented = unaccentedProvider.search("tiem banh", 5, null, null);
        assertEquals(1, unaccented.size(), "TC-UNIT-PL-51 bước 4");
        assertEquals("Tiệm Bánh ABC", unaccented.get(0).getName());
        assertEquals("bakery", unaccented.get(0).getCategory());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-52: Parser LocationIQ — kết quả nhiều bản: ưu tiên name:vi, giữ brand gốc, khử trùng lặp theo place_id và tọa độ")
    void responseParserPrefersVietnameseNameAndDeduplicates() {
        // Bước 1: ưu tiên name:vi hơn display_name tiếng Anh
        LocationIqGeocodingProvider viNameProvider = offlineProvider();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "303",
                            "osm_type": "way",
                            "osm_id": 999,
                            "display_name": "Notre Dame Cathedral of Saigon, Công xã Paris, Bến Nghé, Quận 1, Hồ Chí Minh",
                            "display_place": "Notre Dame Cathedral of Saigon",
                            "address": {
                              "name:vi": "Nhà thờ Đức Bà Sài Gòn",
                              "name": "Notre Dame Cathedral of Saigon"
                            },
                            "lat": "10.7797",
                            "lon": "106.6990",
                            "class": "tourism",
                            "type": "attraction"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> viName = viNameProvider.search("Nhà thờ Đức Bà", 5, null, null);
        assertEquals(1, viName.size(), "TC-UNIT-PL-52 bước 1");
        assertEquals("Nhà thờ Đức Bà Sài Gòn", viName.get(0).getName(), "Phải lấy tên tiếng Việt");
        server.verify();

        // Bước 2: brand quốc tế không có name:vi được giữ nguyên bản
        LocationIqGeocodingProvider brandProvider = offlineProvider();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "404",
                            "osm_type": "node",
                            "osm_id": 1234,
                            "display_name": "Starbucks Reserve Han Thuyen, Hàn Thuyên, Bến Nghé, Quận 1, Hồ Chí Minh",
                            "display_place": "Starbucks Reserve Han Thuyen",
                            "lat": "10.7788",
                            "lon": "106.6985",
                            "class": "amenity",
                            "type": "cafe"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> brand = brandProvider.search("Starbucks", 5, null, null);
        assertEquals(1, brand.size(), "TC-UNIT-PL-52 bước 2");
        assertEquals("Starbucks Reserve Han Thuyen", brand.get(0).getName());
        assertEquals("cafe", brand.get(0).getCategory());
        server.verify();

        // Bước 3: trùng place_id và trùng tọa độ gần tuyệt đối -> còn một
        LocationIqGeocodingProvider dedupProvider = offlineProvider();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("""
                        [
                          {
                            "place_id": "505",
                            "osm_type": "node",
                            "osm_id": 777,
                            "display_name": "Phở Hòa Pasteur, 260C Pasteur, Quận 3, Hồ Chí Minh",
                            "display_place": "Phở Hòa Pasteur",
                            "lat": "10.7876",
                            "lon": "106.6899",
                            "class": "amenity",
                            "type": "restaurant"
                          },
                          {
                            "place_id": "505",
                            "osm_type": "node",
                            "osm_id": 777,
                            "display_name": "Phở Hòa Pasteur, 260C Pasteur, Quận 3, Hồ Chí Minh",
                            "display_place": "Phở Hòa Pasteur",
                            "lat": "10.7876",
                            "lon": "106.6899",
                            "class": "amenity",
                            "type": "restaurant"
                          },
                          {
                            "place_id": "506",
                            "osm_type": "way",
                            "osm_id": 888,
                            "display_name": "Phở Hòa Pasteur, Pasteur, Hồ Chí Minh",
                            "display_place": "Phở Hòa Pasteur",
                            "lat": "10.78761",
                            "lon": "106.68991",
                            "class": "amenity",
                            "type": "restaurant"
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> deduped = dedupProvider.search("Phở Hòa", 5, null, null);
        assertEquals(1, deduped.size(), "TC-UNIT-PL-52 bước 3: bản trùng place_id và trùng khóa tọa độ phải bị loại");
        assertEquals("Phở Hòa Pasteur", deduped.get(0).getName());
        server.verify();
    }

    @Test
    @DisplayName("TC-UNIT-PL-53: Reverse geocode — đảo tọa độ thành địa chỉ: gửi accept-language=vi cùng lat/lon → trả tên đường Việt Nam")
    void reverseGeocodeSendsVietnameseLanguageParam() {
        LocationIqGeocodingProvider provider = offlineProvider();
        server.expect(requestTo(allOf(
                containsString("/v1/reverse"),
                containsString("accept-language=vi"),
                containsString("lat=10.7769"),
                containsString("lon=106.7009"))))
                .andRespond(withSuccess("""
                        {
                          "place_id": "606",
                          "osm_type": "node",
                          "osm_id": 999,
                          "display_name": "Đồng Khởi, Bến Nghé, Quận 1, Thành phố Hồ Chí Minh",
                          "display_place": "Đường Đồng Khởi",
                          "lat": "10.7769",
                          "lon": "106.7009"
                        }
                        """, MediaType.APPLICATION_JSON));

        // Bước 1: request đúng tham số và response được map tên ưu tiên display_place
        LocationSearchResultResponse response = provider.reverseGeocode(10.7769, 106.7009);
        assertNotNull(response, "TC-UNIT-PL-53 bước 1");
        assertEquals("Đường Đồng Khởi", response.getName());
        server.verify();
    }
}
