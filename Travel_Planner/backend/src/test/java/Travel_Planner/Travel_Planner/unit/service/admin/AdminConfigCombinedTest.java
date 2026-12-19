package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.audit.UserAuditSnapshot;
import Travel_Planner.Travel_Planner.dto.request.UpdateSystemSettingRequest;
import Travel_Planner.Travel_Planner.exception.AuditTrailPersistenceException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.SystemSetting;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.repository.SystemSettingRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.ClientIpResolver;
import Travel_Planner.Travel_Planner.security.CustomUserDetails;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.impl.AuditLogServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.SystemSettingServiceImpl;
import Travel_Planner.Travel_Planner.util.AuditContextResolver;
import Travel_Planner.Travel_Planner.util.DataMaskingUtil;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import static Travel_Planner.Travel_Planner.service.impl.SystemSettingServiceImpl.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogServiceTest {

    private AuditLogRepository auditLogRepository;
    private UserRepository userRepository;
    private DataMaskingUtil dataMaskingUtil;
    private AuditContextResolver auditContextResolver;
    private AuditLogServiceImpl auditLogService;

    @BeforeEach
    void setUp() {
        auditLogRepository = mock(AuditLogRepository.class);
        userRepository = mock(UserRepository.class);
        dataMaskingUtil = new DataMaskingUtil();
        ClientIpResolver clientIpResolver = new ClientIpResolver("127.0.0.1");
        auditContextResolver = new AuditContextResolver(userRepository, clientIpResolver);
        auditLogService = new AuditLogServiceImpl(auditLogRepository, dataMaskingUtil, auditContextResolver);

        when(auditLogRepository.saveAndFlush(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    private void authenticateAdmin(Integer userId, String username) {
        CustomUserDetails principal = new CustomUserDetails(
                userId, username, "masked", username + "@test.com",
                1, true, true, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-60: Hành vi: logStrictAction thành công — điều kiện admin đã xác thực kèm request có User-Agent và X-Request-Id → kết quả lưu đủ actor, action, target, IP, tương quan và snapshot đã che mật khẩu")
    void logStrictAction_success_capturesAuthoritativeFields() {
        authenticateAdmin(101, "admin_root");

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.10");
        request.addHeader("User-Agent", "Mozilla/5.0 AdminWeb");
        request.addHeader("X-Request-Id", "req-audit-12345678");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        User beforeUser = User.builder().userId(202).username("u202").email("victim@example.com")
                .password("bcryptHash").role(Role.USER).status(UserStatus.ACTIVE).build();
        User afterUser = User.builder().userId(202).username("u202").email("victim@example.com")
                .password("bcryptHash").role(Role.USER).status(UserStatus.BANNED).build();

        AuditCommand command = AuditCommand.builder()
                .actionType(AuditActionType.USER_BAN)
                .targetType(AuditTargetType.USER)
                .targetId("202")
                .reason("Spam violation")
                .beforeSnapshot(UserAuditSnapshot.from(beforeUser))
                .afterSnapshot(UserAuditSnapshot.from(afterUser))
                .build();

        AuditLog saved = auditLogService.logStrictAction(command);

        // Bước 1: các trường định danh lấy từ SecurityContext và request, không từ payload client
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).saveAndFlush(captor.capture());
        AuditLog persisted = captor.getValue();
        assertEquals(101, persisted.getActorId(), "TC-UNIT-ADM-60 bước 1");
        assertEquals("admin_root", persisted.getActorUsername());
        assertEquals(AuditActionType.USER_BAN, persisted.getActionType());
        assertEquals(AuditTargetType.USER, persisted.getTargetType());
        assertEquals("202", persisted.getTargetId());
        assertEquals("Spam violation", persisted.getReason());
        assertEquals(AuditResultStatus.SUCCESS, persisted.getResultStatus());
        assertEquals("198.51.100.10", persisted.getIpAddress());
        assertEquals("Mozilla/5.0 AdminWeb", persisted.getUserAgent());
        assertEquals("req-audit-12345678", persisted.getCorrelationId());
        assertNotNull(persisted.getCreatedAt());

        // Bước 2: snapshot được che, email một phần vẫn hữu ích cho điều tra
        assertFalse(persisted.getBeforeDataJson().contains("bcryptHash"), "TC-UNIT-ADM-60 bước 2");
        assertTrue(persisted.getBeforeDataJson().contains("v***@example.com"));
        assertSame(persisted, saved);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-61: Hành vi: nguồn danh tính audit — điều kiện client gửi header giả mạo actor, expectedActorUsername lệch, chưa xác thực hoặc anonymous → kết quả chỉ dùng SecurityContext, từ chối lệnh lệch actor và chặn ghi trước khi persist")
    void logStrictAction_identitySpoofingAndAnonymousCallersAreRejected() {
        authenticateAdmin(101, "real_admin");

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.55");
        // Untrusted client sends spoofed actor and proxy headers
        request.addHeader("X-Actor-Id", "9999");
        request.addHeader("X-Actor-Username", "super_fake_admin");
        request.addHeader("X-User-Id", "1");
        request.addHeader("X-Forwarded-For", "10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        // Bước 1: header giả mạo bị bỏ qua, actor và IP lấy từ phiên thật
        AuditCommand commandWithRealContext = AuditCommand.builder()
                .actionType(AuditActionType.SETTING_UPDATE)
                .targetType(AuditTargetType.SYSTEM_SETTING)
                .targetId("MAX_POST_LIMIT")
                .reason("Update setting")
                .build();
        AuditLog logged = auditLogService.logStrictAction(commandWithRealContext);
        assertEquals(101, logged.getActorId(), "TC-UNIT-ADM-61 bước 1");
        assertEquals("real_admin", logged.getActorUsername());
        assertEquals("203.0.113.55", logged.getIpAddress());

        // Bước 2: expectedActorUsername không khớp principal thật -> Forbidden, không ghi thêm
        AuditCommand mismatchActorCmd = AuditCommand.builder()
                .actionType(AuditActionType.SETTING_UPDATE)
                .targetType(AuditTargetType.SYSTEM_SETTING)
                .targetId("MAX_POST_LIMIT")
                .expectedActorUsername("super_fake_admin")
                .build();
        assertThrows(ForbiddenException.class, () -> auditLogService.logStrictAction(mismatchActorCmd),
                "TC-UNIT-ADM-61 bước 2");

        // Bước 3+4: chưa xác thực và anonymous -> Unauthorized, vẫn chỉ một bản ghi ở bước 1
        AuditCommand cmd = AuditCommand.builder()
                .actionType(AuditActionType.ITINERARY_MODERATE)
                .targetType(AuditTargetType.ITINERARY)
                .targetId("55")
                .build();
        SecurityContextHolder.clearContext();
        assertThrows(UnauthorizedException.class, () -> auditLogService.logStrictAction(cmd), "TC-UNIT-ADM-61 bước 3");

        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser",
                        List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        assertThrows(UnauthorizedException.class, () -> auditLogService.logStrictAction(cmd), "TC-UNIT-ADM-61 bước 4");

        verify(auditLogRepository, times(1)).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-62: Hành vi: logStrictAction fail-closed — điều kiện kho audit lỗi hạ tầng hoặc đang trong giao dịch readOnly → kết quả AuditTrailPersistenceException với thông điệp an toàn và không có quyền ghi trong giao dịch chỉ đọc")
    void logStrictAction_infrastructureFailureAndReadOnlyTransactionFailClosed() {
        authenticateAdmin(101, "admin_root");

        // Bước 1: lỗi persistence -> thông điệp cố định, không rò rỉ mật khẩu lẫn chi tiết DB
        when(auditLogRepository.saveAndFlush(any(AuditLog.class)))
                .thenThrow(new DataAccessResourceFailureException("Simulated DB down: secret_db_password_leak"));
        AuditCommand cmd = AuditCommand.builder()
                .actionType(AuditActionType.USER_ROLE_CHANGE)
                .targetType(AuditTargetType.USER)
                .targetId("300")
                .afterSnapshot(Map.of("role", "ADMIN", "password", "TopSecret123!"))
                .build();
        AuditTrailPersistenceException ex = assertThrows(AuditTrailPersistenceException.class,
                () -> auditLogService.logStrictAction(cmd), "TC-UNIT-ADM-62 bước 1");
        assertEquals(AuditTrailPersistenceException.DEFAULT_SAFE_MESSAGE, ex.getMessage());
        assertFalse(ex.getMessage().contains("TopSecret123!"));
        assertFalse(ex.getMessage().contains("secret_db_password_leak"));

        // Bước 2: giao dịch chỉ đọc -> chặn ngay từ cửa, không cố ghi
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        AuditCommand readOnlyCmd = AuditCommand.builder()
                .actionType(AuditActionType.ITINERARY_PRIVATE_INSPECT)
                .targetType(AuditTargetType.ITINERARY)
                .targetId("88")
                .reason("Investigating report #99")
                .build();
        assertThrows(AuditTrailPersistenceException.class, () -> auditLogService.logStrictAction(readOnlyCmd),
                "TC-UNIT-ADM-62 bước 2");
        verify(auditLogRepository, times(1)).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-63: Hành vi: telemetry best-effort — điều kiện action mang chính sách STRICT hoặc collector telemetry ngoại tuyến → kết quả từ chối hạ cấp và nuốt lỗi emitter mà không ghi bảng audit_logs")
    void recordBestEffortTelemetry_rejectsStrictActionAndSwallowsSinkFailure() {
        // Bước 1: không được hạ cấp action nghiêm ngặt xuống telemetry
        AuditCommand strictCmd = AuditCommand.builder()
                .actionType(AuditActionType.USER_BAN)
                .targetType(AuditTargetType.USER)
                .targetId("10")
                .build();
        assertThrows(IllegalArgumentException.class, () -> auditLogService.recordBestEffortTelemetry(strictCmd),
                "TC-UNIT-ADM-63 bước 1");

        // Bước 2: collector lỗi -> nghiệp vụ không bị ảnh hưởng, audit_logs không có bản ghi mới
        AtomicBoolean emitterInvoked = new AtomicBoolean(false);
        auditLogService.setTelemetryEmitter((actor, action, targetType, targetId, payload, corrId) -> {
            emitterInvoked.set(true);
            throw new RuntimeException("Telemetry collector offline");
        });
        AuditCommand telemetryCmd = AuditCommand.builder()
                .actionType(AuditActionType.TELEMETRY_OPERATIONAL)
                .targetType(AuditTargetType.SYSTEM)
                .targetId("health_probe")
                .afterSnapshot(Map.of("latencyMs", 42, "apiKey", "hidden_key"))
                .build();
        assertDoesNotThrow(() -> auditLogService.recordBestEffortTelemetry(telemetryCmd), "TC-UNIT-ADM-63 bước 2");
        assertTrue(emitterInvoked.get());

        verify(auditLogRepository, never()).saveAndFlush(any());
        verify(auditLogRepository, never()).save(any());
    }
}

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

    @Test
    @DisplayName("TC-UNIT-ADM-64: Hành vi: updateSetting với giá trị nghiệp vụ sai — điều kiện ngoài ngưỡng, sai kiểu số hoặc boolean không hợp lệ → kết quả BadRequest, giữ nguyên giá trị cũ và không lưu, không audit")
    void invalidBusinessValuesNeverPersistOrAudit() {
        String[][] invalid = {
                {"MEDIA_MAX_IMAGE_SIZE_MB", "0"}, {"MEDIA_MAX_IMAGE_SIZE_MB", "6"}, {"MEDIA_MAX_IMAGE_SIZE_MB", "abc"},
                {"MODERATION_AUTO_HIDE_THRESHOLD", "0"}, {"MODERATION_AUTO_HIDE_THRESHOLD", "51"},
                {"MODERATION_AUTO_HIDE_THRESHOLD", "1.5"},
                {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "0.49"}, {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "1.01"},
                {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "NaN"}, {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "no-number"},
                {"SYSTEM_MAINTENANCE_MODE", "yes"}, {"SYSTEM_MAINTENANCE_MESSAGE", " "}};

        for (int i = 0; i < invalid.length; i++) {
            String key = invalid[i][0];
            String value = invalid[i][1];
            var setting = row(key, "original");
            when(repository.findById(key)).thenReturn(Optional.of(setting));

            assertThrows(BadRequestException.class, () -> service.updateSetting(key,
                    UpdateSystemSettingRequest.builder().settingValue(value).build(), "admin"),
                    "TC-UNIT-ADM-64 bước " + (i + 1) + ": " + key + "=" + value);
            assertEquals("original", setting.getSettingValue());
        }

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-65: Hành vi: updateSetting với biên hợp lệ — điều kiện key/value có khoảng trắng thừa và lý do được cung cấp → kết quả chuẩn hóa giá trị, ghi updatedBy và audit SETTING_UPDATE kèm snapshot hai bên")
    void acceptedBoundariesAreNormalizedAndStrictlyAudited() {
        String[][] accepted = {
                {"MEDIA_MAX_IMAGE_SIZE_MB", "1"}, {"MEDIA_MAX_IMAGE_SIZE_MB", "5"},
                {"MODERATION_AUTO_HIDE_THRESHOLD", "1"}, {"MODERATION_AUTO_HIDE_THRESHOLD", "50"},
                {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "0.5"}, {"GEO_AUTO_RESOLVE_CONFIDENCE_THRESHOLD", "1.0"},
                {"SYSTEM_MAINTENANCE_MESSAGE", "Maintenance"}};
        var command = ArgumentCaptor.forClass(AuditCommand.class);

        for (int i = 0; i < accepted.length; i++) {
            String key = accepted[i][0];
            String value = accepted[i][1];
            clearInvocations(audit);
            var setting = row(key, "old");
            when(repository.findById(key)).thenReturn(Optional.of(setting));
            when(repository.saveAndFlush(setting)).thenReturn(setting);

            var response = service.updateSetting(" " + key + " ", UpdateSystemSettingRequest.builder()
                    .settingValue(" " + value + " ").reason(" approved ").build(), "admin");

            assertEquals(value, response.getSettingValue(), "TC-UNIT-ADM-65 bước " + (i + 1) + ": " + key);
            assertEquals("admin", setting.getUpdatedBy());
            verify(audit).logStrictAction(command.capture());
            assertEquals(AuditActionType.SETTING_UPDATE, command.getValue().getActionType());
            assertEquals(key, command.getValue().getTargetId());
            assertEquals("approved", command.getValue().getReason());
            assertNotNull(command.getValue().getBeforeSnapshot());
            assertNotNull(command.getValue().getAfterSnapshot());
        }
    }

    @Test
    @DisplayName("TC-UNIT-ADM-66: Hành vi: đổi cấu hình ảnh hưởng cache — điều kiện toggle maintenance thành công rồi audit lỗi ở key khác → kết quả cache chỉ cập nhật sau audit thành công, lỗi audit lan truyền và cache giữ giá trị đang dùng")
    void cacheUpdatesOnlyAfterStrictAuditSuccessAndSurvivesAuditFailure() {
        // Bước 1: bật maintenance -> cache bật ngay sau audit MAINTENANCE_TOGGLE thành công
        var maintenance = row(KEY_MAINTENANCE_MODE, "false");
        when(repository.findById(KEY_MAINTENANCE_MODE)).thenReturn(Optional.of(maintenance));
        when(repository.saveAndFlush(maintenance)).thenReturn(maintenance);
        service.updateSetting(KEY_MAINTENANCE_MODE,
                UpdateSystemSettingRequest.builder().settingValue(" TrUe ").build(), " ");
        assertTrue(service.isMaintenanceModeEnabled(), "TC-UNIT-ADM-66 bước 1");
        assertEquals("ADMIN", maintenance.getUpdatedBy());
        var command = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit).logStrictAction(command.capture());
        assertEquals(AuditActionType.MAINTENANCE_TOGGLE, command.getValue().getActionType());
        assertFalse(command.getValue().getReason().isBlank());
        verify(repository, times(1)).findById(KEY_MAINTENANCE_MODE);

        // Bước 2: audit lỗi khi đổi mức ảnh -> lỗi lan truyền, cache vẫn giữ giá trị 2 đã nạp
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc())
                .thenReturn(List.of(row(KEY_MEDIA_MAX_IMAGE_MB, "2")));
        service.refreshCache();
        var setting = row(KEY_MEDIA_MAX_IMAGE_MB, "2");
        when(repository.findById(KEY_MEDIA_MAX_IMAGE_MB)).thenReturn(Optional.of(setting));
        when(repository.saveAndFlush(setting)).thenReturn(setting);
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class, () -> service.updateSetting(KEY_MEDIA_MAX_IMAGE_MB,
                UpdateSystemSettingRequest.builder().settingValue("4").build(), "admin"), "TC-UNIT-ADM-66 bước 2");
        assertEquals(2, service.getMaxImageSizeMb());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-67: Hành vi: getSettings và refreshCache — điều kiện kho có key hạ tầng, key nghiệp vụ và giá trị null → kết quả chỉ expose allowlist và refresh phản ánh dữ liệu mới, trả mặc định khi bảng trống")
    void allowlistHidesInfrastructureSettingsAndRefreshClearsStaleCache() {
        // Bước 1: allowlist ẩn key hạ tầng
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of(
                row("PRIVATE_INFRASTRUCTURE_KEY", "not-exposed"), row(KEY_MEDIA_MAX_IMAGE_MB, "4"),
                row(KEY_MAINTENANCE_MODE, null)));
        assertEquals(List.of(KEY_MEDIA_MAX_IMAGE_MB, KEY_MAINTENANCE_MODE),
                service.getSettings().stream().map(s -> s.getSettingKey()).toList(), "TC-UNIT-ADM-67 bước 1");

        // Bước 2: refresh nạp giá trị mới từ database
        service.refreshCache();
        assertEquals(4, service.getMaxImageSizeMb(), "TC-UNIT-ADM-67 bước 2");

        // Bước 3: bảng trống -> cache trở về mặc định an toàn
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of());
        service.refreshCache();
        assertEquals(2, service.getMaxImageSizeMb(), "TC-UNIT-ADM-67 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-68: Hành vi: đọc cấu hình khi chưa khởi tạo — điều kiện chưa có cache, giá trị hỏng hoặc vượt ngưỡng cho phép → kết quả trả mặc định an toàn và kẹp về biên hợp lệ")
    void defaultsAndCorruptValuesAreSafeAndClamped() {
        // Bước 1: mặc định an toàn khi chưa có dữ liệu
        assertFalse(service.isMaintenanceModeEnabled(), "TC-UNIT-ADM-68 bước 1");
        assertFalse(service.getMaintenanceMessage().isBlank());
        assertEquals(2, service.getMaxImageSizeMb());
        assertEquals(5, service.getModerationAutoHideThreshold());
        assertEquals(0.85, service.getGeoConfidenceThreshold());

        // Bước 2: giá trị không parse được -> fallback mặc định
        when(repository.findById(KEY_MEDIA_MAX_IMAGE_MB)).thenReturn(Optional.of(row(KEY_MEDIA_MAX_IMAGE_MB, "bad")));
        when(repository.findById(KEY_MODERATION_AUTO_HIDE)).thenReturn(Optional.of(row(KEY_MODERATION_AUTO_HIDE, "bad")));
        when(repository.findById(KEY_GEO_CONFIDENCE)).thenReturn(Optional.of(row(KEY_GEO_CONFIDENCE, "bad")));
        assertEquals(2, service.getMaxImageSizeMb(), "TC-UNIT-ADM-68 bước 2");
        assertEquals(5, service.getModerationAutoHideThreshold());
        assertEquals(0.85, service.getGeoConfidenceThreshold());

        // Bước 3: giá trị vượt biên -> kẹp về ngưỡng và message blank thành mặc định
        when(repository.findAllByOrderBySettingGroupAscSettingKeyAsc()).thenReturn(List.of(
                row(KEY_MEDIA_MAX_IMAGE_MB, "100"), row(KEY_MODERATION_AUTO_HIDE, "-1"),
                row(KEY_GEO_CONFIDENCE, "0.1"), row(KEY_MAINTENANCE_MESSAGE, " ")));
        service.refreshCache();
        assertEquals(5, service.getMaxImageSizeMb(), "TC-UNIT-ADM-68 bước 3");
        assertEquals(1, service.getModerationAutoHideThreshold());
        assertEquals(0.5, service.getGeoConfidenceThreshold());
        assertFalse(service.getMaintenanceMessage().isBlank());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-69: Hành vi: updateSetting với key ngoài hợp lệ — điều kiện key null, key không nằm trong allowlist hoặc key chưa seed → kết quả BadRequest mà không chạm repository và ResourceNotFound khi thiếu bản ghi")
    void unknownAndMissingKeysCannotBeUpdated() {
        var request = UpdateSystemSettingRequest.builder().settingValue("true").build();

        // Bước 1+2: key null và key hạ tầng ngoài allowlist
        assertThrows(BadRequestException.class, () -> service.updateSetting(null, request, "admin"),
                "TC-UNIT-ADM-69 bước 1");
        assertThrows(BadRequestException.class, () -> service.updateSetting("PRIVATE_KEY", request, "admin"),
                "TC-UNIT-ADM-69 bước 2");
        verifyNoInteractions(repository, audit);

        // Bước 3: key hợp lệ nhưng chưa tồn tại trong database -> 404
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateSetting(KEY_MAINTENANCE_MODE, request, "admin"), "TC-UNIT-ADM-69 bước 3");
    }
}
