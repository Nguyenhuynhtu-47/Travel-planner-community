package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.AuditLog;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import Travel_Planner.Travel_Planner.model.enums.AuditTargetType;
import Travel_Planner.Travel_Planner.model.enums.PlaceCategory;
import Travel_Planner.Travel_Planner.repository.AuditLogRepository;
import Travel_Planner.Travel_Planner.service.AdminLockService;
import Travel_Planner.Travel_Planner.service.impl.AdminAuditLogServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.AdminDashboardServiceImpl;
import Travel_Planner.Travel_Planner.util.DataMaskingUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AdminGuardCombinedTest {

    @Test
    @DisplayName("TC-UNIT-ADM-23: getAuditLogs chặn input xấu — page âm/size 0/size >100 và mốc thời gian sai định dạng hoặc ngược range đều BadRequest trước khi chạm kho; getActionTypes chỉ liệt kê action STRICT (gộp ca cũ ADM-23, 24, 27)")
    void auditQueryGuardsAndStrictActionFilter() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AdminAuditLogServiceImpl service = new AdminAuditLogServiceImpl(repository, new DataMaskingUtil());

        // bước 1 (ca 23): phân trang ngoài ngưỡng
        int[][] invalidPages = {{-1, 20}, {0, 0}, {0, 101}};
        for (int i = 0; i < invalidPages.length; i++) {
            int page = invalidPages[i][0], size = invalidPages[i][1];
            assertThrows(BadRequestException.class,
                    () -> service.getAuditLogs(null, null, null, null, null, null, null, null, null, page, size),
                    "TC-UNIT-ADM-23 bước 1." + (i + 1) + ": page=" + page + ", size=" + size);
        }

        // bước 2 (ca 24): mốc thời gian sai/đảo
        String[][] invalidDates = {{"not-date", "2026-01-01"}, {"2026-01-02", "2026-01-01"}, {"2026-01-01", "invalid"}};
        for (int i = 0; i < invalidDates.length; i++) {
            String from = invalidDates[i][0], to = invalidDates[i][1];
            assertThrows(BadRequestException.class,
                    () -> service.getAuditLogs(null, null, null, null, null, null, null, from, to, 0, 20),
                    "TC-UNIT-ADM-23 bước 2." + (i + 1) + ": from=" + from + ", to=" + to);
        }
        verifyNoInteractions(repository);

        // bước 3 (ca 27): chỉ STRICT
        var actions = service.getActionTypes();
        assertTrue(actions.contains("SETTING_UPDATE"), "TC-UNIT-ADM-23 bước 3");
        assertFalse(actions.contains("TELEMETRY_OPERATIONAL"));
        assertTrue(actions.stream().allMatch(name -> AuditActionType.valueOf(name).isStrict()));
    }

    @Test
    @DisplayName("TC-UNIT-ADM-25: getAuditLogs với bộ lọc hợp lệ — trim/blank-hóa-null, date suy đầu-cuối ngày, ISO datetime giữ nguyên, phân trang + sort ổn định (ca cũ ADM-25)")
    void filtersPaginationAndDateBoundariesArePreserved() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AdminAuditLogServiceImpl service = new AdminAuditLogServiceImpl(repository, new DataMaskingUtil());
        List<Object[]> calls = new ArrayList<>();
        when(repository.searchAuditLogs(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(call -> {
                    calls.add(call.getArguments());
                    Pageable page = call.getArgument(9);
                    if (calls.size() == 1) {
                        return new PageImpl<>(List.of(AuditLog.builder().logId(9L).build()), page, 11);
                    }
                    return new PageImpl<AuditLog>(List.of());
                });

        var result = service.getAuditLogs(" needle ", 2, " ", AuditActionType.SETTING_UPDATE,
                AuditTargetType.SYSTEM_SETTING, " target ", null, "2026-01-01", "2026-01-02", 1, 10);
        var first = calls.get(0);
        assertEquals("needle", first[0], "TC-UNIT-ADM-25 bước 1");
        assertEquals(2, (Integer) first[1]);
        assertNull(first[2]);
        assertEquals("target", first[5]);
        assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0), first[7]);
        assertEquals(LocalDateTime.of(2026, 1, 2, 0, 0).toLocalDate().atTime(LocalTime.MAX), first[8]);
        Pageable firstPage = (Pageable) first[9];
        assertEquals(1, firstPage.getPageNumber());
        assertEquals(10, firstPage.getPageSize());
        assertEquals(AuditLogRepository.stableAuditSort(), firstPage.getSort());
        assertEquals(11, result.getTotalElements());
        assertEquals(9L, result.getContent().get(0).getLogId());
        assertTrue(result.isLast());

        var openRange = service.getAuditLogs(" ", null, null, null, null, null, null,
                " ", "2026-01-02T10:30:00", 0, 20);
        var second = calls.get(1);
        assertTrue(openRange.getContent().isEmpty(), "TC-UNIT-ADM-25 bước 2");
        assertNull(second[0]);
        assertNull(second[7]);
        assertEquals(LocalDateTime.of(2026, 1, 2, 10, 30), second[8]);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-26: getAuditLogById — snapshot chứa mật khẩu bị che giá trị giữ định danh, snapshot méo/rỗng mask tuyệt đối, id lạ 404 (ca cũ ADM-26)")
    void detailMasksSnapshotsAndNeverLeaksRawData() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AdminAuditLogServiceImpl service = new AdminAuditLogServiceImpl(repository, new DataMaskingUtil());

        var row = AuditLog.builder().logId(9L).actorUsername("admin").targetId("setting")
                .beforeDataJson("{\"password\":\"synthetic-value\",\"settingValue\":\"2\"}")
                .afterDataJson("{\"settingValue\":\"4\"}").build();
        when(repository.findById(9L)).thenReturn(Optional.of(row));
        var result = service.getAuditLogById(9L);
        assertEquals(9L, result.getLogId(), "TC-UNIT-ADM-26 bước 1");
        assertEquals("admin", result.getActorUsername());
        assertFalse(result.getBeforeDataJson().contains("synthetic-value"));
        assertTrue(result.getBeforeDataJson().contains(DataMaskingUtil.MASKED_VALUE));
        assertTrue(result.getAfterDataJson().contains("4"));

        when(repository.findById(9L)).thenReturn(Optional.of(AuditLog.builder().logId(9L)
                .beforeDataJson("malformed-snapshot").afterDataJson(" ").build()));
        var malformed = service.getAuditLogById(9L);
        assertEquals(DataMaskingUtil.MASKED_VALUE, malformed.getBeforeDataJson(), "TC-UNIT-ADM-26 bước 2");
        assertNull(malformed.getAfterDataJson());

        assertThrows(ResourceNotFoundException.class, () -> service.getAuditLogById(404L), "TC-UNIT-ADM-26 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-28: getSummary — độ phủ hành chính tính đúng 33.33% và các bộ đếm độc lập; catalog địa điểm rỗng trả 0.0 không chia 0; getAnalytics chặn days ngoài 1..365 trước mọi truy vấn (gộp ca cũ ADM-28, 29)")
    void summaryCoverageAndAnalyticsWindowGuard() {
        EntityManager database = mock(EntityManager.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        AdminDashboardServiceImpl service = new AdminDashboardServiceImpl(audit);
        ReflectionTestUtils.setField(service, "entityManager", database);


        summaryRows(database, new Object[]{3L, 2L, 1L});
        var summary = service.getSummary();
        assertEquals(33.33, summary.getPlaceAreaCoveragePercentage(), "TC-UNIT-ADM-28 bước 1");
        assertEquals(10, summary.getTotalUsers());
        assertEquals(2, summary.getBannedUsers());
        assertEquals(4, summary.getPublicItineraries());
        assertEquals(3, summary.getPrivateItineraries());
        assertEquals(2, summary.getHiddenItineraries());
        assertEquals(1, summary.getHiddenPosts());
        assertEquals(3, summary.getPendingReportsCount());
        assertEquals(2, summary.getDeadLetterMediaAssets());
        assertEquals("UP", summary.getHealthStatus());
        assertNotNull(summary.getServerTimestamp());

        when(rows(database, "Place").getSingleResult()).thenReturn(new Object[]{0L, null, null});
        var emptyCatalog = service.getSummary();
        assertEquals(0.0, emptyCatalog.getPlaceAreaCoveragePercentage(), "TC-UNIT-ADM-28 bước 2");
        assertEquals(0, emptyCatalog.getActivePlaces());

        // bước 3 (ca 29): window guard
        EntityManager freshDb = mock(EntityManager.class);
        AuditLogRepository freshAudit = mock(AuditLogRepository.class);
        AdminDashboardServiceImpl svc2 = new AdminDashboardServiceImpl(freshAudit);
        ReflectionTestUtils.setField(svc2, "entityManager", freshDb);
        int[] invalid = {-1, 0, 366};
        for (int i = 0; i < invalid.length; i++) {
            int days = invalid[i];
            assertThrows(BadRequestException.class, () -> svc2.getAnalytics(days),
                    "TC-UNIT-ADM-28 bước 3." + (i + 1) + ": days=" + days);
        }
        verifyNoInteractions(freshDb, freshAudit);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-30: getAnalytics — bù đủ 14 ngày, loại dòng null, gom tuần ISO liên tục, chuẩn hóa top places (thiếu thông tin thành chuỗi rỗng), tham số start/end và trần top 5 + audit page 8 (ca cũ ADM-30)")
    void analyticsFillsMissingDaysAggregatesIsoWeeksAndLimitsTopPlaces() {
        EntityManager database = mock(EntityManager.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        AdminDashboardServiceImpl service = new AdminDashboardServiceImpl(audit);
        ReflectionTestUtils.setField(service, "entityManager", database);

        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(13);
        var users = rows(database, "User");
        when(users.getResultList()).thenReturn(Arrays.asList(new Object[]{start, 2L}, new Object[]{today, 3}, new Object[]{null, 99L}));
        var posts = rows(database, "Post");
        when(posts.getResultList()).thenReturn(List.of(new Object[]{start, 4L}, new Object[]{today, 5L}));
        var places = rows(database, "ItineraryPlace");
        when(places.getResultList()).thenReturn(Arrays.asList(
                new Object[]{7L, "Museum", PlaceCategory.ATTRACTION, "Hanoi", 6L},
                new Object[]{8L, null, null, null, 2L}));
        when(audit.findByOrderByCreatedAtDescLogIdDesc(any())).thenReturn(Page.empty());

        var result = service.getAnalytics(14);

        assertEquals(start.toString(), result.getFromDate(), "TC-UNIT-ADM-30 bước 1");
        assertEquals(today.toString(), result.getToDate());
        assertEquals(14, result.getUserRegistrationsDaily().size());

        assertEquals(5, result.getUserRegistrationsDaily().stream().mapToLong(point -> point.getCount()).sum(),
                "TC-UNIT-ADM-30 bước 2");
        assertEquals(0, result.getUserRegistrationsDaily().get(1).getCount());

        Map<String, Long> expected = new LinkedHashMap<>();
        for (int i = 0; i < 14; i++) {
            LocalDate day = start.plusDays(i);
            String key = String.format("%d-W%02d", day.get(WeekFields.ISO.weekBasedYear()), day.get(WeekFields.ISO.weekOfWeekBasedYear()));
            expected.putIfAbsent(key, 0L);
        }
        expected.compute(String.format("%d-W%02d", start.get(WeekFields.ISO.weekBasedYear()), start.get(WeekFields.ISO.weekOfWeekBasedYear())), (key, value) -> value + 4);
        expected.compute(String.format("%d-W%02d", today.get(WeekFields.ISO.weekBasedYear()), today.get(WeekFields.ISO.weekOfWeekBasedYear())), (key, value) -> value + 5);
        assertEquals(new ArrayList<>(expected.keySet()), result.getCommunityPostsWeekly().stream().map(point -> point.getLabel()).toList(),
                "TC-UNIT-ADM-30 bước 3");
        assertEquals(new ArrayList<>(expected.values()), result.getCommunityPostsWeekly().stream().map(point -> point.getCount()).toList());

        assertEquals("Museum", result.getTopPlaces().getFirst().getName(), "TC-UNIT-ADM-30 bước 4");
        assertEquals(6, result.getTopPlaces().getFirst().getItineraryCount());
        assertEquals("", result.getTopPlaces().getLast().getName());

        verify(users).setParameter("start", start.atStartOfDay());
        verify(posts).setParameter("end", today.atTime(LocalTime.MAX));
        verify(places).setMaxResults(5);
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(audit).findByOrderByCreatedAtDescLogIdDesc(page.capture());
        assertEquals(8, page.getValue().getPageSize());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-39: acquireLock từ chối đúng chỗ — ngoài giao dịch IllegalStateException không chạm JDBC; GET_LOCK trả 0/NULL hoặc MySQL lỗi ER_USER_LOCK_DEADLOCK → CannotAcquireLockException retriable và không đăng ký giải phóng (gộp ca cũ ADM-39, 41)")
    void acquisitionRefusalsAreRetriableAndRegisterNothing() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        assertThrows(IllegalStateException.class, () -> new AdminLockService(jdbc).acquireLock("admin"),
                "TC-UNIT-ADM-39 bước 1: ngoài transaction");
        verifyNoInteractions(jdbc);

        // bước 2: GET_LOCK = 0
        Connection timeoutConnection = mock(Connection.class);
        AdminLockService timeoutLocks = transaction(timeoutConnection);
        result(timeoutConnection, "SELECT GET_LOCK(?, ?)", 0);
        assertThrows(CannotAcquireLockException.class, () -> timeoutLocks.acquireLock("admin"), "TC-UNIT-ADM-39 bước 2");
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());

        // bước 3: GET_LOCK = NULL
        Connection nullConnection = mock(Connection.class);
        AdminLockService nullLocks = transaction(nullConnection);
        result(nullConnection, "SELECT GET_LOCK(?, ?)", null);
        assertThrows(CannotAcquireLockException.class, () -> nullLocks.acquireLock("admin"), "TC-UNIT-ADM-39 bước 3");
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());

        // bước 4: deadlock 3058
        Connection deadlockConnection = mock(Connection.class);
        AdminLockService deadlockLocks = transaction(deadlockConnection);
        when(deadlockConnection.prepareStatement("SELECT GET_LOCK(?, ?)"))
                .thenThrow(new SQLException("user lock deadlock", "HY000", 3058));
        assertThrows(CannotAcquireLockException.class, () -> deadlockLocks.acquireLock("admin"), "TC-UNIT-ADM-39 bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-40: khóa theo vòng đời transaction — reentrant chỉ GET_LOCK một lần, COMMIT/ROLLBACK đều RELEASE đúng một lần và không đóng connection; RELEASE lỗi → abort session, mất quyền + abort lỗi → fallback close (gộp ca cũ ADM-40, 42)")
    void holdsUntilCompletionAndHandlesReleaseFailures() throws Exception {
        completionReleases(TransactionSynchronization.STATUS_COMMITTED, "1a");
        completionReleases(TransactionSynchronization.STATUS_ROLLED_BACK, "1b");

        // bước 2 (ca 42): release lỗi -> abort
        Connection releaseError = mock(Connection.class);
        AdminLockService locks = transaction(releaseError);
        result(releaseError, "SELECT GET_LOCK(?, ?)", 1);
        locks.acquireLock("admin");
        when(releaseError.prepareStatement("SELECT RELEASE_LOCK(?)"))
                .thenThrow(new SQLException("network failure"));
        TransactionSynchronizationManager.getSynchronizations().getFirst()
                .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        verify(releaseError).abort(any());

        // bước 3: mất quyền + abort lỗi -> close
        Connection lostOwnership = mock(Connection.class);
        AdminLockService secondLocks = transaction(lostOwnership);
        result(lostOwnership, "SELECT GET_LOCK(?, ?)", 1);
        secondLocks.acquireLock("admin");
        result(lostOwnership, "SELECT RELEASE_LOCK(?)", 0);
        doThrow(new SQLException("abort unavailable")).when(lostOwnership).abort(any());
        TransactionSynchronizationManager.getSynchronizations().getFirst()
                .afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        verify(lostOwnership).abort(any());
        verify(lostOwnership).close();
    }

    private DataSource ds;

    @AfterEach
    void cleanup() {
        if (ds != null && TransactionSynchronizationManager.hasResource(ds)) {
            TransactionSynchronizationManager.unbindResource(ds);
        }
        TransactionSynchronizationManager.clear();
    }

    private AdminLockService transaction(Connection connection) {
        if (ds != null && TransactionSynchronizationManager.hasResource(ds)) {
            TransactionSynchronizationManager.unbindResource(ds);
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        ds = mock(DataSource.class);
        TransactionSynchronizationManager.bindResource(ds, new ConnectionHolder(connection));
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        return new AdminLockService(new JdbcTemplate(ds));
    }

    private PreparedStatement result(Connection connection, String sql, Integer value) throws SQLException {
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(connection.prepareStatement(sql)).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getInt(1)).thenReturn(value == null ? 0 : value);
        when(rs.wasNull()).thenReturn(value == null);
        return ps;
    }

    private void completionReleases(int status, String step) throws Exception {
        Connection connection = mock(Connection.class);
        AdminLockService locks = transaction(connection);
        PreparedStatement acquire = result(connection, "SELECT GET_LOCK(?, ?)", 1);
        locks.acquireLock("admin");
        locks.acquireLock("admin"); // reentrant calls must not leak reference counts
        verify(acquire, times(1)).executeQuery();
        verify(connection, never()).prepareStatement("SELECT RELEASE_LOCK(?)");
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size(),
                "TC-UNIT-ADM-40 bước " + step + ": chỉ đăng ký một synchronization giải phóng khóa");
        PreparedStatement release = result(connection, "SELECT RELEASE_LOCK(?)", 1);
        TransactionSynchronizationManager.getSynchronizations().getFirst().afterCompletion(status);
        verify(release, times(1)).executeQuery();
        verify(connection, never()).close();
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Object[]> rows(EntityManager database, String table) {
        var query = (TypedQuery<Object[]>) mock(TypedQuery.class, RETURNS_SELF);
        when(database.createQuery(contains("FROM " + table + " "), eq(Object[].class))).thenReturn(query);
        return query;
    }

    private void summaryRows(EntityManager database, Object[] places) {
        when(rows(database, "User").getSingleResult()).thenReturn(new Object[]{10L, 8L, 2L});
        when(rows(database, "Place").getSingleResult()).thenReturn(places);
        when(rows(database, "Itinerary").getSingleResult()).thenReturn(new Object[]{7L, 4L, 3L, 5L, 2L});
        when(rows(database, "Post").getSingleResult()).thenReturn(new Object[]{11L, 1L});
        when(rows(database, "MediaAsset").getSingleResult()).thenReturn(new Object[]{6L, 2L});
        @SuppressWarnings("unchecked")
        TypedQuery<Long> reports = mock(TypedQuery.class, RETURNS_SELF);
        when(database.createQuery(contains("FROM PostReport"), eq(Long.class))).thenReturn(reports);
        when(reports.getSingleResult()).thenReturn(3L);
    }
}
