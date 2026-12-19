package Travel_Planner.Travel_Planner.unit.service.admin;

import Travel_Planner.Travel_Planner.model.SystemAnnouncement;
import Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus;
import Travel_Planner.Travel_Planner.repository.SystemAnnouncementRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.NotificationPushListener.AnnouncementEvent;
import Travel_Planner.Travel_Planner.service.impl.AdminAnnouncementServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

import Travel_Planner.Travel_Planner.dto.request.SaveAnnouncementRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.model.enums.AuditActionType;
import org.springframework.data.domain.Page;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Admin module — BR lifecycle thông báo hệ thống: tạo/sửa/hủy, publish, bộ đồng bộ lịch, danh sách và audit nghiêm ngặt. */
@ExtendWith(MockitoExtension.class)
class AdminAnnouncementServiceTest {
    @Mock private SystemAnnouncementRepository announcements;
    @Mock private UserRepository users;
    @Mock private AuditLogService audit;
    @Mock private ApplicationEventPublisher events;

    private AdminAnnouncementServiceImpl service() { return new AdminAnnouncementServiceImpl(announcements, users, audit, events); }

    private SaveAnnouncementRequest request() {
        var request = new SaveAnnouncementRequest(); request.setTitle("  News  "); request.setBody("  Details  "); return request;
    }

    private SystemAnnouncement draft() {
        return SystemAnnouncement.builder().announcementId(9L).title("News").body("Details").status(AnnouncementStatus.DRAFT).build();
    }

    @Test
    @DisplayName("TC-UNIT-ADM-14: Hành vi: create với admin hợp lệ — điều kiện title/body có khoảng trắng thừa → kết quả lưu bản nháp DRAFT đã cắt gọn, ghi audit nghiêm ngặt và không phát sự kiện push")
    void createsTrimmedDraftWithActorAndStrictAuditWithoutSendingPush() {
        var admin = User.builder().userId(1).username("admin").build();
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(announcements.save(any())).thenAnswer(i -> {SystemAnnouncement a=i.getArgument(0);a.setAnnouncementId(9L);return a;});

        var result = service().create(request(), "admin");

        assertEquals("DRAFT", result.getStatus(), "TC-UNIT-ADM-14 bước 1");
        assertEquals("News", result.getTitle());
        assertEquals("Details", result.getBody());
        assertEquals("admin", result.getCreatedBy());
        assertEquals("SYSTEM", result.getType());
        var command = ArgumentCaptor.forClass(AuditCommand.class);
        verify(audit).logStrictAction(command.capture());
        assertEquals(AuditActionType.ANNOUNCEMENT_CREATE, command.getValue().getActionType());
        assertEquals("9", command.getValue().getTargetId());
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-15: Hành vi: create với dữ liệu sai — điều kiện title/body trống, vượt 161/10001 ký tự hoặc mốc thời gian vô hiệu → kết quả BadRequest và không chạm bất kỳ thành phần nào")
    void validationRejectsBlankOversizedAndInvalidTimeWindowsBeforePersistence() {
        var service = service();
        var request = request();

        // Bước 1: title null
        request.setTitle(null);
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 1");
        // Bước 2: title chỉ khoảng trắng
        request.setTitle(" ");
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 2");
        // Bước 3: title vượt 161 ký tự
        request.setTitle("x".repeat(161));
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 3");
        // Bước 4: body null
        request.setTitle("News"); request.setBody(null);
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 4");
        // Bước 5: body chỉ khoảng trắng
        request.setBody(" ");
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 5");
        // Bước 6: body vượt 10001 ký tự
        request.setBody("x".repeat(10001));
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 6");
        // Bước 7: publishedAt ngoài khung thời gian hợp lệ
        request.setBody("Details"); request.setPublishedAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 7");
        // Bước 8: expiresAt trùng publishedAt cực đại
        request.setPublishedAt(LocalDateTime.MAX); request.setExpiresAt(LocalDateTime.MAX);
        assertThrows(BadRequestException.class, () -> service.create(request, "admin"), "TC-UNIT-ADM-15 bước 8");

        verifyNoInteractions(users, announcements, audit, events);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-16: Hành vi: mọi luồng read/mutate — điều kiện admin hoặc thông báo không tồn tại → kết quả ResourceNotFound trên create/get/update/publish/cancel và không audit, không push")
    void missingAdminOrAnnouncementDoesNotEmitEvents() {
        var service = service();

        assertThrows(ResourceNotFoundException.class, () -> service.create(request(), "missing"), "TC-UNIT-ADM-16 bước 1");
        assertThrows(ResourceNotFoundException.class, () -> service.get(9L), "TC-UNIT-ADM-16 bước 2");
        assertThrows(ResourceNotFoundException.class, () -> service.update(9L, request(), "admin"), "TC-UNIT-ADM-16 bước 3");
        assertThrows(ResourceNotFoundException.class, () -> service.publish(9L, "admin"), "TC-UNIT-ADM-16 bước 4");
        assertThrows(ResourceNotFoundException.class, () -> service.cancel(9L, "admin"), "TC-UNIT-ADM-16 bước 5");

        verifyNoInteractions(events, audit);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-17: Hành vi: publish bản nháp hợp lệ — điều kiện bản nháp chưa hết hạn → kết quả phát AnnouncementEvent cho listener sau commit với đúng id và title")
    void publishingAnnouncementEmitsEventForTheAfterCommitListener() {
        SystemAnnouncement announcement = SystemAnnouncement.builder()
                .announcementId(9L)
                .title("Thông báo hệ thống")
                .body("Nội dung quan trọng")
                .status(AnnouncementStatus.DRAFT)
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(announcement));

        service().publish(9L, "admin");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        AnnouncementEvent push = assertInstanceOf(AnnouncementEvent.class, event.getValue(), "TC-UNIT-ADM-17 bước 1");
        assertEquals(9L, push.announcementId());
        assertEquals("Thông báo hệ thống", push.title());
    }

    @Test
    @DisplayName("TC-UNIT-ADM-18: Hành vi: publish bị chặn — điều kiện đã hết hạn, đã publish hoặc audit nghiêm ngặt lỗi → kết quả BadRequest/IllegalStateException và không có audit lẫn push")
    void publicationRejectsExpiredPublishedOrFailedAuditBeforePush() {
        var service = service();
        var a = draft();

        // Bước 1: bản nháp đã hết hạn -> 400, không audit, không push
        a.setExpiresAt(LocalDateTime.MIN);
        when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(a));
        assertThrows(BadRequestException.class, () -> service.publish(9L, "admin"), "TC-UNIT-ADM-18 bước 1");

        // Bước 2: đã publish -> 400
        a.setExpiresAt(null); a.setStatus(AnnouncementStatus.PUBLISHED);
        assertThrows(BadRequestException.class, () -> service.publish(9L, "admin"), "TC-UNIT-ADM-18 bước 2");
        verifyNoInteractions(audit, events);

        // Bước 3: audit nghiêm ngặt lỗi -> dựng đứng luồng publish, vẫn không push
        a.setStatus(AnnouncementStatus.DRAFT);
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class, () -> service.publish(9L, "admin"), "TC-UNIT-ADM-18 bước 3");
        verifyNoInteractions(events);
        // Rollback of the managed entity is verified by MySQL tests, not by these mocks.
    }

