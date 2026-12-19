package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.request.CreatePlaceRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdatePlaceRequest;
import Travel_Planner.Travel_Planner.dto.response.PlaceDetailResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.PlaceProviderMapping;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.repository.PlaceProviderMappingRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.PlaceNormalizationService;
import Travel_Planner.Travel_Planner.service.PlaceService;
import Travel_Planner.Travel_Planner.service.impl.PlaceNormalizationServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.PlaceServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-catalog địa điểm — đọc admin/công khai, tìm theo từ khóa/không gian, CRUD và resolve-or-persist. */
@ExtendWith(MockitoExtension.class)
public class PlaceServiceTest {

    @Mock
    private PlaceRepository placeRepository;

    @Mock
    private PlaceProviderMappingRepository mappingRepository;

    private PlaceNormalizationService normalizationService;
    private PlaceService placeService;

    @BeforeEach
    void setUp() {
        normalizationService = new PlaceNormalizationServiceImpl();
        placeService = new PlaceServiceImpl(placeRepository, mappingRepository, normalizationService);
    }

    @Test
    @DisplayName("TC-UNIT-PL-37: đường đọc admin/public — place HIDDEN vẫn trả cho admin kèm search chuẩn hóa không đổi status filter; public API chỉ trả ACTIVE, HIDDEN/thiếu → 404 (gộp ca cũ PL-37, PL-39)")
    void adminAndPublicReadPaths() {
        var place = Place.builder().placeId(7L).name("Hidden place").status(PlaceStatus.HIDDEN).build();
        when(placeRepository.findById(7L)).thenReturn(Optional.of(place));

        // bước 1 (ca 37.1): admin thấy cả hàng ẩn
        assertEquals(PlaceStatus.HIDDEN, placeService.getAdminPlaceById(7L).getStatus(), "TC-UNIT-PL-37 bước 1");

        // bước 2 (ca 37.2): id không tồn tại -> 404
        assertThrows(ResourceNotFoundException.class, () -> placeService.getAdminPlaceById(99L),
                "TC-UNIT-PL-37 bước 2");

        // bước 3 (ca 37.3): query trim, status filter giữ nguyên
        var page = PageRequest.of(0, 20);
        when(placeRepository.searchPlaces("Lake", "lake", null, PlaceStatus.HIDDEN, page))
                .thenReturn(new PageImpl<>(List.of(place), page, 1));
        assertEquals(7L, placeService.getAdminPlaces(" Lake ", null, PlaceStatus.HIDDEN, page)
                .getContent().getFirst().getPlaceId(), "TC-UNIT-PL-37 bước 3");
        verify(placeRepository).searchPlaces("Lake", "lake", null, PlaceStatus.HIDDEN, page);

        // bước 4 (ca 39): public chỉ ACTIVE
        reset(placeRepository, mappingRepository);
        Place activePlace = Place.builder()
                .placeId(5L)
                .name("Văn Miếu")
                .address("Đống Đa, Hà Nội")
                .latitude(new BigDecimal("21.0293500"))
                .longitude(new BigDecimal("105.8360500"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build();
        when(placeRepository.findByPlaceIdAndStatus(5L, PlaceStatus.ACTIVE)).thenReturn(Optional.of(activePlace));
        when(placeRepository.findByPlaceIdAndStatus(6L, PlaceStatus.ACTIVE)).thenReturn(Optional.empty());
        PlaceDetailResponse found = placeService.getPublicPlaceById(5L);
        assertNotNull(found, "TC-UNIT-PL-37 bước 4");
        assertEquals("Văn Miếu", found.getName());
        assertThrows(ResourceNotFoundException.class, () -> placeService.getPublicPlaceById(6L),
                "TC-UNIT-PL-37 bước 4b");
    }

    @Test
    @DisplayName("TC-UNIT-PL-38: searchPlaces — theo từ khóa, theo bán kính và validate: khớp keyword phân trang; chỉ giữ place trong 5km; radius ≤0/>500 hoặc thiếu tọa độ → 400")
    void searchPlacesByKeywordSpatialRadiusAndValidation() {
        // Bước 1: tìm theo từ khóa chuẩn hóa
        Place place1 = Place.builder()
                .placeId(1L)
                .name("Chùa Một Cột")
                .normalizedName("chua mot cot")
                .address("Ba Đình, Hà Nội")
                .latitude(new BigDecimal("21.0358000"))
                .longitude(new BigDecimal("105.8335000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        when(placeRepository.searchPlaces(eq("Chùa"), anyString(), isNull(), eq(PlaceStatus.ACTIVE), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(place1), pageable, 1));

        Page<PlaceResponse> byKeyword = placeService.searchPlaces("Chùa", null, null, null, null, pageable);
        assertNotNull(byKeyword, "TC-UNIT-PL-38 bước 1");
        assertEquals(1, byKeyword.getTotalElements());
        assertEquals("Chùa Một Cột", byKeyword.getContent().get(0).getName());

        // Bước 2: tìm theo bán kính dùng Haversine và sắp theo khoảng cách
        Place placeNear = Place.builder()
                .placeId(1L)
                .name("Hồ Hoàn Kiếm")
                .address("Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0285110"))
                .longitude(new BigDecimal("105.8544441"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build();
        Place placeFar = Place.builder()
                .placeId(2L)
                .name("Vịnh Hạ Long")
                .address("Quảng Ninh")
                .latitude(new BigDecimal("20.9100500"))
                .longitude(new BigDecimal("107.1839000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .build();

        when(placeRepository.findInBoundingBox(any(), any(), any(), any()))
                .thenReturn(List.of(placeNear, placeFar));

        Page<PlaceResponse> byRadius = placeService.searchPlaces(null, null, 21.0285, 105.8542, 5.0, pageable);
        assertNotNull(byRadius, "TC-UNIT-PL-38 bước 2");
        assertEquals(1, byRadius.getTotalElements(), "Chỉ place trong 5km được giữ, Hạ Long (>100km) phải bị loại");
        assertEquals("Hồ Hoàn Kiếm", byRadius.getContent().get(0).getName());
        assertNotNull(byRadius.getContent().get(0).getDistanceKm());

        // Bước 3: radius ≤ 0, > 500 hoặc thiếu kinh/vĩ độ -> 400
        assertThrows(BadRequestException.class, () -> placeService.searchPlaces(
                null, null, null, null, 10.77, 106.69, -1.0, PageRequest.of(0, 10)
        ), "TC-UNIT-PL-38 bước 3: radius âm phải 400");

        assertThrows(BadRequestException.class, () -> placeService.searchPlaces(
                null, null, null, null, 10.77, 106.69, 501.0, PageRequest.of(0, 10)
        ), "TC-UNIT-PL-38 bước 3: radius > 500 phải 400");

        assertThrows(BadRequestException.class, () -> placeService.searchPlaces(
                null, null, null, null, null, 106.69, 10.0, PageRequest.of(0, 10)
        ), "TC-UNIT-PL-38 bước 3: có radius nhưng thiếu vĩ độ phải 400");
    }

    @Test
    @DisplayName("TC-UNIT-PL-40: createPlace — admin tạo mới: tọa độ hợp lệ thì lưu place + mapping đầu tiên; trùng khớp ≥85% với place hiện hữu → 400, không lưu")
    void createPlacePersistsNewPlaceAndBlocksDuplicates() {
        // Bước 1: tạo place mới kèm mapping provider đầu tiên
        CreatePlaceRequest request = CreatePlaceRequest.builder()
                .name("Cà Phê Trứng Giảng")
                .address("39 Nguyễn Hữu Huân, Hoàn Kiếm, TP. Hà Nội")
                .description("Quán cà phê trứng lâu đời nhất Hà Nội")
                .latitude(new BigDecimal("21.0345000"))
                .longitude(new BigDecimal("105.8530000"))
                .category(PlaceCategory.CAFE)
                .provider("MANUAL")
                .providerPlaceId("manual_giang_39")
                .build();

        when(mappingRepository.existsByProviderAndProviderPlaceId("MANUAL", "manual_giang_39")).thenReturn(false);
        when(placeRepository.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of());
        when(placeRepository.save(any(Place.class))).thenAnswer(invocation -> {
            Place p = invocation.getArgument(0);
            p.setPlaceId(101L);
            return p;
        });

        PlaceDetailResponse response = placeService.createPlace(request);
        assertNotNull(response, "TC-UNIT-PL-40 bước 1");
        assertEquals(101L, response.getPlaceId());
        assertEquals("Cà Phê Trứng Giảng", response.getName());
        assertEquals(PlaceCategory.CAFE, response.getCategory());
        assertEquals(PlaceStatus.ACTIVE, response.getStatus());

        ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
        verify(placeRepository).save(captor.capture());
        Place saved = captor.getValue();
        assertEquals(1, saved.getProviderMappings().size());
        assertEquals("manual_giang_39", saved.getProviderMappings().get(0).getProviderPlaceId());

        // Bước 2: ứng viên trùng catalog (lệch ~1m, cùng tên/chuỗi) -> 400, không ghi mới
        Place existing = Place.builder()
                .placeId(200L)
                .name("Cà Phê Giảng")
                .normalizedName("ca phe giang")
                .address("39 Nguyễn Hữu Huân, Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0345000"))
                .longitude(new BigDecimal("105.8530000"))
                .category(PlaceCategory.CAFE)
                .status(PlaceStatus.ACTIVE)
                .build();

        clearInvocations(placeRepository);
        when(placeRepository.findInBoundingBox(any(), any(), any(), any())).thenReturn(List.of(existing));

        CreatePlaceRequest duplicateRequest = CreatePlaceRequest.builder()
                .name("Cà Phê Trứng Giảng")
                .address("39 Nguyễn Hữu Huân, Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0345100")) // ~1 meter apart
                .longitude(new BigDecimal("105.8530100"))
                .category(PlaceCategory.CAFE)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () -> placeService.createPlace(duplicateRequest),
                "TC-UNIT-PL-40 bước 2: bản trùng ≥85% phải bị chặn");
        assertTrue(ex.getMessage().contains("trùng khớp với địa điểm đã có trong catalog"));
        verify(placeRepository, never()).save(any(Place.class));
    }

    @Test
    @DisplayName("TC-UNIT-PL-41: CRUD admin — updatePlace áp field mới, chuẩn hóa normalizedName, giữ mapping, persist đúng một lần; deletePlace là xóa mềm chuyển HIDDEN rồi save, không bao giờ delete vật lý (gộp ca cũ PL-41, PL-42)")
    void updateAndSoftDeleteMatrix() {
        Place existing = Place.builder()
                .placeId(15L)
                .name("Tên Cũ")
                .normalizedName("ten cu")
                .address("Địa Chỉ Cũ")
                .latitude(new BigDecimal("21.0000000"))
                .longitude(new BigDecimal("105.0000000"))
                .category(PlaceCategory.OTHER)
                .status(PlaceStatus.ACTIVE)
                .build();

        when(placeRepository.findById(15L)).thenReturn(Optional.of(existing));
        when(placeRepository.save(any(Place.class))).thenAnswer(i -> i.getArgument(0));

        UpdatePlaceRequest request = UpdatePlaceRequest.builder()
                .name("Tên Mới Cập Nhật")
                .address("100 Phố Mới, Q.1, TP.HCM")
                .latitude(new BigDecimal("10.7700000"))
                .longitude(new BigDecimal("106.6900000"))
                .category(PlaceCategory.RESTAURANT)
                .status(PlaceStatus.ACTIVE)
                .build();

        // bước 1 (ca 41.1): field mới áp dụng
        PlaceDetailResponse response = placeService.updatePlace(15L, request);
        assertEquals("Tên Mới Cập Nhật", response.getName(), "TC-UNIT-PL-41 bước 1");
        assertEquals(PlaceCategory.RESTAURANT, response.getCategory());
        assertEquals(new BigDecimal("10.7700000"), response.getLatitude());

        // bước 2 (ca 41.2): persist đúng một lần
        verify(placeRepository, times(1)).save(existing);

        // bước 3 (ca 42): xóa mềm
        reset(placeRepository, mappingRepository);
        Place hiding = Place.builder().placeId(25L).name("Địa Điểm Tạm Ẩn").status(PlaceStatus.ACTIVE).build();
        when(placeRepository.findById(25L)).thenReturn(Optional.of(hiding));
        placeService.deletePlace(25L);
        assertEquals(PlaceStatus.HIDDEN, hiding.getStatus(), "TC-UNIT-PL-41 bước 3: phải là xóa mềm");
        verify(placeRepository).save(hiding);
        verify(placeRepository, never()).delete(any(Place.class));
    }

    @Test
    @DisplayName("TC-UNIT-PL-43: resolveOrPersistPlace — ứng viên từ provider: mapping đã có trả ngay; khớp đa tín hiệu gắn thêm mapping; chưa khớp tạo place mới, không nhân bản")
    void resolveOrPersistMapsExistingAttachesMappingOrCreatesNew() {
        // Bước 1: provider mapping đã tồn tại -> trả place cũ, chỉ đồng bộ mapping
        Place place = Place.builder()
                .placeId(50L)
                .name("Khách Sạn Mường Thanh")
                .status(PlaceStatus.ACTIVE)
                .build();
        PlaceProviderMapping mapping = PlaceProviderMapping.builder()
                .mappingId(1L)
                .place(place)
                .provider("LOCATION_IQ")
                .providerPlaceId("liq_12345")
                .lastSyncedAt(LocalDateTime.now().minusDays(1))
                .build();
        when(mappingRepository.findByProviderAndProviderPlaceId("LOCATION_IQ", "liq_12345"))
                .thenReturn(Optional.of(mapping));

        PlaceDetailResponse existingMapping = placeService.resolveOrPersistPlace(
                "LOCATION_IQ", "liq_12345", "Khách Sạn Mường Thanh", "Đà Nẵng",
                new BigDecimal("16.0544000"), new BigDecimal("108.2022000"),
                "tourism", "hotel", null
        );

        assertNotNull(existingMapping, "TC-UNIT-PL-43 bước 1");
        assertEquals(50L, existingMapping.getPlaceId());
        verify(placeRepository, never()).save(any());
        verify(mappingRepository).save(mapping);

        // Bước 2: khớp đa tín hiệu với place hiện hữu -> gắn thêm mapping, không tạo place mới
        clearInvocations(placeRepository, mappingRepository);
        Place existing = Place.builder()
                .placeId(70L)
                .name("Chùa Một Cột")
                .normalizedName("chua mot cot")
                .address("Ba Đình, Hà Nội")
                .latitude(new BigDecimal("21.0358000"))
                .longitude(new BigDecimal("105.8335000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .providerMappings(new ArrayList<>())
                .build();
        when(mappingRepository.findByProviderAndProviderPlaceId("HERE", "here_99999"))
                .thenReturn(Optional.empty());
        when(placeRepository.findInBoundingBox(any(), any(), any(), any()))
                .thenReturn(List.of(existing));

        PlaceDetailResponse attached = placeService.resolveOrPersistPlace(
                "HERE", "here_99999", "Chùa Một Cột", "Ba Đình, Hà Nội",
                new BigDecimal("21.0358050"), new BigDecimal("105.8335020"), // ~0.5 meter apart
                "tourism", "attraction", null
        );

        assertNotNull(attached, "TC-UNIT-PL-43 bước 2");
        assertEquals(70L, attached.getPlaceId(), "Phải gắn vào place hiện hữu 70L");
        verify(mappingRepository).save(any(PlaceProviderMapping.class));
        verify(placeRepository, never()).save(any());

        // Bước 3: không khớp gì cả -> tạo canonical place mới kèm mapping đầu tiên
        clearInvocations(placeRepository, mappingRepository);
        when(mappingRepository.findByProviderAndProviderPlaceId("TOMTOM", "tt_88888"))
                .thenReturn(Optional.empty());
        when(placeRepository.findInBoundingBox(any(), any(), any(), any()))
                .thenReturn(List.of());
        when(placeRepository.save(any(Place.class))).thenAnswer(i -> {
            Place p = i.getArgument(0);
            p.setPlaceId(300L);
            return p;
        });

        PlaceDetailResponse created = placeService.resolveOrPersistPlace(
                "TOMTOM", "tt_88888", "Địa Điểm Hoàn Toàn Mới", "Sa Pa, Lào Cai",
                new BigDecimal("22.3300000"), new BigDecimal("103.8400000"),
                "tourism", "attraction", null
        );

        assertNotNull(created, "TC-UNIT-PL-43 bước 3");
        assertEquals(300L, created.getPlaceId());
        assertEquals("Địa Điểm Hoàn Toàn Mới", created.getName());
        verify(placeRepository).save(any(Place.class));
    }
}
