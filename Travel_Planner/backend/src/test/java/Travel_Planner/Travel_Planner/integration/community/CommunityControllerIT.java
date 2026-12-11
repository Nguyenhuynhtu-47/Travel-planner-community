package Travel_Planner.Travel_Planner.integration.community;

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
import org.junit.jupiter.api.TestInfo;
import org.springframework.context.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.mock.web.MockServletContext;
import javax.sql.DataSource;
import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.PostVisibility;
import Travel_Planner.Travel_Planner.service.MessagingService;
import Travel_Planner.Travel_Planner.service.PostService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CommunityControllerIT {

    private AnnotationConfigWebApplicationContext context;
    private ObjectMapper objectMapper;
    private PostService postService;
    private MessagingService messagingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp(TestInfo testInfo) {
        // Plain MVC + the production security chain; no Boot, JPA or datasource auto-configuration.
        // Database safety customizers remain intact for every Boot/database test.
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(HttpFixture.class);
        context.refresh();
        assertTrue(context.getBeansOfType(DataSource.class).isEmpty());
        objectMapper = context.getBean(ObjectMapper.class);
        postService = context.getBean(PostService.class);
        messagingService = context.getBean(MessagingService.class);
        var builder = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity());
        var identity = testInfo.getTestMethod().orElseThrow().getAnnotation(WithMockUser.class);
        if (identity != null) {
            builder.defaultRequest(get("/").with(user(identity.username()).roles(identity.roles())));
        }
        mockMvc = builder.build();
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

    @Test
    @DisplayName("GET /api/community/feed is publicly accessible without token")
    void getPublicFeed_publicAccess_success() throws Exception {
        PostAuthorResponse author = PostAuthorResponse.builder()
                .userId(1)
                .handle("test_user")
                .fullName("Test User")
                .build();

        PostResponse post = PostResponse.builder()
                .postId(10L)
                .content("Bình minh trên biển Mỹ Khê")
                .author(author)
                .mediaUrls(List.of("https://res.cloudinary.com/beach.jpg"))
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        PageResponse<PostResponse> pageResponse = PageResponse.<PostResponse>builder()
                .content(List.of(post))
                .pageNumber(0)
                .pageSize(10)
                .totalElements(1)
                .totalPages(1)
                .last(true)
                .build();

        when(postService.getPublicFeed(0, 10, null)).thenReturn(pageResponse);

        mockMvc.perform(get("/api/community/feed?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].postId").value(10))
                .andExpect(jsonPath("$.content[0].content").value("Bình minh trên biển Mỹ Khê"))
                .andExpect(jsonPath("$.content[0].mediaUrls[0]").value("https://res.cloudinary.com/beach.jpg"));
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("GET /api/conversations/unread-total returns aggregated unread count")
    void getUnreadTotal_authenticated_success() throws Exception {
        when(messagingService.totalUnread("traveller_an")).thenReturn(7L);

        mockMvc.perform(get("/api/conversations/unread-total"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUnread").value(7));
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("POST /api/community/posts creates new post")
    void createPost_authenticated_success() throws Exception {
        CreatePostRequest request = CreatePostRequest.builder()
                .content("Du lịch Hội An")
                .visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(101L))
                .build();

        PostResponse response = PostResponse.builder()
                .postId(20L)
                .content("Du lịch Hội An")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();

        when(postService.createPost(any(CreatePostRequest.class), eq("traveller_an"))).thenReturn(response);

        mockMvc.perform(post("/api/community/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.postId").value(20))
                .andExpect(jsonPath("$.content").value("Du lịch Hội An"));
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("POST /api/community/posts/{id}/likes likes post")
    void likePost_authenticated_success() throws Exception {
        mockMvc.perform(post("/api/community/posts/20/likes"))
                .andExpect(status().isOk());

        verify(postService).likePost(20L, "traveller_an");
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("POST /api/community/posts/{id}/comments adds comment")
    void addComment_authenticated_success() throws Exception {
        CreatePostCommentRequest request = new CreatePostCommentRequest("Thích bài viết này!");

        PostCommentResponse response = PostCommentResponse.builder()
                .commentId(30L)
                .postId(20L)
                .content("Thích bài viết này!")
                .build();

        when(postService.addComment(eq(20L), any(CreatePostCommentRequest.class), eq("traveller_an"))).thenReturn(response);

        mockMvc.perform(post("/api/community/posts/20/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentId").value(30))
                .andExpect(jsonPath("$.content").value("Thích bài viết này!"));
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("GET community post replies uses a separately paginated thread endpoint")
    void getPostCommentReplies_authenticated_success() throws Exception {
        PostCommentResponse reply = PostCommentResponse.builder()
                .commentId(31L)
                .postId(20L)
                .content("Trả lời")
                .parentCommentId(30L)
                .rootCommentId(30L)
                .build();
        PageResponse<PostCommentResponse> response = PageResponse.<PostCommentResponse>builder()
                .content(List.of(reply))
                .pageNumber(1)
                .pageSize(20)
                .totalElements(21)
                .totalPages(2)
                .last(true)
                .build();
        when(postService.getCommentReplies(20L, 30L, 1, 20, "traveller_an"))
                .thenReturn(response);

        mockMvc.perform(get("/api/community/posts/20/comments/30/replies?page=1&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].parentCommentId").value(30))
                .andExpect(jsonPath("$.content[0].rootCommentId").value(30))
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    @WithMockUser(username = "traveller_an")
    @DisplayName("GET community post comment roots has its own paginated endpoint")
    void getPostCommentRoots_authenticated_success() throws Exception {
        PostCommentResponse root = PostCommentResponse.builder()
                .commentId(30L)
                .postId(20L)
                .content("Gốc")
                .replyCount(2)
                .build();
        PageResponse<PostCommentResponse> response = PageResponse.<PostCommentResponse>builder()
                .content(List.of(root))
                .pageNumber(0)
                .pageSize(20)
                .totalElements(1)
                .totalPages(1)
                .last(true)
                .build();
        when(postService.getCommentRoots(20L, 0, 20, "traveller_an")).thenReturn(response);

        mockMvc.perform(get("/api/community/posts/20/comments/roots?page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].commentId").value(30))
                .andExpect(jsonPath("$.content[0].replyCount").value(2));
    }

    @Test
    @WithMockUser(username = "regular_user", roles = {"USER"})
    @DisplayName("PATCH /api/admin/community/posts/{id}/moderate forbids non-admin users")
    void moderatePost_nonAdmin_forbidden() throws Exception {
        ModeratePostRequest request = new ModeratePostRequest(PostStatus.HIDDEN, "Vi phạm tiêu chuẩn cộng đồng");

        mockMvc.perform(patch("/api/admin/community/posts/20/moderate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("GET /api/admin/community/posts returns paginated posts for admin")
    void getPosts_admin_success() throws Exception {
        PostResponse post = PostResponse.builder()
                .postId(1L)
                .content("Nội dung bài viết")
                .status(PostStatus.ACTIVE)
                .build();
        PageResponse<PostResponse> pageResponse = PageResponse.<PostResponse>builder()
                .content(List.of(post))
                .pageNumber(0)
                .pageSize(20)
                .totalElements(1)
                .totalPages(1)
                .last(true)
                .build();

        when(postService.getAdminPosts(eq(PostStatus.ACTIVE), eq(0), eq(20))).thenReturn(pageResponse);

        mockMvc.perform(get("/api/admin/community/posts?status=ACTIVE&page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].postId").value(1))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(username = "regular_user", roles = {"USER"})
    @DisplayName("GET /api/admin/community/posts blocks regular user with 403")
    void getPosts_regularUser_forbidden() throws Exception {
        mockMvc.perform(get("/api/admin/community/posts"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("GET /api/admin/community/posts/{id} returns post detail for admin")
    void getPostById_admin_success() throws Exception {
        PostResponse post = PostResponse.builder()
                .postId(5L)
                .content("Chi tiết bài viết")
                .status(PostStatus.HIDDEN)
                .moderationReason("Vi phạm tiêu chuẩn")
                .build();

        when(postService.getAdminPostById(eq(5L), eq("admin_user"))).thenReturn(post);

        mockMvc.perform(get("/api/admin/community/posts/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postId").value(5))
                .andExpect(jsonPath("$.moderationReason").value("Vi phạm tiêu chuẩn"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("PATCH /api/admin/community/posts/{id}/moderate updates post status and reason")
    void moderatePost_admin_success() throws Exception {
        ModeratePostRequest request = new ModeratePostRequest(PostStatus.HIDDEN, "Quảng cáo spam");
        PostResponse response = PostResponse.builder()
                .postId(5L)
                .status(PostStatus.HIDDEN)
                .moderationReason("Quảng cáo spam")
                .build();

        when(postService.moderatePost(eq(5L), any(ModeratePostRequest.class), eq("admin_user"))).thenReturn(response);

        mockMvc.perform(patch("/api/admin/community/posts/5/moderate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"))
                .andExpect(jsonPath("$.moderationReason").value("Quảng cáo spam"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("DELETE /api/admin/community/posts/{id}/purge permanently purges post")
    void purgePost_admin_success() throws Exception {
        mockMvc.perform(delete("/api/admin/community/posts/5/purge"))
                .andExpect(status().isNoContent());

        verify(postService).purgePost(5L, "admin_user");
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("GET /api/admin/community/reports returns paginated reports")
    void getReports_admin_success() throws Exception {
        PostReportResponse report = PostReportResponse.builder()
                .reportId(10L)
                .postId(5L)
                .reason("Spam")
                .status(ReportStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        PageResponse<PostReportResponse> pageResponse = PageResponse.<PostReportResponse>builder()
                .content(List.of(report))
                .pageNumber(0)
                .pageSize(20)
                .totalElements(1)
                .totalPages(1)
                .last(true)
                .build();

        when(postService.getAdminReports(eq(ReportStatus.PENDING), eq(0), eq(20))).thenReturn(pageResponse);

        mockMvc.perform(get("/api/admin/community/reports?status=PENDING&page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reportId").value(10))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("GET /api/admin/community/reports/{id} returns report detail")
    void getReportById_admin_success() throws Exception {
        PostReportResponse report = PostReportResponse.builder()
                .reportId(10L)
                .postId(5L)
                .reason("Lừa đảo")
                .status(ReportStatus.PENDING)
                .build();

        when(postService.getAdminReportById(eq(10L), eq("admin_user"))).thenReturn(report);

        mockMvc.perform(get("/api/admin/community/reports/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(10))
                .andExpect(jsonPath("$.reason").value("Lừa đảo"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("PATCH /api/admin/community/reports/{id}/resolve via query parameter")
    void resolveReport_viaQueryParam_success() throws Exception {
        PostReportResponse report = PostReportResponse.builder()
                .reportId(10L)
                .postId(5L)
                .status(ReportStatus.RESOLVED)
                .build();

        when(postService.resolveReport(eq(10L), eq(ReportStatus.RESOLVED), isNull(), eq("admin_user")))
                .thenReturn(report);

        mockMvc.perform(patch("/api/admin/community/reports/10/resolve?resolution=RESOLVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("PATCH /api/admin/community/reports/{id}/resolve via JSON request body")
    void resolveReport_viaJsonBody_success() throws Exception {
        ResolveReportRequest body = ResolveReportRequest.builder()
                .resolution(ReportStatus.RESOLVED)
                .build();
        PostReportResponse report = PostReportResponse.builder()
                .reportId(10L)
                .postId(5L)
                .status(ReportStatus.RESOLVED)
                .build();

        when(postService.resolveReport(eq(10L), eq(ReportStatus.RESOLVED), isNull(), eq("admin_user")))
                .thenReturn(report);

        mockMvc.perform(patch("/api/admin/community/reports/10/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("GET /api/admin/media-assets returns media assets list")
    void getMediaAssets_admin_success() throws Exception {
        MediaAssetResponse asset = MediaAssetResponse.builder()
                .mediaAssetId(99L)
                .secureUrl("https://cloudinary.com/test.jpg")
                .status(MediaAssetStatus.DELETING)
                .retryCount(1)
                .build();
        PageResponse<MediaAssetResponse> pageResponse = PageResponse.<MediaAssetResponse>builder()
                .content(List.of(asset))
                .pageNumber(0)
                .pageSize(20)
                .totalElements(1)
                .totalPages(1)
                .last(true)
                .build();

        when(postService.getAdminMediaAssets(eq(null), eq(false), eq(0), eq(20))).thenReturn(pageResponse);

        mockMvc.perform(get("/api/admin/media-assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].mediaAssetId").value(99))
                .andExpect(jsonPath("$.content[0].status").value("DELETING"));
    }

    @Test
    @WithMockUser(username = "admin_user", roles = {"ADMIN"})
    @DisplayName("POST /api/admin/media-assets/{id}/retry triggers retry for media asset")
    void retryMediaAsset_admin_success() throws Exception {
        mockMvc.perform(post("/api/admin/media-assets/99/retry"))
                .andExpect(status().isOk());

        verify(postService).retryMediaAsset(99L, "admin_user");
    }
}