    @Test
    @DisplayName("TC-UNIT-ADM-19: Hành vi: update và cancel — điều kiện bản ghi là nháp rồi chuyển sang published/cancelled → kết quả chỉ nháp được sửa, cancel về CANCELLED và mọi thao tác không phát push")
    void updateOnlyChangesDraftAndCancellationNeverSendsPush() {
        var service = service();
        var a = draft();
        when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(a));
        var request = request();
        request.setPublishedAt(LocalDateTime.MAX.minusDays(1));
        request.setExpiresAt(LocalDateTime.MAX);

        // Bước 1: sửa bản nháp -> giá trị được chuẩn hóa và ghi nhận mốc hết hạn mới
        service.update(9L, request, "admin");
        assertEquals("News", a.getTitle(), "TC-UNIT-ADM-19 bước 1");
        assertEquals(LocalDateTime.MAX, a.getExpiresAt());

        // Bước 2: bản đã publish không còn sửa được
        a.setStatus(AnnouncementStatus.PUBLISHED);
        assertThrows(BadRequestException.class, () -> service.update(9L, request, "admin"), "TC-UNIT-ADM-19 bước 2");

        // Bước 3: cancel từ PUBLISHED -> CANCELLED, không push
        service.cancel(9L, "admin");
        assertEquals(AnnouncementStatus.CANCELLED, a.getStatus(), "TC-UNIT-ADM-19 bước 3");

