package Travel_Planner.Travel_Planner.unit.service.community;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-15, BR-16 — bài viết cộng đồng: tạo/sửa/xóa, feed, tương tác, kiểm duyệt, báo cáo. */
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
                postRepository, mediaAssetRepository, postMediaRepository, postLikeRepository,
                postCommentRepository, postReportRepository, userRepository, itineraryRepository,
                friendshipRepository, null, socialNotifications, auditLogService);

        activeUser = User.builder().userId(1).username("active_user").handle("active_u")
                .fullName("Active User").status(UserStatus.ACTIVE).role(Role.USER).build();
        inactiveUser = User.builder().userId(2).username("inactive_user").handle("inactive_u")
                .fullName("Inactive User").status(UserStatus.INACTIVE).role(Role.USER).build();
        otherUser = User.builder().userId(3).username("other_user").handle("other_u")
                .fullName("Other User").status(UserStatus.ACTIVE).role(Role.USER).build();
        adminUser = User.builder().userId(99).username("admin_user").handle("admin_u")
                .fullName("Admin").status(UserStatus.ACTIVE).role(Role.ADMIN).build();
    }

    private MediaAsset asset(long id, User owner, MediaAssetStatus status) {
        return MediaAsset.builder().mediaAssetId(id).uploadedBy(owner)
                .cloudinaryPublicId("cloud_" + id).secureUrl("https://cloudinary.com/" + id + ".jpg")
                .status(status).build();
    }

    private void savingAssignsId(long id) {
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> {
            Post p = inv.getArgument(0);
            p.setPostId(id);
            p.setCreatedAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            return p;
        });
    }

    @Test
    @DisplayName("TC-UNIT-COMM-16: Tạo bài — ca hợp lệ: chữ+ảnh, chỉ chữ, chỉ ảnh, kèm itinerary công khai đang hoạt động (BR-15)")
    void createPost_validCases() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));

        // Bước 1: chữ + ảnh UNATTACHED của chính chủ
        MediaAsset a101 = asset(101L, activeUser, MediaAssetStatus.UNATTACHED);
        when(mediaAssetRepository.findByIdsForUpdate(List.of(101L))).thenReturn(List.of(a101));
        savingAssignsId(501L);
        PostResponse r1 = postService.createPost(CreatePostRequest.builder()
                .content("Hành trình khám phá Tây Bắc").visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(101L)).build(), "active_user");
        assertEquals(501L, r1.getPostId(), "TC-UNIT-COMM-16 bước 1");
        assertEquals("Hành trình khám phá Tây Bắc", r1.getContent());
        assertEquals(PostStatus.PENDING, r1.getStatus(), "Bài mới phải chờ kiểm duyệt");
        assertEquals(List.of("https://cloudinary.com/101.jpg"), r1.getMediaUrls());
        assertEquals(MediaAssetStatus.ATTACHED, a101.getStatus());
        verify(postMediaRepository).save(any(PostMedia.class));

        // Bước 2: chỉ chữ — không chạm kho media
        savingAssignsId(701L);
        PostResponse r2 = postService.createPost(CreatePostRequest.builder()
                .content("Cảm nhận chuyến đi Đà Lạt tuyệt vời!").visibility(PostVisibility.PUBLIC).build(), "active_user");
        assertEquals(701L, r2.getPostId(), "TC-UNIT-COMM-16 bước 2");
        assertTrue(r2.getMediaUrls().isEmpty());
        assertNull(r2.getItinerary());

        // Bước 3: chỉ ảnh, không có chữ — vẫn hợp lệ theo BR-15
        MediaAsset a102 = asset(102L, activeUser, MediaAssetStatus.UNATTACHED);
        when(mediaAssetRepository.findByIdsForUpdate(List.of(102L))).thenReturn(List.of(a102));
        savingAssignsId(702L);
        PostResponse r3 = postService.createPost(CreatePostRequest.builder()
                .mediaAssetIds(List.of(102L)).visibility(PostVisibility.PUBLIC).build(), "active_user");
        assertEquals(702L, r3.getPostId(), "TC-UNIT-COMM-16 bước 3");
        assertEquals(1, r3.getMediaUrls().size());
        assertEquals(MediaAssetStatus.ATTACHED, a102.getStatus());

        // Bước 4: chữ + ảnh + itinerary PUBLIC/ACTIVE của chính chủ
        MediaAsset a103 = asset(103L, activeUser, MediaAssetStatus.UNATTACHED);
        Itinerary linked = Itinerary.builder().itineraryId(900).user(activeUser)
                .title("Lịch trình Đà Nẵng 4N3D").visibility(Visibility.PUBLIC)
                .status(ItineraryStatus.ACTIVE).totalDays(4).build();
        when(mediaAssetRepository.findByIdsForUpdate(List.of(103L))).thenReturn(List.of(a103));
        when(itineraryRepository.findById(900)).thenReturn(Optional.of(linked));
        savingAssignsId(704L);
        PostResponse r4 = postService.createPost(CreatePostRequest.builder()
                .content("Mọi người tham khảo lịch trình này nhé!").mediaAssetIds(List.of(103L))
                .itineraryId(900).visibility(PostVisibility.PUBLIC).build(), "active_user");
        assertEquals(704L, r4.getPostId(), "TC-UNIT-COMM-16 bước 4");
        assertNotNull(r4.getItinerary());
        assertEquals(900, r4.getItinerary().getItineraryId());
        assertEquals("Lịch trình Đà Nẵng 4N3D", r4.getItinerary().getTitle());

        verify(mediaAssetRepository, atLeastOnce()).save(any(MediaAsset.class));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-17: Tạo bài — chặn media trùng id, quá 5 ảnh, không tồn tại, không thuộc quyền, đã gắn, đang xóa; chặn bài rỗng và tài khoản khóa")
    void createPost_rejectsInvalidInputAndState() {
        when(userRepository.findByUsername(anyString())).thenAnswer(inv ->
                "inactive_user".equals(inv.getArgument(0)) ? Optional.of(inactiveUser) : Optional.of(activeUser));

        // Bước 1: mediaAssetIds trùng lặp -> 400
        BadRequestException dup = assertThrows(BadRequestException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Test duplicate").mediaAssetIds(List.of(101L, 101L)).build(), "active_user"));
        assertEquals("Danh sách ảnh chứa định danh trùng lặp", dup.getMessage(), "TC-UNIT-COMM-17 bước 1");

        // Bước 2: hơn 5 ảnh -> 400
        BadRequestException max = assertThrows(BadRequestException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Test max 5")
                        .mediaAssetIds(List.of(1L, 2L, 3L, 4L, 5L, 6L)).build(), "active_user"));
        assertEquals("Vượt quá giới hạn tối đa 5 ảnh", max.getMessage(), "TC-UNIT-COMM-17 bước 2");

        // Bước 3: media không tồn tại -> 404
        when(mediaAssetRepository.findByIdsForUpdate(List.of(999L))).thenReturn(Collections.emptyList());
        ResourceNotFoundException missing = assertThrows(ResourceNotFoundException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Test missing").mediaAssetIds(List.of(999L)).build(), "active_user"));
        assertEquals("Tệp phương tiện không tồn tại", missing.getMessage(), "TC-UNIT-COMM-17 bước 3");

        // Bước 4: media của người khác -> 404 chống dò xét (anti-enumeration)
        when(mediaAssetRepository.findByIdsForUpdate(List.of(202L))).thenReturn(List.of(asset(202L, otherUser, MediaAssetStatus.UNATTACHED)));
        ResourceNotFoundException unowned = assertThrows(ResourceNotFoundException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Attempting unowned asset").mediaAssetIds(List.of(202L)).build(), "active_user"));
        assertEquals("Tệp phương tiện không tồn tại hoặc bạn không có quyền truy cập", unowned.getMessage(), "TC-UNIT-COMM-17 bước 4");

        // Bước 5: media đã ATTACHED trong bài khác -> 409
        when(mediaAssetRepository.findByIdsForUpdate(List.of(303L))).thenReturn(List.of(asset(303L, activeUser, MediaAssetStatus.ATTACHED)));
        ConflictException attached = assertThrows(ConflictException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Test attached conflict").mediaAssetIds(List.of(303L)).build(), "active_user"));
        assertEquals("Tệp phương tiện đã được sử dụng trong bài viết khác", attached.getMessage(), "TC-UNIT-COMM-17 bước 5");

        // Bước 6: media đang DELETING -> 409
        when(mediaAssetRepository.findByIdsForUpdate(List.of(404L))).thenReturn(List.of(asset(404L, activeUser, MediaAssetStatus.DELETING)));
        ConflictException deleting = assertThrows(ConflictException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Test deleting conflict").mediaAssetIds(List.of(404L)).build(), "active_user"));
        assertEquals("Tệp phương tiện đang được xóa hoặc không còn khả dụng", deleting.getMessage(), "TC-UNIT-COMM-17 bước 6");

        // Bước 7: bài rỗng (không chữ, không ảnh, không itinerary) -> 400 theo BR-15
        BadRequestException empty = assertThrows(BadRequestException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("   ").build(), "active_user"));
        assertEquals("Bài viết phải có ít nhất nội dung văn bản, ảnh hoặc lịch trình", empty.getMessage(), "TC-UNIT-COMM-17 bước 7");

        // Bước 8: tài khoản INACTIVE -> 403 theo BR-01
        ForbiddenException locked = assertThrows(ForbiddenException.class, () -> postService.createPost(
                CreatePostRequest.builder().content("Inactive trying to post").build(), "inactive_user"));
        assertEquals("Tài khoản của bạn đang tạm khóa hoặc chưa được kích hoạt", locked.getMessage(), "TC-UNIT-COMM-17 bước 8");

        verify(postRepository, never()).save(any(Post.class));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-18: Chi tiết bài — ẩn bài chờ kiểm duyệt và bài riêng tư với người ngoài (404 chống dò); FRIENDS chỉ bạn bè hai chiều xem được")
    void getPostById_visibilityRules() {
        // Bước 1: bài PENDING -> người khác nhận 404, không lộ media
        Post pending = Post.builder().postId(502L).author(activeUser).content("Awaiting review")
                .status(PostStatus.PENDING).visibility(PostVisibility.PUBLIC).build();
        when(postRepository.findByIdWithDetails(502L)).thenReturn(Optional.of(pending));
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        assertThrows(ResourceNotFoundException.class, () -> postService.getPostById(502L, "other_user"),
                "TC-UNIT-COMM-18 bước 1");
        verify(postMediaRepository, never()).findByPost_PostIdOrderByDisplayOrderAsc(502L);

        // Bước 2: bài PRIVATE của người khác -> 404 (không phải 403) để chống dò tồn tại
        Post priv = Post.builder().postId(400L).author(activeUser).content("Nhật ký riêng tư")
                .visibility(PostVisibility.PRIVATE).status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(400L)).thenReturn(Optional.of(priv));
        ResourceNotFoundException hidden = assertThrows(ResourceNotFoundException.class,
                () -> postService.getPostById(400L, "other_user"));
        assertEquals("Bài viết không tồn tại", hidden.getMessage(), "TC-UNIT-COMM-18 bước 2");

        // Bước 3: bài FRIENDS — chưa phải bạn bè -> 403
        Post friends = Post.builder().postId(300L).author(activeUser).content("Chỉ bạn bè thấy")
                .visibility(PostVisibility.FRIENDS).status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(300L)).thenReturn(Optional.of(friends));
        when(friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.empty());
        ForbiddenException noFriend = assertThrows(ForbiddenException.class,
                () -> postService.getPostById(300L, "other_user"));
        assertEquals("Bài viết này chỉ dành cho bạn bè", noFriend.getMessage(), "TC-UNIT-COMM-18 bước 3");

        // Bước 4: đã là bạn bè hai chiều -> xem được nội dung
        Friendship mutual = new Friendship();
        mutual.setStatus(FriendshipStatus.ACCEPTED);
        when(friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(1, 3)).thenReturn(Optional.of(mutual));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(300L)).thenReturn(Collections.emptyList());
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(300L, 3)).thenReturn(false);
        PostResponse seen = postService.getPostById(300L, "other_user");
        assertEquals("Chỉ bạn bè thấy", seen.getContent(), "TC-UNIT-COMM-18 bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-COMM-19: Thẻ itinerary đính kèm — hiển thị thẻ khi PUBLIC/ACTIVE; ẩn thẻ trả cờ UNAVAILABLE khi PRIVATE hoặc không đủ điều kiện")
    void attachedItineraryPrivacy() {
        // Bước 1: itinerary PUBLIC/ACTIVE -> thẻ đầy đủ, không cờ lỗi
        Itinerary pubItin = Itinerary.builder().itineraryId(10).user(otherUser).title("Chuyến đi Đà Lạt")
                .coverImage("https://img.com/dalat.jpg").totalDays(3)
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build();
        Post p1 = Post.builder().postId(200L).author(activeUser).itinerary(pubItin)
                .content("Chia sẻ lịch trình").visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(200L)).thenReturn(Optional.of(p1));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(200L)).thenReturn(Collections.emptyList());
        PostResponse ok = postService.getPostById(200L, null);
        assertNotNull(ok.getItinerary(), "TC-UNIT-COMM-19 bước 1");
        assertEquals("Chuyến đi Đà Lạt", ok.getItinerary().getTitle());
        assertEquals(3, ok.getItinerary().getTotalDays());
        assertEquals(3, ok.getItinerary().getOwner().getUserId());
        assertFalse(ok.isItineraryUnavailable());
        assertNull(ok.getItineraryUnavailableReason());

        // Bước 2: itinerary PRIVATE -> ẩn thẻ, bật cờ UNAVAILABLE
        Itinerary privItin = Itinerary.builder().itineraryId(20).user(otherUser).title("Lịch trình bí mật")
                .visibility(Visibility.PRIVATE).status(ItineraryStatus.ACTIVE).build();
        Post p2 = Post.builder().postId(201L).author(activeUser).itinerary(privItin)
                .content("Chia sẻ lịch trình bí mật").visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(201L)).thenReturn(Optional.of(p2));
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(201L)).thenReturn(Collections.emptyList());
        PostResponse blocked = postService.getPostById(201L, null);
        assertNull(blocked.getItinerary(), "TC-UNIT-COMM-19 bước 2");
        assertTrue(blocked.isItineraryUnavailable());
        assertEquals("UNAVAILABLE", blocked.getItineraryUnavailableReason());
    }

    @Test
    @DisplayName("TC-UNIT-COMM-20: Feed công khai và feed theo dõi — gộp media theo thứ tự hiển thị, trạng thái thích của người xem, chặn trang âm, trả trang rỗng không truy vấn thừa")
    void feedsBatchingAndGuards() {
        // Bước 1: feed công khai — media đúng thứ tự + likedByMe + owner
        Post post1 = Post.builder().postId(100L).author(activeUser).content("Post 1")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).likeCount(5).commentCount(2)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findPublicFeed(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(post1)));
        MediaAsset ma1 = MediaAsset.builder().mediaAssetId(1L).secureUrl("https://res.cloudinary.com/img1.jpg").build();
        MediaAsset ma2 = MediaAsset.builder().mediaAssetId(2L).secureUrl("https://res.cloudinary.com/img2.jpg").build();
        when(postMediaRepository.findByPostIdsWithAsset(List.of(100L))).thenReturn(List.of(
                PostMedia.builder().post(post1).mediaAsset(ma1).displayOrder(0).build(),
                PostMedia.builder().post(post1).mediaAsset(ma2).displayOrder(1).build()));
        when(postLikeRepository.findLikedPostIds(List.of(100L), 1)).thenReturn(List.of(100L));
        PageResponse<PostResponse> feed = postService.getPublicFeed(0, 10, "active_user");
        assertEquals(1, feed.getContent().size(), "TC-UNIT-COMM-20 bước 1");
        PostResponse item = feed.getContent().get(0);
        assertEquals(100L, item.getPostId());
        assertEquals(List.of("https://res.cloudinary.com/img1.jpg", "https://res.cloudinary.com/img2.jpg"), item.getMediaUrls());
        assertTrue(item.isLikedByMe());
        assertTrue(item.isOwner());

        // Bước 2: feed theo dõi — kẹp pageSize về 50, batch media + like state
        Post owned = Post.builder().postId(7L).author(activeUser).content("Visible post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(postRepository.findFollowingFeed(eq(3), any())).thenAnswer(inv ->
                new PageImpl<>(List.of(owned), inv.getArgument(1), 1));
        MediaAsset asset12 = MediaAsset.builder().mediaAssetId(12L).secureUrl("https://example.test/photo.jpg").build();
        when(postMediaRepository.findByPostIdsWithAsset(List.of(7L))).thenReturn(List.of(
                PostMedia.builder().post(owned).mediaAsset(asset12).displayOrder(1).build()));
        when(postLikeRepository.findLikedPostIds(List.of(7L), 3)).thenReturn(List.of(7L));
        PageResponse<PostResponse> following = postService.getFollowingFeed(0, 100, "other_user");
        PostResponse fItem = following.getContent().getFirst();
        assertEquals(50, following.getPageSize(), "TC-UNIT-COMM-20 bước 2: pageSize phải bị kẹp max 50");
        assertTrue(fItem.isLikedByMe());
        assertFalse(fItem.isOwner());
        assertEquals(List.of(12L), fItem.getMediaAssetIds());
        assertEquals(List.of("https://example.test/photo.jpg"), fItem.getMediaUrls());

        // Bước 3: trang âm -> 400; trang rỗng -> không truy vấn media/like thừa
        assertThrows(BadRequestException.class, () -> postService.getFollowingFeed(-1, 10, "other_user"),
                "TC-UNIT-COMM-20 bước 3a");
        reset(postMediaRepository, postLikeRepository);
        when(postRepository.findFollowingFeed(eq(3), any())).thenAnswer(inv -> Page.empty(inv.getArgument(1)));
        assertTrue(postService.getFollowingFeed(0, 10, "other_user").getContent().isEmpty(), "TC-UNIT-COMM-20 bước 3b");
        verifyNoInteractions(postMediaRepository, postLikeRepository);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-21: Thích/bỏ thích — idempotent: thích lại không cộng dồn, bỏ khi chưa thích không trừ; thông báo đúng một lần")
    void likeUnlikeIdempotent() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        Post post = Post.builder().postId(500L).author(otherUser).visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE).likeCount(0).build();
        when(postRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(post));
        when(postRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(post));

        // Bước 1: thích lần đầu -> lưu quan hệ, cộng 1, gửi notify
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(500L, 1)).thenReturn(false);
        postService.likePost(500L, "active_user");
        verify(postLikeRepository).save(any(PostLike.class));
        verify(postRepository).incrementLikeCount(500L);
        verify(socialNotifications).postLiked(post, activeUser);

        // Bước 2: thích lại khi đã thích -> không cộng dồn, không notify lặp
        when(postLikeRepository.existsByPost_PostIdAndUser_UserId(500L, 1)).thenReturn(true);
        postService.likePost(500L, "active_user");
        verify(postRepository, times(1)).incrementLikeCount(500L);
        verify(socialNotifications, times(1)).postLiked(post, activeUser);

        // Bước 3: bỏ thích khi đã thích -> xóa quan hệ, trừ 1, notify unliked
        postService.unlikePost(500L, "active_user");
        verify(postLikeRepository).deleteByPost_PostIdAndUser_UserId(500L, 1);
        verify(postRepository).decrementLikeCount(500L);
        verify(socialNotifications).postUnliked(post, activeUser);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-22: Thêm bình luận — comment gốc lưu đúng content object và tăng bộ đếm; reply liên kết parent/root/replyToUser")
    void addCommentRootAndReply() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));

        // Bước 1: comment gốc (không parent)
        Post post = Post.builder().postId(600L).author(otherUser).visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE).commentCount(0).build();
        post.setContentObject(postObject(post, 6000L));
        when(postRepository.findByIdWithDetails(600L)).thenReturn(Optional.of(post));
        when(postCommentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setCommentId(701);
            c.setCreatedAt(LocalDateTime.now());
            c.setUpdatedAt(LocalDateTime.now());
            return c;
        });
        PostCommentResponse flat = postService.addComment(600L,
                new CreatePostCommentRequest("Thật là một hành trình thú vị!"), "active_user");
        assertEquals(701L, flat.getCommentId(), "TC-UNIT-COMM-22 bước 1");
        assertEquals("Thật là một hành trình thú vị!", flat.getContent());
        verify(postRepository).incrementCommentCount(600L);
        verify(socialNotifications).postComment(argThat(c -> c.getParentComment() == null
                && c.getContentObject().getPost().getPostId().equals(600L)));

        // Bước 2: reply vào comment gốc số 10
        Post threadPost = Post.builder().postId(300L).author(activeUser).visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE).build();
        threadPost.setContentObject(postObject(threadPost, 3000L));
        Comment root = Comment.builder().commentId(10).contentObject(threadPost.getContentObject())
                .user(activeUser).content("Bình luận gốc").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(300L)).thenReturn(Optional.of(threadPost));
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(root));
        when(postCommentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setCommentId(20);
            c.setCreatedAt(LocalDateTime.now());
            c.setUpdatedAt(LocalDateTime.now());
            return c;
        });
        PostCommentResponse reply = postService.addComment(300L, CreatePostCommentRequest.builder()
                .content("Trả lời bình luận số 10").parentCommentId(10L).build(), "other_user");
        assertEquals(20L, reply.getCommentId(), "TC-UNIT-COMM-22 bước 2");
        assertEquals(10L, reply.getParentCommentId());
        assertEquals(10L, reply.getRootCommentId());
        assertNotNull(reply.getReplyToUser());
        assertEquals(activeUser.getUserId(), reply.getReplyToUser().getUserId());
        verify(postRepository).incrementCommentCount(300L);
        verify(socialNotifications).postComment(argThat(c -> c.getParentComment() == root
                && c.getParentComment().getUser().getUserId().equals(activeUser.getUserId())));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-23: Đọc bình luận — trang root loại trừ reply kèm count gộp một truy vấn; endpoint flat giữ hợp đồng cũ; trang reply giữ parent trực tiếp và root")
    void commentReadingPagesContract() {
        // Bước 1: trang root — chỉ root, replyCount gộp từ một query
        Post p1 = Post.builder().postId(601L).author(otherUser).visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        p1.setContentObject(postObject(p1, 6001L));
        Comment root1 = Comment.builder().commentId(10).contentObject(p1.getContentObject()).user(activeUser)
                .content("Bình luận gốc").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(601L)).thenReturn(Optional.of(p1));
        when(postCommentRepository.pageVisibleRoots(eq(6001L), eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(root1), PageRequest.of(0, 20), 1));
        when(postCommentRepository.countActiveRepliesByRootIds(List.of(10), CommentStatus.ACTIVE))
                .thenReturn(Collections.singletonList(new Object[]{10, 3L}));
        PageResponse<PostCommentResponse> roots = postService.getCommentRoots(601L, 0, 20, null);
        assertEquals(1, roots.getContent().size(), "TC-UNIT-COMM-23 bước 1");
        assertEquals(10L, roots.getContent().getFirst().getCommentId());
        assertEquals(3, roots.getContent().getFirst().getReplyCount());
        verify(postCommentRepository).countActiveRepliesByRootIds(List.of(10), CommentStatus.ACTIVE);

        // Bước 2: endpoint flat cũ — trả cả root lẫn reply, giữ parentCommentId
        Post p2 = Post.builder().postId(603L).author(otherUser).visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        p2.setContentObject(postObject(p2, 6003L));
        Comment flatRoot = Comment.builder().commentId(30).contentObject(p2.getContentObject()).user(activeUser)
                .content("Root").status(CommentStatus.ACTIVE).build();
        Comment flatReply = Comment.builder().commentId(31).contentObject(p2.getContentObject()).user(otherUser)
                .parentComment(flatRoot).rootComment(flatRoot).content("Reply").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(603L)).thenReturn(Optional.of(p2));
        when(postCommentRepository.pageActiveByObject(eq(6003L), eq(CommentStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(flatRoot, flatReply), PageRequest.of(0, 20), 2));
        when(postCommentRepository.countActiveRepliesByRootIds(List.of(30), CommentStatus.ACTIVE))
                .thenReturn(Collections.singletonList(new Object[]{30, 1L}));
        PageResponse<PostCommentResponse> flatPage = postService.getComments(603L, 0, 20, null);
        assertEquals(2, flatPage.getContent().size(), "TC-UNIT-COMM-23 bước 2");
        assertEquals(31L, flatPage.getContent().get(1).getCommentId());
        assertEquals(30L, flatPage.getContent().get(1).getParentCommentId());

        // Bước 3: trang thread reply — reply lồng nhau vẫn giữ root chung và parent trực tiếp
        Post p3 = Post.builder().postId(602L).author(otherUser).visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        p3.setContentObject(postObject(p3, 6002L));
        Comment tRoot = Comment.builder().commentId(20).contentObject(p3.getContentObject()).user(activeUser)
                .content("Gốc").status(CommentStatus.ACTIVE).build();
        Comment lv1 = Comment.builder().commentId(21).contentObject(p3.getContentObject()).user(otherUser)
                .parentComment(tRoot).rootComment(tRoot).content("Reply cấp 1").status(CommentStatus.ACTIVE).build();
        Comment lv2 = Comment.builder().commentId(22).contentObject(p3.getContentObject()).user(activeUser)
                .parentComment(lv1).rootComment(tRoot).content("Reply cấp 2").status(CommentStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(602L)).thenReturn(Optional.of(p3));
        when(postCommentRepository.findById(20)).thenReturn(Optional.of(tRoot));
        when(postCommentRepository.pageThreadReplies(eq(6002L), eq(20), eq(CommentStatus.ACTIVE), eq(CommentStatus.DELETED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(lv1, lv2), PageRequest.of(0, 20), 2));
        PageResponse<PostCommentResponse> thread = postService.getCommentReplies(602L, 20L, 0, 20, null);
        assertEquals(2, thread.getContent().size(), "TC-UNIT-COMM-23 bước 3");
        assertEquals(20L, thread.getContent().get(0).getRootCommentId());
        assertEquals(20L, thread.getContent().get(1).getRootCommentId());
        assertEquals(21L, thread.getContent().get(1).getParentCommentId());
    }

    @Test
    @DisplayName("TC-UNIT-COMM-24: Sửa bình luận (BR-14) — tác giả sửa được và chuẩn hóa khoảng trắng; admin không được sửa hộ; comment đã xóa không khôi phục; chặn bình luận lạc bài trước mọi ghi")
    void updateCommentOwnershipPolicy() {
        Post post = Post.builder().postId(7L).author(activeUser).content("Visible post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post, 700L));
        when(userRepository.findByUsername("other_user")).thenReturn(Optional.of(otherUser));
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        Comment comment = Comment.builder().commentId(10).user(otherUser).contentObject(post.getContentObject())
                .content("before").status(CommentStatus.ACTIVE).build();
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(comment));
        when(postCommentRepository.save(comment)).thenReturn(comment);

        // Bước 1: tác giả sửa -> content được trim, gắn updatedAt
        var response = postService.updateComment(7L, 10L, new UpdatePostCommentRequest("  edited  "), "other_user");
        assertEquals("edited", response.getContent(), "TC-UNIT-COMM-24 bước 1");
        assertEquals(3, response.getAuthor().getUserId());
        assertTrue(response.isOwner());
        assertNotNull(comment.getUpdatedAt());

        // Bước 2: admin không phải tác giả -> 403 (chỉ tác giả hoặc quản trị theo BR-14 — ở đây chặn sửa hộ)
        assertThrows(ForbiddenException.class,
                () -> postService.updateComment(7L, 10L, new UpdatePostCommentRequest("attack"), "admin_user"),
                "TC-UNIT-COMM-24 bước 2");

        // Bước 3: comment DELETED -> 404, không khôi phục
        comment.setStatus(CommentStatus.DELETED);
        assertThrows(ResourceNotFoundException.class,
                () -> postService.updateComment(7L, 10L, new UpdatePostCommentRequest("restore"), "other_user"),
                "TC-UNIT-COMM-24 bước 3");
        comment.setStatus(CommentStatus.ACTIVE);

        // Bước 4: bình luận thuộc bài khác (objectId lạ) -> 404 trước mọi mutation
        ContentObject foreign = new ContentObject(ContentObjectType.POST);
        foreign.setObjectId(999L);
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(
                Comment.builder().user(activeUser).contentObject(foreign).build()));
        assertThrows(ResourceNotFoundException.class,
                () -> postService.updateComment(7L, 10L, new UpdatePostCommentRequest("attack"), "active_user"),
                "TC-UNIT-COMM-24 bước 4");
        verify(postCommentRepository, never()).delete(any(Comment.class));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-25: Xóa bình luận — chủ bài xóa mềm được comment người khác đúng một lần (không gỡ cả thread); lặp lại không trừ bộ đếm hai lần; chặn xóa bình luận lạc bài")
    void deleteCommentModerationPolicy() {
        Post post = Post.builder().postId(7L).author(activeUser).content("Visible post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        post.setContentObject(postObject(post, 700L));
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(post));
        Comment comment = Comment.builder().commentId(10).user(otherUser).contentObject(post.getContentObject())
                .content("original").status(CommentStatus.ACTIVE).build();
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(comment));

        // Bước 1+2: chủ bài xóa mềm hai lần liên tiếp
        postService.deleteComment(7L, 10L, "active_user");
        postService.deleteComment(7L, 10L, "active_user");

        // Bước 3: chỉ xóa mềm một lần, giữ content object của bài
        assertEquals(CommentStatus.DELETED, comment.getStatus(), "TC-UNIT-COMM-25 bước 3");
        assertSame(post.getContentObject(), comment.getContentObject());
        verify(postCommentRepository, times(1)).save(comment);
        verify(postRepository, times(1)).decrementCommentCount(7L);
        verify(postCommentRepository, never()).delete(any(Comment.class));

        // Bước 4: comment lạc bài -> 404, không ghi xóa, không trừ bộ đếm
        ContentObject foreign = new ContentObject(ContentObjectType.POST);
        foreign.setObjectId(999L);
        when(postCommentRepository.findById(10)).thenReturn(Optional.of(
                Comment.builder().user(activeUser).contentObject(foreign).build()));
        assertThrows(ResourceNotFoundException.class, () -> postService.deleteComment(7L, 10L, "active_user"),
                "TC-UNIT-COMM-25 bước 4");
        verify(postRepository, times(1)).decrementCommentCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-COMM-26: Xóa bài — tác giả xóa mềm giữ media ATTACHED; admin purge cứng chuyển media DELETING và dọn like/comment/media/link")
    void deleteAndPurgePost() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));

        // Bước 1: xóa mềm bởi tác giả
        Post soft = Post.builder().postId(700L).author(activeUser).status(PostStatus.ACTIVE).build();
        when(postRepository.findById(700L)).thenReturn(Optional.of(soft));
        postService.deletePost(700L, "active_user");
        assertEquals(PostStatus.DELETED, soft.getStatus(), "TC-UNIT-COMM-26 bước 1");
        assertNotNull(soft.getDeletedAt());
        verify(postRepository).save(soft);
        verifyNoInteractions(mediaAssetRepository);

        // Bước 2: purge cứng bởi admin -> media DELETING + dọn toàn bộ vệ tinh
        Post hard = Post.builder().postId(800L).author(activeUser).status(PostStatus.DELETED).build();
        hard.setContentObject(postObject(hard, 8000L));
        when(postRepository.findById(800L)).thenReturn(Optional.of(hard));
        MediaAsset attached = MediaAsset.builder().mediaAssetId(900L).status(MediaAssetStatus.ATTACHED).build();
        when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(800L)).thenReturn(List.of(
                PostMedia.builder().post(hard).mediaAsset(attached).displayOrder(0).build()));
        postService.purgePost(800L, "admin_user");
        assertEquals(MediaAssetStatus.DELETING, attached.getStatus(), "TC-UNIT-COMM-26 bước 2");
        verify(mediaAssetRepository).save(attached);
        verify(postLikeRepository).deleteByPost_PostId(800L);
        verify(postCommentRepository).deleteByContentObject_ObjectId(8000L);
        verify(postMediaRepository).deleteByPost_PostId(800L);
        verify(postRepository).delete(hard);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-27: Retry dọn media — admin chỉ retry được asset đang DELETING (reset dead-letter và bộ đếm); asset trạng thái khác -> 409, không ghi")
    void retryMediaAssetStateGuard() {
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));

        // Bước 1: asset DELETING -> reset retryCount, bỏ dead-letter
        MediaAsset deleting = MediaAsset.builder().mediaAssetId(990L).status(MediaAssetStatus.DELETING)
                .retryCount(4).deadLetteredAt(LocalDateTime.now()).lastError("Cloudinary unavailable").build();
        when(mediaAssetRepository.findByIdsForUpdate(List.of(990L))).thenReturn(List.of(deleting));
        when(mediaAssetRepository.save(any(MediaAsset.class))).thenAnswer(inv -> inv.getArgument(0));
        assertDoesNotThrow(() -> postService.retryMediaAsset(990L, "admin_user"), "TC-UNIT-COMM-27 bước 1");
        assertNull(deleting.getDeadLetteredAt());
        assertEquals(0, deleting.getRetryCount());
        verify(mediaAssetRepository).save(deleting);

        // Bước 2: asset ATTACHED -> 409, không ghi
        MediaAsset attached = MediaAsset.builder().mediaAssetId(991L).status(MediaAssetStatus.ATTACHED).build();
        when(mediaAssetRepository.findByIdsForUpdate(List.of(991L))).thenReturn(List.of(attached));
        assertThrows(ConflictException.class, () -> postService.retryMediaAsset(991L, "admin_user"),
                "TC-UNIT-COMM-27 bước 2");
        verify(mediaAssetRepository, never()).save(attached);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-28: Kiểm duyệt bài — admin ACTIVE→HIDDEN có lý do và notify; PENDING→REJECTED giữ lý do; chặn xử lý lại khi đã ẩn sẵn")
    void moderatePostTransitions() {
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        lenient().when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));

        // Bước 1: ACTIVE -> HIDDEN: khóa dòng, đổi trạng thái, notify chuyển tiếp
        Post active = new Post();
        active.setPostId(501L);
        active.setAuthor(activeUser);
        active.setStatus(PostStatus.ACTIVE);
        active.setVisibility(PostVisibility.PUBLIC);
        when(postRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(active));
        lenient().when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(501L)).thenReturn(List.of());
        postService.moderatePost(501L, ModeratePostRequest.builder()
                .status(PostStatus.HIDDEN).moderationReason("policy").build(), "admin_user");
        assertEquals(PostStatus.HIDDEN, active.getStatus(), "TC-UNIT-COMM-28 bước 1");
        verify(socialNotifications).postModerationTransition(eq(active), any(User.class),
                eq(PostStatus.ACTIVE), eq(PostStatus.HIDDEN), anyString());

        // Bước 2: PENDING -> REJECTED: lưu lý do kiểm duyệt
        Post pending = Post.builder().postId(503L).author(activeUser).status(PostStatus.PENDING)
                .visibility(PostVisibility.PUBLIC).build();
        when(postRepository.findByIdForUpdate(503L)).thenReturn(Optional.of(pending));
        lenient().when(postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(503L)).thenReturn(List.of());
        postService.moderatePost(503L, ModeratePostRequest.builder()
                .status(PostStatus.REJECTED).moderationReason("Thiếu nguồn ảnh").build(), "admin_user");
        assertEquals(PostStatus.REJECTED, pending.getStatus(), "TC-UNIT-COMM-28 bước 2");
        assertEquals("Thiếu nguồn ảnh", pending.getModerationReason());
        verify(socialNotifications).postModerationTransition(eq(pending), any(User.class),
                eq(PostStatus.PENDING), eq(PostStatus.REJECTED), eq("Thiếu nguồn ảnh"));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-29: Báo cáo vi phạm — tạo report PENDING (BR-16); tự báo bài mình -> 400; RESOLVED ẩn bài + notify một lần; bài đã ẩn không ẩn lại; DISMISSED không đụng bài; thiếu bài thì giao dịch fail nguyên tử; không xử lý report đã đóng")
    void reportLifecycle() {
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        lenient().when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));

        // Bước 1: tạo report hợp lệ -> PENDING
        Post post = Post.builder().postId(900L).author(otherUser).visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(900L)).thenReturn(Optional.of(post));
        when(postReportRepository.save(any(PostReport.class))).thenAnswer(inv -> {
            PostReport r = inv.getArgument(0);
            r.setReportId(11L);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });
        PostReportResponse created = postService.reportPost(900L,
                new CreatePostReportRequest("Spam", "Nội dung quảng cáo sai sự thật"), "active_user");
        assertEquals(11L, created.getReportId(), "TC-UNIT-COMM-29 bước 1");
        assertEquals("Spam", created.getReason());
        assertEquals(ReportStatus.PENDING, created.getStatus());

        // Bước 2: tự báo bài của mình -> 400
        Post own = Post.builder().postId(950L).author(activeUser).visibility(PostVisibility.PUBLIC)
                .status(PostStatus.ACTIVE).build();
        when(postRepository.findByIdWithDetails(950L)).thenReturn(Optional.of(own));
        BadRequestException self = assertThrows(BadRequestException.class,
                () -> postService.reportPost(950L, new CreatePostReportRequest("Spam", null), "active_user"));
        assertEquals("Bạn không thể tự báo cáo bài viết của chính mình", self.getMessage(), "TC-UNIT-COMM-29 bước 2");

        // Bước 3: RESOLVED -> ẩn bài, notify chuyển tiếp + resolved, audit 2 lần
        PostReport saved = PostReport.builder().reportId(11L).post(post).reporter(activeUser)
                .reason("Spam").status(ReportStatus.PENDING).createdAt(LocalDateTime.now()).build();
        when(postReportRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(saved));
        when(postRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(post));
        PostReportResponse resolved = postService.resolveReport(11L, ReportStatus.RESOLVED,
                "Vi phạm tiêu chuẩn cộng đồng", "admin_user");
        assertEquals(ReportStatus.RESOLVED, resolved.getStatus(), "TC-UNIT-COMM-29 bước 3");
        assertEquals(99, resolved.getResolvedBy().getUserId());
        assertEquals(PostStatus.HIDDEN, post.getStatus());
        assertEquals("Vi phạm tiêu chuẩn cộng đồng", post.getModerationReason());
        verify(postRepository).save(post);
        verify(socialNotifications).postModerationTransition(post, adminUser, PostStatus.ACTIVE, PostStatus.HIDDEN, "Vi phạm tiêu chuẩn cộng đồng");
        verify(socialNotifications).reportResolved(saved, adminUser);
        verify(auditLogService, times(2)).logStrictAction(any());

        // Bước 4: bài đã HIDDEN -> RESOLVED không ẩn lại, không notify trùng chuyển tiếp
        Post alreadyHidden = Post.builder().postId(901L).author(otherUser).status(PostStatus.HIDDEN)
                .visibility(PostVisibility.PUBLIC).build();
        PostReport hiddenReport = PostReport.builder().reportId(12L).post(alreadyHidden).reporter(activeUser)
                .reason("Spam").status(ReportStatus.PENDING).build();
        when(postReportRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(hiddenReport));
        when(postRepository.findByIdForUpdate(901L)).thenReturn(Optional.of(alreadyHidden));
        PostReportResponse r2 = postService.resolveReport(12L, ReportStatus.RESOLVED, "Đã ẩn từ trước", "admin_user");
        assertEquals(ReportStatus.RESOLVED, r2.getStatus(), "TC-UNIT-COMM-29 bước 4");
        assertEquals(PostStatus.HIDDEN, alreadyHidden.getStatus());
        verify(postRepository, never()).save(alreadyHidden);
        verify(socialNotifications, never()).postModerationTransition(eq(alreadyHidden), any(), any(), any(), any());
        verify(socialNotifications).reportResolved(hiddenReport, adminUser);

        // Bước 5: DISMISSED -> chỉ cập nhật report, bài giữ nguyên
        Post kept = Post.builder().postId(902L).author(otherUser).status(PostStatus.ACTIVE)
                .visibility(PostVisibility.PUBLIC).build();
        PostReport dismiss = PostReport.builder().reportId(13L).post(kept).reporter(activeUser)
                .reason("Không vi phạm").status(ReportStatus.PENDING).build();
        when(postReportRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(dismiss));
        PostReportResponse r3 = postService.resolveReport(13L, ReportStatus.DISMISSED, null, "admin_user");
        assertEquals(ReportStatus.DISMISSED, r3.getStatus(), "TC-UNIT-COMM-29 bước 5");
        assertEquals(PostStatus.ACTIVE, kept.getStatus());
        verify(postRepository, never()).findByIdForUpdate(902L);

        // Bước 6: bài đích không tải được -> 404 nguyên tử, report vẫn PENDING, không notify/audit
        Post orphan = Post.builder().postId(903L).author(otherUser).status(PostStatus.ACTIVE).build();
        PostReport orphanReport = PostReport.builder().reportId(14L).post(orphan).reporter(activeUser)
                .reason("Spam").status(ReportStatus.PENDING).build();
        when(postReportRepository.findByIdForUpdate(14L)).thenReturn(Optional.of(orphanReport));
        when(postRepository.findByIdForUpdate(903L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> postService.resolveReport(14L, ReportStatus.RESOLVED, "Spam", "admin_user"),
                "TC-UNIT-COMM-29 bước 6");
        assertEquals(ReportStatus.PENDING, orphanReport.getStatus());
        verify(postReportRepository, never()).save(orphanReport);

        // Bước 7: report đã RESOLVED -> 400, không xử lý hai lần
        Post done = Post.builder().postId(904L).author(otherUser).status(PostStatus.HIDDEN).build();
        PostReport closed = PostReport.builder().reportId(15L).post(done).reporter(activeUser)
                .reason("Spam").status(ReportStatus.RESOLVED).build();
        when(postReportRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(closed));
        assertThrows(BadRequestException.class,
                () -> postService.resolveReport(15L, ReportStatus.RESOLVED, "Spam", "admin_user"),
                "TC-UNIT-COMM-29 bước 7");
        verify(postRepository, never()).findByIdForUpdate(904L);
    }

    @Test
    @DisplayName("TC-UNIT-COMM-30: Bài của tôi — chủ sở hữu thấy cả bài riêng tư; trang admin giữ trạng thái kiểm duyệt, kẹp pageSize, bắt buộc quyền ADMIN và chặn tham số lệch")
    void ownerAndAdminListing() {
        // Bước 1: chủ xem cả PRIVATE lẫn PUBLIC của mình
        when(userRepository.findByUsername("active_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.findById(activeUser.getUserId())).thenReturn(Optional.of(activeUser));
        Post pub = Post.builder().postId(1L).author(activeUser).content("Public post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).build();
        Post mine = Post.builder().postId(2L).author(activeUser).content("Private post")
                .visibility(PostVisibility.PRIVATE).status(PostStatus.ACTIVE).build();
        when(postRepository.findUserPostsAll(eq(activeUser.getUserId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pub, mine)));
        when(postMediaRepository.findByPostIdsWithAsset(anyList())).thenReturn(Collections.emptyList());
        PageResponse<PostResponse> mineFeed = postService.getUserPosts(null, 0, 10, "active_user");
        assertEquals(2, mineFeed.getContent().size(), "TC-UNIT-COMM-30 bước 1");
        assertEquals(2L, mineFeed.getContent().get(1).getPostId());

        // Bước 2: danh sách kiểm duyệt — kẹp pageSize 50, giữ trạng thái HIDDEN
        Post hidden = Post.builder().postId(7L).author(activeUser).content("Visible post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.HIDDEN).build();
        when(postRepository.findByStatus(eq(PostStatus.HIDDEN), any())).thenAnswer(inv ->
                new PageImpl<>(List.of(hidden), inv.getArgument(1), 1));
        PageResponse<PostResponse> adminList = postService.getAdminPosts(PostStatus.HIDDEN, 0, 100);
        assertEquals(50, adminList.getPageSize(), "TC-UNIT-COMM-30 bước 2");
        assertEquals(PostStatus.HIDDEN, adminList.getContent().getFirst().getStatus());
        assertThrows(BadRequestException.class, () -> postService.getAdminPosts(null, 0, 0), "TC-UNIT-COMM-30 bước 2b");

        // Bước 3: chi tiết bàiadmin — ADMIN xem được, USER bị 403
        when(userRepository.findByUsername("admin_user")).thenReturn(Optional.of(adminUser));
        when(postRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(hidden));
        assertEquals(7L, postService.getAdminPostById(7L, "admin_user").getPostId(), "TC-UNIT-COMM-30 bước 3");
        assertThrows(ForbiddenException.class, () -> postService.getAdminPostById(7L, "active_user"), "TC-UNIT-COMM-30 bước 3b");

        // Bước 4: danh sách + chi tiết report — map reporter/resolver, chỉ ADMIN, chặn id lạ và phân trang lệch
        PostReport report = PostReport.builder().reportId(9L).post(hidden).reporter(otherUser)
                .reason("spam").details("evidence").status(ReportStatus.RESOLVED).resolvedBy(adminUser)
                .resolvedAt(LocalDateTime.of(2026, 1, 1, 8, 0)).build();
        when(postReportRepository.findByStatus(eq(ReportStatus.RESOLVED), any())).thenAnswer(inv ->
                new PageImpl<>(List.of(report), inv.getArgument(1), 1));
        PageResponse<PostReportResponse> reports = postService.getAdminReports(ReportStatus.RESOLVED, 0, 100);
        assertEquals(50, reports.getPageSize(), "TC-UNIT-COMM-30 bước 4");
        assertEquals("spam", reports.getContent().getFirst().getReason());
        assertEquals(adminUser.getUserId(), reports.getContent().getFirst().getResolvedBy().getUserId());
        when(postReportRepository.findById(9L)).thenReturn(Optional.of(report));
        assertEquals("evidence", postService.getAdminReportById(9L, "admin_user").getDetails());
        assertThrows(ForbiddenException.class, () -> postService.getAdminReportById(9L, "active_user"), "TC-UNIT-COMM-30 bước 4b");
        assertThrows(ResourceNotFoundException.class, () -> postService.getAdminReportById(99L, "admin_user"), "TC-UNIT-COMM-30 bước 4c");
        assertThrows(BadRequestException.class, () -> postService.getAdminReports(null, -1, 10), "TC-UNIT-COMM-30 bước 4d");
    }
}
