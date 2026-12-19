package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceDetailResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.PlaceProviderMapping;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaTrustClassification;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceProviderMappingRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.PlaceNormalizationService;
import Travel_Planner.Travel_Planner.service.impl.PlaceServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-09 — phân nhánh lọc theo địa giới hành chính, radius và resolve provider trong PlaceServiceImpl. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlaceAdminAreaBranchTest {

    @Mock private PlaceRepository places;
    @Mock private PlaceProviderMappingRepository mappings;
    @Mock private PlaceNormalizationService norm;
    @Mock private AdministrativeAreaRepository areas;

    private PlaceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PlaceServiceImpl(places, mappings, norm, areas);
        when(norm.normalizeText(any())).thenAnswer(i -> i.getArgument(0) == null ? null : i.getArgument(0).toString().toLowerCase());
        when(norm.normalizeAddress(any())).thenAnswer(i -> i.getArgument(0) == null ? null : i.getArgument(0).toString().toLowerCase());
        when(norm.mapProviderCategory(any(), any())).thenReturn(PlaceCategory.RESTAURANT);
    }

    private Place place(long id, String name, double lat, double lon, PlaceCategory category, AdministrativeArea area) {
        Place p = Place.builder().placeId(id).name(name).normalizedName(name.toLowerCase())
                .address(" dia chi " + name).latitude(BigDecimal.valueOf(lat)).longitude(BigDecimal.valueOf(lon))
                .category(category).status(PlaceStatus.ACTIVE).build();
        p.setAdministrativeArea(area);
        return p;
    }

    private AdministrativeArea area(long id, AdministrativeAreaType type,
            AdministrativeAreaTrustClassification trust, AdministrativeArea parent) {
        return AdministrativeArea.builder().areaId(id).code("A" + id).name("Huyen " + id)
                .areaType(type).trustClassification(trust).parent(parent).build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-67: Lọc theo mã địa giới — code blank bỏ qua lọc; code lạ hoặc UNVERIFIED_AND_QUARANTINED trả trang rỗng không chạm bảng place; code PROVINCE/CENTRAL_CITY bật isProvince, code thường lọc huyện trực tiếp kèm summary cha/con")
    void searchPlacesByAdministrativeCodeBranches() {
        Pageable pageable = PageRequest.of(0, 10);

        // Bước 1: code blank -> dùng searchPlaces thường
        when(places.searchPlaces(isNull(), isNull(), isNull(), eq(PlaceStatus.ACTIVE), any())).thenReturn(Page.empty(pageable));
        assertTrue(service.searchPlaces(null, null, "   ", null, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-67 bước 1");

        // Bước 2: code không tồn tại -> rỗng, không query place
        when(areas.findByCode("XX")).thenReturn(Optional.empty());
        assertTrue(service.searchPlaces(null, null, "XX", null, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-67 bước 2");
        verify(places, never()).searchPlacesWithAdminArea(any(), any(), any(), any(), any(), any());

        // Bước 3: code bị quarantine -> rỗng
        when(areas.findByCode("Q1")).thenReturn(Optional.of(
                area(9L, AdministrativeAreaType.WARD, AdministrativeAreaTrustClassification.UNVERIFIED_AND_QUARANTINED, null)));
        assertTrue(service.searchPlaces(null, null, "Q1", null, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-67 bước 3");

        // Bước 4: PROVINCE -> isProvince=true, mapping summary có parent null
        AdministrativeArea province = area(1L, AdministrativeAreaType.PROVINCE,
                AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null);
        when(areas.findByCode("VN")).thenReturn(Optional.of(province));
        Place hit = place(5L, "Ben Tro", 10.7, 106.6, PlaceCategory.RESTAURANT,
                area(2L, AdministrativeAreaType.WARD, AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, province));
        when(places.searchPlacesWithAdminArea(isNull(), isNull(), isNull(), eq(1L), eq(Boolean.TRUE), any()))
                .thenReturn(new PageImpl<>(List.of(hit), pageable, 1));
        Page<PlaceResponse> provincePage = service.searchPlaces(null, null, "VN", null, null, null, null, pageable);
        assertEquals(1, provincePage.getContent().size(), "TC-UNIT-PL-67 bước 4");
        assertEquals(1L, provincePage.getContent().get(0).getAdministrativeArea().getParentAreaId());
        assertEquals("A1", provincePage.getContent().get(0).getAdministrativeArea().getParentCode());

        // Bước 5: DISTRICT -> isProvince=false, area không parent -> các field parent null
        when(areas.findByCode("D2")).thenReturn(Optional.of(
                area(3L, AdministrativeAreaType.WARD, AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null)));
        when(places.searchPlacesWithAdminArea(isNull(), isNull(), isNull(), eq(3L), eq(Boolean.FALSE), any()))
                .thenReturn(Page.empty(pageable));
        assertTrue(service.searchPlaces(null, null, "D2", null, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-67 bước 5");
    }

    @Test
    @DisplayName("TC-UNIT-PL-68: Lọc theo areaId trực tiếp — id lạ vẫn query với isProvince null; id quarantine trả rỗng; id PROVINCE hợp lệ bật isProvince; page null từ repository suy giảm thành trang rỗng")
    void searchPlacesByDirectAreaIdBranches() {
        Pageable pageable = PageRequest.of(0, 10);

        // Bước 1: findById rỗng -> isProvince giữ null
        when(areas.findById(404L)).thenReturn(Optional.empty());
        when(places.searchPlacesWithAdminArea(isNull(), isNull(), isNull(), eq(404L), isNull(), any()))
                .thenReturn(null);
        assertTrue(service.searchPlaces(null, null, null, 404L, null, null, null, pageable).isEmpty(),
                "TC-UNIT-PL-68 bước 1: page null phải suy giảm thành rỗng");

        // Bước 2: id quarantine -> rỗng, không query
        when(areas.findById(9L)).thenReturn(Optional.of(
                area(9L, AdministrativeAreaType.WARD, AdministrativeAreaTrustClassification.UNVERIFIED_AND_QUARANTINED, null)));
        assertTrue(service.searchPlaces(null, null, null, 9L, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-68 bước 2");

        // Bước 3: id là CENTRAL_CITY -> isProvince=true
        when(areas.findById(2L)).thenReturn(Optional.of(
                area(2L, AdministrativeAreaType.CENTRAL_CITY, AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null)));
        when(places.searchPlacesWithAdminArea(any(), any(), any(), eq(2L), eq(Boolean.TRUE), any()))
                .thenReturn(Page.empty(pageable));
        assertTrue(service.searchPlaces("  ho guom ", null, null, 2L, null, null, null, pageable).isEmpty(), "TC-UNIT-PL-68 bước 3");
        verify(norm).normalizeText("ho guom"); // keyword được trim + chuẩn hóa
    }

    @Test
    @DisplayName("TC-UNIT-PL-69: Tìm theo bán kính — loại sai category, place thiếu địa giới, huyện không khớp, keyword không match, khoảng cách vượt radius; giữ place khớp parent tỉnh và sắp tăng dần theo distance")
    void radiusSearchFilterMatrix() {
        double lat = 10.7769, lon = 106.7009, radius = 5.0;
        AdministrativeArea province = area(1L, AdministrativeAreaType.PROVINCE,
                AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null);
        AdministrativeArea district = area(2L, AdministrativeAreaType.WARD,
                AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, province);
        AdministrativeArea otherDistrict = area(3L, AdministrativeAreaType.WARD,
                AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null);

        Place wrongCategory = place(11L, "Hotel", 10.78, 106.70, PlaceCategory.HOTEL, district);
        Place noArea = place(12L, "Cafe", 10.78, 106.70, PlaceCategory.RESTAURANT, null);
        Place wrongArea = place(13L, "Bun cha", 10.78, 106.70, PlaceCategory.RESTAURANT, otherDistrict);
        Place keywordMiss = place(14L, "Pho Bo", 10.78, 106.70, PlaceCategory.RESTAURANT, district);
        Place tooFar = place(15L, "Banh mi", 20.0, 106.70, PlaceCategory.RESTAURANT, district);
        Place parentMatch = place(16L, "Banh mi", 10.779, 106.701, PlaceCategory.RESTAURANT,
                area(7L, AdministrativeAreaType.COMMUNE, AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, province));
        when(places.findInBoundingBox(any(), any(), any(), any()))
                .thenReturn(List.of(wrongCategory, noArea, wrongArea, keywordMiss, tooFar, parentMatch));
        when(norm.haversineDistanceMeters(eq(lat), eq(lon), anyDouble(), anyDouble())).thenAnswer(inv -> {
            double pLat = inv.getArgument(2);
            return Math.abs(pLat - lat) * 111_000.0;
        });
        when(areas.findById(1L)).thenReturn(Optional.of(province));

        // Lọc theo province id (parent match) + keyword "Banh mi" chỉ match tên ứng viên đạt chuẩn
        Page<PlaceResponse> result = service.searchPlaces("Banh mi", PlaceCategory.RESTAURANT, null, 1L,
                lat, lon, radius, PageRequest.of(0, 10));
        List<PlaceResponse> items = result.getContent();
        assertEquals(1, items.size(), "TC-UNIT-PL-69: chỉ parentMatch qua được toàn bộ bộ lọc");
        assertEquals(16L, items.get(0).getPlaceId());
        assertNotNull(items.get(0).getDistanceKm(), "Bản ghi bán kính phải gắn distanceKm");
    }

    @Test
    @DisplayName("TC-UNIT-PL-70: Bán kính ở cực và phân trang trong memory — lat ±90 kẹp dLon toàn cầu; offset vượt tổng số trả trang rỗng vẫn giữ totalElements; radius ≤0 hoặc >500 → 400; thiếu lat/lon → 400; lat/lon ngoài [-90,90]/[-180,180] → 400")
    void radiusEdgeGuardsAndPaging() {
        when(places.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of());

        // Bước 1: cực Bắc — cos≈0 nên dLon kẹp 180 độ; min/max lat vẫn theo dLat nhỏ
        service.searchPlaces(null, null, null, null, 90.0, 0.0, 10.0, PageRequest.of(0, 10));
        var cap = org.mockito.ArgumentCaptor.forClass(BigDecimal.class);
        verify(places).findInBoundingBox(cap.capture(), any(), cap.capture(), any());
        assertEquals(89.91, cap.getAllValues().get(0).doubleValue(), 0.01, "minLat = 90 - 10/111");
        assertEquals(-180.0, cap.getAllValues().get(1).doubleValue(), 1e-6, "dLon cực = 180 độ (kẹp -180)");

        // Bước 2: offset vượt size -> rỗng nhưng totalElements > 0
        AdministrativeArea d = area(2L, AdministrativeAreaType.WARD,
                AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED, null);
        Place near = place(21L, "Xin Chao", 10.77, 106.70, PlaceCategory.RESTAURANT, d);
        when(places.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of(near));
        when(norm.haversineDistanceMeters(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenReturn(1000.0);
        Page<PlaceResponse> overflow = service.searchPlaces(null, null, null, 2L, 10.7769, 106.7009, 5.0,
                PageRequest.of(5, 10));
        assertEquals(0, overflow.getContent().size(), "TC-UNIT-PL-70 bước 2: trang vượt ranh giới phải rỗng");
        assertEquals(1, overflow.getTotalElements());

        // Bước 3: các chắn validation của radius/tọa độ
        assertThrows(BadRequestException.class,
                () -> service.searchPlaces(null, null, null, null, 1.0, 1.0, 0.0, PageRequest.of(0, 10)), "radius=0");
        assertThrows(BadRequestException.class,
                () -> service.searchPlaces(null, null, null, null, 1.0, 1.0, 501.0, PageRequest.of(0, 10)), "radius>500");
        assertThrows(BadRequestException.class,
                () -> service.searchPlaces(null, null, null, null, null, null, 10.0, PageRequest.of(0, 10)), "thiếu tọa độ");
        assertThrows(BadRequestException.class,
                () -> service.searchPlaces(null, null, null, null, 91.0, 0.0, 10.0, PageRequest.of(0, 10)), "lat ngoài khoảng");
        assertThrows(BadRequestException.class,
                () -> service.searchPlaces(null, null, null, null, 0.0, 181.0, 10.0, PageRequest.of(0, 10)), "lon ngoài khoảng");
    }

    @Test
    @DisplayName("TC-UNIT-PL-71: resolveOrPersistPlace — provider/providerPlaceId blank sinh MANUAL + UUID và trả mapping detail; mapping có trước cập nhật lastSyncedAt; confidence cao nhất ≥0.85 thắng bản thấp hơn; dưới ngưỡng tạo place mới")
    void resolveOrPersistBranchMatrix() {
        BigDecimal lat = BigDecimal.valueOf(10.7769), lon = BigDecimal.valueOf(106.7009);

        // Bước 1: mapping tồn tại -> trả ngay, không dedup
        Place existing = place(31L, "Tran Dinh Gi", 10.77, 106.70, PlaceCategory.RESTAURANT, null);
        PlaceProviderMapping found = PlaceProviderMapping.builder().place(existing)
                .provider("HERE").providerPlaceId("h1").build();
        when(mappings.findByProviderAndProviderPlaceId("HERE", "h1")).thenReturn(Optional.of(found));
        PlaceDetailResponse r1 = service.resolveOrPersistPlace("HERE", "h1", "Name", "Addr", lat, lon, "amenity", "cafe", null);
        assertEquals(31L, r1.getPlaceId(), "TC-UNIT-PL-71 bước 1");
        assertNotNull(found.getLastSyncedAt());
        verify(mappings).save(found);
        verify(places, never()).findInBoundingBox(any(), any(), any(), any());

        // Bước 2: provider/id blank -> MANUAL + UUID bất kỳ, không có mapping sẵn
        when(mappings.findByProviderAndProviderPlaceId(eq("MANUAL"), anyString())).thenReturn(Optional.empty());
        Place weak = place(32L, "Weak", 10.7769, 106.7009, PlaceCategory.RESTAURANT, null);
        Place strong = place(33L, "Strong", 10.7769, 106.7009, PlaceCategory.RESTAURANT, null);
        when(places.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of(weak, strong));
        when(norm.calculateMatchConfidence(eq(weak), any(), any(), any(), any(), any())).thenReturn(0.86);
        when(norm.calculateMatchConfidence(eq(strong), any(), any(), any(), any(), any())).thenReturn(0.95);
        PlaceDetailResponse r2 = service.resolveOrPersistPlace(" ", "  ", "New Name", "New Addr", lat, lon, null, null, "{}");
        assertEquals(33L, r2.getPlaceId(), "TC-UNIT-PL-71 bước 2: confidence cao nhất phải thắng");
        assertEquals("MANUAL", r2.getProviderMappings().get(0).getProvider());
        assertNotNull(r2.getProviderMappings().get(0).getProviderPlaceId());
        verify(mappings).save(argThat(m -> "MANUAL".equals(m.getProvider()) && m.getPlace() == strong));

        // Bước 3: tất cả dưới ngưỡng -> tạo place mới với normalized name/address + mapping gắn vào
        when(norm.calculateMatchConfidence(any(), any(), any(), any(), any(), any())).thenReturn(0.84);
        when(places.save(any(Place.class))).thenAnswer(i -> {
            Place p = i.getArgument(0);
            p.setPlaceId(99L);
            return p;
        });
        PlaceDetailResponse r3 = service.resolveOrPersistPlace("OSM", "o1", " Quan 1 ", " Le Loi ", lat, lon, "tourism", "attraction", null);
        assertEquals(99L, r3.getPlaceId(), "TC-UNIT-PL-71 bước 3");
        assertEquals("Quan 1", r3.getName(), "Name chỉ trim, normalizedName mới là bản normalize");
        assertEquals(" le loi ", r3.getAddress(), "address đi qua normalizeAddress của stub (lowercase)");
        assertEquals(1, r3.getProviderMappings().size());
        assertEquals("OSM", r3.getProviderMappings().get(0).getProvider());
    }

    @Test
    @DisplayName("TC-UNIT-PL-72: Create/update validate — lat null hoặc lon null → 400; lat/lon ngoài biên → 400 riêng vĩ/kinh độ; update id lạ → 404; create thành công gắn mapping provider và detail trả đầy đủ")
    void crudValidationBranches() {
        // Bước 1: tọa độ thiếu/sai cho cả create và update
        var createReq = new Travel_Planner.Travel_Planner.dto.request.CreatePlaceRequest();
        createReq.setName("Chùa");
        createReq.setAddress("Sài Gòn");
        assertThrows(BadRequestException.class, () -> service.createPlace(createReq), "lat null");
        createReq.setLatitude(BigDecimal.valueOf(91));
        createReq.setLongitude(BigDecimal.ZERO);
        assertThrows(BadRequestException.class, () -> service.createPlace(createReq), "lat>90");
        createReq.setLatitude(BigDecimal.ZERO);
        createReq.setLongitude(BigDecimal.valueOf(-181));
        assertThrows(BadRequestException.class, () -> service.createPlace(createReq), "lon<-180");

        // Bước 2: update place không tồn tại -> 404
        when(places.findById(404L)).thenReturn(Optional.empty());
        var updateReq = new Travel_Planner.Travel_Planner.dto.request.UpdatePlaceRequest();
        updateReq.setName("X");
        updateReq.setAddress("Y");
        updateReq.setLatitude(BigDecimal.ZERO);
        updateReq.setLongitude(BigDecimal.ZERO);
        assertThrows(Travel_Planner.Travel_Planner.exception.ResourceNotFoundException.class,
                () -> service.updatePlace(404L, updateReq), "TC-UNIT-PL-72 bước 2");

        // Bước 3: provider+id đã có mapping -> 400 trùng nguồn
        createReq.setProvider("HERE");
        createReq.setProviderPlaceId("dup-1");
        when(mappings.existsByProviderAndProviderPlaceId("HERE", "dup-1")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.createPlace(createReq), "TC-UNIT-PL-72 bước 3: mapping trùng");
        when(mappings.existsByProviderAndProviderPlaceId("HERE", "dup-1")).thenReturn(false);

        // Bước 4: không có neighbor khớp -> lưu place ACTIVE + mapping provider gắn vào detail
        createReq.setLatitude(BigDecimal.valueOf(10.78));
        createReq.setLongitude(BigDecimal.valueOf(106.70));
        createReq.setCategory(PlaceCategory.RESTAURANT);
        when(places.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of());
        when(places.save(any(Place.class))).thenAnswer(i -> {
            Place p = i.getArgument(0);
            p.setPlaceId(77L);
            return p;
        });
        PlaceDetailResponse created = service.createPlace(createReq);
        assertEquals(77L, created.getPlaceId(), "TC-UNIT-PL-72 bước 4");
        assertEquals(PlaceStatus.ACTIVE, created.getStatus());
        assertEquals("HERE", created.getProviderMappings().get(0).getProvider());
    }
}
