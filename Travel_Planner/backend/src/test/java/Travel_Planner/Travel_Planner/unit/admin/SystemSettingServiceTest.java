package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.request.UpdateSystemSettingRequest;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.SystemSetting;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import Travel_Planner.Travel_Planner.repository.SystemSettingRepository;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.impl.SystemSettingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static Travel_Planner.Travel_Planner.service.impl.SystemSettingServiceImpl.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SystemSettingServiceTest {
    private SystemSettingRepository repository;
    private AuditLogService audit;
    private SystemSettingServiceImpl service;

    @BeforeEach void setUp() {
        repository = mock(SystemSettingRepository.class);
        audit = mock(AuditLogService.class);
        service = new SystemSettingServiceImpl(repository, audit);
    }

    private SystemSetting row(String key, String value) {
        return SystemSetting.builder().settingKey(key).settingValue(value).settingGroup("BUSINESS").build();
    }

    @ParameterizedTest
    @CsvSource({"MEDIA_MAX_IMAGE_SIZE_MB,0", "MEDIA_MAX_IMAGE_SIZE_MB,6", "MEDIA_MAX_IMAGE_SIZE_MB,abc",
            "MODERATION_AUTO_HIDE_THRESHOLD,0", "MODERATION_AUTO_HIDE_THRESHOLD,51", "MODERATION_AUTO_HIDE_THRESHOLD,1.5",
            "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,0.49", "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,1.01",
            "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,NaN", "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,no-number",
            "SYSTEM_MAINTENANCE_MODE,yes", "SYSTEM_MAINTENANCE_MESSAGE,' '"})
    void invalidBusinessValuesNeverPersistOrAudit(String key, String value) {
        var setting = row(key, "original");
        when(repository.findById(key)).thenReturn(Optional.of(setting));
        assertThrows(BadRequestException.class, () -> service.updateSetting(key,
                UpdateSystemSettingRequest.builder().settingValue(value).build(), "admin"));
        assertEquals("original", setting.getSettingValue());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @ParameterizedTest
    @CsvSource({"MEDIA_MAX_IMAGE_SIZE_MB,1", "MEDIA_MAX_IMAGE_SIZE_MB,5", "MODERATION_AUTO_HIDE_THRESHOLD,1",
            "MODERATION_AUTO_HIDE_THRESHOLD,50", "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,0.5",
            "GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD,1.0", "SYSTEM_MAINTENANCE_MESSAGE,Maintenance"})
    void acceptedBoundariesAreNormalizedAndStrictlyAudited(String key, String value) {
        var setting = row(key, "old");
        when(repository.findById(key)).thenReturn(Optional.of(setting));
        when(repository.saveAndFlush(setting)).thenReturn(setting);
        var response = service.updateSetting(" " + key + " ", UpdateSystemSettingRequest.builder()
                .settingValue(" " + value + " ").reason(" approved ").build(), "admin");
        assertEquals(value, response.getSettingValue());
        assertEquals("admin", setting.getUpdatedBy());
        var command = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit).logStrictAction(command.capture());
        assertEquals(AuditActionType.SETTING_UPDATE, command.getValue().getActionType());
        assertEquals(key, command.getValue().getTargetId());
        assertEquals("approved", command.getValue().getReason());
        assertNotNull(command.getValue().getBeforeSnapshot());
        assertNotNull(command.getValue().getAfterSnapshot());
    }

    @Test void maintenanceToggleUpdatesCacheOnlyAfterStrictAuditSucceeds() {
        var setting = row(KEY_MAINTENANCE_MODE, "false");
        when(repository.findById(KEY_MAINTENANCE_MODE)).thenReturn(Optional.of(setting));
        when(repository.saveAndFlush(setting)).thenReturn(setting);
        service.updateSetting(KEY_MAINTENANCE_MODE,
                UpdateSystemSettingRequest.builder().settingValue(" TrUe ").build(), " ");
        assertTrue(service.isMaintenanceModeEnabled());
        assertEquals("ADMIN", setting.getUpdatedBy());
        var command = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit).logStrictAction(command.capture());
        assertEquals(AuditActionType.MAINTENANCE_TOGGLE, command.getValue().getActionType());
        assertFalse(command.getValue().getReason().isBlank());
        verify(repository, times(1)).findById(KEY_MAINTENANCE_MODE);
    }

    @Test void auditFailurePropagatesAndDoesNotReplaceExistingCache() {
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc())
                .thenReturn(List.of(row(KEY_MEDIA_MAX_IMAGE_MB, "2")));
        service.refreshCache();
        var setting = row(KEY_MEDIA_MAX_IMAGE_MB, "2");
        when(repository.findById(KEY_MEDIA_MAX_IMAGE_MB)).thenReturn(Optional.of(setting));
        when(repository.saveAndFlush(setting)).thenReturn(setting);
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class, () -> service.updateSetting(KEY_MEDIA_MAX_IMAGE_MB,
                UpdateSystemSettingRequest.builder().settingValue("4").build(), "admin"));
        assertEquals(2, service.getMaxImageSizeMb());
    }

    @Test void allowlistHidesInfrastructureSettingsAndRefreshClearsStaleCache() {
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of(
                row("PRIVATE_INFRASTRUCTURE_KEY", "not-exposed"), row(KEY_MEDIA_MAX_IMAGE_MB, "4"),
                row(KEY_MAINTENANCE_MODE, null)));
        assertEquals(List.of(KEY_MEDIA_MAX_IMAGE_MB, KEY_MAINTENANCE_MODE),
                service.getSettings().stream().map(s -> s.getSettingKey()).toList());
        service.refreshCache();
        assertEquals(4, service.getMaxImageSizeMb());
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of());
        service.refreshCache();
        assertEquals(2, service.getMaxImageSizeMb());
    }

    @Test void defaultsAndCorruptValuesAreSafeAndClamped() {
        assertFalse(service.isMaintenanceModeEnabled());
        assertFalse(service.getMaintenanceMessage().isBlank());
        assertEquals(2, service.getMaxImageSizeMb());
        assertEquals(5, service.getModerationAutoHideThreshold());
        assertEquals(0.85, service.getGeoConfidenceThreshold());
        when(repository.findById(KEY_MEDIA_MAX_IMAGE_MB)).thenReturn(Optional.of(row(KEY_MEDIA_MAX_IMAGE_MB, "bad")));
        when(repository.findById(KEY_MODERATION_AUTO_HIDE)).thenReturn(Optional.of(row(KEY_MODERATION_AUTO_HIDE, "bad")));
        when(repository.findById(KEY_GEO_CONFIDENCE)).thenReturn(Optional.of(row(KEY_GEO_CONFIDENCE, "bad")));
        assertEquals(2, service.getMaxImageSizeMb());
        assertEquals(5, service.getModerationAutoHideThreshold());
        assertEquals(0.85, service.getGeoConfidenceThreshold());
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of(
                row(KEY_MEDIA_MAX_IMAGE_MB, "100"), row(KEY_MODERATION_AUTO_HIDE, "-1"),
                row(KEY_GEO_CONFIDENCE, "0.1"), row(KEY_MAINTENANCE_MESSAGE, " ")));
        service.refreshCache();
        assertEquals(5, service.getMaxImageSizeMb());
        assertEquals(1, service.getModerationAutoHideThreshold());
        assertEquals(0.5, service.getGeoConfidenceThreshold());
        assertFalse(service.getMaintenanceMessage().isBlank());
    }

    @Test void unknownAndMissingKeysCannotBeUpdated() {
        var request = UpdateSystemSettingRequest.builder().settingValue("true").build();
        assertThrows(BadRequestException.class, () -> service.updateSetting(null, request, "admin"));
        assertThrows(BadRequestException.class, () -> service.updateSetting("PRIVATE_KEY", request, "admin"));
        verifyNoInteractions(repository, audit);
        assertThrows(ResourceNotFoundException.class, () -> service.updateSetting(KEY_MAINTENANCE_MODE, request, "admin"));
    }
}
