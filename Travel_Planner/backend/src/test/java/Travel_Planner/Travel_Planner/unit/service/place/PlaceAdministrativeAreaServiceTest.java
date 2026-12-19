package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.request.BatchResolvePlacesRequest;
import Travel_Planner.Travel_Planner.dto.request.ManualLinkAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.response.AdministrativeAreaSummaryResponse;
import Travel_Planner.Travel_Planner.dto.response.BatchLinkingReportResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceDetailResponse;
import Travel_Planner.Travel_Planner.dto.response.PlaceResolutionResultResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.Place;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaStatus;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaTrustClassification;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.model.enums.ConfidenceClassification;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.resolver.AdministrativeAreaResolver;
import Travel_Planner.Travel_Planner.service.PlaceService;
import Travel_Planner.Travel_Planner.service.impl.PlaceAdministrativeAreaServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** BR-liên kết hành chính — preview, auto-link có bảo vệ, chặn mã cách ly, batch và audit snapshot. */
@ExtendWith(MockitoExtension.class)
class PlaceAdministrativeAreaServiceTest {

    @Mock
    private PlaceRepository placeRepository;

    @Mock
    private AdministrativeAreaRepository areaRepository;

    @Mock
    private AdministrativeAreaResolver resolver;

    @Mock
    private PlaceService placeService;

    private PlaceAdministrativeAreaServiceImpl linkingService;

    private Place samplePlace;
    private AdministrativeArea hoanKiemWard;

    @BeforeEach
    void setUp() {
        linkingService = new PlaceAdministrativeAreaServiceImpl(
                placeRepository,
                areaRepository,
                resolver,
                placeService);

        samplePlace = Place.builder()
                .placeId(1L)
                .name("Hồ Hoàn Kiếm")
                .address("Hoàn Kiếm, Hà Nội")
                .latitude(new BigDecimal("21.0285110"))
                .longitude(new BigDecimal("105.8544441"))
                .build();

        hoanKiemWard = AdministrativeArea.builder()
                .areaId(70L)
                .code("00070")
                .name("Phường Hoàn Kiếm")
                .areaType(AdministrativeAreaType.WARD)
                .status(AdministrativeAreaStatus.ACTIVE)
                .trustClassification(AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED)
                .build();
    }

