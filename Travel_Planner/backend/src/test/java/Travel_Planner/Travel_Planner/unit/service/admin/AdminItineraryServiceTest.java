package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.request.ModerateItineraryRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.AdminItineraryServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Admin module — BR thanh tra lịch trình: đọc PUBLIC công khai, thanh tra PRIVATE có báo cáo, kiểm duyệt trạng thái kèm audit nghiêm ngặt. */
class AdminItineraryServiceTest {
    private final ItineraryRepository trips = mock(ItineraryRepository.class);
    private final ItineraryDayRepository days = mock(ItineraryDayRepository.class);
    private final ActivityRepository activities = mock(ActivityRepository.class);
    private final PostReportRepository reports = mock(PostReportRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final SocialNotificationService notifications = mock(SocialNotificationService.class);
    private AdminItineraryServiceImpl service;
    private Itinerary trip;
    private User admin;

    @BeforeEach void setUp() {
        service = new AdminItineraryServiceImpl(trips, days, activities, reports, users, audit, notifications);
        admin = User.builder().userId(1).username("admin").role(Role.ADMIN).status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).title("Trip").visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).viewCount(12).user(User.builder().userId(2).username("owner").build())
                .category(ItineraryCategory.builder().categoryId(7L).name("Nature").build()).build();
    }

    private void existing() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(trips.findByIdWithUser(10)).thenReturn(Optional.of(trip));
    }

    private PostReport report() {
        var report = PostReport.builder().reportId(9L).status(ReportStatus.PENDING)
                .post(Post.builder().postId(3L).itinerary(trip).build()).build();
        when(reports.findById(9L)).thenReturn(Optional.of(report));
        return report;
    }

    @Test
    @DisplayName("TC-UNIT-ADM-31: Hành vi: getAdminItineraries — điều kiện yêu cầu liệt kê PRIVATE hoặc phân trang sai ngưỡng → kết quả AccessDenied/BadRequest và không chạm kho dữ liệu")
    void browsingRejectsPrivateListAndInvalidPaginationWithoutFetchingPayload() {
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraries(null, null, Visibility.PRIVATE, 0, 10, null), "TC-UNIT-ADM-31 bước 1");
        assertThrows(BadRequestException.class,
                () -> service.getAdminItineraries(null, null, null, -1, 10, null), "TC-UNIT-ADM-31 bước 2");
        assertThrows(BadRequestException.class,
                () -> service.getAdminItineraries(null, null, null, 0, 0, null), "TC-UNIT-ADM-31 bước 3");

        verifyNoInteractions(trips, days, activities);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-32: Hành vi: getAdminItineraries theo sort allowlist — điều kiện size vượt 50 và sort hợp lệ hoặc lạ → kết quả chặn size về 50, dùng đúng cột sort hoặc fallback createdAt kèm tie-break ổn định")
    void publicListLimitsSizeAndUsesAllowlistedStableSort() {
        String[] sorts = {"totalDays", "viewCount", "favoriteCount", "unknown"};
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);

        for (int i = 0; i < sorts.length; i++) {
            String sort = sorts[i];
            clearInvocations(trips);
            when(trips.findAll(any(Specification.class), any(Pageable.class)))
                    .thenAnswer(iv -> new PageImpl<>(List.of(trip), iv.getArgument(1), 1));

            var result = service.getAdminItineraries(null, null, Visibility.PUBLIC, 0, 100, sort + ",asc");

            assertEquals(50, result.getPageSize(), "TC-UNIT-ADM-32 bước " + (i + 1) + ": sort=" + sort);
            assertEquals(10, result.getContent().getFirst().getItineraryId());
            verify(trips).findAll(any(Specification.class), page.capture());
            assertTrue(page.getValue().getSort().getOrderFor(sort.equals("unknown") ? "createdAt" : sort).isAscending());
            assertNotNull(page.getValue().getSort().getOrderFor("itineraryId"));
        }
    }

    @Test
    @DisplayName("TC-UNIT-ADM-33: Hành vi: thanh tra lịch trình PUBLIC — điều kiện admin đọc chi tiết bản công khai → kết quả read-only: không tăng viewCount, không audit, ẩn cờ riêng tư và giấu tiến trình của chủ sở hữu")
    void inspectingPublicTripNeverIncrementsViewsOrWritesAuditAndHidesOwnerProgress() {
        existing();
        var day = ItineraryDay.builder().dayId(20).itinerary(trip).dayNumber(1).title("Day").build();
        var place = Place.builder().placeId(7L).name("Catalog name").status(PlaceStatus.HIDDEN).build();
        var activity = Activity.builder().activityId(30).itineraryDay(day).name("Visit").place(place)
                .locationName("Snapshot name").latitude(BigDecimal.ONE).longitude(BigDecimal.TEN).visited(true).build();
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(20))).thenReturn(List.of(activity));

        var result = service.getAdminItineraryById(10, null, null, "admin");

        // Bước 1: không có cờ thanh tra riêng tư và viewCount giữ nguyên
        assertEquals(12, result.getViewCount(), "TC-UNIT-ADM-33 bước 1");
        assertFalse(result.isPrivateInspection());

        // Bước 2: activity trả về là bản read-only — visited bị ẩn, snapshot và trạng thái catalog vẫn đúng
        var shown = result.getDays().getFirst().getActivities().getFirst();
        assertFalse(shown.getVisited(), "TC-UNIT-ADM-33 bước 2");
        assertTrue(activity.getVisited());
        assertEquals("Snapshot name", shown.getLocationName());
        assertEquals(7L, shown.getCanonicalPlaceId());
        assertEquals(PlaceStatus.HIDDEN, shown.getPlace().getStatus());

        // Bước 3: không ghi audit, không gửi notification, không tăng view
        verify(trips, never()).incrementViewCount(any());
        verifyNoInteractions(audit, notifications);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-34: Hành vi: thanh tra lịch trình PRIVATE — điều kiện thiếu reportId, reason ngắn, report không PENDING hoặc attach nhầm lịch trình khác → kết quả AccessDenied/BadRequest và không đọc payload nhật ký")
    void privateInspectionRequiresPendingReportLinkedToTheExactTripAndReason() {
        existing();
        trip.setVisibility(Visibility.PRIVATE);

        // Bước 1: không có reportId
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, null, "valid reason", "admin"), "TC-UNIT-ADM-34 bước 1");
        // Bước 2: reason ngắn hơn ngưỡng tối thiểu
        assertThrows(BadRequestException.class,
                () -> service.getAdminItineraryById(10, 9L, "short", "admin"), "TC-UNIT-ADM-34 bước 2");
        // Bước 3: report chưa tồn tại
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"), "TC-UNIT-ADM-34 bước 3");
        // Bước 4: report đã RESOLVED
        var report = report();
        report.setStatus(ReportStatus.RESOLVED);
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"), "TC-UNIT-ADM-34 bước 4");
        // Bước 5: report PENDING nhưng đính kèm lịch trình khác
        report.setStatus(ReportStatus.PENDING);
        report.getPost().setItinerary(Itinerary.builder().itineraryId(99).build());
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"), "TC-UNIT-ADM-34 bước 5");

        verifyNoInteractions(days, activities, audit);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-35: Hành vi: thanh tra PRIVATE được ủy quyền — điều kiện audit nghiêm ngặt thành công rồi thất bại → kết quả ghi audit trước khi nạp payload, và khi audit lỗi thì chặn hoàn toàn payload lẫn notification")
    void authorizedPrivateInspectionAuditsBeforeFetchingSecretPayloadAndBlocksOnAuditFailure() {
        existing();
        trip.setVisibility(Visibility.PRIVATE);
        report();

        // Bước 1: audit ghi trước, sau đó mới nạp ngày của lịch trình; reason và actor được chuẩn hóa trong lệnh audit
        var result = service.getAdminItineraryById(10, 9L, "  valid inspection reason  ", "admin");
        assertTrue(result.isPrivateInspection(), "TC-UNIT-ADM-35 bước 1");
        assertEquals(9L, result.getInspectedReportId());
        var command = org.mockito.ArgumentCaptor.forClass(AuditCommand.class);
        var order = inOrder(audit, days);
        order.verify(audit).logStrictAction(command.capture());
        order.verify(days).findByItinerary_ItineraryIdOrderByDayNumberAsc(10);
        assertEquals(AuditActionType.ITINERARY_PRIVATE_INSPECT, command.getValue().getActionType());
        assertEquals("valid inspection reason", command.getValue().getReason());
        assertEquals("admin", command.getValue().getExpectedActorUsername());

        // Bước 2: audit thất bại -> dựng đứng truy cập, không đọc payload, không gửi notification
        clearInvocations(audit, days, activities, notifications);
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class,
                () -> service.getAdminItineraryById(10, 9L, "valid inspection reason", "admin"), "TC-UNIT-ADM-35 bước 2");
        verifyNoInteractions(days, activities, notifications);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-36: Hành vi: mọi lần thanh tra nạp lại quyền admin — điều kiện actor null, thiếu, role USER, tài khoản BANNED hoặc lịch trình không tồn tại → kết quả AccessDenied/ResourceNotFound và không rò rỉ dữ liệu con")
    void everyInspectionReloadsAdminPrivilegesAndMissingTripIsNotDisclosed() {
        // Bước 1+2: thiếu actor và actor không tồn tại
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, null, null, null), "TC-UNIT-ADM-36 bước 1");
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, null, null, "missing"), "TC-UNIT-ADM-36 bước 2");

        // Bước 3: tài khoản hợp lệ nhưng chỉ là USER
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        admin.setRole(Role.USER);
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, null, null, "admin"), "TC-UNIT-ADM-36 bước 3");

        // Bước 4: ADMIN nhưng đã BANNED
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.BANNED);
        assertThrows(AccessDeniedException.class,
                () -> service.getAdminItineraryById(10, null, null, "admin"), "TC-UNIT-ADM-36 bước 4");

        // Bước 5: ADMIN ACTIVE nhưng lịch trình không tồn tại -> 404, không lộ ngày/audit
        admin.setStatus(UserStatus.ACTIVE);
        assertThrows(ResourceNotFoundException.class,
                () -> service.getAdminItineraryById(10, null, null, "admin"), "TC-UNIT-ADM-36 bước 5");

        verifyNoInteractions(days, audit);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-37: Hành vi: moderateItinerary — điều kiện thiếu id/reason, đích DELETED, reason ngắn hoặc trạng thái không đổi thật sự → kết quả BadRequest và không audit, không notification")
    void moderationRequiresReasonAndActualActiveHiddenTransition() {
        // Bước 1+2: thiếu id và thiếu reason
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(null, null, "admin"), "TC-UNIT-ADM-37 bước 1");
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10, null, "admin"), "TC-UNIT-ADM-37 bước 2");

        // Bước 3: đích DELETED bị chặn
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.DELETED, "valid reason"), "admin"), "TC-UNIT-ADM-37 bước 3");
        // Bước 4: reason quá ngắn
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "ab"), "admin"), "TC-UNIT-ADM-37 bước 4");

        // Bước 5: lịch trình DELETED không thể ẩn
        existing();
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "valid reason"), "admin"), "TC-UNIT-ADM-37 bước 5");
        // Bước 6: đang HIDDEN mà ẩn tiếp -> không có chuyển trạng thái thật
        trip.setStatus(ItineraryStatus.HIDDEN);
        assertThrows(BadRequestException.class, () -> service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "valid reason"), "admin"), "TC-UNIT-ADM-37 bước 6");

        verifyNoInteractions(audit, notifications);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-38: Hành vi: moderateItinerary hợp lệ — điều kiện admin ẩn lịch trình PUBLIC đang ACTIVE với lý do chuẩn hóa → kết quả HIDDEN, giữ nguyên chủ sở hữu, lưu trước audit rồi mới gửi notification")
    void moderationPreservesOwnerAndAuditsBeforePublishingSideEffect() {
        existing();
        when(trips.saveAndFlush(trip)).thenReturn(trip);

        var result = service.moderateItinerary(10,
                new ModerateItineraryRequest(ItineraryStatus.HIDDEN, "  public reason  "), "admin");

        // Bước 1: trạng thái trả về và chủ sở hữu không đổi
        assertEquals("HIDDEN", result.getStatus(), "TC-UNIT-ADM-38 bước 1");
        assertEquals(2, trip.getUser().getUserId());

        // Bước 2: thứ tự nạp – lưu – audit – notification với lý do đã trim
        var order = inOrder(trips, audit, notifications);
        order.verify(trips).findByIdWithUser(10);
        order.verify(trips).saveAndFlush(trip);
        order.verify(audit).logStrictAction(any());
        order.verify(notifications).itineraryModerationTransition(trip, admin, ItineraryStatus.ACTIVE, ItineraryStatus.HIDDEN, "public reason");
        // Persisted rollback on audit failure remains covered by AdminItineraryControllerIT.
    }
}
