package Travel_Planner.Travel_Planner.unit.place;

import Travel_Planner.Travel_Planner.config.MapProperties;
import Travel_Planner.Travel_Planner.dto.location.GeographicTargetArea;
import Travel_Planner.Travel_Planner.dto.location.ParsedLocationQuery;
import Travel_Planner.Travel_Planner.dto.location.SearchIntent;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.RateLimitExceededException;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.GeocodingProvider;
import Travel_Planner.Travel_Planner.service.GeographicFilterService;
import Travel_Planner.Travel_Planner.service.LocationRankingService;
import Travel_Planner.Travel_Planner.service.QueryUnderstandingService;
import Travel_Planner.Travel_Planner.service.impl.HereGeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.LocationIqGeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.LocationServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.TomTomPlacesProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

public class ProviderFailureAndResilienceTest {

    private LocationIqGeocodingProvider locationIqProvider;
    private HereGeocodingProvider hereProvider;
    private TomTomPlacesProvider tomTomProvider;
    private PlaceRepository placeRepository;
    private AdministrativeAreaRepository administrativeAreaRepository;
    private QueryUnderstandingService queryUnderstandingService;
    private GeographicFilterService geographicFilterService;
    private LocationRankingService rankingService;

    @BeforeEach
    void setUp() {
        placeRepository = mock(PlaceRepository.class);
        administrativeAreaRepository = mock(AdministrativeAreaRepository.class);
        queryUnderstandingService = mock(QueryUnderstandingService.class);
        geographicFilterService = mock(GeographicFilterService.class);
        rankingService = new LocationRankingServiceImpl();
    }

    @Test
    @DisplayName("Task 4.1: Missing API key returns empty list gracefully without throwing exception")
    void testMissingApiKey_ReturnsEmptyList() {
        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey(""); // unconfigured
        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(RestClient.builder().build(), props);

        assertFalse(provider.isConfigured());
        List<LocationSearchResultResponse> results = provider.search("Hà Nội", 5, null, null);
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("Task 4.2: LocationIQ HTTP 4xx client error is handled cleanly without crash")
    void testLocationIq_Http4xxHandled() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");
        props.getGeocoding().setBaseUrl("https://us1.locationiq.com/v1");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

        // 404 Not Found (e.g. no geocode matches)
        server.expect(requestTo(containsString("/search")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // When /search returns 404, supplemental autocomplete is attempted
        server.expect(requestTo(containsString("/autocomplete")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        List<LocationSearchResultResponse> results = provider.search("unknown place", 5, null, null);
        server.verify();
        assertNotNull(results);
        assertTrue(results.isEmpty(), "HTTP 404 should result in empty list, not an exception");
    }

    @Test
    @DisplayName("Task 4.3: LocationIQ HTTP 5xx server error throws structured AppException (502 Bad Gateway)")
    void testLocationIq_Http5xxThrowsAppException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");
        props.getGeocoding().setBaseUrl("https://us1.locationiq.com/v1");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

        server.expect(requestTo(containsString("/search")))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        AppException ex = assertThrows(AppException.class, () ->
                provider.search("Đà Nẵng", 5, null, null));
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
    }

    @Test
    @DisplayName("Task 4.4: LocationIQ Timeout throws structured AppException (504 Gateway Timeout)")
    void testLocationIq_TimeoutThrowsGatewayTimeout() {
        RestClient mockClient = mock(RestClient.class);
        RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        when(mockClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(any(java.net.URI.class))).thenReturn(uriSpec);
        when(uriSpec.retrieve()).thenThrow(new ResourceAccessException("Read timed out", new SocketTimeoutException()));

        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(mockClient, props);

        AppException ex = assertThrows(AppException.class, () ->
                provider.search("Sa Pa", 5, null, null));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
    }

    @Test
    @DisplayName("Task 4.5: Empty JSON response parses safely as empty list")
    void testEmptyJsonResponse_ReturnsEmptyList() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");
        props.getGeocoding().setBaseUrl("https://us1.locationiq.com/v1");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/autocomplete")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> results = provider.search("query", 5, null, null);
        server.verify();
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("Task 4.6: Malformed JSON response is caught and handled safely")
    void testMalformedJsonResponse_HandledSafely() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        MapProperties props = new MapProperties();
        props.getGeocoding().setApiKey("test_key");
        props.getGeocoding().setBaseUrl("https://us1.locationiq.com/v1");

        LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("{\"unexpected\":\"object_not_array\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/autocomplete")))
                .andRespond(withSuccess("{\"unexpected\":\"object_not_array\"}", MediaType.APPLICATION_JSON));

        List<LocationSearchResultResponse> results = provider.search("query", 5, null, null);
        server.verify();
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }







    @Test
    void provider_nearbyDisabled_returnsServiceUnavailable() {
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(RestClient.builder(), props);
            AppException ex = assertThrows(AppException.class,
                    () -> provider.searchNearby(21.0, 105.0, "ALL", 5000, 10));
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        }

