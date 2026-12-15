package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.service.impl.AdminAuditLogServiceImpl;
import Travel_Planner.Travel_Planner.util.DataMaskingUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAuditLogServiceTest {
    private AuditLogRepository repository;
    private AdminAuditLogServiceImpl service;

    @BeforeEach void setUp() {
        repository = mock(AuditLogRepository.class);
        service = new AdminAuditLogServiceImpl(repository, new DataMaskingUtil());
    }

    @ParameterizedTest @CsvSource({"-1,20", "0,0", "0,101"})
    void invalidPaginationNeverQueriesAuditData(int page, int size) {
        assertThrows(BadRequestException.class, () -> service.getAuditLogs(null, null, null,
                null, null, null, null, null, null, page, size));
        verifyNoInteractions(repository);
    }

    @ParameterizedTest @CsvSource({"not-date,2026-01-01", "2026-01-02,2026-01-01", "2026-01-01,invalid"})
    void invalidDateAndReversedRangeAreRejected(String from, String to) {
        assertThrows(BadRequestException.class, () -> service.getAuditLogs(null, null, null,
                null, null, null, null, from, to, 0, 20));
        verifyNoInteractions(repository);
    }

    @Test void dateBoundariesFiltersAndStablePaginationArePreserved() {
        when(repository.searchAuditLogs(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(call -> {
                    assertEquals("needle", call.getArgument(0));
                    assertEquals(2, (Integer) call.getArgument(1));
                    assertNull(call.getArgument(2));
                    assertEquals("target", call.getArgument(5));
                    assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0), call.getArgument(7));
                    assertEquals(LocalDateTime.of(2026, 1, 2, 0, 0).toLocalDate().atTime(LocalTime.MAX), call.getArgument(8));
                    Pageable page = call.getArgument(9);
                    assertEquals(1, page.getPageNumber());
                    assertEquals(10, page.getPageSize());
                    assertEquals(AuditLogRepository.stableAuditSort(), page.getSort());
                    return new PageImpl<>(List.of(AuditLog.builder().logId(9L).build()), page, 11);
                });
        var result = service.getAuditLogs(" needle ", 2, " ", AuditActionType.SETTING_UPDATE,
                AuditTargetType.SYSTEM_SETTING, " target ", null, "2026-01-01", "2026-01-02", 1, 10);
        assertEquals(11, result.getTotalElements());
        assertEquals(9L, result.getContent().get(0).getLogId());
        assertTrue(result.isLast());
    }

    @Test void dateTimesAndOpenRangesAreAcceptedWithoutDateCoercion() {
        when(repository.searchAuditLogs(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(call -> {
                    assertNull(call.getArgument(0));
                    assertNull(call.getArgument(7));
                    assertEquals(LocalDateTime.of(2026, 1, 2, 10, 30), call.getArgument(8));
                    return new PageImpl<AuditLog>(List.of());
                });
        assertTrue(service.getAuditLogs(" ", null, null, null, null, null, null,
                " ", "2026-01-02T10:30:00", 0, 20).getContent().isEmpty());
    }

    @Test void detailMasksSensitiveSnapshotValuesAndPreservesAuditIdentity() {
        var row = AuditLog.builder().logId(9L).actorUsername("admin").targetId("setting")
                .beforeDataJson("{\"password\":\"synthetic-value\",\"settingValue\":\"2\"}")
                .afterDataJson("{\"settingValue\":\"4\"}").build();
        when(repository.findById(9L)).thenReturn(Optional.of(row));
        var result = service.getAuditLogById(9L);
        assertEquals(9L, result.getLogId());
        assertEquals("admin", result.getActorUsername());
        assertFalse(result.getBeforeDataJson().contains("synthetic-value"));
        assertTrue(result.getBeforeDataJson().contains(DataMaskingUtil.MASKED_VALUE));
        assertTrue(result.getAfterDataJson().contains("4"));
        assertThrows(ResourceNotFoundException.class, () -> service.getAuditLogById(404L));
    }

    @Test void malformedAndEmptySnapshotsDoNotLeakRawData() {
        when(repository.findById(9L)).thenReturn(Optional.of(AuditLog.builder().logId(9L)
                .beforeDataJson("malformed-snapshot").afterDataJson(" ").build()));
        var result = service.getAuditLogById(9L);
        assertEquals(DataMaskingUtil.MASKED_VALUE, result.getBeforeDataJson());
        assertNull(result.getAfterDataJson());
    }

    @Test void actionFilterExposesOnlyStrictDurabilityActions() {
        var actions = service.getActionTypes();
        assertTrue(actions.contains("SETTING_UPDATE"));
        assertFalse(actions.contains("TELEMETRY_OPERATIONAL"));
        assertTrue(actions.stream().allMatch(name -> AuditActionType.valueOf(name).isStrict()));
    }
}
