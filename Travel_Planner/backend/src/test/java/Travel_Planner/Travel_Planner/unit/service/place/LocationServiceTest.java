package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.location.*;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.*;
import Travel_Planner.Travel_Planner.service.impl.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Location service — hợp nhất theo method-under-test: luồng TOMTOM hợp nhất, nearby, catalog nội bộ, chuỗi dự phòng và cache. */
class LocationServiceTest {

    @org.junit.jupiter.api.Nested
    class UnifiedAndNearbySearch {
        final LocationIqGeocodingProvider primary = mock(LocationIqGeocodingProvider.class);
        final TomTomPlacesProvider tomtom = mock(TomTomPlacesProvider.class);
        final LocationServiceImpl service = new LocationServiceImpl(primary, null,
                new LocationRankingServiceImpl(), null, null, tomtom, null, null);

        @Test
        @DisplayName("TC-UNIT-PL-12: searchLocationsUnified và TOMTOM rõ ràng — mode/query/limit hợp lệ hoặc sai: chuyển đúng nhà cung cấp, chặn tham số lỗi, trả 503 khi chưa bật")
        void unifiedModeRoutingValidationAndExplicitTomTom() {
            // Bước 1: mode SUGGEST/SEARCH được định tuyến và mang theo session id
            when(tomtom.isEnabled()).thenReturn(true);
            var result = LocationSearchResultResponse.builder().placeId("poi-1").name("Lake").build();
            when(tomtom.suggest("Lake", 10, null, null, "session")).thenReturn(List.of(result));
            when(tomtom.discover("Lake", null, null, null, "session")).thenReturn(List.of(result));
            assertSame(result, service.searchLocationsUnified(" Lake ", null, null, "session").getFirst(),
                    "TC-UNIT-PL-12 bước 1: query khoảng trắng phải được chuẩn hóa trước khi gọi provider");
            assertSame(result, service.searchLocationsUnified("Lake", 10, " search ", "session").getFirst());
            when(tomtom.details("POI", "poi-1", "session")).thenReturn(result);
            assertSame(result, service.resolveTomTomPlace("POI", "poi-1", "session"));
            verify(tomtom).suggest("Lake", 10, null, null, "session");
            verify(tomtom).discover("Lake", null, null, null, "session");

            // Bước 2: mode/query/limit sai không bao giờ chạm provider
            clearInvocations(tomtom, primary);
            assertThrows(BadRequestException.class, () -> service.searchLocationsUnified("Lake", 10, "bad", null),
                    "TC-UNIT-PL-12 bước 2: mode lạ phải bị 400");
            for (String query : new String[]{null, " ", "a", "a".repeat(101)}) {
                assertThrows(BadRequestException.class, () -> service.searchLocationsUnified(query, 10, "SUGGEST", null));
            }
            for (int limit : new int[]{0, 21}) {
                assertThrows(BadRequestException.class, () -> service.searchLocationsUnified("Lake", limit, "SEARCH", null));
            }
            verifyNoInteractions(tomtom, primary);

            // Bước 3: chỉ định TOMTOM nhưng provider chưa bật -> 503
            when(tomtom.isEnabled()).thenReturn(false);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                    assertThrows(AppException.class, () -> service.resolveTomTomPlace("POI", "id", null)).getStatus(),
                    "TC-UNIT-PL-12 bước 3");
            assertThrows(AppException.class, () -> service.searchLocations("Lake", 10, null, null, "TOMTOM", null));

            // Bước 4: bật rồi thì query/limit/tọa độ sai vẫn bị 400
            when(tomtom.isEnabled()).thenReturn(true);
            assertThrows(BadRequestException.class, () -> service.searchLocations("a", 10, null, null, "TOMTOM", null));
            assertThrows(BadRequestException.class, () -> service.searchLocations("Lake", 0, null, null, "TOMTOM", null));
            for (Double[] coordinates : new Double[][]{{1.0, null}, {null, 1.0}, {Double.NaN, 1.0}, {91.0, 1.0}, {1.0, 181.0}}) {
                assertThrows(BadRequestException.class, () -> service.searchLocations("Lake", 10, coordinates[0], coordinates[1], "TOMTOM", null));
            }

            // Bước 5: tọa độ hợp lệ được bias vào suggest và session được truyền xuống
            service.searchLocations(" Lake ", null, 21.0, 105.0, "tomtom", "session");
            verify(tomtom).suggest("Lake", 10, 21.0, 105.0, "session");
        }

