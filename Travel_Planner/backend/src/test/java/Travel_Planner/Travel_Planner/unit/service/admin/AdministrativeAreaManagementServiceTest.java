package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.dto.request.CreateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaStatus;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.impl.AdministrativeAreaServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Admin module — BR danh mục đơn vị hành chính: tra cứu phân cấp, tìm kiếm chuẩn hóa và CRUD có ràng buộc tham chiếu. */
@ExtendWith(MockitoExtension.class)
class AdministrativeAreaManagementServiceTest {
    @Mock AdministrativeAreaRepository areaRepository;
    @Mock PlaceRepository placeRepository;

    private AdministrativeAreaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AdministrativeAreaServiceImpl(areaRepository, placeRepository);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-52: Hành vi: getChildren — điều kiện mã chaBlank, mã cha không tồn tại rồi mã cha hợp lệ → kết quả BadRequest, ResourceNotFound và chỉ trả con đang hoạt động không cách ly")
    void childrenRequireExistingParentAndReadOnlyActiveNonQuarantinedChildren() {
        // Bước 1: mã cha rỗng -> 400, không truy vấn
        assertThrows(BadRequestException.class, () -> service.getChildren(" "), "TC-UNIT-ADM-52 bước 1");
        // Bước 2: mã cha không tồn tại -> 404
        assertThrows(ResourceNotFoundException.class, () -> service.getChildren("missing"), "TC-UNIT-ADM-52 bước 2");

        // Bước 3: mã cha hợp lệ -> trim và chỉ nạp con ACTIVE non-quarantined
        when(areaRepository.existsByCode("01")).thenReturn(true);
        var child = AdministrativeArea.builder().areaId(70L).code("00070").name("Ward")
                .areaType(AdministrativeAreaType.WARD).status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findNonQuarantinedChildrenByParentCode("01", AdministrativeAreaStatus.ACTIVE)).thenReturn(List.of(child));
        assertEquals("00070", service.getChildren(" 01 ").getFirst().getCode(), "TC-UNIT-ADM-52 bước 3");
        verify(areaRepository).findNonQuarantinedChildrenByParentCode("01", AdministrativeAreaStatus.ACTIVE);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-53: Hành vi: searchAreas — điều kiện từ khóa null/blank, vượt 100 ký tự và limit vượt trần → kết quả trả rỗng, BadRequest và giới hạn PageRequest ở 50 với khóa chuẩn hóa")
    void searchNormalizesKeywordCapsLimitAndRejectsOversizedInput() {
        // Bước 1+2: từ khóa null hoặc chỉ khoảng trắng -> danh sách rỗng, không truy vấn
        assertTrue(service.searchAreas(null, 10).isEmpty(), "TC-UNIT-ADM-53 bước 1");
        assertTrue(service.searchAreas(" ", 10).isEmpty(), "TC-UNIT-ADM-53 bước 2");

        // Bước 3: từ khóa vượt 100 ký tự -> 400
        assertThrows(BadRequestException.class, () -> service.searchAreas("a".repeat(101), 10), "TC-UNIT-ADM-53 bước 3");

        // Bước 4: limit 500 bị chặn về 50, tham số chuẩn hóa được suy từ từ khóa đã trim
        when(areaRepository.searchNonQuarantined("ward", "Ward", "ward", "ward%",
                AdministrativeAreaStatus.ACTIVE, PageRequest.of(0, 50)))
                .thenReturn(List.of());
        assertTrue(service.searchAreas(" Ward ", 500).isEmpty(), "TC-UNIT-ADM-53 bước 4");
        verify(areaRepository).searchNonQuarantined("ward", "Ward", "ward", "ward%",
                AdministrativeAreaStatus.ACTIVE, PageRequest.of(0, 50));
        verifyNoMoreInteractions(areaRepository);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-54: Hành vi: getByCode — điều kiện mã null, mã không tồn tại rồi mã hợp lệ có khoảng trắng → kết quả BadRequest, ResourceNotFound và trả đúng thực thể hiện hành")
    void lookupTrimsCodeAndReturnsCurrentEntityOrNotFound() {
        // Bước 1: mã null -> 400
        assertThrows(BadRequestException.class, () -> service.getByCode(null), "TC-UNIT-ADM-54 bước 1");
        // Bước 2: mã không tồn tại -> 404
        assertThrows(ResourceNotFoundException.class, () -> service.getByCode("missing"), "TC-UNIT-ADM-54 bước 2");

        // Bước 3: mã có khoảng trắng -> trim rồi trả thực thể hiện hành
        var area = AdministrativeArea.builder().areaId(1L).code("01").name("City")
                .areaType(AdministrativeAreaType.CENTRAL_CITY).status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(area));
        assertEquals("City", service.getByCode(" 01 ").getName(), "TC-UNIT-ADM-54 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-55: Hành vi: getProvinces — điều kiện danh sách tỉnh/thành ACTIVE và bản đếm con non-quarantined → kết quả gắn đúng số lượng con đang hoạt động cho từng đơn vị cấp tỉnh")
    void provinceListIncludesActiveNonQuarantinedChildCounts() {
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Thành phố Hà Nội")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByAreaTypeInAndStatusOrderByCodeAsc(any(), any()))
                .thenReturn(List.of(province));
        when(areaRepository.countChildrenByParentCode(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{"01", 3L}));

        var result = service.getProvinces();

        assertEquals(1, result.size(), "TC-UNIT-ADM-55 bước 1");
        assertEquals(3L, result.get(0).getChildrenCount(), "TC-UNIT-ADM-55 bước 2: đếm con ACTIVE non-quarantined");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-56: Hành vi: create — điều kiện mã mới cho tỉnh gốc rồi mã mới cho xã có cha ACTIVE → kết quả chuẩn hóa code/name/normalizedName, trạng thái ACTIVE và chỉ gắn cha khi cha tồn tại cấp tỉnh")
    void createPersistsNormalizedRootAndChildAttachedToActiveProvince() {
        // Bước 1: tạo tỉnh mới -> trim code/name, suy normalizedName, không có cha, ACTIVE
        when(areaRepository.existsByCode("02")).thenReturn(false);
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var created = service.create(new CreateAdministrativeAreaRequest(
                " 02 ", "  Tỉnh Bình Định ", AdministrativeAreaType.PROVINCE, null));
        assertEquals("02", created.getCode(), "TC-UNIT-ADM-56 bước 1");
        assertEquals("Tỉnh Bình Định", created.getName());
        assertEquals("tinh binh dinh", created.getNormalizedName());
        assertNull(created.getParentCode());
        assertEquals(AdministrativeAreaStatus.ACTIVE, created.getStatus());

        // Bước 2: tạo xã mới -> gắn đúng cha là thành phố ACTIVE
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Hà Nội")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.existsByCode("00001")).thenReturn(false);
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        var child = service.create(new CreateAdministrativeAreaRequest(
                "00001", "Xã mới", AdministrativeAreaType.COMMUNE, "01"));
        assertEquals("01", child.getParentCode(), "TC-UNIT-ADM-56 bước 2");
        assertEquals(AdministrativeAreaType.COMMUNE, child.getAreaType());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-57: Hành vi: create bị chặn — điều kiện tỉnh cha không tồn tại hoặc mã đã có → kết quả ResourceNotFound/Conflict và không ghi mới")
    void createRejectsMissingParentAndDuplicateCode() {
        // Bước 1: tỉnh cha không tồn tại -> 404
        when(areaRepository.findByCode("999")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.create(new CreateAdministrativeAreaRequest(
                "99999", "Xã thử nghiệm", AdministrativeAreaType.COMMUNE, "999")), "TC-UNIT-ADM-57 bước 1");

        // Bước 2: mã trùng -> 409
        when(areaRepository.existsByCode("01")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.create(new CreateAdministrativeAreaRequest(
                "01", "Tỉnh trùng", AdministrativeAreaType.PROVINCE, null)), "TC-UNIT-ADM-57 bước 2");

        verify(areaRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-58: Hành vi: update — điều kiện đổi tên đơn vị cấp tỉnh với khoảng trắng → kết quả đổi name/normalizedName nhưng giữ nguyên code và cấu trúc phân cấp")
    void updateChangesNameAndNormalizedNameButKeepsCodeAndHierarchy() {
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Tên cũ")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var updated = service.update("01", new UpdateAdministrativeAreaRequest("  Thành phố Hà Nội  "));

        assertEquals("01", updated.getCode(), "TC-UNIT-ADM-58 bước 1");
        assertEquals("Thành phố Hà Nội", updated.getName());
        assertEquals("thanh pho ha noi", updated.getNormalizedName());
        assertNull(updated.getParentCode());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-59: Hành vi: delete — điều kiện tỉnh còn đơn vị cấp dưới, xã đang có địa điểm liên kết rồi xã tự do → kết quả Conflict ở hai ca đầu và soft-deactivate INACTIVE ở ca cuối, không xóa vật lý")
    void deleteGuardsReferencedAreasAndSoftDeactivatesFreeArea() {
        // Bước 1: tỉnh còn con -> 409
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Hà Nội")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        when(areaRepository.existsByParent_AreaId(1L)).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.delete("01"), "TC-UNIT-ADM-59 bước 1");

        // Bước 2: xã đang được địa điểm tham chiếu -> 409
        AdministrativeArea referenced = AdministrativeArea.builder()
                .areaId(2L).code("00001").name("Xã thử nghiệm")
                .areaType(AdministrativeAreaType.COMMUNE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("00001")).thenReturn(Optional.of(referenced));
        when(placeRepository.existsByAdministrativeArea_AreaId(2L)).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.delete("00001"), "TC-UNIT-ADM-59 bước 2");

        // Bước 3: xã tự do -> chuyển INACTIVE, không xóa vật lý
        AdministrativeArea child = AdministrativeArea.builder()
                .areaId(3L).code("00003").name("Xã cũ")
                .areaType(AdministrativeAreaType.COMMUNE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("00003")).thenReturn(Optional.of(child));
        when(placeRepository.existsByAdministrativeArea_AreaId(3L)).thenReturn(false);
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.delete("00003");
        assertEquals(AdministrativeAreaStatus.INACTIVE, child.getStatus(), "TC-UNIT-ADM-59 bước 3");
        verify(areaRepository).saveAndFlush(child);
        verify(areaRepository, never()).delete(any());
        verify(areaRepository, never()).save(any());
    }
}
