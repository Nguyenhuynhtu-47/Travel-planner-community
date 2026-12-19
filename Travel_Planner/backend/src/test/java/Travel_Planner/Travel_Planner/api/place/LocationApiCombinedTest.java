package Travel_Planner.Travel_Planner.api.place;

import Travel_Planner.Travel_Planner.controller.LocationController;
import Travel_Planner.Travel_Planner.dto.response.LocationSearchResultResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.GlobalExceptionHandler;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.model.enums.PlaceStatus;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.ClientIpResolver;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder;
import Travel_Planner.Travel_Planner.service.AdministrativeAreaService;
import Travel_Planner.Travel_Planner.service.GeocodingProvider;
import Travel_Planner.Travel_Planner.service.LocationRankingService;
import Travel_Planner.Travel_Planner.service.LocationRateLimiter;
import Travel_Planner.Travel_Planner.service.PlaceService;
import Travel_Planner.Travel_Planner.service.impl.LocationServiceImpl;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LocationServiceApiTest {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        GeocodingProvider provider = mock(GeocodingProvider.class);
        when(provider.isConfigured()).thenReturn(true);
        // Empty provider results are intentional: these HTTP cases do not assert database search results.
        var service = new LocationServiceImpl(provider);
        var controller = new LocationController(service, new LocationRateLimiter(),
                new ClientIpResolver("127.0.0.1,::1"), mock(UserRepository.class));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    

        private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }

@Test
    @DisplayName("TC-API-PL-07: [checkpoint matrix] gom API-PL-07,API-PL-08 (setUp re-seed giữa cac buoc)")
    void merged_API_PL_07() throws Exception {
        step("TC-API-PL-07 buoc 1", () -> {
            setUp();
        // Bước 1: query ngắn hơn 2 ký tự -> 400
        mockMvc.perform(get("/api/locations/search").param("query", "a"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("từ 2 đến 100 ký tự")));

        // Bước 2: query trống toàn khoảng trắng -> 400
        mockMvc.perform(get("/api/locations/search").param("query", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("không được để trống")));

        // Bước 3: query dài hơn 100 ký tự -> 400
        mockMvc.perform(get("/api/locations/search").param("query", "a".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("từ 2 đến 100 ký tự")));

        // Bước 4: limit < 1 và > 20 -> 400
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hà Nội")
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("limit")));
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hà Nội")
                        .param("limit", "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("limit")));

        // Bước 5: vĩ độ/kinh độ vô lý do client gửi lên bị bỏ qua, không chặn request
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hồ Gươm")
                        .param("latitude", "95.0")
                        .param("longitude", "105.8"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hồ Gươm")
                        .param("latitude", "21.0")
                        .param("longitude", "190.0"))
                .andExpect(status().isOk());

        // Bước 6: query hợp lệ -> 200 kèm danh sách JSON
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hồ Gươm")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

        // Bước 7: khóa nhà cung cấp không bao giờ xuất hiện trong body phản hồi
        mockMvc.perform(get("/api/locations/search").param("query", "Đà Nẵng"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("key="))))
                .andExpect(content().string(not(containsString("pk."))));
        });
        step("TC-API-PL-08 buoc 2", () -> {
            setUp();
        // Bước 1: thiếu kinh độ hoặc vĩ độ -> 400
        mockMvc.perform(get("/api/locations/reverse-geocode").param("latitude", "21.0285"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/locations/reverse-geocode").param("longitude", "105.8544"))
                .andExpect(status().isBadRequest());

        // Bước 2: vĩ độ ngoài biên -> 400 và message nêu 'latitude'
        mockMvc.perform(get("/api/locations/reverse-geocode")
                        .param("latitude", "91.0")
                        .param("longitude", "105.8544"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("latitude")));

        // Bước 3: kinh độ ngoài biên -> 400 và message nêu 'longitude'
        mockMvc.perform(get("/api/locations/reverse-geocode")
                        .param("latitude", "21.0285")
                        .param("longitude", "-185.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("longitude")));
        });
    }


    @Test
    @DisplayName("TC-API-PL-09: GET /api/locations/search — giới hạn tần suất khách: 30 request đầu 200, request thứ 31 → 429 kèm status và message quá tải")
    void searchEndpointRateLimitReturns429() throws Exception {
        String uniqueIp = "192.0.2.100";

        // Bước 1: tiêu thụ đủ 30 token của IP khách
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hà Nội")
                            .with(request -> {
                                request.setRemoteAddr(uniqueIp);
                                return request;
                            }))
                    .andExpect(status().isOk());
        }

        // Bước 2: request thứ 31 bị chặn 429
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "Hà Nội")
                        .with(request -> {
                            request.setRemoteAddr(uniqueIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value(containsString("quá nhiều yêu cầu")));
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class LocationSearchAndFilteringApiTest {

    private void step(String label, org.junit.jupiter.api.function.Executable body) {
        try {
            body.execute();
        } catch (Throwable e) {
            org.junit.jupiter.api.Assertions.fail(label + " that bai: " + e.getMessage(), e);
        }
    }


    private static final Set<String> QUARANTINED_CODES = Set.of(
            "07294", "07375", "07399", "07444", "07840", "09193",
            "09292", "09313", "09319", "09454", "09475", "09496"
    );

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private AdministrativeAreaSeeder adminMigrationRunner;

    @Autowired
    private AdministrativeAreaRepository administrativeAreaRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private AdministrativeAreaService administrativeAreaService;

    @Autowired
    private PlaceService placeService;

    @Autowired
    private LocationServiceImpl locationService;

    @Autowired
    private LocationRankingService locationRankingService;

    private MockMvc mockMvc;
    private final List<Place> testPlaces = new ArrayList<>();

    private AdministrativeArea hcmProvince;
    private AdministrativeArea benThanhWard;
    private AdministrativeArea daNangProvince;

    @BeforeEach
    void setUp() throws Exception {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Ensure administrative catalog is imported
        adminMigrationRunner.migrateAndImport();
        locationService.clearCaches();
        administrativeAreaService.clearCache();

        hcmProvince = administrativeAreaRepository.findByCode("79").orElse(null);
        benThanhWard = administrativeAreaRepository.findByCode("26743").orElse(null);
        daNangProvince = administrativeAreaRepository.findByCode("48").orElse(null);

        // Seed controlled test places for search, filtering & spatial tests
        Place p1 = placeRepository.save(Place.builder()
                .name("Chợ Bến Thành Thử Nghiệm")
                .normalizedName("cho ben thanh thu nghiem")
                .address("Đường Lê Lợi, Phường Bến Thành, Quận 1, TP. Hồ Chí Minh")
                .latitude(new BigDecimal("10.7725000"))
                .longitude(new BigDecimal("106.6980000"))
                .category(PlaceCategory.SHOPPING)
                .status(PlaceStatus.ACTIVE)
                .administrativeArea(benThanhWard)
                .build());
        testPlaces.add(p1);

        Place p2 = placeRepository.save(Place.builder()
                .name("Địa Điểm Sài Gòn Thử Nghiệm")
                .normalizedName("dia diem sai gon thu nghiem")
                .address("Trung tâm TP. Hồ Chí Minh")
                .latitude(new BigDecimal("10.7769000"))
                .longitude(new BigDecimal("106.7009000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .administrativeArea(hcmProvince)
                .build());
        testPlaces.add(p2);

        // Ambiguous Place: Bà Nà Hills with administrativeArea = NULL
        Place p3 = placeRepository.save(Place.builder()
                .name("Bà Nà Hills Thử Nghiệm")
                .normalizedName("ba na hills thu nghiem")
                .address("Thôn An Sơn, Xã Hòa Ninh, Huyện Hòa Vang, Thành phố Đà Nẵng")
                .latitude(new BigDecimal("15.9989000"))
                .longitude(new BigDecimal("107.9959000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .administrativeArea(null)
                .build());
        testPlaces.add(p3);

        // Ambiguous Place: Bán Đảo Sơn Trà with administrativeArea = NULL
        Place p4 = placeRepository.save(Place.builder()
                .name("Bán Đảo Sơn Trà Thử Nghiệm")
                .normalizedName("ban dao son tra thu nghiem")
                .address("Bán đảo Sơn Trà, Quận Sơn Trà, Thành phố Đà Nẵng")
                .latitude(new BigDecimal("16.1158000"))
                .longitude(new BigDecimal("108.2750000"))
                .category(PlaceCategory.ATTRACTION)
                .status(PlaceStatus.ACTIVE)
                .administrativeArea(null)
                .build());
        testPlaces.add(p4);
    }

    @AfterEach
    void tearDown() {
        for (Place p : testPlaces) {
            try {
                if (p.getPlaceId() != null) {
                    placeRepository.deleteById(p.getPlaceId());
                }
            } catch (Exception ignored) {
            }
        }
        testPlaces.clear();
    }

    

    

    

    

    

    @Test
    @DisplayName("TC-API-PL-01: [checkpoint matrix] gom API-PL-01,API-PL-02,API-PL-03,API-PL-04,API-PL-05,API-PL-06 (setUp re-seed giữa cac buoc)")
    void merged_API_PL_01() throws Exception {
        step("TC-API-PL-01 buoc 1", () -> {
            setUp();
        // Bước 1: truy vấn mã '01' trả đúng Hà Nội
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "01")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].code", is("01")))
                .andExpect(jsonPath("$[0].name", containsString("Hà Nội")));

        // Bước 2: tìm không dấu 'da nang' vẫn ra Đà Nẵng
        mockMvc.perform(get("/api/administrative-areas/search")
                        .param("q", "da nang")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[0].name", containsString("Đà Nẵng")));

        // Bước 3: bất biến cách ly — cả 12 mã Bắc Ninh không xuất hiện trong kết quả tìm
        for (String code : QUARANTINED_CODES) {
            mockMvc.perform(get("/api/administrative-areas/search")
                            .param("q", code)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }
        });
        step("TC-API-PL-02 buoc 2", () -> {
            tearDown();
            setUp();
        mockMvc.perform(get("/api/administrative-areas/24/children")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$[*].code", not(hasItem(anyOf(
                        is("07294"), is("07375"), is("07399"), is("07444"),
                        is("07840"), is("09193"), is("09292"), is("09313"),
                        is("09319"), is("09454"), is("09475"), is("09496")
                )))));
        });
        step("TC-API-PL-03 buoc 3", () -> {
            tearDown();
            setUp();
        // Bước 1: lọc cấp tỉnh (79 = TP.HCM) mở rộng xuống các đơn vị con
        mockMvc.perform(get("/api/places")
                        .param("administrativeAreaCode", "79")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(2))))
                .andExpect(jsonPath("$.content[*].name", hasItem(containsString("Bến Thành"))))
                .andExpect(jsonPath("$.content[*].name", hasItem(containsString("Sài Gòn"))));

        // Bước 2: lọc cấp xã/phường (26743) chỉ trả đúng place của phường đó
        mockMvc.perform(get("/api/places")
                        .param("administrativeAreaCode", "26743")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name", containsString("Bến Thành")));

        // Bước 3: mã cách ly -> trang rỗng, totalElements = 0
        mockMvc.perform(get("/api/places")
                        .param("administrativeAreaCode", "07294")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements", is(0)));

        // Bước 4: place mơ hồ (administrativeArea = null) không lọt vào bộ lọc hành chính của Đà Nẵng (48)
        mockMvc.perform(get("/api/places")
                        .param("administrativeAreaCode", "48")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", not(hasItem(containsString("Bà Nà Hills")))))
                .andExpect(jsonPath("$.content[*].name", not(hasItem(containsString("Sơn Trà")))));

        // Bước 4b: nhưng tìm từ khóa không kèm bộ lọc hành chính thì vẫn thấy place mơ hồ, giữ nguyên field null
        mockMvc.perform(get("/api/places")
                        .param("keyword", "Bà Nà Hills Thử Nghiệm")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name", containsString("Bà Nà Hills")))
                .andExpect(jsonPath("$.content[0].administrativeArea", nullValue()));

        // Bước 5: kết hợp code + category + keyword -> đúng một kết quả
        mockMvc.perform(get("/api/places")
                        .param("administrativeAreaCode", "79")
                        .param("category", "SHOPPING")
                        .param("keyword", "Bến Thành")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name", containsString("Bến Thành")));

        // Bước 6: radiusKm âm -> 400 Bad Request
        mockMvc.perform(get("/api/places")
                        .param("latitude", "10.7725")
                        .param("longitude", "106.6980")
                        .param("radiusKm", "-5.0")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        });
        step("TC-API-PL-04 buoc 4", () -> {
            tearDown();
            setUp();
        // Bước 1: tỉnh TP.HCM có các place đã seed
        mockMvc.perform(get("/api/administrative-areas/79/places")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(2))));

        // Bước 2: mã cách ly không có place
        mockMvc.perform(get("/api/administrative-areas/07294/places")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
        });
        step("TC-API-PL-05 buoc 5", () -> {
            tearDown();
            setUp();
        // Bước 1: ưu tiên 1 — canonical place SYSTEM, importance 1.0, type 'place'
        List<LocationSearchResultResponse> canonical = locationService.searchInternalCatalog("Chợ Bến Thành Thử Nghiệm", 5);
        assertNotNull(canonical);
        assertFalse(canonical.isEmpty(), "TC-API-PL-05 bước 1: catalog nội bộ phải tìm thấy place đã seed");

        LocationSearchResultResponse first = canonical.get(0);
        assertEquals("SYSTEM", first.getProvider());
        assertEquals(1.0, first.getImportance());
        assertEquals("place", first.getType());
        assertTrue(first.getName().contains("Bến Thành"));

        // Bước 2: ưu tiên 2 — đơn vị hành chính SYSTEM xuất hiện khi tra tỉnh/thành
        List<LocationSearchResultResponse> adminResults = locationService.searchInternalCatalog("Hà Nội", 5);
        assertNotNull(adminResults);
        assertFalse(adminResults.isEmpty(), "TC-API-PL-05 bước 2");

        boolean hasAdmin = adminResults.stream()
                .anyMatch(r -> "administrative".equals(r.getType()) && "SYSTEM".equals(r.getProvider()));
        assertTrue(hasAdmin, "Phải có đơn vị hành chính trong kết quả catalog nội bộ");

        // Bước 3: bất biến cách ly — không mã nào trong 12 mã Bắc Ninh được trả về
        for (String qCode : QUARANTINED_CODES) {
            List<LocationSearchResultResponse> qResults = locationService.searchInternalCatalog(qCode, 5);
            boolean containsQ = qResults.stream().anyMatch(r -> r.getPlaceId() != null && r.getPlaceId().contains(qCode));
            assertFalse(containsQ, "Mã cách ly " + qCode + " không được xuất hiện trong searchInternalCatalog");
        }
        });
        step("TC-API-PL-06 buoc 6", () -> {
            tearDown();
            setUp();
        // Bước 1: bán kính 5km quanh Chợ Bến Thành -> place gần nhất nằm trong kết quả
        Page<PlaceResponse> page = placeService.searchPlaces(null, null, 10.7725, 106.6980, 5.0, PageRequest.of(0, 10));

        assertNotNull(page, "TC-API-PL-06 bước 1");
        assertFalse(page.getContent().isEmpty());
        PlaceResponse first = page.getContent().get(0);
        assertNotNull(first.getLatitude());
        assertNotNull(first.getLongitude());
        assertTrue(first.getName().contains("Bến Thành"), "Place gần tâm nhất phải dẫn đầu danh sách");

        // Bước 2: vĩ độ cực cận 90 không được gây ArithmeticException/chia 0
        Page<PlaceResponse> polar = placeService.searchPlaces(
                null, null, null, null, 89.9999, 106.69, 10.0, PageRequest.of(0, 10));
        assertNotNull(polar, "TC-API-PL-06 bước 2: vùng quanh cực phải được kẹp biên an toàn");
        });
    }

}