        @Test
        @DisplayName("TC-UNIT-PL-13: searchNearby cache — cùng category và tọa độ làm tròn: lần hai dùng cache; clearCaches buộc gọi provider lại")
        void nearbyCacheUsesNormalizedCategoryRoundedCoordinatesAndExplicitClear() {
            when(primary.isConfigured()).thenReturn(true);
            var place = LocationSearchResultResponse.builder().placeId("nearby").build();
            when(primary.searchNearby(21.1235, 105.1235, "CAFE", 2000, 10)).thenReturn(List.of(place));

            // Bước 1: hai lần gọi gần giống nhau -> chỉ một lần tới provider
            assertEquals(List.of(place), service.searchNearby(21.12346, 105.12346, " cafe ", null, null),
                    "TC-UNIT-PL-13 bước 1: category phải được chuẩn hóa uppercase");
            assertEquals(List.of(place), service.searchNearby(21.12347, 105.12347, "CAFE", 2000, 10));
            verify(primary).searchNearby(21.1235, 105.1235, "CAFE", 2000, 10);

            // Bước 2: clearCaches -> cache tìm kiếm và reverse đều về 0
            service.clearCaches();
            assertEquals(0, service.getSearchCacheSize(), "TC-UNIT-PL-13 bước 2");
            assertEquals(0, service.getReverseCacheSize());

            // Bước 3: sau khi clear, provider được gọi lại
            service.searchNearby(21.12346, 105.12346, "CAFE", null, null);
            verify(primary, times(2)).searchNearby(21.1235, 105.1235, "CAFE", 2000, 10);
        }

