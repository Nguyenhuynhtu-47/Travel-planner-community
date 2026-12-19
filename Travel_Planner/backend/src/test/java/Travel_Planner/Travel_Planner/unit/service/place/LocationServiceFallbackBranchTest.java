package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.GeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.HereGeocodingProvider;
import Travel_Planner.Travel_Planner.service.impl.LocationServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-location-orchestration — reverse fallback HERE + cache, nearby validation/cache, internal-catalog thắng ngoại và validate unified. */
class LocationServiceFallbackBranchTest {

    private LocationSearchResultResponse spot(String id, double lat, double lon) {
        return LocationSearchResultResponse.builder().placeId(id).name(id).formattedAddress("addr " + id)
                .latitude(lat).longitude(lon).type("poi").category("cafe").provider("X").build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-98: reverseGeocode — thiếu/toạ độ ngoài biên → 400; primary có kết quả thì cache lần hai không gọi lại; primary null fallback HERE khi cấu hình; cả hai null → 404")
    void reverseValidationFallbackAndCache() {
        GeocodingProvider primary = mock(GeocodingProvider.class);
        HereGeocodingProvider here = mock(HereGeocodingProvider.class);
        when(primary.isConfigured()).thenReturn(true);
        LocationServiceImpl service = new LocationServiceImpl(primary, here,
                new Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.QueryUnderstandingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.GeographicFilterServiceImpl());

        assertThrows(BadRequestException.class, () -> service.reverseGeocode(null, 10.0), "TC-UNIT-PL-98 bước 1");
        assertThrows(BadRequestException.class, () -> service.reverseGeocode(10.0, null), "bước 1b");
        assertThrows(BadRequestException.class, () -> service.reverseGeocode(91.0, 0.0), "bước 2 lat");
        assertThrows(BadRequestException.class, () -> service.reverseGeocode(0.0, 181.0), "bước 2 lon");

        // Bước 3: primary trả kết quả, gọi hai lần chỉ chạm provider một lần (cache)
        when(primary.reverseGeocode(10.77690, 106.70090)).thenReturn(spot("rv1", 10.7769, 106.7009));
        assertNotNull(service.reverseGeocode(10.7769001, 106.7008999), "bước 3a");
        assertNotNull(service.reverseGeocode(10.7769001, 106.7008999), "bước 3b cache hit");
        verify(primary, times(1)).reverseGeocode(anyDouble(), anyDouble());

        // Bước 4: primary null -> HERE configured fallback
        GeocodingProvider primary2 = mock(GeocodingProvider.class);
        HereGeocodingProvider here2 = mock(HereGeocodingProvider.class);
        when(primary2.isConfigured()).thenReturn(true);
        when(primary2.reverseGeocode(anyDouble(), anyDouble())).thenReturn(null);
        when(here2.isConfigured()).thenReturn(true);
        when(here2.reverseGeocode(anyDouble(), anyDouble())).thenReturn(spot("rv2", 1.0, 2.0));
        LocationServiceImpl s2 = new LocationServiceImpl(primary2, here2,
                new Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.QueryUnderstandingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.GeographicFilterServiceImpl());
        assertEquals("rv2", s2.reverseGeocode(1.0, 2.0).getPlaceId(), "bước 4 HERE fallback");

        // Bước 5: cả hai null -> 404
        GeocodingProvider primary3 = mock(GeocodingProvider.class);
        when(primary3.isConfigured()).thenReturn(true);
        when(primary3.reverseGeocode(anyDouble(), anyDouble())).thenReturn(null);
        LocationServiceImpl s3 = new LocationServiceImpl(primary3, null,
                new Travel_Planner.Travel_Planner.service.impl.LocationRankingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.QueryUnderstandingServiceImpl(),
                new Travel_Planner.Travel_Planner.service.impl.GeographicFilterServiceImpl());
        assertThrows(ResourceNotFoundException.class, () -> s3.reverseGeocode(5.0, 5.0), "bước 5");
    }

    @Test
    @DisplayName("TC-UNIT-PL-99: searchNearby — tọa độ sai/radius ngoài [100,10000]/limit ngoài [1,50]/category lạ → 400; category blank mặc định ALL; provider null-list suy giảm rỗng và cache lần hai")
    void nearbyValidationAndCache() {
        GeocodingProvider primary = mock(GeocodingProvider.class);
        when(primary.isConfigured()).thenReturn(true);
        LocationServiceImpl service = new LocationServiceImpl(primary);

        assertThrows(BadRequestException.class, () -> service.searchNearby(null, 1.0, "ALL", 2000, 10), "TC-UNIT-PL-99 bước 1");
        assertThrows(BadRequestException.class, () -> service.searchNearby(91.0, 1.0, "ALL", 2000, 10), "bước 1b");
        assertThrows(BadRequestException.class, () -> service.searchNearby(1.0, 1.0, "ALL", 99, 10), "bước 2 radius nhỏ");
        assertThrows(BadRequestException.class, () -> service.searchNearby(1.0, 1.0, "ALL", 10001, 10), "bước 2 radius lớn");
        assertThrows(BadRequestException.class, () -> service.searchNearby(1.0, 1.0, "ALL", 2000, 0), "bước 3 limit");
        assertThrows(BadRequestException.class, () -> service.searchNearby(1.0, 1.0, "WTF", 2000, 10), "bước 4 category lạ");

        when(primary.searchNearby(eq(1.0), eq(1.0), eq("ALL"), eq(2000), eq(10))).thenReturn(List.of(spot("n1", 1.0, 1.0)));
        var out = service.searchNearby(1.0, 1.0, "  ", null, null);
        assertEquals(1, out.size(), "bước 5 blank category -> ALL, limit mặc định");
        service.searchNearby(1.0, 1.0, null, 2000, 10);
        verify(primary, times(1)).searchNearby(anyDouble(), anyDouble(), anyString(), anyInt(), anyInt());

        // Bước 6: provider trả null -> rỗng an toàn
        GeocodingProvider p2 = mock(GeocodingProvider.class);
        when(p2.isConfigured()).thenReturn(true);
        when(p2.searchNearby(eq(2.0), eq(2.0), eq("CAFE"), eq(500), eq(5))).thenReturn(null);
        assertTrue(new LocationServiceImpl(p2).searchNearby(2.0, 2.0, "cafe", 500, 5).isEmpty(), "bước 6");
    }

    @Test
    @DisplayName("TC-UNIT-PL-100: điều phối — internal catalog đủ limit thì KHÔNG gọi provider; validate unified (mode sai, query blank/ngắn/dài, limit ngoài) → 400; tomTom tắt rơi về LOCATION_IQ thường")
    void orchestrationAndUnifiedValidation() {
        // Bước 1: internal đủ -> nhà cung cấp không được gọi
        GeocodingProvider primary = mock(GeocodingProvider.class);
        PlaceRepository places = mock(PlaceRepository.class);
        AdministrativeAreaRepository areas = mock(AdministrativeAreaRepository.class);
        List<Place> catalog = List.of(
                Place.builder().placeId(1L).name("An").normalizedName("an").address("x")
                        .latitude(BigDecimal.ONE).longitude(BigDecimal.ONE).category(PlaceCategory.RESTAURANT).status(PlaceStatus.ACTIVE).build(),
                Place.builder().placeId(2L).name("An Duong Vuong").normalizedName("an duong vuong").address("y")
                        .latitude(BigDecimal.TEN).longitude(BigDecimal.TEN).category(PlaceCategory.RESTAURANT).status(PlaceStatus.ACTIVE).build());
        when(places.searchPlaces(any(), any(), any(), eq(PlaceStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(catalog, PageRequest.of(0, 2), 2));
        LocationServiceImpl catalogFirst = new LocationServiceImpl(primary, places, areas);
        var out = catalogFirst.searchLocationsUnified("an", 2, "SUGGEST", null);
        assertEquals(2, out.size(), "TC-UNIT-PL-100 bước 1");
        assertTrue(out.stream().allMatch(r -> "SYSTEM".equals(r.getProvider())), "bước 1: toàn bộ bản SYSTEM");
        verifyNoInteractions(primary);

        // Bước 2: validate unified
        LocationServiceImpl s = new LocationServiceImpl(primary, places, areas);
        assertThrows(BadRequestException.class, () -> s.searchLocationsUnified("cafe", 5, "BOGUS", null), "bước 2a mode");
        assertThrows(BadRequestException.class, () -> s.searchLocationsUnified("   ", 5, "SEARCH", null), "bước 2b blank");
        assertThrows(BadRequestException.class, () -> s.searchLocationsUnified("x", 5, "SEARCH", null), "bước 2c ngắn");
        assertThrows(BadRequestException.class, () -> s.searchLocationsUnified("y".repeat(101), 5, "SEARCH", null), "bước 2d dài");
        assertThrows(BadRequestException.class, () -> s.searchLocationsUnified("cafe", 0, "SEARCH", null), "bước 2e limit");

        // Bước 3: tomTom null -> rơi về searchLocations LOCATION_IQ: internal thiếu -> provider.search được gọi
        when(places.searchPlaces(any(), any(), any(), eq(PlaceStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));
        when(areas.searchNonQuarantined(any(), any(), any(), any(), any(), any())).thenReturn(List.of());
        when(primary.search(anyString(), anyInt(), any(), any())).thenReturn(List.of(spot("ext1", 1.0, 1.0)));
        var fallback = s.searchLocationsUnified("zzz unknown", 5, "SEARCH", null);
        assertEquals("ext1", fallback.get(0).getPlaceId(), "bước 3 rơi về pipeline LOCATION_IQ");
        verify(primary).search(eq("zzz unknown"), anyInt(), isNull(), isNull());

        // Bước 4: validate searchLocations thường — provider TOMTOM tắt -> AppException 503
        assertThrows(Travel_Planner.Travel_Planner.exception.AppException.class,
                () -> s.searchLocations("cafe", 5, null, null, "TOMTOM", null), "bước 4");
    }
}