    @Test
    @DisplayName("TC-UNIT-PL-24: previewResolution — place tồn tại: trả đúng output resolver cho xem trước → không ghi xuống database")
    void previewResolutionReturnsResolverOutputWithoutSaving() {
        when(placeRepository.findById(1L)).thenReturn(Optional.of(samplePlace));

        PlaceResolutionResultResponse expectedRes = PlaceResolutionResultResponse.builder()
                .placeId(1L)
                .confidence(ConfidenceClassification.HIGH_CONFIDENCE)
                .eligibleForAutoLink(true)
                .build();

        when(resolver.resolve(samplePlace)).thenReturn(expectedRes);

        // Bước 1: preview giữ nguyên output của resolver
        PlaceResolutionResultResponse actual = linkingService.previewResolution(1L);
        assertEquals(ConfidenceClassification.HIGH_CONFIDENCE, actual.getConfidence(), "TC-UNIT-PL-24 bước 1");

        // Bước 2: preview là thao tác chỉ đọc
        verify(placeRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-PL-25: resolveAndLink — tự liên kết: đủ điều kiện thì ghi một lần; đã link thì bảo vệ không ghi; mã cách ly thì loại kết quả, không ghi")
    void resolveAndLinkPersistsProtectsAndBlocksQuarantined() {
        // Bước 1: resolver trả khu vực VERIFIED_AND_TRUSTED eligible -> ghi link
        when(placeRepository.findById(1L)).thenReturn(Optional.of(samplePlace));
        AdministrativeAreaSummaryResponse summary = AdministrativeAreaSummaryResponse.builder()
                .areaId(70L)
                .code("00070")
                .name("Phường Hoàn Kiếm")
                .trustClassification(AdministrativeAreaTrustClassification.VERIFIED_AND_TRUSTED)
                .build();
        PlaceResolutionResultResponse res = PlaceResolutionResultResponse.builder()
                .placeId(1L)
                .confidence(ConfidenceClassification.HIGH_CONFIDENCE)
                .eligibleForAutoLink(true)
                .resolvedArea(summary)
                .build();
        when(resolver.resolve(samplePlace)).thenReturn(res);
        when(areaRepository.findById(70L)).thenReturn(Optional.of(hoanKiemWard));
        when(placeRepository.save(any(Place.class))).thenReturn(samplePlace);

        PlaceResolutionResultResponse linked = linkingService.resolveAndLink(1L, false);
        assertTrue(linked.isCurrentlyLinked(), "TC-UNIT-PL-25 bước 1: link hợp lệ phải được ghi");
        assertNotNull(samplePlace.getAdministrativeArea());
        assertEquals("00070", samplePlace.getAdministrativeArea().getCode());
        verify(placeRepository, times(1)).save(samplePlace);

        // Bước 2: place đã có liên kết hợp lệ + overwriteExisting=false -> giữ nguyên, không ghi
        clearInvocations(placeRepository);
        samplePlace.setAdministrativeArea(hoanKiemWard);
        PlaceResolutionResultResponse protectedRes = PlaceResolutionResultResponse.builder()
                .placeId(1L)
                .confidence(ConfidenceClassification.HIGH_CONFIDENCE)
                .eligibleForAutoLink(true)
                .build();
        when(resolver.resolve(samplePlace)).thenReturn(protectedRes);

        PlaceResolutionResultResponse kept = linkingService.resolveAndLink(1L, false);
        assertFalse(kept.isEligibleForAutoLink(), "TC-UNIT-PL-25 bước 2: link hiện hữu phải được bảo vệ");
        assertTrue(kept.getExplanation().contains("đã được liên kết"));
        verify(placeRepository, never()).save(any());

        // Bước 3: resolver trả mã Bắc Ninh đang cách ly -> loại kết quả dù resolver nhầm eligible=true
        clearInvocations(placeRepository);
        samplePlace.setAdministrativeArea(null);
        AdministrativeAreaSummaryResponse quarantinedSummary = AdministrativeAreaSummaryResponse.builder()
                .areaId(7294L)
                .code("07294")
                .name("Phường Bố Hạ")
                .trustClassification(AdministrativeAreaTrustClassification.UNVERIFIED_AND_QUARANTINED)
                .build();
        PlaceResolutionResultResponse quarantinedRes = PlaceResolutionResultResponse.builder()
                .placeId(1L)
                .confidence(ConfidenceClassification.UNVERIFIED)
                .eligibleForAutoLink(true)
                .resolvedArea(quarantinedSummary)
                .build();
        when(resolver.resolve(samplePlace)).thenReturn(quarantinedRes);

        PlaceResolutionResultResponse blocked = linkingService.resolveAndLink(1L, false);
        assertFalse(blocked.isEligibleForAutoLink(), "TC-UNIT-PL-25 bước 3: mã cách ly không bao giờ được link");
        assertNull(blocked.getResolvedArea());
        assertEquals(ConfidenceClassification.UNVERIFIED, blocked.getConfidence());
        assertNull(samplePlace.getAdministrativeArea());
        verify(placeRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-PL-26: linkManually — admin gán mã thủ công: cả 12 mã cách ly Bắc Ninh bị 400 và không ghi; mã đã xác thực thì link thành công")
    void linkManuallyBlocksQuarantinedCodesAndLinksVerifiedCode() {
        when(placeRepository.findById(1L)).thenReturn(Optional.of(samplePlace));

        // Bước 1: 12 mã cách ly đều bị chặn 400 trước mọi ghi
        List<String> quarantinedCodes = List.of(
                "07294", "07375", "07399", "07444", "07840", "09193",
                "09292", "09313", "09319", "09454", "09475", "09496");

        for (String qCode : quarantinedCodes) {
            AdministrativeArea quarantinedArea = AdministrativeArea.builder()
                    .areaId(Long.parseLong(qCode))
                    .code(qCode)
                    .name("Phường Cách Ly " + qCode)
                    .areaType(AdministrativeAreaType.WARD)
                    .status(AdministrativeAreaStatus.ACTIVE)
                    .trustClassification(AdministrativeAreaTrustClassification.UNVERIFIED_AND_QUARANTINED)
                    .build();
            when(areaRepository.findByCodeWithParent(qCode)).thenReturn(Optional.of(quarantinedArea));

            ManualLinkAdministrativeAreaRequest req = ManualLinkAdministrativeAreaRequest.builder()
                    .administrativeAreaCode(qCode)
                    .reason("Manual test link")
                    .build();

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> linkingService.linkManually(1L, req),
                    "TC-UNIT-PL-26 bước 1: mã cách ly " + qCode + " phải bị chặn");
            assertTrue(ex.getMessage().contains("cách ly pháp lý"));
        }
        verify(placeRepository, never()).save(any());

        // Bước 2: mã đã xác thực -> link và ghi một lần
        when(areaRepository.findByCodeWithParent("00070")).thenReturn(Optional.of(hoanKiemWard));
        when(placeRepository.save(any(Place.class))).thenReturn(samplePlace);
        when(placeService.getAdminPlaceById(1L)).thenReturn(PlaceDetailResponse.builder().placeId(1L).build());

        PlaceDetailResponse resp = linkingService.linkManually(1L, ManualLinkAdministrativeAreaRequest.builder()
                .administrativeAreaCode("00070")
                .reason("Admin manual verification")
                .build());

        assertNotNull(resp, "TC-UNIT-PL-26 bước 2");
        assertEquals(hoanKiemWard, samplePlace.getAdministrativeArea());
        verify(placeRepository, times(1)).save(samplePlace);
    }

    @Test
    @DisplayName("TC-UNIT-PL-27: unlink — place đang liên kết: gỡ administrativeArea → persist place và trả chi tiết")
    void unlinkRemovesAdministrativeAreaAndPersistsPlace() {
        samplePlace.setAdministrativeArea(hoanKiemWard);
        when(placeRepository.findById(1L)).thenReturn(Optional.of(samplePlace));
        when(placeRepository.save(any(Place.class))).thenReturn(samplePlace);
        when(placeService.getAdminPlaceById(1L)).thenReturn(PlaceDetailResponse.builder().placeId(1L).build());

        // Bước 1: gỡ link thành công
        PlaceDetailResponse resp = linkingService.unlink(1L);
        assertNotNull(resp, "TC-UNIT-PL-27 bước 1");
        assertNull(samplePlace.getAdministrativeArea(), "Place phải không còn liên kết khu vực hành chính");

        // Bước 2: thay đổi được persist đúng một lần
        verify(placeRepository, times(1)).save(samplePlace);
    }

    @Test
    @DisplayName("TC-UNIT-PL-28: batchResolveAndLink — dryRun và khối lớn: quá 500 id bị 400 trước khi đọc; dryRun phân loại đủ mọi outcome và không ghi")
    void batchRejectsOversizedInputAndDryRunClassifiesEveryOutcome() {
        // Bước 1: đầu vào quá cỡ bị chặn trước khi chạm repository/resolver
        assertThrows(BadRequestException.class, () -> linkingService.batchResolveAndLink(
                        BatchResolvePlacesRequest.builder().placeIds(java.util.Collections.nCopies(501, 1L)).build()),
                "TC-UNIT-PL-28 bước 1: quá 500 id phải bị 400");
        verifyNoInteractions(placeRepository, resolver);

        // Bước 2: dryRun toàn bộ place — báo cáo đếm đúng và không ghi
        when(placeRepository.findAll()).thenReturn(List.of(samplePlace));
        PlaceResolutionResultResponse previewRes = PlaceResolutionResultResponse.builder()
                .placeId(1L)
                .confidence(ConfidenceClassification.HIGH_CONFIDENCE)
                .eligibleForAutoLink(true)
                .build();
        when(resolver.resolve(samplePlace)).thenReturn(previewRes);

        BatchLinkingReportResponse report = linkingService.batchResolveAndLink(
                BatchResolvePlacesRequest.builder().dryRun(true).build());

        assertNotNull(report, "TC-UNIT-PL-28 bước 2");
        assertEquals(1, report.getTotalPlacesExamined());
        assertEquals(1, report.getLinkedCount());
        assertTrue(report.isDryRun());
        verify(placeRepository, never()).save(any());

        // Bước 3: sáu place với đủ mọi outcome, một place lỗi provider vẫn được phân loại và batch tiếp tục
        List<Place> places = java.util.stream.LongStream.rangeClosed(1, 6)
                .mapToObj(id -> Place.builder().placeId(id).name("Place " + id).build()).toList();
        when(placeRepository.findAllById(List.of(1L, 2L, 3L, 4L, 5L, 6L))).thenReturn(places);
        when(resolver.resolve(any())).thenAnswer(call -> {
            Place place = call.getArgument(0);
            if (place.getPlaceId() == 6L) throw new IllegalStateException("bad provider response");
            ConfidenceClassification confidence = switch (place.getPlaceId().intValue()) {
                case 1 -> ConfidenceClassification.HIGH_CONFIDENCE;
                case 2 -> ConfidenceClassification.UNVERIFIED;
                case 3 -> ConfidenceClassification.AMBIGUOUS;
                case 4 -> ConfidenceClassification.NO_MATCH;
                default -> ConfidenceClassification.LOW_CONFIDENCE;
            };
            return PlaceResolutionResultResponse.builder().placeId(place.getPlaceId())
                    .confidence(confidence).eligibleForAutoLink(place.getPlaceId() == 1L).build();
        });

        var mixed = linkingService.batchResolveAndLink(BatchResolvePlacesRequest.builder()
                .placeIds(List.of(1L, 2L, 3L, 4L, 5L, 6L)).dryRun(true).build());

        assertEquals(6, mixed.getTotalPlacesExamined(), "TC-UNIT-PL-28 bước 3");
        assertEquals(1, mixed.getLinkedCount());
        assertEquals(1, mixed.getQuarantinedCount());
        assertEquals(1, mixed.getAmbiguousCount());
        assertEquals(2, mixed.getNoMatchCount());
        assertEquals(1, mixed.getSkippedCount());
        assertTrue(mixed.getResults().getLast().getWarnings().contains("bad provider response"),
                "Lỗi từng phần phải được ghi nhận là warning và không chặn batch");
        verify(placeRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-PL-29: getCoverageStats — số liệu phủ: tỷ lệ làm tròn hai chữ số; place đã link nhiều hơn tổng vẫn trả unlinked = 0, không âm")
    void coverageStatisticsRoundAndNeverReturnNegativeUnlinkedCounts() {
        when(placeRepository.count()).thenReturn(3L, 0L, 1L);
        when(placeRepository.countByAdministrativeAreaIsNotNull()).thenReturn(1L, 0L, 2L);

        // Bước 1: 1/3 place đã link -> 33.33%, còn 2 place chưa link
        var statistics = linkingService.getCoverageStats();
        assertEquals(33.33, statistics.getCoveragePercentage(), "TC-UNIT-PL-29 bước 1");
        assertEquals(2, statistics.getUnlinkedPlaces());

        // Bước 2: chưa có place nào -> 0%
        assertEquals(0.0, linkingService.getCoverageStats().getCoveragePercentage(), "TC-UNIT-PL-29 bước 2");

        // Bước 3: số đã link lớn hơn tổng (dữ liệu lệch) -> không được trả unlinked âm
        assertEquals(0, linkingService.getCoverageStats().getUnlinkedPlaces(),
                "TC-UNIT-PL-29 bước 3: unlinked phải được kẹp về 0");
    }

    @Test
    @DisplayName("TC-UNIT-PL-30: Audit snapshot — link và unlink thủ công: ghi logStrictAction hai lần với before/after đúng trạng thái, unlink xóa link thật")
    void manualLinkAndUnlinkKeepStrictAuditSnapshots() {
        var audit = mock(Travel_Planner.Travel_Planner.service.AuditLogService.class);
        var service = new PlaceAdministrativeAreaServiceImpl(placeRepository, areaRepository, resolver, placeService, audit);
        when(placeRepository.findById(1L)).thenReturn(Optional.of(samplePlace));
        when(areaRepository.findByCodeWithParent("00070")).thenReturn(Optional.of(hoanKiemWard));

        // Bước 1+2: link thủ công rồi unlink
        service.linkManually(1L, ManualLinkAdministrativeAreaRequest.builder()
                .administrativeAreaCode("00070").reason("Confirmed manually").build());
        service.unlink(1L);

        // Bước 3: hai audit command, before/after phản ánh đúng trạng thái trước và sau link
        var capture = org.mockito.ArgumentCaptor.forClass(Travel_Planner.Travel_Planner.dto.audit.AuditCommand.class);
        verify(audit, times(2)).logStrictAction(capture.capture());
        assertNull(capture.getAllValues().getFirst().getBeforeSnapshot(), "TC-UNIT-PL-30 bước 3: chưa link thì before trống");
        assertEquals("00070", ((java.util.Map<?, ?>) capture.getAllValues().getFirst().getAfterSnapshot())
                .get("administrativeAreaCode"), "Sau link phải mang mã khu vực");
        assertEquals("00070", ((java.util.Map<?, ?>) capture.getAllValues().getLast().getBeforeSnapshot())
                .get("administrativeAreaCode"), "Trước unlink phải còn mã khu vực");
        assertNull(samplePlace.getAdministrativeArea(), "Unlink phải gỡ liên kết thực tế");
    }
}
