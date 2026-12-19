package Travel_Planner.Travel_Planner.api.community;

import Travel_Planner.Travel_Planner.dto.request.CreatePostCommentRequest;
import Travel_Planner.Travel_Planner.dto.request.CreatePostRequest;
import Travel_Planner.Travel_Planner.dto.request.ModeratePostRequest;
import Travel_Planner.Travel_Planner.dto.request.ResolveReportRequest;
import Travel_Planner.Travel_Planner.model.enums.MediaAssetStatus;
import Travel_Planner.Travel_Planner.model.enums.ReportStatus;
import Travel_Planner.Travel_Planner.controller.*;
import Travel_Planner.Travel_Planner.security.*;
import Travel_Planner.Travel_Planner.service.UserSessionService;
import Travel_Planner.Travel_Planner.service.SystemSettingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.mock.web.MockServletContext;
import javax.sql.DataSource;

import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.PostVisibility;
import Travel_Planner.Travel_Planner.service.MessagingService;
import Travel_Planner.Travel_Planner.service.PostService;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** BR-15/BR-16 — hợp đồng HTTP của cộng đồng: feed, bài viết, bình luận, kiểm duyệt, báo cáo, media. */
class CommunityControllerApiTest {

    private AnnotationConfigWebApplicationContext context;
    private ObjectMapper objectMapper;
    private PostService postService;
    private MessagingService messagingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // Plain MVC + production security chain; no Boot/JPA/datasource. Safety assert giữ nguyên.
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(HttpFixture.class);
        context.refresh();
        assertTrue(context.getBeansOfType(DataSource.class).isEmpty());
        objectMapper = context.getBean(ObjectMapper.class);
        postService = context.getBean(PostService.class);
        messagingService = context.getBean(MessagingService.class);
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void closeContext() {
        if (context != null) context.close();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({SecurityConfig.class, CommunityPostController.class, AdminCommunityController.class,
            ConversationController.class, JwtAuthenticationFilter.class, MaintenanceModeFilter.class,
            Travel_Planner.Travel_Planner.exception.GlobalExceptionHandler.class})
    static class HttpFixture {
        @Bean PostService postService() { return mock(PostService.class); }
        @Bean MessagingService messagingService() { return mock(MessagingService.class); }
        @Bean JwtTokenProvider tokenProvider() { return mock(JwtTokenProvider.class); }
        @Bean UserDetailsServiceImpl userDetailsService() { return mock(UserDetailsServiceImpl.class); }
        @Bean UserSessionService sessionService() { return mock(UserSessionService.class); }
        @Bean SystemSettingService settings() { return mock(SystemSettingService.class); }
    }

    private static final String ADMIN = "admin_user";
    private static final String USER = "traveller_an";

    private static PageResponse<PostResponse> postPage(PostResponse... items) {
        return PageResponse.<PostResponse>builder().content(List.of(items)).pageNumber(0).pageSize(10)
                .totalElements(items.length).totalPages(1).last(true).build();
    }

    @Test
    @DisplayName("TC-API-COMM-01: GET /api/community/feed — khách không token vẫn xem được feed công khai kèm media và phân trang")
    void publicFeedAccessibleWithoutToken() throws Exception {
        PostResponse post = PostResponse.builder().postId(10L).content("Bình minh trên biển Mỹ Khê")
                .author(PostAuthorResponse.builder().userId(1).handle("test_user").fullName("Test User").build())
                .mediaUrls(List.of("https://res.cloudinary.com/beach.jpg"))
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
        when(postService.getPublicFeed(0, 10, null)).thenReturn(postPage(post));

        mockMvc.perform(get("/api/community/feed?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].postId").value(10))
                .andExpect(jsonPath("$.content[0].content").value("Bình minh trên biển Mỹ Khê"))
                .andExpect(jsonPath("$.content[0].mediaUrls[0]").value("https://res.cloudinary.com/beach.jpg"));
    }

    @Test
    @DisplayName("TC-API-COMM-02: Luồng tương tác của người dùng đã đăng nhập — đăng bài 201, thích 200, bình luận 201, tổng tin chưa đọc 200; tất cả gắn đúng principal")
    void authenticatedUserInteractionFlow() throws Exception {
        // Bước 1: tạo bài -> 201 + body
        when(postService.createPost(any(CreatePostRequest.class), eq(USER))).thenReturn(
                PostResponse.builder().postId(20L).content("Du lịch Hội An")
                        .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build());
        mockMvc.perform(post("/api/community/posts").with(user(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CreatePostRequest.builder()
                                .content("Du lịch Hội An").visibility(PostVisibility.PUBLIC)
                                .mediaAssetIds(List.of(101L)).build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.postId").value(20))
                .andExpect(jsonPath("$.content").value("Du lịch Hội An"));

        // Bước 2: thích bài -> 200, service nhận đúng username
        mockMvc.perform(post("/api/community/posts/20/likes").with(user(USER)))
                .andExpect(status().isOk());
        verify(postService).likePost(20L, USER);

        // Bước 3: bình luận -> 201 + commentId
        when(postService.addComment(eq(20L), any(CreatePostCommentRequest.class), eq(USER))).thenReturn(
                PostCommentResponse.builder().commentId(30L).postId(20L).content("Thích bài viết này!").build());
        mockMvc.perform(post("/api/community/posts/20/comments").with(user(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePostCommentRequest("Thích bài viết này!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentId").value(30))
                .andExpect(jsonPath("$.content").value("Thích bài viết này!"));

        // Bước 4: tổng số tin chưa đọc của hội thoại
        when(messagingService.totalUnread(USER)).thenReturn(7L);
        mockMvc.perform(get("/api/conversations/unread-total").with(user(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUnread").value(7));
    }

    @Test
    @DisplayName("TC-API-COMM-03: Endpoint bình luận tách trang — root tự phân trang riêng, reply của root phân trang riêng giữ parent/root id")
    void commentThreadPaginationEndpoints() throws Exception {
        // Bước 1: trang root
        PostCommentResponse root = PostCommentResponse.builder().commentId(30L).postId(20L)
                .content("Gốc").replyCount(2).build();
        when(postService.getCommentRoots(20L, 0, 20, USER)).thenReturn(
                PageResponse.<PostCommentResponse>builder().content(List.of(root)).pageNumber(0).pageSize(20)
                        .totalElements(1).totalPages(1).last(true).build());
        mockMvc.perform(get("/api/community/posts/20/comments/roots?page=0&size=20").with(user(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].commentId").value(30))
                .andExpect(jsonPath("$.content[0].replyCount").value(2));

        // Bước 2: trang reply của root 30
        PostCommentResponse reply = PostCommentResponse.builder().commentId(31L).postId(20L)
                .content("Trả lời").parentCommentId(30L).rootCommentId(30L).build();
        when(postService.getCommentReplies(20L, 30L, 1, 20, USER)).thenReturn(
                PageResponse.<PostCommentResponse>builder().content(List.of(reply)).pageNumber(1).pageSize(20)
                        .totalElements(21).totalPages(2).last(true).build());
        mockMvc.perform(get("/api/community/posts/20/comments/30/replies?page=1&size=20").with(user(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].parentCommentId").value(30))
                .andExpect(jsonPath("$.content[0].rootCommentId").value(30))
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    @DisplayName("TC-API-COMM-04: Admin đọc danh sách và chi tiết bài kiểm duyệt — danh sách phân trang theo trạng thái, chi tiết giữ lý do kiểm duyệt")
    void adminPostListAndDetail() throws Exception {
        // Bước 1: danh sách theo trạng thái
        when(postService.getAdminPosts(eq(PostStatus.ACTIVE), eq(0), eq(20))).thenReturn(
                postPage(PostResponse.builder().postId(1L).content("Nội dung bài viết")
                        .status(PostStatus.ACTIVE).build()));
        mockMvc.perform(get("/api/admin/community/posts?status=ACTIVE&page=0&size=20").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].postId").value(1))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));

        // Bước 2: chi tiết kèm lý do kiểm duyệt
        when(postService.getAdminPostById(eq(5L), eq(ADMIN))).thenReturn(
                PostResponse.builder().postId(5L).content("Chi tiết bài viết").status(PostStatus.HIDDEN)
                        .moderationReason("Vi phạm tiêu chuẩn").build());
        mockMvc.perform(get("/api/admin/community/posts/5").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postId").value(5))
                .andExpect(jsonPath("$.moderationReason").value("Vi phạm tiêu chuẩn"));
    }

    @Test
    @DisplayName("TC-API-COMM-05: RBAC BR-16 — admin PATCH moderate đổi trạng thái + lý do; user thường bị 403 cả khi đọc danh sách lẫn kiểm duyệt")
    void moderationEndpointRbacMatrix() throws Exception {
        // Bước 1: admin moderate thành công
        when(postService.moderatePost(eq(5L), any(ModeratePostRequest.class), eq(ADMIN))).thenReturn(
                PostResponse.builder().postId(5L).status(PostStatus.HIDDEN).moderationReason("Quảng cáo spam").build());
        mockMvc.perform(patch("/api/admin/community/posts/5/moderate").with(user(ADMIN).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ModeratePostRequest(PostStatus.HIDDEN, "Quảng cáo spam"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"))
                .andExpect(jsonPath("$.moderationReason").value("Quảng cáo spam"));

        // Bước 2: user thường gọi moderate -> 403 (không chạm service)
        mockMvc.perform(patch("/api/admin/community/posts/20/moderate").with(user("regular_user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ModeratePostRequest(PostStatus.HIDDEN, "Vi phạm tiêu chuẩn cộng đồng"))))
                .andExpect(status().isForbidden());

        // Bước 3: user thường đọc danh sách admin -> 403
        mockMvc.perform(get("/api/admin/community/posts").with(user("regular_user").roles("USER")))
                .andExpect(status().isForbidden());
        verify(postService, never()).moderatePost(eq(20L), any(), eq("regular_user"));
    }

    @Test
    @DisplayName("TC-API-COMM-06: DELETE purge — admin xóa vĩnh viễn bài trả 204 và service nhận đúng cặp id/admin")
    void adminPurgePost() throws Exception {
        mockMvc.perform(delete("/api/admin/community/posts/5/purge").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isNoContent());
        verify(postService).purgePost(5L, ADMIN);
    }

    @Test
    @DisplayName("TC-API-COMM-07: Vòng đời báo cáo qua API — danh sách theo trạng thái, chi tiết, resolve qua query param lẫn JSON body đều về RESOLVED")
    void reportAdminEndpoints() throws Exception {
        // Bước 1: danh sách report PENDING
        when(postService.getAdminReports(eq(ReportStatus.PENDING), eq(0), eq(20))).thenReturn(
                PageResponse.<PostReportResponse>builder().content(List.of(PostReportResponse.builder()
                                .reportId(10L).postId(5L).reason("Spam").status(ReportStatus.PENDING)
                                .createdAt(LocalDateTime.now()).build()))
                        .pageNumber(0).pageSize(20).totalElements(1).totalPages(1).last(true).build());
        mockMvc.perform(get("/api/admin/community/reports?status=PENDING&page=0&size=20").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reportId").value(10))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));

        // Bước 2: chi tiết report
        when(postService.getAdminReportById(eq(10L), eq(ADMIN))).thenReturn(PostReportResponse.builder()
                .reportId(10L).postId(5L).reason("Lừa đảo").status(ReportStatus.PENDING).build());
        mockMvc.perform(get("/api/admin/community/reports/10").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(10))
                .andExpect(jsonPath("$.reason").value("Lừa đảo"));

        // Bước 3+4: resolve qua query param và qua JSON body — cùng kết quả
        when(postService.resolveReport(eq(10L), eq(ReportStatus.RESOLVED), isNull(), eq(ADMIN))).thenReturn(
                PostReportResponse.builder().reportId(10L).postId(5L).status(ReportStatus.RESOLVED).build());
        mockMvc.perform(patch("/api/admin/community/reports/10/resolve?resolution=RESOLVED").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        mockMvc.perform(patch("/api/admin/community/reports/10/resolve").with(user(ADMIN).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ResolveReportRequest.builder().resolution(ReportStatus.RESOLVED).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    @DisplayName("TC-API-COMM-08: Quản trị media — GET /api/admin/media-assets trả danh sách kèm trạng thái DELETING; POST retry trả 200 và gọi đúng asset")
    void mediaAdminEndpoints() throws Exception {
        when(postService.getAdminMediaAssets(eq(null), eq(false), eq(0), eq(20))).thenReturn(
                PageResponse.<MediaAssetResponse>builder().content(List.of(MediaAssetResponse.builder()
                                .mediaAssetId(99L).secureUrl("https://cloudinary.com/test.jpg")
                                .status(MediaAssetStatus.DELETING).retryCount(1).build()))
                        .pageNumber(0).pageSize(20).totalElements(1).totalPages(1).last(true).build());
        mockMvc.perform(get("/api/admin/media-assets").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].mediaAssetId").value(99))
                .andExpect(jsonPath("$.content[0].status").value("DELETING"));

        mockMvc.perform(post("/api/admin/media-assets/99/retry").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk());
        verify(postService).retryMediaAsset(99L, ADMIN);
    }
}
