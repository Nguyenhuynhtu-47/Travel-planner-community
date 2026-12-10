package Travel_Planner.Travel_Planner.unit.place;

import Travel_Planner.Travel_Planner.dto.location.*;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.*;
import Travel_Planner.Travel_Planner.service.impl.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LocationServiceTest {
    @org.junit.jupiter.api.Nested
    class UnifiedAndNearbySearch {
        final LocationIqGeocodingProvider primary = mock(LocationIqGeocodingProvider.class);
        final TomTomPlacesProvider tomtom = mock(TomTomPlacesProvider.class);
        final LocationServiceImpl service = new LocationServiceImpl(primary, null,
                new LocationRankingServiceImpl(), null, null, tomtom, null, null);

        @Test
        void unifiedModeRoutesSuggestAndSearchAndCarriesSessionId() {
            when(tomtom.isEnabled()).thenReturn(true);
            var result = LocationSearchResultResponse.builder().placeId("poi-1").name("Lake").build();
            when(tomtom.suggest("Lake", 10, null, null, "session")).thenReturn(List.of(result));
            when(tomtom.discover("Lake", null, null, null, "session")).thenReturn(List.of(result));
            assertSame(result, service.searchLocationsUnified(" Lake ", null, null, "session").getFirst());
            assertSame(result, service.searchLocationsUnified("Lake", 10, " search ", "session").getFirst());
            when(tomtom.details("POI", "poi-1", "session")).thenReturn(result);
            assertSame(result, service.resolveTomTomPlace("POI", "poi-1", "session"));
            verify(tomtom).suggest("Lake", 10, null, null, "session");
            verify(tomtom).discover("Lake", null, null, null, "session");
        }

        @Test
        void invalidUnifiedQueriesAndLimitsNeverReachProvider() {
            assertThrows(BadRequestException.class, () -> service.searchLocationsUnified("Lake", 10, "bad", null));
            for (String query : new String[]{null, " ", "a", "a".repeat(101)}) {
                assertThrows(BadRequestException.class, () -> service.searchLocationsUnified(query, 10, "SUGGEST", null));
            }
            for (int limit : new int[]{0, 21}) {
                assertThrows(BadRequestException.class, () -> service.searchLocationsUnified("Lake", limit, "SEARCH", null));
            }
            verifyNoInteractions(tomtom, primary);
        }

        @Test
        void explicitTomTomRequiresEnabledProviderValidCoordinatesAndCarriesSearchBias() {
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                    assertThrows(AppException.class, () -> service.resolveTomTomPlace("POI", "id", null)).getStatus());
            assertThrows(AppException.class, () -> service.searchLocations("Lake", 10, null, null, "TOMTOM", null));
            when(tomtom.isEnabled()).thenReturn(true);
            assertThrows(BadRequestException.class, () -> service.searchLocations("a", 10, null, null, "TOMTOM", null));
            assertThrows(BadRequestException.class, () -> service.searchLocations("Lake", 0, null, null, "TOMTOM", null));
            for (Double[] coordinates : new Double[][]{{1.0, null}, {null, 1.0}, {Double.NaN, 1.0}, {91.0, 1.0}, {1.0, 181.0}}) {
                assertThrows(BadRequestException.class, () -> service.searchLocations("Lake", 10, coordinates[0], coordinates[1], "TOMTOM", null));
            }
            service.searchLocations(" Lake ", null, 21.0, 105.0, "tomtom", "session");
            verify(tomtom).suggest("Lake", 10, 21.0, 105.0, "session");
        }

        @Test
        void nearbyCacheUsesNormalizedCategoryRoundedCoordinatesAndExplicitClear() {
            when(primary.isConfigured()).thenReturn(true);
            var place = LocationSearchResultResponse.builder().placeId("nearby").build();
            when(primary.searchNearby(21.1235, 105.1235, "CAFE", 2000, 10)).thenReturn(List.of(place));
            assertEquals(List.of(place), service.searchNearby(21.12346, 105.12346, " cafe ", null, null));
            assertEquals(List.of(place), service.searchNearby(21.12347, 105.12347, "CAFE", 2000, 10));
            verify(primary).searchNearby(21.1235, 105.1235, "CAFE", 2000, 10);
            service.clearCaches();
            assertEquals(0, service.getSearchCacheSize());
            assertEquals(0, service.getReverseCacheSize());
            service.searchNearby(21.12346, 105.12346, "CAFE", null, null);
            verify(primary, times(2)).searchNearby(21.1235, 105.1235, "CAFE", 2000, 10);
        }

        @Test
        void nearbyRejectsInvalidCoordinatesRadiusLimitAndCategoryBeforeCallingProvider() {
            assertThrows(BadRequestException.class, () -> service.searchNearby(null, 105.0, null, null, null));
            assertThrows(BadRequestException.class, () -> service.searchNearby(Double.NaN, 105.0, null, null, null));
            for (int radius : new int[]{99, 10001}) {
                assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, null, radius, null));
            }
            for (int limit : new int[]{0, 21}) {
                assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, null, 100, limit));
            }
            assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, "invalid", null, null));
            verifyNoInteractions(primary);
        }

        @Test
        void unconfiguredNearbyProviderDoesNotCacheNullResults() {
            assertTrue(service.searchNearby(21.0, 105.0, null, 100, 1).isEmpty());
            assertTrue(service.searchNearby(21.0, 105.0, "ALL", 100, 1).isEmpty());
            verify(primary, times(2)).searchNearby(21.0, 105.0, "ALL", 100, 1);
        }
    }

    private LocationIqGeocodingProvider locationIqProvider;
    private HereGeocodingProvider hereProvider;
    private TomTomPlacesProvider tomTomProvider;
    private PlaceRepository placeRepository;
    private AdministrativeAreaRepository administrativeAreaRepository;
    private QueryUnderstandingService queryUnderstandingService;
    private GeographicFilterService geographicFilterService;
    private LocationRankingService rankingService;
    @BeforeEach void setUp() {
        placeRepository = mock(PlaceRepository.class);
        administrativeAreaRepository = mock(AdministrativeAreaRepository.class);
        queryUnderstandingService = mock(QueryUnderstandingService.class);
        geographicFilterService = mock(GeographicFilterService.class);
        rankingService = new LocationRankingServiceImpl();
    }

    @Test
    void internalCatalogFallsBackToEligibleAdministrativeAreasWithParentContext() {
        var provider = mock(LocationIqGeocodingProvider.class);
        var service = new LocationServiceImpl(provider, null, rankingService, queryUnderstandingService,
                geographicFilterService, null, placeRepository, administrativeAreaRepository);
        var province = Travel_Planner.Travel_Planner.model.AdministrativeArea.builder().name("Province").build();
        var area = Travel_Planner.Travel_Planner.model.AdministrativeArea.builder().code("001")
                .name("Ward").parent(province).build();
        when(placeRepository.searchPlaces("Ward", "ward", null, PlaceStatus.ACTIVE, PageRequest.of(0, 2)))
                .thenReturn(Page.empty());
        when(administrativeAreaRepository.searchNonQuarantined("ward", "Ward", "ward", "ward%",
                AdministrativeAreaStatus.ACTIVE, PageRequest.of(0, 2))).thenReturn(List.of(area));
        var result = service.searchInternalCatalog(" Ward ", 2);
        assertEquals(1, result.size());
        assertEquals("admin_001", result.getFirst().getPlaceId());
        assertEquals("Ward, Province", result.getFirst().getName());
        assertEquals("administrative", result.getFirst().getType());
        assertEquals("SYSTEM", result.getFirst().getProvider());
        assertTrue(result.getFirst().getIsLocalityFallback());
        verifyNoInteractions(provider);
    }

    @Test
    void testTwoStageSearch_PrimaryFails_SecondaryHereSucceeds() {
        LocationIqGeocodingProvider primaryMock = mock(LocationIqGeocodingProvider.class);
        HereGeocodingProvider hereMock = mock(HereGeocodingProvider.class);

        when(primaryMock.isConfigured()).thenReturn(true);
        when(primaryMock.getProviderName()).thenReturn("LOCATION_IQ");
        when(hereMock.isConfigured()).thenReturn(true);
        when(hereMock.getProviderName()).thenReturn("HERE");

        // Query setup
        ParsedLocationQuery parsed = ParsedLocationQuery.builder()
                .originalQuery("cơm tấm Long Xuyên")
                .searchKeyword("cơm tấm")
                .locationQuery("Long Xuyên")
                .placeCategory("FOOD")
                .searchIntent(SearchIntent.POI_IN_LOCATION)
                .build();
        when(queryUnderstandingService.parseQuery("cơm tấm Long Xuyên")).thenReturn(parsed);

        // Target area resolution
        GeographicTargetArea targetArea = GeographicTargetArea.builder()
                .queryName("Long Xuyên")
                .resolvedName("Thành phố Long Xuyên, An Giang")
                .centerLat(10.38)
                .centerLon(105.43)
                .boundingBox(List.of(10.30, 10.45, 105.35, 105.50))
                .maxRadiusKm(15.0)
                .build();
        when(primaryMock.search(eq("Long Xuyên"), anyInt(), any(), any())).thenReturn(List.of(
                LocationSearchResultResponse.builder()
                        .placeId("lx_area")
                        .name("Long Xuyên")
                        .latitude(10.38)
                        .longitude(105.43)
                        .boundingBox(List.of(10.30, 10.45, 105.35, 105.50))
                        .build()
        ));

        // Primary searchInArea throws network exception
        when(primaryMock.searchInArea(anyString(), anyInt(), anyDouble(), anyDouble(), anyList(), anyInt()))
                .thenThrow(new RuntimeException("LocationIQ connection dropped"));

        // HERE searchInArea succeeds
        LocationSearchResultResponse hereItem = LocationSearchResultResponse.builder()
                .placeId("here_food_1")
                .name("Quán Cơm Tấm Cây Điệp")
                .formattedAddress("Lý Tự Trọng, Mỹ Long, Long Xuyên")
                .latitude(10.382)
                .longitude(105.435)
                .category("food")
                .type("restaurant")
                .provider("HERE")
                .build();
        when(hereMock.searchInArea(anyString(), anyInt(), anyDouble(), anyDouble(), anyList(), anyInt()))
                .thenReturn(List.of(hereItem));
        when(geographicFilterService.filter(anyList(), any())).thenReturn(List.of(hereItem));

        LocationServiceImpl service = new LocationServiceImpl(
                primaryMock, hereMock, rankingService, queryUnderstandingService, geographicFilterService, null, null, null
        );

        List<LocationSearchResultResponse> results = service.searchLocations("cơm tấm Long Xuyên", 5, null, null, null, null);
        assertNotNull(results);
        assertFalse(results.isEmpty());
        assertEquals("here_food_1", results.get(0).getPlaceId());
        assertEquals("HERE", results.get(0).getProvider());
    }

    @Test
    void testExternalFails_InternalCandidatesReturnedWithout500() {
        LocationIqGeocodingProvider primaryMock = mock(LocationIqGeocodingProvider.class);
        when(primaryMock.isConfigured()).thenReturn(true);
        when(primaryMock.search(anyString(), anyInt(), any(), any()))
                .thenThrow(new AppException("Provider 500 error", HttpStatus.BAD_GATEWAY));

        ParsedLocationQuery parsed = ParsedLocationQuery.builder()
                .originalQuery("Bến Thành")
                .searchIntent(SearchIntent.SPECIFIC_PLACE)
                .build();
        when(queryUnderstandingService.parseQuery("Bến Thành")).thenReturn(parsed);

        // Place repo returns 1 internal place
        Place p = Place.builder()
                .placeId(1L)
                .name("Chợ Bến Thành")
                .address("Quận 1, TP. HCM")
                .latitude(new BigDecimal("10.7725"))
                .longitude(new BigDecimal("106.6980"))
                .status(PlaceStatus.ACTIVE)
                .category(PlaceCategory.SHOPPING)
                .build();
        when(placeRepository.searchPlaces(anyString(), anyString(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p)));

        LocationServiceImpl service = new LocationServiceImpl(
                primaryMock, null, rankingService, queryUnderstandingService, geographicFilterService, null, placeRepository, null
        );

        // When external fails, service catches AppException and returns internal candidates!
        List<LocationSearchResultResponse> results = service.searchLocations("Bến Thành", 5, null, null, null, null);
        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("place_1", results.get(0).getPlaceId());
        assertEquals("SYSTEM", results.get(0).getProvider());
    }

    @Test
    void testInternalCatalogSatisfiesLimit_ExternalProviderNotCalled() {
        LocationIqGeocodingProvider primaryMock = mock(LocationIqGeocodingProvider.class);
        ParsedLocationQuery parsed = ParsedLocationQuery.builder()
                .originalQuery("Hà Nội")
                .searchIntent(SearchIntent.LOCALITY)
                .build();
        when(queryUnderstandingService.parseQuery("Hà Nội")).thenReturn(parsed);

        Place p1 = Place.builder()
                .placeId(1L)
                .name("Hồ Hoàn Kiếm")
                .latitude(new BigDecimal("21.0285"))
                .longitude(new BigDecimal("105.8542"))
                .status(PlaceStatus.ACTIVE)
                .category(PlaceCategory.ATTRACTION)
                .build();
        Place p2 = Place.builder()
                .placeId(2L)
                .name("Văn Miếu")
                .latitude(new BigDecimal("21.0290"))
                .longitude(new BigDecimal("105.8360"))
                .status(PlaceStatus.ACTIVE)
                .category(PlaceCategory.ATTRACTION)
                .build();

        // 2 internal places return when limit=2
        when(placeRepository.searchPlaces(anyString(), anyString(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2)));

        LocationServiceImpl service = new LocationServiceImpl(
                primaryMock, null, rankingService, queryUnderstandingService, geographicFilterService, null, placeRepository, null
        );

        List<LocationSearchResultResponse> results = service.searchLocations("Hà Nội", 2, null, null, null, null);
        assertNotNull(results);
        assertEquals(2, results.size());

        // Verify primary provider was NEVER invoked!
        verify(primaryMock, never()).search(anyString(), anyInt(), any(), any());
    }

    @Test
    void search_caching_hit() {
            AtomicInteger callCount = new AtomicInteger(0);
            GeocodingProvider mockProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "MOCK";
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    callCount.incrementAndGet();
                    return List.of(LocationSearchResultResponse.builder()
                            .placeId("mock_1")
                            .name("Chợ Bến Thành")
                            .formattedAddress("Quận 1, TP.HCM")
                            .latitude(10.7721)
                            .longitude(106.6983)
                            .category("tourism")
                            .provider("MOCK")
                            .build());
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    return null;
                }
            };

            LocationServiceImpl customService = new LocationServiceImpl(mockProvider);
            assertEquals(0, customService.getSearchCacheSize());

            // First call -> Cache MISS -> invokes provider
            List<LocationSearchResultResponse> result1 = customService.searchLocations("Chợ Bến Thành", 10, null, null);
            assertEquals(1, callCount.get());
            assertEquals(1, result1.size());
            assertEquals(1, customService.getSearchCacheSize());

            // Second call with same normalized query -> Cache HIT -> does NOT invoke provider
            List<LocationSearchResultResponse> result2 = customService.searchLocations("  Chợ Bến Thành  ", 10, null, null);
            assertEquals(1, callCount.get());
            assertEquals("Chợ Bến Thành", result2.get(0).getName());

            // Third call with case-insensitive variation -> Cache HIT
            List<LocationSearchResultResponse> result3 = customService.searchLocations("chợ bến thành", 10, null, null);
            assertEquals(1, callCount.get());
            assertEquals("Chợ Bến Thành", result3.get(0).getName());
        }

    @Test
    void reverse_caching_hit() {
            AtomicInteger callCount = new AtomicInteger(0);
            GeocodingProvider mockProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "MOCK";
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    callCount.incrementAndGet();
                    return LocationSearchResultResponse.builder()
                            .placeId("mock_node_99")
                            .name("Nhà Hát Lớn")
                            .formattedAddress("Số 1 Tràng Tiền, Hoàn Kiếm, Hà Nội")
                            .latitude(latitude)
                            .longitude(longitude)
                            .category("amenity")
                            .provider("MOCK")
                            .build();
                }
            };

            LocationServiceImpl customService = new LocationServiceImpl(mockProvider);

            // First call -> MISS
            LocationSearchResultResponse r1 = customService.reverseGeocode(21.0245, 105.8576);
            assertEquals(1, callCount.get());
            assertEquals("Nhà Hát Lớn", r1.getName());

            // Second call with same coordinates -> HIT
            LocationSearchResultResponse r2 = customService.reverseGeocode(21.0245, 105.8576);
            assertEquals(1, callCount.get());
            assertEquals("Nhà Hát Lớn", r2.getName());
        }

    @Test
    void reverse_coordinateRounding_cacheHitAndProviderConsistency() {
            AtomicInteger callCount = new AtomicInteger(0);
            double[] passedCoords = new double[2];

            GeocodingProvider mockProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "MOCK";
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    callCount.incrementAndGet();
                    passedCoords[0] = latitude;
                    passedCoords[1] = longitude;
                    return LocationSearchResultResponse.builder()
                            .placeId("mock_hoang_thanh")
                            .name("Hoàng Thành Thăng Long")
                            .formattedAddress("19C Hoàng Diệu, Ba Đình, Hà Nội")
                            .latitude(latitude)
                            .longitude(longitude)
                            .category("tourism")
                            .provider("MOCK")
                            .build();
                }
            };

            LocationServiceImpl customService = new LocationServiceImpl(mockProvider);

            // First call with 21.033511, 105.843212
            LocationSearchResultResponse r1 = customService.reverseGeocode(21.033511, 105.843212);
            assertEquals(1, callCount.get());
            // Verify coordinates sent to provider are rounded to 5 decimal places: 21.03351, 105.84321
            assertEquals(21.03351, passedCoords[0], 0.000001);
            assertEquals(105.84321, passedCoords[1], 0.000001);

            // Second call with jitter within ~1 meter: 21.033514, 105.843214 -> rounds to same 21.03351, 105.84321
            LocationSearchResultResponse r2 = customService.reverseGeocode(21.033514, 105.843214);
            assertEquals(1, callCount.get(), "Must be a cache HIT because rounded coordinates match exactly");
            assertEquals("Hoàng Thành Thăng Long", r2.getName());
        }

    @Test
    void unconfiguredProvider_doesNotPopulateCache() {
            GeocodingProvider unconfiguredProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "UNCONFIGURED_MOCK";
                }

                @Override
                public boolean isConfigured() {
                    return false;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    return null;
                }
            };

            LocationServiceImpl customService = new LocationServiceImpl(unconfiguredProvider);

            // Search when unconfigured
            List<LocationSearchResultResponse> searchRes = customService.searchLocations("Hà Nội", 10, null, null);
            assertTrue(searchRes.isEmpty());
            assertEquals(0, customService.getSearchCacheSize(), "Search cache must not store entries when provider is unconfigured");

            // Reverse geocode when unconfigured throws ResourceNotFoundException without caching
            assertThrows(ResourceNotFoundException.class, () -> customService.reverseGeocode(21.0, 105.0));
            assertEquals(0, customService.getReverseCacheSize(), "Reverse cache must not store entries when provider is unconfigured");
        }

    @Test
    void search_twoStage_decomposesComTamLongXuyen_andFiltersOutDistantSaigonResults() {
            GeocodingProvider mockProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "LOCATION_IQ";
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    if (query.equalsIgnoreCase("Long Xuyên")) {
                        // Stage A: Geocoding locality
                        return List.of(LocationSearchResultResponse.builder()
                                .placeId("locality_lx")
                                .name("Long Xuyên")
                                .formattedAddress("Thành phố Long Xuyên, Tỉnh An Giang, Việt Nam")
                                .latitude(10.37196)
                                .longitude(105.41491)
                                .boundingBox(List.of(10.30307, 10.43969, 105.36051, 105.49606))
                                .type("city")
                                .category("administrative")
                                .provider("LOCATION_IQ")
                                .build());
                    }

                    if (query.toLowerCase().contains("cơm tấm long xuyên")) {
                        // Combined search returns false positive in TP.HCM (175km away)
                        return List.of(LocationSearchResultResponse.builder()
                                .placeId("saigon_fp")
                                .name("Long Xuyên Quán 2 - Cơm Tấm Bánh Tằm Bì")
                                .formattedAddress("Đường số 45, Phường Khánh Hội, Thành phố Thủ Đức, Thành phố Hồ Chí Minh, Việt Nam")
                                .latitude(10.7592)
                                .longitude(106.6994)
                                .category("restaurant")
                                .provider("LOCATION_IQ")
                                .build());
                    }

                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchInArea(
                        String query, int limit, Double latitude, Double longitude, List<Double> boundingBox, Integer radiusMeters) {
                    if (query.equalsIgnoreCase("Cơm tấm") || query.equalsIgnoreCase("Cơm")) {
                        // Stage B.1: Found local genuine restaurant in Long Xuyên
                        return List.of(LocationSearchResultResponse.builder()
                                .placeId("lx_restaurant_1")
                                .name("Cơm Hai Thuế")
                                .formattedAddress("245/3, Lương Văn Cù, Long Xuyên, Tỉnh An Giang, Việt Nam")
                                .latitude(10.3799)
                                .longitude(105.4424)
                                .category("restaurant")
                                .provider("LOCATION_IQ")
                                .build());
                    }
                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    return null;
                }
            };

            LocationServiceImpl service = new LocationServiceImpl(mockProvider);
            List<LocationSearchResultResponse> results = service.searchLocations("Cơm tấm Long Xuyên", 10, null, null);

            assertNotNull(results);
            assertFalse(results.isEmpty());

            // Ensure the genuine restaurant in Long Xuyên is present
            assertTrue(results.stream().anyMatch(r -> r.getName().equals("Cơm Hai Thuế")));

            // STRICT GEOGRAPHIC FILTER: Ensure false-positive restaurant in TP.HCM was filtered out!
            assertFalse(results.stream().anyMatch(r -> r.getName().contains("Long Xuyên Quán 2")),
                    "False positive restaurant in TP.HCM must be discarded by GeographicFilterService!");
            assertFalse(results.stream().anyMatch(r -> r.getFormattedAddress().contains("Thành phố Hồ Chí Minh")),
                    "Cross-province false positive in TP.HCM must not be returned for Long Xuyên search!");
        }

    @Test
    void search_twoStage_returnsFallbackLocalityWhenNoPoiInArea() {
            GeocodingProvider mockProvider = new GeocodingProvider() {
                @Override
                public String getProviderName() {
                    return "LOCATION_IQ";
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
                    if (query.equalsIgnoreCase("Hồ Gươm")) {
                        return List.of(LocationSearchResultResponse.builder()
                                .placeId("lake_hg")
                                .name("Hồ Gươm")
                                .formattedAddress("Hồ Hoàn Kiếm, Phường Hàng Trống, Quận Hoàn Kiếm, Hà Nội, Việt Nam")
                                .latitude(21.0288)
                                .longitude(105.8525)
                                .boundingBox(List.of(21.0259, 21.0316, 105.8511, 105.8535))
                                .type("lake")
                                .category("water")
                                .provider("LOCATION_IQ")
                                .build());
                    }
                    return Collections.emptyList();
                }

                @Override
                public List<LocationSearchResultResponse> searchInArea(
                        String query, int limit, Double latitude, Double longitude, List<Double> boundingBox, Integer radiusMeters) {
                    return Collections.emptyList(); // No bakery in OSM
                }

                @Override
                public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category, int radiusMeters, int limit) {
                    return Collections.emptyList();
                }

                @Override
                public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
                    return null;
                }
            };

            LocationServiceImpl service = new LocationServiceImpl(mockProvider);
            List<LocationSearchResultResponse> results = service.searchLocations("tiệm bánh gần Hồ Gươm", 10, null, null);

            assertNotNull(results);
            assertEquals(1, results.size());
            assertEquals("Hồ Gươm (Khu vực)", results.get(0).getName());
            assertEquals("locality", results.get(0).getType());
            assertTrue(Boolean.TRUE.equals(results.get(0).getIsLocalityFallback()));
            assertEquals(21.0288, results.get(0).getLatitude(), 0.001);
            assertEquals(105.8525, results.get(0).getLongitude(), 0.001);
        }
}