        // Bước 4: cancel lần hai bị chặn
        assertThrows(BadRequestException.class, () -> service.cancel(9L, "admin"), "TC-UNIT-ADM-19 bước 4");
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-20: Hành vi: synchronizeLifecycle — điều kiện một bản đến lịch và một bản đã quá hạn ở hai chu kỳ liên tiếp → kết quả bản đến lịch thành PUBLISHED kèm push, bản quá hạn thành CANCELLED và không push thêm")
    void scheduledAnnouncementIsPublishedAndExpiredOneIsCancelledByLifecycle() {
        var service = service();
        SystemAnnouncement scheduled = SystemAnnouncement.builder()
                .announcementId(10L)
                .title("Thông báo theo lịch")
                .body("Nội dung")
                .status(AnnouncementStatus.DRAFT)
                .publishedAt(LocalDateTime.now().minusMinutes(1))
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        SystemAnnouncement expired = SystemAnnouncement.builder()
                .announcementId(11L)
                .title("Thông báo hết hạn")
                .body("Nội dung")
                .status(AnnouncementStatus.DRAFT)
                .publishedAt(LocalDateTime.now().minusMinutes(2))
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .build();

        // Bước 1: chu kỳ chỉ có bản đến lịch -> PUBLISHED
        when(announcements.findExpiredForUpdate(any())).thenReturn(List.of());
        when(announcements.findScheduledForUpdate(any())).thenReturn(List.of(scheduled));
        service.synchronizeLifecycle();
        assertEquals(AnnouncementStatus.PUBLISHED, scheduled.getStatus(), "TC-UNIT-ADM-20 bước 1");
        verify(events, times(1)).publishEvent(any(AnnouncementEvent.class));

        // Bước 2: chu kỳ chỉ có bản quá hạn -> CANCELLED và không thêm push mới
        when(announcements.findExpiredForUpdate(any())).thenReturn(List.of(expired));
        when(announcements.findScheduledForUpdate(any())).thenReturn(List.of());
        service.synchronizeLifecycle();
        assertEquals(AnnouncementStatus.CANCELLED, expired.getStatus(), "TC-UNIT-ADM-20 bước 2");
        verify(events, times(1)).publishEvent(any(AnnouncementEvent.class));
    }

    @Test
    @DisplayName("TC-UNIT-ADM-21: Hành vi: list với phân trang ngoài ngưỡng — điều kiện page âm, size 0 hoặc size vượt 50 → kết quả BadRequest và không truy vấn kho dữ liệu")
    void invalidPaginationNeverQueriesAnnouncements() {
        var service = service();
        int[][] invalid = {{-1, 10}, {0, 0}, {0, 51}};

        for (int i = 0; i < invalid.length; i++) {
            int page = invalid[i][0];
            int size = invalid[i][1];
            assertThrows(BadRequestException.class, () -> service.list(null, null, null, page, size),
                    "TC-UNIT-ADM-21 bước " + (i + 1) + ": page=" + page + ", size=" + size);
        }
        verifyNoInteractions(announcements);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-22: Hành vi: list và summary — điều kiện bộ lọc có hoa/thường và khoảng trắng, type ngoài allowlist → kết quả bộ lọc được chuẩn hóa, trả trang rỗng và summary cộng đủ mọi trạng thái")
    void listingNormalizesFiltersAndSummaryCountsAllStates() {
        var service = service();

        // Bước 1: bộ lọc chuẩn hóa (trims + lowercase) vẫn truy vấn đúng giá trị chuẩn
        when(announcements.findAdminPage(eq(AnnouncementStatus.DRAFT), eq("SYSTEM"), eq("News"), any()))
                .thenAnswer(i -> Page.empty(i.getArgument(3)));
        assertTrue(service.list(AnnouncementStatus.DRAFT, " system ", " News ", 0, 10).isEmpty(), "TC-UNIT-ADM-22 bước 1");

        // Bước 2: type ngoài allowlist -> 400
        assertThrows(BadRequestException.class, () -> service.list(null, "other", null, 0, 10), "TC-UNIT-ADM-22 bước 2");

        // Bước 3: summary tổng hợp đủ ba trạng thái
        when(announcements.countByStatus(AnnouncementStatus.DRAFT)).thenReturn(2L);
        when(announcements.countByStatus(AnnouncementStatus.PUBLISHED)).thenReturn(3L);
        when(announcements.countByStatus(AnnouncementStatus.CANCELLED)).thenReturn(1L);
        assertEquals(java.util.Map.of("total", 6L, "draft", 2L, "published", 3L, "cancelled", 1L), service.summary(),
                "TC-UNIT-ADM-22 bước 3");
    }
}