    @Test
    void provider_searchCoordinates_missingDroppedZeroPreserved() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);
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
            List<LocationSearchResultResponse> results = provider.search("point", 10, null, null);
            assertEquals(1, results.size());
            assertEquals(0.0, results.get(0).getLatitude());
            assertEquals(0.0, results.get(0).getLongitude());
            server.verify();
        }

    @Test
    void provider_upstream429_throwsRateLimitExceeded() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            RestClient restClient = builder.build();

            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(restClient, props);

            server.expect(requestTo(containsString("/search")))
                    .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

            RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                    () -> provider.search("Đà Nẵng", 10, null, null));
            assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
            server.verify();
        }

    @Test
    void provider_upstream5xx_throwsBadGateway() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            RestClient restClient = builder.build();

            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(restClient, props);

            server.expect(requestTo(containsString("/v1/reverse")))
                    .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

            AppException ex = assertThrows(AppException.class,
                    () -> provider.reverseGeocode(21.0, 105.0));
            assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
            server.verify();
        }

    @Test
    void provider_upstreamTimeout_throwsGatewayTimeout() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            RestClient restClient = builder.build();

            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(restClient, props);

            server.expect(requestTo(containsString("/search")))
                    .andRespond(withException(new SocketTimeoutException("Read timed out")));

            AppException ex = assertThrows(AppException.class,
                    () -> provider.search("Huế", 10, null, null));
            assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
            server.verify();
        }

    @Test
    void search_sendsVietnameseLanguageParam() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("quán cà phê", 5, null, null);
            assertEquals(1, results.size());
            assertEquals("Cà Phê Trứng", results.get(0).getName());
            assertEquals("cafe", results.get(0).getCategory());
            server.verify();
        }

    @Test
    void search_withCoordinates_generatesProximityViewbox() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("tiệm bánh", 5, 10.7769, 106.7009);
            assertEquals(1, results.size());
            assertEquals("Tiệm Bánh Tiramisu", results.get(0).getName());
            assertEquals("bakery", results.get(0).getCategory());
            server.verify();
        }

    @Test
    void searchParser_prioritizesVietnameseName() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("Nhà thờ Đức Bà", 5, null, null);
            assertEquals(1, results.size());
            assertEquals("Nhà thờ Đức Bà Sài Gòn", results.get(0).getName());
            server.verify();
        }

    @Test
    void searchParser_preservesNativeBrandNames() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("Starbucks", 5, null, null);
            assertEquals(1, results.size());
            assertEquals("Starbucks Reserve Han Thuyen", results.get(0).getName());
            assertEquals("cafe", results.get(0).getCategory());
            server.verify();
        }

    @Test
    void search_deduplicatesIdenticalResults() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("Phở Hòa", 5, null, null);
            // The duplicate with place_id 505 and the near-identical coord key for Phở Hòa Pasteur are filtered out
            assertEquals(1, results.size());
            assertEquals("Phở Hòa Pasteur", results.get(0).getName());
            server.verify();
        }

    @Test
    void reverseGeocode_sendsVietnameseLanguageParam() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            LocationSearchResultResponse response = provider.reverseGeocode(10.7769, 106.7009);
            assertNotNull(response);
            assertEquals("Đường Đồng Khởi", response.getName());
            server.verify();
        }

    @Test
    void search_handlesUnaccentedVietnameseQuery() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(builder.build(), props);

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

            List<LocationSearchResultResponse> results = provider.search("tiem banh", 5, null, null);
            assertEquals(1, results.size());
            assertEquals("Tiệm Bánh ABC", results.get(0).getName());
            assertEquals("bakery", results.get(0).getCategory());
            server.verify();
        }

        @Test
        @DisplayName("When API key is not configured, search returns empty list without throwing")
        void provider_unconfiguredKey_returnsEmptyList() {
            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey(""); // unconfigured

            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(
                    RestClient.builder(), props);

            assertFalse(provider.isConfigured());
            List<LocationSearchResultResponse> results = provider.search("Đà Lạt", 10, null, null);
            assertNotNull(results);
            assertTrue(results.isEmpty());

            LocationSearchResultResponse reverse = provider.reverseGeocode(11.94, 108.43);
            assertNull(reverse);
        }

        @Test
        @DisplayName("LocationIQ 404 Not Found returns empty list without error (genuine empty results)")
        void provider_upstream404_returnsEmptyList() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            RestClient restClient = builder.build();

            MapProperties props = new MapProperties();
            props.getGeocoding().setApiKey("test_pk_123");
            LocationIqGeocodingProvider provider = new LocationIqGeocodingProvider(restClient, props);

            server.expect(requestTo(containsString("/search")))
                    .andRespond(withStatus(HttpStatus.NOT_FOUND));
            server.expect(requestTo(containsString("/autocomplete")))
                    .andRespond(withStatus(HttpStatus.NOT_FOUND));

            List<LocationSearchResultResponse> results = provider.search("DiaDiemKhongCoThat123", 10, null, null);
            assertNotNull(results);
            assertTrue(results.isEmpty());
            server.verify();
        }
}