        @Test
        @DisplayName("TC-UNIT-PL-14: searchNearby chặn đầu vào — tọa độ/bán kính/limit/category sai hoặc provider chưa cấu hình: trả rỗng, không gọi provider và không cache")
        void nearbyRejectsInvalidInputAndUnconfiguredProviderDoesNotCache() {
            // Bước 1: mọi tham số sai bị 400 trước khi chạm provider
            assertThrows(BadRequestException.class, () -> service.searchNearby(null, 105.0, null, null, null),
                    "TC-UNIT-PL-14 bước 1: thiếu vĩ độ phải 400");
            assertThrows(BadRequestException.class, () -> service.searchNearby(Double.NaN, 105.0, null, null, null));
            for (int radius : new int[]{99, 10001}) {
                assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, null, radius, null));
            }
            for (int limit : new int[]{0, 21}) {
                assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, null, 100, limit));
            }
            assertThrows(BadRequestException.class, () -> service.searchNearby(21.0, 105.0, "invalid", null, null));
            verifyNoInteractions(primary);

            // Bước 2: provider chưa cấu hình trả null -> hai lần gọi đều xuống provider, không cache kết quả null
            assertTrue(service.searchNearby(21.0, 105.0, null, 100, 1).isEmpty(), "TC-UNIT-PL-14 bước 2");
            assertTrue(service.searchNearby(21.0, 105.0, "ALL", 100, 1).isEmpty());
            verify(primary, times(2)).searchNearby(21.0, 105.0, "ALL", 100, 1);
        }
    }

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
    @DisplayName("TC-UNIT-PL-15: searchInternalCatalog — catalog place trả rỗng: fallback sang khu vực hành chính đủ điều kiện kèm parent và cờ localityFallback")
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

        // Bước 1: place trả rỗng -> khu vực hành chính được map thành kết quả SYSTEM
        var result = service.searchInternalCatalog(" Ward ", 2);
        assertEquals(1, result.size(), "TC-UNIT-PL-15 bước 1");
        assertEquals("admin_001", result.getFirst().getPlaceId());
        assertEquals("Ward, Province", result.getFirst().getName());
        assertEquals("administrative", result.getFirst().getType());
        assertEquals("SYSTEM", result.getFirst().getProvider());
        assertTrue(result.getFirst().getIsLocalityFallback());

        // Bước 2: catalog nội bộ không chạm provider ngoài
        verifyNoInteractions(provider);
    }

    @Test
    @DisplayName("TC-UNIT-PL-16: Chuỗi provider hai tầng — provider chính ném RuntimeException khi tìm trong vùng: rơi xuống HERE và trả kết quả HERE")
    void searchLocationsPrimaryFailsSecondaryHereSucceeds() {
        LocationIqGeocodingProvider primaryMock = mock(LocationIqGeocodingProvider.class);
        HereGeocodingProvider hereMock = mock(HereGeocodingProvider.class);

        when(primaryMock.isConfigured()).thenReturn(true);
        when(primaryMock.getProviderName()).thenReturn("LOCATION_IQ");
        when(hereMock.isConfigured()).thenReturn(true);
        when(hereMock.getProviderName()).thenReturn("HERE");

        ParsedLocationQuery parsed = ParsedLocationQuery.builder()
                .originalQuery("cơm tấm Long Xuyên")
                .searchKeyword("cơm tấm")
                .locationQuery("Long Xuyên")
                .placeCategory("FOOD")
                .searchIntent(SearchIntent.POI_IN_LOCATION)
                .build();
        when(queryUnderstandingService.parseQuery("cơm tấm Long Xuyên")).thenReturn(parsed);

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

        // Bước 1: provider chính sập khi searchInArea
        when(primaryMock.searchInArea(anyString(), anyInt(), anyDouble(), anyDouble(), anyList(), anyInt()))
                .thenThrow(new RuntimeException("LocationIQ connection dropped"));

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

        // Bước 2: kết quả tới từ HERE, không phải 500
        List<LocationSearchResultResponse> results = service.searchLocations("cơm tấm Long Xuyên", 5, null, null, null, null);
        assertNotNull(results);
        assertFalse(results.isEmpty(), "TC-UNIT-PL-16 bước 2: HERE phải bù được khi provider chính lỗi");
        assertEquals("here_food_1", results.get(0).getPlaceId());
        assertEquals("HERE", results.get(0).getProvider());
    }

    @Test
    @DisplayName("TC-UNIT-PL-17: Chuỗi provider hai tầng — provider ngoài lỗi 5xx hoặc catalog nội bộ đã đủ limit: trả kết quả SYSTEM, không 500 và không gọi provider")
    void searchLocationsDegradesToInternalCatalog() {
        // Bước 1: provider ngoài ném AppException 502 -> trả ứng viên nội bộ, không 500
        LocationIqGeocodingProvider failingPrimary = mock(LocationIqGeocodingProvider.class);
        when(failingPrimary.isConfigured()).thenReturn(true);
        when(failingPrimary.search(anyString(), anyInt(), any(), any()))
                .thenThrow(new AppException("Provider 500 error", HttpStatus.BAD_GATEWAY));

        when(queryUnderstandingService.parseQuery("Bến Thành")).thenReturn(ParsedLocationQuery.builder()
                .originalQuery("Bến Thành")
                .searchIntent(SearchIntent.SPECIFIC_PLACE)
                .build());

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

        LocationServiceImpl degradeService = new LocationServiceImpl(
                failingPrimary, null, rankingService, queryUnderstandingService, geographicFilterService, null, placeRepository, null
        );

        List<LocationSearchResultResponse> results = degradeService.searchLocations("Bến Thành", 5, null, null, null, null);
        assertNotNull(results);
        assertEquals(1, results.size(), "TC-UNIT-PL-17 bước 1: lỗi provider phải suy giảm về catalog nội bộ");
        assertEquals("place_1", results.get(0).getPlaceId());
        assertEquals("SYSTEM", results.get(0).getProvider());

        // Bước 2: catalog nội bộ đã thỏa limit -> provider ngoài không được gọi
        LocationIqGeocodingProvider untouchedPrimary = mock(LocationIqGeocodingProvider.class);
        when(queryUnderstandingService.parseQuery("Hà Nội")).thenReturn(ParsedLocationQuery.builder()
                .originalQuery("Hà Nội")
                .searchIntent(SearchIntent.LOCALITY)
                .build());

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
        when(placeRepository.searchPlaces(anyString(), anyString(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2)));

        LocationServiceImpl catalogFirstService = new LocationServiceImpl(
                untouchedPrimary, null, rankingService, queryUnderstandingService, geographicFilterService, null, placeRepository, null
        );

        List<LocationSearchResultResponse> internalOnly = catalogFirstService.searchLocations("Hà Nội", 2, null, null, null, null);
        assertNotNull(internalOnly);
        assertEquals(2, internalOnly.size(), "TC-UNIT-PL-17 bước 2");
        verify(untouchedPrimary, never()).search(anyString(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("TC-UNIT-PL-18: Cache tìm kiếm và reverse — query chuẩn hóa/tọa độ làm tròn 5 số: hit không gọi provider lại; provider chưa cấu hình không ghi cache")
    void searchAndReverseCachesHitOnNormalizedInputAndSkipUnconfiguredResults() {
        // Bước 1: cache tìm kiếm — query khác khoảng trắng/hoa thường đều hit
        CountingProvider searchProvider = new CountingProvider();
        searchProvider.searchResults = List.of(LocationSearchResultResponse.builder()
                .placeId("mock_1")
                .name("Chợ Bến Thành")
                .formattedAddress("Quận 1, TP.HCM")
                .latitude(10.7721)
                .longitude(106.6983)
                .category("tourism")
                .provider("MOCK")
                .build());
        LocationServiceImpl searchService = new LocationServiceImpl(searchProvider);
        assertEquals(0, searchService.getSearchCacheSize(), "TC-UNIT-PL-18 bước 1: cache khởi tạo phải rỗng");

        List<LocationSearchResultResponse> first = searchService.searchLocations("Chợ Bến Thành", 10, null, null);
        assertEquals(1, searchProvider.searchCalls.get());
        assertEquals(1, first.size());
        assertEquals(1, searchService.getSearchCacheSize());

        List<LocationSearchResultResponse> padded = searchService.searchLocations("  Chợ Bến Thành  ", 10, null, null);
        assertEquals(1, searchProvider.searchCalls.get(), "TC-UNIT-PL-18 bước 1: query thưa khoảng trắng phải hit cache");
        assertEquals("Chợ Bến Thành", padded.get(0).getName());

        List<LocationSearchResultResponse> lowerCase = searchService.searchLocations("chợ bến thành", 10, null, null);
        assertEquals(1, searchProvider.searchCalls.get(), "TC-UNIT-PL-18 bước 1: query khác hoa thường phải hit cache");
        assertEquals("Chợ Bến Thành", lowerCase.get(0).getName());

        // Bước 2: cache reverse — cùng tọa độ chỉ gọi provider một lần
        CountingProvider reverseProvider = new CountingProvider();
        reverseProvider.reverseResult = LocationSearchResultResponse.builder()
                .placeId("mock_node_99")
                .name("Nhà Hát Lớn")
                .formattedAddress("Số 1 Tràng Tiền, Hoàn Kiếm, Hà Nội")
                .category("amenity")
                .provider("MOCK")
                .build();
        LocationServiceImpl reverseService = new LocationServiceImpl(reverseProvider);

        LocationSearchResultResponse r1 = reverseService.reverseGeocode(21.0245, 105.8576);
        assertEquals(1, reverseProvider.reverseCalls.get(), "TC-UNIT-PL-18 bước 2");
        assertEquals("Nhà Hát Lớn", r1.getName());

        LocationSearchResultResponse r2 = reverseService.reverseGeocode(21.0245, 105.8576);
        assertEquals(1, reverseProvider.reverseCalls.get(), "TC-UNIT-PL-18 bước 2: cùng tọa độ phải hit cache");
        assertEquals("Nhà Hát Lớn", r2.getName());

        // Bước 3: tọa độ jitter ~1m làm tròn về 5 chữ số -> vẫn hit; provider nhận tọa độ đã làm tròn
        CountingProvider roundedProvider = new CountingProvider();
        roundedProvider.reverseResult = LocationSearchResultResponse.builder()
                .placeId("mock_hoang_thanh")
                .name("Hoàng Thành Thăng Long")
                .formattedAddress("19C Hoàng Diệu, Ba Đình, Hà Nội")
                .category("tourism")
                .provider("MOCK")
                .build();
        LocationServiceImpl roundedService = new LocationServiceImpl(roundedProvider);

        roundedService.reverseGeocode(21.033511, 105.843212);
        assertEquals(1, roundedProvider.reverseCalls.get(), "TC-UNIT-PL-18 bước 3");
        assertEquals(21.03351, roundedProvider.lastReverse[0], 0.000001, "Tọa độ gửi provider phải làm tròn 5 chữ số");
        assertEquals(105.84321, roundedProvider.lastReverse[1], 0.000001);

        LocationSearchResultResponse jittered = roundedService.reverseGeocode(21.033514, 105.843214);
        assertEquals(1, roundedProvider.reverseCalls.get(),
                "TC-UNIT-PL-18 bước 3: phải hit cache vì tọa độ làm tròn trùng khớp tuyệt đối");
        assertEquals("Hoàng Thành Thăng Long", jittered.getName());

        // Bước 4: provider chưa cấu hình -> không nhét kết quả rỗng/null vào cache
        CountingProvider unconfigured = new CountingProvider();
        unconfigured.configured = false;
        LocationServiceImpl unconfiguredService = new LocationServiceImpl(unconfigured);

        List<LocationSearchResultResponse> searchRes = unconfiguredService.searchLocations("Hà Nội", 10, null, null);
        assertTrue(searchRes.isEmpty(), "TC-UNIT-PL-18 bước 4");
        assertEquals(0, unconfiguredService.getSearchCacheSize(),
                "Cache tìm kiếm không được lưu kết quả khi provider chưa cấu hình");

        assertThrows(ResourceNotFoundException.class, () -> unconfiguredService.reverseGeocode(21.0, 105.0));
        assertEquals(0, unconfiguredService.getReverseCacheSize(),
                "Cache reverse không được lưu kết quả khi provider chưa cấu hình");
    }

    @Test
    @DisplayName("TC-UNIT-PL-19: Tìm kiếm hai tầng — 'Cơm tấm Long Xuyên' và 'tiệm bánh gần Hồ Gươm': tách keyword/địa danh, lọc false-positive liên tỉnh, fallback vùng khi không có POI")
    void searchLocationsTwoStageDecomposesQueryAndFallsBackToLocality() {
        // Bước 1: tách 'cơm tấm' + 'Long Xuyên', giữ quán thật trong vùng, loại false-positive TP.HCM
        List<LocationSearchResultResponse> results =
                new LocationServiceImpl(comTamLongXuyenProvider()).searchLocations("Cơm tấm Long Xuyên", 10, null, null);

        assertNotNull(results);
        assertFalse(results.isEmpty(), "TC-UNIT-PL-19 bước 1");
        assertTrue(results.stream().anyMatch(r -> r.getName().equals("Cơm Hai Thuế")),
                "TC-UNIT-PL-19 bước 1: quán ăn thật trong vùng phải có mặt");
        assertFalse(results.stream().anyMatch(r -> r.getName().contains("Long Xuyên Quán 2")),
                "False-positive ở TP.HCM phải bị GeographicFilterService loại");
        assertFalse(results.stream().anyMatch(r -> r.getFormattedAddress().contains("Thành phố Hồ Chí Minh")),
                "Không được trả false-positive liên tỉnh cho truy vấn Long Xuyên");

        // Bước 2: không có POI trong vùng -> trả fallback locality mang tên '(Khu vực)'
        List<LocationSearchResultResponse> fallback =
                new LocationServiceImpl(hoGuomProvider()).searchLocations("tiệm bánh gần Hồ Gươm", 10, null, null);

        assertNotNull(fallback);
        assertEquals(1, fallback.size(), "TC-UNIT-PL-19 bước 2: phải chỉ có một locality fallback");
        assertEquals("Hồ Gươm (Khu vực)", fallback.get(0).getName());
        assertEquals("locality", fallback.get(0).getType());
        assertTrue(Boolean.TRUE.equals(fallback.get(0).getIsLocalityFallback()));
        assertEquals(21.0288, fallback.get(0).getLatitude(), 0.001);
        assertEquals(105.8525, fallback.get(0).getLongitude(), 0.001);
    }

    /** Provider mô phỏng LocationIQ cho luồng 'cơm tấm Long Xuyên': geocode locality + POI trong vùng + false-positive liên tỉnh. */
    private static GeocodingProvider comTamLongXuyenProvider() {
        return new GeocodingProvider() {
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
                    // Giai đoạn A: geocode địa danh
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
                    // Tìm gộp trả false positives ở TP.HCM (175km)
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
                    // Giai đoạn B.1: quán thật trong Long Xuyên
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
    }

    /** Provider mô phỏng trường hợp có địa danh nhưng không có POI trong vùng. */
    private static GeocodingProvider hoGuomProvider() {
        return new GeocodingProvider() {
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
                return Collections.emptyList(); // Không có bakery trong OSM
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
    }

    /** Provider ghi nhận số lần gọi để kiểm chứng hành vi cache. */
    private static final class CountingProvider implements GeocodingProvider {
        final AtomicInteger searchCalls = new AtomicInteger();
        final AtomicInteger reverseCalls = new AtomicInteger();
        final double[] lastReverse = new double[2];
        List<LocationSearchResultResponse> searchResults = Collections.emptyList();
        LocationSearchResultResponse reverseResult;
        boolean configured = true;

        @Override
        public String getProviderName() {
            return "MOCK";
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public List<LocationSearchResultResponse> search(String query, int limit, Double latitude, Double longitude) {
            searchCalls.incrementAndGet();
            return searchResults;
        }

        @Override
        public List<LocationSearchResultResponse> searchNearby(double latitude, double longitude, String category,
                                                               int radiusMeters, int limit) {
            return Collections.emptyList();
        }

        @Override
        public LocationSearchResultResponse reverseGeocode(double latitude, double longitude) {
            reverseCalls.incrementAndGet();
            lastReverse[0] = latitude;
            lastReverse[1] = longitude;
            if (reverseResult == null) return null;
            return LocationSearchResultResponse.builder()
                    .placeId(reverseResult.getPlaceId())
                    .name(reverseResult.getName())
                    .formattedAddress(reverseResult.getFormattedAddress())
                    .latitude(latitude)
                    .longitude(longitude)
                    .category(reverseResult.getCategory())
                    .provider(reverseResult.getProvider())
                    .build();
        }
    }
}
