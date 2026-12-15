package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.dto.request.CreateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaStatus;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.impl.AdministrativeAreaServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministrativeAreaManagementServiceTest {
    @Test
    void childrenRequireExistingParentAndReadOnlyActiveNonQuarantinedChildren() {
        assertThrows(Travel_Planner.Travel_Planner.exception.BadRequestException.class, () -> service.getChildren(" "));
        assertThrows(ResourceNotFoundException.class, () -> service.getChildren("missing"));
        when(areaRepository.existsByCode("01")).thenReturn(true);
        var child = AdministrativeArea.builder().areaId(70L).code("00070").name("Ward")
                .areaType(AdministrativeAreaType.WARD).status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findNonQuarantinedChildrenByParentCode("01", AdministrativeAreaStatus.ACTIVE)).thenReturn(List.of(child));
        assertEquals("00070", service.getChildren(" 01 ").getFirst().getCode());
        verify(areaRepository).findNonQuarantinedChildrenByParentCode("01", AdministrativeAreaStatus.ACTIVE);
    }

    @Test
    void searchNormalizesKeywordCapsLimitAndRejectsOversizedInput() {
        assertTrue(service.searchAreas(null, 10).isEmpty());
        assertTrue(service.searchAreas(" ", 10).isEmpty());
        assertThrows(Travel_Planner.Travel_Planner.exception.BadRequestException.class,
                () -> service.searchAreas("a".repeat(101), 10));
        when(areaRepository.searchNonQuarantined("ward", "Ward", "ward", "ward%",
                AdministrativeAreaStatus.ACTIVE, org.springframework.data.domain.PageRequest.of(0, 50)))
                .thenReturn(List.of());
        assertTrue(service.searchAreas(" Ward ", 500).isEmpty());
        verify(areaRepository).searchNonQuarantined("ward", "Ward", "ward", "ward%",
                AdministrativeAreaStatus.ACTIVE, org.springframework.data.domain.PageRequest.of(0, 50));
    }

    @Test
    void lookupTrimsCodeAndReturnsCurrentEntityOrNotFound() {
        assertThrows(Travel_Planner.Travel_Planner.exception.BadRequestException.class, () -> service.getByCode(null));
        assertThrows(ResourceNotFoundException.class, () -> service.getByCode("missing"));
        var area = AdministrativeArea.builder().areaId(1L).code("01").name("City")
                .areaType(AdministrativeAreaType.CENTRAL_CITY).status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(area));
        assertEquals("City", service.getByCode(" 01 ").getName());
    }

    @Mock AdministrativeAreaRepository areaRepository;
    @Mock PlaceRepository placeRepository;

    private AdministrativeAreaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AdministrativeAreaServiceImpl(areaRepository, placeRepository);
    }

    @Test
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

        assertEquals(1, result.size());
        assertEquals(3L, result.get(0).getChildrenCount());
    }

    @Test
    void createProvincePersistsNormalizedActiveRootArea() {
        when(areaRepository.existsByCode("02")).thenReturn(false);
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = service.create(new CreateAdministrativeAreaRequest(
                " 02 ", "  Tỉnh Bình Định ", AdministrativeAreaType.PROVINCE, null));

        assertEquals("02", created.getCode());
        assertEquals("Tỉnh Bình Định", created.getName());
        assertEquals("tinh binh dinh", created.getNormalizedName());
        assertNull(created.getParentCode());
        assertEquals(AdministrativeAreaStatus.ACTIVE, created.getStatus());
    }

    @Test
    void createChildAttachesOnlyToExistingActiveProvince() {
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Hà Nội")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.existsByCode("00001")).thenReturn(false);
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = service.create(new CreateAdministrativeAreaRequest(
                "00001", "Xã mới", AdministrativeAreaType.COMMUNE, "01"));

        assertEquals("01", created.getParentCode());
        assertEquals(AdministrativeAreaType.COMMUNE, created.getAreaType());
    }

    @Test
    void createChildRejectsMissingOrInvalidProvinceParent() {
        when(areaRepository.findByCode("999")).thenReturn(Optional.empty());
        var request = new CreateAdministrativeAreaRequest(
                "99999", "Xã thử nghiệm", AdministrativeAreaType.COMMUNE, "999");

        assertThrows(ResourceNotFoundException.class, () -> service.create(request));
        verify(areaRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateCode() {
        when(areaRepository.existsByCode("01")).thenReturn(true);
        var request = new CreateAdministrativeAreaRequest(
                "01", "Tỉnh trùng", AdministrativeAreaType.PROVINCE, null);

        assertThrows(ConflictException.class, () -> service.create(request));
        verify(areaRepository, never()).save(any());
    }

    @Test
    void updateChangesNameAndNormalizedNameButKeepsCodeAndHierarchy() {
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Tên cũ")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var updated = service.update("01", new UpdateAdministrativeAreaRequest("  Thành phố Hà Nội  "));

        assertEquals("01", updated.getCode());
        assertEquals("Thành phố Hà Nội", updated.getName());
        assertEquals("thanh pho ha noi", updated.getNormalizedName());
        assertNull(updated.getParentCode());
    }

    @Test
    void deleteRefusesProvinceWithChildren() {
        AdministrativeArea province = AdministrativeArea.builder()
                .areaId(1L).code("01").name("Hà Nội")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("01")).thenReturn(Optional.of(province));
        when(areaRepository.existsByParent_AreaId(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete("01"));
        verify(areaRepository, never()).save(any());
    }

    @Test
    void deleteSoftDeactivatesUnreferencedAreaWithoutHardDeleting() {
        AdministrativeArea child = AdministrativeArea.builder()
                .areaId(3L).code("00003").name("Xã cũ")
                .areaType(AdministrativeAreaType.COMMUNE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("00003")).thenReturn(Optional.of(child));
        when(placeRepository.existsByAdministrativeArea_AreaId(3L)).thenReturn(false);
        when(areaRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.delete("00003");

        assertEquals(AdministrativeAreaStatus.INACTIVE, child.getStatus());
        verify(areaRepository).saveAndFlush(child);
        verify(areaRepository, never()).delete(any());
    }

    @Test
    void deleteRefusesAreaReferencedByPlaces() {
        AdministrativeArea child = AdministrativeArea.builder()
                .areaId(2L).code("00001").name("Xã thử nghiệm")
                .areaType(AdministrativeAreaType.COMMUNE)
                .status(AdministrativeAreaStatus.ACTIVE).build();
        when(areaRepository.findByCode("00001")).thenReturn(Optional.of(child));
        when(placeRepository.existsByAdministrativeArea_AreaId(2L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete("00001"));
        verify(areaRepository, never()).save(any());
    }
}
