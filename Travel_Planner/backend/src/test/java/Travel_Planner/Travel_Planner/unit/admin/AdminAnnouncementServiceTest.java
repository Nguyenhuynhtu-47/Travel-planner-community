package Travel_Planner.Travel_Planner.unit.admin;

import Travel_Planner.Travel_Planner.model.SystemAnnouncement;
import Travel_Planner.Travel_Planner.model.enums.AnnouncementStatus;
import Travel_Planner.Travel_Planner.repository.SystemAnnouncementRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.NotificationPushListener.AnnouncementEvent;
import Travel_Planner.Travel_Planner.service.impl.AdminAnnouncementServiceImpl;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAnnouncementServiceTest {
    @Mock private SystemAnnouncementRepository announcements;
    @Mock private UserRepository users;
    @Mock private AuditLogService audit;
    @Mock private ApplicationEventPublisher events;

    @Test
    void publishingAnnouncementEmitsEventForTheAfterCommitListener() {
        SystemAnnouncement announcement = SystemAnnouncement.builder()
                .announcementId(9L)
                .title("Thông báo hệ thống")
                .body("Nội dung quan trọng")
                .status(AnnouncementStatus.DRAFT)
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(announcement));
        AdminAnnouncementServiceImpl service = new AdminAnnouncementServiceImpl(
                announcements, users, audit, events);

        service.publish(9L, "admin");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        AnnouncementEvent push = assertInstanceOf(AnnouncementEvent.class, event.getValue());
        assertEquals(9L, push.announcementId());
        assertEquals("Thông báo hệ thống", push.title());
    }

    @Test
    void scheduledAnnouncementIsPublishedOnceWhenItsTimeArrives() {
        SystemAnnouncement announcement = SystemAnnouncement.builder()
                .announcementId(10L)
                .title("Thông báo theo lịch")
                .body("Nội dung")
                .status(AnnouncementStatus.DRAFT)
                .publishedAt(LocalDateTime.now().minusMinutes(1))
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        when(announcements.findExpiredForUpdate(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of());
        when(announcements.findScheduledForUpdate(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(announcement));
        AdminAnnouncementServiceImpl service = new AdminAnnouncementServiceImpl(
                announcements, users, audit, events);

        service.synchronizeLifecycle();

        assertEquals(AnnouncementStatus.PUBLISHED, announcement.getStatus());
        verify(events).publishEvent(org.mockito.ArgumentMatchers.any(AnnouncementEvent.class));
    }

    @Test
    void expiredAnnouncementIsCancelledBeforeScheduledPublication() {
        SystemAnnouncement announcement = SystemAnnouncement.builder()
                .announcementId(11L)
                .title("Thông báo hết hạn")
                .body("Nội dung")
                .status(AnnouncementStatus.DRAFT)
                .publishedAt(LocalDateTime.now().minusMinutes(2))
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .build();
        when(announcements.findExpiredForUpdate(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(announcement));
        when(announcements.findScheduledForUpdate(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of());
        AdminAnnouncementServiceImpl service = new AdminAnnouncementServiceImpl(
                announcements, users, audit, events);

        service.synchronizeLifecycle();

        assertEquals(AnnouncementStatus.CANCELLED, announcement.getStatus());
    }

    private AdminAnnouncementServiceImpl service() { return new AdminAnnouncementServiceImpl(announcements, users, audit, events); }
    private SaveAnnouncementRequest request() {
        var request = new SaveAnnouncementRequest(); request.setTitle("  News  "); request.setBody("  Details  "); return request;
    }
    private SystemAnnouncement draft() {
        return SystemAnnouncement.builder().announcementId(9L).title("News").body("Details").status(AnnouncementStatus.DRAFT).build();
    }
    @Test void createsTrimmedDraftWithActorAndStrictAuditWithoutSendingPush() {
        var admin = User.builder().userId(1).username("admin").build();
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(announcements.save(any())).thenAnswer(i -> {SystemAnnouncement a=i.getArgument(0);a.setAnnouncementId(9L);return a;});
        var result=service().create(request(),"admin");
        assertEquals("DRAFT",result.getStatus());assertEquals("News",result.getTitle());assertEquals("Details",result.getBody());
        assertEquals("admin",result.getCreatedBy());assertEquals("SYSTEM",result.getType());
        var command=ArgumentCaptor.forClass(AuditCommand.class);verify(audit).logStrictAction(command.capture());
        assertEquals(AuditActionType.ANNOUNCEMENT_CREATE,command.getValue().getActionType());
        assertEquals("9",command.getValue().getTargetId()); verifyNoInteractions(events);
    }
    @Test void validationRejectsBlankOversizedAndInvalidTimeWindowsBeforePersistence() {
        var service=service(); var request=request();
        request.setTitle(null);assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setTitle(" ");assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setTitle("x".repeat(161));assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setTitle("News");request.setBody(null);assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setBody(" ");assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setBody("x".repeat(10001));assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setBody("Details");request.setPublishedAt(LocalDateTime.MIN);
        assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        request.setPublishedAt(LocalDateTime.MAX);request.setExpiresAt(LocalDateTime.MAX);
        assertThrows(BadRequestException.class,()->service.create(request,"admin"));
        verifyNoInteractions(users,announcements,audit,events);
    }
    @Test void missingAdminOrAnnouncementDoesNotEmitEvents() {
        assertThrows(ResourceNotFoundException.class,()->service().create(request(),"missing"));
        assertThrows(ResourceNotFoundException.class,()->service().get(9L));
        assertThrows(ResourceNotFoundException.class,()->service().update(9L,request(),"admin"));
        assertThrows(ResourceNotFoundException.class,()->service().publish(9L,"admin"));
        assertThrows(ResourceNotFoundException.class,()->service().cancel(9L,"admin"));
        verifyNoInteractions(events,audit);
    }
    @Test void updateOnlyChangesDraftAndCancellationNeverSendsPush() {
        var a=draft();when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(a));
        var request=request();request.setPublishedAt(LocalDateTime.MAX.minusDays(1));request.setExpiresAt(LocalDateTime.MAX);
        service().update(9L,request,"admin");assertEquals("News",a.getTitle());assertEquals(LocalDateTime.MAX,a.getExpiresAt());
        a.setStatus(AnnouncementStatus.PUBLISHED);
        assertThrows(BadRequestException.class,()->service().update(9L,request,"admin"));
        service().cancel(9L,"admin");assertEquals(AnnouncementStatus.CANCELLED,a.getStatus());
        assertThrows(BadRequestException.class,()->service().cancel(9L,"admin"));verifyNoInteractions(events);
    }
    @Test void publicationRejectsExpiredOrAlreadyPublishedBeforeAuditOrPush() {
        var a=draft();a.setExpiresAt(LocalDateTime.MIN);
        when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(a));
        assertThrows(BadRequestException.class,()->service().publish(9L,"admin"));
        a.setExpiresAt(null);a.setStatus(AnnouncementStatus.PUBLISHED);
        assertThrows(BadRequestException.class,()->service().publish(9L,"admin"));verifyNoInteractions(audit,events);
    }
    @ParameterizedTest @CsvSource({"-1,10","0,0","0,51"})
    void invalidPaginationNeverRunsLifecycle(int page,int size) {
        assertThrows(BadRequestException.class,()->service().list(null,null,null,page,size));verifyNoInteractions(announcements);
    }
    @Test void listingNormalizesFiltersAndSummaryCountsAllStatesAfterLifecycle() {
        when(announcements.findAdminPage(eq(AnnouncementStatus.DRAFT),eq("SYSTEM"),eq("News"),any())).thenAnswer(i->Page.empty(i.getArgument(3)));
        assertTrue(service().list(AnnouncementStatus.DRAFT," system "," News ",0,10).isEmpty());
        assertThrows(BadRequestException.class,()->service().list(null,"other",null,0,10));
        when(announcements.countByStatus(AnnouncementStatus.DRAFT)).thenReturn(2L);
        when(announcements.countByStatus(AnnouncementStatus.PUBLISHED)).thenReturn(3L);
        when(announcements.countByStatus(AnnouncementStatus.CANCELLED)).thenReturn(1L);
        assertEquals(java.util.Map.of("total",6L,"draft",2L,"published",3L,"cancelled",1L),service().summary());
    }
    @Test void strictAuditFailurePreventsPublicationEvent() {
        var a=draft();when(announcements.findByIdForUpdate(9L)).thenReturn(Optional.of(a));
        doThrow(new IllegalStateException("audit unavailable")).when(audit).logStrictAction(any());
        assertThrows(IllegalStateException.class,()->service().publish(9L,"admin"));verifyNoInteractions(events);
        // Rollback of the managed entity is verified by MySQL tests, not by these mocks.
    }
}
