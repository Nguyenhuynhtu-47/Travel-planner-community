package Travel_Planner.Travel_Planner.unit.community;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.MediaCleanupService;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.PostServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommunityPostServiceTest {

    private static ContentObject postObject(Post post, long objectId) {
        ContentObject object = new ContentObject(ContentObjectType.POST);
        object.setObjectId(objectId);
        object.setPost(post);
        return object;
    }

    @Mock
    private PostRepository postRepository;
    @Mock
    private MediaAssetRepository mediaAssetRepository;
    @Mock
    private PostMediaRepository postMediaRepository;
    @Mock
    private PostLikeRepository postLikeRepository;
    @Mock
    private CommentRepository postCommentRepository;
    @Mock
    private PostReportRepository postReportRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ItineraryRepository itineraryRepository;
    @Mock
    private FriendshipRepository friendshipRepository;
    @Mock
    private SocialNotificationService socialNotifications;
    @Mock
    private AuditLogService auditLogService;

    private PostServiceImpl postService;

    private User activeUser;
    private User inactiveUser;
    private User otherUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        lenient().when(postRepository.findById(anyLong())).thenAnswer(invocation ->
                postRepository.findByIdWithDetails(invocation.getArgument(0)));
        postService = new PostServiceImpl(
                postRepository,
                mediaAssetRepository,
                postMediaRepository,
                postLikeRepository,
                postCommentRepository,
                postReportRepository,
                userRepository,
                itineraryRepository,
                friendshipRepository,
                null,
                socialNotifications,
                auditLogService
        );

        activeUser = User.builder()
                .userId(1)
                .username("active_user")
                .handle("active_u")
                .fullName("Active User")
                .status(UserStatus.ACTIVE)
                .role(Role.USER)
                .build();

        inactiveUser = User.builder()
                .userId(2)
                .username("inactive_user")
                .handle("inactive_u")
                .fullName("Inactive User")
                .status(UserStatus.INACTIVE)
                .role(Role.USER)
                .build();

        otherUser = User.builder()
                .userId(3)
                .username("other_user")
                .handle("other_u")
                .fullName("Other User")
                .status(UserStatus.ACTIVE)
                .role(Role.USER)
                .build();

        adminUser = User.builder()
                .userId(99)
                .username("admin_user")
                .handle("admin_u")
                .fullName("Admin")
                .status(UserStatus.ACTIVE)
                .role(Role.ADMIN)
                .build();
    }

    @Test
    @DisplayName("Moderation locks and saves the existing post before notifying about a removal transition")
    void moderatePostPublishesTransitionAfterSuccessfulStateChange() {
        Post post = new Post();
        post.setPostId(501L);
        post.setAuthor(activeUser);
        post.setStatus(PostStatus.ACTIVE);
        post.setVisibility(PostVisibility.PUBLIC);
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(post));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(501L)).thenReturn(List.of());

        postService.moderatePost(501L, ModeratePostRequest.builder()
                .status(PostStatus.HIDDEN).moderationReason("policy").build(), "admin_user");

        verify(socialNotifications).postModerationTransition(eq(post), any(User.class),
                eq(PostStatus.ACTIVE), eq(PostStatus.HIDDEN), anyString());
        assertEquals(PostStatus.HIDDEN, post.getStatus());
    }

    @Test
    @DisplayName("Admin can reject a pending post and preserve the moderation reason")
    void moderatePostCanRejectPendingPost() {
        Post post = Post.builder()
                .postId(503L)
                .author(activeUser)
                .status(PostStatus.PENDING)
                .visibility(PostVisibility.PUBLIC)
                .build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postRepository.findByIdForUpdate(503L)).thenReturn(Optional.of(post));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(503L)).thenReturn(List.of());

        postService.moderatePost(503L, ModeratePostRequest.builder()
                .status(PostStatus.REJECTED).moderationReason("Thiếu nguồn ảnh").build(), "admin_user");

        assertEquals(PostStatus.REJECTED, post.getStatus());
        assertEquals("Thiếu nguồn ảnh", post.getModerationReason());
        verify(socialNotifications).postModerationTransition(eq(post), any(User.class),
                eq(PostStatus.PENDING), eq(PostStatus.REJECTED), eq("Thiếu nguồn ảnh"));
    }

    @Test
    @DisplayName("Create post successfully with valid text and mediaAssetIds")
    void createPost_success() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset asset1 = MediaAsset.builder()
                .mediaAssetId(101L)
                .uploadedBy(activeUser)
                .cloudinaryPublicId("cloud_101")
                .secureUrl("https://cloudinary.com/101.jpg")
                .status(MediaAssetStatus.UNATTACHED)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(101L))).thenReturn(List.of(asset1));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setPostId(501L);
            p.setCreatedAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            return p;
        });

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Hành trình khám phá Tây Bắc")
                .visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(101L))
                .build();

        PostResponse response = postService.createPost(request, "active_user");

        assertNotNull(response);
        assertEquals(501L, response.getPostId());
        assertEquals("Hành trình khám phá Tây Bắc", response.getContent());
        assertEquals(PostStatus.PENDING, response.getStatus(), "New community posts must wait for admin review");
        assertEquals(1, response.getMediaUrls().size());
        assertEquals("https://cloudinary.com/101.jpg", response.getMediaUrls().get(0));
        assertEquals(MediaAssetStatus.ATTACHED, asset1.getStatus());
        verify(postMediaRepository).save(any(PostMedia.class));
    }

    @Test
    @DisplayName("Public post detail does not expose a post awaiting moderation")
    void getPostById_pendingPostIsNotFound() {
        Post pendingPost = Post.builder()
                .postId(502L)
                .author(activeUser)
                .content("Awaiting review")
                .status(PostStatus.PENDING)
                .visibility(PostVisibility.PUBLIC)
                .build();
        when(postRepository.findByIdWithDetails(502L)).thenReturn(Optional.of(pendingPost));
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));

        assertThrows(ResourceNotFoundException.class,
                () -> postService.getPostById(502L, "other_user"));
        verify(postMediaRepository, never()).findByPost_PostIdOrderByDisplayOrderAsc(502L);
    }

    @Test
    @DisplayName("Create post rejects duplicate mediaAssetIds with 400 Bad Request")
    void createPost_duplicateMediaIds_throws400() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Test duplicate")
                .mediaAssetIds(List.of(101L, 101L))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Danh sách ảnh chứa định danh trùng lặp", ex.getMessage());
    }

    @Test
    @DisplayName("Create post rejects more than 5 mediaAssetIds with 400 Bad Request")
    void createPost_moreThanFiveMediaIds_throws400() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Test max 5")
                .mediaAssetIds(List.of(1L, 2L, 3L, 4L, 5L, 6L))
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Vượt quá giới hạn tối đa 5 ảnh", ex.getMessage());
    }

    @Test
    @DisplayName("Create post with non-existent mediaAssetId throws 404 Not Found")
    void createPost_nonExistentMediaId_throws404() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(mediaAssetRepository.findByIdsForUpdate(List.of(999L))).thenReturn(Collections.emptyList());

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Test missing")
                .mediaAssetIds(List.of(999L))
                .build();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Tệp phương tiện không tồn tại", ex.getMessage());
    }

    @Test
    @DisplayName("Create post with unowned mediaAssetId throws 404 Not Found (Anti-Enumeration)")
    void createPost_unownedMediaId_throws404AntiEnumeration() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset otherAsset = MediaAsset.builder()
                .mediaAssetId(202L)
                .uploadedBy(otherUser)
                .cloudinaryPublicId("cloud_202")
                .secureUrl("https://cloudinary.com/202.jpg")
                .status(MediaAssetStatus.UNATTACHED)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(202L))).thenReturn(List.of(otherAsset));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Attempting unowned asset")
                .mediaAssetIds(List.of(202L))
                .build();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Tệp phương tiện không tồn tại hoặc bạn không có quyền truy cập", ex.getMessage());
    }

    @Test
    @DisplayName("Create post with already ATTACHED asset throws 409 Conflict")
    void createPost_alreadyAttached_throws409() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset attachedAsset = MediaAsset.builder()
                .mediaAssetId(303L)
                .uploadedBy(activeUser)
                .cloudinaryPublicId("cloud_303")
                .secureUrl("https://cloudinary.com/303.jpg")
                .status(MediaAssetStatus.ATTACHED)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(303L))).thenReturn(List.of(attachedAsset));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Test attached conflict")
                .mediaAssetIds(List.of(303L))
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Tệp phương tiện đã được sử dụng trong bài viết khác", ex.getMessage());
    }

    @Test
    @DisplayName("Create post with DELETING or DELETED asset throws 409 Conflict")
    void createPost_deletingAsset_throws409() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset deletingAsset = MediaAsset.builder()
                .mediaAssetId(404L)
                .uploadedBy(activeUser)
                .cloudinaryPublicId("cloud_404")
                .secureUrl("https://cloudinary.com/404.jpg")
                .status(MediaAssetStatus.DELETING)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(404L))).thenReturn(List.of(deletingAsset));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Test deleting conflict")
                .mediaAssetIds(List.of(404L))
                .build();

        ConflictException ex = assertThrows(ConflictException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Tệp phương tiện đang được xóa hoặc không còn khả dụng", ex.getMessage());
    }

    @Test
    @DisplayName("Create post by INACTIVE user throws 403 Forbidden")
    void createPost_inactiveUser_throws403() {
        when(userRepository.findByUsername("inactive_user")).thenReturn(Optional.of(inactiveUser));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Inactive trying to post")
                .build();

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> postService.createPost(request, "inactive_user"));
        assertEquals("Tài khoản của bạn đang tạm khóa hoặc chưa được kích hoạt", ex.getMessage());
    }

    @Test
    @DisplayName("Create post - Case 1: Text only without media or itinerary succeeds")
    void createPost_case1_textOnly_success() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setPostId(701L);
            p.setCreatedAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            return p;
        });

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Cảm nhận chuyến đi Đà Lạt tuyệt vời!")
                .visibility(PostVisibility.PUBLIC)
                .build();

        PostResponse response = postService.createPost(request, "active_user");

        assertNotNull(response);
        assertEquals(701L, response.getPostId());
        assertEquals("Cảm nhận chuyến đi Đà Lạt tuyệt vời!", response.getContent());
        assertTrue(response.getMediaUrls().isEmpty());
        assertNull(response.getItinerary());
        verifyNoInteractions(mediaAssetRepository);
    }

    @Test
    @DisplayName("Create post - Case 2: Images only without text content succeeds")
    void createPost_case2_imagesOnly_success() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(102L)
                .uploadedBy(activeUser)
                .cloudinaryPublicId("cloud_102")
                .secureUrl("https://cloudinary.com/102.jpg")
                .status(MediaAssetStatus.UNATTACHED)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(102L))).thenReturn(List.of(asset));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setPostId(702L);
            p.setCreatedAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            return p;
        });

        CreatePostRequest request = CreatePostRequest.builder()
                .mediaAssetIds(List.of(102L))
                .visibility(PostVisibility.PUBLIC)
                .build();

        PostResponse response = postService.createPost(request, "active_user");

        assertNotNull(response);
        assertEquals(702L, response.getPostId());
        assertEquals(1, response.getMediaUrls().size());
        assertEquals("https://cloudinary.com/102.jpg", response.getMediaUrls().get(0));
        assertEquals(MediaAssetStatus.ATTACHED, asset.getStatus());
    }

    @Test
    @DisplayName("Create post - Case 4: Text + images + attached valid public active itinerary succeeds")
    void createPost_case4_textAndImagesAndItinerary_success() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(103L)
                .uploadedBy(activeUser)
                .cloudinaryPublicId("cloud_103")
                .secureUrl("https://cloudinary.com/103.jpg")
                .status(MediaAssetStatus.UNATTACHED)
                .build();

        Itinerary itinerary = Itinerary.builder()
                .itineraryId(900)
                .user(activeUser)
                .title("Lịch trình Đà Nẵng 4N3D")
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .totalDays(4)
                .build();

        when(mediaAssetRepository.findByIdsForUpdate(List.of(103L))).thenReturn(List.of(asset));
        when(itineraryRepository.findById(900)).thenReturn(Optional.of(itinerary));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setPostId(704L);
            p.setCreatedAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            return p;
        });

        CreatePostRequest request = CreatePostRequest.builder()
                .content("Mọi người tham khảo lịch trình này nhé!")
                .mediaAssetIds(List.of(103L))
                .itineraryId(900)
                .visibility(PostVisibility.PUBLIC)
                .build();

        PostResponse response = postService.createPost(request, "active_user");

        assertNotNull(response);
        assertEquals(704L, response.getPostId());
        assertEquals(1, response.getMediaUrls().size());
        assertNotNull(response.getItinerary());
        assertEquals(900, response.getItinerary().getItineraryId());
        assertEquals("Lịch trình Đà Nẵng 4N3D", response.getItinerary().getTitle());
    }

    @Test
    @DisplayName("Create post rejects empty post (no content, no media, no itinerary) with 400 Bad Request")
    void createPost_emptyPost_throws400() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        CreatePostRequest request = CreatePostRequest.builder()
                .content("   ")
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> postService.createPost(request, "active_user"));
        assertEquals("Bài viết phải có ít nhất nội dung văn bản, ảnh hoặc lịch trình", ex.getMessage());
    }

    @Test
    @DisplayName("Public feed multi-query returns posts with media in display order and like state")
    void getPublicFeed_multiQueryStrategy_success() {
        Post post1 = Post.builder()
                .postId(100L)
                .author(activeUser)
                .content("Post 1")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .likeCount(5)
                .commentCount(2)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findPublicFeed(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(post1)));

        MediaAsset ma1 = MediaAsset.builder().mediaAssetId(1L).secureUrl("https://res.cloudinary.com/img1.jpg").build();
        MediaAsset ma2 = MediaAsset.builder().mediaAssetId(2L).secureUrl("https://res.cloudinary.com/img2.jpg").build();

        PostMedia pm1 = PostMedia.builder().post(post1).mediaAsset(ma1).displayOrder(0).build();
        PostMedia pm2 = PostMedia.builder().post(post1).mediaAsset(ma2).displayOrder(1).build();

        when(postMediaRepository.findByPostIdsWithAsset(List.of(100L))).thenReturn(List.of(pm1, pm2));
        when(postLikeRepository.findLikedPostIds(List.of(100L), 1)).thenReturn(List.of(100L));

        PageResponse<PostResponse> feed = postService.getPublicFeed(0, 10, "active_user");

        assertEquals(1, feed.getContent().size());
        PostResponse item = feed.getContent().get(0);
        assertEquals(100L, item.getPostId());
        assertEquals(2, item.getMediaUrls().size());
        assertEquals("https://res.cloudinary.com/img1.jpg", item.getMediaUrls().get(0));
        assertEquals("https://res.cloudinary.com/img2.jpg", item.getMediaUrls().get(1));
        assertTrue(item.isLikedByMe());
        assertTrue(item.isOwner());
    }

    @Test
    @DisplayName("Attached Itinerary privacy: renders full card when PUBLIC and ACTIVE")
    void attachedItinerary_publicAndActive_rendersCard() {
        Itinerary itinerary = Itinerary.builder()
                .itineraryId(10)
                .user(otherUser)
                .title("Chuyến đi Đà Lạt")
                .coverImage("https://img.com/dalat.jpg")
                .totalDays(3)
                .visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE)
                .build();

        Post post = Post.builder()
                .postId(200L)
                .author(activeUser)
                .itinerary(itinerary)
                .content("Chia sẻ lịch trình")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(postRepository.findByIdWithDetails(200L)).thenReturn(Optional.of(post));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(200L)).thenReturn(Collections.emptyList());

        PostResponse response = postService.getPostById(200L, null);

        assertNotNull(response.getItinerary());
        assertEquals("Chuyến đi Đà Lạt", response.getItinerary().getTitle());
        assertEquals(3, response.getItinerary().getTotalDays());
        assertEquals(3, response.getItinerary().getOwner().getUserId());
        assertFalse(response.isItineraryUnavailable());
        assertNull(response.getItineraryUnavailableReason());
    }

    @Test
    @DisplayName("Attached Itinerary privacy: returns UNAVAILABLE when itinerary is PRIVATE or DELETED")
    void attachedItinerary_privateOrDeleted_returnsUnavailableFallback() {
        Itinerary privateItinerary = Itinerary.builder()
                .itineraryId(20)
                .user(otherUser)
                .title("Lịch trình bí mật")
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .build();

        Post post = Post.builder()
                .postId(201L)
                .author(activeUser)
                .itinerary(privateItinerary)
                .content("Chia sẻ lịch trình bí mật")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(postRepository.findByIdWithDetails(201L)).thenReturn(Optional.of(post));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(201L)).thenReturn(Collections.emptyList());

        PostResponse response = postService.getPostById(201L, null);

        assertNull(response.getItinerary());
        assertTrue(response.isItineraryUnavailable());
        assertEquals("UNAVAILABLE", response.getItineraryUnavailableReason());
    }

    @Test
    @DisplayName("FRIENDS post allows mutual friend, rejects non-friend with 403 Forbidden")
    void getPostById_friendsVisibility() {
        Post friendsPost = Post.builder()
                .postId(300L)
                .author(activeUser)
                .content("Chỉ bạn bè thấy")
                .visibility(PostVisibility.FRIENDS)
                .status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(postRepository.findByIdWithDetails(300L)).thenReturn(Optional.of(friendsPost));

        // When not friends:
        when(friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.empty());

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> postService.getPostById(300L, "other_user"));
        assertEquals("Bài viết này chỉ dành cho bạn bè", ex.getMessage());

        // When mutual friends:
        Friendship mutual = new Friendship();
        mutual.setStatus(FriendshipStatus.ACCEPTED);
        when(friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.of(mutual));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(300L)).thenReturn(Collections.emptyList());
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(300L, 3)).thenReturn(false);

        PostResponse response = postService.getPostById(300L, "other_user");
        assertNotNull(response);
        assertEquals("Chỉ bạn bè thấy", response.getContent());
    }

    @Test
    @DisplayName("PRIVATE post only visible to author, returns 404 Not Found to other users")
    void getPostById_privateVisibility_antiEnumeration() {
        Post privatePost = Post.builder()
                .postId(400L)
                .author(activeUser)
                .content("Nhật ký riêng tư")
                .visibility(PostVisibility.PRIVATE)
                .status(PostStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(postRepository.findByIdWithDetails(400L)).thenReturn(Optional.of(privatePost));

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> postService.getPostById(400L, "other_user"));
        assertEquals("Bài viết không tồn tại", ex.getMessage());
    }

    @Test
    @DisplayName("Like post is idempotent and increments like count")
    void likePost_idempotent() {
        Post post = Post.builder()
                .postId(500L)
                .author(otherUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .likeCount(0)
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(post));
        when(postRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(post));
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(500L, 1)).thenReturn(false);

        postService.likePost(500L, "active_user");

        verify(postLikeRepository).save(any(PostLike.class));
        verify(postRepository).incrementLikeCount(500L);
        verify(socialNotifications).postLiked(post, activeUser);

        // Second call when already liked:
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(500L, 1)).thenReturn(true);
        postService.likePost(500L, "active_user");
        verify(postRepository, times(1)).incrementLikeCount(500L); // Still 1 time!
        verify(socialNotifications, times(1)).postLiked(post, activeUser);
    }

    @Test
    @DisplayName("Unlike post is idempotent and decrements like count")
    void unlikePost_idempotent() {
        Post post = Post.builder()
                .postId(500L)
                .author(otherUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .likeCount(1)
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(post));
        when(postRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(post));
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(500L, 1)).thenReturn(true);

        postService.unlikePost(500L, "active_user");

        verify(postLikeRepository).deleteByPost_PostIdAndUser_UserId(500L, 1);
        verify(postRepository).decrementLikeCount(500L);
        verify(socialNotifications).postUnliked(post, activeUser);
    }

    @Test
    @DisplayName("Flat comments: addComment saves comment and increments count")
    void addComment_flatComment_success() {
        Post post = Post.builder()
                .postId(600L)
                .author(otherUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .commentCount(0)
                .build();
        post.setContentObject(postObject(post, 6000L));

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(600L)).thenReturn(Optional.of(post));
        when(postCommentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setCommentId(701);
            c.setCreatedAt(LocalDateTime.now());
            c.setUpdatedAt(LocalDateTime.now());
            return c;
        });

        CreatePostCommentRequest request = new CreatePostCommentRequest("Thật là một hành trình thú vị!");
        PostCommentResponse response = postService.addComment(600L, request, "active_user");

        assertNotNull(response);
        assertEquals(701L, response.getCommentId());
        assertEquals("Thật là một hành trình thú vị!", response.getContent());
        verify(postRepository).incrementCommentCount(600L);
        verify(socialNotifications).postComment(argThat(comment -> comment.getParentComment() == null
                && comment.getContentObject().getPost().getPostId().equals(600L)));
    }

    @Test
    @DisplayName("Root comment page excludes replies and loads reply counts in one grouped query")
    void getComments_returnsRootsAndBatchedReplyCounts() {
        Post post = Post.builder().postId(601L).author(otherUser)
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post, 6001L));
        Comment root = Comment.builder().commentId(10).contentObject(post.getContentObject()).user(activeUser)
                .content("Bình luận gốc").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(601L)).thenReturn(Optional.of(post));
        when(postCommentRepository.pageVisibleRoots(eq(6001L), eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(root), org.springframework.data.domain.PageRequest.of(0, 20), 1));
        when(postCommentRepository.countActiveRepliesByRootIds(List.of(10), CommentStatus.ACTIVE))
                .thenReturn(Collections.singletonList(new Object[]{10, 3L}));

        PageResponse<PostCommentResponse> result = postService.getCommentRoots(601L, 0, 20, null);

        assertEquals(1, result.getContent().size());
        assertEquals(10L, result.getContent().getFirst().getCommentId());
        assertEquals(3, result.getContent().getFirst().getReplyCount());
        verify(postCommentRepository).countActiveRepliesByRootIds(List.of(10), CommentStatus.ACTIVE);
    }

    @Test
    @DisplayName("Legacy flat comment endpoint remains compatible for existing clients")
    void getComments_keepsFlatPageContract() {
        Post post = Post.builder().postId(603L).author(otherUser)
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post, 6003L));
        Comment root = Comment.builder().commentId(30).contentObject(post.getContentObject()).user(activeUser)
                .content("Root").status(CommentStatus.ACTIVE).build();
        Comment reply = Comment.builder().commentId(31).contentObject(post.getContentObject()).user(otherUser)
                .parentComment(root).rootComment(root).content("Reply").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(603L)).thenReturn(Optional.of(post));
        when(postCommentRepository.pageActiveByObject(eq(6003L), eq(CommentStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(root, reply),
                        org.springframework.data.domain.PageRequest.of(0, 20), 2));
        when(postCommentRepository.countActiveRepliesByRootIds(List.of(30), CommentStatus.ACTIVE))
                .thenReturn(Collections.singletonList(new Object[]{30, 1L}));

        PageResponse<PostCommentResponse> result = postService.getComments(603L, 0, 20, null);

        assertEquals(2, result.getContent().size());
        assertEquals(31L, result.getContent().get(1).getCommentId());
        assertEquals(30L, result.getContent().get(1).getParentCommentId());
    }

    @Test
    @DisplayName("Reply page retains the direct parent while grouping nested replies under their root")
    void getCommentReplies_preservesParentAndRootIds() {
        Post post = Post.builder().postId(602L).author(otherUser)
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post, 6002L));
        Comment root = Comment.builder().commentId(20).contentObject(post.getContentObject()).user(activeUser)
                .content("Gốc").status(CommentStatus.ACTIVE).build();
        Comment parentReply = Comment.builder().commentId(21).contentObject(post.getContentObject()).user(otherUser)
                .parentComment(root).rootComment(root).content("Reply cấp 1").status(CommentStatus.ACTIVE).build();
        Comment nestedReply = Comment.builder().commentId(22).contentObject(post.getContentObject()).user(activeUser)
                .parentComment(parentReply).rootComment(root).content("Reply cấp 2").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(602L)).thenReturn(Optional.of(post));
        when(postCommentRepository.findById(20)).thenReturn(Optional.of(root));
        when(postCommentRepository.pageThreadReplies(eq(6002L), eq(20), eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(parentReply, nestedReply),
                        org.springframework.data.domain.PageRequest.of(0, 20), 2));

        PageResponse<PostCommentResponse> result = postService.getCommentReplies(602L, 20L, 0, 20, null);

        assertEquals(2, result.getContent().size());
        assertEquals(20L, result.getContent().get(0).getRootCommentId());
        assertEquals(20L, result.getContent().get(1).getRootCommentId());
        assertEquals(21L, result.getContent().get(1).getParentCommentId());
    }

    @Test
    @DisplayName("Soft delete post: marks status DELETED and keeps media ATTACHED")
    void deletePost_softDelete_preservesMedia() {
        Post post = Post.builder()
                .postId(700L)
                .author(activeUser)
                .status(PostStatus.ACTIVE)
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findById(700L)).thenReturn(Optional.of(post));

        postService.deletePost(700L, "active_user");

        assertEquals(PostStatus.DELETED, post.getStatus());
        assertNotNull(post.getDeletedAt());
        verify(postRepository).save(post);
        verifyNoInteractions(mediaAssetRepository);
    }

    @Test
    @DisplayName("Admin hard-purge post cascades attached media to DELETING")
    void purgePost_adminHardPurge_cascadesMediaToDeleting() {
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));

        Post post = Post.builder()
                .postId(800L)
                .author(activeUser)
                .status(PostStatus.DELETED)
                .build();
        post.setContentObject(postObject(post, 8000L));

        when(postRepository.findById(800L)).thenReturn(Optional.of(post));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(900L)
                .status(MediaAssetStatus.ATTACHED)
                .build();

        PostMedia pm = PostMedia.builder()
                .post(post)
                .mediaAsset(asset)
                .displayOrder(0)
                .build();

        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(800L)).thenReturn(List.of(pm));

        postService.purgePost(800L, "admin_user");

        assertEquals(MediaAssetStatus.DELETING, asset.getStatus());
        verify(mediaAssetRepository).save(asset);
        verify(postLikeRepository).deleteByPost_PostId(800L);
        verify(postCommentRepository).deleteByContentObject_ObjectId(8000L);
        verify(postMediaRepository).deleteByPost_PostId(800L);
        verify(postRepository).delete(post);
    }

    @Test
    @DisplayName("Admin report post and resolution")
    void reportAndResolvePost_success() {
        Post post = Post.builder()
                .postId(900L)
                .author(otherUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(900L)).thenReturn(Optional.of(post));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(inv -> {
            PostReport r = inv.getArgument(0);
            r.setReportId(11L);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        CreatePostReportRequest request = new CreatePostReportRequest("Spam", "Nội dung quảng cáo sai sự thật");
        PostReportResponse reportResponse = postService.reportPost(900L, request, "active_user");

        assertNotNull(reportResponse);
        assertEquals(11L, reportResponse.getReportId());
        assertEquals("Spam", reportResponse.getReason());
        assertEquals(ReportStatus.PENDING, reportResponse.getStatus());

        // Admin resolve
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        PostReport savedReport = PostReport.builder()
                .reportId(11L)
                .post(post)
                .reporter(activeUser)
                .reason("Spam")
                .status(ReportStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();

        when(postReportRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(savedReport));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(postRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(post));
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));

        PostReportResponse resolved = postService.resolveReport(
                11L, ReportStatus.RESOLVED, "Vi phạm tiêu chuẩn cộng đồng", "admin_user");
        assertEquals(ReportStatus.RESOLVED, resolved.getStatus());
        assertNotNull(resolved.getResolvedBy());
        assertEquals(99, resolved.getResolvedBy().getUserId());
        assertEquals(PostStatus.HIDDEN, post.getStatus());
        assertEquals("Vi phạm tiêu chuẩn cộng đồng", post.getModerationReason());
        verify(postRepository).save(post);
        verify(socialNotifications).postModerationTransition(
                post, adminUser, PostStatus.ACTIVE, PostStatus.HIDDEN, "Vi phạm tiêu chuẩn cộng đồng");
        verify(socialNotifications).reportResolved(savedReport, adminUser);
        verify(auditLogService, times(2)).logStrictAction(any());
    }

    @Test
    @DisplayName("Resolving a report for an already hidden post does not duplicate moderation notification")
    void resolveReport_alreadyHidden_doesNotRepeatHideOrNotification() {
        Post hiddenPost = Post.builder()
                .postId(901L).author(otherUser).status(PostStatus.HIDDEN)
                .visibility(PostVisibility.PUBLIC).build();
        PostReport report = PostReport.builder()
                .reportId(12L).post(hiddenPost).reporter(activeUser)
                .reason("Spam").status(ReportStatus.PENDING).build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postReportRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(report));
        when(postRepository.findByIdForUpdate(901L)).thenReturn(Optional.of(hiddenPost));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));

        PostReportResponse resolved = postService.resolveReport(
                12L, ReportStatus.RESOLVED, "Đã ẩn từ trước", "admin_user");

        assertEquals(ReportStatus.RESOLVED, resolved.getStatus());
        assertEquals(PostStatus.HIDDEN, hiddenPost.getStatus());
        verify(postRepository, never()).save(any(Post.class));
        verify(socialNotifications, never()).postModerationTransition(
                any(), any(), any(), any(), any());
        verify(socialNotifications).reportResolved(report, adminUser);
        verify(auditLogService).logStrictAction(any());
    }

    @Test
    @DisplayName("Dismissing a report only updates the report and leaves the post unchanged")
    void resolveReport_dismissed_doesNotModeratePost() {
        Post post = Post.builder()
                .postId(902L).author(otherUser).status(PostStatus.ACTIVE)
                .visibility(PostVisibility.PUBLIC).build();
        PostReport report = PostReport.builder()
                .reportId(13L).post(post).reporter(activeUser)
                .reason("Không vi phạm").status(ReportStatus.PENDING).build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postReportRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(report));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(inv -> inv.getArgument(0));

        PostReportResponse dismissed = postService.resolveReport(
                13L, ReportStatus.DISMISSED, null, "admin_user");

        assertEquals(ReportStatus.DISMISSED, dismissed.getStatus());
        assertEquals(PostStatus.ACTIVE, post.getStatus());
        verify(postRepository, never()).findByIdForUpdate(anyLong());
        verify(postRepository, never()).save(any(Post.class));
        verify(socialNotifications, never()).postModerationTransition(
                any(), any(), any(), any(), any());
        verify(socialNotifications).reportResolved(report, adminUser);
        verify(auditLogService).logStrictAction(any());
    }

    @Test
    @DisplayName("Report resolution fails atomically when the reported post cannot be loaded")
    void resolveReport_missingPost_doesNotResolveReport() {
        Post post = Post.builder().postId(903L).author(otherUser).status(PostStatus.ACTIVE).build();
        PostReport report = PostReport.builder()
                .reportId(14L).post(post).reporter(activeUser)
                .reason("Spam").status(ReportStatus.PENDING).build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postReportRepository.findByIdForUpdate(14L)).thenReturn(Optional.of(report));
        when(postRepository.findByIdForUpdate(903L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> postService.resolveReport(
                14L, ReportStatus.RESOLVED, "Spam", "admin_user"));

        assertEquals(ReportStatus.PENDING, report.getStatus());
        verify(postReportRepository, never()).save(any(PostReport.class));
        verifyNoInteractions(socialNotifications);
        verifyNoInteractions(auditLogService);
    }

    @Test
    @DisplayName("A report that is no longer pending cannot be resolved twice")
    void resolveReport_alreadyProcessed_rejectsSecondResolution() {
        Post post = Post.builder().postId(904L).author(otherUser).status(PostStatus.HIDDEN).build();
        PostReport report = PostReport.builder()
                .reportId(15L).post(post).reporter(activeUser)
                .reason("Spam").status(ReportStatus.RESOLVED).build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postReportRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(report));

        assertThrows(BadRequestException.class, () -> postService.resolveReport(
                15L, ReportStatus.RESOLVED, "Spam", "admin_user"));

        verify(postRepository, never()).findByIdForUpdate(anyLong());
        verify(postReportRepository, never()).save(any(PostReport.class));
        verifyNoInteractions(socialNotifications);
        verifyNoInteractions(auditLogService);
    }

    @Test
    @DisplayName("User cannot report their own post")
    void reportPost_selfReport_throws400() {
        Post ownPost = Post.builder()
                .postId(950L)
                .author(activeUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();

        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(950L)).thenReturn(Optional.of(ownPost));

        CreatePostReportRequest request = new CreatePostReportRequest("Spam", null);
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> postService.reportPost(950L, request, "active_user"));
        assertEquals("Bạn không thể tự báo cáo bài viết của chính mình", ex.getMessage());
    }

    @Test
    @DisplayName("Update post allows adding new media, preserving existing media without re-upload, and detaching itinerary")
    void updatePost_mediaAndItineraryUpdate_success() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        Itinerary existingItinerary = Itinerary.builder()
                .itineraryId(123)
                .title("Lịch trình cũ")
                .status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC)
                .user(activeUser)
                .build();

        Post post = Post.builder()
                .postId(888L)
                .author(activeUser)
                .content("Nội dung ban đầu")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .itinerary(existingItinerary)
                .build();

        MediaAsset oldAsset = MediaAsset.builder()
                .mediaAssetId(501L)
                .uploadedBy(activeUser)
                .status(MediaAssetStatus.ATTACHED)
                .secureUrl("https://res.cloudinary.com/old.jpg")
                .build();

        MediaAsset newAsset = MediaAsset.builder()
                .mediaAssetId(502L)
                .uploadedBy(activeUser)
                .status(MediaAssetStatus.UNATTACHED)
                .secureUrl("https://res.cloudinary.com/new.jpg")
                .build();

        PostMedia oldPm = PostMedia.builder()
                .post(post)
                .mediaAsset(oldAsset)
                .displayOrder(0)
                .build();

        when(postRepository.findById(888L)).thenReturn(Optional.of(post));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(888L))
                .thenReturn(List.of(oldPm))
                .thenReturn(List.of(
                        PostMedia.builder().post(post).mediaAsset(oldAsset).displayOrder(0).build(),
                        PostMedia.builder().post(post).mediaAsset(newAsset).displayOrder(1).build()
                ));
        when(mediaAssetRepository.findByIdsForUpdate(List.of(502L))).thenReturn(List.of(newAsset));
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdatePostRequest updateRequest = UpdatePostRequest.builder()
                .content("Nội dung đã sửa")
                .mediaAssetIds(List.of(501L, 502L))
                .detachItinerary(true)
                .build();

        PostResponse updated = postService.updatePost(888L, updateRequest, "active_user");

        assertNotNull(updated);
        assertEquals("Nội dung đã sửa", updated.getContent());
        assertNull(updated.getItinerary(), "Itinerary must be detached");
        assertEquals(2, updated.getMediaUrls().size());
        assertEquals("https://res.cloudinary.com/old.jpg", updated.getMediaUrls().get(0));
        assertEquals("https://res.cloudinary.com/new.jpg", updated.getMediaUrls().get(1));
        assertEquals(MediaAssetStatus.ATTACHED, newAsset.getStatus());
        verify(postMediaRepository, never()).deleteByPost_PostId(888L);
        verify(postMediaRepository).save(any(PostMedia.class));
    }

    @Test
    @DisplayName("Update post: only author can edit, other user gets 403 Forbidden")
    void updatePost_nonAuthor_throws403() {
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));

        Post post = Post.builder()
                .postId(889L)
                .author(activeUser)
                .content("Bài viết của activeUser")
                .status(PostStatus.ACTIVE)
                .build();

        when(postRepository.findById(889L)).thenReturn(Optional.of(post));

        UpdatePostRequest req = UpdatePostRequest.builder().content("Hacked").build();
        assertThrows(ForbiddenException.class, () -> postService.updatePost(889L, req, "other_user"));
    }

    @Test
    @DisplayName("Add comment as reply to parent comment links parent, root, and replyToUser")
    void addComment_asReply_linksParentAndRoot() {
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));

        Post post = Post.builder()
                .postId(300L)
                .author(activeUser)
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();
        post.setContentObject(postObject(post, 3000L));

        Comment rootComment = Comment.builder()
                .commentId(10)
                .contentObject(post.getContentObject())
                .user(activeUser)
                .content("Bình luận gốc")
                .status(CommentStatus.ACTIVE)
                .build();

        when(postRepository.findByIdWithDetails(300L)).thenReturn(Optional.of(post));
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(rootComment));
        when(postCommentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment pc = inv.getArgument(0);
            pc.setCommentId(20);
            pc.setCreatedAt(LocalDateTime.now());
            pc.setUpdatedAt(LocalDateTime.now());
            return pc;
        });

        CreatePostCommentRequest req = CreatePostCommentRequest.builder()
                .content("Trả lời bình luận số 10")
                .parentCommentId(10L)
                .build();

        PostCommentResponse resp = postService.addComment(300L, req, "other_user");

        assertNotNull(resp);
        assertEquals(20L, resp.getCommentId());
        assertEquals("Trả lời bình luận số 10", resp.getContent());
        assertEquals(10L, resp.getParentCommentId());
        assertEquals(10L, resp.getRootCommentId());
        assertNotNull(resp.getReplyToUser());
        assertEquals(activeUser.getUserId(), resp.getReplyToUser().getUserId());
        verify(postRepository).incrementCommentCount(300L);
        verify(socialNotifications).postComment(argThat(comment -> comment.getParentComment() == rootComment
                && comment.getParentComment().getUser().getUserId().equals(activeUser.getUserId())));
    }

    @Test
    @DisplayName("Admin can retry only a media asset already in DELETING state")
    void retryMediaAsset_requiresDeletingState() {
        MediaAsset deleting = MediaAsset.builder()
                .mediaAssetId(990L)
                .status(MediaAssetStatus.DELETING)
                .retryCount(4)
                .deadLetteredAt(LocalDateTime.now())
                .lastError("Cloudinary unavailable")
                .build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(mediaAssetRepository.findByIdsForUpdate(List.of(990L))).thenReturn(List.of(deleting));
        when(mediaAssetRepository.save(any(MediaAsset.class))).thenAnswer(inv -> inv.getArgument(0));

        assertDoesNotThrow(() -> postService.retryMediaAsset(990L, "admin_user"));
        assertNull(deleting.getDeadLetteredAt());
        assertEquals(0, deleting.getRetryCount());
        verify(mediaAssetRepository).save(deleting);
    }

    @Test
    @DisplayName("Admin cannot retry cleanup for an asset outside DELETING state")
    void retryMediaAsset_rejectsNonDeletingAsset() {
        MediaAsset attached = MediaAsset.builder()
                .mediaAssetId(991L)
                .status(MediaAssetStatus.ATTACHED)
                .build();
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(mediaAssetRepository.findByIdsForUpdate(List.of(991L))).thenReturn(List.of(attached));

        assertThrows(ConflictException.class, () -> postService.retryMediaAsset(991L, "admin_user"));
        verify(mediaAssetRepository, never()).save(any(MediaAsset.class));
    }

    @Test
    @DisplayName("getUserPosts returns active posts for owner including private posts")
    void getUserPosts_owner_seesAllPosts() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.findById(activeUser.getUserId())).thenReturn(Optional.of(activeUser));

        Post publicPost = Post.builder()
                .postId(1L)
                .author(activeUser)
                .content("Public post")
                .visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE)
                .build();

        Post privatePost = Post.builder()
                .postId(2L)
                .author(activeUser)
                .content("Private post")
                .visibility(PostVisibility.PRIVATE)
                .status(PostStatus.ACTIVE)
                .build();

        when(postRepository.findUserPostsAll(eq(activeUser.getUserId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPost, privatePost)));
        when(postMediaRepository.findByPostIdsWithAsset(anyList())).thenReturn(Collections.emptyList());

        PageResponse<PostResponse> result = postService.getUserPosts(null, 0, 10, "active_user");

        assertEquals(2, result.getContent().size());
        assertEquals(2L, result.getContent().get(1).getPostId());
    }

    private Post policyPost() {
        Post post=Post.builder().postId(7L).author(activeUser).content("Visible post").visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post,700L));return post;
    }
    @Test void authorCanUpdateOwnCommentAndForeignAuthorCannotUpdateOrDeleteIt() {
        Post post=policyPost();when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        var comment=Comment.builder().commentId(10).user(otherUser).contentObject(post.getContentObject()).content("before").status(CommentStatus.ACTIVE).build();
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(comment));when(postCommentRepository.save(comment)).thenReturn(comment);
        var response=postService.updateComment(7L,10L,new UpdatePostCommentRequest("  edited  "),"other_user");
        assertEquals("edited",response.getContent());assertEquals(3,response.getAuthor().getUserId());assertTrue(response.isOwner());assertNotNull(comment.getUpdatedAt());
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        assertThrows(ForbiddenException.class,()->postService.updateComment(7L,10L,new UpdatePostCommentRequest("attack"),"admin_user"));
        comment.setStatus(CommentStatus.DELETED);assertThrows(ResourceNotFoundException.class,()->postService.updateComment(7L,10L,new UpdatePostCommentRequest("restore"),"other_user"));
    }
    @Test void postOwnerCanSoftDeleteForeignCommentOnceWithoutRemovingItsThread() {
        Post post=policyPost();when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        var comment=Comment.builder().commentId(10).user(otherUser).contentObject(post.getContentObject()).content("original").status(CommentStatus.ACTIVE).build();
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(comment));
        postService.deleteComment(7L,10L,"active_user");postService.deleteComment(7L,10L,"active_user");
        assertEquals(CommentStatus.DELETED,comment.getStatus());assertSame(post.getContentObject(),comment.getContentObject());
        verify(postCommentRepository,times(1)).save(comment);verify(postRepository,times(1)).decrementCommentCount(7L);
        verify(postCommentRepository,never()).delete(any(Comment.class));
    }
    @Test void commentEndpointsRejectCrossPostIdentityBeforeAnyMutation() {
        Post post=policyPost();when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        var foreign=new ContentObject(ContentObjectType.POST);foreign.setObjectId(999L);
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(Comment.builder().user(activeUser).contentObject(foreign).build()));
        assertThrows(ResourceNotFoundException.class,()->postService.updateComment(7L,10L,new UpdatePostCommentRequest("attack"),"active_user"));
        assertThrows(ResourceNotFoundException.class,()->postService.deleteComment(7L,10L,"active_user"));
        verify(postCommentRepository,never()).save(any());verify(postRepository,never()).decrementCommentCount(any());
    }
    @Test void followingFeedBatchesMediaAndViewerLikeStateAndClampsPageSize() {
        Post post=policyPost();when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(postRepository.findFollowingFeed(eq(3),any())).thenAnswer(i->new PageImpl<>(List.of(post),i.getArgument(1),1));
        var asset=MediaAsset.builder().mediaAssetId(12L).secureUrl("https://example.test/photo.jpg").build();
        when(postMediaRepository.findByPostIdsWithAsset(List.of(7L))).thenReturn(List.of(PostMedia.builder().post(post).mediaAsset(asset).displayOrder(1).build()));
        when(postLikeRepository.findLikedPostIds(List.of(7L),3)).thenReturn(List.of(7L));
        var result=postService.getFollowingFeed(0,100,"other_user");var response=result.getContent().getFirst();
        assertEquals(50,result.getPageSize());assertTrue(response.isLikedByMe());assertFalse(response.isOwner());
        assertEquals(List.of(12L),response.getMediaAssetIds());assertEquals(List.of("https://example.test/photo.jpg"),response.getMediaUrls());
    }
    @Test void emptyFollowingFeedDoesNotFetchMediaOrLikesAndBadPageIsRejected() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        assertThrows(BadRequestException.class,()->postService.getFollowingFeed(-1,10,"active_user"));
        when(postRepository.findFollowingFeed(eq(1),any())).thenAnswer(i->Page.empty(i.getArgument(1)));
        assertTrue(postService.getFollowingFeed(0,10,"active_user").getContent().isEmpty());verifyNoInteractions(postMediaRepository,postLikeRepository);
    }
    @Test void adminPostListAndDetailPreserveModerationStateAndUseBatchedMedia() {
        Post post=policyPost();post.setStatus(PostStatus.HIDDEN);
        when(postRepository.findByStatus(eq(PostStatus.HIDDEN),any())).thenAnswer(i->new PageImpl<>(List.of(post),i.getArgument(1),1));
        var result=postService.getAdminPosts(PostStatus.HIDDEN,0,100);
        assertEquals(50,result.getPageSize());assertEquals(PostStatus.HIDDEN,result.getContent().getFirst().getStatus());
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        assertEquals(7L,postService.getAdminPostById(7L,"admin_user").getPostId());
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        assertThrows(ForbiddenException.class,()->postService.getAdminPostById(7L,"active_user"));
        assertThrows(BadRequestException.class,()->postService.getAdminPosts(null,0,0));
    }
    @Test void reportListAndDetailMapReporterResolutionAndRequireAdminForDetail() {
        Post post=policyPost();var report=PostReport.builder().reportId(9L).post(post).reporter(otherUser).reason("spam").details("evidence")
                .status(ReportStatus.RESOLVED).resolvedBy(adminUser).resolvedAt(LocalDateTime.of(2026,1,1,8,0)).build();
        when(postReportRepository.findByStatus(eq(ReportStatus.RESOLVED),any())).thenAnswer(i->new PageImpl<>(List.of(report),i.getArgument(1),1));
        var result=postService.getAdminReports(ReportStatus.RESOLVED,0,100);assertEquals(50,result.getPageSize());
        assertEquals("spam",result.getContent().getFirst().getReason());assertEquals(adminUser.getUserId(),result.getContent().getFirst().getResolvedBy().getUserId());
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));when(postReportRepository.findById(9L)).thenReturn(Optional.of(report));
        assertEquals("evidence",postService.getAdminReportById(9L,"admin_user").getDetails());
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        assertThrows(ForbiddenException.class,()->postService.getAdminReportById(9L,"active_user"));
        assertThrows(ResourceNotFoundException.class,()->postService.getAdminReportById(99L,"admin_user"));
        assertThrows(BadRequestException.class,()->postService.getAdminReports(null,-1,10));
    }
}
